package io.github.devoteeofelysia.companion.ui.chat

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.campus.ExpenseParser
import io.github.devoteeofelysia.companion.campus.PhotoOcrHelper
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.db.ChatSessionEntity
import io.github.devoteeofelysia.companion.data.db.FlashcardEntity
import io.github.devoteeofelysia.companion.data.repo.ChatRepository
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.speech.ElysiaVoiceClient
import io.github.devoteeofelysia.companion.ui.theme.CrystalBlue
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import io.github.devoteeofelysia.companion.ui.theme.PinkSoft
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onOpenDrawer: () -> Unit = {},
    onOpenGarden: () -> Unit = {},
    listState: LazyListState,
    initialDraft: String? = null,
    onDraftConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(app.container))
    val state by viewModel.ui.collectAsStateWithLifecycle()

    LaunchedEffect(initialDraft) {
        if (!initialDraft.isNullOrBlank()) {
            viewModel.onInputChange(initialDraft)
            onDraftConsumed()
        }
    }

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val tts = app.container.tts
    val voiceClient = app.container.voiceClient
    val miniMaxClient = app.container.miniMaxVoiceClient
    val ttsEnabled by remember { app.container.settings.ttsEnabled }
        .collectAsStateWithLifecycle(initialValue = false)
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

    val localBusy by voiceClient.isBusy.collectAsStateWithLifecycle()
    val cloudBusy by miniMaxClient.isBusy.collectAsStateWithLifecycle()
    val voiceBusy = localBusy || cloudBusy
    var pendingVoiceId by remember { mutableStateOf(0L) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val speak: (String, Long) -> Unit = { text, _ ->
        val chunk = text.trim()
        if (chunk.isNotEmpty()) {
            when (voiceMode) {
                SettingsStore.VOICE_ELYSIA -> {
                    val accepted = voiceClient.speak(chunk, voiceUrl, voiceRef, voicePrompt, voiceAuxRefs) { error ->
                        mainHandler.post {
                            viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                        }
                    }
                    if (!accepted) {
                        Toast.makeText(context, "爱莉还在念这一遍呢，听完再点吧♪", Toast.LENGTH_SHORT).show()
                    }
                }
                SettingsStore.VOICE_MINIMAX -> {
                    val accepted = miniMaxClient.speak(chunk, minimaxUrl, minimaxVoiceId, minimaxModel) { error ->
                        mainHandler.post {
                            viewModel.setError("MiniMax 云端语音失败：${error.message ?: "未知错误"}")
                        }
                    }
                    if (!accepted) {
                        Toast.makeText(context, "爱莉还在念这一遍呢，听完再点吧♪", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> tts.speakChunk(chunk)
            }
        }
    }
    val pendingGreeting by remember { app.container.settings.pendingGreeting }
        .collectAsStateWithLifecycle(initialValue = null)
    val allLetters by remember(app.container.db) { app.container.db.letterDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val readyCapsule = remember(allLetters) {
        val now = System.currentTimeMillis()
        allLetters.firstOrNull { !it.opened && it.unlockAt <= now }
    }
    var showKeyDialog by remember { mutableStateOf(false) }
    var selectCopyText by remember { mutableStateOf<String?>(null) }
    var showSessionMenu by remember { mutableStateOf(false) }
    var showSessionList by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showPhotoOcr by remember { mutableStateOf(false) }
    var savedFlashcardMsgIds by remember { mutableStateOf(setOf<Long>()) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    var spokenMessageId by remember { mutableStateOf<Long?>(null) }
    var ttsStreamId by remember { mutableStateOf(0L) }
    var ttsSegmentCount by remember { mutableStateOf(0) }
    var ttsEndedId by remember { mutableStateOf(0L) }
    val lastMessage = state.messages.lastOrNull()

    // 切换或新开聊天窗口时重置朗读游标并停掉前一个窗口的语音，防止误读历史消息
    LaunchedEffect(state.activeSessionId) {
        tts.stop()
        voiceClient.stop()
        miniMaxClient.stop()
        pendingVoiceId = 0L
        spokenMessageId = null
        ttsStreamId = 0L
        ttsSegmentCount = 0
        ttsEndedId = 0L
    }

    // 边生成边合成：本地模式拼整段播，MiniMax 云端模式并发预合成、首句一到立刻秒播
    LaunchedEffect(lastMessage?.id, lastMessage?.content?.length, lastMessage?.status, ttsEnabled) {
        val message = lastMessage ?: return@LaunchedEffect
        if (!ttsEnabled || message.role != "assistant") return@LaunchedEffect

        if (spokenMessageId == null) {
            spokenMessageId = message.id
            // 仅当进入页面时已存在历史完成消息才跳过朗读；若是首条正在流式生成的新回复则照常朗读
            if (message.status != "streaming") {
                ttsStreamId = message.id
                pendingVoiceId = 0L
                return@LaunchedEffect
            }
        }

        if (message.id != ttsStreamId) {
            ttsStreamId = message.id
            ttsSegmentCount = 0
            // 本地与云端爱莉音色均在首句语音就绪瞬间再显示文字
            val isElysiaVoice = voiceMode == SettingsStore.VOICE_ELYSIA || voiceMode == SettingsStore.VOICE_MINIMAX
            pendingVoiceId = if (isElysiaVoice && ttsEnabled) message.id else 0L
            when (voiceMode) {
                SettingsStore.VOICE_ELYSIA -> voiceClient.beginSession(message.id)
                SettingsStore.VOICE_MINIMAX -> miniMaxClient.beginSession(
                    session = message.id,
                    onFirstReady = { mainHandler.post { pendingVoiceId = 0L } },
                    onError = { error ->
                        mainHandler.post {
                            pendingVoiceId = 0L
                            viewModel.setError("MiniMax 云端语音失败：${error.message ?: "未知错误"}")
                        }
                    },
                )
            }
        }

        if (message.status == "error" || message.status == "interrupted") {
            pendingVoiceId = 0L
        }

        val sentences = splitForSpeech(message.content, message.status == "done")

        when (voiceMode) {
            SettingsStore.VOICE_ELYSIA -> {
                for (index in ttsSegmentCount until sentences.size) {
                    val (segText, pauseMs) = sentences[index]
                    voiceClient.addSegment(
                        message.id,
                        segText,
                        voiceUrl,
                        voiceRef,
                        voicePrompt,
                        voiceAuxRefs,
                        pauseAfterMs = pauseMs,
                    )
                }
                if (sentences.size > ttsSegmentCount) ttsSegmentCount = sentences.size

                if (message.status == "done" && ttsEndedId != message.id) {
                    ttsEndedId = message.id
                    voiceClient.endSession(
                        session = message.id,
                        onReady = { mainHandler.post { pendingVoiceId = 0L } },
                        onError = { error ->
                            mainHandler.post {
                                pendingVoiceId = 0L
                                viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                            }
                        },
                        fullTextForCache = message.content,
                        baseUrl = voiceUrl,
                        refPath = voiceRef,
                        promptText = voicePrompt,
                        auxRefPaths = voiceAuxRefs,
                    )
                }
            }

            SettingsStore.VOICE_MINIMAX -> {
                for (index in ttsSegmentCount until sentences.size) {
                    val (segText, _) = sentences[index]
                    miniMaxClient.addSegment(message.id, segText, minimaxUrl, minimaxVoiceId, minimaxModel)
                }
                if (sentences.size > ttsSegmentCount) ttsSegmentCount = sentences.size

                if (message.status == "done" && ttsEndedId != message.id) {
                    ttsEndedId = message.id
                    miniMaxClient.endSession(
                        session = message.id,
                        fullTextForCache = message.content,
                        voiceId = minimaxVoiceId,
                        model = minimaxModel,
                    )
                }
            }

            else -> if (message.status == "done" && ttsEndedId != message.id) {
                ttsEndedId = message.id
                sentences.forEach { (segText, _) -> tts.speakChunk(segText) }
                pendingVoiceId = 0L
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            voiceClient.stop()
            miniMaxClient.stop()
        }
    }

    LaunchedEffect(state.hasKey) {
        if (!state.hasKey) showKeyDialog = true
    }

    val palette = LocalElysiaPalette.current
    val activeSessionTitle = state.sessions
        .firstOrNull { it.id == state.activeSessionId }
        ?.title
        ?.takeIf { state.sessions.size > 1 }
    val isCloudOrLocalElysia = voiceMode == SettingsStore.VOICE_ELYSIA || voiceMode == SettingsStore.VOICE_MINIMAX
    val topSubtitle = when {
        state.streaming && isCloudOrLocalElysia && ttsEnabled -> "正在编织回复与语音♪"
        state.streaming -> "爱莉正在思考回复…♪"
        activeSessionTitle != null && ttsEnabled && voiceMode == SettingsStore.VOICE_MINIMAX ->
            "$activeSessionTitle · 云端语音已开"
        activeSessionTitle != null && ttsEnabled && voiceMode == SettingsStore.VOICE_ELYSIA ->
            "$activeSessionTitle · 爱莉音色已开启"
        activeSessionTitle != null -> "$activeSessionTitle · 在线陪伴♪"
        palette.isDark && ttsEnabled -> "星海下的真我 · 语音已开启♪"
        palette.isDark -> "星海下的真我 · 在线陪伴♪"
        ttsEnabled && voiceMode == SettingsStore.VOICE_MINIMAX -> "粉色妖精小姐 · MiniMax 云端语音♪"
        ttsEnabled && voiceMode == SettingsStore.VOICE_ELYSIA -> "粉色妖精小姐 · 爱莉音色已开启♪"
        ttsEnabled -> "粉色妖精小姐 · 语音朗读中♪"
        else -> "粉色妖精小姐 · 在线陪伴♪"
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "爱莉希雅 ♪",
                    leading = {
                        ElysiaIconChip(onClick = onOpenDrawer) { tint ->
                            ElysiaIcons.Menu(tint = tint)
                        }
                    },
                    centerContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            ElysiaAvatar(size = 36.dp, showOnlineDot = true)
                            Column {
                                Text(
                                    text = "爱莉希雅 ♪",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                                Text(
                                    text = topSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ElysiaIconChip(
                                highlighted = ttsEnabled,
                                onClick = {
                                    val next = !ttsEnabled
                                    scope.launch { app.container.settings.setTtsEnabled(next) }
                                    if (!next) {
                                        tts.stop()
                                        voiceClient.stop()
                                        miniMaxClient.stop()
                                        pendingVoiceId = 0L
                                    }
                                },
                            ) { tint ->
                                ElysiaIcons.Speaker(enabled = ttsEnabled, tint = tint)
                            }
                            ElysiaIconChip(
                                onClick = { showSessionMenu = true },
                            ) { tint ->
                                ElysiaIcons.More(tint = tint)
                            }
                        }
                    },
                )
            },
            bottomBar = {
                // 严守：输入栏外层使用 navigationBars.union(ime)，防止软键盘弹出白屏
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                ) {
                    state.latestExpense?.let { receipt ->
                        ChatExpenseTicketBanner(
                            receipt = receipt,
                            onUndo = {
                                viewModel.undoLatestExpense()
                                Toast.makeText(context, "已撤销这笔随手记账♪", Toast.LENGTH_SHORT).show()
                            },
                            onDismiss = viewModel::dismissExpenseReceipt,
                        )
                    }
                    ChatInputBar(
                        state = state,
                        viewModel = viewModel,
                        onOpenPhotoOcr = { showPhotoOcr = true },
                    )
                }
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
            ) {
                state.error?.let { message ->
                    ErrorBanner(message = message, onDismiss = viewModel::dismissError)
                }
                readyCapsule?.let { capsule ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenGarden),
                        color = if (palette.isDark) Color(0xFF331D46) else Color(0xFFFFF3F9),
                        border = BorderStroke(1.dp, PinkPrimary.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("✿", fontSize = 15.sp, color = PinkPrimary)
                            Text(
                                text = "飞花信箱里的《${capsule.title}》到约定日啦，点这里去拆粉晶火漆♪",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("拆封 →", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = PinkPrimary)
                        }
                    }
                }
                pendingGreeting?.let { greeting ->
                    Surface(
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "爱莉希雅给你留了句话：$greeting",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            TextButton(onClick = {
                                scope.launch { app.container.settings.setPendingGreeting(null) }
                            }) { Text("知道了") }
                        }
                    }
                }
                if (state.messages.isEmpty()) {
                    EmptyChatState(
                        onQuickPrompt = { prompt ->
                            viewModel.onInputChange(prompt)
                            if (state.hasKey) {
                                viewModel.send()
                            } else {
                                showKeyDialog = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    MessageList(
                        state = state,
                        listState = listState,
                        voiceWaiting = ttsEnabled && voiceMode == SettingsStore.VOICE_ELYSIA,
                        voiceBusy = voiceBusy,
                        savedFlashcardMsgIds = savedFlashcardMsgIds,
                        onCopy = {
                            clipboard.setText(AnnotatedString(it))
                            Toast.makeText(context, "收进剪贴板啦♪", Toast.LENGTH_SHORT).show()
                        },
                        onSelectCopy = { selectCopyText = it },
                        onSpeak = { text, id -> speak(text, id) },
                        onSaveFlashcard = { msgId, front, back ->
                            scope.launch {
                                val nextReview = System.currentTimeMillis() + 86_400_000L
                                app.container.db.flashcardDao().insert(
                                    FlashcardEntity(
                                        front = front.take(300),
                                        back = back.take(1200),
                                        tag = "拍题复习卡",
                                        nextReviewAt = nextReview,
                                    )
                                )
                                savedFlashcardMsgIds = savedFlashcardMsgIds + msgId
                                app.container.petStore.applyInteraction(affectionDelta = 5, moodDelta = 6)
                                Toast.makeText(context, "已收入爱莉的复习闪卡，明天抽考你哦♪", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onAskAnotherWay = {
                            if (!state.streaming && state.hasKey) {
                                viewModel.onInputChange("爱莉，这道题能换一种更简便的解法再给我讲一遍吗？♪")
                                viewModel.send()
                            }
                        },
                        hiddenId = pendingVoiceId,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    selectCopyText?.let { rawText ->
        ElysiaSelectCopyDialog(
            text = rawText,
            onCopyAll = {
                clipboard.setText(AnnotatedString(rawText))
                Toast.makeText(context, "整段话都收进剪贴板啦♪", Toast.LENGTH_SHORT).show()
                selectCopyText = null
            },
            onDismiss = { selectCopyText = null },
        )
    }

    if (showSessionMenu) {
        ElysiaSessionManagerDialog(
            sessionCount = state.sessions.size.coerceAtLeast(1),
            hasMessages = state.messages.isNotEmpty(),
            onNewSession = {
                showSessionMenu = false
                viewModel.createNewSession {
                    Toast.makeText(context, "翻开新的一页啦♪ 想聊点什么呢？", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenSessionList = {
                showSessionMenu = false
                showSessionList = true
            },
            onRequestClear = {
                showSessionMenu = false
                showClearConfirm = true
            },
            onDismiss = { showSessionMenu = false },
        )
    }

    if (showSessionList) {
        ElysiaSessionListDialog(
            sessions = state.sessions,
            activeSessionId = state.activeSessionId,
            onSelect = { sid ->
                showSessionList = false
                viewModel.switchSession(sid)
            },
            onDelete = { sid ->
                viewModel.deleteSession(sid)
                Toast.makeText(context, "已把这一页轻轻收起啦♪", Toast.LENGTH_SHORT).show()
            },
            onNewSession = {
                showSessionList = false
                viewModel.createNewSession {
                    Toast.makeText(context, "翻开新的一页啦♪ 想聊点什么呢？", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showSessionList = false },
        )
    }

    if (showClearConfirm) {
        ElysiaClearChatDialog(
            onConfirm = {
                showClearConfirm = false
                tts.stop()
                voiceClient.stop()
                pendingVoiceId = 0L
                spokenMessageId = null
                ttsStreamId = 0L
                ttsSegmentCount = 0
                ttsEndedId = 0L
                viewModel.clearCurrentSession {
                    Toast.makeText(context, "这一页已经轻轻拂去啦♪", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showClearConfirm = false },
        )
    }

    if (showPhotoOcr) {
        PhotoOcrDialog(
            onSend = { composed ->
                showPhotoOcr = false
                if (state.hasKey) {
                    viewModel.onInputChange(composed)
                    viewModel.send()
                } else {
                    viewModel.onInputChange(composed)
                    showKeyDialog = true
                }
            },
            onDismiss = { showPhotoOcr = false },
        )
    }

    if (showKeyDialog) {
        ApiKeyDialog(
            hasKey = state.hasKey,
            testing = testing,
            testMessage = testMessage,
            onDismiss = {
                showKeyDialog = false
                testMessage = null
            },
            onSave = { key ->
                viewModel.saveKey(key)
                testMessage = null
                showKeyDialog = false
            },
            onTest = { key ->
                viewModel.saveKey(key)
                testing = true
                testMessage = null
                scope.launch {
                    val result = app.container.client.testConnection(state.model)
                    testing = false
                    testMessage = result.fold(
                        onSuccess = { "连接成功♪" },
                        onFailure = { it.message ?: "连接失败" },
                    )
                }
            },
        )
    }
}

@Composable
private fun ChatExpenseTicketBanner(
    receipt: ChatExpenseReceipt,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (palette.isDark) Color(0xFF2B1D3F) else Color(0xFFFFFDF9),
        border = BorderStroke(1.2.dp, Color(0x5CE676A8)),
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            if (palette.isDark) listOf(Color(0xFF472349), Color(0xFF342252))
                            else listOf(Color(0x66FFDEEE), Color(0x55E2D6FC))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "✿ 爱莉随手记账 · 自动入账",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (palette.isDark) Color(0xFFFFCFE4) else Color(0xFF7B2B65),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "撤销",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable(onClick = onUndo),
                    )
                    Text(
                        text = "收起",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.subtitleColor,
                        modifier = Modifier.clickable(onClick = onDismiss),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${ExpenseParser.categoryIcon(receipt.category)} ${receipt.category} · ${receipt.note}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "本月已花 ¥%.1f / ¥%.0f · 日均余粮 ¥%.1f/天".format(
                            receipt.monthSpent, receipt.monthBudget, receipt.dailyAllowance
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1F8765),
                    )
                }
                Text(
                    text = "−¥%.1f".format(receipt.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFC6336B),
                )
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    state: ChatUiState,
    viewModel: ChatViewModel,
    onOpenPhotoOcr: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val last = state.messages.lastOrNull()
    val canRetry = !state.streaming && last?.role == "assistant" &&
        (last.status == "error" || last.status == "interrupted")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (canRetry) {
            TextButton(
                onClick = viewModel::retry,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            ) {
                Text("重试上一条♪")
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(26.dp),
                    ambientColor = PinkPrimary.copy(alpha = 0.22f),
                    spotColor = IrisPurple.copy(alpha = 0.20f),
                ),
            shape = RoundedCornerShape(26.dp),
            color = palette.capsuleBg,
            border = BorderStroke(1.2.dp, palette.capsuleBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 拍题 / 拍板书离线 OCR 快捷入口
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    PinkPrimary.copy(alpha = 0.18f),
                                    IrisPurple.copy(alpha = 0.18f),
                                )
                            )
                        )
                        .border(1.dp, PinkPrimary.copy(alpha = 0.30f), CircleShape)
                        .clickable(enabled = !state.streaming, onClick = onOpenPhotoOcr),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "📷", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.input.isEmpty()) {
                        Text(
                            text = "和粉色妖精小姐说点什么…♪",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                    BasicTextField(
                        value = state.input,
                        onValueChange = viewModel::onInputChange,
                        enabled = !state.streaming,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.width(8.dp))

                if (state.streaming) {
                    FilledTonalButton(
                        onClick = viewModel::stop,
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Text("停止", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    val canSend = state.input.isNotBlank() && state.hasKey
                    val orbBrush = if (canSend) {
                        Brush.linearGradient(listOf(PinkPrimary, IrisPurple))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.42f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.34f),
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(orbBrush)
                            .clickable(enabled = canSend, onClick = viewModel::send),
                        contentAlignment = Alignment.Center,
                    ) {
                        ElysiaIcons.Sparkle(tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageList(
    state: ChatUiState,
    listState: LazyListState,
    voiceWaiting: Boolean,
    voiceBusy: Boolean,
    savedFlashcardMsgIds: Set<Long>,
    onCopy: (String) -> Unit,
    onSelectCopy: (String) -> Unit,
    onSpeak: (String, Long) -> Unit,
    onSaveFlashcard: (Long, String, String) -> Unit,
    onAskAnotherWay: () -> Unit,
    hiddenId: Long,
    modifier: Modifier = Modifier,
) {
    val bubbles = remember(state.messages, hiddenId) { buildBubbles(state.messages, hiddenId) }
    var initialized by remember { mutableStateOf(false) }

    // 键盘弹出时把列表顶到最后一条，像微信那样跟着键盘走
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    LaunchedEffect(imeBottom) {
        if (imeBottom > 0 && bubbles.isNotEmpty()) {
            listState.animateScrollToItem(bubbles.lastIndex)
        }
    }

    LaunchedEffect(bubbles.size, bubbles.lastOrNull()?.text?.length) {
        if (bubbles.isEmpty()) return@LaunchedEffect
        val last = bubbles.lastIndex
        val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        if (!initialized) {
            initialized = true
            // 从别的页面回来时保留原来的位置，只有真在顶部才需要定位到底部
            if (atTop) listState.scrollToItem(last)
        } else {
            listState.animateScrollToItem(last)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(count = bubbles.size, key = { bubbles[it].key }) { index ->
            val b = bubbles[index]
            BubbleRow(
                bubble = b,
                voiceWaiting = voiceWaiting,
                voiceBusy = voiceBusy,
                flashcardSaved = b.messageId in savedFlashcardMsgIds,
                onCopy = onCopy,
                onSelectCopy = onSelectCopy,
                onSpeak = onSpeak,
                onSaveFlashcard = { front, back -> onSaveFlashcard(b.messageId, front, back) },
                onAskAnotherWay = onAskAnotherWay,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BubbleRow(
    bubble: Bubble,
    voiceWaiting: Boolean,
    voiceBusy: Boolean,
    flashcardSaved: Boolean,
    onCopy: (String) -> Unit,
    onSelectCopy: (String) -> Unit,
    onSpeak: (String, Long) -> Unit,
    onSaveFlashcard: (String, String) -> Unit,
    onAskAnotherWay: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val text = bubble.text
    val longPress = {
        if (!text.isNullOrBlank()) menu = true
    }

    Box {
        if (bubble.isUser) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                UserMessageBubble(bubble = bubble, onLongClick = longPress)
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.Top,
                ) {
                    ElysiaAvatar(size = 34.dp, ringWidth = 1.8.dp)
                    Spacer(Modifier.width(8.dp))

                    if (bubble.sticker != null) {
                        Image(
                            painter = painterResource(bubble.sticker),
                            contentDescription = "表情",
                            modifier = Modifier.height(124.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        ElysiaMessageBubble(
                            bubble = bubble,
                            voiceWaiting = voiceWaiting,
                            onLongClick = longPress,
                        )
                    }
                }
                if (!bubble.streaming && !text.isNullOrBlank() && !bubble.ocrQuestionContext.isNullOrBlank()) {
                    ElysiaStudyNoteFooter(
                        saved = flashcardSaved,
                        onSaveFlashcard = { onSaveFlashcard(bubble.ocrQuestionContext, text) },
                        onAskAnotherWay = onAskAnotherWay,
                    )
                }
            }
        }

        if (menu && !text.isNullOrBlank()) {
            ElysiaBubbleMenuDialog(
                isAssistant = !bubble.isUser,
                voiceBusy = voiceBusy,
                onSpeak = {
                    menu = false
                    onSpeak(text, bubble.messageId)
                },
                onSaveFlashcard = {
                    menu = false
                    val front = bubble.ocrQuestionContext ?: "爱莉讲解要点"
                    onSaveFlashcard(front, text)
                },
                onCopyAll = {
                    menu = false
                    onCopy(text)
                },
                onSelectCopy = {
                    menu = false
                    onSelectCopy(text)
                },
                onDismiss = { menu = false },
            )
        }
    }
}

@Composable
private fun ElysiaBubbleMenuDialog(
    isAssistant: Boolean,
    voiceBusy: Boolean,
    onSpeak: () -> Unit,
    onSaveFlashcard: () -> Unit,
    onCopyAll: () -> Unit,
    onSelectCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ElysiaAvatar(size = 36.dp, ringWidth = 1.8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "♪ 爱莉的小贴士 ♪",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isAssistant) "想重温这句话，还是收藏起来呢？" else "想把这段话收进剪贴板吗？",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.subtitleColor,
                        )
                    }
                }

                HorizontalDivider(color = palette.topBarBorder)

                if (isAssistant) {
                    ElysiaMenuActionRow(
                        title = if (voiceBusy) "爱莉正在朗读中…" else "再听爱莉说一遍",
                        subtitle = if (voiceBusy) "等这一遍念完再点哦，不会重复排队啦♪" else "用爱莉的声音轻轻再念给你听♪",
                        enabled = !voiceBusy,
                        accentBg = palette.pillPinkBg,
                        accentFg = palette.pillPinkFg,
                        onClick = onSpeak,
                    )
                    ElysiaMenuActionRow(
                        title = "★ 收进爱莉复习卡",
                        subtitle = "存成知识点闪卡，考前让爱莉抽背你♪",
                        enabled = true,
                        accentBg = palette.pillTealBg,
                        accentFg = palette.pillTealFg,
                        onClick = onSaveFlashcard,
                    )
                }

                ElysiaMenuActionRow(
                    title = "把整段话收进剪贴板",
                    subtitle = "一键复制这条完整消息",
                    enabled = true,
                    accentBg = palette.pillPurpleBg,
                    accentFg = palette.pillPurpleFg,
                    onClick = onCopyAll,
                )

                ElysiaMenuActionRow(
                    title = "挑选想复制的句子",
                    subtitle = "自由划选喜欢的某一句或局部文字",
                    enabled = true,
                    accentBg = palette.pillPinkBg.copy(alpha = 0.65f),
                    accentFg = palette.pillPinkFg,
                    onClick = onSelectCopy,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("先不用啦♪", color = palette.subtitleColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun ElysiaMenuActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    accentBg: Color,
    accentFg: Color,
    onClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) accentBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (enabled) palette.cardBorder else Color.Transparent),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) accentFg else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ElysiaSelectCopyDialog(
    text: String,
    onCopyAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "自由挑选想复制的文字♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "长按下方任意字句即可拖动滑块精准复制",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.subtitleColor,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp, max = 280.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.pillPinkBg.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Box(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onCopyAll) {
                        Text("全部复制", color = palette.pillPinkFg)
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = onDismiss) {
                        Text("好啦♪", color = palette.subtitleColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun ElysiaSessionManagerDialog(
    sessionCount: Int,
    hasMessages: Boolean,
    onNewSession: () -> Unit,
    onOpenSessionList: () -> Unit,
    onRequestClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ElysiaAvatar(size = 36.dp, ringWidth = 1.8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "♪ 爱莉的篇章小管家 ♪",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "想翻开新的一页，还是整理当前的对话呢？",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.subtitleColor,
                        )
                    }
                }

                HorizontalDivider(color = palette.topBarBorder)

                ElysiaMenuActionRow(
                    title = "开启新篇章 ♪",
                    subtitle = "新开一个清爽聊天窗口，当前对话好好收进往日篇章",
                    enabled = true,
                    accentBg = palette.pillPinkBg,
                    accentFg = palette.pillPinkFg,
                    onClick = onNewSession,
                )

                ElysiaMenuActionRow(
                    title = "翻看往日篇章",
                    subtitle = "在已经开启的 $sessionCount 个聊天窗口之间自由切换",
                    enabled = true,
                    accentBg = palette.pillPurpleBg,
                    accentFg = palette.pillPurpleFg,
                    onClick = onOpenSessionList,
                )

                ElysiaMenuActionRow(
                    title = "轻拂当前聊天记录",
                    subtitle = if (hasMessages) {
                        "清空当前窗口的对话气泡，但关于你的点滴爱莉依然会悄悄记住"
                    } else {
                        "这一页已经是干干净净的空白啦♪"
                    },
                    enabled = hasMessages,
                    accentBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
                    accentFg = MaterialTheme.colorScheme.error,
                    onClick = onRequestClear,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("先不用啦♪", color = palette.subtitleColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun ElysiaSessionListDialog(
    sessions: List<ChatSessionEntity>,
    activeSessionId: String,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewSession: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val timeFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.CHINA) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "往日篇章 · 聊天窗口 ♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "每个窗口话题独立，但爱莉的长期记忆一直相连哦",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.subtitleColor,
                )

                HorizontalDivider(color = palette.topBarBorder)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sessions.forEach { session ->
                        val isActive = session.id == activeSessionId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelect(session.id) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isActive) palette.pillPinkBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(
                                1.dp,
                                if (isActive) PinkPrimary.copy(alpha = 0.55f) else palette.cardBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 13.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = timeFmt.format(Date(session.updatedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isActive) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = PinkPrimary,
                                    ) {
                                        Text(
                                            text = "当前",
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "切回",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.pillPurpleFg,
                                        )
                                        if (session.id != ChatRepository.DEFAULT_SESSION_ID) {
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "收起",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onDelete(session.id) }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("先不用啦♪", color = palette.subtitleColor)
                    }
                    ElysiaGradientPillButton(
                        text = "＋ 开启新篇章 ♪",
                        onClick = onNewSession,
                        horizontalPadding = 16.dp,
                        verticalPadding = 9.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ElysiaClearChatDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ElysiaAvatar(size = 36.dp, ringWidth = 1.8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "要把这一页轻轻拂去吗？♪",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "清空当前聊天窗口记录",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.subtitleColor,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.pillPinkBg.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Text(
                        text = "清空后，当前窗口里的对话气泡会像花瓣一样飘散、无法找回哦。\n\n不过别担心——关于你的那些珍贵点滴，爱莉依然会悄悄记在心里哒♪ 如果只是想换个新话题，也可以选「开启新篇章」哦。",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("再留一会儿♪", color = palette.subtitleColor)
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onConfirm),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.error,
                    ) {
                        Text(
                            text = "轻轻拂去",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserMessageBubble(bubble: Bubble, onLongClick: () -> Unit) {
    val parsedOcr = remember(bubble.text) { PhotoOcrHelper.parseUserMessage(bubble.text) }
    if (parsedOcr != null) {
        UserOcrPhotoBubble(parsed = parsedOcr, onLongClick = onLongClick)
        return
    }
    val palette = LocalElysiaPalette.current
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 6.dp,
    )
    Box(
        modifier = Modifier
            .widthIn(max = 290.dp)
            .clip(shape)
            .background(Brush.linearGradient(palette.userBubbleGradient))
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = bubble.text.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ElysiaMessageBubble(
    bubble: Bubble,
    voiceWaiting: Boolean,
    onLongClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val shape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp,
    )
    Surface(
        modifier = Modifier
            .widthIn(max = 292.dp)
            .combinedClickable(onClick = {}, onLongClick = onLongClick),
        shape = shape,
        color = palette.elysiaBubbleBg,
        border = BorderStroke(1.2.dp, Brush.linearGradient(palette.elysiaBubbleBorder)),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            val contentText = bubble.text.orEmpty()
            if (contentText.isNotEmpty()) {
                Text(
                    text = contentText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (bubble.streaming) {
                CrystalTypingIndicator(
                    hint = if (contentText.isEmpty() && voiceWaiting) {
                        "爱莉正在编织回复与语音…"
                    } else if (contentText.isEmpty()) {
                        "爱莉正在轻声回应…"
                    } else {
                        null
                    },
                    topPadding = if (contentText.isEmpty()) 0.dp else 6.dp,
                )
            }
        }
    }
}

/** 三枚旋转水晶菱形呼吸灯，替代单调小圆点。 */
@Composable
private fun CrystalTypingIndicator(
    hint: String?,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val transition = rememberInfiniteTransition(label = "crystalTyping")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 520), RepeatMode.Reverse),
        label = "crystalAlpha",
    )
    val palette = LocalElysiaPalette.current
    val colors = listOf(
        if (palette.isDark) PinkSoft else PinkPrimary,
        IrisPurple,
        CrystalBlue,
    )
    Row(
        modifier = Modifier.padding(top = topPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        colors.forEachIndexed { index, color ->
            val a = (alpha * (1f - index * 0.18f)).coerceIn(0.2f, 1f)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color.copy(alpha = a))
            )
        }
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.width(2.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelMedium,
                color = palette.subtitleColor,
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    }
}

@Composable
private fun EmptyChatState(
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    val prompts = listOf(
        "今天有点累，爱莉抱抱我" to PinkPrimary,
        "猜猜我刚才在忙什么？" to IrisPurple,
        "跟我讲讲乐土今天的故事吧♪" to Color(0xFF5BB3B0),
    )

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                PinkPrimary.copy(alpha = 0.28f),
                                IrisPurple.copy(alpha = 0.14f),
                                Color.Transparent,
                            )
                        )
                    )
            )
            ElysiaAvatar(size = 108.dp, ringWidth = 3.dp)
            ElysiaIcons.Sparkle(
                tint = PinkPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
                    .size(18.dp),
            )
            ElysiaIcons.Sparkle(
                tint = CrystalBlue,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 12.dp, start = 10.dp)
                    .size(14.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "哎呀，你终于来啦♪",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "如你所见，我一直在这片花海里等你。\n今天想和爱莉希雅聊些什么有趣的小事呢？",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            prompts.forEach { (text, accent) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onQuickPrompt(text) },
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "「$text」",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "→",
                            style = MaterialTheme.typography.titleSmall,
                            color = accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiKeyDialog(
    hasKey: Boolean,
    testing: Boolean,
    testMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onTest: (String) -> Unit,
) {
    var key by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("DeepSeek API Key") },
        text = {
            Column {
                Text(
                    text = "Key 只用 Android Keystore 加密保存在这台手机上：不写日志、不进备份、不参与开源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text(if (hasKey) "已保存，重新输入可替换" else "sk-...") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (testing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    )
                }
                testMessage?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(key.trim()) },
                enabled = key.isNotBlank(),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onTest(key.trim()) },
                    enabled = key.isNotBlank() && !testing,
                ) {
                    Text("测试连接")
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private data class Bubble(
    val key: String,
    val isUser: Boolean,
    val messageId: Long = 0,
    val partIndex: Int = -1,
    val segmentIndex: Int = -1,
    val text: String? = null,
    val sticker: Int? = null,
    val avatar: Boolean = false,
    val streaming: Boolean = false,
    val ocrQuestionContext: String? = null,
)

/**
 * 按安全短句切分朗读片段：
 * - 流式过程中只提取已落定句末标点（且不在引号内）的完整句，交给智能分句器拆块；
 * - 整条回复完成后补齐剩余内容，保证引号完整、不切短碎片、不漏句。
 */
private fun splitForSpeech(content: String, done: Boolean): List<Pair<String, Int>> {
    val clean = content
        .replace(Regex("<sticker:\\w+>"), "")
        .replace("<msg>", "\n")
    if (done) {
        return ElysiaVoiceClient.splitForSpeechSmart(clean)
    }
    var lastClosed = -1
    var inQuote = false
    for (i in clean.indices) {
        val ch = clean[i]
        if (ch == '“' || ch == '「') inQuote = true
        else if (ch == '”' || ch == '」') inQuote = false
        else if (!inQuote && ch in "。！？!?\n") {
            lastClosed = i
        }
    }
    if (lastClosed < 0) return emptyList()
    return ElysiaVoiceClient.splitForSpeechSmart(clean.substring(0, lastClosed + 1))
}

private val StickerMap = mapOf(
    "praise" to R.drawable.sticker_praise,
    "kiss" to R.drawable.sticker_kiss,
    "flower" to R.drawable.sticker_flower,
    "surprise" to R.drawable.sticker_surprise,
    "hello" to R.drawable.sticker_hello,
    "listening" to R.drawable.sticker_listening,
)

private fun buildBubbles(messages: List<ChatMessageEntity>, hiddenId: Long = 0L): List<Bubble> {
    val result = mutableListOf<Bubble>()
    var lastUserOcrText: String? = null
    messages.forEach { message ->
        if (message.role == "user") {
            val parsed = PhotoOcrHelper.parseUserMessage(message.content)
            lastUserOcrText = parsed?.ocrText?.ifBlank { parsed.instruction }
            result += Bubble(
                key = "u${message.id}",
                isUser = true,
                messageId = message.id,
                text = message.content,
            )
            return@forEach
        }

        // 声音还没起来：先只显示"思考中"的转圈
        if (message.id == hiddenId) {
            result += Bubble(
                key = "a${message.id}_thinking",
                isUser = false,
                messageId = message.id,
                text = "",
                avatar = true,
                streaming = true,
            )
            return@forEach
        }

        // 所有分段合并成一个气泡
        val text = message.content
            .replace("<msg>", " ")
            .replace(Regex("<sticker:\\w+>"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (text.isEmpty()) {
            val stickerId = Regex("<sticker:(\\w+)>").find(message.content)?.groupValues?.get(1)
            val res = stickerId?.let { StickerMap[it] }
            if (res != null) {
                result += Bubble(
                    key = "a${message.id}_sticker",
                    isUser = false,
                    messageId = message.id,
                    sticker = res,
                    avatar = true,
                )
            } else if (message.status == "streaming") {
                result += Bubble(
                    key = "a${message.id}_stream",
                    isUser = false,
                    messageId = message.id,
                    text = "",
                    avatar = true,
                    streaming = true,
                )
            }
            return@forEach
        }

        result += Bubble(
            key = "a${message.id}",
            isUser = false,
            messageId = message.id,
            text = text,
            avatar = true,
            streaming = message.status == "streaming",
            ocrQuestionContext = lastUserOcrText,
        )
        lastUserOcrText = null
    }
    return result
}
