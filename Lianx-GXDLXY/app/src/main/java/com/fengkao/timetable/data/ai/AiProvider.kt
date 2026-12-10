package com.fengkao.timetable.data.ai

/**
 * 群消息 AI 提炼支持的服务商预设。
 *
 * 全部走 OpenAI 兼容的 /chat/completions 协议，用户只需填入自己的 API Key；
 * Custom 允许自填任意兼容网关地址与模型名。
 */
enum class AiProvider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val defaultModel: String,
    val keyHint: String,
) {
    DeepSeek("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", "sk-…（platform.deepseek.com）"),
    Qwen("qwen", "通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus", "sk-…（阿里云百炼）"),
    Kimi("kimi", "Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k", "sk-…（platform.moonshot.cn）"),
    Custom("custom", "自定义（OpenAI 兼容）", "", "", "填入服务商提供的 Key"),
    Off("off", "关闭（仅本机规则）", "", "", ""),
    ;

    companion object {
        fun of(id: String): AiProvider = entries.firstOrNull { it.id == id } ?: Off
    }
}
