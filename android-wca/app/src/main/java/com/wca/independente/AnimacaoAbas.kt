package com.wca.independente

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.widget.Button

/**
 * Aba do topo. O desenho é o do tema; `brilho` só é usado pela transição antiga
 * e ficou a zero depois da troca para a mola (07/12).
 *
 * O desenho normal continua sendo o do Button (borda e texto do tema). Quando
 * `brilho > 0` acontecem DUAS coisas juntas: o fundo inteiro caminha da cor de
 * repouso para o petroleo do projeto (efeito de acender) e uma faixa diagonal
 * clara atravessa a peca. Escala, queda e cor do texto vem de [AnimacaoAbas].
 */
class AbaAnimada @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Button(context, attrs) {
    companion object {
        /**
         * Petroleo claro que a peca assume no auge da onda (fundo, nao so a faixa).
         *
         * Escolha do usuario (1.0.75): o dourado anterior parecia "amarelo tosco".
         * Este tom e' o mesmo da borda das abas e nao tem amarelo nenhum.
         */
        val COR_DO_BRILHO = 0xff1f5b6b.toInt()
        /** Ciano claro da faixa que atravessa a peca (mesma familia do brilho). */
        const val COR_DA_FAIXA = 0x9fe3f2
    }
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val retangulo = RectF()
    private val avaliador = ArgbEvaluator()

    /** Fundo em uso e a cor de repouso dele (a que vale com brilho = 0). */
    private var background: GradientDrawable? = null
    private var corRepouso: Int = 0xff0a1a22.toInt()

    var brilho: Float = 0f
        set(valor) {
            val new = valor.coerceIn(0f, 1f)
            if (new == field) return
            field = new
            // A COR DE FUNDO acompanha a animacao: o mesmo valor que desenha a faixa
            // clareia a peca inteira, do tom de repouso ate o petroleo do brilho.
            // Antes so a faixa diagonal aparecia e o fundo ficava parado -- o relato
            // "a cor do fundo da aba nao acompanha a animacao".
            pintarFundo()
            invalidate()
        }

    /**
     * Troca o fundo da aba mantendo a cor de repouso conhecida.
     *
     * O mesmo GradientDrawable fica guardado: mudar a cor dele a cada quadro nao
     * realoca nada e a peca nao pisca.
     *
     * O desenho chega do projeto (petroleo) porque o [AnimacaoAbas] guarda um
     * desenho por estado; quem o aplica e' [aplicarFundo], que passa o tema
     * ANTES -- senao a aba piscava com a cor antiga a cada troca de fundo.
     */
    fun usarFundo(new: GradientDrawable, cor: Int) {
        background = new
        corRepouso = cor
        background = new
        pintarFundo()
    }

    private fun pintarFundo() {
        background?.setColor(avaliador.evaluate(brilho, corRepouso, COR_DO_BRILHO) as Int)
    }

    /**
     * Aplica o desenho do PROJETO passando o tema escolhido ANTES de mostrar.
     *
     * Recebe o desenho ainda com as cores do projeto (petroleo/verde-limao) e
     * faz a conversao aqui dentro. O `Background` do Button nao e' mais tocado
     * por fora: sem passar por este metodo o desenho bruto voltava a aparecer
     * (o relato do print: abas petroleo por 3-4 s depois de voltar ao app).
     */
    fun aplicarDesenho(doProjeto: GradientDrawable) {
        val pintado = TemaWca.pintarDesenho(context, doProjeto)
        usarFundo(pintado, pintado.color?.defaultColor ?: corRepouso)
    }

