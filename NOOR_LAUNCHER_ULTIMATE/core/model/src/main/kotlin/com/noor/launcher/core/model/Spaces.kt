package com.noor.launcher.core.model

/**
 * NOOR's spaces (§13 of the brief): each gathers what one part of the day needs, from NOOR's own
 * tools and the user's apps. A space is shown only once it is built ([built]); the others are
 * extension points, described in docs/ECOSYSTEM.md, and never appear as a button that does nothing.
 *
 * Each space opens on its own screen, so none of it is loaded until the user opens it.
 */
enum class NoorSpace(val id: String, val built: Boolean) {
    /** Big tiles for the road: navigation, media, calls, the assistant and the car's own app. */
    DRIVING("driving", built = true),

    /** The Islamic Center's dim clock for the night. */
    NIGHT_SCREEN("night_screen", built = true),

    /** The qibla and prayer times wherever the user is, and their maps and travel apps. */
    TRAVEL("travel", built = true),

    /** What plays now, and the user's entertainment apps and games. */
    ENTERTAINMENT("entertainment", built = true),

    /** The user's to-do list: NOOR AI's tasks, with a page of their own and a widget. */
    TASKS("tasks", built = true),

    MAPS_RADAR("maps_radar", built = false),
    SMART_HOME("smart_home", built = false),
    WORK_PERMITS("work_permits", built = false),
    FAMILY("family", built = false),
    HEALTH("health", built = false),
    LEARNING("learning", built = false),
    FINANCE("finance", built = false),
    DOCUMENTS("documents", built = false),
    ;

    companion object {
        /** The spaces the hub shows, in its order. */
        val shown: List<NoorSpace> get() = entries.filter { it.built }

        fun fromId(id: String?): NoorSpace? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Driving mode's choices. Each app is one the user picked from their own; null until they do.
 * NOOR talks to no car itself: the car's app is the maker's official one (or Android Auto), which
 * the tile opens.
 */
data class DrivingSettings(
    val navigationApp: AppKey? = null,
    val mediaApp: AppKey? = null,
    val carApp: AppKey? = null,
    /** The screen stays on while driving mode shows (only then). */
    val keepScreenOn: Boolean = true,
)
