package com.wca.independente.receiver

import android.content.Context
import android.util.AtomicFile
import com.wca.independente.MensagemRecusa
import com.wca.independente.Preparacao
import com.wca.independente.tarefas.AgendaContatos
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Registro das chamadas recebidas enquanto a caixa postal esta' ativa
 * (1.1.180-182).
 *
 * Cada chamada e' UMA linha, identificada pelo CallID. A oferta (call.offer)
 * cria a linha na hora em que a chamada toca; o fim (call.terminate) completa o
 * horario do fim e o motivo. A ordem de chegada nao importa -- os dois gravam
 * na mesma linha -- e o aviso repetido do auto-atendimento nao duplica nada.
 * A lista sai sempre ordenada da chamada mais recente para a mais antiga,
 * pela hora REAL da chamada (1.1.182: a ordem de chegada do webhook punha
 * chamadas antigas na frente).
 *
 * Se o webhook se perder (a entrega e' de uma tentativa so'), a chamada volta
 * pela reconciliacao com a API (CaixaPostal.sincronizar): a propria API guarda
 * cada chamada recebida com o mesmo CallID.
 */
object RegistroChamadas {
    /** O que fica guardado; passar disso, sai a mais antiga. */
    private const val MAX = 200
    private val lock = Any()
    private val fila by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "WCA-chamadas").apply { isDaemon = true } }
    }

    private fun file(c: Context) = File(c.filesDir, "audio-call/chamadas.json")

    /** O evento cru do receiver; so' as chamadas interessam. */
    fun receber(context: Context, event: JSONObject) {
        val body = event.optJSONObject("payload")?.optJSONObject("body") ?: return
        val type = body.optString("Event")
        if (type != "call.offer" && type != "call.terminate") return
        val p = body.optJSONObject("Payload") ?: return
        val app = context.applicationContext
        runCatching { fila.execute { runCatching { tratar(app, body, p, type) } } }
    }

    /** Linha nova ou reforco da linha do mesmo CallID (a reconciliacao usa). */
    fun upsertLinha(c: Context, id: String, campos: JSONObject) {
        synchronized(lock) { atualizarOuCriar(c, id, campos) }
    }

    /** A reconciliacao so' faz sentido com a caixa postal ativa (a regra da lista). */
    fun caixaAtivaAgora(c: Context): Boolean = caixaAtiva(c)

    /** A lista esvaziada; chamadas novas continuam sendo registradas. */
    fun limpar(c: Context) {
        synchronized(lock) { write(c, JSONArray()) }
    }

    /** As chamadas registradas, da mais recente para a mais antiga. */
    fun listar(c: Context): JSONArray = synchronized(lock) { ler(c) }

    private fun digitos(jid: String): String =
        jid.substringBefore('@').substringBefore(':').filter { it.isDigit() }

    /** A caixa postal esta' ATIVADA neste instante? */
    private fun caixaAtiva(c: Context): Boolean = runCatching {
        val f = File(Preparacao.root(c), "wca-runtime/.env")
        val text = f.takeIf { it.isFile }?.readText().orEmpty()
        Regex("(?m)^[ \\t]*WHATSAPP_AUTO_ANSWER_CALL[ \\t]*=([^\\r\\n]*)")
            .find(text)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"") == "true"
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
        val account = digitos(body.optString("DeviceID"))
        val bruto = p.optString("CallID").ifBlank { p.optString("ID") }
        val instante = carimbo(body, p)
        val active = caixaAtiva(c)
        if (evento == "call.offer") {
            val de = digitos(p.optString("From"))
            if (de.isEmpty()) return
            val campos = JSONObject()
                .put("num", de)
                .put("name", runCatching { AgendaContatos.name(c, de) }.getOrDefault(""))
                .put("type", p.optString("CallType").trim().lowercase())
                .put("ini", instante)
                .put("account", account)
                .put("auto", p.optBoolean("AutoRejected", false))
                .put("active", active)
            synchronized(lock) {
                // 26/12 (pedido do usuário): com a caixa postal DESATIVADA, a
                // chamada não entra na lista -- o registro é só das chamadas
                // recebidas com a caixa ativa. A mensagem de quem ligou segue
                // valendo (a recusa automática responde mesmo com a caixa
                // desativada); só o registro é que para.
                if (active) atualizarOuCriar(c, if (bruto.isNotEmpty()) bruto else "s" + System.nanoTime(), campos)
                // 23/12 (pedido do usuário, segunda palavra): com a caixa postal
                // ATIVADA, quem ligou recebe a mensagem escrita na Caixa postal --
                // tanto faz se a chamada e' atendida com o recado, recusada ou
                // encerrada. A recusa pura (recusa automatica de todas) tambem
                // responde, mesmo com a caixa desativada. Em branco, nada e' enviado.
                if (bruto.isNotEmpty() && (active || p.optBoolean("AutoRejected", false))) {
                    runCatching { MensagemRecusa.aoReceberChamada(c, bruto, de, account) }
                }
            }
            return
        }
        val de = digitos(p.optString("TerminatedBy")).ifBlank { digitos(p.optString("From")) }
        // 23/12: a chamada terminou -- se a mensagem da Caixa postal estava
        // esperando este momento ("quando desligar" / "quando a gravação
        // terminar"), e' agora que ela sai. So' existe espera para chamadas que
        // chegaram por aqui; chamada que o usuario fez (saida) nunca tem espera.
        runCatching { MensagemRecusa.aoEncerrarChamada(c, bruto) }
        synchronized(lock) {
            val id = if (bruto.isNotEmpty()) bruto else "f" + instante
            val existe = achar(ler(c), id) != null
            if (!active && !existe) return
            val campos = JSONObject()
                .put("num", de)
                .put("name", if (de.isNotEmpty()) runCatching { AgendaContatos.name(c, de) }.getOrDefault("") else "")
                .put("fim", instante)
                .put("motivo", p.optString("ShutdownCauser").trim().take(60))
                .put("account", account)
                .put("active", active)
            atualizarOuCriar(c, id, campos)
        }
    }

    private fun achar(arr: JSONArray, id: String): JSONObject? {
        if (id.isEmpty()) return null
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            if (x.optString("id") == id) return x
        }
        return null
    }

    /**
     * Cria ou completa a linha do CallID. Campos novos preenchem so' o que esta'
     * vazio, exceto hora/motivo/numero, que atualizam (e' a mesma chamada); o
     * [ativo] e o [auto] ficam verdadeiros se QUALQUER momento diz que sim.
     */
    private fun atualizarOuCriar(c: Context, id: String, campos: JSONObject) {
        val arr = ler(c)
        val row = achar(arr, id) ?: JSONObject().put("id", id).also { arr.put(it) }
        for (k in campos.keys()) {
            val v = campos.opt(k) ?: continue
            if (v is String && v.isEmpty()) continue
            val current = row.opt(k)
            val empty = current == null || (current is String && current.isEmpty())
            when {
                k == "active" || k == "auto" -> row.put(k, current == true || v == true)
                k == "name" || k == "nameText" -> if (empty) row.put("name", v)
                else -> row.put(k, v)
            }
        }
        val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .sortedByDescending { maxOf(it.optLong("fim"), it.optLong("ini")) }
        val new = JSONArray()
        for (x in list) if (new.length() < MAX) new.put(x)
        write(c, new)
    }

    private fun ler(c: Context): JSONArray = runCatching {
        val f = file(c)
        if (!f.isFile) JSONArray() else JSONArray(f.readText())
    }.getOrDefault(JSONArray())

    private fun write(c: Context, arr: JSONArray) {
        val target = file(c)
        val dir = target.parentFile ?: return
        if (!dir.isDirectory && !dir.mkdirs()) return
        val atomic = AtomicFile(target)
        val out = atomic.startWrite()
        try {
            out.write(arr.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }
}
