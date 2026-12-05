package com.noor.launcher.core.data.backup

import com.noor.launcher.core.database.dao.BackupHomeItem
import com.noor.launcher.core.database.dao.BackupRows
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity
import com.noor.launcher.core.datastore.StoredSetting
import com.noor.launcher.core.datastore.StoredType
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.WidgetSize
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * NOOR's backup file: readable JSON, so the user can see what it holds. A file is untrusted when read
 * back: every value is checked for its type and bounds, an entry that fails is left out, and a file
 * that is not a NOOR backup, or whose parts are not what NOOR writes, is refused before anything
 * changes.
 */
internal object BackupCodec {
    const val FORMAT = "noor-backup"
    const val VERSION = 1

    /** Far above any real backup (a full phone's is a few dozen KB), and small enough to read safely. */
    const val MAX_BYTES = 2 * 1024 * 1024

    private const val MAX_SETTINGS = 1_000
    private const val MAX_PAGES = 40
    private const val MAX_PAGE_ITEMS = 120
    private const val MAX_FOLDER_APPS = 120
    private const val MAX_WIDGETS = 40
    private const val MAX_BOOKMARKS = 1_000
    private const val MAX_TASBIH = 100
    private const val MAX_TASKS = 2_000
    private const val MAX_CATEGORIES = 3_000
    private const val MAX_TITLE = 100
    private const val MAX_TASK = 500
    private const val MAX_APP_KEY = 600
    private const val MAX_TASBIH_ID = 64
    private const val MAX_NESTING = 16
    private const val SURAHS = 114
    private const val LONGEST_SURAH = 286
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    fun encode(backup: NoorBackup): String {
        val rows = backup.rows
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", backup.appVersion)
            .put("createdAt", backup.createdAt)
            .put("settings", JSONArray(backup.settings.map { setting -> JSONObject().put("k", setting.key).put("t", setting.type.tag).put("v", setting.value.json()) }))
            .put("home", JSONObject().put("dock", items(rows.dock)).put("pages", JSONArray(rows.pages.map(::items))))
            .put("widgets", JSONArray(rows.noorWidgets.map { JSONObject().put("kind", it.kind).put("size", it.size) }))
            .put("bookmarks", JSONArray(rows.bookmarks.map { JSONObject().put("surah", it.surah).put("ayah", it.ayah).put("at", it.createdAt) }))
            .put("tasbih", JSONArray(rows.tasbih.map { JSONObject().put("id", it.id).put("count", it.count).put("target", it.target).put("total", it.totalCount).put("at", it.updatedAt) }))
            .put("tasks", JSONArray(rows.tasks.map { task -> JSONObject().put("title", task.title).put("done", task.done).put("at", task.createdAt).also { o -> task.dueAt?.let { o.put("due", it) } } }))
            .put("categories", JSONArray(rows.categories.map { JSONObject().put("package", it.packageName).put("category", it.category ?: JSONObject.NULL) }))
        rows.quranProgress?.let { root.put("quran", JSONObject().put("surah", it.surah).put("ayah", it.ayah).put("at", it.updatedAt)) }
        return root.toString(1)
    }

    private fun items(items: List<BackupHomeItem>) = JSONArray(
        items.map { item ->
            when (item) {
                is BackupHomeItem.App -> JSONObject().put("app", item.appKey)
                is BackupHomeItem.Folder -> JSONObject().put("folder", item.title).put("apps", JSONArray(item.appKeys))
            }
        },
    )

    private fun Any.json(): Any = if (this is Set<*>) JSONArray(map { it.toString() }.sorted()) else this

