package com.wca.independente

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import android.os.Build
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import android.widget.FrameLayout
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.wca.independente.tarefas.AgendaContatos
import com.wca.independente.tarefas.LocalizacaoDispositivo
import java.util.concurrent.Executors

/**
 * Último veredito das verificações da tela inicial (arquivos locais e processo).
 *
 * Serve para a tela não nascer em "Verificando..." a cada recriação (17/12: o
 * controle "Tamanho da interface" recria a atividade e cada recriação esperava
 * as verificações de novo). O worker continua rodando e confirma em seguida.
 */
object VereditoInicio {
    @Volatile var api: String? = null
    @Volatile var pronto: Boolean? = null
}

class MainActivity : Activity() {
    var audioPostalCallback: ((Uri?) -> Unit)? = null
    companion object {
        const val EXTRA_ABRIR_RENOVACAO = "wca_abrir_renovacao"
        const val EXTRA_ABRIR_ATUALIZACOES = "wca_abrir_atualizacoes"
        /** Toque na notificação do Flash: a tela abre para mostrar o cartão. */
        const val EXTRA_FLASH = "wca_abrir_flash"
        /**
         * Frases da confirmação de reinício. Ficam sem interpolação de propósito:
         * `IdiomaWca`/`TraducaoGlobal` só trocam o texto INTEIRO, então um número
         * dentro da frase (`"versão $rodando"`) existiria no catálogo e nunca seria
         * usado. O dado vem concatenado DEPOIS da frase traduzida.
         */
        const val RODANDO = "Versão em execução:"
        const val SEM_PROVA = "A API não informou a versão em execução. O pacote preparado entra no ar no próximo reinício."
        const val NAOTROCOU = "Cuidado: o processo que respondeu é anterior ao pacote preparado."
        const val TROCOU = "A API reiniciou de verdade."
        const val NO_AR = "Processo no ar há"
        const val VELHO = "O processo que respondeu já estava no ar antes do reinício."
        const val TROCAR = "Reinicie pelo menu de novo, ou feche e abra o aplicativo."
        const val TITLE_TROCOU = "API reiniciada"
        const val TITLE_NAOTROCOU = "A API não trocou"
    }

    /**
     * Mesma lógica do `2vw` das telas em HTML, aplicada ao aplicativo inteiro:
     * a densidade passa a ser calculada pela largura da tela, então mudar a DPI
     * do aparelho não altera o tamanho aparente de nada. Vale para todas as
     * telas e janelas criadas a partir deste contexto.
     */
    override fun attachBaseContext(new: android.content.Context) {
        super.attachBaseContext(EscalaTela.apply(new))
    }
    private val AUDIO_POSTAL_REQUEST = 27051
    private val MIDIA_TAREFA_REQUEST = 27052
    private val EXPORTAR_PERFIS_REQUEST = 27053
    private val IMPORTAR_PERFIS_REQUEST = 27054
    private var midiaTarefaCallback: ((List<Uri>) -> Unit)? = null
    private var dialogoEditorPerfil: android.app.Dialog? = null
    /** WebView do editor de perfil aberto em [dialogoEditorPerfil]. */
    private var telaEditor: com.wca.independente.tarefas.TelaTarefas? = null
    private var dialogoListaPerfis: android.app.Dialog? = null
    private var telaTarefas: com.wca.independente.tarefas.TelaTarefas? = null
    private var telaEnvios: com.wca.independente.tarefas.TelaEnvioAvulso? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val avatarWorker = Executors.newSingleThreadExecutor()
    private val imageWorker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var cartaoProgresso: CartaoProgresso
    private lateinit var install: Button
    private lateinit var apiStatus: TextView
    /**
     * A linha "Aplicativo 1.1.58 · API 1.3.53" do cabeçalho.
     *
     * Virou campo porque precisa ser reescrita. Antes o texto era montado uma
     * única vez, na criação da tela: depois de atualizar ou reinstalar a API o
     * número continuava o velho na tela, e era exatamente isso que fazia o
     * reinício "não parecer" reinício nenhum (print de 10/12, 09:15 -- cartão
     * "PREPARANDO A API / Pronto" com "API 1.3.52" no título).
     */
    private lateinit var rotuloVersoes: TextView
    private lateinit var startApi: Button
    private lateinit var permissionSection: LinearLayout
    private lateinit var telaPermissoes: LayoutEspacado
    private var telaPermissoesAtiva: ((Boolean) -> Unit)? = null
    /** 21/12: instalacao do zero guiada POR ETAPA ("mostrar uma por uma"). Os
     *  atalhos sao COLETADOS e a secao desenha um passo por vez. */
    private val etapasPendentes = ArrayList<Triple<String, String, () -> Unit>>()
    /** Passos pulados nesta sessao ("AGORA NAO" ou botao tocado sem conceder):
     *  vao para o fim da fila em vez de travar a instalacao no mesmo passo. */
    private val etapasAdiadas = java.util.LinkedHashSet<String>()
    private lateinit var conexoes: Conexoes
    private lateinit var premium: Premium
    private lateinit var pedidoPremiumHome: PedidoPremiumHome
    private lateinit var infoAparelho: InfoAparelho
    /** Cartão de resumo abaixo do principal (perfis, envios e recebidos guardados). */
    private lateinit var resumoApp: CartaoResumo
    /** Relógio de 5 s que recalcula o resumo (cancelado no onDestroy). */
    private var relogioResumo: Runnable? = null
    /** Numero do ultimo pedido de leitura do resumo (ver atualizarResumoApp). */
    private var resumoLeitura = 0
    private lateinit var warnings: Avisos
    /** Cartão do Flash visível agora (um por vez; a fila fica em FlashEventos). */
    private var flashAtual: com.wca.independente.flash.FlashEventos.Cartao? = null
    private var flashView: View? = null
    /** Caixa do cartão: muda de tamanho enquanto o usuário arrasta a alça. */
    private var flashCaixa: LinearLayout? = null
    private val flashTimer = Handler(Looper.getMainLooper())
    private var avisoPublicoVisivel = false
    /** 17/12 18:50: o reinicio corre SEM popup; a tela inicial mostra o progresso
     *  no cartao animado ("Reiniciando" enquanto esta flag estiver ligada). */
    private var reiniciandoApi = false
    private var apiOnlineReported = false
    private var telaVisivel = false
    private val avisoTimer = Handler(Looper.getMainLooper())
    private var verificacaoConexaoEmAndamento = false
    private var geracaoAviso = 0
    private val cicloAviso = object : Runnable {
        override fun run() {
            if (!apiOnlineReported || !telaVisivel || isDestroyed || verificacaoConexaoEmAndamento) return
            verificacaoConexaoEmAndamento = true
            val geracao = geracaoAviso
            if (::resumoInstalacao.isInitialized && situacaoResumo != "CONECTADO") resumoInstalacao.verificando(true)
            worker.execute {
                val result = runCatching {
                    val data = ApiLocal.requisicao(applicationContext, "GET", "/devices")
                    val arr = ApiLocal.listaDispositivos(data)
                    arr to RegistroDispositivos.situacaoPrincipal(applicationContext, arr)
                }
                ui {
                    verificacaoConexaoEmAndamento = false
                    if (geracao != geracaoAviso || !apiOnlineReported || !telaVisivel) {
                        if (apiOnlineReported && telaVisivel) iniciarAviso()
                        return@ui
                    }
                    if (::resumoInstalacao.isInitialized) resumoInstalacao.verificando(false)
                    result.onSuccess { (devices, _) -> atualizarResumoDispositivos(devices) }
                        .onFailure { listaVerificada = false; situacaoResumo = "NÃO VERIFICADO"; atualizarResumo() }
                    // 17/12 18:20, pedido do usuario: o cartao flutuante
                    // "API ONLINE / WHATSAPP:" (um toast que voltava a cada 8 s e a
                    // cada mudanca de estado) caiu fora -- o indicador animado do
                    // cartao da home ja' mostra o estado real da conexao.
                    // 1.1.48: a lista de conexoes acompanha em segundo plano, sem
                    // exigir que a aba esteja aberta (pedido de 17/12 18:55).
                    if (::conexoes.isInitialized && !conexoes.ocupado() && situacaoResumo != "CONECTADO") conexoes.update(true)
                    avisoTimer.postDelayed(this, if (situacaoResumo == "CONECTADO") 8000L else 1000L)
                }
            }
        }
    }
    private var tabConexoes = false
    private var abaAtual = 0
    /** Ultima aba de painel (0..2) realmente aberta; e ela que fica destacada. */
    private var abaPrincipal = 0
    /** Animação da troca de aba (criada no onCreate; nula se a tela falhar antes). */
    private var animacaoAbas: AnimacaoAbas? = null
    /** Janela de download da atualização aberta (retomada ao voltar da permissão). */
    private var baixarAtualizacao: BaixarAtualizacao? = null

