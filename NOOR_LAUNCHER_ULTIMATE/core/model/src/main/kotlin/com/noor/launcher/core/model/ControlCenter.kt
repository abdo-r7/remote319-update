package com.noor.launcher.core.model

/** NOOR's Control Center (Phase 8). */
data class ControlCenterSettings(
    /**
     * The apps in the Control Center's quick row, in order, at most [MAX_QUICK_APPS]. Null means
     * NOOR's choice (the phone's own camera, calculator, clock and calendar, whichever it has);
     * an empty list means the user wants none.
     */
    val quickApps: List<AppKey>? = null,
) {
    companion object {
        const val MAX_QUICK_APPS = 4
    }
}
