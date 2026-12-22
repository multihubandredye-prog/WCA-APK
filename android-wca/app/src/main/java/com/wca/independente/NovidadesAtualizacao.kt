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
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lista de novidades da atualização.
 *
 * A janela mostra no máximo TRES linhas; o resto fica atrás de "VER TUDO" e abre
 * numa caixa com rolagem própria, limitada a uma fração da tela (nunca a tela
 * inteira). É o mesmo tratamento usado por aplicativos que publicam changelog
 * longo: resumo curto em cima, área rolável no meio e os botões presos embaixo,
 * sempre visíveis.
 *
 * Só texto é injetado: cada item vem do changelog/release e é escapado antes de
 * entrar no HTML (nada de HTML vindo de fora).
 */
class NovidadesAtualizacao(
    private val activity: Activity,
    private val versaoAtual: String,
    private val versaoNova: String,
    private val versaoApi: String?,
    private val novaApi: String?,
    private val notas: List<String>,
    private val aoBaixar: () -> Unit,
    // Quando o app esta em dia e so a API mudou, o botao precisa atualizar a API;
    // sem isso a janela avisava "API 1.3.50" e o unico botao nao fazia nada com ela.
    private val aoBaixarApi: (() -> Unit)? = null
) {
    private val maximoResumo = 3
    /**
     * Caracteres de cada nota no resumo. As notas do changelog viraram paragrafos de
     * mil e poucas letras; tres deles nao cabem em nenhuma tela. Sem corte, o que passa
     * do quadro se perde -- foto do usuario em 10/12, 15:02: frase cortada no meio e os
     * botoes DEPOIS / BAIXAR E INSTALAR fora do que aparece.
     */
    private val limiteResumo = 240

    private fun esc(valor: String): String = valor
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    /**
     * Textos desta janela no idioma escolhido.
     *
     * A janela monta o HTML aqui no Kotlin (nao e' um asset), entao ela NAO recebe
     * a traducao automatica que o IdiomaWca.html aplica nas paginas. Sem esta
     * chamada os rotulos e as notas do changelog apareciam sempre em portugues.
     */
    private fun t(text: String): String = IdiomaWca.t(activity, text)

    private fun items(list: List<String>, todas: Boolean): String {
        val visible = if (todas) list else list.take(maximoResumo)
        // A nota vem do changelog em portugues: passa pelo catalogo como qualquer
        // outro texto. Sem traducao cadastrada, sai o original.
        return visible.joinToString("") { note ->
            val traduzida = t(note)
            val mostra = if (todas) traduzida else summary(traduzida)
            // Se o idioma tem traducao, o original fica no title (toque longo nao
            // existe aqui, mas o leitor de tela le). No resumo o title carrega sempre a
            // nota inteira: o texto visivel pode estar cortado pelo limiteResumo.
            val title = if (traduzida != note) esc(note) else if (mostra != traduzida) esc(traduzida) else ""
            if (title.isEmpty()) "<li>${esc(mostra)}</li>" else "<li title=\"$title\">${esc(mostra)}</li>"
        }
    }

    /** Nota longa vira uma frase: corta no ultimo espaco antes do limite e marca com … */
    private fun summary(note: String): String {
        val limpa = note.trim()
        if (limpa.length <= limiteResumo) return limpa
        val base = limpa.take(limiteResumo)
        val espaco = base.lastIndexOf(' ')
        val ate = if (espaco >= limiteResumo - 60) base.take(espaco) else base
        return ate.trimEnd().trimEnd(',', ';', ':') + "…"
    }

    /**
     * VER TUDO precisa existir sempre que ficou texto de fora -- com nota cortada nao
     * adianta ter poucos itens: a frase continua incompleta na tela.
     */
    private fun precisaAbrir(): Boolean =
        notas.size > maximoResumo || notas.take(maximoResumo).any { summary(t(it)) != t(it).trim() }

    private fun html(): String = """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><style>
body{font-size:2.222222rem}
*{box-sizing:border-box}html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;font-family:system-ui,sans-serif;color:#d7e9eb}
body{display:flex;align-items:center;justify-content:center;padding:1.111111rem;overflow:hidden}
.frame{width:100%;max-height:100%;padding:0.277778rem;background:linear-gradient(120deg,#0f9dcb,#b5fb2a,#0d2030);border-radius:3.194444rem}
main{border-radius:2.916667rem;background:#0a1822;padding:2.5rem 2.777778rem;max-height:calc(100vh - 2.777778rem);display:flex;flex-direction:column;overflow:hidden}
h2{color:#b5fb2a;text-align:center;font-size:2.5rem;margin:0 0 1.666667rem}
.version{text-align:center;font-size:1.666667rem;color:#9eb3b9;margin:0 0 1.666667rem;line-height:1.45}
.version b{color:#c8f18b}
.label{font-size:1.5rem;letter-spacing:.12em;color:#8fb3a2;margin:0 0 .833333rem}
ul{margin:0;padding:0 0 0 1.666667rem;list-style:none}
li{position:relative;font-size:1.805556rem;line-height:1.5;margin:0 0 1.111111rem;color:#d7e9eb}
li:before{content:"➪";position:absolute;left:-1.666667rem;color:#b5fb2a}
.summary{flex:1 1 auto;min-height:0;overflow-y:auto;overscroll-behavior:contain;-webkit-overflow-scrolling:touch;padding-right:.555556rem}
.rolagem{flex:1 1 auto;min-height:0;overflow-y:auto;overscroll-behavior:contain;-webkit-overflow-scrolling:touch;padding-right:.555556rem;display:none}
.rolagem.aberta{display:block}
.summary.escondido{display:none}
.mais{display:block;width:100%;margin:.833333rem 0 0;font:600 1.666667rem system-ui;border-radius:1.388889rem;padding:1.388889rem;color:#b5fb2a;background:#123941;border:0.138889rem solid #315b56}
.actions{display:flex;gap:1.388889rem;margin-top:1.666667rem;flex:0 0 auto}
.action{flex:1;font:600 1.805556rem system-ui;border-radius:1.527778rem;padding:1.805556rem 1.388889rem;color:#b5fb2a;background:#123941;border:0.138889rem solid #315b56}
.secondary{color:#bac9cb;background:#0b2028}
.empty{font-size:1.805556rem;color:#9eb3b9;margin:0}
h2,.version,.mais,.actions{flex:0 0 auto}
html{font-size:clamp(5.2px,1.5vw,6.6px)!important}
</style></head><body><div class="frame"><main>
<h2>${t("Atualização disponível")}</h2>
<p class="versao">${t("Aplicativo:")} <b>${esc(versaoAtual)} → ${esc(versaoNova)}</b>${
        if (versaoApi != null && novaApi != null) "<br>API: <b>${esc(versaoApi)} → ${esc(novaApi)}</b>" else ""
    }</p>
<div class="summary" id="summary"><div class="label">${t("O QUE MUDOU")}</div>${if (notas.isEmpty()) "<p class='empty'>${t("Esta versão não trouxe lista de mudanças.")}</p>"
    else "<ul>" + items(notas, false) + "</ul>"}</div>
<div class="rolagem" id="rolagem"><div class="label">${t("TODAS AS MUDANÇAS")}</div><ul>${items(notas, true)}</ul></div>
${if (precisaAbrir()) "<button type='button' class='mais' id='botaoMais' onclick='toggle()'>${t("VER TUDO")}</button>" else ""}
<div class="actions">
<button class="action secondary" type="button" onclick="WcaNovidades.fechar()">${t("DEPOIS")}</button>
<button class="action" type="button" onclick="WcaNovidades.download()">${if (versaoNova.isBlank()) t("ATUALIZAR API") else t("BAIXAR E INSTALAR")}</button>
</div></main></div>
<script>
function toggle(){
  const r=document.getElementById('summary'), c=document.getElementById('rolagem'), b=document.getElementById('botaoMais');
  const aberta=c.classList.toggle('aberta');
  r.classList.toggle('escondido', aberta);
  // Botao sem numero: antes a contagem dependia de interpolacao dentro de uma
  // string JS com aspas simple, que nao interpola -- e o text saia literal
  // na tela. A contagem nao acrescentava nada; o button basta.
  // As duas frases chegam prontas do Kotlin: interpolar o catalogo dentro de
  // string JS com aspas simple NAO interpola (o text literal ia para a tela).
  b.textContent = aberta ? ${JSONObject.quote(t("MOSTRAR MENOS"))} : ${JSONObject.quote(t("VER TUDO"))};
}
</script></body></html>"""

    fun abrir() {
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { web.removeJavascriptInterface("WcaNovidades"); web.destroy() }
        }
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true
        WebViewEscala.dialog(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() = activity.runOnUiThread { if (dialog.isShowing) dialog.dismiss() }
            @JavascriptInterface fun download() = activity.runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                if (versaoNova.isBlank() && aoBaixarApi != null) aoBaixarApi.invoke() else aoBaixar()
            }
        }, "WcaNovidades")
        dialog.setContentView(web)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener {
            val display = activity.resources.displayMetrics
            val width = (display.widthPixels - (32 * display.density).toInt()).coerceAtMost((480 * display.density).toInt())
            // Nunca ocupa a tela inteira: sobra margem em cima e embaixo.
            val height = (display.heightPixels * 0.72f).toInt()
            dialog.window?.setLayout(width, height)
        }
        web.loadDataWithBaseURL("https://atualizacao.wca.invalid/", MolduraDialogo.apply(html(), activity), "text/html", "UTF-8", null)
        dialog.show()
    }
}
