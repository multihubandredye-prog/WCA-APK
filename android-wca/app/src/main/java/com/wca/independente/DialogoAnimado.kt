package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.view.MotionEvent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.view.WindowManager

/** Zoom explícito no conteúdo; não depende da animação de janela do sistema. */
open class DialogoAnimado(private val owner: Activity) : Dialog(owner) {
    companion object {
        /** Janelas abertas, da mais de fundo para a mais à frente. */
        private val abertos = ArrayDeque<DialogoAnimado>()
        /** A janela que está por cima de todas agora (o aviso curto entra nela). */
        fun topo(): Dialog? = synchronized(abertos) { abertos.lastOrNull() }
        /** Último voltar tratado; compartilhado com MainActivity (21/12). */
        @Volatile private var ultimoVoltar = 0L
        /**
         * O gesto de voltar entrega o evento mais de uma vez (cancel + up, às vezes
         * dois ups). Sem a trava, um toque fecha a janela e ainda pula uma tela
         * atrás — "o voltar volta duas telas". true = já houve um voltar há pouco.
         */
        fun voltarRecente(): Boolean {
            val agora = SystemClock.uptimeMillis()
            if (agora - ultimoVoltar < 600L) return true
            ultimoVoltar = agora
            return false
        }
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        SomCliques.naJanela(owner, window, event)
        return super.dispatchTouchEvent(event)
    }
    private val main = Handler(Looper.getMainLooper())
    private var fechando = false
    private var finalizado = false
    private var sequencia = 0
    protected open fun aoFechar() {}
    private fun conteudo(): View? = window?.findViewById(android.R.id.content)
    /** Paginas HTML podem vir embrulhadas na moldura (BordaDialogo), nao so como filho direto. */
    private fun contemWebView(v: View): Boolean {
        if (v is WebView) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (contemWebView(v.getChildAt(i))) return true
        return false
    }
    private fun zoom(view: View, abrindo: Boolean, ticket: Int, aoTerminar: () -> Unit) {
        val duracao = if (abrindo) 480L else 400L
        val inicialEscala = if (abrindo) .55f else view.scaleX
        val inicialAlpha = if (abrindo) 0f else view.alpha
        val inicio = SystemClock.uptimeMillis()
        view.scaleX=inicialEscala;view.scaleY=inicialEscala;view.alpha=inicialAlpha
        val quadro = object : Runnable { override fun run() {
            if (ticket != sequencia || finalizado) return
            val t = ((SystemClock.uptimeMillis()-inicio).toFloat()/duracao).coerceIn(0f,1f)
            val suave = if (abrindo) 1f-(1f-t)*(1f-t)*(1f-t) else t*t
            val destino = if (abrindo) 1f else .55f
            val alphaDestino = if (abrindo) 1f else 0f
            val escala = inicialEscala + (destino-inicialEscala)*suave
            view.scaleX=escala;view.scaleY=escala;view.alpha=inicialAlpha+(alphaDestino-inicialAlpha)*suave
            if (t >= 1f) aoTerminar() else view.postOnAnimation(this)
        } }
        view.postOnAnimation(quadro)
    }
    override fun onBackPressed() {
        if (voltarRecente()) return
        super.onBackPressed()
    }
    override fun show() {
        if (isShowing) return
        fechando=false;finalizado=false;val ticket=++sequencia
        synchronized(abertos) { abertos.remove(this); abertos.addLast(this) }
        window?.setWindowAnimations(0)
        super.show()
        val content=conteudo() ?: return
        // Conteudo HTML puro ja traz as cores do tema dentro da propria pagina: re-tematizar
        // aqui reescreve a cor no meio do zoom e engasga a animacao de abertura/fechamento.
        val htmlPuro = !contemWebView(content)
        if(!htmlPuro && content.findViewWithTag<View>("wca_theme_manual")==null) TemaWca.instalarEm(content)
        // Rede de seguranca: qualquer rotulo desta janela passa pelo catalogo, mesmo
        // que quem montou o conteudo tenha esquecido de traduzir.
        TraducaoGlobal.vigiar(content)
        // Páginas HTML iniciam o zoom somente depois de terem conteúdo visível.
        val htmlDireto = contemWebView(content)
        if (htmlDireto || !IdiomaWca.animacoes(owner)) { content.alpha=1f;content.scaleX=1f;content.scaleY=1f }
        else zoom(content,true,ticket) {}
    }
    /** True durante a animacao de saida: evita tratar o voltar duas vezes. */
    fun isFechando(): Boolean = fechando
    override fun dismiss() {
        if (fechando) return
        fechando=true;val ticket=++sequencia
        val content=conteudo()
        if (!isShowing || content==null || owner.isFinishing || owner.isDestroyed || !IdiomaWca.animacoes(owner)) { finalizar();return }
        window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        zoom(content,false,ticket) { finalizar() }
        main.postDelayed({ if (ticket==sequencia) finalizar() },780)
    }
    private fun finalizar() {
        if (finalizado) return
        finalizado=true
        synchronized(abertos) { abertos.remove(this) }
        try { aoFechar() } finally {
            super.dismiss()
            window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        }
    }
}
