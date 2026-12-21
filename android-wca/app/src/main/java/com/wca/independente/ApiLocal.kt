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
    /** Porta usada quando o .env nao define APP_PORT (ou define um valor invalido). */
    const val PORTA_PADRAO = 3000
    /** Quantas portas seguintes sao tentadas quando a configurada esta ocupada (3000 -> 3020). */
    const val PORTAS_ALTERNATIVAS = 20
    /** Porta que o aplicativo pediu e nao era livre; par (pedida, efetiva) quando houve troca. */
    private var portaAdotada: Pair<Int, Int>? = null
    /** A porta realmente em uso pelo processo do aplicativo (a pedida quando nao houve troca). */
    fun portaEfetiva(): Int = porta
    /** (pedida, efetiva) quando a porta configurada estava ocupada e o app adotou outra; null caso contrario. */
    fun trocaDePorta(): Pair<Int, Int>? = portaAdotada
    /**
     * Porta onde a API escuta NESTE aparelho.
     *
     * O .env guarda tudo o mais; a porta vem de APP_PORT e o padrao continua
     * 3000. Fica em memoria para as chamadas internas (status, requisicoes,
     * QR code) nao precisarem reler o arquivo a cada uso; [definirPorta] troca
     * o valor quando a configuracao e' salva e [portaDe] le o que esta no .env.
     */
    @Volatile private var porta = PORTA_PADRAO
    fun portaAtual(): Int = porta
    fun portaValida(valor: String?): Int? = valor?.trim()?.toIntOrNull()?.takeIf { it in 1024..65535 }
    fun portaDe(context: Context): Int {
        val f = File(Preparacao.raiz(context), "wca-runtime/.env")
        val texto = runCatching { f.takeIf { it.isFile && it.length() in 1..262144 }?.readText() }.getOrNull().orEmpty()
        return portaValida(Regex("(?m)^[ \\t]*APP_PORT[ \\t]*=([^\\r\\n]*)").find(texto)?.groupValues?.get(1)) ?: PORTA_PADRAO
    }
    fun definirPorta(valor: Int) { if (valor in 1024..65535) porta = valor }
    /** Redirecionamento opcional configurado no .env (vazio = nenhum). */
    fun redirecionamentoDe(context: Context): String {
        if (modoRedirecionamento(context) != MODO_API) return ""
        return enderecoRedirecionamento(context)
    }

    /**
     * O modo do redirecionamento (10/12, 14:07).
     *
     * Padrao DESDE 16/12 (pedido do usuario: "quero que por padrao fique desativado"):
     * sem a chave no .env -- ou com valor que nao e' nenhum dos tres -- vale
     * [MODO_DESLIGADO]. Antes valia [MODO_API], para manter o comportamento de quem
     * ja' usava; quem quiser o envio como sempre tem que escolher "Como a API" na tela.
     */
    const val MODO_API = "ligado"
    const val MODO_APLICATIVO = "pelo_aplicativo"
    const val MODO_DESLIGADO = "desligado"

    fun modoRedirecionamento(context: Context): String {
        val f = File(Preparacao.raiz(context), "wca-runtime/.env")
        val texto = runCatching { f.takeIf { it.isFile && it.length() in 1..262144 }?.readText() }
            .getOrNull().orEmpty()
        val lido = Regex("(?m)^[ \\t]*WCA_REDIRECIONAMENTO_MODO[ \\t]*=([^\\r\\n]*)")
            .find(texto)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"") ?: ""
        return when (lido) {
            MODO_API, MODO_APLICATIVO, MODO_DESLIGADO -> lido
            else -> MODO_DESLIGADO
        }
    }

    /** Destino que o proprio aplicativo deve postar, depois de enriquecer o aviso. */
    fun destinoDoAplicativo(context: Context): String {
        if (modoRedirecionamento(context) != MODO_APLICATIVO) return ""
        return enderecoRedirecionamento(context)
    }

    /** Porta + caminho do redirecionamento configurado no .env, sem olhar o modo. */
    private fun enderecoRedirecionamento(context: Context): String {
        val f = File(Preparacao.raiz(context), "wca-runtime/.env")
        val texto = runCatching { f.takeIf { it.isFile && it.length() in 1..262144 }?.readText() }
            .getOrNull().orEmpty()
        fun ler(chave: String): String {
            val padrao = "(?m)^[ \\t]*" + Regex.escape(chave) + "[ \\t]*=([^\\r\\n]*)"
            val achado = Regex(padrao).find(texto)?.groupValues?.get(1)?.trim() ?: return ""
            return achado.removeSurrounding("\"")
        }
        val p = portaValida(ler("WCA_REDIRECIONAMENTO_PORTA")) ?: return ""
        val caminho = ler("WCA_REDIRECIONAMENTO_CAMINHO")
        if (caminho.isEmpty() || !caminho.startsWith("/") || caminho.startsWith("//")) return ""
        return "http://127.0.0.1:$p$caminho"
    }

    /** Recarrega a porta do .env (chamado antes de iniciar). */
    fun sincronizarPorta(context: Context) { porta = portaDe(context) }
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
    /**
     * Corrige .env com a MESMA chave repetida (16/12: o padrao antigo gravava
     * WCA_REDIRECIONAMENTO_MODO duas vezes e o salvamento das Configuracoes da API
     * recusava TUDO com "Chave duplicada", sem explicar o que era a chave).
     *
     * Regra: fica a ULTIMA repeticao -- e' a que a tela mostra (o leitor da tela
     * sobrescreve o mapa com a ultima linha) e portanto a que a pessoa esta' vendo.
     * Comentarios e as outras chaves nao se movem. Grava so quando ha o que corrigir,
     * com backup .env.antes-deduplicar, igual a migracao do webhook legado.
     */
    fun repararDuplicidades(config: File) {
        val texto = runCatching { config.takeIf { it.isFile && it.length() in 1..262144 }?.readText() }.getOrNull() ?: return
        val regex = Regex("(?m)^[ \\t]*([A-Z][A-Z0-9_]*)[ \\t]*=")
        val linhas = texto.lines()
        val ultima = mutableMapOf<String, Int>()
        var repetiu = false
        linhas.forEachIndexed { i, linha ->
            val chave = regex.find(linha)?.groupValues?.get(1) ?: return@forEachIndexed
            if (ultima.containsKey(chave)) repetiu = true
            ultima[chave] = i
        }
        if (!repetiu) return
        val limpo = linhas.filterIndexed { i, linha ->
            val chave = regex.find(linha)?.groupValues?.get(1)
            chave == null || ultima[chave] == i
        }.joinToString("\n")
        // Mesmo padrao do backup da migracao do webhook (.env.antes-remover-webhook-tasker).
        val backup = File(config.parentFile, ".env.antes-deduplicar")
        if (!backup.exists()) {
            val saida = java.io.FileOutputStream(backup)
            saida.use { it.write(texto.toByteArray(Charsets.UTF_8)); it.fd.sync() }
        }
        val atomic = android.util.AtomicFile(config)
        val out = atomic.startWrite()
        try { out.write(limpo.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
        catch (e: Exception) { atomic.failWrite(out); throw e }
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
        // Antes de qualquer leitura: arquivo com chave repetida e' defeito do padrao
        // antigo e atrapalha leitura, salvamento e modo do redirecionamento.
        repararDuplicidades(config)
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
        // Redirecionamento do webhook: as configuracoes antigas nao tem as duas
        // chaves. Entram com o padrao uma unica vez, para o estado ficar visivel
        // (e editavel) nas Configuracoes da API; depois disso quem manda e' o
        // arquivo -- caminho vazio desliga de verdade.
        run {
            val texto = config.readText()
            val faltando = buildList {
                if (!Regex("(?m)^[ \\t]*WCA_REDIRECIONAMENTO_PORTA[ \\t]*=").containsMatchIn(texto)) add("WCA_REDIRECIONAMENTO_PORTA=3129")
                if (!Regex("(?m)^[ \\t]*WCA_REDIRECIONAMENTO_CAMINHO[ \\t]*=").containsMatchIn(texto)) add("WCA_REDIRECIONAMENTO_CAMINHO=/Tasker")
                if (!Regex("(?m)^[ \\t]*WCA_REDIRECIONAMENTO_MODO[ \\t]*=").containsMatchIn(texto)) add("WCA_REDIRECIONAMENTO_MODO=desligado")
            }
            if (faltando.isNotEmpty()) {
                val atomic = android.util.AtomicFile(config)
                val out = atomic.startWrite()
                try { out.write((texto.trimEnd() + "\n" + faltando.joinToString("\n") + "\n").toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
                catch (e: Exception) { atomic.failWrite(out); throw e }
            }
        }
        val auth = config.readLines().firstOrNull { it.trim().startsWith("APP_BASIC_AUTH=") }
            ?.substringAfter('=')?.trim()?.trim('"', '\'') ?: ""
        // A credencial interna continua privada; as do .env permitem Tasker local.
        return listOf(auth, credential(context)).filter { it.isNotBlank() }.joinToString(",")
    }
    fun configuracaoExiste(context: Context): Boolean = File(Preparacao.raiz(context), "wca-runtime/.env").isFile
    /**
     * Rotas de preparo: existem para a pessoa colocar o numero no aplicativo e ver o estado dele.
     *
     * Cadastro do telefone (POST /devices), lista de conexoes, QR e login sao o caminho de volta
     * para dentro do WCA -- o pedido de Premium e' feito em cima do numero principal, entao
     * bloquear isso com a licenca vencida nao e' "negar o uso": e' negar a renovacao. 16/12, 20:55.
     */
    private fun rotaDePreparo(method: String, path: String): Boolean =
        method.equals("GET", ignoreCase = true) || path == "/devices" || path.startsWith("/devices/")

    /** A licenca barra o uso do WhatsApp (enviar, grupo, contato, chamada), nao o aplicativo. */
    private fun exigirLicenca(context: Context, method: String, path: String) {
        if (rotaDePreparo(method, path)) return
        val bloqueio = ControleLicenca.motivo(context)
        check(bloqueio == null) { bloqueio ?: "Licença indisponível." }
    }

    // leituraMs: uma chamada de TELA (lista de contas) nao pode ficar 130 s presa
    // em "Carregando..." quando a API demora a responder (pedido de 21/12).
    fun requisicao(context: Context, method: String, path: String, device: String? = null, body: String? = null, leituraMs: Int = 130_000): org.json.JSONObject {
        exigirLicenca(context, method, path)
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val url = URL("http://127.0.0.1:$porta$path")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = leituraMs; c.instanceFollowRedirects = false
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
        exigirLicenca(context, "POST", path)
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        require(arquivos.isNotEmpty()) { "Nenhum arquivo para enviar." }
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val limite = 16L * 1024L * 1024L
        for (arquivo in arquivos) require(arquivo.length() in 1..limite) { "Imagem inválida ou maior que 16 MB." }
        val fronteira = "wca" + java.util.UUID.randomUUID().toString().replace("-", "")
        val c = URL("http://127.0.0.1:$porta$path").openConnection() as HttpURLConnection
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
                            arquivo: File?, campoArquivo: String, nomeArquivo: String,
                            tipoConteudo: String = "image/jpeg"): org.json.JSONObject {
        exigirLicenca(context, "POST", path)
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains("\n") && !path.contains("\r"))
        synchronized(lock) {
            check(process?.isAlive == true && responding(context)) { "A API iniciada pelo aplicativo não está online." }
        }
        val limite = 16L * 1024L * 1024L
        require(arquivo == null || arquivo.length() in 1..limite) { "Arquivo inválido ou maior que 16 MB." }
        val fronteira = "wca" + java.util.UUID.randomUUID().toString().replace("-", "")
        val c = URL("http://127.0.0.1:$porta$path").openConnection() as HttpURLConnection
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
                    texto("Content-Type: $tipoConteudo\r\n\r\n")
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
        val c = URL("http://127.0.0.1:$porta$path").openConnection() as HttpURLConnection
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
    /** A porta da API está em uso? (usado pela preparação, que roda antes do start) */
    fun portaOcupada(): Boolean = isOccupied()
    /** Marca que houve uma parada para troca: o próximo iniciar não é o primeiro. */
    private var paradaParaTroca = false
    fun registrarApiParada() { paradaParaTroca = true }
    fun apiParou(): Boolean = paradaParaTroca
    private fun isOccupied(): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", porta), 500) }; true
    } catch (_: Exception) { false }
    private fun ocupadaEm(valor: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", valor), 250) }; true
    } catch (_: Exception) { false }
    /**
     * Primeira porta livre depois de [aPartirDe], ou null se nenhuma das [PORTAS_ALTERNATIVAS]
     * seguintes estiver livre.
     *
     * Por que isso existe (captura de tela do aparelho, 16/12/2026 16:10): quem usa o aplicativo
     * JUNTO com o projeto do Tasker ja tem a API do Tasker escutando na 3000. O aplicativo nao
     * pode encostar nesse processo -- ele nao e' do aplicativo -- e nao pode desistir, porque sem
     * API o usuario nao cadastra o numero nem pede renovacao. Entao o aplicativo sobe a API dele
     * na porta seguinte livre: 3001, 3002, e assim por diante.
     *
     * Alcance: isto escolhe um numero. Nao le, nao escreve e nao elimina nada de fora do
     * armazenamento privado do aplicativo; o .env do usuario continua intocado, e a porta
     * escolhida existe so' nesta execucao (a proxima abertura recalcula). As portas efemeras do
     * receptor interno (ServidorReceiver) caem bem acima desta faixa, entao nao ha escolha.
     */
    private fun primeiraPortaLivreDepoisDe(aPartirDe: Int): Int? {
        var valor = aPartirDe
        repeat(PORTAS_ALTERNATIVAS) {
            valor += 1
            if (valor > 65535) return null
            if (!ocupadaEm(valor)) return valor
        }
        return null
    }

    /**
     * Quem está ocupando a porta 3000, se for a API local.
     *
     * Quando o Android encerra o aplicativo, o processo do binário sobrevive e
     * a porta continua em uso por um processo que este código não controla mais.
     * Nesse caso o único caminho é encerrar aquele processo pelo /proc — sem
     * isso a API só voltava depois de sair e entrar no aplicativo. Só age em
     * processo do próprio aplicativo e do binário preparado; qualquer outra
     * coisa fica intocada.
     */
    private fun donoDaPorta(): File? = runCatching {
        val inodes = mutableSetOf<String>()
        for (arquivo in listOf("/proc/net/tcp", "/proc/net/tcp6")) {
            val linhas = File(arquivo).takeIf { it.canRead() }?.readLines() ?: continue
            for (linha in linhas.drop(1)) {
                val campos = linha.trim().split(Regex("\\s+"))
                val local = campos.getOrNull(1) ?: continue
                val numero = local.substringAfterLast(':').toIntOrNull(16) ?: continue
                if (numero == porta) campos.getOrNull(9)?.let { inodes.add(it) }
            }
        }
        if (inodes.isEmpty()) return@runCatching null
        for (pid in File("/proc").list()?.filter { it.all(Char::isDigit) } ?: emptyList()) {
            val fds = File("/proc/$pid/fd").listFiles() ?: continue
            val ouvinte = fds.any { fd ->
                runCatching { java.nio.file.Files.readSymbolicLink(fd.toPath()).toString() }
                    .getOrNull()?.let { alvo -> inodes.any { alvo == "socket:[$it]" } } == true
            }
            if (!ouvinte) continue
            val cmdline = runCatching { File("/proc/$pid/cmdline").readBytes().toString(Charsets.UTF_8) }.getOrDefault("")
            if (cmdline.contains("whatsapp-wca")) return@runCatching File("/proc/$pid")
        }
        null
    }.getOrNull()
    fun status(context: Context): String = synchronized(lock) {
        val p = process
        if (p != null && !p.isAlive) { process = null; return@synchronized "API OFFLINE — processo encerrado." }
        if (p == null) {
            // 16/12, 20:31 e 20:55, dois prints do mesmo aparelho. O primeiro pedia para a tela
            // dizer por que a API nao subia (ela escrevia "ainda nao iniciada" por cima do motivo);
            // o segundo mostrava o motivo certo -- licenca vencida -- e pedia para a API subir
            // mesmo assim. Subiu: a licenca nao aparece mais aqui, porque nao barra mais nada no
            // processo. O que status() continua obrigado a dizer e' o motivo real da tentativa:
            // porta em uso, arquivo nao preparado, binario que este Android nao deixa rodar.
            val ultima = ultimoMotivo ?: lastStartupFailure
            return@synchronized when {
                startupCode != null || startupCause != null -> falhaInicial(context)
                ultima != null -> IdiomaWca.t(context, ultima)
                else -> "API OFFLINE — ainda não iniciada pelo aplicativo."
            }
        }
        if (responding(context)) "API ONLINE — processo local respondeu autenticado." +
            (portaAdotada?.let { " (porta ${it.second}, a ${it.first} estava em uso)" } ?: "")
        else "API INICIANDO ou indisponível — aguardando resposta."
    }
    /**
     * O que a API EM EXECUÇÃO diz que é.
     *
     * `config.AppVersion` é compilada dentro do binário, então a resposta só existe se
     * o processo que atendeu a porta for mesmo aquele binário. É a diferença entre o
     * pacote que está no disco (lido do manifest por [Preparacao]/`versaoDaApi`) e o
     * que está rodando -- até aqui a interface só consultava o disco e não tinha como
     * desconfiar de um processo velho que sobreviveu ao reinício.
     *
     * Devolve vazio quando a API não respondeu, quando o binário é de uma versão sem
     * essa rota ou quando a resposta veio torta: chamar ninguém de "atualizada" nesse
     * caso é pior do que dizer que não se sabe.
     */
    fun versaoEmExecucao(context: Context): String = metricas(context)?.optString("version", "").orEmpty().trim()
    /** Segundos de vida do processo que respondeu; -1 quando não se sabe. */
    fun tempoEmExecucao(context: Context): Long = metricas(context)?.optJSONObject("system")?.optLong("uptime_seconds", -1L) ?: -1L
    private fun metricas(context: Context): org.json.JSONObject? = runCatching {
        requisicao(context, "GET", "/app/metrics").optJSONObject("results")
    }.getOrNull()

    /**
     * Encerra o processo da API e ESPERA a porta 3000 ficar livre.
     *
     * É a etapa que faltava antes de trocar os binários. O processo antigo era
     * morto, mas a porta continuava aceitando conexão por alguns instantes (o
     * sistema só libera depois que o processo realmente termina). O `iniciar`
     * então via "porta em uso", desistia com "Nenhum processo foi alterado" e
     * a API ficava offline — só reiniciava saindo e voltando ao aplicativo.
     *
     * `waitFor` só diz que o processo terminou, não que a porta foi liberada;
     * por isso a espera aqui é medida na porta, que é o que o próximo start usa.
     * Retorna o processo que já ocupava a porta (de uma execução anterior do
     * aplicativo, por exemplo) para o chamador encerrá-lo e tentar de novo.
     */
    fun encerrarEsperando(limiteMs: Long = 8_000): java.io.File? {
        val inicio = android.os.SystemClock.elapsedRealtime()
        synchronized(lock) {
            val p = process
            if (p != null && p.isAlive) {
                p.destroy()
                if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
                }
            }
            process = null
        }
        while (android.os.SystemClock.elapsedRealtime() - inicio < limiteMs) {
            if (!isOccupied()) return null
            try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
        }
        return if (isOccupied()) donoDaPorta() else null
    }
    fun pararParaTroca(): Boolean = encerrarEsperando() == null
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
        // Se a porta foi trocada nas configuracoes, o processo em execucao ainda
        // esta' na porta antiga: encerra-lo por [encerrarEsperando] (que olha a
        // porta ATUAL) nao o alcancaria. Guarda a porta anterior para nao deixar
        // duas instancias da API rodando ao mesmo tempo.
        val portaAnterior = porta
        sincronizarPorta(context)
        val p = process
        if (porta != portaAnterior) {
            if (p != null && p.isAlive) {
                p.destroy()
                if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly()
            }
            process = null
            return@synchronized iniciar(context, report)
        }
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
            (parsed.port == -1 || parsed.port == porta) && path.matches(Regex("/statics/qrcode/scan-qr-[A-Za-z0-9-]+\\.png"))) {
            "Endereço de QR Code inválido."
        }
        val c = URL("http://127.0.0.1:$porta$path").openConnection() as HttpURLConnection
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
    /**
     * O motivo (em portugues, como o resto do estado guardado) da ultima tentativa que nao
     * conseguiu subir a API. Limpa quando a API fica online.
     */
    private var ultimoMotivo: String? = null

    fun iniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val saida = tentarIniciar(context, report)
        // status() usa essa frase para nao deixar a tela trocar o motivo real por "ainda nao
        // iniciada pelo aplicativo" um segundo depois do toque (16/12, 20:31).
        ultimoMotivo = if (saida.startsWith("API ONLINE")) null else saida
        saida
    }
    private fun tentarIniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        // 16/12, 20:55, print do aparelho com o teste vencido: "a api deveria iniciar normalmente,
        // porque como e' que eu vou fazer o cadastro do meu telefone se a api nao inicia?". A
        // licenca nao barra mais o processo -- ela barra o uso, no exigirLicenca(), que e' onde a
        // acao acontece. Subir a API com a licenca vencida e' justamente o que permite a pessoa
        // cadastrar o numero principal e pedir a renovacao.
        val existing = process
        if (existing != null && existing.isAlive) return@synchronized status(context)
        process = null
        // A porta pode ter sido trocada nas Configuracoes da API: vale a do .env.
        // Precisa ser lida ANTES da checagem de ocupacao, senao o app olharia a
        // porta antiga (e desistiria, ou acharia livre uma porta que nao esta').
        sincronizarPorta(context)
        portaAdotada = null
        lastStartupFailure = null; startupCode = null; startupCause = null
        if (isOccupied()) {
            // Não desiste de imediato: espera a porta ser liberada (troca de
            // binário, processo antigo terminando). Se quem está na porta for a
            // própria API local, encerra o processo e tenta uma vez de novo;
            // outra coisa na 3000 continua intocada.
            val dono = encerrarEsperando()
            if (dono != null) {
                runCatching { android.os.Process.killProcess(dono.name.toInt()) }
                val inicio = android.os.SystemClock.elapsedRealtime()
                while (isOccupied() && android.os.SystemClock.elapsedRealtime() - inicio < 3_000) {
                    try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
                }
            }
            // A porta configurada segue ocupada: pode ser a API do projeto Tasker, ou outra
            // execucao qualquer. O aplicativo nao mata o que nao e' dele; ele sobe na porta
            // seguinte livre. Se nao houver nenhuma, a frase original continua valendo -- e ela
            // fica sem interpolacao dentro do t() justamente para permanecer traduzivel
            // (o catalogo guarda a parte fixa; o numero vai entre parenteses, fora).
            if (isOccupied()) {
                val pedida = porta
                report(IdiomaWca.t(context, "A porta configurada está em uso por outra execução. A API do aplicativo vai subir na porta seguinte livre."))
                val alternativa = primeiraPortaLivreDepoisDe(pedida)
                    ?: return@synchronized IdiomaWca.t(context, "API OFFLINE — a porta da API já está em uso. Nenhum processo foi alterado.") + " (porta $pedida)"
                definirPorta(alternativa)
                portaAdotada = pedida to alternativa
            }
        }
        report("Verificando arquivos preparados…")
        val binDir = Preparacao.pastaPreparada(context) ?: return@synchronized "API OFFLINE — prepare os arquivos primeiro."
        val bin = Preparacao.nucleoIndependente(context, binDir, report)
        val runtime = File(Preparacao.raiz(context), "wca-runtime")
        check(runtime.isDirectory || runtime.mkdirs()) { "Não foi possível preparar a pasta da API." }
        // Não copiamos banco de dados e jamais acessamos o diretório privado do Tasker.
        report("Tentando iniciar a API no armazenamento privado…")
        val builder = ProcessBuilder("/system/bin/linker64", bin.absolutePath, "rest", "--port", porta.toString(), "--host", "127.0.0.1")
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
        // Destinos: o redirecionamento configurado nas Configuracoes da API (ex.:
        // http://127.0.0.1:3129/Tasker), qualquer endereco que ja' esteja no
        // WHATSAPP_WEBHOOK do .env e o receptor interno do proprio aplicativo.
        val externos = (listOf(redirecionamentoDe(context)) + envValue("WHATSAPP_WEBHOOK").split(','))
            .map { it.trim() }.filter { it.isNotEmpty() }
        builder.environment()["WHATSAPP_WEBHOOK"] = (externos + receiver).distinct().joinToString(",")
        builder.environment()["APP_HOST"] = "127.0.0.1"
        // Por que isto existe (16/12/2026, print do aparelho com "codigo 1 - porta em uso"):
        // o binario le a flag --port e DEPOIS a sobrescreve com o APP_PORT do .env
        // (api/cmd/root.go: initEnvConfig faz config.AppPort = viper "app_port"). Como o .env
        // do usuario continua dizendo 3000 -- de proposito, para nao gravar nada da troca --,
        // a API escolhida aqui (3001) morria tentando a 3000 de novo. No viper, a variavel de
        // ambiente vence o arquivo entao APP_PORT neste processo vale mais que o .env, que
        // fica intocado. --port continua sendo passado para binarios antigos.
        builder.environment()["APP_PORT"] = porta.toString()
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
            if (responding(context)) {
                paradaParaTroca = false
                val trocada = portaAdotada
                // A porta trocada vira aviso breve NA TELA (AvisoCurto, 5 s), feito pelo
                // MainActivity quando este resultado chega -- nao notificacao na gaveta.
                return@synchronized "API ONLINE — processo local respondeu autenticado." +
                    if (trocada != null) " (porta ${trocada.second}, a ${trocada.first} estava em uso)" else ""
            }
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
