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
    // Robo do tudo-OK: a animacao baixada do repositorio mora EM CIMA DA LINHA
    // do diagrama (vista nativa; casa em 20/12, pedido com print — antes era o
    // cantinho do cabecalho, 18/12). Quem mostra/oculta e' o MainActivity,
    // respondendo a [aoAlternarRobo] -- e so' com as cinco fases e os dois nos
    // verdes; sem o arquivo, nada aparece.
    private var paginaPronta = false
    /** Liga/desliga o robo do cantinho conforme o veredito REAL da trilha. */
    var aoAlternarRobo: ((Boolean) -> Unit)? = null
    /** O veredito REAL da trilha, na hora que for perguntado (o vigia do robo le). */
    /** 21/12: com a assinatura expirada/cancelada NADA esta' "ok" -- o diagrama
     *  vira o amarelo de atencao e o mascote do tudo-OK nao aparece. */
    private var licencaBloqueada = false
    fun tudoOk(): Boolean =
        !licencaBloqueada && arquivosEstado == "on" && listaEstado == "on" && apiEstado == "on" && waEstado == "on"

    /**
     * Centro da linha do diagrama em coordenadas de tela. Desde 20/12 (pedido do
     * usuario, com print) o mascote do tudo-OK mora EM CIMA da linha — essa e' a
     * posicao padrao dele. Null enquanto a pagina nao mede.
     */
    fun centroDaLinhaNaTela(apos: (IntArray?) -> Unit) {
        if (!paginaPronta || web.width <= 0 || web.height <= 0) { apos(null); return }
        web.evaluateJavascript(
            "(function(){var l=document.getElementById('ln');if(!l)return '';var r=l.getBoundingClientRect();var c=document.documentElement.clientWidth||0;return (r.left+r.width/2)+','+(r.top+r.height/2)+','+c;})()"
        ) { v ->
            val txt = v?.trim('"') ?: ""
            val p = txt.split(',')
            val cssX = p.getOrNull(0)?.toFloatOrNull()
            val cssY = p.getOrNull(1)?.toFloatOrNull()
            val cssL = p.getOrNull(2)?.toFloatOrNull()
            if (cssX == null || cssY == null) { apos(null); return@evaluateJavascript }
            val loc = IntArray(2); web.getLocationOnScreen(loc)
            // Fator UNICO css->px: a largura real da vista pela largura da pagina
            // em css. A escala e' uniforme, entao o mesmo fator vale para x e y
            // e acompanha qualquer zoom ("Tamanho da interface" 20/12: acima de
            // 100% o robo saia fora da linha com a conta pronta da densidade).
            val f = if (cssL != null && cssL > 0f) web.width.toFloat() / cssL else density
            apos(intArrayOf(loc[0] + (cssX * f).toInt(), loc[1] + (cssY * f).toInt()))
        }
    }
    /** As midias mudaram: hora de relel o robo. */
    var aoRecarregarMidias: (() -> Unit)? = null
    /** A pagina terminou de medir: o robo se recompo na linha (MainActivity). */
    var aoPaginaPronta: (() -> Unit)? = null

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
                paginaPronta = true; ajustarAltura(); aoRecarregarMidias?.invoke(); aoPaginaPronta?.invoke()
            }
        }
        web.loadUrl("file:///android_asset/status-conexao.html")
    }

    private fun alturaPadrao(): Int = dp((180 * EscalaTela.escalaUsuario(context)).toInt()).coerceAtLeast(dp(140))

    private fun ajustarAltura() {
        web.evaluateJavascript(
            "(function(){var b=document.body,h=document.documentElement;var c=document.documentElement.clientWidth||0;return Math.ceil(Math.max(b?b.scrollHeight:0,h?h.scrollHeight:0))+','+c;})()"
        ) { v ->
            val txt = v?.trim('"') ?: return@evaluateJavascript
            val p = txt.split(',')
            val css = p.getOrNull(0)?.toIntOrNull() ?: return@evaluateJavascript
            if (css <= 0) return@evaluateJavascript
            val cssL = p.getOrNull(1)?.toFloatOrNull()
            // Mesmo fator css->px do [centroDaLinhaNaTela]: escala uniforme.
            val f = if (cssL != null && cssL > 0f && web.width > 0) web.width.toFloat() / cssL else density
            val alvo = (css * f).toInt()
            val lp = web.layoutParams ?: return@evaluateJavascript
            if (lp.height != alvo) { lp.height = alvo; web.layoutParams = lp }
        }
    }

    /** As midias mudaram (download/arranque): rele o robo e reavalia o veredito. */
    fun recarregarMidias() {
        aoRecarregarMidias?.invoke()
        renderizar()
    }

    fun atualizar(api: String, state: String, phone: String, online: Boolean, arquivos: String, lista: String) {
        licencaBloqueada = ControleLicenca.motivo(context) != null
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
            .put("atencao", licencaBloqueada)
            // Trilha de cinco pontos: onde cada verificacao esta'.
            .put("pontos", JSONArray(listOf(arquivosEstado, apiEstado, listaEstado, waEstado, linha)))
            .put("rotulos", JSONArray(listOf(
                IdiomaWca.t(context, "ARQUIVOS"), IdiomaWca.t(context, "API"),
                IdiomaWca.t(context, "CONEXÕES"), IdiomaWca.t(context, "WHATSAPP"),
                IdiomaWca.t(context, "OK"))))
        pausado = false
        avaliar("window.WCA&&WCA.pausar(false)")
        avaliar("window.WCA&&WCA.definir($o)")
        // O robo da linha segue o MESMO veredito do diagrama (18/12).
        aoAlternarRobo?.invoke(tudoOk())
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
