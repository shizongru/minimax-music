package com.minimax.music.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimax.music.api.LlmApi
import com.minimax.music.api.MiniMaxApi
import com.minimax.music.data.HistoryStore
import com.minimax.music.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 生成页：两段式流程
 * ① 大模型把想法转为 prompt + 歌词（可编辑，带字数统计）
 * ② 确认后调用 MiniMax 生成音乐 → 保存
 */
@Composable
fun GenerateScreen(
    settings: SettingsStore,
    history: HistoryStore,
    llmClient: okhttp3.OkHttpClient,
    minimaxClient: MiniMaxApi,
    reuse: HistoryStore.Record? = null,
    onReuseConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var idea by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var lyrics by rememberSaveable { mutableStateOf("") }
    var currentTs by rememberSaveable { mutableStateOf(0L) }
    var working by remember { mutableStateOf(false) }   // 步骤进行中
    var paramsReady by rememberSaveable { mutableStateOf(false) }
    var statusText by rememberSaveable { mutableStateOf("") }
    var resultInfo by rememberSaveable { mutableStateOf("") }
    var doneFile by remember { mutableStateOf<File?>(null) }

    // 历史"再次生成"回填
    LaunchedEffect(reuse) {
        val r = reuse ?: return@LaunchedEffect
        idea = r.idea
        prompt = r.prompt
        lyrics = r.lyrics
        settings.model = r.model
        settings.sampleRate = r.sampleRate
        settings.format = r.format
        settings.duration = r.duration
        settings.instrumental = r.instrumental
        paramsReady = true
        doneFile = null
        resultInfo = ""
        statusText = "已从历史加载配置，可修改后直接点「生成音乐」"
        onReuseConsumed()
    }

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
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("例：一首关于夏天夜晚的中文流行歌，慵懒、治愈，木吉他与轻电子，男声") },
            enabled = !working,
            minLines = 3,
        )

        Text("参数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OptionDropdown("模型", listOf("music-3.0", "music-3.0-free"), settings.model) { settings.model = it }
        OptionDropdown("采样率", listOf("44100", "32000", "24000", "16000"), settings.sampleRate) { settings.sampleRate = it }
        OptionDropdown("音频格式", listOf("wav", "mp3", "pcm"), settings.format) { settings.format = it }
        OptionDropdown("歌曲时长", listOf("standard", "short", "long"), settings.duration) { settings.duration = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("纯音乐（无歌词）", modifier = Modifier.weight(1f))
            Switch(
                checked = settings.instrumental,
                onCheckedChange = {
                    settings.instrumental = it
                    paramsReady = false
                    prompt = ""; lyrics = ""
                    resultInfo = ""
                },
                enabled = !working,
            )
        }

        // ① 生成歌词与参数
        Button(
            onClick = {
                scope.launch {
                    working = true
                    doneFile = null
                    resultInfo = ""
                    statusText = "⏳ 大模型正在构思歌词与参数…"
                    try {
                        if (settings.minimaxKey.isBlank()) { statusText = "❌ 请先到「设置」页填写 MiniMax API Key"; return@launch }
                        if (settings.llmKey.isBlank()) { statusText = "❌ 请先到「设置」页填写优化模型 API Key"; return@launch }
                        if (idea.isBlank()) { statusText = "❌ 请先填写创作想法"; return@launch }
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
                        prompt = llm.prompt
                        lyrics = llm.lyrics
                        paramsReady = true
                        // 写入历史
                        currentTs = history.add(
                            HistoryStore.Record(
                                ts = System.currentTimeMillis(),
                                idea = idea,
                                prompt = llm.prompt,
                                lyrics = llm.lyrics,
                                model = settings.model,
                                sampleRate = settings.sampleRate,
                                format = settings.format,
                                duration = settings.duration,
                                instrumental = settings.instrumental,
                                status = "draft",
                                error = "",
                            )
                        )
                        statusText = "✅ 已生成！可修改下方 prompt 与歌词，然后点「生成音乐」"
                    } catch (e: Exception) {
                        statusText = "❌ ${e.message}"
                    } finally {
                        working = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !working,
        ) {
            Text("① 生成歌词与参数")
        }

        // 可编辑区
        if (paramsReady) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("风格描述（prompt）", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        CharCounter(prompt.length, 2000)
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        enabled = !working,
                        minLines = 4,
                    )
                    if (!settings.instrumental) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("歌词（可修改）", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            CharCounter(lyrics.length, 3500)
                        }
                        OutlinedTextField(
                            value = lyrics,
                            onValueChange = { lyrics = it },
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                            enabled = !working,
                            minLines = 8,
                            placeholder = { Text("[Verse]\n第一句歌词\n…") },
                        )
                    }
                }
            }

            // ② 生成音乐
            Button(
                onClick = {
                    scope.launch {
                        working = true
                        doneFile = null
                        resultInfo = ""
                        statusText = "② 正在调用 ${settings.model} 生成音乐…"
                        try {
                            val song = withContext(Dispatchers.IO) {
                                minimaxClient.generate(
                                    baseUrl = settings.minimaxBase,
                                    apiKey = settings.minimaxKey,
                                    model = settings.model,
                                    prompt = prompt,
                                    lyrics = lyrics,
                                    instrumental = settings.instrumental,
                                    sampleRate = settings.sampleRate,
                                    format = settings.format,
                                    onStatus = { s -> statusText = "⏳ $s" },
                                )
                            }
                            val ext = settings.format
                            val tmp = File(context.cacheDir, "minimax_music_${System.currentTimeMillis()}.$ext")
                            withContext(Dispatchers.IO) { minimaxClient.download(song.audioUrl, tmp) }
                            doneFile = tmp
                            resultInfo = "🎵 时长 ${song.durationMs / 1000} 秒 · 采样率 ${song.sampleRate} Hz"
                            statusText = "✅ 生成完成！点下方按钮保存到手机"
                            if (currentTs != 0L) {
                                history.updateStatus(currentTs, "success")
                            }
                        } catch (e: Exception) {
                            statusText = "❌ ${e.message}"
                            if (currentTs != 0L) {
                                history.updateStatus(currentTs, "failed", e.message ?: "")
                            }
                        } finally {
                            working = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !working,
            ) {
                Text("② 生成音乐")
            }
        }

        if (working) {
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

/** 时间格式化 */
fun formatTs(ts: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
