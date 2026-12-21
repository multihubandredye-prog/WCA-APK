package com.wca.independente

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Aviso de atualização na própria aba INSTALAÇÃO.
 *
 * A notificação só aparece uma vez por versão e some quando o usuário a dispensa;
 * até agora, quem não tocasse nela nunca mais via o aviso. Este cartão fica na
 * tela principal, encostado no estado da instalação, e reflete o mesmo estado
 * guardado pela verificação horária (sem consultar a rede de novo).
 *
 * Quando há versão nova sem nada instalado (primeira instalação), a API também
 * precisa dos binários: o cartão mostra as duas linhas e o botão instala.
 */
class CartaoAtualizacao(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).toInt()
    /** Desenho ja' com o tema: o cartao de atualizacao nao pode voltar ao verde do projeto. */
    private fun shape(color: Int, stroke: Int, radius: Int) = TemaWca.pintarDesenho(context, GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat(); setColor(color); setStroke(dp(1).coerceAtLeast(1), stroke)
    })
    /** Cor do projeto passada para o tema escolhido. */
    private fun t(cor: Int) = TemaWca.adaptar(context, cor, true)

    private val titulo: TextView
    private val detalhe: TextView
    private val appLinha: TextView
    private val apiLinha: TextView
    private val acao: Button
    private var aoTocar: (() -> Unit)? = null

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = TemaWca.pintarDesenho(context, GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xff2b2a10.toInt(), 0xff141a0d.toInt())).apply {
            cornerRadius = dp(18).toFloat(); setStroke(dp(1).coerceAtLeast(1), 0xff8aa42c.toInt())
        })
        val cabecalho = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // Sem simbolo grafico: o projeto nao usa emoji nem seta nos textos de tela.
        val marca = TextView(context).apply {
            text = "WCA"; Responsivo.tamanho(this, 11f); gravity = Gravity.CENTER; setTypeface(null, Typeface.BOLD)
            setTextColor(t(0xff0d1a0b.toInt()))
            background = shape(0xffb5fb2a.toInt(), 0xffb5fb2a.toInt(), 12)
        }
        cabecalho.addView(marca, LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(12) })
        titulo = TextView(context).apply {
            text = IdiomaWca.t(context, "NOVA ATUALIZAÇÃO DISPONÍVEL")
            Responsivo.tamanho(this, 13f); letterSpacing = .05f; setTypeface(null, Typeface.BOLD)
            setTextColor(t(0xffd9ff7a.toInt()))
        }
        cabecalho.addView(titulo, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(cabecalho, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        detalhe = TextView(context).apply {
            Responsivo.tamanho(this, 12f); setTextColor(t(0xff9fb08a.toInt())); setPadding(0, dp(8), 0, dp(2))
        }
        addView(detalhe, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        appLinha = linha()
        apiLinha = linha()

        acao = Button(context).apply {
            Responsivo.tamanho(this, 13f); isAllCaps = false
            background = shape(0xffb5fb2a.toInt(), 0xffb5fb2a.toInt(), 14)
            setTextColor(t(0xff102516.toInt()))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { aoTocar?.invoke() }
        }
        addView(acao, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
    }

    /** Linha "Aplicativo 1.0.44 → 1.0.45"; fica oculta quando aquele item não mudou. */
    private fun linha(): TextView = TextView(context).apply {
        Responsivo.tamanho(this, 13f); setTypeface(null, Typeface.BOLD); setTextColor(t(0xffeaf7d4.toInt()))
        setPadding(0, dp(4), 0, 0)
        addView(this, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /**
     * @param appNova versão nova do aplicativo ("" quando já está em dia)
     * @param apiNova versão nova da API ("" quando já está em dia)
     * @param appAtual versão instalada do aplicativo
     * @param apiAtual versão preparada da API
     */
    fun atualizar(appNova: String, apiNova: String, appAtual: String, apiAtual: String, apiPreparada: Boolean, aoTocar: () -> Unit) {
        this.aoTocar = aoTocar
        visibility = View.VISIBLE
        // Segunda barreira: versao igual a instalada nunca e novidade. Isso aconteceu
        // na pratica -- o cartao chegou a mostrar "1.0.45 -> 1.0.45" depois de instalar.
        val temApp = appNova.isNotBlank() && !mesmaVersao(appNova, appAtual)
        val temApi = apiNova.isNotBlank() && !mesmaVersao(apiNova, apiAtual)
        if (!temApp && !temApi) { ocultar(); return }
        appLinha.visibility = if (temApp) View.VISIBLE else View.GONE
        apiLinha.visibility = if (temApi) View.VISIBLE else View.GONE
        if (temApp) appLinha.text = "Aplicativo ${appAtual.ifBlank { "—" }} → $appNova"
        if (temApi) apiLinha.text = "API ${apiAtual.ifBlank { "não instalada" }} → $apiNova"
        detalhe.text = when {
            temApp && temApi -> IdiomaWca.t(context, "Aplicativo e API. Toque para baixar e instalar.")
            temApp -> IdiomaWca.t(context, "Toque para baixar e instalar a versão nova.")
            else -> IdiomaWca.t(context, "Só a API mudou. Toque para atualizar — as sessões continuam.")
        }
        acao.text = if (!temApp && !apiPreparada)
            IdiomaWca.t(context, "INSTALAR API")
        else IdiomaWca.t(context, "VER DETALHES E ATUALIZAR")
    }

    private fun mesmaVersao(a: String, b: String): Boolean {
        fun partes(v: String) = v.trim().removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val x = partes(a); val y = partes(b)
        if (x.isEmpty() || y.isEmpty()) return a.trim() == b.trim()
        return (0 until maxOf(x.size, y.size)).all { i -> x.getOrElse(i) { 0 } == y.getOrElse(i) { 0 } }
    }

    fun ocultar() { visibility = View.GONE }
}
