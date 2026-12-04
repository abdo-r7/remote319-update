package com.noor.launcher.core.model

/** Physical gestures recognised on the home surface. */
enum class HomeGesture {
    SWIPE_UP,
    SWIPE_DOWN,
    TWO_FINGER_SWIPE_DOWN,
    DOUBLE_TAP,
    LONG_PRESS,
    PINCH_IN,
}

/** What a gesture does. Persisted by [id]; [LaunchApp] carries its target. */
sealed interface GestureAction {
    val id: String

    data object None : GestureAction { override val id = "none" }
    data object OpenAppLibrary : GestureAction { override val id = "app_library" }
    data object OpenSearch : GestureAction { override val id = "search" }

    /** Pull down the notification shade (needs the optional NOOR accessibility service). */
    data object OpenNotifications : GestureAction { override val id = "notifications" }

    /** Open system Quick Settings (needs the optional NOOR accessibility service). */
    data object OpenQuickSettings : GestureAction { override val id = "quick_settings" }
    data object OpenControlCenter : GestureAction { override val id = "control_center" }

    /** Lock the screen (needs the optional NOOR accessibility service, Android 9+). */
    data object LockScreen : GestureAction { override val id = "lock_screen" }
    data object HomeCustomization : GestureAction { override val id = "customize" }
    data object PageOverview : GestureAction { override val id = "page_overview" }
    data object OpenIslamicCenter : GestureAction { override val id = "islamic_center" }
    data object OpenQibla : GestureAction { override val id = "qibla" }
    data object ToggleFlashlight : GestureAction { override val id = "flashlight" }
    data object OpenNightScreen : GestureAction { override val id = "night_screen" }
    data class LaunchApp(val app: AppKey) : GestureAction {
        override val id: String get() = PREFIX + app.flatten()
    }

    companion object {
        const val PREFIX = "launch:"

        val simpleActions: List<GestureAction> = listOf(
            None, OpenAppLibrary, OpenSearch, OpenNotifications, OpenQuickSettings,
            OpenControlCenter, LockScreen, HomeCustomization, PageOverview,
            OpenIslamicCenter, OpenQibla, ToggleFlashlight, OpenNightScreen,
        )

        fun fromId(id: String?): GestureAction? {
            if (id == null) return null
            if (id.startsWith(PREFIX)) return AppKey.unflatten(id.removePrefix(PREFIX))?.let(::LaunchApp)
            return simpleActions.firstOrNull { it.id == id }
        }
    }
}

/** Gesture → action mapping. Defaults follow the NOOR brief §5. */
data class GestureSettings(
    val swipeUp: GestureAction = GestureAction.OpenAppLibrary,
    val swipeDown: GestureAction = GestureAction.OpenSearch,
    val twoFingerSwipeDown: GestureAction = GestureAction.OpenControlCenter,
    val doubleTap: GestureAction = GestureAction.None,
    val longPress: GestureAction = GestureAction.HomeCustomization,
    val pinchIn: GestureAction = GestureAction.PageOverview,
    val haptics: Boolean = true,
) {
    fun actionFor(gesture: HomeGesture): GestureAction = when (gesture) {
        HomeGesture.SWIPE_UP -> swipeUp
        HomeGesture.SWIPE_DOWN -> swipeDown
        HomeGesture.TWO_FINGER_SWIPE_DOWN -> twoFingerSwipeDown
        HomeGesture.DOUBLE_TAP -> doubleTap
        HomeGesture.LONG_PRESS -> longPress
        HomeGesture.PINCH_IN -> pinchIn
    }

    fun with(gesture: HomeGesture, action: GestureAction): GestureSettings = when (gesture) {
        HomeGesture.SWIPE_UP -> copy(swipeUp = action)
        HomeGesture.SWIPE_DOWN -> copy(swipeDown = action)
        HomeGesture.TWO_FINGER_SWIPE_DOWN -> copy(twoFingerSwipeDown = action)
        HomeGesture.DOUBLE_TAP -> copy(doubleTap = action)
        HomeGesture.LONG_PRESS -> copy(longPress = action)
        HomeGesture.PINCH_IN -> copy(pinchIn = action)
    }
}
