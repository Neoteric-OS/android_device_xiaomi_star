/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.Display
import androidx.preference.PreferenceManager
import com.xiaomi.settings.R

class RearDisplayService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private lateinit var displayManager: DisplayManager
    private lateinit var powerManager: PowerManager
    private lateinit var sessionManager: MediaSessionManager

    private var display: Display? = null
    private var presentation: RearPresentation? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var media: MediaController? = null
    private var lastMainOn = true
    private var playing = false
    private var shown = false
    private var notification: RearPresentation.Notification? = null
    private var lastPage: RearPresentation.Page? = null

    private val sleepRunnable = Runnable { hide() }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplay()
        override fun onDisplayRemoved(displayId: Int) = refreshDisplay()
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == display?.displayId) {
                onRearStateChanged()
                return
            }
            if (displayId == Display.DEFAULT_DISPLAY) onMainPowerChanged()
        }
    }

    private val doubleTapObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = updateDoubleTap()
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == RearDisplay.KEY_ENABLE) updateDoubleTap()
        if (key == RearDisplay.KEY_PICTURE) presentation?.reloadPicture()
        when {
            !enabled -> hide()
            mainOn -> onMainOn()
            shown -> show()
        }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_POWER_CONNECTED) return onMainPowerChanged()
            if (!mainOn) show()
        }
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = onMediaChanged()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val started = state?.state == PlaybackState.STATE_PLAYING && !playing
            playing = state?.state == PlaybackState.STATE_PLAYING
            if (started && !mainOn && musicEnabled) {
                show(RearPresentation.Page.MUSIC)
            } else {
                onMediaChanged()
            }
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener {
        updateMedia(it.orEmpty())
    }

    private val mainOn get() = powerManager.isInteractive(Display.DEFAULT_DISPLAY)
    private val enabled get() = prefs.getBoolean(RearDisplay.KEY_ENABLE, false)
    private val notificationsEnabled get() = prefs.getBoolean(RearDisplay.KEY_NOTIFICATIONS, false)
    private val musicEnabled get() = prefs.getBoolean(RearDisplay.KEY_PAGE_MUSIC, true)
    private val mirroring get() = enabled && mainOn && prefs.getBoolean(RearDisplay.KEY_MIRROR, false)

    private fun pages() = buildList {
        if (prefs.getBoolean(RearDisplay.KEY_PAGE_CLOCK, true)) add(RearPresentation.Page.CLOCK)
        if (prefs.getBoolean(RearDisplay.KEY_PAGE_PICTURE, false) &&
            RearDisplay.pictureFile(this@RearDisplayService).exists()
        ) add(RearPresentation.Page.PICTURE)
        if (musicEnabled && media?.metadata != null) add(RearPresentation.Page.MUSIC)
        if (notificationsEnabled && notification != null) add(RearPresentation.Page.NOTIFICATION)
    }.ifEmpty { listOf(RearPresentation.Page.CLOCK) }

    private fun rebind(focus: RearPresentation.Page? = null) {
        if (shown) presentation?.bind(pages(), media, notification, focus)
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        displayManager = getSystemService(DisplayManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        sessionManager = getSystemService(MediaSessionManager::class.java)

        display = RearDisplay.find(displayManager)
        Log.d(TAG, "Rear display: $display")
        displayManager.registerDisplayListener(displayListener, handler)
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DOUBLE_TAP_TO_WAKE), false, doubleTapObserver
        )
        updateDoubleTap()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        registerReceiver(powerReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        sessionManager.addOnActiveSessionsChangedListener(sessionsListener, null, handler)
        updateMedia(sessionManager.getActiveSessions(null))
        RearDisplay.onNotificationPosted = { handler.post { onNotificationPosted(it) } }
        RearDisplay.onNotificationRemoved = { handler.post { onNotificationRemoved(it) } }

        lastMainOn = mainOn
        if (lastMainOn) onMainOn() else show()
    }

    override fun onDestroy() {
        RearDisplay.onNotificationPosted = null
        RearDisplay.onNotificationRemoved = null
        hide()
        release()
        displayManager.unregisterDisplayListener(displayListener)
        contentResolver.unregisterContentObserver(doubleTapObserver)
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        unregisterReceiver(powerReceiver)
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        media?.unregisterCallback(mediaCallback)
        super.onDestroy()
    }

    private fun onMainPowerChanged() {
        val on = mainOn
        if (on == lastMainOn) return
        lastMainOn = on
        if (on) onMainOn() else show()
    }

    private fun onMainOn() = if (mirroring) mirror() else hide()

    private fun mirror() {
        val display = display ?: return
        release()
        wake(display)
        lock(display).acquire()
    }

    private fun wake(display: Display) {
        powerManager.wakeUp(
            SystemClock.uptimeMillis(), PowerManager.WAKE_REASON_APPLICATION, TAG, display.displayId
        )
        displayManager.setBrightness(
            display.displayId, prefs.getInt(RearDisplay.KEY_BRIGHTNESS, 50) / 100f
        )
    }

    private fun lock(display: Display) = wakeLock ?: powerManager.newWakeLock(
        PowerManager.SCREEN_BRIGHT_WAKE_LOCK, TAG, display.displayId
    ).apply { setReferenceCounted(false) }.also { wakeLock = it }

    private fun onRearStateChanged() {
        val display = display ?: return
        val on = display.state == Display.STATE_ON
        when {
            on && !shown && !mirroring && powerManager.isInteractive(display.displayId) -> if (enabled) show() else hide()
            !on && shown -> release()
        }
    }

    private fun refreshDisplay() {
        val found = RearDisplay.find(displayManager)
        if (found?.displayId == display?.displayId) return
        release()
        display = found
    }

    private fun updateDoubleTap() {
        val on = enabled && secureInt(Settings.Secure.DOUBLE_TAP_TO_WAKE, 0) == 1
        runCatching { RearDisplay.DOUBLE_TAP_NODE.writeText(if (on) "1" else "0") }
            .onFailure { Log.e(TAG, "Failed to set rear double tap", it) }
    }

    private fun updateMedia(controllers: List<MediaController>) {
        media?.unregisterCallback(mediaCallback)
        media = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        media?.registerCallback(mediaCallback, handler)
        playing = media?.playbackState?.state == PlaybackState.STATE_PLAYING
        onMediaChanged()
    }

    private fun onMediaChanged() = rebind()

    private fun onNotificationPosted(sbn: StatusBarNotification) {
        if (mainOn || !enabled || !notificationsEnabled) return
        if (toRearNotification(sbn) == null) return
        show(RearPresentation.Page.NOTIFICATION)
    }

    private fun onNotificationRemoved(key: String?) {
        if (key != null && key != notification?.key) return
        updateNotification()
        rebind()
    }

    private fun updateNotification() {
        notification = RearDisplay.listener?.active()?.firstNotNullOfOrNull(::toRearNotification)
    }

    private fun toRearNotification(sbn: StatusBarNotification): RearPresentation.Notification? {
        if (secureInt(Settings.Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS) == 0) return null
        val notification = sbn.notification
        if (notification.visibility == Notification.VISIBILITY_SECRET) return null
        val redact = notification.visibility != Notification.VISIBILITY_PUBLIC &&
            secureInt(Settings.Secure.LOCK_SCREEN_ALLOW_PRIVATE_NOTIFICATIONS) == 0
        val content = if (redact) notification.publicVersion else notification
        val extras = content?.extras
        val app = runCatching {
            packageManager.getApplicationInfo(sbn.packageName, 0)
        }.getOrNull() ?: return null
        return RearPresentation.Notification(
            key = sbn.key,
            icon = packageManager.getApplicationIcon(app),
            app = packageManager.getApplicationLabel(app),
            title = extras?.getCharSequence(Notification.EXTRA_TITLE),
            text = if (content == null) {
                getString(R.string.rear_notification_hidden)
            } else {
                extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras?.getCharSequence(Notification.EXTRA_TEXT)
            },
        )
    }

    private fun secureInt(name: String, default: Int = 1) =
        Settings.Secure.getInt(contentResolver, name, default)

    private fun show(focus: RearPresentation.Page? = null) {
        val display = display ?: return
        if (!enabled) return
        Log.d(TAG, "show focus=$focus display=${display.displayId}")
        handler.removeCallbacks(sleepRunnable)
        wake(display)
        updateNotification()
        val presentation = presentation ?: RearPresentation(
            this, display,
            onInteract = { if (shown) show() },
            onSleep = { if (prefs.getBoolean(RearDisplay.KEY_DOUBLE_TAP, true)) hide() },
        ).also {
            presentation = it
        }
        presentation.bind(
            pages(), media, notification,
            focus ?: lastPage.takeIf { !shown },
        )
        presentation.show()

        val timeout = prefs.getString(RearDisplay.KEY_TIMEOUT, "10000")!!.toLong()
        val lock = lock(display)
        if (timeout > 0) {
            lock.acquire(timeout)
            handler.postDelayed(sleepRunnable, timeout)
        } else {
            lock.acquire()
        }
        shown = true
    }

    private fun hide() {
        Log.d(TAG, "hide")
        handler.removeCallbacks(sleepRunnable)
        wakeLock?.release()
        val display = display ?: return release()
        powerManager.goToSleep(
            display.displayId, SystemClock.uptimeMillis(), PowerManager.GO_TO_SLEEP_REASON_APPLICATION, 0
        )
        // Otherwise dismissed in onRearStateChanged once off; dismissing first mirrors the main display.
        if (display.state == Display.STATE_OFF) release()
    }

    private fun release() {
        handler.removeCallbacks(sleepRunnable)
        wakeLock?.release()
        presentation?.currentPage?.let { lastPage = it }
        presentation?.dismiss()
        presentation = null
        shown = false
    }

    companion object {
        private const val TAG = "XiaomiPartsRear"
    }
}
