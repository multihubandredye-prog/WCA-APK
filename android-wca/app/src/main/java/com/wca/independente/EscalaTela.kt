package com.wca.independente

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.os.Build
import android.util.DisplayMetrics
import android.widget.Button
import kotlin.math.min

/**
 * Faz o aplicativo seguir a mesma lógica do CSS das telas em HTML.
 *
 * Nas telas HTML: `html { font-size: 2vw }` e todo o resto em `rem`. O `vw` é a
 * fração da largura da tela, então mudar a densidade (DPI) do aparelho não muda
 * o tamanho aparente — o layout continua ocupando a mesma parte da tela.
 *
 * No Android, `dp` faz o papel do `rem` e `sp` o da fonte, mas os dois são
 * multiplicados pela densidade do aparelho. Quando a pessoa muda a DPI, a
 * densidade muda e o app inteiro sai do lugar: numa DPI baixa a tela ganha mais
 * dp e tudo encolhe; numa DPI alta acontece o contrário.
 *
 * Três partes, como no CSS:
 *
 *  1. A RAÍZ (`aplicar`, igual ao `font-size` do `html`): recalcula a densidade
 *     a partir da LARGURA da tela, e não do valor que o sistema reporta.
 *  2. Cada medida (`U` / `USp`, igual ao `rem`): converte a medida de referência
 *     multiplicando pela densidade já corrigida.
 *  3. O limite da raiz (`limitar`, igual ao `clamp()`): em tela larga demais o
 *     aumento para, para o app não ficar com tudo gigante e uma faixa só.
 *
 * Cuidados:
 *  1. Medir ANTES de trocar a densidade. Os dp do sistema já vêm divididos pela
 *     densidade atual; reaproveitá-los depois de mudar a densidade mistura duas
 *     réguas diferentes (foi o erro da 1.0.22).
 *  2. Só aplicar com densidades normais (ldpi..xxxhdpi). Em densidades muito
 *     baixas o sistema reduz demais a fonte e o texto sai minúsculo.
 *  3. A referência acompanha a tela (como o `vw`), com dois limites: nunca fica
 *     menor que 360 dp (telefone pequeno usa a tela toda) nem maior que 392 dp
 *     (telefone grande não estoura o layout desenhado).
 */
object EscalaTela {
    /** Menor largura de referência: telefones pequenos usam a tela inteira. */
    const val LARGURA_MINIMA_DP = 360f

    /** Maior largura de referência: acima disso o app não cresce mais. */
    const val LARGURA_MAXIMA_DP = 392f

    /** Só mexe na densidade quando o resultado fica numa faixa sadia do Android. */
    private const val DENSIDADE_MINIMA = DisplayMetrics.DENSITY_LOW        // 120
    private const val DENSIDADE_MAXIMA = DisplayMetrics.DENSITY_XXHIGH * 2 // 960

    /**
     * Largura de referência do aparelho, em dp.
     *
     * Parte da maior entre a largura física e a menor largura útil (360 dp), e para
     * em 392 dp. Sem o teto, um aparelho de 480 dp receberia uma densidade alta
     * demais: os textos e as abas cresceriam todos juntos e a sensação seria de
     * "tudo grande demais" — o print de 1.0.25 mostrou exatamente isso.
     */
    private fun referencia(metricas: DisplayMetrics): Float {
        val larguraDp = metricas.widthPixels / metricas.density
        return min(maxOf(larguraDp, LARGURA_MINIMA_DP), LARGURA_MAXIMA_DP)
    }

