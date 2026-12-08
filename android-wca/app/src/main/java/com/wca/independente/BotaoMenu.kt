package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.cos

/** Pulso e brilho da Central: ciclo de 2,5 segundos, escala de 1 a 1,08. */
class BotaoMenu(context: Context) : TextView(context) {
    private var running = false
    private var startNanos = 0L
    private val density = resources.displayMetrics.density
    private val frames = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (startNanos == 0L) startNanos = frameTimeNanos
            val phase = ((frameTimeNanos - startNanos) % 2_500_000_000L).toDouble() / 2_500_000_000.0
            val progress = ((1.0 - cos(phase * 2.0 * Math.PI)) / 2.0).toFloat()
            val scale = 1f + .08f * progress
            scaleX = scale; scaleY = scale
            setShadowLayer((2f + 4f * progress) * density, 0f, 0f, android.graphics.Color.argb((40 + 70 * progress).toInt(), 181, 251, 42))
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    init {
        val d = density
        text = ""; gravity = Gravity.CENTER; contentDescription = IdiomaWca.t(context, "Abrir menu")
        minimumWidth = (44*d).toInt(); minimumHeight = (36*d).toInt()
        setTextColor(android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()), intArrayOf(0xff102116.toInt(), 0xffb5fb2a.toInt()))); setTypeface(null, Typeface.BOLD)
        setPadding((10*d).toInt(), (4*d).toInt(), (10*d).toInt(), (4*d).toInt())
        fun bg(color: Int, stroke: Int) = GradientDrawable().apply { cornerRadius = 12*d; setColor(color); setStroke((1.5f*d).toInt().coerceAtLeast(1), stroke) }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), bg(TemaWca.acento(context,0xffb5fb2a.toInt()), TemaWca.acento(context,0xffffd54f.toInt())))
            addState(intArrayOf(), bg(0x143f6124, TemaWca.acento(context,0xff8bc52b.toInt())))
        }
        isClickable = true; isFocusable = true
    }
    private val linhas = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f * density; strokeCap = Paint.Cap.ROUND }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        linhas.color = if (isPressed) 0xff102116.toInt() else 0xffb5fb2a.toInt()
        for (i in 0..2) { val y = height * (0.32f + 0.18f * i); canvas.drawLine(width * 0.28f, y, width * 0.72f, y, linhas) }
    }
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
    private fun updateFrames() {
        val shouldRun = isAttachedToWindow && windowVisibility == View.VISIBLE && isShown
        if (shouldRun && !running) { running = true; startNanos = 0; Choreographer.getInstance().postFrameCallback(frames) }
        else if (!shouldRun && running) { running = false; Choreographer.getInstance().removeFrameCallback(frames) }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); updateFrames() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateFrames() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); updateFrames() }
    override fun onDetachedFromWindow() { running = false; Choreographer.getInstance().removeFrameCallback(frames); super.onDetachedFromWindow() }
}
