package com.noor.launcher.core.data.apps

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.IconShape
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Loads, shapes and caches app icons. Bitmaps are immutable once cached. */
interface IconRepository {
    /** Cached icon, if already rendered (cheap, main-thread safe). */
    fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap?

    /** Renders (off the main thread) and caches the icon; `null` if the app disappeared. */
    suspend fun load(key: AppKey, sizePx: Int, shape: IconShape): Bitmap?

    /** A cached shortcut icon, if already rendered. */
    fun peekShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap?

    /** Renders a shortcut's icon in a circle, off the main thread, and caches it; `null` if it has none. */
    suspend fun loadShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap?
}

@Singleton
class AndroidIconRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apps: AppsRepository,
    private val shortcuts: ShortcutsRepository,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    @ApplicationScope scope: CoroutineScope,
) : IconRepository {

    /** ~1/12 of the app's memory class, measured in KB, e.g. 256 MB class → ~21 MB of icons. */
    private val cache = IconCache(
        maxKb = (context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 128) * 1024 / 12,
    )

    /** Icon decoding touches other apps' resources; keep it to a few at a time to avoid jank. */
    private val gate = Semaphore(permits = 3)
    private val density = context.resources.displayMetrics.densityDpi

    init {
        // Lives as long as NOOR's process, as does the application it registers with.
        context.registerComponentCallbacks(cache)
        scope.launch {
            apps.packageChanges.collect(cache::removePackage)
        }
    }

    private fun cacheKey(key: AppKey, sizePx: Int, shape: IconShape) = "${key.flatten()}|$sizePx|${shape.name}"

    override fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap? = cache[cacheKey(key, sizePx, shape)]

    override suspend fun load(key: AppKey, sizePx: Int, shape: IconShape): Bitmap? {
        peek(key, sizePx, shape)?.let { return it }
        return withContext(io) {
            gate.withPermit {
                peek(key, sizePx, shape)?.let { return@withPermit it }
                val info = apps.activityInfo(key) ?: return@withPermit null
                val drawable = runCatching { info.getIcon(density) }.getOrNull() ?: return@withPermit null
                var bitmap = IconRenderer.render(drawable, sizePx, shape)
                val user = info.user
                if (user != Process.myUserHandle()) {
                    val badged = context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, bitmap), user)
                    bitmap = IconRenderer.drawToBitmap(badged, sizePx)
                }
                cache.put(cacheKey(key, sizePx, shape), bitmap)
                bitmap
            }
        }
    }

    // Starts with the package name, like the app icons' keys, so a package change clears both.
    private fun shortcutCacheKey(shortcut: AppShortcut, sizePx: Int) = "${shortcut.packageName}/shortcut/${shortcut.userSerial}/${shortcut.id}|$sizePx"

    override fun peekShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap? = cache[shortcutCacheKey(shortcut, sizePx)]

    override suspend fun loadShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap? {
        peekShortcut(shortcut, sizePx)?.let { return it }
        return withContext(io) {
            gate.withPermit {
                peekShortcut(shortcut, sizePx)?.let { return@withPermit it }
                val drawable = shortcuts.iconDrawable(shortcut, density) ?: return@withPermit null
                IconRenderer.render(drawable, sizePx, IconShape.CIRCLE).also { cache.put(shortcutCacheKey(shortcut, sizePx), it) }
            }
        }
    }
}

/**
 * The icons NOOR keeps in memory, the most recently shown last to go. When Android asks for memory
 * back, NOOR gives it: in the background (another app is open) it keeps only the most recent half,
 * so the home page and the dock still come back at once, and it lets go of all of them when Android
 * is about to reclaim NOOR. Merely leaving the home keeps them: the user is usually back in seconds.
 */
internal class IconCache(maxKb: Int) : ComponentCallbacks2 {
    private val lru = object : LruCache<String, Bitmap>(maxKb) {
        // At least 1 KB, so that even the smallest icon counts towards the limit.
        override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    val sizeKb: Int get() = lru.size()
    val maxKb: Int get() = lru.maxSize()

    operator fun get(key: String): Bitmap? = lru.get(key)

    fun put(key: String, bitmap: Bitmap) {
        lru.put(key, bitmap)
    }

    /** An app was updated or removed: its icons and its shortcuts' icons start with its package. */
    fun removePackage(packageName: String) {
        lru.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach(lru::remove)
    }

    // Android 14 and later send only UI_HIDDEN and BACKGROUND; older versions also send the rest.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> lru.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> lru.trimToSize(lru.maxSize() / 2)
            // While NOOR is open on a phone running short: keep what is on screen, drop the rest.
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> lru.trimToSize(lru.maxSize() / 2)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onLowMemory() = lru.evictAll()

    override fun onConfigurationChanged(newConfig: Configuration) = Unit
}

/** Draws app and shortcut icons into bitmaps of one shape. */
internal object IconRenderer {
    fun render(drawable: Drawable, size: Int, shape: IconShape): Bitmap {
        val mask = IconShapes.path(shape, size.toFloat())
        if (mask == null) return drawToBitmap(drawable, size)

        val content = createBitmap(size, size)
        val canvas = Canvas(content)
        if (drawable is AdaptiveIconDrawable) {
            // Layers are 108dp with a 72dp viewport: extend by 25% on each side.
            val inset = (size * 0.25f).toInt()
            val bounds = Rect(-inset, -inset, size + inset, size + inset)
            drawable.background?.let { it.bounds = bounds; it.draw(canvas) }
            drawable.foreground?.let { it.bounds = bounds; it.draw(canvas) }
        } else {
            // Unified treatment for legacy icons: pearl tile, icon at 72% in the centre.
            canvas.drawColor(LEGACY_BACKGROUND)
            val pad = (size * 0.14f).toInt()
            drawable.setBounds(pad, pad, size - pad, size - pad)
            drawable.draw(canvas)
        }
        val shaped = createBitmap(size, size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(shaped).drawPath(mask, paint)
        content.recycle()
        return shaped
    }

    fun drawToBitmap(drawable: Drawable, size: Int): Bitmap {
        val bitmap = createBitmap(size, size)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    private const val LEGACY_BACKGROUND = 0xFFF4F8FF.toInt() // Pearl White
}
