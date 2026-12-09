package com.wca.independente

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Resumo curto logo abaixo do cartão principal.
 *
 * Nasceu do vazio apontado no print de 09/12: entre o cartão e o anel do
 * WhatsApp sobrava mais de um terço da tela sem nada. A regra aqui é só mostrar
 * o que o aplicativo JÁ tem guardado (perfis salvos, envios salvos e eventos do
 * histórico) — nenhum contador novo é inventado, então o número nunca mente.
 *
 * Fica fora do CartaoEstadoInstalacao de propósito: aquele responde "a API está
 * no ar?"; este responde "o que eu tenho aqui dentro?".
 */
class CartaoResumo(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).toInt()
    private fun cor(c: Int) = TemaWca.adaptar(context, c, true)

    private val perfis = TextView(context)
    private val envios = TextView(context)
    private val recebidos = TextView(context)
    private val rotuloPerfis = TextView(context)
    private val rotuloEnvios = TextView(context)
    private val rotuloRecebidos = TextView(context)
    private val rodape: TextView

    /** Uma coluna do resumo: número grande em cima, rótulo pequeno embaixo. */
    private fun coluna(numero: TextView, rotulo: TextView): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        numero.apply {
            text = "—"; textSize = 20f; setTypeface(null, Typeface.BOLD)
            setTextColor(cor(0xffb5fb2a.toInt())); gravity = Gravity.CENTER
        }
        rotulo.apply {
            textSize = 10.5f; setTextColor(cor(0xffa8bdc1.toInt())); gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        }
        col.addView(numero); col.addView(rotulo)
        return col
    }

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(13), dp(16), dp(13))
        background = TemaWca.pintarDesenho(context, GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xff0a1822.toInt(), 0xff07121a.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff285464.toInt())
        })
        addView(TextView(context).apply {
            // O bloco tem TRES numeros (perfis, envios e recebidas): o titulo tem
            // de ser do conjunto, nao de um deles so'. "Recebidas hoje" como
            // titulo fazia parecer que "0 perfis ativos" era um erro de conta
            // (print de 09/12, 13:47).
            text = IdiomaWca.t(context, "Resumo de hoje"); textSize = 11f; letterSpacing = .14f
            setTextColor(cor(0xff8ba7ae.toInt())); setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        })
        val linha = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val cPerfis = coluna(perfis, rotuloPerfis)
        val cEnvios = coluna(envios, rotuloEnvios)
        val cRecebidos = coluna(recebidos, rotuloRecebidos)
        linha.addView(cPerfis, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        linha.addView(divisor())
        linha.addView(cEnvios, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        linha.addView(divisor())
        linha.addView(cRecebidos, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(linha)
        rodape = TextView(context).apply {
            textSize = 10.5f; setTextColor(cor(0xff78939f.toInt()))
            setPadding(0, dp(10), 0, 0); gravity = Gravity.CENTER
        }
        addView(rodape)
    }

    private fun divisor() = View(context).apply {
        setBackgroundColor(cor(0xff25404a.toInt()))
        layoutParams = LayoutParams(dp(1).coerceAtLeast(1), dp(28))
    }

    /**
     * Números do aparelho. Chamado em segundo plano (lê banco e arquivos) e
     * aplicado na thread da tela por [atualizar].
     */
    /**
     * Números do aparelho.
     *
     * [recebidasHoje] é o que dá sentido ao resumo: o total de recebidos só
     * cresce e não diz nada sobre agora. A contagem do dia usa a data LOCAL
     * gravada em cada evento (`recebido_local`), não o timestamp UTC — no
     * Brasil a virada por UTC zerava e voltava a contar três horas antes.
     */
    fun atualizar(app: String, api: String, perfisAtivos: Int, enviosSalvos: Int, recebidasHoje: Int) {
        fun s(n: Int, singular: String, plural: String) = IdiomaWca.t(context, if (n == 1) singular else plural)
        perfis.text = perfisAtivos.toString()
        envios.text = enviosSalvos.toString()
        recebidos.text = recebidasHoje.toString()
        rotuloPerfis.text = s(perfisAtivos, "perfil ativo", "perfis ativos")
        rotuloEnvios.text = s(enviosSalvos, "envio salvo", "envios salvos")
        rotuloRecebidos.text = s(recebidasHoje, "recebida hoje", "recebidas hoje")
        rodape.text = IdiomaWca.t(context, "Aplicativo") + " " + app.ifBlank { "—" } +
            "  ·  API " + api.ifBlank { IdiomaWca.t(context, "não instalada") }
    }
}
