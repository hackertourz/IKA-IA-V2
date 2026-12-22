package com.example.data.repository

import android.content.Context
import com.example.data.local.IkaDao
import com.example.data.model.AppLanguage
import com.example.data.model.ConversationEntity
import com.example.data.model.MessageEntity
import kotlinx.coroutines.flow.Flow

data class UserPreferences(
    val language: AppLanguage = AppLanguage.BAMBARA,
    val largeText: Boolean = false,
    val autoSpeak: Boolean = false
)

class ChatRepository(
    private val dao: IkaDao,
    context: Context
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val conversations: Flow<List<ConversationEntity>> = dao.observeConversations()

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity> =
        dao.getMessagesOnce(conversationId)

    suspend fun createConversation(
        title: String,
        language: AppLanguage
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val entity = ConversationEntity(
            title = title,
            languageCode = language.code,
            createdAt = now,
            updatedAt = now
        )
        dao.insertConversation(entity)
        return entity
    }

    suspend fun saveMessage(message: MessageEntity) {
        dao.insertMessage(message)
        dao.touchConversation(message.conversationId, message.createdAt)
    }

    suspend fun updateMessageContent(messageId: String, content: String) {
        dao.updateMessageContent(messageId, content.trim())
    }

    suspend fun renameConversationIfFirst(conversationId: String, title: String) {
        dao.updateConversationHeader(
            conversationId = conversationId,
            title = title.trim().take(52),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteConversation(conversationId: String) {
        dao.deleteConversation(conversationId)
    }

    fun loadPreferences(): UserPreferences = UserPreferences(
        language = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.BAMBARA.code)),
        largeText = prefs.getBoolean(KEY_LARGE_TEXT, false),
        autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, false)
    )

    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun saveLargeText(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LARGE_TEXT, enabled).apply()
    }

    fun saveAutoSpeak(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SPEAK, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "ika_ia_prefs"
        private const val KEY_LANGUAGE = "preferred_language"
        private const val KEY_LARGE_TEXT = "large_text_enabled"
        private const val KEY_AUTO_SPEAK = "auto_speak_enabled"
    }
}
