package com.minimax.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimax.music.data.SettingsStore

@Composable
fun SettingsScreen(settings: SettingsStore) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("MiniMax（音乐生成）", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = settings.minimaxKey,
                    onValueChange = { settings.minimaxKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API Key") },
                    placeholder = { Text("platform.minimaxi.com 获取") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.minimaxBase,
                    onValueChange = { settings.minimaxBase = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("接口地址") },
                    singleLine = true,
                )
                Text("默认 https://api.minimaxi.com/v1，一般不用改。", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("优化大模型（把想法转成音乐参数）", fontWeight = FontWeight.Bold)
                Text("任意 OpenAI 兼容接口（deepseek / kimi / glm 等）", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                OutlinedTextField(
                    value = settings.llmKey,
                    onValueChange = { settings.llmKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.llmBase,
                    onValueChange = { settings.llmBase = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("接口地址") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.llmModel,
                    onValueChange = { settings.llmModel = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("模型名") },
                    placeholder = { Text("deepseek-chat") },
                    singleLine = true,
                )
            }
        }

        Text(
            "设置自动保存。\n生成流程：你的想法 → 优化大模型转为 prompt/歌词（可编辑）→ MiniMax music-3.0 生成 → 下载 → 保存。\n\n历史记录保存你的每次配置，永不自动删除。",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}
