package com.minimax.music.data

import android.content.Context

/** 应用设置（SharedPreferences 持久化） */
class SettingsStore(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // MiniMax
    var minimaxKey: String
        get() = sp.getString("minimax_key", "") ?: ""
        set(v) = sp.edit().putString("minimax_key", v).apply()

    var minimaxBase: String
        get() = sp.getString("minimax_base", "https://api.minimaxi.com/v1").orEmpty()
        set(v) = sp.edit().putString("minimax_base", v).apply()

    // 优化大模型（OpenAI 兼容）
    var llmKey: String
        get() = sp.getString("llm_key", "") ?: ""
        set(v) = sp.edit().putString("llm_key", v).apply()

    var llmBase: String
        get() = sp.getString("llm_base", "https://api.deepseek.com/v1").orEmpty()
        set(v) = sp.edit().putString("llm_base", v).apply()

    var llmModel: String
        get() = sp.getString("llm_model", "deepseek-chat").orEmpty()
        set(v) = sp.edit().putString("llm_model", v).apply()

    // 生成参数
    var model: String
        get() = sp.getString("model", "music-3.0").orEmpty()
        set(v) = sp.edit().putString("model", v).apply()

    var sampleRate: String
        get() = sp.getString("sample_rate", "44100").orEmpty()
        set(v) = sp.edit().putString("sample_rate", v).apply()

    var format: String
        get() = sp.getString("format", "wav").orEmpty()
        set(v) = sp.edit().putString("format", v).apply()

    var instrumental: Boolean
        get() = sp.getBoolean("instrumental", false)
        set(v) = sp.edit().putBoolean("instrumental", v).apply()

    /** 时长档位: short / standard / long */
    var duration: String
        get() = sp.getString("duration", "standard").orEmpty()
        set(v) = sp.edit().putString("duration", v).apply()
}
