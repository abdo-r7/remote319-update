package com.noor.launcher.core.data

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.apps.IconCache
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * NOOR gives memory back when Android asks for it, without making the home slow: icons stay while
 * the user is just away from the home, the most recent half stays in the background, and all of
 * them go only when Android is about to reclaim NOOR.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IconCacheTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    /** 32 × 32 pixels of 4 bytes: 4 KB. */
    private fun icon() = createBitmap(32, 32)

    /** Four icons in room for four, shown in this order: a first, d last. */
    private fun fullCache() = IconCache(maxKb = 16).apply { listOf("a/1", "b/1", "c/1", "d/1").forEach { put(it, icon()) } }

    @Test
    fun `leaving the home keeps every icon, ready for the way back`() {
        val cache = fullCache()
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertThat(cache.sizeKb).isEqualTo(16)
    }

    @Test
    fun `in the background NOOR keeps the most recently shown half`() {
        val cache = fullCache()
        assertThat(cache["a/1"]).isNotNull() // The home page showed it again.
        // As Android sends it: to everything NOOR registered with the application.
        app.registerComponentCallbacks(cache)
        try {
            app.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        } finally {
            app.unregisterComponentCallbacks(cache)
        }
        assertThat(cache.sizeKb).isAtMost(cache.maxKb / 2)
        assertThat(cache["a/1"]).isNotNull()
        assertThat(cache["d/1"]).isNotNull()
        assertThat(cache["b/1"]).isNull()
        assertThat(cache["c/1"]).isNull()
    }

    @Test
    @Suppress("DEPRECATION") // The levels only Android 13 and older send.
    fun `when Android is about to reclaim NOOR, every icon goes`() {
        listOf(ComponentCallbacks2.TRIM_MEMORY_MODERATE, ComponentCallbacks2.TRIM_MEMORY_COMPLETE).forEach { level ->
            val cache = fullCache()
            cache.onTrimMemory(level)
            assertThat(cache.sizeKb).isEqualTo(0)
        }
        val cache = fullCache()
        cache.onLowMemory()
        assertThat(cache.sizeKb).isEqualTo(0)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `while NOOR is open on a phone running short, the icons on screen stay`() {
        val cache = fullCache()
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertThat(cache.sizeKb).isEqualTo(16)
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertThat(cache["d/1"]).isNotNull()
        assertThat(cache.sizeKb).isAtMost(8)
    }

    @Test
    fun `an updated app's icons and its shortcuts' icons are drawn again, and no other app's`() {
        val cache = IconCache(maxKb = 64)
        cache.put("com.chat/com.chat.Main|96|SQUIRCLE", icon())
        cache.put("com.chat/shortcut/0/compose|64", icon())
        cache.put("com.chatter/com.chatter.Main|96|SQUIRCLE", icon())
        cache.removePackage("com.chat")
        assertThat(cache["com.chat/com.chat.Main|96|SQUIRCLE"]).isNull()
        assertThat(cache["com.chat/shortcut/0/compose|64"]).isNull()
        assertThat(cache["com.chatter/com.chatter.Main|96|SQUIRCLE"]).isNotNull()
    }
}
