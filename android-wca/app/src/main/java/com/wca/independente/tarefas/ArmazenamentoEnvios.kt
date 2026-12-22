package com.wca.independente.tarefas

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Envios avulsos guardados para reutilizar. Fica separado do armazenamento de perfis:
 * nada aqui vira gatilho nem aparece no editor de perfis.
 *
 * Guarda o pedido inteiro (destinos, tarefas, intervalo, conta), para o botao
 * "TAREFAS SALVAS" poder recarregar tudo pronto e o usuario so ajustar o que quiser.
 */
object ArmazenamentoEnvios {
    private const val MAX_ENVIOS = 40
    private const val MAX_JSON = 400_000
    private val lock = Any()

    private fun pasta(c: Context) = File(c.filesDir, "tarefas")
    private fun file(c: Context) = File(pasta(c), "envios.json")

    private fun ler(c: Context): JSONArray {
        val f = file(c)
        if (!f.isFile || f.length() == 0L) return JSONArray()
        if (f.length() > MAX_JSON) return JSONArray()
        return runCatching { JSONObject(f.readText(Charsets.UTF_8)).optJSONArray("envios") ?: JSONArray() }
            .getOrElse { JSONArray() }
    }

    private fun save(c: Context, list: JSONArray) {
        val dir = pasta(c); check(dir.isDirectory || dir.mkdirs()) { "Pasta de tarefas indisponível." }
        val a = AtomicFile(file(c))
        val out = a.startWrite()
        try {
            out.write(JSONObject().put("version", 1).put("envios", list).toString().toByteArray(Charsets.UTF_8))
            a.finishWrite(out)
            lidoMarca = ""; lidoTexto = ""
        } catch (e: Exception) {
            a.failWrite(out); throw e
        }
    }

    /** Salva um envio pronto. O mesmo id substitui o anterior (reenvio atualizado). */
    fun save(c: Context, json: String): String = synchronized(lock) {
        // Bytes, nao caracteres: o mesmo limite que a leitura aplica ao arquivo
        // (f.length()). Medir `json.length` deixava passar um envio cheio de
        // acentos com o dobro do tamanho e a leitura o descartava depois.
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_JSON) { "Envio grande demais para guardar." }
        val new = JSONObject(json)
        val id = new.optString("id").ifBlank { java.util.UUID.randomUUID().toString().replace("-", "").take(16) }
        new.put("id", id)
        if (!new.has("quando")) new.put("quando", System.currentTimeMillis())
        // Pausa entre tarefas: 0 a 600 segundos, como a tela oferece.
        require(!new.has("tasksIntervalSeconds") || new.optInt("tasksIntervalSeconds",0) in 0..600) { "Intervalo entre tarefas inválido." }
        require(new.optJSONArray("actions")?.length() ?: 0 in 1..30) { "Envio sem tarefas." }
        // Status e consultas (029/030/031) nao tem destinatario; os demais tipos
        // precisam de 1 a 100. Antes so status eram aceitos e "Atualizar fotos da
        // agenda" nunca entrava na lista de TAREFAS SALVAS.
        val noTarget = (0 until (new.optJSONArray("actions")?.length() ?: 0)).all { i ->
            // so o TIPO importa aqui. Antes montava uma Acao vazia para perguntar isso e o
            // construtor valida o conteudo antes: OBTER_AVATAR sem numero (so contatos/
            // grupos escolhidos) caia com "Informe o número ou escolha contatos..." e o
            // envio NUNCA entrava no historico.
            runCatching {
                ExecucaoTarefas.semDestinatario(
                    ExecucaoTarefas.Tipo.valueOf(new.getJSONArray("actions").getJSONObject(i).getString("type")))
            }.getOrDefault(false)
        }
        val quantosDestinos = new.optJSONArray("target")?.length() ?: 0
        require(if (noTarget) quantosDestinos in 0..ExecucaoTarefas.MAX_DESTINATARIOS else quantosDestinos in 1..ExecucaoTarefas.MAX_DESTINATARIOS) { "Envio sem destinatários." }
        val current = ler(c)
        val saida = JSONArray()
        saida.put(new)
        for (i in 0 until current.length()) {
            val item = current.optJSONObject(i) ?: continue
            if (item.optString("id") != id && saida.length() < MAX_ENVIOS) saida.put(item)
        }
        save(c, saida)
        return id
    }

    /** Recarga um envio salvo sem depender do formato antigo (o JSON vai como veio). */
    /** Mesmos bytes, mesma resposta (11/12, 10:54) -- ver ArmazenamentoFluxos.listar. */
    private var lidoMarca = ""
    private var lidoTexto = ""

    fun listar(c: Context): String = synchronized(lock) {
        val f = file(c)
        val marca = if (f.isFile) f.length().toString() + '@' + f.lastModified().toString() else ""
        if (marca.isNotEmpty() && marca == lidoMarca) return@synchronized lidoTexto
        ler(c).toString().also { lidoTexto = it; lidoMarca = marca }
    }

    /** Remove TODOS os envios guardados (botao LIMPAR TUDO) e devolve a lista vazia. */
    fun limpar(c: Context): String = synchronized(lock) {
        val empty = JSONArray()
        save(c, empty)
        empty.toString()
    }

    fun delete(c: Context, id: String): String = synchronized(lock) {
        val current = ler(c)
        val saida = JSONArray()
        for (i in 0 until current.length()) {
            val item = current.optJSONObject(i) ?: continue
            if (item.optString("id") != id) saida.put(item)
        }
        save(c, saida)
        return saida.toString()
    }
}
