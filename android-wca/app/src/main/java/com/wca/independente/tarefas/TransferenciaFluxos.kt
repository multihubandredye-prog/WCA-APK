package com.wca.independente.tarefas

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/**
 * Exporta e importa perfis inteiros (fluxos + midias) para levar a outro aparelho.
 *
 * 1.1.149 (pedido de 17/12): a exportacao NAO sai mais zipada. Ela grava direto em
 * `Download/perfis-wca/` (pasta FIXA, sem data no nome):
 *   - um .json por exportacao, nomeado em ingles com prefixo do projeto + id
 *     (`wca-profiles-<data>.json` para o projeto inteiro; `wca-profile-<nome>-<id>.json`
 *     para um perfil so') -- o MESMO nome SUBSTITUI o arquivo existente, entao
 *     reexportar o perfil editado nao cria arquivo novo;
 *   - as midias em `midias/<token>`, compartilhadas por todas as exportacoes.
 *
 * A importacao segue sendo MESCLAGEM que nunca toca no que ja' existe (perfil com
 * o mesmo id e' ignorado, nome repetido vira "Nome (importado)") e continua
 * aceitando o .zip antigo e o .json puro; quando a midia nao vem no arquivo, ela
 * e' procurada na mesma pasta publica da exportacao.
 */
object TransferenciaFluxos {
    private const val MAX_ARQUIVO = 60L * 1024 * 1024
    private const val MAX_ENTRADA = 40L * 1024 * 1024

    /** Pasta fixa em Downloads; sem data no nome (o id fica no nome do arquivo). */
    private const val PASTA_DOWNLOADS = "perfis-wca"

    private fun pasta(c: Context) = File(c.filesDir, "tarefas")
    private fun midias(c: Context) = File(pasta(c), "midias")
    private val token = Regex("[a-f0-9]{32}")

