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
data class ProgressoBaixado(val step: Int, val text: String, val percentual: Int = -1)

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
    // O mesmo pacote, servido por github.com: os endereços de asset e o feed Atom não
    // entram na cota de 60 consultas por hora por IP que api.github.com aplica.
    private const val FEED = "https://github.com/multihubandredye-prog/WCA-APK/releases.atom"
    private const val BAIXAR = "https://github.com/multihubandredye-prog/WCA-APK/releases/download"
    /** Arquivo de conferência publicado ao lado dos binários em cada release. */
    private const val SOMAS = "SHA256SUMS.txt"

    /**
     * Mensagem de cota cheia. Fica numa constante sem interpolação de propósito:
     * `IdiomaWca`/`TraducaoGlobal` só traduzem a frase INTEIRA, então um texto do
     * tipo "HTTP $status" existiria no catálogo mas nunca seria usado na tela.
     */
    private const val COTA_CHEIA =
        "O GitHub recusou a consulta por limite de endereço. Troque de conexão, como wi-fi ou dados móveis, e tente de novo."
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
            else {
                c.disconnect()
                // 403/429 aqui quase sempre é cota de IP, não recusa do arquivo: a mensagem
                // precisa dizer o que o usuário pode fazer, porque "HTTP 403" sozinho não diz.
                if (status == 403 || status == 429) {
                    // O número vai para o logcat; na tela fica a frase inteira,
                    // porque a tradução só troca quando conhece o texto TODO --
                    // "HTTP $status" dentro da mensagem nunca casaria com o catálogo.
                    android.util.Log.w("WCA", "GitHub respondeu HTTP $status")
                    throw IllegalStateException(COTA_CHEIA)
                }
                throw IllegalStateException("GitHub respondeu HTTP $status.")
            }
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
            val items = try {
                listar(if (pagina == 1) REPO else "$REPO&page=$pagina")
            } catch (erro: Throwable) {
                falha = erro
                break
            }
            if (items.length() == 0) break // acabaram as páginas
            procurar(items)?.let { return it }
        }
        // A listagem é o endereço mais visado por cota. api.github.com libera poucas
        // consultas por hora por IP e conta TODOS os aparelhos que saem pelo mesmo
        // endereço da operadora: no 4G brasileiro o 403 chega rápido, e o download
        // parava em "GitHub respondeu HTTP 403" com a release publicada e intacta.
        // Os endereços diretos da release não passam por essa cota, então são
        // tentados antes de qualquer falha ser declarada.
        runCatching { releasePelosEnderecosDiretos() }.getOrNull()?.let { return it }
        // Erro de rede não é "release inexistente": a mensagem tem de dizer a verdade.
        falha?.let { throw it }
        throw IllegalStateException("Nenhuma release de binários com os dois arquivos e SHA-256 foi encontrada.")
    }

    /**
     * Release da API achada sem a API de listagem.
     *
     * O feed Atom das releases dá as tags mais novas e o arquivo `SHA256SUMS.txt` da
     * própria release dá o SHA-256 de cada binário. Os dois endereços são servidos por
     * github.com e não contam na cota de consultas por hora -- mesmo recurso já usado
     * em `Atualizacoes.consultarFeed`, que é por isso a janela "O QUE MUDOU" continua
     * mostrando a versão nova quando o download nega.
     *
     * O tamanho dos arquivos não vem daqui: chega do `Content-Length` da resposta em
     * [download], e é com o tamanho baixado que o manifest é escrito (senão a
     * verificação posterior compararia o arquivo com zero).
     */
    private fun releasePelosEnderecosDiretos(): Release? {
        val xml = text(FEED)
        val tags = Regex("releases/tag/([0-9]+\\.[0-9]+\\.[0-9]+)").findAll(xml)
            .map { it.groupValues[1] }.distinct().toList()
        if (tags.isEmpty()) return null
        for (tag in tags.take(10)) {
            val sufixos = runCatching { lerSomas(text("$BAIXAR/$tag/" + SOMAS)) }.getOrNull() ?: continue
            val achados = filenames.mapNotNull { nameText ->
                val sha = sufixos[nameText] ?: return@mapNotNull null
                Asset(nameText, "$BAIXAR/$tag/$nome", 0L, sha)
            }
            // Vale a release com os DOIS binários; a do aplicativo traz só o APK no
            // mesmo arquivo e continua descartada, como em [procurar].
            if (achados.size == filenames.size) {
                // Sem a listagem não há id numérico: usa-se um id negativo derivado da
                // tag. Os ids do GitHub são sempre positivos, então nunca colidem, e a
                // pasta `release-<id>` e a preferência prepared_release_id continuam
                // distinguindo uma versão da outra.
                return Release(tag, -(tag.hashCode().toLong() and 0x7fffffffL) - 1L, achados)
            }
        }
        return null
    }

    /** Lê as linhas `<sha-256>  <arquivo>` do SHA256SUMS.txt publicado na release. */
    private fun lerSomas(content: String): Map<String, String> =
        content.lineSequence().mapNotNull { row ->
            val parts = row.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val (sha, nameText) = parts
            if (!sha.matches(Regex("^[0-9a-f]{64}$"))) return@mapNotNull null
            nameText.trim() to sha.lowercase(Locale.ROOT)
        }.toMap()

    /** Baixa um endereço de github.com como texto, com o mesmo teto de [listar]. */
    private fun text(endereco: String): String {
        val c = connect(endereco)
        return try {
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
    private fun download(a: Asset, dir: File, step: Int, progress: (ProgressoBaixado) -> Unit): Long {
        val out = File(dir, a.name)
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val c = connect(a.url)
        // Pela listagem o tamanho já vem no JSON; pelo caminho direto ele chega aqui,
        // no Content-Length da resposta -- que é o mesmo número que a release publica.
        val esperado = if (a.size > 0L) a.size else c.contentLengthLong
        require(esperado in 1..LIMIT) { "Tamanho inválido: ${a.name}" }
        try {
            c.inputStream.use { input -> FileOutputStream(out).use { output ->
                val buffer = ByteArray(65536); var last = -1
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    total += n
                    require(total <= esperado && total <= LIMIT) { "Tamanho inválido: ${a.name}" }
                    output.write(buffer, 0, n); md.update(buffer, 0, n)
                    val pct = (total * 100 / esperado).toInt()
                    // atualiza a cada 2% para a barra andar suave, sem inundar a interface
                    if (pct / 2 != last) { last = pct / 2; progress(ProgressoBaixado(step, "Baixando ${a.name}", pct)) }
                }
                output.fd.sync()
            } }
        } finally { c.disconnect() }
        require(total == esperado && hex(md) == a.sha) { "Falha de integridade: ${a.name}" }
        return total
    }
    /**
     * Versao rapida para ESCOLHER a pasta preparada ao abrir o app (16/12: a tela
     * ficava em "Verificando arquivos locais..." enquanto tudo era rehasheado a cada
     * abertura).
     *
     * Depois de uma verificacao COMPLETA ([isValid]) bem-sucedida, o marcador
     * ".integridade" guarda o que foi conferido (manifesto + tamanho e data de cada
     * arquivo). Se nada mudou, a verificacao anterior continua valendo; qualquer
     * diferenca -- inclusive manifesto novo -- refaz tudo com SHA-256. A barreira de
     * instalacao e atualizacao (check(isValid(...))) continua usando SHA-256 sempre.
     */
    /** Assinatura do estado atual: manifesto + tamanho e data de cada arquivo. */
    private fun assinaturaDe(dir: File): String? = runCatching {
        val data = JSONObject(File(dir, "manifest.json").readText())
        val manifesto = filenames.joinToString("\n") { name ->
            val asset = data.getJSONObject("assets").getJSONObject(name)
            "$name ${asset.getLong("size")} ${asset.getString("sha256")}"
        }
        val atuais = filenames.joinToString("\n") { name ->
            val f = File(dir, name)
            "$name ${if (f.isFile) f.length() else -1L} ${if (f.isFile) f.lastModified() else 0L}"
        }
        manifesto + "\n--\n" + atuais
    }.getOrNull()

    /**
     * Grava o marcador de "verificado" já na instalação (17/12). Sem isto, a
     * primeira abertura depois de ATUALIZAR rehasheava tudo de novo e a tela
     * ficava em "Verificando arquivos locais..." por vários segundos.
     */
    private fun gravarMarcadorIntegridade(dir: File) {
        val signature = assinaturaDe(dir) ?: return
        runCatching { File(dir, ".integridade").writeText(signature) }
    }

    private fun isValidRapido(dir: File): Boolean = runCatching {
        val signature = assinaturaDe(dir) ?: return@runCatching false
        val marcador = File(dir, ".integridade")
        if (marcador.isFile && marcador.readText() == signature) return@runCatching true
        // 17/12: diretório RECUSADO rehasheava a cada 5 s para sempre -- o marcador
        // de sucesso nunca nasce nele. Guardada a assinatura da recusa, a recusa se
        // repete sem custo; se qualquer arquivo mudar, a assinatura muda e a
        // verificação completa volta a rodar.
        val recusado = File(dir, ".invalido")
        if (recusado.isFile && recusado.readText() == signature) return@runCatching false
        if (!isValid(dir)) {
            runCatching { recusado.writeText(signature) }
            return@runCatching false
        }
        gravarMarcadorIntegridade(dir)
        runCatching { recusado.delete() }
        true
    }.getOrDefault(false)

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
        val target = esperado ?: run {
            val manifest = JSONObject(File(file.parentFile, "manifest.json").readText())
            val asset = manifest.getJSONObject("assets").getJSONObject(file.name)
            Asset(file.name, "", asset.getLong("size"), asset.getString("sha256"))
        }
        if (!file.isFile || file.length() != target.size) false else {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val b = ByteArray(65536); while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) } }
            hex(md) == target.sha
        }
    }.getOrDefault(false)
    /** Usa o núcleo adaptado preparado ou baixa uma cópia separada, sem substituir o pacote anterior. */
    fun nucleoIndependente(context: Context, prepared: File, progress: (String) -> Unit): File = synchronized(lock) {
        val nameText = "whatsapp-wca-aarch64.bin"
        val preparedBin = File(prepared, nameText)
        if (binarioIndependenteValido(preparedBin)) return@synchronized preparedBin
        // Fora da pasta preparada: usa o binario da MESMA release do pacote (com o
        // SHA-256 do manifest), para nao misturar versoes de API.
        val esperado = runCatching {
            val manifest = JSONObject(File(prepared, "manifest.json").readText())
            val asset = manifest.getJSONObject("assets").getJSONObject(nameText)
            Asset(nameText, asset.optString("url"), asset.getLong("size"), asset.getString("sha256"))
        }.getOrNull()
        val parent = File(context.filesDir, "wca-core-independente")
        check(parent.isDirectory || parent.mkdirs()) { "Não foi possível preparar a pasta do núcleo." }
        val installed = File(parent, nameText)
        if (binarioIndependenteValido(installed, esperado)) return@synchronized installed
        progress("Baixando núcleo da API…")
        val dir = File(parent, ".download-${System.nanoTime()}")
        check(dir.mkdir()) { "Não foi possível criar pasta temporária." }
        try {
            val source = esperado?.takeIf { it.url.startsWith("http") }
                ?: error("O pacote preparado não trouxe o binário da API. Reinstale a API.")
            download(source, dir, ETAPA_VERIFICACAO) { p -> progress(p.text) }
            val source = File(dir, source.name)
            check(binarioIndependenteValido(source, esperado)) { "Integridade do núcleo não confirmada." }
            val atomic = android.util.AtomicFile(installed); val stream = atomic.startWrite()
            try { source.inputStream().use { it.copyTo(stream) }; atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
            check(binarioIndependenteValido(installed, esperado)) { "Integridade do núcleo instalado não confirmada." }
            installed
        } finally { dir.deleteRecursively() }
    }
    fun root(context: Context): File {
        val externa = context.getSharedPreferences("api_local", Context.MODE_PRIVATE).getBoolean("armazenamento_externo", false)
        return if (externa) context.getExternalFilesDir(null) ?: error("Armazenamento Android/data indisponível.") else context.filesDir
    }
    fun pastaPreparada(context: Context): File? = synchronized(lock) {
        val parent = File(root(context), "wca-core")
        val preferred = context.getSharedPreferences("api_local", Context.MODE_PRIVATE).getLong("prepared_release_id", 0L)
        // `!= 0` e nao `> 0`: o caminho direto (sem a listagem) inventa um id NEGATIVO
        // justamente para nao colidir com os ids do GitHub. Com `> 0` a preferência
        // gravada por esse caminho era ignorada e a escolha caía na varredura por
        // data de modificação, que pode apontar para outra release.
        if (preferred != 0L) {
            val chosen = File(parent, "release-$preferred")
            if (chosen.isDirectory && isValidRapido(chosen)) return@synchronized chosen
        }
        parent.listFiles()?.filter { it.isDirectory && it.name.startsWith("release-") && isValidRapido(it) }?.maxByOrNull { it.lastModified() }
    }
    fun status(context: Context): String = synchronized(lock) {
        val valid = pastaPreparada(context)
        if (valid == null) "Nenhum pacote verificado neste aplicativo."
        else "Arquivos preparados: ${JSONObject(File(valid, "manifest.json").readText()).optString("tag", "versão desconhecida")}."
    }
    fun preparar(context: Context, reinstalar: Boolean = false, progress: (String) -> Unit): String =
        prepararLinha(context, reinstalar) { p -> progress(p.text) }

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
        val parent = File(root(context), "wca-core"); check(parent.isDirectory || parent.mkdirs())
        val dest = File(parent, "release-${r.id}")
        if (dest.exists() && !reinstalar) {
            check(isValid(dest)) { "Pacote existente não passou na verificação; nenhum arquivo foi substituído." }
            // Acabou de validar a SHA-256: o marcador evita repetir na próxima abertura.
            gravarMarcadorIntegridade(dest)
            nucleoIndependente(context, dest) { t -> progress(ProgressoBaixado(ETAPA_VERIFICACAO, t)) }
            check(context.getSharedPreferences("api_local", Context.MODE_PRIVATE).edit().putLong("prepared_release_id", r.id).commit())
            return@synchronized "Arquivos preparados e núcleo da API verificado (${r.tag})."
        }
        val tmp = File(parent, ".download-${r.id}-${System.nanoTime()}")
        check(tmp.mkdir()) { "Não foi possível criar a pasta temporária." }
        try {
            // O tamanho registrado no manifest é o baixado: no caminho direto ele não era
            // conhecido antes da resposta, e a verificação compara o arquivo com ele.
            val baixados = r.assets.mapIndexed { i, asset ->
                asset.copy(size = download(asset, tmp, ETAPA_BINARIO) { p ->
                    val base = p.percentual.coerceAtLeast(0)
                    progress(p.copy(percentual = ((i * 100 + base) / r.assets.size)))
                })
            }
            val assets = JSONObject()
            baixados.forEach { assets.put(it.name, JSONObject()
                .put("size", it.size).put("sha256", it.sha).put("url", it.url)) }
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
            // Tudo já foi a SHA-256 durante a preparação: o marcador nasce pronto e a
            // primeira abertura depois de atualizar não rehasheia nada (17/12).
            gravarMarcadorIntegridade(dest)
            progress(ProgressoBaixado(ETAPA_PRONTO, "Pronto", 100))
            "Arquivos preparados e verificados (${r.tag})."
        } finally { if (tmp.exists()) tmp.deleteRecursively() }
    }
}
