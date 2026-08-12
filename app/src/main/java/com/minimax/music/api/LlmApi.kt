package com.minimax.music.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 优化大模型（OpenAI 兼容接口，如 deepseek）：
 * 仅负责把用户的创作想法精简为 MiniMax music-3.0 的 prompt（≤2000 字符）。
 * 歌词不经过 AI——用户输入什么就原样使用。
 */
class LlmApi(private val client: OkHttpClient = newClient()) {

    data class Result(val prompt: String)

    /**
     * @param idea       用户输入的创作想法（可几千字，也可几十字）
     * @param duration   时长档位: short / standard / long（在 prompt 中体现）
     * @param optimizeInstruction 用户自定义的精简指令（默认内置一套）
     */
    fun transform(
        idea: String,
        duration: String,
        optimizeInstruction: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): Result {
        val durationHint = when (duration) {
            "short" -> "在 prompt 中体现：短曲目，时长约 1-2 分钟"
            "long" -> "在 prompt 中体现：长曲目，时长 4 分钟以上"
            else -> "在 prompt 中体现：标准曲目，时长 3-4 分钟"
        }

        val system = """
            $optimizeInstruction

            附加要求：
            1. $durationHint
            2. prompt 总字符数必须 ≤2000（硬性限制，超了必须压缩到限制内）
            3. 只输出 JSON：{"prompt": "..."}
        """.trimIndent()

        val userContent = "【创作想法】\n$idea\n\n请按指令精简并输出 JSON。"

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
            return Result(parsePrompt(content))
        }
    }

    private fun parsePrompt(raw: String): String {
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
        if (prompt.isEmpty()) throw ApiException("优化模型返回的 prompt 为空，请重试")
        return prompt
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
