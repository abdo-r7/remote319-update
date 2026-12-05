package com.noor.launcher.core.model

/** Physical gestures recognised on the home surface, in the order the settings list them. */
enum class HomeGesture {
    SWIPE_UP,
    SWIPE_DOWN,
    TWO_FINGER_SWIPE_DOWN,
    DOUBLE_TAP,
    LONG_PRESS,
    PINCH_IN,

    /**
     * The finger moves right where the pages can go no further that way: on the Today page in a
     * left-to-right layout, on the last page in Arabic (whose pages run right to left). Named by
     * the finger, as the brief names it ("Swipe Right: Smart Tools"), so it means the same thing in
     * both languages. Page turns are never taken from it.
     */
    EDGE_SWIPE_RIGHT,

    /** The finger moves left at the other end: on the last page in a left-to-right layout, on the Today page in Arabic. */
    EDGE_SWIPE_LEFT,
}

/** What a gesture does. Persisted by [id]; [LaunchApp] carries its target. */
sealed interface GestureAction {
    val id: String

    /**
     * Whether the action needs NOOR's optional gesture service: Android lets a launcher open the
     * notification shade or Quick Settings, or lock the screen, only through an accessibility
     * service that the user turns on in Android's settings.
     */
    val needsGestureService: Boolean get() = false

    data object None : GestureAction { override val id = "none" }
    data object OpenAppLibrary : GestureAction { override val id = "app_library" }
    data object OpenSearch : GestureAction { override val id = "search" }

    /** Pull down the notification shade (needs the optional NOOR gesture service). */
    data object OpenNotifications : GestureAction {
        override val id = "notifications"
        override val needsGestureService = true
    }

    /** Open system Quick Settings (needs the optional NOOR gesture service). */
    data object OpenQuickSettings : GestureAction {
        override val id = "quick_settings"
        override val needsGestureService = true
    }

    /** NOOR's own Control Center (Phase 8): the phone's switches, sliders and media in one panel. */
    data object OpenControlCenter : GestureAction { override val id = "control_center" }

    /** Lock the screen (needs the optional NOOR gesture service). */
    data object LockScreen : GestureAction {
        override val id = "lock_screen"
        override val needsGestureService = true
    }
    data object HomeCustomization : GestureAction { override val id = "customize" }

    /** Every home page at a glance: reorder, remove or add pages. */
    data object PageOverview : GestureAction { override val id = "page_overview" }
    data object OpenNoorSettings : GestureAction { override val id = "noor_settings" }
    data object OpenIslamicCenter : GestureAction { override val id = "islamic_center" }
    data object OpenQibla : GestureAction { override val id = "qibla" }
    /** The flashlight on or off, through Android's torch API (no camera permission needed). */
    data object ToggleFlashlight : GestureAction { override val id = "flashlight" }
    data object OpenNightScreen : GestureAction { override val id = "night_screen" }

    /** NOOR's Smart Tools: the widget panel (Phase 6). */
    data object OpenSmartTools : GestureAction { override val id = "smart_tools" }

    /** NOOR AI, the assistant (Phase 7). */
    data object OpenNoorAi : GestureAction { override val id = "noor_ai" }

    /** NOOR's spaces (Phase 11): driving, travel, entertainment and the night screen. */
    data object OpenSpaces : GestureAction { override val id = "spaces" }
    data object OpenDrivingMode : GestureAction { override val id = "driving_mode" }
    data class LaunchApp(val app: AppKey) : GestureAction {
        override val id: String get() = PREFIX + app.flatten()
    }

