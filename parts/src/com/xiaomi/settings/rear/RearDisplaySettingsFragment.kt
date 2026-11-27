/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.PrimarySwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import com.android.settingslib.widget.SliderPreference
import com.xiaomi.settings.R

class RearDisplaySettingsFragment : SettingsBasePreferenceFragment() {

    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(requireContext()) }

    private val pictureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let(::savePicture)
        }

    private val picture by lazy { findPreference<PrimarySwitchPreference>(RearDisplay.KEY_PAGE_PICTURE)!! }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.rear_display_settings, rootKey)
        requireContext().startService(Intent(requireContext(), RearDisplayService::class.java))
        picture.isChecked = prefs.getBoolean(RearDisplay.KEY_PAGE_PICTURE, false)
        picture.setOnPreferenceClickListener { pickPicture(); true }
        picture.setOnPreferenceChangeListener { _, value ->
            if (value as Boolean && !RearDisplay.pictureFile(requireContext()).exists()) {
                pickPicture()
                false
            } else {
                true
            }
        }
        findPreference<SliderPreference>(RearDisplay.KEY_BRIGHTNESS)!!.setUpdatesContinuously(true)
        findPreference<SwitchPreferenceCompat>(RearDisplay.KEY_NOTIFICATIONS)!!
            .setOnPreferenceChangeListener { _, value ->
                requireContext().getSystemService(NotificationManager::class.java)
                    .setNotificationListenerAccessGranted(
                        ComponentName(requireContext(), RearNotificationListener::class.java),
                        value as Boolean,
                    )
                true
            }
    }

    private fun pickPicture() = pictureLauncher.launch(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"))

    private fun savePicture(uri: Uri) {
        val context = requireContext()
        context.contentResolver.openInputStream(uri)?.use { input ->
            RearDisplay.pictureFile(context).outputStream().use { input.copyTo(it) }
        } ?: return
        prefs.edit()
            .putLong(RearDisplay.KEY_PICTURE, System.currentTimeMillis())
            .putBoolean(RearDisplay.KEY_PAGE_PICTURE, true)
            .apply()
        picture.isChecked = true
    }
}
