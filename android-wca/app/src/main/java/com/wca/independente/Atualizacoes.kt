package com.wca.independente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Verificação de atualizações.
 *
 * O repositório publica DUAS releases independentes, ambas com tag numérica
 * pura (ex.: 1.0.13 e 1.3.50). O que separa uma da outra são os arquivos:
 *
 *   - release com WCA-X.Y.Z.apk        -> aplicativo
 *   - release com os 2 binários + sha  -> API (whatsapp + ffmpeg)
 *
 * É o mesmo critério de Preparacao.latestRelease(), para não existir duas
 * definições de "release válida". Assim é possível ter API nova sem aplicativo
 * novo, e vice-versa.
 *
 * Consulta o GitHub no máximo uma vez por hora; o resultado fica guardado e a
 * notificação usa esse estado, sem repetir chamadas.
 */
object Atualizacoes {
    // A listagem sai da mais nova para a mais antiga e CADA release do aplicativo
    // ocupa uma posicao. Com `per_page=30` a release da API ficava fora da pagina
    // assim que o app passou da 30a versao -- era o caso ja em 1.0.43: a API 1.3.50
    // esta na 37a posicao e o app jurava que nao havia API nova. Mesmo criterio de
    // Preparacao: 100 por pagina e segue para a proxima enquanto houver itens.
    private const val REPO = "https://api.github.com/repos/multihubandredye-prog/WCA-APK/releases?per_page=100"
    private const val MAX_PAGINAS = 5
    private const val PREF = "atualizacoes"
    private const val INTERVALO_MS = 60L * 60 * 1000
    private const val AVISO = 30720

    private val tagValida = Regex("^[0-9]+(\\.[0-9]+){1,3}$")

    /** Falha de cada tentativa (API, /latest, feed), na ordem em que foram feitas. */
    private val falhas = java.util.Collections.synchronizedList(mutableListOf<String>())

    /** Motivo da ultima falha de consulta, lido por verificar() e mostrado na tela. */
    @Volatile private var motivoFalha: String = ""

    /** Uma release já classificada pelo conteúdo: o que ela traz e a versão. */
    private data class Release(val versao: String, val app: Boolean, val api: Boolean,
                               val apkUrl: String = "", val apkTamanho: Long = 0L)

    data class Novidades(val app: String?, val api: String?) {
        val temAlgo: Boolean get() = app != null || api != null
        /**
         * A consulta ao GitHub falhou (rede, bloqueio ou limite de requisições).
         *
         * Sem isso a tela dizia "Tudo atualizado" quando na verdade nada tinha
         * sido consultado — o usuário ficava sem saber que a release nova existia.
         */
        var falhou: Boolean = false
            internal set
        /**
         * Por que a consulta falhou, em texto curto para a tela.
         *
         * Antes a janela dizia so "o repositorio nao respondeu": no wi-fi de casa o
         * GitHub responde com 403 de limite por IP, e o usuario ficava sem saber se
         * era rede, limite ou bloqueio.
         */
        var motivo: String = ""
            internal set
    }

