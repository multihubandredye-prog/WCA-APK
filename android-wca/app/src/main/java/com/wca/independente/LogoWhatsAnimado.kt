package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import android.view.Choreographer
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Marca do WhatsApp com o anel do tema e tres pontos orbitando.
 *
 * O anel e a marca vinham parados: o unico movimento era o giro do gradiente, e
 * os tres pontos cinza que apareciam na tela nao tinham explicacao nenhuma —
 * eram sobras do desenho paradas no espaco. Agora o conjunto e' uma orbita:
 * o anel gira, a marca respira de leve e os tres pontos acompanham o circulo,
 * cada um com o seu atraso, no acento do tema.
 */
class LogoWhatsAnimado(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    // Marca em VETOR (ic_whats_wca): o PNG de 216px ficava serrilhado quando o
    // aplicativo desenhava acima de ~60dp. Uma falha de carregamento nao pode
    // impedir o aplicativo de abrir.
    private val icon = runCatching { context.getDrawable(R.drawable.ic_whats_wca)?.mutate() }.getOrNull()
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
    /** Raio do anel: cabe na View com folga para os pontos da orbita. */
    private fun raio(): Float = minOf(30 * density, height / 2f - 16 * density).coerceAtLeast(8 * density)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = width / 2f; val y = height / 2f; val radius = raio()
        val gradient = SweepGradient(x, y, intArrayOf(0x00000000, TemaWca.acento(context,0xff0f9dcb.toInt()), TemaWca.acento(context,0xffb5fb2a.toInt()), 0x00000000, 0x00000000), floatArrayOf(0f, 60f/360f, 120f/360f, 200f/360f, 1f))
        val matrix = Matrix(); matrix.setRotate(angle, x, y); gradient.setLocalMatrix(matrix)
        paint.shader = gradient; paint.style = Paint.Style.STROKE; paint.strokeWidth = 3 * density
        canvas.drawCircle(x, y, radius, paint); paint.shader = null
        // Marca no centro, com um respiro leve na escala (1 a 1,03).
        val volta = angle * (2f * Math.PI.toFloat() / 360f)
        val escala = 1f + .02f * sin(volta)
        val half = (13.5f * density * escala).toInt()
        icon?.let { it.setBounds(x.toInt()-half, y.toInt()-half, x.toInt()+half, y.toInt()+half); it.draw(canvas) }
        // Tres pontos na orbita: mesma volta do anel, cada um 120 graus a frente,
        // com tamanho e brilho oscilando. Antes eles apareciam soltos e parados.
        pincel.style = Paint.Style.FILL
        pincel.color = TemaWca.acento(context, 0xffb5fb2a.toInt())
        val orbita = radius * 1.22f
        for (i in 0..2) {
            val rad = volta + i * (2f * Math.PI.toFloat() / 3f)
            val pulso = .55f + .45f * sin(rad * 2f + i)
            pincel.alpha = (90 + 140 * pulso).toInt().coerceIn(40, 255)
            val px = x + orbita * cos(rad)
            val py = y + orbita * sin(rad)
            canvas.drawCircle(px, py, (1.9f + 1.1f * pulso) * density, pincel)
        }
        pincel.alpha = 255
    }
}
