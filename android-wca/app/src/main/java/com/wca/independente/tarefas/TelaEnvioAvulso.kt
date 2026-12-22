package com.wca.independente.tarefas

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.JsResult
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wca.independente.ApiLocal
import com.wca.independente.AvatarCache
import com.wca.independente.RegistroDispositivos
import com.wca.independente.DialogoWca
import com.wca.independente.IdiomaWca
import com.wca.independente.TituloConfirmacao
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ExecutorService
import com.wca.independente.WebViewEscala

/**
 * Aba de tarefas avulsas: monta a ação, escolhe os destinatários e envia na hora.
 * Nada é gravado em perfis e nada fica salvo ao fechar — o rascunho vive só na tela.
 * A WebView é a mesma do editor (sem rede, sem arquivos); o envio passa pelo Android.
 */
class TelaEnvioAvulso(private val activity: Activity, parent: ViewGroup, private val worker: ExecutorService,
                      private val choose: (String, (List<Uri>) -> Unit) -> Unit,
                      private val localizacao: (String, (Boolean) -> Unit) -> Unit,
                      private val agenda: (((Boolean) -> Unit) -> Unit)? = null) {
    private val main=Handler(Looper.getMainLooper())
    private val web=WebView(activity)
    private val query=java.util.concurrent.Executors.newFixedThreadPool(2)
    @Volatile private var encerrada=false
    @Volatile private var vivo=false
    private val atualizacao=object: Runnable {
        override fun run() {
            if(encerrada||!vivo)return
            js("if(window.AvulsoBridge)window.AvulsoBridge.loadAccount()")
            main.postDelayed(this,5000)
        }
    }
    @Volatile private var enviando=false
    private var confirmacao: android.app.Dialog?=null
    private var resultadoConfirmacao: JsResult?=null
    private fun js(code: String) { main.post { if (!encerrada && !activity.isDestroyed && !activity.isFinishing) web.evaluateJavascript(code,null) } }

    /**
     * Igual a [js], mas guarda a chamada em [AlmoxarifadoProgresso] para a janela
     * reabrir no ponto em que parou (fechar a aba destruia a WebView e tudo sumia).
     */
    private fun jsProgresso(code: String) { AlmoxarifadoProgresso.save(code); js(code) }
    private fun erro(t: Throwable) = IdiomaWca.t(activity, textoErro(t))

    private val bridge = object {
        /**
         * As variáveis que a pessoa criou, com o texto dela (1.1.95).
         *
         * Lidas no fio da ponte, sem worker: é o SharedPreferences do aplicativo (alguns
         * kilobytes) e a janela só pergunta quando alguém toca em VARIÁVEIS { } -- não está no
         * caminho de cada aviso. O editor (FluxosBridge) e a aba ENVIOS (AvulsoBridge) chamam
         * do mesmo jeito, porque a lista é do aparelho, não do perfil.
         */
        @JavascriptInterface fun variaveisProprias(): String =
            runCatching { VariaveisDoAparelho.json(activity.applicationContext) }.getOrDefault("{\"variaveis\":[]}")
        /**
         * Grava a lista inteira que a tela manda. '' = guardado; qualquer outra coisa é a frase
         * que a janela mostra no aviso, e nada foi escrito.
         *
         * commit(), não apply(): a tela prometeu "guardado no aparelho" antes de devolver o
         * controle a quem digitou. É um toque, não uma tecla.
         */
        @JavascriptInterface fun gravarVariaveisProprias(bruto: String): String {
            val resultado = runCatching { VariaveisDoAparelho.save(activity.applicationContext, bruto) }
            val treta = if (resultado.isSuccess) resultado.getOrNull() else "Não foi possível guardar as variáveis."
            return treta?.let { IdiomaWca.t(activity, it) } ?: ""
        }
        @JavascriptInterface fun loadAccount() {
            query.execute {
                runCatching {
                    val result=ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext,"GET","/devices"))
                    val items=CatalogoTarefas.contas(result)
                    // Mesma apresentacao do editor de perfis: principal marcada e foto quando houver.
                    val main=RegistroDispositivos.principalNaApi(activity.applicationContext,result)?.optString("id").orEmpty()
                    for (i in 0 until items.length()) {
                        val item=items.getJSONObject(i)
                        item.put("main",item.optString("dispositivo")==main && main.isNotEmpty())
                        val bitmap=AvatarCache.ler(activity.applicationContext,item.optString("account"))
                        if (bitmap!=null) {
                            val out=java.io.ByteArrayOutputStream();bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,65,out)
                            if(out.size()<=300_000)item.put("avatar","data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP))
                        }
                    }
                    items.toString()
                }.onSuccess { js("loadAccount(${JSONObject.quote(it)})") }
                    .onFailure { js("errorAccount()") }
            }
        }
        @JavascriptInterface fun searchCatalog(dispositivo: String, type: String, requisicao: Int) {
            // WebView entrega todo argumento como texto: "7" em vez de 7. Sem normalizar,
            // o eco do id nao casa com o pedido no JS e a lista fica carregando para sempre.
            // O WebView pode entregar "7" ou "7.0"; as duas formas viram 7.
            val req=requisicao.toString().trim().toDoubleOrNull()?.toInt() ?: 0
            if (dispositivo.isBlank() || dispositivo.length>150 || type !in setOf("contacts","groups") || encerrada) return
            query.execute {
                runCatching {
                    val rota=if(type=="contacts") "/user/my/contacts?filter=chatted" else "/user/my/groups"
                    CatalogoTarefas.interpretar(ApiLocal.requisicao(activity.applicationContext,"GET",rota,dispositivo),type).toString()
                // Mesma assinatura da ponte do editor: (id, tipo, json, erro).
                }.onSuccess { js("catalogReceived($req,${JSONObject.quote(type)},${JSONObject.quote(it)},'')") }
                    .onFailure { js("catalogReceived($req,${JSONObject.quote(type)},'[]',${JSONObject.quote(erro(it))})") }
            }
        }
        /** Miniatura da galeria: mesma logica do editor (imagem ou quadro do video). */
        /** Imagem da previa em tela cheia (ate 1080px); ver TelaTarefas.previa. */
        @JavascriptInterface fun preview(token: String) {
            if (!token.matches(Regex("[a-f0-9]{32}")) || encerrada) return
            query.execute {
                runCatching {
                    val file=ArmazenamentoFluxos.arquivoMidia(activity.applicationContext,token)
                    val limite=1080
                    val quadro=runCatching {
                        val bounds=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath,bounds)
                        require(bounds.outWidth>0 && bounds.outHeight>0) { "A imagem não tem dimensões válidas." }
                        var sample=1;while(bounds.outWidth/sample>limite*2 || bounds.outHeight/sample>limite*2) sample*=2
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath,android.graphics.BitmapFactory.Options().apply { inSampleSize=sample }) ?: error("Imagem inválida")
                    }.getOrElse {
                        val retriever=android.media.MediaMetadataRetriever()
                        try { retriever.setDataSource(file.absolutePath);retriever.getFrameAtTime(0) ?: error("Vídeo inválido") } finally { runCatching { retriever.release() } }
                    }
                    val escala=if(quadro.width>limite || quadro.height>limite) { val f=limite.toFloat()/Math.max(quadro.width,quadro.height);android.graphics.Bitmap.createScaledBitmap(quadro,(quadro.width*f).toInt().coerceAtLeast(1),(quadro.height*f).toInt().coerceAtLeast(1),true).also { if(it!==quadro) quadro.recycle() } } else quadro
                    val output=java.io.ByteArrayOutputStream();escala.compress(android.graphics.Bitmap.CompressFormat.JPEG,88,output);escala.recycle()
                    android.util.Base64.encodeToString(output.toByteArray(),android.util.Base64.NO_WRAP)
                }.onSuccess { js("previewRecebida(${JSONObject.quote(token)},${JSONObject.quote(it)})") }
            }
        }
        @JavascriptInterface fun miniatura(token: String) {
            if (!token.matches(Regex("[a-f0-9]{32}")) || encerrada) return
            query.execute {
                runCatching {
                    val file=ArmazenamentoFluxos.arquivoMidia(activity.applicationContext,token)
                    val quadro=runCatching {
                        val bounds=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath,bounds)
                        require(bounds.outWidth>0 && bounds.outHeight>0) { "A imagem não tem dimensões válidas." }
                        var sample=1;while(bounds.outWidth/sample>240 || bounds.outHeight/sample>240) sample*=2
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath,android.graphics.BitmapFactory.Options().apply { inSampleSize=sample }) ?: error("Imagem inválida")
                    }.getOrElse {
                        val retriever=android.media.MediaMetadataRetriever()
                        try { retriever.setDataSource(file.absolutePath);retriever.getFrameAtTime(0) ?: error("Vídeo inválido") } finally { runCatching { retriever.release() } }
                    }
                    val escala=if(quadro.width>240 || quadro.height>240) { val f=240f/Math.max(quadro.width,quadro.height);android.graphics.Bitmap.createScaledBitmap(quadro,(quadro.width*f).toInt().coerceAtLeast(1),(quadro.height*f).toInt().coerceAtLeast(1),true).also { if(it!==quadro) quadro.recycle() } } else quadro
                    val output=java.io.ByteArrayOutputStream();escala.compress(android.graphics.Bitmap.CompressFormat.JPEG,65,output);escala.recycle()
                    android.util.Base64.encodeToString(output.toByteArray(),android.util.Base64.NO_WRAP)
                }.onSuccess { js("miniaturaRecebida(${JSONObject.quote(token)},${JSONObject.quote(it)})") }
            }
        }
        /**
         * Foto ATUAL de um grupo (GET /user/avatar?phone=<jid>).
         *
         * A tela pede ao escolher o grupo na tarefa "Alterar avatar": sem isso o
         * usuario trocava a foto sem ver a que estava la. A imagem e baixada aqui
         * (o WebView nao alcanca 127.0.0.1) e volta como data: URL pequena, igual a
         * miniatura da galeria. Sem foto, devolve vazio -- a tela mostra o circulo
         * com "?".
         */
        @JavascriptInterface fun groupAvatar(dispositivo: String, group: String) {
            if (encerrada || dispositivo.isBlank()) return
            if (!group.endsWith("@g.us") || !group.substringBefore('@').matches(Regex("[0-9]{5,20}(-[0-9]{1,20})?"))) return
            query.execute {
                val photo=runCatching {
                    val r=ApiLocal.requisicao(activity.applicationContext,"GET",
                        "/user/avatar?phone=$group&is_preview=false&is_community=false",dispositivo,null)
                    if (r.optString("code")!="SUCCESS") ""
                    else r.optJSONObject("results")?.optString("url").orEmpty()
                }.getOrDefault("")
                var base64=""
                if (photo.startsWith("http")) {
                    val id=ArquivosConsulta.newId()
                    val local=runCatching { ArquivosConsulta.save(activity.applicationContext,id,photo) }.getOrDefault("")
                    val bytes=if (local.isBlank()) null else ArquivosConsulta.bytes(activity.applicationContext,id)
                    if (bytes!=null && bytes.isNotEmpty()) base64=runCatching {
                        val quadro=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: error("Imagem inválida")
                        val escala=if(quadro.width>320 || quadro.height>320) {
                            val f=320f/Math.max(quadro.width,quadro.height)
                            android.graphics.Bitmap.createScaledBitmap(quadro,(quadro.width*f).toInt().coerceAtLeast(1),(quadro.height*f).toInt().coerceAtLeast(1),true).also { if(it!==quadro) quadro.recycle() }
                        } else quadro
                        val out=java.io.ByteArrayOutputStream()
                        escala.compress(android.graphics.Bitmap.CompressFormat.JPEG,72,out)
                        escala.recycle()
                        if(out.size()>300_000) "" else android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP)
                    }.getOrDefault("")
                    if (local.isNotBlank()) runCatching { ArquivosConsulta.limparUm(activity.applicationContext,id) }
                }
                js("avatarGroupReceived(${JSONObject.quote(group)},${JSONObject.quote(base64)})")
            }
        }
        /**
         * Miniatura de uma imagem JA escolhida na tarefa de foto do grupo.
         *
         * A galeria devolve so o token; a tela ficava com "1 / 1" sem mostrar a
         * imagem (e, ao trocar de novo, parecia que a foto nao mudava). Aqui a
         * imagem e reduzida e volta no MESMO retorno da foto do grupo, com um
         * terceiro argumento, para cair no quadro certo.
         */
        @JavascriptInterface fun miniaturaGroup(group: String, token: String) {
            if (encerrada || !token.matches(Regex("[a-f0-9]{32}"))) return
            query.execute {
                val base64=runCatching {
                    val file=ArmazenamentoFluxos.arquivoMidia(activity.applicationContext,token)
                    val quadro=android.graphics.BitmapFactory.decodeFile(file.absolutePath) ?: error("Imagem inválida")
                    val escala=if(quadro.width>320 || quadro.height>320) {
                        val f=320f/Math.max(quadro.width,quadro.height)
                        android.graphics.Bitmap.createScaledBitmap(quadro,(quadro.width*f).toInt().coerceAtLeast(1),(quadro.height*f).toInt().coerceAtLeast(1),true).also { if(it!==quadro) quadro.recycle() }
                    } else quadro
                    val out=java.io.ByteArrayOutputStream()
                    escala.compress(android.graphics.Bitmap.CompressFormat.JPEG,72,out)
                    escala.recycle()
                    if(out.size()>300_000) "" else android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP)
                }.getOrDefault("")
                js("avatarGroupReceived(${JSONObject.quote(group)},'',${JSONObject.quote(base64)})")
            }
        }
        @JavascriptInterface fun chooseMedia(type: String) {
            val mime=when(type){"IMAGEM"->"image";"AUDIO"->"audio";"VIDEO"->"video";"DOCUMENTO"->"document";else->return}
            main.post {
                if (!encerrada && !activity.isDestroyed) choose(mime) { uris ->
                    if (uris.isEmpty()) js("mediaRecebidas('[]',${JSONObject.quote("Nenhuma mídia selecionada.")})")
                    else worker.execute {
                        val resultado=JSONArray();var erros=if(uris.size>30) 1 else 0
                        for(uri in uris.take(30)) runCatching { ArmazenamentoFluxos.importar(activity.applicationContext,uri,mime) }
                            .onSuccess { resultado.put(it) }.onFailure { erros++ }
                        val msg=if(erros>0) "Algumas mídias não foram importadas. Confira o formato e o tamanho." else ""
                        js("mediaRecebidas(${JSONObject.quote(resultado.toString())},${JSONObject.quote(msg)})")
                        // Se nada entrou, o usuario precisa saber o motivo em vez de ver "nenhum selecionado".
                        if(resultado.length()==0) js("warning(${JSONObject.quote(msg.ifBlank { "Nenhum file pôde ser importado." })})")
                    }
                }
            }
        }
        /**
         * Grava a foto da consulta em Download. Usa os bytes que o app ja baixou
         * (local_id); sem eles, baixa de novo pela URL da API. Devolve o nome do
         * arquivo para a tela confirmar, ou vazio quando falhou.
         */
        @JavascriptInterface fun saveAvatar(numero: String, localId: String, url: String): String {
            val ctx = activity.applicationContext
            val file = localId.takeIf { it.matches(Regex("[a-f0-9]{8,64}")) } ?: ""
            val bytes = ArquivosConsulta.bytes(ctx, file)
                // Sem o arquivo guardado (consulta anterior ao cache), tenta a URL da foto.
                ?: if (url.startsWith("http")) ArquivosConsulta.guardarNovamente(ctx, url) else null
            if (bytes == null || bytes.isEmpty()) return ""
            return ArquivosConsulta.salvarEmDownload(ctx, numero, bytes)
        }
        /** Agenda (029/030): a tela mostra o botao e o pedido acontece na MainActivity. */
        /** Mesma paleta (roda) das Configurações, para a tarefa FLASH. */
        @JavascriptInterface fun chooseColor(key: String, current: String) {
            if (encerrada || key.length > 20) return
            main.post {
                if (encerrada || activity.isFinishing || activity.isDestroyed) return@post
                val label = when (key) { "cor" -> "Cor do título e da borda"; "text" -> "Cor do texto"; else -> "Cor do fundo" }
                com.wca.independente.ConfiguracoesApp.paleta(activity, label, current) { hex ->
                    js("chooseColorReply(${JSONObject.quote(key)},${if (hex == null) "null" else JSONObject.quote(hex)})")
                }
            }
        }
        @JavascriptInterface fun permissaoAgenda(): Boolean = AgendaContatos.permitida(activity.applicationContext)
        @JavascriptInterface fun pedirPermissaoAgenda() {
            main.post {
                if (encerrada || activity.isDestroyed) return@post
                val pedir = agenda
                if (pedir != null) pedir { ok -> js("permissionAgendaReply($ok)") }
                else js("permissionAgendaReply(false)")
            }
        }
        @JavascriptInterface fun permissaoLocalizacao(): Boolean = LocalizacaoDispositivo.permitida(activity.applicationContext)
        @JavascriptInterface fun localizacaoLigada(): Boolean = LocalizacaoDispositivo.ligada(activity.applicationContext)
        @JavascriptInterface fun pedirPermissaoLocalizacao() {
            main.post { if (!encerrada && !activity.isDestroyed) localizacao("pedir") { ok -> js("permissionLocationReply($ok)") } }
        }
        @JavascriptInterface fun openLocationSettings() {
            main.post { if (!encerrada && !activity.isDestroyed) localizacao("configurar") { ok -> js("permissionLocationReply($ok)") } }
        }
        /** Dispara um destinatário por vez; o JS só manda o próximo depois do retorno. */
        @JavascriptInterface fun saveSend(json: String) {
            val body=json.takeIf { it.length <= 400_000 } ?: run {
                js("warning(${JSONObject.quote("Envio grande demais para save.")})"); return
            }
            worker.execute {
                runCatching { ArmazenamentoEnvios.save(activity.applicationContext, body) }
                    .onSuccess { js("savedSend(${JSONObject.quote(it)})") }
                    .onFailure { js("warning(${JSONObject.quote(erro(it))})") }
            }
        }
        @JavascriptInterface fun listSends() {
            worker.execute {
                runCatching { ArmazenamentoEnvios.listar(activity.applicationContext) }
                    .onSuccess { js("savedSend(${JSONObject.quote(it)})") }
                    .onFailure { js("warning(${JSONObject.quote(erro(it))})") }
            }
        }
        @JavascriptInterface fun clearSends() {
            worker.execute {
                runCatching { ArmazenamentoEnvios.limpar(activity.applicationContext) }
                    .onSuccess { js("savedSend(${JSONObject.quote(it)})") }
                    .onFailure { js("warning(${JSONObject.quote(erro(it))})") }
            }
        }
        @JavascriptInterface fun deleteSend(id: String) {
            worker.execute {
                runCatching { ArmazenamentoEnvios.delete(activity.applicationContext, id) }
                    .onSuccess { js("savedSend(${JSONObject.quote(it)})") }
                    .onFailure { js("warning(${JSONObject.quote(erro(it))})") }
            }
        }
        @JavascriptInterface fun enviar(json: String) {
            if (enviando) { js("sendResultado(false,${JSONObject.quote("Já existe um send em andamento.")},0,0)"); return }
            if (json.length > 200_000) { js("sendResultado(false,${JSONObject.quote("Tarefa muito grande.")},0,0)"); return }
            enviando=true
            worker.execute {
                AlmoxarifadoProgresso.limpar()
                var enviados=0; var total=0; val falhas=JSONArray()
                // A lista de acoes vive dentro do runCatching; o painel precisa dos tipos
                // depois, no onSuccess, entao eles saem por aqui.
                var tiposConsulta=""
                val resultado=runCatching<String?> {
                    val pedido=JSONObject(json)
                    val account=pedido.getString("account"); val dispositivo=pedido.getString("dispositivo")
                    val intervalo=pedido.optInt("intervalSeconds",0)
                    // Pausa entre uma tarefa e a proxima (por destinatario). Antes so existia
                    // o intervalo entre destinatarios, e varias tarefas saiam coladas.
                    val pausaTarefas=pedido.optInt("tasksIntervalSeconds",0)
                    require(pausaTarefas in 0..600) { "Intervalo entre tarefas inválido." }
                    // A aba pode ter varias tarefas. Antes vinha so uma ("acao") e as outras
                    // eram ignoradas; agora vem "acoes" e todas rodam, em ordem, por destinatario.
                    val acoesJson = pedido.optJSONArray("actions")
                    val actions = if (acoesJson != null) (0 until acoesJson.length()).map { ExecutorAvulso.lerAcao(acoesJson.getJSONObject(it)) }
                                else listOf(ExecutorAvulso.lerAcao(pedido.getJSONObject("action")))
                    check(actions.isNotEmpty()) { "Adicione pelo menos uma tarefa." }
                    check(actions.size <= 30) { "Tarefas demais." }
                    // Consultas (avatar, grupos) nao tem destinatario: rodam uma vez e o painel
                    // mostra o JSON. Misturar com envio deixaria a lista de destinatarios sem
                    // sentido para elas, entao a lista inteira precisa ser de consulta.
                    val soQuery = actions.all { it.query() }
                    AlmoxarifadoProgresso.start(if (soQuery) "query" else "send")
                    if (soQuery) {
                        ExecutorAvulso.verificarConta(activity.applicationContext, account, dispositivo)
                        val c=ExecutorAvulso.consultar(activity.applicationContext, dispositivo, actions, intervalo,
                            { fase ->
                                // A agenda manda "contato|pos/total|nome|estado": a janela mostra
                                // uma linha por contato em vez de um "Enviando..." parado.
                                val p=fase.split("|")
                                if(p.size>=4 && (p[0]=="contato"||p[0]=="removendo"))
                                    // "${p[1]}" NAO indexa em Kotlin: sai a lista inteira seguida de "[1]".
                                    // Era o texto cru que aparecia na linha do contato. As chaves
                                    // resolvem: ${p[1]} e o texto de cada posicao.
                                    jsProgresso("queryProgresso(1,${JSONObject.quote("${p[1]} · ${p[2]}")},${JSONObject.quote(p[3])})")
                                else jsProgresso("sendFase(0,${JSONObject.quote(fase)},1,${JSONObject.quote("query")})")
                            })
                        total=actions.size; enviados=actions.size-c.falhas.size
                        tiposConsulta=actions.joinToString(",") { it.type.name }
                        for (f in c.falhas) falhas.put(JSONObject().put("label", "Consulta").put("erro", f))
                        return@runCatching c.json
                    }
                    check(!actions.any { it.query() }) { "Consulta não se mistura com tarefas de envio." }
                    // Tarefas que nao vao para uma conversa (publicar status, apagar status)
                    // nao precisam de destinatario: se so houver elas, a lista pode vir vazia
                    // e a volta unica usa o proprio numero da conta.
                    val publica=actions.all { it.noStatus() }
                    val target=pedido.optJSONArray("target") ?: JSONArray()
                    // Sem destinatario (so status) a volta e uma e o alvo e o proprio numero da
                    // conta escolhida. Antes vinha "status@broadcast", que nao e numero nem
                    // grupo: o Destinatario recusava com "Destinatário inválido" e NENHUM
                    // status saia. O ExecutorAvulso troca o chat por status@broadcast sozinho.
                    val numero = account.substringBefore('@').substringBefore(':')
                    check(numero.matches(Regex("[0-9]{5,20}"))) { "Conta sem número para publicar o status." }
                    val empty = ExecucaoTarefas.Destinatario(numero,"Status")
                    val porDestino=if (publica) maxOf(target.length(),1) else target.length()
                    total=porDestino * actions.size
                    check(target.length() in 0..ExecucaoTarefas.MAX_DESTINATARIOS) { "Informe no máximo ${ExecucaoTarefas.MAX_DESTINATARIOS} destinatários." }
                    if (!publica) check(target.length() >= 1) { "Informe de 1 a ${ExecucaoTarefas.MAX_DESTINATARIOS} destinatários." }
                    ExecutorAvulso.verificarConta(activity.applicationContext, account, dispositivo)
                    val quantasVoltas=if (target.length()==0) 1 else target.length()
                    for (i in 0 until quantasVoltas) {
                        if (encerrada) break
                        val d=if (target.length()==0) null else target.getJSONObject(i)
                        val target=if (d==null) empty
                                     else ExecucaoTarefas.Destinatario(d.getString("jid"), d.optString("label",""))
                        val nameText=(if(target.label.isBlank()) target.jid else target.label) as String
                        for ((indice, action) in actions.withIndex()) {
                            if (encerrada) break
                            val key = "$indice|$i"
                            // Diz ao painel qual tarefa e de que tipo esta indo.
                            jsProgresso("sendProgresso($i,$porDestino,${JSONObject.quote(nameText)},${indice + 1},${actions.size},${JSONObject.quote(action.type.name)})")
                            // Uma tarefa com galeria envia TODAS as midias dela.
                            if (indice>0 && pausaTarefas>0) {
                                jsProgresso("sendFase($i,${JSONObject.quote("pausa")},${indice + 1},${JSONObject.quote(key)})")
                                Thread.sleep(pausaTarefas*1000L)
                            }
                            runCatching { ExecutorAvulso.enviarMidias(activity.applicationContext, account, dispositivo, target, action, intervalo,
                                { fase -> jsProgresso("sendFase($i,${JSONObject.quote(fase)},${indice + 1},${JSONObject.quote(key)})") },
                                { pos, quantos ->
                                    jsProgresso("sendOperation(${JSONObject.quote(key)},${indice + 1},${JSONObject.quote(nameText)},$pos,$quantos,${JSONObject.quote(action.type.name)})")
                                }) }
                                .onSuccess {
                                    enviados++
                                    // Uma linha por midia: fecha todas as operacoes desta tarefa.
                                    repeat(action.tokensMidia().size.coerceAtLeast(1)) {
                                        jsProgresso("sendOperationFim(${JSONObject.quote(key)},${indice + 1},${JSONObject.quote(nameText)},1,true,${JSONObject.quote("")})")
                                    }
                                }
                                .onFailure {
                                    val motivo=erro(it)
                                    falhas.put(JSONObject().put("label","Tarefa ${indice + 1} · $nameText").put("erro",motivo))
                                    jsProgresso("sendOperationFim(${JSONObject.quote(key)},${indice + 1},${JSONObject.quote(nameText)},1,false,${JSONObject.quote(motivo)})")
                                }
                        }
                    }
                    null // o bloco do envio nao devolve JSON: so a consulta devolve
                }
                enviando=false
                AlmoxarifadoProgresso.terminar()
                // Consulta nao "envia": o painel recebe as linhas prontas em sendQuery.
                resultado.onSuccess { saidaConsulta ->
                    if (saidaConsulta != null) js("sendQuery(${JSONObject.quote(saidaConsulta)},${JSONObject.quote(falhas.toString())},${JSONObject.quote(tiposConsulta)})")
                    else js("sendResultado(true,'',$enviados,$total,${JSONObject.quote(falhas.toString())})")
                }
                    .onFailure { js("sendResultado(false,${JSONObject.quote(erro(it))},$enviados,$total,${JSONObject.quote(falhas.toString())})") }
            }
        }
    }

    /**
     * Chamado pelo JS ao abrir a aba: devolve o que a janela ja mostrou, para nao
     * recomecar em 0% quando a tela foi fechada e aberta de novo durante o envio.
     */
    @JavascriptInterface fun retomarProgresso() {
        if (AlmoxarifadoProgresso.empty()) return
        js("progressoRetomado(${JSONObject.quote(AlmoxarifadoProgresso.roteiro())})")
    }

    /** Chamado pela MainActivity quando o Android responde o pedido de contatos. */
    fun respostaPermissaoAgenda(ok: Boolean) {
        js("permissionAgendaReply($ok)")
    }

    init {
        web.setBackgroundColor(Color.TRANSPARENT)
        web.setOnTouchListener { v,event ->
            if (event.actionMasked==android.view.MotionEvent.ACTION_DOWN || event.actionMasked==android.view.MotionEvent.ACTION_MOVE)
                v.parent?.requestDisallowInterceptTouchEvent(true)
            else if (event.actionMasked==android.view.MotionEvent.ACTION_UP || event.actionMasked==android.view.MotionEvent.ACTION_CANCEL)
                v.parent?.requestDisallowInterceptTouchEvent(false)
            false
        }
        web.settings.javaScriptEnabled=true; web.settings.allowFileAccess=false; web.settings.allowContentAccess=false
        WebViewEscala.telaCheia(web)
        web.settings.blockNetworkLoads=true; web.settings.domStorageEnabled=false
        web.webChromeClient=object: WebChromeClient() {
            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult): Boolean {
                if (encerrada || confirmacao != null || activity.isFinishing || activity.isDestroyed) { result.cancel(); return true }
                resultadoConfirmacao=result
                val d=android.app.AlertDialog.Builder(activity)
                    .setTitle(IdiomaWca.t(activity,"Confirmação"))
                    .setMessage(message.orEmpty())
                    .setNegativeButton(IdiomaWca.t(activity,"CANCELAR")) { _, _ -> resultadoConfirmacao=null; result.cancel() }
                    .setPositiveButton(IdiomaWca.t(activity,"CONFIRMAR")) { _, _ -> resultadoConfirmacao=null; result.confirm() }
                    .create()
                d.setOnCancelListener { if(resultadoConfirmacao===result) { resultadoConfirmacao=null; result.cancel() } }
                d.setOnDismissListener { confirmacao=null; if(resultadoConfirmacao===result) { resultadoConfirmacao=null; result.cancel() } }
                TituloConfirmacao.apply(d)
                confirmacao=d; d.show(); return true
            }
        }
        web.webViewClient=object: WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?)=true
            // A foto da consulta vem de consulta.wca.invalid/<id>/<arquivo>: o Android
            // baixou da API (loopback) e entrega aqui; a WebView nao tem rede propria.
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? =
                ArquivosConsulta.responder(activity.applicationContext, request)
        }
        web.addJavascriptInterface(bridge,"AvulsoBridge")
        parent.addView(web,ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        val original=activity.assets.open("tarefas-avulsas.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val html=original.replace("<script>","<script>window.wcaAnimacoes=${IdiomaWca.animacoes(activity)};</script><script>")
        web.loadDataWithBaseURL("https://tarefas.wca.invalid/",IdiomaWca.html(activity,html),"text/html","UTF-8",null)
    }
    /**
     * Botao voltar do Android: fecha primeiro o que estiver por cima na pagina
     * (seletor de tarefa, galeria, tarefas salvas). Se nao havia nada aberto,
     * devolve false e a janela de ENVIOS fecha.
     */
    /**
     * Voltar do sistema (gesto ou botao) na aba ENVIOS: fecha primeiro o que esta por
     * cima na pagina e, se nao havia nada aberto, chama [aoFecharJanela].
     *
     * evaluateJavascript entrega a resposta num callback, e o retorno imediato dele
     * nunca serve para decidir. A espera acontece numa thread separada, com a tela
     * livre: o main so recebe a resposta pronta.
     */
    fun back(aoFecharJanela: () -> Unit = {}): Boolean {
        if (encerrada || activity.isDestroyed || activity.isFinishing) return false
        main.post {
            runCatching {
                // A pagina responde o que esta aberto (telas que trocam o #app, como o
                // seletor de contatos, nao aparecem num querySelector feito daqui).
                web.evaluateJavascript("(window.standaloneHasLayer&&window.standaloneHasLayer())?'x':''") { valor ->
                    if (valor != null && valor.contains("x")) js("window.standaloneBack&&window.standaloneBack()")
                    else if (!encerrada && !activity.isDestroyed) aoFecharJanela()
                }
            }.onFailure { runCatching { aoFecharJanela() } }
        }
        return true
    }
    /** Abre a aba: busca agora e segue buscando enquanto ela estiver aberta.
     *  O nucleo pode levar alguns segundos para subir, e antes a tela parava na primeira resposta vazia. */
    fun update() {
        vivo=true
        js("if(window.AvulsoBridge)window.AvulsoBridge.loadAccount()")
        main.removeCallbacks(atualizacao)
        main.postDelayed(atualizacao,5000)
    }
    /** Chamado quando a tela sai de primeiro plano: para o ciclo. */
    fun pausar() { vivo=false; main.removeCallbacks(atualizacao) }
    fun encerrar() { encerrada=true; vivo=false; ArquivosConsulta.limpar(activity.applicationContext); main.removeCallbacks(atualizacao); query.shutdownNow(); resultadoConfirmacao?.cancel();resultadoConfirmacao=null;confirmacao?.dismiss();confirmacao=null; web.removeJavascriptInterface("AvulsoBridge"); (web.parent as? ViewGroup)?.removeView(web); web.destroy() }
}
