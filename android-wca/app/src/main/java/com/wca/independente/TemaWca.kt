package com.wca.independente

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import android.widget.CompoundButton
import android.content.res.ColorStateList
import java.util.WeakHashMap
import java.util.Locale

/**
 * Marca de um desenho que ja' foi pintado COM o tema.
 *
 * Quem recria um fundo em tempo de execucao (abas do topo, cartao de status)
 * desenha a partir das cores originais do projeto e aplica o tema em cima. Com
 * a marca, o pintor generico de [TemaWca.instalarEm] nao mexe duas vezes no que
 * ja' esta' certo (no tema claro o cartao escureceria a cada passada).
 */
object MarcaTema {
    /**
     * Marca do que ja' saiu desenhado com o tema. A View guarda a marca numa
     * tag; o Drawable, numa lista fraca (ele nao tem setTag no SDK publico).
     */
    const val CHAVE_DESENHADO = 0x7ca00001
    /** View cujo `background` nao e' decoracao (ex.: filtro de cor). */
    const val CHAVE_IGNORAR = 0x7ca00002
    const val VALOR = "wca.tema.desenhado"

    // `Drawable` nao tem setTag/getTag no SDK publico (so' a View tem): os
    // desenhos ficam numa lista fraca, que nao segura o desenho na memoria.
    private val desenhosPintados = WeakHashMap<android.graphics.drawable.Drawable, Boolean>()
    fun marcar(d: android.graphics.drawable.Drawable) { desenhosPintados[d] = true }
    fun pronta(d: android.graphics.drawable.Drawable?): Boolean = d != null && desenhosPintados[d] == true
    fun marcar(v: View) { v.setTag(CHAVE_DESENHADO, VALOR) }
    fun pronta(v: View): Boolean = v.getTag(CHAVE_DESENHADO) == VALOR
    fun ignorar(v: View) { v.setTag(CHAVE_IGNORAR, VALOR) }
    fun ignorada(v: View): Boolean = v.getTag(CHAVE_IGNORAR) == VALOR
}

