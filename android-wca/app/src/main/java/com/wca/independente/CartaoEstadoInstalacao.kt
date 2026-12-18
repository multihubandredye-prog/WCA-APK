package com.wca.independente

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Indicador animado API <-> WhatsApp do cartao da home (17/12, pedido com um
 * HTML de exemplo): dois nos (API WCA / WhatsApp) ligados por uma linha com
 * pacotes viajando, na estrutura e nas cores do exemplo -- porem SEM cronometro
 * proprio. Cada no' so' muda quando a confirmacao chega de verdade: a API pelo
 * [atualizar] (que espelha setApiStatus/atualizarResumo) e a conexao pelo
 * [verificando] (a consulta real /devices do cicloAviso). Nada avanca sozinho.
 */
class CartaoEstadoInstalacao(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).toInt()

    /**
     * Desenho do projeto JA' com o tema escolhido.
     *
     * O cartao e' redesenhado a cada consulta (`atualizar`); com as cores cruas
     * o indicador e o divisor voltavam ao verde-limao do projeto no tema
     * escolhido (print de 08/12, 21:14). A marca impede que o pintor generico
     * mexa de novo no que ja' saiu pronto.
     */
    private fun shape(color: Int, stroke: Int, radius: Int) = TemaWca.pintarDesenho(context, GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat(); setColor(color); setStroke(dp(1).coerceAtLeast(1), stroke)
    })

    private val web = WebView(context)
    // Estados REAIS do diagrama; nenhum deles avanca por tempo.
    private var checando = true
    private var apiEstado = "chk"   // chk | on | off
    private var waEstado = "chk"    // chk | on | off
    private var telefone = ""
    private var pausado = false
    // 1.1.149: os cinco pontos da trilha (arquivos locais -> conexao), cada um
    // verde/vermelho conforme a checagem REAL correspondente.
    private var arquivosEstado = "chk" // chk | on | off
    private var listaEstado = "chk"    // chk | on | off
    // Robo do "tudo OK": animacao baixada do repositorio (resources/media),
    // mostrada no meio do cartao so' quando as cinco fases e os dois nos estao
    // verdes. Sem o arquivo, nada aparece (18/12).
    private var paginaPronta = false
    private var roboEnviado = false

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        // O fundo em gradiente tambem passa pelo tema: no tema claro ele precisa
        // virar o cartao claro, e nao continuar petroleo.
        background = TemaWca.pintarDesenho(context, GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xff102831.toInt(), 0xff08141d.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff28505a.toInt())
        })
        web.setBackgroundColor(Color.TRANSPARENT)
        web.isVerticalScrollBarEnabled = false
        web.isHorizontalScrollBarEnabled = false
        @SuppressLint("SetJavaScriptEnabled")
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = false
        // O diagrama e' 100% local: nada de rede dentro do WebView.
        web.settings.blockNetworkLoads = true
        // "Tamanho da interface" vale para o aplicativo todo (DPI).
        WebViewEscala.dialogo(web)
        addView(web, LayoutParams(LayoutParams.MATCH_PARENT, alturaPadrao()))
        // 17/12 18:20: a altura crua (152 PX, nao dp -- LayoutParams mede em px)
        // cortava titulo, subtitulo e barra do diagrama ("comendo as informacoes
        // de baixo"). Agora a altura e' a do CONTEUDO medido no proprio HTML;
        // CSS px = dp neste WebView (useWideViewPort desligado), entao o valor
        // medido ja' serve direto. O chute inicial so' vale ate o HTML carregar.
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                paginaPronta = true; ajustarAltura(); injetarRobo()
            }
        }
        web.loadUrl("file:///android_asset/status-conexao.html")
    }

    private fun alturaPadrao(): Int = dp((180 * EscalaTela.escalaUsuario(context)).toInt()).coerceAtLeast(dp(140))

    private fun ajustarAltura() {
        web.evaluateJavascript(
            "(function(){var b=document.body,h=document.documentElement;return Math.ceil(Math.max(b?b.scrollHeight:0,h?h.scrollHeight:0));})()"
        ) { v ->
            val css = v?.trim('"')?.toIntOrNull() ?: return@evaluateJavascript
            if (css <= 0) return@evaluateJavascript
            val alvo = dp(css)
            val lp = web.layoutParams ?: return@evaluateJavascript
            if (lp.height != alvo) { lp.height = alvo; web.layoutParams = lp }
        }
    }

    /**
     * Manda o GIF do robo (se ja' baixado) para o diagrama, uma unica vez por
     * carregamento de pagina. O HTML decide sozinho quando mostra: so' com tudo
     * OK. Arquivo ausente = nenhuma injecao = nada exibido.
     */
    private fun injetarRobo() {
        if (roboEnviado || !paginaPronta) return
        val f = MidiasWca.arquivo(context, "images/robot-ok.gif") ?: return
        val b64 = runCatching {
            android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)
        }.getOrNull() ?: return
        roboEnviado = true
        avaliar("window.WCA&&WCA.definir({robo:'data:image/gif;base64,$b64'})")
    }

    /** O botao "Baixar midia" acabou de trazer arquivos novos: rele o robo. */
    fun recarregarMidias() {
        roboEnviado = false
        injetarRobo()
    }

    fun atualizar(api: String, state: String, phone: String, online: Boolean, arquivos: String, lista: String) {
        arquivosEstado = arquivos
        listaEstado = lista
        apiEstado = when {
            api.equals("Reiniciando", true) -> "chk"
            online -> "on"
            else -> "off"
        }
        waEstado = when {
            state.equals("CONECTADO", true) -> "on"
            state.equals("CONECTANDO", true) -> "chk"
            state.equals("DESCONECTADO", true) -> "off"
            else -> "chk"
        }
        telefone = phone
        renderizar()
    }

    /**
     * A verificacao REAL comecou/terminou (a chamada /devices do cicloAviso).
     * E' este sinal -- e nao um cronometro -- que move o indicador.
     */
    fun verificando(emAndamento: Boolean) {
        checando = emAndamento
        renderizar()
    }

    fun ocultar() {
        pausado = true
        avaliar("window.WCA&&WCA.pausar(true)")
    }

    private fun renderizar() {
        // 1.1.150/151: o texto de status e o numero da conta sairam de cena --
        // a animacao (nos + trilha) ja mostra o estado de tudo; o numero vive
        // na aba Conexoes, que e' o lugar de identidade. [telefone] continua
        // chegando por causa da assinatura fixa do atualizar.
        val linha = when {
            apiEstado == "chk" || waEstado == "chk" -> "chk"
            apiEstado == "on" && waEstado == "on" -> "on"
            else -> "off"
        }
        // 1.1.152: a barra de progresso nao recebe mais um valor proprio --
        // ela obedece a trilha de pontos no proprio HTML (para no primeiro
        // ponto em checagem), e cada ponto entra 200 ms depois do anterior.
        val o = JSONObject()
            .put("api", apiEstado).put("wa", waEstado).put("linha", linha)
            .put("checando", checando)
            // Trilha de cinco pontos: onde cada verificacao esta'.
            .put("pontos", JSONArray(listOf(arquivosEstado, apiEstado, listaEstado, waEstado, linha)))
            .put("rotulos", JSONArray(listOf(
                IdiomaWca.t(context, "ARQUIVOS"), IdiomaWca.t(context, "API"),
                IdiomaWca.t(context, "CONEXÕES"), IdiomaWca.t(context, "WHATSAPP"),
                IdiomaWca.t(context, "OK"))))
        pausado = false
        avaliar("window.WCA&&WCA.pausar(false)")
        avaliar("window.WCA&&WCA.definir($o)")
        injetarRobo()
        ajustarAltura()
    }

    private fun avaliar(js: String) {
        runCatching { web.evaluateJavascript(js, null) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (pausado) avaliar("window.WCA&&WCA.pausar(false)")
    }

    override fun onDetachedFromWindow() {
        avaliar("window.WCA&&WCA.pausar(true)")
        super.onDetachedFromWindow()
    }
}
