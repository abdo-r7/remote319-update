package com.noor.launcher.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One item on the launcher surface (dock, home page or inside a folder).
 * `container`: "dock" | "page" | "folder"; `container_id`: page index or folder item id.
 */
@Entity(
    tableName = "launcher_items",
    indices = [Index(value = ["container", "container_id", "position"]), Index("app_key")],
)
data class LauncherItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val container: String,
    @ColumnInfo(name = "container_id") val containerId: Long,
    val position: Int,
    /** "app" | "folder" */
    val type: String,
    @ColumnInfo(name = "app_key") val appKey: String? = null,
    val title: String? = null,
)

/** Aggregated, on-device launch statistics (never leaves the device). */
@Entity(tableName = "app_usage")
data class AppUsageEntity(
    @PrimaryKey @ColumnInfo(name = "app_key") val appKey: String,
    @ColumnInfo(name = "launch_count") val launchCount: Int,
    @ColumnInfo(name = "last_launched_at") val lastLaunchedAt: Long,
)

/** Individual launches, kept for a limited window to learn time-of-day habits. */
@Entity(tableName = "launch_events", indices = [Index("timestamp"), Index("hour_of_day")])
data class LaunchEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "app_key") val appKey: String,
    val timestamp: Long,
    @ColumnInfo(name = "hour_of_day") val hourOfDay: Int,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
)

@Entity(tableName = "hidden_apps")
data class HiddenAppEntity(
    @PrimaryKey @ColumnInfo(name = "app_key") val appKey: String,
    @ColumnInfo(name = "hidden_at") val hiddenAt: Long,
)

@Entity(tableName = "locked_apps")
data class LockedAppEntity(
    @PrimaryKey @ColumnInfo(name = "app_key") val appKey: String,
    @ColumnInfo(name = "locked_at") val lockedAt: Long,
)

/** User corrections to automatic categorisation, per package. */
@Entity(tableName = "app_overrides")
data class AppOverrideEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    val category: String?,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "use_count") val useCount: Int,
)

/** Where the reader stopped in the Quran (single row, id = 0). */
@Entity(tableName = "quran_progress")
data class QuranProgressEntity(
    @PrimaryKey val id: Int = 0,
    val surah: Int,
    val ayah: Int,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "quran_bookmarks", indices = [Index(value = ["surah", "ayah"], unique = true)])
data class QuranBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surah: Int,
    val ayah: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "tasbih_counters")
data class TasbihCounterEntity(
    @PrimaryKey val id: String,
    val count: Int,
    val target: Int,
    @ColumnInfo(name = "total_count") val totalCount: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "tasks", indices = [Index("done")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val done: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "due_at") val dueAt: Long? = null,
)

/**
 * One widget in Smart Tools, at [position] in the stack (added in schema 2).
 * `kind`: a NOOR widget's id, or "app" for another app's widget, which also has its
 * `app_widget_id` (Android's id for it, bound to NOOR's widget host), its provider component and
 * the serial number of the profile it belongs to.
 */
@Entity(
    tableName = "smart_tools",
    indices = [Index("position"), Index(value = ["app_widget_id"], unique = true)],
)
data class SmartToolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val position: Int,
    val kind: String,
    val size: String,
    @ColumnInfo(name = "app_widget_id") val appWidgetId: Int? = null,
    val provider: String? = null,
    @ColumnInfo(name = "user_serial") val userSerial: Long? = null,
)

/**
 * A first-run step this database has had (added in schema 2): the default dock, Smart Tools' first
 * widgets. Kept here and not with the settings because it describes this database: a cloud backup
 * brings the settings to a new phone without the database, and that phone gets its own first run.
 */
@Entity(tableName = "first_run")
data class FirstRunEntity(@PrimaryKey val step: String) {
    companion object {
        const val HOME_DOCK = "home_dock"
        const val SMART_TOOLS = "smart_tools"
    }
}

/** A NOOR AI conversation (added in schema 3). [updatedAt] orders the list: the latest first. */
@Entity(tableName = "ai_conversations", indices = [Index("updated_at")])
data class AiConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * One message of a NOOR AI conversation (added in schema 3), at [position] in it.
 * `role`: "user" or "assistant". `origin`: "local" (answered on the phone) or "cloud" (by Claude).
 * [text] is what the screen shows and [cards] a local answer's cards, as JSON. [payload] is what the
 * message adds to the conversation the Claude API sees, as a JSON array of API messages: it is sent
 * back exactly as stored, since Claude's thinking blocks stay valid only unchanged. [replay] false
 * leaves the message out of what is sent (a question whose answer failed or was stopped).
 */
@Entity(
    tableName = "ai_messages",
    indices = [Index(value = ["conversation_id", "position"], unique = true)],
)
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "conversation_id") val conversationId: Long,
    val position: Int,
    val role: String,
    val origin: String,
    val text: String,
    val cards: String? = null,
    val payload: String? = null,
    val replay: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
