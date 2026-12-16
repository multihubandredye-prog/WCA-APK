package com.wca.independente.tarefas

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Fila limitada e serial. Os envios só ocorrem para fluxos explicitamente ativos. */
object GerenciadorFluxos {
    private const val EXECUCAO_LIBERADA = true
    fun disponivel(): Boolean = EXECUCAO_LIBERADA
    /**
     * Sem licensa valida o motor nao age (16/12, 00:31).
     *
     * A regra nao e' "travar o aplicativo" -- a pessoa continua podendo iniciar a API, cadastrar o
     * numero, ver as conexoes e pedir a renovacao, que e' justamente o que a 1.1.124 devolveu. E'
     * "nada mexe no WhatsApp": nem o que sai (o gate por rota do ApiLocal), nem o que entra (o
     * ServidorReceiver recusa antes de gravar), nem o que dispara (as tres portas abaixo).
     */
    private fun licencaTrava(c: Context): Boolean = try {
        com.wca.independente.ControleLicenca.motivo(c) != null
    } catch (_: Exception) { false }
    private val fila=ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,ArrayBlockingQueue(128))
    // 16/12: "Tempo de espera" do perfil. Quem espera e' este agendador, nunca a fila --
    // segurar a thread unica do motor durante a espera atrasaria todas as conversas.
    private val atrasos=java.util.concurrent.Executors.newSingleThreadScheduledExecutor {
        r -> Thread(r, "wca-atraso").apply { isDaemon = true } }
    @Volatile private var banco: BancoTarefas?=null
    /**
     * O piso de intervalo entre envios vale por CONVERSA (10/12, 14:07: "o delay na
     * resposta esta muito grande"). Era uma variavel unica para o aplicativo inteiro,
     * entao um envio para A atrasava a resposta de B -- e um aviso enviado por voce
     * mesmo, que volta pelo webhook, atrasava quem estava esperando resposta.
     */
    private val ultimaAcaoPorConversa=java.util.concurrent.ConcurrentHashMap<String,Long>()

    /** Quanto falta para o proximo envio naquela conversa. */
    private fun esperaDe(conversa: String, intervaloMs: Long): Long {
        val ultima=ultimaAcaoPorConversa[conversa] ?: 0L
        return intervaloMs-(SystemClock.elapsedRealtime()-ultima)
    }

    private fun marcado(conversa: String) {
        // A agenda do usuario passa por dezenas de conversas: o mapa nao pode crescer sem teto.
        if(ultimaAcaoPorConversa.size>512) ultimaAcaoPorConversa.clear()
        ultimaAcaoPorConversa[conversa]=SystemClock.elapsedRealtime()
    }
    /** Carimho do aviso: ISO-8601 com ou sem fuso, ou epoch em segundos/milissegundos.
     *  Um carimho ilegivel nao pode desligar o aplicativo -- nesse caso o chamador usa o
     *  relogio do telefone (e o diagnostico HORARIO_INVALIDO continua gravado no historico). */
    private fun carimboDoEvento(p: JSONObject, body: JSONObject): Long? {
        for (bruto in listOf(p.optString("Timestamp", ""), body.optString("Timestamp", ""))) {
            val v = bruto.trim()
            if (v.isEmpty()) continue
            runCatching { Instant.parse(v).toEpochMilli() }.getOrNull()?.let { return it }
            runCatching { java.time.OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
            // "2026-12-10T16:35:55.123" sem fuso: horario local de quem enviou o aviso
            runCatching { java.time.LocalDateTime.parse(v.replace(' ', 'T'))
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
            val digitos = v.replace(Regex("[^0-9]"), "")
            if (digitos.length in 10..13) runCatching {
                val n = digitos.toLong(); return if (digitos.length <= 11) n * 1000L else n
            }
        }
        return null
    }

    /** algum perfil ligado aceita mensagem enviada por mim? */
    private fun aceitaPropria(c: Context): Boolean = try {
        LeitorFluxos.lerComCache(c).any { it.fluxo.ativo && it.fluxo.incluirProprias && it.textoSomente() }
    } catch (_: Exception) { true }

    private fun banco(c: Context): BancoTarefas = banco ?: synchronized(this) {
        banco ?: BancoTarefas(c.applicationContext).also { it.recuperarInterrompidos(); banco=it }
    }
    fun receber(context: Context, recebido: JSONObject, diagnostico: (String)->Unit = {}) {
        fun informar(codigo:String) { runCatching { diagnostico(codigo) } }
        if (!EXECUCAO_LIBERADA) { informar("INDISPONIVEL");return }
        if (licencaTrava(context)) { informar("LICENCA_VENCIDA");return }
        val body=recebido.optJSONObject("dados")?.optJSONObject("body") ?: run { informar("EVENTO_INVALIDO");return }
        val p=body.optJSONObject("Payload") ?: run { informar("EVENTO_INVALIDO");return }
        val eventoRecebido=body.optString("Event")
        // Chamada tem evento proprio e o carimho vem no corpo do evento, nao no Payload
        // (as mensagens trazem nos dois). Sem esta excecao o aviso de chamada morria aqui.
        val chamada=eventoRecebido=="call.offer"||eventoRecebido=="call.terminate"
        // Eco: a protecao contra ciclo e' pelo IDENTIFICADOR da mensagem que o proprio
        // aplicativo enviou (BancoTarefas.motivoEco, em processar), nao por IsFromMe.
        // A 1.1.70 derrubava aqui toda mensagem com IsFromMe=true, antes de olhar os
        // perfis -- e o "Incluir mensagens enviadas por mim" do perfil (o campo
        // incluirProprias, conferido em MotorFluxo.java:1135) deixou de valer: quem
        // testava o perfil digitando a propria mensagem nao via nada (10/12, 16:35).
        // O atalho continua, mas so' corta quando nenhum perfil ligado aceita mensagem
        // propria; o resto da protecao contra ciclo e' o motivoEco pelo id enviado.
        if(!chamada && eventoRecebido!="message" && eventoRecebido!="message.revoked" && eventoRecebido!="status.response") { informar("EVENTO_NAO_APLICAVEL");return }
        val timestamp=carimboDoEvento(p,body) ?: run { informar("HORARIO_INVALIDO"); System.currentTimeMillis() }
        if (kotlin.math.abs(System.currentTimeMillis()-timestamp)>5*60_000L) { informar("HORARIO_FORA_JANELA");return }
        val e=InterpretadorEvento.ler(body).orElse(null) ?: run { informar("TIPO_OU_DADOS_INVALIDOS");return }
        if (e.enviadoPorMim && !aceitaPropria(context)) { informar("EVENTO_MEU"); return }
        try { fila.execute { runCatching { processar(context.applicationContext,e,diagnostico=::informar,registro=recebido) }.onFailure { informar("ERRO_PROCESSAMENTO") } } }
        catch (_: java.util.concurrent.RejectedExecutionException) { informar("FILA_CHEIA") }
    }
    internal interface Transporte {
        fun verificar(c: Context, config: LeitorFluxos.Config)
        fun enviar(c: Context, config: LeitorFluxos.Config, chat: String, acao: MotorFluxo.Acao, conferirConta: Boolean = false): String
        /** Consulta (031/032): le a API e devolve JSON, sem chat. Os transportes de teste
         *  que nunca consultam herdam esta versao. */
        fun consultar(c: Context, dispositivo: String, acao: MotorFluxo.Acao, aoMudar: (String) -> Unit = {}): String =
            error("Consulta não suportada por este transporte.")
    }
    private val real = object : Transporte {
        override fun verificar(c: Context, config: LeitorFluxos.Config) = DespachanteFluxos.verificarConta(c,config)
        override fun enviar(c: Context, config: LeitorFluxos.Config, chat: String, acao: MotorFluxo.Acao, conferirConta: Boolean) = DespachanteFluxos.enviar(c,config,chat,acao,conferirConta)
        override fun consultar(c: Context, dispositivo: String, acao: MotorFluxo.Acao, aoMudar: (String) -> Unit) = DespachanteFluxos.consultar(c,dispositivo,acao,aoMudar)
    }
    /**
     * [registro] é o evento cru do receiver (o mesmo do histórico). O Flash usa
     * para achar a mídia do evento: o Evento já interpretado só carrega a
     * extensão, não o caminho do arquivo.
     */
    @Synchronized internal fun processar(c: Context,e: MotorFluxo.Evento,transporte: Transporte = real,intervaloMs: Long = 2000L,diagnostico: (String)->Unit = {},registro: JSONObject? = null,reexecucao: Boolean = false) {
        fun informar(codigo:String) { runCatching { diagnostico(codigo) } }
        if (e.tipo !in setOf(MotorFluxo.TipoEvento.TEXTO,MotorFluxo.TipoEvento.IMAGEM,MotorFluxo.TipoEvento.AUDIO,MotorFluxo.TipoEvento.VIDEO,MotorFluxo.TipoEvento.DOCUMENTO,MotorFluxo.TipoEvento.FIGURINHA,MotorFluxo.TipoEvento.ENQUETE,MotorFluxo.TipoEvento.LINK,MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE,MotorFluxo.TipoEvento.LOCALIZACAO,MotorFluxo.TipoEvento.APAGADA,MotorFluxo.TipoEvento.RESPONDIDA_STATUS,MotorFluxo.TipoEvento.BOTAO,MotorFluxo.TipoEvento.CARROSSEL,
            // Chamada: o interpretador entrega a oferta como CHAMADA e o fim como
            // CHAMADA_ENCERRADA ("recusada" e' um filtro do gatilho, nao um tipo de evento).
            MotorFluxo.TipoEvento.CHAMADA,MotorFluxo.TipoEvento.CHAMADA_ENCERRADA)) { informar("EVENTO_NAO_APLICAVEL");return }
        val configs=LeitorFluxos.lerComCache(c); val dbh=banco(c); val db=dbh.writableDatabase
        var cfg: LeitorFluxos.Config?=null; var decisao: MotorFluxo.Decisao?=null
        db.beginTransaction()
        try {
            val now=System.currentTimeMillis()
            db.delete("eventos","recebido < ?",arrayOf((now-24*60*60_000L).toString()))
            db.delete("enviadas","criado < ?",arrayOf((now-24*60*60_000L).toString()))
            // A reexecucao remarcada pelo tempo de espera e' o mesmo evento, nao uma entrega
            // repetida da API -- por isso ela passa da reserva de 24h.
            if (!reexecucao && !dbh.registrarEvento(db,e,now)) { db.setTransactionSuccessful();informar("DUPLICADO"); return }
            val ultimaAtividade=dbh.registrarAtividade(db,e)
            fun permiteBoas(f: LeitorFluxos.Config): Boolean = !f.fluxo.temBoasVindas() || ultimaAtividade==null || (e.instante>ultimaAtividade && e.instante-ultimaAtividade>=f.horasInatividade*3_600_000L)
            if (e.enviadoPorMim) { val motivo=dbh.motivoEco(db,e);if(motivo!=null) { db.setTransactionSuccessful();informar(motivo); return } }
            var session=dbh.sessao(db,e)
            if (session!=null && session.estado=="AGUARDANDO" && now-session.atualizado>24*60*60_000L) { dbh.remover(db,e);session=null }
            // Um erro anterior não deve impedir para sempre novas mensagens. Não
            // reproduzimos a ocorrência anterior; reservas de envio incerto e IDs
            // próprios continuam protegidos separadamente contra ciclos.
            if (session!=null && session.estado=="BLOQUEADO") { dbh.remover(db,e);session=null }
            if (session!=null) {
                if (session.estado!="AGUARDANDO") { db.setTransactionSuccessful();informar("CONVERSA_BLOQUEADA");return }
                val sessaoAtual=session
                cfg=configs.firstOrNull { it.fluxo.id==sessaoAtual.fluxo && it.fluxo.ativo && it.textoSomente() && it.revisao==sessaoAtual.revisao }
                // Uma sessão aguardando não tem envio incerto. Se o perfil foi editado,
                // removê-la permite avaliar o evento contra a configuração atual.
                // EXECUTANDO/BLOQUEADO jamais são liberados por esta regra.
                if (cfg==null) { dbh.remover(db,e);session=null }
            }
            if (session!=null) {
                val vigente=cfg!!
                if(!vigente.horarioPermite(e.instante) || !vigente.origemPermite(e)) { db.setTransactionSuccessful();informar("ORIGEM_OU_HORARIO");return }
                // O freio de repeticao: com um tempo marcado, o reinicio so' vale
                // depois dele passar desde a ultima movimentacao do atendimento
                // (sessoes.atualizado). Sem tempo, cada mensagem que bate no gatilho
                // reinicia, como sempre reiniciou.
                val semFreio=vigente.intervaloRepeticaoMin<=0||now-session.atualizado>=vigente.intervaloRepeticaoMin*60_000L
                decisao=if(vigente.fluxo.repetirGatilho&&semFreio) MotorFluxo.avaliar(vigente.fluxo,e,null,null,permiteBoas(vigente)).orElse(null) else null
                if(decisao==null) decisao=MotorFluxo.avaliar(vigente.fluxo,e,session.etapa,session.enquete).orElse(null)
            } else {
                val matches=configs.filter { it.textoSomente() && it.horarioPermite(e.instante) && it.origemPermite(e) }.mapNotNull { f -> MotorFluxo.avaliar(f.fluxo,e,null,null,permiteBoas(f)).orElse(null)?.let { f to it } }
                if (matches.size==1) { cfg=matches[0].first;decisao=matches[0].second } else if(matches.size>1) { db.setTransactionSuccessful();informar("PERFIS_CONFLITANTES");return }
            }
            val config=cfg;val next=decisao
            // O tempo de espera do perfil: casou, marca para rodar depois e devolve a thread
            // para as outras conversas. A sessao nao e' gravada nesta passada (gravada, a
            // reexecucao se veria como conversa em atendimento e caia em CONVERSA_BLOQUEADA).
            if (!reexecucao && config!=null && next!=null && config.atrasoSegundos>0) {
                db.setTransactionSuccessful(); informar("ADIADO")
                adiar(config.atrasoSegundos*1000L) {
                    try { fila.execute { runCatching { processar(c,e,transporte,intervaloMs,diagnostico,registro,true) }
                        .onFailure { runCatching { diagnostico("ERRO_PROCESSAMENTO") } } } }
                    catch (_: java.util.concurrent.RejectedExecutionException) { runCatching { diagnostico("FILA_CHEIA") } }
                }
                return
            }
            if (config!=null && next!=null) dbh.guardar(db,e,config.fluxo.id,config.revisao,next.etapa,"","EXECUTANDO")
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        val config=cfg ?: run { informar("SEM_PERFIL_CORRESPONDENTE");return }; val next=decisao ?: run { informar("AGUARDANDO_OPCAO");return }
        if(next.acoes.isEmpty() && !(next.mostrarMenu && next.opcoes.isNotEmpty())) { informar("SEM_TAREFA_DE_ENVIO") }
        val mostraMenu=next.mostrarMenu && next.opcoes.isNotEmpty()
        var ignorouChamadaDeGrupo=false   // "Encerrar chamada" em call.offer de grupo
        var algumEnvio=false             // houve tarefa que chegou a ser tratada?
        var fase="VERIFICACAO"
        try {
            transporte.verificar(c,config)
            var enquete=""
            fun enviarMenu() {
                if (next.mostrarMenu && next.opcoes.isNotEmpty() && enquete.isEmpty()) {
                val atual=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==config.fluxo.id && it.fluxo.ativo && it.textoSomente() && it.revisao==config.revisao }
                check(atual!=null && !c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false)) { "Fluxo alterado ou WCA pausado." }
                // Um menu por grupo de resposta do card, com o nome do card na frente -- o texto
                // vem do MotorFluxo (e' o que a guarda JVM mede), para a tela e o envio dizerem a
                // mesma coisa. Cada menu e' um envio separado, com a espera e o registro de sempre.
                for (menu in next.textosMenu()) {
                val espera=esperaDe(e.conversa,intervaloMs);if(espera>0) Thread.sleep(espera)
                dbh.reservarEnvio(db,e.conta,e.conversa)
                fase="ENVIO"
                val idMenu=transporte.enviar(c,config,e.conversa,MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO,menu,emptyList()),conferirConta=false);marcado(e.conversa)
                dbh.confirmarEnvio(db,e.conta,e.conversa,idMenu)
                dbh.guardarEnvioPerfil(db,e.conta,e.conversa,config.fluxo.id,idMenu)
                }
            }
            }
            // Diagnostico do fim do caminho: um perfil so' de Flash nao "confirma envio".
            var soFlash = next.acoes.isNotEmpty()
            // Houve so tarefas de ligar/desligar perfil? Sem elas o sucesso nao pode ser
            // anunciado como "ENVIO_CONFIRMADO": nada foi enviado no WhatsApp.
            var soPerfil = next.acoes.isNotEmpty()
            var houvePerfil = false       // alguma tarefa de perfil rodou ate' o fim
            var mudouPerfil = false       // e o estado de pelo menos um perfil mudou de fato
            // Variaveis do evento dentro do texto das tarefas ({name}, {number}, {time}...):
            // quem monta a fonte e' o webhook (ParserTasker), e o texto so' e' reescrito na
            // hora de enviar -- o perfil guardado continua com o {nome} que o usuario digitou,
            // entao o mesmo perfil serve para qualquer pessoa (pedido 10/12).
            // O evento cru chega como [registro] (o mesmo que o Flash usa para achar a
            // midia); sem ele -- tarefa agendada, transporte de teste -- nao ha o que
            // trocar e a tarefa sai intacta.
            val variaveisDoEvento = registro?.optJSONObject("variaveis")
            val bruta = if (variaveisDoEvento == null) null else VariaveisEvento.Fonte { chave ->
                if (variaveisDoEvento.has(chave)) variaveisDoEvento.optString(chave, "") else null
            }
            // Aviso de chamada nao traz nome (so' o numero). Sem a agenda como reserva,
            // "{name}" sairia vazio na ligacao -- o que o usuario testou em 10/12, 14:04.
            val fonte = VariaveisEvento.comNomeDaAgenda(bruta) { numero ->
                runCatching { AgendaContatos.nome(c, numero) }.getOrDefault("")
            }
            // 1.1.95: a variavel que a pessoa criou, com o texto dela, guardada no aparelho. E'
            // lida UMA vez antes do laco de tarefas (o mesmo cuidado do recibo de envio) e vem
            // null para quem nunca criou nada -- ai a tarefa passa pelo motor exatamente como
            // passava antes. Nome que o aviso traz continua sendo do aviso: a fonte consulta o
            // evento antes de responder.
            val proprias = VariaveisDoAparelho.fonte(c, fonte)
            for ((indice,acao) in next.acoes.withIndex()) {
                if (indice==next.posicaoMenu) enviarMenu()
                if (acao.tipo!=MotorFluxo.TipoAcao.FLASH) soFlash=false
                if (acao.tipo!=MotorFluxo.TipoAcao.GERENCIAR_PERFIL) soPerfil=false
                // 10/12, o pedido do usuario: "Encerrar chamada" so vale em chamada
                // individual. A oferta de um grupo pertence ao grupo -- a API derruba
                // pelo CallID (pending_calls.go: target = groupJID), entao um "sim"
                // ali jogaria fora a chamada do grupo inteiro, que nao era o alvo.
                // A tarefa e' saltada sem POST, sem reserva e sem erro: as outras
                // tarefas do perfil seguem rodando normalmente.
                if (acao.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA && e.origem==MotorFluxo.Origem.GRUPO) {
                    ignorouChamadaDeGrupo=true; continue
                }
                algumEnvio=true
                val atual=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==config.fluxo.id && it.fluxo.ativo && it.textoSomente() && it.revisao==config.revisao }
                check(atual!=null && !c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false)) { "Fluxo alterado ou WCA pausado." }
                val espera=esperaDe(e.conversa,intervaloMs);if(espera>0) Thread.sleep(espera)
                // Apagar status nunca age na conversa do evento: o destino e o proprio status.
                val ehStatus=acao.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS || acao.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS_ID || acao.publicaStatus()
                // Consultas (031/032) nao tem destinatario nem reserva de envio: leem a API
                // uma vez e guardam o JSON no resultado da tarefa.
                // Flash de teste: nao tem destinatario, nao reserva envio e nao passa
                // pelo transporte. Sem este ramo o destino cairia na conversa do evento
                // e o flash seria tratado como mensagem a enviar.
                val flash=acao.tipo==MotorFluxo.TipoAcao.FLASH
                val consulta=acao.consulta() && !flash
                // Gerenciar perfil: nao escolhe conversa, nao envia nada e nao reserva
                // envio -- mexe no estado dos perfis gravados no aparelho.
                val gerencia=acao.gerenciaPerfil()
                // Chamada: a API nao disca em grupo, entao o alvo e' quem ligou (ou quem
                // mandou a mensagem que acionou o perfil), nunca o JID do grupo.
                val alvosChamada=listOf(if (e.remetente.isNotBlank()) e.remetente else e.conversa)
                val destinos=if(flash || gerencia) listOf("") else if(ehStatus) listOf("status@broadcast") else if(consulta) listOf("")
                    else if(acao.tipo==MotorFluxo.TipoAcao.CHAMADA||acao.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) alvosChamada
                    else (acao.tarefaTexto?.resolver(e.conversa) ?: listOf(e.conversa))
                val enviada=VariaveisEvento.preencher(when {
                    acao.tipo==MotorFluxo.TipoAcao.APAGAR -> {
                        // As tres opcoes do editor: a mensagem do evento, a ultima enviada pelo
                        // proprio perfil nesta conversa, ou um identificador informado.
                        require(destinos.size==1 && destinos[0]==FiltroOrigens.normalizar(e.conversa)) { "Exclusão exige a conversa do evento." }
                        val alvo=acao.alvoExclusao()
                        val id=when(alvo) {
                            "EVENTO" -> e.id
                            "PROPRIA" -> dbh.ultimoEnvioPerfil(db,e.conta,e.conversa,config.fluxo.id)
                                ?: error("Este perfil ainda não enviou mensagem nesta conversa. Use uma mensagem recebida ou informe o identificador.")
                            else -> acao.idExclusao()
                        }
                        require(id.matches(Regex("[0-9A-Za-z._-]{1,200}"))) { "Identificador da mensagem inválido." }
                        MotorFluxo.Acao(acao.tipo,acao.conteudo,acao.opcoes,acao.tarefaTexto,id,acao.imagem,0,null,null,acao.alvos,
                            acao.imagemBotoes,acao.tituloBotoes,acao.rodapeBotoes,acao.pixTitular,acao.pixTipoChave,
                            acao.mencoes,acao.carrosselImagens,acao.carrosselBotao,acao.carrosselTitulos)
                    }
                    acao.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA -> {
                        // Encerrar a chamada que acionou o perfil: o CallID vem no evento,
                        // entregue em respostaId como no ramo do APAGAR acima. Fora de uma
                        // chamada recebida nao ha o que derrubar -- em "chamada encerrada" a
                        // conversa ja caiu, e em recusada automatica a API ja derrubou.
                        require(e.tipo==MotorFluxo.TipoEvento.CHAMADA) { "Encerrar chamada só age num perfil acionado por chamada recebida." }
                        require(e.id.matches(Regex("[0-9A-Za-z._-]{1,200}"))) { "Identificador da chamada indisponível." }
                        // O CallID vai em `conteudo`, como faz MARCAR_LIDA logo abaixo: o
                        // construtor que recebe respostaId e' reservado a citacao.
                        MotorFluxo.Acao(acao.tipo,e.id,acao.opcoes,acao.tarefaTexto,"",acao.imagem,0,null,null,acao.alvos,
                            acao.imagemBotoes,acao.tituloBotoes,acao.rodapeBotoes,acao.pixTitular,acao.pixTipoChave,
                            acao.mencoes,acao.carrosselImagens,acao.carrosselBotao,acao.carrosselTitulos)
                    }
                    acao.tipo==MotorFluxo.TipoAcao.RESPONDER_STATUS -> {
                        // A citacao e o proprio status respondido, que chegou no evento; sem ele
                        // nada e enviado. O identificador do rascunho e so um recurso de teste.
                        val idStatusResposta=if (e.statusRespondido.isNotBlank()) e.statusRespondido else acao.idStatusInformado()
                        require(idStatusResposta.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Status respondido indisponível." }
                        MotorFluxo.Acao(acao.tipo,acao.conteudo,acao.opcoes,acao.tarefaTexto,idStatusResposta,null,0,null,acao.idStatus,acao.alvos,
                            acao.imagemBotoes,acao.tituloBotoes,acao.rodapeBotoes,acao.pixTitular,acao.pixTipoChave,
                            acao.mencoes,acao.carrosselImagens,acao.carrosselBotao,acao.carrosselTitulos)
                    }
                    acao.tipo==MotorFluxo.TipoAcao.MARCAR_LIDA && acao.conteudo.isBlank() -> {
                        // Sem identificador na tarefa, vale a mensagem que acionou o perfil.
                        // O ID vai em `conteudo` (o construtor com respostaId exigiria
                        // citação e recusaria a acao). Sem evento, o erro e' explicito.
                        require(e.id.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Esta tarefa precisa da mensagem recebida que acionou o perfil para saber o que marcar como lido. Informe o identificador na tarefa." }
                        MotorFluxo.Acao(acao.tipo,e.id,acao.opcoes,acao.tarefaTexto,"",null,0,null,null,acao.alvos,
                            acao.imagemBotoes,acao.tituloBotoes,acao.rodapeBotoes,acao.pixTitular,acao.pixTipoChave,
                            acao.mencoes,acao.carrosselImagens,acao.carrosselBotao,acao.carrosselTitulos)
                    }
                    acao.tarefaTexto?.citarMensagem==true -> {
                        // Dois caminhos, um identificador.Automatico: a mensagem que
                        // acionou o perfil (so' vale na conversa do evento, senao a
                        // citacao apontaria para uma mensagem que nao existe no chat).
                        // Informado: o ID digitado na tarefa, que libera a citação em
                        // perfil de horario e em destinatarios escolhidos -- o WhatsApp
                        // recusa se o ID nao for desta conversa, e o erro aparece no
                        // diagnostico do envio.
                        val idManual = acao.tarefaTexto!!.idCitar
                        val id = if (idManual.isNotBlank()) idManual else e.id
                        if (idManual.isBlank()) require(destinos.size==1 && destinos[0]==FiltroOrigens.normalizar(e.conversa)) { "Mensagem para citação indisponível." }
                        require(id.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Mensagem para citação indisponível." }
                        MotorFluxo.Acao(acao.tipo,acao.conteudo,acao.opcoes,acao.tarefaTexto,id,acao.imagem,0,null,null,acao.alvos,
                            acao.imagemBotoes,acao.tituloBotoes,acao.rodapeBotoes,acao.pixTitular,acao.pixTipoChave,
                            acao.mencoes,acao.carrosselImagens,acao.carrosselBotao,acao.carrosselTitulos)
                    }
                    else -> acao
                }, fonte, proprias)
                for (destino in destinos) {
                    val current=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==config.fluxo.id && it.fluxo.ativo && it.textoSomente() && it.revisao==config.revisao }
                    check(current!=null && !c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false)) { "Perfil alterado ou pausado." }
                    val intervalo=esperaDe(e.conversa,intervaloMs);if(intervalo>0) Thread.sleep(intervalo)
                    if (gerencia) {
                        // "PROPRIO" e o perfil que esta rodando a tarefa. Guardar o id real no
                        // rascunho quebraria um perfil duplicado: apontaria para o original.
                        fase="PERFIL"
                        val alvosPedidos = acao.opcoes.map { Pair(acao.perfilDoAlvo(it), acao.modoDoAlvo(it)) }
                        val alvos = alvosPedidos.map { (id, _) -> if (id == "PROPRIO") config.fluxo.id else id }.distinct()
                        val modoDe = HashMap<String, String>()
                        alvosPedidos.forEach { (id, m) -> modoDe[if (id == "PROPRIO") config.fluxo.id else id] = m }
                        val trocados = ArmazenamentoFluxos.trocarAtivos(c, alvos.map { Pair(it, modoDe[it] ?: acao.conteudo) })
                        // Perfil que nao esta na lista nao pode virar sucesso silencioso.
                        require(trocados.faltando.isEmpty()) { "Perfil não encontrado: " + trocados.faltando.joinToString(", ") }
                        // Sem confirmacao do aparelho nao ha o que anunciar: a falha sobe para
                        // o diagnostico (PERFIL_NAO_CONFIRMADO), como em todo envio nao confirmado.
                        require(trocados.confirmados.size == alvos.size) { "O aparelho não confirmou o estado dos perfis." }
                        houvePerfil = true
                        mudouPerfil = trocados.mudados.isNotEmpty()
                        // Perfil desligado nao deve continuar acordado na agenda do sistema.
                        if (mudouPerfil) runCatching { AgendaAndroid.replanejar(c) }
                        // Daqui pra frente o que pode falhar e o envio das outras tarefas, nao
                        // esta mudanca: sem isto um perfil que se desligou e falhou na tarefa
                        // seguinte seria anunciado como "perfis nao alterados".
                        fase="ENVIO"
                    } else if (flash) {
                        // O cartao e' montado e enfileirado na hora; o perfil continua o
                        // caminho normalmente (as outras tarefas da etapa seguem valendo).
                        runCatching { com.wca.independente.flash.FlashEventos.mostrarDoEvento(c,e,enviada.conteudo,enviada.alvos,registro,enviada.flashTitulo,enviada.flashTexto) }
                    } else if (consulta) {
                        // Mesmo caminho do "enviar", mas sem chat: o resultado e o JSON.
                        // Perfil nao tem onde guardar o JSON: a consulta roda e o resultado
                        // fica no diagnostico, sem reserva de envio e sem marcar mensagem.
                        fase="ENVIO"
                        // Consulta nao envia nada: uma falha aqui (ex.: tarefa sem a mensagem
                        // de origem) fica registrada, mas nao bloqueia o perfil.
                        runCatching { transporte.consultar(c,config.dispositivo,enviada) };marcado(e.conversa)
                    } else if (enviada.tipo==MotorFluxo.TipoAcao.APAGAR || enviada.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS || enviada.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS_ID) {
                        // Apagar não cria mensagem: nenhuma reserva de envio é criada.
                        fase="EXCLUSAO"
                        transporte.enviar(c,config,destino,enviada,conferirConta=false);marcado(destino)
                    } else if (enviada.tipo==MotorFluxo.TipoAcao.CHAMADA || enviada.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) {
                        // Chamada e "encerrar chamada" nao produzem mensagem: o call_id
                        // devolvido pela API nao e' citavel nem serve como "ultima enviada",
                        // entao nada e registrado (mesma regra de quem publica status).
                        //
                        // Sem este tipo aqui, a tarefa caia no ramo de mensagem: reservarEnvio
                        // marcava o numero de quem ligou, o /call/reject respondia sem
                        // message_id (DespachanteFluxos devolve "" de proposito) e
                        // confirmarEnvio lancava "Envio sem identificador confirmado." -- a
                        // reserva ficava presa e a chamada seguinte explodia em "Envio
                        // anterior neste destino sem confirmacao." antes de enviar. Por isso a
                        // tarefa funcionou so na primeira chamada (10/12, print 10:16).
                        fase="ENVIO"
                        transporte.enviar(c,config,destino,enviada,conferirConta=false);marcado(destino)
                    } else if (enviada.publicaStatus()) {
                        // Status sobe para status@broadcast: nao ha conversa nem destinatario
                        // para registrar, e o message_id nao serve como ultima mensagem.
                        fase="ENVIO"
                        transporte.enviar(c,config,destino,enviada,conferirConta=false);marcado(destino)
                    } else {
                        dbh.reservarEnvio(db,e.conta,destino)
                        fase="ENVIO"
                        val id=transporte.enviar(c,config,destino,enviada,conferirConta=false);marcado(destino)
                        // confirmacao exige identificador; sem ele a reserva do destino tem de
                        // ser solta na hora, senao o proximo evento deste numero esbarra em
                        // "Envio anterior neste destino sem confirmacao." por dez minutos.
                        if (id.isBlank()) { dbh.liberarReserva(db,e.conta,destino); error("A API não confirmou o envio.") }
                        dbh.confirmarEnvio(db,e.conta,destino,id)
                        dbh.guardarEnvioPerfil(db,e.conta,destino,config.fluxo.id,id)
                        if (acao.tipo==MotorFluxo.TipoAcao.ENQUETE) { check(enquete.isEmpty() && id.isNotBlank()) { "Enquete não confirmada." };enquete=id }
                    }
                }
            }
            if(next.posicaoMenu==next.acoes.size) enviarMenu()
            if (next.encerrado) dbh.remover(db,e) else dbh.guardar(db,e,config.fluxo.id,config.revisao,next.etapa,enquete,"AGUARDANDO")
            informar(if(next.acoes.isEmpty() && !mostraMenu) "SEM_TAREFA_DE_ENVIO" else if(ignorouChamadaDeGrupo && !algumEnvio) "CHAMADA_DE_GRUPO_IGNORADA" else if(soFlash) "FLASH_EXIBIDO" else if(soPerfil && houvePerfil && mudouPerfil) "PERFIS_ALTERADOS" else if(soPerfil && houvePerfil) "PERFIS_JA_IGUAIS" else "ENVIO_CONFIRMADO")
        } catch (_: Exception) { dbh.bloquear(e);informar(when(fase) { "ENVIO" -> "ENVIO_NAO_CONFIRMADO"; "EXCLUSAO" -> "EXCLUSAO_NAO_CONFIRMADA"; "PERFIL" -> "PERFIS_NAO_ALTERADOS"; else -> "FALHA_PREPARACAO" }) }
    }
    /**
     * Ordem dos envios de uma ocorrencia agendada: GRUPO POR GRUPO.
     *
     * Antes era tarefa por tarefa (todas as imagens iam para o grupo 1, depois a
     * tarefa seguinte...). O usuario pediu o contrario: "o grupo numero um recebe
     * todas as imagens, depois o grupo dois recebe todas". Entao primeiro se monta
     * a lista de acoes agendaveis (na ordem da tela) e depois o laco de fora e' o
     * destino.
     *
     * Cada par (posicao da acao, destino) e' gravado em `agenda_feitas` assim que
     * o envio e' confirmado. Uma falha em UM destino (limite do WhatsApp, grupo
     * sem permissao) nao interrompe os outros e nao perde a ocorrencia: o que deu
     * certo fica marcado e o motivo vai para o diagnostico.
     */
    @Synchronized internal fun processarAgendado(c:Context,id:String,rev:String,quando:Long,transporte:Transporte=real,intervaloMs:Long=2000L) {
        val cfg=AgendaAndroid.valido(c,id,rev,quando,System.currentTimeMillis()) ?: return
        val dbh=banco(c);val db=dbh.writableDatabase
        if (!dbh.reservarOcorrencia(id,rev,quando)) return
        executarOcorrencia(c,cfg,quando,transporte,intervaloMs,dbh,db)
    }


    /**
     * Notificação postada no aparelho (gatilho NOTIFICACAO, 15/12).
     *
     * Não passa pelo caminho do evento de WhatsApp: ali tudo depende de conta, conversa
     * e remetente, e uma notificação não tem nenhum dos três. Entra pelo mesmo caminho do
     * horário marcado -- a OCCORRENCIA --, que já exige destinatário explícito em cada
     * tarefa. Assim o perfil avisado por notificação faz exatamente o que o perfil de
     * horário faz, e nenhuma mensagem pode sair "para a conversa do evento".
     *
     * O carimbo da notificação é o instante da ocorrência: re-postagem do mesmo aviso cai
     * na reserva do banco e não roda duas vezes, e o que já rodou não some com um erro de
     * outro destino (mesma regra do agendamento).
     */
    fun receberNotificacao(c: Context, campos: Map<String, String>, diagnostico: (String) -> Unit = {}) {
        if (!EXECUCAO_LIBERADA) { runCatching { diagnostico("INDISPONIVEL") }; return }
        // 16/12, 00:31: gatilho de notificacao tambem mexe no WhatsApp -- nao roda sem licenca.
        if (licencaTrava(c)) { runCatching { diagnostico("LICENCA_VENCIDA") }; return }
        try {
            fila.execute { runCatching { processarNotificacao(c.applicationContext, campos, diagnostico) }
                .onFailure { runCatching { diagnostico("ERRO_PROCESSAMENTO") } } }
        } catch (_: Exception) { runCatching { diagnostico("FILA_CHEIA") } }
    }

    @Synchronized internal fun processarNotificacao(c: Context, campos: Map<String, String>, diagnostico: (String) -> Unit = {}) {
        fun informar(codigo: String) { runCatching { diagnostico(codigo) } }
        val quando = campos["carimbo"]?.toLongOrNull()?.takeIf { it > 0 } ?: System.currentTimeMillis()
        val pacote = campos["pacote"].orEmpty()
        val queCasa = LeitorFluxos.lerComCache(c).filter {
            it.fluxo.ativo && it.textoSomente() && it.horarioPermite(quando) &&
                it.fluxo.gatilhos.any { g -> MotorFluxo.notificacaoCasa(g, pacote, campos) }
        }
        if (queCasa.isEmpty()) { informar("SEM_PERFIL_CORRESPONDENTE"); return }
        val dbh = banco(c)
        val db = dbh.writableDatabase
        // As variaveis do evento: {notif_title}, {notif_app}... Nome que o WCA nao
        // conhece fica intacto no texto, como em todo o resto do parser.
        val fonte = VariaveisEvento.Fonte { chave -> NotificacoesApp.VARIAVEIS[chave]?.let { campos[it] } }
        for (cfg in queCasa) {
            if (!runCatching { dbh.reservarOcorrencia(cfg.fluxo.id, cfg.revisao, quando) }.getOrDefault(false)) { informar("DUPLICADO"); continue }
            // O resumo da execucao acompanha o aviso na trilha do cartao: sem isso a
            // pessoa nao sabe se o perfil casou e nao fez nada, ou se nem casou.
            if (cfg.atrasoSegundos > 0) {
                // Mesmo trato do caminho de mensagem: a ocorrencia ja' esta' reservada no
                // banco (reservarOcorrencia), entao adiar nao pode rodar duas vezes. Val
                // proprio da volta: a espera roda depois do laco, e o perfil dela e' o
                // desta volta -- nao o ultimo que o laco viu.
                val adiada = cfg
                informar("ADIADO")
                adiar(adiada.atrasoSegundos*1000L) {
                    try { fila.execute { rodarOcorrencia(c, adiada, quando, campos, fonte, dbh) { codigo -> runCatching { diagnostico(codigo) } } } }
                    catch (_: java.util.concurrent.RejectedExecutionException) { runCatching { diagnostico("FILA_CHEIA") } }
                }
                continue
            }
            // sem referencia de funcao local: a mesma coisa, escrita como lambda,
            // vale para qualquer versao do compilador
            rodarOcorrencia(c, cfg, quando, campos, fonte, dbh) { codigo -> runCatching { diagnostico(codigo) } }
        }
    }

    /** Roda um perfil casado com o aviso e devolve o resumo para a trilha do cartao. */
    @Synchronized internal fun rodarOcorrencia(c: Context, cfg: LeitorFluxos.Config, quando: Long,
                                               campos: Map<String, String>, fonte: VariaveisEvento.Fonte?,
                                               dbh: BancoTarefas, informar: (String) -> Unit) {
        val resumo = mutableListOf<String>()
        executarOcorrencia(c, cfg, quando, real, 2000L, dbh, dbh.writableDatabase, fonte, campos) { linha -> resumo.add(linha) }
        val fim = resumo.firstOrNull { it.startsWith("FIM") } ?: "SEM_EXECUCAO"
        informar(if (resumo.any { it.startsWith("OK") }) "EXECUTOU|$fim" else "NADA_FEITO|$fim")
    }

    /** Entrega `bloco` na fila do motor depois de `ms`, sem segurar ninguem ate la. */
    private fun adiar(ms: Long, bloco: () -> Unit) {
        // Runnable explicito: schedule() tem tambem a versao Callable e o compilador
        // nao decidiria sozinho.
        try { atrasos.schedule(Runnable { try { bloco() } catch (_: Exception) { } }, ms, TimeUnit.MILLISECONDS) }
        catch (_: java.util.concurrent.RejectedExecutionException) { }
    }

    /** Roda a ocorrencia inteira (ou so' o que falta, na retomada). */
    internal fun executarOcorrencia(c:Context,cfg:LeitorFluxos.Config,quando:Long,transporte:Transporte,intervaloMs:Long,
                                    dbh:BancoTarefas,db:android.database.sqlite.SQLiteDatabase,
                                    fonteEvento:VariaveisEvento.Fonte?=null,notificacao:Map<String,String> = mapOf(),avisar:(String)->Unit={}) {
        val id=cfg.fluxo.id; val rev=cfg.revisao
        // Toda execucao passa por aqui -- agenda, notificacao e retomada. O perfil de horario
        // nunca viu o ServidorReceiver, entao era a porta que faltava para "tudo ativo" com a
        // licenca vencida (16/12, 00:31). A ocorrencia continua reservada no banco: o que nao
        // roda e a acao, nao a historia do perfil.
        if (licencaTrava(c)) { runCatching { avisar("LICENCA_VENCIDA") }; return }
        var sucesso=false
        var enviados=0
        val falhas=LinkedHashMap<String,String>()
        try {
            check(!c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false))
            transporte.verificar(c,cfg)
            val etapa=cfg.fluxo.etapas[cfg.fluxo.inicio] ?: error("Etapa ausente")
            check(etapa.opcoes.isEmpty() && etapa.acoes.isNotEmpty())
            // 16/12: FLASH nao e' envio. A agenda filtra por OrdemAgenda.agendavel, que
            // devolve false para o flash, entao um perfil cujo unico trabalho e' mostrar o
            // aviso na tela abortava aqui -- e o chamador engolia a excecao. A tarefa de
            // tela continua fora da fila de destinos, mas agora roda.
            val tela=etapa.acoes.withIndex().filter { it.value.tipo==MotorFluxo.TipoAcao.FLASH }.map { it.index to it.value }
            val acoes=etapa.acoes.filter { OrdemAgenda.agendavel(it) }
            check(acoes.isNotEmpty() || tela.isNotEmpty()) { "Nenhuma tarefa de envio no perfil." }
            val feito=dbh.destinosFeitos(id,rev,quando)
            // Grupo por grupo: cada destino recebe TODAS as acoes antes do proximo.
            val fila=OrdemAgenda.montar(etapa.acoes,feito)
            if (acoes.isNotEmpty()) check(OrdemAgenda.destinos(etapa.acoes).isNotEmpty()) { "Destinatário ausente" }
            // 1.1.95: a ocorrencia agendada nao tem aviso acionando, mas a variavel criada pela
            // pessoa tem texto proprio e troca igual (decisao do usuario para a 1.1.95). Lida uma
            // vez fora do laco, como no caminho do evento: ler preferencia a cada tarefa e caro.
            val proprias=VariaveisDoAparelho.fonte(c, null)
            // As tarefas de tela vem primeiro: e' o que a pessoa ve quando o aviso chega.
            // Saem pela mesma contabilidade da fila (marcarDestinoFeito com destino vazio,
            // que e' como o caminho de mensagem trata o flash), entao a retomada nao repete.
            for((posicao,acao) in tela){
                if (feito.contains("$posicao|")) continue   // Int + String nao existe em Kotlin (a build 1.1.114 caiu aqui)
                val preenchida=VariaveisEvento.preencher(acao, fonteEvento, proprias)
                runCatching { com.wca.independente.flash.FlashEventos.mostrarDoAviso(c, notificacao, preenchida.conteudo, preenchida.alvos, preenchida.flashTitulo, preenchida.flashTexto) }
                    .onSuccess {
                        // Destino vazio e' como o caminho de mensagem marca o flash: a retomada
                        // de uma ocorrencia cortada nao mostra o mesmo cartao duas vezes.
                        runCatching { dbh.marcarDestinoFeito(id, rev, quando, posicao, "", "") }
                        avisar("OK|$posicao|"); enviados++
                    }
                    .onFailure { falhas["$posicao|"]=it.message ?: it.javaClass.simpleName; avisar("FALHA|$posicao|") }
            }
            for(item in fila) {
                val destino=item.destino; val posicao=item.posicao; val acao=item.acao
                val atual=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==id && it.fluxo.ativo && it.textoSomente() && it.revisao==rev }
                check(atual!=null && !c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false))
                val espera=esperaDe(destino,intervaloMs);if(espera>0)Thread.sleep(espera)
                try {
                    dbh.reservarEnvio(db,cfg.fluxo.conta,destino)
                    val msg=transporte.enviar(c,cfg,destino,VariaveisEvento.preencher(acao, fonteEvento, proprias),conferirConta=false);marcado(destino)
                    dbh.confirmarEnvio(db,cfg.fluxo.conta,destino,msg)
                    dbh.marcarDestinoFeito(id,rev,quando,posicao,destino,msg)
                    if(msg.isNotBlank()) dbh.guardarEnvioPerfil(db,cfg.fluxo.conta,destino,cfg.fluxo.id,msg)
                    enviados++
                    avisar("OK|$posicao|$destino")
                } catch(e:Exception) {
                    // Um destino com problema nao derruba os outros nem a ocorrencia.
                    runCatching { dbh.liberarReserva(db,cfg.fluxo.conta,destino) }
                    falhas["$posicao|$destino"]=e.message ?: e.javaClass.simpleName
                    avisar("FALHA|$posicao|$destino|${e.message ?: e.javaClass.simpleName}")
                }
            }
            sucesso=true
        } finally {
            dbh.finalizarOcorrencia(id,rev,quando,sucesso)
            avisar("FIM|$enviados|${falhas.size}|"+falhas.entries.take(5).joinToString(";") { it.key+"="+it.value })
        }
    }

    /** Sem acessar o diário em paralelo ao processamento e sem expor conteúdo das conversas. */
    fun contarBloqueadas(c: Context, callback: (Long) -> Unit) { try { fila.execute { callback(runCatching { banco(c).totalBloqueadas() }.getOrDefault(-1)) } } catch (_: Exception) { callback(-1) } }
    fun limparSessoes(c: Context, callback: (Boolean) -> Unit) { try { fila.execute { callback(runCatching { banco(c).zerarSessoes(); true }.getOrDefault(false)) } } catch (_: Exception) { callback(false) } }
}