    init {
        // Vazio de proposito: nenhuma animacao nativa compete com a nossa.
        stateListAnimator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (brilho <= .01f) return
        val r = 9 * resources.displayMetrics.density
        retangulo.set(0f, 0f, width.toFloat(), height.toFloat())
        tinta.style = Paint.Style.FILL
        // Faixa que atravessa a peca na diagonal, como a luz passando por ela.
        tinta.shader = LinearGradient(
            retangulo.left, retangulo.top, retangulo.right, retangulo.bottom,
            intArrayOf(0x00ffffff, 0x00ffffff, alfa(brilho), 0x00ffffff, 0x00ffffff),
            floatArrayOf(0f, .25f, .5f, .75f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(retangulo, r, r, tinta)
        tinta.shader = null
    }

    /** Ciano claro translucido: 0x00 (nada) ate 0x66 (bem visivel). */
    private fun alfa(b: Float): Int = ((0x66 * b).toInt() shl 24) or COR_DA_FAIXA
}

/**
 * Troca de aba com mola (opção escolhida pelo usuário em 07/12: "só anima ao trocar").
 *
 * Nada acontece ao abrir o app: as abas simplesmente aparecem. Ao tocar numa aba,
 * a barra do indicador desliza da aba ativa para a escolhida **com mola**: passa
 * ~6% do caminho e assenta em 420 ms (curva `.34, 1.56, .64, 1`). O fundo cheio e
 * a cor do texto trocam na hora, no próprio botão.
 *
 * A peça tocada ganha um toque mínimo de escala (1.00 -> 1.045 -> 1.00) que some
 * sozinho em 260 ms. Não há cascata nas vizinhas, nem faixa diagonal: o conjunto
 * anterior chamava mais atenção que a tarefa.
 *
 * Com "Animação ao abrir e fechar janelas" desligada, a cor de cada aba assume o
 * estado final na hora — exatamente o visual de antes.
 */
class AnimacaoAbas(
    private val activity: android.app.Activity,
    private val buttons: List<AbaAnimada>,
    private val fundoAba: (Boolean) -> GradientDrawable,
    /** Cores do PROJETO; o tema e' aplicado por [corDoTema] antes de cada uso. */
    private val corAtiva: Int,
    private val corInativa: Int,
    /** Cor de fundo da aba ativa (petroleo). */
    private val fundoAtivo: Int = 0xff0e2a33.toInt(),
    /** Cor de fundo das demais abas (petroleo mais escuro). */
    private val fundoInativo: Int = 0xff0a1a22.toInt()
) {
    companion object {
        /** Tempo da mola do realce (Material "expressive": passa do ponto e volta). */
        const val DURACAO_MOLA_MS = 420L
        /**
         * Quanto o destino passa do ponto antes de assentar: 6%.
         *
         * O valor mora na curva `PathInterpolator(.34, 1.56, .64, 1)` de [moverRealce]
         * (o pico da curva fica ~6% acima de 1). Acima de ~10% a aba parece "pular";
         * abaixo de 3% nem se percebe o retorno da mola.
         */
        const val EXCESSO_DA_MOLA = 1.06f
        /** Toque mínimo de escala na aba escolhida (some em ~180 ms). */
        const val ESCALA_DO_TOQUE = 1.045f
    }

    /**
     * Barra do indicador, desenhada no overlay da fileira.
     *
     * Fica ABAIXO do texto (3 dp de altura, na base da peça): por isso pode ser
     * opaca sem esconder letra nenhuma. É ela que desliza com a mola; o fundo
     * cheio da aba ativa continua sendo o do próprio botão, como sempre foi.
     */
    val realce: View = object : View(activity) {
        override fun onTouchEvent(event: android.view.MotionEvent) = false
    }.apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 2 * activity.resources.displayMetrics.density
            setColor(corDoRealce())
        }
        visibility = View.INVISIBLE
    }

    /**
     * Fundo de cada estado, criado UMA vez e repintado com o tema ao aplicar.
     *
     * Antes, `definirAtiva`/`pintarSemAnimacao` chamavam `fundoAba(...)` a cada
     * troca e jogavam o resultado direto no `background` do botao: a cor do
     * projeto aparecia por um instante antes de o pintor generico corrigir --
     * e quando o pintor ja' tinha marcado a tela, ela ficava de vez.
     */
    private var desenhoAtivo: GradientDrawable? = null
    private var desenhoInativo: GradientDrawable? = null

    private fun desenho(active: Boolean): GradientDrawable {
        val guardado = if (active) desenhoAtivo else desenhoInativo
        if (guardado != null) return guardado
        // O desenho guardado precisa sair do projeto, nao do tema: `fundoAba`
        // usa as cores fixas, e aplicarDesenho passa o tema em cima. Guardar o
        // ja' pintado impediria uma segunda troca de tema.
        val new = fundoAba(active)
        if (active) desenhoAtivo = new else desenhoInativo = new
        return new
    }

