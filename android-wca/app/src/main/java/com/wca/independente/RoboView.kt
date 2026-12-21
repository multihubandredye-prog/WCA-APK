package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import java.io.File

/**
 * O robo do tudo-OK NO CANTINHO DO CABECALHO (21/12: "voltar ao que tava
 * antes... por causa da posicao padrao dele" — a casa volta a ser o cantinho,
 * como em 18/12; entre 20/12 e 21/12 ele morou sobre a linha do diagrama).
 *
 * Desde a noite de 18/12 quem roda e' o VIDEO baixado (video/robot-ok.mp4),
 * mudo e em loop. O fundo do video e' preto puro; como o cartao tambem e'
 * quase preto, a mesclagem SCREEN tira o preto da jogada e so' o robo aparece,
 * do jeito que o GIF antigo aparecia com o fundo transparente. Se o video
 * ainda nao chegou, cai no GIF antigo (images/robot-ok.gif); sem arquivo
 * nenhum, nada e' exibido.
 */
class RoboView(context: Context) : FrameLayout(context) {
    private val video = RoboVideo(context)
    private val gif = RoboGif(context)

    init {
        // A mesclagem vale para o bloco inteiro quando ele entra no cartao.
        setLayerType(LAYER_TYPE_HARDWARE, Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        })
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(gif, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        gif.visibility = GONE
        video.aoTamanho = { w, h ->
            val lp = layoutParams
            if (lp != null) {
                val alvo = (lp.height.toFloat() * w / h).toInt().coerceAtMost((88 * resources.displayMetrics.density).toInt())
                if (lp.width != alvo) { lp.width = alvo; layoutParams = lp }
            }
        }
    }

    /**
     * Carrega o video (ou o GIF reserva) ja' baixado; null = esvazia.
     *
     * Sempre do zero (19/12, segunda rodada): depois que o app e' congelado
     * pela tela de recentes, o reprodutor podia ficar VIVO mas preso a uma
     * superficie velha -- tocava sem desenhar e o robo sumia ate' parar o app.
     * Aqui a superficie do TextureView e' recriada (tirar e recolocar o video
     * destroi e recria a SurfaceTexture) e um reprodutor novo nasce amarrado a
     * ela. O botao de voltar do segundo plano usa esta mesma porta.
     */
    fun carregar(arquivo: File?) {
        video.soltar()
        gif.filme = null
        gif.visibility = GONE
        video.visibility = GONE
        if (video.parent === this) removeView(video)
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        when {
            arquivo == null -> {}
            arquivo.name.endsWith(".mp4") -> {
                video.visibility = VISIBLE
                video.carregar(arquivo)
            }
            else -> {
                gif.visibility = VISIBLE
                gif.carregar(arquivo)
            }
        }
    }

    /** Tem midia carregada (video pronto ou GIF decodificado)? */
    fun pronto(): Boolean = gif.filme != null || video.pronto()

    /** O video esta' de fato rodando (ou o GIF reserva esta' carregado)? */
    fun estaTocando(): Boolean = gif.filme != null || video.estaTocando()

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        if (visibility == VISIBLE) video.continuar() else video.pausar()
    }

    override fun onDetachedFromWindow() {
        video.soltar()
        super.onDetachedFromWindow()
    }

    /** O video: mudo, em loop, e parado quando o cartao some. */
    private class RoboVideo(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
        private var mp: MediaPlayer? = null
        private var arquivo: File? = null
        var aoTamanho: ((Int, Int) -> Unit)? = null

        init {
            surfaceTextureListener = this
        }

        /** Ha' reprodutor vivo? */
        fun pronto(): Boolean = mp != null

        /** O reprodutor existe e esta' tocando? */
        fun estaTocando(): Boolean = mp?.isPlaying == true

        fun carregar(f: File) {
            soltar()
            arquivo = f
            if (isAvailable) surfaceTexture?.let { preparar(it) }
        }

        private fun preparar(st: SurfaceTexture) {
            val f = arquivo ?: return
            mp = runCatching {
                MediaPlayer().apply {
                    setSurface(Surface(st))
                    setDataSource(f.absolutePath)
                    isLooping = true
                    setVolume(0f, 0f)
                    setOnErrorListener { _, _, _ -> soltar(); true }
                    setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aoTamanho?.invoke(w, h) }
                    prepareAsync()
                    setOnPreparedListener { if (visibility == VISIBLE) start() }
                }
            }.getOrNull()
        }

        fun continuar() {
            // Cura sozinha (19/12): se o reprodutor morreu, volta a preparar na
            // hora de tocar de novo -- roda a cada veredito do diagrama.
            if (mp == null && arquivo != null && isAvailable) {
                surfaceTexture?.let { preparar(it) }
            }
            runCatching { mp?.start() }
        }
        fun pausar() { runCatching { mp?.pause() } }
        fun soltar() {
            runCatching { mp?.release() }
            mp = null
        }

        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { preparar(st) }
        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { soltar(); return true }
        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    }

    /** Reserva: o GIF antigo do robo, caso o video ainda nao tenha chegado. */
    private class RoboGif(context: Context) : View(context) {
        var filme: Movie? = null
        private val inicio = SystemClock.uptimeMillis()

        fun carregar(arquivo: File) {
            filme = runCatching { arquivo.inputStream().use { Movie.decodeStream(it) } }.getOrNull()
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
}
