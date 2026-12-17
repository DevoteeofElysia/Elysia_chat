package io.github.devoteeofelysia.companion.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import kotlinx.coroutines.launch

/**
 * 统一 API 密钥中心：集中管理对话大模型（DeepSeek）与云端语音合成（MiniMax）两套密钥及状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val vault = app.container.keyVault
    val settings = app.container.settings
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    // 1. DeepSeek 对话 API
    var hasDeepSeek by remember { mutableStateOf(vault.hasKey()) }
    var deepSeekKey by remember { mutableStateOf("") }
    var testingDeepSeek by remember { mutableStateOf(false) }
    var deepSeekMsg by remember { mutableStateOf<String?>(null) }

    // 2. MiniMax 云端语音 API
    var hasMiniMax by remember { mutableStateOf(vault.hasMiniMaxKey()) }
    var miniMaxKey by remember { mutableStateOf("") }
    val miniMaxUrl by remember { settings.minimaxBaseUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_URL)
    val miniMaxVoiceId by remember { settings.minimaxVoiceId }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_VOICE_ID)
    val miniMaxModel by remember { settings.minimaxModel }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_MINIMAX_MODEL)
    var miniMaxBusy by remember { mutableStateOf(false) }
    var miniMaxMsg by remember { mutableStateOf<String?>(null) }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "API 密钥中心",
                    subtitle = "对话与语音密钥均加密存于本机 Keystore",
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
                // 总览状态条
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "已接入服务总览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ElysiaPillBadge(
                                text = if (hasDeepSeek) "对话 ✓" else "对话未配",
                                containerColor = if (hasDeepSeek) palette.pillTealBg else palette.pillPinkBg,
                                contentColor = if (hasDeepSeek) palette.pillTealFg else palette.pillPinkFg,
                            )
                            ElysiaPillBadge(
                                text = if (hasMiniMax) "语音 ✓" else "语音未配",
                                containerColor = if (hasMiniMax) palette.pillTealBg else palette.pillPurpleBg,
                                contentColor = if (hasMiniMax) palette.pillTealFg else palette.pillPurpleFg,
                            )
                        }
                    }
                }

                // 卡片一：DeepSeek 对话大模型 API
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "1. 对话大模型 API（DeepSeek）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        ElysiaPillBadge(
                            text = if (hasDeepSeek) "已配置" else "未配置",
                            containerColor = if (hasDeepSeek) palette.pillTealBg else palette.pillPinkBg,
                            contentColor = if (hasDeepSeek) palette.pillTealFg else palette.pillPinkFg,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (hasDeepSeek) "已保存 DeepSeek Key，重新输入可覆盖替换。" else "用于爱莉希雅对话、长期记忆提炼与日记生成。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = deepSeekKey,
                        onValueChange = { deepSeekKey = it },
                        label = { Text("DeepSeek API Key (sk-...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ElysiaGradientPillButton(
                            text = "保存 Key",
                            enabled = deepSeekKey.isNotBlank(),
                            onClick = {
                                vault.save(deepSeekKey.trim())
                                hasDeepSeek = vault.hasKey()
                                deepSeekKey = ""
                                deepSeekMsg = "DeepSeek Key 已加密保存 ♪"
                            },
                            modifier = Modifier.weight(1f),
                            verticalPadding = 9.dp,
                        )
                        OutlinedButton(
                            onClick = {
                                if (deepSeekKey.isNotBlank()) {
                                    vault.save(deepSeekKey.trim())
                                    hasDeepSeek = vault.hasKey()
                                    deepSeekKey = ""
                                }
                                testingDeepSeek = true
                                deepSeekMsg = null
                                scope.launch {
                                    val result = app.container.client.testConnection("deepseek-flash")
                                    testingDeepSeek = false
                                    deepSeekMsg = result.fold(
                                        onSuccess = { "对话接口连接成功 ♪" },
                                        onFailure = { it.message ?: "连接失败" },
                                    )
                                }
                            },
                            enabled = (deepSeekKey.isNotBlank() || hasDeepSeek) && !testingDeepSeek,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) { Text("测试连接") }
                    }
                    if (testingDeepSeek) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                    }
                    deepSeekMsg?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (hasDeepSeek) {
                        TextButton(onClick = {
                            vault.clear()
                            hasDeepSeek = false
                            deepSeekMsg = "已清除 DeepSeek Key"
                        }) {
                            Text("清除对话 Key", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                // 卡片二：MiniMax 云端语音合成 API
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "2. 云端语音 API（MiniMax TTS）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        ElysiaPillBadge(
                            text = if (hasMiniMax) "已配置" else "未配置",
                            containerColor = if (hasMiniMax) palette.pillTealBg else palette.pillPurpleBg,
                            contentColor = if (hasMiniMax) palette.pillTealFg else palette.pillPurpleFg,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (hasMiniMax) {
                            "已保存 MiniMax Key（当前音色 ID：$miniMaxVoiceId · 模型：$miniMaxModel）。无需连电脑即可随时播爱莉声音。"
                        } else {
                            "填写 MiniMax API Key 后即可在手机直连云端生成爱莉 02A 音色，首句约 0.5–1 秒极速开播。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = miniMaxKey,
                        onValueChange = { miniMaxKey = it },
                        label = { Text("MiniMax API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApiModelChip(
                            label = "极速 Turbo",
                            selected = miniMaxModel == SettingsStore.DEFAULT_MINIMAX_MODEL,
                            onClick = { scope.launch { settings.setMiniMaxModel(SettingsStore.DEFAULT_MINIMAX_MODEL) } },
                            modifier = Modifier.weight(1f),
                        )
                        ApiModelChip(
                            label = "高拟真 HD",
                            selected = miniMaxModel == SettingsStore.MINIMAX_MODEL_HD,
                            onClick = { scope.launch { settings.setMiniMaxModel(SettingsStore.MINIMAX_MODEL_HD) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ElysiaGradientPillButton(
                            text = "保存并启用",
                            enabled = miniMaxKey.isNotBlank() && !miniMaxBusy,
                            onClick = {
                                vault.saveMiniMaxKey(miniMaxKey.trim())
                                hasMiniMax = vault.hasMiniMaxKey()
                                miniMaxKey = ""
                                scope.launch { settings.setVoiceMode(SettingsStore.VOICE_MINIMAX) }
                                miniMaxMsg = "MiniMax Key 已加密保存，并自动切换为云端爱莉语音 ♪"
                            },
                            modifier = Modifier.weight(1f),
                            verticalPadding = 9.dp,
                        )
                        OutlinedButton(
                            onClick = {
                                if (miniMaxKey.isNotBlank()) {
                                    vault.saveMiniMaxKey(miniMaxKey.trim())
                                    hasMiniMax = vault.hasMiniMaxKey()
                                    miniMaxKey = ""
                                }
                                miniMaxBusy = true
                                miniMaxMsg = "正在上传爱莉 02A 纯净参考音并复刻音色…"
                                scope.launch {
                                    val res = app.container.miniMaxVoiceClient.cloneElysiaVoice(
                                        baseUrl = miniMaxUrl,
                                        voiceId = miniMaxVoiceId,
                                        model = miniMaxModel,
                                    )
                                    miniMaxBusy = false
                                    miniMaxMsg = res.fold(
                                        onSuccess = {
                                            settings.setVoiceMode(SettingsStore.VOICE_MINIMAX)
                                            "爱莉 02A 云端音色复刻成功 ♪（Voice ID: $miniMaxVoiceId）"
                                        },
                                        onFailure = { "复刻失败：${it.message ?: "请检查 Key 与网络"}" },
                                    )
                                }
                            },
                            enabled = (miniMaxKey.isNotBlank() || hasMiniMax) && !miniMaxBusy,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) { Text("一键复刻02A") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            enabled = hasMiniMax && !miniMaxBusy,
                            onClick = {
                                miniMaxMsg = "正在调用 MiniMax 试听爱莉声音…"
                                val ok = app.container.miniMaxVoiceClient.speak(
                                    text = "哎呀，云端声音也连上啦♪ 以后不管在哪，爱莉都能陪你说话哦。",
                                    baseUrl = miniMaxUrl,
                                    voiceId = miniMaxVoiceId,
                                    model = miniMaxModel,
                                ) { err ->
                                    miniMaxMsg = "试听失败：${err.message ?: "未知错误"}"
                                }
                                if (!ok) miniMaxMsg = "爱莉还在说话呢，听完再点吧♪"
                            },
                        ) { Text("🔊 试听云端语音") }

                        if (hasMiniMax) {
                            TextButton(onClick = {
                                vault.clearMiniMaxKey()
                                hasMiniMax = false
                                miniMaxMsg = "已清除 MiniMax 语音 Key"
                            }) {
                                Text("清除语音 Key", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (miniMaxBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    miniMaxMsg?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // 安全声明卡
                ElysiaGlassCard {
                    Text(
                        text = "所有 API Key 均采用 Android Keystore (AES-256-GCM) 加密保存在本机：不写日志、不进备份、不上传第三方中转服务器，请求全部由手机直连官方接口。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiModelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.pillPinkBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else palette.cardBorder,
        ),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(vertical = 7.dp).fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.pillPinkFg else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
