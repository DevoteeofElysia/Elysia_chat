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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.data.chat.StickerCodec
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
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

    var revealedId by remember { mutableStateOf(0L) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val speak: (String, Long) -> Unit = { text, messageId ->
        val chunk = text.trim()
        if (chunk.isNotEmpty()) {
            if (voiceMode == SettingsStore.VOICE_ELYSIA) {
                // 只用爱莉音色；声音真正开始播时才让文字露出来
                voiceClient.speak(
                    chunk,
                    voiceUrl,
                    voiceRef,
                    voicePrompt,
                    onStart = {
                        mainHandler.post {
                            if (messageId > 0) revealedId = messageId
                        }
                    },
                ) { error ->
                    mainHandler.post {
                        if (messageId > 0) revealedId = messageId
                        viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                    }
                }
            } else {
                if (messageId > 0) revealedId = messageId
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
            // 刚打开 App，不朗读历史消息
            spokenMessageId = message.id
            ttsStreamId = message.id
            return@LaunchedEffect
        }

        if (message.id != ttsStreamId) {
            ttsStreamId = message.id
            ttsSegmentCount = 0
            if (voiceMode == SettingsStore.VOICE_ELYSIA) voiceClient.beginSession(message.id)
        }

        val sentences = splitForSpeech(message.content, message.status == "done")

        if (voiceMode == SettingsStore.VOICE_ELYSIA) {
            for (index in ttsSegmentCount until sentences.size) {
                voiceClient.addSegment(message.id, sentences[index], voiceUrl, voiceRef, voicePrompt)
            }
            if (sentences.size > ttsSegmentCount) ttsSegmentCount = sentences.size

            if (message.status == "done" && ttsEndedId != message.id) {
                ttsEndedId = message.id
                voiceClient.endSession(
                    message.id,
                    onReady = { mainHandler.post { revealedId = message.id } },
                ) { error ->
                    mainHandler.post {
                        revealedId = message.id
                        viewModel.setError("爱莉语音服务没连上：${error.message ?: "未知错误"}")
                    }
                }
            }
        } else if (message.status == "done" && ttsEndedId != message.id) {
            ttsEndedId = message.id
            sentences.forEach { tts.speakChunk(it) }
            revealedId = message.id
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "爱莉希雅 · 陪伴",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Text(text = "☰", style = MaterialTheme.typography.titleLarge)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
        bottomBar = {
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
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "爱莉希雅给你留了句话：$greeting",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        TextButton(onClick = {
                            scope.launch { app.container.settings.setPendingGreeting(null) }
                        }) { Text("知道了") }
                    }
                }
            }
            if (state.messages.isEmpty()) {
                EmptyChatState(modifier = Modifier.fillMaxSize())
            } else {
                MessageList(
                    state = state,
                    listState = listState,
                    onCopy = { clipboard.setText(AnnotatedString(it)) },
                    onSpeak = { text, id -> speak(text, id) },
                    hiddenId = if (
                        voiceMode == SettingsStore.VOICE_ELYSIA &&
                        ttsEnabled &&
                        lastMessage?.role == "assistant" &&
                        lastMessage.id != revealedId &&
                        lastMessage.status != "error" &&
                        lastMessage.status != "interrupted"
                    ) lastMessage.id else 0L,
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

    forgetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            title = { Text("删除并遗忘？") },
            text = {
                Text(
                    "会删掉这个气泡，并清除由这条消息抽取出的事实。\n" +
                        "窗口摘要没法精确撤回——要她彻底忘掉某件事，去「记忆」页把对应摘要也删掉。"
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
    val last = state.messages.lastOrNull()
    val canRetry = !state.streaming && last?.role == "assistant" &&
        (last.status == "error" || last.status == "interrupted")

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (canRetry) {
                TextButton(onClick = viewModel::retry) {
                    Text("重试上一条")
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = state.input,
                    onValueChange = viewModel::onInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("和爱莉希雅说点什么…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    enabled = !state.streaming,
                )
                Spacer(Modifier.width(8.dp))
                if (state.streaming) {
                    FilledTonalButton(onClick = viewModel::stop) {
                        Text("停止")
                    }
                } else {
                    Button(
                        onClick = viewModel::send,
                        enabled = state.input.isNotBlank() && state.hasKey,
                    ) {
                        Text("发送")
                    }
                }
            }
        }
    }
}

private fun formatCost(value: Double): String =
    if (value < 0.01) "¥%.4f".format(value) else "¥%.2f".format(value)

@Composable
private fun MessageList(
    state: ChatUiState,
    listState: LazyListState,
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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(count = bubbles.size, key = { bubbles[it].key }) { index ->
            BubbleRow(bubbles[index], onCopy = onCopy, onSpeak = onSpeak, onDelete = onDelete)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BubbleRow(
    bubble: Bubble,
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
                MessageBubble(bubble, onLongClick = longPress)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.Top,
            ) {
                Image(
                    painter = painterResource(R.drawable.avatar),
                    contentDescription = null,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(8.dp))

                if (bubble.sticker != null) {
                    Image(
                        painter = painterResource(bubble.sticker),
                        contentDescription = "表情",
                        modifier = Modifier
                            .height(128.dp)
                            .combinedClickable(onClick = {}, onLongClick = longPress),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    MessageBubble(bubble, onLongClick = longPress)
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
private fun MessageBubble(bubble: Bubble, onLongClick: () -> Unit) {
    Surface(
        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick),
        shape = RoundedCornerShape(18.dp),
        color = if (bubble.isUser) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (bubble.isUser) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        },
        tonalElevation = if (bubble.isUser) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = bubble.text.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (bubble.isUser) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (bubble.streaming) {
                TypingDots()
            }
        }
    }
}

/** 流式输出时的三个小圆点，替代会闪黑块的方块光标。 */
@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    val alpha by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 450), RepeatMode.Reverse),
        label = "dotAlpha",
    )
    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(3) { index ->
            val a = (alpha * (1f - index * 0.22f)).coerceIn(0.15f, 1f)
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = a))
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
private fun EmptyChatState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
        ) {
            Image(
                painter = painterResource(R.drawable.avatar),
                contentDescription = "爱莉希雅",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = "哎呀，你来啦♪",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "今天想聊点什么呢？",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
