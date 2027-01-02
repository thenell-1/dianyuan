package com.fengkao.timetable.safety

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P0-01：发布流水线必须构建 release 变体、用正式签名 Secrets，且不得出现 debug 构建或调试密钥。 */
class WorkflowReleaseTest {
    private fun workflow(): String {
        var dir: File? = File(System.getProperty("user.dir")!!).absoluteFile
        repeat(6) {
            val candidate = File(dir, ".github/workflows/android-release.yml")
            if (candidate.exists()) return candidate.readText()
            dir = dir?.parentFile ?: return@repeat
        }
        error("找不到 .github/workflows/android-release.yml（从 ${System.getProperty("user.dir")} 向上查找）")
    }

    @Test fun releaseWorkflowUsesReleaseVariantAndFormalSecrets() {
        val text = workflow()
        assertTrue(text.contains(":app:assembleRelease"))
        assertFalse(text.contains("assembleDebug"))
        assertFalse(text.contains("debug.keystore"))
        assertTrue(text.contains("secrets.RELEASE_KEYSTORE_BASE64"))
        assertTrue(text.contains("secrets.RELEASE_STORE_PASSWORD"))
        assertTrue(text.contains("secrets.RELEASE_KEY_ALIAS"))
        assertTrue(text.contains("secrets.RELEASE_KEY_PASSWORD"))
        // 产物只从 release 输出目录取
        assertTrue(text.contains("app/build/outputs/apk/release/"))
        // 临时签名文件必须清理
        assertTrue(text.contains("rm -f timetable-release.jks keystore.properties"))
        // 发布前校验无 DEBUGGABLE、证书非 Debug
        assertTrue(text.contains("debuggable"))
        assertTrue(text.contains("CN=Android Debug"))
    }

    @Test fun workflowFailsFastWhenSecretMissingOrKeystoreMalformed() {
        val text = workflow()
        // 缺任何一个 Secret 直接退出
        assertTrue(text.contains("缺少正式发布签名 Secret"))
        assertTrue(text.contains("exit 1"))
        // Base64 清洗 / 补齐 / 最小长度 / keytool 校验
        assertTrue(text.contains("tr -cd 'A-Za-z0-9+/='"))
        assertTrue(text.contains("% 4"))
        assertTrue(text.contains("keytool -list"))
    }
}
