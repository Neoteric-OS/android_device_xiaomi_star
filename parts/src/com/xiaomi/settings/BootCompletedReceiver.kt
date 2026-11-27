/*
 * Copyright (C) 2015 The CyanogenMod Project
 *               2017-2019 The LineageOS Project
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xiaomi.settings.dirac.Dirac
import com.xiaomi.settings.rear.RearDisplayService

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Dirac.restore(context)
        context.startService(Intent(context, RearDisplayService::class.java))
    }
}
