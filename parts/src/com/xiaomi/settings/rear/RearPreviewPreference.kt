/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.xiaomi.settings.R

class RearPreviewPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {

    var onAdjust: (() -> Unit)? = null
    private var current = 0

    init {
        layoutResource = R.layout.rear_preview
        isSelectable = false
    }

    fun refresh() = notifyChanged()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val preview = holder.findViewById(R.id.preview) as Preview
        val inflater = LayoutInflater.from(
            context.createConfigurationContext(
                Configuration().apply { densityDpi = RearDisplay.DENSITY_DPI }
            )
        )
        val pages = pages(inflater)
        val root = inflater.inflate(R.layout.rear_pager, null)
        val pager = root.findViewById<RecyclerView>(R.id.pager)
        val indicator = root.findViewById<LinearLayout>(R.id.indicator)
        if (pages.size > 1) {
            indicator.alpha = 1f
            repeat(pages.size) { inflater.inflate(R.layout.rear_indicator_dot, indicator) }
        }
        current = current.coerceAtMost(pages.size - 1)
        fun updateIndicator() {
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
        val snap = PagerSnapHelper()
        pager.layoutManager = LinearLayoutManager(inflater.context)
        pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = pages.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(FrameLayout(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(MATCH, MATCH)
                }) {}

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val view = pages[position]
                (view.parent as? ViewGroup)?.removeView(view)
                (holder.itemView as FrameLayout).apply { removeAllViews(); addView(view) }
            }
        }
        pager.setItemViewCacheSize(pages.size)
        snap.attachToRecyclerView(pager)
        pager.scrollToPosition(current)
        updateIndicator()
        pager.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) rv.parent.requestDisallowInterceptTouchEvent(true)
                return false
            }
        })
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) return
                val view = snap.findSnapView(pager.layoutManager) ?: return
                current = pager.getChildAdapterPosition(view).takeIf { it >= 0 } ?: return
                updateIndicator()
            }
        })
        preview.screen.removeAllViews()
        preview.screen.addView(root, FrameLayout.LayoutParams(RearDisplay.WIDTH, RearDisplay.HEIGHT))
    }

    private fun pages(inflater: LayoutInflater): List<View> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val file = RearDisplay.pictureFile(context)
        val metadata = if (prefs.getBoolean(RearDisplay.KEY_PAGE_MUSIC, true)) {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(null).firstNotNullOfOrNull { it.metadata }
        } else {
            null
        }
        return buildList {
            if (prefs.getBoolean(RearDisplay.KEY_PAGE_CLOCK, true)) add(clock(inflater))
            if (prefs.getBoolean(RearDisplay.KEY_PAGE_PICTURE, false) && file.exists()) {
                add((inflater.inflate(R.layout.rear_picture, null) as ImageView).apply {
                    setImageBitmap(BitmapFactory.decodeFile(file.path))
                    setOnClickListener { onAdjust?.invoke() }
                })
            }
            metadata?.let { add(music(inflater, it)) }
        }.ifEmpty { listOf(clock(inflater)) }
    }

    private fun clock(inflater: LayoutInflater) = inflater.inflate(R.layout.rear_clock, null).also { view ->
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.let { RearPresentation.bindBattery(view, it) }
    }

    private fun music(inflater: LayoutInflater, metadata: MediaMetadata) =
        inflater.inflate(R.layout.rear_media, null).apply {
            findViewById<ImageView>(R.id.art_image).setImageBitmap(
                metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            )
            findViewById<TextView>(R.id.title).apply {
                text = metadata.getText(MediaMetadata.METADATA_KEY_TITLE)
                isSelected = true
            }
        }

    class Preview(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

        val screen = FrameLayout(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.12f)
            }
            clipToOutline = true
        }

        init {
            setBackgroundResource(R.drawable.rear_module)
            addView(screen)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = width * MODULE_H / MODULE_W
            screen.measure(
                MeasureSpec.makeMeasureSpec(width * SCREEN_W / MODULE_W, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height * SCREEN_H / MODULE_H, MeasureSpec.EXACTLY),
            )
            setMeasuredDimension(width, height)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val left = width * SCREEN_X / MODULE_W
            val top = height * SCREEN_Y / MODULE_H
            screen.layout(left, top, left + screen.measuredWidth, top + screen.measuredHeight)
            val scale = screen.measuredWidth / RearDisplay.WIDTH.toFloat()
            screen.getChildAt(0)?.apply {
                pivotX = 0f
                pivotY = 0f
                scaleX = scale
                scaleY = scale
            }
        }

        private companion object {
            const val MODULE_W = 360
            const val MODULE_H = 220
            const val SCREEN_X = 268
            const val SCREEN_Y = 26
            const val SCREEN_W = 72
            const val SCREEN_H = 168
        }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}
