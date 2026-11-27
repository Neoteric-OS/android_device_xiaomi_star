/*
 * Copyright (C) 2018 The LineageOS Project
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.dirac

import android.media.audiofx.AudioEffect
import java.util.UUID

class MiSound(priority: Int, audioSession: Int) :
    AudioEffect(AudioEffect.EFFECT_TYPE_NULL, EFFECT_TYPE_MISOUND, priority, audioSession) {

    fun setActive(active: Boolean) {
        set(PARAM_ENABLE, if (active) 1 else 0)
        checkStatus(setEnabled(active))
    }

    fun setHeadsetType(type: Int) = set(PARAM_HEADSET_TYPE, type)

    fun setLevel(band: Int, level: Float) =
        checkStatus(setParameter(intArrayOf(PARAM_EQ_LEVEL, band), level.toString().toByteArray()))

    fun setScenario(scenario: Int) = set(PARAM_SCENARIO, scenario)

    fun set3dSurround(enable: Boolean) = set(PARAM_3D_SURROUND, if (enable) 1 else 0)

    private fun set(param: Int, value: Int) = checkStatus(setParameter(param, value))

    companion object {
        private const val PARAM_HEADSET_TYPE = 1
        private const val PARAM_EQ_LEVEL = 2
        private const val PARAM_SCENARIO = 15
        private const val PARAM_3D_SURROUND = 20
        private const val PARAM_ENABLE = 25

        private val EFFECT_TYPE_MISOUND = UUID.fromString("5b8e36a5-144a-4c38-b1d7-0002a5d5c51b")
    }
}
