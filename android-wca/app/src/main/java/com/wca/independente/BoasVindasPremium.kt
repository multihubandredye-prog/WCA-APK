package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Choreographer
import android.view.View
import kotlin.math.sin

/** Coroa oscilante e três brilhos com os períodos da cena Central. */
class BoasVindasPremium(context: Context) : View(context) {
    var nameText: String = ""; set(value) { field = value.uppercase(); invalidate() }
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var time = 0L
    private var running = false
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            time = frameTimeNanos; invalidate(); Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun update() {
        val enabled = isAttachedToWindow && windowVisibility == VISIBLE && visibility == VISIBLE
        if (enabled && !running) { running = true; Choreographer.getInstance().postFrameCallback(frame) }
        else if (!enabled && running) { running = false; Choreographer.getInstance().removeFrameCallback(frame) }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); update() }
    override fun onDetachedFromWindow() { running = false; Choreographer.getInstance().removeFrameCallback(frame); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); update() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); if (changedView === this) update() }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) { setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (74*density).toInt()) }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sec = time / 1_000_000_000.0
        val cx = width / 2f
        paint.color = Color.rgb(255, 215, 0); paint.alpha = 255; paint.textSize = 22*density; paint.isFakeBoldText = false
        canvas.save(); canvas.rotate((sin(sec * 2 * Math.PI / 2.5) * 4).toFloat(), cx, 20*density)
        val bob = (sin(sec * 2 * Math.PI / 2.5) * 3*density).toFloat()
        val cw = 16*density; val ctop = 6*density - bob; val cbase = 20*density - bob
        val coroa = Path().apply { moveTo(cx - cw, cbase); lineTo(cx - cw, ctop + 4*density); lineTo(cx - cw/2, ctop + 8*density); lineTo(cx - cw/4, ctop); lineTo(cx, ctop + 7*density); lineTo(cx + cw/4, ctop); lineTo(cx + cw/2, ctop + 8*density); lineTo(cx + cw, ctop + 4*density); lineTo(cx + cw, cbase); close() }
        canvas.drawPath(coroa, paint); canvas.restore()
        paint.isFakeBoldText = true; paint.textSize = 19*density; paint.setShadowLayer(8*density, 0f, 0f, 0x99ffd700.toInt())
        val shown = if (nameText.length <= 26) nameText else nameText.take(25) + "…"
        canvas.drawText(shown, cx, 58*density, paint); paint.clearShadowLayer(); paint.isFakeBoldText = false
        val offsets = floatArrayOf(-1f, 1f, .2f); val delays = doubleArrayOf(0.0, .6, 1.1)
        val half = (paint.measureText(shown) / 2).coerceAtMost(width/2f - 16*density)
        for (i in 0..2) {
            val phase = ((sec - delays[i]) % 1.6 + 1.6) % 1.6
            val pulse = sin(Math.PI * phase / 1.6).toFloat().coerceIn(0f, 1f)
            paint.alpha = (255*pulse).toInt(); paint.textSize = (8 + 4*pulse)*density
            val x = cx + offsets[i] * (half + 10*density); val y = if (i == 0) 37*density else if (i == 1) 55*density else 70*density
            canvas.drawCircle(x, y, (2.2f + 1.6f*pulse)*density, paint)
        }
        paint.alpha = 255
    }
}
