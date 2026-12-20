package com.wca.independente.receiver

import android.content.Context
import android.util.AtomicFile
import com.wca.independente.Preparacao
import com.wca.independente.tarefas.AgendaContatos
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Registro das chamadas que a caixa postal atendeu e encerrou (1.1.180, pedido
 * de 20/12: "ir armazenando as ligações recebidas quando ela está ativada...
 * nome, número... com seu respectivo horário... chamadas que foram encerradas",
 * para o usuario poder retornar depois -- o caso da reuniao).
 *
 * O webhook da API entrega call.offer (a oferta: quem ligou, o tipo e a hora) e
 * call.terminate (o fim: o parceiro em TerminatedBy, o motivo em ShutdownCauser
 * -- ver InterpretadorEvento.lerChamada). Os dois se encontram pelo CallID; sem
 * a oferta (aplicativo aberto no meio da chamada) o fim ainda vira linha, com o
 * tipo em branco. A oferta fica PENDENTE ate' o fim chegar: so' o fim e'
 * registrado, que e' o que o pedido pediu.
 *
 * Guarda so' enquanto a caixa postal esta' ATIVADA (o .env diz), cobrindo os
 * dois lados da corrida: oferta com ela ligada OU fim com ela ligada. As
 * ofertas repetidas do auto-atendimento caem na mesma chave (CallID) e a gravação
 * roda numa thread propria: o webhook responde 200 na hora e o PhoneLookup da
 * agenda fica longe da fila do recebimento.
 */
