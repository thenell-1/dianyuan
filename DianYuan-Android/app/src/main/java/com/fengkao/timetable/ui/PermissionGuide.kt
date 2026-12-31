package com.fengkao.timetable.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fengkao.timetable.ui.profile.SettingsItem

/**
 * 首次启动权限询问：直接调用系统原生权限弹窗，不使用自制引导弹窗。
 *
 * 仅请求通知权限；精确闹钟与电池优化交给系统设置页，用户可稍后自行开启。
 */
@Composable
internal fun FirstLaunchPermissionEffect(enabled: Boolean, onFinished: () -> Unit) {
    val context = LocalContext.current
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onFinished() }

    LaunchedEffect(enabled) {
        if (!enabled || requested) return@LaunchedEffect
        requested = true
        val needsNotification = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsNotification) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onFinished()
    }
}

/** 打开本应用系统设置页。 */
internal fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** 通知是否真正可用：权限已授予且系统通知总开关未被关闭。 */
internal fun notificationsEnabled(context: Context): Boolean {
    val granted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/**
 * 「通知权限」设置项：显示当前状态，点击按实际情况走系统弹窗或系统通知设置页。
 *
 * 之前的问题：Android 13+ 永久拒绝后再次 launch 会静默失败，用户点不动也看不到原因。
 * 现在区分「可再次询问」与「不再询问」：后者直接跳到系统通知设置，返回时自动刷新状态。
 */
@Composable
internal fun NotificationPermissionItem() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var enabled by remember { mutableStateOf(notificationsEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = notificationsEnabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        enabled = notificationsEnabled(context)
        if (!granted) {
            // 已勾选「不再询问」时系统不会再弹窗，只能引导去设置页
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(
                Manifest.permission.POST_NOTIFICATIONS,
            ) ?: false
            if (!canAskAgain) openAppNotificationSettings(context)
        }
    }
    SettingsItem(
        "通知权限",
        Icons.Outlined.Notifications,
        "上课、待办与备考提醒",
        value = if (enabled) "已开启" else "未开启",
        divider = true,
    ) {
        when {
            enabled -> openAppNotificationSettings(context)
            Build.VERSION.SDK_INT >= 33 -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> openAppNotificationSettings(context)
        }
    }
}

/** 打开本应用通知设置页。 */
internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure { openAppSettings(context) }
}

/** 跳转系统「精确闹钟」授权页（Android 12+）。 */
internal fun requestExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { openAppSettings(context) }
    } else {
        openAppSettings(context)
    }
}

/** 跳转系统电池优化设置页。 */
internal fun openBatteryOptimizationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure { openAppSettings(context) }
}
