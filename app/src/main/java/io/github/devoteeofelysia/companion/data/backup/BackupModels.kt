package io.github.devoteeofelysia.companion.data.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long = 0,
    val facts: List<BackupFact> = emptyList(),
    val summaries: List<BackupSummary> = emptyList(),
    val vectors: List<BackupVector> = emptyList(),
    val diaries: List<BackupDiary> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
)

@Serializable
data class BackupFact(
    val id: Long = 0,
    val subject: String = "",
    val predicate: String = "",
    val objectText: String = "",
    val confidence: Double = 0.0,
    val firstSeenAt: Long = 0,
    val lastConfirmedAt: Long = 0,
    val expiresAt: Long? = null,
    val status: String = "active",
    val supersededBy: Long? = null,
    val sourceMessageId: Long? = null,
    val sourceSummaryId: String? = null,
    val notes: String? = null,
)

@Serializable
data class BackupSummary(
    val id: String = "",
    val windowId: String = "",
    val windowStart: Long = 0,
    val windowEnd: Long = 0,
    val summaryText: String = "",
    val emotionTone: String = "",
    val relationDelta: String = "",
    val keyEventsJson: String = "[]",
    val sourceMessageCount: Int = 0,
    val model: String = "",
    val tokenUsage: Int = 0,
    val createdAt: Long = 0,
)

@Serializable
data class BackupVector(
    val ownerType: String = "",
    val ownerId: String = "",
    val embeddingBase64: String = "",
    val dim: Int = 0,
    val model: String = "",
    val createdAt: Long = 0,
)

@Serializable
data class BackupDiary(
    val diaryDate: String = "",
    val entryType: String = "manual",
    val moodLabel: String = "",
    val moodIntensity: Int = 3,
    val note: String = "",
    val tagsJson: String = "[]",
    val autoKey: String? = null,
    val sourceSummaryIdsJson: String = "[]",
    val modelRawJson: String? = null,
    val confidence: Double = 0.0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val userEdited: Boolean = false,
)

@Serializable
data class BackupReminder(
    val title: String = "",
    val repeatType: String = "daily",
    val weekdays: String = "",
    val times: String = "08:00",
    val onceDate: String? = null,
    val notify: Boolean = true,
    val ring: Boolean = false,
    val enabled: Boolean = true,
    val createdAt: Long = 0,
)

@Serializable
data class BackupSettings(
    val model: String = "deepseek-flash",
    val dailyBudgetCny: Double = 3.0,
    val notificationsEnabled: Boolean = true,
    val dndStartHour: Int = 23,
    val dndEndHour: Int = 6,
)
