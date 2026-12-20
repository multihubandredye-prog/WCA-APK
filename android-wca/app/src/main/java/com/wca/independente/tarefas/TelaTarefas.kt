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
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wca.independente.ApiLocal
import com.wca.independente.RegistroDispositivos
import com.wca.independente.AvatarCache
import com.wca.independente.DialogoWca
import com.wca.independente.IdiomaWca
import com.wca.independente.TituloConfirmacao
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ExecutorService
import com.wca.independente.ConfiguracoesApp
import com.wca.independente.WebViewEscala

/** Editor local. A WebView não tem acesso direto à rede, arquivos ou URIs. */
class TelaTarefas(private val activity: Activity, parent: ViewGroup, private val worker: ExecutorService,
                  private val escolher: (String, (List<Uri>) -> Unit) -> Unit,
                  private val localizacao: (String, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
                  private val editorId: String? = null,
                  private val abrirPerfil: (String) -> Unit = {},
                  private val fecharEditor: (Boolean) -> Unit = {},
                  private val pedirExportacao: ((String, (android.net.Uri?) -> Unit) -> Unit)? = null,
                  private val pedirImportacao: (((android.net.Uri?) -> Unit) -> Unit)? = null) {
    private val main=Handler(Looper.getMainLooper())
    private val web=WebView(activity)
    private val consultas=java.util.concurrent.Executors.newFixedThreadPool(2)
    @Volatile private var encerrada=false
    private var confirmacao: android.app.Dialog?=null
    private var resultadoConfirmacao: JsResult?=null
    private fun js(code: String) { main.post { if (!encerrada && !activity.isDestroyed && !activity.isFinishing) web.evaluateJavascript(code,null) } }
    /** Abre a folha de compartilhar do Android (WhatsApp, Telegram...) com o .json e as midias. */
    private fun compartilhar(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        val enviar = if (uris.size == 1)
            android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("application/json")
                .putExtra(android.content.Intent.EXTRA_STREAM, uris[0])
        else
            android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE)
                .setType("*/*")
                .putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList<android.os.Parcelable>(uris))
        enviar.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { activity.startActivity(android.content.Intent.createChooser(enviar, IdiomaWca.t(activity, "Compartilhar perfis"))) }
    }

    /** Caixa "renomear ou continuar" ANTES de exportar (pedido de 17/12). */
    private fun perguntarNome(apos: (String?) -> Unit) {
        main.post {
            if (encerrada || activity.isFinishing || activity.isDestroyed) { apos(null); return@post }
            val caixa = android.app.AlertDialog.Builder(activity)
                .setTitle(IdiomaWca.t(activity, "Exportar perfis"))
                .setMessage(IdiomaWca.t(activity, "Você quer renomear o arquivo ou continuar com a exportação?"))
                .setNegativeButton(IdiomaWca.t(activity, "CANCELAR")) { _, _ -> apos(null) }
                .setNeutralButton(IdiomaWca.t(activity, "RENOMEAR")) { _, _ -> pedirNome(apos) }
                .setPositiveButton(IdiomaWca.t(activity, "CONTINUAR")) { _, _ -> apos("") }
                .create()
            TituloConfirmacao.aplicar(caixa)
            caixa.setCanceledOnTouchOutside(true)
            runCatching { caixa.show() }
        }
    }
    private fun pedirNome(apos: (String?) -> Unit) {
        val campo = android.widget.EditText(activity)
        campo.setSingleLine(true)
        campo.hint = IdiomaWca.t(activity, "Nome do arquivo:")
        val caixa = android.app.AlertDialog.Builder(activity)
            .setTitle(IdiomaWca.t(activity, "RENOMEAR"))
            .setView(campo)
            .setNegativeButton(IdiomaWca.t(activity, "CANCELAR")) { _, _ -> apos(null) }
            .setPositiveButton(IdiomaWca.t(activity, "CONTINUAR")) { _, _ -> apos(campo.text.toString().trim()) }
            .create()
        TituloConfirmacao.aplicar(caixa)
        caixa.setCanceledOnTouchOutside(true)
        runCatching { caixa.show() }
    }
    /** Nome padrao do arquivo: projeto inteiro, ou o perfil de [apenasId] (nome + id). */
    private fun nomePadraoPara(apenasId: String?): String {
        if (apenasId == null) return TransferenciaFluxos.nomePadrao(true)
        val doc = JSONObject(ArmazenamentoFluxos.listar(activity.applicationContext))
        val arr = doc.optJSONArray("fluxos") ?: org.json.JSONArray()
        for (i in 0 until arr.length()) {
            val f = arr.getJSONObject(i)
            if (f.optString("id") == apenasId) return TransferenciaFluxos.nomePadrao(false, f.optString("nome"), apenasId)
        }
        return TransferenciaFluxos.nomePadrao(false, "", apenasId)
    }
    /** Exporta tudo ([apenasId] = null) ou um perfil so'; a caixa de nome vem antes. */
    private fun exportarUm(apenasId: String?) {
        perguntarNome { escolha ->
            if (escolha == null) {
                js("transferenciaResultado(${JSONObject.quote(IdiomaWca.t(activity, "Exportação cancelada."))})")
                return@perguntarNome
            }
            worker.execute {
                if (encerrada) return@execute
                val nome = if (escolha.isNotBlank()) escolha.removeSuffix(".json") else nomePadraoPara(apenasId)
                val direto = runCatching {
                    val feito = TransferenciaFluxos.exportarParaDownloads(activity.applicationContext, nome, apenasId)
                    if (feito != null) {
                        compartilhar(listOf(feito.arquivo) + feito.midias)
                        "Perfil exportado para Downloads."
                    } else null
                }.getOrNull()
                if (direto != null) { js("transferenciaResultado(${JSONObject.quote(IdiomaWca.t(activity, direto))})"); return@execute }
                main.post {
                    if (encerrada || activity.isFinishing || activity.isDestroyed) return@post
                    val pedir = pedirExportacao ?: { _, cb -> cb(null) }
                    pedir("$nome.json") { destino ->
                        if (destino == null) { js("transferenciaResultado(${JSONObject.quote(IdiomaWca.t(activity, "Exportação cancelada."))})"); return@pedir }
                        worker.execute {
                            val r = runCatching { TransferenciaFluxos.exportarPara(activity.applicationContext, destino, apenasId) }
                            r.onSuccess { compartilhar(listOf(destino)) }
                            val msg = IdiomaWca.t(activity, r.getOrNull() ?: (r.exceptionOrNull()?.message ?: "Não foi possível exportar os perfis."))
                            js("transferenciaResultado(${JSONObject.quote(msg.take(160))})")
                        }
                    }
                }
            }
        }
    }
    /**
     * A lista se refazendo no ato da mudanca, sem fechar e abrir a janela.
     *
     * O motor mexe nos perfis num fio dele e a WebView guarda a foto do documento tirada
     * quando a janela abriu. Antes isso so' era refeito na saida do editor de perfil -- era
     * o "tenho que sair do aplicativo para ver a funciao acontecer".
     *
     * Coalescido em 160 ms: um evento que liga tres perfis passa por aqui tres vezes e a
     * tela do aparelho nao precisa se refazer tres vezes tambem. A leitura vai no worker
     * (e o arquivo), nunca no fio da ponte; quem recebe e' perfisMudaram(), que nao
     * refaz nada enquanto ha editor, janela ou gravacao em andamento.
     */
    private val puxarPerfis = Runnable {
        if (encerrada || activity.isFinishing || activity.isDestroyed) return@Runnable
        worker.execute {
            val bruto = runCatching { ArmazenamentoFluxos.listar(activity.applicationContext) }.getOrNull() ?: return@execute
            js("perfisMudaram(${JSONObject.quote(bruto)})")
        }
    }
    private val ouvirPerfis: () -> Unit = { main.removeCallbacks(puxarPerfis); main.postDelayed(puxarPerfis, 160L) }
    private fun erro(t: Throwable) = IdiomaWca.t(activity, textoErro(t))
    private val bridge = object {
        /**
         * 17/12: levar os perfis para outro aparelho. Exportar grava em
         * `Download/perfis-wca/` (pasta fixa, sem zip) -- um .json por exportacao
         * + `midias/<token>` -- e abre o compartilhar; antes disso a caixa
         * "renomear ou continuar". Mesmo nome substitui o arquivo existente.
         * Onde o MediaStore nao existe, o seletor de arquivos escolhe o destino.
         * Importar MESCLA: nada do aparelho e' alterado, perfil com id igual e'
         * pulado e nome repetido vira "Nome (importado)".
         */
        @JavascriptInterface fun exportarPerfis() { exportarUm(null) }
        @JavascriptInterface fun exportarPerfil(id: String) { exportarUm(id) }
        @JavascriptInterface fun importarPerfis() {
            main.post {
                if (encerrada || activity.isFinishing || activity.isDestroyed) return@post
                val pedir = pedirImportacao ?: { cb -> cb(null) }
                pedir { origem ->
                    if (origem == null) return@pedir
                    worker.execute {
                        val r = runCatching { TransferenciaFluxos.importarDe(activity.applicationContext, origem) }
                        val msg = r.getOrNull()?.let {
                            IdiomaWca.t(activity, "Perfis importados com sucesso.") + " (${it.novos} · ${it.pulados})"
                        } ?: IdiomaWca.t(activity, r.exceptionOrNull()?.message ?: "Arquivo de perfis inválido.")
                        js("transferenciaResultado(${JSONObject.quote(msg.take(160))})")
                        if (r.isSuccess) main.post { ouvirPerfis() }
                    }
                }
            }
        }
        @JavascriptInterface fun execucaoDisponivel(): Boolean = GerenciadorFluxos.disponivel()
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
            val resultado = runCatching { VariaveisDoAparelho.gravar(activity.applicationContext, bruto) }
            val treta = if (resultado.isSuccess) resultado.getOrNull() else "Não foi possível guardar as variáveis."
            return treta?.let { IdiomaWca.t(activity, it) } ?: ""
        }
        /**
         * Rascunhos e contas numa resposta so'. Antes eram duas chamadas da
         * ponte, cada uma refazendo a tela inteira: a lista de contas aparecia
         * depois, apagava o formulario recem-aberto e quem ia criar o perfil
         * perdia o que tinha digitado. [carregar] e [atualizarContas] continuam
         * valendo para o botao "Tentar novamente" e para o modo de teste.
         */
        @JavascriptInterface fun carregarTudo() {
            worker.execute {
                val fluxos=runCatching { ArmazenamentoFluxos.listar(activity.applicationContext) }.getOrNull()
                val contas=runCatching { contasJson() }.getOrNull()
                if (fluxos==null) { js("erroEditor(${JSONObject.quote(erro(RuntimeException("Não foi possível ler os rascunhos.")))})"); return@execute }
                val pacote=JSONObject().put("fluxos",JSONObject(fluxos).optJSONArray("fluxos") ?: org.json.JSONArray())
                    .put("versao",JSONObject(fluxos).optInt("versao",1))
                if (contas!=null) pacote.put("contas",org.json.JSONArray(contas))
                js("carregarTudo(${JSONObject.quote(pacote.toString())})")
            }
        }
        @JavascriptInterface fun carregar() {
            worker.execute {
                runCatching { ArmazenamentoFluxos.listar(activity.applicationContext) }
                    .onSuccess { js("carregar(${JSONObject.quote(it)})") }
                    .onFailure { js("erroEditor(${JSONObject.quote(erro(it))})") }
            }
            atualizarContas()
        }
        /** GET /devices + avatares: o JSON que a tela desenha. */
        private fun contasJson(): String {
            val result=ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext,"GET","/devices"))
            val items=CatalogoTarefas.contas(result)
            val principal=RegistroDispositivos.principalNaApi(activity.applicationContext,result)?.optString("id").orEmpty()
            for (i in 0 until items.length()) {
                val item=items.getJSONObject(i);item.put("principal",item.optString("dispositivo")==principal && principal.isNotEmpty())
                val bitmap=AvatarCache.ler(activity.applicationContext,item.optString("conta"))
                if (bitmap!=null) {
                    val out=java.io.ByteArrayOutputStream();bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,65,out)
                    if(out.size()<=300_000)item.put("avatar","data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP))
                }
            }
            return items.toString()
        }
        @JavascriptInterface fun atualizarContas() {
            consultas.execute {
                runCatching { contasJson() }
                    .onSuccess { js("carregarContas(${JSONObject.quote(it)})") }
                    .onFailure { js("erroContas()") }
            }
        }
        @JavascriptInterface fun abrirPerfil(id: String) {
            if (editorId != null || id.length>80) return
            main.post { if (!encerrada && !activity.isFinishing && !activity.isDestroyed) this@TelaTarefas.abrirPerfil(id) }
        }
        @JavascriptInterface fun fecharEditor(salvo: Boolean) {
            if (editorId == null) return
            main.post { if (!encerrada && !activity.isFinishing && !activity.isDestroyed) this@TelaTarefas.fecharEditor(salvo) }
        }
        /**
         * Paleta de cores do Flash na tarefa: abre a MESMA roda das Configurações
         * (o `<input type=color>` não abre na WebView). A página recebe
         * escolherCorResposta com "" (usar o tema) ou null (cancelou).
         */
        @JavascriptInterface fun escolherCor(chave: String, atual: String) {
            if (encerrada || chave.length > 20) return
            main.post {
                if (encerrada || activity.isFinishing || activity.isDestroyed) return@post
                val rotulo = when (chave) { "cor" -> "Cor do título e da borda"; "texto" -> "Cor do texto"; else -> "Cor do fundo" }
                ConfiguracoesApp.paleta(activity, rotulo, atual) { hex ->
                    js("escolherCorResposta(${JSONObject.quote(chave)},${if (hex == null) "null" else JSONObject.quote(hex)})")
                }
            }
        }
        @JavascriptInterface fun permissaoLocalizacao(): Boolean = LocalizacaoDispositivo.permitida(activity.applicationContext)
        @JavascriptInterface fun localizacaoLigada(): Boolean = LocalizacaoDispositivo.ligada(activity.applicationContext)
        @JavascriptInterface fun pedirPermissaoLocalizacao() {
            main.post { if (!encerrada && !activity.isDestroyed) localizacao("pedir") { ok -> js("permissaoLocalizacaoResposta($ok)") } }
        }
        @JavascriptInterface fun abrirConfiguracaoLocalizacao() {
            main.post { if (!encerrada && !activity.isDestroyed) localizacao("configurar") { ok -> js("permissaoLocalizacaoResposta($ok)") } }
        }
        /**
         * Apps instalados, acesso às notificações e a tela do Android onde ele é ligado
         * (gatilho NOTIFICACAO). A lista vem do PackageManager do aparelho; a tela filtra
         * pelo nome digitado, entao a busca nao precisa de network nem de worker.
         */
        @JavascriptInterface fun appsInstalados(): String =
            runCatching { com.wca.independente.tarefas.NotificacoesApp.instalados(activity.applicationContext) }.getOrDefault("[]")
        @JavascriptInterface fun iconeAplicativo(pacote: String): String =
            NotificacoesApp.icone(activity.applicationContext, pacote)
        /** Os ultimos avisos que chegaram ao ouvinte, para o cartao do gatilho mostrar. */
        @JavascriptInterface fun avisosRecentes(): String =
            com.wca.independente.tarefas.NotificacoesApp.avisosRecentes(activity.applicationContext)
        @JavascriptInterface fun ouvinteNotificacoesConectado(): Boolean =
            com.wca.independente.tarefas.NotificacoesApp.ouvinteConectado()
        @JavascriptInterface fun permissaoNotificacoes(): Boolean =
            com.wca.independente.tarefas.NotificacoesApp.acessoLiberado(activity.applicationContext)
        @JavascriptInterface fun abrirPermissaoNotificacoes(): Boolean =
            com.wca.independente.tarefas.NotificacoesApp.abrirAcesso(activity)
        @JavascriptInterface fun permissaoAlarme(): Boolean = AgendaAndroid.permitido(activity.applicationContext)
        @JavascriptInterface fun abrirPermissaoAlarme() {
            main.post { if (android.os.Build.VERSION.SDK_INT>=31) runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,android.net.Uri.parse("package:"+activity.packageName))) } }
        }
        @JavascriptInterface fun salvar(json: String) {
            if (json.length > 2_000_000) { js("salvo(false,${JSONObject.quote("Rascunhos muito grandes.")})"); return }
            worker.execute {
                runCatching {
                    val arr=JSONObject(json).getJSONArray("fluxos")
                    if((0 until arr.length()).any { arr.getJSONObject(it).optBoolean("ativo") && arr.getJSONObject(it).optString("tipoGatilho")=="HORARIO" })
                        check(AgendaAndroid.permitido(activity.applicationContext)) { "Permita alarmes e lembretes exatos nas configurações do Android." }
                    val anterior=JSONObject(ArmazenamentoFluxos.listar(activity.applicationContext)).getJSONArray("fluxos")
                    val antigos=(0 until anterior.length()).map { anterior.getJSONObject(it) }.associateBy { it.getString("id") }
                    for (i in 0 until arr.length()) {
                        val f=arr.getJSONObject(i);if(!f.optBoolean("ativo") || f.optString("tipoGatilho")!="HORARIO" || f.optString("modoAgendamento","SEMANAL")!="UNICA")continue
                        val antigo=antigos[f.getString("id")]
                        val alterado=antigo==null || !antigo.optBoolean("ativo") || antigo.optString("tipoGatilho")!="HORARIO" || antigo.optString("modoAgendamento","SEMANAL")!="UNICA" || antigo.optString("dataAgendada")!=f.optString("dataAgendada") || antigo.optString("horaAgendada")!=f.optString("horaAgendada")
                        if(alterado) check(AgendaAndroid.proxima(f,java.time.Instant.now(),java.time.ZoneId.systemDefault())!=null) { "Escolha data e horário futuros." }
                    }
                    ArmazenamentoFluxos.salvar(activity.applicationContext,json)
                    AgendaAndroid.replanejar(activity.applicationContext)
                }
                    .onSuccess { js("salvo(true,${JSONObject.quote(IdiomaWca.t(activity,"Perfil salvo."))})") }
                    .onFailure { js("salvo(false,${JSONObject.quote(erro(it))})") }
            }
        }
        @JavascriptInterface fun contarAtendimentos() {
            GerenciadorFluxos.contarBloqueadas(activity.applicationContext) { n -> js("mostrarBloqueados($n)") }
        }
        @JavascriptInterface fun limparAtendimentos() {
            GerenciadorFluxos.limparSessoes(activity.applicationContext) { ok -> js("atendimentosLimpos($ok)") }
        }
        @JavascriptInterface fun buscarCatalogo(dispositivo: String, tipo: String, requisicao: Int) {
            // WebView entrega todo argumento como texto: "7" em vez de 7. Sem normalizar,
            // o eco do id nao casa com o pedido no JS e a lista fica carregando para sempre.
            // O WebView pode entregar "7" ou "7.0"; as duas formas viram 7.
            val req=requisicao.toString().trim().toDoubleOrNull()?.toInt() ?: 0
            if (dispositivo.isBlank() || dispositivo.length>150 || tipo !in setOf("contatos","grupos") || encerrada) return
            consultas.execute {
                val resultado=runCatching {
                    val rota=if(tipo=="contatos") "/user/my/contacts?filter=chatted" else "/user/my/groups"
                    CatalogoTarefas.interpretar(ApiLocal.requisicao(activity.applicationContext,"GET",rota,dispositivo),tipo).toString()
                }
                resultado.onSuccess { js("catalogoRecebido($req,${JSONObject.quote(tipo)},${JSONObject.quote(it)},'')") }
                    .onFailure { js("catalogoRecebido($req,${JSONObject.quote(tipo)},'[]',${JSONObject.quote(erro(it))})") }
            }
        }
        /**
         * Imagem da previa em tela cheia.
         *
         * A miniatura do cartao tem no maximo 240px: esticada na tela inteira
         * ficava borrada. Aqui o arquivo original e' reduzido para caber na
         * largura da tela (no maximo 1080px) e vai como JPEG; o editor troca a
         * miniatura por ela quando chega. Video continua usando o quadro atual.
         */
        @JavascriptInterface fun previa(token: String) {
            if (!token.matches(Regex("[a-f0-9]{32}")) || encerrada) return
            consultas.execute {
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
                }.onSuccess { js("previaRecebida(${JSONObject.quote(token)},${JSONObject.quote(it)})") }
            }
        }
        @JavascriptInterface fun miniatura(token: String) {
            if (!token.matches(Regex("[a-f0-9]{32}")) || encerrada) return
            consultas.execute {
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
        @JavascriptInterface fun escolherMidia(tipo: String) {
            val mime=when(tipo){"IMAGEM"->"image";"AUDIO"->"audio";"VIDEO"->"video";"DOCUMENTO"->"document";else->return}
            main.post {
                if (!encerrada && !activity.isDestroyed) escolher(mime) { uris ->
                    if (uris.isEmpty()) js("midiasRecebidas('[]',${JSONObject.quote("Nenhuma mídia selecionada.")})")
                    else worker.execute {
                        val resultado=JSONArray();var erros=if(uris.size>30) 1 else 0
                        for(uri in uris.take(30)) runCatching { ArmazenamentoFluxos.importar(activity.applicationContext,uri,mime) }
                            .onSuccess { resultado.put(it) }.onFailure { erros++ }
                        val msg=if(erros>0) when(mime) { "video" -> "Não foi possível importar o vídeo. Escolha MP4 ou 3GP de até 50 MB."; "audio" -> "Não foi possível importar o áudio. Escolha MP3, OGG, M4A, WAV, AAC ou AMR de até 25 MB."; "document" -> "Não foi possível importar o arquivo. Escolha PDF de até 50 MB."; else -> "Algumas imagens não foram importadas. Escolha PNG ou JPEG de até 25 MB." } else ""
                        js("midiasRecebidas(${JSONObject.quote(resultado.toString())},${JSONObject.quote(msg)})")
                    }
                }
            }
        }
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
                TituloConfirmacao.aplicar(d)
                confirmacao=d; d.show(); return true
            }
        }
        web.webViewClient=object: WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?)=true
        }
        web.addJavascriptInterface(bridge,"FluxosBridge")
        ArmazenamentoFluxos.aoMudar(ouvirPerfis)
        parent.addView(web,ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        val original=activity.assets.open("tarefas-editor.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val prefix=if(editorId==null) "null" else JSONObject.quote(editorId)
        val html=original.replace("<script>","<script>window.editorInicial=$prefix;window.wcaAnimacoes=${IdiomaWca.animacoes(activity)};</script><script>")
        web.loadDataWithBaseURL("https://tarefas.wca.invalid/",IdiomaWca.html(activity,html),"text/html","UTF-8",null)
    }
    fun atualizar() { js("if(window.FluxosBridge)window.FluxosBridge.carregar()") }
    fun voltar(fechar: () -> Unit) {
        if (encerrada) return
        web.evaluateJavascript("voltarEditor()") { resultado -> if (!encerrada && resultado == "false") fechar() }
    }
    fun encerrar() { ArmazenamentoFluxos.deixarDeOuvir(ouvirPerfis); main.removeCallbacks(puxarPerfis); encerrada=true; consultas.shutdownNow(); resultadoConfirmacao?.cancel();resultadoConfirmacao=null;confirmacao?.dismiss();confirmacao=null; web.removeJavascriptInterface("FluxosBridge"); (web.parent as? ViewGroup)?.removeView(web); web.destroy() }
}
