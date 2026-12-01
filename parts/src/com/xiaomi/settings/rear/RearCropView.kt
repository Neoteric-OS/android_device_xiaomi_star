/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

class RearCropView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var bitmap: Bitmap? = null
        set(value) {
            field = value
            reset()
        }

    private val transform = Matrix()
    private val frame = RectF()
    private val framePath = Path()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dim = Paint().apply { color = 0xB0000000.toInt() }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2
        color = Color.WHITE
    }

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector) = true.also {
                transform.postScale(detector.scaleFactor, detector.scaleFactor, detector.focusX, detector.focusY)
                clamp()
            }
        })

    private val panDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float) = true.also {
            transform.postTranslate(-dx, -dy)
            clamp()
        }
    })

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        var fh = h * 0.8f
        var fw = fh * RearDisplay.WIDTH / RearDisplay.HEIGHT
        if (fw > w * 0.8f) {
            fw = w * 0.8f
            fh = fw * RearDisplay.HEIGHT / RearDisplay.WIDTH
        }
        frame.set((w - fw) / 2, (h - fh) / 2, (w + fw) / 2, (h + fh) / 2)
        framePath.reset()
        framePath.addRoundRect(frame, fw * 0.12f, fw * 0.12f, Path.Direction.CW)
        reset()
    }

    private fun reset() {
        val bitmap = bitmap ?: return
        val scale = maxOf(frame.width() / bitmap.width, frame.height() / bitmap.height)
        transform.setScale(scale, scale)
        transform.postTranslate(
            frame.centerX() - bitmap.width * scale / 2, frame.centerY() - bitmap.height * scale / 2
        )
        invalidate()
    }

    private fun bounds() = bitmap!!.let { RectF(0f, 0f, it.width.toFloat(), it.height.toFloat()) }
        .also(transform::mapRect)

    private fun clamp() {
        var rect = bounds()
        if (rect.width() < frame.width() || rect.height() < frame.height()) {
            val scale = maxOf(frame.width() / rect.width(), frame.height() / rect.height())
            transform.postScale(scale, scale, frame.centerX(), frame.centerY())
            rect = bounds()
        }
        transform.postTranslate(
            when {
                rect.left > frame.left -> frame.left - rect.left
                rect.right < frame.right -> frame.right - rect.right
                else -> 0f
            },
            when {
                rect.top > frame.top -> frame.top - rect.top
                rect.bottom < frame.bottom -> frame.bottom - rect.bottom
                else -> 0f
            },
        )
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        scaleDetector.onTouchEvent(event)
        panDetector.onTouchEvent(event)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val bitmap = bitmap ?: return
        canvas.drawBitmap(bitmap, transform, bitmapPaint)
        canvas.save()
        canvas.clipOutPath(framePath)
        canvas.drawPaint(dim)
        canvas.restore()
        canvas.drawPath(framePath, border)
    }

    fun crop(): Bitmap = Bitmap.createBitmap(
        RearDisplay.WIDTH * OUTPUT_SCALE, RearDisplay.HEIGHT * OUTPUT_SCALE, Bitmap.Config.ARGB_8888
    ).also {
        val matrix = Matrix(transform).apply {
            postTranslate(-frame.left, -frame.top)
            postScale(it.width / frame.width(), it.height / frame.height())
        }
        Canvas(it).drawBitmap(bitmap!!, matrix, bitmapPaint)
    }

    private companion object {
        const val OUTPUT_SCALE = 3
    }
}
