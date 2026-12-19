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
 * O robo do tudo-OK no cantinho do cabecalho do cartao (18/12).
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

    /** Carrega o video (ou o GIF reserva) ja' baixado; null = esvazia. */
    fun carregar(arquivo: File?) {
        // Mesmo arquivo, ja' carregado e saudavel: nao reinicia a danca (o
        // recarregamento acontece a cada volta do segundo plano).
        if (arquivo != null && video.jaEstaCarregado(arquivo)) return
        video.soltar()
        gif.filme = null
        gif.visibility = GONE
        video.visibility = GONE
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
        private var carregadoTamanho = 0L
        private var carregadoTempo = 0L
        // Erro de midia de verdade (arquivo quebrado): para de tentar sozinho
        // ate' o proximo carregar. Sem isto, cada tentativa virava um MediaPlayer
        // novo a cada 5 s para sempre.
        private var erroDeMidia = false
        var aoTamanho: ((Int, Int) -> Unit)? = null

        init {
            surfaceTextureListener = this
        }

        /** True quando este mesmo arquivo ja' esta' carregado e pronto. */
        fun jaEstaCarregado(f: File): Boolean =
            mp != null && !erroDeMidia && f == arquivo &&
                f.length() == carregadoTamanho && f.lastModified() == carregadoTempo

        fun carregar(f: File) {
            soltar()
            arquivo = f
            carregadoTamanho = f.length()
            carregadoTempo = f.lastModified()
            erroDeMidia = false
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
                    setOnErrorListener { _, _, _ -> soltar(); erroDeMidia = true; true }
                    setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aoTamanho?.invoke(w, h) }
                    prepareAsync()
                    setOnPreparedListener { if (visibility == VISIBLE) start() }
                }
            }.getOrNull()
            if (mp == null) erroDeMidia = true
        }

        fun continuar() {
            // Cura sozinha (19/12): depois de limpar os recentes/ir para o
            // segundo plano, o reprodutor podia morrer e o robo ficava INVISIVEL
            // (preto no SCREEN) ate' parar o app. Se morreu sem ser erro de
            // midia, volta a preparar aqui -- que roda a cada veredito do
            // diagrama.
            if (mp == null && !erroDeMidia && arquivo != null && isAvailable) {
                surfaceTexture?.let { preparar(it) }
            }
            runCatching { mp?.start() }
        }
        fun pausar() { runCatching { mp?.pause() } }
        fun soltar() {
            runCatching { mp?.release() }
            mp = null
        }

        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
            erroDeMidia = false
            preparar(st)
        }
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