    /** Versão instalada do aplicativo (versionName do build). */
    fun versaoDoApp(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /**
     * Versão da API preparada no aparelho.
     *
     * Quem grava é Preparacao: raiz/wca-core/release-<id>/manifest.json (a raiz muda
     * quando o usuário escolhe o armazenamento Android/data). Antes eu procurava em
     * filesDir/api, pasta que nunca existiu — por isso a tela dizia "não instalada"
     * com a API funcionando.
     */
    fun versaoDaApi(context: Context): String = runCatching {
        // 1) Pacote preparado e verificado (caminho normal).
        val preparada = runCatching { Preparacao.pastaPreparada(context) }.getOrNull()
        if (preparada != null) {
            val tag = runCatching { org.json.JSONObject(File(preparada, "manifest.json").readText()).optString("tag", "") }
                .getOrDefault("")
            if (tag.isNotBlank()) return@runCatching tag.removePrefix("api-").trim()
        }
        // 2) Sem pacote valido: ainda assim existe a pasta do release? A versão está
        //    no manifest.json. Antes a tela dizia "não instalada" com a API rodando
        //    porque só o caso 1 era consultado — e numa raiz só.
        val raizes = listOfNotNull(runCatching { context.filesDir }.getOrNull(),
                                   runCatching { context.getExternalFilesDir(null) }.getOrNull()).distinct()
        for (raiz in raizes) {
            val manifesto = File(raiz, "wca-core").listFiles()
                ?.filter { it.isDirectory && it.name.startsWith("release-") }
                ?.mapNotNull { pasta -> File(pasta, "manifest.json").takeIf { it.isFile } }
                ?.maxByOrNull { it.lastModified() } ?: continue
            val tag = runCatching { org.json.JSONObject(manifesto.readText()).optString("tag", "") }
                .getOrDefault("")
            if (tag.isNotBlank()) return@runCatching tag.removePrefix("api-").trim()
        }
        ""
    }.getOrDefault("")

    /** Compara "1.0.9" com "1.0.13" numericamente, não como texto. */
    fun maisNova(remota: String, local: String): Boolean {
        fun partes(v: String) = v.trim().split(".").mapNotNull { it.toIntOrNull() }
        val a = partes(remota); val b = partes(local)
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * Lê as releases e classifica cada uma pelo asset, como Preparacao faz.
     * Release sem nenhum dos dois formatos é ignorada.
     */
    private fun consultar(): List<Release> {
        val saida = mutableListOf<Release>()
        for (pagina in 1..MAX_PAGINAS) {
            val endereco = if (pagina == 1) REPO else "$REPO&page=$pagina"
            // try/catch direto: `break` dentro de lambda inline nao compila no Kotlin.
            val lista = try { listarPagina(endereco) } catch (erro: Exception) {
                // Erro de rede na primeira pagina nao e "nao ha atualizacao": manter
                // o estado anterior, guardar o motivo e tentar de novo na proxima hora.
                if (pagina == 1) {
                    motivoFalha = descrever(erro)
                    return emptyList()
                }
                break
            }
            if (lista.length() == 0) break // acabaram as paginas
            lerLista(lista, saida)
            if (saida.any { it.api }) break // ja achou a release da API
        }
        return saida
    }

    /**
     * Traduz o erro em algo que o usuario entenda.
     *
     * 403/429 na API do GitHub quase sempre e limite por IP (60 consultas por hora,
     * compartilhadas por TODO aparelho que sai pelo mesmo wi-fi, mesmo com o app
     * fechado). Rede sem saida para a api.github.com vira "sem conexao".
     */
    private fun descrever(erro: Exception): String {
        val texto = (erro.message ?: "").lowercase(Locale.ROOT)
        val codigo = Regex("\\b(4[0-9]{2}|5[0-9]{2})\\b").find(texto)?.groupValues?.get(1)
        return when {
            codigo == "403" || codigo == "429" || texto.contains("rate limit") || texto.contains("limite") ->
                "o GitHub recusou por limite de consultas deste wi-fi (erro ${codigo ?: "403"})."
            texto.contains("timed out") || texto.contains("timeout") ->
                "a consulta demorou demais (tempo esgotado)."
            texto.contains("unable to resolve") || texto.contains("unknownhost") || texto.contains("failed to connect") ->
                "o aparelho está sem acesso à internet por esta rede."
            erro is java.io.IOException -> "a rede recusou ou interrompeu a conexão."
            else -> (erro.message ?: "erro desconhecido").take(160)
        }
    }

    /**
     * Caminho alternativo quando a LISTAGEM falha.
     *
     * A listagem de releases é o endereço mais visado por limite de requisições:
     * sem token o GitHub libera poucas consultas por hora por IP, e o aplicativo
     * caía em "Tudo atualizado" com a release nova publicada. O endereço de UMA
     * release (`/releases/latest`) é servido à parte e continua respondendo.
     *
     * Devolve null quando também não foi possível — aí sim é falha de verdade.
     */
    private fun consultarUltima(): List<Release>? {
        val endereco = "https://api.github.com/repos/multihubandredye-prog/WCA-APK/releases/latest"
        val objeto = try {
            val conexao = URL(endereco).openConnection() as HttpURLConnection
            try {
                conexao.connectTimeout = 10000
                conexao.readTimeout = 15000
                conexao.setRequestProperty("Accept", "application/vnd.github+json")
                conexao.setRequestProperty("User-Agent", "WCA-APK")
                check(conexao.responseCode in 200..299) { "HTTP ${conexao.responseCode}" }
                JSONObject(conexao.inputStream.bufferedReader().use { it.readText() })
            } finally { conexao.disconnect() }
        } catch (erro: Exception) { anotarFalha("releases/latest", erro); return null }
        val saida = mutableListOf<Release>()
        lerLista(JSONArray().put(objeto), saida)
        return saida.ifEmpty { null }
    }

    /**
     * Terceiro caminho: o feed Atom das releases.
     *
     * Nao passa pela API `api.github.com` (que aceita 60 consultas por hora por IP,
     * contando TODOS os aparelhos que saem pelo mesmo wi-fi, com o app fechado) nem
     * pelo `/releases/latest`. O feed e' servido pelo proprio site e continua
     * respondendo quando a API ja' negou. Traz as 10 releases mais recentes com a
     * nota de cada uma; o nome do asset aparece na nota como `<code>WCA-X.Y.Z.apk</code>`.
     */
    private fun consultarFeed(): List<Release>? {
        val conexao = URL("https://github.com/multihubandredye-prog/WCA-APK/releases.atom").openConnection() as HttpURLConnection
        val xml = try {
            try {
                conexao.connectTimeout = 10000
                conexao.readTimeout = 15000
                conexao.setRequestProperty("Accept", "application/atom+xml")
                conexao.setRequestProperty("User-Agent", "WCA-APK")
                check(conexao.responseCode in 200..299) { "HTTP ${conexao.responseCode}" }
                val texto = conexao.inputStream.bufferedReader().use { it.readText() }
                check(texto.length <= 4 * 1024 * 1024) { "Resposta grande demais." }
                texto
            } finally { conexao.disconnect() }
        } catch (erro: Exception) { anotarFalha("feed", erro); return null }
        val saida = mutableListOf<Release>()
        // Sem parser de XML no projeto: cada <entry> e' lido por expressao regular,
        // com o mesmo cuidado dos outros leitores de resposta.
        for (entrada in Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml)) {
            val corpo = entrada.groupValues[1]
            val tag = Regex("<link[^>]*rel=\"alternate\"[^>]*href=\"[^\"]*?/releases/tag/([^\"/]+)\"")
                .find(corpo)?.groupValues?.get(1)?.removePrefix("api-")?.trim() ?: continue
            if (!tagValida.matches(tag)) continue
            val titulo = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .find(corpo)?.groupValues?.get(1)?.let { desescaparXml(it) }.orEmpty()
            if (!titulo.contains(tag, true)) continue   // tag de teste/draft no titulo
            val nota = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL)
                .find(corpo)?.groupValues?.get(1)?.let { desescaparXml(it) }.orEmpty()
            // A nota lista o nome de cada arquivo (<code>WCA-1.0.62.apk</code>):
            // e' o mesmo criterio da API (asset .apk = app, .bin = API).
            val apk = Regex("([A-Za-z0-9._-]+\\.apk)", RegexOption.IGNORE_CASE).find(nota)?.groupValues?.get(1).orEmpty()
            val api = Regex("([A-Za-z0-9._-]+\\.bin)", RegexOption.IGNORE_CASE).findAll(nota).count() >= 2
            if (apk.isBlank() && !api) continue
            saida.add(Release(tag, app = apk.isNotBlank(), api = api,
                apkUrl = if (apk.isBlank()) "" else "https://github.com/multihubandredye-prog/WCA-APK/releases/download/$tag/$apk"))
        }
        return saida.ifEmpty { null }
    }

