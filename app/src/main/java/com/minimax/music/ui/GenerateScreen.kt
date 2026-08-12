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
import androidx.compose.material3.TextButton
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
 * 生成页：
 * 用户输入想法（可长可短）+ 自己写歌词 → AI 按自定义精简指令压缩到字数限制内（可再手改）
 * → 确认后调用 MiniMax 生成音乐 → 保存。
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
    var userLyrics by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var lyrics by rememberSaveable { mutableStateOf("") }
    var currentTs by rememberSaveable { mutableStateOf(0L) }
    var working by remember { mutableStateOf(false) }
    var paramsReady by rememberSaveable { mutableStateOf(false) }
    var statusText by rememberSaveable { mutableStateOf("") }
    var resultInfo by rememberSaveable { mutableStateOf("") }
    var doneFile by remember { mutableStateOf<File?>(null) }
    var showOptInstr by rememberSaveable { mutableStateOf(false) }

    // 历史"再次生成"回填
    LaunchedEffect(reuse) {
        val r = reuse ?: return@LaunchedEffect
        idea = r.idea
        userLyrics = r.userLyrics
        prompt = r.prompt
        lyrics = r.lyrics
        settings.model = r.model
        settings.sampleRate = r.sampleRate
        settings.format = r.format
        settings.duration = r.duration
        settings.instrumental = r.instrumental
        if (r.optInstr.isNotBlank()) settings.optimizePrompt = r.optInstr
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
        // ===== 输入区 =====
        Text("创作想法（可长可短）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = idea,
            onValueChange = { idea = it },
            modifier = Modifier.fillMaxWidth().height(100.dp),
            placeholder = { Text("例：一首关于夏天夜晚的中文流行歌，慵懒治愈，木吉他与轻电子，男声（写几行详细描述也行）") },
            enabled = !working,
            minLines = 3,
        )

        if (!settings.instrumental) {
            Text("歌词（你自己写，AI 会精简到 3500 字符内）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = userLyrics,
                onValueChange = { userLyrics = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                enabled = !working,
                minLines = 6,
                placeholder = { Text("[Verse]\n第一句歌词\n第二句歌词\n\n[Chorus]\n…") },
                supportingText = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CharCounter(userLyrics.length, 3500, Modifier.weight(1f))
                        if (userLyrics.length > 3500) {
                            Text(
                                " 已超限，AI 会帮你压缩",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                },
            )
        }

        // 优化指令（可调整，默认收起）
        Column {
            TextButton(onClick = { showOptInstr = !showOptInstr }) {
                Text(if (showOptInstr) "▾ 优化指令（可调整）" else "▸ 优化指令（可调整）", color = MaterialTheme.colorScheme.primary)
            }
            if (showOptInstr) {
                OutlinedTextField(
                    value = settings.optimizePrompt,
                    onValueChange = { settings.optimizePrompt = it },
                    modifier = Modifier.fillMaxWidth().height(150.dp),
                    enabled = !working,
                    minLines = 6,
                    placeholder = { Text("告诉 AI 如何精简 prompt 和歌词…") },
                )
                Text(
                    "AI 会按这段指令压缩：prompt ≤2000 字符、歌词 ≤3500 字符。改完自动保存。",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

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
                    prompt = ""; lyrics = ""; userLyrics = ""
                    resultInfo = ""
                },
                enabled = !working,
            )
        }

        // ===== ① 精简 =====
        Button(
            onClick = {
                scope.launch {
                    working = true
                    doneFile = null
                    resultInfo = ""
                    statusText = "⏳ AI 正在按字数要求精简…"
                    try {
                        if (settings.minimaxKey.isBlank()) { statusText = "❌ 请先到「设置」页填写 MiniMax API Key"; return@launch }
                        if (settings.llmKey.isBlank()) { statusText = "❌ 请先到「设置」页填写优化模型 API Key"; return@launch }
                        if (idea.isBlank()) { statusText = "❌ 请先填写创作想法"; return@launch }
                        val llm = withContext(Dispatchers.IO) {
                            LlmApi(llmClient).transform(
                                idea = idea,
                                userLyrics = userLyrics,
                                instrumental = settings.instrumental,
                                duration = settings.duration,
                                optimizeInstruction = settings.optimizePrompt,
                                baseUrl = settings.llmBase,
                                apiKey = settings.llmKey,
                                model = settings.llmModel,
                            )
                        }
                        prompt = llm.prompt
                        lyrics = llm.lyrics
                        paramsReady = true
                        currentTs = history.add(
                            HistoryStore.Record(
                                ts = System.currentTimeMillis(),
                                idea = idea,
                                userLyrics = userLyrics,
                                optInstr = settings.optimizePrompt,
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
                        val overPrompt = if (llm.prompt.length > 2000) "⚠️ prompt 仍超 2000，请手动删减或重新精简" else ""
                        val overLyrics = if (!settings.instrumental && llm.lyrics.length > 3500) "⚠️ 歌词仍超 3500，请手动删减" else ""
                        statusText = "✅ 精简完成！${overPrompt}${overLyrics}".trimEnd()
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
            Text("① AI 精简 prompt 与歌词")
        }

        // ===== 精简结果（可手改）=====
        if (paramsReady) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("精简后的 prompt", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        CharCounter(prompt.length, 2000)
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        enabled = !working,
                        minLines = 4,
                    )
                    if (!settings.instrumental) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("精简后的歌词", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            CharCounter(lyrics.length, 3500)
                        }
                        OutlinedTextField(
                            value = lyrics,
                            onValueChange = { lyrics = it },
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            enabled = !working,
                            minLines = 8,
                        )
                    }
                }
            }

            // ===== ② 生成音乐 =====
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
                            if (currentTs != 0L) history.updateStatus(currentTs, "success")
                        } catch (e: Exception) {
                            statusText = "❌ ${e.message}"
                            if (currentTs != 0L) history.updateStatus(currentTs, "failed", e.message ?: "")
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
