package com.minimax.music.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 优化大模型（OpenAI 兼容接口，如 deepseek）：
 * 按用户自定义的精简指令，把想法与用户歌词压缩到 music-3.0 的字数限制内。
 */
class LlmApi(private val client: OkHttpClient = newClient()) {

    data class Result(val prompt: String, val lyrics: String)

    /**
     * @param idea       用户输入的创作想法（可几千字，也可几十字）
     * @param userLyrics 用户自己输入的歌词（可超限，由 AI 精简到 ≤3500）
     * @param instrumental 是否纯音乐
     * @param duration   时长档位: short / standard / long
     * @param optimizeInstruction 用户自定义的精简指令（默认内置一套）
     */
    fun transform(
        idea: String,
        userLyrics: String,
        instrumental: Boolean,
        duration: String,
        optimizeInstruction: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): Result {
        val modeHint = if (instrumental) {
            "这是一首【纯音乐】。lyrics 必须输出空字符串，忽略用户提供的歌词。prompt 描述包含情绪、速度(BPM)、乐器配置、场景。"
        } else {
            "这是【带歌词的歌曲】。若用户提供了歌词，精简它；若用户没提供歌词，根据想法创作歌词。"
        }
        val durationHint = when (duration) {
            "short" -> "短歌：2 段结构（1 主歌 + 1 副歌），时长约 1-2 分钟"
            "long" -> "长歌：6 段结构，时长 4 分钟以上"
            else -> "标准歌：4 段结构（2 主歌 + 2 副歌 + 桥段 + 尾奏），时长 3-4 分钟"
        }

        val system = """
            $optimizeInstruction

            附加要求：
            1. $modeHint
            2. 时长档位：$durationHint
            3. prompt 必须 ≤2000 字符；歌词必须 ≤3500 字符（硬性限制，超了必须压缩到限制内）
            4. 只输出 JSON：{"prompt": "...", "lyrics": "..."}
        """.trimIndent()

        val userContent = buildString {
            append("【创作想法】\n$idea\n\n")
            if (!instrumental && userLyrics.isNotBlank()) {
                append("【用户提供的歌词（可能超字数，请精简到 3500 字符内）】\n$userLyrics\n\n")
            }
            append("请按你的指令处理并输出 JSON。")
        }

        val body = JSONObject()
            .put("model", model)
            .put("messages", org.json.JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", userContent)))
            .put("temperature", 0.7)
            .toString()

        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/chat/completions")
            .addHeader("Content-Type", "application/json")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiException("优化模型请求失败 (HTTP ${resp.code}): ${text.take(300)}")
            }
            val json = JSONObject(text)
            val content = json.getJSONArray("choices")
                .getJSONObject(0).getJSONObject("message").getString("content")
            return parseJson(content)
        }
    }

    private fun parseJson(raw: String): Result {
        var s = raw.trim()
        // 去掉可能的 ```json 包裹
        if (s.startsWith("```")) {
            s = s.substringAfter("\n").substringBeforeLast("```").trim()
        }
        // 提取第一个 { 到最后一个 }
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start >= 0 && end > start) s = s.substring(start, end + 1)
        val obj = JSONObject(s)
        val prompt = obj.optString("prompt", "").trim()
        val lyrics = obj.optString("lyrics", "").trim()
        if (prompt.isEmpty()) throw ApiException("优化模型返回的 prompt 为空，请重试")
        return Result(prompt, lyrics)
    }

    companion object {
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}

class ApiException(message: String) : Exception(message)