/** Paletas locais. Identificadores e valores de dados nunca são alterados pelo tema. */
object TemaWca {
    data class Paleta(val id:String, val nome:String, val bg:Int, val superficie:Int, val interno:Int, val texto:Int, val secundario:Int, val borda:Int, val acento:Int, val textoAcento:Int, val claro:Boolean=false)
    private fun cor(s:String)=Color.parseColor(s)
    val paletas = listOf(
        Paleta("padrao","Padrão",cor("#030508"),cor("#0a1822"),cor("#102831"),cor("#e3f1ef"),cor("#a8bdc1"),cor("#285464"),cor("#b5fb2a"),cor("#102516")),
        Paleta("eclipse","Eclipse",cor("#000000"),cor("#0a0a0a"),cor("#151515"),cor("#f2f2f2"),cor("#a8a8a8"),cor("#424242"),cor("#ffffff"),cor("#000000")),
        Paleta("claro","Claro",cor("#f5f6fa"),cor("#ffffff"),cor("#eceef5"),cor("#1b1f2a"),cor("#5d6577"),cor("#adb7c9"),cor("#4f46e5"),cor("#ffffff"),true),
        Paleta("oceano","Oceano",cor("#071a2b"),cor("#0d2a44"),cor("#123656"),cor("#e6f2ff"),cor("#aac7dd"),cor("#397294"),cor("#38bdf8"),cor("#04263d")),
        Paleta("floresta","Floresta",cor("#0e1a14"),cor("#15291f"),cor("#1b3629"),cor("#e8f5ec"),cor("#a9c7b6"),cor("#46735a"),cor("#4ade80"),cor("#06210f")),
        Paleta("poente","Pôr do sol",cor("#1f1018"),cor("#321826"),cor("#402032"),cor("#ffeee6"),cor("#dfb9b1"),cor("#905068"),cor("#fb923c"),cor("#2b1004")),
        // Tons frios de "painel": fundo quase preto azulado, cartões grafite e
        // acento azul-claro. A paleta antiga (verde-limão sobre verde) pesava.
        Paleta("noite","Noite profunda",cor("#0b0f17"),cor("#121826"),cor("#182031"),cor("#e6ecf5"),cor("#9aa8bd"),cor("#2a3752"),cor("#7dd3fc"),cor("#07202e")),
        Paleta("grafite","Grafite",cor("#101214"),cor("#17191d"),cor("#1f2227"),cor("#eceff3"),cor("#a3abb7"),cor("#333941"),cor("#e2e8f0"),cor("#14181c")),
        Paleta("menta","Menta escura",cor("#0a1512"),cor("#10211c"),cor("#152a24"),cor("#e4f5ee"),cor("#a4c9bb"),cor("#2c5044"),cor("#5eead4"),cor("#03211c")),
        // Musgo: fundo verde-mar quase preto, cartoes grafite esverdeados e acento
        // verde-menta (os tons do painel de projetos do print). O texto do acento
        // fica escuro porque o verde e' claro.
        Paleta("musgo","Musgo",cor("#061313"),cor("#101c19"),cor("#16241f"),cor("#e6f2ec"),cor("#9fb9ae"),cor("#1e3a30"),cor("#9fe5c2"),cor("#06251a")),
        // Pedido de 16/09: paletas que conversam com o publico feminino. Quatro
        // delas vieram do catalogo de previa (temas-femininos.html); os valores
        // sao os MESMOS aprovados ali -- a previa e o app nao podem divergir.
        // Rose: rosa quente sobre fundo vinho-tinta; acento claro pede texto escuro.
        Paleta("rose","Rosé",cor("#1b0f14"),cor("#2a1720"),cor("#361d29"),cor("#ffe9ef"),cor("#d9aebd"),cor("#5e3244"),cor("#ff7aa2"),cor("#2a0713")),
        // Orquidea: lilas vivo sobre ameixa profunda.
        Paleta("orquidea","Orquídea",cor("#170d1c"),cor("#221228"),cor("#2d1836"),cor("#f8e9ff"),cor("#c9a6d6"),cor("#4d2a5c"),cor("#d97bff"),cor("#24022f")),
        // Pessego: tema CLARO (claro=true) -- o texto por cima do acento e' branco.
        Paleta("pessego","Pêssego",cor("#fff6f0"),cor("#ffffff"),cor("#ffeadf"),cor("#40241a"),cor("#7f5644"),cor("#f7d3c0"),cor("#c04a25"),cor("#ffffff"),true),
        // Noite de gala: preto neutro com dourado de joia.
        Paleta("gala","Noite de gala",cor("#0b0a0d"),cor("#141319"),cor("#1c1b22"),cor("#f5f1e6"),cor("#a9a294"),cor("#35323d"),cor("#e6c069"),cor("#241b06"))
    )
    /**
     * Recria [original] com as cores do tema e devolve o desenho novo.
     *
     * O `GradientDrawable` guarda cor E borda: repintar so' o preenchimento
     * deixava a borda antiga (verde-limao) aparecendo. Raio, formato e o
     * preenchimento em gradiente sao preservados.
     */
    fun repintar(c: Context, original: GradientDrawable): GradientDrawable {
        val cores = try { original.colors } catch (_: Throwable) { null }
        val novo: GradientDrawable
        if (cores != null && cores.size >= 2) {
            novo = GradientDrawable(original.orientation ?: GradientDrawable.Orientation.TOP_BOTTOM, cores.map { adaptar(c, it) }.toIntArray())
        } else {
            novo = GradientDrawable()
            novo.shape = original.shape
            val cor = original.color?.defaultColor
            novo.setColor(if (cor != null) adaptar(c, cor) else Color.TRANSPARENT)
        }
        novo.cornerRadii = original.cornerRadii?.copyOf()
        novo.cornerRadius = original.cornerRadius
        // `strokeWidth`/`strokeColor` sao @hide (nao existem no SDK publico):
        // leitura por reflexao, com defaults seguros se o campo sumir.
        val campos = runCatching {
            val e = GradientDrawable::class.java.getDeclaredField("mStrokeWidth").apply { isAccessible = true }
            val k = GradientDrawable::class.java.getDeclaredField("mStrokeColor").apply { isAccessible = true }
            (e.getInt(original)) to (k.get(original))
        }.getOrNull()
        val espessura = campos?.first ?: 0
        val corBorda = when (val k = campos?.second) {
            is Int -> k
            is android.content.res.ColorStateList -> k.defaultColor
            else -> Color.TRANSPARENT
        }
        if (espessura > 0) novo.setStroke(espessura, adaptar(c, corBorda))
        novo.gradientType = original.gradientType
        novo.setGradientCenter(original.gradientCenterX, original.gradientCenterY)
        return novo
    }

