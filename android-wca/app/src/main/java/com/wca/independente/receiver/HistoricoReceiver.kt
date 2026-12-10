package com.wca.independente.receiver

import android.content.Context
import android.util.AtomicFile
import com.wca.independente.IdiomaWca
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Armazenamento privado. Não expõe ou inicia um endpoint. */
object HistoricoReceiver {
    private val lock = Any()
    /**
     * Quantos eventos o histórico guarda (era 50; o usuario pedia 5.000 -- 09/12).
     */
    const val MAX_EVENTOS = 5_000
    /**
     * Teto de tamanho do arquivo, em bytes.
     *
     * Estourar nao recusa mais a chegada: a leitura poda os registros mais antigos
     * ate' caber (10/12 -- lancar aqui calava o receptor inteiro).
     *
     * 10/12, 19:56: com 12 MB o teto de eventos NUNCA era o MAX_EVENTOS pedido --
     * medindo registros do proprio formato (body + as ~90 chaves de variaveis), 2.261
     * eventos ja' dao 14,9 MB, entao o contador congelava em ~2.200 e o usuario via
     * "200 / 2261" sem subir nunca, recebendo mensagens ou nao. 36 MB e' o que 5.000
     * eventos desse tamanho precisam (33 MB medidos).
     */
    const val MAX_BYTES = 36_000_000L
    /**
     * Folga de reescrita: o corte por bytes so' roda quando o arquivo passa de 40 MB e
     * ai' volta a' baixa de 36 MB. Sem folga, com o historico cheio cada mensagem nova
     * estouraria o teto em um registro e reescreveria os 36 MB inteiros -- 670 ms de JSON
     * (medido na JVM) + escrita de flash a cada aviso chegado. Com folga o trabalho fica
     * amortizado em ~500 mensagens.
     */
    private const val SLACK_BYTES = 40_000_000L
    private fun file(context: Context) = File(context.filesDir, "receiver/historico.json")
    @Volatile private var ultimoAjuste: String? = null
    /** Codigo tecnico do motivo (not-a-file, read-failed, json-corrupt). */
    @Volatile private var motivoAjuste: String = ""
    /** O codigo tecnico junto, para o usuario conseguir relatar com precisao. */
    fun ajusteDetalhado(): String = if (motivoAjuste.isEmpty()) (ultimoAjuste ?: "") else (ultimoAjuste ?: "") + " (" + motivoAjuste + ")"

