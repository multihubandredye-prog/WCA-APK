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

/** Progresso da preparação: texto, etapa (0..3) e percentual do arquivo atual. */
data class ProgressoBaixado(val etapa: Int, val texto: String, val percentual: Int = -1)

/** Prepara cópias verificadas sem tocar nos arquivos do Tasker. */
object Preparacao {
    const val ETAPA_CONSULTA = 0
    const val ETAPA_BINARIO = 1
    const val ETAPA_VERIFICACAO = 2
    const val ETAPA_PRONTO = 3
    // Os binários ficam na release da versão da API (tag "1.3.50"), abaixo das
    // releases do aplicativo; copiados pelo workflow "Binários" a partir do
    // repositório onde são compilados.
    // O app baixa sempre daqui: um endereço só, com o SHA-256 conferido a cada download.
    //
    // A listagem sai em ordem de criação (da mais nova para a mais antiga) e cada
    // release do aplicativo ocupa uma posição. Com `per_page=30` a release da API
    // ficava FORA da página assim que o aplicativo passou da 30ª versão: a busca
    // varria só versões do app e terminava em "Nenhuma release de binários...".
    // Uma página só aceita até 100 itens; pedimos 100 e, se ainda assim a release
    // não estiver lá, seguimos para a próxima página (ver [releases]).
    private const val REPO = "https://api.github.com/repos/multihubandredye-prog/WCA-APK/releases?per_page=100"
    private const val MAX_PAGINAS = 5
    private const val LIMIT = 200L * 1024 * 1024
    private val filenames = listOf("whatsapp-wca-aarch64.bin", "ffmpeg-wca-aarch64.bin")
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
    /**
     * Release da API (a que tem os dois binários), procurando na listagem.
     *
     * A listagem do GitHub vem da release mais nova para a mais antiga e inclui
     * TODAS as releases do repositório — as do aplicativo também. Os binários
     * ficam numa release só, então ela vai descendo de posição a cada versão
     * publicada. Por isso a busca percorre páginas em vez de olhar um número
     * fixo de itens.
     */
    private fun latestRelease(): Release {
        var falha: Throwable? = null
        for (pagina in 1..MAX_PAGINAS) {
            val itens = try {
                listar(if (pagina == 1) REPO else "$REPO&page=$pagina")
            } catch (erro: Throwable) {
                falha = erro
                break
            }
            if (itens.length() == 0) break // acabaram as páginas
            procurar(itens)?.let { return it }
        }
        // Erro de rede não é "release inexistente": a mensagem tem de dizer a verdade.
        falha?.let { throw it }
        throw IllegalStateException("Nenhuma release de binários com os dois arquivos e SHA-256 foi encontrada.")
    }

