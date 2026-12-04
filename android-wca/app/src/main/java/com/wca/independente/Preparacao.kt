package com.wca.independente

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** Prepara cópias verificadas sem tocar nos arquivos do Tasker. */
object Preparacao {
    private const val REPO = "https://api.github.com/repos/multihubandredye-prog/WCA-APK/releases?per_page=30"
    private const val LIMIT = 200L * 1024 * 1024
    private val filenames = listOf("whatsapp-wca-aarch64.bin", "ffmpeg-wca-aarch64.bin")
    // O executável independente é um artefato separado; a release 1.3.50 do Tasker permanece intocada.
    private val coreIndependente = Asset("whatsapp-wca-aarch64.bin", "https://github.com/multihubandredye-prog/WCA-APK/releases/download/apk-wca-1.0-dev28-46552419186-1/whatsapp-wca-independente-arm64.bin", 39555256L, "f04ac375c5f411dbddf9462aa683018874ecd83cc36bd59ac6d64930521804cf")
    private val lock = Any()
    private data class Asset(val name: String, val url: String, val size: Long, val sha: String)
    private data class Release(val tag: String, val id: Long, val assets: List<Asset>)

    private fun approved(url: URL): Boolean {
        val host = url.host.lowercase(Locale.ROOT)
        return url.protocol == "https" && url.port in listOf(-1, 443) &&
            host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    }
    private fun connect(initial: String): HttpURLConnection {
        var url = URL(initial)
        repeat(6) {
            require(approved(url)) { "Endereço de download não permitido." }
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "WCA-Android-Dev")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            val status = c.responseCode
            if (status in 300..399) {
                val location = c.getHeaderField("Location") ?: throw IllegalStateException("Redirecionamento inválido.")
                url = URL(url, location)
                c.disconnect()
            } else if (status == 200) return c
            else { c.disconnect(); throw IllegalStateException("GitHub respondeu HTTP $status.") }
        }
        throw IllegalStateException("Redirecionamentos em excesso.")
    }
    private fun latestRelease(): Release {
        val c = connect(REPO)
        val json = try {
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    total += n; require(total <= 4 * 1024 * 1024) { "Resposta muito grande." }
                    out.write(buffer, 0, n)
                }
                out.toString("UTF-8")
            }
            JSONArray(bytes)
        } finally { c.disconnect() }
        for (i in 0 until json.length()) {
            val r = json.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val title = r.optString("name")
            if (!Regex("\\[\\s*(core|full)\\s*]", RegexOption.IGNORE_CASE).containsMatchIn(title)) continue
            val assets = r.optJSONArray("assets") ?: continue
            val found = mutableMapOf<String, Asset>()
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j); val name = a.optString("name")
                if (name !in filenames) continue
                val size = a.optLong("size")
                val rawDigest = a.optString("digest")
                if (!rawDigest.startsWith("sha256:")) continue
                val digest = rawDigest.removePrefix("sha256:").lowercase(Locale.ROOT)
                val url = a.optString("browser_download_url")
                if (size in 1..LIMIT && digest.matches(Regex("[0-9a-f]{64}")) && runCatching { approved(URL(url)) }.getOrDefault(false))
                    found[name] = Asset(name, url, size, digest)
            }
            if (found.containsKey("ffmpeg-wca-aarch64.bin")) {
                // A API de Tasker não é baixada para novas instalações do APK.
                found["whatsapp-wca-aarch64.bin"] = coreIndependente
                val id = r.optLong("id"); val tag = r.optString("tag_name")
                if (id > 0 && tag.isNotBlank()) return Release(tag, id, filenames.map { found.getValue(it) })
            }
        }
        throw IllegalStateException("Nenhuma release estável CORE/FULL com os dois arquivos e SHA-256 foi encontrada.")
    }
    private fun hex(md: MessageDigest): String = md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun download(a: Asset, dir: File, progress: (String) -> Unit) {
        val out = File(dir, a.name)
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val c = connect(a.url)
        try {
            c.inputStream.use { input -> FileOutputStream(out).use { output ->
                val buffer = ByteArray(65536); var last = -1
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    total += n
                    require(total <= a.size && total <= LIMIT) { "Tamanho inválido: ${a.name}" }
                    output.write(buffer, 0, n); md.update(buffer, 0, n)
                    val pct = (total * 100 / a.size).toInt()
                    if (pct / 5 != last) { last = pct / 5; progress("Baixando ${a.name}: $pct%") }
                }
                output.fd.sync()
            } }
        } finally { c.disconnect() }
        require(total == a.size && hex(md) == a.sha) { "Falha de integridade: ${a.name}" }
    }
    private fun isValid(dir: File): Boolean = runCatching {
        val data = JSONObject(File(dir, "manifest.json").readText())
        filenames.all { name ->
            val asset = data.getJSONObject("assets").getJSONObject(name)
            val f = File(dir, name)
            if (!f.isFile || f.length() != asset.getLong("size")) false
            else {
                val md = MessageDigest.getInstance("SHA-256")
                f.inputStream().use { input -> val buffer = ByteArray(65536); while (true) { val n = input.read(buffer); if (n < 0) break; md.update(buffer, 0, n) } }
                hex(md) == asset.getString("sha256")
            }
        }
    }.getOrDefault(false)
    private fun binarioIndependenteValido(file: File): Boolean = runCatching {
        if (!file.isFile || file.length() != coreIndependente.size) false else {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val b = ByteArray(65536); while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) } }
            hex(md) == coreIndependente.sha
        }
    }.getOrDefault(false)
    /** Usa o núcleo adaptado preparado ou baixa uma cópia separada, sem substituir o pacote anterior. */
    fun nucleoIndependente(context: Context, prepared: File, progress: (String) -> Unit): File = synchronized(lock) {
        val preparedBin = File(prepared, coreIndependente.name)
        if (binarioIndependenteValido(preparedBin)) return@synchronized preparedBin
        val parent = File(context.filesDir, "wca-core-independente")
        check(parent.isDirectory || parent.mkdirs()) { "Não foi possível preparar a pasta do núcleo." }
        val installed = File(parent, coreIndependente.name)
        if (binarioIndependenteValido(installed)) return@synchronized installed
        progress("Baixando núcleo da API…")
        val dir = File(parent, ".download-${System.nanoTime()}")
        check(dir.mkdir()) { "Não foi possível criar pasta temporária." }
        try {
            download(coreIndependente, dir, progress)
            val source = File(dir, coreIndependente.name)
            check(binarioIndependenteValido(source)) { "Integridade do núcleo não confirmada." }
            val atomic = android.util.AtomicFile(installed); val stream = atomic.startWrite()
            try { source.inputStream().use { it.copyTo(stream) }; atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
            check(binarioIndependenteValido(installed)) { "Integridade do núcleo instalado não confirmada." }
            installed
        } finally { dir.deleteRecursively() }
    }
    fun raiz(context: Context): File {
        val externa = context.getSharedPreferences("api_local", Context.MODE_PRIVATE).getBoolean("armazenamento_externo", false)
        return if (externa) context.getExternalFilesDir(null) ?: error("Armazenamento Android/data indisponível.") else context.filesDir
    }
    fun pastaPreparada(context: Context): File? = synchronized(lock) {
        val parent = File(raiz(context), "wca-core")
        val preferred = context.getSharedPreferences("api_local", Context.MODE_PRIVATE).getLong("prepared_release_id", 0L)
        if (preferred > 0) {
            val chosen = File(parent, "release-$preferred")
            if (chosen.isDirectory && isValid(chosen)) return@synchronized chosen
        }
        parent.listFiles()?.filter { it.isDirectory && it.name.startsWith("release-") && isValid(it) }?.maxByOrNull { it.lastModified() }
    }
    fun status(context: Context): String = synchronized(lock) {
        val valid = pastaPreparada(context)
        if (valid == null) "Nenhum pacote verificado neste aplicativo."
        else "Arquivos preparados: ${JSONObject(File(valid, "manifest.json").readText()).optString("tag", "versão desconhecida")}."
    }
    fun preparar(context: Context, reinstalar: Boolean = false, progress: (String) -> Unit): String = synchronized(lock) {
        require(Build.SUPPORTED_ABIS.contains("arm64-v8a")) { "Este pacote de API exige Android arm64-v8a." }
        progress("Consultando releases estáveis da API…")
        val r = latestRelease()
        val parent = File(raiz(context), "wca-core"); check(parent.isDirectory || parent.mkdirs())
        val dest = File(parent, "release-${r.id}")
        if (dest.exists() && !reinstalar) {
            check(isValid(dest)) { "Pacote existente não passou na verificação; nenhum arquivo foi substituído." }
            nucleoIndependente(context, dest, progress)
            check(context.getSharedPreferences("api_local", Context.MODE_PRIVATE).edit().putLong("prepared_release_id", r.id).commit())
            return@synchronized "Arquivos preparados e núcleo da API verificado (${r.tag})."
        }
        val tmp = File(parent, ".download-${r.id}-${System.nanoTime()}")
        check(tmp.mkdir()) { "Não foi possível criar a pasta temporária." }
        try {
            r.assets.forEach { download(it, tmp, progress) }
            val assets = JSONObject()
            r.assets.forEach { assets.put(it.name, JSONObject().put("size", it.size).put("sha256", it.sha)) }
            File(tmp, "manifest.json").writeText(JSONObject().put("tag", r.tag).put("assets", assets).toString())
            check(isValid(tmp)) { "Falha na verificação final." }
            val backup = File(parent, ".anterior-${r.id}-${System.nanoTime()}")
            val existed = dest.exists()
            if (existed) check(dest.renameTo(backup)) { "Não foi possível preservar a instalação anterior." }
            if (!tmp.renameTo(dest)) {
                if (existed) check(backup.renameTo(dest)) { "Não foi possível restaurar a instalação anterior." }
                error("Não foi possível concluir a preparação.")
            }
            check(context.getSharedPreferences("api_local", Context.MODE_PRIVATE).edit().putLong("prepared_release_id", r.id).commit())
            "Arquivos preparados e verificados (${r.tag})."
        } finally { if (tmp.exists()) tmp.deleteRecursively() }
    }
}
