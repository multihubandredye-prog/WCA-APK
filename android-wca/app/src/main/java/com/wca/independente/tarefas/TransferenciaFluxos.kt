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
    private fun mediaDir(c: Context) = File(pasta(c), "midias")
    private val token = Regex("[a-f0-9]{32}")

    /** Nomes comparados como o [ArmazenamentoFluxos.salvar] compara (NFKC, minusculas, espacos unicos). */
    private fun normalizarNome(text: String): String {
        val origem = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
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
    fun defaultName(tudo: Boolean, nameText: String = "", id: String = ""): String {
        if (tudo) {
            val hoje = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            return "wca-profiles-$hoje"
        }
        val semAcento = StringBuilder()
        for (ch in java.text.Normalizer.normalize(nameText, java.text.Normalizer.Form.NFD)) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) semAcento.append(ch)
        }
        val slug = semAcento.toString().lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val idc = id.filter { it.isLetterOrDigit() }.take(8).ifBlank { "perfil" }
        return "wca-profile-" + (if (slug.isEmpty()) idc else "$slug-$idc")
    }

    /** O documento exportado: tudo, ou so' o perfil de [apenasId]. */
    private fun content(c: Context, apenasId: String?): String {
        val bruto = ArmazenamentoFluxos.listar(c)
        if (apenasId == null) return bruto
        val doc = JSONObject(bruto)
        val all = doc.optJSONArray("fluxos") ?: JSONArray()
        val um = JSONArray()
        for (i in 0 until all.length()) {
            val f = all.getJSONObject(i)
            if (f.optString("id") == apenasId) um.put(f)
        }
        require(um.length() > 0) { "Nenhum perfil encontrado no arquivo." }
        return JSONObject().put("versao", doc.optInt("versao", 1)).put("fluxos", um).toString()
    }

    /** O que a exportacao gravou: o .json e as midias dele na pasta publica. */
    data class Exportado(val file: Uri, val mediaFiles: List<Uri>)

    /**
     * Grava em `Download/perfis-wca/<nome>.json` (+ `midias/<token>`) e devolve os
     * Uris para compartilhar. Em Android 8/9 o MediaStore de Downloads nao existe:
     * devolve nulo e quem chama recorre ao seletor de arquivos.
     */
    fun exportarParaDownloads(c: Context, nameText: String, apenasId: String? = null): Exportado? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        return runCatching { exportarMediaStore(c, nameText, apenasId) }.getOrNull()
    }

    private fun exportarMediaStore(c: Context, nameText: String, apenasId: String?): Exportado {
        val json = content(c, apenasId)
        val path = Environment.DIRECTORY_DOWNLOADS + "/" + PASTA_DOWNLOADS
        val file = openDestination(c, "$nameText.json", path, "application/json")
        val bem = runCatching {
            c.contentResolver.openOutputStream(file, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        if (!bem) error("Não foi possível exportar os perfis.")
        return Exportado(file, exportMedia(c, json))
    }

    /** Escreve o .json no Uri aberto pelo seletor (caminho de Android 8/9 e fallback). */
    fun exportarPara(c: Context, target: Uri, apenasId: String? = null): String {
        val json = content(c, apenasId)
        c.contentResolver.openOutputStream(target, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: error("Não foi possível exportar os perfis.")
        return "Perfil exportado para Downloads."
    }

    /**
     * Mesmo caminho + mesmo nome = SUBSTITUI o arquivo existente (reexportar o
     * perfil editado nao cria um arquivo novo).
     */
    private fun openDestination(c: Context, nameText: String, path: String, mime: String): Uri {
        val cr = c.contentResolver
        val sel = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?"
        runCatching {
            cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf("$path%", nameText), null)?.use { cur ->
                if (cur.moveToFirst()) {
                    val id = cur.getLong(0)
                    return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                }
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nameText)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
        }
        return cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Não foi possível exportar os perfis.")
    }

    /** Copia as midias referenciadas para `Download/perfis-wca/midias/` e devolve os Uris. */
    private fun exportMedia(c: Context, json: String): List<Uri> {
        val out = ArrayList<Uri>()
        val path = Environment.DIRECTORY_DOWNLOADS + "/" + PASTA_DOWNLOADS + "/midias"
        for (t in token.findAll(json).map { it.value }.toSortedSet()) {
            val f = File(mediaDir(c), t)
            if (!f.isFile) continue
            runCatching {
                val target = openDestination(c, t, path, "application/octet-stream")
                val existente = runCatching { c.contentResolver.openInputStream(target)?.use { it.readBytes() } }.getOrNull()
                if (existente == null || existente.isEmpty()) {
                    c.contentResolver.openOutputStream(target, "wt")?.use { it.write(f.readBytes()) }
                }
                out.add(target)
            }
        }
        return out
    }

    /** A midia que acompanha a pasta publica da exportacao (Download/perfis-wca/midias). */
    private fun readPublicMedia(c: Context, t: String): ByteArray? = runCatching {
        val cr = c.contentResolver
        val sel = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?"
        cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf("%$PASTA_DOWNLOADS/medias%", t), null)?.use { cur ->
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
        val data = c.contentResolver.openInputStream(origem)?.use { readPackage(c, it) }
            ?: error("Arquivo de perfis inválido.")
        val importado = ArmazenamentoFluxos.migrarSchema(JSONObject(data.json))
        val list = importado.optJSONArray("fluxos") ?: error("Nenhum perfil encontrado no arquivo.")
        val base = JSONObject(ArmazenamentoFluxos.listar(c))
        val fluxos = base.getJSONArray("fluxos")
        val ids = HashSet<String>()
        val names = HashSet<String>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            ids += f.optString("id"); names += normalizarNome(f.optString("nameText"))
        }
        var novos = 0; var pulados = 0
        for (i in 0 until list.length()) {
            val f = list.getJSONObject(i)
            val id = f.optString("id")
            if (id.isBlank() || id in ids) { pulados++; continue }
            // Midias ANTES do salvar: a validacao exige o arquivo presente no aparelho.
            for (t in token.findAll(f.toString()).map { it.value }.toSet()) {
                val bytes = data.mediaFiles[t] ?: readPublicMedia(c, t) ?: continue
                val target = File(mediaDir(c), t)
                if (!target.exists()) runCatching {
                    target.parentFile?.mkdirs(); target.writeBytes(bytes)
                }
            }
            var nameText = f.optString("nameText").ifBlank { "Perfil" }
            if (normalizarNome(nameText) in names) {
                val root = nameText; var n = 1
                while (true) {
                    nameText = if (n == 1) "$root (importado)" else "$root (importado $n)"
                    if (normalizarNome(nameText) !in names) break
                    n++
                }
                f.put("nameText", nameText)
            }
            names += normalizarNome(nameText); ids += id
            fluxos.put(f); novos++
        }
        if (novos > 0) {
            // O salvar revalida tudo (inclusive nomes repetidos) e anuncia a mudanca
            // para as telas abertas se refazerem sozinhas.
            ArmazenamentoFluxos.save(c, base.toString())
        }
        return Resultado(novos, pulados)
    }

    private class Pacote(val json: String, val mediaFiles: Map<String, ByteArray>)

    private fun readPackage(c: Context, entrada: InputStream): Pacote {
        val bruto = entrada.readBytes()
        require(bruto.size <= MAX_ARQUIVO) { "Arquivo de perfis inválido." }
        val ehZip = bruto.size > 4 && bruto[0] == 'P'.code.toByte() && bruto[1] == 'K'.code.toByte()
        if (!ehZip) return Pacote(String(bruto, Charsets.UTF_8), emptyMap())
        var json: String? = null
        val mediaFiles = HashMap<String, ByteArray>()
        java.util.zip.ZipInputStream(bruto.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                require(e.size <= MAX_ENTRADA) { "Arquivo de perfis inválido." }
                val bytes = zip.readBytes()
                when {
                    e.name == "fluxos.json" || e.name == "perfis.json" -> json = String(bytes, Charsets.UTF_8)
                    e.name.startsWith("midias/") && token.matches(e.name.removePrefix("midias/")) ->
                        mediaFiles[e.name.removePrefix("midias/")] = bytes
                }
                zip.closeEntry()
            }
        }
        return Pacote(json ?: error("Nenhum perfil encontrado no arquivo."), mediaFiles)
    }
}
