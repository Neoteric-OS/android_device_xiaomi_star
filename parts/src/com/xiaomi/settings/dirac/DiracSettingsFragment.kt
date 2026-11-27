/*
 * Copyright (C) 2018, 2020 The LineageOS Project
 *               2024 Paranoid Android
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.dirac

import android.os.Bundle
import androidx.preference.Preference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import com.xiaomi.settings.R

class DiracSettingsFragment : SettingsBasePreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.dirac_settings, rootKey)
        findPreference<Preference>(Dirac.KEY_SURROUND)!!.isVisible = Dirac.surroundSupported
        mapOf<String, (Any) -> Unit>(
            Dirac.KEY_ENABLE to { Dirac.setEnabled(it as Boolean) },
            Dirac.KEY_HEADSET to { Dirac.setHeadsetType((it as String).toInt()) },
            Dirac.KEY_PRESET to { Dirac.setPreset(it as String) },
            Dirac.KEY_SCENARIO to { Dirac.setScenario((it as String).toInt()) },
            Dirac.KEY_SURROUND to { Dirac.set3dSurround(it as Boolean) },
        ).forEach { (key, action) ->
            findPreference<Preference>(key)!!.apply {
                isEnabled = isEnabled && Dirac.supported
                setOnPreferenceChangeListener { _, value -> action(value); true }
            }
        }
    }
}
