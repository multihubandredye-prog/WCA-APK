package com.wca.independente

import android.animation.ArgbEvaluator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Choreographer
import android.widget.Button
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Aba do topo com o brilho do efeito dominó.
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
    private var fundo: GradientDrawable? = null
    private var corRepouso: Int = 0xff0a1a22.toInt()

    var brilho: Float = 0f
        set(valor) {
            val novo = valor.coerceIn(0f, 1f)
            if (novo == field) return
            field = novo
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
     */
    fun usarFundo(novo: GradientDrawable, cor: Int) {
        fundo = novo
        corRepouso = cor
        background = novo
        pintarFundo()
    }

    private fun pintarFundo() {
        fundo?.setColor(avaliador.evaluate(brilho, corRepouso, COR_DO_BRILHO) as Int)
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
 * Efeito dominó nas abas do topo (INSTALAÇÃO, CONEXÕES, PERFIS, ENVIOS, RECEBIMENTOS).
 *
 * Tres camadas, todas desligadas quando a pessoa desmarca "Animação ao abrir e fechar
 * janelas" nas configurações:
 *
 *  1. **Onda de abertura**: as pecas "acordam" em sequencia (esquerda -> direita ao abrir
 *     o app, direita -> esquerda ao voltar de outra tela).
 *  2. **Toque em dominó**: a aba tocada cai primeiro e o empurrao corre para os lados;
 *     cada vizinha reage alguns milissegundos depois.
 *  3. **Brilho correndo**: uma faixa clara atravessa cada peca conforme a onda passa.
 *
 * Sem animacao ligada, o resultado final e exatamente o visual de antes: fundo e borda
 * da aba ativa e cor do texto.
 */
class AnimacaoAbas(
    private val activity: android.app.Activity,
    private val botoes: List<AbaAnimada>,
    private val fundoAba: (Boolean) -> GradientDrawable,
    private val corAtiva: Int,
    private val corInativa: Int,
    /** Cor de fundo da aba ativa (petroleo). */
    private val fundoAtivo: Int = 0xff0e2a33.toInt(),
    /** Cor de fundo das demais abas (petroleo mais escuro). */
    private val fundoInativo: Int = 0xff0a1a22.toInt()
) {
    private val density = activity.resources.displayMetrics.density
    private val avaliador = ArgbEvaluator()

    /**
     * Quanto a peça pode descer sem sair do espaço reservado para o tremor.
     *
     * A fileira já chega com `FOLGA_DOMINO_DP` de folga em cima e embaixo (ver
     * EscalaTela); o vão até o painel de conteúdo é maior que isso, então o
     * deslocamento nunca chega à linha de corte do cartão.
     */
    private val folga: Float = EscalaTela.FOLGA_DOMINO_DP * density

    private var escala = FloatArray(botoes.size) { 1f }
    private var deslocamentoY = FloatArray(botoes.size)
    private var angulo = FloatArray(botoes.size)
    private val corTexto = IntArray(botoes.size) { corInativa }
    private var ativo = 0
    private var rodando = false
    private var ultimoQuadro = 0L

    // ---------------------------------------------------------------- motor
    private val quadros = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!rodando) return
            if (ultimoQuadro != 0L) {
                val dt = ((frameTimeNanos - ultimoQuadro) / 1_000_000_000.0).coerceAtMost(.05)
                passo(dt.toFloat())
            }
            ultimoQuadro = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun ligada(): Boolean = IdiomaWca.animacoes(activity)

    private fun iniciarMotor() {
        if (rodando || !ligada()) return
        rodando = true
        ultimoQuadro = 0L
        Choreographer.getInstance().postFrameCallback(quadros)
    }

    fun parar() {
        rodando = false
        Choreographer.getInstance().removeFrameCallback(quadros)
    }

    /** Uma mola simples: cada peca volta ao repouso levando ~1/5 de segundo. */
    private fun passo(dt: Float) {
        var mexeu = false
        for (i in botoes.indices) {
            val alvoEscala = if (i == ativo) 1.045f else 1f
            val d = alvoEscala - escala[i]
            if (abs(d) > .001f) { escala[i] += d * min(1f, dt * 12f); mexeu = true }
            if (abs(deslocamentoY[i]) > .5f) {
                deslocamentoY[i] *= max(0f, 1f - dt * 10f)
                if (abs(deslocamentoY[i]) <= .5f) deslocamentoY[i] = 0f
                mexeu = true
            }
            if (abs(angulo[i]) > .3f) {
                angulo[i] *= max(0f, 1f - dt * 7f)
                if (abs(angulo[i]) <= .3f) angulo[i] = 0f
                mexeu = true
            }
            val alvoCor = if (i == ativo) corAtiva else corInativa
            if (corTexto[i] != alvoCor) {
                val fracao = min(1f, dt * 7f)
                corTexto[i] = avaliador.evaluate(fracao, corTexto[i], alvoCor) as Int
                if (abs((corTexto[i] shr 16 and 0xff) - (alvoCor shr 16 and 0xff)) <= 1) corTexto[i] = alvoCor
                botoes[i].setTextColor(corTexto[i])
                mexeu = true
            }
        }
        if (mexeu) aplicar()
        if (!mexeu) parar()
    }

    private fun aplicar() {
        botoes.forEachIndexed { i, b ->
            b.scaleX = escala[i]; b.scaleY = escala[i]
            // Sem rotação: a peça girada avança sobre as vizinhas e por cima da borda
            // do cartão. O dominó continua legível só com a queda e a escala.
            b.rotation = 0f
            // Deslocamento só para BAIXO e limitado à FOLGA reservada na fileira.
            // O limite era metade da altura da peça (~27 dp); como o cartão recorta
            // os filhos, a queda atravessava a linha de corte e a aba sumia um
            // pedaço no meio do movimento. Agora o quanto a peça pode descer é
            // exatamente o espaço vazio que existe abaixo dela.
            b.translationY = deslocamentoY[i].coerceIn(0f, folga)
            b.pivotX = b.width / 2f
            b.pivotY = b.height / 2f
        }
    }

    // ---------------------------------------------------------------- API
    /** Onda de abertura: cada peca "acorda" 55 ms depois da anterior. */
    fun onda(daDireita: Boolean = false) {
        if (!ligada()) return
        val ordem = if (daDireita) botoes.indices.reversed() else botoes.indices
        ordem.forEachIndexed { posicao, i ->
            botoes[i].postDelayed({
                deslocamentoY[i] = folga
                angulo[i] = if (daDireita) -1.2f else 1.2f
                botoes[i].brilho = .9f
                iniciarMotor()
                desvanecerBrilho(i, 520L)
            }, posicao * 55L)
        }
    }

    /**
     * Toque: a peca escolhida cai primeiro e o empurrao corre para os lados. A ordem e
     * por distancia da escolhida, entao a onda sai do dedo para as pontas.
     */
    fun toque(indice: Int) {
        definirAtiva(indice)
        if (!ligada() || indice !in botoes.indices) return
        val ordem = botoes.indices.sortedBy { abs(it - indice) }
        ordem.forEachIndexed { posicao, i ->
            botoes[i].postDelayed({
                if (i == indice) {
                    deslocamentoY[i] = folga
                    angulo[i] = 2.4f
                    botoes[i].brilho = 1f
                } else {
                    // Recebe o empurrao da que caiu, com menos forca e para o lado oposto.
                    deslocamentoY[i] = folga * .62f
                    angulo[i] = if (i < indice) -1.5f else 1.5f
                    botoes[i].brilho = .55f
                }
                iniciarMotor()
                desvanecerBrilho(i, 460L)
            }, posicao * 45L)
        }
    }

    /**
     * O brilho some sozinho -- agora em rampa, nao em corte seco.
     *
     * O corte fazia o fundo pular do petroleo claro para o escuro de uma vez, e a cor
     * parecia nao acompanhar a animacao. Com a rampa, o mesmo valor que move a
     * peca tambem apaga a cor.
     */
    private fun desvanecerBrilho(indice: Int, duracao: Long) {
        val b = botoes[indice]
        b.postDelayed({
            if (b.brilho <= 0f) return@postDelayed
            val inicio = b.brilho
            val animacao = android.animation.ValueAnimator.ofFloat(inicio, 0f)
            animacao.duration = duracao
            animacao.interpolator = android.view.animation.DecelerateInterpolator()
            animacao.addUpdateListener { b.brilho = it.animatedValue as Float }
            animacao.start()
        }, duracao)
    }

    /**
     * Marca a aba ativa (fundo/borda como antes) e leva o texto para a cor certa.
     *
     * `repetir` = false quando quem chamou ja animou a fileira (o toque). Sem isso a
     * aba tocada tombaria duas vezes, uma pelo toque e outra pela troca da tela.
     */
    fun definirAtiva(indice: Int, repetir: Boolean = true) {
        ativo = indice
        botoes.forEachIndexed { i, b ->
            // O fundo guarda a cor de repouso deste estado; o brilho da onda clareia
            // a partir dela (mesma cor que o botao tem parado).
            b.usarFundo(fundoAba(i == indice), if (i == indice) fundoAtivo else fundoInativo)
            if (!ligada()) b.setTextColor(if (i == indice) corAtiva else corInativa)
        }
        if (ligada() && repetir) iniciarMotor()
    }

    /** Reposiciona tudo no lugar antes de uma onda (troca de tela, volta do app). */
    fun repousar() {
        for (i in botoes.indices) {
            escala[i] = if (i == ativo) 1.045f else 1f
            deslocamentoY[i] = 0f
            angulo[i] = 0f
            botoes[i].brilho = 0f
        }
        aplicar()
    }

    /**
     * Devolve a fileira ao lugar depois de uma troca de aba.
     *
     * O toque derruba a peça (~7dp) e ela volta pela mola. Se a troca de tela
     * acontecer no meio do movimento (é o que acontece: o painel troca no mesmo
     * instante), a peça podia parar torta ou deslocada — e aí o dominó seguinte
     * já não parecia igual. Aqui a posição é zerada sem animação, o que também
     * evita a "quebra" visual no fim do toque.
     */
    fun estabilizar() {
        if (rodando) return // deixa a mola terminar: zerar no meio daria um pulo
        repousar()
    }

    /** O dominó só pode começar com a fileira medindo e visível. */
    fun pronta(): Boolean = botoes.isNotEmpty() && botoes.all { it.width > 0 && it.height > 0 && it.isShown }
}