    private var selecionarAba: ((Int) -> Unit)? = null
    private var dialogoReceiver: android.app.Dialog? = null
    private var dialogoEnvios: android.app.Dialog? = null
    private var telaRecebimentos: com.wca.independente.receiver.TelaReceiver? = null
    private var restaurarRecebimentos = false
    private var trocarAba: ((Boolean) -> Unit)? = null
    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeAtivo = false
    private lateinit var overlay: FrameLayout
    // O robo do tudo-OK virou mascote arrastavel (19/12): enquanto o dedo o
    // arrasta, o toque de clique fica mudo para nao soar clique em falso.
    private var roboArrastando = false
    private lateinit var primeiroNumero: android.widget.EditText
    private lateinit var primeiroNome: android.widget.EditText
    private lateinit var primeiroNomeGrupo: LinearLayout
    private lateinit var primeiroCampo: LinearLayout
    private lateinit var primeiroBotao: Button
    private lateinit var primeiroStatus: TextView
    private lateinit var resumoInstalacao: CartaoEstadoInstalacao
    private lateinit var cartaoAtualizacao: CartaoAtualizacao
    private var situacaoResumo = "NÃO VERIFICADO"
    private var dispositivosNaApi = false
    private var listaVerificada = false
    private var arquivosPronto: Boolean? = null
    @Volatile private var primeiraListaVazia = false
    private var primeiraListaFalhou = false
    private val notificationPermissionRequest = 100
    private val LOCALIZACAO_REQUEST = 10138
    /** A janela de ENVIOS estava aberta quando o Android pediu a permissao de contatos. */
    private var enviosEstavamAbertos = false
    private var localizacaoCallback: ((Boolean) -> Unit)? = null
    private val timer = Handler(Looper.getMainLooper())
    private var pollEmAndamento = false
    /** O relógio de tela roda a cada 5 s; 36 ciclos equivalem a 3 minutos. */
    private val poll = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                if (telaVisivel && !pollEmAndamento && install.isEnabled && startApi.isEnabled && (!::conexoes.isInitialized || !conexoes.ocupado())) {
                  pollEmAndamento = true
                  worker.execute {
                    val message = runCatching { ApiLocal.status(applicationContext) }.getOrElse { "API OFFLINE — não foi possível verificar o estado." }
                    val list = if (message.startsWith("API ONLINE") && !RegistroDispositivos.temRegistros(applicationContext)) runCatching {
                        val json = ApiLocal.requisicao(applicationContext, "GET", "/devices")
                        ApiLocal.listaDispositivos(json).length() == 0
                    } else null
                    ui {
                        pollEmAndamento = false
                        if (!reiniciandoApi && telaVisivel) {
                            primeiraListaVazia = list?.getOrDefault(false) ?: false
                            primeiraListaFalhou = list?.isFailure == true
                            setApiStatus(message); atualizarPrimeiraTela()
                            if (apiOnlineReported && ::conexoes.isInitialized && !conexoes.ocupado()) conexoes.update(true)
                        }
                    }
                  }
                }
                if (telaVisivel && ::premium.isInitialized) premium.atualizarAutomatico()
                // A cada N ciclos do relógio de tela, consulta o servidor de novo.
                // Mantém a validade correta mesmo com o aplicativo aberto por horas.
                // Sem consulta periodica aqui: o servidor e' consultado a cada 6 h
                // (MonitorLicencaJob) e no botao VERIFICAR PREMIUM. Este relogio so
                // verifica a API LOCAL do aparelho.
                if (telaVisivel && ::pedidoPremiumHome.isInitialized) pedidoPremiumHome.update()
                // Estado final da fileira: se alguma troca de aba deixou o fundo ou
                // a cor do texto do projeto, aqui ela volta ao tema -- sem depender
                // de um toque ou de uma passada de layout.
                if (telaVisivel) runCatching { animacaoAbas?.sincronizar(abaPrincipal) }
                timer.postDelayed(this, if (!telaVisivel || apiOnlineReported) 5000L else 1000L)
            }
        }
    }
    private fun ui(block: () -> Unit) = runOnUiThread { if (!isFinishing && !isDestroyed) block() }
    /** Texto do app no idioma escolhido (mesma regra do resto da interface). */
    private fun t(text: String): String = IdiomaWca.t(this, text)
    /** Versao instalada (versionName do build), sem depender de texto fixo no codigo. */
    /** "Aplicativo 1.1.41 · API 1.3.52" — a mesma linha que o resumo mostrava. */
    private fun rotuloDasVersoes(): String {
        val app = versaoDoApp().ifBlank { "—" }
        val api = runCatching { Atualizacoes.versaoDaApi(applicationContext) }.getOrDefault("")
        return IdiomaWca.t(this, "Aplicativo") + " " + app + "  ·  API " +
            api.ifBlank { IdiomaWca.t(this, "não instalada") }
    }

    /** Reescreve a linha do cabeçalho. Ver [rotuloVersoes]. */
    private fun atualizarRotuloDasVersoes() {
        if (!::rotuloVersoes.isInitialized) return
        runCatching { rotuloVersoes.text = rotuloDasVersoes() }
    }

    private fun versaoDoApp(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    private fun installed(packageName: String): Boolean = try {
        packageManager.getPackageInfo(packageName, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        worker.execute { runCatching { com.wca.independente.tarefas.AgendaAndroid.replanejar(applicationContext) } }
        restaurarRecebimentos = savedInstanceState?.getBoolean("recebimentos_abertos") == true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // 1.1.41: a coluna fica CENTRADA na tela. Com gravity TOP sobrava
            // todo o vazio embaixo do bloco (print de 09/12, 13:47). O peso
            // interno e' o do "conteudo"; a linha do aparelho sobe junto.
            gravity = android.view.Gravity.CENTER_VERTICAL
            val d = resources.displayMetrics.density
            setPadding((20*d).toInt(), (20*d).toInt(), (20*d).toInt(), (32*d).toInt())
            setBackgroundColor(0xff030508.toInt())
        }
        // Reservar espaço para a barra de status e a navegação em telas edge-to-edge.
        root.setOnApplyWindowInsetsListener { view, insets ->
            val d = resources.displayMetrics.density
            // O topo era 64dp porque a tela abria com oito linhas de diagnostico do
            // aparelho. Agora e' uma linha: 20dp bastam e o cartao sobe ~40dp.
            view.setPadding((20*d).toInt(), (20*d).toInt() + insets.systemWindowInsetTop,
                (20*d).toInt(), ((104 + if (avisoPublicoVisivel) 120 else 0)*d).toInt() + insets.systemWindowInsetBottom)
            insets
        }
        // Toque na notificação de vencimento: abre a renovação assim que a tela monta.
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_ABRIR_RENOVACAO, false) == true) {
            root.post { runCatching { solicitarPremium() } }
        }
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_ABRIR_ATUALIZACOES, false) == true) {
            root.post { runCatching { verificarAtualizacoes(true) } }
        }
        infoAparelho = InfoAparelho(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (20 * resources.displayMetrics.density).toInt() })
        val premiumPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; content.addView(premiumPanel)
        premium = Premium(this, premiumPanel, avatarWorker, imageWorker, { solicitarPremium() }) { id, jid, photo, force, done ->
            if (::conexoes.isInitialized) conexoes.carregarAvatar(id, jid, photo, force, done) else done(false)
        }
        // Lembrete de vencimento: recalcula o aviso a partir da licença em vigor.
        worker.execute { runCatching { LembreteLicenca.reagendar(applicationContext) } }
        // Atualizações: o canal precisa existir antes de qualquer aviso.
        runCatching { NotificacaoAtualizacao.canalCriado(applicationContext) }
        // Consulta no máximo uma vez por hora e mantém o alarme da próxima.
        worker.execute {
            runCatching { NotificacaoAtualizacao.verificarAgora(applicationContext) }
            // A consulta roda em segundo plano; o cartao precisa refletir o resultado
            // sem esperar a proxima troca de aba.
            ui { runCatching { atualizarCartaoAtualizacao() } }
        }
        // Teste de 7 dias: o prazo vem do servidor e e' conferido em segundo plano.
        // A assinatura Premium NAO e' consultada ao abrir o aplicativo: ela e'
        // conferida no ciclo de 6 h (MonitorLicencaJob) e no botao VERIFICAR
        // PREMIUM. Antes havia duas consultas seguidas aqui -- e o cartao de
        // pedido fazia uma terceira -- e cada abertura custava 3 requisicoes.
        worker.execute {
            runCatching {
                val telefone = RegistroDispositivos.telefonePrincipal(applicationContext)
                val mudou = TrialServidor.sincronizar(applicationContext, telefone) {
                    runOnUiThread { runCatching { premium.atualizarAutomatico() } }
                }
                if (mudou) runOnUiThread { runCatching { premium.atualizarAutomatico() } }
            }
        }
        val card = CartaoAnimado(this); content.addView(card)
        val headerDensity = resources.displayMetrics.density
            // 21/12: a medida do texto tem que escalar COM a interface. Usar
        // a medida de fonte do sistema aqui deixava o texto com tamanho FIXO em
        // pixels enquanto o resto crescia no zoom — em 136% o titulo passava por
        // baixo do robo.
        val escala = resources.displayMetrics.density
        val header = FrameLayout(this).apply { clipChildren = false; clipToPadding = false; setPadding(0, (6*headerDensity).toInt(), 0, (6*headerDensity).toInt()) }
        // Titulo com a VERSAO ao lado (ex.: "WHATS CONNECT API · v1.0.0"). A versao vem do
        // proprio pacote instalado, entao nunca fica defasada em relacao ao APK.
        // Nome do aplicativo numa linha e a VERSAO centralizada logo abaixo, menor.
        // Antes ficava tudo na mesma linha ("... · v1.0.33"): o texto encolhia para
        // caber ao lado do botao de menu e a versao parecia colada no nome.
        val tituloCabecalho = TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "WHATS CONNECT API"); Responsivo.tamanho(this, 19f); letterSpacing = .12f; gravity = android.view.Gravity.CENTER
            // O nome do aplicativo era lima, como as abas e o menu: tres acentos na
            // mesma area. Aqui ele fica no texto do tema; o verde marca o que e'
            // acionavel (aba ativa, menu) e o estado da conexao.
            setTextColor(TemaWca.adaptar(this@MainActivity, 0xfff0f6f2.toInt(), true)); maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(
                (9 * escala).toInt(), (19 * escala).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_PX)
            // Direita = 96dp: a zona do robo (50dp de margem + 40dp dele) + folga.
            // Esquerda leve (24dp): com reservas enormes dos DOIS lados nao sobra
            // caixa pro texto no zoom maximo e ele estourava por cima do robo.
            setPadding((24*headerDensity).toInt(), 0, (96*headerDensity).toInt(), 0)
        }
        val versaoCabecalho = TextView(this).apply {
            // As DUAS versoes na linha do titulo: "Aplicativo 1.1.41 · API 1.3.52".
            // Antes ela vivia num rodape dentro do resumo, longe do nome do cartao,
            // e o titulo mostrava so' "v1.1.41" -- a mesma informacao em dois lugares.
            text = rotuloDasVersoes(); Responsivo.tamanho(this, 11f); letterSpacing = .18f; gravity = android.view.Gravity.CENTER
            setTextColor(0xff7fb0a8.toInt()); maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(
                (6 * escala).toInt(), (11 * escala).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_PX)
            setPadding((24*headerDensity).toInt(), 0, (96*headerDensity).toInt(), 0)
        }
        val titulos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
            setPadding(0, (2*headerDensity).toInt(), 0, (2*headerDensity).toInt())
            addView(tituloCabecalho, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(versaoCabecalho, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Guarda a referência para o rótulo poder ser reescrito depois.
            rotuloVersoes = versaoCabecalho
        }
        header.addView(titulos, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER_VERTICAL))
        // Envelope do CONTEUDO rolavel (21/12): o robo vive AQUI DENTRO — junto do
        // conteudo, ele rola com a tela como qualquer coisa ("nao deveria ser fixa,
        // deveria ter a movimentacao normal como e' movimentado toda a tela").
        val envoltorioTela = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        // O robo do tudo-OK (18/12): o VIDEO baixado roda em loop e so' aparece
        // quando as cinco fases e os nos estao verdes. Ele mora SOLTO sobre a
        // tela (19/12). A POSICAO PADRAO dele e' EM CIMA DA LINHA do diagrama
        // (pedido de 20/12, com print): nasce la' e DOIS TOQUES devolvem la'.
        val roboTudoOk = RoboView(this).apply {
            visibility = View.GONE
            contentDescription = IdiomaWca.t(this@MainActivity, "Tudo OK")
        }
        // Mascote arrastavel (pedido de 19/12): segurar o robo por 3 segundos o
        // levanta e ele acompanha o dedo para qualquer lugar da tela. O segurar
        // NAO desiste por tremor do dedo. O robo vive na raiz da tela para o
        // gesto nao ser roubado pela rolagem.
        val relogioRobo = android.os.Handler(android.os.Looper.getMainLooper())
        var dedoX = 0f
        var dedoY = 0f
        var desvioX = 0
        var desvioY = 0
        var ultimaMarcacao = 0L
        // Enquanto ele estiver em casa, todo re-layout recompoe a posicao (o
        // rotulo de versoes e' reescrito depois do primeiro calculo e mudava o
        // lugar dele, 19/12). Casa = em cima da linha do diagrama (20/12).
        var roboEmCasa = true
        fun posicionarNaLinha() {
            val alturaRobo = (roboTudoOk.layoutParams as? FrameLayout.LayoutParams)?.height ?: return
            header.post {
                val lp = roboTudoOk.layoutParams as? FrameLayout.LayoutParams ?: return@post
                if (header.height <= 0 || envoltorioTela.width <= 0) { header.post { posicionarNaLinha() }; return@post }
                val locR = IntArray(2); envoltorioTela.getLocationOnScreen(locR)
                // Casa = o cantinho do cabecalho (pedido de 21/12: "voltar ao que
                // tava antes, nessa posicao aqui da imagem, por causa da posicao
                // padrao dele" — o robo fica ao lado do menu; a linha do diagrama
                // continua sendo so' a linha).
                val locH = IntArray(2); header.getLocationOnScreen(locH)
                lp.gravity = android.view.Gravity.TOP or android.view.Gravity.END
                lp.leftMargin = 0
                lp.topMargin = locH[1] - locR[1] + (header.height - alturaRobo) / 2
                lp.rightMargin = (locR[0] + envoltorioTela.width) - (locH[0] + header.width) + (50 * headerDensity).toInt()
                roboTudoOk.layoutParams = lp
            }
        }
        fun roboNaLinha() { roboEmCasa = true; posicionarNaLinha() }
        fun posicionarRobo(x: Float, y: Float) {
            val root = envoltorioTela
            val locRaiz = IntArray(2); root.getLocationOnScreen(locRaiz)
            val lp = roboTudoOk.layoutParams as? FrameLayout.LayoutParams ?: return
            lp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
            lp.leftMargin = (x - desvioX - locRaiz[0]).toInt().coerceIn(0, (root.width - roboTudoOk.width).coerceAtLeast(0))
            lp.topMargin = (y - desvioY - locRaiz[1]).toInt().coerceIn(0, (root.height - roboTudoOk.height).coerceAtLeast(0))
            roboTudoOk.layoutParams = lp
        }
        val prepararRobo = Runnable {
            if (!roboArrastando) roboTudoOk.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start()
        }
        val levantarRobo = Runnable {
            roboArrastando = true
            roboTudoOk.animate().scaleX(1.12f).scaleY(1.12f).setDuration(130).start()
            posicionarRobo(dedoX, dedoY)
        }
        roboTudoOk.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    dedoX = ev.rawX; dedoY = ev.rawY
                    // A pegada e' medida aqui: o robo acompanha o DESLOCAMENTO do
                    // dedo, sem nunca pular para cima dele.
                    val loc = IntArray(2); v.getLocationOnScreen(loc)
                    desvioX = (ev.rawX - loc[0]).toInt(); desvioY = (ev.rawY - loc[1]).toInt()
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    relogioRobo.removeCallbacks(prepararRobo)
                    relogioRobo.removeCallbacks(levantarRobo)
                    relogioRobo.postDelayed(prepararRobo, 1500)
                    relogioRobo.postDelayed(levantarRobo, 3000)
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    dedoX = ev.rawX; dedoY = ev.rawY
                    if (roboArrastando) posicionarRobo(dedoX, dedoY)
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    relogioRobo.removeCallbacks(prepararRobo)
                    relogioRobo.removeCallbacks(levantarRobo)
                    if (roboArrastando) {
                        roboArrastando = false
                        roboEmCasa = false
                        v.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                    } else {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                        // Dois toques seguidos = de volta para a linha (casa).
                        val now = android.os.SystemClock.uptimeMillis()
                        if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && now - ultimaMarcacao < 400) {
                            ultimaMarcacao = 0
                            roboNaLinha()
                        } else {
                            ultimaMarcacao = now
                        }
                    }
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> true
            }
        }
        // Sem caixa e sem brilho: o quadrado com borda verde tinha o mesmo peso do
        // titulo do aplicativo, e os dois disputavam a atencao na mesma linha.
        header.addView(BotaoMenu(this).apply { setOnClickListener { abrirMenu() } }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL).apply { setMargins(0, 0, (2*headerDensity).toInt(), 0) })
        card.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pedidoPremiumHome = PedidoPremiumHome(this, { pago -> autoCheckPremium(pago) }) { solicitarPremium() }
        // Se esta mesma execucao ja consultou o servidor (ciclo de 6 h, VERIFICAR
        // ou o envio de um pedido), o cartao comeca com essa resposta -- sem
        // nenhuma requisicao nova ao abrir o aplicativo.
        PremiumOnline.recentResponse(applicationContext)?.let { runCatching { pedidoPremiumHome.recebeuPedido(it) } }
        card.addView(pedidoPremiumHome.view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (10*headerDensity).toInt() })
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
        // AbaAnimada segue o tema; o indicador (barra) é desenhado por AnimacaoAbas.
        // DUAS abas de verdade: INSTALACAO e CONEXOES, que trocam o conteudo do
        // cartao. ENVIOS, PERFIS e RECEBIMENTOS nunca foram painel -- abriam
        // janela por cima -- e agora sao os tres lancadores da fileira abaixo
        // (pedido de 09/12, opcao B: a fileira de abas e' a unica navegacao
        // principal, sem dois caminhos para o mesmo lugar).
        val installTab = AbaAnimada(this).apply { text = IdiomaWca.t(this@MainActivity, "INSTALAÇÃO"); isAllCaps = false }
        val connectTab = AbaAnimada(this).apply { text = IdiomaWca.t(this@MainActivity, "CONEXÕES"); isAllCaps = false }
        val abasTexto = listOf(installTab, connectTab)
        abasTexto.forEach { button ->
            button.minWidth = 0; button.minimumWidth = 0; button.minimumHeight = 0
            button.setPadding(EscalaTela.U(this, EscalaTela.RESPIRO_INTERNO_DP), 0,
                EscalaTela.U(this, EscalaTela.RESPIRO_INTERNO_DP), 0)
            button.maxLines = 1; button.isSingleLine = true; button.gravity = android.view.Gravity.CENTER
            button.includeFontPadding = false
        }

        tabs.addView(installTab, LinearLayout.LayoutParams(0, EscalaTela.U(this, 54f), 1f).apply {
            val vao = EscalaTela.U(this@MainActivity, EscalaTela.VAO_ENTRE_ABAS_DP)
            leftMargin = vao; rightMargin = vao
        })
        tabs.addView(connectTab, LinearLayout.LayoutParams(0, EscalaTela.U(this, 54f), 1f).apply {
            val vao = EscalaTela.U(this@MainActivity, EscalaTela.VAO_ENTRE_ABAS_DP)
            leftMargin = vao; rightMargin = vao
        })
        // A margem de baixo abre o respiro entre a fileira de abas e o conteúdo de
        // cada aba; sem ela o cartão de instalação ficava colado nas abas.
        //
        // A folga que existia aqui abria espaço para a queda das peças no efeito
        // dominó. Com a troca por mola (07/12) nada desce nem cresce para fora da
        // peça: as margens voltam ao valor de antes daquela animação.
        val folgaAbas = 0
        card.addView(tabs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (12*headerDensity).toInt() + folgaAbas
            bottomMargin = (16*headerDensity).toInt() + folgaAbas
        })
        // A fonte das abas sai da largura real de cada peça (ver EscalaTela):
        // todas terminam do mesmo tamanho e nenhuma fica cortada.
        EscalaTela.ajustarAbas(tabs, abasTexto)
        // Animação da troca de aba (desligável em Configurações > animações).
        val animator = AnimacaoAbas(this, listOf(installTab,connectTab),
            ::fundoAba, 0xffb5fb2a.toInt(), 0xffc0d5d9.toInt(), fundoAbaAtiva, fundoAbaComum)
        animacaoAbas = animator
        // As abas sao criadas pelo AnimacaoAbas e trocadas a cada toque: o
        // pintor generico nao mexe nelas (quem aplica o tema e' `aplicarFundo`,
        // dentro do AnimacaoAbas). Sem esta marca, ao voltar do segundo plano a
        // fileira voltava ao petroleo do projeto por alguns segundos.
        abasTexto.forEach { MarcaTema.mark(it) }
        // A barra do indicador entra no ViewOverlay da fileira: nao ocupa espaco no
        // layout (como filho do LinearLayout viraria mais uma coluna) e nao esconde
        // texto nenhum, porque fica nos 3 dp de baixo da peca.
        tabs.post {
            if (isFinishing || isDestroyed) return@post
            runCatching {
                tabs.overlay.clear()
                // O ViewGroupOverlay sobrecarrega add(View) e add(Drawable): o tipo
                // explicito evita a ambiguidade do compilador.
                val realce: View = animator.realce
                tabs.overlay.add(realce)
                animator.posicionarRealce(abaAtual.coerceIn(0,1))
            }
        }
        // Sem onda ao abrir: só a troca de aba anima (pedido de 07/12).
        tabs.post { if (isFinishing || isDestroyed) return@post; animator.repousar() }
        val panel = LayoutEspacado(this).apply { orientation = LinearLayout.VERTICAL }
        val connectionPanel = LayoutEspacado(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        val tarefasPanel=FrameLayout(this).apply { visibility=View.GONE }
        card.addView(panel); card.addView(connectionPanel)
        card.addView(tarefasPanel,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels*0.72f).toInt().coerceAtLeast((360*resources.displayMetrics.density).toInt())))
        // Abaixo do cartão principal: o resumo do que existe no aparelho e quatro
        // atalhos. Nasceu do print de 09/12 — a metade de baixo da tela ficava
        // vazia entre o cartão e o anel do WhatsApp. Nada aqui é contado "por
        // fora": são os mesmos perfis, envios e recebidos que as abas mostram.
        // Os dois blocos pertencem à aba INSTALAÇÃO -- o resumo repete números das
        // outras abas e os atalhos abrem justamente elas. Ficam FORA do cartão
        // (para respirar) mas dentro de um grupo que some junto com o painel de
        // instalação: no print de 09/12 (11:53) eles apareciam embaixo da aba
        // CONEXÕES, repetindo o que a própria aba já mostrava.
        val abaixoDoCartao = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Ordem pedida em 09/12 (13:47): primeiro as TELAS (sao navegacao), depois o
        // resumo (e' informacao). Antes o resumo vinha em cima e a fileira de
        // lancadores parecia um apendice do bloco de numeros.
        abaixoDoCartao.addView(AtalhosRapidos(this) { id ->
            // selecionarAba (e nao showTab direto): showTab e' uma funcao local
            // declarada mais abaixo, depois da fileira de abas. Este lambda roda
            // muito depois, quando o usuario toca, entao a referencia ja' vale.
            // So' o que NAO tem aba na fileira do cartao. "Perfis" e "Envios" saem
            // justamente porque as abas ja' estao ali a um toque (pedido de 09/12).
            // Abre a janela da tela escolhida como FOLHA logo abaixo da fileira de
            // abas (folhaDaAba): a aba continua visível e o resumo não some.
            when (id) {
                "envios" -> { if (exigirLicenca()) { abrirEnvios(); folhaDaAba(dialogoEnvios) } }
                "perfis" -> { if (exigirLicenca()) { abrirListaPerfis(); folhaDaAba(dialogoListaPerfis) } }
                "recebimentos" -> { if (exigirLicenca()) { abrirRecebimentos(); folhaDaAba(dialogoReceiver) } }
            }
            // Sem atualizar aqui: o resumo tem o proprio relogio (5 s). Atualizar
            // no toque fazia o numero velho piscar antes do novo.
            // Atualiza JA' no toque: sem isso o numero so' mudava no relogio de 5 s
            // e parecia travado (observacao de 09/12: "ta' funcionando, mas lento").
            runCatching { atualizarResumoApp(now = true) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (12*headerDensity).toInt() })
        // Resumo com uma cerquilha discreta: e' um bloco diferente dos lancadores.
        // O titulo "Resumo de hoje" sepera os dois grupos sem moldura extra.
        resumoApp = CartaoResumo(this)
        abaixoDoCartao.addView(resumoApp, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (10*headerDensity).toInt() })
        content.addView(abaixoDoCartao)
        fun showTab(index: Int) {
            require(index in 0..1)
            if (index == abaAtual && panel.visibility == View.VISIBLE && connectionPanel.visibility == View.GONE) return
            abaAtual = index; tabConexoes = index == 1
            runCatching { if (dialogoReceiver?.isShowing == true) dialogoReceiver?.dismiss() }
            runCatching { if (dialogoEnvios?.isShowing == true) dialogoEnvios?.dismiss() }
            runCatching { if (dialogoListaPerfis?.isShowing == true) dialogoListaPerfis?.dismiss() }
            panel.visibility = if (index == 0) View.VISIBLE else View.GONE
            abaixoDoCartao.visibility = View.VISIBLE
            connectionPanel.visibility = if (index == 1) View.VISIBLE else View.GONE
            val activePanel = if (index == 0) panel else connectionPanel
            activePanel.alpha=0f
            activePanel.translationY=0f
            activePanel.animate().alpha(1f).setDuration(220).start()
            abaPrincipal = index
            animator.definirAtiva(abaPrincipal, repetir = false)
        }
        /** Toque numa aba: o indicador desliza com mola e a tela abre/marca a escolhida. */
        fun toqueDaAba(index: Int) {
            if (index in 0..1) animator.toque(index)
            showTab(index)
            // Depois da mola, a barra volta exatamente ao começo da aba escolhida.
            tabs.postDelayed({ runCatching { animator.estabilizar() } }, 700L)
        }
        selecionarAba = { showTab(it) }; trocarAba = { showTab(if(it) 1 else 0) }
        animator.definirAtiva(0)
        atualizarResumoApp(now = true)
        // O resumo se atualiza sozinho a cada 5 s, junto com o relogio da tela.
        // Antes ele so' lia ao abrir o app e ao fechar as janelas: ativar um
        // perfil e voltar deixava o numero velho na tela (relato de 09/12).
        // A leitura e' pequena (arquivos locais) e roda no worker.
        relogioResumo = object : Runnable {
            override fun run() {
                if (!isFinishing && !isDestroyed) {
                    if (telaVisivel) atualizarResumoApp()
                    timer.postDelayed(this, 5000L)
                }
            }
        }.also { timer.post(it) }
        // O toque anima so a fileira (barra + pulso); a troca de tela acontece no
        // mesmo instante.
        installTab.setOnClickListener { toqueDaAba(0) }
        connectTab.setOnClickListener { toqueDaAba(1) }
        fun line(text: String, size: Float, color: Int): TextView = TextView(this).apply {
            this.text = IdiomaWca.t(this@MainActivity, text); textSize = size; setTextColor(color)
            val d = resources.displayMetrics.density
            setPadding(0, 0, 0, (12*d).toInt())
            panel.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        if (getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("armazenamento_externo", false)) {
            line("Existe uma instalação externa selecionada. Os arquivos não serão apagados.", 14f, 0xffd3eeee.toInt())
            Button(this).apply { text = IdiomaWca.t(this@MainActivity, "VOLTAR À PASTA INTERNA"); setOnClickListener { voltarPastaInterna() }; panel.addView(this) }
        }
        status = line("Verificando arquivos locais…", 14f, 0xffd3eeee.toInt())
        cartaoProgresso = CartaoProgresso(this)
        panel.addView(cartaoProgresso, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = (12 * resources.displayMetrics.density).toInt()
        })
        install = Button(this).apply {
            text = IdiomaWca.t(this@MainActivity, "INSTALAR API")
            setOnClickListener { startPreparation() }
            panel.addView(this)
        }
        apiStatus = line("Verificando processo local…", 14f, 0xffd3eeee.toInt())
        startApi = Button(this).apply {
            text = IdiomaWca.t(this@MainActivity, "INICIAR API")
            setOnClickListener { iniciarApi() }
            panel.addView(this)
        }
        primeiroStatus = line("", 14f, 0xff8aabb3.toInt()).apply { visibility = View.GONE }
        val d = resources.displayMetrics.density
        primeiroCampo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        primeiroCampo.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "NÚMERO DO TELEFONE"); Responsivo.tamanho(this, 11f); letterSpacing = .18f
            setTextColor(0xff78939f.toInt()); setPadding(0, (12*d).toInt(), 0, (7*d).toInt())
        })
        val caixaNumero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((14*d).toInt(), 0, (10*d).toInt(), 0)
            background = GradientDrawable().apply { cornerRadius = 10*d; setColor(0xff050c12.toInt()); setStroke((1*d).toInt().coerceAtLeast(1), 0xff1d5064.toInt()) }
        }
        val hashtag = TextView(this).apply { text = "#"; Responsivo.tamanho(this, 18f); setTextColor(0xff607d89.toInt()); setPadding(0, 0, (12*d).toInt(), 0) }
        caixaNumero.addView(hashtag)
        primeiroNumero = android.widget.EditText(this).apply {
            hint = IdiomaWca.t(this@MainActivity, "5581XXXXXXXX"); inputType = android.text.InputType.TYPE_CLASS_PHONE; setSingleLine()
            Responsivo.tamanho(this, 16f); setTextColor(0xffe7f3f2.toInt()); setHintTextColor(0xff6b8490.toInt())
            background = null; setPadding(0, (13*d).toInt(), 0, (13*d).toInt())
            filters = arrayOf(android.text.InputFilter.LengthFilter(18))
            onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
                caixaNumero.background = GradientDrawable().apply { cornerRadius = 10*d; setColor(if (focused) 0xff09212c.toInt() else 0xff050c12.toInt()); setStroke((1*d).toInt().coerceAtLeast(1), if (focused) 0xff0f9dcb.toInt() else 0xff1d5064.toInt()) }
                hashtag.setTextColor(if (focused) 0xff0f9dcb.toInt() else 0xff607d89.toInt())
            }
        }
        caixaNumero.addView(primeiroNumero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        primeiroCampo.addView(caixaNumero)
        primeiroNomeGrupo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        primeiroNomeGrupo.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "NOME DA SESSÃO (OPCIONAL)"); Responsivo.tamanho(this, 11f); letterSpacing = .12f
            setTextColor(0xff78939f.toInt()); setPadding(0, (14*d).toInt(), 0, (7*d).toInt())
        })
        val caixaNome = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((14*d).toInt(), 0, (10*d).toInt(), 0)
            background = GradientDrawable().apply { cornerRadius = 10*d; setColor(0xff050c12.toInt()); setStroke((1*d).toInt().coerceAtLeast(1), 0xff1d5064.toInt()) }
        }
        caixaNome.addView(TextView(this).apply { text = "•"; Responsivo.tamanho(this, 18f); setTextColor(0xff81ac84.toInt()); setPadding(0, 0, (12*d).toInt(), 0) })
        primeiroNome = android.widget.EditText(this).apply {
            hint = IdiomaWca.t(this@MainActivity, "Opcional"); setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            Responsivo.tamanho(this, 16f); setTextColor(0xffe7f3f2.toInt()); setHintTextColor(0xff6b8490.toInt())
            background = null; setPadding(0, (13*d).toInt(), 0, (13*d).toInt()); filters = arrayOf(android.text.InputFilter.LengthFilter(80))
        }
        caixaNome.addView(primeiroNome, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        caixaNome.addView(TextView(this).apply {
            text = "?"; contentDescription = IdiomaWca.t(this@MainActivity, "Ajuda sobre o nome da sessão"); Responsivo.tamanho(this, 15f); gravity = android.view.Gravity.CENTER
            setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt())); setPadding((10*d).toInt(), (8*d).toInt(), (10*d).toInt(), (8*d).toInt())
            setOnClickListener { DialogoWca.Builder(this@MainActivity).setTitle("Nome da sessão")
                .setMessage("Nome que o WhatsApp pode exibir em aparelhos conectados. Se deixar vazio, será usado WhatsConnectApi - Tasker.")
                .setPositiveButton("ENTENDI", null).show() }
        })
        primeiroNomeGrupo.addView(caixaNome)
        val erroNomeSessao = TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "Nome inválido. Evite aspas, barras e cifrão.")
            Responsivo.tamanho(this, 13f); setTextColor(if (TemaWca.paleta(this@MainActivity).claro) 0xffaa141e.toInt() else 0xffff7070.toInt()); visibility = View.GONE
            setPadding(0, (4*d).toInt(), 0, 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        primeiroNomeGrupo.addView(erroNomeSessao)
        primeiroNome.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { erroNomeSessao.visibility = View.GONE }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        primeiroCampo.addView(primeiroNomeGrupo); panel.addView(primeiroCampo)
        primeiroBotao = Button(this).apply {
            text = IdiomaWca.t(this@MainActivity, "INSTALAR AGORA"); visibility = View.GONE; setOnClickListener {
                val phone = primeiroNumero.text.toString().filter { it.isDigit() }
                if (podeInstalarPrimeira() && phone.length in 12..13) {
                    val name = primeiroNome.text.toString().trim()
                    if (!ApiLocal.nomeSessaoValido(name)) {
                        erroNomeSessao.visibility = View.VISIBLE; return@setOnClickListener
                    }
                    primeiroBotao.isEnabled = false
                    conexoes.iniciarPrimeiraConexao(phone, name, { podeInstalarPrimeira() }) { text -> primeiroStatus.visibility = View.VISIBLE; primeiroStatus.text = text }
                }
            }; panel.addView(this)
        }
        // Aviso de versao nova na propria aba: a notificacao aparece uma vez e pode
        // ser dispensada; este cartao continua visivel ate a atualizacao.
        cartaoAtualizacao = CartaoAtualizacao(this).apply { visibility = View.GONE }
        panel.addView(cartaoAtualizacao, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (12*d).toInt() })
        resumoInstalacao = CartaoEstadoInstalacao(this).apply { visibility = View.GONE }
        resumoInstalacao.aoAlternarRobo = { ok ->
            val tem = MidiasWca.file(this@MainActivity, "video/robot-ok.mp4") != null ||
                MidiasWca.file(this@MainActivity, "images/robot-ok.gif") != null
            roboTudoOk.visibility = if (ok && tem) View.VISIBLE else View.GONE
            // So' recompoe a posicao quando ele esta' EM CASA: o que o usuario
            // arrastou fica onde ele soltou (20/12, segunda rodada).
            if (ok && tem && roboEmCasa) roboNaLinha()
            // Vigia: visivel mas sem midia carregada = recarrega do zero.
            if (ok && tem && !roboTudoOk.pronto()) {
                roboTudoOk.load(
                    MidiasWca.file(this@MainActivity, "video/robot-ok.mp4")
                        ?: MidiasWca.file(this@MainActivity, "images/robot-ok.gif"))
            }
        }
        resumoInstalacao.aoRecarregarMidias = {
            roboTudoOk.load(
                MidiasWca.file(this@MainActivity, "video/robot-ok.mp4")
                    ?: MidiasWca.file(this@MainActivity, "images/robot-ok.gif"))
        }
        panel.addView(resumoInstalacao, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (12*d).toInt() })
        primeiroNumero.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { atualizarPrimeiraTela() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        conexoes = Conexoes(this, connectionPanel, worker, avatarWorker, { devices -> atualizarResumoDispositivos(devices) }) { trocarAba?.invoke(true) }
        // As midias do repositorio se atualizam sozinhas ao abrir o app (18/12):
        // arquivo novo la' == arquivo novo aqui, sem reinstalar nada.
        worker.execute {
            runCatching { MidiasWca.baixarTudo(applicationContext) }
            runCatching { SomCliques.preparar(applicationContext) }
            ui { if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias() }
        }
        premium.render()
        permissionSection = LayoutEspacado(this).apply {
            orientation = LinearLayout.VERTICAL
            panel.addView(this)
        }
        // 22/12 (pedido): tela SO' de permissoes enquanto faltar qualquer
        // permissao base -- "como geralmente os aplicativos fazem". Nela ve-se
        // apenas o passo atual ("Etapa X/Y" + botao); INSTALAR API, Telas,
        // "Resumo de hoje" e o cartao do Premium ficam escondidos ate conceder
        // tudo, e a tela some sozinha quando as permissoes chegam (a rotina de
        // permissoes roda de novo ao voltar das configuracoes do Android).
        telaPermissoes = LayoutEspacado(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, (26 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        content.addView(telaPermissoes, 0)
        telaPermissoesAtiva = { ativa ->
            val target = if (ativa) telaPermissoes else panel
            if (permissionSection.parent !== target) {
                (permissionSection.parent as? ViewGroup)?.removeView(permissionSection)
                target.addView(permissionSection)
            }
            telaPermissoes.visibility = if (ativa) View.VISIBLE else View.GONE
            premiumPanel.visibility = if (ativa) View.GONE else View.VISIBLE
            card.visibility = if (ativa) View.GONE else View.VISIBLE
            abaixoDoCartao.visibility = if (ativa) View.GONE else View.VISIBLE
        }
        runCatching { ControleLicenca.agendar(applicationContext) }
        Notificacoes.preparar(this)
        Notificacoes.manager(this).cancel(1001) // Remove aviso pontual de versões anteriores.
        atualizarPermissoes()
        overlay = FrameLayout(this)
        envoltorioTela.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val telaRolagem = ScrollView(this).apply { isFillViewport = true; addView(envoltorioTela) }
        overlay.addView(telaRolagem)
        val configDensity = resources.displayMetrics.density
        val configApp = android.widget.ImageView(this).apply {
            setImageResource(com.wca.independente.R.drawable.ic_ajustes_wca)
            setColorFilter(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt()))
            setPadding((12*configDensity).toInt(), (12*configDensity).toInt(), (12*configDensity).toInt(), (12*configDensity).toInt())
            background = GradientDrawable().apply { cornerRadius=12*configDensity; setColor(0xff0b2028.toInt()); setStroke((1*configDensity).toInt().coerceAtLeast(1), 0xff416b59.toInt()) }
            contentDescription = IdiomaWca.t(this@MainActivity, "Configurações do aplicativo")
            isClickable = true; isFocusable = true; setOnClickListener { ConfiguracoesApp.abrir(this@MainActivity) }
        }
        val configParams = FrameLayout.LayoutParams((48*configDensity).toInt(), (48*configDensity).toInt(), android.view.Gravity.TOP or android.view.Gravity.END).apply { topMargin=(6*configDensity).toInt(); marginEnd=(16*configDensity).toInt() }
        overlay.addView(configApp, configParams)
        // 1.1.48: o icone do Android vira irmao do botao de configuracoes, fixo
        // no canto superior esquerdo, "la em cima mesmo" (pedido de 17/12 18:55).
        // O bloco de detalhes abre POR CIMA do conteudo (overlay): nada da tela
        // e' empurrado para baixo quando ele expande.
        val infoParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.START).apply { topMargin=(6*configDensity).toInt(); marginStart=(16*configDensity).toInt() }
        overlay.addView(infoAparelho, infoParams)
        overlay.setOnApplyWindowInsetsListener { _, insets ->
            configParams.topMargin = insets.systemWindowInsetTop + (6*configDensity).toInt()
            configApp.layoutParams = configParams
            infoParams.topMargin = insets.systemWindowInsetTop + (6*configDensity).toInt()
            infoAparelho.layoutParams = infoParams
            insets
        }
        val footer = TextView(this).apply {
            // Discreto de proposito: repetia o nome que ja' esta' no cartao Premium e,
            // em lima negrito, era o elemento mais forte do rodape da tela.
            text = "Andredye Oliveira Melo"; gravity = android.view.Gravity.CENTER; Responsivo.tamanho(this, 12.5f)
            setTextColor(TemaWca.adaptar(this@MainActivity, 0xff78939f.toInt(), true)); letterSpacing = .09f
        }
        val footerParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM)
        footerParams.bottomMargin = (15 * resources.displayMetrics.density).toInt(); overlay.addView(footer, footerParams)
        // O anel do WhatsApp no FIM DO CONTEUDO (21/12): ele era fixo na janela e
        // "quando rola a pagina fica ali por cima das informacoes". Agora mora
        // dentro do conteudo e rola junto com a tela, como todo o resto.
        val logo = LogoWhatsAnimado(this)
        root.addView(logo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (74 * configDensity).toInt()).apply {
            topMargin = (10 * configDensity).toInt()
        })
        warnings = Avisos(this, overlay) { visivel ->
            if (visivel != avisoPublicoVisivel) {
                val delta = (120 * resources.displayMetrics.density).toInt() * if (visivel) 1 else -1
                avisoPublicoVisivel = visivel
                root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, (root.paddingBottom + delta).coerceAtLeast(0))
            }
        }
        setContentView(overlay)
        TemaWca.instalarEm(overlay)
        // O robo mora solto sobre a tela e SEMPRE nasce na linha do diagrama
        // (20/12: nada de lembrar posicao antiga -- a casa e' a linha).
        envoltorioTela.addView(roboTudoOk, FrameLayout.LayoutParams(
            (40 * headerDensity).toInt(), (40 * headerDensity).toInt(),
            android.view.Gravity.TOP or android.view.Gravity.END).apply {
            rightMargin = (50 * headerDensity).toInt()
            topMargin = (8 * headerDensity).toInt()
        })
        roboNaLinha()
        val reposicionarRobo = {
            if (roboEmCasa && !roboArrastando) posicionarNaLinha()
        }
        header.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reposicionarRobo() }
        // Cinto de seguranca (21/12): com o robo dentro do conteudo ele ja' rola
        // junto com a tela; o re-posicionamento so' recompoe a CASA em mudancas
        // de layout/zoom.
        telaRolagem.setOnScrollChangeListener { _, _, _, _, _ -> reposicionarRobo() }
        // O cartao do diagrama muda de tamanho quando a pagina mede; refaz tambem.
        resumoInstalacao.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reposicionarRobo() }
        resumoInstalacao.aoPaginaPronta = { reposicionarRobo() }
        // Vigia do robo (19/12): independente do diagrama e do poll, a cada 2 s
        // confere se ele deve aparecer e se o video esta' rodando de verdade --
        // foi o que faltou quando o app voltava dos recentes sem o robo.
        val vigiaRobo = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                val ok = ::resumoInstalacao.isInitialized && resumoInstalacao.tudoOk()
                val tem = MidiasWca.file(this@MainActivity, "video/robot-ok.mp4") != null ||
                    MidiasWca.file(this@MainActivity, "images/robot-ok.gif") != null
                roboTudoOk.visibility = if (ok && tem) View.VISIBLE else View.GONE
                if (ok && tem && !roboTudoOk.estaTocando()) {
                    roboTudoOk.load(
                        MidiasWca.file(this@MainActivity, "video/robot-ok.mp4")
                            ?: MidiasWca.file(this@MainActivity, "images/robot-ok.gif"))
                }
                timer.postDelayed(this, 2000)
            }
        }
        timer.postDelayed(vigiaRobo, 2000)
        roboTudoOk.load(
            MidiasWca.file(this@MainActivity, "video/robot-ok.mp4")
                ?: MidiasWca.file(this@MainActivity, "images/robot-ok.gif"))
        // Uma passada depois da medição: nenhum rótulo cortado nem título sobreposto.
        overlay.post { AjusteTexto.apply(overlay) }
        // Gancho global: todo TextView/Button/hint da tela (inclusive os criados
        // depois) e' passado pelo catalogo. Ver TraducaoGlobal.
        TraducaoGlobal.turnOn(overlay)
        worker.execute {
            // 16/12: "Verificando processo local..." e "Verificando arquivos locais..."
            // ficavam parados juntos. O estado do processo e' rapido e sai primeiro;
            // a verificacao dos arquivos (SHA-256) continua atras, com o veredito depois.
            val api = ApiLocal.status(applicationContext)
            ui { setApiStatus(api) }
            val pronto = runCatching { Preparacao.pastaPreparada(applicationContext) != null }.getOrDefault(false)
            ui {
                atualizarInstalacao(pronto)
                val pausado = getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false)
                if (pronto && !pausado && !api.startsWith("API ONLINE")) iniciarApi()
                else if (pronto && !pausado) { runCatching { ServicoApi.start(this) }; getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("wca_ligado", true).apply() }
                if (pausado && arquivosPronto == true) apiStatus.text = IdiomaWca.t(this@MainActivity, "WCA desabilitado.")
            }
        }
        timer.postDelayed(poll, 5000)
        // 17/12: pinta o último veredito sem esperar as verificações — a tela não
        // nasce mais em "Verificando..." a cada recriação (o worker confirma logo
        // em seguida e corrige, se o estado mudou).
        VereditoInicio.pronto?.let { atualizarInstalacao(it) }
        VereditoInicio.api?.let { msg ->
            val online = msg.startsWith("API ONLINE")
            apiStatus.text = if (online) "" else IdiomaWca.t(this, msg)
            apiStatus.visibility = if (online || arquivosPronto != true) View.GONE else View.VISIBLE
        }
    }
    /**
     * Números do resumo: perfis ativos, envios salvos e recebidos guardados.
     * A leitura mexe em banco e arquivos, então roda no worker; a tela só recebe
     * o resultado pronto. Falha em qualquer um dos três vira 0 — o resumo é
     * informativo e nunca deve derrubar a tela.
     */
    private fun atualizarResumoApp(now: Boolean = false) {
        if (!::resumoApp.isInitialized) return
        // Cada pedido leva um numero. Se o tique de 5 s e um toque do usuario
        // leem ao mesmo tempo, a leitura que termina por ULTIMO e' a que vale;
        // sem isso o numero antigo podia cair por cima do novo (a "lentidao"
        // que sobrava era um valor velho reaplicado).
        val pedido = ++resumoLeitura
        worker.execute {
            val perfis = runCatching {
                // listar() devolve um OBJETO {"versao":1,"fluxos":[...]} -- nao um
                // array. Lido como array, a excecao caia no getOrDefault(0) e o
                // resumo mostrava "0 perfis ativos" mesmo com perfil ligado
                // (print de 09/12, 12:46).
                val doc = org.json.JSONObject(com.wca.independente.tarefas.ArmazenamentoFluxos.listar(applicationContext))
                val arr = doc.optJSONArray("flows") ?: org.json.JSONArray()
                // ESTADO REAL do interruptor: so' conta o que esta' com ativo=true.
                // Contar perfil sem o campo como ativo fazia o resumo dizer "1"
                // com o botao visivelmente desligado (print de 09/12, 13:47).
                // Leitura tolerante (aceita "true" como texto), sem inventar valor.
                fun ativoDe(item: org.json.JSONObject?): Boolean {
                    val v = item?.opt("active") ?: return false
                    return when (v) {
                        is Boolean -> v
                        is String -> v.trim().equals("true", true)
                        is Number -> v.toInt() != 0
                        else -> false
                    }
                }
                (0 until arr.length()).count { ativoDe(arr.optJSONObject(it)) }
            }.getOrDefault(0)
            val envios = runCatching {
                org.json.JSONArray(com.wca.independente.tarefas.ArmazenamentoEnvios.listar(applicationContext)).length()
            }.getOrDefault(0)
            // "Recebidas hoje": a data LOCAL gravada em cada evento. Evento antigo,
            // sem o campo, entra pela data de recebimento convertida para o fuso do
            // aparelho (nada de comparar UTC: no Brasil virada errada por 3 h).
            // 11/12, 10:54: o relogio de 5 s da tela inicial reabria e reparseava o
            // historico inteiro (ate' 32 MB, 443 ms medidos) so' para contar o dia. A
            // contagem agora mora no indice: mesma resposta, sem tocar na fita.
            val recebidos = runCatching {
                com.wca.independente.receiver.HistoricoReceiver.recebidasHoje(applicationContext)
            }.getOrDefault(0)
            // "Chamadas recebidas" (pedido de 21/12): chamadas de HOJE no log da
            // caixa postal, a mesma lista que a tela da caixa postal mostra. So'
            // existe com a caixa postal ativa; fora disso a coluna some (null).
            val chamadas: Int? = runCatching {
                if (!com.wca.independente.receiver.RegistroChamadas.caixaAtivaAgora(applicationContext)) null
                else {
                    val hoje = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM"))
                    val arr = com.wca.independente.receiver.RegistroChamadas.listar(applicationContext)
                    (0 until arr.length()).count {
                        (arr.optJSONObject(it)?.optString("data") ?: "").startsWith(hoje)
                    }
                }
            }.getOrNull()
            ui { if (::resumoApp.isInitialized && pedido == resumoLeitura) resumoApp.update(perfis, envios, recebidos, chamadas) }
        }
    }

    /**
     * Fundo das abas (escolha do usuario na 1.0.75): petroleo, a mesma familia da
     * borda das abas, sem nada de amarelo. A ativa e' um petroleo mais claro que o
     * das demais, e o brilho da animacao clareia as duas sem sair desse tom.
     * Antes era #08121c, quase a cor do cartao: a peca sumia e so sobrava a borda.
     */
    private val fundoAbaAtiva = 0xff0e2a33.toInt()
    private val fundoAbaComum = 0xff0a1a22.toInt()
    private fun fundoAba(ativa: Boolean): GradientDrawable = GradientDrawable().apply {
        cornerRadius = 9f * resources.displayMetrics.density
        setColor(if (ativa) fundoAbaAtiva else fundoAbaComum)
        setStroke((2f * resources.displayMetrics.density).toInt().coerceAtLeast(2), if(ativa) TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt()) else if(TemaWca.selecionado(this@MainActivity)=="padrao") 0xff4e8a98.toInt() else TemaWca.paleta(this@MainActivity).borda)
    }
    private fun elementoInterativo(view: View, x: Float, y: Float): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val pos = IntArray(2); view.getLocationOnScreen(pos)
        if (x < pos[0] || y < pos[1] || x > pos[0] + view.width || y > pos[1] + view.height) return false
        if (view is Button || view is android.widget.EditText || view is android.widget.Spinner || view is android.webkit.WebView) return true
        if (view is ViewGroup) for (i in view.childCount-1 downTo 0) if (elementoInterativo(view.getChildAt(i), x, y)) return true
        return false
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!roboArrastando) SomCliques.naJanela(this, window, event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = event.rawX; swipeY = event.rawY
                swipeAtivo = !elementoInterativo(window.decorView, swipeX, swipeY)
            }
            MotionEvent.ACTION_MOVE -> if (swipeAtivo) {
                val dx = event.rawX - swipeX; val dy = event.rawY - swipeY
                val density = resources.displayMetrics.density
                if (kotlin.math.abs(dy) > 60*density && kotlin.math.abs(dy) > kotlin.math.abs(dx)) swipeAtivo = false
                else if (kotlin.math.abs(dx) >= 115*density && kotlin.math.abs(dx) > kotlin.math.abs(dy)*1.3f) {
                    swipeAtivo = false
                    if (dx < 0 && abaAtual < 1) selecionarAba?.invoke(abaAtual+1)
                    else if (dx > 0 && abaAtual > 0) selecionarAba?.invoke(abaAtual-1)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> swipeAtivo = false
            MotionEvent.ACTION_POINTER_DOWN -> swipeAtivo = false
        }
        return super.dispatchTouchEvent(event)
    }
    // ------------------------------------------------------------------ Flash de teste

    /**
     * Mostra o cartão do Flash sobre a tela atual.
     *
     * Chamado na thread principal pelo FlashEventos. Devolve false quando não há
     * como exibir agora (tela saindo de cena ou outro cartão já visível): nesse
     * caso o FlashEventos segue pela notificação.
     *
     * O cartão cobre ~80% da tela, tem o tempo definido no perfil (ou nas
     * Configurações, no modo global) e um botão FECHAR. Ao terminar, avisa o
     * FlashEventos para o próximo da fila aparecer.
     */
    /**
     * Ponte entre a fila (que roda no serviço/receiver) e a tela.
     *
     * O FlashEventos pode chamar da thread que atendeu o webhook; montar views
     * fora da thread principal derruba o app. Aqui a montagem é sempre agendada
     * para a principal. Devolve false (e a fila cai na notificação) quando a
     * tela não está à vista.
     */
    private fun exibirFlashDaFila(cartao: com.wca.independente.flash.FlashEventos.Cartao): Boolean {
        if (!telaVisivel || isFinishing || isDestroyed) return false
        if (Looper.myLooper() == Looper.getMainLooper()) return exibirFlash(cartao)
        runOnUiThread { if (telaVisivel) exibirFlash(cartao) }
        return true
    }

    /** Mesma cor com 60% de opacidade (rótulos secundários do cartão). */
    private fun fraco(cor: Int): Int = (cor and 0x00FFFFFF) or 0x99000000.toInt()

    private fun exibirFlash(cartao: com.wca.independente.flash.FlashEventos.Cartao): Boolean {
        if (isFinishing || isDestroyed || !::overlay.isInitialized) return false
        if (flashAtual != null) return false
        flashAtual = cartao
        // A fila usa isto para saber se desligar o modo global deve fechar ESTE cartão.
        com.wca.independente.flash.FlashEventos.marcarCartaoNaTela(cartao.key)
        val densidade = resources.displayMetrics.density
        fun dp(v: Int) = (v * densidade).toInt()

        val cardFrame = FrameLayout(this).apply {
            setBackgroundColor(0xB3071018.toInt())
            isClickable = true
        }
        val corFundo = runCatching { android.graphics.Color.parseColor(cartao.background) }.getOrDefault(0xFF0A1822.toInt())
        val corTexto = runCatching { android.graphics.Color.parseColor(cartao.text) }.getOrDefault(0xFFE8F6F5.toInt())
        val corDestaque = runCatching { android.graphics.Color.parseColor(cartao.cor) }.getOrDefault(0xFFB5FB2A.toInt())

        val cartaoView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(corFundo)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), corDestaque)
            }
            setPadding(dp(18), dp(16), dp(18), dp(14))
        }

        // Cabeçalho: segurar e arrastar move o cartão pela tela.
        val tituloFlash = TextView(this).apply {
            text = cartao.title
            Responsivo.tamanho(this, 17f)
            setTextColor(corDestaque)
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 2
            isClickable = true
        }
        var deslocX = 0f
        var deslocY = 0f
        val arrastarFlash = android.view.View.OnTouchListener arrastar@ { _, evento ->
            val box = flashCaixa ?: return@arrastar false
            val params = box.layoutParams as? FrameLayout.LayoutParams ?: return@arrastar false
            when (evento.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    deslocX = evento.rawX - params.leftMargin
                    deslocY = evento.rawY - params.topMargin
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Convergência: a gravidade vira TOP|START para o arrasto valer.
                    params.gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    params.leftMargin = (evento.rawX - deslocX).toInt()
                    params.topMargin = (evento.rawY - deslocY).toInt()
                    box.layoutParams = params
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dm = resources.displayMetrics
                    com.wca.independente.flash.FlashEventos.definirPosicao(
                        applicationContext,
                        (params.leftMargin + box.width / 2f) / dm.widthPixels,
                        (params.topMargin + box.height / 2f) / dm.heightPixels
                    )
                    true
                }
                else -> false
            }
        }
        // Barra de arrasto + linha: o cabeçalho não era reconhecível como área
        // para mover (ficava tudo da mesma cor).
        val barraFlash = TextView(this).apply {
            text = "≡"
            Responsivo.tamanho(this, 15f)
            setTextColor(corDestaque)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, dp(8), 0)
            contentDescription = t("Arraste para mover")
        }
        tituloFlash.setOnTouchListener(arrastarFlash)
        barraFlash.setOnTouchListener(arrastarFlash)
        val linhaCabecalho = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(barraFlash)
            addView(tituloFlash, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        cartaoView.addView(linhaCabecalho)
        cartaoView.addView(android.view.View(this).apply {
            setBackgroundColor((corDestaque and 0x00FFFFFF) or 0x55000000)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(2) })
        cartaoView.addView(TextView(this).apply {
            text = t("Flash de teste")
            Responsivo.tamanho(this, 11f)
            setTextColor(fraco(corTexto))
            setPadding(0, dp(2), 0, dp(10))
        })

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // ---- prévia da mídia (mesma miniatura da aba RECEBIMENTOS)
        val preview = com.wca.independente.flash.FlashEventos.miniatura(this, cartao.image)
        if (preview != null) {
            val image = android.widget.ImageView(this).apply {
                setImageBitmap(preview)
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply { setColor(0x22000000); cornerRadius = dp(10).toFloat() }
                contentDescription = t("Miniatura da mídia")
            }
            val quadro = FrameLayout(this).apply { addView(image) }
            if (cartao.midia == "Video" || cartao.midia == "VideoNote") {
                quadro.addView(com.wca.independente.PlayMarcador(this, corDestaque),
                    FrameLayout.LayoutParams(dp(36), dp(36), android.view.Gravity.CENTER))
            }
            // 160dp (era 96dp): com a miniatura de 512 px, este tamanho aparece
            // nítido em qualquer densidade. Continua sem ocupar o cartão inteiro.
            body.addView(quadro, LinearLayout.LayoutParams(dp(160), dp(160)).apply { bottomMargin = dp(10) })
        }
        for ((label, valor) in cartao.rows) {
            val row = TextView(this).apply {
                // rotulo vazio = texto livre da tarefa, sem prefixo (16/12)
                text = if (label.isEmpty()) valor else "$label: $valor"
                Responsivo.tamanho(this, 13f)
                setTextColor(corTexto)
                setTextIsSelectable(true) // dá para copiar o ID do evento no teste
                setPadding(0, dp(3), 0, dp(3))
            }
            body.addView(row)
        }
        val rolagem = ScrollView(this).apply {
            addView(body)
            // O cartão todo fica em 80% da tela; o corpo rola quando o evento é longo.
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        // ---- JSON completo: copiar e expandir (mesmo recurso da janela flutuante)
        if (cartao.json.isNotBlank()) {
            val jsonVista = TextView(this).apply {
                text = cartao.json
                Responsivo.tamanho(this, 11f)
                setTextColor(corTexto)
                setTextIsSelectable(true)
                typeface = android.graphics.Typeface.MONOSPACE
                visibility = View.GONE
                setPadding(0, dp(4), 0, dp(4))
            }
            val abrirJson = TextView(this).apply {
                text = t("Expandir JSON")
                Responsivo.tamanho(this, 12f)
                setTextColor(corDestaque)
                gravity = android.view.Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                isClickable = true
            }
            val copiarJson = TextView(this).apply {
                text = t("Copiar")
                Responsivo.tamanho(this, 12f)
                setTextColor(corDestaque)
                gravity = android.view.Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                isClickable = true
            }
            abrirJson.setOnClickListener {
                val abrir = jsonVista.visibility != View.VISIBLE
                jsonVista.visibility = if (abrir) View.VISIBLE else View.GONE
                abrirJson.text = t(if (abrir) "Recolher JSON" else "Expandir JSON")
            }
            copiarJson.setOnClickListener {
                runCatching {
                    val area = getSystemService(android.content.ClipboardManager::class.java)
                    area.setPrimaryClip(android.content.ClipData.newPlainText("Flash WCA", cartao.json))
                    AvisoCurto.show(this, t("JSON copiado"))
                }
            }
            val linhaJson = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(abrirJson, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(copiarJson, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            body.addView(jsonVista)
            body.addView(linhaJson)
        }
        cartaoView.addView(rolagem)

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, dp(10), 0, 0)
        }
        // Modo global: o mesmo cartão permite desligar o "todo evento recebido".
        if (com.wca.independente.flash.FlashEventos.podeDesligar(cartao)) {
            footer.addView(TextView(this).apply {
                text = t("DESLIGAR")
                Responsivo.tamanho(this, 11.5f)
                setTextColor(corDestaque)
                gravity = android.view.Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(0x22000000); cornerRadius = dp(9).toFloat(); setStroke(dp(1), corDestaque)
                }
                contentDescription = t("Desligar o Flash de todo evento recebido")
                setOnClickListener {
                    // Fecha este cartão (limparFilaGlobal) e limpa a fila global.
                    com.wca.independente.flash.FlashEventos.desligarDoCartao(applicationContext)
                    encerrarFlash()
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(8) })
        }
        val contagem = TextView(this).apply {
            text = cartao.segundos.toString() + "s"
            Responsivo.tamanho(this, 11f)
            setTextColor(fraco(corTexto))
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        footer.addView(contagem)
        footer.addView(Button(this).apply {
            text = t("FECHAR")
            setTextColor(corDestaque)
            background = GradientDrawable().apply {
                setColor(0x00000000)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), corDestaque)
            }
            setOnClickListener { encerrarFlash() }
        })
        // Alça de redimensionar: segurar e arrastar muda a altura do cartão e
        // guarda o tamanho para os próximos flashes (FlashEventos.definirAltura).
        val alca = TextView(this).apply {
            text = "⤡"
            Responsivo.tamanho(this, 16f)
            setTextColor(corDestaque)
            gravity = android.view.Gravity.CENTER
            setPadding(dp(12), dp(4), dp(4), dp(4))
            contentDescription = t("Arraste para redimensionar")
            setOnTouchListener { v, evento ->
                when (evento.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(1.2f).scaleY(1.2f).setDuration(80).start()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        // Arrastar para baixo e/ou para a direita aumenta: largura
                        // e altura mudam juntas (dois eixos).
                        val canto = IntArray(2).also { cartaoView.getLocationOnScreen(it) }
                        val dm = resources.displayMetrics
                        aplicarTamanhoFlash(
                            (evento.rawX - canto[0]) / dm.widthPixels,
                            (evento.rawY - canto[1]) / dm.heightPixels
                        )
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                        flashCaixa?.let { box ->
                            val dm = resources.displayMetrics
                            com.wca.independente.flash.FlashEventos.definirTamanho(
                                applicationContext,
                                box.layoutParams.width.toFloat() / dm.widthPixels,
                                box.layoutParams.height.toFloat() / dm.heightPixels
                            )
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        footer.addView(alca)
        cartaoView.addView(footer)
        flashCaixa = cartaoView

        // O tamanho vem do que o usuário deixou da última vez (80% na primeira).
        val fracao = com.wca.independente.flash.FlashEventos.height(this)
        val fracaoLargura = com.wca.independente.flash.FlashEventos.width(this)
        val dmFlash = resources.displayMetrics
        val larguraFlash = (dmFlash.widthPixels * fracaoLargura).toInt()
        val alturaFlash = (dmFlash.heightPixels * fracao).toInt()
        // Posição salva: o centro do cartão, como no arrasto.
        val centroX = dmFlash.widthPixels * com.wca.independente.flash.FlashEventos.posicaoX(this)
        val centroY = dmFlash.heightPixels * com.wca.independente.flash.FlashEventos.posicaoY(this)
        val params = FrameLayout.LayoutParams(
            larguraFlash, alturaFlash,
            android.view.Gravity.TOP or android.view.Gravity.START
        )
        params.leftMargin = (centroX - larguraFlash / 2f).toInt().coerceIn(0, maxOf(0, dmFlash.widthPixels - larguraFlash))
        params.topMargin = (centroY - alturaFlash / 2f).toInt().coerceIn(0, maxOf(0, dmFlash.heightPixels - alturaFlash))
        cardFrame.addView(cartaoView, params)
        overlay.addView(cardFrame, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        flashView = cardFrame

        // A janela inteira é 80% da tela; o cartão preenche esse espaço.
        // Contagem visível (5s, 4s, 3s...) e fechamento no zero.
        val restante = intArrayOf(cartao.segundos)
        fun passo() {
            restante[0] -= 1
            if (restante[0] <= 0) { encerrarFlash(); return }
            contagem.text = restante[0].toString() + "s"
            flashTimer.postDelayed({ passo() }, 1000L)
        }
        flashTimer.removeCallbacksAndMessages(null)
        flashTimer.postDelayed({ passo() }, 1000L)
        return true
    }

    /** Aplica o tamanho arrastado na alça, nos dois eixos, dentro dos limites. */
    private fun aplicarTamanhoFlash(fracaoLargura: Float, fracaoAltura: Float) {
        val box = flashCaixa ?: return
        val dm = resources.displayMetrics
        val width = (dm.widthPixels * fracaoLargura).toInt().coerceIn(
            (dm.widthPixels * com.wca.independente.flash.FlashEventos.LARGURA_MINIMA).toInt(),
            (dm.widthPixels * com.wca.independente.flash.FlashEventos.LARGURA_MAXIMA).toInt()
        )
        val height = (dm.heightPixels * fracaoAltura).toInt().coerceIn(
            (dm.heightPixels * com.wca.independente.flash.FlashEventos.ALTURA_MINIMA).toInt(),
            (dm.heightPixels * com.wca.independente.flash.FlashEventos.ALTURA_MAXIMA).toInt()
        )
        val params = box.layoutParams as? FrameLayout.LayoutParams ?: return
        if (params.width == width && params.height == height) return
        params.width = width
        params.height = height
        box.layoutParams = params
    }

    /** Fecha o cartão atual e libera o próximo da fila. */
    private fun encerrarFlash() {
        val cartao = flashAtual ?: return
        fecharFlash()
        // O cartão saiu da tela: o aviso correspondente não precisa mais ficar na
        // barra (com o app aberto ele seria um resto do mesmo evento).
        runCatching {
            getSystemService(android.app.NotificationManager::class.java)
                ?.cancel(cartao.key.hashCode())
        }
        com.wca.independente.flash.FlashEventos.concluido(applicationContext, cartao)
    }

    private fun fecharFlash() {
        flashTimer.removeCallbacksAndMessages(null)
        flashAtual = null
        (flashView?.parent as? ViewGroup)?.removeView(flashView)
        flashView = null
        flashCaixa = null
    }

    private fun iniciarAviso() {
        avisoTimer.removeCallbacks(cicloAviso)
        if (apiOnlineReported && telaVisivel && !verificacaoConexaoEmAndamento) avisoTimer.post(cicloAviso)
    }
    private fun pararAviso() {
        geracaoAviso++
        avisoTimer.removeCallbacks(cicloAviso)
        if (::resumoInstalacao.isInitialized) resumoInstalacao.verificando(false)
    }
    private fun voltarPastaInterna() {
        DialogoWca.Builder(this).setTitle("Voltar à pasta interna?")
            .setMessage("A API será parada e a instalação interna anterior voltará a ser selecionada. As sessões da pasta externa não serão movidas nem apagadas. Reabra o aplicativo após a alteração.")
            .setNegativeButton("CANCELAR", null).setPositiveButton("VOLTAR") { _, _ ->
                stopService(Intent(this, ServicoApi::class.java))
                install.isEnabled = false; startApi.isEnabled = false
                worker.execute {
                    val stopped = runCatching { ApiLocal.pararParaTroca() }.getOrDefault(false)
                    val ok = stopped && getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("armazenamento_externo", false).remove("prepared_release_id").commit()
                    ui {
                        install.isEnabled = true; startApi.isEnabled = true
                        status.text = if (ok) "Pasta interna selecionada. Reabra o aplicativo; nenhum file foi apagado." else "Não foi possível alterar a pasta. Nenhum arquivo foi apagado."
                        status.visibility = View.VISIBLE
                        apiStatus.text = IdiomaWca.t(this@MainActivity, "API parada.")
                    }
                }
            }.show()
    }
    private fun todasPermissoes(): Boolean {
        val storage = if (Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager() else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        return checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED && Notificacoes.ativadas(this) &&
            getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName) && storage
    }
    // 16/12, 20:55: a caixa de cadastro do telefone nao pode depender da licenca. O pedido de
    // Premium e' identificado pelo numero principal -- esconder o cadastro com o teste vencido e'
    // trancar a unica porta de saida. Quem esta sem licenca valida cadastra, conecta e ve as
    // conexoes; o que falha e' o que mexe no WhatsApp, e falha com o motivo escrito na tela.
    private fun podeInstalarPrimeira(): Boolean = apiOnlineReported && primeiraListaVazia && todasPermissoes() &&
        !RegistroDispositivos.temRegistros(applicationContext) &&
        (installed("com.whatsapp") || installed("com.whatsapp.w4b"))
    private fun conexoesEmAndamento() = ::conexoes.isInitialized && conexoes.ocupado()
    private fun atualizarPrimeiraTela() {
        if (!::primeiroNumero.isInitialized || !::primeiroBotao.isInitialized) return
        val available = podeInstalarPrimeira()
        val phoneValid = primeiroNumero.text.toString().count { it.isDigit() } in 12..13
        // O aviso de primeira instalação não deve reaparecer para sessões já registradas.
        val temSessaoSalva = RegistroDispositivos.temRegistros(applicationContext)
        // Enquanto a primeira verificação nao termina, a caixa do numero fica oculta.
        // Assim o usuario ve que algo esta acontecendo, em vez de um campo que nao responde.
        val preparando = !temSessaoSalva && (conexoesEmAndamento() || !apiOnlineReported || !listaVerificada)
        primeiroCampo.visibility = if (primeiraListaVazia && !preparando) View.VISIBLE else View.GONE
        primeiroStatus.visibility = if (arquivosPronto != true) View.GONE else if (!temSessaoSalva && (preparando || primeiraListaFalhou || (primeiraListaVazia && !available))) View.VISIBLE else View.GONE
        if (preparando) {
            primeiroStatus.text = IdiomaWca.t(this@MainActivity, "Aguarde: conexão em andamento…")
        } else if (!conexoesEmAndamento()) primeiroStatus.text = when {
            !apiOnlineReported -> "Aguardando a API ficar online."
            primeiraListaFalhou -> "Não foi possível verificar as conexões. Tentaremos novamente."
            !primeiraListaVazia -> ""
            !todasPermissoes() -> "Conceda as permissões necessárias para continuar."
            !(installed("com.whatsapp") || installed("com.whatsapp.w4b")) -> "Instale o WhatsApp ou WhatsApp Business para continuar."
            else -> "Confira a licença para continuar."
        }
        primeiroNumero.isEnabled = available && !conexoesEmAndamento()
        primeiroNomeGrupo.visibility = if (available && phoneValid) View.VISIBLE else View.GONE
        primeiroNome.isEnabled = available && !conexoesEmAndamento()
        primeiroBotao.visibility = if (available && phoneValid) View.VISIBLE else View.GONE
        primeiroBotao.isEnabled = available && phoneValid && (!::conexoes.isInitialized || !conexoes.ocupado())
    }
    private fun atualizarResumoDispositivos(devices: org.json.JSONArray) {
        listaVerificada = true; dispositivosNaApi = devices.length() > 0
        situacaoResumo = RegistroDispositivos.situacaoPrincipal(applicationContext, devices)
        if (::premium.isInitialized) premium.atualizarPrincipalSeNecessario()
        atualizarResumo()
        if (::pedidoPremiumHome.isInitialized) pedidoPremiumHome.update()
    }
    private fun atualizarResumo() {
        if (!::resumoInstalacao.isInitialized || !::install.isInitialized) return
        val saved = RegistroDispositivos.temRegistros(applicationContext)
        val show = install.visibility == View.GONE && (saved || (listaVerificada && dispositivosNaApi))
        resumoInstalacao.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) { resumoInstalacao.ocultar(); return }
        val api = when { reiniciandoApi -> "Reiniciando"; apiOnlineReported -> "Online"; else -> "Indisponível" }
        val phone = RegistroDispositivos.telefonePrincipal(applicationContext)
        val state = if (apiOnlineReported && listaVerificada) situacaoResumo else "NÃO VERIFICADO"
        val arq = when { arquivosPronto == null -> "chk"; arquivosPronto == true -> "on"; else -> "off" }
        val lis = when { listaVerificada -> "on"; primeiraListaFalhou -> "off"; else -> "chk" }
        resumoInstalacao.update(api, state, phone, apiOnlineReported && !reiniciandoApi, arq, lis)
    }
    /**
     * Mostra o cartao de atualizacao com o que a verificacao horaria ja guardou.
     * Nao consulta a rede: quem consulta e o alarme de uma hora e o botao do menu.
     */
    private fun atualizarCartaoAtualizacao() {
        if (!::cartaoAtualizacao.isInitialized) return
        val n = runCatching { Atualizacoes.novidades(applicationContext) }.getOrNull()
        if (n == null || !n.temAlgo) { cartaoAtualizacao.ocultar(); return }
        val appAtual = runCatching { Atualizacoes.versaoDoApp(applicationContext) }.getOrDefault("")
        val apiAtual = runCatching { Atualizacoes.versaoDaApi(applicationContext) }.getOrDefault("")
        val apiPreparada = runCatching { Preparacao.pastaPreparada(applicationContext) != null }.getOrDefault(false)
        cartaoAtualizacao.update(n.app.orEmpty(), n.api.orEmpty(), appAtual, apiAtual, apiPreparada) {
            // Abre a mesma janela do menu (com changelog e botao de baixar).
            verificarAtualizacoes(false)
        }
    }
    private fun atualizarInstalacao(pronto: Boolean) {
        VereditoInicio.pronto = pronto
        arquivosPronto = pronto
        atualizarRotuloDasVersoes()
        // 1.1.149: "Arquivos locais verificados" ficava fixa na tela sem servir
        // para nada -- a checagem agora aparece como ponto verde/vermelho na
        // trilha do diagrama. O aviso de FALTA dos arquivos continua (e e' novidade).
        // 22/12 (pedido): "Arquivos locais nao encontrados -- toque em INSTALAR
        // API." saiu da tela ("essa informacao aqui nao e necessaria"): o botao
        // INSTALAR API ja' diz o que fazer, e a checagem vira o ponto verde/
        // vermelho na trilha do diagrama. Erros transientes continuam usando a
        // linha (ali embaixo ela volta a aparecer).
        status.text = ""
        status.visibility = View.GONE
        // 21/12 noite: sem os arquivos nao ha' processo do que falar -- o estado da
        // API ("API OFFLINE — ainda não iniciada...") so' aparece com os arquivos la'.
        if (!pronto) apiStatus.visibility = View.GONE
        install.visibility = if (pronto) View.GONE else View.VISIBLE
        if (::startApi.isInitialized) startApi.visibility = if (pronto && !apiOnlineReported) View.VISIBLE else View.GONE
        atualizarResumo()
        atualizarCartaoAtualizacao()
    }
    private fun abrirMenu() {
        val paused = getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false)
        MenuWca.abrir(this, paused, mapOf(
            "help" to { AjudaWca.abrir(this) },
            "support" to { abrirSuporte() },
            "settings" to { editarConfiguracao() },
            "voicemail" to { abrirCaixaPostal() },
            "verify" to { confirmarVerificacaoPremium() },
            "review" to { Avaliacoes(this, worker).abrir() },
            "update" to { verificarAtualizacoes(true) },
            "reinstall" to { confirmarReinstalacaoApi() },
            "media" to { baixarMidias() },
            "toggle" to { if (getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false)) iniciarApi() else confirmarDesabilitar() },
            "restart" to { confirmarReinicio() },
            "premium" to { solicitarPremium() }
        ))
    }
    /**
     * Baixa TODAS as midias do repositorio (resources/media) para o aparelho --
     * imagens, toques e videos que o aplicativo usa. Serve tambem para trazer de
     * volta o que foi apagado sem querer (18/12).
     */
    private fun baixarMidias() {
        val progress = ProgressoReinicio(this, "BAIXANDO MÍDIA", "Baixando as mídias do repositório…")
        progress.show()
        worker.execute {
            val n = MidiasWca.baixarTudo(applicationContext, forcar = true) { text, _ -> ui { runCatching { progress.step(text) } } }
            ui {
                progress.fechar()
                if (n >= 0) {
                    AvisoCurto.show(this, IdiomaWca.t(this, "Mídia baixada") + " ($n)")
                    if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias()
                } else {
                    AvisoCurto.show(this, IdiomaWca.t(this, "Não foi possível baixar a mídia."))
                }
            }
        }
    }

    /** Consulta as releases e mostra o resultado em uma janela com os links. */
    private fun verificarAtualizacoes(forcar: Boolean) {
        val progress = ProgressoReinicio(this, "VERIFICANDO ATUALIZAÇÕES", "Consultando o repositório…")
        progress.show()
        worker.execute {
            val frescor = runCatching { Atualizacoes.checkForUpdates(applicationContext, forcar) }.getOrNull()
            val n = frescor ?: Atualizacoes.novidades(applicationContext)
            // As notas vêm da rede: busca aqui, fora da thread da tela.
            val notas = if (n.temAlgo) runCatching { Atualizacoes.notas(applicationContext, forcar) }.getOrDefault(emptyList()) else emptyList()
            ui {
                progress.fechar()
                val versaoApp = Atualizacoes.versaoDoApp(applicationContext)
                val estadoApi = runCatching { ApiLocal.status(applicationContext) }.getOrDefault("")
                val versaoApi = Atualizacoes.versaoDaApi(applicationContext).ifBlank {
                    // API respondendo mas sem registro local: dizer "não instalada" era falso.
                    if (estadoApi.startsWith("API ONLINE")) "em execução" else "não instalada"
                }
                if (!n.temAlgo) {
                    // Falha de consulta NAO e "tudo atualizado": antes, um erro de rede
                    // (ou o limite de requisições do GitHub) mostrava esta mesma janela
                    // e escondia a versão recém-publicada.
                    if (n.falhou) {
                        DialogoWca.Builder(this).setTitle("Não foi possível verificar")
                            .setMessage("O repositório não respondeu now.\n\nMotivo: ${n.motivo.ifBlank { "a rede não completou a consulta." }}\n\nAplicativo: $versaoApp\nAPI: $versaoApi")
                            .setNegativeButton("FECHAR", null)
                            .setPositiveButton("TENTAR DE NOVO") { _, _ -> verificarAtualizacoes(true) }
                            .show()
                        return@ui
                    }
                    // Sem a data/hora da conferencia: a informacao nao ajuda em nada
                    // aqui (print 23:09) e o relogio do aparelho pode confundir.
                    DialogoWca.Builder(this).setTitle("Tudo atualizado")
                        .setMessage("Aplicativo: $versaoApp\nAPI: $versaoApi")
                        .setPositiveButton("OK", null).show()
                    return@ui
                }
                // Lista curta (3 linhas) com o resto rolável: changelog longo não estoura a tela.
                NovidadesAtualizacao(this, versaoApp, n.app ?: "", versaoApi, n.api, notas, {
                    n.app?.let { new ->
                        baixarAtualizacao = BaixarAtualizacao(this, worker, versaoApp, new)
                        baixarAtualizacao?.abrir()
                    }
                }, { if (n.api != null) atualizarApiPelaJanela() }).abrir()
            }
        }
    }
    private fun abrirSuporte() {
        DialogoWca.Builder(this).setTitle("Suporte técnico")
            .setMessage("Escolha como falar com o atendente.")
            .setNegativeButton("TELEGRAM") { _, _ -> openSettings(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Andredye"))) }
            .setPositiveButton("WHATSAPP") { _, _ -> openSettings(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/5581997573129"))) }.show()
    }
    private fun confirmarVerificacaoPremium() {
        DialogoWca.Builder(this).setTitle("Verificar Premium?")
            .setMessage("O número principal será consultado no servidor de assinaturas. Se a resposta for inconclusiva, sua licença atual será preservada.")
            .setNegativeButton("CANCELAR", null).setPositiveButton("VERIFICAR") { _, _ ->
                val progress = ProgressoReinicio(this, "VERIFICANDO ASSINATURA", "Iniciando consulta…"); progress.show()
                worker.execute {
                    ControleLicenca.registrarTentativa(applicationContext)
                    val resultado = runCatching { PremiumOnline.verifyLicense(applicationContext) { step -> ui { progress.step(step) } } }
                    // Mesma leitura que o cartao de pedido precisa: reaproveita a
                    // resposta do verificar() em vez de consultar o servidor de novo.
                    if (resultado.isSuccess) {
                        PremiumOnline.recentResponse(applicationContext)?.let { data ->
                            if (::pedidoPremiumHome.isInitialized) pedidoPremiumHome.recebeuPedido(data)
                        }
                    }
                    ui { progress.step("Aplicando o estado da assinatura…") }
                    val bloqueio = ControleLicenca.apply(applicationContext)
                    ui {
                        progress.fechar()
                        premium.render()
                        if (bloqueio != null) setApiStatus(IdiomaWca.t(this@MainActivity, "API OFFLINE —") + " " + IdiomaWca.t(this@MainActivity, bloqueio))
                        ResultadoPremium.show(this, resultado.getOrNull(), resultado.exceptionOrNull()?.let { "Não foi possível verificar. Sua licença foi preservada. ${it.message.orEmpty()}" })
                    }
                }
            }.show()
    }
    /**
     * Pedido atendido (pagamento identificado) ou sumido da fila: verifica a
     * assinatura sozinho, fazendo o mesmo que o "VERIFICAR PREMIUM" do menu.
     *
     * Antes esse passo era manual: o cartao sumia (o pedido foi aceito), mas os
     * dias restantes so' mudavam quando o usuario ia ao menu e verificava.
     */
    private fun autoCheckPremium(pago: Boolean) {
        worker.execute {
            runCatching { ControleLicenca.registrarTentativa(applicationContext) }
            val resultado = runCatching { PremiumOnline.verifyLicense(applicationContext) { } }
            // Mesma leitura que o cartao de pedido precisa: reaproveita a resposta
            // em vez de consultar o servidor de novo (fila restante volta a tela).
            if (resultado.isSuccess) {
                PremiumOnline.recentResponse(applicationContext)?.let { data ->
                    if (::pedidoPremiumHome.isInitialized) pedidoPremiumHome.recebeuPedido(data)
                }
            }
            val bloqueio = runCatching { ControleLicenca.apply(applicationContext) }.getOrNull()
            ui {
                if (::premium.isInitialized) premium.render()
                if (bloqueio != null) setApiStatus(IdiomaWca.t(this@MainActivity, "API OFFLINE —") + " " + IdiomaWca.t(this@MainActivity, bloqueio))
                // So' anuncia quando o historico confirmou o pagamento: "atendido"
                // e' fato. Em cancelamento ou consulta comum ninguem e' notificado.
                if (pago && resultado.getOrNull()?.confirmado == true) {
                    AvisoCurto.show(this@MainActivity, IdiomaWca.t(this@MainActivity, "Pedido Premium atendido. Assinatura verificada."))
                }
            }
        }
    }
    private fun solicitarPremium() {
        val phone = RegistroDispositivos.telefonePrincipal(applicationContext)
        if (phone.length !in 10..15) { DialogoWca.Builder(this).setMessage("Conecte primeiro um número principal.").setPositiveButton("OK", null).show(); return }
        RenovacaoPremium(this, phone) { data, cancelado ->
            if (::pedidoPremiumHome.isInitialized) {
                if (cancelado) pedidoPremiumHome.cancelamentoConfirmado()
                else if (data != null) pedidoPremiumHome.recebeuPedido(data)
                else pedidoPremiumHome.update(true)
            }
        }.abrir()
    }
    /** Atualiza so a API, partindo da janela de novidades (app ja em dia). */
    /**
     * Reinicia a API e espera o resultado antes de mostrar a mensagem.
     *
     * A atualização respondia "API atualizada" logo depois de disparar o
     * reinício; quando a porta ainda não tinha sido liberada, o start desistia
     * e a API ficava offline. Aqui há uma segunda tentativa e a mensagem só sai
     * com o estado real.
     */
    private fun reiniciarApiComEspera(): String {
        val first = runCatching { ApiLocal.reiniciar(applicationContext) { update -> ui { apiStatus.text = update } } }
            .getOrElse { "API OFFLINE — ${it.message.orEmpty()}" }
        if (first.startsWith("API ONLINE")) return first
        // Segunda tentativa depois de garantir a porta livre (troca de binário).
        val dono = ApiLocal.encerrarEsperando()
        if (dono != null) runCatching { android.os.Process.killProcess(dono.name.toInt()) }
        return runCatching { ApiLocal.reiniciar(applicationContext) { update -> ui { apiStatus.text = update } } }
            .getOrElse { "API OFFLINE — ${it.message.orEmpty()}" }
    }
    /**
     * A API que respondeu É o binário recém-preparado?
     *
     * [reiniciarApiComEspera] devolve "API ONLINE" quando a porta atende -- e a porta
     * atende do mesmo jeito se o processo antigo sobreviveu. A prova vem do próprio
     * núcleo: `config.AppVersion` está compilada dentro do binário que respondeu, e a
     * rota `/app/metrics` entrega `results.version`. É a distância entre "baixei" e
     * "está rodando", que é justamente o que a tela não mostrava.
     *
     * O segundo valor pede uma tentativa nova. Se a API não informou nada (binário
     * sem a rota, resposta fora do ar), nenhuma afirmação é feita: a frase diz isso,
     * em vez de jurar um reinício que não foi visto.
     */
    private fun confirmarVersaoEmExecucao(): Pair<String, Boolean> {
        val rodando = runCatching { ApiLocal.versaoEmExecucao(applicationContext) }.getOrDefault("")
        val preparada = runCatching { Atualizacoes.versaoDaApi(applicationContext) }.getOrDefault("")
        return when {
            rodando.isBlank() -> t(SEM_PROVA) to false
            preparada.isNotBlank() && rodando != preparada -> (t(NAOTROCOU) + " " + t(RODANDO) + " " + rodando) to true
            else -> (t(RODANDO) + " " + rodando) to false
        }
    }

    private fun atualizarApiPelaJanela() {
        DialogoWca.Builder(this).setTitle("Atualizar a API?")
            .setMessage("Só a API é atualizada: os binários são baixados e verificados pelo SHA-256. As sessões do WhatsApp, a configuração e a licença continuam neste aparelho. A API é reiniciada ao final.")
            .setNegativeButton("NÃO", null).setPositiveButton("SIM") { _, _ ->
                install.isEnabled = false; startApi.isEnabled = false
                cartaoProgresso.reiniciar(); cartaoProgresso.start(Preparacao.ETAPA_CONSULTA, "Atualizando a API…")
                worker.execute {
                    try {
                        Preparacao.prepararLinha(applicationContext, reinstalar = true) { p ->
                            ui { cartaoProgresso.update(p.step, p.text, p.percentual) }
                        }
                        getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("wca_pausado", false).commit()
                        runCatching {
                            MidiasWca.baixarTudo(applicationContext) { text, pct ->
                                ui { cartaoProgresso.update(Preparacao.ETAPA_BINARIO, text, pct) }
                            }
                        }
                        ui { if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias() }
                        ui { runCatching { ServicoApi.start(this) } }
                        var result = reiniciarApiComEspera()
                        var prova = confirmarVersaoEmExecucao()
                        // Respondeu a versão velha: mais uma tentativa com a porta já liberada.
                        if (prova.second && result.startsWith("API ONLINE")) {
                            result = reiniciarApiComEspera()
                            prova = confirmarVersaoEmExecucao()
                        }
                        ui { cartaoProgresso.concluido(); atualizarInstalacao(true); setApiStatus(result); DialogoWca.Builder(this).setMessage("API atualizada. $result" + "\n\n" + prova.first).setPositiveButton("OK", null).show() }
                    } catch (e: Exception) { ui { cartaoProgresso.falhou("Não foi possível atualizar a API: ${e.message.orEmpty()}") } }
                    finally { ui { install.isEnabled = true; startApi.isEnabled = true } }
                }
            }.show()
    }
    private fun confirmarReinstalacaoApi() {
        DialogoWca.Builder(this).setTitle("Reinstalar API?")
            .setMessage("Só a API é reinstalada: os binários são baixados e verificados de novo. A configuração, as sessões do WhatsApp e a licença continuam neste aparelho — não é preciso desinstalar o WCA. A API é reiniciada ao final.")
            .setNegativeButton("NÃO", null).setPositiveButton("SIM") { _, _ ->
                install.isEnabled = false; startApi.isEnabled = false
                status.visibility = View.GONE
                cartaoProgresso.reiniciar(); cartaoProgresso.start(Preparacao.ETAPA_CONSULTA, "Reinstalando a API…")
                worker.execute {
                    try {
                        Preparacao.prepararLinha(applicationContext, reinstalar = true) { p ->
                            ui { cartaoProgresso.update(p.step, p.text, p.percentual) }
                        }
                        getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("wca_pausado", false).commit()
                        runCatching {
                            MidiasWca.baixarTudo(applicationContext) { text, pct ->
                                ui { cartaoProgresso.update(Preparacao.ETAPA_BINARIO, text, pct) }
                            }
                        }
                        ui { if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias() }
                        ui { runCatching { ServicoApi.start(this) } }
                        var result = reiniciarApiComEspera()
                        var prova = confirmarVersaoEmExecucao()
                        if (prova.second && result.startsWith("API ONLINE")) {
                            result = reiniciarApiComEspera()
                            prova = confirmarVersaoEmExecucao()
                        }
                        ui { cartaoProgresso.concluido(); atualizarInstalacao(true); setApiStatus(result); DialogoWca.Builder(this).setMessage("Reinstalação concluída. $result" + "\n\n" + prova.first).setPositiveButton("OK", null).show() }
                    } catch (e: Exception) { ui { cartaoProgresso.falhou("Não foi possível reinstalar: ${e.message.orEmpty()}") } }
                    finally { ui { install.isEnabled = true; startApi.isEnabled = true } }
                }
            }.show()
    }
    private fun confirmarDesabilitar() {
        DialogoWca.Builder(this).setTitle("Desabilitar WCA?")
            .setMessage("A API e seu monitor serão parados. Suas conexões e configurações serão preservadas; você poderá habilitar novamente pelo menu.")
            .setNegativeButton("NÃO", null).setPositiveButton("SIM") { _, _ ->
                val prefs = getSharedPreferences("api_local", MODE_PRIVATE)
                if (!prefs.edit().putBoolean("wca_pausado", true).putBoolean("wca_ligado", false).commit()) { apiStatus.text = IdiomaWca.t(this@MainActivity, "Não foi possível desabilitar o WCA."); return@setPositiveButton }
                stopService(Intent(this, ServicoApi::class.java))
                worker.execute {
                    val stopped = runCatching { ApiLocal.pararParaTroca() }.getOrDefault(false)
                    ui { setApiStatus(if (stopped) "WCA desabilitado." else "Não foi possível parar a API.") }
                }
            }.show()
    }
    private fun editarConfiguracao() {
        // 12/12: a tela mexe no serviço que atende o WhatsApp e reinicia a API ao
        // salvar. O aviso entra antes de abrir, e só se continua com a confirmação.
        DialogoWca.Builder(this).setTitle("Abrir as configurações da API?")
            .setMessage("Esta tela altera o comportamento do serviço que atende o WhatsApp. Uma configuração incorreta pode interromper envios, recebimentos e conexões, e a API é reiniciada ao salvar. Deseja continuar?")
            .setNegativeButton("NÃO", null)
            .setPositiveButton("SIM") { _, _ -> abrirConfiguracoesDaApi() }
            .show()
    }

    /**
     * Reinicio da API usado pelas telas de configuracao: Caixa postal e Configuracoes da API.
     *
     * 13/12, 15:30: a caixa postal saiu de dentro da tela da API e virou item do menu, mas continua
     * reiniciando o servico ao salvar. O caminho e' o MESMO, nao um segundo igual -- duas copias do
     * reinicio foi o defeito que ja morou aqui. Sao duas tentativas de proposito: se a porta ainda
     * estava presa (binario recem-trocado), mata o dono e tenta de novo com a porta livre, em vez de
     * deixar a API offline.
     */
    private fun reiniciarApiDasTelas(report: (String) -> Unit): String {
        if (getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false))
            return "A API está desabilitada; habilite-a para aplicar as configurações."
        val result = runCatching { ApiLocal.reiniciar(applicationContext, report) }
            .getOrElse { "A API não foi reiniciada: ${it.message.orEmpty()}" }
        val after = if (result.startsWith("API ONLINE")) result else {
            ApiLocal.encerrarEsperando()?.let { dono -> runCatching { android.os.Process.killProcess(dono.name.toInt()) } }
            runCatching { ApiLocal.reiniciar(applicationContext, report) }
                .getOrElse { "A API não foi reiniciada: ${it.message.orEmpty()}" }
        }
        ui { setApiStatus(after); if (::conexoes.isInitialized && tabConexoes) conexoes.update(true) }
        return after
    }

    private fun abrirConfiguracoesDaApi() {
        ConfiguracoesApi(this, worker, ::reiniciarApiDasTelas).abrir()
    }

    /** 13/12, 15:30: a caixa postal abriu direto do botao do menu, nao de dentro da API. */
    private fun abrirCaixaPostal() {
        CaixaPostal(this, worker, ::reiniciarApiDasTelas).abrir()
    }
    private fun startPreparation() {
        install.isEnabled = false; startApi.isEnabled = false
        status.visibility = View.GONE
        cartaoProgresso.reiniciar()
        cartaoProgresso.start(Preparacao.ETAPA_CONSULTA, "Consultando a versão mais recente…")
        worker.execute {
            try {
                val message = Preparacao.prepararLinha(applicationContext) { p ->
                    ui { cartaoProgresso.update(p.step, p.text, p.percentual) }
                }
                // As midias do repositorio entram no MESMO progresso, logo apos
                // os binarios (18/12): o que falta e' baixado, o resto e' pulado.
                runCatching {
                    MidiasWca.baixarTudo(applicationContext) { text, pct ->
                        ui { cartaoProgresso.update(Preparacao.ETAPA_BINARIO, text, pct) }
                    }
                }
                ui { cartaoProgresso.concluido(message.take(90)); atualizarInstalacao(true) }
                ui { if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias() }
                ui { runCatching { ServicoApi.start(this) } }
                val api = try { ApiLocal.start(applicationContext) { update -> ui { apiStatus.text = update } } }
                catch (e: Exception) { IdiomaWca.t(this@MainActivity, "API OFFLINE —") + " " + (e.message ?: IdiomaWca.t(this@MainActivity, "erro inesperado")) + "." }
                ui { setApiStatus(api) }
            } catch (e: Exception) {
                ui { cartaoProgresso.falhou(IdiomaWca.t(this@MainActivity, "Não foi possível instalar:") + " " + (e.message ?: IdiomaWca.t(this@MainActivity, "erro inesperado")) + ".") }
            } finally { ui { install.isEnabled = true; startApi.isEnabled = true; timer.removeCallbacks(poll); timer.post(poll) } }
        }
    }
    private fun iniciarApi() {
        if (!getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("wca_pausado", false).putBoolean("wca_ligado", true).commit()) { apiStatus.text = IdiomaWca.t(this@MainActivity, "Não foi possível habilitar o WCA."); return }
        startApi.isEnabled = false; install.isEnabled = false
        runCatching { ServicoApi.start(this) }.onFailure { apiStatus.text = IdiomaWca.t(this@MainActivity, "Não foi possível iniciar o monitor em primeiro plano.") }
        apiStatus.text = IdiomaWca.t(this@MainActivity, "Tentando iniciar a API…")
        worker.execute {
            val api = try { ApiLocal.start(applicationContext) { update -> ui { apiStatus.text = update } } }
            catch (e: Exception) { IdiomaWca.t(this@MainActivity, "API OFFLINE —") + " " + (e.message ?: IdiomaWca.t(this@MainActivity, "erro inesperado")) + "." }
            ui { setApiStatus(api); atualizarRotuloDasVersoes(); startApi.isEnabled = true; install.isEnabled = true; timer.removeCallbacks(poll); timer.post(poll) }
        }
    }
    private fun confirmarReinicio() {
        DialogoWca.Builder(this).setTitle("Reiniciar API?")
            .setMessage("A API será reiniciada para aplicar a configuração. Suas sessões e arquivos serão preservados.")
            .setNegativeButton("CANCELAR", null).setPositiveButton("REINICIAR") { _, _ ->
                if (reiniciandoApi) return@setPositiveButton
                if (!getSharedPreferences("api_local", MODE_PRIVATE).edit().putBoolean("wca_pausado", false).putBoolean("wca_ligado", true).commit()) {
                    DialogoWca.Builder(this).setTitle("Não foi possível reiniciar").setMessage("Não foi possível habilitar o WCA.").setPositiveButton("FECHAR", null).show(); return@setPositiveButton
                }
                // 17/12 18:50, pedido do usuario: sem o popup "Preparando reinicio...".
                // O menu fecha e quem acompanha ve o progresso no cartao animado da
                // tela inicial ("Reiniciando" enquanto `reiniciandoApi` estiver ligado).
                MenuWca.fechar()
                reiniciandoApi = true
                install.isEnabled = false; startApi.isEnabled = false
                setApiStatus("API INICIANDO — reiniciando…")
                worker.execute {
                    val message = try { ApiLocal.reiniciar(applicationContext) { } }
                    catch (e: Exception) { IdiomaWca.t(this@MainActivity, "API OFFLINE —") + " " + (e.message ?: IdiomaWca.t(this@MainActivity, "erro inesperado")) + "." }
                    // A pergunta que o botão responde não é "a porta atende?", é "o
                    // processo é novo?". `uptime_seconds` vem do próprio núcleo: um
                    // processo que acabou de nascer conta segundos, não horas.
                    val prova = if (message.startsWith("API ONLINE")) confirmarVersaoEmExecucao() else null
                    val noAr = if (prova != null && !prova.second) runCatching { ApiLocal.tempoEmExecucao(applicationContext) }.getOrDefault(-1L) else -1L
                    ui {
                        reiniciandoApi = false
                        setApiStatus(message); install.isEnabled = true; startApi.isEnabled = true
                        atualizarRotuloDasVersoes()
                        if (message.startsWith("API ONLINE")) {
                            runCatching { ServicoApi.start(this) }
                            if (::conexoes.isInitialized && tabConexoes) conexoes.update(true)
                            // 17/12 18:50: o aviso de sucesso ("A API reiniciou de
                            // verdade. Processo no ar...") nao e' necessario -- o cartao
                            // animado da tela inicial ja' mostra o resultado. So' os
                            // avisos de PROBLEMA (nao trocou / processo velho) continuam.
                            when {
                                prova == null -> {}
                                prova.second -> DialogoWca.Builder(this).setTitle(TITLE_NAOTROCOU)
                                    .setMessage(prova.first + " " + t(TROCAR)).setPositiveButton("FECHAR", null).show()
                                // Mesma versão, processo velho: o reinício não trocou nada.
                                // Silenciar aqui é o que deixava o botão parecer mudo.
                                noAr > 120 -> DialogoWca.Builder(this).setTitle(TITLE_NAOTROCOU)
                                    .setMessage(t(VELHO) + " " + t(NO_AR) + " " + noAr + " s.").setPositiveButton("FECHAR", null).show()
                                else -> {}
                            }
                        } else {
                            DialogoWca.Builder(this).setTitle("Não foi possível reiniciar").setMessage(message).setPositiveButton("FECHAR", null).show()
                        }
                        timer.removeCallbacks(poll); timer.post(poll)
                    }
                }
            }.show()
    }
    private fun setApiStatus(message: String) {
        VereditoInicio.api = message
        val online = message.startsWith("API ONLINE")
        apiStatus.text = if (getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false)) IdiomaWca.t(this@MainActivity, "WCA desabilitado.")
            else if (online) "" else IdiomaWca.t(this@MainActivity, message)
        apiStatus.visibility = if (online || arquivosPronto != true) View.GONE else View.VISIBLE
        val justOnline = online && !apiOnlineReported
        val justOffline = !online && apiOnlineReported
        apiOnlineReported = online
        if (::startApi.isInitialized) startApi.visibility = if (online || install.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        if (justOnline) {
            iniciarAviso(); timer.removeCallbacks(poll); timer.post(poll)
            // 16/12, pedido do usuario: a porta trocada vira aviso breve NA TELA por
            // 5 segundos (AvisoCurto) -- nunca notificacao na gaveta. Segunda rodada:
            // "so' precisa ter a informacao da porta que esta' sendo usada no momento",
            // sem a transicao 3000 -> 3001.
            // 17/12: "nao toda vez que abrir o aplicativo" -- o aviso so' traz
            // noticia quando e' a primeira vez apos instalar (resultado da
            // verificacao de portas) ou quando a porta em uso muda de verdade.
            val efetiva = ApiLocal.portaEfetiva()
            val lembrar = getSharedPreferences("api_local", MODE_PRIVATE)
            if (lembrar.getInt("porta_anunciada", -1) != efetiva) {
                lembrar.edit().putInt("porta_anunciada", efetiva).apply()
                AvisoCurto.show(this, IdiomaWca.t(this, "Porta em uso nesta execução:") + " $efetiva")
            }
        }
        if (justOffline) { primeiraListaVazia = false; listaVerificada = false; situacaoResumo = "NÃO VERIFICADO"; atualizarPrimeiraTela() }
        atualizarResumo()
        if (justOffline && ::overlay.isInitialized) pararAviso()
        if (justOffline && ::conexoes.isInitialized) conexoes.exibirIndisponivel(null) // a licenca nao derruba mais a API (16/12, 20:55): nao ha motivo a culpar aqui
        if (justOnline && ::conexoes.isInitialized) { conexoes.update(true); if (::premium.isInitialized) premium.atualizarAvatarAposConexao() }
    }
    /**
     * 22/12: o selo do cartao de permissoes mostra o ICONE do passo atual --
     * o mesmo traco dos icones da interface (vetores wca_perm_* no drawable).
     */
    private fun iconePermissao(label: String): Int = when (label) {
        "PERMITIR ACESSO A ARQUIVOS" -> R.drawable.wca_perm_documento
        "CONFIGURAR INTERNET" -> R.drawable.wca_perm_engrenagem
        "PERMITIR INSTALAR ATUALIZAÇÕES" -> R.drawable.wca_perm_atualizar
        "ATIVAR NOTIFICAÇÕES" -> R.drawable.wca_perm_sino
        "PERMITIR JANELA SOBRE OUTROS APPS" -> R.drawable.wca_perm_tela
        "AJUSTAR BATERIA" -> R.drawable.wca_perm_flash
        "ATIVAR LOCALIZAÇÃO" -> R.drawable.wca_perm_pin
        "PERMITIR ACESSO AOS CONTATOS" -> R.drawable.wca_perm_perfil
        "PERMITIR ACESSO ÀS NOTIFICAÇÕES" -> R.drawable.wca_perm_megafone
        else -> R.drawable.wca_perm_engrenagem
    }

    // --- 23/12 (mockup do usuario): passo a passo das permissoes com explicacao. ---
    private var etapaConcedida: String? = null
    private var etapaTentou: String? = null
    private var etapaMostrada: String? = null
    private var gateVisitado = false
    private var gateGuiadoFechado = false

    /** Titulo curto de cada permissao no painel (o label continua sendo o do botao). */
    private fun tituloPermissao(label: String): String = when (label) {
        "PERMITIR ACESSO A ARQUIVOS" -> "Acesso a arquivos"
        "PERMITIR INSTALAR ATUALIZAÇÕES" -> "Atualizações do WCA"
        "PERMITIR JANELA SOBRE OUTROS APPS" -> "Janela sobre outros apps"
        "ATIVAR NOTIFICAÇÕES" -> "Ativar notificações"
        "AJUSTAR BATERIA" -> "Ajustar bateria"
        "CONFIGURAR INTERNET" -> "Configurar internet"
        "ATIVAR LOCALIZAÇÃO" -> "Ativar localização"
        "PERMITIR ACESSO AOS CONTATOS" -> "Acesso aos contatos"
        "PERMITIR ACESSO ÀS NOTIFICAÇÕES" -> "Acesso às notificações"
        else -> label
    }

    /** Opcional = o usuario pode pular ("AGORA NAO") e usar o app mesmo sem ela. */
    private fun permissaoOpcional(label: String): Boolean =
        label == "PERMITIR ACESSO A ARQUIVOS" || label == "AJUSTAR BATERIA"

    /** Cadeia de bolinhas do mockup: ordem fixa; a internet so' aparece quando falta. */
    private fun cadeiaPermissoes(internetFaltando: Boolean): List<String> {
        val base = arrayListOf(
            "ATIVAR NOTIFICAÇÕES",
            "PERMITIR INSTALAR ATUALIZAÇÕES",
            "PERMITIR JANELA SOBRE OUTROS APPS",
            "PERMITIR ACESSO A ARQUIVOS",
            "AJUSTAR BATERIA"
        )
        if (internetFaltando) base.add("CONFIGURAR INTERNET")
        return base
    }

    /** Bolinha da cadeia: verde com ✓ = concedida; brilho = atual; tracejada = pulada. */
    private fun bolinhaPermissao(estado: String, numero: Int): TextView {
        val density = resources.displayMetrics.density
        val tam = (30 * density).toInt()
        return TextView(this).apply {
            text = if (estado == "ok") "✓" else numero.toString()
            gravity = android.view.Gravity.CENTER
            setTextColor(
                if (estado == "ok") 0xffffffff.toInt()
                else if (estado == "atual") 0xffb5fb2a.toInt()
                else 0xff54695f.toInt()
            )
            Responsivo.tamanho(this, 11f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                when (estado) {
                    "ok" -> {
                        setColor(0xff2f8f5b.toInt())
                        setStroke(maxOf((1 * density).toInt(), 1), 0xff2f8f5b.toInt())
                    }
                    "atual" -> {
                        setColor(0xff123326.toInt())
                        setStroke(maxOf((2 * density).toInt(), 2), 0xffb5fb2a.toInt())
                    }
                    "pulada" -> {
                        setColor(0x00000000)
                        setStroke(maxOf((2 * density).toInt(), 2), 0xff3a5449.toInt(), 3 * density, 2 * density)
                    }
                    else -> {
                        setColor(0x00000000)
                        setStroke(maxOf((1 * density).toInt(), 1), 0xff23483b.toInt())
                    }
                }
            }
            layoutParams = LinearLayout.LayoutParams(tam, tam)
        }
    }

    /** Tela de permissoes no desenho do mockup: cadeia, painel com explicacao de cada
     *  permissao e resumo final. O passo atual e' o primeiro que falta e nao foi
     *  pulado; conceder vira "✓ Permissão concedida" + "CONTINUAR". */
    private fun desenharFluxoPermissoes(internetFaltando: Boolean) {
        val density = resources.displayMetrics.density
        permissionSection.removeAllViews()
        val cadeia = cadeiaPermissoes(internetFaltando)
        val labels = etapasPendentes.map { it.first }
        // O usuario pode ter concedido o passo mostrado enquanto o Android estava
        // na frente: ao voltar, o passo sai da fila e vira "✓ Permissão concedida".
        val mostrada = etapaMostrada
        if (mostrada != null && mostrada !in labels && etapaConcedida == null) {
            etapaConcedida = mostrada
            etapaTentou = null
        }
        val concedida = etapaConcedida
        val atual = if (concedida != null) null
        else cadeia.firstOrNull { it in labels && it !in etapasAdiadas }
        val painelLabel = concedida ?: atual
        etapaMostrada = painelLabel
        if (painelLabel == null) {
            desenharResumoPermissoes(cadeia, labels)
            return
        }
        val indice = cadeia.indexOf(painelLabel) + 1
        permissionSection.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "Permissão") + " $indice de ${cadeia.size}"
            Responsivo.tamanho(this, 11f); setTextColor(0xffa8bdc1.toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (6 * density).toInt(); bottomMargin = (10 * density).toInt()
        })
        val cadeiaView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        cadeia.forEachIndexed { i, l ->
            if (i > 0) cadeiaView.addView(View(this).apply {
                background = GradientDrawable().apply { setColor(0xff23483b.toInt()) }
            }, LinearLayout.LayoutParams(0, maxOf((2 * density).toInt(), 2), 1f))
            val estado = when {
                l == painelLabel -> if (concedida != null) "ok" else "atual"
                l !in labels -> "ok"
                l in etapasAdiadas -> "pulada"
                else -> "pendente"
            }
            cadeiaView.addView(bolinhaPermissao(estado, i + 1))
        }
        permissionSection.addView(cadeiaView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val passo = etapasPendentes.firstOrNull { it.first == painelLabel }
        val descricao = passo?.second ?: ""
        val acao = passo?.third
        val opcional = permissaoOpcional(painelLabel)
        val cartao = CartaoAnimado(this)
        val cab = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val selo = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = 22 * density; setColor(0xff123a44.toInt())
            }
        }
        selo.addView(android.widget.ImageView(this).apply {
            setImageResource(iconePermissao(painelLabel))
            setColorFilter(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt()))
        }, FrameLayout.LayoutParams((36 * density).toInt(), (36 * density).toInt(), android.view.Gravity.CENTER))
        cab.addView(selo, LinearLayout.LayoutParams((72 * density).toInt(), (72 * density).toInt()))
        val bloco = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * density).toInt(), 0, 0, 0)
        }
        bloco.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, if (opcional) "Opcional" else "Necessária")
            Responsivo.tamanho(this, 10f)
            setTextColor(if (opcional) 0xffb5fb2a.toInt() else 0xffff8b8b.toInt())
            background = GradientDrawable().apply {
                cornerRadius = 9 * density
                setColor(if (opcional) 0x22b5fb2a else 0x22ff8b8b)
                setStroke(maxOf((1 * density).toInt(), 1), (if (opcional) 0x99b5fb2a else 0x99ff8b8b).toInt())
            }
            setPadding((8 * density).toInt(), (2 * density).toInt(), (8 * density).toInt(), (2 * density).toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bloco.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, tituloPermissao(painelLabel))
            Responsivo.tamanho(this, 16f)
            setTextColor(0xffffffff.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (6 * density).toInt()
        })
        bloco.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, descricao)
            Responsivo.tamanho(this, 12f)
            setTextColor(0xffcfe0d8.toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (4 * density).toInt()
        })
        if (concedida != null) {
            bloco.addView(TextView(this).apply {
                text = "✓ " + IdiomaWca.t(this@MainActivity, "Permissão concedida")
                Responsivo.tamanho(this, 12f)
                setTextColor(0xff7ee2a8.toInt())
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6 * density).toInt()
            })
        } else if (etapaTentou == painelLabel) {
            bloco.addView(TextView(this).apply {
                text = IdiomaWca.t(this@MainActivity, "Permissão não concedida. Toque em Permitir para tentar de novo.")
                Responsivo.tamanho(this, 12f)
                setTextColor(0xffff8b8b.toInt())
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6 * density).toInt()
            })
        }
        cab.addView(bloco, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cartao.addView(cab, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (concedida != null) {
            cartao.addView(permissionButton("CONTINUAR") {
                etapaConcedida = null; etapaTentou = null; etapaMostrada = null
                atualizarPermissoes()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * density).toInt()
            })
        } else {
            cartao.addView(permissionButton("PERMITIR") {
                etapaTentou = painelLabel
                acao?.invoke()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * density).toInt()
            })
            // "AGORA NAO": nas opcionais sempre; nas necessarias, depois de uma
            // negacao -- o app nunca pode prender o usuario em um passo.
            if (opcional || etapaTentou == painelLabel) {
                cartao.addView(TextView(this).apply {
                    text = IdiomaWca.t(this@MainActivity, "AGORA NÃO")
                    isAllCaps = true
                    Responsivo.tamanho(this, 12f)
                    setTextColor(0xff9bb5a8.toInt())
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, (10 * density).toInt(), 0, (6 * density).toInt())
                    setOnClickListener {
                        etapasAdiadas.add(painelLabel)
                        etapaTentou = null; etapaMostrada = null
                        atualizarPermissoes()
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
        permissionSection.addView(cartao, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Fim do fluxo guiado: "Tudo pronto"/"Pronto para usar" + "N de M permissoes
     *  concedidas." + a lista Concedida/Ignorada, como no mockup. */
    private fun desenharResumoPermissoes(cadeia: List<String>, labels: List<String>) {
        val density = resources.displayMetrics.density
        val concedidas = cadeia.count { it !in labels }
        val cartao = CartaoAnimado(this)
        cartao.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "Configuração concluída")
            Responsivo.tamanho(this, 11f); setTextColor(0xffa8bdc1.toInt())
        })
        cartao.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, if (concedidas == cadeia.size) "Tudo pronto" else "Pronto para usar")
            Responsivo.tamanho(this, 19f)
            setTextColor(0xffffffff.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (6 * density).toInt()
        })
        cartao.addView(TextView(this).apply {
            text = "$concedidas de ${cadeia.size} " + IdiomaWca.t(this@MainActivity, "permissões concedidas.")
            Responsivo.tamanho(this, 12f); setTextColor(0xffcfe0d8.toInt())
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (4 * density).toInt(); bottomMargin = (8 * density).toInt()
        })
        cadeia.forEach { l ->
            val ok = l !in labels
            val linha = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            linha.addView(TextView(this).apply {
                text = IdiomaWca.t(this@MainActivity, tituloPermissao(l))
                Responsivo.tamanho(this, 12f); setTextColor(0xffcfe0d8.toInt())
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            linha.addView(TextView(this).apply {
                text = IdiomaWca.t(this@MainActivity, if (ok) "Concedida" else "Ignorada")
                Responsivo.tamanho(this, 11f)
                setTextColor(if (ok) 0xff7ee2a8.toInt() else 0xff6b8278.toInt())
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            cartao.addView(linha, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (3 * density).toInt()
            })
        }
        cartao.addView(permissionButton("COMEÇAR A USAR") {
            gateGuiadoFechado = true
            etapaConcedida = null; etapaTentou = null; etapaMostrada = null
            atualizarPermissoes()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (12 * density).toInt()
        })
        permissionSection.addView(cartao, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /**
     * Botao de acao das permissoes.
     *
     * O Button do tema (Widget.Material.Button) pinta um retangulo escuro que some
     * no cartao e nao deixa claro o que e clicavel. Aqui ele recebe o desenho dos
     * paineis do aplicativo: fundo levemente esverdeado, borda verde e texto no
     * verde-limao. Ao tocar, o fundo clareia por um instante.
     */
    private fun permissionButton(label: String, action: () -> Unit): Button {
        val density = resources.displayMetrics.density
        return Button(this).apply {
            text = IdiomaWca.t(this@MainActivity, label)
            isAllCaps = true
            Responsivo.tamanho(this, 12f)
            letterSpacing = .06f
            setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt()))
            // Fundo levemente esverdeado + borda verde: diferente dos demais botoes
            // do aplicativo (que sao azul-petroleo) sem virar um bloco verde chapado.
            // O padding fica no View (e nao no Button), senao ele se junta ao padding
            // do tema e a altura muda de aparelho para aparelho.
            val forma = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density
                setColor(0xff122f26.toInt())
                setStroke((1 * density).toInt().coerceAtLeast(1), 0x8cb5fb2a.toInt())
            }
            setPadding(0, (9*density).toInt(), 0, (9*density).toInt())
            background = forma
            minHeight = 0; minimumHeight = 0
            stateListAnimator = null
            setOnClickListener { action() }
            setOnTouchListener { v, evento ->
                when (evento.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        v.alpha = 1f
                        (v.background as? GradientDrawable)?.setColor(0xff1d4b39.toInt())
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        v.alpha = 1f
                        (v.background as? GradientDrawable)?.setColor(0xff122f26.toInt())
                    }
                }
                false
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (2 * density).toInt(); bottomMargin = (6 * density).toInt()
            }
        }
    }
    private fun shortcut(label: String, description: String, action: () -> Unit) {
        etapasPendentes.add(Triple(label, description, action))
    }
    private fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                .onFailure { status.text = IdiomaWca.t(this@MainActivity, "Não foi possível abrir as configurações do Android."); status.visibility = View.VISIBLE }
        }
    }
    private fun atualizarPermissoes() {
        permissionSection.removeAllViews()
        etapasPendentes.clear()
        val missingInternet = checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED
        val notificationsMissing = !Notificacoes.ativadas(this)
        val power = getSystemService(PowerManager::class.java)
        val batteryRestricted = !power.isIgnoringBatteryOptimizations(packageName)
        val storageMissing = if (Build.VERSION.SDK_INT >= 30) !android.os.Environment.isExternalStorageManager() else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        // Só aparece quando algum perfil usa "obter a localização atual"; sem isso o aviso seria ruído.
        val localizacaoMissing = LocalizacaoDispositivo.usadaEmAlgumPerfil(this) && (!LocalizacaoDispositivo.permitida(this) || !LocalizacaoDispositivo.ligada(this))
        // Só aparece quando alguma tarefa mexe nas fotos da agenda (029/030).
        val agendaMissing = AgendaContatos.usadaEmAlgumPerfil(this) && !AgendaContatos.permitida(this)
        // Só aparece quando algum perfil espera notificação de aplicativo (16/12). O
        // acesso é do Android (Ajustes > Acesso especial > Apps de notificação): o WCA não
        // pode pedir sozinho, só levar a pessoa até a tela -- como na sobreposição do Flash.
        val ouvinteFaltando = com.wca.independente.tarefas.NotificacoesApp.usadaEmAlgumPerfil(this) &&
            !com.wca.independente.tarefas.NotificacoesApp.acessoLiberado(this)
        // Acesso ligado no Ajustes nao quer dizer aviso chegando: depois de atualizar o
        // APK o binder do ouvinte morre e o Android nao refaz a conexao. O pedido de
        // rebind e' silencioso (se ja' esta' conectado, nao muda nada), entao roda em
        // toda leitura das permissoes.
        if (!ouvinteFaltando && !com.wca.independente.tarefas.NotificacoesApp.ouvinteConectado()) {
            com.wca.independente.tarefas.NotificacoesApp.reconectar(this)
        }
        // Pedida na abertura junto das outras permissões: sem ela, com o WCA
        // fechado o Flash de teste só aparece na barra de notificações. Uma vez
        // concedida (ou recusada duas vezes) o atalho não volta a aparecer.
        val flashJaPedida = getPreferences(MODE_PRIVATE).getBoolean("sobreposicao_pedida", false)
        val flashSemSobreposicao = !com.wca.independente.flash.JanelaFlash.disponivel(this) &&
            (!flashJaPedida || com.wca.independente.flash.FlashEventos.ligado(this) ||
                com.wca.independente.flash.FlashEventos.emAlgumPerfil(this))
        atualizarPrimeiraTela()
        // Instalar atualização baixada pelo próprio app: o Android nomeia a tela como
        // "Instalar apps desconhecidos". Fica junto das outras, desde a primeira abertura.
        val instalacaoFaltando = !InstaladorAtualizacao.podeInstalar(this)
        if (!missingInternet && !notificationsMissing && !batteryRestricted && !storageMissing &&
            !localizacaoMissing && !agendaMissing && !ouvinteFaltando && !instalacaoFaltando && !flashSemSobreposicao) {
            // Tudo concedido: se o fluxo guiado estava aberto, o resumo final
            // ("Tudo pronto") aparece antes de liberar a tela; senao apenas fecha.
            if (!gateVisitado || gateGuiadoFechado) {
                telaPermissoesAtiva?.invoke(false)
                return
            }
        }
        // O acesso a arquivos NAO tem mais relacao com a licenca: serve apenas para
        // a caixa postal reproduzir um audio escolhido pelo usuario.
        if (storageMissing) shortcut("PERMITIR ACESSO A ARQUIVOS", "Usado apenas pela caixa postal, para reproduzir um áudio que você escolher. A licença não depende disso.") {
            DialogoWca.Builder(this).setTitle("Acesso a arquivos")
                .setMessage("O Android vai abrir uma tela pedindo acesso a todos os arquivos. É mais do que o WCA precisa, e o sistema não oferece uma opção mais restrita. Esse acesso serve apenas para a caixa postal tocar um áudio que você mesmo escolher. A licença não depende dessa permissão e nada é enviado para fora.")
                .setNegativeButton("AGORA NÃO", null).setPositiveButton("CONTINUAR") { _, _ ->
                    if (Build.VERSION.SDK_INT >= 30) openSettings(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
                    else requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 101)
                }.show()
        }

        if (missingInternet) shortcut("CONFIGURAR INTERNET", "Acesso à internet não está disponível para o aplicativo.") {
            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        if (instalacaoFaltando) shortcut("PERMITIR INSTALAR ATUALIZAÇÕES", "Necessário para baixar e instalar as próprias atualizações. Nada é instalado sem você confirmar.") {
            InstaladorAtualizacao.abrirPermissao(this)
        }
        if (notificationsMissing) shortcut("ATIVAR NOTIFICAÇÕES", "Permite receber o aviso quando a API responder.") {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                (!getPreferences(MODE_PRIVATE).getBoolean("notification_requested", false) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("notification_requested", true).apply()
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), notificationPermissionRequest)
            } else {
                openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        if (flashSemSobreposicao) shortcut("PERMITIR JANELA SOBRE OUTROS APPS", "Mostra o Flash de teste por cima da tela, com o WCA fechado. Sem isso, ele aparece só nas notificações.") {
            getPreferences(MODE_PRIVATE).edit().putBoolean("sobreposicao_pedida", true).apply()
            runCatching {
                openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        if (batteryRestricted) shortcut("AJUSTAR BATERIA", "Pode ajudar a reduzir interrupções, mas o Android ainda pode encerrar o processo. O consumo de bateria pode aumentar.") {
            openSettings(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
        if (localizacaoMissing) shortcut("ATIVAR LOCALIZAÇÃO", "Um perfil envia a localização atual; o Android precisa da permissão e da localização do aparelho ligadas.") {
            if (!LocalizacaoDispositivo.permitida(this)) {
                pedirLocalizacao { if (!LocalizacaoDispositivo.ligada(this)) openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            } else openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
        if (agendaMissing) shortcut("PERMITIR ACESSO AOS CONTATOS", "Uma tarefa atualiza as fotos de perfil do WhatsApp na agenda do aparelho. O Android precisa de permissão para ler e alterar os contatos.") {
            pedirAgenda()
        }
        if (ouvinteFaltando) shortcut("PERMITIR ACESSO ÀS NOTIFICAÇÕES", "Um perfil é acionado quando um aplicativo posta uma notificação. O Android chama isso de “aplicativos de notificação”: sem esse acesso nenhum aviso chega ao WCA, e nada é lido ou enviado sem perfil correspondente.") {
            com.wca.independente.tarefas.NotificacoesApp.abrirAcesso(this)
        }
        // 21/12: instalacao do zero guiada POR ETAPA -- uma permissao por vez.
        // Antes todas as pendencias empilhavam juntas ("muita informacao de uma
        // vez na tela"). O passo atual e' o primeiro NAO adiado; adiar manda o
        // passo para o fim da fila da sessao e o proximo aparece no lugar.
        val flashAplica = com.wca.independente.flash.JanelaFlash.disponivel(this) ||
            !flashJaPedida || com.wca.independente.flash.FlashEventos.ligado(this) ||
            com.wca.independente.flash.FlashEventos.emAlgumPerfil(this)
        // O total conta tambem as etapas ja' concedidas, para o "X de Y" nao
        // encolher a cada passo dado.
        val totalEtapas = 5 + (if (flashAplica) 1 else 0) +
            (if (LocalizacaoDispositivo.usadaEmAlgumPerfil(this)) 1 else 0) +
            (if (AgendaContatos.usadaEmAlgumPerfil(this)) 1 else 0) +
            (if (com.wca.independente.tarefas.NotificacoesApp.usadaEmAlgumPerfil(this)) 1 else 0)
        // 22/12 (pedido): a tela so' de permissoes cobre as pendencias BASE (as de
        // toda instalacao do zero). As pendencias DE PERFIL (localizacao, agenda,
        // notificacao de app, janela do Flash por perfil) NAO trancam a tela:
        // continuam como etapa do cartao de instalacao, como sempre -- senao um
        // perfil que pede localizacao deixaria o app preso sem saida para o
        // usuario editar o proprio perfil.
        val flashPrimeiraVez = !com.wca.independente.flash.JanelaFlash.disponivel(this) && !flashJaPedida
        val gatePendente = (storageMissing || missingInternet || instalacaoFaltando ||
            notificationsMissing || batteryRestricted || flashPrimeiraVez) && !gateGuiadoFechado
        if (gatePendente) {
            gateVisitado = true
            desenharFluxoPermissoes(missingInternet)
        } else {
            var escolhido = etapasPendentes.firstOrNull { it.first !in etapasAdiadas }
            if (escolhido == null && etapasPendentes.isNotEmpty()) {
                etapasAdiadas.clear()
                escolhido = etapasPendentes.first()
            }
            if (escolhido != null) {
                val density = resources.displayMetrics.density
                val (labelEtapa, _, acaoEtapa) = escolhido
                val passoAtual = totalEtapas - etapasPendentes.size + 1
                // 22/12: fora do gate (pendencias de perfil / depois do resumo) o
                // passo continua simples, sem titulo nem texto de explicacao
                // (pedido de 21/12).
                if (totalEtapas > 1) permissionSection.addView(TextView(this).apply {
                    text = IdiomaWca.t(this@MainActivity, "Etapa") + " $passoAtual/$totalEtapas"
                    Responsivo.tamanho(this, 11f); setTextColor(0xffa8bdc1.toInt())
                    setPadding(0, (8 * density).toInt(), 0, (6 * density).toInt())
                })
                permissionSection.addView(permissionButton(labelEtapa) {
                    etapasAdiadas.add(labelEtapa)
                    acaoEtapa()
                })
            }
        }
        // Primeira abertura: a permissao ja e pedida sozinha, como a de localizacao.
        // Antes o aviso so aparecia na tela inicial e, dentro de ENVIOS, nada acontecia.
        pedirAgendaInicial()
        telaPermissoesAtiva?.invoke(gatePendente)
    }
    /** 21/12: fechar um dialogo ("AGORA NAO") ou voltar das configuracoes do
     *  Android re-le as permissoes -- sem isso o proximo passo da instalacao
     *  so' aparecia em alguma outra entrada de tela. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::permissionSection.isInitialized) atualizarPermissoes()
    }
    override fun onResume() {
        super.onResume()
        telaVisivel = true
        // A tela passa a ser o lugar onde o Flash aparece (o FlashEventos usa a
        // notificação quando ninguém está registrado).
        com.wca.independente.flash.FlashEventos.registrar { cartao -> exibirFlashDaFila(cartao) }
        // Desligar o Flash de teste nas Configurações precisa tirar da tela o
        // cartão que já está aparecendo; para isso a fila chama este fechamento.
        com.wca.independente.flash.FlashEventos.registrarFechamento { runOnUiThread { encerrarFlash() } }
        com.wca.independente.flash.FlashEventos.retomar(applicationContext)
        // O cartão aparece na tela do WCA agora; o aviso da barra sairia repetido.
        runCatching {
            getSystemService(android.app.NotificationManager::class.java)?.cancel(
                com.wca.independente.flash.FlashEventos.ID_AVISO
            )
        }
        // A janela flutuante, se estava aberta, sai de cena para não duplicar.
        runCatching {
            if (com.wca.independente.flash.JanelaFlash.ativa()) {
                // avisando = true: o cartão flutuante conta como visto e o
                // próximo da fila apareceria já na tela do WCA.
                com.wca.independente.flash.JanelaFlash.fechar(applicationContext, avisando = true)
            }
        }
        // Toque na notificação com o app já aberto: o cartão guardado reaparece.
        if (intent?.getIntExtra(EXTRA_FLASH, 0) == 1) {
            intent?.removeExtra(EXTRA_FLASH)
            com.wca.independente.flash.FlashEventos.exibirGuardado(applicationContext)
        }
        if (restaurarRecebimentos) { restaurarRecebimentos = false; abrirRecebimentos() }
        else telaRecebimentos?.ativar(true)
        // Volta do segundo plano: a fileira recebe o tema e o indicador na hora.
        // Antes, o texto da aba ativa reaparecia com o verde-limao do projeto ate'
        // a proxima passada do pintor (print de 08/12, 22:50).
        runCatching { animacaoAbas?.sincronizar(abaPrincipal) }
        if (dialogoEnvios?.isShowing == true) telaEnvios?.update()
        if (::warnings.isInitialized) warnings.start()
        timer.removeCallbacks(poll); timer.post(poll)
        // Volta do segundo plano: o robo recria o video do zero (19/12: ele
        // sumia depois de limpar os recentes). Antes de qualquer chamada que
        // possa falhar, para o onResume nunca morrer antes disto.
        runCatching { if (::resumoInstalacao.isInitialized) resumoInstalacao.recarregarMidias() }
        if (apiOnlineReported) iniciarAviso()
        if (::permissionSection.isInitialized) atualizarPermissoes()
        if (::infoAparelho.isInitialized) infoAparelho.update()
        if (apiOnlineReported && ::conexoes.isInitialized) conexoes.update(true)
        if (::premium.isInitialized) premium.atualizarAutomatico()
        // Voltando da tela de instalacao do Android: conta o que aconteceu.
        runCatching { BaixarAtualizacao.mostrarResultado(this) }
        // Voltando da tela que libera "instalar apps desconhecidos": retoma o download.
        runCatching { baixarAtualizacao?.aoVoltar() }
        if (::pedidoPremiumHome.isInitialized) pedidoPremiumHome.update()
        // O dominó volta a passar a cada 1 s (o ciclo foi parado no onPause).
        val vistas = findViewById<android.view.View>(android.R.id.content)

    }
    /** 21/12 (pedido com print): com a assinatura expirada/cancelada as telas
     *  de Envios, Perfis e Recebimentos NAO abrem -- aparece o dialogo formal
     *  com o motivo (ControleLicenca.motivo) e o caminho para renovar/ativar. */
    private fun exigirLicenca(): Boolean {
        val motivo = ControleLicenca.motivo(this) ?: return true
        runCatching {
            DialogoWca.Builder(this).setTitle("Assinatura Premium")
                .setMessage(motivo).setPositiveButton("OK", null).show()
        }
        return false
    }

    private fun abrirRecebimentos() {
        if (ControleLicenca.motivo(this) != null) return
        if (dialogoReceiver?.isShowing == true || isFinishing || isDestroyed) return
        val dialog = DialogoAnimado(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xff091922.toInt()) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding((16*density).toInt(), (6*density).toInt(), (8*density).toInt(), (6*density).toInt()); setBackgroundColor(0xff0d212b.toInt()) }
        // 18/12: o pedido foi tirar APENAS a contagem que ficava do lado do titulo
        // ("503 / 5000"). A linha da pagina ("Mostrando X de Y"), logo abaixo, FICA.
        val nomeBarra = IdiomaWca.t(this@MainActivity, "RECEBIMENTOS WCA")
        val tituloBarra = TextView(this).apply {
            Responsivo.tamanho(this, 18f); setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt()))
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 1; text = nomeBarra
        }
        val cabeca = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL
        }
        cabeca.addView(tituloBarra, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // A faixa fixa do cabecalho: o que a pagina mostra sobre o que o historico guarda.
        val linhaFixa = TextView(this).apply {
            Responsivo.tamanho(this, 13f); setTextColor(0xff93afb3.toInt()); maxLines = 2; visibility = View.GONE
        }
        fun pintaLinhaFixa(mostrados: Int, total: Int) {
            if (total <= 0) {
                linhaFixa.text = ""; linhaFixa.contentDescription = null
                linhaFixa.visibility = View.GONE; return
            }
            val frase = IdiomaWca.t(this@MainActivity, "Mostrando {a} de {b}")
                .replace("{a}", mostrados.toString()).replace("{b}", total.toString())
            // O corte do teto acontecia sem ninguem ver: a frase do aviso vem colada no
            // numero da pagina enquanto o corte e' recente.
            val ajuste = com.wca.independente.receiver.HistoricoReceiver.avisoDoCiclo()
            val escrito = if (ajuste.isEmpty()) frase else frase + "  ·  " + ajuste
            linhaFixa.text = escrito
            linhaFixa.contentDescription = escrito
            linhaFixa.visibility = View.VISIBLE
        }
        cabeca.addView(linhaFixa, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bar.addView(cabeca, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "Limpar"); Responsivo.tamanho(this, 14f); gravity = android.view.Gravity.CENTER
            setTextColor(0xffff9393.toInt()); contentDescription = IdiomaWca.t(this@MainActivity, "Limpar histórico de recebimentos")
            isClickable = true; isFocusable = true
            setOnClickListener {
                DialogoWca.Builder(this@MainActivity).setTitle("Limpar histórico?")
                    .setMessage("Todos os eventos e miniaturas do histórico de recebimentos serão apagados. Essa ação não apaga mensagens do WhatsApp nem afeta suas conexões.")
                    .setNegativeButton("CANCELAR", null)
                    .setPositiveButton("LIMPAR") { _, _ ->
                        worker.execute {
                            val result = runCatching { com.wca.independente.receiver.HistoricoReceiver.limpar(applicationContext) }
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) {
                                    // O resumo conta "recebidas hoje": limpar o
                                    // histórico tem de zerar na hora, sem esperar
                                    // fechar a janela (relato de 09/12).
                                    if (result.isSuccess) { telaRecebimentos?.atualizarAgora(); atualizarResumoApp() }
                                    else DialogoWca.Builder(this@MainActivity).setTitle("Não foi possível limpar").setMessage("O histórico não pôde ser apagado. Tente novamente.").setPositiveButton("OK", null).show()
                                }
                            }
                        }
                    }.show()
            }
        }, LinearLayout.LayoutParams((64*density).toInt(), (48*density).toInt()))
        bar.addView(TextView(this).apply {
            text = "×"; Responsivo.tamanho(this, 30f); gravity = android.view.Gravity.CENTER
            setTextColor(0xff65cee0.toInt()); contentDescription = IdiomaWca.t(this@MainActivity, "Fechar recebimentos")
            isClickable = true; isFocusable = true; setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams((48*density).toInt(), (48*density).toInt()))
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val body = FrameLayout(this)
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val tela = com.wca.independente.receiver.TelaReceiver(this, body)
        // A linha da pagina vem do MESMO ciclo de 3 s: quantos cards a pagina desenhou e
        // quantos avisos o historico guarda. Nenhuma leitura extra do arquivo.
        tela.onStatus = { mostrados, total -> pintaLinhaFixa(mostrados, total) }
        val moldura = BordaDialogo(this)
        moldura.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.setContentView(moldura)
        dialog.setOnDismissListener { tela.encerrar(); if (dialogoReceiver === dialog) { dialogoReceiver = null; telaRecebimentos = null }; atualizarResumoApp() }
        dialogoReceiver = dialog; telaRecebimentos = tela
        dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout((resources.displayMetrics.widthPixels*.99f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT) }
        tela.ativar(true)
    }

    /**
     * Faz a janela aberta virar uma FOLHA no lugar abaixo da fileira de abas.
     *
     * ENVIOS, PERFIS e RECEBIMENTOS abrem por cima de tudo (com o fundo escuro
     * e a barra de título própria), cobrindo as abas e escondendo o resumo.
     * Como essas três já têm aba na fileira, ao abrir por ela a janela não pode
     * tapar a própria aba: o topo dela passa a começar no fim da fileira. A
     * janela continua sendo a mesma tela, com o mesmo botão de fechar.
     */
    /** Aplica a folha no diálogo que o criador acabou de mostrar. */
    private fun folhaDaAba(dialog: android.app.Dialog?) {
        if (dialog == null) return
        runCatching {
            folhaQuaseTelaInteira(dialog)
            // O criador ajustou o layout depois do show; reaplicar no proximo quadro
            // garante que nada sobrescreva a posicao da folha.
            dialog.window?.decorView?.post { runCatching { folhaQuaseTelaInteira(dialog) } }
        }
    }

    /**
     * Envios, Perfis e Recebimentos: janela encostada no topo, altura máxima.
     *
     * 09/12 (15:26): "essa tela do recebimento também poderia ficar mais alta,
     * preencher praticamente a tela inteira; ela fica na parte de cima e ficou
     * um pouco baixa, então mostra informações que estão na parte de trás". No
     * print, a folha ia de y 203 a y 2353: 89% da tela, com a faixa de status
     * sobrando em cima e o rodapé da tela inicial aparecendo embaixo.
     *
     * O valor antigo (`abaFileira?.bottom`) era a posição das abas DENTRO DO
     * CARTÃO, não na tela: 203 px era a altura em que as abas terminam dentro do
     * cartão, e ela era usada como se fosse coordenada de tela. Por isso a folha
     * nunca encostava em lugar nenhum -- e por isso a regra agora não depende da
     * posição de nenhum outro elemento: 8 dp de respiro e o resto tudo.
     */
    private fun folhaQuaseTelaInteira(dialog: android.app.Dialog) {
        val tela = resources.displayMetrics
        val topEdge = (8 * tela.density).toInt()
        val height = tela.heightPixels - topEdge
        dialog.window?.setLayout((tela.widthPixels*.99f).toInt(), height)
        dialog.window?.setGravity(android.view.Gravity.TOP)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        runCatching {
            val p = dialog.window?.attributes
            if (p != null) { p.y = topEdge; dialog.window?.attributes = p }
        }
        // Sem o dim: a folha cobre a tela quase toda, e o escurecer atrás só
        // deixaria as faixas de status e de navegação com cara de app congelado.
        dialog.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    /**
     * Voltar do sistema (botao ou gesto) com janelas modais: a janela mais nova fecha
     * primeiro e o evento NUNCA sobe para a Activity, senao o app caia na aba principal
     * em vez de voltar um passo. A janela monta o proprio listener em [janelaModal].
     */
    private var voltarEmAndamento = false
    private fun tratarVoltarEmJanelas(): Boolean {
        // O gesto entrega o voltar mais de uma vez (cancel + up, as vezes dois ups):
        // sem esta trava, a primeira chamada fecha a camada de cima e a segunda ja
        // fecha a janela inteira.
        // Trava compartilhada com as janelas (DialogoAnimado.voltarRecente):
        // um toque de voltar fecha UMA camada so' (pedido de 21/12).
        if (DialogoAnimado.voltarRecente()) return true
        if (voltarEmAndamento) return true
        voltarEmAndamento = true
        timer.postDelayed({ voltarEmAndamento = false }, 600)
        val editor = dialogoEditorPerfil
        if (editor != null && editor.isShowing) {
            // A tela do editor e a telaEditor: telaTarefas e a da lista atras dela.
            // Antes o voltar chamava backEditor() na lista, que devolvia false e
            // fechava a janela na hora, sem passar por SALVAR E SAIR.
            val tela = telaEditor
            if (tela != null) tela.back { editor.dismiss() } else editor.dismiss()
            return true
        }
        val envios = dialogoEnvios
        if (envios != null && envios.isShowing) {
            val tela = telaEnvios
            if (tela != null) tela.back { envios.dismiss() } else envios.dismiss()
            return true
        }
        // Lista de perfis: nao tem camada interna, o voltar fecha a janela.
        val perfis = dialogoListaPerfis
        if (perfis != null && perfis.isShowing) {
            // 16/12, cobranca no aparelho: "nao precisa do botao sair, eu saio com o voltar".
            // A lista ganhou uma camada interna (a marcacao por toque longo), entao o voltar
            // pergunta a pagina primeiro: marcado alguma coisa, ele desfaz a marcacao; sem
            // marcacao (e sem janela por cima) backEditor devolve false e a janela fecha.
            val tela = telaTarefas
            if (tela != null) tela.back { perfis.dismiss() } else perfis.dismiss()
            return true
        }
        voltarEmAndamento = false
        return false
    }
    /** Instala o voltar na janela: o listener dela recebe o evento antes da Activity. */
    private fun janelaModal(dialog: DialogoAnimado) {
        dialog.setOnKeyListener { _, key, event ->
            if (key != android.view.KeyEvent.KEYCODE_BACK) false
            else {
                if (event.action == android.view.KeyEvent.ACTION_UP && !dialog.isFechando()) tratarVoltarEmJanelas()
                true
            }
        }
    }
    private fun abrirEnvios() {
        if (ControleLicenca.motivo(this) != null) return
        if (dialogoEnvios != null || isFinishing || isDestroyed) return
        val dialog = DialogoAnimado(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xff091922.toInt()) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding((16*density).toInt(), 0, (8*density).toInt(), 0); setBackgroundColor(0xff0d212b.toInt()) }
        bar.addView(TextView(this).apply {
            text = IdiomaWca.t(this@MainActivity, "ENVIOS"); Responsivo.tamanho(this, 18f); setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt())); setTypeface(null, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(TextView(this).apply {
            text = "×"; Responsivo.tamanho(this, 30f); gravity = android.view.Gravity.CENTER
            setTextColor(0xff65cee0.toInt()); contentDescription = IdiomaWca.t(this@MainActivity, "Fechar envios")
            isClickable = true; isFocusable = true; setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams((48*density).toInt(), (48*density).toInt()))
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val body = FrameLayout(this)
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val tela = com.wca.independente.tarefas.TelaEnvioAvulso(this, body, worker,
            choose={ type,callback -> escolherMidiaTarefa(type,callback) }, localizacao={ action,cb -> tratarLocalizacao(action,cb) },
            agenda={ cb -> enviosEstavamAbertos=true; pedirAgenda(cb) })
        val moldura = BordaDialogo(this)
        moldura.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.setContentView(moldura)
        dialog.setOnDismissListener { tela.encerrar(); if (dialogoEnvios === dialog) { dialogoEnvios = null; telaEnvios = null }; atualizarResumoApp() }
        dialogoEnvios = dialog; telaEnvios = tela
        dialog.show()
        janelaModal(dialog)
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setLayout((resources.displayMetrics.widthPixels*.99f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT) }
        tela.update()
    }

    private fun abrirListaPerfis() {
        if (ControleLicenca.motivo(this) != null) return
        if (dialogoListaPerfis?.isShowing == true || isFinishing || isDestroyed) return
        val dialog=DialogoAnimado(this);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val density=resources.displayMetrics.density
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff091922.toInt()) }
        val bar=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL;setPadding((16*density).toInt(),0,(8*density).toInt(),0);setBackgroundColor(0xff0d212b.toInt()) }
        bar.addView(TextView(this).apply { text=IdiomaWca.t(this@MainActivity,"PERFIS");Responsivo.tamanho(this, 16f);setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt())) },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
        val fechar=TextView(this).apply { text="×";Responsivo.tamanho(this, 28f);gravity=android.view.Gravity.CENTER;setTextColor(0xff65cee0.toInt());isClickable=true;isFocusable=true }
        bar.addView(fechar,LinearLayout.LayoutParams((48*density).toInt(),(48*density).toInt()));root.addView(bar)
        val body=FrameLayout(this);root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        val tela=com.wca.independente.tarefas.TelaTarefas(this,body,worker,
            choose={ type,callback -> escolherMidiaTarefa(type,callback) },localizacao={ action,cb -> tratarLocalizacao(action,cb) },openProfile={ id -> abrirEditorPerfil(id) },
            pedirExportacao={ name,cb -> escolherDestinoExportacao(name,cb) },pedirImportacao={ cb -> escolherArquivoImportacao(cb) })
        telaTarefas=tela
        fechar.setOnClickListener { dialog.dismiss() }
        val moldura=BordaDialogo(this);moldura.addView(root,FrameLayout.LayoutParams(-1,-1));dialog.setContentView(moldura)
        dialog.setOnDismissListener { tela.encerrar();if(telaTarefas===tela)telaTarefas=null;if(dialogoListaPerfis===dialog)dialogoListaPerfis=null
            // Na hora (o interruptor ja' foi gravado) e de novo depois de 700 ms:
            // a segunda leitura pega o que o editor terminar de gravar. Antes so'
            // existia a de 700 ms -- era o atraso que dava a impressao de travado.
            runCatching { atualizarResumoApp(now = true) }
            overlay.postDelayed({ runCatching { atualizarResumoApp() } }, 700L) }
        janelaModal(dialog)
        dialogoListaPerfis=dialog;dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent);setLayout((resources.displayMetrics.widthPixels*.99f).toInt(),-1);setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
    }
    private fun abrirEditorPerfil(id: String) {
        if (dialogoEditorPerfil?.isShowing == true || isFinishing || isDestroyed) return
        val dialog=DialogoAnimado(this);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val density=resources.displayMetrics.density
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff091922.toInt()) }
        val bar=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL;setPadding((16*density).toInt(),0,(8*density).toInt(),0);setBackgroundColor(0xff0d212b.toInt()) }
        bar.addView(TextView(this).apply { text=IdiomaWca.t(this@MainActivity,"EDITAR PERFIL");Responsivo.tamanho(this, 16f);setTextColor(TemaWca.acento(this@MainActivity, 0xffb5fb2a.toInt())) },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
        val fechar=TextView(this).apply { text="×";Responsivo.tamanho(this, 28f);gravity=android.view.Gravity.CENTER;setTextColor(0xff65cee0.toInt());isClickable=true;isFocusable=true }
        bar.addView(fechar,LinearLayout.LayoutParams((48*density).toInt(),(48*density).toInt()));root.addView(bar)
        val body=FrameLayout(this);root.addView(body,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f))
        val tela=com.wca.independente.tarefas.TelaTarefas(this,body,worker,
            choose={ type,callback -> escolherMidiaTarefa(type,callback) },localizacao={ action,cb -> tratarLocalizacao(action,cb) },editorId=id,
            closeEditor={ _ -> dialog.dismiss() },
            pedirExportacao={ name,cb -> escolherDestinoExportacao(name,cb) },pedirImportacao={ cb -> escolherArquivoImportacao(cb) })
        fechar.setOnClickListener { tela.back { dialog.dismiss() } }
        val moldura=BordaDialogo(this);moldura.addView(root,FrameLayout.LayoutParams(-1,-1));dialog.setContentView(moldura)
        dialog.setOnDismissListener { tela.encerrar();if(telaEditor===tela)telaEditor=null;if(dialogoEditorPerfil===dialog)dialogoEditorPerfil=null;telaTarefas?.update() }
        telaEditor=tela
        dialogoEditorPerfil=dialog;janelaModal(dialog);dialog.show()
        dialog.window?.apply { setBackgroundDrawableResource(android.R.color.transparent);setLayout((resources.displayMetrics.widthPixels*.99f).toInt(),ViewGroup.LayoutParams.MATCH_PARENT);setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
    }
    @Deprecated("Compatibilidade com o botão voltar do Android")
    override fun onBackPressed() {
        // Janela modal aberta (ENVIOS, editor de perfil): ela mesma trata o voltar;
        // aqui so a rede de seguranca, para o evento nunca cair na aba principal.
        if (tratarVoltarEmJanelas()) return
        if (telaTarefas != null) telaTarefas?.back { selecionarAba?.invoke(0) }
        super.onBackPressed()
    }
    /** Pedido de localização vindo do editor de tarefas: permissão, depois a tela do sistema. */
    private fun tratarLocalizacao(action: String, callback: (Boolean) -> Unit) {
        if (action == "pedir") pedirLocalizacao(callback)
        else {
            // Localização desligada no aparelho: o usuário decide na tela do sistema.
            callback(runCatching { openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); false }.getOrDefault(false))
        }
    }
    /** Permissao de contatos (029/030): pedida no aviso da tela ou pelo botao do editor. */
    private var agendaCallback: ((Boolean) -> Unit)? = null
    fun pedirAgenda(callback: ((Boolean) -> Unit)? = null) {
        if (AgendaContatos.permitida(this)) { callback?.invoke(true); return }
        if (agendaCallback != null) { callback?.invoke(false); return }
        agendaCallback = callback
        try { requestPermissions(arrayOf(AgendaContatos.PERMISSAO_LER, AgendaContatos.PERMISSAO_ESCREVER), AgendaContatos.PEDIDO_AGENDA) }
        catch (_: Exception) { agendaCallback = null; callback?.invoke(false) }
    }
    /**
     * Pede a permissao de contatos na abertura do app, uma vez por instalacao.
     * Sem isso o usuario so descobria a permissao no meio de uma tarefa de agenda.
     */
    private fun pedirAgendaInicial() {
        // O pedido e do usuario: a permissao de contatos aparece na abertura do app,
        // junto com as outras, sem esperar uma tarefa de agenda ser criada.
        if (AgendaContatos.permitida(this)) return
        if (getPreferences(MODE_PRIVATE).getBoolean("agenda_pedida", false) &&
            !shouldShowRequestPermissionRationale(AgendaContatos.PERMISSAO_LER)) return
        getPreferences(MODE_PRIVATE).edit().putBoolean("agenda_pedida", true).apply()
        pedirAgenda()
    }
    /** UM pedido por vez: o Android descarta o segundo enquanto o primeiro está aberto. */
    private fun pedirLocalizacao(callback: (Boolean) -> Unit) {
        if (LocalizacaoDispositivo.permitida(this)) { callback(true); return }
        if (localizacaoCallback != null) { callback(false); return }
        localizacaoCallback = callback
        try { requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), LOCALIZACAO_REQUEST) }
        catch (_: Exception) { localizacaoCallback = null; callback(false) }
    }
    /** Dialogs abertos ficam referenciados enquanto o seletor do sistema esta na frente,
     *  senao a janela pode ser recriada e a tela do editor se perde ao voltar. */
    private val telasVivas = ArrayList<Any>()

    /** UM pedido por vez, igual às mídias: o segundo cai vazio antes de abrir o seletor. */
    private var transferenciaCallback: ((Uri?) -> Unit)? = null
    fun escolherDestinoExportacao(name: String, callback: (Uri?) -> Unit) {
        if (transferenciaCallback != null) { callback(null); return }
        transferenciaCallback = callback
        try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, name), EXPORTAR_PERFIS_REQUEST) }
        catch (_: Exception) { transferenciaCallback = null; callback(null) }
    }
    fun escolherArquivoImportacao(callback: (Uri?) -> Unit) {
        if (transferenciaCallback != null) { callback(null); return }
        transferenciaCallback = callback
        try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/json", "text/plain", "application/octet-stream")), IMPORTAR_PERFIS_REQUEST) }
        catch (_: Exception) { transferenciaCallback = null; callback(null) }
    }

    private fun escolherMidiaTarefa(type: String, callback: (List<Uri>) -> Unit) {
        if (midiaTarefaCallback != null) { callback(emptyList()); return }
        if (type !in setOf("image","audio","video","document")) { callback(emptyList()); return }
        midiaTarefaCallback=callback
        try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(if(type=="document") "application/pdf" else "$type/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),MIDIA_TAREFA_REQUEST) }
        catch (_: Exception) { midiaTarefaCallback=null; callback(emptyList()) }
    }

    override fun onPause() {
        // A janela do Flash não deve ficar por cima de outro aplicativo: ao sair,
        // ela fecha e o FlashEventos entrega o que sobrou pela notificação.
        // O cartão que estava na tela conta como visto (senão ele voltaria em
        // laço: fechar sem consumir a fila a faz reaparecer).
        com.wca.independente.flash.FlashEventos.registrar(null)
        com.wca.independente.flash.FlashEventos.registrarFechamento(null)
        flashAtual?.let { com.wca.independente.flash.FlashEventos.concluido(applicationContext, it) }
        flashTimer.removeCallbacksAndMessages(null); fecharFlash()
        com.wca.independente.flash.FlashEventos.retomar(applicationContext)
        telaVisivel = false; telaEnvios?.pausar(); telaRecebimentos?.ativar(false); if (::warnings.isInitialized) warnings.pausar(); if (::overlay.isInitialized) pararAviso(); super.onPause()
    }
    /** Toque na notificação do Flash com o WCA já aberto: a tela já está pronta. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getIntExtra(EXTRA_FLASH, 0) == 1) {
            intent.removeExtra(EXTRA_FLASH)
            com.wca.independente.flash.FlashEventos.exibirGuardado(applicationContext)
        }
    }

    /** Volta do segundo plano: as abas passam o dominó de novo, da direita para a esquerda. */
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("recebimentos_abertos", dialogoReceiver?.isShowing == true || restaurarRecebimentos)
        super.onSaveInstanceState(outState)
    }
    @Deprecated("Android permission callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) { atualizarPermissoes(); if (::premium.isInitialized) premium.atualizarAutomatico() }
        if (requestCode == notificationPermissionRequest) {
            atualizarPermissoes()
        }
        if (requestCode == AgendaContatos.PEDIDO_AGENDA) {
            val ok = AgendaContatos.permitida(this)
            agendaCallback?.invoke(ok); agendaCallback = null; atualizarPermissoes()
            // A aba ENVIOS fica sabendo na hora: sem isso o botao ficava "morto" ate reabrir.
            telaEnvios?.respostaPermissaoAgenda(ok)
            // O sistema pode ter tirado a janela da frente para pedir a permissao.
            if (ok && dialogoEnvios?.isShowing != true && enviosEstavamAbertos) abrirEnvios()
            enviosEstavamAbertos = false
        }
        if (requestCode == LOCALIZACAO_REQUEST) {
            val cb = localizacaoCallback; localizacaoCallback = null
            cb?.invoke(LocalizacaoDispositivo.permitida(this))
            if (::permissionSection.isInitialized) atualizarPermissoes()
        }
    }
    @Deprecated("Android activity result")
    fun escolherAudioPostal(callback: (Uri?) -> Unit) {
        audioPostalCallback = callback
        try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), AUDIO_POSTAL_REQUEST) }
        catch (e: Exception) { audioPostalCallback = null; callback(null) }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == MIDIA_TAREFA_REQUEST) { telasVivas.clear(); val cb=midiaTarefaCallback; midiaTarefaCallback=null; val uris=if(resultCode==Activity.RESULT_OK && data!=null) { val clip=data.clipData; if(clip!=null) (0 until minOf(clip.itemCount,31)).mapNotNull { clip.getItemAt(it).uri } else listOfNotNull(data.data) } else emptyList(); cb?.invoke(uris); return }
        if (requestCode == AUDIO_POSTAL_REQUEST) { val cb = audioPostalCallback; audioPostalCallback = null; cb?.invoke(if (resultCode == Activity.RESULT_OK) data?.data else null); return }
        if (requestCode == EXPORTAR_PERFIS_REQUEST || requestCode == IMPORTAR_PERFIS_REQUEST) { telasVivas.clear(); val cb = transferenciaCallback; transferenciaCallback = null; cb?.invoke(if (resultCode == Activity.RESULT_OK) data?.data else null); return }
        if (resultCode == Activity.RESULT_OK) data?.data?.let {
            if (requestCode == Premium.REQUEST_PHOTO) premium.receberFoto(it)
        }
    }
    override fun onDestroy() { if (::premium.isInitialized) premium.encerrar(); dialogoEditorPerfil?.dismiss(); telaEditor=null; dialogoListaPerfis?.dismiss(); telaTarefas?.encerrar(); telaTarefas=null; telaEnvios?.encerrar(); telaEnvios=null; dialogoEnvios?.dismiss(); dialogoEnvios=null; midiaTarefaCallback=null; transferenciaCallback=null; dialogoReceiver?.dismiss(); if (::warnings.isInitialized) warnings.encerrar(); timer.removeCallbacks(poll); relogioResumo?.let { timer.removeCallbacks(it) }; avisoTimer.removeCallbacksAndMessages(null); if (::conexoes.isInitialized) conexoes.encerrar(); if (::pedidoPremiumHome.isInitialized) pedidoPremiumHome.encerrar(); worker.shutdown(); avatarWorker.shutdown(); imageWorker.shutdown(); super.onDestroy() }
}
