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
 * o que o aplicativo JÁ tem guardado (envios salvos, perfis ativos e eventos do
 * histórico) — nenhum contador novo é inventado, então o número nunca mente. As
 * colunas vêm na mesma sequência da fileira TELAS (AtalhosRapidos): envios, perfis,
 * recebimentos — pedido de 12/12, 13:47.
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
    private val chamadas = TextView(context)
    private val rotuloPerfis = TextView(context)
    private val rotuloEnvios = TextView(context)
    private val rotuloRecebidos = TextView(context)
    private val rotuloChamadas = TextView(context)
    /** Quarta coluna (chamadas da caixa postal) + o divisor a esquerda dela. */
    private val cChamadas: LinearLayout
    private val divisorChamadas: View

    /** Uma coluna do resumo: número grande em cima, rótulo pequeno embaixo. */
    private fun coluna(numero: TextView, rotulo: TextView): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        numero.apply {
            text = "—"; Responsivo.tamanho(numero, 20f); setTypeface(null, Typeface.BOLD)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            setTextColor(cor(0xffb5fb2a.toInt())); gravity = Gravity.CENTER
        }
        rotulo.apply {
            Responsivo.tamanho(rotulo, 10.5f); setTextColor(cor(0xffa8bdc1.toInt())); gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
            // Dentro de coluna com peso, o rotulo precisa da largura da coluna:
            // sem isso "recebidas hoje" passava para cima do divisor.
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            Responsivo.quebravel(this, 2)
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
            // O bloco tem TRES numeros (envios, perfis e recebidas, nessa ordem, igual a
            // fileira TELAS de cima): o titulo tem de ser do conjunto, nao de um deles
            // so'. "Recebidas hoje" como titulo fazia parecer que "0 perfis ativos" era um
            // erro de conta (print de 09/12, 13:47).
            text = IdiomaWca.t(context, "Resumo de hoje"); Responsivo.tamanho(this, 11f); letterSpacing = .14f
            setTextColor(cor(0xff8ba7ae.toInt())); setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        })
        val linha = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        // 12/12, 13:47: a fileira TELAS logo acima é Envios · Perfis · Recebimentos.
        // O resumo vinha em outra ordem (perfil ativo primeiro), e o olho do usuario
        // lia a linha de baixo com a sequência de cima na cabeça — parecia que os
        // numeros estavam trocados de coluna. As colunas seguem agora a MESMA
        // sequência dos lancadores; só a ordem visual muda, a conta de cada numero
        // continua a mesma (ver atualizar + MainActivity.atualizarResumoApp).
        val cEnvios = coluna(envios, rotuloEnvios)
        val cPerfis = coluna(perfis, rotuloPerfis)
        val cRecebidos = coluna(recebidos, rotuloRecebidos)
        linha.addView(cEnvios, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        linha.addView(divisor())
        linha.addView(cPerfis, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        linha.addView(divisor())
        linha.addView(cRecebidos, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        // "Chamadas recebidas" so' aparece com a caixa postal ativa (pedido de
        // 21/12): e' a contagem de chamadas de HOJE no log que a propria tela da
        // caixa postal mostra. Sem caixa postal a coluna some, junto com o
        // divisor, para nao' sobrar buraco entre as outras.
        divisorChamadas = divisor()
        cChamadas = coluna(chamadas, rotuloChamadas)
        linha.addView(divisorChamadas)
        linha.addView(cChamadas, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        divisorChamadas.visibility = GONE
        cChamadas.visibility = GONE
        addView(linha)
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
     *
     * [perfisAtivos] vem do INTERRUPTOR de cada perfil (ver MainActivity). Perfil
     * sem o campo `ativo` NAO conta: o número tem de bater com a lista.
     */
    /**
     * [chamadasHoje] = chamadas de hoje no log da caixa postal, ou null quando a
     * caixa postal nao' esta' ativa (ai a coluna fica escondida).
     */
    fun atualizar(perfisAtivos: Int, enviosSalvos: Int, recebidasHoje: Int, chamadasHoje: Int? = null) {
        fun s(n: Int, singular: String, plural: String) = IdiomaWca.t(context, if (n == 1) singular else plural)
        perfis.text = perfisAtivos.toString()
        envios.text = enviosSalvos.toString()
        recebidos.text = recebidasHoje.toString()
        rotuloPerfis.text = s(perfisAtivos, "perfil ativo", "perfis ativos")
        rotuloEnvios.text = s(enviosSalvos, "envio salvo", "envios salvos")
        rotuloRecebidos.text = s(recebidasHoje, "recebida hoje", "recebidas hoje")
        val mostrarChamadas = chamadasHoje != null
        cChamadas.visibility = if (mostrarChamadas) VISIBLE else GONE
        divisorChamadas.visibility = if (mostrarChamadas) VISIBLE else GONE
        if (chamadasHoje != null) {
            chamadas.text = chamadasHoje.toString()
            rotuloChamadas.text = s(chamadasHoje, "chamada recebida", "chamadas recebidas")
        }
        // "Aplicativo X · API Y" saiu daqui: virou a linha de versao do titulo do
        // cartao (print de 09/12: parecia que a linha pertencia aos lancadores).
    }
}