    /** Anota a falha de um caminho alternativo sem apagar o motivo do principal. */
    private fun anotarFalha(caminho: String, erro: Exception) {
        if (motivoFalha.isBlank()) motivoFalha = descrever(erro)
        falhas.add(caminho + ": " + descrever(erro))
    }

    /** Volta &amp;, &lt;, &gt;, &quot; e &#39; ao texto normal. */
    private fun desescaparXml(texto: String): String = texto
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    /** Le uma pagina da listagem de releases. */
    private fun listarPagina(endereco: String): JSONArray {
        val conexao = URL(endereco).openConnection() as HttpURLConnection
        try {
            conexao.connectTimeout = 10000
            conexao.readTimeout = 15000
            conexao.setRequestProperty("Accept", "application/vnd.github+json")
            conexao.setRequestProperty("User-Agent", "WCA-APK")
            // 403/429 vem antes do corpo: sem esta checagem o erro sairia como
            // "JSON invalido" e a tela nao teria como dizer que foi limite do GitHub.
            check(conexao.responseCode in 200..299) { "HTTP ${conexao.responseCode}" }
            val texto = conexao.inputStream.bufferedReader().use { it.readText() }
            check(texto.length <= 4 * 1024 * 1024) { "Resposta grande demais." }
            return JSONArray(texto)
        } finally { conexao.disconnect() }
    }

