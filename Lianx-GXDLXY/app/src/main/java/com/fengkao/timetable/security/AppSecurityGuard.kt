package com.fengkao.timetable.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.fengkao.timetable.BuildConfig
import java.io.File
import java.security.MessageDigest

/**
 * 运行时安全与防反编译 / 防注入自检：
 * - 仅在正式发布版（!BuildConfig.DEBUG）下触发阻断，避免影响本地开发与测试；
 * - 检测动态调试器挂载、常见 Hook 框架（Xposed / LSPosed / Frida）及二次打包标志。
 */
internal object AppSecurityGuard {

    fun verify(context: Context) {
        if (BuildConfig.DEBUG) return
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable || Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            android.os.Process.killProcess(android.os.Process.myPid())
            return
        }
        if (detectHookArtifacts()) {
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    /** 读取当前安装包的 SHA-256 签名指纹，可用于后续线上校验是否被二次重打包。 */
    @Suppress("DEPRECATION")
    fun signingSha256(context: Context): String? = runCatching {
        val pm = context.packageManager
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        MessageDigest.getInstance("SHA-256").digest(sigBytes)
            .joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun detectHookArtifacts(): Boolean {
        val suspiciousClasses = listOf(
            "de.robv.android.xposed.XposedBridge",
            "de.robv.android.xposed.XposedHelpers",
        )
        if (suspiciousClasses.any { runCatching { Class.forName(it) }.isSuccess }) {
            return true
        }
        return runCatching {
            val maps = File("/proc/self/maps")
            if (!maps.canRead()) return@runCatching false
            maps.bufferedReader().useLines { lines ->
                lines.any { line ->
                    val lower = line.lowercase()
                    lower.contains("frida-agent") || lower.contains("frida-gadget") || lower.contains("libxposed")
                }
            }
        }.getOrDefault(false)
    }
}
