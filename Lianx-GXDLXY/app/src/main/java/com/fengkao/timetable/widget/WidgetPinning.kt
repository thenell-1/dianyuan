package com.fengkao.timetable.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

internal object WidgetPinning {
    const val Pinned = "io.dongdian.timetable.widget.PINNED"

    fun request(context: Context, style: WidgetStyle, preview: RemoteViews? = null): Boolean = try {
        val manager = AppWidgetManager.getInstance(context)
        val callback = PendingIntent.getBroadcast(
            context,
            style.ordinal + 1200,
            Intent(context, WidgetEventsReceiver::class.java).setAction(Pinned),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val extras = preview?.let { Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, it) } }
        manager != null && manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(context, style.provider), extras, callback)
    } catch (_: RuntimeException) {
        false
    }

    /** 打开系统「桌面快捷方式」权限页：vivo/iQOO 优先走权限管理详情，其余回退到应用详情页 */
    fun openShortcutPermission(context: Context): Boolean {
        val candidates = listOf(
            Intent().apply {
                setClassName(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity",
                )
                action = "secure.intent.action.softPermissionDetail"
                putExtra("packagename", context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent().apply {
                setClassName(
                    "com.iqoo.secure",
                    "com.iqoo.secure.safeguard.SoftPermissionDetailActivity",
                )
                action = "secure.intent.action.softPermissionDetail"
                putExtra("packagename", context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }
}
