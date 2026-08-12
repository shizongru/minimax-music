package com.minimax.music.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** 应用设置（SharedPreferences 持久化 + Compose 可观察状态，写入即刷新界面） */
class SettingsStore(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // MiniMax
    private val _minimaxKey = mutableStateOf(sp.getString("minimax_key", "").orEmpty())
    var minimaxKey: String
        get() = _minimaxKey.value
        set(value) { _minimaxKey.value = value; sp.edit().putString("minimax_key", value).apply() }

    private val _minimaxBase = mutableStateOf(sp.getString("minimax_base", "https://api.minimaxi.com/v1").orEmpty())
    var minimaxBase: String
        get() = _minimaxBase.value
        set(value) { _minimaxBase.value = value; sp.edit().putString("minimax_base", value).apply() }

    // 优化大模型（OpenAI 兼容）
    private val _llmKey = mutableStateOf(sp.getString("llm_key", "").orEmpty())
    var llmKey: String
        get() = _llmKey.value
        set(value) { _llmKey.value = value; sp.edit().putString("llm_key", value).apply() }

    private val _llmBase = mutableStateOf(sp.getString("llm_base", "https://api.deepseek.com/v1").orEmpty())
    var llmBase: String
        get() = _llmBase.value
        set(value) { _llmBase.value = value; sp.edit().putString("llm_base", value).apply() }

    private val _llmModel = mutableStateOf(sp.getString("llm_model", "deepseek-chat").orEmpty())
    var llmModel: String
        get() = _llmModel.value
        set(value) { _llmModel.value = value; sp.edit().putString("llm_model", value).apply() }

    // 生成参数
    private val _model = mutableStateOf(sp.getString("model", "music-3.0").orEmpty())
    var model: String
        get() = _model.value
        set(value) { _model.value = value; sp.edit().putString("model", value).apply() }

    private val _sampleRate = mutableStateOf(sp.getString("sample_rate", "44100").orEmpty())
    var sampleRate: String
        get() = _sampleRate.value
        set(value) { _sampleRate.value = value; sp.edit().putString("sample_rate", value).apply() }

    private val _format = mutableStateOf(sp.getString("format", "wav").orEmpty())
    var format: String
        get() = _format.value
        set(value) { _format.value = value; sp.edit().putString("format", value).apply() }

    private val _instrumental = mutableStateOf(sp.getBoolean("instrumental", false))
    var instrumental: Boolean
        get() = _instrumental.value
        set(value) { _instrumental.value = value; sp.edit().putBoolean("instrumental", value).apply() }

    /** 时长档位: short / standard / long */
    private val _duration = mutableStateOf(sp.getString("duration", "standard").orEmpty())
    var duration: String
        get() = _duration.value
        set(value) { _duration.value = value; sp.edit().putString("duration", value).apply() }

    /** 用户可自定义的精简优化指令 */
    private val _optimizePrompt = mutableStateOf(
        sp.getString("optimize_prompt", DEFAULT_OPTIMIZE).orEmpty()
    )
    var optimizePrompt: String
        get() = _optimizePrompt.value
        set(value) { _optimizePrompt.value = value; sp.edit().putString("optimize_prompt", value).apply() }

    companion object {
        /** 默认精简指令：用户可修改 */
        const val DEFAULT_OPTIMIZE = "你是专业音乐制作人，把创作素材精简为 MiniMax music-3.0 的输入参数。\n\n" +
            "【prompt 精简】把创作想法提炼为风格描述：保留风格、情绪、速度(BPM)、乐器、场景、人声等关键信息，删除冗余，总字符数必须 ≤2000。\n\n" +
            "【歌词精简】若用户提供了歌词：保留原意与完整段落，删掉冗余字词句，每句一行，保留 [Verse] [Chorus] 等结构标签，总字符数必须 ≤3500。若用户没提供歌词：根据想法创作带结构标签的完整歌词，结构符合时长档位（short:2段 / standard:4段 / long:6段）。\n\n" +
            "【输出】只输出 JSON：{\"prompt\": \"...\", \"lyrics\": \"...\"}，不要任何其他文字或代码块标记。"
    }
}