    /** Coloca o fundo certo no botao, sempre passando o tema. */
    private fun aplicarFundo(b: AbaAnimada, active: Boolean) {
        // O desenho do projeto (`fundoAba`) e' guardado uma vez e repintado a
        // cada aplicacao: o botao recebe SEMPRE o desenho ja' com o tema.
        b.aplicarDesenho(desenho(active))
        // O pintor generico do TemaWca nao pode desfazer o que acabou de ser
        // aplicado aqui: a peca carrega a marca na propria View.
        MarcaTema.mark(b)
    }

    /**
     * Cor do texto para o tema escolhido.
     *
     * `corAtiva`/`corInativa` sao as cores do projeto (verde-limao e cinza-azul).
     * Antes elas iam direto para o botao: ao voltar do segundo plano, a aba
     * ativa aparecia verde-limao por 1 s, ate' o pintor da tela corrigir (print
     * de 08/12 22:50). Convertendo na origem, o texto ja' nasce com o tema.
     */
    private fun corDoTema(cor: Int) = TemaWca.adaptar(activity, cor, true)

    /** Acento do realce (a barrinha de 3 dp): mesma regra. */
    private fun corDoRealce() = TemaWca.adaptar(activity, 0xff9fe3f2.toInt())

    private val density = activity.resources.displayMetrics.density
    private var active = 0
    private val corTexto = IntArray(buttons.size) { corInativa }
    private var animador: ValueAnimator? = null
    private var pulso: ValueAnimator? = null

    private fun ligada(): Boolean = IdiomaWca.animacoes(activity)

    /** Sem animação: cada peça pega o estado final na hora (visual de antes). */
    private fun pintarSemAnimacao() {
        buttons.forEachIndexed { i, b ->
            b.scaleX = 1f; b.scaleY = 1f
            b.translationY = 0f
            b.brilho = 0f
            corTexto[i] = corDoTema(if (i == active) corAtiva else corInativa)
            b.setTextColor(corTexto[i])
            // O realce é o mesmo desenho de sempre: fundo da aba ativa.
            aplicarFundo(b, i == active)
        }
        // Sem animação a barra nem aparece: o fundo cheio do botão já marca a aba.
        realce.visibility = View.INVISIBLE
    }

    /**
     * Marca a aba ativa. Aqui mora a troca de cor: com animação, a barra desliza;
     * sem animação, ela já nasce na posição certa.
     *
     * [repetir] = true força o posicionamento mesmo quando o índice não mudou
     * (abertura, volta do app). Durante a mola nada é reposicionado: a MainActivity
     * chama `definirAtiva` de novo logo depois de `toque`, e sem esta guarda a
     * barra daria um pulo no meio do caminho.
     */
    fun definirAtiva(indice: Int, repetir: Boolean = true) {
        val anterior = active
        active = indice.coerceIn(0, buttons.lastIndex)
        if (!ligada()) { pintarSemAnimacao(); return }
        // O fundo cheio continua no PRÓPRIO botão (visual de sempre) e troca na hora;
        // a barra é que caminha com a mola. Assim nada cobre o texto da aba.
        buttons.forEachIndexed { i, b ->
            aplicarFundo(b, i == active)
            val textoAba = corDoTema(if (i == active) corAtiva else corInativa)
            b.setTextColor(textoAba)
            corTexto[i] = textoAba
        }
        if (anterior != active) moverRealce(anterior, active) else if (repetir && animador == null) posicionarRealce(active)
    }

    /** Altura da barra do indicador (3 dp, mínimo 2 px). */
    private val alturaDaBarra = (3f * activity.resources.displayMetrics.density).toInt().coerceAtLeast(2)

    /** Coloca a barra no destino, sem animação (abertura, rotação, volta do app). */
    fun posicionarRealce(indice: Int) {
        val target = buttons.getOrNull(indice) ?: return
        if (target.width <= 0) return
        realce.visibility = View.VISIBLE
        realce.x = target.left.toFloat()
        realce.y = (target.top + target.height - alturaDaBarra).toFloat()
        realce.layoutParams = (realce.layoutParams ?: android.view.ViewGroup.LayoutParams(0, 0)).also {
            it.width = target.width
            it.height = alturaDaBarra
        }
        realce.requestLayout()
    }

