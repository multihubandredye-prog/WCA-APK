package com.wca.independente

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.DisplayMetrics
import android.util.TypedValue

/**
 * Mantém o aplicativo com o mesmo tamanho relativo quando a densidade (DPI) do
 * aparelho é mudada nas configurações do Android.
 *
 * O problema: as medidas nativas usam a densidade do aparelho. Ao baixar a DPI,
 * a densidade cai, "dp" encolhe e a tela ganha MAIS dp de largura — o resultado é
 * que nada acompanha a tela: as abas ficam do mesmo tamanho em pixels e o texto
 * passa a estourar as bordas (o "RECEBIMENTO" cortado).
 *
 * A correção é a mesma ideia do "2vw" das telas em HTML: medir pela LARGURA da
 * tela, não pela densidade. Cada dp de referência vale a largura dividida por
 * uma referência fixa — assim o app ocupa a mesma fração da tela em qualquer DPI.
 * A fonte também é ajustada pelo mesmo fator, mantendo a proporção do texto.
 *
 * Aplicado no attachBaseContext do MainActivity, vale para todas as telas e
 * janelas que usam este contexto.
 */
object EscalaTela {
    /** Largura de referência, em dp: a dos aparelhos em que o visual foi desenhado. */
    private const val LARGURA_REFERENCIA_DP = 360f

    /** Faixa de segurança: evita exagero em telas muito largas ou muito estreitas. */
    private const val MINIMO = 0.85f
    private const val MAXIMO = 2f

    /**
     * Fator a aplicar na densidade (1 = DPI padrão do aparelho).
     *
     * Usa o lado MENOR da tela: girar o aparelho não pode mudar o tamanho do app.
     */
    fun fator(context: Context): Float {
        val c = context.resources.configuration
        val lado = minOf(c.screenWidthDp, c.screenHeightDp)
        if (lado <= 0) return 1f
        return (lado / LARGURA_REFERENCIA_DP).coerceIn(MINIMO, MAXIMO)
    }

    /** Devolve um contexto já ajustado (ou o próprio, quando não há o que ajustar). */
    fun aplicar(base: Context): Context {
        val f = fator(base)
        if (f == 1f) return base
        val configuracao = Configuration(base.resources.configuration)
        configuracao.densityDpi = (configuracao.densityDpi * f).toInt().coerceIn(120, 640)
        return base.createConfigurationContext(configuracao)
    }

    /** Compacta a conta usada em cada tela: valor em dp -> pixels na tela. */
    fun px(context: Context, dp: Float): Float = dp * context.resources.displayMetrics.density

    /** Esp em pixels de texto, com a mesma referencia (não depende do ajuste de fonte). */
    fun sp(context: Context, sp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics
    )

    val suporta: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
}

/** Atalho usado dentro das telas: converte dp para pixels já na escala corrigida. */
fun Context.dp(v: Float): Float = EscalaTela.px(this, v)
