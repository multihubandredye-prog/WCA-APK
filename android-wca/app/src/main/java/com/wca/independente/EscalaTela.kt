package com.wca.independente

import android.annotation.SuppressLint
import android.app.Activity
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
    private fun referencia(larguraDp: Float): Float =
        // 21/12 noite: saiu o `* ESCALA_TEXTO` (0,85). A intenção de 1.1.98 era
        // deixar a fonte 15% MENOR ("estava grande demais"), mas a constante
        // entrou no DIVISOR da conta (larguraPx / referencia) e ampliava tudo
        // ~18% -- o Redmi do print desenhava a 539 dpi sobre os 440 do sistema,
        // tudo 22,5% maior que os demais apps ("a escala esta' muito esquisita",
        // com tudo em padrao). Sem ela o app segue a DPI do sistema -- mais os
        // 4% do "Tamanho da interface" em 100% (ESCALA_PADRAO 1,04 = pedido do
        // usuario), como qualquer aplicativo. As telas HTML nunca usaram esta
        // constante (medem por vw/rem e textZoom).
        min(maxOf(larguraDp, LARGURA_MINIMA_DP), LARGURA_MAXIMA_DP)

    /** Padrão REAL do tamanho da interface: 1,04. A tela mostra 100% — o número
     *  exibido anda sempre 4 pontos abaixo do real (pedido de 21/12: "o padrão
     *  vai ser 104 só que vai simulando o de 100"), em passos de 5 em 5. */
    const val ESCALA_PADRAO = 1.04f
    /** Escolha do usuário (Configurações "Tamanho da interface"): 0,8 a 1,4. */
    const val ESCALA_USUARIO_MIN = 0.8f
    const val ESCALA_USUARIO_MAX = 1.4f
    private const val PREF_ESCALA = "escala_tela"
    private const val CHAVE_ESCALA = "usuario"
    private const val CHAVE_DPI_BASE = "dpi_base"

    /**
     * A densidade CRUA do aparelho, guardada na primeira leitura (20/12).
     *
     * O "Tamanho da interface" muda a densidade AO VIVO (sem recriar a tela);
     * a base guardada e' o que mantem a conta idempotente -- tudo e' medido a
     * partir do bruto, entao aplicar duas vezes (ou recriar a atividade depois)
     * nao duplica a escala.
     */
    private fun dpiBase(context: Context, metricas: DisplayMetrics): Int {
        val prefs = context.getSharedPreferences(PREF_ESCALA, Context.MODE_PRIVATE)
        val saved = prefs.getInt(CHAVE_DPI_BASE, -1)
        if (saved > 0) return saved
        prefs.edit().putInt(CHAVE_DPI_BASE, metricas.densityDpi).apply()
        return metricas.densityDpi
    }

    /** Fator do usuário sobre o tamanho padrão (1 = não mexer). */
    fun escalaUsuario(context: Context): Float {
        val f = context.getSharedPreferences(PREF_ESCALA, Context.MODE_PRIVATE).getFloat(CHAVE_ESCALA, ESCALA_PADRAO)
        return if (f.isNaN()) ESCALA_PADRAO else f.coerceIn(ESCALA_USUARIO_MIN, ESCALA_USUARIO_MAX)
    }

    fun definirEscalaUsuario(context: Context, fator: Float) {
        context.getSharedPreferences(PREF_ESCALA, Context.MODE_PRIVATE).edit()
            .putFloat(CHAVE_ESCALA, fator.coerceIn(ESCALA_USUARIO_MIN, ESCALA_USUARIO_MAX)).apply()
    }

    /** Fator aplicado sobre a densidade BASE (1 = nada a fazer). */
    fun fator(context: Context): Float {
        val metricas = context.resources.displayMetrics
        // 21/12: em varios aparelhos o widthPixels ainda vem zerado no
        // attachBaseContext; a largura REAL do display entra como reserva.
        val larguraPx = if (metricas.widthPixels > 0) metricas.widthPixels
            else android.content.res.Resources.getSystem().displayMetrics.widthPixels
        if (larguraPx <= 0) return 1f
        // 20/12: a conta sai SEMPRE da densidade crua ([dpiBase]) -- o tamanho da
        // interface muda a densidade ao vivo e a medida tem de ser idempotente.
        val baseDpi = dpiBase(context, metricas).toFloat()
        if (baseDpi <= 0f) return 1f
        val densidadeBase = baseDpi / 160f
        val larguraDp = larguraPx / densidadeBase
        val densidadeAlvo = larguraPx / referencia(larguraDp)
        val fator = densidadeAlvo / densidadeBase
        if (fator.isNaN() || fator.isInfinite() || fator <= 0f) return 1f
        // 21/12: a guarda e' assimetrica. Para BAIXO abre ate' 0,2 -- a antiga
        // barreira em 0,6 jogava fora a compensacao exatamente nos aparelhos que
        // mais precisavam dela (densidade inflada por modo de compatibilidade do
        // Android, o print do Android 14 "gigante"). Para CIMA continua em 1,4:
        // tablet largo nao espreme o layout de celular na tela inteira (decisao
        // registrada em test_tela_muito_larga_fica_no_limite_de_seguranca).
        if (fator !in 0.2f..1.4f) return 1f
        return fator
    }

    /**
     * Densidade final em dpi: a densidade de DESENHO (base x fator) com folga
     * reservada para a escala do usuario, para o controle nunca grudar num limite.
     *
     * 21/12, o print do Android 14: "mesmo colocando 80 para 136 nao mudou em
     * nada" e a tela "gigante" eram a MESMA causa -- o `coerceIn(120..960)` do
     * fim saturava: com a densidade de desenho alta, TODO valor do slider caia no
     * teto de 960 dpi e o "Tamanho da interface" ficava parado. Agora o limite
     * entra ANTES, ja' dividido pela maior escala possivel: o slider tem curso
     * completo em qualquer aparelho e o resultado continua dentro de 120..960.
     */
    private fun densidadeFinal(context: Context, fator: Float, usuario: Float): Int {
        val baseDpi = dpiBase(context, context.resources.displayMetrics).toFloat()
        if (baseDpi <= 0f) return 0
        val desenho = (baseDpi * fator).coerceIn(
            DENSIDADE_MINIMA / ESCALA_USUARIO_MIN,
            DENSIDADE_MAXIMA / ESCALA_USUARIO_MAX
        )
        return (desenho * usuario).toInt().coerceIn(DENSIDADE_MINIMA, DENSIDADE_MAXIMA)
    }

    /**
     * Tamanho de fonte que o aplicativo usa, definido por ele e nao pelo aparelho.
     *
     * A 1.1.55 deixou de obedecer a fonte do sistema em 11 textos (cartao
     * Premium, resumo do dia e botao de renovacao) pelo caminho longo -- um por
     * um. `textSize =` e `setTextSize(valor)` medem em **sp**, e sp = base x
     * `Configuration.fontScale`: quem corrige o `fontScale` no contexto-base
     * acerta os ~100 pontos de uma vez, inclusive os definidos em estilo/inflacao,
     * sem tocar em cada TextView. E' a mesma politica do HTML do projeto, onde
     * `WebViewEscala` ja fixa `textZoom = 100` e o CSS mede em `rem` a partir do
     * clamp() da raiz.
     *
     * CUSTO ASSUMIDO, registrado em 11/12/2026 por decisao do usuario ("o plano
     * e manter o mesmo tamanho de fonte e tela em qualquer tipo de celular"):
     * quem aumenta a letra em Acessibilidade nao ganha texto maior aqui. Google
     * e a comunidade chamam isso de escolha ruim para leitura de baixa visao --
     * O caminho de volta FOI feito em 17/12/2026: o controle "Tamanho da
     * interface" das Configurações escreve o fator entre ESCALA_USUARIO_MIN e
     * ESCALA_USUARIO_MAX neste mesmo lugar (via escalaUsuario/definirEscalaUsuario),
     * e chama recreate().
     * Ele multiplica a densidade — o app inteiro cresce e encolhe junto — e o
     * mesmo fator vai ao textZoom dos WebViews (WebViewEscala), que é o que
     * move as telas HTML, onde a densidade não aparece.
     */
    const val FONT_SCALE_FIXO = 1f

    /** Contexto com a densidade e a fonte ajustadas pelo projeto. */
    @SuppressLint("NewApi")
    fun apply(base: Context): Context {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1) return base
        // 21/12: auto-cura da base. O attachBaseContext SEMPRE ve' a densidade crua
        // do aparelho; gravar ela a cada abertura apaga qualquer cache velho (a DPI
        // do telefone mudou depois da instalacao, ou uma gravacao antiga saiu de
        // metricas ja' ajustadas) -- era o que deixava a tela "gigante" e o controle
        // de tamanho parado num aparelho Android 14.
        val bruto = base.resources.displayMetrics.densityDpi
        if (bruto > 0) base.getSharedPreferences(PREF_ESCALA, Context.MODE_PRIVATE)
            .edit().putInt(CHAVE_DPI_BASE, bruto).commit()
        val fator = fator(base)
        val usuario = escalaUsuario(base)
        val escalaOriginal = base.resources.configuration.fontScale
        if (fator == 1f && usuario == 1f && escalaOriginal == FONT_SCALE_FIXO) return base
        // COPIA do Configuration, nunca o objeto original: mutar o que vem do
        // sistema leva embora locale e os outros campos, e e' assim que o app
        // "esquece" o idioma escolhido.
        val configuracao = Configuration(base.resources.configuration)
        val target = densidadeFinal(base, fator, usuario)
        if (target > 0) configuracao.densityDpi = target
        // Com fontScale = 1f, scaledDensity passa a ser igual a density: os
        // textos em sp e as medidas em dp caem na mesma regua do CSS (1rem).
        configuracao.fontScale = FONT_SCALE_FIXO
        return runCatching { base.createConfigurationContext(configuracao) }.getOrDefault(base)
    }

    /**
     * Contexto ja' com a escala de HOJE aplicada, SEM gravar nada: e' o que
     * re-renderiza as janelas abertas quando o "Tamanho da interface" muda.
     *
     * 21/12: funciona mesmo nos aparelhos em que o `updateConfiguration` nao cola
     * -- `createConfigurationContext` e' a API suportada e vale em qualquer
     * Android. A janela aberta se re-escala no lugar (sem recriar a tela) e a de
     * tras continua se refazendo ao fechar.
     */
    fun contextoComEscala(base: Context): Context {
        val configuracao = Configuration(base.resources.configuration)
        val target = densidadeFinal(base, fator(base), escalaUsuario(base))
        if (target > 0) configuracao.densityDpi = target
        configuracao.fontScale = FONT_SCALE_FIXO
        return runCatching { base.createConfigurationContext(configuracao) }.getOrDefault(base)
    }

    /**
     * Aplica a escala do usuário AO VIVO nos Resources da atividade (20/12).
     *
     * O "Tamanho da interface" reescala a janela aberta no lugar, sem recriar a
     * tela (o usuário não quer a janela sumindo a cada toque). A conta sai da
     * MESMA receita do [aplicar] -- base x fator x usuario -- a partir da
     * densidade crua de [dpiBase]: rodar de novo (ou recriar a atividade
     * depois) não duplica a escala. A atividade ainda se refaz quando a janela
     * fecha, só para a tela de trás acompanhar o tamanho novo.
     */
    @Suppress("DEPRECATION")
    fun aplicarAoVivo(activity: Activity) {
        val metricas = activity.resources.displayMetrics
        val target = densidadeFinal(activity, fator(activity), escalaUsuario(activity))
        if (target <= 0 || target == metricas.densityDpi) return
        val configuracao = Configuration(activity.resources.configuration)
        configuracao.densityDpi = target
        configuracao.fontScale = FONT_SCALE_FIXO
        metricas.densityDpi = target
        metricas.density = target / 160f
        metricas.scaledDensity = metricas.density
        activity.resources.updateConfiguration(configuracao, metricas)
    }

    /** Medida de referência (dp) para pixels, com a densidade já corrigida. */
    fun U(context: Context, dp: Float): Int =
        (dp * context.resources.displayMetrics.density).toInt()

    fun U(context: Context, dp: Int): Int = U(context, dp.toFloat())

    /** Medida de referência (sp) para pixels, sempre acima de 1 px. */
    fun USp(context: Context, sp: Float): Float =
        (sp * context.resources.displayMetrics.scaledDensity).coerceAtLeast(1f)

    /**
     * Distribui as abas, escolhe UM tamanho de fonte para todas e dá respiro.
     *
     * O autosize do Android é binário: cada peça escolhe sozinha o tamanho que
     * couber, então "PERFIS" ficava enorme ao lado de "RECEBIMENTO" pequena, e a
     * peça não cresce junto com a fonte — o texto encostava nas bordas.
     *
     * A lógica é a de um menu responsivo (flexbox + clamp do CSS):
     *
     *  1. Uma fonte só para todas — nenhuma aba fica maior que a vizinha.
     *  2. Primeiro tenta caber em UMA linha com fonte legível (>= 10sp). É o
     *     caso do "RECEBIMENTOS": ele é o mais longo e define o tamanho de todos.
     *  3. Se o idioma tiver palavras maiores (INSTALLAZIONE, CONNESSIONI) e a
     *     fonte cairia abaixo de 10sp, cada peça passa a ter DUAS linhas, com a
     *     largura da maior palavra. Assim o texto continua legível em vez de
     *     encolher até virar fiapo.
     *  4. O espaço interno (respiro) e o vão entre as peças saem da conta: o
     *     rótulo nunca encosta na borda arredondada.
     */
    fun ajustarAbas(faixa: android.widget.LinearLayout, tabs: List<Button>) {
        if (tabs.isEmpty()) return
        faixa.post {
            val total = faixa.width
            val contexto = faixa.context
            if (total <= 0) return@post
            val margens = tabs.sumOf { aba ->
                val lp = aba.layoutParams as? android.widget.LinearLayout.LayoutParams
                ((lp?.leftMargin ?: 0) + (lp?.rightMargin ?: 0))
            }
            val disponivel = total - margens
            if (disponivel <= 0) return@post

            val respiro = U(contexto, RESPIRO_INTERNO_DP) * 2
            val medidor = Paint(tabs.first().paint)
            fun text(aba: Button): String = aba.text.toString()
            val legivel = USp(contexto, FONTE_MINIMA_LEGIVEL_SP)

            // 1) tentativa em uma linha, do maior para o menor tamanho legivel
            var tamanho = USp(contexto, FONTE_MAXIMA_SP)
            var larguras = IntArray(tabs.size)
            var umaLinha = false
            while (tamanho >= legivel) {
                medidor.textSize = tamanho
                larguras = IntArray(tabs.size) { i ->
                    medidor.measureText(text(tabs[i])).toInt() + respiro
                }
                if (larguras.sum() <= disponivel) { umaLinha = true; break }
                tamanho -= 0.5f
            }

            // 2) duas linhas: a peça passa a precisar apenas da maior palavra
            if (!umaLinha) {
                tamanho = USp(contexto, FONTE_DUAS_LINHAS_SP)
                medidor.textSize = tamanho
                larguras = IntArray(tabs.size) { i ->
                    text(tabs[i]).split(' ', '\n', '-').maxOfOrNull { medidor.measureText(it).toInt() }
                        ?.plus(respiro) ?: respiro
                }
                while (larguras.sum() > disponivel && tamanho > USp(contexto, FONTE_MINIMA_LEGIVEL_SP)) {
                    tamanho -= 0.5f
                    medidor.textSize = tamanho
                    larguras = IntArray(tabs.size) { i ->
                        text(tabs[i]).split(' ', '\n', '-').maxOfOrNull { medidor.measureText(it).toInt() }
                            ?.plus(respiro) ?: respiro
                    }
                }
            }

            // 3) sobra dividida igualmente: a fileira continua preenchendo o cartão
            val sobra = (disponivel - larguras.sum()).coerceAtLeast(0)
            val extra = sobra / tabs.size
            tabs.forEachIndexed { i, aba ->
                val lp = aba.layoutParams as? android.widget.LinearLayout.LayoutParams
                if (lp != null) {
                    lp.width = larguras[i] + extra
                    lp.weight = 0f
                    aba.layoutParams = lp
                }
                aba.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tamanho)
                aba.maxLines = if (umaLinha) 1 else 2
                aba.isSingleLine = umaLinha
                aba.includeFontPadding = false
            }
        }
    }

    /** Respiro interno de cada aba, em dp: o rótulo não encosta na borda. */
    const val RESPIRO_INTERNO_DP = 6f

    /** Vão entre uma aba e a seguinte, em dp. */
    const val VAO_ENTRE_ABAS_DP = 4f

    /** Fonte máxima das abas e piso de legibilidade. */
    private const val FONTE_MAXIMA_SP = 15f
    private const val FONTE_MINIMA_LEGIVEL_SP = 10f
    private const val FONTE_DUAS_LINHAS_SP = 11f
}
