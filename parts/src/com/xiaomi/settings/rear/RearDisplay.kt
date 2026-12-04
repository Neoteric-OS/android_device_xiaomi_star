/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.content.Context
import android.hardware.display.DisplayManager
import android.service.notification.StatusBarNotification
import android.view.Display
import java.io.File

object RearDisplay {

    const val KEY_ENABLE = "rear_enable"
    const val KEY_PAGE_CLOCK = "rear_page_clock"
    const val KEY_PAGE_MUSIC = "rear_page_music"
    const val KEY_PAGE_PICTURE = "rear_page_picture"
    const val KEY_BRIGHTNESS = "rear_brightness"
    const val KEY_TIMEOUT = "rear_timeout"
    const val KEY_PICTURE = "rear_picture"
    const val KEY_NOTIFICATIONS = "rear_notifications"
    const val KEY_DOUBLE_TAP = "rear_double_tap"
    const val KEY_MIRROR = "rear_mirror"

    const val DENSITY_DPI = 160
    const val WIDTH = 126
    const val HEIGHT = 294

    var onNotificationPosted: ((StatusBarNotification) -> Unit)? = null
    var onNotificationRemoved: ((String?) -> Unit)? = null
    var listener: RearNotificationListener? = null

    fun find(displayManager: DisplayManager): Display? =
        displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.type == Display.TYPE_INTERNAL }

    val DOUBLE_TAP_NODE = File("/sys/devices/platform/soc/990000.i2c/i2c-0/0-0024/easy_wakeup_gesture")

    fun pictureFile(context: Context) = File(context.filesDir, "rear_picture")
    fun pictureSourceFile(context: Context) = File(context.filesDir, "rear_picture_source")
}