    companion object {
        const val PREFIX = "launch:"

        // Lazy: the interface has a default member, so the JVM initialises it (and this companion)
        // while the first action object is still being created; an eager list would hold null.
        val simpleActions: List<GestureAction> by lazy {
            listOf(
                None, OpenAppLibrary, OpenSearch, OpenNotifications, OpenQuickSettings,
                OpenControlCenter, LockScreen, HomeCustomization, PageOverview, OpenNoorSettings,
                OpenIslamicCenter, OpenQibla, ToggleFlashlight, OpenNightScreen, OpenSmartTools, OpenNoorAi,
                OpenSpaces, OpenDrivingMode,
            )
        }

        /**
         * The actions this version can carry out, in the order the gesture settings offer them
         * (plus [LaunchApp] for any app). An action is offered only once its feature exists, so no
         * gesture ever leads to something that isn't there.
         */
        val offered: List<GestureAction> by lazy {
            listOf(
                None, OpenAppLibrary, OpenSearch, OpenControlCenter, OpenNoorAi, OpenSmartTools, ToggleFlashlight,
                OpenNotifications, OpenQuickSettings, LockScreen, HomeCustomization, PageOverview, OpenNoorSettings,
                OpenIslamicCenter, OpenQibla, OpenNightScreen, OpenSpaces, OpenDrivingMode,
            )
        }

        fun isOffered(action: GestureAction): Boolean = action is LaunchApp || action in offered

        fun fromId(id: String?): GestureAction? {
            if (id == null) return null
            if (id.startsWith(PREFIX)) return AppKey.unflatten(id.removePrefix(PREFIX))?.let(::LaunchApp)
            return simpleActions.firstOrNull { it.id == id }
        }
    }
}

/** Gesture → action mapping. Defaults follow the NOOR brief §5 as far as this version allows. */
data class GestureSettings(
    val swipeUp: GestureAction = GestureAction.OpenAppLibrary,
    val swipeDown: GestureAction = GestureAction.OpenSearch,
    /** Brief §5: "Two Finger Swipe Down: NOOR Control Center" (until alpha08, the system's Quick Settings). */
    val twoFingerSwipeDown: GestureAction = GestureAction.OpenControlCenter,
    val doubleTap: GestureAction = GestureAction.None,
    val longPress: GestureAction = GestureAction.HomeCustomization,
    val pinchIn: GestureAction = GestureAction.PageOverview,
    /** Brief §5: "Swipe Right: Smart Tools". */
    val edgeSwipeRight: GestureAction = GestureAction.OpenSmartTools,
    /** Brief §5: "Swipe Left: NOOR AI". */
    val edgeSwipeLeft: GestureAction = GestureAction.OpenNoorAi,
    val haptics: Boolean = true,
) {
    fun actionFor(gesture: HomeGesture): GestureAction = when (gesture) {
        HomeGesture.SWIPE_UP -> swipeUp
        HomeGesture.SWIPE_DOWN -> swipeDown
        HomeGesture.TWO_FINGER_SWIPE_DOWN -> twoFingerSwipeDown
        HomeGesture.DOUBLE_TAP -> doubleTap
        HomeGesture.LONG_PRESS -> longPress
        HomeGesture.PINCH_IN -> pinchIn
        HomeGesture.EDGE_SWIPE_RIGHT -> edgeSwipeRight
        HomeGesture.EDGE_SWIPE_LEFT -> edgeSwipeLeft
    }

    fun with(gesture: HomeGesture, action: GestureAction): GestureSettings = when (gesture) {
        HomeGesture.SWIPE_UP -> copy(swipeUp = action)
        HomeGesture.SWIPE_DOWN -> copy(swipeDown = action)
        HomeGesture.TWO_FINGER_SWIPE_DOWN -> copy(twoFingerSwipeDown = action)
        HomeGesture.DOUBLE_TAP -> copy(doubleTap = action)
        HomeGesture.LONG_PRESS -> copy(longPress = action)
        HomeGesture.PINCH_IN -> copy(pinchIn = action)
        HomeGesture.EDGE_SWIPE_RIGHT -> copy(edgeSwipeRight = action)
        HomeGesture.EDGE_SWIPE_LEFT -> copy(edgeSwipeLeft = action)
    }

    /** Whether any gesture needs the optional gesture service. */
    val needsGestureService: Boolean get() = HomeGesture.entries.any { actionFor(it).needsGestureService }
}
