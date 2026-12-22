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

/** Menu local com ações explicitamente autorizadas; não acessa o Tasker. */
object MenuWca {
    /** Menu aberto agora: o reinicio o fecha para cair na tela inicial (17/12 18:50). */
    private var current: Dialog? = null
    /** 21/12: sem assinatura valida ficam ativos Guia de Ajuda, Suporte Tecnico,
     *  Verificar atualizacoes (pedido da noite: o app precisa poder se atualizar),
     *  Verificar Premium, Reiniciar WCA e "Assinatura Premium" (pedido com print).
     *  Os demais saem apagados e respondem com a mensagem formal do motivo
     *  (ControleLicenca). */
    private val SEM_LICENCA = setOf("settings", "voicemail", "review", "reinstall", "media", "toggle")

    /** Fecha o menu, se estiver aberto. Sem efeito quando ja' esta' fechado. */
    fun fechar() {
        val d = current; current = null
        runCatching { if (d?.isShowing == true) d.dismiss() }
    }

    fun abrir(activity: Activity, paused: Boolean, actions: Map<String, () -> Unit>) {
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { if (current === this) current = null; web.removeJavascriptInterface("MenuBridge"); web.destroy() }
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                super.onWindowFocusChanged(hasFocus)
                if (hasFocus) { val current = activity.getSharedPreferences("api_local", android.content.Context.MODE_PRIVATE).getBoolean("wca_pausado", false); web.evaluateJavascript("atualizarPausa($current)", null) }
            }
        }
        val handler = Handler(Looper.getMainLooper())
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialog(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun action(id: String) {
                if (id != "close" && !actions.containsKey(id)) return
                handler.post {
                    if (!dialog.isShowing || activity.isFinishing || activity.isDestroyed) return@post
                    val bloqueio = if (id in SEM_LICENCA) ControleLicenca.motivo(activity) else null
                    // O menu fecha ao escolher um item (pedido de 21/12): com ele
                    // aberto por tras, um voltar fechava a tela E o menu — "duas telas".
                    dialog.dismiss()
                    if (bloqueio != null) {
                        runCatching {
                            DialogoWca.Builder(activity).setTitle("Assinatura Premium")
                                .setMessage(bloqueio).setPositiveButton("OK", null).show()
                        }
                    } else if (id != "close") actions[id]?.invoke()
                }
            }
        }, "MenuBridge")
        // Versao instalada no cabecalho do menu: o usuario ve qual APK esta rodando.
        val versao = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty() }.getOrDefault("")
        val html = activity.assets.open("menu-wca.html").bufferedReader().use { it.readText() }
            .replace("__PAUSED__", paused.toString()).replace("__VERSAO__", versao)
            .replace("__LICENCA__", (ControleLicenca.motivo(activity) != null).toString())
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); dialog.setCanceledOnTouchOutside(true)
        dialog.setOnShowListener { val d = activity.resources.displayMetrics; dialog.window?.setLayout((d.widthPixels-(32*d.density).toInt()).coerceAtMost((440*d.density).toInt()), (d.heightPixels*.88f).toInt()) }
        web.loadDataWithBaseURL("https://menu.wca.invalid/", MolduraDialogo.apply(html, activity), "text/html", "UTF-8", null); current = dialog; dialog.show()
    }
}
