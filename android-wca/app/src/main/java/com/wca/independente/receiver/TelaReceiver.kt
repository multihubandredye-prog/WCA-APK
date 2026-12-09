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
import org.json.JSONObject
import java.util.concurrent.ExecutorService
import com.wca.independente.WebViewEscala

/** Painel local da aba; jamais lê arquivos fora do diretório de miniaturas. */
class TelaReceiver(private val activity: Activity, parent: ViewGroup, private val worker: ExecutorService) {
    private val handler = Handler(Looper.getMainLooper())
    private val web = WebView(activity)
    private var active = false
    private var pending = false
    private var loaded = false
    private var destroyed = false
    private var last = ""
    private val refresh = object : Runnable { override fun run() {
        if (!active || destroyed || activity.isDestroyed || activity.isFinishing) return
        if (!pending) {
            pending = true
            worker.execute {
                val result = runCatching {
                    val data=HistoricoReceiver.listar(activity.applicationContext)
                    for(i in 0 until data.length()) {
                        val item=data.optJSONObject(i) ?: continue
                        val id=item.optString("miniatura")
                        if (id.isBlank()) continue
                        // Caminho do arquivo, nao base64: sao ate 5.000 eventos e
                        // cada foto virava centenas de KB de texto na ponte JS.
                        MiniaturasReceiver.arquivo(activity.applicationContext,id)?.let { item.put("preview_arquivo",it.absolutePath) }
                    }
                    data.toString()
                }
                handler.post {
                    pending = false
                    if (active && loaded && !destroyed && !activity.isDestroyed) result.onSuccess { json ->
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
    fun encerrar(){active=false;destroyed=true;handler.removeCallbacksAndMessages(null);(web.parent as? ViewGroup)?.removeView(web); web.removeJavascriptInterface("ReceiverBridge"); web.destroy()}
}