    /** Desenho do projeto convertido para o tema e marcado como pronto. */
    fun pintarDesenho(c: Context, original: GradientDrawable): GradientDrawable {
        val novo = repintar(c, original)
        MarcaTema.marcar(novo)
        return novo
    }

    private fun prefs(c: Context) = c.getSharedPreferences("configuracoes_aplicativo", Context.MODE_PRIVATE)
    fun selecionado(c: Context): String = prefs(c).getString("tema", "padrao").let { id -> paletas.firstOrNull { it.id==id }?.id ?: "padrao" }
    fun definir(c: Context, tema: String) { require(paletas.any { it.id==tema }); prefs(c).edit().putString("tema", tema).apply() }
    // O contexto tambem guarda o id ja resolvido de cada paleta: buscar por id
    // numa lista de 9, a cada rotulo, era barato mas somava em telas grandes.
    private val porId = paletas.associateBy { it.id }
    fun paleta(c: Context) = porId[selecionado(c)] ?: paletas.first()
    fun eclipse(c: Context) = selecionado(c)=="eclipse"
    fun fundo(c: Context, corPadrao: Int) = if (selecionado(c)=="padrao") corPadrao else paleta(c).bg
    fun superficie(c: Context, corPadrao: Int) = if (selecionado(c)=="padrao") corPadrao else paleta(c).superficie
    fun acento(c: Context, corPadrao: Int) = if (selecionado(c)=="padrao") corPadrao else paleta(c).acento
    private fun rgb(x:Int) = x and 0xffffff
    /** Não remapeia vermelho/laranja de erros ou conteúdo de mensagens; mantém alfa. */
    fun adaptar(c: Context, original:Int, texto:Boolean=false):Int {
        if (selecionado(c)=="padrao" || Color.alpha(original)==0) return original
        val p=paleta(c)
        // A cor JA' e' do tema: fica como esta'. O pintor roda a cada mudanca de
        // layout e, sem esta guarda, os cartoes do tema claro (branco/creme)
        // escureciam a cada passada.
        val alvo=rgb(original)
        if (alvo==rgb(p.bg) || alvo==rgb(p.superficie) || alvo==rgb(p.interno) || alvo==rgb(p.texto)
            || alvo==rgb(p.secundario) || alvo==rgb(p.borda) || alvo==rgb(p.acento) || alvo==rgb(p.textoAcento)) return original
        val a=Color.alpha(original); val hsv=FloatArray(3);Color.colorToHSV(original,hsv)
        val h=hsv[0];val sat=hsv[1];val v=hsv[2]
        // Avisos e operações destrutivas são semânticos, não apenas decoração.
        if (sat>.45f && (h<25f || h>340f) && v>.45f) return original
        val m = when {
            v>.55f && sat>.42f && h in 65f..190f -> p.acento
            texto && v<.28f -> p.textoAcento
            texto && v>.70f -> p.texto
            texto -> p.secundario
            v<.055f -> p.bg
            v<.18f -> p.superficie
            v<.32f -> p.interno
            v<.55f -> p.borda
            sat<.25f -> if (p.claro) p.texto else p.texto
            else -> p.acento
        }
        return Color.argb(a,Color.red(m),Color.green(m),Color.blue(m))
    }
    private fun cssColor(c:Context, v:String, texto:Boolean):String {
        val x=v.substring(1);if(x.length !in listOf(3,6,8))return v
        val expanded=if(x.length==3)x.map { "$it$it" }.joinToString("") else x
        val hex=if(expanded.length==8) expanded.substring(0,6) else expanded
        val a=if(expanded.length==8)expanded.substring(6) else ""
        val n=runCatching { Color.parseColor("#$hex") }.getOrNull() ?: return v
        return String.format(Locale.ROOT,"#%06x%s",rgb(adaptar(c,n,texto)),a)
    }
    /** Remapeia exclusivamente declarações CSS; não altera scripts, valores nem conteúdo. */
    fun aplicarHtml(c: Context, html: String): String {
        if (selecionado(c)=="padrao") return html
        val p=paleta(c)
        val blocks=Regex("(?is)(<style[^>]*>)(.*?)(</style>)")
        val decl=Regex("([a-zA-Z-]+)(\\s*:\\s*)([^;{}]+)")
        val cores=Regex("#[a-fA-F0-9]{3,8}\\b")
        return blocks.replace(html) { block ->
            val css=decl.replace(block.groupValues[2]) { d ->
                val prop=d.groupValues[1].lowercase(Locale.ROOT);val isText=prop=="color" || prop=="fill" || prop=="caret-color"
                val value=if(prop=="color-scheme") { if(p.claro) "light" else "dark" } else cores.replace(d.groupValues[3]) { cssColor(c,it.value,isText) }
                d.groupValues[1]+d.groupValues[2]+value
            }
            block.groupValues[1]+css+block.groupValues[3]
        }
    }
    /** Atualiza somente cores visuais das views nativas; WebViews e imagens ficam isoladas. */
    fun instalarEm(root:View) {
        val context=root.context
        // O pintor roda a cada passada de layout -- e' isso que conserta telas
        // criadas depois. Duas travas para nao estragar o que ja' esta' certo:
        // as memorias abaixo (nada e' ajustado duas vezes) e a marca
        // [MarcaTema.pronta] (quem desenhou com o tema nao e' tocado).
        //
        // BUG do print de 08/12 21:14: a versao anterior marcava TUDO na
        // primeira passada, inclusive as abas -- que o AnimacaoAbas recria a
        // cada troca. Ao voltar do segundo plano elas reapareciam com o
        // petroleo/verde-limao do projeto por 3-4 s.
        val texts=WeakHashMap<TextView,Int>()
        val draws=WeakHashMap<android.graphics.drawable.Drawable,Boolean>()
        val checks=WeakHashMap<CompoundButton,Boolean>()
        fun aplicar(v:View) {
            if(v is WebView)return
            if(v is TextView) {
                val atual=v.currentTextColor
                if(texts[v]!=atual) { val novo=adaptar(context,atual,true);texts[v]=novo;if(novo!=atual)v.setTextColor(novo) }
            }
            if(v is CompoundButton && checks[v]!=true) {
                checks[v]=true;val p=paleta(context)
                v.buttonTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(p.acento,p.secundario))
            }
            if(!MarcaTema.ignorada(v) && !MarcaTema.pronta(v)) {
                val bg=v.background
                if(bg!=null && draws[bg]!=true) {
                    draws[bg]=true
                    if(!MarcaTema.pronta(bg)) when(bg) {
                        is ColorDrawable -> { val x=bg.color; bg.color=adaptar(context,x) }
                        is GradientDrawable -> {
                            if(Build.VERSION.SDK_INT>=29 && bg.colors!=null) bg.colors=bg.colors!!.map { adaptar(context,it) }.toIntArray()
                            else bg.color?.defaultColor?.let { bg.setColor(adaptar(context,it)) }
                        }
                    }
                }
            }
            if(v is ViewGroup) for(i in 0 until v.childCount) aplicar(v.getChildAt(i))
        }
        if(selecionado(context)!="padrao") {
            root.viewTreeObserver.addOnGlobalLayoutListener { if(selecionado(context)!="padrao") aplicar(root) }
            aplicar(root)
        }
    }
}
