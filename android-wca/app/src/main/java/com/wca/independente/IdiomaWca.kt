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
    /**
     * Catalogo em memoria.
     *
     * Antes, cada `t(...)` abria o asset, lia ~330 KB e montava um JSONObject novo:
     * uma tela com 60 rotulos fazia 60 leituras de arquivo — era o atraso ao abrir
     * as Configuracoes (e o "coletor" trabalhando no meio da animacao).
     * Agora o catalogo do idioma atual fica guardado; trocar o idioma limpa.
     */
    @Volatile private var cache: JSONObject? = null
    @Volatile private var cacheIdioma: String? = null
    fun catalogo(c: Context): JSONObject {
        val atual = idioma(c)
        cache?.let { if (cacheIdioma == atual) return it }
        return synchronized(this) {
            cache?.let { if (cacheIdioma == atual) return it }
            val lido = runCatching {
                JSONObject(c.assets.open("idiomas/$atual.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
            }.getOrElse { JSONObject() }
            cache = lido; cacheIdioma = atual
            lido
        }
    }
    /**
     * Traduz uma frase do catalogo.
     *
     * Se a frase inteira nao existir, tenta os prefixos dela ("Atualizar para
     * 1.0.99", "Baixando a versao... 42%"): o valor variavel fica no fim e o
     * comeco fixo e' traduzido. Sem isso, toda frase com numero/codigo ficava
     * em portugues.
     */
    fun t(c: Context, original: String): String {
        val dic = catalogo(c)
        val exato = dic.optString(original, original)
        if (exato != original || cacheIdioma == "pt") return exato
        var corte = original.length
        while (corte > 1) {
            val pedaco = original.substring(0, corte)
            val traduzido = dic.optString(pedaco, pedaco)
            if (traduzido != pedaco) return traduzido + original.substring(corte)
            val espaco = original.lastIndexOf(' ', corte - 1)
            if (espaco <= 0) break
            corte = espaco
        }
        return original
    }
    /** Traduz apenas textos estáticos já presentes no carregamento, sem tocar conteúdo do usuário. */
    fun html(c: Context, html: String): String {
        val teclado = c.assets.open("teclado-formularios.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
        // Uma passada so': o "</head>" era procurado DUAS vezes (teclado e idioma),
        // cada uma varrendo a pagina inteira (220-345 KB).
        val pagina = TemaWca.aplicarHtml(c, html)
        if (idioma(c) == "pt") return pagina.replace("</head>", "<script>" + teclado + "</script></head>", ignoreCase = true)
        val dados = catalogo(c).toString().replace("</", "<\\/")
        val js = """<script>(function(){const dic=$dados;
window.wcaIdioma=${JSONObject.quote(idioma(c))};window.wcaTexto=function(s){
// Frase inteira; se nao existir, o comeco fixo e' traduzido e o valor fica no
// fim ("Api: 1.3.50", "Atualizar para 2.0"). Mesma regra do IdiomaWca.t.
if(dic[s]!==undefined)return dic[s];
for(let c=s.length;c>1;c=s.lastIndexOf(' ',c-1)){if(c<1)break;let p=s.slice(0,c);if(dic[p]!==undefined)return dic[p]+s.slice(c)}
return s};
function translate(s){const k=s.trim();if(dic[k]!==undefined)return s.replace(k,dic[k]);let a=s.match(/^\s*/)[0],b=s.match(/\s*$/)[0];return a+window.wcaTexto(k)+b}
const excluir='script,style,textarea,input,.summary,.value,.name,.text,.review-text,.reply,.target,#texto,#reviews,#list,#app,#devices,#contacts,#selectedList,.contact,.device';
function aplicar(n){if(n.nodeType===3){let p=n.parentElement;if(!p||p.closest(excluir))return;let v=translate(n.nodeValue);if(v!==n.nodeValue)n.nodeValue=v;return}if(n.nodeType!==1)return;if(n.matches(excluir)||n.closest(excluir))return;let w=document.createTreeWalker(n,NodeFilter.SHOW_TEXT),r=[];while(w.nextNode())r.push(w.currentNode);r.forEach(aplicar);n.querySelectorAll('[placeholder],[aria-label]').forEach(e=>{if(e.closest(excluir))return;['placeholder','aria-label'].forEach(a=>{let v=e.getAttribute(a);if(v&&dic[v]!==undefined)e.setAttribute(a,dic[v])})})}
document.addEventListener('DOMContentLoaded',()=>aplicar(document.body));})();</script>"""
        return pagina.replace("</head>", "<script>" + teclado + "</script>" + js + "</head>", ignoreCase = true)
    }
}
