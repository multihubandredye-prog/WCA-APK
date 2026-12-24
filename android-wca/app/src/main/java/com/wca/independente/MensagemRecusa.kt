package com.wca.independente

import android.content.Context
import android.media.MediaMetadataRetriever
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Mensagem de texto para quem ligou com a caixa postal ativada (23/12, pedido
 * do usuário): na Caixa postal existe o campo "Mensagem para quem ligou"; se
 * ficar em branco nada é enviado, se preenchido o WCA manda o texto para o
 * número de quem ligou.
 *
 * Quando enviar (terceira palavra do usuário, 23/12: "mandar mensagem quando
 * usuário desligar, quando a gravação for finalizada, ou a qualquer momento...
 * colocar um tempo entre 5 segundos e 30 segundos"):
 *  - "desligar" (padrão): quando a chamada termina;
 *  - "gravacao": quando o recado termina de tocar (contado pela duração do
 *    áudio); se a chamada acabar antes, sai no fim da chamada;
 *  - "ligar": X segundos depois que a chamada chega, com X de 5 a 30.
 *
 * O texto e as opções ficam guardados no aparelho e valem assim que mudados.
 * O envio sai pelo mesmo /send/message das tarefas de envio, pelo WhatsApp que
 * recebeu a chamada, uma única vez por chamada (o mesmo aviso pode chegar
 * repetido do atendimento automático). Cada tentativa deixa um recibo para a
 * tela mostrar se a mensagem saiu ou por que não saiu.
 */
object MensagemRecusa {
    private const val PREFS = "caixa_postal"
    private const val CHAVE_TEXTO = "mensagem_recusa"
    private const val CHAVE_AVISADAS = "recusa_avisadas"
    private const val CHAVE_ULTIMO = "recusa_ultimo"
    private const val CHAVE_QUANDO = "recusa_quando"
    private const val CHAVE_ESPERA = "recusa_espera"
    private val trava = Any()
    private val agenda by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "WCA-recusa").apply { isDaemon = true } }
    }
    private class Pendente(val numero: String, val conta: String, val deviceId: String?, var futuro: ScheduledFuture<*>? = null)
    private val pendentes = ConcurrentHashMap<String, Pendente>()

    /** O texto configurado; vazio = nada é enviado. */
    fun texto(c: Context): String = runCatching {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_TEXTO, "").orEmpty()
    }.getOrDefault("")

    /** Guarda o texto do campo (500 caracteres, como o campo da tela). */
    fun salvar(c: Context, valor: String) {
        val limpo = valor.trim().take(500)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CHAVE_TEXTO, limpo).apply()
    }

    /** Quando enviar: "desligar", "gravacao" ou "ligar". */
    fun quando(c: Context): String = runCatching {
        val v = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_QUANDO, "desligar").orEmpty()
        if (v == "gravacao" || v == "ligar") v else "desligar"
    }.getOrDefault("desligar")

    /** A espera da opção "assim que ligar": de 5 a 30 segundos. */
    fun espera(c: Context): Int = runCatching {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(CHAVE_ESPERA, 5)
    }.getOrDefault(5).let { if (it in 5..30) it else 5 }

    /** Guarda as duas opções juntas (a tela chama a cada toque). */
    fun salvarOpcoes(c: Context, novoQuando: String, novaEspera: Int) {
        val q = if (novoQuando == "gravacao" || novoQuando == "ligar") novoQuando else "desligar"
        val e = if (novaEspera in 5..30) novaEspera else 5
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(CHAVE_QUANDO, q).putInt(CHAVE_ESPERA, e).apply()
    }

    /**
     * Chamada recebida com a caixa postal ativada (ou recusada pela API):
     * marca quando a mensagem sai, conforme a opção escolhida. [deviceId] é o
     * id do WhatsApp que recebeu a chamada; sem ele, a conta é localizada
     * pelos dígitos do evento.
     */
    fun aoReceberChamada(c: Context, callId: String, numero: String, conta: String, deviceId: String? = null) {
        val msg = texto(c).trim()
        if (msg.isEmpty()) return
        if (!callId.matches(Regex("[0-9A-Za-z._-]{1,200}"))) return
        val digitos = numero.filter { it.isDigit() }
        if (digitos.length !in 5..20) return
        synchronized(trava) {
            if (jaAvisado(c, callId) || pendentes.containsKey(callId)) return
            val dados = Pendente(digitos, conta, deviceId)
            when (quando(c)) {
                // Assim que ligar: X segundos depois que a chamada chega.
                "ligar" -> {
                    val segundos = espera(c).toLong()
                    dados.futuro = agenda.schedule({ enviar(c, callId, dados) }, segundos, TimeUnit.SECONDS)
                    pendentes[callId] = dados
                }
                // Quando a gravação terminar de tocar: a duração do áudio diz a
                // hora; se a chamada acabar antes (ou nem houver gravação, como
                // na recusa), o fim da chamada dispara na hora.
                "gravacao" -> {
                    val atraso = atrasoDaGravacao(c, conta, deviceId) + 1000L
                    dados.futuro = agenda.schedule({ enviar(c, callId, dados) }, atraso, TimeUnit.MILLISECONDS)
                    pendentes[callId] = dados
                }
                // Quando desligar: espera o fim da chamada de verdade; se o aviso
                // de fim se perder, sai depois da gravação com uma margem.
                else -> {
                    val atraso = atrasoDaGravacao(c, conta, deviceId) + 20_000L
                    dados.futuro = agenda.schedule({ enviar(c, callId, dados) }, atraso, TimeUnit.MILLISECONDS)
                    pendentes[callId] = dados
                }
            }
        }
    }

    /** A chamada terminou: se havia mensagem esperando, sai agora. */
    fun aoEncerrarChamada(c: Context, callId: String) {
        if (callId.isEmpty()) return
        synchronized(trava) {
            val dados = pendentes.remove(callId) ?: return
            dados.futuro?.cancel(false)
            enviar(c, callId, dados)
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

    private fun jaAvisado(c: Context, callId: String): Boolean = runCatching {
        val avisadas = JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_AVISADAS, "[]"))
        for (i in 0 until avisadas.length()) if (avisadas.optString(i) == callId) return@runCatching true
        false
    }.getOrDefault(false)

    private fun enviar(c: Context, callId: String, dados: Pendente) {
        synchronized(trava) {
            if (jaAvisado(c, callId)) return
            val msg = texto(c).trim()
            if (msg.isEmpty()) return
            val device = dados.deviceId?.takeIf { it.isNotBlank() } ?: dispositivoDaConta(c, dados.conta)
            if (device == null) {
                registrar(c, false, dados.numero, "WhatsApp da chamada não encontrado entre os conectados.")
                return
            }
            val corpo = JSONObject().put("phone", "${dados.numero}@s.whatsapp.net").put("message", msg).toString()
            val resultado = runCatching {
                val resposta = ApiLocal.requisicao(c, "POST", "/send/message", device, corpo)
                if (resposta.optString("code") == "SUCCESS") "" else resposta.optString("message").ifBlank { "A API não confirmou o envio." }
            }.getOrElse { it.message?.take(160) ?: it.javaClass.simpleName }
            if (resultado.isNotEmpty()) {
                registrar(c, false, dados.numero, resultado)
                return
            }
            registrar(c, true, dados.numero, "")
            val avisadas = runCatching { JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHAVE_AVISADAS, "[]")) }.getOrDefault(JSONArray())
            val nova = JSONArray()
            nova.put(callId)
            for (i in 0 until avisadas.length()) {
                val antiga = avisadas.optString(i)
                if (antiga != callId && nova.length() < 60) nova.put(antiga)
            }
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CHAVE_AVISADAS, nova.toString()).apply()
        }
    }

    /**
     * Quanto tempo o recado leva para terminar de tocar: a espera para atender
     * (política da API) mais a duração do áudio que a caixa postal toca. Sem
     * como saber, zero — o fim da chamada cobre.
     */
    private fun atrasoDaGravacao(c: Context, conta: String, deviceId: String?): Long {
        val device = deviceId?.takeIf { it.isNotBlank() } ?: dispositivoDaConta(c, conta) ?: return 0L
        val esperaAtender = runCatching {
            val resposta = ApiLocal.requisicao(c, "GET", "/call/auto-policy", device, leituraMs = 10_000)
            resposta.optJSONObject("results")?.optInt("answer_delay_seconds", 0)?.toLong()?.times(1000L) ?: 0L
        }.getOrDefault(0L).coerceIn(0L, 15_000L)
        val audio = runCatching {
            val f = File(com.wca.independente.Preparacao.root(c), "wca-runtime/.env")
            val text = f.takeIf { it.isFile }?.readText().orEmpty()
            Regex("(?m)^[ \\t]*WHATSAPP_AUTO_ANSWER_AUDIO[ \\t]*=([^\\r\\n]*)")
                .find(text)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"")
        }.getOrNull().orEmpty()
        val duracao = runCatching {
            if (audio.isEmpty()) 0L else {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(audio)
                    (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
                } finally { runCatching { r.release() } }
            }
        }.getOrDefault(0L).coerceIn(0L, 300_000L)
        return esperaAtender + duracao
    }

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
