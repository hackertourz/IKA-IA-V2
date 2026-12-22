package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val shortLabel: String
) {
    BAMBARA("bm", "Bamanankan", "BM"),
    FRENCH("fr", "Français", "FR");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: BAMBARA
    }
}

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val languageCode: String = AppLanguage.BAMBARA.code,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: String, // "user" or "model"
    val content: String,
    val isVoiceInput: Boolean = false,
    val languageCode: String = AppLanguage.BAMBARA.code,
    val createdAt: Long = System.currentTimeMillis()
)

enum class TopicKey {
    HEALTH,
    AGRICULTURE,
    COMMERCE,
    LEARNING
}

data class QuickTopic(
    val key: TopicKey,
    val labelBm: String,
    val labelFr: String,
    val hintBm: String,
    val hintFr: String,
    val promptBm: String,
    val promptFr: String
)

val DefaultQuickTopics = listOf(
    QuickTopic(
        key = TopicKey.HEALTH,
        labelBm = "Kɛnɛya",
        labelFr = "Santé",
        hintBm = "Dɛmɛ & ladili",
        hintFr = "Conseils simples",
        promptBm = "I ni ce ! N bɛ se ka n yɛrɛ tanga sumaya ma cogo di Bamakɔ waati nin na ? A fɔ cogo nɔgɔman na.",
        promptFr = "Bonjour ! Comment puis-je me protéger efficacement contre le paludisme à Bamako ? Explique simplement."
    ),
    QuickTopic(
        key = TopicKey.AGRICULTURE,
        labelBm = "Sɛnɛkɛ",
        labelFr = "Agriculture",
        hintBm = "Jiri & fɔrɔ",
        hintFr = "Cultures & pluies",
        promptBm = "Mali sɛnɛkɛla bɛ se ka kaba ni tiganinkuru sɛnɛ ka ɲɛ cogo di samiya waati ? Ladili nɔgɔman saba di.",
        promptFr = "Quels sont 3 conseils pratiques pour bien réussir la culture du maïs et de l'arachide pendant l'hivernage au Mali ?"
    ),
    QuickTopic(
        key = TopicKey.COMMERCE,
        labelBm = "Jago",
        labelFr = "Commerce",
        hintBm = "Jate & tɔnɔ",
        hintFr = "Ventes & calculs",
        promptBm = "N bɛ feereli misɛn kɛ sugu la Bamakɔ. N bɛ se ka n ka wari maracogo ni tɔnɔ jate cogo di ?",
        promptFr = "Je fais du petit commerce au marché à Bamako. Comment bien gérer ma caisse en FCFA et calculer mon bénéfice ?"
    ),
    QuickTopic(
        key = TopicKey.LEARNING,
        labelBm = "Kalan & Dɔnniya",
        labelFr = "Apprendre",
        hintBm = "Bamanankan ↔ FR",
        hintFr = "Bambara ↔ Français",
        promptBm = "Bamanankan daɲɛ nɔgɔman 5 ni u bayɛlɛmacogo faransikan na fɔ n ye don o don kɔnɔ.",
        promptFr = "Apprends-moi 5 phrases utiles du quotidien en bambara avec leur traduction simple en français."
    )
)
