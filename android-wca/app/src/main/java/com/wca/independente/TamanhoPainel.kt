package com.wca.independente

import android.app.Activity

/**
 * Tamanho das janelas grandes (Caixa postal, Configurações da API, Avaliações).
 *
 * ## A regra hoje (09/12, 15:00)
 *
 * O usuário mandou a tela de Configurações da API inteira e pediu a Caixa postal
 * "exatamente como o tamanho dessa". As três janelas grandes têm, portanto, o
 * MESMO tamanho: 96% da largura e 92% da altura da tela. Medido no print dele:
 *
 *   - moldura de Configurações da API: x 25..1054 (1030 px visíveis) e
 *     y 199..2324 (2126 px) — casa com 96% × 0,92 da área útil;
 *   - a Caixa postal estava em 90% × 96%: mais estreita E mais alta que a tela
 *     que ela abre por cima, e esse encaixe torto é o que se percebia.
 *
 * ## Por que a janela é fração, e não dp
 *
 * Fração é fração em qualquer aparelho e em qualquer densidade. O teto em dp
 * (`LARGURA_MAXIMA_DP`) continua aqui só como resguardo de tablet, onde 96% da
 * largura seria uma janela desproporcional; ele é medido na mesma régua que a
 * página usa (1 px CSS = 1 dp), então no telefone não encosta: 96% de 1080 =
 * 1037 px, o teto dá 600 × 1,857 = 1114 px.
 *
 * ## O que a 1.1.42 errou (e por que a moldura é `max-width:100%`)
 *
 * Ela mudou só a janela. O print das 14:35 mostrou a caixa visível em x 140..939
 * = 800 px, IGUAL ao print anterior, enquanto a janela de Configurações da API
 * atrás passava de 1037 px para 966 px — a janela mexeu, a moldura não. O teto
 * estava no CSS: `.frame{max-width:65.277778rem}` com
 * `html{font-size:clamp(5.2px,1.5vw,6.6px)}`. Com a janela em 523 px CSS,
 * `1.5vw` daria 7,85 px, o clamp trava em 6,6 px, e a moldura mede
 * 65,277778 × 6,6 = 430,8 px CSS × 1,857 = 800 px. Bate com o pixel medido.
 *
 * Enquanto o teto da moldura está em `rem`, ele só é proporcional enquanto o
 * `1.5vw` cabe no clamp; em janela larga (ou density baixa) o `rem` vira régua
 * fixa e a moldura para de acompanhar a janela. Por isso `.frame`/`.border` das
 * páginas grandes usam `max-width:100%`: quem decide a largura é a janela.
 */
object TamanhoPainel {

    /** Largura comum às três janelas (96% — a de Configurações da API). */
    const val LARGURA = 0.96f

    /** Altura comum às três janelas (92%). */
    const val ALTURA = 0.92f

    /** Teto da largura, em dp (px CSS). Só encosta em tablet. */
    const val LARGURA_MAXIMA_DP = 600f

    /** Pixels [largura, altura] da janela. */
    fun medir(activity: Activity, largura: Float = LARGURA, altura: Float = ALTURA): IntArray {
        val tela = activity.resources.displayMetrics
        val fracao = tela.widthPixels * largura.coerceIn(0.5f, 0.98f)
        val teto = LARGURA_MAXIMA_DP * tela.density
        return intArrayOf(
            minOf(fracao, teto).toInt(),
            (tela.heightPixels * altura.coerceIn(0.5f, 0.98f)).toInt(),
        )
    }

    /** Aplica o tamanho à janela (de dentro de um `setOnShowListener`). */
    fun aplicar(activity: Activity, janela: android.view.Window?) {
        val t = medir(activity)
        janela?.setLayout(t[0], t[1])
    }
}
