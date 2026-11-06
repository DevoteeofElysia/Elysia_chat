package io.github.devoteeofelysia.companion.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.CompanionApp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val vault = app.container.keyVault
    val scope = rememberCoroutineScope()

    var hasKey by remember { mutableStateOf(vault.hasKey()) }
    var key by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("API 设置") },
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
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = if (hasKey) "已保存一个 Key，重新输入可替换。" else "还没有填写 API Key。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("sk-...") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Row {
                Button(
                    onClick = {
                        vault.save(key.trim())
                        hasKey = vault.hasKey()
                        key = ""
                        message = "已保存"
                    },
                    enabled = key.isNotBlank(),
                ) { Text("保存") }
                Spacer(Modifier.width(12.dp))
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
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Key 只用 Android Keystore 加密保存在这台手机上：不写日志、不进备份、不参与开源。" +
                    "请求直连 api.deepseek.com，不经过任何中间服务器。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )

            if (hasKey) {
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = {
                    vault.clear()
                    hasKey = false
                    message = "已清除"
                }) {
                    Text("清除 Key", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
