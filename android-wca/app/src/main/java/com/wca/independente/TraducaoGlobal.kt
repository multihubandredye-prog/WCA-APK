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
    fun ligar(raiz: View) = proteger { vigiar(raiz) }

    /** Traduz o que já existe e passa a vigiar o que for criado depois. */
    fun vigiar(raiz: View) = proteger {
        traduzir(raiz, raiz.context)
        if (raiz is ViewGroup) {
            if (raiz.getTag(TAG_VIGIADO) == null) {
                raiz.setTag(TAG_VIGIADO, true)
                val anterior = raiz.onHierarchyChangeListener
                raiz.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                    override fun onChildViewAdded(pai: ViewGroup?, filho: View?) {
                        if (filho != null) vigiar(filho)
                        anterior?.onChildViewAdded(pai, filho)
                    }
                    override fun onChildViewRemoved(pai: ViewGroup?, filho: View?) {
                        anterior?.onChildViewRemoved(pai, filho)
                    }
                })
            }
            for (i in 0 until raiz.childCount) vigiar(raiz.getChildAt(i))
        }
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

    private inline fun proteger(bloco: () -> Unit) {
        runCatching(bloco)
    }
}
