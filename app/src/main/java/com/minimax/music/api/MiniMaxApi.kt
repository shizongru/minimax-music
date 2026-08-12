package com.minimax.music.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * MiniMax music-3.0 音乐生成接口。
 * 流程：POST /music_generation → status=1 时每 10s 重试同一请求 → status=2 拿到 audio_url → 下载。
 */
class MiniMaxApi(private val client: OkHttpClient = newClient()) {

    data class SongResult(val audioUrl: String, val durationMs: Long, val sampleRate: Int)

    /**
     * 生成音乐（含合成中轮询，最多约 6 分钟）。
     */
    fun generate(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        lyrics: String,
        instrumental: Boolean,
        sampleRate: String,
        format: String,
        onStatus: (String) -> Unit,
    ): SongResult {
        val audioSetting = JSONObject()
            .put("sample_rate", sampleRate.toInt())
            .put("format", format)
            .put("bitrate", if (format == "mp3") 128000 else 256000)

        val payload = JSONObject()
            .put("model", model)
            .put("prompt", prompt)
            .put("audio_setting", audioSetting)
            .put("output_format", "url")
        if (instrumental) {
            payload.put("is_instrumental", true)
        } else if (lyrics.isNotBlank()) {
            payload.put("lyrics", lyrics)
        } else {
            // 歌词留空：交给 MiniMax 内置自动写词（用户歌词不经 AI，此处是 MiniMax 自带能力）
            payload.put("lyrics_optimizer", true)
        }

        var attempt = 0
        while (true) {
            attempt++
            val resp = post(baseUrl, apiKey, payload)
            val base = resp.optJSONObject("base_resp") ?: JSONObject()
            val code = base.optInt("status_code", 0)
            if (code != 0) {
                val msg = base.optString("status_msg", "未知错误")
                throw ApiException(minimaxError(code, msg))
            }
            val data = resp.optJSONObject("data") ?: JSONObject()
            val status = data.optInt("status", 0)
            when (status) {
                2 -> {
                    val url = data.optString("audio_url").ifEmpty { data.optString("audio") }
                    if (url.isEmpty()) throw ApiException("响应中未找到音频地址")
                    val extra = resp.optJSONObject("extra_info") ?: JSONObject()
                    return SongResult(
                        audioUrl = url,
                        durationMs = extra.optLong("music_duration", 0),
                        sampleRate = extra.optInt("music_sample_rate", 0),
                    )
                }
                else -> {
                    if (attempt > 36) throw ApiException("合成超时（约 6 分钟），请重试")
                    onStatus("合成中… 已等待 ${attempt * 10}s（最多约 6 分钟）")
                    Thread.sleep(10_000)
                }
            }
        }
    }

    /** 下载音频到本地文件 */
    fun download(url: String, dest: File) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException("下载音频失败 (HTTP ${resp.code})")
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: throw ApiException("下载内容为空")
        }
    }

    private fun post(baseUrl: String, apiKey: String, payload: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/music_generation")
            .addHeader("Content-Type", "application/json")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ApiException("MiniMax 请求失败 (HTTP ${resp.code}): ${text.take(200)}")
            return JSONObject(text)
        }
    }

    private fun minimaxError(code: Int, msg: String): String = when (code) {
        1002 -> "MiniMax 限流了，请稍后再试"
        1004 -> "MiniMax 鉴权失败：API Key 无效"
        1008 -> "MiniMax 余额不足，请去平台充值"
        2049 -> "MiniMax API Key 无效"
        else -> "MiniMax 错误 [$code]: $msg"
    }

    companion object {
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
