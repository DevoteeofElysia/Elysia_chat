package io.github.devoteeofelysia.companion.ui.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val settings = app.container.settings
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    var step by remember { mutableIntStateOf(0) }
    var key by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(app.container.keyVault.hasKey()) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        message = if (granted) "通知已开启♪" else "没关系，之后能在设置里补上。"
    }

    ElysiaBackdrop {
        Scaffold(containerColor = Color.Transparent) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .padding(horizontal = 22.dp, vertical = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ElysiaAvatar(size = 48.dp, ringWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "爱莉希雅 · 陪伴",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "初见见面礼",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.subtitleColor,
                        )
                    }
                    ElysiaPillBadge(
                        text = "${step + 1} / 4",
                        containerColor = palette.pillPinkBg,
                        contentColor = palette.pillPinkFg,
                    )
                }

                Spacer(Modifier.height(22.dp))

                ElysiaGlassCard {
                    when (step) {
                        0 -> DisclaimerStep()
                        1 -> KeyStep(
                            key = key,
                            onKeyChange = { key = it },
                            hasKey = hasKey,
                            testing = testing,
                            message = message,
                            onSave = {
                                app.container.keyVault.save(key.trim())
                                hasKey = app.container.keyVault.hasKey()
                                key = ""
                                message = "已保存"
                            },
                            onTest = {
                                app.container.keyVault.save(key.trim())
                                hasKey = app.container.keyVault.hasKey()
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
                        )

                        2 -> NotifyStep(
                            granted = CompanionNotifier.hasPermission(context),
                            message = message,
                            onRequest = {
                                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            },
                        )

                        else -> BatteryStep(
                            onOpenSettings = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (step > 0) {
                        TextButton(onClick = { step -= 1 }) { Text("上一步") }
                    } else {
                        Spacer(Modifier.height(0.dp))
                    }
                    ElysiaGradientPillButton(
                        text = if (step < 3) "下一步" else "开始陪伴♪",
                        onClick = {
                            if (step < 3) {
                                step += 1
                            } else {
                                scope.launch {
                                    settings.setOnboardingDone(true)
                                    onDone()
                                }
                            }
                        },
                        horizontalPadding = 22.dp,
                        verticalPadding = 11.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun DisclaimerStep() {
    Column {
        Text("同人声明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            "这是一个非官方、非商业的同人作品，与米哈游无任何关联。\n\n" +
                "角色「爱莉希雅」及相关美术素材版权归米哈游所有，仅用于个人自用。\n\n" +
                "应用不收集任何数据；聊天内容只发给你自己配置的 DeepSeek API，Key 加密保存在本机。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun KeyStep(
    key: String,
    onKeyChange: (String) -> Unit,
    hasKey: Boolean,
    testing: Boolean,
    message: String?,
    onSave: () -> Unit,
    onTest: () -> Unit,
) {
    Column {
        Text("填一个 API Key", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "去 platform.deepseek.com 建一个 Key，粘贴到这里。它只会加密存在这台手机上。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = key,
            onValueChange = onKeyChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (hasKey) "已保存，重新输入可替换" else "sk-...") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onSave, enabled = key.isNotBlank()) { Text("保存") }
            OutlinedButton(onClick = onTest, enabled = key.isNotBlank() && !testing) {
                Text(if (testing) "测试中…" else "测试连接")
            }
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "也可以先跳过，进应用后从左上角菜单 → API 密钥里填。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun NotifyStep(granted: Boolean, message: String?, onRequest: () -> Unit) {
    Column {
        Text("通知权限", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "早晚问候、久未联系的召唤、你自己设的提醒，都要靠通知才能送到你面前。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            if (granted) "通知已开启♪" else "通知还没有开启。",
            style = MaterialTheme.typography.bodyMedium,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(10.dp))
        if (!granted) {
            Button(onClick = onRequest) { Text("开启通知") }
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BatteryStep(onOpenSettings: () -> Unit) {
    Column {
        Text("后台与电池", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "国产 ROM（vivo / iQOO、小米等）会杀后台，导致早安、晚安和你设的提醒不准时。\n\n" +
                "建议在系统设置里：允许自启动、电池不优化、允许后台弹出界面。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        OutlinedButton(onClick = onOpenSettings) { Text("打开电池优化设置") }
    }
}
