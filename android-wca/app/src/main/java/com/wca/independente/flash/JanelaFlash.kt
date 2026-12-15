package com.wca.independente.flash

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Janela flutuante do Flash: fica por cima de QUALQUER aplicativo.
 *
 * Antes, fora do WCA o cartão só aparecia como notificação — o que obrigava a
 * abrir a barra para ler, não tinha contagem regressiva e não dava para mover
 * nem redimensionar. Esta janela resolve os três pontos do teste:
 *  - aparece sobre o WhatsApp (ou o app que estiver na frente);
 *  - mostra a contagem regressiva e fecha sozinha no tempo configurado;
 *  - arrasta pelo cabeçalho e redimensiona pela alça do canto, nos dois eixos.
 *
 * Tamanho e posição ficam salvos em FlashEventos e voltam no próximo cartão.
 *
 * A permissão é a de "aparecer sobre outros apps" (SYSTEM_ALERT_WINDOW). Sem
 * ela o caminho continua sendo a notificação — nunca os dois juntos.
 */
object JanelaFlash {
    private val principal = Handler(Looper.getMainLooper())
    private val tempo = Handler(Looper.getMainLooper())

    private var gerenciador: WindowManager? = null
    private var raiz: FrameLayout? = null
    private var parametros: WindowManager.LayoutParams? = null
    private var cartaoAtual: FlashEventos.Cartao? = null
    private var contador: TextView? = null
    private var aoFechar: (() -> Unit)? = null
    private var restante = 0
    /** Outro cartão entrou na frente: o fechamento programado não deve falar nada. */
    private var geracao = 0

    /** O Android só deixa abrir janela sobre outros apps com esta permissão. */
    fun disponivel(c: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)

    fun ativa(): Boolean = raiz != null

