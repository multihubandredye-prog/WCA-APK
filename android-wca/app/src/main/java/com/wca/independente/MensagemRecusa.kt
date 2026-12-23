package com.wca.independente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Mensagem de texto para quem ligou e teve a chamada recusada (23/12, pedido
 * do usuário): na Caixa postal existe o campo "Mensagem para quem ligou"; se
 * ficar em branco nada é enviado, se preenchido o WCA manda o texto para o
 * número de quem ligou assim que a chamada é recusada.
 *
 * Quem recusa é a API (a recusa automática de todas as chamadas ou o
 * encerramento das chamadas de vídeo pela caixa postal) e ela marca a oferta
 * com AutoRejected; o aviso chega ao aplicativo pelo webhook de chamada e é
 * daqui que sai a resposta — pelo mesmo /send/message das tarefas de envio.
 * Cada chamada recebe a mensagem uma única vez (o mesmo aviso pode chegar
 * repetido do atendimento automático).
 */
object MensagemRecusa {
    private const val PREFS = "caixa_postal"
    private const val CHAVE_TEXTO = "mensagem_recusa"
    private const val CHAVE_AVISADAS = "recusa_avisadas"
    private val trava = Any()

    /** O texto configurado; vazio = nada é enviado. */
    fun texto(c: Context): String = runCatching {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_TEXTO, "").orEmpty()
    }.getOrDefault("")

    /** Guarda o texto do campo (500 caracteres, como o campo da tela). */
    fun salvar(c: Context, valor: String) {
        val limpo = valor.trim().take(500)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CHAVE_TEXTO, limpo).apply()
    }

    /**
     * Chamada recusada: envia a mensagem para quem ligou, uma única vez por
     * chamada. [deviceId] é o id do WhatsApp que recebeu a chamada; sem ele, a
     * conta é localizada pelos dígitos do evento.
     */
    fun aoRecusarChamada(c: Context, callId: String, numero: String, conta: String, deviceId: String? = null) {
        val msg = texto(c).trim()
        if (msg.isEmpty()) return
        if (!callId.matches(Regex("[0-9A-Za-z._-]{1,200}"))) return
        val digitos = numero.filter { it.isDigit() }
        if (digitos.length !in 5..20) return
        synchronized(trava) {
            val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val avisadas = runCatching { JSONArray(prefs.getString(CHAVE_AVISADAS, "[]")) }.getOrDefault(JSONArray())
            for (i in 0 until avisadas.length()) if (avisadas.optString(i) == callId) return
            val device = deviceId?.takeIf { it.isNotBlank() } ?: dispositivoDaConta(c, conta) ?: return
            val corpo = JSONObject().put("phone", "$digitos@s.whatsapp.net").put("message", msg).toString()
            val enviado = runCatching {
                val resposta = ApiLocal.requisicao(c, "POST", "/send/message", device, corpo)
                resposta.optString("code") == "SUCCESS"
            }.getOrDefault(false)
            if (!enviado) return
            val nova = JSONArray()
            nova.put(callId)
            for (i in 0 until avisadas.length()) {
                val antiga = avisadas.optString(i)
                if (antiga != callId && nova.length() < 60) nova.put(antiga)
            }
            prefs.edit().putString(CHAVE_AVISADAS, nova.toString()).apply()
        }
    }

    /** O id do dispositivo conectado cujo número é o que recebeu a chamada. */
    private fun dispositivoDaConta(c: Context, conta: String): String? = runCatching {
        val digitos = conta.filter { it.isDigit() }
        if (digitos.isEmpty()) return@runCatching null
        val lista = ApiLocal.listaDispositivos(ApiLocal.requisicao(c, "GET", "/devices", leituraMs = 20_000))
        for (i in 0 until lista.length()) {
            val d = lista.optJSONObject(i) ?: continue
            val jid = d.optString("jid").takeUnless { it == "null" }.orEmpty()
            val phone = jid.substringBefore('@').substringBefore(':').filter { it.isDigit() }
            if (phone == digitos && d.optString("state").equals("logged_in", true)) {
                return@runCatching d.optString("id").takeIf { it.isNotBlank() }
            }
        }
        null
    }.getOrNull()
}
