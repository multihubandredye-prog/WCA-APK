package com.wca.independente

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * So' o icone do Android no topo; um toque abre/fecha o bloco COMPLETO
 * ("informacoes por completo", pedido de 17/12 18:20).
 *
 * A tela de instalacao abria com oito linhas de diagnostico (marca, modelo,
 * arquitetura, nucleos, total/usado/livre...). Depois virou uma linha resumo
 * ("POCO · Android 17 · ... GB livres") -- e essa linha tambem foi dispensada:
 * o usuario quer o icone sozinho e, ao tocar, as informacoes completas.
 */
class InfoAparelho(context: Context) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val detalhes = LinearLayout(context).apply {
        orientation = VERTICAL; visibility = GONE
        // 1.1.48: o bloco abre POR CIMA da tela (overlay), entao ganha fundo
        // proprio para continuar legivel sobre qualquer conteudo.
        setPadding((8*d).toInt(), (4*d).toInt(), (8*d).toInt(), (8*d).toInt())
        minimumWidth = (196*d).toInt()
        background = TemaWca.pintarDesenho(context, GradientDrawable().apply {
            setColor(0xff0a1822.toInt()); cornerRadius = 8*d
            setStroke((1*d).toInt().coerceAtLeast(1), 0xff28505a.toInt())
        })
    }
    private val icone = ImageView(context)
    private var aberto = false

    init {
        orientation = VERTICAL
        val p = (2*d).toInt(); setPadding(p, 0, p, (4*d).toInt())
        icone.apply {
            setImageResource(R.drawable.ic_android_aparelho)
            setColorFilter(TemaWca.adaptar(context, 0xff78939f.toInt(), true))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = IdiomaWca.t(context, "Toque para ver os detalhes do aparelho")
            isClickable = true; isFocusable = true
            setOnClickListener { alternar() }
        }
        val topo = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(icone, LayoutParams((16*d).toInt(), (16*d).toInt()))
        addView(topo, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        fun heading(t: String) = TextView(context).apply {
            text = IdiomaWca.t(context, t); Responsivo.tamanho(this, 11.4f); letterSpacing = .07f; setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(TemaWca.acento(context, 0xffb5fb2a.toInt())); setPadding(0, (8*d).toInt(), 0, (3*d).toInt())
        }
        fun text() = TextView(context).apply {
            Responsivo.tamanho(this, 11.4f); typeface = Typeface.MONOSPACE
            setTextColor(TemaWca.adaptar(context, 0xffd4f3d8.toInt(), true)); setLineSpacing(2*d, 1f)
        }
        detalhes.addView(heading("INFORMAÇÕES DO APARELHO"))
        val hardware = text(); detalhes.addView(hardware)
        hardware.text = linhas(listOf(
            "marca" to Build.BRAND,
            "modelo" to Build.MODEL,
            "android" to Build.VERSION.RELEASE,
            "arquitetura" to Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            "núcleos" to Runtime.getRuntime().availableProcessors().toString()
        ))
        detalhes.addView(heading("ARMAZENAMENTO PRIVADO"))
        val storage = text(); detalhes.addView(storage)
        addView(detalhes, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        atualizar()
    }

    /** Um toque no icone alterna o bloco completo de informacoes. */
    private fun alternar() {
        aberto = !aberto
        detalhes.visibility = if (aberto) VISIBLE else GONE
        icone.contentDescription = IdiomaWca.t(context, if (aberto) "Toque para ocultar os detalhes do aparelho" else "Toque para ver os detalhes do aparelho")
    }

    private fun linhas(rows: List<Pair<String, String>>): CharSequence {
        val out = StringBuilder()
        rows.forEachIndexed { index, (key, value) ->
            if (index > 0) out.append('\n')
            out.append("› ${IdiomaWca.t(context, key)}: ").append(value.ifBlank { "—" })
        }
        return out
    }

    fun atualizar() {
        val alvo = (detalhes.getChildAt(detalhes.childCount - 1) as? TextView) ?: return
        alvo.text = runCatching {
            val fs = StatFs(Environment.getExternalStorageDirectory().path)
            val total = fs.totalBytes; val free = fs.availableBytes; val used = (total - free).coerceAtLeast(0)
            fun gb(n: Long) = String.format(Locale.forLanguageTag(IdiomaWca.idioma(context)), "%.1f GB", n / 1073741824.0)
            val pct = if (total > 0) "${(used.toDouble() * 100 / total).toInt()}%" else "—"
            linhas(listOf("total" to gb(total), "usado" to gb(used), "livre" to gb(free), "uso" to pct))
        }.getOrElse { IdiomaWca.t(context, "Informações indisponíveis neste aparelho.") }
    }
}