    /** Lê uma página da listagem de releases. */
    private fun listar(endereco: String): JSONArray {
        val c = connect(endereco)
        val bytes = try {
            c.inputStream.use { input ->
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
        } finally { c.disconnect() }
        return JSONArray(bytes)
    }

    /** Procura a release de binários entre os itens de uma página; null se não estiver nela. */
    private fun procurar(json: JSONArray): Release? {
        for (i in 0 until json.length()) {
            val r = json.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            // Release da API (tag = versão, ex.: 1.3.50), com os dois binários dentro.
            if (!Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$").matches(tag)) continue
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
            // Precisa dos DOIS binários na mesma release, com tamanho e SHA-256 válidos.
            if (found.keys.containsAll(filenames)) {
                val id = r.optLong("id")
                if (id > 0 && tag.isNotBlank()) return Release(tag, id, filenames.map { found.getValue(it) })
            }
        }
        return null
    }

    private fun hex(md: MessageDigest): String = md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun download(a: Asset, dir: File, etapa: Int, progress: (ProgressoBaixado) -> Unit) {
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
                    // atualiza a cada 2% para a barra andar suave, sem inundar a interface
                    if (pct / 2 != last) { last = pct / 2; progress(ProgressoBaixado(etapa, "Baixando ${a.name}", pct)) }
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
    /**
     * O binário da API na pasta preparada está integro? O tamanho e o SHA-256 saem do
     * manifest.json gravado no download (antes vinham de uma constante fixa no codigo,
     * que precisava ser trocada a mao a cada versao do binario).
     */
    private fun binarioIndependenteValido(file: File, esperado: Asset? = null): Boolean = runCatching {
        val alvo = esperado ?: run {
            val manifest = JSONObject(File(file.parentFile, "manifest.json").readText())
            val asset = manifest.getJSONObject("assets").getJSONObject(file.name)
            Asset(file.name, "", asset.getLong("size"), asset.getString("sha256"))
        }
        if (!file.isFile || file.length() != alvo.size) false else {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val b = ByteArray(65536); while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) } }
            hex(md) == alvo.sha
        }
    }.getOrDefault(false)
    /** Usa o núcleo adaptado preparado ou baixa uma cópia separada, sem substituir o pacote anterior. */
    fun nucleoIndependente(context: Context, prepared: File, progress: (String) -> Unit): File = synchronized(lock) {
        val nome = "whatsapp-wca-aarch64.bin"
        val preparedBin = File(prepared, nome)
        if (binarioIndependenteValido(preparedBin)) return@synchronized preparedBin
        // Fora da pasta preparada: usa o binario da MESMA release do pacote (com o
        // SHA-256 do manifest), para nao misturar versoes de API.
        val esperado = runCatching {
            val manifest = JSONObject(File(prepared, "manifest.json").readText())
            val asset = manifest.getJSONObject("assets").getJSONObject(nome)
            Asset(nome, asset.optString("url"), asset.getLong("size"), asset.getString("sha256"))
        }.getOrNull()
        val parent = File(context.filesDir, "wca-core-independente")
        check(parent.isDirectory || parent.mkdirs()) { "Não foi possível preparar a pasta do núcleo." }
        val installed = File(parent, nome)
        if (binarioIndependenteValido(installed, esperado)) return@synchronized installed
        progress("Baixando núcleo da API…")
        val dir = File(parent, ".download-${System.nanoTime()}")
        check(dir.mkdir()) { "Não foi possível criar pasta temporária." }
        try {
            val fonte = esperado?.takeIf { it.url.startsWith("http") }
                ?: error("O pacote preparado não trouxe o binário da API. Reinstale a API.")
            download(fonte, dir, ETAPA_VERIFICACAO) { p -> progress(p.texto) }
            val source = File(dir, fonte.name)
            check(binarioIndependenteValido(source, esperado)) { "Integridade do núcleo não confirmada." }
            val atomic = android.util.AtomicFile(installed); val stream = atomic.startWrite()
            try { source.inputStream().use { it.copyTo(stream) }; atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
            check(binarioIndependenteValido(installed, esperado)) { "Integridade do núcleo instalado não confirmada." }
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
    fun preparar(context: Context, reinstalar: Boolean = false, progress: (String) -> Unit): String =
        prepararLinha(context, reinstalar) { p -> progress(p.texto) }

    /** Igual a [preparar], mas entrega etapa e percentual para a interface desenhar a barra. */
    fun prepararLinha(context: Context, reinstalar: Boolean = false, progress: (ProgressoBaixado) -> Unit): String = synchronized(lock) {
        require(Build.SUPPORTED_ABIS.contains("arm64-v8a")) { "Este pacote de API exige Android arm64-v8a." }
        progress(ProgressoBaixado(ETAPA_CONSULTA, "Consultando a versão mais recente…"))
        val r = latestRelease()
        // A API em execução segura o binário aberto ("text file busy") e a porta
        // 3000: sem encerrá-la ANTES da cópia, a troca do núcleo falha ou o
        // reinício no fim encontra a porta ocupada. Era isso que obrigava a sair
        // e voltar ao aplicativo para conseguir reiniciar.
        progress(ProgressoBaixado(ETAPA_BINARIO, "Encerrando a API para trocar os arquivos…"))
        ApiLocal.registrarApiParada()
        val donoDaPorta = ApiLocal.encerrarEsperando()
        if (donoDaPorta != null) {
            runCatching { android.os.Process.killProcess(donoDaPorta.name.toInt()) }
            val inicio = android.os.SystemClock.elapsedRealtime()
            while (android.os.SystemClock.elapsedRealtime() - inicio < 3_000 && ApiLocal.portaOcupada()) {
                try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
            }
        }
        val parent = File(raiz(context), "wca-core"); check(parent.isDirectory || parent.mkdirs())
        val dest = File(parent, "release-${r.id}")
        if (dest.exists() && !reinstalar) {
            check(isValid(dest)) { "Pacote existente não passou na verificação; nenhum arquivo foi substituído." }
            nucleoIndependente(context, dest) { t -> progress(ProgressoBaixado(ETAPA_VERIFICACAO, t)) }
            check(context.getSharedPreferences("api_local", Context.MODE_PRIVATE).edit().putLong("prepared_release_id", r.id).commit())
            return@synchronized "Arquivos preparados e núcleo da API verificado (${r.tag})."
        }
        val tmp = File(parent, ".download-${r.id}-${System.nanoTime()}")
        check(tmp.mkdir()) { "Não foi possível criar a pasta temporária." }
        try {
            r.assets.forEachIndexed { i, asset -> download(asset, tmp, ETAPA_BINARIO) { p ->
                val base = p.percentual.coerceAtLeast(0)
                progress(p.copy(percentual = ((i * 100 + base) / r.assets.size)))
            } }
            val assets = JSONObject()
            r.assets.forEach { assets.put(it.name, JSONObject().put("size", it.size).put("sha256", it.sha)) }
            File(tmp, "manifest.json").writeText(JSONObject().put("tag", r.tag).put("assets", assets).toString())
            progress(ProgressoBaixado(ETAPA_VERIFICACAO, "Conferindo a integridade dos arquivos…"))
            check(isValid(tmp)) { "Falha na verificação final." }
            val backup = File(parent, ".anterior-${r.id}-${System.nanoTime()}")
            val existed = dest.exists()
            if (existed) check(dest.renameTo(backup)) { "Não foi possível preservar a instalação anterior." }
            if (!tmp.renameTo(dest)) {
                if (existed) check(backup.renameTo(dest)) { "Não foi possível restaurar a instalação anterior." }
                error("Não foi possível concluir a preparação.")
            }
            check(context.getSharedPreferences("api_local", Context.MODE_PRIVATE).edit().putLong("prepared_release_id", r.id).commit())
            progress(ProgressoBaixado(ETAPA_PRONTO, "Pronto", 100))
            "Arquivos preparados e verificados (${r.tag})."
        } finally { if (tmp.exists()) tmp.deleteRecursively() }
    }
}
