package com.wca.independente

import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Responsividade dos textos NATIVOS (os que nao estao dentro dos HTML).
 *
 * O teste `test_responsividade.py` so olhava os HTML: `WebViewEscala.textZoom = 100`
 * e o `clamp()` do CSS. Ficava de fora justamente o que o print do Redmi Note 8
 * (dpi 460, 11/12/2026) mostrou quebrado: a linha "Válido até 12/12/2026 ·
 * 2 dias restantes" do cartao Premium. Ela era um LinearLayout HORIZONTAL com
 * dois TextView de largura "wrap" e sem quebra — em tela de 375dp com a fonte do
 * sistema ampliada (ou em idioma mais longo, fr/ru) a linha passa da largura
 * disponivel e o final desaparece debaixo da engrenagem de Ajustes, que e' opaca
 * e flutua no canto superior direito do `overlay`.
 *
 * As regras deste arquivo, na ordem em que resolvem:
 *   1. texto nativo recebe a LARGURA DO BLOCO e quebra — nunca a sua propria;
 *   2. antes de cortar, o corpo ENCOLHE ate' o minimo legivel (auto-size);
 *   3. as linhas do cabecalho RESERVAM a coluna do botao flutuante;
 *   4. se nada bastar, reticencias — corte visivel e intencional e' melhor que
 *      texto debaixo de botao.
 */
object Responsivo {
    /**
     * O lugar da engrenagem de Ajustes: 48dp de caixa + 16dp de margem no fim da
     * tela (`MainActivity`, `configParams`). Qualquer linha que chegue ate' ali
     * perde o final.
     */
    const val COLUNA_DO_MENU_DP = 64

    /** Largura total do bloco, texto centralizado e quebra em ate' [maxLinhas]. */
    fun emPilha(tv: TextView, maxLinhas: Int = 2) {
        tv.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        quebravel(tv, maxLinhas)
    }

    /**
     * Quebra em ate' [maxLinhas] linhas, com reticencias no fim.
     * `setHorizontallyScrolling(false)` desfaz o "uma linha so'" que o TextView
     * assume quando recebe largura irrestrita.
     */
    fun quebravel(tv: TextView, maxLinhas: Int = 2) {
        tv.maxLines = maxLinhas
        tv.setHorizontallyScrolling(false)
        tv.ellipsize = TextUtils.TruncateAt.END
    }

    /**
     * Define o tamanho de um texto nativo SEM obedecer a "fonte do sistema".
     *
     * No Redmi Note 8 do print a MIUI vem de fabrica acima de 100% e cada texto
     * nativo vinha ~13% maior que o projeto previu; as telas em HTML nao passam
     * por isso, porque `WebViewEscala` fixa `textZoom = 100` e o CSS mede em
     * `rem` a partir do clamp() da raiz — e' o motivo de a janela de
     * atualizacao sair com o MESMO tamanho em qualquer aparelho. Mesma politica
     * aqui: pixels a partir de `density`, nunca de `scaledDensity`.
     *
     * IMPORTANTE — e' o erro da 1.1.54, o print das 01:18, a "bagaceira":
     * `textSize =` e `setTextSize(valor)` medem em SP, nao em px. Quem tem px
     * em maos precisa chamar `setTextSize(COMPLEX_UNIT_PX, valor)`; jogar o
     * numero na propriedade multiplica de novo pela fonte do sistema e a letra
     * sai ~3x maior. Por isso nao existe mais um `sp()` que devolve numero para
     * voce colocar em `textSize =`: este metodo e' o unico caminho e ja usa a
     * unidade certa. [valorSp] e' o sp do projeto, intocado.
     */
    fun tamanho(tv: TextView, valorSp: Float) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, valorSp * tv.resources.displayMetrics.density)
    }

    /**
     * Encolhe a fonte entre [minimoSp] e o tamanho atual para caber no espaco —
     * o mesmo recurso que os dois titulos do cartao ja usavam na MainActivity,
     * que la' ainda reserva 56dp para o botao do menu. Trabalha em px porque o
     * texto nativo agora e' medido assim ([tamanho]).
     */
    fun autoReduz(tv: TextView, minimoSp: Float = 10f) {
        val densidade = tv.resources.displayMetrics.density
        val maximo = tv.textSize.toInt()
        val minimo = (minimoSp * densidade).toInt()
        if (maximo <= minimo) return
        runCatching {
            tv.setAutoSizeTextTypeUniformWithConfiguration(
                minimo, maximo.coerceAtLeast(minimo + 1), 1, TypedValue.COMPLEX_UNIT_PX
            )
        }
    }

    /**
     * Reserva as laterais para a engrenagem: padding SIMETRICO, para o texto
     * continuar centralizado e apenas terminar antes da coluna do botao. Somar
     * (e' o respiro do proprio bloco que cresce, nao substituir) mantem o que ja
     * existia.
     */
    fun reservarMenu(v: View, dp: (Int) -> Int) {
        val folga = dp(COLUNA_DO_MENU_DP)
        v.setPadding(v.paddingLeft + folga, v.paddingTop, v.paddingRight + folga, v.paddingBottom)
    }
}
