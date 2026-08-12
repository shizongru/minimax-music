package com.minimax.music.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 历史记录：保存用户每次生成的完整配置，永不自动删除。
 * 存储于 SharedPreferences（JSON 数组），上限 500 条，超出时仍保留（只影响加载性能，不删除）。
 */
class HistoryStore(context: Context) {

    data class Record(
        val ts: Long,
        val idea: String,
        val userLyrics: String,      // 用户自己输入的歌词
        val optInstr: String,        // 当时使用的精简指令
        val prompt: String,          // AI 精简后的 prompt
        val lyrics: String,          // AI 精简后的歌词
        val model: String,
        val sampleRate: String,
        val format: String,
        val duration: String,
        val instrumental: Boolean,
        val status: String,  // draft / success / failed
        val error: String,
    )

    private val sp = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    private val _records = mutableStateOf(loadAll())
    val records: List<Record> get() = _records.value

    /** 新增一条记录（生成参数时），返回 ts 用于后续更新状态 */
    fun add(record: Record): Long {
        val list = _records.value.toMutableList()
        list.add(0, record)  // 最新在前
        _records.value = list
        saveAll(list)
        return record.ts
    }

    /** 更新某条记录的状态（音乐生成结果回填） */
    fun updateStatus(ts: Long, status: String, error: String = "") {
        val list = _records.value.map {
            if (it.ts == ts) it.copy(status = status, error = error) else it
        }
        _records.value = list
        saveAll(list)
    }

    fun delete(ts: Long) {
        val list = _records.value.filterNot { it.ts == ts }
        _records.value = list
        saveAll(list)
    }

    fun clear() {
        _records.value = emptyList()
        sp.edit().remove("records").apply()
    }

    private fun saveAll(list: List<Record>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("ts", r.ts)
                    .put("idea", r.idea)
                    .put("userLyrics", r.userLyrics)
                    .put("optInstr", r.optInstr)
                    .put("prompt", r.prompt)
                    .put("lyrics", r.lyrics)
                    .put("model", r.model)
                    .put("sampleRate", r.sampleRate)
                    .put("format", r.format)
                    .put("duration", r.duration)
                    .put("instrumental", r.instrumental)
                    .put("status", r.status)
                    .put("error", r.error)
            )
        }
        sp.edit().putString("records", arr.toString()).apply()
    }

    private fun loadAll(): List<Record> {
        val raw = sp.getString("records", "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Record(
                    ts = o.optLong("ts", 0),
                    idea = o.optString("idea", ""),
                    userLyrics = o.optString("userLyrics", ""),
                    optInstr = o.optString("optInstr", ""),
                    prompt = o.optString("prompt", ""),
                    lyrics = o.optString("lyrics", ""),
                    model = o.optString("model", "music-3.0"),
                    sampleRate = o.optString("sampleRate", "44100"),
                    format = o.optString("format", "wav"),
                    duration = o.optString("duration", "standard"),
                    instrumental = o.optBoolean("instrumental", false),
                    status = o.optString("status", "draft"),
                    error = o.optString("error", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
