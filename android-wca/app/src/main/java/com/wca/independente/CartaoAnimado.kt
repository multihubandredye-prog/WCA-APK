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
    init {
        orientation = VERTICAL; setWillNotDraw(false)
        val p = (18*density).toInt(); setPadding(p,p,p,p)
        // Filhos que passam da borda (o dominó das abas desce alguns dp durante a
        // onda) continuam sendo desenhados: quem corta é o clipToOutline abaixo,
        // feito na FORMA ARREDONDADA. Com o recorte retangular padrão do Android a
        // aba aparecia com a base cortada em linha reta.
        clipChildren = false
    }

    /**
     * Recorte na forma do cartão (cantos arredondados), em vez do retângulo.
     *
     * O cartão tem de recortar o próprio conteúdo: é o que garante a quina
     * arredondada. Só que o recorte antigo era o retângulo do cartão inteiro, e
     * QUALQUER coisa que passasse um pixel da borda aparecia cortada em linha
     * reta — foi o que aconteceu com as abas durante o dominó (print da 1.0.35:
     * as cinco com a base rente na mesma linha).
     *
     * Com `clipToOutline` a área de recorte passa a ser a silhueta arredondada,
     * e não o retângulo: o efeito visual do conteúdo continua limitado ao
     * cartão, mas o que passa da borda reta é recortado pela curva, sem aquele
     * corte seco. O recorte é reaplicado quando o tamanho muda.
     */
    private fun aplicarRecorteArredondado() {
        val raio = 22 * density
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, raio)
            }
        }
        clipToOutline = true
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); aplicarRecorteArredondado(); updateFrames() }
    override fun onSizeChanged(w: Int, h: Int, antigaLargura: Int, antigaAltura: Int) {
        super.onSizeChanged(w, h, antigaLargura, antigaAltura)
        if (outlineProvider != null) invalidateOutline()
    }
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
