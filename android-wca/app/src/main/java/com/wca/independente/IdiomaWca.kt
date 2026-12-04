package com.wca.independente

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.util.Locale

/** Catálogos internos, selecionados localmente. Nenhum texto é enviado à rede. */
object IdiomaWca {
    private val suportados = setOf("pt", "en", "it", "fr", "ru")
    private fun prefs(c: Context) = c.getSharedPreferences("configuracoes_aplicativo", Context.MODE_PRIVATE)
    fun selecionado(c: Context): String = prefs(c).getString("idioma", "auto") ?: "auto"
    fun idioma(c: Context): String {
        val escolhido=selecionado(c)
        if (escolhido in suportados) return escolhido
        val sistema = android.content.res.Resources.getSystem().configuration.locales
        for (i in 0 until sistema.size()) {
            val lang=sistema[i].language.lowercase(Locale.ROOT)
            if (lang in suportados) return lang
        }
        return "pt"
    }
    fun definir(c: Context, idioma: String) { require(idioma == "auto" || idioma in suportados); prefs(c).edit().putString("idioma", idioma).apply() }
    fun animacoes(c: Context): Boolean = prefs(c).getBoolean("animacoes_janelas", true)
    fun definirAnimacoes(c: Context, ativo: Boolean) { prefs(c).edit().putBoolean("animacoes_janelas", ativo).apply() }
    fun catalogo(c: Context): JSONObject = runCatching {
        JSONObject(c.assets.open("idiomas/${idioma(c)}.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    }.getOrElse { JSONObject() }
    fun t(c: Context, original: String): String = catalogo(c).optString(original, original)
    /** Traduz apenas textos estáticos já presentes no carregamento, sem tocar conteúdo do usuário. */
    fun html(c: Context, html: String): String {
        val teclado = c.assets.open("teclado-formularios.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val pagina = TemaWca.aplicarHtml(c, html).replace("</head>", "<script>" + teclado + "</script></head>", ignoreCase = true)
        if (idioma(c) == "pt") return pagina
        val dados = catalogo(c).toString().replace("</", "<\\/")
        val js = """<script>(function(){const dic=$dados;
window.wcaIdioma=${JSONObject.quote(idioma(c))};window.wcaTexto=function(s){return dic[s]!==undefined?dic[s]:s};
function translate(s){const k=s.trim();if(dic[k]===undefined)return s;let a=s.match(/^\s*/)[0],b=s.match(/\s*$/)[0];return a+dic[k]+b}
const excluir='script,style,textarea,input,.summary,.value,.name,.text,.review-text,.reply,.target,#texto,#reviews,#list,#app,#devices,#contacts,#selectedList,.contact,.device';
function aplicar(n){if(n.nodeType===3){let p=n.parentElement;if(!p||p.closest(excluir))return;let v=translate(n.nodeValue);if(v!==n.nodeValue)n.nodeValue=v;return}if(n.nodeType!==1)return;if(n.matches(excluir)||n.closest(excluir))return;let w=document.createTreeWalker(n,NodeFilter.SHOW_TEXT),r=[];while(w.nextNode())r.push(w.currentNode);r.forEach(aplicar);n.querySelectorAll('[placeholder],[aria-label]').forEach(e=>{if(e.closest(excluir))return;['placeholder','aria-label'].forEach(a=>{let v=e.getAttribute(a);if(v&&dic[v]!==undefined)e.setAttribute(a,dic[v])})})}
document.addEventListener('DOMContentLoaded',()=>aplicar(document.body));})();</script>"""
        return pagina.replace("</head>",js+"</head>",ignoreCase=true)
    }
}
