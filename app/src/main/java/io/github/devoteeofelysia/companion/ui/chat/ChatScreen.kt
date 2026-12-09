package io.github.devoteeofelysia.companion.ui.chat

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.ui.theme.CrystalBlue
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import io.github.devoteeofelysia.companion.ui.theme.PinkSoft
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onOpenDrawer: () -> Unit = {},
    listState: LazyListState,
) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(app.container))
    val state by viewModel.ui.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val tts = app.container.tts
    val voiceClient = app.container.voiceClient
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

    var pendingVoiceId by remember { mutableStateOf(0L) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val speak: (String, Long) -> Unit = { text, _ ->
        val chunk = text.trim()
        if (chunk.isNotEmpty()) {
            if (voiceMode == SettingsStore.VOICE_ELYSIA) {
                voiceClient.speak(chunk, voiceUrl, voiceRef, voicePrompt, voiceAuxRefs) { error ->
                    mainHandler.post {
                        viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                    }
                }
            } else {
                tts.speakChunk(chunk)
            }
        }
    }
    val pendingGreeting by remember { app.container.settings.pendingGreeting }
        .collectAsStateWithLifecycle(initialValue = null)
    var showKeyDialog by remember { mutableStateOf(false) }
    var forgetTarget by remember { mutableStateOf<Bubble?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    var spokenMessageId by remember { mutableStateOf<Long?>(null) }
    var ttsStreamId by remember { mutableStateOf(0L) }
    var ttsSegmentCount by remember { mutableStateOf(0) }
    var ttsEndedId by remember { mutableStateOf(0L) }
    val lastMessage = state.messages.lastOrNull()

    // 边生成边合成；整条完成后把音频拼起来一次播，播之前文字不出现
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
            // 只对本次新来的这条做"声音好了再出字"
            pendingVoiceId = if (voiceMode == SettingsStore.VOICE_ELYSIA && ttsEnabled) message.id else 0L
            if (voiceMode == SettingsStore.VOICE_ELYSIA) voiceClient.beginSession(message.id)
        }

        if (message.status == "error" || message.status == "interrupted") {
            pendingVoiceId = 0L
        }

        val sentences = splitForSpeech(message.content, message.status == "done")

        if (voiceMode == SettingsStore.VOICE_ELYSIA) {
            for (index in ttsSegmentCount until sentences.size) {
                voiceClient.addSegment(message.id, sentences[index], voiceUrl, voiceRef, voicePrompt, voiceAuxRefs)
            }
            if (sentences.size > ttsSegmentCount) ttsSegmentCount = sentences.size

            if (message.status == "done" && ttsEndedId != message.id) {
                ttsEndedId = message.id
                voiceClient.endSession(
                    message.id,
                    onReady = { mainHandler.post { pendingVoiceId = 0L } },
                ) { error ->
                    mainHandler.post {
                        pendingVoiceId = 0L
                        viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                    }
                }
            }
        } else if (message.status == "done" && ttsEndedId != message.id) {
            ttsEndedId = message.id
            sentences.forEach { tts.speakChunk(it) }
            pendingVoiceId = 0L
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            voiceClient.stop()
        }
    }

    LaunchedEffect(state.hasKey) {
        if (!state.hasKey) showKeyDialog = true
    }

    val palette = LocalElysiaPalette.current
    val topSubtitle = when {
        state.streaming && voiceMode == SettingsStore.VOICE_ELYSIA && ttsEnabled -> "正在编织回复与语音♪"
        state.streaming -> "爱莉正在思考回复…♪"
        palette.isDark && ttsEnabled -> "星海下的真我 · 语音已开启♪"
        palette.isDark -> "星海下的真我 · 在线陪伴♪"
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
                                )
                            }
                        }
                    },
                    trailing = {
                        ElysiaIconChip(
                            highlighted = ttsEnabled,
                            onClick = {
                                val next = !ttsEnabled
                                scope.launch { app.container.settings.setTtsEnabled(next) }
                                if (!next) {
                                    tts.stop()
                                    voiceClient.stop()
                                    pendingVoiceId = 0L
                                }
                            },
                        ) { tint ->
                            ElysiaIcons.Speaker(enabled = ttsEnabled, tint = tint)
                        }
                    },
                )
            },
            bottomBar = {
                // 严守：输入栏外层使用 navigationBars.union(ime)，防止软键盘弹出白屏
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                ) {
                    ChatInputBar(
                        state = state,
                        viewModel = viewModel,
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
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                        onSpeak = { text, id -> speak(text, id) },
                        hiddenId = pendingVoiceId,
                        onDelete = { bubble, forget ->
                            if (forget) {
                                forgetTarget = bubble
                            } else {
                                viewModel.deleteSegment(
                                    bubble.messageId,
                                    bubble.partIndex,
                                    bubble.segmentIndex,
                                    false,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    forgetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            title = { Text("删除并遗忘？") },
            text = {
                Text(
                    "会删掉这个气泡，并清除由这条消息抽取出的事实。\n" +
                        "窗口摘要没法精确撤回——要她彻底忘掉某件事，去「记忆晶簇」页把对应摘要也删掉。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSegment(
                        target.messageId,
                        target.partIndex,
                        target.segmentIndex,
                        true,
                    )
                    forgetTarget = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { forgetTarget = null }) { Text("取消") }
            },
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
private fun ChatInputBar(
    state: ChatUiState,
    viewModel: ChatViewModel,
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
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
    onCopy: (String) -> Unit,
    onSpeak: (String, Long) -> Unit,
    hiddenId: Long,
    onDelete: (Bubble, Boolean) -> Unit,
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
            BubbleRow(
                bubble = bubbles[index],
                voiceWaiting = voiceWaiting,
                onCopy = onCopy,
                onSpeak = onSpeak,
                onDelete = onDelete,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BubbleRow(
    bubble: Bubble,
    voiceWaiting: Boolean,
    onCopy: (String) -> Unit,
    onSpeak: (String, Long) -> Unit,
    onDelete: (Bubble, Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val longPress = { menu = true }

    Box {
        if (bubble.isUser) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                UserMessageBubble(bubble = bubble, onLongClick = longPress)
            }
        } else {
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
                        modifier = Modifier
                            .height(124.dp)
                            .combinedClickable(onClick = {}, onLongClick = longPress),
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
        }

        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val text = bubble.text
            if (!text.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text("复制") },
                    onClick = {
                        menu = false
                        onCopy(text)
                    },
                )
            }
            if (!bubble.isUser && !text.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text("重读") },
                    onClick = {
                        menu = false
                        onSpeak(text, bubble.messageId)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("删除") },
                onClick = {
                    menu = false
                    onDelete(bubble, false)
                },
            )
            DropdownMenuItem(
                text = { Text("删除并遗忘") },
                onClick = {
                    menu = false
                    onDelete(bubble, true)
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserMessageBubble(bubble: Bubble, onLongClick: () -> Unit) {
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
)

private const val SENTENCE_END = "。！？!?…\n"

/** 按句切分朗读片段；流式过程中只取已经说完的句子。 */
private fun splitForSpeech(content: String, done: Boolean): List<String> {
    val clean = content
        .replace(Regex("<sticker:\\w+>"), "")
        .replace("<msg>", " ")
    val result = mutableListOf<String>()
    val builder = StringBuilder()
    for (ch in clean) {
        if (ch == '\n' && builder.isEmpty()) continue
        builder.append(ch)
        if (ch in SENTENCE_END) {
            val sentence = builder.toString().trim()
            if (sentence.isNotEmpty()) result += sentence
            builder.clear()
        }
    }
    val tail = builder.toString().trim()
    if (done && tail.isNotEmpty()) result += tail
    return result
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
    messages.forEach { message ->
        if (message.role == "user") {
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
        )
    }
    return result
}
