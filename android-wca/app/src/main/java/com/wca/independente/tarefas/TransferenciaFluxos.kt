package com.wca.independente.tarefas

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exporta e importa perfis inteiros (fluxos + mídias) para levar a outro aparelho.
 *
 * O arquivo é um .zip com `fluxos.json` na raiz e as mídias em `midias/<token>`.
 * A importação é uma MESCLAGEM que nunca toca no que já existe: perfil com o
 * mesmo id é ignorado (reimportar o mesmo arquivo não duplica nada), nome
 * repetido vira "Nome (importado)", e as mídias novas são copiadas antes da
 * validação — sem isso o `salvar` recusaria o documento por mídia ausente.
 *
 * Aceita também o .json puro (sem mídias), para o caso de o arquivo ter sido
 * cortado por algum aplicativo de mensagem no caminho.
 */
object TransferenciaFluxos {
    private const val MAX_ARQUIVO = 60L * 1024 * 1024
    private const val MAX_ENTRADA = 40L * 1024 * 1024

    private fun pasta(c: Context) = File(c.filesDir, "tarefas")
    private fun midias(c: Context) = File(pasta(c), "midias")
    private val token = Regex("[a-f0-9]{32}")

    /** Nomes comparados como o [ArmazenamentoFluxos.salvar] compara (NFKC, minúsculas, espaços únicos). */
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
     * Salva em Downloads (MediaStore, Android 10+) e devolve o Uri para
     * compartilhar. Em Android 8/9 o MediaStore de Downloads não existe: devolve
     * nulo e quem chama recorre ao seletor de arquivos.
     */
    fun exportarParaDownloads(c: Context, nome: String): Uri? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        return runCatching { exportarMediaStore(c, nome) }.getOrNull()
    }

    private fun exportarMediaStore(c: Context, nome: String): Uri? {
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nome)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores) ?: return null
        val bem = runCatching { c.contentResolver.openOutputStream(uri)?.use { escreverZip(c, it) } }.isSuccess
        if (!bem) { runCatching { c.contentResolver.delete(uri, null, null) }; return null }
        return uri
    }

    /** Escreve o pacote no Uri aberto pelo seletor (caminho de Android 8/9 e fallback). */
    fun exportarPara(c: Context, destino: Uri): String {
        c.contentResolver.openOutputStream(destino)?.use { escreverZip(c, it) }
            ?: error("Não foi possível exportar os perfis.")
        return "Perfil exportado para Downloads."
    }

    private fun escreverZip(c: Context, saida: java.io.OutputStream) {
        val json = ArmazenamentoFluxos.listar(c)
        val tokens = token.findAll(json).map { it.value }.toSortedSet()
        ZipOutputStream(saida.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("fluxos.json")); zip.write(json.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            for (t in tokens) {
                val f = File(midias(c), t)
                if (!f.isFile) continue
                zip.putNextEntry(ZipEntry("midias/$t"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Mescla os perfis do arquivo nos perfis do aparelho. Devolve quantos entraram
     * e quantos já existiam; nada do aparelho é alterado nem removido.
     */
    /** Quantos perfis entraram e quantos já existiam (pulados). */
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
            // Mídias ANTES do salvar: a validação exige o arquivo presente no aparelho.
            for (t in token.findAll(f.toString()).map { it.value }.toSet()) {
                val bytes = dados.midias[t] ?: continue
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
            // O salvar revalida tudo (inclusive nomes repetidos) e anuncia a mudança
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
        ZipInputStream(bruto.inputStream()).use { zip ->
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
