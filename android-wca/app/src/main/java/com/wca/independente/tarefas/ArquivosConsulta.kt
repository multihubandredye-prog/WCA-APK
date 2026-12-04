package com.wca.independente.tarefas

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import java.io.File
import java.net.URL
import java.util.UUID

/**
 * Arquivo local das consultas (foto do avatar, etc.).
 *
 * A foto vem de uma URL da API, que roda em 127.0.0.1:3000. O WebView da aba ENVIOS
 * NÃO enxerga loopback e também não baixa arquivos sozinho — por isso a foto não
 * aparecia e "salvar em Download" não tinha o que salvar. Aqui o Android baixa a
 * imagem e guarda em filesDir/consultas; a página recebe
 * https://consulta.wca.invalid/<id>/<arquivo> e o shouldInterceptRequest entrega o
 * arquivo. Assim a foto aparece na hora, sem abrir navegador, e o Download grava
 * exatamente esses mesmos bytes.
 */
object ArquivosConsulta {
    private const val HOST = "consulta.wca.invalid"
    private const val MAX_BYTES = 3_000_000
    private val lock = Any()
    private val cache = HashMap<String, Pair<File, String>>()

    private fun pasta(c: Context): File = File(c.filesDir, "consultas").apply { if (!isDirectory) mkdirs() }

    private fun extensao(url: String): String {
        val caminho = url.substringBefore('?').substringAfterLast('/')
        val ext = caminho.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "webp", "gif" -> ext
            else -> "jpg"
        }
    }

    /**
     * Baixa a imagem e devolve a URL local ("" quando a imagem nao veio). O id e o
     * mesmo de [baixar] para o Download reaproveitar o arquivo ja gravado.
     */
    fun guardar(c: Context, id: String, url: String): String {
        require(url.startsWith("http://") || url.startsWith("https://")) { "Endereço da foto inválido." }
        val arquivo = baixar(c, id, url) ?: return ""
        return "https://$HOST/$id/${arquivo.name}"
    }

    /** Baixa uma vez; se o arquivo ja existe (mesmo id) nao baixa de novo. */
    private fun baixar(c: Context, id: String, url: String): File? = runCatching {
        synchronized(lock) {
            val ext = extensao(url)
            val destino = File(pasta(c), "$id.$ext")
            if (destino.isFile && destino.length() in 1..MAX_BYTES.toLong()) return destino
            val conexao = URL(url).openConnection().apply {
                connectTimeout = 8000; readTimeout = 15000
                setRequestProperty("Accept", "image/*")
            }
            val bytes = conexao.getInputStream().use { entrada ->
                val saida = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val lidos = entrada.read(buffer)
                    if (lidos <= 0) break
                    saida.write(buffer, 0, lidos)
                    check(saida.size() <= MAX_BYTES) { "A foto é grande demais." }
                }
                saida.toByteArray()
            }
            check(bytes.isNotEmpty()) { "A foto veio vazia." }
            val temporario = File(destino.parentFile, destino.name + ".parcial")
            temporario.writeBytes(bytes)
            check(temporario.renameTo(destino)) { "Não foi possível guardar a foto." }
            cache[id] = destino to (if (ext == "png") "image/png" else if (ext == "webp") "image/webp" else "image/jpeg")
            destino
        }
    }.getOrNull()

    /** Baixa a imagem de novo e devolve os bytes (usado quando nao ha arquivo guardado). */
    fun guardarNovamente(c: Context, url: String): ByteArray? {
        val id = novoId()
        val arquivo = baixar(c, id, url) ?: return null
        return runCatching { arquivo.readBytes() }.getOrNull()
    }

    /** Bytes do arquivo ja baixado (para gravar em Download sem outra conexao). */
    fun bytes(c: Context, id: String): ByteArray? = runCatching {
        val arquivo = synchronized(lock) { cache[id]?.first } ?: pasta(c).listFiles()?.firstOrNull { it.name.startsWith("$id.") && !it.name.endsWith(".parcial") }
        arquivo?.takeIf { it.isFile && it.length() in 1..MAX_BYTES.toLong() }?.readBytes()
    }.getOrNull()

    /**
     * Grava a foto em Download/avatar-<numero>.jpg. Devolve o nome do arquivo (para a
     * tela dizer onde ficou) ou "" quando falhou. Usa MediaStore no Android 10+.
     */
    fun salvarEmDownload(c: Context, numero: String, bytes: ByteArray): String {
        val nome = "avatar-" + numero.replace(Regex("[^0-9]"), "").ifBlank { "wca" } + ".jpg"
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val valores = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, nome)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = c.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores) ?: return ""
                c.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return ""
                valores.clear(); valores.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                c.contentResolver.update(uri, valores, null, null)
            } else {
                val pasta = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                if (!pasta.isDirectory && !pasta.mkdirs()) return ""
                File(pasta, nome).writeBytes(bytes)
            }
            nome
        }.getOrDefault("")
    }

    private fun tipo(nome: String): String = when {
        nome.endsWith(".png") -> "image/png"
        nome.endsWith(".webp") -> "image/webp"
        nome.endsWith(".gif") -> "image/gif"
        else -> "image/jpeg"
    }

    /** Entrega o arquivo guardado para o WebView (chamado no shouldInterceptRequest). */
    fun responder(c: Context, requisicao: WebResourceRequest?): WebResourceResponse? {
        val uri = requisicao?.url ?: return null
        if (uri.host != HOST) return null
        val nome = uri.lastPathSegment?.takeIf { it.matches(Regex("[a-f0-9]{8,64}\\.[a-z]{3,4}")) } ?: return null
        val arquivo = File(pasta(c), nome)
        if (!arquivo.isFile) return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(),
            java.io.ByteArrayInputStream(ByteArray(0)))
        return runCatching {
            WebResourceResponse(tipo(nome), null, 200, "OK",
                mapOf("Cache-Control" to "no-store", "Access-Control-Allow-Origin" to "*"),
                arquivo.inputStream())
        }.getOrNull()
    }

    /** Apaga um arquivo ja usado (a foto atual do grupo e so para exibir). */
    fun limparUm(c: Context, id: String) {
        if (!id.matches(Regex("[a-f0-9]{8,64}"))) return
        synchronized(lock) {
            cache.remove(id)
            runCatching { pasta(c).listFiles()?.forEach { if (it.name.startsWith("$id.")) it.delete() } }
        }
    }

    /** Limpa arquivos de consultas antigas (chamado ao fechar a aba). */
    fun limpar(c: Context) {
        synchronized(lock) {
            cache.clear()
            runCatching { pasta(c).listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 60L * 60 * 1000) it.delete() } }
        }
    }

    fun novoId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
}
