package com.wca.independente

import android.app.Activity

/**
 * Tamanho das janelas grandes (Caixa postal, Configurações da API, Avaliações).
 *
 * 09/12 (14:10): "essa tela poderia ser mais larga, uns 90% da tela; está muito
 * espremida — e a altura também poderia ser um pouco mais alta".
 *
 * O motivo não era a vontade do layout, era uma régua quebrada. Estas janelas
 * tinham um teto em dp absoluto, do tipo `coerceAtMost(600 * dm.density)`, e a
 * conta usava duas réguas diferentes:
 *
 *  - `dm.density` é a densidade do APlicATIVO, que a `EscalaTela` recalcula pela
 *    largura da tela (o equivalente ao `2vw` das páginas HTML);
 *  - o `setLayout` da janela, porém, é convertido pela densidade do contexto do
 *    `Dialog`, que não é a mesma.
 *
 * Nos aparelhos em que as duas coincidem, o teto passa despercebido. Quando a
 * densidade do aplicativo é menor (aparelho de tela grande), `600 * dm.density`
 * vira uma fração pequena da tela: no print do usuário a janela saiu com 798 px
 * em 1080 — 74% — e a fileira de campos ficou espremida dentro dela.
 *
 * A regra daqui não usa dp nenhum: fração da largura e da altura reais da tela.
 * 90% é 90% em qualquer aparelho, em qualquer densidade.
 */
object TamanhoPainel {

    /** Fração da largura da tela pedida pelo usuário (09/12). */
    const val LARGURA = 0.90f

    /** Caixa postal: a maior, aproveita quase a tela toda. */
    const val ALTURA_MAXIMA = 0.96f

    /** Configurações da API e Avaliações: um pouco menos, para respirar embaixo. */
    const val ALTURA_MEDIA = 0.92f

    /** Pixels [largura, altura] da janela, já em fração da tela do aparelho. */
    fun medir(activity: Activity, altura: Float = ALTURA_MAXIMA): IntArray {
        val tela = activity.resources.displayMetrics
        return intArrayOf(
            (tela.widthPixels * LARGURA).toInt(),
            (tela.heightPixels * altura.coerceIn(0.5f, 0.98f)).toInt(),
        )
    }

    /** Aplica o tamanho à janela (de dentro de um `setOnShowListener`). */
    fun aplicar(activity: Activity, janela: android.view.Window?, altura: Float = ALTURA_MAXIMA) {
        val t = medir(activity, altura)
        janela?.setLayout(t[0], t[1])
    }
}
