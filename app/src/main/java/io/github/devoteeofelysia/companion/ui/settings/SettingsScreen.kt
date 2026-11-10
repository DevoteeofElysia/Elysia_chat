package io.github.devoteeofelysia.companion.ui.settings

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.NotificationRunner
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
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
    val voiceUrl by remember { settings.voiceUrl }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_URL)
    val voiceRef by remember { settings.voiceRef }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_REF)
    val voicePrompt by remember { settings.voicePrompt }
        .collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_VOICE_PROMPT)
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("设置") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            SectionTitle("主动通知")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("早晚问候与召回", style = MaterialTheme.typography.bodyLarge)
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
                Spacer(Modifier.height(10.dp))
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

            Spacer(Modifier.height(8.dp))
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
                "提醒分两种模式：消息是微信式横幅 + 提示音；闹铃会全屏弹出并响约 30 秒后自动停。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Text(
                "vivo / iQOO 如果锁屏时收不到，去 设置 → 应用 → 爱莉希雅 → 权限 里允许「锁屏显示」。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("语音")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动朗读", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "打开后她一边输出一边读，不用点。用系统 TTS，离线、不花 API 钱。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = ttsEnabled,
                    onCheckedChange = { value ->
                        scope.launch { settings.setTtsEnabled(value) }
                        if (!value) {
                            app.container.tts.stop()
                            app.container.voiceClient.stop()
                        }
                    },
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("音色", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = voiceMode == SettingsStore.VOICE_SYSTEM,
                    onClick = { scope.launch { settings.setVoiceMode(SettingsStore.VOICE_SYSTEM) } },
                    label = { Text("系统女声") },
                )
                FilterChip(
                    selected = voiceMode == SettingsStore.VOICE_ELYSIA,
                    onClick = { scope.launch { settings.setVoiceMode(SettingsStore.VOICE_ELYSIA) } },
                    label = { Text("爱莉（局域网）") },
                )
            }
            if (voiceMode == SettingsStore.VOICE_ELYSIA) {
                Text(
                    "需要电脑上跑着 GPT-SoVITS 服务（E:\\GPT-SoVITS\\v2pp）。连不上时会自动退回系统女声。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        voiceTest = "测试中…"
                        app.container.voiceClient.speak(
                            "测试一下，听得见吗？",
                            voiceUrl,
                            voiceRef,
                            voicePrompt,
                        ) { error ->
                            voiceTest = "连接失败：${error.message ?: error.javaClass.simpleName}"
                        }
                        scope.launch {
                            kotlinx.coroutines.delay(1200)
                            if (voiceTest == "测试中…") voiceTest = "已发送，能听到声音就说明通了"
                        }
                    }) { Text("试听一句") }
                    voiceTest?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                Spacer(Modifier.height(16.dp))
                Text("调试", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Row {
                    TextButton(onClick = {
                        NotificationScheduler.runNow(context, NotificationRunner.MORNING)
                    }) { Text("发一条早安") }
                    TextButton(onClick = {
                        NotificationScheduler.runNow(context, NotificationRunner.RECONNECT)
                    }) { Text("召回检查") }
                    TextButton(onClick = {
                        scope.launch { app.container.diaryEngine.generateAuto() }
                    }) { Text("生成日记") }
                    TextButton(onClick = {
                        scope.launch { settings.setOnboardingDone(false) }
                    }) { Text("重新看引导") }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("数据")
            Text(
                "原始消息保留 7 天，到期自动清理（启动时 + 每天定时清理）；清理不影响事实、摘要和日记。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "备份是加密文件（口令 + AES-GCM），含事实 / 摘要 / 向量 / 日记 / 提醒 / 设置，" +
                    "不含原始聊天和 API Key。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row {
                Button(
                    onClick = {
                        backupMessage = null
                        createDoc.launch("elysia-backup-${app.container.today()}.zip")
                    },
                    enabled = !working,
                ) { Text("导出备份") }
                Spacer(Modifier.height(0.dp))
                Text("  ")
                OutlinedButton(
                    onClick = {
                        backupMessage = null
                        openDoc.launch(arrayOf("*/*"))
                    },
                    enabled = !working,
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
            Text(
                "备份文件是 .zip 后缀的加密包（不是普通压缩包，打不开是正常的），恢复时在「压缩包」分类里选它。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "恢复会覆盖当前记忆；覆盖前会自动在应用私有目录存一份快照。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("关于")
            Text(
                "爱莉希雅 · 陪伴 v${BuildConfig.VERSION_NAME}\n非官方同人作品，角色版权归米哈游所有，仅个人非商业使用。\n开源协议 MIT。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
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
                            val result = if (export) {
                                app.container.backupManager.export(uri, pw)
                            } else {
                                app.container.backupManager.restore(uri, pw)
                            }
                            working = false
                            backupMessage = result.fold(
                                onSuccess = { count ->
                                    if (export) "已导出 $count 条记录♪" else "已恢复 $count 条记录♪"
                                },
                                onFailure = { t ->
                                    if (!export) {
                                        java.util.Arrays.fill(pw, '\u0000')
                                    }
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
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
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
