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

    private val titulo = TextView(context)
    private val porcentagem = TextView(context)
    private val detalhe = TextView(context)
    private val preenchimento: View
    private val barra: LinearLayout
    private val marcas = mutableListOf<Pair<View, TextView>>()
    private val nomes = listOf("Versão", "Download", "Verificação", "Pronto")

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xff102831.toInt(), 0xff08141d.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff28505a.toInt())
        }
        visibility = GONE

        val cabecalho = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        titulo.apply {
            Responsivo.tamanho(this, 12f); letterSpacing = .08f; setTextColor(0xff8ba7ae.toInt())
            text = IdiomaWca.t(context, "PREPARANDO A API")
            setTypeface(null, Typeface.BOLD)
        }
        porcentagem.apply {
            Responsivo.tamanho(this, 13f); setTypeface(null, Typeface.BOLD); setTextColor(0xffb5fb2a.toInt())
            gravity = Gravity.END
        }
        cabecalho.addView(titulo, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        cabecalho.addView(porcentagem)
        addView(cabecalho)

        barra = LinearLayout(context).apply {
            background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(0xff173039.toInt()) }
        }
        preenchimento = View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xff1aa3c2.toInt(), 0xffb5fb2a.toInt())).apply {
                cornerRadius = dp(10).toFloat()
            }
        }
        barra.addView(preenchimento, LayoutParams(dp(0), LayoutParams.MATCH_PARENT))
        addView(barra, LayoutParams(LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(10) })

        detalhe.apply {
            Responsivo.tamanho(this, 12.5f); setTextColor(0xffc6dcdf.toInt()); setPadding(0, dp(10), 0, 0)
            text = IdiomaWca.t(context, "Aguarde…")
        }
        addView(detalhe)

        val etapas = LinearLayout(context).apply { orientation = HORIZONTAL; setPadding(0, dp(14), 0, 0) }
        nomes.forEach { nome ->
            val coluna = LinearLayout(context).apply { orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val ponto = View(context).apply {
                background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(0xff244553.toInt()) }
            }
            coluna.addView(ponto, LayoutParams(dp(8), dp(8)))
            val rotulo = TextView(context).apply {
                text = IdiomaWca.t(context, nome.uppercase()); Responsivo.tamanho(this, 9.5f); letterSpacing = .05f
                setTextColor(0xff5f7f88.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0)
            }
            coluna.addView(rotulo)
            etapas.addView(coluna, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            marcas.add(ponto to rotulo)
        }
        addView(etapas)
    }

    /** Mostra o cartão e posiciona a barra na etapa indicada. */
    fun iniciar(etapa: Int = Preparacao.ETAPA_CONSULTA, texto: String? = null) {
        visibility = VISIBLE
        atualizar(etapa, texto ?: "Aguarde…", if (etapa == Preparacao.ETAPA_CONSULTA) -1 else 0)
        alpha = 0f
        animate().alpha(1f).setDuration(180).start()
    }

    fun atualizar(etapa: Int, texto: String, percentual: Int) {
        detalhe.text = IdiomaWca.t(context, texto)
        porcentagem.text = if (percentual in 0..100) "$percentual%" else ""
        val fracao = when {
            etapa >= Preparacao.ETAPA_PRONTO -> 1f
            percentual in 0..100 && etapa == Preparacao.ETAPA_BINARIO -> 0.15f + 0.70f * (percentual / 100f)
            etapa == Preparacao.ETAPA_VERIFICACAO -> 0.90f
            else -> 0.05f
        }
        // Largura proporcional: a barra anima por layout, sem depender de medir depois.
        barra.post {
            val largura = (barra.width * fracao).toInt().coerceIn(0, barra.width)
            preenchimento.layoutParams = (preenchimento.layoutParams as LayoutParams).apply { width = largura }
            preenchimento.requestLayout()
        }
        marcas.forEachIndexed { indice, (ponto, rotulo) ->
            val feito = indice < etapa
            val atual = indice == etapa
            ponto.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(when { atual -> 0xffb5fb2a.toInt(); feito -> 0xff3e9c55.toInt(); else -> 0xff244553.toInt() })
            }
            rotulo.setTextColor(when { atual -> 0xffb5fb2a.toInt(); feito -> 0xff9ed3a8.toInt(); else -> 0xff5f7f88.toInt() })
        }
    }

    fun concluido(mensagem: String = "API preparada e verificada.") {
        atualizar(Preparacao.ETAPA_PRONTO, mensagem, 100)
        porcentagem.text = "100%"
        postDelayed({ animate().alpha(0f).setDuration(260).withEndAction { visibility = GONE; alpha = 1f }.start() }, 2200)
    }

    fun falhou(mensagem: String) {
        visibility = VISIBLE
        titulo.text = IdiomaWca.t(context, "NÃO FOI POSSÍVEL PREPARAR")
        titulo.setTextColor(0xffffb66e.toInt())
        detalhe.text = mensagem
        porcentagem.text = ""
        preenchimento.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xffc0392b.toInt(), 0xffff8a65.toInt())).apply { cornerRadius = dp(10).toFloat() }
    }

    /** Volta ao estado normal para a próxima tentativa. */
    fun reiniciar() {
        titulo.text = IdiomaWca.t(context, "PREPARANDO A API")
        titulo.setTextColor(0xff8ba7ae.toInt())
        preenchimento.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xff1aa3c2.toInt(), 0xffb5fb2a.toInt())).apply { cornerRadius = dp(10).toFloat() }
        visibility = VISIBLE
    }

    fun esconder() {
        animate().alpha(0f).setDuration(180).withEndAction { visibility = GONE; alpha = 1f }.start()
    }
}
