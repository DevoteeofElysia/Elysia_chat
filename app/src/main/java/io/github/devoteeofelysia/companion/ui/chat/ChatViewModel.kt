package io.github.devoteeofelysia.companion.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.devoteeofelysia.companion.AppContainer
import io.github.devoteeofelysia.companion.campus.ExpenseParser
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.db.ChatSessionEntity
import io.github.devoteeofelysia.companion.data.db.ExpenseEntity
import io.github.devoteeofelysia.companion.data.remote.ChatMessageDto
import java.time.YearMonth
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import io.github.devoteeofelysia.companion.data.remote.SystemPrompt
import io.github.devoteeofelysia.companion.data.repo.ChatRepository
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.persona.ElysiaLoreRetriever
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatExpenseReceipt(
    val id: Long,
    val amount: Double,
    val category: String,
    val note: String,
    val monthSpent: Double,
    val monthBudget: Double,
    val dailyAllowance: Double,
)

data class ChatUiState(
    val messages: List<ChatMessageEntity> = emptyList(),
    val sessions: List<ChatSessionEntity> = emptyList(),
    val activeSessionId: String = ChatRepository.DEFAULT_SESSION_ID,
    val input: String = "",
    val streaming: Boolean = false,
    val error: String? = null,
    val hasKey: Boolean = false,
    val todayCost: Double = 0.0,
    val dailyBudget: Double = SettingsStore.DEFAULT_BUDGET,
    val model: String = SettingsStore.DEFAULT_MODEL,
    val latestExpense: ChatExpenseReceipt? = null,
)

private class ApiFailure(val code: Int, message: String) : Exception(message)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(private val container: AppContainer) : ViewModel() {

    private val repo = container.chatRepository
    private val settings = container.settings
    private val keyVault = container.keyVault
    private val usageDao = container.db.usageDao()

    private val _ui = MutableStateFlow(ChatUiState(hasKey = keyVault.hasKey()))
    val ui: StateFlow<ChatUiState> = _ui.asStateFlow()

    private var job: Job? = null
    private var assistantId: Long = 0
    private val buffer = StringBuilder()
    private var usage: StreamEvent.Usage? = null

    init {
        viewModelScope.launch {
            repo.ensureDefaultSession()
        }
        viewModelScope.launch {
            repo.sessions().collect { list ->
                _ui.update { it.copy(sessions = list) }
            }
        }
        viewModelScope.launch {
            settings.activeSessionId.collect { sid ->
                _ui.update { it.copy(activeSessionId = sid) }
            }
        }
        viewModelScope.launch {
            settings.activeSessionId
                .flatMapLatest { sid -> repo.messages(sid) }
                .collect { list -> _ui.update { it.copy(messages = list) } }
        }
        viewModelScope.launch {
            settings.model.collect { model -> _ui.update { it.copy(model = model) } }
        }
        viewModelScope.launch {
            settings.dailyBudgetCny.collect { budget -> _ui.update { it.copy(dailyBudget = budget) } }
        }
        viewModelScope.launch { repo.purgeExpired() }
        viewModelScope.launch {
            container.windowManager.closeExpired()
            runCatching { container.memoryEngine.processClosedWindows() }
        }
        refreshCost()
    }

    fun createNewSession(onCreated: (ChatSessionEntity) -> Unit = {}) {
        job?.cancel()
        viewModelScope.launch {
            val session = repo.createSession()
            settings.setActiveSessionId(session.id)
            _ui.update { it.copy(activeSessionId = session.id, error = null) }
            onCreated(session)
        }
    }

    fun switchSession(sessionId: String) {
        if (sessionId == _ui.value.activeSessionId) return
        job?.cancel()
        viewModelScope.launch {
            settings.setActiveSessionId(sessionId)
            _ui.update { it.copy(activeSessionId = sessionId, error = null) }
        }
    }

    fun clearCurrentSession(onCleared: () -> Unit = {}) {
        val sid = _ui.value.activeSessionId
        job?.cancel()
        viewModelScope.launch {
            repo.clearSession(sid)
            _ui.update { it.copy(error = null) }
            onCleared()
        }
    }

    fun deleteSession(sessionId: String) {
        val isCurrent = sessionId == _ui.value.activeSessionId
        if (isCurrent) job?.cancel()
        viewModelScope.launch {
            val fallbackId = repo.deleteSession(sessionId)
            if (isCurrent) {
                settings.setActiveSessionId(fallbackId)
                _ui.update { it.copy(activeSessionId = fallbackId, error = null) }
            }
        }
    }

