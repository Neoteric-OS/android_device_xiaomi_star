/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.app.Dialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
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
            result.data?.data?.let { decode(ImageDecoder.createSource(requireContext().contentResolver, it)) }
                ?.let { crop(it, true) }
        }

    private val picture by lazy { findPreference<PrimarySwitchPreference>(RearDisplay.KEY_PAGE_PICTURE)!! }
    private val preview by lazy { findPreference<RearPreviewPreference>(KEY_PREVIEW)!! }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in PREVIEW_KEYS) preview.refresh()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.rear_display_settings, rootKey)
        requireContext().startService(Intent(requireContext(), RearDisplayService::class.java))
        picture.isChecked = prefs.getBoolean(RearDisplay.KEY_PAGE_PICTURE, false)
        picture.setOnPreferenceClickListener { pickPicture(); true }
        preview.onAdjust = {
            RearDisplay.pictureSourceFile(requireContext()).takeIf { it.exists() }
                ?.let { decode(ImageDecoder.createSource(it)) }
                ?.let { crop(it, false) } ?: pickPicture()
        }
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

    override fun onResume() {
        super.onResume()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        preview.refresh()
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        super.onPause()
    }

    private fun pickPicture() = pictureLauncher.launch(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"))

    private fun decode(source: ImageDecoder.Source) = runCatching {
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / MAX_SOURCE_SIZE))
        }
    }.getOrNull()

    private fun crop(bitmap: Bitmap, isNew: Boolean) {
        val dialog = Dialog(requireContext(), android.R.style.Theme_DeviceDefault_NoActionBar)
        dialog.setContentView(R.layout.rear_crop)
        val view = dialog.findViewById<RearCropView>(R.id.crop)
        view.bitmap = bitmap
        dialog.findViewById<View>(R.id.cancel).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<View>(R.id.done).setOnClickListener {
            val context = requireContext()
            if (isNew) {
                RearDisplay.pictureSourceFile(context).outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                }
            }
            RearDisplay.pictureFile(context).outputStream().use {
                view.crop().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            savePicture()
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun savePicture() {
        prefs.edit()
            .putLong(RearDisplay.KEY_PICTURE, System.currentTimeMillis())
            .putBoolean(RearDisplay.KEY_PAGE_PICTURE, true)
            .apply()
        picture.isChecked = true
    }

    private companion object {
        const val KEY_PREVIEW = "rear_preview"
        const val MAX_SOURCE_SIZE = 2048
        val PREVIEW_KEYS = setOf(
            RearDisplay.KEY_PAGE_CLOCK,
            RearDisplay.KEY_PAGE_MUSIC,
            RearDisplay.KEY_PAGE_PICTURE,
            RearDisplay.KEY_PICTURE,
        )
    }
}
