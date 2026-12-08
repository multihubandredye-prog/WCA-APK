package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.View

/**
 * Roda de cores completa, desenhada em Kotlin puro.
 *
 * O seletor antigo (input type=color no HTML) não abria dentro do WebView, e a
 * paleta fixa de 14 amostras não cobre "uma cor personalizada". Esta vista tem:
 *
 *  - a **roda** de matiz/saturação (o dedo escolhe qualquer cor);
 *  - uma faixa de **brilho** logo abaixo;
 *  - um **ponto de seleção** que acompanha o dedo.
 *
 * Tudo é desenhado com Paint: nenhum arquivo de imagem, nenhuma dependência.
 * A cor escolhida volta em [aoEscolher] como ARGB (alfa cheio).
 */
class CirculoDeCores(context: Context, private val aoEscolher: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val roda = RectF()
    private val faixa = RectF()
    private val densidade = resources.displayMetrics.density

    private var matiz = 95f          // 0..360
    private var saturacao = .75f     // 0..1
    private var brilho = .95f        // 0..1

    /** Roda em tamanho fixo: cabe na janela de configurações. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val largura = (280 * densidade).toInt()
        val lado = (largura + 46 * densidade).toInt()
        setMeasuredDimension(resolveSize(largura, widthMeasureSpec), resolveSize(lado, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val margem = 10 * densidade
        val lado = minOf(w - 2 * margem, h - (46 * densidade) - 2 * margem)
        val esquerda = (w - lado) / 2f
        roda.set(esquerda, margem, esquerda + lado, margem + lado)
        val topo = margem + lado + 14 * densidade
        faixa.set(margem, topo, w - margem, topo + 22 * densidade)
    }

    fun definir(argb: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        matiz = hsv[0]; saturacao = hsv[1]; brilho = hsv[2]
        if (brilho < .35f) brilho = .35f   // a roda fica visível mesmo com cor escura
        invalidate()
    }

    fun cor(): Int = Color.HSVToColor(floatArrayOf(matiz, saturacao, brilho))

    override fun onDraw(canvas: Canvas) {
        if (roda.isEmpty) return
        // ---- roda: matiz gira, saturação cresce do centro para a borda
        paint.shader = SweepGradient(roda.centerX(), roda.centerY(),
            intArrayOf(
                Color.HSVToColor(floatArrayOf(0f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(60f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(120f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(180f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(240f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(300f, 1f, brilho)),
                Color.HSVToColor(floatArrayOf(360f, 1f, brilho))
            ), null)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(roda.centerX(), roda.centerY(), roda.width() / 2f, paint)
        paint.shader = android.graphics.RadialGradient(
            roda.centerX(), roda.centerY(), roda.width() / 2f,
            Color.WHITE, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawCircle(roda.centerX(), roda.centerY(), roda.width() / 2f, paint)
        paint.shader = null
        // Contorno discreto.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = densidade
        paint.color = 0x33FFFFFF
        canvas.drawCircle(roda.centerX(), roda.centerY(), roda.width() / 2f, paint)

        // ---- ponto de seleção
        val raio = roda.width() / 2f * saturacao
        val angulo = Math.toRadians(matiz.toDouble())
        val px = roda.centerX() + (raio * Math.cos(angulo)).toFloat()
        val py = roda.centerY() + (raio * Math.sin(angulo)).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * densidade
        paint.color = Color.WHITE
        canvas.drawCircle(px, py, 8 * densidade, paint)
        paint.strokeWidth = 1.5f * densidade
        paint.color = 0xAA000000.toInt()
        canvas.drawCircle(px, py, 9.5f * densidade, paint)

        // ---- faixa de brilho
        if (!faixa.isEmpty) {
            val corPlena = Color.HSVToColor(floatArrayOf(matiz, saturacao, 1f))
            paint.style = Paint.Style.FILL
            paint.shader = android.graphics.LinearGradient(
                faixa.left, 0f, faixa.right, 0f,
                intArrayOf(Color.BLACK, corPlena), null, android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(faixa, faixa.height() / 2f, faixa.height() / 2f, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * densidade
            paint.color = Color.WHITE
            val bx = faixa.left + faixa.width() * brilho
            canvas.drawCircle(bx, faixa.centerY(), faixa.height() / 2.4f, paint)
        }

        // ---- amostra da cor escolhida, no canto da faixa
        paint.style = Paint.Style.FILL
        paint.color = cor()
        canvas.drawCircle(faixa.right - faixa.height() / 2f, faixa.centerY(), faixa.height() / 2.6f, paint)
    }

    private fun moverDoDedo(x: Float, y: Float): Boolean {
        if (!roda.isEmpty && y <= roda.bottom + 4 * densidade) {
            val dx = x - roda.centerX(); val dy = y - roda.centerY()
            val distancia = kotlin.math.sqrt(dx * dx + dy * dy)
            val raio = roda.width() / 2f
            saturacao = (distancia / raio).coerceIn(0f, 1f)
            if (distancia > 2f) {
                val graus = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                matiz = (if (graus < 0) graus + 360f else graus).coerceIn(0f, 360f)
            }
            aoEscolher(cor()); invalidate(); return true
        }
        if (!faixa.isEmpty && y >= faixa.top - 8 * densidade) {
            brilho = ((x - faixa.left) / faixa.width()).coerceIn(0f, 1f)
            aoEscolher(cor()); invalidate(); return true
        }
        return false
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE ->
                return moverDoDedo(event.x, event.y)
            android.view.MotionEvent.ACTION_UP -> {
                moverDoDedo(event.x, event.y); performClick(); return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick(); return true
    }
}
