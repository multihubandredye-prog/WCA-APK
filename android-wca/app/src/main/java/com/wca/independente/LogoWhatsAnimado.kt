package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import android.view.Choreographer
import android.view.View

/** Anel e marca abaixo do cartão, como na Central; anima somente enquanto visível. */
class LogoWhatsAnimado(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // PNG evita ambiguidades de comandos de arco SVG no VectorDrawable em alguns Androids.
    // Uma falha de carregamento não deve impedir o aplicativo de abrir.
    private val icon = runCatching { context.getDrawable(R.drawable.whatsapp_marca)?.mutate() }.getOrNull()
    private var angle = 0f
    private var running = false
    private var lastFrame = 0L
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(time: Long) {
            if (!running) return
            if (time - lastFrame >= 30_000_000L) {
                lastFrame = time; angle = (time % 3_000_000_000L) * 360f / 3_000_000_000f; invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun sync() {
        val visible = isAttachedToWindow && windowVisibility == VISIBLE && isShown
        if (visible && !running) { running = true; Choreographer.getInstance().postFrameCallback(callback) }
        else if (!visible && running) { running = false; Choreographer.getInstance().removeFrameCallback(callback) }
    }
    init { contentDescription = "WhatsApp" }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); sync() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); sync() }
    override fun onDetachedFromWindow() { running = false; Choreographer.getInstance().removeFrameCallback(callback); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = width / 2f; val y = height / 2f; val radius = 32 * density
        val gradient = SweepGradient(x, y, intArrayOf(0x00000000, TemaWca.acento(context,0xff0f9dcb.toInt()), TemaWca.acento(context,0xffb5fb2a.toInt()), 0x00000000, 0x00000000), floatArrayOf(0f, 60f/360f, 120f/360f, 200f/360f, 1f))
        val matrix = Matrix(); matrix.setRotate(angle, x, y); gradient.setLocalMatrix(matrix)
        paint.shader = gradient; paint.style = Paint.Style.STROKE; paint.strokeWidth = 3 * density
        canvas.drawCircle(x, y, radius, paint); paint.shader = null
        val half = (13.5f * density).toInt()
        icon?.let { it.setBounds(x.toInt()-half, y.toInt()-half, x.toInt()+half, y.toInt()+half); it.draw(canvas) }
    }
}
