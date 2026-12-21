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
        val padrao = MidiasWca.arquivo(activity, "audio/voicemail.ogg")
        if (padrao != null) arr.put(JSONObject().put("nome", padrao.name).put("caminho", padrao.absolutePath).put("padrao", true))
        val biblioteca = File(activity.filesDir, "audio-call/biblioteca")
        val arquivos = (biblioteca.listFiles() ?: emptyArray()).filter { it.isFile && !it.name.endsWith(".nome") }.sortedBy { it.lastModified() }
        for (f in arquivos) {
            val n = File(biblioteca, f.name + ".nome")
            val nome = runCatching { if (n.isFile) n.readText().trim().take(120) else "" }.getOrDefault("").ifBlank { f.name }
            arr.put(JSONObject().put("nome", nome).put("caminho", f.absolutePath).put("padrao", false))
        }
        return arr
    }

    /** A lista pronta para a tela: agrupada por quem ligou E por tipo (áudio e
     *  vídeo são linhas separadas, pedido de 20/12), com a contagem. */
    private fun montarLista(): JSONArray {
        val arr = RegistroChamadas.listar(activity.applicationContext)
        val saida = JSONArray()
        val grupos = LinkedHashMap<String, JSONObject>()
        val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US)
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val num = x.optString("num")
            if (num.isEmpty()) continue
            val tipo = x.optString("tipo").trim().lowercase()
            val chave = num + "|" + tipo
            val g = grupos[chave]
            if (g == null) {
                val quando = x.optLong("fim").takeIf { it > 0 } ?: x.optLong("ini")
                grupos[chave] = JSONObject().put("num", num).put("nome", x.optString("nome"))
                    .put("tipo", tipo).put("data", fmt.format(java.util.Date(quando)))
                    .put("qtd", 1)
            } else {
                g.put("qtd", g.optInt("qtd") + 1)
            }
        }
        for (g in grupos.values) saida.put(g)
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
            val linhas = msgs.optJSONObject("results")?.optJSONArray("data") ?: continue
            for (j in 0 until linhas.length()) {
                val m = linhas.optJSONObject(j) ?: continue
                if (!m.optString("media_type").equals("call", true)) continue
                val idBruto = m.optString("id")
                if (!idBruto.startsWith("call:")) continue
                val de = m.optString("sender_jid").substringBefore('@').substringBefore(':').filter { it.isDigit() }
                val quando = runCatching { java.time.Instant.parse(m.optString("timestamp")).toEpochMilli() }.getOrDefault(0L)
                if (de.isEmpty() || quando < limite) continue
                val meta = runCatching { JSONObject(m.optString("call_metadata")) }.getOrNull()
                val tipo = meta?.optString("call_type", "") ?: ""
                RegistroChamadas.upsertLinha(c, idBruto.removePrefix("call:"), JSONObject()
                    .put("num", de)
                    .put("nome", runCatching { com.wca.independente.tarefas.AgendaContatos.nome(c, de) }.getOrDefault(""))
                    .put("ini", quando)
                    .put("conta", device.filter { it.isDigit() })
                    .put("tipo", tipo)
                    .put("auto", meta?.optBoolean("auto_rejected") ?: false)
                    .put("ativo", true))
                n++
            }
        }
        return n
    }

    /** Os WhatsApps instalados no aparelho (a mesma lista da aba Conexoes). */
    private fun whatsappsInstalados(): List<Pair<String, String>> {
        val nomes = linkedMapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.whatsapp.w4b.enterprise" to "WhatsApp Business (empresa)"
        )
        return nomes.filter { (pkg, _) ->
            runCatching { activity.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }.map { (pkg, nome) -> nome to pkg }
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
        fun naFila(bloco: () -> Unit) { runCatching { fila.execute { bloco() } } }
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
                val copia = java.util.ArrayList(entregas); entregas.clear(); paginaCarregada.set(true); copia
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
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialogo(web)
        web.settings.allowFileAccess=false; web.settings.allowContentAccess=false; web.settings.blockNetworkLoads=true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
            // Rede de seguranca (21/12): se a pagina morrer antes de chamar
            // Postal.paginaPronta(), as mensagens nao podem ficar presas pra sempre.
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
            @JavascriptInterface fun testarAudio(caminho: String) { ui {
                if (!dialog.isShowing) return@ui
                liberarPlayer()
                val player = MediaPlayer()
                try {
                    require(caminho.length in 1..4096 && !caminho.contains('\u0000')) { "Caminho inválido." }
                    val raiz = File("/storage/emulated/0").canonicalFile
                    val arquivo = File(caminho).canonicalFile
                    require(arquivo.path.startsWith(raiz.path + File.separator) || arquivo.path.startsWith(activity.filesDir.canonicalPath + File.separator)) { "Escolha um arquivo do armazenamento compartilhado." }
                    require(arquivo.extension.lowercase() in setOf("mp3", "opus", "ogg", "wav", "m4a", "aac", "flac") || arquivo.path.startsWith(activity.filesDir.canonicalPath + File.separator)) { "Formato de áudio não aceito." }
                    require(arquivo.isFile && arquivo.canRead() && arquivo.length() in 1..20_000_000) { "Arquivo indisponível, vazio ou maior que 20 MB." }
                    audioPlayer=player
                    player.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    FileInputStream(arquivo).use { player.setDataSource(it.fd) }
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
            @JavascriptInterface fun escolherAudio() { ui {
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
                                val nome = runCatching {
                                    activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                        if (c.moveToFirst()) c.getString(0) ?: "" else ""
                                    } ?: ""
                                }.getOrDefault("").ifBlank { uri.lastPathSegment ?: "" }.trim().take(120)
                                // 1.1.189: o escolhido entra na BIBLIOTECA de audios (troca
                                // rapida pelo seletor). O caminho retornado e' o da biblioteca
                                // — nada de arquivo temporario que some entre sessoes.
                                val biblioteca = File(dir, "biblioteca"); check(biblioteca.isDirectory || biblioteca.mkdirs())
                                val ext = nome.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(6)
                                val alvo = File(biblioteca, "a" + System.currentTimeMillis() + if (ext.isEmpty()) "" else "." + ext)
                                check(tmp.renameTo(alvo) || run { tmp.copyTo(alvo, overwrite = true); tmp.delete(); true }) { "Não foi possível guardar o áudio." }
                                File(biblioteca, alvo.name + ".nome").writeText(nome)
                                alvo.absolutePath to nome
                            } catch(e: Exception) { tmp.delete(); throw e }
                        }
                        ui { if (dialog.isShowing) result.onSuccess { (caminho, nome) ->
                            entregar("audioSelecionado(${JSONObject.quote(caminho)},${JSONObject.quote(nome)})", null)
                            val l = listaAudiosJson()
                            entregar("atualizarAudios($l)", null)
                        }.onFailure { entregar("audioState(false,${JSONObject.quote(it.message ?: "Erro ao selecionar áudio.")})", null) } }
                    }
                }
            } }
            @JavascriptInterface fun excluirAudio(caminho: String) { ui {
                if (!dialog.isShowing) return@ui
                naFila {
                    val result = runCatching {
                        val biblioteca = File(activity.filesDir, "audio-call/biblioteca").canonicalFile
                        val f = File(caminho).canonicalFile
                        check(f.path.startsWith(biblioteca.path + File.separator)) { "Só áudios da lista podem ser excluídos." }
                        check(f.isFile) { "Áudio não encontrado." }
                        f.delete()
                        File(biblioteca, f.name + ".nome").delete()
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
                        val f=File(Preparacao.raiz(activity.applicationContext),"wca-runtime/.env")
                        check(f.isFile && f.length() in 1..262144) { "Configuração indisponível." }
                        val lines=f.readLines()
                        fun value(k:String):String { val found=lines.mapNotNull { Regex("^[ \t]*"+Regex.escape(k)+"[ \t]*=(.*)$").find(it)?.groupValues?.get(1) }; check(found.size<=1) { "Configuração duplicada: $k" }; return found.firstOrNull()?.trim()?.removeSurrounding("\"").orEmpty() }
                        val padrao = MidiasWca.arquivo(activity, "audio/voicemail.ogg")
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
                            val n = File(activity.filesDir, "audio-call/auto-call.nome")
                            if (audioSalvo.endsWith("auto-call.mp3") && n.isFile) n.readText().trim().take(120) else ""
                        }.getOrDefault("").ifBlank { audioSalvo.substringAfterLast('/') }
                        // 1.1.186: a previa toca o ORIGINAL escolhido (auto-call.orig).
                        // 1.1.188: a copia fiel podia nascer ENVENENADA (uma copia do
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
                        val lista = listaAudiosJson()
                        val daBiblioteca = (0 until lista.length()).mapNotNull { lista.optJSONObject(it) }
                            .firstOrNull { !it.optBoolean("padrao") && it.optString("nome") == nomeSalvo }
                        val audioTela = when {
                            daBiblioteca != null -> daBiblioteca.optString("caminho")
                            origBom -> orig.absolutePath
                            padrao != null && nomeSalvo == padrao.name -> padrao.absolutePath
                            else -> audioSalvo
                        }
                        JSONObject().put("enabled",value("WHATSAPP_AUTO_ANSWER_CALL").equals("true",true)).put("audio",audioTela).put("nome",nomeSalvo)
                            .put("padrao",padrao?.absolutePath.orEmpty()).put("padraoExiste",padrao != null).put("audios",lista)
                    }
                    ui { if(dialog.isShowing) r.onSuccess { entregar("estadoInicial($it)",null) }.onFailure { entregar("error(${JSONObject.quote(it.message ?: "Não foi possível ler a configuração.")})",null) } }
                }
            }
            @JavascriptInterface fun salvar(json: String, restart: Boolean) {
                if(json.length > 600_000 || !saving.compareAndSet(false,true)) return
                if (restart) ui { if (dialog.isShowing) { progresso = ProgressoReinicio(activity, "SALVANDO E REINICIANDO", "Preparando configurações…"); progresso?.mostrar() } }
                naFila {
                    var etapa = "Nenhuma alteração foi gravada."
                    val result=runCatching {
                        val data=JSONObject(json); val enabled=data.getBoolean("enabled"); val id=data.optString("id")
                        val file=File(Preparacao.raiz(activity.applicationContext),"wca-runtime/.env")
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
                            ui { progresso?.etapa("Preparando áudio para a caixa postal…") }
                            val dir=File(activity.filesDir,"audio-call"); check(dir.isDirectory || dir.mkdirs())
                            val target=File(dir,"auto-call.mp3"); val tmp=File.createTempFile(".convertendo-", ".mp3",dir)
                            try {
                                val ff=File(Preparacao.pastaPreparada(activity.applicationContext) ?: error("Prepare o FFmpeg primeiro."),"ffmpeg-wca-aarch64.bin")
                                check(ff.isFile) { "FFmpeg não encontrado." }
                                val p=ProcessBuilder("/system/bin/linker64",ff.absolutePath,"ffmpeg","-nostdin","-v","error","-protocol_whitelist","file,pipe","-i",source.absolutePath,"-map","0:a:0","-vn","-map_metadata","-1","-ac","1","-ar","16000","-c:a","libmp3lame","-b:a","64k","-fs","20000001","-f","mp3","-y",tmp.absolutePath).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
                                if(!p.waitFor(120,java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); error("Conversão de áudio demorou demais.") }
                                check(p.exitValue()==0 && tmp.length() in 1..20_000_000) { "Não foi possível converter o áudio. Confira o formato e o FFmpeg." }
                                ui { progresso?.etapa("Salvando regras do WhatsApp…") }
                                val saved=ApiLocal.requisicao(activity.applicationContext,"PUT","/call/auto-policy",id,policy.toString())
                                check(saved.optString("code")=="SUCCESS") { "A API não confirmou as regras." }
                                etapa="As regras foram salvas, mas o áudio ou a configuração não foram confirmados."
                                val atomic=android.util.AtomicFile(target); val out=atomic.startWrite()
                                try { tmp.inputStream().use { it.copyTo(out) }; atomic.finishWrite(out) } catch(e:Exception) { atomic.failWrite(out); throw e }
                                targetAudio=target.absolutePath
                                // 1.1.180: o nome do arquivo escolhido fica ao lado do alvo,
                                // para a caixa postal mostrar o nome de verdade (o arquivo
                                // salvo e' sempre auto-call.mp3).
                                val nomeUsuario = data.optString("nome").trim().take(120)
                                val alvoNome=android.util.AtomicFile(File(dir,"auto-call.nome")); val outNome=alvoNome.startWrite()
                                try { outNome.write(nomeUsuario.toByteArray(Charsets.UTF_8)); alvoNome.finishWrite(outNome) } catch(e:Exception) { alvoNome.failWrite(outNome) }
                                // 1.1.186: a PREVIA toca o arquivo original. O convertido
                                // (auto-call.mp3) e' so' para tocar dentro da chamada — em
                                // 16 kHz mono ele soa abafado/estranho no alto-falante.
                                // Guardamos uma copia fiel do que o usuario escolheu.
                                // 1.1.188: nunca a partir do proprio convertido nem da copia
                                // antiga — isso envenenava a copia fiel e a previa voltava a
                                // soar "convertida"; o que ja' esta' guardado continua valendo.
                                val origAtual = File(dir, "auto-call.orig")
                                if (source.canonicalPath != target.canonicalPath && source.canonicalPath != origAtual.canonicalPath) {
                                    val alvoOrig=android.util.AtomicFile(origAtual); val outOrig=alvoOrig.startWrite()
                                    try { FileInputStream(source).use { it.copyTo(outOrig) }; alvoOrig.finishWrite(outOrig) } catch(e:Exception) { alvoOrig.failWrite(outOrig) }
                                }
                            } finally { tmp.delete() }
                        }
                        ui { progresso?.etapa("Salvando configurações da API…") }
                        check(file.readText()==original) { "A configuração mudou; reabra a caixa postal e tente novamente." }
                        var text=original
                        fun put(k:String,v:String) { val pattern=Regex("(?m)^[ \t]*"+Regex.escape(k)+"[ \t]*=[^\r\n]*"); check(pattern.findAll(text).count()<=1); text=if(pattern.containsMatchIn(text)) pattern.replace(text) { "$k=$v" } else text.trimEnd()+"\n$k=$v\n" }
                        put("WHATSAPP_AUTO_ANSWER_CALL",enabled.toString()); put("WHATSAPP_AUTO_ANSWER_AUDIO",targetAudio)
                        val atomic=android.util.AtomicFile(file); val out=atomic.startWrite()
                        try { out.write(text.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) } catch(e:Exception) { atomic.failWrite(out); throw e }
                        check(file.readText()==text) { "Gravação da configuração não confirmada." }
                        etapa="Configuração salva, mas o reinício não foi confirmado."
                        if(restart) {
                            // Volta para a tela inicial antes de reiniciar (pedido
                            // de 21/12): "deveria ir para tela inicial para ver a
                            // reinicializacao mesmo".
                            ui { if (dialog.isShowing) dialog.dismiss() }
                            val status=reiniciar { update -> ui { progresso?.etapa(update) } }; check(status.startsWith("API ONLINE")) { status }; "Configurações salvas e API reiniciada. Teste ligando de outro número."
                        }
                        else "Configurações salvas. Reinicie a API para aplicar."
                    }
                    saving.set(false)
                    ui {
                        progresso?.fechar(); progresso = null
                        val msg=result.fold({it},{etapa+" "+(it.message ?: "Erro desconhecido.")})
                        // Com a caixa postal fechada (reinicio), o resultado chega
                        // como aviso curto — nunca em silencio.
                        if(dialog.isShowing) entregar("salvamentoConcluido(${result.isSuccess},${JSONObject.quote(msg)})",null)
                        else AvisoCurto.mostrar(activity, msg)
                    }
                }
            }
            /** A pagina terminou de montar: libera a fila de mensagens. */
            @JavascriptInterface fun paginaPronta() { ui { liberarFila() } }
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
            @JavascriptInterface fun carregar(id: String) {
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
                            val lista = ApiLocal.listaDispositivos(ApiLocal.requisicao(app, "GET", "/devices", leituraMs = 20_000))
                            var n = 0
                            for (i in 0 until lista.length()) {
                                val d = lista.optJSONObject(i) ?: continue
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
            @JavascriptInterface fun ligar(numero: String) { ui {
                if (!dialog.isShowing) return@ui
                val n = numero.filter { it.isDigit() }.take(20)
                if (n.length < 5) { erroLigar(IdiomaWca.t(activity, "Informe um número válido com código do país.")); return@ui }
                val alvos = whatsappsInstalados()
                when {
                    alvos.isEmpty() -> erroLigar(IdiomaWca.t(activity, "WhatsApp não encontrado neste aparelho."))
                    alvos.size == 1 -> ligarEm(n, alvos[0].second)
                    else -> {
                        val arr = JSONArray()
                        alvos.forEach { (nome, pacote) -> arr.put(JSONObject().put("nome", nome).put("pacote", pacote)) }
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
        val html=activity.assets.open("caixa-postal.html").bufferedReader().use{it.readText()}
        dialog.setContentView(web);dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.setCanceledOnTouchOutside(true)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener { TamanhoPainel.aplicar(activity, dialog.window) }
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
        web.loadDataWithBaseURL("https://caixapostal.wca.invalid/",MolduraDialogo.aplicar(html, activity),"text/html","UTF-8",null);dialog.show()
    }
}