    /** Reads [text] as a backup; throws [BackupException] when it is not one NOOR can use. */
    fun decode(text: String): NoorBackup {
        // The JSON reader descends once per bracket: a file of nothing but brackets would run it out
        // of stack. NOOR's own files are a few levels deep.
        if (nesting(text) > MAX_NESTING) throw BackupException(BackupProblem.NOT_A_BACKUP)
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException(BackupProblem.NOT_A_BACKUP)
        }
        if (root.opt("format") != FORMAT) throw BackupException(BackupProblem.NOT_A_BACKUP)
        val version = root.opt("version").asLong() ?: throw BackupException(BackupProblem.DAMAGED)
        if (version > VERSION) throw BackupException(BackupProblem.NEWER_VERSION)
        if (version < 1) throw BackupException(BackupProblem.DAMAGED)
        // An import replaces the home screen: a file without one is not imported as an empty home.
        val home = root.opt("home") as? JSONObject ?: throw BackupException(BackupProblem.DAMAGED)
        return NoorBackup(
            createdAt = root.opt("createdAt").asLong()?.takeIf { it > 0 } ?: 0L,
            appVersion = (root.opt("app") as? String)?.take(MAX_TITLE).orEmpty(),
            settings = root.array("settings").objects(MAX_SETTINGS).mapNotNull(::setting),
            rows = BackupRows(
                dock = homeItems(home.opt("dock") as? JSONArray),
                pages = (home.opt("pages") as? JSONArray).elements(MAX_PAGES).map { homeItems(it as? JSONArray) },
                noorWidgets = root.array("widgets").objects(MAX_WIDGETS).mapNotNull(::widget),
                quranProgress = (root.opt("quran") as? JSONObject)?.let(::quranProgress),
                bookmarks = root.array("bookmarks").objects(MAX_BOOKMARKS).mapNotNull(::bookmark).distinctBy { it.surah to it.ayah },
                tasbih = root.array("tasbih").objects(MAX_TASBIH).mapNotNull(::tasbih).distinctBy { it.id },
                tasks = root.array("tasks").objects(MAX_TASKS).mapNotNull(::task),
                categories = root.array("categories").objects(MAX_CATEGORIES).mapNotNull(::category).distinctBy { it.packageName },
            ),
        )
    }

    /** How deep the file's objects and lists go, outside its strings. */
    internal fun nesting(text: String): Int {
        var depth = 0
        var deepest = 0
        var inString = false
        var escaped = false
        for (c in text) {
            when {
                escaped -> escaped = false
                inString && c == '\\' -> escaped = true
                c == '"' -> inString = !inString
                inString -> Unit
                c == '{' || c == '[' -> { depth++; if (depth > deepest) deepest = depth }
                c == '}' || c == ']' -> depth--
            }
        }
        return deepest
    }

    /** A section NOOR writes as a list; anything else in its place means the file was changed. */
    private fun JSONObject.array(name: String): JSONArray? = when (val value = opt(name)) {
        null -> null
        is JSONArray -> value
        else -> throw BackupException(BackupProblem.DAMAGED)
    }

    private fun JSONArray?.elements(max: Int): List<Any> =
        if (this == null) emptyList() else (0 until minOf(length(), max)).mapNotNull { opt(it) }

    private fun JSONArray?.objects(max: Int): List<JSONObject> = elements(max).filterIsInstance<JSONObject>()

    private fun Any?.asLong(): Long? = when (this) {
        is Int -> toLong()
        is Long -> this
        else -> null
    }

    private fun Any?.asInt(range: IntRange): Int? = asLong()?.takeIf { it in range.first..range.last }?.toInt()

    private fun Any?.text(max: Int): String? = (this as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= max }

    private fun setting(o: JSONObject): StoredSetting? {
        val key = o.opt("k").text(MAX_TITLE) ?: return null
        val type = (o.opt("t") as? String)?.let(StoredType::fromTag) ?: return null
        val raw = o.opt("v")
        val value: Any = when (type) {
            StoredType.BOOLEAN -> raw as? Boolean
            StoredType.INT -> raw.asInt(Int.MIN_VALUE..Int.MAX_VALUE)
            StoredType.LONG -> raw.asLong()
            StoredType.DOUBLE -> (raw as? Number)?.toDouble()?.takeIf { it.isFinite() }
            StoredType.STRING -> raw as? String
            StoredType.STRING_SET -> (raw as? JSONArray)?.let { array ->
                (0 until array.length()).map { array.opt(it) as? String ?: return null }.toSet()
            }
        } ?: return null
        return StoredSetting(key, type, value)
    }

    /** An app is kept only under a key NOOR writes: `package/activity#profile`. */
    private fun appKey(value: Any?): String? {
        val text = (value as? String)?.takeIf { it.length <= MAX_APP_KEY && it.none(Char::isWhitespace) } ?: return null
        val key = AppKey.unflatten(text) ?: return null
        return text.takeIf { packageName.matches(key.packageName) && key.className.isNotEmpty() && key.userSerial >= 0 }
    }

    private fun homeItems(array: JSONArray?): List<BackupHomeItem> = array.objects(MAX_PAGE_ITEMS).mapNotNull { o ->
        when {
            o.has("app") -> appKey(o.opt("app"))?.let(BackupHomeItem::App)
            o.has("folder") -> {
                val apps = (o.opt("apps") as? JSONArray).elements(MAX_FOLDER_APPS).mapNotNull(::appKey).distinct()
                val title = (o.opt("folder") as? String)?.trim()?.take(MAX_TITLE).orEmpty()
                BackupHomeItem.Folder(title, apps).takeIf { apps.isNotEmpty() }
            }
            else -> null
        }
    }

    private fun widget(o: JSONObject): SmartToolEntity? {
        val kind = (o.opt("kind") as? String)?.let(NoorWidgetKind::fromId) ?: return null
        // A size this version does not draw for the widget comes in as its smallest one.
        val size = WidgetSize.entries.firstOrNull { it.name == o.opt("size") }?.takeIf { it in kind.sizes } ?: kind.sizes.first()
        return SmartToolEntity(position = 0, kind = kind.id, size = size.name)
    }

    private fun quranProgress(o: JSONObject): QuranProgressEntity? {
        val surah = o.opt("surah").asInt(1..SURAHS) ?: return null
        val ayah = o.opt("ayah").asInt(1..LONGEST_SURAH) ?: return null
        return QuranProgressEntity(surah = surah, ayah = ayah, updatedAt = o.opt("at").asLong()?.coerceAtLeast(0) ?: 0)
    }

    private fun bookmark(o: JSONObject): QuranBookmarkEntity? {
        val surah = o.opt("surah").asInt(1..SURAHS) ?: return null
        val ayah = o.opt("ayah").asInt(1..LONGEST_SURAH) ?: return null
        return QuranBookmarkEntity(surah = surah, ayah = ayah, createdAt = o.opt("at").asLong()?.coerceAtLeast(0) ?: 0)
    }

    private fun tasbih(o: JSONObject): TasbihCounterEntity? {
        val id = o.opt("id").text(MAX_TASBIH_ID) ?: return null
        return TasbihCounterEntity(
            id = id,
            count = o.opt("count").asInt(0..Int.MAX_VALUE) ?: 0,
            target = o.opt("target").asInt(0..Int.MAX_VALUE) ?: 0,
            totalCount = o.opt("total").asLong()?.coerceAtLeast(0) ?: 0,
            updatedAt = o.opt("at").asLong()?.coerceAtLeast(0) ?: 0,
        )
    }

    private fun task(o: JSONObject): TaskEntity? {
        val title = o.opt("title").text(MAX_TASK) ?: return null
        return TaskEntity(
            title = title,
            done = o.opt("done") as? Boolean ?: false,
            createdAt = o.opt("at").asLong()?.coerceAtLeast(0) ?: 0,
            dueAt = o.opt("due").asLong()?.takeIf { it > 0 },
        )
    }

    private fun category(o: JSONObject): AppOverrideEntity? {
        val pkg = (o.opt("package") as? String)?.takeIf { it.length <= MAX_APP_KEY && packageName.matches(it) } ?: return null
        val category = when (val value = o.opt("category")) {
            JSONObject.NULL, null -> null
            is String -> AppCategory.entries.firstOrNull { it.name == value }?.name ?: return null
            else -> return null
        }
        return AppOverrideEntity(pkg, category)
    }
}
