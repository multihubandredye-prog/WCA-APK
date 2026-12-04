package com.wca.independente

import android.content.Context
import android.view.Choreographer
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.View
import android.widget.LinearLayout

/** Borda luminosa inspirada no contêiner da Central, desenhada sem recursos externos. */
class CartaoAnimado(context: Context) : LayoutEspacado(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var angle = 0f
    private var running = false
    private var lastFrame = 0L
    private val frames = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (frameTimeNanos - lastFrame >= 30_000_000L) {
                lastFrame = frameTimeNanos
                angle = (frameTimeNanos % 5_000_000_000L) * 360f / 5_000_000_000f
                invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun updateFrames() {
        val shouldRun = isAttachedToWindow && windowVisibility == View.VISIBLE
        if (shouldRun && !running) { running = true; Choreographer.getInstance().postFrameCallback(frames) }
        else if (!shouldRun && running) { running = false; Choreographer.getInstance().removeFrameCallback(frames) }
    }
    init { orientation = VERTICAL; setWillNotDraw(false); val p = (18*density).toInt(); setPadding(p,p,p,p) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); updateFrames() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateFrames() }
    override fun onDetachedFromWindow() { running = false; Choreographer.getInstance().removeFrameCallback(frames); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = RectF(density, density, width-density, height-density)
        paint.style = Paint.Style.FILL; paint.shader = null; paint.color = TemaWca.superficie(context, Color.rgb(10, 24, 34))
        canvas.drawRoundRect(r, 22*density, 22*density, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2*density
        val gradient = SweepGradient(width/2f, height/2f, intArrayOf(Color.TRANSPARENT, TemaWca.acento(context, 0xff0f9dcb.toInt()), TemaWca.acento(context, 0xffb5fb2a.toInt()), Color.TRANSPARENT, Color.TRANSPARENT), floatArrayOf(0f, 50f/360f, 110f/360f, 170f/360f, 1f))
        val m = Matrix(); m.setRotate(angle, width/2f, height/2f); gradient.setLocalMatrix(m)
        paint.shader = gradient; canvas.drawRoundRect(r, 22*density, 22*density, paint); paint.shader = null
    }
}
