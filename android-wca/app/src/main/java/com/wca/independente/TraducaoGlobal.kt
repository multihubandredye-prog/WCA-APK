package com.wca.independente

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

/**
 * Rede de segurança da tradução.
 *
 * Antes, cada tela precisava lembrar de envolver o texto em `IdiomaWca.t(...)`.
 * Quando alguém esquecia, a frase aparecia em português mesmo com o aplicativo
 * em inglês. Em vez de caçar centenas de chamadas, o aplicativo passa a vigiar
 * a árvore de views: toda View que entra em uma janela (agora ou depois) tem o
 * texto passado pelo catálogo do idioma.
 *
 * Regras:
 * - só troca quando o catálogo conhece a frase INTEIRA — texto do usuário
 *   (mensagem, número, nome de conexão) nunca é tocado;
 * - a frase já ajustada fica guardada na tag da View: o gancho não se repete
 *   nem entra em laço, porque o listener dispara a cada add/remove de child;
 * - o `hint` dos editores segue a mesma regra;
 * - se algo falhar, a tela continua como está: o gancho nunca derruba a UI.
 */
object TraducaoGlobal {
    private const val TAG_ORIGINAL = 0x7f0f0001
    private const val TAG_VIGIADO = 0x7f0f0002

    /** Liga o gancho na árvore inteira (chamar logo depois do setContentView). */
    fun ligar(raiz: View) { proteger { vigiar(raiz) } }

    /**
     * Traduz o que já existe e passa a vigiar o que for criado depois.
     *
     * O listener é uma única instância reaproveitada em toda a árvore. O Android
     * não tem getter para ler o listener atual e nenhuma tela deste projeto usa
     * um, então nada é perdido ao instalar o gancho.
     */
    fun vigiar(raiz: View) { proteger { visitar(raiz) } }

    private fun visitar(raiz: View) {
        traduzir(raiz, raiz.context)
        if (raiz !is ViewGroup) return
        if (raiz.getTag(TAG_VIGIADO) == null) {
            raiz.setTag(TAG_VIGIADO, true)
            raiz.setOnHierarchyChangeListener(observador)
        }
        for (i in 0 until raiz.childCount) visitar(raiz.getChildAt(i))
    }

    // A assinatura do Android usa View nos DOIS lados (nao ViewGroup).
    private val observador = object : ViewGroup.OnHierarchyChangeListener {
        override fun onChildViewAdded(pai: View?, filho: View?) {
            val novo = filho ?: return
            proteger { visitar(novo) }
        }
        override fun onChildViewRemoved(pai: View?, filho: View?) {}
    }

    private fun traduzir(v: View, contexto: Context) {
        if (v !is TextView) return
        val atual = v.text?.toString().orEmpty()
        if (atual.isNotEmpty() && atual != v.getTag(TAG_ORIGINAL)) {
            v.setTag(TAG_ORIGINAL, atual)
            val novo = IdiomaWca.t(contexto, atual)
            if (novo != atual) v.text = novo
        }
        if (v is EditText) {
            val dica = v.hint?.toString().orEmpty()
            if (dica.isNotEmpty()) {
                val nova = IdiomaWca.t(contexto, dica)
                if (nova != dica) v.hint = nova
            }
        }
    }

    private fun proteger(bloco: () -> Unit) {
        try { bloco() } catch (_: Throwable) { /* a tela continua como estava */ }
    }
}
