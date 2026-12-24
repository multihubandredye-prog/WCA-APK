package com.wca.independente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mensagem de texto para quem ligou com a caixa postal ativada (23/12, pedido
 * do usuário): na Caixa postal existe o campo "Mensagem para quem ligou"; se
 * ficar em branco nada é enviado, se preenchido o WCA manda o texto para o
 * número de quem ligou assim que a chamada chega — tanto faz se a chamada é
 * atendida com o recado, recusada ou encerrada automaticamente (segunda
 * palavra do usuário, 23/12: "nao e' so' quando o usuario recusar a chamada;
 * se ele ligar e tiver ativado para ser encerrado automaticamente ele tem que
 * receber a mensagem de texto").
 *
 * O texto fica guardado no aparelho e vale assim que digitado. O envio sai
 * pelo mesmo /send/message das tarefas de envio, pelo WhatsApp que recebeu a
 * chamada, uma única vez por chamada (o mesmo aviso pode chegar repetido do
 * atendimento automático). Cada tentativa deixa um recibo para a tela mostrar
 * se a mensagem saiu ou por que não saiu.
 */
object MensagemRecusa {
    private const val PREFS = "caixa_postal"
    private const val CHAVE_TEXTO = "mensagem_recusa"
    private const val CHAVE_AVISADAS = "recusa_avisadas"
    private const val CHAVE_ULTIMO = "recusa_ultimo"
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
     * Chamada recebida com a caixa postal ativada (ou recusada pela API):
     * envia a mensagem para quem ligou, uma única vez por chamada. [deviceId] é
     * o id do WhatsApp que recebeu a chamada; sem ele, a conta é localizada
     * pelos dígitos do evento.
     */
    fun aoReceberChamada(c: Context, callId: String, numero: String, conta: String, deviceId: String? = null) {
        val msg = texto(c).trim()
        if (msg.isEmpty()) return
        if (!callId.matches(Regex("[0-9A-Za-z._-]{1,200}"))) return
        val digitos = numero.filter { it.isDigit() }
        if (digitos.length !in 5..20) return
        synchronized(trava) {
            val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val avisadas = runCatching { JSONArray(prefs.getString(CHAVE_AVISADAS, "[]")) }.getOrDefault(JSONArray())
            for (i in 0 until avisadas.length()) if (avisadas.optString(i) == callId) return
            val device = deviceId?.takeIf { it.isNotBlank() } ?: dispositivoDaConta(c, conta)
            if (device == null) {
                registrar(c, false, digitos, "WhatsApp da chamada não encontrado entre os conectados.")
                return
            }
            val corpo = JSONObject().put("phone", "$digitos@s.whatsapp.net").put("message", msg).toString()
            val resultado = runCatching {
                val resposta = ApiLocal.requisicao(c, "POST", "/send/message", device, corpo)
                if (resposta.optString("code") == "SUCCESS") "" else resposta.optString("message").ifBlank { "A API não confirmou o envio." }
            }.getOrElse { it.message?.take(160) ?: it.javaClass.simpleName }
            if (resultado.isNotEmpty()) {
                registrar(c, false, digitos, resultado)
                return
            }
            registrar(c, true, digitos, "")
            val nova = JSONArray()
            nova.put(callId)
            for (i in 0 until avisadas.length()) {
                val antiga = avisadas.optString(i)
                if (antiga != callId && nova.length() < 60) nova.put(antiga)
            }
            prefs.edit().putString(CHAVE_AVISADAS, nova.toString()).apply()
        }
    }

    /** O recibo da última tentativa, para a tela da Caixa postal mostrar. */
    fun ultimoEnvio(c: Context): String = runCatching {
        val bruto = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_ULTIMO, "").orEmpty()
        if (bruto.isEmpty()) return@runCatching ""
        val r = JSONObject(bruto)
        val numero = r.optString("numero")
        val hora = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(r.optLong("quando")))
        if (r.optBoolean("ok")) {
            IdiomaWca.t(c, "Mensagem enviada para") + " " + numero + " · " + hora
        } else {
            val motivo = r.optString("erro").ifBlank { IdiomaWca.t(c, "A API não confirmou o envio.") }
            IdiomaWca.t(c, "Não foi possível enviar a mensagem:") + " " + motivo + " · " + hora
        }
    }.getOrDefault("")

    private fun registrar(c: Context, ok: Boolean, numero: String, erro: String) {
        runCatching {
            val json = JSONObject().put("ok", ok).put("numero", numero)
                .put("quando", System.currentTimeMillis()).put("erro", erro)
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CHAVE_ULTIMO, json.toString()).apply()
        }
    }

    /** O id do dispositivo conectado cujo número é o que recebeu a chamada. */
    private fun dispositivoDaConta(c: Context, conta: String): String? = runCatching {
        val digitos = conta.filter { it.isDigit() }
        if (digitos.isEmpty()) return@runCatching null
        val lista = ApiLocal.listaDispositivos(ApiLocal.requisicao(c, "GET", "/devices", leituraMs = 20_000))
        for (i in 0 until lista.length()) {
            val d = lista.optJSONObject(i) ?: continue
            val id = d.optString("id")
            val jid = d.optString("jid").takeUnless { it == "null" }.orEmpty()
            val phone = jid.substringBefore('@').substringBefore(':').filter { it.isDigit() }
            val bate = phone == digitos || id.filter { it.isDigit() } == digitos
            if (bate && d.optString("state").equals("logged_in", true) && id.isNotBlank()) return@runCatching id
        }
        null
    }.getOrNull()
}
