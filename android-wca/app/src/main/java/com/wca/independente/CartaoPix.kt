package com.wca.independente

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Cartão de pagamento Pix (16/12). O pedido é registrado e o usuário paga por
 * Pix, mas não existia lugar nenhum com a chave para copiar. O desenho segue o
 * cartão de Pix do WhatsApp que o usuário trouxe de referência: ícone do Pix,
 * nome do titular, celular e a barra "Copiar chave Pix".
 *
 * A chave vem de [ChavePix] (servidor primeiro, cache depois, reserva de fábrica
 * só no primeiro uso). Sem chave confiável o cartão mostra o aviso honesto -- a
 * regra é nunca inventar nem insistir em chave que pode estar velha.
 */
class CartaoPix(private val activity: Activity) {
    private val d = activity.resources.displayMetrics.density
    private val nome = TextView(activity).apply {
        Responsivo.tamanho(this, 13f); setTypeface(null, Typeface.BOLD); setTextColor(0xffe8f0e6.toInt())
    }
    private val linha = TextView(activity).apply {
        Responsivo.tamanho(this, 12f); setTextColor(0xffd0ded2.toInt())
    }
    private val aviso = TextView(activity).apply {
        Responsivo.tamanho(this, 12f); setTextColor(0xffffb4b4.toInt()); visibility = View.GONE
    }
    private val botao = TextView(activity).apply {
        text = IdiomaWca.t(activity, "Copiar chave Pix"); Responsivo.tamanho(this, 12f)
        gravity = Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xffc9f56d.toInt())
        setPadding(0, (11 * d).toInt(), 0, (11 * d).toInt())
        background = GradientDrawable().apply {
            cornerRadius = 10 * d; setColor(0xff102a29.toInt())
            setStroke((1 * d).toInt().coerceAtLeast(1), 0xff4c7455.toInt())
        }
    }
    // 1.1.48: a espera do retorno fica SO' aqui, na parte manual de copiar a
    // chave (pedido de 17/12 18:55) -- nunca junto do copia-e-colla.
    private val nota = TextView(activity).apply {
        text = IdiomaWca.t(activity, "Aguarde o retorno do desenvolvedor.")
        Responsivo.tamanho(this, 11f); setTextColor(0xffd0ded2.toInt()); gravity = Gravity.CENTER
    }
    private var atual: ChavePix.Dados? = null

    val view = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding((11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt())
        background = GradientDrawable().apply {
            cornerRadius = 10 * d; setColor(0xff12312e.toInt())
            setStroke((1 * d).toInt().coerceAtLeast(1), 0xff4c7455.toInt())
        }
        // Cabeçalho: ícone do Pix em círculo branco + nome do titular e a chave.
        val topo = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topo.addView(iconePix(), LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()).apply { marginEnd = (10 * d).toInt() })
        val textos = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        textos.addView(TextView(activity).apply {
            text = IdiomaWca.t(activity, "Ou pague com a chave Pix"); Responsivo.tamanho(this, 10f); setTextColor(0xffe9d35e.toInt())
        })
        textos.addView(nome)
        textos.addView(linha)
        topo.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(topo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(aviso, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        addView(botao, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (10 * d).toInt() })
        addView(nota, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (6 * d).toInt() })
    }

    init {
        botao.setOnClickListener { atual?.let { ChavePix.copiar(activity, it) } }
    }

    /** Círculo branco com o losango do Pix (mesma leitura do cartão de referência). */
    private fun iconePix(): View {
        val circulo = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xfffafafa.toInt()) }
        }
        circulo.addView(ImageView(activity).apply { setImageResource(R.drawable.ic_pix_wca) }, LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()))
        return circulo
    }

    /**
     * Carrega a chave (rede em segundo plano) e desenha o resultado. Chamado a
     * cada vez que o cartão do pedido aparece: é o momento do pagamento.
     */
    fun carregar() {
        val imediato = ChavePix.paraExibirAgora(activity)
        desenhar(imediato)
        ChavePix.buscar(activity) { dados ->
            activity.runOnUiThread { if (!activity.isDestroyed) desenhar(dados) }
        }
    }

    private fun desenhar(dados: ChavePix.Dados?) {
        atual = dados
        if (dados == null) {
            aviso.text = IdiomaWca.t(activity, "Não foi possível obter a chave Pix agora. Fale com o suporte.")
            aviso.visibility = View.VISIBLE
            nome.visibility = View.GONE; linha.visibility = View.GONE; botao.visibility = View.GONE; nota.visibility = View.GONE
            return
        }
        aviso.visibility = View.GONE
        nome.visibility = View.VISIBLE; linha.visibility = View.VISIBLE; botao.visibility = View.VISIBLE; nota.visibility = View.VISIBLE
        nome.text = dados.titular.ifBlank { "Andredye Oliveira Melo" }
        linha.text = if (dados.tipo == "telefone" || dados.tipo.isBlank())
            IdiomaWca.t(activity, "Celular") + ": " + ChavePix.formatar(dados)
        else ChavePix.formatar(dados)
    }
}
