package com.wca.independente

import android.app.Activity
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.util.concurrent.ExecutorService

/**
 * Console da API dentro do aplicativo.
 *
 * Por que aqui e não em uma página servida pela API: no celular a API escuta só
 * em 127.0.0.1, então nenhuma página aberta no navegador alcança esse endereço.
 * Quem já fala com a API é o aplicativo — então a página é local (assets) e a
 * chamada sai daqui, com a credencial interna.
 *
 * A tela mostra o pedido e a resposta crua, com o tempo, para comparar com o que
 * o Tasker manda quando for preciso descobrir por que um pedido não surtiu efeito.
 */
class ConsoleApi(
    private val activity: Activity,
    private val worker: ExecutorService
) {
    fun abrir() {
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() {
                web.removeJavascriptInterface("ConsoleBridge")
                web.destroy()
            }
        }

        // Telefone de teste e dispositivo atual vão prontos no formulário.
        val telefone = runCatching {
            RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        }.getOrDefault("")
        val principal = runCatching {
            val arr = ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext, "GET", "/devices"))
            RegistroDispositivos.principalNaApi(activity.applicationContext, arr)?.optString("id").orEmpty()
        }.getOrDefault("")

        val html = runCatching {
            activity.assets.open("console-api.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
                .replace("__TELEFONE__", telefone)
                .replace("__DISPOSITIVO__", JSONObject.quote(principal))
        }.getOrElse {
            DialogoWca.Builder(activity).setTitle("Console da API")
                .setMessage("Não foi possível abrir a página do console.")
                .setPositiveButton("FECHAR", null).show()
            return
        }

        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true
        WebViewEscala.dialogo(web)
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?) = true
        }
        web.addJavascriptInterface(object {
            /**
             * Uma chamada por vez, na fila do aplicativo (ApiLocal tem trava
             * própria). O retorno volta ao JavaScript por `window.retorno`.
             */
            @JavascriptInterface
            fun chamar(id: Int, metodo: String, caminho: String, corpo: String, dispositivo: String) {
                if (id <= 0 || id > 1_000_000) return
                val rota = caminho.trim().take(400)
                val verbo = metodo.trim().uppercase()
                if (!rota.startsWith("/") || rota.startsWith("//") || rota.contains('\n') || rota.contains('\r')) {
                    devolver(web, id, 0, JSONObject().put("code", "CAMINHO_INVALIDO")
                        .put("message", "O caminho precisa começar com / e não pode ter quebras de linha.").toString(), true)
                    return
                }
                if (verbo !in setOf("GET", "POST", "PUT", "DELETE", "PATCH")) {
                    devolver(web, id, 0, JSONObject().put("code", "METODO_INVALIDO")
                        .put("message", "Método não permitido: $verbo").toString(), true)
                    return
                }
                if (corpo.length > 200_000 || dispositivo.length > 200) {
                    devolver(web, id, 0, JSONObject().put("code", "PEDIDO_GRANDE")
                        .put("message", "Pedido grande demais para o console.").toString(), true)
                    return
                }
                worker.execute {
                    try {
                        // GET não leva corpo; os demais sim, quando informado.
                        val enviar = if (verbo == "GET" || corpo.isBlank()) null else corpo
                        val r = ApiLocal.requisicao(
                            activity.applicationContext, verbo, rota,
                            dispositivo.ifBlank { null }, enviar
                        )
                        devolver(web, id, 200, r.toString(), false)
                    } catch (e: Exception) {
                        // ApiLocal lança com a mensagem da API: o console mostra o motivo.
                        val texto = e.message.orEmpty().ifBlank { "A chamada não foi concluída." }
                        devolver(web, id, 0, JSONObject().put("code", "ERRO")
                            .put("message", texto.take(500)).toString(), true)
                    }
                }
            }

            @JavascriptInterface
            fun fechar() {
                web.post {
                    if (dialog.isShowing && !activity.isFinishing && !activity.isDestroyed) dialog.dismiss()
                }
            }
        }, "ConsoleBridge")

        val pagina = MolduraDialogo.aplicar(html, activity)
        dialog.setContentView(web)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener {
            val d = activity.resources.displayMetrics
            dialog.window?.setLayout(
                (d.widthPixels - (24 * d.density).toInt()).coerceAtMost((470 * d.density).toInt()),
                (d.heightPixels * .90f).toInt()
            )
        }
        web.loadDataWithBaseURL("https://console.wca.invalid/", pagina, "text/html", "UTF-8", null)
        dialog.show()
    }

    /** Chama `window.retorno(id, status, texto, erro)` na página, sempre na tela. */
    private fun devolver(web: WebView, id: Int, status: Int, texto: String, erro: Boolean) {
        val seguro = JSONObject.quote(texto.take(300_000))
        web.post {
            if (web.isAttachedToWindow) web.evaluateJavascript("window.retorno($id,$status,$seguro,$erro)", null)
        }
    }
}
