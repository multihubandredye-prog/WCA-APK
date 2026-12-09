package com.wca.independente

import android.app.Activity

/**
 * Tamanho das janelas grandes (Caixa postal, Configurações da API, Avaliações).
 *
 * 09/12 (14:10): "essa tela poderia ser mais larga, uns 90% da tela; está muito
 * espremida — e a altura também poderia ser um pouco mais alta".
 *
 * ## O que a 1.1.42 errou
 *
 * Ela mudou só a JANELA, e o print das 14:35 mostrou por que nada mudou na tela:
 * a janela de Configurações da API atrás passou de 1037 px (96%) para 966 px
 * (89%), mas a Caixa postal continuou medindo exatamente x 140..939 = 800 px.
 * Quem segurava a caixa era o CSS da própria página, não o Kotlin:
 *
 *   `.frame{max-width:65.277778rem}` + `html{font-size:clamp(5.2px,1.5vw,6.6px)}`
 *
 * Com a janela em 972 px e a density do aplicativo em ~1,857, a janela tem
 * 523 px CSS; `1.5vw` daria 7,85 px, mas o TETO do clamp trava em 6,6 px. A
 * moldura então mede 65,277778 × 6,6 = 430,8 px CSS × 1,857 = **800 px** — casa
 * a casa com a régua do print. Enquanto o teto da moldura está em `rem`, ele só
 * é proporcional enquanto o `1.5vw` cabe no clamp; em janela larga (ou density
 * baixa) o `rem` vira régua fixa e a moldura para de acompanhar a janela.
 *
 * A nota da 1.1.42 falava de "duas réguas" na conta de dp. Não é isso: a medida
 * bateu na mesma régua (`dm.density` = o fator px→tela do WebView). O erro foi
 * mexer no lado errado da fronteira.
 *
 * ## Como ficou
 *
 *  - a moldura (`max-width:100%`) segue a janela sempre;
 *  - a janela é FRAÇÃO da tela — 90% é 90% em qualquer aparelho;
 *  - o resguardo para tablet voltou para o Kotlin, em dp, na mesma régua que a
 *    página usa: `LARGURA_MAXIMA_DP`. No telefone ele não encosta (a fração
 *    ganha), em tela larga é ele que segura.
 */
object TamanhoPainel {

    /** Caixa postal: os 90% pedidos em 09/12. */
    const val LARGURA = 0.90f

    /** Configurações da API e Avaliações: já eram quase a tela toda antes. */
    const val LARGURA_AMPLA = 0.96f

    /** Teto da largura, em dp (px CSS). Só encosta em tablet. */
    const val LARGURA_MAXIMA_DP = 560f

    /** Caixa postal: a maior, aproveita quase a tela toda. */
    const val ALTURA_MAXIMA = 0.96f

    /** Configurações da API e Avaliações: um pouco menos, para respirar embaixo. */
    const val ALTURA_MEDIA = 0.92f

    /** Pixels [largura, altura] da janela. */
    fun medir(activity: Activity, largura: Float = LARGURA, altura: Float = ALTURA_MAXIMA): IntArray {
        val tela = activity.resources.displayMetrics
        val fracao = tela.widthPixels * largura.coerceIn(0.5f, 0.98f)
        val teto = LARGURA_MAXIMA_DP * tela.density
        return intArrayOf(
            minOf(fracao, teto).toInt(),
            (tela.heightPixels * altura.coerceIn(0.5f, 0.98f)).toInt(),
        )
    }

    /** Aplica o tamanho à janela (de dentro de um `setOnShowListener`). */
    fun aplicar(
        activity: Activity,
        janela: android.view.Window?,
        largura: Float = LARGURA,
        altura: Float = ALTURA_MAXIMA,
    ) {
        val t = medir(activity, largura, altura)
        janela?.setLayout(t[0], t[1])
    }
}
