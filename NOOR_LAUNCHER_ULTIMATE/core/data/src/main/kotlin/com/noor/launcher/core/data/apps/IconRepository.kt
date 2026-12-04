package com.noor.launcher.core.data.apps

import android.app.ActivityManager
import android.content.Context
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
    @param:ApplicationScope scope: CoroutineScope,
) : IconRepository {

    /** ~1/12 of the app's memory class, measured in KB, e.g. 256 MB class → ~21 MB of icons. */
    private val cache: LruCache<String, Bitmap> = run {
        val memoryClassMb = context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 128
        object : LruCache<String, Bitmap>(memoryClassMb * 1024 / 12) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
        }
    }

    /** Icon decoding touches other apps' resources; keep it to a few at a time to avoid jank. */
    private val gate = Semaphore(permits = 3)
    private val density = context.resources.displayMetrics.densityDpi

    init {
        scope.launch {
            apps.packageChanges.collect { pkg ->
                cache.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach(cache::remove)
            }
        }
    }

    private fun cacheKey(key: AppKey, sizePx: Int, shape: IconShape) = "${key.flatten()}|$sizePx|${shape.name}"

    override fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap? = cache.get(cacheKey(key, sizePx, shape))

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

    override fun peekShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap? = cache.get(shortcutCacheKey(shortcut, sizePx))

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
