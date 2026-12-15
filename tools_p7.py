# -*- coding: utf-8 -*-
"""1.1.114: o perfil de notificacao que so' tem Flash nao executava nada.

A agenda de ocorrencias (executarOcorrencia) foi escrita para ENVIOS: ela filtra
as acoes por OrdemAgenda.agendavel -- que devolve false para FLASH -- e entao
exige destinatarios. Um perfil cujo gatilho e' "Notificacao de aplicativo" e cuja
unica tarefa e' "Flash de teste" caia em "Nenhuma tarefa de envio no perfil.", a
excecao era engolida pelo runCatching do receberNotificacao e o diagnostico ia
para o callback vazio do servico: nada na tela, nada no registro.

Aqui a tarefa de tela passa a rodar, o ouvinte diz se esta' conectado e cada
aviso que chega fica numa trilha curta (SharedPreferences) para o cartao do
gatilho mostrar -- sem isso a pessoa nao tem como saber se o Android entregou.
"""
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')
SERVICO = RAIZ / 'tarefas/ServicoNotificacoes.kt'
APP = RAIZ / 'tarefas/NotificacoesApp.kt'
PONTE = RAIZ / 'tarefas/TelaTarefas.kt'
ATIVIDADE = RAIZ / 'MainActivity.kt'
GERENCIADOR = RAIZ / 'tarefas/GerenciadorFluxos.kt'
FLASH = RAIZ / 'flash/FlashEventos.kt'


def aplicar(caminho, lotes):
    bruto = caminho.read_text(encoding='utf-8')
    for nome, antigo, novo in lotes:
        if novo in bruto:
            print('  ja estava:', nome)
            continue
        assert bruto.count(antigo) == 1, 'NO-FOUND[%s/%s] (%d)' % (caminho.name, nome, bruto.count(antigo))
        bruto = bruto.replace(antigo, novo, 1)
        print('  ok:', nome)
    caminho.write_text(bruto, encoding='utf-8')


# ---------------------------------------------------------------- ServicoNotificacoes
aplicar(SERVICO, [
    ('diagnostico na trilha',
     """        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) {} }
    }""",
     """        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) { codigo ->
            // Cada aviso que chega deixa uma linha na trilha do cartao do gatilho, com a
            // resposta do motor. E' o que responde "o WCA recebeu e nao fez nada" ou
            // "o Android nao entregou nada" -- hoje as duas coisas sao iguais na tela.
            NotificacoesApp.registrarAviso(app, campos, codigo)
        } }
    }

    /**
     * O Android so' chama este servico depois que a pessoa libera o acesso, e para de
     * chamar quando o APK e' atualizado -- o binder morre e nao volta sozinho. Marcar
     * a conexao aqui e' o que permite ao aplicativo ver a diferenca entre "acordo com
     * os Ajustes esta ligado" (Settings.Secure) e "o sistema esta entregando".
     */
    override fun onListenerConnected() {
        NotificacoesApp.marcarOuvinte(true)
    }

    override fun onListenerDisconnected() {
        NotificacoesApp.marcarOuvinte(false)
        // Sem isto o ouvinte fica morto ate' a pessoa desligar e ligar o acesso no
        // Ajustes (ou reiniciar o aparelho), que e' o relato classico pos-atualizacao.
        runCatching { NotificacoesApp.reconectar(applicationContext) }
    }"""),
])

