package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * Marca de vídeo sobre a miniatura: círculo escuro com um triângulo.
 *
 * Desenhado com Path/Paint porque o caractere de play não existe em todos os fontes
 * e, quando existe, sai como emoji — o aplicativo não usa emoji nos textos.
 */
class PlayMarcador(context: Context, private val cor: Int) : View(context) {
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val triangulo = Path()

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val raio = minOf(cx, cy)
        pincel.style = Paint.Style.FILL
        pincel.color = 0xAA000000.toInt()
        canvas.drawCircle(cx, cy, raio, pincel)
        pincel.color = if (Color.alpha(cor) == 0) Color.WHITE else cor
        triangulo.reset()
        triangulo.moveTo(cx - raio * .28f, cy - raio * .44f)
        triangulo.lineTo(cx + raio * .46f, cy)
        triangulo.lineTo(cx - raio * .28f, cy + raio * .44f)
        triangulo.close()
        canvas.drawPath(triangulo, pincel)
    }
}
