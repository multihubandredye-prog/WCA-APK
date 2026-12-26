package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.media.MediaPlayer
import java.io.File
import java.io.FileInputStream
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.wca.independente.receiver.RegistroChamadas
import java.util.concurrent.ExecutorService

/** Caixa postal independente; alterações são gravadas somente após validação. */
class CaixaPostal(private val activity: Activity, private val worker: ExecutorService, private val reiniciar: ((String) -> Unit) -> String) {
    private val handler = Handler(Looper.getMainLooper())
    private fun ui(f: () -> Unit) = handler.post { if (!activity.isDestroyed && !activity.isFinishing) f() }

    /** Resumo SHA-256 do arquivo; vazio se nao der para ler. Serve para saber se
     *  a "copia fiel" e' uma copia do proprio convertido (envenenada). */
    private fun resumoArquivo(f: File): String = runCatching {
        val d = java.security.MessageDigest.getInstance("SHA-256")
        FileInputStream(f).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                d.update(buf, 0, n)
            }
        }
        d.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    /**
     * A biblioteca de áudios da caixa postal (1.1.189, pedido do usuario): o
     * padrão primeiro e, depois, cada arquivo escolhido pelo usuário, guardado
     * no aparelho para troca rápida pelo seletor da tela.
     */
    private fun listaAudiosJson(): JSONArray {
        val arr = JSONArray()
        val padrao = MidiasWca.file(activity, "audio/voicemail.ogg")
        if (padrao != null) arr.put(JSONObject().put("name", padrao.name).put("path", padrao.absolutePath).put("padrao", true))
        val biblioteca = File(activity.filesDir, "audio-call/biblioteca")
        val arquivos = (biblioteca.listFiles() ?: emptyArray()).filter { it.isFile && !it.name.endsWith(".name") }.sortedBy { it.lastModified() }
        for (f in arquivos) {
            val n = File(biblioteca, f.name + ".name")
            val name = runCatching { if (n.isFile) n.readText().trim().take(120) else "" }.getOrDefault("").ifBlank { f.name }
            arr.put(JSONObject().put("name", name).put("path", f.absolutePath).put("padrao", false))
        }
        return arr
    }

    /** A lista pronta para a tela: agrupada por quem ligou E por tipo (áudio e
     *  vídeo são linhas separadas, pedido de 20/12), com a contagem. */
    private fun montarLista(): JSONArray {
        val arr = RegistroChamadas.listar(activity.applicationContext)
        val saida = JSONArray()
        val groups = LinkedHashMap<String, JSONObject>()
        val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US)
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            // Só o que foi recebido com a caixa postal ativa é histórico válido.
            // Linhas antigas sem o marcador continuam visíveis.
            val ativo = when {
                x.has("active") || x.has("ativo") ->
                    x.optBoolean("active", false) || x.optBoolean("ativo", false)
                else -> true
            }
            if (!ativo) continue
            val num = x.optString("num")
            if (num.isEmpty()) continue
            val type = x.optString("type").trim().lowercase()
            val key = num + "|" + type
            val g = groups[key]
            if (g == null) {
                val quando = x.optLong("fim").takeIf { it > 0 } ?: x.optLong("ini")
                groups[key] = JSONObject().put("num", num).put("name", x.optString("name", x.optString("nameText", x.optString("nome", ""))))
                    .put("type", type).put("data", fmt.format(java.util.Date(quando)))
                    .put("qtd", 1)
            } else {
                g.put("qtd", g.optInt("qtd") + 1)
            }
        }
        for (g in groups.values) saida.put(g)
        return saida
    }

    /**
     * Puxa da API as chamadas que ela guardou (media_type "call", o mesmo
     * CallID do webhook) e completa o registro. A entrega do webhook e' de uma
     * tentativa so': uma chamada perdida la' volta por aqui. Janela de 24 h,
     * e so' com a caixa postal ativa (a regra da lista).
     */
    private fun sincronizarConta(c: android.content.Context, device: String): Int {
        val limite = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        var n = 0
        val chats = ApiLocal.requisicao(c, "GET", "/chats?limit=8", device)
        val data = chats.optJSONObject("results")?.optJSONArray("data") ?: return 0
        for (i in 0 until data.length()) {
            val chat = data.optJSONObject(i) ?: continue
            val jid = chat.optString("jid")
            if (jid.isEmpty()) continue
            val jidCod = java.net.URLEncoder.encode(jid, "UTF-8")
            val msgs = ApiLocal.requisicao(c, "GET", "/chat/$jidCod/messages?limit=5&is_from_me=false&search=Incoming%20call", device)
            val rows = msgs.optJSONObject("results")?.optJSONArray("data") ?: continue
            for (j in 0 until rows.length()) {
                val m = rows.optJSONObject(j) ?: continue
                if (!m.optString("media_type").equals("call", true)) continue
                val idBruto = m.optString("id")
                if (!idBruto.startsWith("call:")) continue
                val de = m.optString("sender_jid").substringBefore('@').substringBefore(':').filter { it.isDigit() }
                val quando = runCatching { java.time.Instant.parse(m.optString("timestamp")).toEpochMilli() }.getOrDefault(0L)
                if (de.isEmpty() || quando < limite) continue
                val meta = runCatching { JSONObject(m.optString("call_metadata")) }.getOrNull()
                val type = meta?.optString("call_type", "") ?: ""
                val recusada = meta?.optBoolean("auto_rejected") ?: false
                RegistroChamadas.upsertLinha(c, idBruto.removePrefix("call:"), JSONObject()
                    .put("num", de)
                    .put("name", runCatching { com.wca.independente.tarefas.AgendaContatos.name(c, de) }.getOrDefault(""))
                    .put("ini", quando)
                    .put("account", device.filter { it.isDigit() })
                    .put("type", type)
                    .put("auto", recusada)
                    .put("active", true))
                n++
                // 23/12: chamada recebida ha' pouco que o webhook nao trouxe ainda
                // tambem recebe a mensagem da Caixa postal (a regra e' a mesma do
                // webhook: caixa ativada). A janela curta (5 minutos) evita responder
                // chamada antiga e a deduplicacao por CallID dentro de MensagemRecusa
                // impede o envio repetido do mesmo aviso.
                if (quando >= System.currentTimeMillis() - 5L * 60_000) {
                    runCatching {
                        MensagemRecusa.aoReceberChamada(c, idBruto.removePrefix("call:"), de, device.filter { it.isDigit() }, device)
                    }
                }
            }
        }
        return n
    }

    /** Os WhatsApps instalados no aparelho (a mesma lista da aba Conexoes). */
    private fun whatsappsInstalados(): List<Pair<String, String>> {
        val names = linkedMapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.whatsapp.w4b.enterprise" to "WhatsApp Business (empresa)"
        )
        return names.filter { (pkg, _) ->
            runCatching { activity.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }.map { (pkg, name) -> name to pkg }
    }

    fun abrir() {
        val web = WebView(activity)
        var audioPlayer: MediaPlayer? = null
        fun liberarPlayer() { val anterior=audioPlayer; audioPlayer=null; runCatching { anterior?.reset() }; runCatching { anterior?.release() } }
        // Fila propria da janela (pedido de 21/12): a lista de contas e a leitura da
        // configuracao nao podem esperar as tarefas comuns do app (o download de
        // midias do arranque segurava a tela em "Carregando WhatsApps..." por
        // minutos). Com 4 threads, uma chamada lenta tampouco segura as demais.
        val fila = java.util.concurrent.Executors.newFixedThreadPool(4)
        fun naFila(block: () -> Unit) { runCatching { fila.execute { block() } } }
        // Entrega de mensagens a pagina (21/12, terceira rodada): o estado salvo e
        // a lista de contas nasciam ANTES da pagina terminar de carregar e o
        // evaluateJavascript se perdia no documento vazio — a tela abria sem
        // estado, sem contas e com os botoes de salvar DESLIGADOS. Agora tudo
        // espera a pagina dizer que esta' pronta e sai em fila.
        val paginaCarregada = java.util.concurrent.atomic.AtomicBoolean(false)
        val entregas = java.util.ArrayDeque<Pair<String, android.webkit.ValueCallback<String>?>>()
        fun entregar(js: String, cb: android.webkit.ValueCallback<String>? = null) {
            synchronized(entregas) {
                if (paginaCarregada.get()) web.evaluateJavascript(js, cb) else entregas.addLast(js to cb)
            }
        }
        // Libera a fila SEMPRE que chamada (21/12): idempotente — se a pagina ja'
        // pediu, nao ha' nada; se ela MORREU antes de pedir (como o erro de "tr"
        // fazia), o onPageFinished la' embaixo garante a entrega mesmo assim.
        fun liberarFila() {
            val lote = synchronized(entregas) {
                val copy = java.util.ArrayList(entregas); entregas.clear(); paginaCarregada.set(true); copy
            }
            lote.forEach { (js, cb) -> web.evaluateJavascript(js, cb) }
        }
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { liberarPlayer(); web.removeJavascriptInterface("Postal"); web.destroy(); fila.shutdown() }
        }
        val dispositivosRodando = java.util.concurrent.atomic.AtomicBoolean(false)
        // Sincronizacao em voo unico (21/12): ela roda no arranque e a cada 30 s;
        // em serie, os pedidos de /devices (130 s cada) enterravam a lista de
        // contas da tela em "Carregando WhatsApps...".
        val syncRodando = java.util.concurrent.atomic.AtomicBoolean(false)
        val saving = java.util.concurrent.atomic.AtomicBoolean(false)
        var progresso: ProgressoReinicio? = null
        val idPermitidos = java.util.concurrent.atomic.AtomicReference<Set<String>>(emptySet())
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialog(web)
        web.settings.allowFileAccess=false; web.settings.allowContentAccess=false; web.settings.blockNetworkLoads=true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
            // Rede de seguranca (21/12): se a pagina morrer antes de chamar
            // Postal.pageReady(), as mensagens nao podem ficar presas pra sempre.
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                web.postDelayed({ liberarFila() }, 700)
            }
        }
        fun erroLigar(msg: String) {
            if (dialog.isShowing) entregar("error(${JSONObject.quote(msg)})", null)
        }
        fun publicarChamadas() {
            naFila {
                val result = runCatching { montarLista() }
                ui { if (dialog.isShowing) entregar("chamadas(${result.getOrDefault(JSONArray())})", null) }
            }
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() { ui { if (dialog.isShowing && !saving.get()) dialog.dismiss() } }
            @JavascriptInterface fun pararAudio() { ui {
                if (dialog.isShowing) { liberarPlayer(); entregar("audioState(false,${JSONObject.quote("")})", null) }
            } }
            @JavascriptInterface fun testarAudio(path: String) { ui {
                if (!dialog.isShowing) return@ui
                liberarPlayer()
                val player = MediaPlayer()
                try {
                    require(path.length in 1..4096 && !path.contains('\u0000')) { "Caminho inválido." }
                    val root = File("/storage/emulated/0").canonicalFile
                    val file = File(path).canonicalFile
                    require(file.path.startsWith(root.path + File.separator) || file.path.startsWith(activity.filesDir.canonicalPath + File.separator)) { "Escolha um arquivo do armazenamento compartilhado." }
                    require(file.extension.lowercase() in setOf("mp3", "opus", "ogg", "wav", "m4a", "aac", "flac") || file.path.startsWith(activity.filesDir.canonicalPath + File.separator)) { "Formato de áudio não aceito." }
                    require(file.isFile && file.canRead() && file.length() in 1..20_000_000) { "Arquivo indisponível, vazio ou maior que 20 MB." }
                    audioPlayer=player
                    player.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    FileInputStream(file).use { player.setDataSource(it.fd) }
                    player.setOnPreparedListener { p ->
                        if (dialog.isShowing && audioPlayer === p) { p.start(); entregar("audioState(true,${JSONObject.quote("Reproduzindo no aparelho.")})", null) }
                    }
                    player.setOnCompletionListener { p ->
                        if (audioPlayer === p) { liberarPlayer(); if (dialog.isShowing) entregar("audioState(false,${JSONObject.quote("")})", null) }
                    }
                    player.setOnErrorListener { p, _, _ ->
                        if (audioPlayer === p) { liberarPlayer(); if (dialog.isShowing) entregar("audioState(false,${JSONObject.quote("Não foi possível reproduzir este áudio no aparelho.")})", null) }; true
                    }
                    player.prepareAsync()
                } catch (e: Exception) {
                    if (audioPlayer === player) liberarPlayer() else runCatching { player.release() }
                    val msg=e.message?.take(180) ?: "Não foi possível abrir o áudio."
                    if (dialog.isShowing) entregar("audioState(false,${JSONObject.quote(msg)})", null)
                }
            } }
            @JavascriptInterface fun chooseAudio() { ui {
                val host = activity as? MainActivity ?: return@ui
                host.escolherAudioPostal { uri ->
                    if (uri == null) { if (dialog.isShowing) entregar("audioState(false,${JSONObject.quote("Seleção de áudio cancelada.")})", null); return@escolherAudioPostal }
                    naFila {
                        val result = runCatching {
                            val dir = File(activity.filesDir, "audio-call"); check(dir.isDirectory || dir.mkdirs())
                            val tmp = File.createTempFile(".selecionado-", ".audio", dir)
                            try {
                                activity.contentResolver.openInputStream(uri).use { input ->
                                    checkNotNull(input) { "Não foi possível abrir o áudio." }
                                    tmp.outputStream().use { out ->
                                        val buf = ByteArray(65536); var total = 0L
                                        while (true) { val n=input.read(buf); if(n<0) break; total+=n; require(total<=20_000_000) { "O áudio excede 20 MB." }; out.write(buf,0,n) }
                                        require(total>0) { "O áudio está vazio." }
                                    }
                                }
                                val name = runCatching {
                                    activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                        if (c.moveToFirst()) c.getString(0) ?: "" else ""
                                    } ?: ""
                                }.getOrDefault("").ifBlank { uri.lastPathSegment ?: "" }.trim().take(120)
                                // 1.1.189: o escolhido entra na BIBLIOTECA de audios (troca
                                // rapida pelo seletor). O caminho retornado e' o da biblioteca
                                // — nada de arquivo temporario que some entre sessoes.
                                val biblioteca = File(dir, "biblioteca"); check(biblioteca.isDirectory || biblioteca.mkdirs())
                                val ext = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(6)
                                val target = File(biblioteca, "a" + System.currentTimeMillis() + if (ext.isEmpty()) "" else "." + ext)
                                check(tmp.renameTo(target) || run { tmp.copyTo(target, overwrite = true); tmp.delete(); true }) { "Não foi possível guardar o áudio." }
                                File(biblioteca, target.name + ".name").writeText(name)
                                target.absolutePath to name
                            } catch(e: Exception) { tmp.delete(); throw e }
                        }
                        ui { if (dialog.isShowing) result.onSuccess { (path, name) ->
                            entregar("audioSelecionado(${JSONObject.quote(path)},${JSONObject.quote(name)})", null)
                            val l = listaAudiosJson()
                            entregar("atualizarAudios($l)", null)
                        }.onFailure { entregar("audioState(false,${JSONObject.quote(it.message ?: "Erro ao selecionar áudio.")})", null) } }
                    }
                }
            } }
            @JavascriptInterface fun excluirAudio(path: String) { ui {
                if (!dialog.isShowing) return@ui
                naFila {
                    val result = runCatching {
                        val biblioteca = File(activity.filesDir, "audio-call/biblioteca").canonicalFile
                        val f = File(path).canonicalFile
                        check(f.path.startsWith(biblioteca.path + File.separator)) { "Só áudios da lista podem ser excluídos." }
                        check(f.isFile) { "Áudio não encontrado." }
                        f.delete()
                        File(biblioteca, f.name + ".name").delete()
                        listaAudiosJson()
                    }
                    ui { if (dialog.isShowing) result.onSuccess { l ->
                        entregar("atualizarAudios($l)", null)
                        entregar("audioState(false,${JSONObject.quote("Áudio excluído.")})", null)
                    }.onFailure { entregar("audioState(false,${JSONObject.quote(it.message ?: "Erro ao excluir o áudio.")})", null) } }
                }
            } }
            @JavascriptInterface fun inicializar() {
                naFila {
                    val r = runCatching {
                        val f=File(Preparacao.root(activity.applicationContext),"wca-runtime/.env")
                        check(f.isFile && f.length() in 1..262144) { "Configuração indisponível." }
                        val lines=f.readLines()
                        fun value(k:String):String { val found=lines.mapNotNull { Regex("^[ \t]*"+Regex.escape(k)+"[ \t]*=(.*)$").find(it)?.groupValues?.get(1) }; check(found.size<=1) { "Configuração duplicada: $k" }; return found.firstOrNull()?.trim()?.removeSurrounding("\"").orEmpty() }
                        val padrao = MidiasWca.file(activity, "audio/voicemail.ogg")
                        // O padrao baixa junto com as midias; em aparelho que so'
                        // atualizou o app ele pode ainda nao existir. Baixa sozinho
                        // e a lista de audios se atualiza quando terminar (21/12).
                        if (padrao == null) naFila {
                            runCatching { MidiasWca.baixarTudo(activity.applicationContext) }
                            val l = listaAudiosJson()
                            ui { if (dialog.isShowing) entregar("atualizarAudios($l)", null) }
                        }
                        val audioSalvo = value("WHATSAPP_AUTO_ANSWER_AUDIO")
                        // 1.1.180: o nome que o usuario escolheu sobrevive ao salvamento
                        // (o alvo salvo e' sempre auto-call.mp3); sem sidecar, o nome do
                        // proprio arquivo.
                        val nomeSalvo = runCatching {
                            val n = File(activity.filesDir, "audio-call/auto-call.name")
                            if (audioSalvo.endsWith("auto-call.mp3") && n.isFile) n.readText().trim().take(120) else ""
                        }.getOrDefault("").ifBlank { audioSalvo.substringAfterLast('/') }
                        // 1.1.186: a previa toca o ORIGINAL escolhido (auto-call.orig).
                        // 1.1.188: a "copia fiel" podia nascer ENVENENADA (uma copia do
                        // proprio convertido, quando a tela ainda apontava para ele) e a
                        // previa voltava a soar "convertida". Aqui a copia igual ao
                        // convertido e' descartada e a previa cai no original de verdade:
                        // o padrao, quando o nome salvo e' o dele; sem como recuperar,
                        // mostra o convertido com todas as letras (nao mente).
                        val orig = File(activity.filesDir, "audio-call/auto-call.orig")
                        val convertido = File(activity.filesDir, "audio-call/auto-call.mp3")
                        val envenenada = orig.isFile && convertido.isFile && orig.length() == convertido.length() &&
                            resumoArquivo(orig) == resumoArquivo(convertido)
                        val origBom = orig.isFile && orig.length() in 1..20_000_000 && !envenenada
                        // 1.1.189: a biblioteca guarda cada escolhido para troca rapida;
                        // a entrada com o nome salvo e' a ativa.
                        val list = listaAudiosJson()
                        val daBiblioteca = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                            .firstOrNull { !it.optBoolean("padrao") && it.optString("name", it.optString("nameText", it.optString("nome", ""))) == nomeSalvo }
                        val audioTela = when {
                            daBiblioteca != null -> daBiblioteca.optString("path")
                            origBom -> orig.absolutePath
                            padrao != null && nomeSalvo == padrao.name -> padrao.absolutePath
                            else -> audioSalvo
                        }
                        JSONObject().put("enabled",value("WHATSAPP_AUTO_ANSWER_CALL").equals("true",true)).put("audio",audioTela).put("name",nomeSalvo)
                            .put("padrao",padrao?.absolutePath.orEmpty()).put("padraoExiste",padrao != null).put("audios",list)
                            .put("msgRecusa", MensagemRecusa.texto(activity.applicationContext))
                            .put("msgRecusaQuando", MensagemRecusa.quando(activity.applicationContext))
                            .put("msgRecusaEspera", MensagemRecusa.espera(activity.applicationContext))
                    }
                    ui { if(dialog.isShowing) r.onSuccess { entregar("estadoInicial($it)",null) }.onFailure { entregar("error(${JSONObject.quote(it.message ?: "Não foi possível ler a configuração.")})",null) } }
                }
            }
            @JavascriptInterface fun save(json: String, restart: Boolean) {
                if(json.length > 600_000 || !saving.compareAndSet(false,true)) return
                if (restart) ui { if (dialog.isShowing) { progresso = ProgressoReinicio(activity, "SALVANDO E REINICIANDO", "Preparando configurações…"); progresso?.show() } }
                naFila {
                    var step = "Nenhuma alteração foi gravada."
                    val result=runCatching {
                        val data=JSONObject(json); val enabled=data.getBoolean("enabled"); val id=data.optString("id")
                        // 23/12: a mensagem para quem ligou e foi recusado mora no aparelho
                        // (nao no policy da API) e e' gravada mesmo com a caixa desativada.
                        if (data.has("msgRecusa")) MensagemRecusa.salvar(activity.applicationContext, data.optString("msgRecusa", ""))
                        val file=File(Preparacao.root(activity.applicationContext),"wca-runtime/.env")
                        check(file.isFile && file.length() in 1..262144) { "Configuração indisponível." }
                        val original=file.readText()
                        fun read(k:String): String { val matches=Regex("(?m)^[ \t]*"+Regex.escape(k)+"[ \t]*=([^\r\n]*)").findAll(original).toList(); check(matches.size<=1) { "Configuração duplicada: $k" }; return matches.firstOrNull()?.groupValues?.get(1)?.trim()?.removeSurrounding("\"").orEmpty() }
                        if(enabled) check(!read("WHATSAPP_AUTO_REJECT_CALL").equals("true",true)) { "Desative a recusa automática nas configurações da API." }
                        var targetAudio=read("WHATSAPP_AUTO_ANSWER_AUDIO")
                        if(enabled) {
                            check(id in idPermitidos.get()) { "Selecione um WhatsApp conectado." }
                            val policy=data.getJSONObject("policy")
                            val sourcePath=data.getString("audio"); require(sourcePath.length in 1..4096 && !sourcePath.contains('\u0000'))
                            val source=File(sourcePath).canonicalFile
                            val shared=File("/storage/emulated/0").canonicalPath + File.separator
                            val privateRoot=activity.filesDir.canonicalPath + File.separator
                            require(source.path.startsWith(shared) || source.path.startsWith(privateRoot)) { "Origem de áudio não permitida." }
                            require(source.isFile && source.canRead() && source.length() in 1..20_000_000) { "Áudio inacessível, vazio ou maior que 20 MB. Use SELECIONAR ÁUDIO." }
                            ui { progresso?.step("Preparando áudio para a caixa postal…") }
                            val dir=File(activity.filesDir,"audio-call"); check(dir.isDirectory || dir.mkdirs())
                            val target=File(dir,"auto-call.mp3"); val tmp=File.createTempFile(".convertendo-", ".mp3",dir)
                            try {
                                val ff=File(Preparacao.pastaPreparada(activity.applicationContext) ?: error("Prepare o FFmpeg primeiro."),"ffmpeg-wca-aarch64.bin")
                                check(ff.isFile) { "FFmpeg não encontrado." }
                                val p=ProcessBuilder("/system/bin/linker64",ff.absolutePath,"ffmpeg","-nostdin","-v","error","-protocol_whitelist","file,pipe","-i",source.absolutePath,"-map","0:a:0","-vn","-map_metadata","-1","-ac","1","-ar","16000","-c:a","libmp3lame","-b:a","64k","-fs","20000001","-f","mp3","-y",tmp.absolutePath).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
                                if(!p.waitFor(120,java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); error("Conversão de áudio demorou demais.") }
                                check(p.exitValue()==0 && tmp.length() in 1..20_000_000) { "Não foi possível converter o áudio. Confira o formato e o FFmpeg." }
                                ui { progresso?.step("Salvando regras do WhatsApp…") }
                                val saved=ApiLocal.requisicao(activity.applicationContext,"PUT","/call/auto-policy",id,policy.toString())
                                check(saved.optString("code")=="SUCCESS") { "A API não confirmou as regras." }
                                step="As regras foram salvas, mas o áudio ou a configuração não foram confirmados."
                                val atomic=android.util.AtomicFile(target); val out=atomic.startWrite()
                                try { tmp.inputStream().use { it.copyTo(out) }; atomic.finishWrite(out) } catch(e:Exception) { atomic.failWrite(out); throw e }
                                targetAudio=target.absolutePath
                                // 1.1.180: o nome do arquivo escolhido fica ao lado do alvo,
                                // para a caixa postal mostrar o nome de verdade (o arquivo
                                // salvo e' sempre auto-call.mp3).
                                val nomeUsuario = data.optString("name", data.optString("nameText", data.optString("nome", ""))).trim().take(120)
                                val alvoNome=android.util.AtomicFile(File(dir,"auto-call.name")); val outNome=alvoNome.startWrite()
                                try { outNome.write(nomeUsuario.toByteArray(Charsets.UTF_8)); alvoNome.finishWrite(outNome) } catch(e:Exception) { alvoNome.failWrite(outNome) }
                                // 1.1.186: a PREVIA toca o arquivo original. O convertido
                                // (auto-call.mp3) e' so' para tocar dentro da chamada — em
                                // 16 kHz mono ele soa abafado/estranho no alto-falante.
                                // Guardamos uma "copia fiel" do que o usuario escolheu.
                                // 1.1.188: nunca a partir do proprio convertido nem da copia
                                // antiga — isso envenenava a "copia fiel" e a previa voltava a
                                // soar "convertida"; o que ja' esta' guardado continua valendo.
                                val origAtual = File(dir, "auto-call.orig")
                                if (source.canonicalPath != target.canonicalPath && source.canonicalPath != origAtual.canonicalPath) {
                                    val alvoOrig=android.util.AtomicFile(origAtual); val outOrig=alvoOrig.startWrite()
                                    try { FileInputStream(source).use { it.copyTo(outOrig) }; alvoOrig.finishWrite(outOrig) } catch(e:Exception) { alvoOrig.failWrite(outOrig) }
                                }
                            } finally { tmp.delete() }
                        }
                        ui { progresso?.step("Salvando configurações da API…") }
                        check(file.readText()==original) { "A configuração mudou; reabra a caixa postal e tente novamente." }
                        var text=original
                        fun put(k:String,v:String) { val pattern=Regex("(?m)^[ \t]*"+Regex.escape(k)+"[ \t]*=[^\r\n]*"); check(pattern.findAll(text).count()<=1); text=if(pattern.containsMatchIn(text)) pattern.replace(text) { "$k=$v" } else text.trimEnd()+"\n$k=$v\n" }
                        put("WHATSAPP_AUTO_ANSWER_CALL",enabled.toString()); put("WHATSAPP_AUTO_ANSWER_AUDIO",targetAudio)
                        val atomic=android.util.AtomicFile(file); val out=atomic.startWrite()
                        try { out.write(text.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) } catch(e:Exception) { atomic.failWrite(out); throw e }
                        check(file.readText()==text) { "Gravação da configuração não confirmada." }
                        step="Configuração salva, mas o reinício não foi confirmado."
                        if(restart) {
                            // Volta para a tela inicial antes de reiniciar (pedido
                            // de 21/12): "deveria ir para tela inicial para ver a
                            // reinicializacao mesmo".
                            ui { if (dialog.isShowing) dialog.dismiss() }
                            val status=reiniciar { update -> ui { progresso?.step(update) } }; check(status.startsWith("API ONLINE")) { status }; "Configurações salvas e API reiniciada."
                        }
                        else "Configurações salvas. Reinicie a API para aplicar."
                    }
                    saving.set(false)
                    ui {
                        progresso?.fechar(); progresso = null
                        val msg=result.fold({it},{step+" "+(it.message ?: "Erro desconhecido.")})
                        // Com a caixa postal fechada (reinicio), o resultado chega
                        // como aviso curto — nunca em silencio.
                        if(dialog.isShowing) entregar("salvamentoConcluido(${result.isSuccess},${JSONObject.quote(msg)})",null)
                        else AvisoCurto.show(activity, msg)
                    }
                }
            }
            /** A pagina terminou de montar: libera a fila de mensagens. */
            @JavascriptInterface fun pageReady() { ui { liberarFila() } }
            /** A lista de áudios sempre fresca: a tela pede ao abrir o seletor. */
            @JavascriptInterface fun audios() { naFila {
                val l = listaAudiosJson()
                ui { if (dialog.isShowing) entregar("atualizarAudios($l)", null) }
            } }
            @JavascriptInterface fun dispositivos() {
                // Voo unico (21/12): o retry da propria pagina (contasTentar) comecava
                // um pedido novo antes do antigo terminar e TODA resposta era tratada
                // como velha — a lista de contas nunca chegava na tela.
                if (!dispositivosRodando.compareAndSet(false, true)) return
                naFila {
                    val result = runCatching {
                        val response=ApiLocal.requisicao(activity.applicationContext,"GET","/devices", leituraMs = 20_000)
                        val list=ApiLocal.listaDispositivos(response);val out=JSONArray();val ids=mutableSetOf<String>()
                        for (i in 0 until list.length()) {
                            val d=list.optJSONObject(i) ?: continue
                            val id=d.optString("id");val jid=d.optString("jid").takeUnless { it=="null" }.orEmpty()
                            if(id.isBlank() || jid.isBlank() || !d.optString("state").equals("logged_in",true)) continue
                            val phone=jid.substringBefore('@').substringBefore(':').filter(Char::isDigit)
                            if(phone.isEmpty()) continue
                            ids.add(id)
                            val name=d.optString("display_name").takeUnless { it.isBlank() || it=="null" } ?: phone
                            out.put(JSONObject().put("id",id).put("name",name.take(120)).put("phone",phone))
                        }
                        out to ids.toSet()
                    }
                    ui {
                        dispositivosRodando.set(false)
                        if (!dialog.isShowing) return@ui
                        result.onSuccess { (items, ids) -> idPermitidos.set(ids); entregar("devices($items)",null) }
                            .onFailure { entregar("error(${JSONObject.quote("Não foi possível carregar os WhatsApps. Verifique se a API está online.")})",null) }
                    }
                }
            }
            @JavascriptInterface fun load(id: String) {
                if (id !in idPermitidos.get()) return
                naFila {
                    val result=runCatching {
                        val policyResponse=ApiLocal.requisicao(activity.applicationContext,"GET","/call/auto-policy",id)
                        check(policyResponse.optString("code")=="SUCCESS") { "Não foi possível carregar as regras." }
                        val policy=policyResponse.optJSONObject("results") ?: error("Resposta de regras inválida.")
                        check(policy.optInt("lists_version")==1 && policy.has("answer_delay_seconds")) { "Núcleo incompatível com as regras." }
                        val response=ApiLocal.requisicao(activity.applicationContext,"GET","/call/auto-contacts",id)
                        check(response.optString("code")=="SUCCESS")
                        val list=response.optJSONArray("results") ?: JSONArray();val out=JSONArray()
                        for(i in 0 until list.length()) {
                            val c=list.optJSONObject(i) ?: continue; val n=c.optString("number")
                            if(n.matches(Regex("[1-9][0-9]{6,14}"))) out.put(JSONObject().put("number",n).put("name",c.optString("name").take(120)))
                        }
                        policy to out
                    }
                    ui {
                        if (!dialog.isShowing || id !in idPermitidos.get()) return@ui
                        result.onSuccess { (policy, contacts) ->
                            val data=JSONObject().put("id",id).put("policy",policy).put("contacts",contacts)
                            entregar("policy($data)",null)
                        }.onFailure { entregar("policyError(${JSONObject.quote(id)},${JSONObject.quote(it.message ?: "Não foi possível carregar as regras.")})",null) }
                    }
                }
            }
            @JavascriptInterface fun chamadas() { publicarChamadas() }
            // 23/12: a mensagem vale assim que digitada ("se preenchido, envia"),
            // sem depender do SALVAR -- pedido do usuario no teste de 23/12.
            @JavascriptInterface fun salvarMensagem(texto: String) {
                runCatching { MensagemRecusa.salvar(activity.applicationContext, texto.take(600)) }
            }
            // 23/12: quando enviar a mensagem (desligar / gravacao terminar /
            // assim que ligar com espera de 5 a 30 s) -- vale ao tocar, sem salvar.
            @JavascriptInterface fun salvarOpcoesRecusa(quando: String, espera: Int) {
                runCatching { MensagemRecusa.salvarOpcoes(activity.applicationContext, quando, espera) }
            }
            @JavascriptInterface fun limparChamadas() {
                naFila {
                    runCatching { RegistroChamadas.limpar(activity.applicationContext) }
                    ui { if (dialog.isShowing) entregar("chamadas([])", null) }
                }
            }
            @JavascriptInterface fun sincronizar() {
                if (!syncRodando.compareAndSet(false, true)) return
                naFila {
                    try {
                        runCatching {
                            val app = activity.applicationContext
                            if (!RegistroChamadas.caixaAtivaAgora(app)) return@runCatching 0
                            val list = ApiLocal.listaDispositivos(ApiLocal.requisicao(app, "GET", "/devices", leituraMs = 20_000))
                            var n = 0
                            for (i in 0 until list.length()) {
                                val d = list.optJSONObject(i) ?: continue
                                val id = d.optString("id"); val jid = d.optString("jid").takeUnless { it == "null" }.orEmpty()
                                if (id.isBlank() || jid.isBlank() || !d.optString("state").equals("logged_in", true)) continue
                                runCatching { n += sincronizarConta(app, id) }
                            }
                            n
                        }
                    } finally {
                        syncRodando.set(false)
                        ui { publicarChamadas() }
                    }
                }
            }
            @JavascriptInterface fun turnOn(numero: String) { ui {
                if (!dialog.isShowing) return@ui
                val n = numero.filter { it.isDigit() }.take(20)
                if (n.length < 5) { erroLigar(IdiomaWca.t(activity, "Informe um número válido com código do país.")); return@ui }
                val target = whatsappsInstalados()
                when {
                    target.isEmpty() -> erroLigar(IdiomaWca.t(activity, "WhatsApp não encontrado neste aparelho."))
                    target.size == 1 -> ligarEm(n, target[0].second)
                    else -> {
                        val arr = JSONArray()
                        target.forEach { (name, pacote) -> arr.put(JSONObject().put("name", name).put("pacote", pacote)) }
                        entregar("escolherLigar(${JSONObject.quote(n)},$arr)", null)
                    }
                }
            } }
            @JavascriptInterface fun ligarEm(numero: String, pacote: String) { ui {
                if (!dialog.isShowing) return@ui
                val n = numero.filter { it.isDigit() }.take(20)
                if (n.length < 5) return@ui
                val pm = activity.packageManager
                for ((uri, pkg) in listOf(
                    "whatsapp://send?phone=$n" to pacote,
                    "whatsapp://send?phone=$n" to "",
                    "https://wa.me/$n" to ""
                )) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply { if (pkg.isNotEmpty()) setPackage(pkg) }
                    if (runCatching { intent.resolveActivity(pm) == null }.getOrDefault(true)) continue
                    if (runCatching { activity.startActivity(intent); true }.getOrDefault(false)) return@ui
                }
                erroLigar(IdiomaWca.t(activity, "Não foi possível abrir o WhatsApp."))
            } }
        },"Postal")
        val html=activity.assets.open("box-postal.html").bufferedReader().use{it.readText()}
        dialog.setContentView(web);dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.setCanceledOnTouchOutside(true)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener { TamanhoPainel.apply(activity, dialog.window) }
        // O voltar fecha primeiro a janela de cima da PAGINA (lista de audios, avisos
        // de confirmacao) e so fecha a caixa postal quando nada esta aberto
        // (pedido de 21/12: "voltar ia direto pra tela inicial").
        dialog.setOnKeyListener { _, key, event ->
            if (key != android.view.KeyEvent.KEYCODE_BACK) false
            else {
                if (event.action == android.view.KeyEvent.ACTION_UP && !dialog.isFechando() && !DialogoAnimado.voltarRecente()) {
                    entregar("voltarPagina()", android.webkit.ValueCallback { r ->
                        if (r != "true" && dialog.isShowing && !saving.get()) dialog.dismiss()
                    })
                }
                true
            }
        }
        web.loadDataWithBaseURL("https://caixapostal.wca.invalid/",MolduraDialogo.apply(html, activity),"text/html","UTF-8",null);dialog.show()
    }
}
