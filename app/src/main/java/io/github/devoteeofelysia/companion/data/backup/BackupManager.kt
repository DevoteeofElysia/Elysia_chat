package io.github.devoteeofelysia.companion.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.room.withTransaction
import io.github.devoteeofelysia.companion.AppContainer
import io.github.devoteeofelysia.companion.data.db.EmotionDiaryEntity
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.data.db.MemoryVectorEntity
import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.db.SummaryEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class BackupManager(
    private val context: Context,
    private val container: AppContainer,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    // ---------- 导出 ----------

    suspend fun export(uri: Uri, password: CharArray): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = collect()
            val jsonBytes = json.encodeToString(BackupPayload.serializer(), payload).toByteArray(Charsets.UTF_8)
            val zipBytes = zip(jsonBytes)
            val encrypted = BackupCrypto.encrypt(zipBytes, password)

            context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted) }
                ?: error("无法写入文件")

            payload.facts.size + payload.summaries.size + payload.diaries.size
        }
    }

    suspend fun collect(): BackupPayload = withContext(Dispatchers.IO) {
        val db = container.db
        BackupPayload(
            version = 1,
            exportedAt = System.currentTimeMillis(),
            facts = db.factDao().all().map {
                BackupFact(
                    id = it.id,
                    subject = it.subject,
                    predicate = it.predicate,
                    objectText = it.objectText,
                    confidence = it.confidence,
                    firstSeenAt = it.firstSeenAt,
                    lastConfirmedAt = it.lastConfirmedAt,
                    expiresAt = it.expiresAt,
                    status = it.status,
                    supersededBy = it.supersededBy,
                    sourceMessageId = it.sourceMessageId,
                    sourceSummaryId = it.sourceSummaryId,
                    notes = it.notes,
                )
            },
            summaries = db.summaryDao().all().map {
                BackupSummary(
                    id = it.id,
                    windowId = it.windowId,
                    windowStart = it.windowStart,
                    windowEnd = it.windowEnd,
                    summaryText = it.summaryText,
                    emotionTone = it.emotionTone,
                    relationDelta = it.relationDelta,
                    keyEventsJson = it.keyEventsJson,
                    sourceMessageCount = it.sourceMessageCount,
                    model = it.model,
                    tokenUsage = it.tokenUsage,
                    createdAt = it.createdAt,
                )
            },
            vectors = db.memoryVectorDao().all().map {
                BackupVector(
                    ownerType = it.ownerType,
                    ownerId = it.ownerId,
                    embeddingBase64 = Base64.encodeToString(it.embedding, Base64.NO_WRAP),
                    dim = it.dim,
                    model = it.model,
                    createdAt = it.createdAt,
                )
            },
            diaries = db.emotionDiaryDao().all().map {
                BackupDiary(
                    diaryDate = it.diaryDate,
                    entryType = it.entryType,
                    moodLabel = it.moodLabel,
                    moodIntensity = it.moodIntensity,
                    note = it.note,
                    tagsJson = it.tagsJson,
                    autoKey = it.autoKey,
                    sourceSummaryIdsJson = it.sourceSummaryIdsJson,
                    modelRawJson = it.modelRawJson,
                    confidence = it.confidence,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    userEdited = it.userEdited,
                )
            },
            reminders = db.reminderDao().all().map {
                BackupReminder(
                    title = it.title,
                    repeatType = it.repeatType,
                    weekdays = it.weekdays,
                    times = it.times,
                    onceDate = it.onceDate,
                    notify = it.notify,
                    ring = it.ring,
                    enabled = it.enabled,
                    createdAt = it.createdAt,
                )
            },
            settings = BackupSettings(
                model = container.settings.model.first(),
                dailyBudgetCny = container.settings.dailyBudgetCny.first(),
                notificationsEnabled = container.settings.notificationsEnabled.first(),
                dndStartHour = container.settings.dndStartHour.first(),
                dndEndHour = container.settings.dndEndHour.first(),
            ),
        )
    }

    // ---------- 恢复 ----------

    /**
     * 恢复前会先往应用私有目录写一份当前数据的加密快照，再覆盖。
     * 返回恢复的条数。
     */
    suspend fun restore(uri: Uri, password: CharArray): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val encrypted = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取文件")
            val zipBytes = BackupCrypto.decrypt(encrypted, password)
            val jsonBytes = unzip(zipBytes)
            val payload = json.decodeFromString(
                BackupPayload.serializer(),
                jsonBytes.toString(Charsets.UTF_8),
            )

            // 覆盖前快照
            runCatching {
                val snapshot = collect()
                val snapshotBytes = json.encodeToString(BackupPayload.serializer(), snapshot)
                    .toByteArray(Charsets.UTF_8)
                val file = File(context.filesDir, "pre-restore-${System.currentTimeMillis()}.elysia")
                file.writeBytes(BackupCrypto.encrypt(zip(snapshotBytes), password))
            }

            apply(payload)
            payload.facts.size + payload.summaries.size + payload.diaries.size
        }
    }

    private suspend fun apply(payload: BackupPayload) {
        val db = container.db
        val now = System.currentTimeMillis()

        db.withTransaction {
            db.factDao().clear()
            db.summaryDao().clear()
            db.memoryVectorDao().clear()
            db.emotionDiaryDao().clear()
            db.reminderDao().clear()

            db.factDao().insertAll(
                payload.facts.map {
                    FactEntity(
                        id = it.id,
                        subject = it.subject,
                        predicate = it.predicate,
                        objectText = it.objectText,
                        confidence = it.confidence,
                        firstSeenAt = it.firstSeenAt,
                        lastConfirmedAt = it.lastConfirmedAt,
                        expiresAt = it.expiresAt,
                        status = it.status,
                        supersededBy = it.supersededBy,
                        sourceMessageId = it.sourceMessageId,
                        sourceSummaryId = it.sourceSummaryId,
                        notes = it.notes,
                    )
                }
            )
            db.summaryDao().insertAll(
                payload.summaries.map {
                    SummaryEntity(
                        id = it.id,
                        windowId = it.windowId,
                        windowStart = it.windowStart,
                        windowEnd = it.windowEnd,
                        summaryText = it.summaryText,
                        emotionTone = it.emotionTone,
                        relationDelta = it.relationDelta,
                        keyEventsJson = it.keyEventsJson,
                        sourceMessageCount = it.sourceMessageCount,
                        model = it.model,
                        tokenUsage = it.tokenUsage,
                        createdAt = it.createdAt,
                    )
                }
            )
            db.memoryVectorDao().insertAll(
                payload.vectors.map {
                    MemoryVectorEntity(
                        ownerType = it.ownerType,
                        ownerId = it.ownerId,
                        embedding = Base64.decode(it.embeddingBase64, Base64.NO_WRAP),
                        dim = it.dim,
                        model = it.model,
                        createdAt = it.createdAt,
                    )
                }
            )
            db.emotionDiaryDao().insertAll(
                payload.diaries.map {
                    EmotionDiaryEntity(
                        diaryDate = it.diaryDate,
                        entryType = it.entryType,
                        moodLabel = it.moodLabel,
                        moodIntensity = it.moodIntensity,
                        note = it.note,
                        tagsJson = it.tagsJson,
                        autoKey = it.autoKey,
                        sourceSummaryIdsJson = it.sourceSummaryIdsJson,
                        modelRawJson = it.modelRawJson,
                        confidence = it.confidence,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        userEdited = it.userEdited,
                    )
                }
            )
            db.reminderDao().insertAll(
                payload.reminders.map {
                    ReminderEntity(
                        title = it.title,
                        repeatType = it.repeatType,
                        weekdays = it.weekdays,
                        times = it.times,
                        onceDate = it.onceDate,
                        notify = it.notify,
                        ring = it.ring,
                        enabled = it.enabled,
                        lastFiredAt = null,
                        createdAt = if (it.createdAt > 0) it.createdAt else now,
                    )
                }
            )
        }

        container.settings.setModel(payload.settings.model)
        container.settings.setDailyBudget(payload.settings.dailyBudgetCny)
        container.settings.setNotificationsEnabled(payload.settings.notificationsEnabled)
        container.settings.setDnd(payload.settings.dndStartHour, payload.settings.dndEndHour)
    }

    // ---------- zip ----------

    private fun zip(jsonBytes: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("payload.json"))
            zip.write(jsonBytes)
            zip.closeEntry()
        }
        return output.toByteArray()
    }

    private fun unzip(data: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(data)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (entry.name == "payload.json") return zip.readBytes()
                entry = zip.nextEntry
            }
        }
        error("备份文件里没有 payload.json")
    }
}
