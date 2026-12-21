package com.wca.independente

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView

/**
 * Evita texto cortado ou sobreposto em qualquer tela.
 *
 * A lógica do CSS: um título que não cabe ganha uma linha a mais (nunca fica por
 * baixo do vizinho) e um botão reduz a fonte até o rótulo caber (em vez de cortar
 * ou vazar para os lados). É o equivalente a `flex-wrap` + `font-size` com limite.
 *
 * Roda de uma vez, depois que a tela mediu: nada de escuta permanente, então não
 * muda nada no desenho normal do aplicativo.
 */
object AjusteTexto {
    /** Títulos de seção que quebram em duas linhas quando a tela é estreita. */
    private val titulosDeSecao = setOf(
        "PERMISSÕES NECESSÁRIAS", "ARMAZENAMENTO PRIVADO", "INFORMAÇÕES DO APARELHO"
    )

    fun aplicar(raiz: View) {
        if (raiz.width <= 0) {
            raiz.post { aplicar(raiz) }
            return
        }
        ajustarBotoes(raiz)
        ajustarTitulos(raiz)
    }

    /** Botões: reduz a fonte até o rótulo caber na largura disponível. */
    private fun ajustarBotoes(raiz: View) {
        val larguraLista = ArrayList<Pair<Button, Int>>()
        coletarBotoes(raiz, larguraLista)
        for ((botao, _) in larguraLista) {
            val disponivel = (botao.width - botao.paddingLeft - botao.paddingRight).coerceAtLeast(1)
            val texto = botao.text?.toString().orEmpty()
            if (texto.isEmpty()) continue
            var tamanho = botao.textSize
            // Piso em PX a partir da densidade (21/12): em sp o piso tambem
            // crescia com a fonte do aparelho e o texto nunca encolhia o bastante.
            val minimo = 9.5f * botao.resources.displayMetrics.density
            val medidor = android.graphics.Paint(botao.paint)
            while (tamanho > minimo) {
                medidor.textSize = tamanho
                if (medidor.measureText(texto) <= disponivel) break
                tamanho -= 0.5f
            }
            if (tamanho < botao.textSize) botao.setTextSize(TypedValue.COMPLEX_UNIT_PX, tamanho)
        }
    }

    private fun coletarBotoes(v: View, saida: MutableList<Pair<Button, Int>>) {
        if (v is Button) { saida.add(v to v.width); return }
        if (v is ViewGroup) for (i in 0 until v.childCount) coletarBotoes(v.getChildAt(i), saida)
    }

    /**
     * Títulos de seção: quando o texto não cabe em uma linha, vira duas.
     *
     * Hoje "PERMISSÕES NECESSÁRIAS" é desenhado em 18sp numa largura de 320dp: o
     * texto simplesmente transborda para cima da assinatura do aplicativo. Com a
     * quebra ele ocupa o espaço que precisa e empurra o resto da tela para baixo.
     */
    private fun ajustarTitulos(raiz: View) {
        fun visitar(v: View) {
            if (v is TextView && v is Button == false) {
                val texto = v.text?.toString().orEmpty()
                if (titulosDeSecao.any { texto.equals(IdiomaWca.t(v.context, it), ignoreCase = true) }) {
                    v.maxLines = 2
                    v.isSingleLine = false
                    v.ellipsize = null
                    v.includeFontPadding = false
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) visitar(v.getChildAt(i))
        }
        visitar(raiz)
    }
}
