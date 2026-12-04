package com.noor.launcher.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.noor.launcher.core.database.entity.AiConversationEntity
import com.noor.launcher.core.database.entity.AiMessageEntity
import kotlinx.coroutines.flow.Flow

/** NOOR AI's conversations. Messages are only ever added: what was sent to Claude stays as it was. */
@Dao
interface AiDao {
    @Query("SELECT * FROM ai_conversations ORDER BY updated_at DESC, id DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Query("SELECT * FROM ai_conversations WHERE id = :id")
    suspend fun conversation(id: Long): AiConversationEntity?

    @Query("SELECT * FROM ai_messages WHERE conversation_id = :conversationId ORDER BY position")
    fun observeMessages(conversationId: Long): Flow<List<AiMessageEntity>>

    @Query("SELECT * FROM ai_messages WHERE conversation_id = :conversationId ORDER BY position")
    suspend fun messages(conversationId: Long): List<AiMessageEntity>

    @Insert
    suspend fun insertConversation(conversation: AiConversationEntity): Long

    @Insert
    suspend fun insertMessageRow(message: AiMessageEntity): Long

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM ai_messages WHERE conversation_id = :conversationId")
    suspend fun nextPosition(conversationId: Long): Int

    @Query("UPDATE ai_conversations SET updated_at = :at WHERE id = :id")
    suspend fun touch(id: Long, at: Long)

    @Query("UPDATE ai_conversations SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    /** Appends [message] after the conversation's last one and marks the conversation as just used. */
    @Transaction
    suspend fun append(message: AiMessageEntity): Long {
        val id = insertMessageRow(message.copy(position = nextPosition(message.conversationId)))
        touch(message.conversationId, message.createdAt)
        return id
    }

    /** Leaves a question out of (or back in) what is sent: its answer failed, or is being retried. */
    @Query("UPDATE ai_messages SET replay = :replay WHERE id = :id")
    suspend fun setReplay(id: Long, replay: Boolean)

    @Query("DELETE FROM ai_messages WHERE conversation_id = :conversationId")
    suspend fun deleteMessagesOf(conversationId: Long)

    @Query("DELETE FROM ai_conversations WHERE id = :id")
    suspend fun deleteConversationRow(id: Long)

    @Transaction
    suspend fun deleteConversation(id: Long) {
        deleteMessagesOf(id)
        deleteConversationRow(id)
    }

    @Query("DELETE FROM ai_messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM ai_conversations")
    suspend fun deleteAllConversations()

    @Transaction
    suspend fun deleteAll() {
        deleteAllMessages()
        deleteAllConversations()
    }
}
