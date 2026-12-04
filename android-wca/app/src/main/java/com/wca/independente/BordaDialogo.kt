package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.Choreographer
import android.view.View
import android.widget.FrameLayout

/** Moldura do painel em tela inteira, sem reduzir a área útil da lista. */
class BordaDialogo(context: Context) : FrameLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    init {
        outlineProvider=object:ViewOutlineProvider(){ override fun getOutline(view:View,outline:Outline) { outline.setRoundRect(0,0,view.width,view.height,18f*density) } }
        clipToOutline=true
    }
    private var running = false
    private var angle = 0f
    private var last = 0L
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            if (!running) return
            if (t - last >= 30_000_000L) { last=t; angle=(t%4_000_000_000L)*360f/4_000_000_000f; invalidate() }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun atualizar() {
        val ativo = isAttachedToWindow && windowVisibility == View.VISIBLE
        if (ativo && !running) { running=true; Choreographer.getInstance().postFrameCallback(frame) }
        else if (!ativo && running) { running=false; Choreographer.getInstance().removeFrameCallback(frame) }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); atualizar() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); atualizar() }
    override fun onDetachedFromWindow() { running=false; Choreographer.getInstance().removeFrameCallback(frame); super.onDetachedFromWindow() }
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val stroke=2*density; val r=RectF(stroke/2,stroke/2,width-stroke/2,height-stroke/2)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=stroke
        val grad=SweepGradient(width/2f,height/2f,intArrayOf(TemaWca.acento(context,0xff11a5c0.toInt()),TemaWca.acento(context,0xffb5fb2a.toInt()),TemaWca.acento(context,0xffe0bf4d.toInt()),TemaWca.acento(context,0xff11a5c0.toInt())),null)
        val m=Matrix();m.setRotate(angle,width/2f,height/2f);grad.setLocalMatrix(m);paint.shader=grad
        canvas.drawRoundRect(r,18f*density,18f*density,paint);paint.shader=null
    }
}
