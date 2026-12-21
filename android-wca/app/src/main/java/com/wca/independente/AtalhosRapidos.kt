package com.wca.independente

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Fileira única de acesso às telas que não são aba fixa: Envios, Perfis e
 * Recebimentos. Os atalhos chamam os MESMOS métodos da tela (janelas que já
 * existem); nenhuma tela nova nasceu por causa deles.
 *
 * Os atalhos chamam os MESMOS métodos da tela (aba, janelas e diálogos que já
 * existem); nenhuma tela nova nasceu por causa deles.
 */
class AtalhosRapidos(context: Context, private val aoTocar: (String) -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).toInt()

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(13), dp(16), dp(13))
        background = TemaWca.pintarDesenho(context, GradientDrawable().apply {
            cornerRadius = dp(18).toFloat(); setColor(0xff0a1822.toInt())
            setStroke(dp(1).coerceAtLeast(1), 0xff285464.toInt())
        })
        addView(TextView(context).apply {
            text = IdiomaWca.t(context, "Telas"); Responsivo.tamanho(this, 11f); letterSpacing = .14f
            setTextColor(TemaWca.adaptar(context, 0xff8ba7ae.toInt(), true)); setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(9))
        })
        val linha = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // id, ícone, rótulo. "novo" abre ENVIOS, que é onde a tela de envio mora.
        // Agora são os TRÊS ÚNICOS caminhos para Envios, Perfis e Recebimentos:
        // a fileira de abas ficou com INSTALAÇÃO e CONEXÕES (as que trocam o
        // conteúdo do cartão). Por isso esta fileira fica visível nas duas abas —
        // sem ela, essas telas ficariam inalcançáveis na aba CONEXÕES.
        val pecas = listOf(
            Triple("envios", R.drawable.ic_atalho_envios, "Envios"),
            Triple("perfis", R.drawable.ic_atalho_perfis, "Perfis"),
            Triple("recebimentos", R.drawable.ic_atalho_recebimentos, "Recebimentos")
        )
        pecas.forEachIndexed { i, (id, icone, rotulo) ->
            if (i > 0) linha.addView(View(context).apply { setBackgroundColor(TemaWca.adaptar(context, 0xff25404a.toInt(), true)) },
                LayoutParams(dp(1).coerceAtLeast(1), dp(34)))
            val peca = LinearLayout(context).apply {
                orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true; isFocusable = true
                contentDescription = IdiomaWca.t(context, rotulo)
                setPadding(dp(2), 0, dp(2), 0)
                setOnClickListener { aoTocar(id) }
            }
            val ic = ImageView(context).apply {
                setImageResource(icone)
                setColorFilter(TemaWca.acento(context, 0xffb5fb2a.toInt()))
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            peca.addView(ic, LayoutParams(dp(24), dp(24)))
            peca.addView(TextView(context).apply {
                text = IdiomaWca.t(context, rotulo); Responsivo.tamanho(this, 10.5f)
                setTextColor(TemaWca.adaptar(context, 0xffe3f1ed.toInt(), true))
                gravity = Gravity.CENTER; maxLines = 1
                setPadding(0, dp(5), 0, 0)
            })
            linha.addView(peca, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(linha)
    }
}
