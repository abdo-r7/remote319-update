package com.noor.launcher

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Display
import android.view.WindowManager
import com.noor.launcher.core.model.RefreshRateMode
import com.noor.launcher.core.model.WallpaperMode
import kotlin.math.abs

/** Window-level settings that Compose cannot express. */
internal object WindowTuning {

    private const val NAVY = 0xFF071426.toInt()

    /**
     * Asks the display for a refresh rate while this window is in front. It is a request: XOS
     * may still apply its own policy (e.g. thermal or battery limits). Only modes with the
     * current resolution are considered, so the screen never switches resolution.
     */
    fun applyRefreshRate(activity: Activity, mode: RefreshRateMode) {
        val display = activity.currentDisplay() ?: return
        val current = display.mode
        val candidates = display.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
        val target = when (mode) {
            RefreshRateMode.SYSTEM -> 0
            RefreshRateMode.SMOOTH -> candidates.maxByOrNull { it.refreshRate }?.modeId ?: 0
            RefreshRateMode.BATTERY -> candidates.minByOrNull { abs(it.refreshRate - 60f) }?.modeId ?: 0
        }
        val window = activity.window
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId != target) {
            attrs.preferredDisplayModeId = target
            window.attributes = attrs
        }
    }

    /**
     * NOOR's own sky needs no system wallpaper behind it, so the wallpaper layer is only
     * composited when the user chose the system wallpaper (less GPU work otherwise).
     */
    fun applyWallpaper(activity: Activity, mode: WallpaperMode) {
        val window = activity.window
        if (mode == WallpaperMode.SYSTEM) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(NAVY))
        }
    }

    @Suppress("DEPRECATION")
    private fun Activity.currentDisplay(): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay
}
