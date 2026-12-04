package com.noor.launcher.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.database.entity.AiConversationEntity
import com.noor.launcher.core.database.entity.AiMessageEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every schema version opens as the next one with the user's data intact, checked against the
 * schemas committed in core/database/schemas (the helper fails on any difference from them).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoorDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NoorDatabase::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `alpha06's data survives the move to version 2, which adds Smart Tools and the first-run marks`() = runTest {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO launcher_items (container, container_id, position, type, app_key) VALUES ('dock', 0, 0, 'app', 'com.a/com.a.Main#0')")
            db.execSQL("INSERT INTO quran_progress (id, surah, ayah, updated_at) VALUES (0, 36, 12, 1)")
            db.execSQL("INSERT INTO quran_bookmarks (surah, ayah, created_at) VALUES (2, 255, 1)")
            db.execSQL("INSERT INTO tasbih_counters (id, count, target, total_count, updated_at) VALUES ('subhanallah', 7, 33, 120, 1)")
            db.execSQL("INSERT INTO hidden_apps (app_key, hidden_at) VALUES ('com.b/com.b.Main#0', 1)")
        }

        helper.runMigrationsAndValidate(DB, 2, true).use { db ->
            fun single(sql: String): String = db.query(sql).use { it.moveToFirst(); it.getString(0) }
            assertThat(single("SELECT app_key FROM launcher_items")).isEqualTo("com.a/com.a.Main#0")
            assertThat(single("SELECT surah || ':' || ayah FROM quran_progress")).isEqualTo("36:12")
            assertThat(single("SELECT surah || ':' || ayah FROM quran_bookmarks")).isEqualTo("2:255")
            assertThat(single("SELECT count || '/' || total_count FROM tasbih_counters")).isEqualTo("7/120")
            assertThat(single("SELECT app_key FROM hidden_apps")).isEqualTo("com.b/com.b.Main#0")
            assertThat(single("SELECT COUNT(*) FROM smart_tools")).isEqualTo("0")
            // Its dock had its first run, which is not done again; Smart Tools' is still to come.
            assertThat(single("SELECT group_concat(step) FROM first_run")).isEqualTo("home_dock")
        }

        // And Room opens the migrated file as its own, ready for Smart Tools.
        val room = Room.databaseBuilder(context, NoorDatabase::class.java, DB).allowMainThreadQueries().build()
        try {
            val dao = room.smartToolDao()
            dao.insert(SmartToolEntity(position = 0, kind = "prayer", size = "MEDIUM"))
            assertThat(dao.getAll().map { it.kind }).containsExactly("prayer")
            assertThat(room.quranUserDao().observeBookmarks()).isNotNull()
        } finally {
            room.close()
        }
    }

    @Test
    fun `alpha07's data survives the move to version 3, which adds NOOR AI's conversations`() = runTest {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL("INSERT INTO smart_tools (position, kind, size) VALUES (0, 'prayer', 'MEDIUM')")
            db.execSQL("INSERT INTO first_run (step) VALUES ('home_dock')")
            db.execSQL("INSERT INTO tasks (title, done, created_at) VALUES ('Buy bread', 0, 1)")
            db.execSQL("INSERT INTO quran_bookmarks (surah, ayah, created_at) VALUES (18, 10, 1)")
        }

        helper.runMigrationsAndValidate(DB, 3, true).use { db ->
            fun single(sql: String): String = db.query(sql).use { it.moveToFirst(); it.getString(0) }
            assertThat(single("SELECT kind || '/' || size FROM smart_tools")).isEqualTo("prayer/MEDIUM")
            assertThat(single("SELECT step FROM first_run")).isEqualTo("home_dock")
            assertThat(single("SELECT title FROM tasks")).isEqualTo("Buy bread")
            assertThat(single("SELECT surah || ':' || ayah FROM quran_bookmarks")).isEqualTo("18:10")
            assertThat(single("SELECT COUNT(*) FROM ai_conversations")).isEqualTo("0")
            assertThat(single("SELECT COUNT(*) FROM ai_messages")).isEqualTo("0")
        }

        val room = Room.databaseBuilder(context, NoorDatabase::class.java, DB).allowMainThreadQueries().build()
        try {
            val dao = room.aiDao()
            val id = dao.insertConversation(AiConversationEntity(title = "Ayat al-Kursi", createdAt = 1, updatedAt = 1))
            dao.append(AiMessageEntity(conversationId = id, position = 0, role = "user", origin = "local", text = "2:255", createdAt = 2))
            assertThat(dao.messages(id).map { it.text }).containsExactly("2:255")
            assertThat(room.taskDao().observeAll()).isNotNull()
        } finally {
            room.close()
        }
    }

    @Test
    fun `messages are appended in order, and deleting a conversation takes its messages`() = runTest {
        val room = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = room.aiDao()
            val first = dao.insertConversation(AiConversationEntity(title = "a", createdAt = 1, updatedAt = 1))
            val second = dao.insertConversation(AiConversationEntity(title = "b", createdAt = 2, updatedAt = 2))
            // The position passed in is ignored: each message goes after the last one.
            listOf("q1", "a1", "q2").forEachIndexed { i, text ->
                dao.append(AiMessageEntity(conversationId = first, position = 99, role = if (i % 2 == 0) "user" else "assistant", origin = "local", text = text, createdAt = 10L + i))
            }
            dao.append(AiMessageEntity(conversationId = second, position = 0, role = "user", origin = "local", text = "other", createdAt = 5))
            assertThat(dao.messages(first).map { it.position to it.text }).containsExactly(0 to "q1", 1 to "a1", 2 to "q2").inOrder()
            // The conversation used last comes first.
            assertThat(dao.observeConversations().first().map { it.id }).containsExactly(first, second).inOrder()

            val question = dao.messages(first).last()
            dao.setReplay(question.id, false)
            assertThat(dao.messages(first).last().replay).isFalse()

            dao.deleteConversation(first)
            assertThat(dao.messages(first)).isEmpty()
            assertThat(dao.conversation(first)).isNull()
            assertThat(dao.messages(second).map { it.text }).containsExactly("other")
        } finally {
            room.close()
        }
    }

    @Test
    fun `an app widget id can be stored only once`() = runTest {
        val room = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = room.smartToolDao()
            dao.insert(SmartToolEntity(position = 0, kind = "app", size = "SMALL", appWidgetId = 7, provider = "a/a.W", userSerial = 0))
            val second = runCatching { dao.insert(SmartToolEntity(position = 1, kind = "app", size = "SMALL", appWidgetId = 7, provider = "a/a.W", userSerial = 0)) }
            assertThat(second.isFailure).isTrue()
            // NOOR's own widgets have no id and are never in each other's way.
            dao.insert(SmartToolEntity(position = 2, kind = "clock", size = "SMALL"))
            dao.insert(SmartToolEntity(position = 3, kind = "clock", size = "SMALL"))
            assertThat(dao.getAll()).hasSize(3)
        } finally {
            room.close()
        }
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
