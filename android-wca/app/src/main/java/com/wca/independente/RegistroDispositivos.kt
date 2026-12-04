package com.wca.independente

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Cache próprio do APK; nunca mexe no arquivo do Tasker nem apaga registros por lista vazia. */
object RegistroDispositivos {
    private val lock = Any()
    fun temRegistros(context: Context): Boolean = synchronized(lock) {
        val file = File(context.filesDir, "connections/devices.json")
        if (!file.exists()) return@synchronized false
        // Conteúdo ilegível não deve liberar a criação de outra sessão.
        runCatching { JSONArray(file.readText()).length() > 0 }.getOrDefault(true)
    }
    fun telefonePrincipal(context: Context): String = synchronized(lock) {
        runCatching {
            val list = JSONArray(File(context.filesDir, "connections/devices.json").readText())
            val devices = (0 until list.length()).map { list.getJSONObject(it) }
            val principal = devices.firstOrNull { it.optBoolean("is_principal", false) } ?: devices.firstOrNull()
            principal?.optString("jid").orEmpty().substringBefore('@').substringBefore(':').filter { it.isDigit() }
        }.getOrDefault("")
    }
    /** Escolhe o principal salvo; sem registro, a primeira sessão efetivamente conectada. */
    fun principalNaApi(context: Context, devices: JSONArray): JSONObject? = synchronized(lock) {
        val principal = telefonePrincipal(context)
        val connected = (0 until devices.length()).mapNotNull { devices.optJSONObject(it) }.filter {
            it.optString("state").equals("logged_in", true) && it.optString("jid").let { jid -> jid.isNotBlank() && jid != "null" }
        }
        if (principal.isNotBlank()) connected.firstOrNull { it.optString("jid").substringBefore('@').substringBefore(':').filter(Char::isDigit) == principal }
        else if (!temRegistros(context)) connected.firstOrNull() else null
    }
    /** Só remove do índice local itens explicitamente removidos e comprovadamente ausentes na API. */
    fun removerConfirmados(context: Context, removidos: List<JSONObject>, atuais: List<JSONObject>) = synchronized(lock) {
        val file = File(context.filesDir, "connections/devices.json")
        if (!file.isFile) return@synchronized
        check(file.length() in 1..1_000_000) { "Registro local inválido; nenhuma alteração foi feita." }
        val prior = JSONArray(file.readText())
        fun num(jid: String) = jid.substringBefore('@').substringBefore(':').filter(Char::isDigit)
        val vivos = atuais.map { num(it.optString("jid")) }.filter { it.isNotBlank() }.toSet()
        val idsVivos = atuais.map { it.optString("id") }.toSet()
        val apagar = removidos.filter { it.optString("id") !in idsVivos }.map { num(it.optString("jid")) }.filter { it.isNotBlank() && it !in vivos }.toSet()
        if (apagar.isEmpty()) return@synchronized
        val keep = (0 until prior.length()).map { prior.getJSONObject(it) }.filterNot { num(it.optString("jid")) in apagar }
        val perdeuPrincipal = (0 until prior.length()).map { prior.getJSONObject(it) }.any { it.optBoolean("is_principal") && num(it.optString("jid")) in apagar }
        if (perdeuPrincipal && keep.none { it.optBoolean("is_principal") }) keep.firstOrNull { num(it.optString("jid")).isNotBlank() }?.put("is_principal", true)
        val output = JSONArray(); keep.forEach { output.put(it) }
        val atomic = AtomicFile(file); val stream = atomic.startWrite()
        try { stream.write(output.toString(2).toByteArray(Charsets.UTF_8)); atomic.finishWrite(stream) }
        catch (e: Exception) { atomic.failWrite(stream); throw e }
    }
    fun situacaoPrincipal(context: Context, devices: JSONArray): String = synchronized(lock) {
        fun phone(jid: String) = jid.substringBefore('@').substringBefore(':').filter { it.isDigit() }
        val wanted = telefonePrincipal(context)
        if (wanted.isBlank()) return@synchronized "NÃO VERIFICADO"
        val found = (0 until devices.length()).map { devices.getJSONObject(it) }.firstOrNull { phone(it.optString("jid")) == wanted }
            ?: return@synchronized "NÃO VERIFICADO"
        val state = found.optString("state").lowercase()
        when {
            state == "logged_in" && found.optString("jid").isNotBlank() -> "CONECTADO"
            state == "connected" || state == "connecting" -> "CONECTANDO"
            state == "disconnected" -> "DESCONECTADO"
            else -> "NÃO VERIFICADO"
        }
    }
    fun sincronizar(context: Context, devices: JSONArray) = synchronized(lock) {
        val connected = (0 until devices.length()).map { devices.getJSONObject(it) }.filter {
            it.optString("state").equals("logged_in", true) && it.optString("jid").isNotBlank() && it.optString("jid") != "null"
        }
        if (connected.isEmpty()) return@synchronized
        val dir = File(context.filesDir, "connections"); check(dir.isDirectory || dir.mkdirs())
        val file = File(dir, "devices.json")
        val list = if (file.exists()) { check(file.length() in 1..1_000_000); JSONArray(file.readText()) } else JSONArray()
        fun number(jid: String) = jid.substringBefore('@').substringBefore(':')
        var changed = false
        val hasPrincipal = (0 until list.length()).any { list.getJSONObject(it).optBoolean("is_principal", false) }
        if (!hasPrincipal) {
            val first = (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { it.optString("jid").isNotBlank() }
            if (first != null) { first.put("is_principal", true); changed = true }
        }
        for (device in connected) {
            val jid = device.optString("jid"); val phone = number(jid)
            if (phone.isBlank()) continue
            val name = sequenceOf("display_name", "name", "push_name", "pushname").map { device.optString(it).trim() }.firstOrNull { it.isNotEmpty() && it != "null" }.orEmpty()
            val index = (0 until list.length()).firstOrNull { number(list.getJSONObject(it).optString("jid")) == phone }
            val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
            if (index == null) {
                val hasPrincipal = (0 until list.length()).any { list.getJSONObject(it).optBoolean("is_principal", false) }
                list.put(JSONObject().put("jid", jid).put("display_name", name.ifEmpty { phone }).put("is_principal", !hasPrincipal).put("connected", true).put("timestamp", now))
                changed = true
            } else if (name.isNotEmpty() && list.getJSONObject(index).optString("display_name") != name) {
                list.getJSONObject(index).put("display_name", name).put("timestamp", now); changed = true
            }
        }
        if (changed) {
            val atomic = AtomicFile(file); val out = atomic.startWrite()
            try { out.write(list.toString(2).toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
            catch (e: Exception) { atomic.failWrite(out); throw e }
        }
    }
}
