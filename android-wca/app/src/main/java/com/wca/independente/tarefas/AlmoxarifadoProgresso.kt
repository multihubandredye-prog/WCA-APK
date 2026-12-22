package com.wca.independente.tarefas

import org.json.JSONArray
import org.json.JSONObject

/**
 * Guarda o que a janela de progresso ja mostrou para o envio NUNCA recomecar do zero.
 *
 * O problema real: ao fechar a aba ENVIOS (ou trocar de tela), a WebView era destruida
 * e a janela voltava em 0% com as linhas vazias -- mesmo com o envio continuando no
 * Android ou ja concluido. Aqui ficam as chamadas de tela (sendFase, queryProgresso,
 * sendOperation, sendQuery...) e a tela as reaplica quando reabrir.
 *
 * Nao e o estado do Android: e so o que a tela mostrou. O envio em si continua rodando
 * no worker da Activity.
 */
object AlmoxarifadoProgresso {
    private const val MAX_LINHAS = 1500

    /** "consulta" (031/029/030) ou "envio". */
    @Volatile var mode: String = ""
        private set
    @Volatile var rodando: Boolean = false
        private set
    /** Chamadas JS que reproduzem a janela, na ordem em que chegaram. */
    private val rows = ArrayList<String>()
    private val lock = Any()

    fun limpar() = synchronized(lock) { rows.clear(); mode = ""; rodando = false }

    fun definirModo(m: String) { synchronized(lock) { mode = m } }

    fun start(m: String) = synchronized(lock) { rows.clear(); mode = m; rodando = true }

    fun terminar() { rodando = false }

    /** Guarda a chamada que a tela recebeu (ja pronta para ser reexecutada). */
    fun save(js: String) {
        synchronized(lock) {
            if (rows.size >= MAX_LINHAS) return
            rows.add(js.replace("\n", " "))
        }
    }

    fun empty(): Boolean = synchronized(lock) { rows.isEmpty() }

    /** Devolve o script que redesenha a janela inteira, ou vazio se nada aconteceu. */
    fun roteiro(): String = synchronized(lock) {
        if (rows.isEmpty()) return ""
        val parts = JSONArray()
        rows.forEach { parts.put(it) }
        JSONObject()
            .put("mode", mode)
            .put("rodando", rodando)
            .put("chamadas", parts)
            .toString()
    }
}