    /**
     * Leva a barra da aba [de] para a aba [para] com mola.
     *
     * A curva (`.34, 1.56, .64, 1`) passa ~6% do caminho e volta; o valor final
     * aplicado é exatamente o destino, então nunca sobra vão no fim.
     */
    private fun moverRealce(de: Int, para: Int) {
        val target = buttons.getOrNull(para) ?: return
        if (target.width <= 0) return
        val origem = buttons[de].takeIf { it.width > 0 } ?: target
        val partida = if (realce.visibility == View.VISIBLE) realce.x else origem.left.toFloat()

        realce.visibility = View.VISIBLE
        realce.layoutParams = (realce.layoutParams ?: android.view.ViewGroup.LayoutParams(0, 0)).also {
            it.width = target.width.coerceAtLeast(1)
            it.height = alturaDaBarra
        }
        realce.requestLayout()
        realce.y = (target.top + target.height - alturaDaBarra).toFloat()

        animador?.cancel()
        val inicio = partida
        val fim = target.left.toFloat()
        animador = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURACAO_MOLA_MS
            interpolator = android.view.animation.PathInterpolator(.34f, 1.56f, .64f, 1f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                realce.x = inicio + (fim - inicio) * t
            }
            start()
        }
        pulsar(para)
    }

    /** Toque mínimo de escala na aba escolhida: 1.00 -> 1.045 -> 1.00 em 260 ms. */
    private fun pulsar(indice: Int) {
        val b = buttons.getOrNull(indice) ?: return
        pulso?.cancel()
        pulso = ValueAnimator.ofFloat(1f, ESCALA_DO_TOQUE, 1f).apply {
            duration = 260L
            addUpdateListener { a ->
                val e = a.animatedValue as Float
                b.scaleX = e; b.scaleY = e
            }
            start()
        }
    }

    /**
     * Chamada quando o usuário toca numa aba. Na mesma aba, só repete o pulso
     * (a tela nem troca); em outra, a barra caminha com a mola.
     */
    fun toque(indice: Int) {
        if (indice !in buttons.indices) return
        if (indice == active) {
            if (ligada()) { posicionarRealce(indice); pulsar(indice) }
            return
        }
        definirAtiva(indice, repetir = false)
    }

    /**
     * Mantido para não quebrar chamadas antigas: a onda de abertura foi removida a
     * pedido do usuário (07/12) — "só a troca de aba anima". Não faz nada.
     */
    fun onda(daDireita: Boolean = false) {
        // Intencionalmente vazio.
    }

    /** Coloca tudo em repouso e a barra na aba ativa (chamado ao abrir a tela). */
    fun repousar() {
        parar()
        buttons.forEach { b ->
            b.scaleX = 1f; b.scaleY = 1f; b.translationY = 0f; b.brilho = 0f
        }
        posicionarRealce(active)
    }

    /**
     * Reaplica o estado final da fileira: fundo e texto de cada peca com o tema,
     * barra na aba ativa.
     *
     * Chamado ao voltar do segundo plano e no fim de cada ciclo do relogio da
     * tela. A fileira e' desenhada por varios caminhos (toque, showTab, retorno
     * do app); este metodo garante que nenhum deles deixe a cor do projeto
     * aparecendo, sem depender de quando o pintor generico rodar.
     */
    fun sincronizar(indice: Int = active) {
        active = indice.coerceIn(0, buttons.lastIndex)
        buttons.forEachIndexed { i, b ->
            aplicarFundo(b, i == active)
            val text = corDoTema(if (i == active) corAtiva else corInativa)
            b.setTextColor(text)
            corTexto[i] = text
        }
        if (animador == null) posicionarRealce(active)
    }

    /** Devolve a fileira ao lugar depois de uma troca de aba. */
    fun estabilizar() {
        animador?.cancel(); animador = null
        pulso?.cancel(); pulso = null
        buttons.forEach { b -> b.scaleX = 1f; b.scaleY = 1f; b.translationY = 0f }
        posicionarRealce(active)
    }

    fun parar() {
        animador?.cancel(); animador = null
        pulso?.cancel(); pulso = null
    }

    /** A barra só pode ser posicionada com a fileira medida e visível. */
    fun ready(): Boolean = buttons.isNotEmpty() && buttons.all { it.width > 0 && it.height > 0 && it.isShown }
}