# ---------------------------------------------------------------- NotificacoesApp
aplicar(APP, [
    ('estado do ouvinte + trilha + rebind',
     """    @Volatile private var listaCache: String? = null""",
     """    /** O ServicoNotificacoes esta' conectado agora? (o Android manda conectar/Desconectar). */
    @Volatile private var ouvinteVivo = false
    fun ouvinteConectado(): Boolean = ouvinteVivo
    fun marcarOuvinte(vivo: Boolean) { ouvinteVivo = vivo }

    /**
     * Pede ao sistema que reconecte o ouvinte de notificações.
     *
     * Atualizar o APK derruba o binder do ouvinte e o Android nao refaz a conexao
     * sozinho: o acesso continua marcado como ligado na lista de Ajustes, Settings.Secure
     * continua respondendo "sim", e nenhum aviso chega. requestRebind e' a unica chamada
     * segura antes de estar conectado (API 24+; o minSdk daqui e' 26), e nao faz nada
     * quando a conexao ja' existe -- entao pode ser chamada em toda abertura de tela.
     */
    fun reconectar(c: Context): Boolean = runCatching {
        if (!acessoLiberado(c)) return@runCatching false
        android.service.notification.NotificationListenerService.requestRebind(
            android.content.ComponentName(c, ServicoNotificacoes::class.java))
        true
    }.getOrDefault(false)

    private const val TRILHA = 12

    private fun prefsAvisos(c: Context) =
        c.getSharedPreferences("wca_avisos_recentes", Context.MODE_PRIVATE)

    /**
     * Guarda os ultimos avisos que o WCA viu, com a resposta do motor (pacote, app,
     * titulo, hora e resultado). Fica em disco de proposito: o aviso chega quando a
     * pessoa esta' em outro aplicativo, e ela so' vai abrir o editor depois.
     */
    fun registrarAviso(c: Context, campos: Map<String, String>, resultado: String) = runCatching {
        val linha = JSONObject()
            .put("pacote", campos["pacote"] ?: "")
            .put("app", texto(campos["app"] ?: "", 60))
            .put("titulo", texto(campos["titulo"] ?: "", 90))
            .put("quando", campos["carimbo"]?.toLongOrNull() ?: System.currentTimeMillis())
            .put("novo", campos["nova"] ?: "true")
            .put("resultado", resultado)
        val antigos = runCatching { JSONArray(prefsAvisos(c).getString("avisos", "[]") ?: "[]") }.getOrDefault(JSONArray())
        val saida = JSONArray().put(linha)
        for (i in 0 until minOf(antigos.length(), TRILHA - 1)) saida.put(antigos.get(i))
        prefsAvisos(c).edit().putString("avisos", saida.toString()).apply()
    }.getOrDefault(Unit)

    /** A trilha, do mais novo para o mais velho, em JSON. */
    fun avisosRecentes(c: Context): String = runCatching {
        prefsAvisos(c).getString("avisos", "[]") ?: "[]"
    }.getOrDefault("[]")

    fun limparAvisos(c: Context) = runCatching {
        prefsAvisos(c).edit().remove("avisos").apply()
    }.getOrDefault(Unit)

    @Volatile private var listaCache: String? = null"""),
])

# ---------------------------------------------------------------- ponte do editor
aplicar(PONTE, [
    ('ponte da trilha',
     """        @JavascriptInterface fun iconeAplicativo(pacote: String): String =
            NotificacoesApp.icone(activity.applicationContext, pacote)""",
     """        @JavascriptInterface fun iconeAplicativo(pacote: String): String =
            NotificacoesApp.icone(activity.applicationContext, pacote)
        /** Os ultimos avisos que chegaram ao ouvinte, para o cartao do gatilho mostrar. */
        @JavascriptInterface fun avisosRecentes(): String =
            com.wca.independente.tarefas.NotificacoesApp.avisosRecentes(activity.applicationContext)
        @JavascriptInterface fun ouvinteNotificacoesConectado(): Boolean =
            com.wca.independente.tarefas.NotificacoesApp.ouvinteConectado()"""),
])

