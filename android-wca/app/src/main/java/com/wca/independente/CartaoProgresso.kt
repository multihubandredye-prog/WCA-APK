package com.wca.independente

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Cartão de progresso do download: barra, porcentagem e as etapas do processo.
 * Substitui a linha de texto que mudava sozinha — o usuário vê onde está e quanto falta.
 */
class CartaoProgresso(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val title = TextView(context)
    private val porcentagem = TextView(context)
    private val detail = TextView(context)
    private val preenchimento: View
    private val bar: LinearLayout
    private val marcas = mutableListOf<Pair<View, TextView>>()
    private val names = listOf("Versão", "Download", "Verificação", "Pronto")

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xff102831.toInt(), 0xff08141d.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff28505a.toInt())
        }
        visibility = GONE

        val header = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.apply {
            Responsivo.tamanho(this, 12f); letterSpacing = .08f; setTextColor(0xff8ba7ae.toInt())
            text = IdiomaWca.t(context, "PREPARANDO A API")
            setTypeface(null, Typeface.BOLD)
        }
        porcentagem.apply {
            Responsivo.tamanho(this, 13f); setTypeface(null, Typeface.BOLD); setTextColor(0xffb5fb2a.toInt())
            gravity = Gravity.END
        }
        header.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(porcentagem)
        addView(header)

        bar = LinearLayout(context).apply {
            background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(0xff173039.toInt()) }
        }
        preenchimento = View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xff1aa3c2.toInt(), 0xffb5fb2a.toInt())).apply {
                cornerRadius = dp(10).toFloat()
            }
        }
        bar.addView(preenchimento, LayoutParams(dp(0), LayoutParams.MATCH_PARENT))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(10) })

        detail.apply {
            Responsivo.tamanho(this, 12.5f); setTextColor(0xffc6dcdf.toInt()); setPadding(0, dp(10), 0, 0)
            text = IdiomaWca.t(context, "Aguarde…")
        }
        addView(detail)

        val etapas = LinearLayout(context).apply { orientation = HORIZONTAL; setPadding(0, dp(14), 0, 0) }
        names.forEach { nameText ->
            val coluna = LinearLayout(context).apply { orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val ponto = View(context).apply {
                background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(0xff244553.toInt()) }
            }
            coluna.addView(ponto, LayoutParams(dp(8), dp(8)))
            val label = TextView(context).apply {
                text = IdiomaWca.t(context, nameText.uppercase()); Responsivo.tamanho(this, 9.5f); letterSpacing = .05f
                setTextColor(0xff5f7f88.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0)
            }
            coluna.addView(label)
            etapas.addView(coluna, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            marcas.add(ponto to label)
        }
        addView(etapas)
    }

    /** Mostra o cartão e posiciona a barra na etapa indicada. */
    fun start(step: Int = Preparacao.ETAPA_CONSULTA, text: String? = null) {
        visibility = VISIBLE
        update(step, text ?: "Aguarde…", if (step == Preparacao.ETAPA_CONSULTA) -1 else 0)
        alpha = 0f
        animate().alpha(1f).setDuration(180).start()
    }

    fun update(step: Int, text: String, percentual: Int) {
        detail.text = IdiomaWca.t(context, text)
        porcentagem.text = if (percentual in 0..100) "$percentual%" else ""
        val fracao = when {
            step >= Preparacao.ETAPA_PRONTO -> 1f
            percentual in 0..100 && step == Preparacao.ETAPA_BINARIO -> 0.15f + 0.70f * (percentual / 100f)
            step == Preparacao.ETAPA_VERIFICACAO -> 0.90f
            else -> 0.05f
        }
        // Largura proporcional: a barra anima por layout, sem depender de medir depois.
        bar.post {
            val newWidth = (bar.width * fracao).toInt().coerceIn(0, bar.width)
            preenchimento.layoutParams = (preenchimento.layoutParams as LayoutParams).apply { width = newWidth }
            preenchimento.requestLayout()
        }
        marcas.forEachIndexed { indice, (ponto, label) ->
            val done = indice < step
            val current = indice == step
            ponto.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(when { current -> 0xffb5fb2a.toInt(); done -> 0xff3e9c55.toInt(); else -> 0xff244553.toInt() })
            }
            label.setTextColor(when { current -> 0xffb5fb2a.toInt(); done -> 0xff9ed3a8.toInt(); else -> 0xff5f7f88.toInt() })
        }
    }

    fun concluido(mensagem: String = "API preparada e verificada.") {
        update(Preparacao.ETAPA_PRONTO, mensagem, 100)
        porcentagem.text = "100%"
        postDelayed({ animate().alpha(0f).setDuration(260).withEndAction { visibility = GONE; alpha = 1f }.start() }, 2200)
    }

    fun falhou(mensagem: String) {
        visibility = VISIBLE
        title.text = IdiomaWca.t(context, "NÃO FOI POSSÍVEL PREPARAR")
        title.setTextColor(0xffffb66e.toInt())
        detail.text = mensagem
        porcentagem.text = ""
        preenchimento.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xffc0392b.toInt(), 0xffff8a65.toInt())).apply { cornerRadius = dp(10).toFloat() }
    }

    /** Volta ao estado normal para a próxima tentativa. */
    fun reiniciar() {
        title.text = IdiomaWca.t(context, "PREPARANDO A API")
        title.setTextColor(0xff8ba7ae.toInt())
        preenchimento.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xff1aa3c2.toInt(), 0xffb5fb2a.toInt())).apply { cornerRadius = dp(10).toFloat() }
        visibility = VISIBLE
    }

    fun esconder() {
        animate().alpha(0f).setDuration(180).withEndAction { visibility = GONE; alpha = 1f }.start()
    }
}
