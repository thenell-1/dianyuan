package com.fengkao.timetable

import android.app.Activity
import android.content.pm.ActivityInfo

/** 平板判定阈值：最小宽度达到 600dp 视为大屏设备 */
const val TABLET_SMALLEST_WIDTH_DP = 600

/**
 * 手机（最小宽度 < 600dp）锁定竖屏，关闭自动旋转；
 * 平板（>= 600dp）不限制方向，保持系统自动旋转与横竖屏切换。
 */
fun Activity.lockPhonePortrait() {
    if (resources.configuration.smallestScreenWidthDp < TABLET_SMALLEST_WIDTH_DP) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}