# ---------------------------------------------------------------- MainActivity
aplicar(ATIVIDADE, [
    ('rebind na abertura',
     """        val ouvinteFaltando = com.wca.independente.tarefas.NotificacoesApp.usadaEmAlgumPerfil(this) &&
            !com.wca.independente.tarefas.NotificacoesApp.acessoLiberado(this)""",
     """        val ouvinteFaltando = com.wca.independente.tarefas.NotificacoesApp.usadaEmAlgumPerfil(this) &&
            !com.wca.independente.tarefas.NotificacoesApp.acessoLiberado(this)
        // Acesso ligado no Ajustes nao quer dizer aviso chegando: depois de atualizar o
        // APK o binder do ouvinte morre e o Android nao refaz a conexao. O pedido de
        // rebind e' silencioso (se ja' esta' conectado, nao muda nada), entao roda em
        // toda leitura das permissoes.
        if (!ouvinteFaltando && !com.wca.independente.tarefas.NotificacoesApp.ouvinteConectado()) {
            com.wca.independente.tarefas.NotificacoesApp.reconectar(this)
        }"""),
])

# ---------------------------------------------------------------- FlashEventos
aplicar(FLASH, [
    ('cartao de aviso do aparelho',
     """    fun mostrarDoRecebimento(c: Context, registro: JSONObject, original: String? = null) {""",
     """    /**
     * Cartao de uma notificacao do aparelho (gatilho "Notificacao de aplicativo", 16/12).
     *
     * Aqui nao existe conta, conversa nem remetente: o evento veio do Android, nao do
     * WhatsApp. O cartao mostra os MESMOS campos que o gatilho compara -- aplicativo,
     * pacote, titulo, texto, subtexto, linhas e categoria -- para a pessoa ajustar a
     * comparacao olhando o que de fato chegou, e o JSON continua copiavel.
     */
    fun mostrarDoAviso(c: Context, campos: Map<String, String>, segundos: String, aparencia: List<String>) {
        val cor = aparencia.firstOrNull { it.startsWith("cor=") }?.substring(4).orEmpty()
        val texto = aparencia.firstOrNull { it.startsWith("texto=") }?.substring(6).orEmpty()
        val fundo = aparencia.firstOrNull { it.startsWith("fundo=") }?.substring(6).orEmpty()
        val tempo = segundos.trim().toIntOrNull()?.coerceIn(1, 300) ?: SEGUNDOS_PADRAO
        enfileirar(c, montarDoAviso(campos, tempo, cor.ifBlank { corGlobal(c) }, texto.ifBlank { textoGlobal(c) },
            fundo.ifBlank { fundoGlobal(c) }))
    }

    fun montarDoAviso(campos: Map<String, String>, segundos: Int, cor: String, texto: String, fundo: String): Cartao {
        val app = campos["app"].orEmpty().ifBlank { campos["pacote"].orEmpty() }
        val linhas = mutableListOf<Pair<String, String>>()
        linhas += "Aplicativo" to app
        if (campos["pacote"].orEmpty().isNotBlank()) linhas += "Pacote" to campos.getValue("pacote")
        if (campos["titulo"].orEmpty().isNotBlank()) linhas += "Título" to campos.getValue("titulo")
        if (campos["texto"].orEmpty().isNotBlank()) linhas += "Texto" to campos.getValue("texto")
        if (campos["subtexto"].orEmpty().isNotBlank()) linhas += "Subtexto" to campos.getValue("subtexto")
        if (campos["linhas"].orEmpty().isNotBlank()) linhas += "Linhas" to campos.getValue("linhas")
        if (campos["categoria"].orEmpty().isNotBlank()) linhas += "Categoria" to campos.getValue("categoria")
        val quando = campos["carimbo"]?.toLongOrNull() ?: System.currentTimeMillis()
        linhas += "Recebido" to SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(quando))
        val json = runCatching {
            val o = JSONObject()
            for ((chave, valor) in campos) o.put(chave, valor)
            o.toString(2)
        }.getOrDefault("{}")
        return Cartao(
            tipo = "NOTIFICACAO",
            titulo = "Aviso: " + app,
            linhas = linhas,
            segundos = segundos,
            cor = cor,
            texto = texto,
            fundo = fundo,
            chave = "aviso:" + (campos["pacote"] ?: "") + ":" + (campos["carimbo"] ?: ""),
            json = json
        )
    }

    fun mostrarDoRecebimento(c: Context, registro: JSONObject, original: String? = null) {"""),
])

