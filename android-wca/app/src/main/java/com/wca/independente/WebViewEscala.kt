package com.wca.independente

import android.annotation.SuppressLint
import android.webkit.WebView

/**
 * Configuração única dos WebViews de tela cheia (editor de perfis, aba de envios,
 * recebimentos).
 *
 * O `textZoom` é o ponto central da responsividade em outro aparelho: ele é a
 * "fonte do sistema" aplicada por CIMA do CSS. Se o aparelho estiver com fonte
 * grande (o Redmi Note 8 sai de fábrica com a MIUI em 110% ou mais), o Android
 * entrega ao WebView `textZoom` ~110 sem ninguém pedir — e aí o texto cresce,
 * os cards de altura fixa estouram e o layout "bagunça", mesmo com o CSS todo em
 * `rem`. O projeto de referência (NOTAS-GL) fixa `textZoom = 100` por isso.
 *
 * `useWideViewPort` + `loadWithOverviewMode` junto com o
 * `width=device-width,initial-scale=1` do meta viewport fazem a largura em CSS
 * coincidir com a largura real da janela em dp — sem isso, uma janela larga em
 * tablet (ou uma janela estreita como a do editor) mede em CSS px diferentes,
 * e o `vw` do CSS deixa de acompanhar o tamanho real.
 *
 * Não mexe em `javaScriptEnabled` nem em `domStorageEnabled`: cada tela decide.
 */
object WebViewEscala {
    /** Zoom de texto neutro: o CSS manda, não a "fonte do sistema". */
    const val TEXT_ZOOM = 100

    /**
     * O zoom aplicado: o neutro multiplicado pela escolha "Tamanho da interface".
     * As telas HTML medem em vw/rem e por isso não seguem a densidade (EscalaTela)
     * — o fator do usuário chega aqui, pelo textZoom, e tudo cresce junto.
     */
    private fun zoom(contexto: android.content.Context): Int =
        (TEXT_ZOOM * EscalaTela.escalaUsuario(contexto)).toInt()

    @SuppressLint("SetJavaScriptEnabled")
    fun telaCheia(web: WebView) {
        web.settings.apply {
            textZoom = zoom(web.context)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
        }
    }

    /**
     * Diálogos HTML: mesma base, sem `useWideViewPort`.
     *
     * Aqui a janela já é uma fração conhecida da tela (o `setLayout` de cada
     * diálogo), então deixar o WebView reprojetar a página muda a largura em CSS
     * e a fonte sai diferente da dos outros diálogos. O que importa é o `textZoom`:
     * com ele neutro, todos os diálogos ficam na mesma escala em qualquer aparelho.
     */
    fun dialog(web: WebView) {
        web.settings.apply {
            textZoom = zoom(web.context)
            builtInZoomControls = false
            displayZoomControls = false
        }
    }
}
