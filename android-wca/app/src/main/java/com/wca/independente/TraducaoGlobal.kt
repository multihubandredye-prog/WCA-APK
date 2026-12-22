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
    fun turnOn(root: View) { proteger { vigiar(root) } }

    /**
     * Traduz o que já existe e passa a vigiar o que for criado depois.
     *
     * O listener é uma única instância reaproveitada em toda a árvore. O Android
     * não tem getter para ler o listener atual e nenhuma tela deste projeto usa
     * um, então nada é perdido ao instalar o gancho.
     */
    fun vigiar(root: View) { proteger { visitar(root) } }

    private fun visitar(root: View) {
        traduzir(root, root.context)
        if (root !is ViewGroup) return
        if (root.getTag(TAG_VIGIADO) == null) {
            root.setTag(TAG_VIGIADO, true)
            root.setOnHierarchyChangeListener(observador)
        }
        for (i in 0 until root.childCount) visitar(root.getChildAt(i))
    }

    // A assinatura do Android usa View nos DOIS lados (nao ViewGroup).
    private val observador = object : ViewGroup.OnHierarchyChangeListener {
        override fun onChildViewAdded(pai: View?, filho: View?) {
            val new = filho ?: return
            proteger { visitar(new) }
        }
        override fun onChildViewRemoved(pai: View?, filho: View?) {}
    }

    private fun traduzir(v: View, contexto: Context) {
        if (v !is TextView) return
        val current = v.text?.toString().orEmpty()
        if (current.isNotEmpty() && current != v.getTag(TAG_ORIGINAL)) {
            v.setTag(TAG_ORIGINAL, current)
            val new = IdiomaWca.t(contexto, current)
            if (new != current) v.text = new
        }
        if (v is EditText) {
            val hint = v.hint?.toString().orEmpty()
            if (hint.isNotEmpty()) {
                val new = IdiomaWca.t(contexto, hint)
                if (new != hint) v.hint = new
            }
        }
    }

    private fun proteger(block: () -> Unit) {
        try { block() } catch (_: Throwable) { /* a tela continua como estava */ }
    }
}
