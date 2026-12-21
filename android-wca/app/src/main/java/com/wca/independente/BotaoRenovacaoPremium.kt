package com.wca.independente

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Acesso à renovação com o mesmo destaque dourado do cartão Premium da Central. */
class BotaoRenovacaoPremium(context: Context, abrir: () -> Unit) : FrameLayout(context) {
    private val legenda = TextView(context).apply { Responsivo.tamanho(this, 11f); setTextColor(0xffa9c6b8.toInt()); includeFontPadding=false }
    private val titulo = TextView(context).apply { text=IdiomaWca.t(context,"Renovar Premium"); Responsivo.tamanho(this, 14f); setTypeface(null,android.graphics.Typeface.BOLD); setTextColor(0xffffd752.toInt()) }
    private val textoLegenda = IdiomaWca.t(context,"Renovar assinatura e manter acesso")
    private val dourado = 0xffffd752.toInt()
    private val laranja = 0xffffa726.toInt()
    /** Em modo teste o cartao inteiro vira laranja: nada de parecer Premium pago. */
    private var teste = false

    /**
     * Laranja somente no modo teste; fora dele o cartao e o dourado de sempre.
     *
     * A legenda e' fixa ("Renovar assinatura e manter acesso"): o aviso de dias
     * restantes vive no topo do cartao e nas notificacoes de renovacao (pedido de
     * 21/12 — nada de repetir a mesma informacao dentro do botao).
     */
    fun modoTeste(ativo: Boolean) {
        if (teste == ativo) return
        teste = ativo
        titulo.setTextColor(if (ativo) laranja else dourado)
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (ativo) 0xff2a2117.toInt() else 0xff242319.toInt())
        }
    }
    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v*d).toInt()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angulo = 0f
    private var ultimoQuadro = 0L
    private var animando = false
    private val quadro = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            if (!animando) return
            if (t - ultimoQuadro >= 30_000_000L) {
                ultimoQuadro=t; angulo=(t%5_000_000_000L)*360f/5_000_000_000f; invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    init {
        background=GradientDrawable().apply { cornerRadius=dp(14).toFloat(); setColor(0xff242319.toInt()) }
        isClickable=true; isFocusable=true
        contentDescription=IdiomaWca.t(context, "Renovar Premium")
        setOnClickListener { abrir() }
        val linha=LinearLayout(context).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(12),dp(10),dp(12),dp(10)) }
        val icone=Coroa(context).apply {
            background=GradientDrawable().apply { cornerRadius=dp(10).toFloat(); setColor(0xff342d17.toInt()); setStroke(dp(1).coerceAtLeast(1),0xff92732b.toInt()) }
        }
        linha.addView(icone,LinearLayout.LayoutParams(dp(42),dp(42)))
        val textos=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(12),0,dp(6),0) }
        legenda.text = textoLegenda
        textos.addView(titulo)
        textos.addView(legenda)
        linha.addView(textos,LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
        linha.addView(TextView(context).apply { text="›"; Responsivo.tamanho(this, 25f); gravity=Gravity.CENTER; setTextColor(0xffafd971.toInt()); importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO })
        addView(linha,LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    private fun atualizarAnimacao() {
        val ativo=isAttachedToWindow && isShown && windowVisibility==View.VISIBLE && IdiomaWca.animacoes(context)
        if (ativo && !animando) { animando=true; Choreographer.getInstance().postFrameCallback(quadro) }
        else if (!ativo && animando) { animando=false; Choreographer.getInstance().removeFrameCallback(quadro) }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); atualizarAnimacao() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView,visibility); atualizarAnimacao() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); atualizarAnimacao() }
    override fun onDetachedFromWindow() { animando=false; Choreographer.getInstance().removeFrameCallback(quadro); super.onDetachedFromWindow() }
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val stroke=2*d; val rect=RectF(stroke/2,stroke/2,width-stroke/2,height-stroke/2)
        pincel.style=Paint.Style.STROKE; pincel.strokeWidth=stroke
        val grad=SweepGradient(width/2f,height/2f,intArrayOf(0xff72571f.toInt(),0xffffd44c.toInt(),0xff9e7b28.toInt(),0xff72571f.toInt()),null)
        grad.setLocalMatrix(Matrix().apply { setRotate(angulo,width/2f,height/2f) }); pincel.shader=grad
        canvas.drawRoundRect(rect,14*d,14*d,pincel); pincel.shader=null
    }
    private class Coroa(context: Context) : View(context) {
        private val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xffffd752.toInt(); style=Paint.Style.STROKE; strokeWidth=2.2f*resources.displayMetrics.density; strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); val w=width.toFloat(); val h=height.toFloat()
            val coroa=Path().apply { moveTo(w*.24f,h*.34f); lineTo(w*.31f,h*.66f); lineTo(w*.69f,h*.66f); lineTo(w*.76f,h*.34f); lineTo(w*.61f,h*.45f); lineTo(w*.5f,h*.28f); lineTo(w*.39f,h*.45f); close() }
            canvas.drawPath(coroa,p); canvas.drawLine(w*.31f,h*.73f,w*.69f,h*.73f,p)
        }
    }
}
