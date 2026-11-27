/*
 * Copyright (C) 2025 The LineageOS Project
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.charge

import java.io.File

object BypassCharge {

    private val node = File("/sys/class/qcom-battery/input_suspend")

    val supported: Boolean
        get() = runCatching { node.readText() }.isSuccess

    var enabled: Boolean
        get() = runCatching { node.readText().trim() == "1" }.getOrDefault(false)
        set(value) = runCatching { node.writeText(if (value) "1" else "0") }.let {}
}
