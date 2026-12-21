package com.wca.independente

import android.app.Dialog
import android.graphics.Color
import android.view.Gravity
import android.widget.TextView

/**
 * Título das caixas de confirmação nativas (AlertDialog): mesmo tamanho e cor do
 * título "Desabilitar WCA?" do DialogoWca — verde #b5fb2a, centralizado, na
 * medida 2.638889rem da moldura (pedido de 20/12). As páginas HTML repetem a
 * medida no CSS; aqui o cálculo espelha o mesmo rem do diálogo HTML
 * (raiz = clamp(5.2, 1.5% da largura da janela, 6.6) × textZoom do app).
 */
object TituloConfirmacao {
    fun aplicar(dialogo: Dialog) {
        val contexto = dialogo.context
        val id = contexto.resources.getIdentifier("alertTitle", "id", "android")
        val titulo = (if (id != 0) dialogo.findViewById<TextView>(id) else null) ?: return
        titulo.setTextColor(Color.parseColor("#b5fb2a"))
        titulo.gravity = Gravity.CENTER
        val m = contexto.resources.displayMetrics
        val telaDp = m.widthPixels / m.density
        val janelaDp = minOf(480f, telaDp - 32f)
        val raiz = minOf(6.6f, maxOf(5.2f, janelaDp * 0.015f))
        Responsivo.tamanho(titulo, 2.638889f * raiz * EscalaTela.escalaUsuario(contexto))
    }
}