object RegistroChamadas {
    /** O que fica guardado; passar disso recomeça do mais recente. */
    private const val MAX = 200
    /** Ofertas sem fim ainda; tambem evita duplicar a mesma oferta. */
    private const val MAX_PENDENTES = 50
    private val lock = Any()
    private val fila by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "WCA-chamadas").apply { isDaemon = true } }
    }
    private val pendentes = LinkedHashMap<String, JSONObject>()
    /** Fins ja' registrados: o webhook repete avisos e o fim repetido nao duplica linha. */
    private val encerradas = LinkedHashMap<String, Boolean>()

    private fun arquivo(c: Context) = File(c.filesDir, "audio-call/chamadas.json")

    /** O evento cru do receiver; so' as chamadas interessam. */
    fun receber(context: Context, event: JSONObject) {
        val body = event.optJSONObject("dados")?.optJSONObject("body") ?: return
        val tipo = body.optString("Event")
        if (tipo != "call.offer" && tipo != "call.terminate") return
        val p = body.optJSONObject("Payload") ?: return
        val app = context.applicationContext
        runCatching { fila.execute { runCatching { tratar(app, body, p, tipo) } } }
    }

    private fun digitos(jid: String): String =
        jid.substringBefore('@').substringBefore(':').filter { it.isDigit() }

    /** A caixa postal esta' ATIVADA neste instante? */
    private fun caixaAtiva(c: Context): Boolean = runCatching {
        val f = File(Preparacao.raiz(c), "wca-runtime/.env")
        val texto = f.takeIf { it.isFile }?.readText().orEmpty()
        Regex("(?m)^[ \\t]*WHATSAPP_AUTO_ANSWER_CALL[ \\t]*=([^\\r\\n]*)")
            .find(texto)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"") == "true"
    }.getOrDefault(false)

    /** O carimbo do evento: o corpo vale mais que o payload (ver lerChamada). */
    private fun carimbo(body: JSONObject, p: JSONObject): Long {
        fun de(iso: String): Long = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)
        val a = de(body.optString("Timestamp")); if (a > 0) return a
        val b = de(p.optString("Timestamp")); if (b > 0) return b
        val n = p.opt("Timestamp")
        if (n is Number) return n.toLong() * 1000L
        return System.currentTimeMillis()
    }

    private fun tratar(c: Context, body: JSONObject, p: JSONObject, evento: String) {
        val conta = digitos(body.optString("DeviceID"))
        val id = p.optString("CallID").ifBlank { p.optString("ID") }.ifBlank { "s" + System.nanoTime() }
        val instante = carimbo(body, p)
        if (evento == "call.offer") {
            val de = digitos(p.optString("From"))
            val tipo = p.optString("CallType").trim().lowercase()
            val ativo = caixaAtiva(c)
            synchronized(lock) {
                if (de.isNotEmpty()) {
                    val oferta = JSONObject()
                        .put("num", de)
                        .put("tipo", tipo)
                        .put("ini", instante)
                        .put("conta", conta)
                        .put("auto", p.optBoolean("AutoRejected", false))
                        .put("ativo", ativo)
                    pendentes[id] = oferta
                    while (pendentes.size > MAX_PENDENTES) pendentes.remove(pendentes.keys.first())
                }
                // As duas entregas sao independentes: o fim pode chegar ANTES da
                // oferta, e a linha ja gravada se completa quando ela chega.
                completarAtrasadas(c, id, tipo, instante)
            }
            return
        }
        val ativo = caixaAtiva(c)
        val oferta = synchronized(lock) {
            if (encerradas.containsKey(id)) return
            encerradas[id] = true
            while (encerradas.size > MAX_PENDENTES) encerradas.remove(encerradas.keys.first())
            pendentes.remove(id)
        }
        if (!(ativo || oferta?.optBoolean("ativo") == true)) return
        // No fim, quem ligou vem em TerminatedBy (o JID do parceiro).
        val de = digitos(p.optString("TerminatedBy")).ifBlank { oferta?.optString("num").orEmpty() }
        if (de.isEmpty()) return
        val linha = JSONObject()
            .put("id", id)
            .put("num", de)
            .put("nome", runCatching { AgendaContatos.nome(c, de) }.getOrDefault(""))
            .put("tipo", oferta?.optString("tipo").orEmpty())
            .put("ini", oferta?.optLong("ini")?.takeIf { it > 0 } ?: instante)
            .put("fim", instante)
            .put("conta", oferta?.optString("conta").orEmpty().ifBlank { conta })
            .put("auto", oferta?.optBoolean("auto") ?: false)
            .put("motivo", p.optString("ShutdownCauser").trim().take(60))
        synchronized(lock) { guardar(c, linha) }
    }

    /** O fim chegou antes da oferta: a linha gravada se completa quando ela chega. */
    private fun completarAtrasadas(c: Context, id: String, tipo: String, ini: Long) {
        if (id.isEmpty() || tipo.isEmpty()) return
        val arr = ler(c)
        for (i in 0 until minOf(arr.length(), 5)) {
            val x = arr.optJSONObject(i) ?: continue
            if (x.optString("id") == id && x.optString("tipo").isEmpty()) {
                x.put("tipo", tipo).put("ini", ini)
                escrever(c, arr)
                return
            }
        }
    }

    private fun guardar(c: Context, linha: JSONObject) {
        val arr = ler(c)
        val novo = JSONArray()
        novo.put(linha)
        var i = 0
        while (i < arr.length() && novo.length() < MAX) {
            val x = arr.optJSONObject(i)
            if (x != null) novo.put(x)
            i++
        }
        escrever(c, novo)
    }

    /** As chamadas registradas, a mais recente primeiro. */
    fun listar(c: Context): JSONArray = synchronized(lock) { ler(c) }

    private fun ler(c: Context): JSONArray = runCatching {
        val f = arquivo(c)
        if (!f.isFile) JSONArray() else JSONArray(f.readText())
    }.getOrDefault(JSONArray())

    private fun escrever(c: Context, arr: JSONArray) {
        val alvo = arquivo(c)
        val dir = alvo.parentFile ?: return
        if (!dir.isDirectory && !dir.mkdirs()) return
        val atomic = AtomicFile(alvo)
        val out = atomic.startWrite()
        try {
            out.write(arr.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }
}
