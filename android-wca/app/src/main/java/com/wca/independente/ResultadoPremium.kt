package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Exibe apenas dados confirmados na consulta; falhas e respostas ambíguas são identificadas. */
object ResultadoPremium {
    fun show(activity: Activity, resultado: PremiumOnline.Resultado?, erro: String?) {
        val state = resultado?.state
        val days = state?.let { ChronoUnit.DAYS.between(LocalDate.now(), it.expiracao) }
        val confirmado = resultado?.confirmado == true
        val active = confirmado && state != null && !state.expired && !resultado!!.cancelado
        // A janela e' HTML montada aqui: sem traduzir no Kotlin, os titulos saiam
        // em portugues mesmo com o aplicativo em ingles.
        val title = when {
            active -> IdiomaWca.t(activity, "PREMIUM ATIVO")
            resultado?.cancelado == true -> IdiomaWca.t(activity, "ASSINATURA CANCELADA")
            state?.expired == true -> IdiomaWca.t(activity, "ASSINATURA EXPIRADA")
            else -> IdiomaWca.t(activity, "NÃO FOI POSSÍVEL CONFIRMAR")
        }
        val deadline = when {
            days == null -> ""
            days < 0 -> IdiomaWca.t(activity, "Expirou há") + " ${-days} " + IdiomaWca.t(activity, if (days == -1L) "dia" else "days")
            days == 1L -> "1 " + IdiomaWca.t(activity, "dia restante")
            else -> "$dias " + IdiomaWca.t(activity, "dias restantes")
        }
        val data = JSONObject().put("title", title).put("active", active)
            .put("nameText", state?.name.orEmpty())
            .put("data", state?.expiracao?.format(DateTimeFormatter.ofPattern("dd/MM/uuuu")).orEmpty())
            .put("days", deadline)
            .put("mensagem", if (state != null) IdiomaWca.t(activity, "Consulta concluída no servidor de assinaturas.")
                else IdiomaWca.t(activity, erro ?: resultado?.mensagem ?: "Não foi possível verificar. Sua licença foi preservada."))
        val encoded = android.util.Base64.encodeToString(data.toString().toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { web.removeJavascriptInterface("PremiumResult"); web.destroy() }
        }
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialog(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() { activity.runOnUiThread { if (dialog.isShowing) dialog.dismiss() } }
        }, "PremiumResult")
        val html = """<!doctype html><html lang="pt-br"><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
body{font-size:2.222222rem}
        *{box-sizing:border-box}html,body{height:100%;margin:0;background:transparent;color:#dcefed;font-family:system-ui,sans-serif}body{display:flex;align-items:center;justify-content:center;padding:0.694444rem}.frame{width:100%;padding:0.277778rem;border-radius:3.333333rem;background:linear-gradient(120deg,#16a7c6,#b5fb2a,#d3a837,#16a7c6);background-size:250% 250%;animation:border 5s linear infinite;box-shadow:0 0 3.333333rem #91d83b55}@keyframes border{to{background-position:250% 250%}}main{background:#0a1822;border-radius:3.055556rem;padding:3.055556rem;text-align:center;max-height:80vh;overflow:auto}.icon{display:flex;align-items:center;justify-content:center;margin:0 auto 1.388889rem;width:8.333333rem;height:8.333333rem;border-radius:50%;background:#263318;border:0.138889rem solid #86b632;box-shadow:0 0 2.777778rem #b5fb2a33;color:#c9fa4a;font-size:4.166667rem;animation:float 2.6s ease-in-out infinite alternate}.icon svg{width:45%;height:45%;stroke:currentColor;fill:none;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}@keyframes float{to{transform:translateY(-0.555556rem);box-shadow:0 0 3.611111rem #b5fb2a77}}h2{color:#b5fb2a;font-size:2.361111rem;letter-spacing:.06em;margin:0.972222rem 0}.badge{display:inline-block;color:#c4ed67;background:#1c351d;border:0.138889rem solid #385d2d;border-radius:2.777778rem;padding:0.833333rem 1.666667rem;font-weight:700;font-size:1.666667rem;margin:0.833333rem 0 1.666667rem}.info{background:#0b2530;border:0.138889rem solid #234b55;border-radius:1.944444rem;padding:0.555556rem 1.944444rem;text-align:left}.row{display:flex;gap:1.666667rem;justify-content:space-between;padding:1.388889rem 0;border-bottom:0.138889rem solid #23434b;font-size:1.805556rem}.row:last-child{border-bottom:0}.label{color:#90aeb2}.value{color:#e3f2ed;font-weight:700;text-align:right;overflow-wrap:anywhere}.hint{font-size:1.666667rem;color:#9fb9ba;line-height:1.5;margin:1.944444rem 0}.warning h2,.warning .badge{color:#ffc47c}.warning .badge{background:#342919;border-color:#775532}.warning .icon{color:#ffc47c;border-color:#775532;background:#302619}button{width:100%;padding:1.944444rem;border-radius:1.666667rem;border:0.138889rem solid #386b5f;background:#123941;color:#b5fb2a;font-size:1.805556rem;font-weight:700}

html{font-size:clamp(5.2px,1.5vw,6.6px)!important}
</style></head><body><div class="frame"><main id="main"><div class="icon" id="icon"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 18 3.5 9.5 8 13l4-8 4 8 4.5-3.5L22 18H2z"/><path d="M4 21h16"/></svg></div><h2>${IdiomaWca.t(activity, "VERIFICAÇÃO PREMIUM")}</h2><div class="badge" id="title"></div><div class="info" id="info"><div class="row"><span class="label">${IdiomaWca.t(activity, "Usuário")}</span><span class="value" id="nameText"></span></div><div class="row"><span class="label">${IdiomaWca.t(activity, "Validade")}</span><span class="value" id="data"></span></div><div class="row"><span class="label">${IdiomaWca.t(activity, "Prazo")}</span><span class="value" id="days"></span></div></div><p class="hint" id="mensagem"></p><button onclick="PremiumResult.fechar()">${IdiomaWca.t(activity, "FECHAR")}</button></main></div><script>
        const data=JSON.parse(new TextDecoder().decode(Uint8Array.from(atob('$encoded'),x=>x.charCodeAt(0))));const byId=id=>document.getElementById(id);['title','nameText','data','days','mensagem'].forEach(id=>byId(id).textContent=data[id]);if(!data.data)byId('info').style.display='none';if(!data.active){byId('main').classList.add('warning');byId('icon').textContent='!'}document.body.addEventListener('click',e=>{if(!e.target.closest('.frame'))PremiumResult.fechar()});
        </script></body></html>"""
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnShowListener { val d = activity.resources.displayMetrics; dialog.window?.setLayout((d.widthPixels - (32*d.density).toInt()).coerceAtMost((440*d.density).toInt()), (d.heightPixels * .75f).toInt()) }
        web.loadDataWithBaseURL("https://resultado.wca.invalid/", MolduraDialogo.apply(html, activity), "text/html", "UTF-8", null); dialog.show()
    }
}
