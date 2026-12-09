package com.wca.independente.receiver

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Armazenamento privado. Não expõe ou inicia um endpoint. */
object HistoricoReceiver {
    private val lock = Any()
    /**
     * Quantos eventos o histórico guarda.
     *
     * Era 50: o usuário pedia 5.000 (09/12). O arquivo cresce, então o limite de
     * BYTES continua valendo como trava de segurança -- quando estourar, a
     * gravação é recusada e o registro não entra (os antigos ficam).
     */
    const val MAX_EVENTOS = 5_000
    private const val MAX_BYTES = 12_000_000L
    private fun file(context: Context) = File(context.filesDir, "receiver/historico.json")
    private fun ler(context: Context): JSONArray = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return@synchronized JSONArray()
        require(f.isFile && f.length() <= MAX_BYTES) { "Histórico indisponível ou excede o limite." }
        val arr = JSONArray(f.readText(Charsets.UTF_8))
        require(arr.length() <= MAX_EVENTOS) { "Histórico inválido; arquivo preservado." }
        arr
    }
    /**
     * Eventos guardados, já sem os avisos sem tipo ("Unknown").
     *
     * As versões até a 1.1.11 gravavam esses avisos aqui. O receptor agora os
     * descarta na chegada, mas o arquivo antigo continuaria mostrando recibos na
     * aba RECEBIMENTOS; o filtro na leitura limpa o que já estava salvo. O
     * arquivo só é reescrito na próxima chegada (ou na limpeza), sem tocar nele
     * a cada leitura da tela.
     */
    fun listar(context: Context): JSONArray {
        val arr = ler(context)
        val limpo = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (RegistroEvento.util(item)) limpo.put(item)
        }
        return limpo
    }
    /** Esvazia somente o histórico do receptor; serialize com novos eventos. */
    fun limpar(context: Context) = synchronized(lock) {
        val f = file(context)
        check(f.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val a = AtomicFile(f); val out = a.startWrite()
        try { out.write("[]".toByteArray(Charsets.UTF_8)); a.finishWrite(out) }
        catch (e: Exception) { a.failWrite(out); throw e }
        MiniaturasReceiver.limpar(context, emptySet())
        limparOriginais(context, emptySet())
    }
    private fun originais(context: Context) = File(context.filesDir, "receiver/originais")
    private fun limparOriginais(context: Context, ids: Set<String>) {
        originais(context).listFiles()?.filter { it.isFile && it.name.matches(Regex("[0-9a-f]{32}\\.json")) && it.name !in ids }?.forEach { it.delete() }
    }
    /** Disponível apenas para um registro ainda existente; não aceita caminhos. */
    fun lerOriginal(context: Context, id: String): String? = synchronized(lock) {
        if (!id.matches(Regex("[0-9a-f]{32}\\.json"))) return@synchronized null
        val lista=listar(context)
        if ((0 until lista.length()).none { lista.optJSONObject(it)?.optString("original_id")==id }) return@synchronized null
        val f=File(originais(context),id)
        if (!f.isFile || f.length() !in 1..2_000_000L) return@synchronized null
        f.readText(Charsets.UTF_8)
    }
    /** Atualiza só o diagnóstico do evento ainda presente; não recria registros removidos. */
    fun diagnostico(context: Context,id: String,codigo: String) = synchronized(lock) {
        if(!id.matches(Regex("[0-9a-f]{32}")) || !codigo.matches(Regex("[A-Z_]{1,60}"))) return@synchronized
        val lista=listar(context);val item=(0 until lista.length()).mapNotNull { lista.optJSONObject(it) }.firstOrNull { it.optString("diagnostico_id")==id } ?: return@synchronized
        item.put("diagnostico",codigo);val bytes=lista.toString().toByteArray(Charsets.UTF_8);require(bytes.size<=MAX_BYTES)
        val a=AtomicFile(file(context));val out=a.startWrite()
        try { out.write(bytes);a.finishWrite(out) } catch (e:Exception) { a.failWrite(out);throw e }
    }
    /**
     * O evento ja' esta' no historico? (mesmo Event + identificador da mensagem)
     *
     * O historico guarda os [MAX_EVENTOS] ultimos eventos; e' essa a janela de
     * deduplicacao.
     * Evento sem identificador nunca e' considerado repetido.
     */
    fun jaExiste(context: Context, event: JSONObject): Boolean {
        val chave = RegistroEvento.chaveRepetida(event) ?: return false
        return synchronized(lock) {
            val atual = listar(context)
            (0 until atual.length()).any { RegistroEvento.chaveRepetida(atual.optJSONObject(it)) == chave }
        }
    }
    fun adicionar(context: Context, event: JSONObject, original: ByteArray? = null) = synchronized(lock) {
        val current = listar(context)   // ja' sem os avisos sem tipo antigos
        val next = JSONArray()
        val from = (current.length() - (MAX_EVENTOS - 1)).coerceAtLeast(0)
        for (i in from until current.length()) next.put(current.getJSONObject(i))
        // Arquivo privado separado mantém os bytes exatos sem multiplicar o tráfego da WebView.
        // Falhar ao guardar o original não deve interromper o tratamento de mensagens.
        val originalId=if(original!=null && original.size in 1..2_000_000) runCatching {
            val dir=originais(context);check(dir.isDirectory || dir.mkdirs())
            val id=UUID.randomUUID().toString().replace("-","")+".json";val a=AtomicFile(File(dir,id));val out=a.startWrite()
            try { out.write(original);a.finishWrite(out) } catch (e:Exception) { a.failWrite(out);throw e };id
        }.getOrNull() else null
        if(originalId!=null)event.put("original_id",originalId)
        val miniatura = MiniaturasReceiver.criar(context, event)
        if (miniatura != null) event.put("miniatura", miniatura)
        next.put(event)
        val bytes = next.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES) { "Histórico excede o limite; registro não salvo." }
        val f = file(context); check(f.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val a = AtomicFile(f); val out = a.startWrite()
        try { out.write(bytes); a.finishWrite(out) } catch (e: Exception) { a.failWrite(out); throw e }
        val permitidos = (0 until next.length()).mapNotNull { next.optJSONObject(it)?.optString("miniatura") }.filter { it.isNotBlank() }.toSet()
        MiniaturasReceiver.limpar(context, permitidos)
        val originaisPermitidos=(0 until next.length()).mapNotNull { next.optJSONObject(it)?.optString("original_id") }.filter { it.isNotBlank() }.toSet()
        limparOriginais(context,originaisPermitidos)
    }
}
