package com.minimax.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimax.music.api.LlmApi
import com.minimax.music.api.MiniMaxApi
import com.minimax.music.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context.applicationContext) }
    val llmClient = remember { LlmApi.newClient() }
    val minimaxClient = remember { MiniMaxApi() }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { tab = 0 }, modifier = Modifier.weight(1f)) {
                Text(if (tab == 0) "● 生成音乐" else "生成音乐")
            }
            OutlinedButton(onClick = { tab = 1 }, modifier = Modifier.weight(1f)) {
                Text(if (tab == 1) "● 设置" else "设置")
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        when (tab) {
            0 -> GenerateScreen(settings, llmClient, minimaxClient)
            else -> SettingsScreen(settings)
        }
    }
}

// ============ 生成页 ============

@Composable
fun GenerateScreen(
    settings: SettingsStore,
    llmClient: okhttp3.OkHttpClient,
    minimaxClient: MiniMaxApi,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var idea by rememberSaveable { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var resultInfo by remember { mutableStateOf("") }
    var doneFile by remember { mutableStateOf<File?>(null) }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument()) { uri ->
        if (uri != null) {
            try {
                val f = doneFile
                if (f != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        f.inputStream().use { it.copyTo(out) }
                    }
                    statusText = "✅ 已保存到所选文件夹"
                }
            } catch (e: Exception) {
                statusText = "保存失败：${e.message}"
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("创作想法", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = idea,
            onValueChange = { idea = it },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            placeholder = { Text("例：一首关于夏天夜晚的中文流行歌，慵懒、治愈，木吉他与轻电子，男声") },
            enabled = !generating,
            minLines = 4,
        )

        Text("参数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OptionDropdown("模型", listOf("music-3.0", "music-3.0-free"), settings.model) {
            settings.model = it
        }
        OptionDropdown("采样率", listOf("44100", "32000", "24000", "16000"), settings.sampleRate) {
            settings.sampleRate = it
        }
        OptionDropdown("音频格式", listOf("wav", "mp3", "pcm"), settings.format) {
            settings.format = it
        }
        OptionDropdown("歌曲时长", listOf("standard", "short", "long"), settings.duration) {
            settings.duration = it
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("纯音乐（无歌词）", modifier = Modifier.weight(1f))
            Switch(
                checked = settings.instrumental,
                onCheckedChange = {
                    settings.instrumental = it
                    resultInfo = ""
                },
                enabled = !generating,
            )
        }

        Button(
            onClick = {
                scope.launch {
                    generating = true
                    doneFile = null
                    resultInfo = ""
                    statusText = "正在构思…"
                    try {
                        if (settings.minimaxKey.isBlank()) {
                            statusText = "❌ 请先到「设置」页填写 MiniMax API Key"
                            return@launch
                        }
                        if (settings.llmKey.isBlank()) {
                            statusText = "❌ 请先到「设置」页填写优化模型 API Key"
                            return@launch
                        }
                        if (idea.isBlank()) {
                            statusText = "❌ 请先填写创作想法"
                            return@launch
                        }
                        statusText = "① 大模型正在把你的想法转成音乐参数…"
                        val llm = withContext(Dispatchers.IO) {
                            LlmApi(llmClient).transform(
                                idea = idea,
                                instrumental = settings.instrumental,
                                duration = settings.duration,
                                baseUrl = settings.llmBase,
                                apiKey = settings.llmKey,
                                model = settings.llmModel,
                            )
                        }
                        statusText = "② 已生成参数，正在调用 ${settings.model} 生成音乐…"
                        val song = withContext(Dispatchers.IO) {
                            minimaxClient.generate(
                                baseUrl = settings.minimaxBase,
                                apiKey = settings.minimaxKey,
                                model = settings.model,
                                prompt = llm.prompt,
                                lyrics = llm.lyrics,
                                instrumental = settings.instrumental,
                                sampleRate = settings.sampleRate,
                                format = settings.format,
                                onStatus = { s -> statusText = "③ $s" },
                            )
                        }
                        val ext = settings.format
                        val tmp = File(context.cacheDir, "minimax_music_${System.currentTimeMillis()}.$ext")
                        withContext(Dispatchers.IO) { minimaxClient.download(song.audioUrl, tmp) }
                        doneFile = tmp
                        resultInfo = "🎵 时长 ${song.durationMs / 1000} 秒 · 采样率 ${song.sampleRate} Hz"
                        statusText = "✅ 生成完成！点下方按钮保存到手机"
                    } catch (e: Exception) {
                        statusText = "❌ ${e.message}"
                    } finally {
                        generating = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !generating,
        ) {
            Text(if (generating) "生成中…" else "生成音乐")
        }

        if (generating) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(statusText, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        } else if (statusText.isNotEmpty()) {
            Text(statusText, fontSize = 13.sp)
        }

        if (doneFile != null) {
            resultInfo.let { Text(it, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { doneFile?.let { saver.launch(it.name) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("💾 保存到本地…")
            }
            Text(
                "保存时会弹出系统文件选择框，可用质感文件等第三方管理器选任意文件夹。",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

// ============ 设置页 ============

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
            "设置自动保存。\n生成流程：你的想法 → 优化大模型转为 prompt/歌词 → MiniMax music-3.0 生成 → 下载 → 保存。",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

// ============ 下拉选择 ============

@Composable
fun OptionDropdown(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label：$selected")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(opt) }, onClick = { onSelect(opt); open = false })
            }
        }
    }
}

// 简单的持有类，避免在 Composable 签名里直接依赖 OkHttpClient 类型
