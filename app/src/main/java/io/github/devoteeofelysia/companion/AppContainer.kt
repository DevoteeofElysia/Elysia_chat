package io.github.devoteeofelysia.companion

import android.content.Context
import io.github.devoteeofelysia.companion.campus.AlertPolicyStore
import io.github.devoteeofelysia.companion.campus.CampusPrefs
import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import io.github.devoteeofelysia.companion.data.backup.BackupManager
import io.github.devoteeofelysia.companion.data.db.ElysiaDatabase
import io.github.devoteeofelysia.companion.data.memory.DiaryEngine
import io.github.devoteeofelysia.companion.data.memory.MemoryEngine
import io.github.devoteeofelysia.companion.data.memory.MemoryInjector
import io.github.devoteeofelysia.companion.data.memory.WindowManager
import io.github.devoteeofelysia.companion.data.remote.DeepSeekClient
import io.github.devoteeofelysia.companion.data.repo.ChatRepository
import io.github.devoteeofelysia.companion.data.secure.KeyVault
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.garden.GardenPrefs
import io.github.devoteeofelysia.companion.pet.PetStore
import io.github.devoteeofelysia.companion.study.StudyStore
import io.github.devoteeofelysia.companion.speech.ElysiaVoiceClient
import io.github.devoteeofelysia.companion.speech.MiniMaxVoiceClient
import io.github.devoteeofelysia.companion.speech.TtsSpeaker
import java.time.LocalDate
import kotlinx.coroutines.flow.first

class AppContainer(context: Context) {

    val context: Context = context.applicationContext
    private val appContext = this.context

    val db: ElysiaDatabase by lazy { ElysiaDatabase.build(appContext) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val petStore: PetStore by lazy { PetStore(appContext) }
    val studyStore: StudyStore by lazy { StudyStore(appContext) }
    val campusPrefs: CampusPrefs by lazy { CampusPrefs(appContext) }
    val alertPolicy: AlertPolicyStore by lazy { AlertPolicyStore(appContext) }
    val lifeGuardPrefs: LifeGuardPrefs by lazy { LifeGuardPrefs(appContext) }
    val gardenPrefs: GardenPrefs by lazy { GardenPrefs(appContext) }
    val keyVault: KeyVault by lazy { KeyVault(appContext) }
    val client: DeepSeekClient by lazy { DeepSeekClient { keyVault.load() } }
    val windowManager: WindowManager by lazy { WindowManager(db.summaryWindowDao()) }
    val chatRepository: ChatRepository by lazy {
        ChatRepository(db.sessionDao(), db.chatDao(), db.usageDao(), db.factDao(), windowManager)
    }
    val memoryInjector: MemoryInjector by lazy {
        MemoryInjector(
            factDao = db.factDao(),
            summaryDao = db.summaryDao(),
            ddlDao = db.ddlDao(),
            expenseDao = db.expenseDao(),
            lifeGuardPrefs = lifeGuardPrefs,
            specialDayDao = db.specialDayDao(),
            letterDao = db.letterDao(),
            gardenPrefs = gardenPrefs,
        )
    }
    val memoryEngine: MemoryEngine by lazy {
        MemoryEngine(
            client = client,
            chatDao = db.chatDao(),
            windowDao = db.summaryWindowDao(),
            summaryDao = db.summaryDao(),
            factDao = db.factDao(),
            modelProvider = { settings.model.first() },
            usageRecorder = { module, model, usage ->
                chatRepository.recordUsage(module, model, usage)
            },
        )
    }

    val diaryEngine: DiaryEngine by lazy {
        DiaryEngine(
            client = client,
            summaryDao = db.summaryDao(),
            diaryDao = db.emotionDiaryDao(),
            modelProvider = { settings.model.first() },
            usageRecorder = { module, model, usage ->
                chatRepository.recordUsage(module, model, usage)
            },
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(appContext, this)
    }

    val tts: TtsSpeaker by lazy { TtsSpeaker(appContext) }
    val voiceClient: ElysiaVoiceClient by lazy { ElysiaVoiceClient(appContext) }
    val miniMaxVoiceClient: MiniMaxVoiceClient by lazy {
        MiniMaxVoiceClient(appContext) { keyVault.loadMiniMaxKey() }
    }

    fun today(): String = LocalDate.now().toString()
}