    /**
     * Le o historico sem nunca lancar excecao.
     *
     * Ate' a 1.1.65 este funcao lancava quando o arquivo passava de MAX_BYTES. Como
     * o ServidorReceiver passa por aqui (via listar) para decidir se um evento e'
     * repetido, UMA leitura quebrada transformava cada POST em "400 Bad Request": o
     * aplicativo emudecia de vez, sem aviso em lugar nenhum, e reiniciar a API nao
     * resolvia porque o arquivo estragado e' do proprio aplicativo (relato 10/12).
     * Agora o arquivo se cura sozinho: ilegivel vai para quarentena, grande demais
     * perde os registros mais antigos e continua recebendo.
     */
    private fun ler(context: Context): JSONArray = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return@synchronized JSONArray()
        if (!f.isFile) return@synchronized arquivar(context, f, "not-a-file")
        // O tamanho acima do teto nao recusa a leitura: ela so' decide se vai podar depois.
        val bruto = runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
            ?: return@synchronized arquivar(context, f, "read-failed")
        val arr = runCatching { JSONArray(bruto) }.getOrNull()
            ?: return@synchronized arquivar(context, f, "json-corrupt")
        var saida = arr
        var corte = ""
        if (saida.length() > MAX_EVENTOS) { saida = podar(saida, MAX_EVENTOS); corte = "linhas" }
        // O corte por linha e' barato (copia o array); o por bytes varre e resserializa tudo,
        // entao so' entra depois da folga -- nunca a cada POST com o arquivo no teto.
        if (saida.length() > MAX_EVENTOS || f.length() > SLACK_BYTES) {
            if (saida.toString().toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
                saida = cabiveis(saida); corte = "bytes"
            }
        }
        if (corte.isEmpty()) return@synchronized saida
        escrever(context, saida)
        motivoAjuste = if (corte == "bytes") "trimmed-bytes" else "trimmed-rows"
        ultimoAjuste = IdiomaWca.t(context, if (corte == "bytes")
            "o histórico cresceu demais e os registros mais antigos foram removidos"
        else "registros antigos removidos do histórico")
        saida
    }
    /** Mantem os `limite` registros mais novos, na ordem original. */
    private fun podar(arr: JSONArray, limite: Int): JSONArray {
        val out = JSONArray()
        for (i in (arr.length() - limite).coerceAtLeast(0) until arr.length()) arr.optJSONObject(i)?.let { out.put(it) }
        return out
    }
    /**
     * Os registros mais novos que cabem em MAX_BYTES.
     *
     * O ultimo evento nunca e' abandonado: se ele sozinho nao cabe, fica assim
     * mesmo -- perder a chegada de agora e' pior do que um arquivo acima do alvo.
     */
    private fun cabiveis(arr: JSONArray): JSONArray {
        val guardados = ArrayList<JSONObject>()
        var bytes = 2L
        var i = arr.length() - 1
        while (i >= 0) {
            val item = arr.optJSONObject(i)
            if (item != null) {
                val custo = item.toString().toByteArray(Charsets.UTF_8).size + 1L
                if (bytes + custo > MAX_BYTES && guardados.isNotEmpty()) break
                bytes += custo
                guardados.add(item)
                if (bytes > MAX_BYTES) break
            }
            i--
        }
        val out = JSONArray()
        for (j in guardados.indices.reversed()) out.put(guardados[j])
        return out
    }
    /** Guarda os bytes do arquivo inutilizavel (para o usuario poder mandar) e recomeca. */
    private fun arquivar(context: Context, origem: File, motivo: String): JSONArray {
        val dir = origem.parentFile
        runCatching { dir?.listFiles()?.filter { it.name.startsWith("historico-inservivel-") }?.forEach { it.delete() } }
        val destino = File(dir, "historico-inservivel-${System.currentTimeMillis()}.json")
        val recuperado = runCatching { origem.renameTo(destino) }.getOrDefault(false)
        motivoAjuste = motivo
        ultimoAjuste = IdiomaWca.t(context, if (recuperado)
            "arquivo do histórico ilegível posto em quarentena"
        else { runCatching { origem.delete() }; "arquivo do histórico ilegível descartado" })
        return JSONArray()
    }
    private fun escrever(context: Context, arr: JSONArray) {
        runCatching {
            val f = file(context)
            if (f.parentFile?.let { it.isDirectory || it.mkdirs() } != true) return@runCatching
            val a = AtomicFile(f); val out = a.startWrite()
            try { out.write(arr.toString().toByteArray(Charsets.UTF_8)); a.finishWrite(out) }
            catch (e: Exception) { a.failWrite(out) }
        }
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
        item.put("diagnostico",codigo);val retidos=cabiveis(lista);val bytes=retidos.toString().toByteArray(Charsets.UTF_8)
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
        // O limite de bytes nao pode recusar a CHEGADA: o evento novo fica e os mais
        // antigos saem. Recusar era justamente o que calava o receptor para sempre.
        val retidos = cabiveis(next)
        val bytes = retidos.toString().toByteArray(Charsets.UTF_8)
        val f = file(context); check(f.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val a = AtomicFile(f); val out = a.startWrite()
        try { out.write(bytes); a.finishWrite(out) } catch (e: Exception) { a.failWrite(out); throw e }
        val permitidos = (0 until retidos.length()).mapNotNull { retidos.optJSONObject(it)?.optString("miniatura") }.filter { it.isNotBlank() }.toSet()
        MiniaturasReceiver.limpar(context, permitidos)
        val originaisPermitidos=(0 until retidos.length()).mapNotNull { retidos.optJSONObject(it)?.optString("original_id") }.filter { it.isNotBlank() }.toSet()
        limparOriginais(context,originaisPermitidos)
    }
}
