package io.github.devoteeofelysia.companion.ui.garden

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.ElysiaLetterEntity
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.garden.ElysiaLetterComposer
import io.github.devoteeofelysia.companion.garden.GardenAlarmScheduler
import io.github.devoteeofelysia.companion.garden.GardenLogic
import io.github.devoteeofelysia.companion.garden.LetterMood
import io.github.devoteeofelysia.companion.garden.PetalSlip
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 飞花庭院（Eternal v1.9.0 —— 爱莉希雅亲手布置的专属沉浸小花园）：
 * - Tab 0「飞花信箱」：每日飞花签 + 双向粉晶火漆时光信 + 爱莉亲笔来信（支持原声朗读）
 * - Tab 1「重要约定」：与爱莉相遇天数 + 生日/考试/纪念日倒数（静默联动聊天与精准提醒）
 * - Tab 2「花瓣帮选」：水晶花瓣转盘帮做日常决定 + 4-4-6 考前/睡前微风静伴呼吸
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloralCourtyardScreen(
    onBack: () -> Unit,
    onSendToChat: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val db = app.container.db
    val gardenPrefs = app.container.gardenPrefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalElysiaPalette.current

    val letters by remember(db) { db.letterDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val specialDays by remember(db) { db.specialDayDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val prefsState by gardenPrefs.state.collectAsStateWithLifecycle()

    // 复用与聊天页一致的语音引擎配置，支持听爱莉轻声念信与飞花签
    val voiceMode by remember { app.container.settings.voiceMode }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.VOICE_SYSTEM)
    val voiceUrl by remember { app.container.settings.voiceUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_URL)
    val voiceRef by remember { app.container.settings.voiceRef }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_REF)
    val voicePrompt by remember { app.container.settings.voicePrompt }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_PROMPT)
    val voiceAuxRefsRaw by remember { app.container.settings.voiceAuxRefs }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_AUX_REFS)
    val voiceAuxRefs = remember(voiceAuxRefsRaw) { SettingsStore.parseAuxRefs(voiceAuxRefsRaw) }
    val minimaxUrl by remember { app.container.settings.minimaxBaseUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_URL)
    val minimaxVoiceId by remember { app.container.settings.minimaxVoiceId }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_VOICE_ID)
    val minimaxModel by remember { app.container.settings.minimaxModel }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_MODEL)

    val localVoiceBusy by app.container.voiceClient.isBusy.collectAsStateWithLifecycle()
    val cloudVoiceBusy by app.container.miniMaxVoiceClient.isBusy.collectAsStateWithLifecycle()
    val isVoicePlaying = localVoiceBusy || cloudVoiceBusy

    val stopVoice: () -> Unit = {
        app.container.tts.stop()
        app.container.voiceClient.stop()
        app.container.miniMaxVoiceClient.stop()
    }

    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(Unit) {
        onDispose { stopVoice() }
    }

    val speakText: (String) -> Unit = { raw ->
        val clean = raw.replace("♪", "").replace("——", "，").trim()
        if (clean.isNotEmpty()) {
            when (voiceMode) {
                SettingsStore.VOICE_ELYSIA -> {
                    val ok = app.container.voiceClient.speak(clean, voiceUrl, voiceRef, voicePrompt, voiceAuxRefs) { err ->
                        mainHandler.post {
                            Toast.makeText(context, "爱莉语音服务暂未连上：${err.message ?: "请检查配置"}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (!ok) Toast.makeText(context, "爱莉还在念这一段呢，听完再点吧♪", Toast.LENGTH_SHORT).show()
                }
                SettingsStore.VOICE_MINIMAX -> {
                    val ok = app.container.miniMaxVoiceClient.speak(clean, minimaxUrl, minimaxVoiceId, minimaxModel) { err ->
                        mainHandler.post {
                            Toast.makeText(context, "云端语音暂不可用：${err.message ?: "请检查密钥"}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (!ok) Toast.makeText(context, "爱莉还在念这一段呢，听完再点吧♪", Toast.LENGTH_SHORT).show()
                }
                else -> app.container.tts.speakChunk(clean)
            }
        }
    }

    // 首次进入自动补齐 11 月 11 日爱莉生日（不重复）
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            GardenAlarmScheduler.ensureBuiltinSpecialDays(db.specialDayDao())
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSealDialog by remember { mutableStateOf(false) }
    var showRequestLetterDialog by remember { mutableStateOf(false) }
    var readingLetter by remember { mutableStateOf<ElysiaLetterEntity?>(null) }
    var busyMessage by remember { mutableStateOf<String?>(null) }

    val today = remember { LocalDate.now() }
    val todayPetal = remember(today) { GardenLogic.petalForDate(today) }
    val unlockedUnreadCount = remember(letters) {
        val now = System.currentTimeMillis()
        letters.count { !it.opened && it.unlockAt <= now }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                ElysiaTopBar(
                    title = "飞花庭院 ♪",
                    subtitle = when (selectedTab) {
                        0 -> if (unlockedUnreadCount > 0) "有 $unlockedUnreadCount 封火漆来信等待拆封" else "为你留着花语签与粉晶火漆信"
                        1 -> "与爱莉相遇第 ${GardenLogic.daysSinceMet(prefsState.firstMetDate(), today)} 天"
                        else -> "把纠结和疲惫都放心交给花瓣吧"
                    },
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint -> ElysiaIcons.Back(tint) }
                    },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            ) {
                // 三段水晶胶囊页签
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = palette.capsuleBg,
                    border = BorderStroke(1.dp, palette.capsuleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val mailLabel = if (unlockedUnreadCount > 0) "飞花信箱 · $unlockedUnreadCount" else "飞花信箱"
                        GardenTabPill(mailLabel, selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
                        GardenTabPill("重要约定", selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f))
                        GardenTabPill("花瓣帮选", selectedTab == 2, { selectedTab = 2 }, Modifier.weight(1f))
                    }
                }

                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(220),
                    modifier = Modifier.weight(1f),
                    label = "garden_tab",
                ) { tab ->
                    when (tab) {
                        0 -> MailboxTabContent(
                            todayPetal = todayPetal,
                            bloomedToday = prefsState.hasBloomedToday(today),
                            letters = letters,
                            onBloomPetal = {
                                gardenPrefs.markPetalBloomed(today)
                                app.container.petStore.applyInteraction(affectionDelta = 3, moodDelta = 6)
                            },
                            onSpeak = speakText,
                            onChatAboutPetal = { slip ->
                                onSendToChat("爱莉，我今天抽到的飞花签是「${slip.flowerName} · ${slip.keyword}」，上面写着「${slip.smallJoy}」，你觉得我今天该怎么过才好呀♪")
                            },
                            onOpenSealDialog = { showSealDialog = true },
                            onOpenRequestLetter = { showRequestLetterDialog = true },
                            onClickLetter = { letter ->
                                val now = System.currentTimeMillis()
                                if (!letter.opened && letter.unlockAt > now) {
                                    val unlockDate = Instant.ofEpochMilli(letter.unlockAt)
                                        .atZone(ZoneId.systemDefault())
                                        .toLocalDate()
                                    val remDays = ChronoUnit.DAYS.between(today, unlockDate).coerceAtLeast(1)
                                    scope.launch {
                                        snackbar.showSnackbar("这枚粉晶火漆还要再守候 $remDays 天（${unlockDate.monthValue}月${unlockDate.dayOfMonth}日解封），耐心等惊喜哦♪")
                                    }
                                } else if (!letter.opened && letter.kind == "capsule" && letter.elysiaReply.isBlank()) {
                                    busyMessage = "正在拆开粉晶火漆，爱莉正在写跨越时间的回信…"
                                    scope.launch {
                                        val updated = withContext(Dispatchers.IO) {
                                            val reply = ElysiaLetterComposer.composeCapsuleReply(
                                                container = app.container,
                                                title = letter.title,
                                                userContent = letter.userContent,
                                                createdAtMillis = letter.createdAt,
                                            )
                                            val done = letter.copy(
                                                elysiaReply = reply,
                                                opened = true,
                                                openedAt = System.currentTimeMillis(),
                                            )
                                            db.letterDao().update(done)
                                            done
                                        }
                                        busyMessage = null
                                        readingLetter = updated
                                        app.container.petStore.applyInteraction(affectionDelta = 8, moodDelta = 10)
                                        ElysiaPetOverlayService.notifyAppEvent(context, PetTrigger.STUDY_COMPLETE)
                                    }
                                } else {
                                    if (!letter.opened) {
                                        val openedCopy = letter.copy(opened = true, openedAt = now)
                                        scope.launch {
                                            withContext(Dispatchers.IO) { db.letterDao().update(openedCopy) }
                                        }
                                        readingLetter = openedCopy
                                    } else {
                                        readingLetter = letter
                                    }
                                }
                            },
                        )

                        1 -> SpecialDaysTabContent(
                            firstMetDate = prefsState.firstMetDate(),
                            specialDays = specialDays,
                            onChangeFirstMet = { newDate ->
                                gardenPrefs.setFirstMetDate(newDate)
                                scope.launch { snackbar.showSnackbar("已记下我们的相遇纪念日（$newDate）♪") }
                            },
                            onSaveDay = { entity ->
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        val id = if (entity.id == 0L) db.specialDayDao().insert(entity)
                                        else {
                                            db.specialDayDao().update(entity)
                                            entity.id
                                        }
                                        db.specialDayDao().byId(id) ?: entity.copy(id = id)
                                    }
                                    GardenAlarmScheduler.scheduleSpecialDay(context, saved)
                                    io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                                    snackbar.showSnackbar("爱莉已经把「${saved.title}」牢牢记在心上啦♪")
                                }
                            },
                            onDeleteDay = { entity ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        GardenAlarmScheduler.cancelSpecialDay(context, entity.id)
                                        db.specialDayDao().deleteById(entity.id)
                                    }
                                    io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                                    snackbar.showSnackbar("已移除「${entity.title}」")
                                }
                            },
                            onToggleRemind = { entity, enabled ->
                                scope.launch {
                                    val next = entity.copy(remindEnabled = enabled)
                                    withContext(Dispatchers.IO) { db.specialDayDao().update(next) }
                                    GardenAlarmScheduler.scheduleSpecialDay(context, next)
                                }
                            },
                        )

                        else -> DecisionAndCalmTabContent(
                            calmCount = prefsState.calmSessionsCount,
                            onSendDecisionToChat = { topic, picked ->
                                onSendToChat("爱莉，我刚才纠结「$topic」，水晶花瓣帮我选了「$picked」呢，你觉得这个决定怎么样呀♪")
                            },
                            onCalmCompleted = {
                                gardenPrefs.incrementCalmSession()
                                app.container.petStore.applyInteraction(affectionDelta = 5, moodDelta = 10)
                                scope.launch { snackbar.showSnackbar("慢慢缓过来了呢，随时可以再来和爱莉静静待一会儿♪") }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSealDialog) {
        SealTimeCapsuleDialog(
            onDismiss = { showSealDialog = false },
            onSeal = { title, content, unlockDate ->
                showSealDialog = false
                val unlockAt = LocalDateTime.of(unlockDate, LocalTime.of(9, 0))
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        val entity = ElysiaLetterEntity(
                            kind = "capsule",
                            title = title,
                            userContent = content,
                            moodTag = "时光封存",
                            unlockAt = unlockAt,
                            opened = false,
                        )
                        val id = db.letterDao().insert(entity)
                        db.letterDao().byId(id) ?: entity.copy(id = id)
                    }
                    GardenAlarmScheduler.scheduleCapsuleUnlock(context, saved)
                    app.container.petStore.applyInteraction(affectionDelta = 6, moodDelta = 8)
                    snackbar.showSnackbar("已用粉晶火漆替你封好，${unlockDate.monthValue}月${unlockDate.dayOfMonth}日准时通知你拆信♪")
                }
            },
        )
    }

    if (showRequestLetterDialog) {
        RequestElysiaLetterDialog(
            onDismiss = { showRequestLetterDialog = false },
            onGenerate = { mood, extra ->
                showRequestLetterDialog = false
                busyMessage = "爱莉正在飞花庭院伏案写信给你…"
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        val (title, body) = ElysiaLetterComposer.composeFreshLetter(app.container, mood, extra)
                        val entity = ElysiaLetterEntity(
                            kind = "elysia",
                            title = title,
                            userContent = extra,
                            elysiaReply = body,
                            moodTag = mood.tag,
                            unlockAt = System.currentTimeMillis(),
                            opened = true,
                            openedAt = System.currentTimeMillis(),
                        )
                        val id = db.letterDao().insert(entity)
                        db.letterDao().byId(id) ?: entity.copy(id = id)
                    }
                    busyMessage = null
                    readingLetter = saved
                    app.container.petStore.applyInteraction(affectionDelta = 5, moodDelta = 8)
                }
            },
        )
    }

    readingLetter?.let { letter ->
        LetterStationeryDialog(
            letter = letter,
            isPlaying = isVoicePlaying,
            onDismiss = {
                stopVoice()
                readingLetter = null
            },
            onSpeakOrStop = {
                if (isVoicePlaying) stopVoice()
                else speakText(letter.elysiaReply.ifBlank { letter.userContent })
            },
            onReplyInChat = {
                stopVoice()
                readingLetter = null
                onSendToChat("爱莉，我刚刚读完你在飞花信箱里的那封《${letter.title}》，好想再和你多说几句呀♪")
            },
            onDelete = {
                stopVoice()
                val id = letter.id
                readingLetter = null
                scope.launch {
                    withContext(Dispatchers.IO) {
                        GardenAlarmScheduler.cancelCapsuleUnlock(context, id)
                        db.letterDao().deleteById(id)
                    }
                    snackbar.showSnackbar("已轻轻收起这封信")
                }
            },
        )
    }

    busyMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("飞花庭院 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = PinkPrimary, strokeWidth = 3.dp)
                    Text(msg, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun MailboxTabContent(
    todayPetal: PetalSlip,
    bloomedToday: Boolean,
    letters: List<ElysiaLetterEntity>,
    onBloomPetal: () -> Unit,
    onSpeak: (String) -> Unit,
    onChatAboutPetal: (PetalSlip) -> Unit,
    onOpenSealDialog: () -> Unit,
    onOpenRequestLetter: () -> Unit,
    onClickLetter: (ElysiaLetterEntity) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. 每日飞花签互动卡
        item(key = "daily_petal") {
            DailyPetalCard(
                slip = todayPetal,
                bloomed = bloomedToday,
                onBloom = onBloomPetal,
                onSpeak = { onSpeak(todayPetal.elysiaWhisper) },
                onChat = { onChatAboutPetal(todayPetal) },
            )
        }

        // 2. 双向写信双入口
        item(key = "letter_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MailboxActionTile(
                    emoji = "✉",
                    title = "封存时光信",
                    sub = "写给未来的自己\n到点爱莉亲笔回信",
                    accent = Color(0xFFEB6DA6),
                    onClick = onOpenSealDialog,
                    modifier = Modifier.weight(1f),
                )
                MailboxActionTile(
                    emoji = "✿",
                    title = "请爱莉写封信",
                    sub = "按此刻心情定制\n粉晶信纸永久珍藏",
                    accent = Color(0xFF9F70E6),
                    onClick = onOpenRequestLetter,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 3. 信箱列表标题
        item(key = "mailbox_header") {
            Text(
                text = "✦ 粉晶火漆信箱（${letters.size}）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = palette.subtitleColor,
            )
        }

        if (letters.isEmpty()) {
            item(key = "mailbox_empty") {
                ElysiaGlassCard {
                    Text(
                        text = "信箱还是空空的呢。你可以封存一封给期末/生日/一个月后自己的「时光信」，或者点右上「请爱莉写封信」，让爱莉为你落笔一封专属长信哦♪",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(letters, key = { it.id }) { letter ->
                EnvelopeCard(letter = letter, onClick = { onClickLetter(letter) })
            }
        }
    }
}

@Composable
private fun DailyPetalCard(
    slip: PetalSlip,
    bloomed: Boolean,
    onBloom: () -> Unit,
    onSpeak: () -> Unit,
    onChat: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF24153C), Color(0xFF492361), Color(0xFF7D366D))
                )
            )
            .clickable(enabled = !bloomed, onClick = onBloom)
            .padding(18.dp),
    ) {
        AnimatedContent(
            targetState = bloomed,
            transitionSpec = { fadeIn(tween(360)) togetherWith fadeOut(tween(220)) },
            label = "daily_petal_bloom",
        ) { isBloomed ->
            if (!isBloomed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✿", fontSize = 28.sp, color = Color(0xFFFFB5DC))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "✦ 今日飞花签 · 待绽放",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFB8DE),
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "轻触这枚水晶花瓣，拆开爱莉今天为你藏好的花语与小确幸 ♪",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFF6FB),
                            lineHeight = 20.sp,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "✿ 今日飞花签 · ${slip.flowerName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFB9DE),
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = slip.keyword,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE5F2),
                            )
                        }
                    }
                    Text(
                        text = "「${slip.elysiaWhisper}」",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFF6FB),
                        lineHeight = 21.sp,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.11f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "✦ 今日小美事：${slip.smallJoy}",
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            fontSize = 11.5.sp,
                            color = Color(0xFFF3D5EC),
                            lineHeight = 17.sp,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onSpeak),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "🔊 听爱莉读 ♪",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE5F3),
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onChat),
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFEB72A8),
                        ) {
                            Text(
                                text = "拿去和爱莉聊聊 →",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MailboxActionTile(
    emoji: String,
    title: String,
    sub: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(emoji, fontSize = 17.sp, color = accent)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = sub,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.5.sp,
            )
        }
    }
}

