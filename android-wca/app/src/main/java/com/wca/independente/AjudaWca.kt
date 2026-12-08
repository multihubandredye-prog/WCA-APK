package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Guia de Ajuda: janela local com o passo a passo de tudo o que o projeto faz.
 *
 * Segue o mesmo desenho das outras janelas (Avaliacoes/MenuWca): pagina do
 * assets, sem rede, com a moldura e as animacoes do app. A pagina traduz os
 * textos com o catalogo do IdiomaWca, entao o guia fala o idioma escolhido.
 */
object AjudaWca {
    private const val PAGINA = "ajuda-wca.html"

    fun abrir(activity: Activity) {
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { web.removeJavascriptInterface("AjudaBridge"); web.destroy() }
        }
        val handler = Handler(Looper.getMainLooper())
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true
        // Tela cheia (como o editor): com useWideViewPort a largura em CSS passa a
        // ser a largura real desta janela -- sem isso a pagina pode medir mais que
        // o quadro e o guia aparece estreito, com folga dos lados.
        WebViewEscala.telaCheia(web)
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        // O guia e' local: nada de rede, nem para carregar imagem ou fonte.
        web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() {
                handler.post {
                    if (dialog.isShowing && !activity.isFinishing && !activity.isDestroyed) dialog.dismiss()
                }
            }
        }, "AjudaBridge")
        val html = activity.assets.open(PAGINA).bufferedReader(Charsets.UTF_8).use { it.readText() }
        dialog.setContentView(web)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnShowListener {
            // O guia e' texto longo: ocupa a tela. O teto em dp que existia aqui
            // (600) era o que deixava a janela estreita no aparelho; agora sobram
            // apenas 8dp de cada lado, o suficiente para a borda animada.
            val d = activity.resources.displayMetrics
            val margem = (8 * d.density).toInt()
            // Altura: 94% da tela, centralizada. A janela nao encosta nas barras
            // do sistema (o app desenha em tela cheia, entao os 3% de cada lado
            // fazem o papel da area segura) e o conteudo nao fica espremido.
            dialog.window?.setLayout(
                d.widthPixels - margem * 2,
                (d.heightPixels * .94f).toInt()
            )
        }
        // Mesma base das outras janelas: sem origem externa e com a moldura aplicada.
        web.loadDataWithBaseURL(
            "https://ajuda.wca.invalid/",
            MolduraDialogo.aplicar(html, activity),
            "text/html", "UTF-8", null
        )
        dialog.show()
    }

    /** Abre o guia a partir de qualquer janela que tenha uma Activity em maos. */
    @Suppress("unused")
    fun abrirEm(dialog: Dialog?, activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching { dialog?.dismiss() }
        abrir(activity)
    }
}