    /** Fator aplicado sobre a densidade atual (1 = nada a fazer). */
    fun fator(context: Context): Float {
        val metricas = context.resources.displayMetrics
        if (metricas.widthPixels <= 0 || metricas.density <= 0f) return 1f
        // Medida na densidade ATUAL, antes de qualquer troca (dp = px / densidade).
        val densidadeAlvo = metricas.widthPixels / referencia(metricas)
        val fator = densidadeAlvo / metricas.density
        if (fator.isNaN() || fator.isInfinite() || fator <= 0f) return 1f
        val densidadeFinal = metricas.densityDpi * fator
        if (densidadeFinal < DENSIDADE_MINIMA || densidadeFinal > DENSIDADE_MAXIMA) return 1f
        // Fora de 40% de ajuste não há ganho que justifique o risco de distorcer.
        if (fator !in 0.6f..1.4f) return 1f
        return fator
    }

    /** Contexto com a densidade ajustada (ou o próprio, quando não há ajuste). */
    @SuppressLint("NewApi")
    fun aplicar(base: Context): Context {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1) return base
        val fator = fator(base)
        if (fator == 1f) return base
        val configuracao = Configuration(base.resources.configuration)
        // Só a densidade muda. O fontScale do usuário (acessibilidade) fica como está:
        // as abas medem o próprio texto, então fonte grande não corta mais nada.
        configuracao.densityDpi = (configuracao.densityDpi * fator).toInt()
        return runCatching { base.createConfigurationContext(configuracao) }.getOrDefault(base)
    }

    /** Medida de referência (dp) para pixels, com a densidade já corrigida. */
    fun U(context: Context, dp: Float): Int =
        (dp * context.resources.displayMetrics.density).toInt()

    fun U(context: Context, dp: Int): Int = U(context, dp.toFloat())

    /** Medida de referência (sp) para pixels, sempre acima de 1 px. */
    fun USp(context: Context, sp: Float): Float =
        (sp * context.resources.displayMetrics.scaledDensity).coerceAtLeast(1f)

    /**
     * Distribui as abas e escolhe UM tamanho de fonte para todas.
     *
     * O autosize do Android é binário: cada peça escolhe sozinha o tamanho que
     * couber, então "PERFIS" ficava enorme ao lado de "RECEBIMENTO" pequena, e a
     * peça não cresce junto com a fonte — o texto encostava nas bordas.
     *
     * Aqui a lógica é a do flexbox: mede cada rótulo, acha o maior tamanho em que
     * todos cabem e distribui a largura da fileira na proporção do texto. Todas
     * as abas ficam com a mesma fonte e nenhuma é cortada.
     */
    fun ajustarAbas(faixa: android.widget.LinearLayout, abas: List<Button>) {
        if (abas.isEmpty()) return
        faixa.post {
            val total = faixa.width
            val contexto = faixa.context
            if (total <= 0) return@post
            val margens = abas.sumOf { aba ->
                val lp = aba.layoutParams as? android.widget.LinearLayout.LayoutParams
                ((lp?.leftMargin ?: 0) + (lp?.rightMargin ?: 0))
            }
            val disponivel = total - margens
            if (disponivel <= 0) return@post
            val respiro = U(contexto, 4f) * 2
            val medidor = Paint(abas.first().paint)
            fun texto(aba: Button): String = aba.text.toString()

            var tamanho = USp(contexto, 15f)
            val minimo = USp(contexto, 8f)
            var larguras = IntArray(abas.size)
            while (true) {
                medidor.textSize = tamanho
                larguras = IntArray(abas.size) { i ->
                    medidor.measureText(texto(abas[i])).toInt() + respiro
                }
                if (larguras.sum() <= disponivel || tamanho <= minimo) break
                tamanho -= 0.5f
            }
            // Sobra dividida igualmente: a fileira continua preenchendo o cartão.
            val sobra = (disponivel - larguras.sum()).coerceAtLeast(0)
            val extra = sobra / abas.size
            abas.forEachIndexed { i, aba ->
                val lp = aba.layoutParams as? android.widget.LinearLayout.LayoutParams
                if (lp != null) {
                    lp.width = larguras[i] + extra
                    lp.weight = 0f
                    aba.layoutParams = lp
                }
                aba.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tamanho)
                aba.maxLines = 1
                aba.isSingleLine = true
            }
        }
    }
}
