package com.wca.independente

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * Resumo do aparelho numa linha, com os detalhes atrás de "Detalhes do aparelho".
 *
 * A tela de instalação abria com oito linhas de diagnóstico (marca, modelo,
 * arquitetura, núcleos, total/usado/livre...). Era a primeira coisa que o olho
 * encontrava num aplicativo pago, e informação que só serve para suporte.
 *
 * Agora fica: "POCO · Android 17 · 157,9 GB livres" em corpo pequeno e discreto.
 * O bloco completo continua existindo — só não ocupa mais o topo da tela.
 */
class InfoAparelho(context: Context) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val resumo = TextView(context)
    private val detalhes = LinearLayout(context).apply { orientation = VERTICAL; visibility = GONE }
    private var aberto = false

    init {
        orientation = VERTICAL
        val p = (2*d).toInt(); setPadding(p, 0, p, (4*d).toInt())
        resumo.apply {
            textSize = 11.6f; letterSpacing = .04f
            setTextColor(TemaWca.adaptar(context, 0xff78939f.toInt(), true))
            setPadding(0, (2*d).toInt(), 0, (2*d).toInt())
            contentDescription = IdiomaWca.t(context, "Resumo do aparelho")
            isClickable = true; isFocusable = true
            // 17/12: a linha solta "23049PCD81 · Android 17 · ... GB livres" era
            // "muito esquisita" sempre a vista. Agora comeca OCULTA e so' aparece
            // ao tocar no icone do Android (toque alterna).
            visibility = GONE
            setOnClickListener { alternar() }
        }
        val icone = ImageView(context).apply {
            setImageResource(R.drawable.ic_android_aparelho)
            setColorFilter(TemaWca.adaptar(context, 0xff78939f.toInt(), true))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = IdiomaWca.t(context, "Toque para ver os detalhes do aparelho")
            isClickable = true; isFocusable = true
            setOnClickListener {
                resumo.visibility = if (resumo.visibility == VISIBLE) GONE else VISIBLE
                contentDescription = IdiomaWca.t(context, if (resumo.visibility == VISIBLE) "Toque para ocultar os detalhes do aparelho" else "Toque para ver os detalhes do aparelho")
            }
        }
        val topo = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(icone, LayoutParams((16*d).toInt(), (16*d).toInt()))
        topo.addView(resumo, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = (6*d).toInt() })
        addView(topo, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        fun heading(t: String) = TextView(context).apply {
            text = IdiomaWca.t(context, t); textSize = 11.4f; letterSpacing = .07f; setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(TemaWca.acento(context, 0xffb5fb2a.toInt())); setPadding(0, (8*d).toInt(), 0, (3*d).toInt())
        }
        fun text() = TextView(context).apply {
            textSize = 11.4f; typeface = Typeface.MONOSPACE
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
        addView(detalhes, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        atualizar()
    }

    private fun alternar() {
        aberto = !aberto
        detalhes.visibility = if (aberto) VISIBLE else GONE
        resumo.contentDescription = IdiomaWca.t(context, if (aberto) "Toque para ocultar os detalhes do aparelho" else "Toque para ver os detalhes do aparelho")
    }

    private fun linhas(rows: List<Pair<String, String>>): CharSequence {
        val out = StringBuilder()
        rows.forEachIndexed { index, (key, value) ->
            if (index > 0) out.append('\n')
            out.append("› ${IdiomaWca.t(context, key)}: ").append(value.ifBlank { "—" })
        }
        return out
    }

    /** Resumo de uma linha: modelo, versão do Android e espaço livre. */
    private fun resumoDoAparelho(): String {
        val modelo = Build.MODEL.ifBlank { Build.BRAND }
        val livre = runCatching {
            val fs = StatFs(Environment.getExternalStorageDirectory().path)
            String.format(Locale.forLanguageTag(IdiomaWca.idioma(context)), "%.1f GB", fs.availableBytes / 1073741824.0)
        }.getOrNull()
        val partes = listOfNotNull(
            modelo,
            "Android " + Build.VERSION.RELEASE,
            livre?.let { it + " " + IdiomaWca.t(context, "livres") }
        )
        return partes.joinToString(" · ")
    }

    fun atualizar() {
        resumo.text = resumoDoAparelho()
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
