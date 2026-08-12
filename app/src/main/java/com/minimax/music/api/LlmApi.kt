package com.minimax.music.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 优化大模型（OpenAI 兼容接口，如 deepseek）：
 * 把用户的创作想法转换为符合 MiniMax music-3.0 要求的 prompt 与歌词。
 */
class LlmApi(private val client: OkHttpClient = newClient()) {

    data class Result(val prompt: String, val lyrics: String)

    /**
     * @param idea       用户输入的创作想法（中文即可）
     * @param instrumental 是否纯音乐
     * @param duration   时长档位: short / standard / long
     * @param baseUrl    如 https://api.deepseek.com/v1
     * @param apiKey     API Key
     * @param model      模型名
     */
    fun transform(idea: String, instrumental: Boolean, duration: String, baseUrl: String, apiKey: String, model: String): Result {
        val durationHint = when (duration) {
            "short" -> "短歌：2 段结构（1 主歌 + 1 副歌），时长约 1-2 分钟"
            "long" -> "长歌：6 段结构（3 主歌 + 2 副歌 + 1 桥段 + 尾奏），时长 4 分钟以上"
            else -> "标准歌：4 段结构（2 主歌 + 2 副歌 + 1 桥段 + 尾奏），时长 3-4 分钟"
        }
        val modeHint = if (instrumental) {
            "这是一首【纯音乐】。lyrics 必须输出空字符串，不要写词。prompt 描述要包含情绪、速度(BPM)、乐器配置、场景。"
        } else {
            "这是一首【带歌词的歌曲】。lyrics 输出完整歌词，使用结构标签 [Verse] [Pre-Chorus] [Chorus] [Bridge] [Outro]，每句歌词单独一行。歌词语言与用户想法匹配。"
        }

        val system = """
            你是专业音乐制作人。把用户的创作想法转化为 MiniMax music-3.0 音乐大模型可用的参数。
            要求：
            1. prompt：风格、情绪、速度、乐器、场景的英文或中文描述，≤2000 字符。
            2. lyrics：${if (instrumental) "空字符串（纯音乐）" else "带结构标签的完整歌词，≤3500 字符"}
            3. 时长：$durationHint
            4. $modeHint
            5. 只输出一个 JSON 对象，格式严格为：{"prompt": "...", "lyrics": "..."}，不要输出任何其他文字或 Markdown 代码块标记。
        """.trimIndent()

        val body = JSONObject()
            .put("model", model)
            .put("messages", org.json.JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", idea)))
            .put("temperature", 0.8)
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
