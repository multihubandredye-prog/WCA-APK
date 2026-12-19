package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Movie
import android.os.SystemClock
import android.view.View
import java.io.File

/**
 * O robo do tudo-OK no cantinho do cabecalho do cartao (18/12). O GIF vem das
 * midias baixadas (images/robot-ok.gif) e cada quadro dele ja' nasce completo,
 * com o fundo restaurado a cada passo: nada de imagem fantasma na animacao.
 */
class RoboGifView(context: Context) : View(context) {
    private var filme: Movie? = null
    private val inicio = SystemClock.uptimeMillis()

    /** Le o GIF baixado (ou esvazia, se o arquivo nao existe mais). */
    fun carregar(arquivo: File?) {
        filme = runCatching {
            arquivo?.inputStream()?.use { Movie.decodeStream(it) }
        }.getOrNull()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val m = filme ?: return
        val dur = m.duration().coerceAtLeast(1)
        val t = ((SystemClock.uptimeMillis() - inicio) % dur).toInt()
        m.setTime(t)
        val sx = width.toFloat() / m.width().coerceAtLeast(1)
        val sy = height.toFloat() / m.height().coerceAtLeast(1)
        c.save()
        c.scale(sx, sy)
        m.draw(c, 0f, 0f)
        c.restore()
        postInvalidateOnAnimation()
    }
}
