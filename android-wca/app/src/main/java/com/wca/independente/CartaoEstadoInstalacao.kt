package com.wca.independente

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Cartão informativo; nunca trata uma conexão salva como comprovadamente online. */
class CartaoEstadoInstalacao(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).toInt()
    private fun shape(color: Int, stroke: Int, radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat(); setColor(color); setStroke(dp(1).coerceAtLeast(1), stroke)
    }
    private val apiValor: TextView
    private val conexaoValor: TextView
    private val telefone: TextView
    private val indicador: View
    private val detalhe: TextView
    private var pulsar: ValueAnimator? = null
    private var ativo = false
    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xff102831.toInt(), 0xff08141d.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff28505a.toInt())
        }
        // A marca de cada linha e' um ICONE, como no resto do app (o editor de
        // tarefas desenha tudo em SVG com o mesmo traco). Antes eram as letras
        // "A" e "C" -- ninguem ligava "A" a API nem "C" a Conexao (print 22:56).
        fun row(icone: Int, label: String): Pair<LinearLayout, TextView> {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val mark = ImageView(context).apply {
                setImageResource(icone)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                contentDescription = IdiomaWca.t(context, label)
                background = shape(0xff142d2b.toInt(), 0xff315a45.toInt(), 12)
                setPadding(dp(9), dp(9), dp(9), dp(9))
            }
            row.addView(mark, LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) })
            val column = LinearLayout(context).apply { orientation = VERTICAL }
            column.addView(TextView(context).apply { text = IdiomaWca.t(context, label); textSize = 11f; letterSpacing = .07f; setTextColor(0xff8ba7ae.toInt()) })
            val value = TextView(context).apply { textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(0xffe3f1ed.toInt()); setPadding(0, dp(4), 0, 0) }
            column.addView(value)
            row.addView(column, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            return column to value
        }
        val (apiCol, api) = row(R.drawable.ic_api_wca, "API WCA")
        apiValor = api
        indicador = View(context).apply { background = shape(0xff8eb6bb.toInt(), 0xff8eb6bb.toInt(), 20); contentDescription = IdiomaWca.t(context, "Estado da API") }
        (apiCol.parent as LinearLayout).addView(indicador, LayoutParams(dp(9), dp(9)).apply { marginStart = dp(8) })
        addView(View(context).apply { setBackgroundColor(0xff25404a.toInt()) }, LayoutParams(LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)).apply { topMargin = dp(14); bottomMargin = dp(14) })
        val (connectionCol, connection) = row(R.drawable.ic_conexao_wca, "CONEXÃO PRINCIPAL")
        conexaoValor = connection
        telefone = TextView(context).apply { textSize = 12f; setTextColor(0xff99b8ba.toInt()); setPadding(0, dp(4), 0, 0) }
        connectionCol.addView(telefone)
        detalhe = TextView(context).apply { text = IdiomaWca.t(context, "Verificando…"); textSize = 11f; setTextColor(0xff75bfc5.toInt()); setPadding(0, dp(4), 0, 0); visibility = GONE }
        connectionCol.addView(detalhe)
    }
    fun atualizar(api: String, state: String, phone: String, online: Boolean) {
        apiValor.text = IdiomaWca.t(context, api)
        conexaoValor.text = IdiomaWca.t(context, state)
        telefone.text = phone; telefone.visibility = if (phone.isBlank()) GONE else VISIBLE
        apiValor.setTextColor(if (online) 0xffb5fb2a.toInt() else 0xffffc078.toInt())
        val conectado = state.equals("CONECTADO", true)
        conexaoValor.setTextColor(if (conectado) 0xffb5fb2a.toInt() else 0xffd4e4e3.toInt())
        indicador.background = shape(if (online) 0xffb5fb2a.toInt() else 0xffffb66e.toInt(), Color.TRANSPARENT, 20)
        if (ativo != online) { ativo = online; animar() }
    }
    fun verificando(emAndamento: Boolean) { detalhe.visibility = if (emAndamento) VISIBLE else GONE }
    fun ocultar() { pulsar?.cancel(); pulsar = null; indicador.alpha = 1f; ativo = false }
    private fun animar() {
        pulsar?.cancel(); pulsar = null; indicador.alpha = 1f
        if (ativo && isAttachedToWindow) pulsar = ValueAnimator.ofFloat(1f, .4f).apply {
            duration = 1100; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
            addUpdateListener { indicador.alpha = it.animatedValue as Float }; start()
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); animar() }
    override fun onDetachedFromWindow() { pulsar?.cancel(); pulsar = null; super.onDetachedFromWindow() }
}