    /** Classifica os itens de uma pagina pelo conteudo, como Preparacao faz. */
    private fun lerLista(lista: JSONArray, saida: MutableList<Release>) {
            for (i in 0 until lista.length()) {
                val r = lista.getJSONObject(i)
                if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
                val tag = r.optString("tag_name").removePrefix("api-").trim()
                if (!tagValida.matches(tag)) continue
                val nomes = runCatching { r.getJSONArray("assets") }.getOrNull()?.let { assets ->
                    (0 until assets.length()).map { assets.getJSONObject(it).optString("name").lowercase(Locale.ROOT) }
                }.orEmpty()
                if (nomes.isEmpty()) continue
                val apk = runCatching { r.getJSONArray("assets") }.getOrNull()?.let { assets ->
                    (0 until assets.length()).map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", true) }
                }
                val app = apk != null
                // API: os dois binários, cada um com digest sha256, igual a Preparacao.
                val api = nomes.count { it.endsWith(".bin") } >= 2
                if (app || api) saida.add(Release(tag, app, api,
                    apkUrl = apk?.optString("browser_download_url").orEmpty(),
                    apkTamanho = apk?.optLong("size") ?: 0L))
            }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** Última verificação, no formato dd/MM HH:mm. Vazio quando nunca verificou. */
    fun ultimaVerificacao(context: Context): String =
        prefs(context).getString("ultima", "").orEmpty()

    /** Endereço e tamanho do APK da versão nova (vazio quando não há novidade do app). */
    fun apkParaInstalar(context: Context): Pair<String, Long>? {
        val p = prefs(context)
        val url = p.getString("app_url", "").orEmpty()
        if (url.isBlank()) return null
        return url to p.getLong("app_tamanho", 0L)
    }

    /**
     * Versao nova conhecida, comparada com o que esta instalado AGORA.
     *
     * O que fica guardado e a versao remota no momento da consulta. Sem revalidar,
     * depois de instalar a atualizacao o cartao continuava dizendo "1.0.45 -> 1.0.45"
     * ate a proxima verificacao (uma hora). Revalidar aqui e barato: as duas versoes
     * locais vem do pacote e do manifest.json, sem rede.
     */
    fun novidades(context: Context): Novidades {
        val p = prefs(context)
        val appLocal = versaoDoApp(context)
        val apiLocal = versaoDaApi(context)
        val app = p.getString("app", null)?.takeIf {
            it.isNotBlank() && (appLocal.isBlank() || maisNova(it, appLocal))
        }
        // API ainda nao instalada: qualquer versao publicada e novidade (o cartao
        // mostra "nao instalada -> X").
        val api = p.getString("api", null)?.takeIf {
            it.isNotBlank() && (apiLocal.isBlank() || maisNova(it, apiLocal))
        }
        return Novidades(app, api)
    }

    /**
     * Consulta o GitHub e guarda o resultado. `forcar` ignora o intervalo de uma
     * hora (usado pelo botão do menu). Devolve null quando não consultou.
     */
    @Synchronized
    fun verificar(context: Context, forcar: Boolean = false): Novidades? {
        val p = prefs(context)
        val agora = System.currentTimeMillis()
        val ultima = p.getLong("ultima_ms", 0L)
        if (!forcar && ultima > 0 && agora - ultima in 0 until INTERVALO_MS) return null

        motivoFalha = ""
        falhas.clear()
        val consulta = runCatching { consultar() }
        val releases = consulta.getOrNull()
        // Sem nem uma release legivel, gravar "app=" e "api=" vazios apagaria o aviso
        // de uma atualizacao conhecida so porque o GitHub truncou a resposta. Mantem.
        if (releases.isNullOrEmpty()) {
            if (motivoFalha.isBlank()) {
                falhas.add("lista: " + descrever(consulta.exceptionOrNull() as? Exception ?: Exception("resposta vazia")))
            } else falhas.add("lista: " + motivoFalha)
            // A listagem e' o alvo preferido do limite por IP. Antes de desistir:
            //  1) /releases/latest, servido a parte pela API;
            //  2) o feed da pagina de releases, que nem passa pela api.github.com.
            val alternativa = consultarUltima()
            if (alternativa != null) return registrar(context, p, alternativa)
            consultarFeed()?.let { return registrar(context, p, it) }
            // Falha de rede/bloqueio NAO e "esta tudo atualizado": devolve o que ja
            // estava guardado, marcado como inconclusivo, para a tela avisar.
            val guardado = novidades(context)
            guardado.falhou = true
            // Os tres caminhos falharam, cada um por um motivo. Mostrar o motivo da
            // LISTA (o principal) e listar os outros evita o "nao respondeu" vago.
            guardado.motivo = (falhas.firstOrNull() ?: motivoFalha.ifBlank { "a rede não completou a consulta." }) +
                falhas.drop(1).joinToString("") { "\n- " + it }
            return guardado
        }

        return registrar(context, p, releases)
    }

    /**
     * Grava o resultado de uma consulta bem-sucedida e devolve o que há de novo.
     *
     * Fica separado de `verificar()` porque o caminho alternativo
     * (`consultarUltima`) também precisa gravar — inclusive a "Última verificação",
     * que é o que prova ao usuário que a consulta realmente aconteceu.
     */
    private fun registrar(context: Context, p: android.content.SharedPreferences, releases: List<Release>): Novidades {
        fun remota(tipo: (Release) -> Boolean): String? = releases
            .filter(tipo).map { it.versao }
            .maxWithOrNull { a, b -> when { maisNova(a, b) -> 1; maisNova(b, a) -> -1; else -> 0 } }

        val appLocal = versaoDoApp(context)
        val apiLocal = versaoDaApi(context)

        val releaseApp = releases.filter { it.app }.maxWithOrNull { a, b ->
            when { maisNova(a.versao, b.versao) -> 1; maisNova(b.versao, a.versao) -> -1; else -> 0 }
        }
        val appNova = releaseApp?.versao?.takeIf { maisNova(it, appLocal) }
        val apiNova = remota { it.api }?.takeIf { maisNova(it, apiLocal) }

        // Revalida contra as versoes locais: se a instalacao terminou entre a consulta
        // e a gravacao, a versao ja nao e novidade.
        val appGuardar = appNova?.takeIf { versaoDoApp(context).let { l -> l.isBlank() || maisNova(it, l) } }
        val apiGuardar = apiNova?.takeIf { versaoDaApi(context).let { l -> l.isBlank() || maisNova(it, l) } }
        p.edit().putLong("ultima_ms", System.currentTimeMillis())
            .putString("ultima", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm")))
            .putString("app", appGuardar ?: "").putString("api", apiGuardar ?: "")
            .putString("app_url", if (appGuardar != null) releaseApp.apkUrl else "")
            .putLong("app_tamanho", if (appGuardar != null) releaseApp.apkTamanho else 0L)
            .apply()
        return Novidades(appGuardar, apiGuardar)
    }

    /**
     * Últimas modificações da versão nova.
     *
     * Fonte principal: o corpo da própria release, em que cada mudança é uma linha
     * começando com o mesmo marcador do changelog do projeto (➪). A segunda fonte é
     * resources/changelog.txt, no mesmo formato do repositório da Central. A primeira
     * que responder com conteúdo fica guardada e é reusada sem nova consulta.
     */
    fun notas(context: Context, forcar: Boolean = false): List<String> {
        _contextoParaNotas = context.applicationContext
        val p = prefs(context)
        val guardadas = p.getString("notas", "").orEmpty()
        if (!forcar && guardadas.isNotBlank()) return guardadas.split("\n").filter { it.isNotBlank() }
        val daRelease = runCatching { notasDaRelease() }.getOrDefault(emptyList())
        val lista = if (daRelease.isNotEmpty()) daRelease else runCatching { notasDoArquivo() }.getOrDefault(emptyList())
        if (lista.isNotEmpty()) p.edit().putString("notas", lista.joinToString("\n")).apply()
        return lista
    }

    /** Marcador usado no changelog do projeto; cada item de mudança começa com ele. */
    private const val MARCADOR = "➪"
    private var _contextoParaNotas: Context? = null

    private fun linhasDeMudanca(texto: String): List<String> = texto
        .replace("\r\n", "\n")
        .split("\n")
        .map { it.trim() }
        .filter { it.startsWith(MARCADOR) }
        .map { it.removePrefix(MARCADOR).trim() }
        // So' o piso: uma nota com menos de 8 caracteres nao e' nota, e' linha
        // solta do arquivo. O teto de 400 que existia aqui descartava em
        // silencio as notas IMPORTANTES - no print do Redmi (11/12, 01:01) a
        // janela "O QUE MUDOU" da 1.1.53 mostrava a terceira, a quarta e a
        // oitava notas, porque as duas primeiras tinham 494 e 444 caracteres
        // e nao passavam. A janela e' rolavel e quebra o texto: nota comprida
        // e' só paragrafo, nao defeito.
        .filter { it.length >= 8 }
        .take(12)

    /** Corpo da release da versão nova do aplicativo. */
    private fun notasDaRelease(): List<String> {
        val versao = prefs(_contextoParaNotas ?: return emptyList()).getString("app", "").orEmpty()
        if (versao.isBlank()) return emptyList()
        val conexao = URL("https://api.github.com/repos/multihubandredye-prog/WCA-APK/releases/tags/$versao").openConnection() as HttpURLConnection
        try {
            conexao.connectTimeout = 10000
            conexao.readTimeout = 15000
            conexao.setRequestProperty("Accept", "application/vnd.github+json")
            conexao.setRequestProperty("User-Agent", "WCA-APK")
            if (conexao.responseCode !in 200..299) return emptyList()
            val texto = conexao.inputStream.bufferedReader().use { it.readText() }
            check(texto.length <= 1024 * 1024) { "Resposta grande demais." }
            return linhasDeMudanca(org.json.JSONObject(texto).optString("body"))
        } finally { conexao.disconnect() }
    }

    /** resources/changelog.txt: mesmo formato do changelog do projeto WCA. */
    private fun notasDoArquivo(): List<String> {
        val conexao = URL("https://raw.githubusercontent.com/multihubandredye-prog/WCA-APK/main/resources/changelog.txt").openConnection() as HttpURLConnection
        try {
            conexao.connectTimeout = 10000
            conexao.readTimeout = 15000
            conexao.setRequestProperty("User-Agent", "WCA-APK")
            if (conexao.responseCode !in 200..299) return emptyList()
            val texto = conexao.inputStream.bufferedReader().use { it.readText() }
            check(texto.length <= 512 * 1024) { "Arquivo grande demais." }
            // Usa o bloco mais recente que estiver no topo do arquivo.
            return linhasDeMudanca(texto)
        } finally { conexao.disconnect() }
    }

    /** Texto curto usado no menu e na notificação. */
    fun resumo(context: Context, n: Novidades): String {
        if (!n.temAlgo) return IdiomaWca.t(context, "Tudo atualizado.")
        // Rotulos montados daqui vao para a notificacao: traduzir na origem.
        val partes = mutableListOf<String>()
        n.app?.let { partes.add(IdiomaWca.t(context, "aplicativo") + " $it") }
        n.api?.let { partes.add("API $it") }
        return IdiomaWca.t(context, "Disponível:") + " " + partes.joinToString(" " + IdiomaWca.t(context, "e") + " ") + "."
    }

    /** Avisa uma única vez por versão nova; repetir a cada hora seria ruído. */
    fun avisarSeNovo(context: Context, n: Novidades) {
        // Falha de consulta nao muda nada: o aviso pendente continua valendo e a
        // notificacao nao e' cancelada por causa de um erro de rede.
        if (n.falhou) return
        // Atualizou (ou a versao sumiu do servidor): o aviso pendente nao vale mais.
        // Antes ele ficava na gaveta dizendo "Atualizacao disponivel" depois de instalar.
        if (!n.temAlgo) { runCatching { NotificacaoAtualizacao.cancelar(context) }; return }
        val p = prefs(context)
        val chave = "${n.app.orEmpty()}|${n.api.orEmpty()}"
        if (p.getString("avisado", "") == chave) return
        val texto = resumo(context, n)
        NotificacaoAtualizacao.mostrar(context, IdiomaWca.t(context, "Atualização do WCA"), texto + " " + IdiomaWca.t(context, "Toque para ver."))
        p.edit().putString("avisado", chave).apply()
    }
}