    fun onInputChange(text: String) {
        _ui.update { it.copy(input = text) }
    }

    fun dismissError() {
        _ui.update { it.copy(error = null) }
    }

    fun setError(message: String) {
        _ui.update { it.copy(error = message) }
    }

    fun deleteMessage(id: Long) {
        if (id == assistantId && _ui.value.streaming) {
            job?.cancel()
        }
        viewModelScope.launch { repo.deleteMessage(id) }
    }

    fun deleteSegment(messageId: Long, partIndex: Int, segmentIndex: Int, forgetFacts: Boolean) {
        if (messageId == assistantId && _ui.value.streaming) {
            job?.cancel()
        }
        viewModelScope.launch {
            repo.deleteSegment(messageId, partIndex, segmentIndex, forgetFacts)
        }
    }

    fun saveKey(key: String) {
        keyVault.save(key.trim())
        _ui.update { it.copy(hasKey = keyVault.hasKey(), error = null) }
    }

    fun dismissExpenseReceipt() {
        _ui.update { it.copy(latestExpense = null) }
    }

    fun undoLatestExpense() {
        val target = _ui.value.latestExpense ?: return
        _ui.update { it.copy(latestExpense = null) }
        viewModelScope.launch {
            runCatching { container.db.expenseDao().deleteById(target.id) }
        }
    }

