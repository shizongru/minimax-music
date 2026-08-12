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
}
