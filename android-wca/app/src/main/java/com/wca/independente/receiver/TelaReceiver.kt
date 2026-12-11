package com.wca.independente.receiver

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import com.wca.independente.WebViewEscala

/** Painel local da aba; jamais lê arquivos fora do diretório de miniaturas. */
class TelaReceiver(private val activity: Activity, parent: ViewGroup) {
    private val handler = Handler(Looper.getMainLooper())
    /**
     * Fila de leitura PROPRIA. A tela usava o mesmo worker da Activity onde o
     * relogio do resumo le o historico inteiro a cada 5 s: a lista de
     * RECEBIMENTOS ficava atras dessa leitura (o "ta demorando para carregar as
     * informacoes" de 09/12, 15:26). Agora cada uma tem a sua fila.
     */
    private val worker = Executors.newSingleThreadExecutor()
    private val web = WebView(activity)
    private var active = false
    private var pending = false
    private var loaded = false
    private var destroyed = false
    private var last = ""
    /**
     * 10/12, 19:56: "essas valores seria bom deixar abaixo do nome, na frente do nome
     * RECEBIMENTOS WCA... seria mais profissional do que deixar da forma que está". A barra
     * de titulo da janela passa a mostrar quantos avisos estao guardados; a chamada vem do
     * ciclo de 3 s, na main thread, entao a Activity so' precisa escrever no TextView.
     */
    var onTotalo: ((guardados: Int, maximo: Int) -> Unit)? = null
    /**
     * 12/12: "quando eu queria que a informacao ficasse abaixo do titulo fixa era essa:
     * 'Mostrando 200 de 3820' (12/12: cai a palavra avisos). A frase sai da lista (que rola) e passa a ser desenhada
     * no cabecalho da janela, sempre a vista. Vem do mesmo ciclo de 3 s do onTotalo.
     */
    var onStatus: ((mostrados: Int, total: Int) -> Unit)? = null
    /**
     * Quantos eventos a pagina tem agora. Comeca em LOTE e cresce de LOTE em LOTE
     * quando o usuario toca em "Carregar mais" (pedido de 09/12, 15:26: com
     * quase 1.000 eventos guardados a lista demorava porque abria tudo de uma
     * vez). O relogio de 3 s sempre reescreve s6 esta fatia -- nunca os 5.000.
     */
    private var limite = LOTE
    private val refresh = object : Runnable { override fun run() {
        if (!active || destroyed || activity.isDestroyed || activity.isFinishing) return
        if (!pending) {
            pending = true
            worker.execute {
                var guardados = 0
                var mostrados = 0
                val result = runCatching {
                    // 11/12, 10:54: a tela nao reabre mais o historico inteiro a cada 3 s.
                    // listarUltimos le so' o final da fita (o que a pagina mostra) e o
                    // contador vem do indice: 443 ms de leitura cheia viraram 247 ms para a
                    // fatia de 200 e 0 ms para o numero do titulo.
                    val fatia=HistoricoReceiver.listarUltimos(activity.applicationContext,limite)
                    val total=HistoricoReceiver.totalGuardados(activity.applicationContext)
                    for(i in 0 until fatia.length()) {
                        val item=fatia.optJSONObject(i) ?: continue
                        val id=item.optString("miniatura")
                        // Caminho do arquivo, nao base64: sao ate 5.000 eventos e
                        // cada foto virava centenas de KB de texto na ponte JS.
                        if (id.isNotBlank()) MiniaturasReceiver.arquivo(activity.applicationContext,id)?.let { item.put("preview_arquivo",it.absolutePath) }
                    }
                    guardados = total; mostrados = fatia.length()
                    JSONObject().put("eventos",fatia).put("total",total).put("limite",limite)
                        .put("capacidade",HistoricoReceiver.MAX_EVENTOS).toString()
                }
                handler.post {
                    pending = false
                    if (active && loaded && !destroyed && !activity.isDestroyed) result.onSuccess { json ->
                        // o titulo: "2261 / 5000", uma vez por leitura, sem tocar na WebView.
                        // O numero vem da propria leitura na thread de trabalho: reparsear o
                        // payload aqui custaria abrir ~33 MB de JSON na main thread.
                        onTotalo?.invoke(guardados, HistoricoReceiver.MAX_EVENTOS)
                        onStatus?.invoke(mostrados, guardados)
                        if (json != last) { last = json; web.evaluateJavascript("mostrar(${JSONObject.quote(json)})",null) }
                    }.onFailure { web.evaluateJavascript("erro(${JSONObject.quote("Não foi possível ler o histórico. Os dados foram preservados.")})",null) }
                }
            }
        }
        handler.postDelayed(this,3000)
    } }
    init {
        // A lista tem rolagem própria dentro do ScrollView da tela principal.
        // Enquanto o dedo estiver na lista, o contêiner externo não deve roubar o gesto.
        web.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> view.parent?.requestDisallowInterceptTouchEvent(true)
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        web.addJavascriptInterface(object {
            /**
             * Miniatura em base64, pedida pela propria pagina quando a imagem
             * file:// nao carrega (o WebView bloqueia arquivo local quando a
             * origem da pagina e' outra). So' as que falham passam por aqui:
             * mandar as 5.000 de uma vez era o problema que o file:// veio
             * resolver.
             */
            @JavascriptInterface fun miniatura(id: String): String =
                runCatching { MiniaturasReceiver.ler(activity.applicationContext, id) }.getOrNull().orEmpty()

            /** O que o receptor viu: aceitos, recusados e por que. */
            @JavascriptInterface fun resumo(): String =
                runCatching { ServidorReceiver.resumo().toString() }.getOrDefault("{}")

            /** "Carregar mais" da pagina: entrega +50 no proximo ciclo, ja. */
            @JavascriptInterface fun carregarMais() {
                if (destroyed || !active) return
                handler.post {
                    limite += LOTE
                    handler.removeCallbacks(refresh)
                    // Se uma leitura ja' esta' em andamento, o novo limite vale para
                    // ela; senao o relogio de 3 s faria o toque parecer morto.
                    if (pending) handler.postDelayed(refresh, 400) else handler.post(refresh)
                }
            }

            @JavascriptInterface fun copiarOriginal(id: String) {
                if (destroyed || !active || !id.matches(Regex("[0-9a-f]{32}\\.json"))) return
                worker.execute {
                    val texto=runCatching { HistoricoReceiver.lerOriginal(activity.applicationContext,id) }.getOrNull()
                    handler.post {
                        if(destroyed || !active || activity.isFinishing || activity.isDestroyed) return@post
                        val ok=runCatching {
                            check(texto!=null) { "Original indisponível" }
                            val clip=android.content.ClipData.newPlainText("JSON do evento",texto)
                            if(android.os.Build.VERSION.SDK_INT>=33) clip.description.extras=android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true) }
                            (activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
                        }.isSuccess
                        web.evaluateJavascript("resultadoCopia(${JSONObject.quote(id)},$ok)",null)
                    }
                }
            }
        }, "ReceiverBridge")
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled=true
        WebViewEscala.telaCheia(web)
        // file:// liberado para carregar a miniatura do diretorio privado do app;
        // `allowFileAccessFromFileURLs` continua FALSO, entao nada de script lendo
        // arquivo. A pagina nao tem rede (blockNetworkLoads) e so' mostra o que a
        // ponte mandou.
        web.settings.allowFileAccess=true; web.settings.allowContentAccess=false; web.settings.blockNetworkLoads=true
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView?,request:WebResourceRequest?)=true
            override fun onPageFinished(view: WebView?, url: String?) { loaded=true; last=""; if(active) { handler.removeCallbacks(refresh); handler.post(refresh) } }
        }
        parent.addView(web,ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        val html=activity.assets.open("receiver-eventos.html").bufferedReader().use{it.readText()}
        // A pagina precisa saber o ajuste de animacoes do app para ligar/desligar a
        // borda dos cartoes junto com o resto do app (antes ela nunca recebia isso).
        val pagina = html.replace("<script>",
            "<script>window.wcaAnimacoes=${com.wca.independente.IdiomaWca.animacoes(activity)};</script><script>", ignoreCase = true)
        // Base file:///android_asset/ (era https://receiver.wca.invalid/): com
        // origem https o WebView recusa imagem file://, e as miniaturas voltaram
        // a nao aparecer (print de 09/12, 12:09). A pagina em si continua sendo
        // HTML montado aqui; nada de rede (blockNetworkLoads).
        web.loadDataWithBaseURL("file:///android_asset/",com.wca.independente.IdiomaWca.html(activity,pagina),"text/html","UTF-8",null)
    }
    fun ativar(show:Boolean){active=show;handler.removeCallbacks(refresh);if(show){last="";handler.post(refresh)}}
    fun atualizarAgora() { last=""; if (active && !destroyed) { handler.removeCallbacks(refresh); handler.post(refresh) } }
    fun encerrar(){active=false;destroyed=true;worker.shutdown();handler.removeCallbacksAndMessages(null);(web.parent as? ViewGroup)?.removeView(web); web.removeJavascriptInterface("ReceiverBridge"); web.destroy()}

    companion object {
        /**
         * Tamanho de cada lote de eventos. Comecou em 50 (pedido de 09/12, "ir carregando de
         * 50 em 50"); em 10/12, 19:13, com 2262 avisos guardados, 50 por pagina significava
         * rolar e tocar ~45 vezes para chegar ao fim -- o pedido virou 200. Nao e' o
         * historico inteiro: ele continua podado em HistoricoReceiver.MAX_EVENTOS (5000),
         * entao o pior caso sao 25 paginas e uma fatia de 200 registros por leitura.
         */
        const val LOTE = 200
    }
}
