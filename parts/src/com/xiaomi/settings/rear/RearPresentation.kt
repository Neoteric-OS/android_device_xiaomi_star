/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Presentation
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.os.BatteryManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.transition.TransitionManager
import android.view.Display
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.xiaomi.settings.R
import java.text.NumberFormat

class RearPresentation(
    context: Context,
    display: Display,
    private val onInteract: () -> Unit,
    onSleep: () -> Unit,
) : Presentation(context, display, android.R.style.Theme_DeviceDefault_NoActionBar) {

    enum class Page { CLOCK, PICTURE, MUSIC, NOTIFICATION }

    data class Notification(
        val key: String,
        val icon: Drawable,
        val app: CharSequence,
        val title: CharSequence?,
        val text: CharSequence?,
    )

    init {
        window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    }

    private val inflater = LayoutInflater.from(
        context.createDisplayContext(display).createConfigurationContext(
            Configuration().apply { densityDpi = RearDisplay.DENSITY_DPI }
        )
    )

    private val root = inflater.inflate(R.layout.rear_pager, null)
    private val pager = root.findViewById<RecyclerView>(R.id.pager)
    private val indicator = root.findViewById<LinearLayout>(R.id.indicator)
    private val snap = PagerSnapHelper()
    private val views = mutableMapOf<Page, View>()
    private var pages = listOf<Page>()
    private var current = 0
    private var media: MediaController? = null
    private var spin: ObjectAnimator? = null
    private val hideIndicator = Runnable { indicator.animate().alpha(0f) }
    private var battery: Intent? = null
    private var hasNotification = false

    private val doubleTap = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent) = true.also { onSleep() }
    })

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            battery = intent
            views[Page.CLOCK]?.let(::bindBattery)
        }
    }

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = pages.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(FrameLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(MATCH, MATCH)
                setOnTouchListener { _, event -> doubleTap.onTouchEvent(event) }
            }) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val view = pageView(pages[position])
            (view.parent as? ViewGroup)?.removeView(view)
            (holder.itemView as FrameLayout).apply { removeAllViews(); addView(view) }
        }
    }

    init {
        setContentView(root)
        pager.layoutManager = LinearLayoutManager(context)
        pager.adapter = adapter
        pager.setItemViewCacheSize(Page.values().size)
        snap.attachToRecyclerView(pager)
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    onInteract()
                    flashIndicator()
                }
                if (newState != RecyclerView.SCROLL_STATE_IDLE) return
                val view = snap.findSnapView(pager.layoutManager) ?: return
                current = pager.getChildAdapterPosition(view).takeIf { it >= 0 } ?: return
                updateIndicator()
            }
        })
    }

    fun bind(
        pages: List<Page>,
        controller: MediaController?,
        notification: Notification?,
        focus: Page? = null,
    ) {
        media = controller
        if (Page.MUSIC in pages) controller?.let(::bindMedia) else spin?.pause()
        notification?.let(::bindNotification)
        hasNotification = notification != null
        views[Page.CLOCK]?.let(::bindNotificationDot)
        val target = focus?.takeIf { it in pages } ?: this.pages.getOrNull(current)
        if (pages != this.pages) {
            this.pages = pages
            adapter.notifyDataSetChanged()
            indicator.removeAllViews()
            repeat(pages.size) { inflater.inflate(R.layout.rear_indicator_dot, indicator) }
            indicator.visibility = if (pages.size > 1) View.VISIBLE else View.GONE
        }
        val index = pages.indexOf(target).takeIf { it >= 0 } ?: current.coerceAtMost(pages.size - 1)
        if (index != current || focus != null) {
            current = index
            pager.scrollToPosition(index)
            flashIndicator()
        }
        updateIndicator()
    }

    val currentPage get() = pages.getOrNull(current)

    fun reloadPicture() {
        val view = views.remove(Page.PICTURE) ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        pages.indexOf(Page.PICTURE).takeIf { it >= 0 }?.let(adapter::notifyItemChanged)
    }

    override fun onStart() {
        super.onStart()
        context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStop() {
        context.unregisterReceiver(batteryReceiver)
        spin?.cancel()
        super.onStop()
    }

    private fun pageView(page: Page) = views.getOrPut(page) {
        when (page) {
            Page.CLOCK -> inflater.inflate(R.layout.rear_clock, null).also {
                bindBattery(it)
                bindNotificationDot(it)
            }
            Page.PICTURE -> inflater.inflate(R.layout.rear_picture, null).apply {
                (this as ImageView).setImageBitmap(
                    BitmapFactory.decodeFile(RearDisplay.pictureFile(context).path)
                )
            }
            Page.MUSIC -> createMediaView()
            Page.NOTIFICATION -> inflater.inflate(R.layout.rear_notification, null)
        }
    }

    private fun updateIndicator() {
        TransitionManager.beginDelayedTransition(indicator)
        for (i in 0 until indicator.childCount) {
            val dot = indicator.getChildAt(i)
            dot.isActivated = i == current
            dot.layoutParams = dot.layoutParams.apply {
                height = dot.resources.getDimensionPixelSize(
                    if (i == current) R.dimen.rear_dot_active else R.dimen.rear_dot
                )
            }
        }
    }

    private fun flashIndicator() {
        if (pages.size < 2) return
        indicator.removeCallbacks(hideIndicator)
        indicator.animate().alpha(1f)
        indicator.postDelayed(hideIndicator, INDICATOR_TIMEOUT_MS)
    }

    private fun bindMedia(controller: MediaController) {
        val view = pageView(Page.MUSIC)
        val metadata = controller.metadata ?: return
        view.findViewById<ImageView>(R.id.art_image).setImageBitmap(
            metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        )
        view.findViewById<TextView>(R.id.title).apply {
            val title = metadata.getText(MediaMetadata.METADATA_KEY_TITLE) ?: ""
            if (text.toString() != title.toString()) text = title
            isSelected = true
        }
        spin?.apply {
            when {
                !controller.isPlaying -> pause()
                isStarted -> resume()
                else -> start()
            }
        }
    }

    private fun createMediaView() = inflater.inflate(R.layout.rear_media, null).apply {
        val art = findViewById<View>(R.id.art)
        spin = ObjectAnimator.ofFloat(art, View.ROTATION, 0f, 360f).apply {
            duration = SPIN_DURATION_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
        }
        art.setOnClickListener {
            media?.let { if (it.isPlaying) it.transportControls.pause() else it.transportControls.play() }
            onInteract()
        }
        findViewById<View>(R.id.next).setOnClickListener {
            media?.transportControls?.skipToNext()
            onInteract()
        }
        findViewById<View>(R.id.previous).setOnClickListener {
            media?.transportControls?.skipToPrevious()
            onInteract()
        }
    }

    private fun bindBattery(view: View) {
        battery?.let { bindBattery(view, it) }
    }

    private fun bindNotificationDot(view: View) {
        view.findViewById<View>(R.id.notification_dot).visibility =
            if (hasNotification) View.VISIBLE else View.GONE
    }

    private fun bindNotification(notification: Notification) {
        pageView(Page.NOTIFICATION).apply {
            findViewById<ImageView>(R.id.icon).setImageDrawable(notification.icon)
            findViewById<TextView>(R.id.app).text = notification.app
            findViewById<TextView>(R.id.title).setTextOrHide(notification.title)
            findViewById<TextView>(R.id.text).setTextOrHide(notification.text)
        }
    }

    private val MediaController.isPlaying
        get() = playbackState?.state == PlaybackState.STATE_PLAYING

    private fun TextView.setTextOrHide(value: CharSequence?) {
        text = value
        visibility = if (value.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    companion object {
        private const val SPIN_DURATION_MS = 15000L
        private const val INDICATOR_TIMEOUT_MS = 1500L
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

        fun bindBattery(view: View, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            view.findViewById<ImageView>(R.id.battery_icon).setImageLevel(level * 100)
            view.findViewById<View>(R.id.battery_charging).visibility =
                if (charging) View.VISIBLE else View.GONE
            view.findViewById<TextView>(R.id.battery_level).text =
                NumberFormat.getPercentInstance().format(level / 100.0)
        }
    }
}