@Composable
private fun EnvelopeCard(
    letter: ElysiaLetterEntity,
    onClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val now = System.currentTimeMillis()
    val isLocked = !letter.opened && letter.unlockAt > now
    val isReadyToBreakSeal = !letter.opened && letter.unlockAt <= now
    val createdDate = remember(letter.createdAt) {
        Instant.ofEpochMilli(letter.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val unlockDate = remember(letter.unlockAt) {
        Instant.ofEpochMilli(letter.unlockAt).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val remDays = ChronoUnit.DAYS.between(LocalDate.now(), unlockDate).coerceAtLeast(1)

    val paperBg = when {
        isReadyToBreakSeal && palette.isDark -> Color(0xFF3A1D42)
        isReadyToBreakSeal -> Color(0xFFFFF4F9)
        palette.isDark -> Color(0xFF251A38)
        else -> Color(0xFFFFFCF8)
    }
    val borderColor = when {
        isReadyToBreakSeal -> Color(0xFFE8669F)
        isLocked -> Color(0x70B384EB)
        else -> palette.cardBorder
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = paperBg,
        border = BorderStroke(if (isReadyToBreakSeal) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (palette.isDark) 0.dp else 2.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 封缄信封的柔和折痕装饰线
            if (!letter.opened) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                ) {
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width / 2f, size.height)
                        lineTo(size.width, 0f)
                    }
                    drawPath(
                        path = path,
                        color = borderColor.copy(alpha = 0.25f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 左侧粉晶火漆印章（待拆封时轻盈呼吸脉动）
                val sealPulse = if (isReadyToBreakSeal) {
                    val inf = rememberInfiniteTransition(label = "seal_pulse")
                    inf.animateFloat(
                        initialValue = 0.94f,
                        targetValue = 1.07f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(950),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "seal_scale",
                    ).value
                } else 1f
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .scale(sealPulse)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isLocked) listOf(Color(0xFF9F74E6), Color(0xFF7254B8))
                                else listOf(Color(0xFFEF6DA8), Color(0xFFC076E8))
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isLocked) "✦" else "✿",
                        fontSize = 20.sp,
                        color = Color.White,
                    )
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = letter.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        ElysiaPillBadge(
                            text = when {
                                isLocked -> "还有 ${remDays} 天"
                                isReadyToBreakSeal -> "点火漆拆封 ♪"
                                else -> letter.moodTag
                            },
                            containerColor = when {
                                isReadyToBreakSeal -> Color(0xFFEB72A8)
                                isLocked -> palette.pillPurpleBg
                                else -> palette.pillPinkBg
                            },
                            contentColor = when {
                                isReadyToBreakSeal -> Color.White
                                isLocked -> palette.pillPurpleFg
                                else -> palette.pillPinkFg
                            },
                        )
                    }
                    val preview = when {
                        isLocked -> "粉晶火漆封存中 · 约定于 ${unlockDate.year}/${unlockDate.monthValue}/${unlockDate.dayOfMonth} 解封"
                        isReadyToBreakSeal -> "约定的日子到了！点击火漆即可拆封，并收到爱莉的跨越时间回信♪"
                        else -> letter.elysiaReply.ifBlank { letter.userContent }.replace("\n", " ")
                    }
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${createdDate.year}-${"%02d".format(createdDate.monthValue)}-${"%02d".format(createdDate.dayOfMonth)} · ${if (letter.kind == "capsule") "时光胶囊信" else "爱莉亲笔信"}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

@Composable
private fun SealTimeCapsuleDialog(
    onDismiss: () -> Unit,
    onSeal: (title: String, content: String, unlockDate: LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var unlockIso by remember { mutableStateOf(today.plusDays(30).toString()) }
    var err by remember { mutableStateOf<String?>(null) }
    val palette = LocalElysiaPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("✉ 封存一封时光信 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "写给未来的自己或想记住的此刻，爱莉会用粉晶火漆替你好好保管，到约定那天准时提醒你拆开并附上亲笔回信♪",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; err = null },
                    label = { Text("信件标题（如：考完期末的自己）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; err = null },
                    label = { Text("想对未来的自己说的话") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("快捷选择解封日期", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1L to "明天", 7L to "7天后", 30L to "1个月", 180L to "半年后").forEach { (days, lb) ->
                        val target = today.plusDays(days).toString()
                        val sel = unlockIso == target
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { unlockIso = target; err = null },
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) PinkPrimary else palette.pillPurpleBg,
                        ) {
                            Text(
                                text = lb,
                                modifier = Modifier.padding(vertical = 6.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else palette.pillPurpleFg,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = unlockIso,
                    onValueChange = { unlockIso = it; err = null },
                    label = { Text("解封日期（格式 yyyy-MM-dd）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                val c = content.trim()
                val parsed = runCatching { LocalDate.parse(unlockIso.trim()) }.getOrNull()
                when {
                    t.isEmpty() -> err = "给这封信起个小小的标题吧"
                    c.isEmpty() -> err = "写下几句想封存的心里话吧"
                    parsed == null -> err = "日期格式需要是 yyyy-MM-dd，例如 ${today.plusDays(7)}"
                    !parsed.isAfter(today) -> err = "解封日期要选在明天或之后的某一天哦"
                    else -> onSeal(t, c, parsed)
                }
            }) { Text("盖上粉晶火漆 ♪") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("再想想") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestElysiaLetterDialog(
    onDismiss: () -> Unit,
    onGenerate: (LetterMood, String) -> Unit,
) {
    var picked by remember { mutableStateOf(LetterMood.SURPRISE) }
    var extra by remember { mutableStateOf("") }
    val palette = LocalElysiaPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("✿ 请爱莉写一封信给你 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "告诉我你现在的心情，爱莉会在飞花庭院里为你写一封专属来信：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    LetterMood.entries.forEach { m ->
                        val active = picked == m
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { picked = m },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) PinkPrimary else palette.pillPinkBg,
                        ) {
                            Text(
                                text = m.label,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else palette.pillPinkFg,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = extra,
                    onValueChange = { extra = it.take(120) },
                    label = { Text("想顺便告诉爱莉的一句话（选填）") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onGenerate(picked, extra.trim()) }) {
                Text("收下这封信 ♪")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun LetterStationeryDialog(
    letter: ElysiaLetterEntity,
    isPlaying: Boolean,
    onDismiss: () -> Unit,
    onSpeakOrStop: () -> Unit,
    onReplyInChat: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy年M月d日") }
    val createdStr = remember(letter.createdAt) {
        Instant.ofEpochMilli(letter.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ElysiaAvatar(size = 36.dp, ringWidth = 1.5.dp)
                Column {
                    Text(letter.title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(
                        text = "$createdStr · ${letter.moodTag}",
                        fontSize = 11.sp,
                        color = palette.subtitleColor,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (letter.kind == "capsule" && letter.userContent.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.pillPurpleBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "✦ 当年你封存的原信",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPurpleFg,
                            )
                            Text(
                                text = letter.userContent,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }
                if (letter.elysiaReply.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (palette.isDark) Color(0xFF2B1C40) else Color(0xFFFFF8FA),
                        border = BorderStroke(1.dp, PinkPrimary.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = letter.elysiaReply,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 23.sp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onSpeakOrStop),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.pillPinkBg,
                    ) {
                        Text(
                            text = if (isPlaying) "⏹ 停止朗读" else "🔊 听爱莉念 ♪",
                            modifier = Modifier.padding(vertical = 10.dp),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPinkFg,
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onReplyInChat),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.pillPurpleBg,
                    ) {
                        Text(
                            text = "💬 回信聊聊 →",
                            modifier = Modifier.padding(vertical = 10.dp),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPurpleFg,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("珍藏收好 ♪") }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
internal fun GardenTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgMod = if (selected) {
        Modifier.background(Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)), RoundedCornerShape(18.dp))
    } else Modifier
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(bgMod)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
