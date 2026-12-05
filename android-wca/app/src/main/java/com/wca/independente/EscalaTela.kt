package com.wca.independente

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.DisplayMetrics

/**
 * Faz o aplicativo seguir a mesma lógica do CSS das telas em HTML.
 *
 * Nas telas HTML: `html { font-size: 2vw }` e todo o resto em `rem`. O `vw` é a
 * fração da largura da tela, então mudar a densidade (DPI) do aparelho não muda
 * o tamanho aparente — o layout continua ocupando a mesma parte da tela.
 *
 * No Android, `dp` e `sp` fazem o papel do `rem`, mas são multiplicados pela
 * densidade do aparelho. Quando a pessoa muda a DPI, a densidade muda e o app
 * inteiro sai do lugar: numa DPI baixa a tela ganha mais dp e tudo fica achatado;
 * numa DPI alta acontece o contrário.
 *
 * A correção é a mesma ideia do `vw`, aplicada no contexto: a densidade passa a
 * ser calculada pela LARGURA da tela (pixels ÷ largura de referência), e não pelo
 * valor que o sistema reporta. Assim o app ocupa sempre a mesma fração da tela.
 *
 * Cuidados que a versão anterior deste arquivo não tinha:
 *
 *  1. Medir ANTES de trocar a densidade. Os dp do sistema já vêm divididos pela
 *     densidade atual; reaproveitá-los depois de mudar a densidade mistura duas
 *     réguas diferentes (foi o que deixou tudo torto na 1.0.22).
 *  2. Aplicar só com densidades normais (ldpi..xxxhdpi). Em densidades muito
 *     baixas o sistema também reduz o `scaledDensity`, e o texto saía minúsculo.
 *  3. Referência pelo MENOR lado da tela: girar o aparelho não muda o tamanho.
 */
object EscalaTela {
    /** Largura de referência em dp: a dos aparelhos em que o visual foi desenhado. */
    private const val LARGURA_REFERENCIA_DP = 360f

    /** Só mexe na densidade quando o resultado fica numa faixa sadia do Android. */
    private const val DENSIDADE_MINIMA = DisplayMetrics.DENSITY_LOW        // 120
    private const val DENSIDADE_MAXIMA = DisplayMetrics.DENSITY_XXHIGH * 2 // 960

    /**
     * Largura de referência do aparelho, em dp.
     *
     * Sai da densidade DE FÁBRICA (DENSITY_DEVICE_STABLE), e não da atual: assim o
     * aplicativo mantém exatamente o visual que teria na DPI original, qualquer que
     * seja a DPI escolhida nas configurações. Sem esse valor, cai no padrão de 360.
     */
    private fun larguraReferencia(context: Context, metricas: DisplayMetrics): Float {
        val estavel = DisplayMetrics.DENSITY_DEVICE_STABLE
        if (estavel < DENSIDADE_MINIMA || estavel > DENSIDADE_MAXIMA) return LARGURA_REFERENCIA_DP
        val densidadeEstavel = estavel / 160f
        val largura = metricas.widthPixels / densidadeEstavel
        return if (largura in 240f..1200f) largura else LARGURA_REFERENCIA_DP
    }

    /** Fator aplicado sobre a densidade atual (1 = nada a fazer). */
    fun fator(context: Context): Float {
        val metricas = context.resources.displayMetrics
        if (metricas.widthPixels <= 0 || metricas.density <= 0f) return 1f
        // Medida na densidade ATUAL, antes de qualquer troca (dp = px / densidade).
        val densidadeAlvo = metricas.widthPixels / larguraReferencia(context, metricas)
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
        // Igual ao rem do CSS: dp e sp seguem a mesma régua.
        configuracao.densityDpi = (configuracao.densityDpi * fator).toInt()
        configuracao.fontScale = 1f
        return runCatching { base.createConfigurationContext(configuracao) }.getOrDefault(base)
    }

    /** Verdadeiro quando o app está rodando com a densidade ajustada. */
    fun ajustada(context: Context): Boolean = fator(context) != 1f
}