# ---------------------------------------------------------------- GerenciadorFluxos
aplicar(GERENCIADOR, [
    ('assinatura com o aviso',
     """                                    fonteEvento:VariaveisEvento.Fonte?=null,avisar:(String)->Unit={}) {""",
     """                                    fonteEvento:VariaveisEvento.Fonte?=null,notificacao:Map<String,String> = mapOf(),avisar:(String)->Unit={}) {"""),
    ('acoes de tela entram na ocorrencia',
     """            val acoes=etapa.acoes.filter { OrdemAgenda.agendavel(it) }
            check(acoes.isNotEmpty()) { "Nenhuma tarefa de envio no perfil." }""",
     """            // 16/12: FLASH nao e' envio. A agenda filtra por OrdemAgenda.agendavel, que
            // devolve false para o flash, entao um perfil cujo unico trabalho e' mostrar o
            // aviso na tela abortava aqui -- e o chamador engolia a excecao. A tarefa de
            // tela continua fora da fila de destinos, mas agora roda.
            val tela=etapa.acoes.withIndex().filter { it.value.tipo==MotorFluxo.TipoAcao.FLASH }.map { it.index to it.value }
            val acoes=etapa.acoes.filter { OrdemAgenda.agendavel(it) }
            check(acoes.isNotEmpty() || tela.isNotEmpty()) { "Nenhuma tarefa de envio no perfil." }"""),
    ("destinatario so' e' exigido quando ha envio",
     """            check(OrdemAgenda.destinos(etapa.acoes).isNotEmpty()) { "Destinatário ausente" }""",
     """            if (acoes.isNotEmpty()) check(OrdemAgenda.destinos(etapa.acoes).isNotEmpty()) { "Destinatário ausente" }"""),
    ('flash roda na ocorrencia',
     """            val proprias=VariaveisDoAparelho.fonte(c, null)
            for(item in fila) {""",
     """            val proprias=VariaveisDoAparelho.fonte(c, null)
            // As tarefas de tela vem primeiro: e' o que a pessoa ve quando o aviso chega.
            // Saem pela mesma contabilidade da fila (marcarDestinoFeito com destino vazio,
            // que e' como o caminho de mensagem trata o flash), entao a retomada nao repete.
            for((posicao,acao) in tela){
                if (feito.contains(posicao+"|")) continue
                val preenchida=VariaveisEvento.preencher(acao, fonteEvento, proprias)
                runCatching { com.wca.independente.flash.FlashEventos.mostrarDoAviso(c, notificacao, preenchida.conteudo, preenchida.alvos) }
                    .onSuccess { avisar("OK|$posicao|"); enviados++ }
                    .onFailure { falhas["$posicao|"]=it.message ?: it.javaClass.simpleName; avisar("FALHA|$posicao|") }
            }
            for(item in fila) {"""),
    ('resultado volta para a trilha',
     """            if (!runCatching { dbh.reservarOcorrencia(cfg.fluxo.id, cfg.revisao, quando) }.getOrDefault(false)) { informar("DUPLICADO"); continue }
            executarOcorrencia(c, cfg, quando, real, 2000L, dbh, db, fonte) {}""",
     """            if (!runCatching { dbh.reservarOcorrencia(cfg.fluxo.id, cfg.revisao, quando) }.getOrDefault(false)) { informar("DUPLICADO"); continue }
            // O resumo da execucao acompanha o aviso na trilha do cartao: sem isso a
            // pessoa nao sabe se o perfil casou e nao fez nada, ou se nem casou.
            val resumo=mutableListOf<String>()
            executarOcorrencia(c, cfg, quando, real, 2000L, dbh, db, fonte, campos) { linha -> resumo.add(linha) }
            val fim=resumo.firstOrNull { it.startsWith("FIM") } ?: "SEM_EXECUCAO"
            informar(if (resumo.any { it.startsWith("OK") }) "EXECUTOU|$fim" else "NADA_FEITO|$fim")"""),
])

print('Kotlin aplicado.')
