/*
 * Copyright (C) 2025 The LineageOS Project
 *               2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.charge

import android.app.AlertDialog
import android.os.Bundle
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import com.xiaomi.settings.R

class ChargeSettingsFragment : SettingsBasePreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.charge_settings, rootKey)
        val switch = findPreference<MainSwitchPreference>(KEY_BYPASS)!!
        if (!BypassCharge.supported) {
            switch.isEnabled = false
            switch.setTitle(R.string.charge_bypass_unavailable)
            return
        }
        switch.isChecked = BypassCharge.enabled
        switch.setOnPreferenceChangeListener { _, value ->
            if (value as Boolean) {
                AlertDialog.Builder(requireContext())
                    .setTitle(R.string.charge_bypass_title)
                    .setMessage(R.string.charge_bypass_warning)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        BypassCharge.enabled = true
                        switch.isChecked = true
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                false
            } else {
                BypassCharge.enabled = false
                true
            }
        }
    }

    companion object {
        private const val KEY_BYPASS = "bypass_charge"
    }
}
