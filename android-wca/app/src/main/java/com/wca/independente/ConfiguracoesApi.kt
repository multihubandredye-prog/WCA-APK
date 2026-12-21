package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutorService

/** Formulário restrito: conserva campos e comentários não apresentados no arquivo. */
class ConfiguracoesApi(private val activity: Activity, private val worker: ExecutorService, private val restart: ((String) -> Unit) -> String) {
    private data class Campo(val key: String, val titulo: String, val grupo: String, val tipo: String, val ajuda: String, val opcoes: String = "")
    private val fields = listOf(
        Campo("APP_PORT", "Porta da API neste aparelho", "Aplicação", "porta", "Porta em que a API escuta neste aparelho. O padrão é 3000; trocar exige salvar e reiniciar. Se estiver ocupada, o aplicativo sobe na seguinte livre e mostra um aviso breve na tela."),
        Campo("APP_OS", "Nome do dispositivo conectado", "Aplicação", "texto", "Nome exibido pelo WhatsApp para o aparelho conectado."),
        Campo("APP_BODY_LIMIT", "Limite geral das requisições (MB)", "Aplicação", "mb", "Tamanho máximo do corpo das requisições."),
        Campo("WHATSAPP_AUTO_REPLY", "Resposta automática", "Mensagens", "texto", "Texto vazio desativa a resposta automática."),
        Campo("WHATSAPP_AUTO_MARK_READ", "Marcar mensagens como lidas", "Mensagens", "booleano", "Marca mensagens recebidas como lidas."),
        // Grupo próprio: em 10/12 o usuário percorreu as quatro telas e não achou a
        // recusa de chamadas, que ali parecia tratar só de notificação de chamada.
        Campo("WHATSAPP_AUTO_REJECT_CALL", "Recusar todas as chamadas recebidas", "Chamadas", "booleano", "Derruba a chamada assim que toca, para qualquer número, sem atendê-la. Não usar junto com o atendimento automático."),
        Campo("WHATSAPP_AUTO_ANSWER_VIDEO", "Vídeo da caixa postal", "Chamadas", "video", "Vídeo exibido quando a caixa postal atende uma chamada de vídeo. Vazio encerra as chamadas de vídeo, como sempre."),
        Campo("WHATSAPP_AUTO_DOWNLOAD_MEDIA", "Baixar mídias automaticamente", "Recebimento de mídias", "booleano", "Controla o download e a limpeza das cópias baixadas."),
        Campo("AUTO_DELETE_MEDIA_DURATION", "Tempo para excluir mídias (segundos)", "Recebimento de mídias", "segundos", "Tempo em segundos para exclusão das cópias baixadas."),
        Campo("WHATSAPP_MAX_DOWNLOAD_SIZE", "Tamanho máximo de download (MB)", "Limite geral de download", "mb", "Limite geral ao baixar uma mídia."),
        Campo("WHATSAPP_MAX_IMAGE_SIZE", "Tamanho máximo de imagem (MB)", "Envio de mídias", "mb", "Maior tamanho aceito para imagens."),
        Campo("WHATSAPP_MAX_FILE_SIZE", "Tamanho máximo de arquivo (MB)", "Envio de mídias", "mb", "Maior tamanho aceito para documentos."),
        Campo("WHATSAPP_MAX_VIDEO_SIZE", "Tamanho máximo de vídeo (MB)", "Envio de mídias", "mb", "Maior tamanho aceito para vídeos."),
        // 10/12, 14:07: "quero ter a opcao de ativar ou desativar, manter esse padrao".
        // ligado e' o que ja acontecia; pelo_aplicativo manda o mesmo JSON que a tela
        // RECEBIMENTOS mostra (com dados e variaveis), desligado nao manda nada.
        Campo("WCA_REDIRECIONAMENTO_MODO", "Redirecionar para outra porta", "Redirecionamento do webhook", "opcoes",
            "Desligado não envia nada. Como a API é o comportamento de sempre: o núcleo da API manda o aviso cru. Pelo aplicativo manda exatamente o registro que aparece em RECEBIMENTOS, com variáveis e tudo.",
            "ligado:Como a API|pelo_aplicativo:Pelo aplicativo (igual a RECEBIMENTOS)|desligado:Desligado (padrao)"),
        Campo("WCA_REDIRECIONAMENTO_PORTA", "Porta do redirecionamento", "Redirecionamento do webhook", "porta", "Porta do aparelho que recebe o redirecionamento (o Tasker escuta em 3129). O endereço é sempre 127.0.0.1."),
        Campo("WCA_REDIRECIONAMENTO_CAMINHO", "Caminho do redirecionamento", "Redirecionamento do webhook", "caminho", "Caminho usado no redirecionamento, como /Tasker. Vazio remove o redirecionamento."),
        Campo("WHATSAPP_WEBHOOK_DELAY_MS", "Atraso do webhook (milissegundos)", "Webhook", "delay", "Intervalo antes do envio; pode ficar vazio."),
        Campo("WHATSAPP_WEBHOOK_MAX_ATTEMPTS", "Tentativas de envio do webhook", "Webhook", "inteiro", "Quantidade de tentativas, no mínimo 1."),
        Campo("WHATSAPP_WEBHOOK_INCLUDE_OUTGOING", "Incluir mensagens enviadas", "Webhook", "booleano", "Inclui mensagens enviadas por você."),
        Campo("WHATSAPP_WEBHOOK_EVENTS", "Eventos enviados ao webhook", "Webhook", "eventos", "Escolha os tipos de evento. As opções desconhecidas que já existem serão preservadas.", "message:Mensagens|message.edited:Mensagens editadas|message.poll_vote:Votos em enquetes|message.reaction:Reações às mensagens|message.revoked:Mensagens apagadas para todos|message.deleted:Mensagens excluídas|message.ack:Confirmações de entrega e leitura|status.response:Respostas de status|chat_presence:Digitando ou gravando áudio|call.offer:Chamadas recebidas|call.terminate:Chamadas encerradas|group.joined:Entrada em grupos|group.participants:Alterações de participantes|label.association:Aplicação de etiquetas|label.edit:Alterações de etiquetas|newsletter.joined:Entrada em canais|newsletter.left:Saída de canais|newsletter.message:Publicações de canais|newsletter.mute:Silenciamento de canais"),
        Campo("WHATSAPP_WEBHOOK_ACK_READ", "Leitura pelo destinatário", "Confirmações de entrega e leitura", "booleano", "Envia confirmações de leitura pelo destinatário."),
        Campo("WHATSAPP_WEBHOOK_ACK_READ_SELF", "Leitura por mim", "Confirmações de entrega e leitura", "booleano", "Envia confirmações de leitura feitas por você."),
        Campo("WHATSAPP_ACCOUNT_VALIDATION", "Validar conta do WhatsApp", "Conta e presença", "booleano", "Valida a conta antes das operações."),
        Campo("WHATSAPP_PRESENCE_ON_CONNECT", "Presença ao conectar", "Conta e presença", "opcoes", "Presença enviada ao conectar.", "available:ONLINE|unavailable:OFFLINE|none:NÃO ENVIAR"),
        Campo("WHATSAPP_PRESENCE_PULSE_ENABLED", "Manter presença atualizada", "Conta e presença", "booleano", "Atualiza a presença periodicamente."),
        Campo("WHATSAPP_PRESENCE_PULSE_INTERVAL", "Intervalo de atualização", "Conta e presença", "opcoes", "Intervalo entre atualizações de presença.", "30m:30m|1h:1h|6h:6h|12h:12h|24h:24h|48h:48h"),
        Campo("WHATSAPP_PRESENCE_PULSE_DURATION", "Duração da presença", "Conta e presença", "opcoes", "Tempo de duração da presença.", "1m:1m|5m:5m|15m:15m|30m:30m|1h:1h")
    )
    private val handler = Handler(Looper.getMainLooper())
    private fun ui(block: () -> Unit) = handler.post { if (!activity.isFinishing && !activity.isDestroyed) block() }
    private fun values(text: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        text.lineSequence().forEach { line ->
            val m = Regex("^\\s*([A-Z][A-Z0-9_]*)\\s*=\\s*(.*)$").find(line) ?: return@forEach
            out[m.groupValues[1]] = m.groupValues[2].trim().removeSurrounding("\"")
        }
        return out
    }
    fun abrir() {
        worker.execute {
            val file = File(Preparacao.raiz(activity.applicationContext), "wca-runtime/.env")
            // 16/12: o .env criado pelo padrao antigo traz WCA_REDIRECIONAMENTO_MODO
            // repetida e todo salvamento morria em "Chave duplicada". Repara ANTES de
            // mostrar: a pessoa ve o valor real e o salvar volta a funcionar.
            runCatching { ApiLocal.repararDuplicidades(file) }
            val original = runCatching { check(file.isFile && file.length() in 1..262144); file.readText() }.getOrNull()
            ui {
                if (original == null) {
                    DialogoWca.Builder(activity).setTitle("Configurações da API").setMessage("Não foi possível ler a configuração. Instale e inicie a API primeiro.").setPositiveButton("FECHAR", null).show()
                    return@ui
                }
                mostrar(file, original)
            }
        }
    }
    private fun mostrar(file: File, original: String) {
        val state = values(original).toMutableMap()
        // Chaves novas (porta/redirecionamento) podem nao existir num .env antigo:
        // aparecem com o padrao em vez de vazio, e salvar grava a linha.
        if (state["APP_PORT"].isNullOrBlank()) state["APP_PORT"] = ApiLocal.portaValida(state["APP_PORT"])?.toString() ?: ApiLocal.PORTA_PADRAO.toString()
        if (state["WCA_REDIRECIONAMENTO_PORTA"].isNullOrBlank()) state["WCA_REDIRECIONAMENTO_PORTA"] = "3129"
        if (state["WCA_REDIRECIONAMENTO_CAMINHO"].isNullOrBlank()) state["WCA_REDIRECIONAMENTO_CAMINHO"] = "/Tasker"
        if (state["WCA_REDIRECIONAMENTO_MODO"].isNullOrBlank()) state["WCA_REDIRECIONAMENTO_MODO"] = ApiLocal.MODO_DESLIGADO
        val definition = JSONArray()
        fields.forEach { f ->
            val raw = state[f.key].orEmpty()
            val display = if (f.tipo == "mb" && raw.toLongOrNull() != null) java.math.BigDecimal(raw).divide(java.math.BigDecimal(1000000)).stripTrailingZeros().toPlainString() else raw
            // A janela e' HTML: os rotulos precisam chegar ja' no idioma escolhido
            // (titulo do campo, grupo, ajuda e as opcoes escritas em portugues).
            val opcoes = f.opcoes.split('|').joinToString("|") { opcao ->
                val valor = opcao.substringBefore(':')
                val rotulo = opcao.substringAfter(':', valor)
                if (opcao.contains(':')) valor + ":" + IdiomaWca.t(activity, rotulo) else IdiomaWca.t(activity, valor)
            }
            val campo = JSONObject().put("key", f.key).put("title", IdiomaWca.t(activity, f.titulo))
                .put("group", IdiomaWca.t(activity, f.grupo)).put("type", f.tipo)
                .put("help", IdiomaWca.t(activity, f.ajuda)).put("options", opcoes).put("value", display)
            definition.put(campo)
        }
        val config = JSONObject().put("fields", definition)
        // 16/12: o usuario viu 3000 no campo com a API rodando na 3001 e perguntou
        // se era normal. O campo e' a porta CONFIGURADA (a que o app tenta primeiro);
        // aqui aparece a que esta' valendo nesta execucao, quando houve troca.
        val trocada = ApiLocal.trocaDePorta()
        if (trocada != null) config.put("notaPorta",
            IdiomaWca.t(activity, "Porta em uso nesta execução:") + " ${trocada.second} — " +
            IdiomaWca.t(activity, "A porta do campo é a que o aplicativo tenta primeiro; a configurada estava ocupada por outra execução."))
        val encoded = Base64.encodeToString(config.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val html = activity.assets.open("configuracoes-api.html").bufferedReader().use { it.readText() }.replace("__DADOS_INICIAIS__", encoded)
        val web = WebView(activity)
        val salvando = java.util.concurrent.atomic.AtomicBoolean(false)
        val dialog = object : DialogoAnimado(activity) { override fun aoFechar() { web.removeJavascriptInterface("ConfigBridge"); web.destroy() } }
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true; web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; WebViewEscala.dialogo(web); web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?) = true }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() { if (!salvando.get()) ui { if (!salvando.get()) dialog.dismiss() } }
            @JavascriptInterface fun salvar(json: String, restartNow: Boolean) {
                if (json.length > 32768 || !salvando.compareAndSet(false, true)) return
                worker.execute {
                    val result = runCatching {
                        val changes = JSONObject(json); val allowed = fields.associateBy { it.key }; val edits = linkedMapOf<String, String>()
                        val keys = changes.keys()
                        while (keys.hasNext()) {
                            val key = keys.next(); val f = allowed[key] ?: error("Campo não permitido."); val value = changes.getString(key).trim()
                            require(!value.contains('\n') && !value.contains('\r') && value.length <= 4096) { "Valor inválido: ${f.titulo}." }
                            val normalized = when (f.tipo) {
                                "booleano" -> { require(value in listOf("true", "false")); value }
                                "opcoes" -> { require(f.opcoes.split('|').any { it.substringBefore(':') == value }); value }
                                "eventos" -> {
                                    val old = values(original)[key].orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
                                    val known = f.opcoes.split('|').map { it.substringBefore(':') }.toSet()
                                    val selected = value.split(',').map { it.trim() }.filter { it.isNotBlank() }
                                    require(selected.distinct().size == selected.size && selected.all { it in known || it in old }) { "Lista de eventos inválida." }
                                    selected.joinToString(",")
                                }
                                "mb" -> {
                                    val num = value.toBigDecimalOrNull() ?: error("Informe um valor válido para ${f.titulo}.")
                                    require(num > java.math.BigDecimal.ZERO && num <= java.math.BigDecimal("2147483")) { "Valor fora do limite: ${f.titulo}." }
                                    num.multiply(java.math.BigDecimal(1000000)).toBigIntegerExact().toString()
                                }
                                "inteiro", "segundos" -> { val n = value.toLongOrNull() ?: error("Informe um número válido para ${f.titulo}."); require(n in 1..2147483647); n.toString() }
                                "delay" -> { require(value.isEmpty() || (value.toLongOrNull() ?: -1) in 0..2147483647); value }
                                "porta" -> {
                                    // A porta fica neste aparelho; abaixo de 1024 o Android
                                    // nao deixa um aplicativo comum escutar.
                                    val n = value.toIntOrNull() ?: error(IdiomaWca.t(activity, "Informe uma porta válida para") + " ${f.titulo}.")
                                    require(n in 1024..65535) { IdiomaWca.t(activity, "Porta fora da faixa de 1024 a 65535:") + " ${f.titulo}." }
                                    n.toString()
                                }
                                "caminho" -> {
                                    // Vazio desliga o redirecionamento; com valor, e' um caminho
                                    // simples (sem esquema, sem host, sem espacos).
                                    if (value.isEmpty()) "" else {
                                        require(value.startsWith("/") && value.length <= 200 &&
                                            !value.startsWith("//") && !value.contains('?') &&
                                            !value.contains('#') && !value.contains(' ') &&
                                            !value.contains('\t')) { IdiomaWca.t(activity, "Use um caminho como /Tasker:") + " ${f.titulo}." }
                                        value
                                    }
                                }
                                else -> { require(!value.contains('"') && !value.contains('\\')); "\"$value\"" }
                            }
                            edits[key] = normalized
                            if (key == "WHATSAPP_AUTO_DOWNLOAD_MEDIA") edits["AUTO_DELETE_MEDIA"] = normalized
                        }
                        if (edits["WHATSAPP_AUTO_REJECT_CALL"] == "true" && values(original)["WHATSAPP_AUTO_ANSWER_CALL"] == "true") error("Desative o atendimento automático antes de ativar a recusa.")
                        val prior = values(original)
                        fun current(key: String) = edits[key] ?: prior[key].orEmpty()
                        val ackChanged = edits["WHATSAPP_WEBHOOK_ACK_READ"] == "true" || edits["WHATSAPP_WEBHOOK_ACK_READ_SELF"] == "true"
                        val events = current("WHATSAPP_WEBHOOK_EVENTS").split(',').map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
                        if (ackChanged && "message.ack" !in events) { events.add("message.ack"); edits["WHATSAPP_WEBHOOK_EVENTS"] = events.joinToString(","); edits["WHATSAPP_WEBHOOK_ACK_DELIVERED"] = "true" }
                        if (edits.containsKey("WHATSAPP_WEBHOOK_EVENTS") && "message.ack" in events) edits["WHATSAPP_WEBHOOK_ACK_DELIVERED"] = "true"
                        if (edits.containsKey("WHATSAPP_WEBHOOK_EVENTS") && "message.ack" !in events) {
                            edits["WHATSAPP_WEBHOOK_ACK_DELIVERED"] = "false"; edits["WHATSAPP_WEBHOOK_ACK_READ"] = "false"; edits["WHATSAPP_WEBHOOK_ACK_READ_SELF"] = "false"
                        }
                        if ("chat_presence" in events && (current("WHATSAPP_PRESENCE_ON_CONNECT") != "available" || current("WHATSAPP_PRESENCE_PULSE_ENABLED") == "true"))
                            error("Para receber digitação e gravação, use presença ONLINE e desative manter presença atualizada.")
                        check(file.isFile && file.readText() == original) { "A configuração mudou enquanto estava aberta. Reabra e tente novamente." }
                        var text = original
                        edits.forEach { (key, value) ->
                            val pattern = Regex("(?m)^[ \\t]*" + Regex.escape(key) + "[ \\t]*=.*$")
                            val matches = pattern.findAll(text).count()
                            require(matches <= 1) {
                                // 16/12: "Chave duplicada: WCA_REDIRECIONAMENTO_MODO" nao dizia
                                // nada a quem usa. A mensagem nomeia o campo da tela E a chave.
                                val titulo = fields.firstOrNull { it.key == key }?.titulo ?: key
                                IdiomaWca.t(activity, "Nada foi salvo: a configuração") + " “" +
                                    IdiomaWca.t(activity, titulo) + "” ($key) " +
                                    IdiomaWca.t(activity, "está com a linha repetida no arquivo .env. O aplicativo corrige a repetição sozinho; reabra esta janela e salve de novo.")
                            }
                            text = if (matches == 1) pattern.replace(text) { "$key=$value" } else text.trimEnd() + "\n$key=$value\n"
                        }
                        val atomic = AtomicFile(file); val out = atomic.startWrite()
                        try { out.write(text.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }
                        check(file.readText() == text) { "Não foi possível confirmar a gravação." }
                        // A porta efetiva passa a ser a do .env assim que o arquivo e'
                        // gravado: sem isso o reinicio perguntaria a porta errada
                        // (a antiga) e a API nao voltaria.
                        ApiLocal.portaValida(edits["APP_PORT"] ?: values(file.readText())["APP_PORT"])
                            ?.let { ApiLocal.definirPorta(it) }
                        if (restartNow) {
                            // 17/12 18:50, pedido do usuario: sem o popup
                            // "Preparando reinicio...". Fecha esta janela e o reinicio
                            // corre com o progresso visivel no cartao animado da tela
                            // inicial ("Reiniciando" enquanto o processo nao termina).
                            ui { if (dialog.isShowing) dialog.dismiss() }
                            restart { }
                        } else "Configurações salvas. Reinicie a API para aplicá-las."
                    }
                    salvando.set(false)
                    ui {
                        if (!dialog.isShowing) return@ui
                        dialog.setCancelable(true)
                        if (result.isSuccess) { dialog.dismiss(); DialogoWca.Builder(activity).setTitle("Configurações da API").setMessage(result.getOrThrow()).setPositiveButton("FECHAR", null).show() }
                        else {
                            val msg = JSONObject.quote(result.exceptionOrNull()?.message ?: "Não foi possível salvar.")
                            web.evaluateJavascript("window.erroSalvar($msg)", null)
                        }
                    }
                }
            }
            @JavascriptInterface fun selecionarVideo() {
                ui {
                    val host = activity as? MainActivity ?: return@ui
                    host.escolherVideoPostal { uri ->
                        if (uri == null) { if (dialog.isShowing) web.evaluateJavascript("videoEscolhido(null,${JSONObject.quote("Seleção de vídeo cancelada.")})", null); return@escolherVideoPostal }
                        worker.execute {
                            val result = runCatching {
                                val dir = File(activity.filesDir, "audio-call"); check(dir.isDirectory || dir.mkdirs())
                                val nome = runCatching {
                                    activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                        if (c.moveToFirst()) c.getString(0) ?: "" else ""
                                    } ?: ""
                                }.getOrDefault("").ifBlank { uri.lastPathSegment ?: "" }.trim().take(120)
                                val ext = nome.substringAfterLast('.', "").lowercase()
                                require(ext in listOf("mp4", "mkv", "webm", "mov", "avi", "m4v")) { "Formato de vídeo não suportado." }
                                val seguro = nome.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").ifBlank { "video.mp4" }
                                val tmp = File.createTempFile(".video-", ".tmp", dir)
                                try {
                                    activity.contentResolver.openInputStream(uri).use { input ->
                                        checkNotNull(input) { "Não foi possível abrir o vídeo." }
                                        tmp.outputStream().use { out ->
                                            val buf = ByteArray(65536); var total = 0L
                                            while (true) { val n = input.read(buf); if (n < 0) break; total += n; require(total <= 100_000_000) { "O vídeo excede 100 MB." }; out.write(buf, 0, n) }
                                            require(total > 0) { "O vídeo está vazio." }
                                        }
                                    }
                                    val alvo = File(dir, seguro)
                                    check(tmp.renameTo(alvo) || run { tmp.copyTo(alvo, overwrite = true); tmp.delete(); true }) { "Não foi possível guardar o vídeo." }
                                    alvo.absolutePath to nome
                                } finally { tmp.delete() }
                            }
                            ui {
                                if (dialog.isShowing) result.onSuccess { (caminho, nome) ->
                                    web.evaluateJavascript("videoEscolhido(${JSONObject.quote(caminho)},${JSONObject.quote(nome)})", null)
                                }.onFailure { web.evaluateJavascript("videoEscolhido(null,${JSONObject.quote(it.message ?: "Erro ao selecionar o vídeo.")})", null) }
                            }
                        }
                    }
                }
            }
        }, "ConfigBridge")
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener { TamanhoPainel.aplicar(activity, dialog.window) }
        web.loadDataWithBaseURL("https://configuracao.wca.invalid/", MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null); dialog.show()
    }
}