    fun send() {
        val state = _ui.value
        val text = state.input.trim()
        if (text.isEmpty() || state.streaming) return
        if (!state.hasKey) {
            _ui.update { it.copy(error = "先去左上角菜单 → API 密钥填一下 Key 吧♪") }
            return
        }
        if (state.todayCost >= state.dailyBudget) {
            _ui.update { it.copy(error = "今天的额度用完啦（已花 ¥%.2f）".format(state.todayCost)) }
            return
        }
        _ui.update { it.copy(input = "", error = null) }
        val sessionId = state.activeSessionId
        viewModelScope.launch {
            // 聊天式极简记账：顺口提到花销时自动入账并展示小票
            ExpenseParser.parse(text)?.let { parsed ->
                runCatching {
                    val monthKey = YearMonth.now().toString()
                    val rowId = container.db.expenseDao().insert(
                        ExpenseEntity(
                            amount = parsed.amount,
                            category = parsed.category,
                            note = parsed.note,
                            monthKey = monthKey,
                        )
                    )
                    val total = container.db.expenseDao().monthTotal(monthKey)
                    val lifeCfg = container.lifeGuardPrefs.config.value
                    _ui.update {
                        it.copy(
                            latestExpense = ChatExpenseReceipt(
                                id = rowId,
                                amount = parsed.amount,
                                category = parsed.category,
                                note = parsed.note,
                                monthSpent = total,
                                monthBudget = lifeCfg.monthlyBudgetYuan,
                                dailyAllowance = lifeCfg.remainingDailyAllowance(total),
                            )
                        )
                    }
                }
            }
            val userMessage = repo.insertUserMessage(text, sessionId = sessionId)
            requestReply(userMessage)
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun retry() {
        val sessionId = _ui.value.activeSessionId
        viewModelScope.launch {
            val last = repo.lastAssistant(sessionId) ?: return@launch
            if (last.status != "error" && last.status != "interrupted") return@launch
            repo.deleteMessage(last.id)
            val user = repo.lastUserMessage(sessionId) ?: return@launch
            requestReply(user)
        }
    }

    private fun requestReply(userMessage: ChatMessageEntity) {
        job?.cancel()
        job = viewModelScope.launch {
            _ui.update { it.copy(streaming = true, error = null) }
            buffer.clear()
            usage = null

            val model = _ui.value.model
            val history = repo.history(sessionId = userMessage.sessionId, limit = 20)
                .filter { it.content.isNotBlank() }
            val stickersLeft = (SettingsStore.DAILY_STICKER_LIMIT - settings.stickerCount(container.today()))
                .coerceAtLeast(0)

            assistantId = repo.insertAssistantPlaceholder(
                model = model,
                requestId = UUID.randomUUID().toString(),
                windowId = userMessage.windowId,
                sessionId = userMessage.sessionId,
            )
            var lastFlush = 0L

            try {
                val recentUserTexts = history.filter { it.role == "user" }.takeLast(3).map { it.content }
                val loreBlock = ElysiaLoreRetriever.retrieve(
                    currentUserText = userMessage.content,
                    recentTexts = recentUserTexts,
                )
                val injection = runCatching { container.memoryInjector.build(userMessage.content) }
                    .getOrDefault("")
                val systemPrompt = buildString {
                    append(SystemPrompt.build(stickersLeft))
                    if (loreBlock.isNotBlank()) {
                        appendLine()
                        appendLine()
                        append(loreBlock)
                    }
                    if (injection.isNotBlank()) {
                        appendLine()
                        appendLine()
                        appendLine("【记忆注入】")
                        append(injection)
                    }
                }
                val antiDriftAnchor = ElysiaLoreRetriever.buildAntiDriftAnchor(
                    historySize = history.size,
                    currentUserText = userMessage.content,
                )
                val messages = buildList {
                    add(ChatMessageDto("system", systemPrompt))
                    if (history.size >= 2) {
                        history.dropLast(1).forEach { add(ChatMessageDto(it.role, it.content)) }
                        // 防长对话人设遗忘：紧贴最新一条用户消息前注入极简真我锚点
                        add(ChatMessageDto("system", antiDriftAnchor))
                        val latest = history.last()
                        add(ChatMessageDto(latest.role, latest.content))
                    } else {
                        history.forEach { add(ChatMessageDto(it.role, it.content)) }
                    }
                }
                container.client.streamChat(model = model, messages = messages, maxTokens = 800).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            buffer.append(event.text)
                            val now = System.currentTimeMillis()
                            if (now - lastFlush > 300) {
                                lastFlush = now
                                repo.updateAssistant(assistantId, buffer.toString(), "streaming", 0)
                            }
                        }

                        is StreamEvent.Usage -> usage = event
                        StreamEvent.Done -> Unit
                        is StreamEvent.Failure -> throw ApiFailure(event.code, event.message)
                    }
                }

                val text = buffer.toString().trim()
                repo.updateAssistant(assistantId, text, "done", usage?.completion ?: 0)
                ElysiaPetOverlayService.notifyAppEvent(container.context, PetTrigger.EVENT_CHAT_REPLY)
                usage?.let { repo.recordUsage(module = "chat", model = model, usage = it) }
                val stickers = STICKER_REGEX.findAll(text).count()
                if (stickers > 0) settings.addStickers(container.today(), stickers)

                // 记忆是异步的，失败不影响聊天
                viewModelScope.launch {
                    runCatching { container.memoryEngine.extractFacts(userMessage.content, userMessage.id) }
                        .onFailure { android.util.Log.w("ElysiaMemory", "extractFacts crashed", it) }
                    container.windowManager.closeExpired()
                    runCatching { container.memoryEngine.processClosedWindows() }
                        .onFailure { android.util.Log.w("ElysiaMemory", "summarize crashed", it) }
                    runCatching {
                        val today = java.time.LocalDate.now()
                        if (container.db.emotionDiaryDao().byAutoKey("auto:$today") == null) {
                            container.diaryEngine.generateAuto(today)
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                withContext(NonCancellable) {
                    repo.updateAssistant(
                        assistantId,
                        buffer.toString().trim(),
                        "interrupted",
                        usage?.completion ?: 0,
                    )
                }
                throw cancel
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    repo.updateAssistant(
                        assistantId,
                        buffer.toString().trim(),
                        "error",
                        usage?.completion ?: 0,
                    )
                }
                _ui.update { it.copy(error = friendlyError(t)) }
            } finally {
                _ui.update { it.copy(streaming = false) }
                refreshCost()
            }
        }
    }

    private fun refreshCost() {
        viewModelScope.launch {
            val cost = runCatching { usageDao.dailyCost(container.today()) }.getOrDefault(0.0)
            _ui.update { it.copy(todayCost = cost) }
        }
    }

    private fun friendlyError(t: Throwable): String = when (t) {
        is ApiFailure -> when (t.code) {
            401 -> "API Key 不对，去左上角菜单 → API 密钥换一个"
            402 -> "DeepSeek 账户余额不足了"
            429 -> "请求太频繁，过一会儿再试"
            in 500..599 -> "DeepSeek 服务端开小差了，稍后重试"
            else -> t.message ?: "请求失败"
        }

        is IOException -> "网络连接失败，检查一下网络"
        else -> t.message ?: "出了点小问题"
    }

    companion object {
        private val STICKER_REGEX = Regex("<sticker:(\\w+)>")
    }
}

class ChatViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ChatViewModel(container) as T
}