    /** Nomes comparados como o [ArmazenamentoFluxos.salvar] compara (NFKC, minusculas, espacos unicos). */
    private fun normalizarNome(texto: String): String {
        val origem = java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFKC)
        val out = StringBuilder(); var espaco = false; var i = 0
        while (i < origem.length) {
            val cp = Character.codePointAt(origem, i); i += Character.charCount(cp)
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == 0xFEFF) { if (out.isNotEmpty()) espaco = true }
            else { if (espaco) out.append(' '); out.appendCodePoint(cp); espaco = false }
        }
        return out.toString().lowercase(java.util.Locale.ROOT)
    }

    /**
     * Nome padrao do arquivo de exportacao (sem ".json"): prefixo do projeto em
     * ingles + nome do perfil + id. Reexportar o MESMO perfil gera o mesmo nome,
     * e o mesmo nome substitui o arquivo existente.
     */
    fun nomePadrao(tudo: Boolean, nome: String = "", id: String = ""): String {
        if (tudo) {
            val hoje = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            return "wca-profiles-$hoje"
        }
        val semAcento = StringBuilder()
        for (ch in java.text.Normalizer.normalize(nome, java.text.Normalizer.Form.NFD)) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) semAcento.append(ch)
        }
        val slug = semAcento.toString().lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val idc = id.filter { it.isLetterOrDigit() }.take(8).ifBlank { "perfil" }
        return "wca-profile-" + (if (slug.isEmpty()) idc else "$slug-$idc")
    }

    /** O documento exportado: tudo, ou so' o perfil de [apenasId]. */
    private fun conteudo(c: Context, apenasId: String?): String {
        val bruto = ArmazenamentoFluxos.listar(c)
        if (apenasId == null) return bruto
        val doc = JSONObject(bruto)
        val todos = doc.optJSONArray("fluxos") ?: JSONArray()
        val um = JSONArray()
        for (i in 0 until todos.length()) {
            val f = todos.getJSONObject(i)
            if (f.optString("id") == apenasId) um.put(f)
        }
        require(um.length() > 0) { "Nenhum perfil encontrado no arquivo." }
        return JSONObject().put("versao", doc.optInt("versao", 1)).put("fluxos", um).toString()
    }

    /** O que a exportacao gravou: o .json e as midias dele na pasta publica. */
    data class Exportado(val arquivo: Uri, val midias: List<Uri>)

    /**
     * Grava em `Download/perfis-wca/<nome>.json` (+ `midias/<token>`) e devolve os
     * Uris para compartilhar. Em Android 8/9 o MediaStore de Downloads nao existe:
     * devolve nulo e quem chama recorre ao seletor de arquivos.
     */
    fun exportarParaDownloads(c: Context, nome: String, apenasId: String? = null): Exportado? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        return runCatching { exportarMediaStore(c, nome, apenasId) }.getOrNull()
    }

    private fun exportarMediaStore(c: Context, nome: String, apenasId: String?): Exportado {
        val json = conteudo(c, apenasId)
        val caminho = Environment.DIRECTORY_DOWNLOADS + "/" + PASTA_DOWNLOADS
        val arquivo = abrirDestino(c, "$nome.json", caminho, "application/json")
        val bem = runCatching {
            c.contentResolver.openOutputStream(arquivo, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        if (!bem) error("Não foi possível exportar os perfis.")
        return Exportado(arquivo, exportarMidias(c, json))
    }

    /** Escreve o .json no Uri aberto pelo seletor (caminho de Android 8/9 e fallback). */
    fun exportarPara(c: Context, destino: Uri, apenasId: String? = null): String {
        val json = conteudo(c, apenasId)
        c.contentResolver.openOutputStream(destino, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: error("Não foi possível exportar os perfis.")
        return "Perfil exportado para Downloads."
    }

    /**
     * Mesmo caminho + mesmo nome = SUBSTITUI o arquivo existente (reexportar o
     * perfil editado nao cria um arquivo novo).
     */
    private fun abrirDestino(c: Context, nome: String, caminho: String, mime: String): Uri {
        val cr = c.contentResolver
        val sel = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?"
        runCatching {
            cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf("$caminho%", nome), null)?.use { cur ->
                if (cur.moveToFirst()) {
                    val id = cur.getLong(0)
                    return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                }
            }
        }
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nome)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, caminho)
        }
        return cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores)
            ?: error("Não foi possível exportar os perfis.")
    }

    /** Copia as midias referenciadas para `Download/perfis-wca/midias/` e devolve os Uris. */
    private fun exportarMidias(c: Context, json: String): List<Uri> {
        val out = ArrayList<Uri>()
        val caminho = Environment.DIRECTORY_DOWNLOADS + "/" + PASTA_DOWNLOADS + "/midias"
        for (t in token.findAll(json).map { it.value }.toSortedSet()) {
            val f = File(midias(c), t)
            if (!f.isFile) continue
            runCatching {
                val alvo = abrirDestino(c, t, caminho, "application/octet-stream")
                val existente = runCatching { c.contentResolver.openInputStream(alvo)?.use { it.readBytes() } }.getOrNull()
                if (existente == null || existente.isEmpty()) {
                    c.contentResolver.openOutputStream(alvo, "wt")?.use { it.write(f.readBytes()) }
                }
                out.add(alvo)
            }
        }
        return out
    }

    /** A midia que acompanha a pasta publica da exportacao (Download/perfis-wca/midias). */
    private fun midiaPublica(c: Context, t: String): ByteArray? = runCatching {
        val cr = c.contentResolver
        val sel = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?"
        cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf("%$PASTA_DOWNLOADS/midias%", t), null)?.use { cur ->
            if (!cur.moveToFirst()) return@use null
            val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0).toString())
            cr.openInputStream(uri)?.use { it.readBytes() }
        }
    }.getOrNull()

    /**
     * Mescla os perfis do arquivo nos perfis do aparelho. Devolve quantos entraram
     * e quantos ja existiam; nada do aparelho e' alterado nem removido.
     */
    /** Quantos perfis entraram e quantos ja' existiam (pulados). */
    data class Resultado(val novos: Int, val pulados: Int)

    fun importarDe(c: Context, origem: Uri): Resultado {
        val dados = c.contentResolver.openInputStream(origem)?.use { lerPacote(c, it) }
            ?: error("Arquivo de perfis inválido.")
        val importado = JSONObject(dados.json)
        val lista = importado.optJSONArray("fluxos") ?: error("Nenhum perfil encontrado no arquivo.")
        val base = JSONObject(ArmazenamentoFluxos.listar(c))
        val fluxos = base.getJSONArray("fluxos")
        val ids = HashSet<String>()
        val nomes = HashSet<String>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            ids += f.optString("id"); nomes += normalizarNome(f.optString("nome"))
        }
        var novos = 0; var pulados = 0
        for (i in 0 until lista.length()) {
            val f = lista.getJSONObject(i)
            val id = f.optString("id")
            if (id.isBlank() || id in ids) { pulados++; continue }
            // Midias ANTES do salvar: a validacao exige o arquivo presente no aparelho.
            for (t in token.findAll(f.toString()).map { it.value }.toSet()) {
                val bytes = dados.midias[t] ?: midiaPublica(c, t) ?: continue
                val alvo = File(midias(c), t)
                if (!alvo.exists()) runCatching {
                    alvo.parentFile?.mkdirs(); alvo.writeBytes(bytes)
                }
            }
            var nome = f.optString("nome").ifBlank { "Perfil" }
            if (normalizarNome(nome) in nomes) {
                val raiz = nome; var n = 1
                while (true) {
                    nome = if (n == 1) "$raiz (importado)" else "$raiz (importado $n)"
                    if (normalizarNome(nome) !in nomes) break
                    n++
                }
                f.put("nome", nome)
            }
            nomes += normalizarNome(nome); ids += id
            fluxos.put(f); novos++
        }
        if (novos > 0) {
            // O salvar revalida tudo (inclusive nomes repetidos) e anuncia a mudanca
            // para as telas abertas se refazerem sozinhas.
            ArmazenamentoFluxos.salvar(c, base.toString())
        }
        return Resultado(novos, pulados)
    }

    private class Pacote(val json: String, val midias: Map<String, ByteArray>)

    private fun lerPacote(c: Context, entrada: InputStream): Pacote {
        val bruto = entrada.readBytes()
        require(bruto.size <= MAX_ARQUIVO) { "Arquivo de perfis inválido." }
        val ehZip = bruto.size > 4 && bruto[0] == 'P'.code.toByte() && bruto[1] == 'K'.code.toByte()
        if (!ehZip) return Pacote(String(bruto, Charsets.UTF_8), emptyMap())
        var json: String? = null
        val midias = HashMap<String, ByteArray>()
        java.util.zip.ZipInputStream(bruto.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                require(e.size <= MAX_ENTRADA) { "Arquivo de perfis inválido." }
                val bytes = zip.readBytes()
                when {
                    e.name == "fluxos.json" || e.name == "perfis.json" -> json = String(bytes, Charsets.UTF_8)
                    e.name.startsWith("midias/") && token.matches(e.name.removePrefix("midias/")) ->
                        midias[e.name.removePrefix("midias/")] = bytes
                }
                zip.closeEntry()
            }
        }
        return Pacote(json ?: error("Nenhum perfil encontrado no arquivo."), midias)
    }
}
