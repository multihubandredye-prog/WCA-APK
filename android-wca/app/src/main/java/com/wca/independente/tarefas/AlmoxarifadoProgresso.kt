package com.wca.independente.tarefas

import org.json.JSONArray
import org.json.JSONObject

/**
 * Guarda o que a janela de progresso ja mostrou para o envio NUNCA recomecar do zero.
 *
 * O problema real: ao fechar a aba ENVIOS (ou trocar de tela), a WebView era destruida
 * e a janela voltava em 0% com as linhas vazias -- mesmo com o envio continuando no
 * Android ou ja concluido. Aqui ficam as chamadas de tela (envioFase, consultaProgresso,
 * envioOperacao, envioConsultas...) e a tela as reaplica quando reabrir.
 *
 * Nao e o estado do Android: e so o que a tela mostrou. O envio em si continua rodando
 * no worker da Activity.
 */
object AlmoxarifadoProgresso {
    private const val MAX_LINHAS = 1500

    /** "consulta" (031/029/030) ou "envio". */
    @Volatile var modo: String = ""
        private set
    @Volatile var rodando: Boolean = false
        private set
    /** Chamadas JS que reproduzem a janela, na ordem em que chegaram. */
    private val linhas = ArrayList<String>()
    private val lock = Any()

    fun limpar() = synchronized(lock) { linhas.clear(); modo = ""; rodando = false }

    fun definirModo(m: String) { synchronized(lock) { modo = m } }

    fun iniciar(m: String) = synchronized(lock) { linhas.clear(); modo = m; rodando = true }

    fun terminar() { rodando = false }

    /** Guarda a chamada que a tela recebeu (ja pronta para ser reexecutada). */
    fun guardar(js: String) {
        synchronized(lock) {
            if (linhas.size >= MAX_LINHAS) return
            linhas.add(js.replace("\n", " "))
        }
    }

    fun vazio(): Boolean = synchronized(lock) { linhas.isEmpty() }

    /** Devolve o script que redesenha a janela inteira, ou vazio se nada aconteceu. */
    fun roteiro(): String = synchronized(lock) {
        if (linhas.isEmpty()) return ""
        val partes = JSONArray()
        linhas.forEach { partes.put(it) }
        JSONObject()
            .put("modo", modo)
            .put("rodando", rodando)
            .put("chamadas", partes)
            .toString()
    }
}
