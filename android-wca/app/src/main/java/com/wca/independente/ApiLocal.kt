package com.wca.independente

import android.content.Context
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom

/** Experimento: controla somente o processo iniciado por este aplicativo. */
object ApiLocal {
    private const val PORT = 3000
    private var process: Process? = null
    private var lastStartupFailure: String? = null
    /** Codigo de saida e causa diagnosticada da ultima falha de inicializacao. */
    private var startupCode: String? = null
    private var startupCause: String? = null

    /** Monta a frase da falha no idioma escolhido (o estado guardado nao e' texto traduzido). */
    private fun falhaInicial(context: Context?): String {
        if (context == null) return "API OFFLINE"
        val causa = startupCause?.let { " " + IdiomaWca.t(context, "Possível causa:") + " $it." }
            ?: " " + IdiomaWca.t(context, "Causa não identificada pelo diagnóstico seguro.")
        return IdiomaWca.t(context, "API OFFLINE — processo encerrou na inicialização") + " (" +
            IdiomaWca.t(context, "código") + " ${startupCode ?: "?"}).$causa"
    }
    private val lock = Any()
    private fun credential(context: Context): String {
        val p = context.getSharedPreferences("api_local", Context.MODE_PRIVATE)
        val saved = p.getString("credential", null)
        if (!saved.isNullOrBlank()) return saved
        val b = ByteArray(32); SecureRandom().nextBytes(b)
        val result = "wca:" + Base64.encodeToString(b, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        check(p.edit().putString("credential", result).commit()) { "Não foi possível guardar a credencial da API." }
        return result
    }
    // Cria a configuração só se estiver ausente; nunca sobrescreve a do usuário.
    private fun prepararConfiguracao(context: Context, runtime: File): String {
        val config = File(runtime, ".env")
        if (!config.exists()) {
            val defaults = context.assets.open("wca-default.env").bufferedReader().use { it.readText() }
            // createNewFile impede substituição acidental se outro fluxo criar o arquivo.
            if (config.createNewFile()) config.writeText(defaults)
        }
        check(config.isFile && config.length() in 1..(256 * 1024)) { "Configuração .env ausente ou inválida." }
        // Migração restrita ao webhook legado exato. Mantém o restante da configuração
        // e deixa um backup antes de substituir; não modifica bancos ou sessões.
        val before = config.readText()
        val legacy = Regex("(?m)^([ \t]*WHATSAPP_WEBHOOK[ \t]*=[ \t]*)http://localhost:3129/Tasker[ \t]*\\r?$")
        if (legacy.containsMatchIn(before)) {
            val backup = File(runtime, ".env.antes-remover-webhook-tasker")
            if (!backup.exists()) {
                val out = java.io.FileOutputStream(backup)
                out.use { it.write(before.toByteArray(Charsets.UTF_8)); it.fd.sync() }
            }
            val updated = legacy.replace(before) { it.groupValues[1] }
            val atomic = android.util.AtomicFile(config)
            val out = atomic.startWrite()
            try { out.write(updated.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
            catch (e: Exception) { atomic.failWrite(out); throw e }
        }
        val auth = config.readLines().firstOrNull { it.trim().startsWith("APP_BASIC_AUTH=") }
            ?.substringAfter('=')?.trim()?.trim('"', '\'') ?: ""
        // A credencial interna continua privada; as do .env permitem Tasker local.
        return listOf(auth, credential(context)).filter { it.isNotBlank() }.joinToString(",")
    }
    fun configuracaoExiste(context: Context): Boolean = File(Preparacao.raiz(context), "wca-runtime/.env").isFile

    fun requisicao(context: Context, method: String, path: String, device: String? = null, body: String? = null): org.json.JSONObject {
        check(ControleLicenca.motivo(context) == null) { ControleLicenca.motivo(context) ?: "Licença indisponível." }
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val url = URL("http://127.0.0.1:$PORT$path")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 130000; c.instanceFollowRedirects = false
        c.requestMethod = method
        c.setRequestProperty("Authorization", "Basic " + Base64.encodeToString(credential(context).toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        c.setRequestProperty("Accept", "application/json")
        if (!device.isNullOrBlank()) c.setRequestProperty("X-Device-Id", device)
        try {
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            check(text.length <= 1_000_000) { "Resposta da API muito grande." }
            val json = if (text.isBlank()) org.json.JSONObject() else org.json.JSONObject(text)
            check(code in 200..299) { json.optString("message", "Erro HTTP $code").take(200) }
            return json
        } finally { c.disconnect() }
    }

    /**
     * Requisição multipart/form-data com VÁRIOS arquivos no mesmo campo, usada pelo
     * carrossel (/send/carousel): a API espera de 2 a 10 arquivos em `images`.
     */
    fun requisicaoMultipartVarios(context: Context, device: String?, path: String, campos: Map<String, String>,
                                  arquivos: List<File>, campoArquivo: String): org.json.JSONObject {
        check(ControleLicenca.motivo(context) == null) { ControleLicenca.motivo(context) ?: "Licença indisponível." }
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        require(arquivos.isNotEmpty()) { "Nenhum arquivo para enviar." }
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val limite = 16L * 1024L * 1024L
        for (arquivo in arquivos) require(arquivo.length() in 1..limite) { "Imagem inválida ou maior que 16 MB." }
        val fronteira = "wca" + java.util.UUID.randomUUID().toString().replace("-", "")
        val c = URL("http://127.0.0.1:$PORT$path").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 130000; c.instanceFollowRedirects = false
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Authorization", "Basic " + Base64.encodeToString(credential(context).toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$fronteira")
        if (!device.isNullOrBlank()) c.setRequestProperty("X-Device-Id", device)
        try {
            c.outputStream.use { bruto ->
                val out = java.io.BufferedOutputStream(bruto, 32 * 1024)
                fun texto(t: String) = out.write(t.toByteArray(Charsets.UTF_8))
                for ((chave, valor) in campos) {
                    texto("--$fronteira\r\n")
                    texto("Content-Disposition: form-data; name=\"$chave\"\r\n\r\n")
                    texto("$valor\r\n")
                }
                for ((indice, arquivo) in arquivos.withIndex()) {
                    // O nome do arquivo importa: sem títulos, a API usa esse nome como
                    // legenda de cada cartão.
                    texto("--$fronteira\r\n")
                    texto("Content-Disposition: form-data; name=\"$campoArquivo\"; filename=\"cartao${indice + 1}.jpg\"\r\n")
                    texto("Content-Type: image/jpeg\r\n\r\n")
                    arquivo.inputStream().use { it.copyTo(out, 32 * 1024) }
                    texto("\r\n")
                }
                texto("--$fronteira--\r\n")
                out.flush()
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val texto = stream?.bufferedReader()?.use { it.readText() } ?: ""
            check(texto.length <= 1_000_000) { "Resposta da API muito grande." }
            val json = if (texto.isBlank()) org.json.JSONObject() else org.json.JSONObject(texto)
            check(code in 200..299) { json.optString("message", "Erro HTTP $code").take(200) }
            return json
        } finally { c.disconnect() }
    }

    /**
     * Requisição multipart/form-data, usada só por /group/photo: a API espera o arquivo
     * no campo `photo` e o resto como campos de formulário. Sem `arquivo`, manda apenas
     * os campos — é assim que a própria API entende "remover a foto do grupo".
     */
    fun requisicaoMultipart(context: Context, device: String?, path: String, campos: Map<String, String>,
                            arquivo: File?, campoArquivo: String, nomeArquivo: String): org.json.JSONObject {
        check(ControleLicenca.motivo(context) == null) { ControleLicenca.motivo(context) ?: "Licença indisponível." }
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val limite = 16L * 1024L * 1024L
        require(arquivo == null || arquivo.length() in 1..limite) { "Imagem do grupo inválida ou maior que 16 MB." }
        val fronteira = "wca" + java.util.UUID.randomUUID().toString().replace("-", "")
        val c = URL("http://127.0.0.1:$PORT$path").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 130000; c.instanceFollowRedirects = false
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Authorization", "Basic " + Base64.encodeToString(credential(context).toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$fronteira")
        if (!device.isNullOrBlank()) c.setRequestProperty("X-Device-Id", device)
        try {
            c.outputStream.use { bruto ->
                val out = java.io.BufferedOutputStream(bruto, 32 * 1024)
                fun texto(t: String) = out.write(t.toByteArray(Charsets.UTF_8))
                for ((chave, valor) in campos) {
                    texto("--$fronteira\r\n")
                    texto("Content-Disposition: form-data; name=\"$chave\"\r\n\r\n")
                    texto("$valor\r\n")
                }
                if (arquivo != null) {
                    texto("--$fronteira\r\n")
                    texto("Content-Disposition: form-data; name=\"$campoArquivo\"; filename=\"$nomeArquivo\"\r\n")
                    texto("Content-Type: image/jpeg\r\n\r\n")
                    arquivo.inputStream().use { it.copyTo(out, 32 * 1024) }
                    texto("\r\n")
                }
                texto("--$fronteira--\r\n")
                out.flush()
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val texto = stream?.bufferedReader()?.use { it.readText() } ?: ""
            check(texto.length <= 1_000_000) { "Resposta da API muito grande." }
            val json = if (texto.isBlank()) org.json.JSONObject() else org.json.JSONObject(texto)
            check(code in 200..299) { json.optString("message", "Erro HTTP $code").take(200) }
            return json
        } finally { c.disconnect() }
    }

    // A versão 1.3.50 serializa a fatia Go vazia como results:null. Só aceitamos
    // esse formato na resposta de sucesso esperada; resposta ausente/inválida não libera criação.
    fun listaDispositivos(json: org.json.JSONObject): org.json.JSONArray {
        check(json.optString("code") == "SUCCESS") { "A API não confirmou a lista de dispositivos." }
        val list = json.optJSONArray("results")
        if (list != null) return list
        if (json.has("results") && json.isNull("results") && json.optString("message") == "List devices") return org.json.JSONArray()
        error("Não foi possível confirmar a lista de dispositivos.")
    }

    private fun responseCode(path: String, cred: String?): Int {
        val c = URL("http://127.0.0.1:$PORT$path").openConnection() as HttpURLConnection
        c.connectTimeout = 1200; c.readTimeout = 1200
        c.instanceFollowRedirects = false
        if (cred != null) c.setRequestProperty("Authorization", "Basic " + Base64.encodeToString(cred.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        return try { c.responseCode } finally { c.disconnect() }
    }
    private fun responding(context: Context): Boolean = try {
        // Uma resposta autenticada e outra rejeitada evitam confundir uma API
        // de outro aplicativo com o processo privado iniciado por nós.
        val without = responseCode("/devices", null)
        val with = responseCode("/devices", credential(context))
        without == 401 && with in 200..299
    } catch (_: Exception) { false }
    private fun isOccupied(): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", PORT), 500) }; true
    } catch (_: Exception) { false }
    fun status(context: Context): String = synchronized(lock) {
        val p = process ?: return@synchronized (
            if (startupCode != null || startupCause != null) falhaInicial(context)
            else (lastStartupFailure?.let { IdiomaWca.t(context, it) } ?: "API OFFLINE — ainda não iniciada pelo aplicativo.")
        )
        if (!p.isAlive) { process = null; return@synchronized "API OFFLINE — processo encerrado." }
        if (responding(context)) "API ONLINE — processo local respondeu autenticado."
        else "API INICIANDO ou indisponível — aguardando resposta."
    }
    fun pararParaTroca(): Boolean = synchronized(lock) {
        val p = process
        if (p != null && p.isAlive) {
            p.destroy()
            if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly()
                if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) return@synchronized false
            }
        }
        process = null
        true
    }
    const val NOME_SESSAO_PADRAO = "WhatsConnectApi - Tasker"
    fun nomeSessaoValido(value: String): Boolean = value.length <= 80 && value.none {
        it == '\"' || it == '\\' || it == '$' || it.code < 32 || it.code == 127
    }
    /** Altera somente APP_OS após confirmar que a API não tem dispositivo cadastrado. */
    fun configurarNomePrimeiraSessao(context: Context, nome: String, report: (String) -> Unit): String = synchronized(lock) {
        val escolhido = nome.trim().ifEmpty { NOME_SESSAO_PADRAO }
        require(nomeSessaoValido(escolhido)) { "Nome inválido. Evite aspas, barras, cifrão e quebras de linha." }
        check(!RegistroDispositivos.temRegistros(context)) { "Já existe uma conexão salva. Nenhum nome foi alterado." }
        val anteriores = listaDispositivos(requisicao(context, "GET", "/devices"))
        check(anteriores.length() == 0) { "Já existe um dispositivo. Nenhum nome foi alterado." }
        val file = File(Preparacao.raiz(context), "wca-runtime/.env")
        check(file.isFile && file.length() in 1..262144) { "Configuração da API indisponível." }
        val original = file.readText()
        val pattern = Regex("(?m)^[ \\t]*APP_OS[ \\t]*=[^\\r\\n]*")
        val matches = pattern.findAll(original).toList()
        check(matches.size <= 1) { "Nome duplicado na configuração. Nenhuma alteração foi feita." }
        val replacement = "APP_OS=\"$escolhido\""
        val anterior = matches.firstOrNull()?.value?.substringAfter('=')?.trim()?.removeSurrounding("\"")
        if (anterior == escolhido) return@synchronized "API ONLINE"
        val updated = if (matches.isEmpty()) original.trimEnd() + "\n$replacement\n" else pattern.replace(original) { replacement }
        check(file.readText() == original) { "A configuração mudou. Tente novamente." }
        report("Salvando nome da sessão…")
        val atomic = android.util.AtomicFile(file); val out = atomic.startWrite()
        try { out.write(updated.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
        catch (e: Exception) { atomic.failWrite(out); throw e }
        check(file.readText() == updated) { "Não foi possível confirmar o nome da sessão." }
        report("Aplicando o nome e reiniciando a API…")
        val status = reiniciar(context, report)
        check(status.startsWith("API ONLINE")) { "Nome salvo, mas a API não ficou online. Verifique antes de tentar novamente." }
        check(!RegistroDispositivos.temRegistros(context) && listaDispositivos(requisicao(context, "GET", "/devices")).length() == 0) {
            "Uma conexão apareceu durante a preparação. Confira a aba Conexões."
        }
        status
    }
    fun reiniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val p = process
        if (p != null && p.isAlive) {
            report("Encerrando somente a API iniciada pelo aplicativo…")
            p.destroy()
            if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly()
                if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS))
                    return@synchronized "API não foi encerrada; nenhuma nova instância foi iniciada."
            }
        }
        process = null
        iniciar(context, report)
    }
    fun imagemQr(url: String): android.graphics.Bitmap {
        val parsed = android.net.Uri.parse(url)
        val path = parsed.path ?: ""
        require(parsed.scheme == "http" && parsed.host in listOf("127.0.0.1", "localhost") &&
            (parsed.port == -1 || parsed.port == PORT) && path.matches(Regex("/statics/qrcode/scan-qr-[A-Za-z0-9-]+\\.png"))) {
            "Endereço de QR Code inválido."
        }
        val c = URL("http://127.0.0.1:$PORT$path").openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 15000; c.instanceFollowRedirects = false
        return try {
            check(c.responseCode == 200) { "QR Code indisponível." }
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(8192)
                while (true) { val n = input.read(buf); if (n < 0) break; check(out.size() + n <= 2 * 1024 * 1024); out.write(buf, 0, n) }
            }
            android.graphics.BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size()) ?: error("Imagem de QR inválida.")
        } finally { c.disconnect() }
    }
    fun iniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val bloqueio = ControleLicenca.motivo(context)
        if (bloqueio != null) return@synchronized "API OFFLINE — $bloqueio"
        val existing = process
        if (existing != null && existing.isAlive) return@synchronized status(context)
        process = null
        lastStartupFailure = null; startupCode = null; startupCause = null
        if (isOccupied()) return@synchronized "API OFFLINE — porta 3000 já está em uso. Nenhum processo foi alterado."
        report("Verificando arquivos preparados…")
        val binDir = Preparacao.pastaPreparada(context) ?: return@synchronized "API OFFLINE — prepare os arquivos primeiro."
        val bin = Preparacao.nucleoIndependente(context, binDir, report)
        val runtime = File(Preparacao.raiz(context), "wca-runtime")
        check(runtime.isDirectory || runtime.mkdirs()) { "Não foi possível preparar a pasta da API." }
        // Não copiamos banco de dados e jamais acessamos o diretório privado do Tasker.
        report("Tentando iniciar a API no armazenamento privado…")
        val builder = ProcessBuilder("/system/bin/linker64", bin.absolutePath, "rest", "--port", PORT.toString(), "--host", "127.0.0.1")
            .directory(runtime).redirectErrorStream(true)
        builder.environment()["APP_BASIC_AUTH"] = prepararConfiguracao(context, runtime)
        // Adiciona destino interno sem alterar o .env ou os destinos externos.
        val envText = File(runtime, ".env").readText()
        fun envValue(key: String): String {
            val matches = Regex("(?m)^[ \t]*" + Regex.escape(key) + "[ \t]*=([^\r\n]*)").findAll(envText).toList()
            require(matches.size <= 1) { "Configuração duplicada: $key" }
            return matches.firstOrNull()?.groupValues?.get(1)?.trim()?.trim('"', '\'').orEmpty()
        }
        val webhookSecret = envValue("WHATSAPP_WEBHOOK_SECRET").ifEmpty { "secret" }
        val receiver = com.wca.independente.receiver.ServidorReceiver.iniciar(context, webhookSecret)
        val externos = envValue("WHATSAPP_WEBHOOK").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        builder.environment()["WHATSAPP_WEBHOOK"] = (externos + receiver).distinct().joinToString(",")
        builder.environment()["APP_HOST"] = "127.0.0.1"
        // Compatível com o núcleo independente futuro; binários antigos ignoram esta variável.
        builder.environment()["WCA_AUTO_CALL_DIR"] = File(context.filesDir, "audio-call").absolutePath
        // O núcleo independente usa o FFmpeg preparado pelo próprio WCA.
        builder.environment()["WCA_FFMPEG_BIN"] = File(binDir, "ffmpeg-wca-aarch64.bin").absolutePath
        val p = try { builder.start() } catch (e: Exception) {
            return@synchronized "API OFFLINE — não foi possível iniciar o binário neste Android: ${e.message ?: "erro"}."
        }
        process = p
        // O comando do Tasker usa </dev/null; não deixar stdin aguardando a Activity.
        runCatching { p.outputStream.close() }
        // Não persistimos nem exibimos logs brutos, que podem conter números e credenciais.
        // Guardamos somente categorias predefinidas e o código de saída.
        val diagnostic = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val logReader = Thread {
            try {
                p.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val lower = line.lowercase(java.util.Locale.ROOT)
                        val known = when {
                            "permission denied" in lower || "operation not permitted" in lower -> "permissão ou execução negada pelo sistema"
                            "exec format error" in lower || "not a valid elf" in lower || "bad elf" in lower -> "binário incompatível com o aparelho"
                            "database is locked" in lower || "database is busy" in lower -> "banco de dados ocupado"
                            "readonly database" in lower || "read-only database" in lower -> "banco de dados somente leitura"
                            "no space left on device" in lower -> "armazenamento cheio"
                            "address already in use" in lower -> "porta em uso"
                            "library" in lower && ("not found" in lower || "cannot locate" in lower) -> "biblioteca necessária não encontrada"
                            else -> null
                        }
                        if (known != null) diagnostic.compareAndSet(null, known)
                    }
                }
            } catch (_: Exception) { }
        }.apply { isDaemon = true; start() }
        for (i in 0 until 20) {
            if (!p.isAlive) {
                process = null
                runCatching { logReader.join(500) }
                val code = runCatching { p.exitValue().toString() }.getOrDefault("desconhecido")
                // Guarda so' o codigo: a frase e' montada em falhaInicial(), que traduz
                // com o idioma do momento e nunca repete "API OFFLINE — API OFFLINE".
                startupCode = code
                startupCause = diagnostic.get()
                diagnostic.set(null)
                // Guarda em portugues (estado neutro): quem exibe chama falhaInicial().
                lastStartupFailure = "API OFFLINE — processo encerrou na inicialização"
                val message = falhaInicial(context)
                return@synchronized message
            }
            if (responding(context)) return@synchronized "API ONLINE — processo local respondeu autenticado."
            try { Thread.sleep(750) } catch (_: InterruptedException) {
                p.destroy(); process = null; Thread.currentThread().interrupt()
                return@synchronized "API OFFLINE — inicialização interrompida."
            }
        }
        // Evita deixar um servidor não verificado ou sem autenticação ativo.
        p.destroy()
        if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly()
        process = null
        "API OFFLINE — sem resposta autenticada no prazo; processo interrompido. Verifique se a porta está livre e se o Android permite a execução."
    }
}
