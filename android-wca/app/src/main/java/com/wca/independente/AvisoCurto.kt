package com.wca.independente

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Aviso breve DENTRO do aplicativo (16/12, pedido do usuario: "nao deve ser exibido
 * na notificacao... alguma coisa dentro do proprio aplicativo, uma breve informacao,
 * foram 5 segundos").
 *
 * Nasceu para a porta da API: quando o aplicativo adota a porta seguinte livre
 * (3001, 3002, ...), a informacao aparece na propria tela por 5 segundos e some.
 * Nada vai para a gaveta de notificacoes.
 */
object AvisoCurto {
    /** Tempo na tela, pedido literal do usuario: 5 segundos. */
    const val DURACAO_MS = 5_000L
    private val handler = Handler(Looper.getMainLooper())
    private var atual: TextView? = null
    private val remover = Runnable { esconder() }

    fun mostrar(activity: Activity, texto: String) {
        handler.post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            esconder()
            val densidade = activity.resources.displayMetrics.density
            val tela = activity.findViewById<ViewGroup>(android.R.id.content) ?: return@post
            val aviso = TextView(activity)
            aviso.text = texto
            aviso.setTextColor(Color.parseColor("#B5FB2A"))
            aviso.textSize = 13f
            aviso.gravity = Gravity.CENTER
            aviso.setPadding(
                (16 * densidade).toInt(), (12 * densidade).toInt(),
                (16 * densidade).toInt(), (12 * densidade).toInt()
            )
            aviso.background = GradientDrawable().apply {
                cornerRadius = 20 * densidade
                setColor(Color.parseColor("#F20D2230"))
                setStroke((1 * densidade).toInt(), Color.parseColor("#B5FB2A"))
            }
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
            )
            params.setMargins((20 * densidade).toInt(), (48 * densidade).toInt(), (20 * densidade).toInt(), 0)
            tela.addView(aviso, params)
            atual = aviso
            handler.removeCallbacks(remover)
            handler.postDelayed(remover, DURACAO_MS)
        }
    }

    private fun esconder() {
        val aviso = atual ?: return
        (aviso.parent as? ViewGroup)?.removeView(aviso)
        atual = null
    }
}
