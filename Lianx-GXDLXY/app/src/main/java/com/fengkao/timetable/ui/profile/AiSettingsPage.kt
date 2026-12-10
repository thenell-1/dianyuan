package com.fengkao.timetable.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.ai.AiProvider
import com.fengkao.timetable.data.ai.ApiKeyStore
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray

/**
 * AI 提炼设置：选择服务商预设、填写 API Key（Keystore 加密保存）。
 */
@Composable
internal fun AiSettingsPage(model: MainViewModel, settings: AppSettings) {
    val context = LocalContext.current
    var providerId by remember(settings.aiProvider) { mutableStateOf(settings.aiProvider) }
    var baseUrl by remember(settings.aiBaseUrl) {
        mutableStateOf(settings.aiBaseUrl.ifBlank { AiProvider.of(settings.aiProvider).baseUrl })
    }
    var modelName by remember(settings.aiModel) {
        mutableStateOf(settings.aiModel.ifBlank { AiProvider.of(settings.aiProvider).defaultModel })
    }
    var keyInput by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(ApiKeyStore.has(context)) }
    var tip by remember { mutableStateOf<String?>(null) }
    val provider = AiProvider.of(providerId)

    SettingsSection("服务商") {
        AiProvider.entries.forEachIndexed { index, item ->
            SettingsItem(
                item.label,
                if (item == provider) Icons.Outlined.CheckCircle else Icons.Outlined.Cloud,
                subtitle = when (item) {
                    AiProvider.Off -> "不联网，只用本机规则提炼"
                    AiProvider.Custom -> "填写任意 OpenAI 兼容网关"
                    else -> item.baseUrl
                },
                value = if (item == provider) "已选" else null,
                divider = index < AiProvider.entries.lastIndex,
            ) {
                providerId = item.id
                if (item != AiProvider.Custom && item != AiProvider.Off) {
                    baseUrl = item.baseUrl
                    modelName = item.defaultModel
                }
                tip = null
            }
        }
    }

    if (provider != AiProvider.Off) {
        SettingsSection("接口配置") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("接口地址（Base URL）") },
                    placeholder = { Text("https://api.example.com/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("模型名") },
                    placeholder = { Text(provider.defaultModel.ifBlank { "gpt-4o-mini" }) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (hasKey) "API Key（已保存，留空则不修改）" else "API Key") },
                    placeholder = { Text(provider.keyHint.ifBlank { "sk-…" }) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        model.setAiProvider(providerId)
                        model.setAiBaseUrl(baseUrl)
                        model.setAiModel(modelName)
                        if (keyInput.isNotBlank()) ApiKeyStore.save(context, keyInput.trim())
                        hasKey = ApiKeyStore.has(context)
                        keyInput = ""
                        tip = if (hasKey) "已保存，群消息提炼时将优先调用 AI" else "请填写 API Key 后保存"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("保存配置") }
                if (hasKey) {
                    TextButton(
                        onClick = {
                            ApiKeyStore.clear(context)
                            hasKey = false
                            keyInput = ""
                            tip = "已清除本机保存的密钥"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("清除已保存密钥", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        tip?.let { SettingsHint(it) }
        SettingsHint("API Key 由 Android Keystore 加密后仅保存在本机，卸载应用即失效；不会上传到除你选择的服务商以外的任何地方。")
    } else {
        SettingsSection { SettingsHint("当前使用本机规则引擎，完全离线，不消耗任何额度。") }
    }

    SettingsSection("联动位置") {
        SettingsHint("日程页 → 群消息提炼：配置后自动优先使用 AI，失败会回退本机规则。")
    }

    Text(
        "提示：AI 提炼仅做结构化辅助，日期与时间仍建议在保存前核对。",
        color = InkGray, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