    /**
     * Abre o cartão. Devolve false quando não há permissão ou outra janela já
     * está na tela (quem chama decide: notificação ou tela do app).
     */
    fun abrir(c: Context, cartao: FlashEventos.Cartao, aoFechar: () -> Unit): Boolean {
        if (!disponivel(c)) return false
        var aberta = false
        val montar = { aberta = montarJanela(c.applicationContext, cartao, aoFechar) }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            montar()
        } else {
            // O receptor chama de outra thread; views só podem nascer na principal.
            val espera = CountDownLatch(1)
            principal.post { runCatching { montar() }; espera.countDown() }
            runCatching { espera.await(2, TimeUnit.SECONDS) }
        }
        return aberta
    }

    /** Texto traduzido no idioma escolhido no aplicativo. */
    private fun t(c: Context, texto: String): String = runCatching {
        com.wca.independente.IdiomaWca.t(c, texto)
    }.getOrDefault(texto)

    /** Fecha o cartão na tela e libera o próximo da fila. */
    fun fechar(c: Context, avisando: Boolean = true) {
        val tarefa = { fecharAgora(c.applicationContext, avisando) }
        if (Looper.myLooper() == Looper.getMainLooper()) tarefa()
        else principal.post { runCatching { tarefa() } }
    }

    private fun fecharAgora(c: Context, avisando: Boolean) {
        geracao++
        tempo.removeCallbacksAndMessages(null)
        val wm = gerenciador
        val vista = raiz
        raiz = null
        parametros = null
        cartaoAtual = null
        contador = null
        gerenciador = null
        if (wm != null && vista != null) runCatching { wm.removeViewImmediate(vista) }
        // O aviso do mesmo cartão, se tiver ido para a barra, sai junto.
        runCatching {
            c.getSystemService(NotificationManager::class.java)?.cancel(FlashEventos.ID_AVISO)
        }
        val aviso = aoFechar
        aoFechar = null
        if (avisando && aviso != null) runCatching { aviso() }
    }

    // ------------------------------------------------------------------ montagem

    @SuppressLint("ClickableViewAccessibility")
    private fun montarJanela(c: Context, cartao: FlashEventos.Cartao, aviso: () -> Unit): Boolean {
        if (raiz != null) return false
        val wm = c.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val dm = c.resources.displayMetrics
        val densidade = dm.density
        fun dp(v: Int) = (v * densidade).toInt()

        val corFundo = runCatching { Color.parseColor(cartao.fundo) }.getOrDefault(0xFF0A1822.toInt())
        val corTexto = runCatching { Color.parseColor(cartao.texto) }.getOrDefault(0xFFE8F6F5.toInt())
        val corDestaque = runCatching { Color.parseColor(cartao.cor) }.getOrDefault(0xFFB5FB2A.toInt())

        // Tamanho salvo (o mesmo que o usuário deixou no cartão anterior).
        val largura = (dm.widthPixels * FlashEventos.largura(c)).toInt().coerceAtLeast(dp(190))
        val altura = (dm.heightPixels * FlashEventos.altura(c)).toInt().coerceAtLeast(dp(150))

        val janela = FrameLayout(c).apply {
            background = GradientDrawable().apply {
                setColor(corFundo)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), corDestaque)
            }
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }

        // ---- cabeçalho: arrasta a janela
        val titulo = TextView(c).apply {
            text = cartao.titulo
            textSize = 15f
            setTextColor(corDestaque)
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            setPadding(0, dp(6), dp(8), dp(6))
        }
        // Barra de arrasto: sem ela o cabeçalho era só mais uma linha de texto e
        // ninguém descobria que dá para mover a janela. A faixa e a linha logo
        // abaixo separam o cabeçalho do conteúdo.
        val barraArrasto = TextView(c).apply {
            text = "≡"
            textSize = 15f
            setTextColor(corDestaque)
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(8), 0)
            contentDescription = t(c, "Arraste para mover")
        }
        val rotuloContagem = TextView(c).apply {
            textSize = 12f
            setTextColor(corDestaque)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                setColor(0x33000000)
                cornerRadius = dp(10).toFloat()
            }
        }
        val botaoFechar = TextView(c).apply {
            text = "✕"
            textSize = 16f
            setTextColor(corDestaque)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(6), dp(4))
            setOnClickListener { fechar(c) }
        }
        val linhaCabecalho = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(barraArrasto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(titulo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(rotuloContagem, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(botaoFechar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val separador = android.view.View(c).apply { setBackgroundColor((corDestaque and 0x00FFFFFF) or 0x55000000) }
        val cabecalho = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(linhaCabecalho)
            addView(separador, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(2)
            })
        }

        // ---- corpo rolável
        val corpo = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(22))
        }
        // ---- prévia da mídia: a mesma miniatura da aba RECEBIMENTOS
        // (imagem, figurinha ou quadro do vídeo). Sem miniatura o cartão não
        // muda: só o evento sem mídia é que fica só com as linhas.
        val previa = FlashEventos.miniatura(c, cartao.imagem)
        if (previa != null) {
            // Quadradinho, não um painel: a prévia é só para reconhecer a mídia.
            val alturaPrevia = dp(96)
            val imagem = android.widget.ImageView(c).apply {
                setImageBitmap(previa)
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply {
                    setColor(0x22000000)
                    cornerRadius = dp(10).toFloat()
                }
                contentDescription = t(c, "Miniatura da mídia")
            }
            val quadro = FrameLayout(c).apply { addView(imagem) }
            if (cartao.midia == "Video" || cartao.midia == "VideoNote") {
                // Marca de vídeo: sem ela a prévia parece uma foto parada. O
                // triângulo é desenhado (View), não é o caractere de play.
                quadro.addView(com.wca.independente.PlayMarcador(c, corDestaque),
                    FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
            }
            // 96dp de lado, alinhado à esquerda: antes ocupava a largura toda do
            // cartão e empurrava as linhas do evento para fora da tela.
            corpo.addView(quadro, LinearLayout.LayoutParams(dp(96), alturaPrevia).apply { bottomMargin = dp(8) })
        }
        for ((rotulo, valor) in cartao.linhas) {
            corpo.addView(TextView(c).apply {
                // rotulo vazio = texto livre da tarefa, sem prefixo
                text = if (rotulo.isEmpty()) valor else "$rotulo: $valor"
                textSize = 12.5f
                setTextColor(corTexto)
                setPadding(0, dp(2), 0, dp(2))
            })
        }

        // ---- JSON completo: copiar e expandir
        if (cartao.json.isNotBlank()) {
            val separadorJson = android.view.View(c).apply {
                setBackgroundColor((corTexto and 0x00FFFFFF) or 0x33000000)
            }
            corpo.addView(separadorJson, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(8); bottomMargin = dp(6)
            })
            val jsonDobrado = TextView(c).apply {
                // Começa recolhido: o teste abre o JSON quando precisa dele.
                text = cartao.json
                textSize = 11f
                setTextColor(corTexto)
                isSingleLine = false
                visibility = android.view.View.GONE
                setTextIsSelectable(true)
                typeface = Typeface.MONOSPACE
            }
            corpo.addView(jsonDobrado)

            val acompanhar = TextView(c).apply {
                text = t(c, "Copiar")
                textSize = 12f
                setTextColor(corDestaque)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(0x22000000)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), corDestaque)
                }
            }
            val verJson = TextView(c).apply {
                text = t(c, "Expandir JSON")
                textSize = 12f
                setTextColor(corDestaque)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(0x22000000)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), corDestaque)
                }
            }
            val acoesJson = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(verJson, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = dp(6)
                })
                addView(acompanhar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            corpo.addView(acoesJson)
            verJson.setOnClickListener {
                val abrir = jsonDobrado.visibility != android.view.View.VISIBLE
                jsonDobrado.visibility = if (abrir) android.view.View.VISIBLE else android.view.View.GONE
                verJson.text = t(c, if (abrir) "Recolher JSON" else "Expandir JSON")
            }
            acompanhar.setOnClickListener {
                runCatching {
                    val area = c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    area.setPrimaryClip(android.content.ClipData.newPlainText("Flash WCA", cartao.json))
                    android.widget.Toast.makeText(c, t(c, "JSON copiado"), android.widget.Toast.LENGTH_SHORT).show()
                }
                // Copiar não fecha o cartão: o teste ainda pode querer ler na tela.
            }
        }

        val rolagem = ScrollView(c).apply {
            addView(corpo)
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val conteudo = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(cabecalho)
            addView(rolagem)
        }
        janela.addView(conteudo, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // ---- modo global: desligar daqui mesmo (sem voltar às Configurações)
        if (FlashEventos.podeDesligar(cartao)) {
            val desligar = TextView(c).apply {
                text = t(c, "DESLIGAR")
                textSize = 11.5f
                setTextColor(corDestaque)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(0x22000000)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), corDestaque)
                }
                contentDescription = t(c, "Desligar o Flash de todo evento recebido")
            }
            desligar.setOnClickListener {
                // desligar() já fecha esta janela (limparFilaGlobal) e limpa a fila.
                FlashEventos.desligarDoCartao(c)
            }
            corpo.addView(desligar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
        }

        // ---- alça de redimensionar (canto inferior direito): largura e altura
        val alca = TextView(c).apply {
            text = "⤡"
            textSize = 16f
            setTextColor(corDestaque)
            gravity = Gravity.CENTER
        }
        janela.addView(alca, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END))

        // ---- parâmetros da janela
        val tipo = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(
            largura, altura, tipo,
            // NOT_FOCUSABLE: digitar no WhatsApp continua funcionando com o cartão na tela.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        // Posição salva é o centro do cartão: sobrevive a mudança de tamanho.
        p.x = ((dm.widthPixels * FlashEventos.posicaoX(c)) - largura / 2f).toInt()
            .coerceIn(-largura / 3, dm.widthPixels - largura / 2)
        p.y = ((dm.heightPixels * FlashEventos.posicaoY(c)) - altura / 2f).toInt()
            .coerceIn(0, dm.heightPixels - altura / 3)

        gerenciador = wm
        raiz = janela
        parametros = p
        cartaoAtual = cartao
        aoFechar = aviso

        // ---- arrastar pelo cabeçalho
        var deslocX = 0f
        var deslocY = 0f
        val arrastar = android.view.View.OnTouchListener { _, evento ->
            when (evento.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    deslocX = evento.rawX - p.x
                    deslocY = evento.rawY - p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (evento.rawX - deslocX).toInt()
                    p.y = (evento.rawY - deslocY).toInt()
                    runCatching { wm.updateViewLayout(janela, p) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Guarda o centro em fração da tela.
                    FlashEventos.definirPosicao(
                        c,
                        (p.x + p.width / 2f) / dm.widthPixels,
                        (p.y + p.height / 2f) / dm.heightPixels
                    )
                    true
                }
                else -> false
            }
        }
        titulo.setOnTouchListener(arrastar)
        barraArrasto.setOnTouchListener(arrastar)

        // ---- redimensionar pela alça (largura e altura)
        var inicioX = 0f
        var inicioY = 0f
        var larguraInicial = 0
        var alturaInicial = 0

        fun aplicarTamanho(novaLargura: Int, novaAltura: Int) {
            p.width = novaLargura.coerceIn(dp(190), dm.widthPixels)
            p.height = novaAltura.coerceIn(dp(150), dm.heightPixels)
            // Depois de crescer, o cartão não pode sair da tela pelas bordas.
            p.x = p.x.coerceIn(-p.width / 3, dm.widthPixels - p.width / 2)
            p.y = p.y.coerceIn(0, dm.heightPixels - p.height / 3)
            runCatching { wm.updateViewLayout(janela, p) }
        }

        alca.setOnTouchListener { _, evento ->
            when (evento.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    inicioX = evento.rawX
                    inicioY = evento.rawY
                    larguraInicial = p.width
                    alturaInicial = p.height
                    alca.animate().scaleX(1.15f).scaleY(1.15f).setDuration(80).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    aplicarTamanho(
                        larguraInicial + (evento.rawX - inicioX).toInt(),
                        alturaInicial + (evento.rawY - inicioY).toInt()
                    )
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    alca.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                    FlashEventos.definirTamanho(
                        c,
                        p.width.toFloat() / dm.widthPixels,
                        p.height.toFloat() / dm.heightPixels
                    )
                    true
                }
                else -> false
            }
        }

        return runCatching {
            wm.addView(janela, p)
            contador = rotuloContagem
            iniciarContagem(c, cartao.segundos)
            true
        }.getOrElse {
            raiz = null
            parametros = null
            gerenciador = null
            cartaoAtual = null
            aoFechar = null
            false
        }
    }

    /** Conta os segundos na tela e fecha ao chegar em zero. */
    private fun iniciarContagem(c: Context, segundos: Int) {
        restante = segundos
        atualizarContador()
        tempo.removeCallbacksAndMessages(null)
        val passo = object : Runnable {
            override fun run() {
                restante -= 1
                if (restante <= 0) {
                    fechar(c)
                    return
                }
                atualizarContador()
                tempo.postDelayed(this, 1000L)
            }
        }
        tempo.postDelayed(passo, 1000L)
    }

    private fun atualizarContador() {
        contador?.text = restante.toString() + "s"
    }
}
