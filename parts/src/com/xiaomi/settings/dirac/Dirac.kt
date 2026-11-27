/*
 * Copyright (C) 2018, 2020 The LineageOS Project
 *               2024 Paranoid Android
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.dirac

import android.content.Context
import android.os.SystemProperties
import android.util.Log
import androidx.preference.PreferenceManager

object Dirac {

    const val KEY_ENABLE = "dirac_enable"
    const val KEY_HEADSET = "dirac_headset"
    const val KEY_PRESET = "dirac_preset"
    const val KEY_SCENARIO = "dirac_scenario"
    const val KEY_SURROUND = "dirac_surround"

    private const val TAG = "Dirac"

    private val effect by lazy {
        runCatching { MiSound(0, 0) }.onFailure { Log.e(TAG, "MiSound unavailable", it) }.getOrNull()
    }

    val supported: Boolean
        get() = effect != null

    val surroundSupported: Boolean
        get() = SystemProperties.getBoolean("ro.vendor.audio.surround.support", false)

    fun restore(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        setEnabled(prefs.getBoolean(KEY_ENABLE, false))
        setHeadsetType(prefs.getString(KEY_HEADSET, "0")!!.toInt())
        setPreset(prefs.getString(KEY_PRESET, "0,0,0,0,0,0,0")!!)
        setScenario(prefs.getString(KEY_SCENARIO, "4")!!.toInt())
        if (surroundSupported) set3dSurround(prefs.getBoolean(KEY_SURROUND, false))
    }

    fun setEnabled(enable: Boolean) = withEffect { setActive(enable) }

    fun setHeadsetType(type: Int) = withEffect { setHeadsetType(type) }

    fun setPreset(preset: String) = withEffect {
        preset.split(",").forEachIndexed { band, level -> setLevel(band, level.trim().toFloat()) }
    }

    fun setScenario(scenario: Int) = withEffect { setScenario(scenario) }

    fun set3dSurround(enable: Boolean) = withEffect { set3dSurround(enable) }

    private fun withEffect(block: MiSound.() -> Unit) {
        runCatching { effect?.block() }.onFailure { Log.e(TAG, "Failed to apply", it) }
    }
}
