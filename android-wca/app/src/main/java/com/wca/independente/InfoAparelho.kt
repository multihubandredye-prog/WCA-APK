package com.wca.independente

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** Informações locais do aparelho, sem envio ou gravação. */
class InfoAparelho(context: Context) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val storage = TextView(context)
    init {
        orientation = VERTICAL
        val p = (2*d).toInt(); setPadding(p, 0, p, (10*d).toInt())
        fun heading(t: String) = TextView(context).apply {
            text = IdiomaWca.t(context, t); textSize = 12.1f; letterSpacing = .07f; setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(0xffb5fb2a.toInt()); setPadding(0, (4*d).toInt(), 0, (3*d).toInt())
        }
        fun text() = TextView(context).apply { textSize = 12.1f; typeface = Typeface.MONOSPACE; setTextColor(0xffd4f3d8.toInt()); setLineSpacing(2*d, 1f) }
        addView(heading("INFORMAÇÕES DO APARELHO"))
        val hardware = text(); addView(hardware)
        hardware.text = linhas(listOf("marca" to Build.BRAND, "modelo" to Build.MODEL, "android" to Build.VERSION.RELEASE, "arquitetura" to Build.SUPPORTED_ABIS.firstOrNull().orEmpty(), "núcleos" to Runtime.getRuntime().availableProcessors().toString()))
        addView(heading("ARMAZENAMENTO PRIVADO")); storage.textSize = 12.1f; storage.typeface = Typeface.MONOSPACE
        storage.setTextColor(0xffd4f3d8.toInt()); storage.setLineSpacing(2*d, 1f); addView(storage, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        atualizar()
    }
    private fun linhas(rows: List<Pair<String, String>>): CharSequence {
        val out = SpannableStringBuilder()
        rows.forEachIndexed { index, (key, value) ->
            if (index > 0) out.append('\n')
            val start = out.length; out.append("› ${IdiomaWca.t(context, key)}: ")
            out.setSpan(ForegroundColorSpan(TemaWca.acento(context,0xff65aeb8.toInt())), start, out.length, 0)
            out.append(value.ifBlank { "—" })
        }
        return out
    }
    fun atualizar() {
        storage.text = runCatching {
            val fs = StatFs(Environment.getExternalStorageDirectory().path)
            val total = fs.totalBytes; val free = fs.availableBytes; val used = (total - free).coerceAtLeast(0)
            fun gb(n: Long) = String.format(Locale.forLanguageTag(IdiomaWca.idioma(context)), "%.1f GB", n / 1073741824.0)
            val pct = if (total > 0) "${(used.toDouble() * 100 / total).toInt()}%" else "—"
            linhas(listOf("total" to gb(total), "usado" to gb(used), "livre" to gb(free), "uso" to pct))
        }.getOrElse { IdiomaWca.t(context, "Informações indisponíveis neste aparelho.") }
    }
}
