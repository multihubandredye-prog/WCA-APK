package com.wca.independente

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Aviso breve DENTRO do aplicativo (16/12, pedido do usuario: "nao deve ser exibido
 * na notificacao... alguma coisa dentro do proprio aplicativo, uma breve informacao,
 * foram 5 segundos").
 *
 * Nasceu para a porta da API: quando o aplicativo adota a porta seguinte livre
 * (3001, 3002, ...), a informacao aparece na propria tela por 5 segundos e some.
 * Nada vai para a gaveta de notificacoes.
 *
 * 1.1.156 (pedido de 18/12): todo aviso do aplicativo exibe o icone do WCA (o
 * robo) junto do texto -- inclusive os que antes eram Toast nativo, que nao tem
 * como mostrar imagem. Os toasts das telas WEB tambem levam o mesmo icone.
 */
object AvisoCurto {
    /** Tempo na tela, pedido literal do usuario: 5 segundos. */
    const val DURACAO_MS = 5_000L
    private val handler = Handler(Looper.getMainLooper())
    private var current: View? = null
    private val remove = Runnable { esconder() }

    fun show(context: Context, message: String) {
        handler.post {
            val activity = context as? Activity ?: return@post
            if (activity.isFinishing || activity.isDestroyed) return@post
            esconder()
            val densidade = activity.resources.displayMetrics.density
            // O aviso entra na janela que está por cima de todas agora: nunca
            // pode ficar atrás de um diálogo aberto (pedido de 20/12).
            // (21/12) So' gruda em janela que NAO esta' fechando: o aviso colado no
            // dialogo que fecha some junto em ~100 ms ("Midia baixada" piscava).
            val topEdge = DialogoAnimado.topEdge()
            val janelaTopo = if (topEdge is DialogoAnimado && (!topEdge.isShowing || topEdge.isFechando())) null
                else topEdge?.window?.decorView as? ViewGroup
            val tela = janelaTopo ?: activity.findViewById<ViewGroup>(android.R.id.content) ?: return@post
            val warning = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (12 * densidade).toInt(), (10 * densidade).toInt(),
                    (16 * densidade).toInt(), (10 * densidade).toInt()
                )
                background = GradientDrawable().apply {
                    cornerRadius = 20 * densidade
                    setColor(Color.parseColor("#F20D2230"))
                    setStroke((1 * densidade).toInt(), Color.parseColor("#B5FB2A"))
                }
            }
            val icon = ImageView(activity).apply {
                setImageResource(R.mipmap.ic_launcher_round)
                val lado = (26 * densidade).toInt()
                layoutParams = LinearLayout.LayoutParams(lado, lado).apply {
                    marginEnd = (10 * densidade).toInt()
                }
            }
            val label = TextView(activity).apply {
                text = message
                setTextColor(Color.parseColor("#B5FB2A"))
                Responsivo.tamanho(this, 13f)
                gravity = Gravity.CENTER_VERTICAL
            }
            warning.addView(icon)
            warning.addView(label)
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
            )
            params.setMargins((20 * densidade).toInt(), (48 * densidade).toInt(), (20 * densidade).toInt(), 0)
            tela.addView(warning, params)
            current = warning
            handler.removeCallbacks(remove)
            handler.postDelayed(remove, DURACAO_MS)
        }
    }

    private fun esconder() {
        val warning = current ?: return
        (warning.parent as? ViewGroup)?.removeView(warning)
        current = null
    }
}
