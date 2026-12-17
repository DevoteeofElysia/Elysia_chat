package io.github.devoteeofelysia.companion.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.NotificationRunner
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
import io.github.devoteeofelysia.companion.stealth.DormStealthManager
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import io.github.devoteeofelysia.companion.work.NotificationScheduler
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val settings = app.container.settings
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    val enabled by remember { settings.notificationsEnabled }
        .collectAsStateWithLifecycle(initialValue = true)
    val dndStart by remember { settings.dndStartHour }
        .collectAsStateWithLifecycle(initialValue = 23)
    val dndEnd by remember { settings.dndEndHour }
        .collectAsStateWithLifecycle(initialValue = 6)
    val ttsEnabled by remember { settings.ttsEnabled }
        .collectAsStateWithLifecycle(initialValue = false)
    val voiceMode by remember { settings.voiceMode }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.VOICE_SYSTEM)
    val themeMode by remember { settings.themeMode }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.THEME_SYSTEM)
    val alertPolicy by app.container.alertPolicy.policy.collectAsStateWithLifecycle()
    val lifeGuardCfg by app.container.lifeGuardPrefs.config.collectAsStateWithLifecycle()
    val voiceUrl by remember { settings.voiceUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_URL)
    val voiceRef by remember { settings.voiceRef }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_REF)
    val voicePrompt by remember { settings.voicePrompt }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_PROMPT)
    val voiceAuxRefsRaw by remember { settings.voiceAuxRefs }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_AUX_REFS)
    val voiceAuxRefs = remember(voiceAuxRefsRaw) { SettingsStore.parseAuxRefs(voiceAuxRefsRaw) }
    val minimaxUrl by remember { settings.minimaxBaseUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_URL)
    val minimaxVoiceId by remember { settings.minimaxVoiceId }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_VOICE_ID)
    val minimaxModel by remember { settings.minimaxModel }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_MODEL)
    var minimaxKeyInput by remember { mutableStateOf(app.container.keyVault.loadMiniMaxKey().orEmpty()) }
    var cloningVoice by remember { mutableStateOf(false) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var voiceTest by remember { mutableStateOf<String?>(null) }
    val hasPermission = CompanionNotifier.hasPermission(context)

    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingExport by remember { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }
    var showDnd by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingExport = true
            showPassword = true
        }
    }
    val openDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingExport = false
            showPassword = true
        }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "偏好设置",
                    subtitle = "桌宠 · 声音 · 问候 · 加密备份",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
                    },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 0. 外观主题切换（跟随系统 / 粉樱亮色 / 星海暗色）
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ElysiaIcons.Crystal(tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "界面外观主题",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ElysiaPillBadge(
                            text = when (themeMode) {
                                SettingsStore.THEME_LIGHT -> "粉樱亮色"
                                SettingsStore.THEME_DARK -> "星海暗色"
                                else -> "跟随系统"
                            },
                            containerColor = palette.pillPinkBg,
                            contentColor = palette.pillPinkFg,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceOptionPill(
                            label = "跟随系统",
                            selected = themeMode == SettingsStore.THEME_SYSTEM,
                            onClick = { scope.launch { settings.setThemeMode(SettingsStore.THEME_SYSTEM) } },
                            modifier = Modifier.weight(1f),
                        )
                        VoiceOptionPill(
                            label = "粉樱亮色",
                            selected = themeMode == SettingsStore.THEME_LIGHT,
                            onClick = { scope.launch { settings.setThemeMode(SettingsStore.THEME_LIGHT) } },
                            modifier = Modifier.weight(1f),
                        )
                        VoiceOptionPill(
                            label = "星海暗色",
                            selected = themeMode == SettingsStore.THEME_DARK,
                            onClick = { scope.launch { settings.setThemeMode(SettingsStore.THEME_DARK) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 0.1 统一提醒方式与会议免打扰（避免开会/上课突然响铃）
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ElysiaIcons.Bell(tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "提醒方式与会议免打扰",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ElysiaPillBadge(
                            text = if (alertPolicy.meetingSilentMode) "☾ 静谧免打扰" else "正常提醒",
                            containerColor = if (alertPolicy.meetingSilentMode) palette.pillTealBg else palette.pillPurpleBg,
                            contentColor = if (alertPolicy.meetingSilentMode) palette.pillTealFg else palette.pillPurpleFg,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "☾ 会议 / 上课静谧总闸",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "开启后，全软件日程、课表、早晚安一律静默无声，绝不响铃",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = alertPolicy.meetingSilentMode,
                            onCheckedChange = { v ->
                                app.container.alertPolicy.update { it.copy(meetingSilentMode = v) }
                            },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "☾ 下拉通知栏 · 宿舍一键静谧栏",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "常驻下拉栏，点一下立刻静音、收起桌宠并开启静谧免打扰",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = lifeGuardCfg.stealthBarEnabled,
                            onCheckedChange = { v ->
                                app.container.lifeGuardPrefs.update { it.copy(stealthBarEnabled = v) }
                                DormStealthManager.syncNotification(context)
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("流光日程默认提醒", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AlertMode.OFF to "关闭",
                            AlertMode.SILENT to "静默",
                            AlertMode.VIBRATE to "震动",
                            AlertMode.RING to "响铃",
                        ).forEach { (mode, lb) ->
                            VoiceOptionPill(
                                label = lb,
                                selected = alertPolicy.ddlDefaultMode == mode,
                                onClick = { app.container.alertPolicy.update { it.copy(ddlDefaultMode = mode) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("时光课表课前提醒", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AlertMode.OFF to "关闭",
                            AlertMode.SILENT to "静默",
                            AlertMode.VIBRATE to "震动",
                            AlertMode.RING to "响铃",
                        ).forEach { (mode, lb) ->
                            VoiceOptionPill(
                                label = lb,
                                selected = alertPolicy.classAlertMode == mode,
                                onClick = { app.container.alertPolicy.update { it.copy(classAlertMode = mode) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("早晚安陪伴问候", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AlertMode.OFF to "关闭",
                            AlertMode.SILENT to "静默",
                            AlertMode.VIBRATE to "震动横幅",
                        ).forEach { (mode, lb) ->
                            VoiceOptionPill(
                                label = lb,
                                selected = alertPolicy.greetingAlertMode == mode,
                                onClick = { app.container.alertPolicy.update { it.copy(greetingAlertMode = mode) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 0.2 后台精准唤醒自检（不打开应用也准点响铃/发消息）
                val exactReady = ExactAlarmScheduler.canScheduleExactAlarms(context)
                val batteryReady = ExactAlarmScheduler.isIgnoringBatteryOptimizations(context)
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ElysiaIcons.Bell(tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "后台精准唤醒（关应用也准点）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ElysiaPillBadge(
                            text = if (exactReady && batteryReady) "● 已全面就绪" else "待完善",
                            containerColor = if (exactReady && batteryReady) palette.pillTealBg else palette.pillPinkBg,
                            contentColor = if (exactReady && batteryReady) palette.pillTealFg else palette.pillPinkFg,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "闹钟、早晚安问候、DDL 和课前提醒均已改用系统级 AlarmManager。开启下面两项即可穿透锁屏与后台省电：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { ExactAlarmScheduler.openExactAlarmSettings(context) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (exactReady) "✓ 精准闹钟已开" else "开启精准闹钟")
                        }
                        OutlinedButton(
                            onClick = { ExactAlarmScheduler.openBatteryOptimizationSettings(context) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (batteryReady) "✓ 已忽略电池优化" else "放行电池优化")
                        }
                    }
                }

                // 0.5 爱莉悬浮桌宠开关与全套参数
                PetSettingsSection()

                // 1. 语音与爱莉音色卡片
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ElysiaIcons.Wave(tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "语音与爱莉音色",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ElysiaPillBadge(
                            text = if (ttsEnabled) "● 自动朗读开" else "自动朗读关",
                            containerColor = if (ttsEnabled) palette.pillTealBg else palette.pillPurpleBg,
                            contentColor = if (ttsEnabled) palette.pillTealFg else palette.pillPurpleFg,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "自动朗读回复（可在聊天页右上角随时开关）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = ttsEnabled,
                            onCheckedChange = { value ->
                                scope.launch { settings.setTtsEnabled(value) }
                                if (!value) {
                                    app.container.tts.stop()
                                    app.container.voiceClient.stop()
                                    app.container.miniMaxVoiceClient.stop()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceOptionPill(
                            label = "系统女声",
                            selected = voiceMode == SettingsStore.VOICE_SYSTEM,
                            onClick = { scope.launch { settings.setVoiceMode(SettingsStore.VOICE_SYSTEM) } },
                            modifier = Modifier.weight(1f),
                        )
                        VoiceOptionPill(
                            label = "爱莉(本地)",
                            selected = voiceMode == SettingsStore.VOICE_ELYSIA,
                            onClick = { scope.launch { settings.setVoiceMode(SettingsStore.VOICE_ELYSIA) } },
                            modifier = Modifier.weight(1f),
                        )
                        VoiceOptionPill(
                            label = "MiniMax云端",
                            selected = voiceMode == SettingsStore.VOICE_MINIMAX,
                            onClick = { scope.launch { settings.setVoiceMode(SettingsStore.VOICE_MINIMAX) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (voiceMode == SettingsStore.VOICE_MINIMAX) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "无需连接电脑，填写 MiniMax API Key 后点「一键复刻爱莉 02A 音色」即可随时极速出声（首句约 0.5–1 秒开播，Key 加密存本地）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = minimaxKeyInput,
                            onValueChange = {
                                minimaxKeyInput = it
                                app.container.keyVault.saveMiniMaxKey(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("MiniMax API Key（自动加密保存）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = minimaxVoiceId,
                            onValueChange = { scope.launch { settings.setMiniMaxVoiceId(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("音色 Voice ID（默认 elysia_02a_voice）") },
                            singleLine = true,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceOptionPill(
                                label = "speech-02-turbo (极速)",
                                selected = minimaxModel == SettingsStore.DEFAULT_MINIMAX_MODEL,
                                onClick = { scope.launch { settings.setMiniMaxModel(SettingsStore.DEFAULT_MINIMAX_MODEL) } },
                                modifier = Modifier.weight(1f),
                            )
                            VoiceOptionPill(
                                label = "speech-02-hd (高清)",
                                selected = minimaxModel == SettingsStore.MINIMAX_MODEL_HD,
                                onClick = { scope.launch { settings.setMiniMaxModel(SettingsStore.MINIMAX_MODEL_HD) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ElysiaGradientPillButton(
                                text = if (cloningVoice) "复刻上传中…" else "一键复刻爱莉 02A 音色 ♪",
                                onClick = {
                                    if (cloningVoice) return@ElysiaGradientPillButton
                                    cloningVoice = true
                                    voiceTest = "正在上传 02A 纯净参考音并创建专属音色…"
                                    scope.launch {
                                        val res = app.container.miniMaxVoiceClient.cloneElysiaVoice(
                                            baseUrl = minimaxUrl,
                                            voiceId = minimaxVoiceId,
                                            model = minimaxModel,
                                        )
                                        cloningVoice = false
                                        voiceTest = res.fold(
                                            onSuccess = { id -> "复刻成功♪ 音色 ID：$id，点右侧「试听一句」试试吧！" },
                                            onFailure = { err -> "复刻失败：${err.message ?: err.javaClass.simpleName}" },
                                        )
                                    }
                                },
                                horizontalPadding = 14.dp,
                                verticalPadding = 8.dp,
                            )
                            TextButton(onClick = {
                                voiceTest = "正在调用 MiniMax 云端合成…"
                                app.container.miniMaxVoiceClient.speak(
                                    text = "嗨，不用连电脑也能随时听见爱莉的声音啦，是不是超级方便呀♪",
                                    baseUrl = minimaxUrl,
                                    voiceId = minimaxVoiceId,
                                    model = minimaxModel,
                                    onStart = { mainHandler.post { voiceTest = "已接通 MiniMax，正在播放♪" } },
                                ) { error ->
                                    mainHandler.post {
                                        voiceTest = "云端测试失败：${error.message ?: error.javaClass.simpleName}"
                                    }
                                }
                            }) { Text("试听一句") }
                        }
                        voiceTest?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (voiceMode == SettingsStore.VOICE_ELYSIA) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "需要电脑运行 GPT-SoVITS 服务（E:\\GPT-SoVITS\\v2pp）并通过 adb reverse 连通；连不上时会提示错误，不会静默退回系统女声。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = voiceUrl,
                            onValueChange = { scope.launch { settings.setVoiceUrl(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("服务地址") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = voiceRef,
                            onValueChange = { scope.launch { settings.setVoiceRef(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("参考音路径（电脑上的）") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = voicePrompt,
                            onValueChange = { scope.launch { settings.setVoicePrompt(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("参考音文本（要和录音内容一致）") },
                            maxLines = 3,
                        )
                        OutlinedTextField(
                            value = voiceAuxRefsRaw,
                            onValueChange = { scope.launch { settings.setVoiceAuxRefs(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            label = { Text("辅参考音路径（| 分隔，留空则单参考）") },
                            maxLines = 3,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            TextButton(onClick = {
                                voiceTest = "测试中…"
                                app.container.voiceClient.speak(
                                    "测试一下，听得见爱莉的声音吗？",
                                    voiceUrl,
                                    voiceRef,
                                    voicePrompt,
                                    voiceAuxRefs,
                                    onStart = {
                                        mainHandler.post { voiceTest = "已接通，正在播放♪" }
                                    },
                                ) { error ->
                                    mainHandler.post {
                                        voiceTest = "连接失败：${error.message ?: error.javaClass.simpleName}"
                                    }
                                }
                            }) { Text("试听一句") }
                            TextButton(onClick = {
                                scope.launch {
                                    settings.resetVoiceDefaultsTo02A()
                                    voiceTest = "已恢复 02A 纯净推荐配置♪"
                                }
                            }) { Text("恢复 02A 推荐") }
                        }
                        voiceTest?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 2. 主动通知卡片
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "早晚问候与召回",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "早安 07:30 · 晚安 22:30 · 每日最多 2 次",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { value ->
                                scope.launch { settings.setNotificationsEnabled(value) }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "免打扰 ${formatHour(dndStart)} – ${formatHour(dndEnd)}，期间静默",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { showDnd = true }) { Text("修改") }
                    }
                    Text(
                        "锁屏只显示\"${CompanionNotifier.title()}\"；你自己设的提醒不受免打扰影响。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!hasPermission) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "通知权限未开启，系统会拦住所有问候。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }) { Text("去系统设置开启") }
                    }

                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text("打开系统通知设置（允许横幅 / 锁屏显示）")
                    }
                    Text(
                        "vivo / iQOO 如果锁屏时收不到，去 设置 → 应用 → 爱莉希雅 → 权限 里允许「锁屏显示」。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                // 3. 加密记忆备份卡片
                ElysiaGlassCard {
                    Text(
                        "加密记忆备份",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "PBKDF2 + AES-256-GCM 加密打包（含事实 / 摘要 / 日记 / 提醒 / 设置，不含原始聊天与 API Key）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ElysiaGradientPillButton(
                            text = "导出备份",
                            enabled = !working,
                            onClick = {
                                backupMessage = null
                                createDoc.launch("elysia-backup-${app.container.today()}.zip")
                            },
                            modifier = Modifier.weight(1f),
                            verticalPadding = 9.dp,
                        )
                        OutlinedButton(
                            onClick = {
                                backupMessage = null
                                openDoc.launch(arrayOf("*/*"))
                            },
                            enabled = !working,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) { Text("恢复备份") }
                    }
                    if (working) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        )
                    }
                    backupMessage?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "原始消息保留 7 天自动清理；恢复前会自动存一份本地快照。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                // 4. DEBUG 快捷卡片
                if (BuildConfig.DEBUG) {
                    ElysiaGlassCard {
                        Text(
                            "调试工具",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                NotificationScheduler.runNow(context, NotificationRunner.MORNING)
                            }) { Text("早安") }
                            TextButton(onClick = {
                                NotificationScheduler.runNow(context, NotificationRunner.RECONNECT)
                            }) { Text("召回") }
                            TextButton(onClick = {
                                scope.launch { app.container.diaryEngine.generateAuto() }
                            }) { Text("日记") }
                            TextButton(onClick = {
                                scope.launch { settings.setOnboardingDone(false) }
                            }) { Text("重看引导") }
                        }
                    }
                }

                // 5. 关于卡片
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Eternal v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        ElysiaPillBadge(
                            text = "MIT · 同人自用",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "无后端 · 数据仅留本机 · 角色版权归米哈游所有",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showDnd) {
        DndDialog(
            start = dndStart,
            end = dndEnd,
            onDismiss = { showDnd = false },
            onSave = { start, end ->
                scope.launch { settings.setDnd(start, end) }
                showDnd = false
            },
        )
    }

    if (showPassword && pendingUri != null) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPassword = false },
            title = { Text(if (pendingExport) "设置备份密码" else "输入备份密码") },
            text = {
                Column {
                    Text(
                        text = if (pendingExport) {
                            "密码只用来加密这个文件，忘记了就打不开，务必自己记牢。"
                        } else {
                            "输入导出时设的密码。恢复会覆盖当前记忆，覆盖前会自动存一份快照。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        label = { Text("密码（至少 6 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = password.length >= 6 && !working,
                    onClick = {
                        val uri = pendingUri ?: return@TextButton
                        val export = pendingExport
                        showPassword = false
                        working = true
                        val pw = password.toCharArray()
                        scope.launch {
                            val result = try {
                                if (export) {
                                    app.container.backupManager.export(uri, pw)
                                } else {
                                    app.container.backupManager.restore(uri, pw)
                                }
                            } finally {
                                java.util.Arrays.fill(pw, '\u0000')
                            }
                            working = false
                            backupMessage = result.fold(
                                onSuccess = { count ->
                                    if (export) "已导出 $count 条记录♪" else "已恢复 $count 条记录♪"
                                },
                                onFailure = { t ->
                                    "失败：${t.message ?: "未知错误"}"
                                },
                            )
                            if (!export && result.isSuccess) {
                                runCatching {
                                    ReminderScheduler.rescheduleAll(
                                        context,
                                        app.container.db.reminderDao(),
                                    )
                                }
                            }
                        }
                    },
                ) { Text(if (pendingExport) "加密导出" else "开始恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showPassword = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun VoiceOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    val bgBrush = if (selected) {
        Brush.linearGradient(listOf(PinkPrimary, IrisPurple))
    } else {
        Brush.linearGradient(listOf(palette.pillPinkBg, palette.pillPinkBg))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgBrush)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DndDialog(
    start: Int,
    end: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit,
) {
    var startHour by remember { mutableIntStateOf(start) }
    var endHour by remember { mutableIntStateOf(end) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("免打扰时段") },
        text = {
            Column {
                HourStepper("开始", startHour) { startHour = (startHour + it + 24) % 24 }
                HourStepper("结束", endHour) { endHour = (endHour + it + 24) % 24 }
                Text(
                    "这段时间内早安 / 晚安 / 召回会静默；你自己设的提醒不受影响。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(startHour, endHour) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun HourStepper(label: String, hour: Int, onDelta: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        TextButton(onClick = { onDelta(-1) }) { Text("−") }
        Text(
            text = formatHour(hour),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        TextButton(onClick = { onDelta(1) }) { Text("+") }
    }
}

private fun formatHour(hour: Int): String = "%02d:00".format(hour)
