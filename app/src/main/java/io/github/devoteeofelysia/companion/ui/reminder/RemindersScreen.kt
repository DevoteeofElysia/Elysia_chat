package io.github.devoteeofelysia.companion.ui.reminder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.reminder.ReminderTime
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.ReminderRinger
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
import io.github.devoteeofelysia.companion.ui.alarm.ReminderAlarmActivity
import java.time.LocalTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.reminderDao()
    val scope = rememberCoroutineScope()

    val reminders by remember { dao.observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ReminderEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("提醒") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = { TextButton(onClick = { creating = true }) { Text("添加") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            if (reminders.isEmpty()) {
                Text(
                    text = "还没有提醒。点右上角「添加」，写个事件、挑几个时间点，" +
                        "到点她会按事件内容用她自己的语气叫你。",
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn {
                    items(reminders, key = { it.id }) { reminder ->
                        ReminderRow(
                            reminder = reminder,
                            onToggle = { enabled ->
                                scope.launch {
                                    val updated = reminder.copy(enabled = enabled)
                                    dao.update(updated)
                                    ReminderScheduler.schedule(context, updated)
                                }
                            },
                            onClick = { editing = reminder },
                            onTest = if (BuildConfig.DEBUG) {
                                {
                                    if (reminder.ring) {
                                        ReminderRinger.ring(context, 30)
                                        context.startActivity(
                                            android.content.Intent(context, ReminderAlarmActivity::class.java)
                                                .putExtra(ReminderAlarmActivity.EXTRA_TITLE, reminder.title)
                                                .putExtra(
                                                    ReminderAlarmActivity.EXTRA_TEXT,
                                                    "这是一条测试闹铃，约 30 秒后自己停，也可以点「关闭」或往下划♪",
                                                )
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } else {
                                        CompanionNotifier.showReminder(
                                            context = context,
                                            notificationId = reminder.id.toInt(),
                                            eventTitle = reminder.title,
                                            text = "这是一条测试消息，像微信一样看着它自己收起来就好♪",
                                            ring = false,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        ReminderDialog(
            initial = null,
            onDismiss = { creating = false },
            onSave = { reminder ->
                scope.launch {
                    val id = dao.insert(reminder)
                    ReminderScheduler.schedule(context, reminder.copy(id = id))
                }
                creating = false
            },
            onDelete = null,
        )
    }

    editing?.let { current ->
        ReminderDialog(
            initial = current,
            onDismiss = { editing = null },
            onSave = { reminder ->
                scope.launch {
                    dao.update(reminder)
                    ReminderScheduler.schedule(context, reminder)
                }
                editing = null
            },
            onDelete = {
                scope.launch {
                    ReminderScheduler.cancel(context, current.id)
                    dao.delete(current)
                }
                editing = null
            },
        )
    }
}

@Composable
private fun ReminderRow(
    reminder: ReminderEntity,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onTest: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = ReminderTime.describe(reminder),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = if (reminder.ring) "闹铃 · 全屏响铃 30 秒" else "消息 · 横幅提示音",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        if (onTest != null) {
            TextButton(onClick = onTest) { Text("试") }
        }
        Switch(checked = reminder.enabled, onCheckedChange = onToggle)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDialog(
    initial: ReminderEntity?,
    onDismiss: () -> Unit,
    onSave: (ReminderEntity) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var repeatType by remember { mutableStateOf(initial?.repeatType ?: "daily") }
    var weekdays by remember { mutableStateOf(ReminderTime.parseWeekdays(initial?.weekdays ?: "")) }
    var times by remember { mutableStateOf(ReminderTime.parseTimes(initial?.times ?: "08:00")) }
    var mode by remember { mutableStateOf(if (initial?.ring == true) "alarm" else "message") }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加提醒" else "编辑提醒") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("事件（比如：吃药、开会、叫我起床）") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2,
                )

                Spacer(Modifier.height(12.dp))
                Text("重复", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("once" to "一次性", "daily" to "每天", "weekly" to "每周").forEach { (value, label) ->
                        FilterChip(
                            selected = repeatType == value,
                            onClick = { repeatType = value },
                            label = { Text(label) },
                        )
                    }
                }

                if (repeatType == "weekly") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..7).forEach { day ->
                            FilterChip(
                                selected = day in weekdays,
                                onClick = {
                                    weekdays = if (day in weekdays) weekdays - day else weekdays + day
                                },
                                label = { Text(ReminderTime.weekdayLabel(day)) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("时间点", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    times.forEach { time ->
                        AssistChip(
                            onClick = { times = times - time },
                            label = { Text(time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + " ×") },
                        )
                    }
                    TextButton(onClick = { showTimePicker = true }) { Text("+ 时间") }
                }

                Spacer(Modifier.height(10.dp))
                Text("模式", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "message",
                        onClick = { mode = "message" },
                        label = { Text("消息") },
                    )
                    FilterChip(
                        selected = mode == "alarm",
                        onClick = { mode = "alarm" },
                        label = { Text("闹铃") },
                    )
                }
                Text(
                    text = if (mode == "message") {
                        "顶部横幅 + 提示音，几秒后自己收起，可以划走。"
                    } else {
                        "全屏弹出 + 响铃约 30 秒后自动停，也可以点「关闭」或往下划。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val now = System.currentTimeMillis()
                    onSave(
                        ReminderEntity(
                            id = initial?.id ?: 0,
                            title = title.trim(),
                            repeatType = repeatType,
                            weekdays = weekdays.sorted().joinToString(","),
                            times = ReminderTime.formatTimes(times),
                            onceDate = initial?.onceDate,
                            notify = true,
                            ring = mode == "alarm",
                            enabled = initial?.enabled ?: true,
                            lastFiredAt = initial?.lastFiredAt,
                            createdAt = initial?.createdAt ?: now,
                        )
                    )
                },
                enabled = title.isNotBlank() && times.isNotEmpty() &&
                    (repeatType != "weekly" || weekdays.isNotEmpty()),
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = LocalTime.of(pickerState.hour, pickerState.minute)
                    if (picked !in times) times = (times + picked).sorted()
                    showTimePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            },
            text = { TimePicker(state = pickerState) },
        )
    }
}
