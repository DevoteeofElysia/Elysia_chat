package io.github.devoteeofelysia.companion.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val vault = app.container.keyVault
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    var hasKey by remember { mutableStateOf(vault.hasKey()) }
    var key by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "API 密钥",
                    subtitle = "仅加密保存在本机 Keystore",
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ElysiaGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "DeepSeek 连接凭证",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        ElysiaPillBadge(
                            text = if (hasKey) "已配置" else "未配置",
                            containerColor = if (hasKey) palette.pillTealBg else palette.pillPinkBg,
                            contentColor = if (hasKey) palette.pillTealFg else palette.pillPinkFg,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (hasKey) "已保存一个 Key，重新输入可替换。" else "还没有填写 API Key。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        label = { Text("sk-...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ElysiaGradientPillButton(
                            text = "保存",
                            enabled = key.isNotBlank(),
                            onClick = {
                                vault.save(key.trim())
                                hasKey = vault.hasKey()
                                key = ""
                                message = "已保存"
                            },
                            modifier = Modifier.weight(1f),
                            verticalPadding = 9.dp,
                        )
                        OutlinedButton(
                            onClick = {
                                vault.save(key.trim())
                                hasKey = vault.hasKey()
                                testing = true
                                message = null
                                scope.launch {
                                    val result = app.container.client.testConnection("deepseek-flash")
                                    testing = false
                                    message = result.fold(
                                        onSuccess = { "连接成功♪" },
                                        onFailure = { it.message ?: "连接失败" },
                                    )
                                }
                            },
                            enabled = key.isNotBlank() && !testing,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) { Text("测试连接") }
                    }
                    if (testing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        )
                    }
                    message?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                ElysiaGlassCard {
                    Text(
                        text = "Key 只用 Android Keystore 加密保存在这台手机上：不写日志、不进备份、不参与开源。请求直连 api.deepseek.com，不经过任何中间服务器。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasKey) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = {
                            vault.clear()
                            hasKey = false
                            message = "已清除"
                        }) {
                            Text("清除当前 Key", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
