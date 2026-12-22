package com.wca.independente.tarefas

import android.content.Context
import com.wca.independente.ApiLocal
import org.json.JSONArray
import org.json.JSONObject

/**
 * Executa tarefas avulsas na hora: nada é salvo em perfis, nada vira gatilho.
 * A montagem das requisições é a mesma do editor (DespachanteFluxos.montar), para
 * que uma tarefa avulsa envie exatamente o que enviaria dentro de um perfil.
 */
object ExecutorAvulso {
    data class Resultado(val enviados: Int, val falhas: List<String>, val total: Int)

    /** O que a consulta (031/032) devolveu, para o painel mostrar. */
    data class Consulta(val json: String, val falhas: List<String>)

    /** Confere se a conta informada está conectada, como o fluxo faz antes de enviar. */
    fun verificarConta(c: Context, account: String, dispositivo: String) {
        val arr=ApiLocal.listaDispositivos(ApiLocal.requisicao(c,"GET","/devices"))
        val ok=(0 until arr.length()).any { i ->
            val d=arr.optJSONObject(i) ?: return@any false
            d.optString("id")==dispositivo && d.optString("state").equals("logged_in",true) &&
                d.optString("jid").substringBefore('@').substringBefore(':')==account
        }
        check(ok) { "Conta configurada não está conectada." }
    }

    /** Converte a ação avulsa para a ação do motor, sem destinatários nem citação. */
    internal fun paraMotor(action: ExecucaoTarefas.Acao, chat: String): MotorFluxo.Acao {
        val type = when (action.type) {
            ExecucaoTarefas.Tipo.TEXTO -> MotorFluxo.TipoAcao.TEXTO
            ExecucaoTarefas.Tipo.IMAGEM -> MotorFluxo.TipoAcao.IMAGEM
            ExecucaoTarefas.Tipo.AUDIO -> MotorFluxo.TipoAcao.AUDIO
            ExecucaoTarefas.Tipo.VIDEO -> MotorFluxo.TipoAcao.VIDEO
            ExecucaoTarefas.Tipo.DOCUMENTO -> MotorFluxo.TipoAcao.DOCUMENTO
            ExecucaoTarefas.Tipo.ENQUETE -> MotorFluxo.TipoAcao.ENQUETE
            ExecucaoTarefas.Tipo.LINK -> MotorFluxo.TipoAcao.LINK
            ExecucaoTarefas.Tipo.LOCALIZACAO -> MotorFluxo.TipoAcao.LOCALIZACAO
            ExecucaoTarefas.Tipo.APAGAR -> MotorFluxo.TipoAcao.APAGAR
            ExecucaoTarefas.Tipo.APAGAR_STATUS -> MotorFluxo.TipoAcao.APAGAR_STATUS
            ExecucaoTarefas.Tipo.APAGAR_STATUS_ID -> MotorFluxo.TipoAcao.APAGAR_STATUS_ID
            ExecucaoTarefas.Tipo.STATUS_TEXTO -> MotorFluxo.TipoAcao.STATUS_TEXTO
            ExecucaoTarefas.Tipo.STATUS_IMAGEM -> MotorFluxo.TipoAcao.STATUS_IMAGEM
            ExecucaoTarefas.Tipo.STATUS_VIDEO -> MotorFluxo.TipoAcao.STATUS_VIDEO
            ExecucaoTarefas.Tipo.RESPONDER_STATUS -> MotorFluxo.TipoAcao.RESPONDER_STATUS
            ExecucaoTarefas.Tipo.OBTER_AVATAR -> MotorFluxo.TipoAcao.OBTER_AVATAR
            ExecucaoTarefas.Tipo.ADICIONAR_AVATAR_AGENDA -> MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA
            ExecucaoTarefas.Tipo.REMOVER_AVATAR_AGENDA -> MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA
            ExecucaoTarefas.Tipo.CRIAR_GRUPO -> MotorFluxo.TipoAcao.CRIAR_GRUPO
            ExecucaoTarefas.Tipo.GERENCIAR_ADMIN -> MotorFluxo.TipoAcao.GERENCIAR_ADMIN
            // Grupo que ja existe: foto, nome, anuncio e sair.
            ExecucaoTarefas.Tipo.GRUPO_IMAGEM -> MotorFluxo.TipoAcao.GRUPO_IMAGEM
            ExecucaoTarefas.Tipo.GRUPO_NOME -> MotorFluxo.TipoAcao.GRUPO_NOME
            ExecucaoTarefas.Tipo.GRUPO_ANUNCIO -> MotorFluxo.TipoAcao.GRUPO_ANUNCIO
            ExecucaoTarefas.Tipo.GRUPO_SAIR -> MotorFluxo.TipoAcao.GRUPO_SAIR
            ExecucaoTarefas.Tipo.GRUPO_RESTRICAO -> MotorFluxo.TipoAcao.GRUPO_RESTRICAO
            ExecucaoTarefas.Tipo.GRUPO_TOPICO -> MotorFluxo.TipoAcao.GRUPO_TOPICO
            ExecucaoTarefas.Tipo.PERFIL_NOME -> MotorFluxo.TipoAcao.PERFIL_NOME
            ExecucaoTarefas.Tipo.MARCAR_LIDA -> MotorFluxo.TipoAcao.MARCAR_LIDA
            ExecucaoTarefas.Tipo.FIXAR_CONVERSA -> MotorFluxo.TipoAcao.FIXAR_CONVERSA
            ExecucaoTarefas.Tipo.MENSAGEM_TEMPORARIA -> MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA
            ExecucaoTarefas.Tipo.BOTOES_INTERATIVOS -> MotorFluxo.TipoAcao.BOTOES_INTERATIVOS
            ExecucaoTarefas.Tipo.LISTA_INTERATIVA -> MotorFluxo.TipoAcao.LISTA_INTERATIVA
            ExecucaoTarefas.Tipo.PIX_CARD -> MotorFluxo.TipoAcao.PIX_CARD
            ExecucaoTarefas.Tipo.MENCAO_FANTASMA -> MotorFluxo.TipoAcao.MENCAO_FANTASMA
            ExecucaoTarefas.Tipo.CARROSSEL -> MotorFluxo.TipoAcao.CARROSSEL
            ExecucaoTarefas.Tipo.CHAMADA -> MotorFluxo.TipoAcao.CHAMADA
        }
        val image = if (action.type in setOf(ExecucaoTarefas.Tipo.IMAGEM, ExecucaoTarefas.Tipo.AUDIO, ExecucaoTarefas.Tipo.VIDEO,
                ExecucaoTarefas.Tipo.DOCUMENTO, ExecucaoTarefas.Tipo.STATUS_IMAGEM, ExecucaoTarefas.Tipo.STATUS_VIDEO))
            MotorFluxo.Imagem(action.legenda, action.visualizacaoUnica, action.comprimir) else null
        // Chamada: nao tem mensagem nem legenda (a API nao aceita texto na chamada).
        // O token do arquivo fica em `conteudo', duracao e URL tem campo proprio.
        if (action.type==ExecucaoTarefas.Tipo.CHAMADA)
            return MotorFluxo.Acao(type, action.content, action.options, action.callDuration, action.callAudioUrl)
        val loc = if (action.type==ExecucaoTarefas.Tipo.LOCALIZACAO)
            (if (action.localizacaoAtual) MotorFluxo.TarefaLocalizacao.current()
             else MotorFluxo.TarefaLocalizacao.fixa(action.latitude, action.longitude)) else null
        // Avatar e agenda nao enviam nada: vao direto para DespachanteFluxos.consultar.
        if (action.query()) {
            // 031 pode trazer contatos/grupos escolhidos: a lista vai junto para o
            // Despachante consultar cada um (numero, LID ou grupo).
            return MotorFluxo.Acao(type, action.content, action.options, null, "", null, 0, null, null, action.target)
        }
        // Botoes interativos: o corpo e' o proprio conteudo; titulo, rodape e imagem
        // de cabecalho vao em campos proprios (a lista de destinatarios fica livre).
        if (action.type==ExecucaoTarefas.Tipo.BOTOES_INTERATIVOS || action.type==ExecucaoTarefas.Tipo.LISTA_INTERATIVA
            || action.type==ExecucaoTarefas.Tipo.PIX_CARD || action.type==ExecucaoTarefas.Tipo.MENCAO_FANTASMA
            || action.type==ExecucaoTarefas.Tipo.CARROSSEL) {
            val taskText=TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), action.content,
                action.encaminhada, action.duracaoSegundos, 0)
            return MotorFluxo.Acao(type, action.content, action.options, taskText, "", null, action.closingMinutes, loc,
                null, emptyList(), action.buttonsImage, action.buttonsTitle, action.footerButtons,
                action.pixTitular, action.pixKeyType, action.mencoes, action.carrosselImagens, action.carouselButton, action.carrosselTitulos)
        }
        // O MotorFluxo so aceita taskText em TEXTO e em midia. LINK e LOCALIZACAO
        // vao sem ela: localizacao nem tem mensagem (e o texto sairia como "tarefa de
        // texto incompleta"), e link tem o proprio campo.
        if (action.type==ExecucaoTarefas.Tipo.LINK || action.type==ExecucaoTarefas.Tipo.LOCALIZACAO) {
            return MotorFluxo.Acao(type, action.content, action.options, null, "", null, action.closingMinutes, loc)
        }
        if (action.type==ExecucaoTarefas.Tipo.TEXTO) {
            // Tarefa avulsa nao cita nem escolhe destino: o destinatario vem da caixa,
            // e o DespachanteFluxos usa o chat informado no corpo.
            val taskText=TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), action.content, action.encaminhada, action.duracaoSegundos, action.digitandoSegundos)
            return MotorFluxo.Acao(type, action.content, action.options, taskText, "", null, action.closingMinutes, loc)
        }
        // Imagem, video, audio e arquivo TAMBEM precisam de taskText: o MotorFluxo recusa
        // midia sem ela ("Imagem inválida"). Era por isso que todo envio de imagem falhava.
        // O MotorFluxo exige taskText em midia e amarra taskText.mensagem==acao.conteudo.
        // Como conteudo e o TOKEN do arquivo, a mensagem recebe o token; a legenda que vai
        // para o WhatsApp esta em acao.legenda (lida pelo DespachanteFluxos).
        val tarefaMidia = if (image!=null && action.type in setOf(ExecucaoTarefas.Tipo.IMAGEM,
                ExecucaoTarefas.Tipo.VIDEO, ExecucaoTarefas.Tipo.AUDIO, ExecucaoTarefas.Tipo.DOCUMENTO,
                ExecucaoTarefas.Tipo.STATUS_IMAGEM, ExecucaoTarefas.Tipo.STATUS_VIDEO))
            TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                action.content, action.encaminhada, action.duracaoSegundos, action.digitandoSegundos)
        else null
        // Status de texto e resposta a status levam o texto em taskText; a resposta
        // ainda leva o identificador do status respondido em idStatus (sem citar mensagem).
        val taskText = when (action.type) {
            ExecucaoTarefas.Tipo.STATUS_TEXTO, ExecucaoTarefas.Tipo.RESPONDER_STATUS ->
                TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), action.content, false, 0, 0)
            else -> tarefaMidia
        }
        // Responder a um status cita o status respondido: o identificador vai em respostaId,
        // que e o campo lido pelo DespachanteFluxos para o reply_message_id.
        val citacao = if (action.type==ExecucaoTarefas.Tipo.RESPONDER_STATUS) action.statusId else ""
        return MotorFluxo.Acao(type, action.content, action.options, taskText, citacao, image, action.closingMinutes, loc,
            when (action.type) {
                ExecucaoTarefas.Tipo.APAGAR_STATUS, ExecucaoTarefas.Tipo.APAGAR_STATUS_ID, ExecucaoTarefas.Tipo.RESPONDER_STATUS ->
                    TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), action.statusId, false, 0, 0, true)
                else -> null
            })
    }

    /** Lista de textos do rascunho, com teto de itens e de tamanho por item. */
    private fun lerLista(json: JSONObject, key: String, maxItem: Int, maxItens: Int): List<String> {
        val arr = json.optJSONArray(key) ?: return emptyList()
        require(arr.length() <= maxItens) { "Itens demais: $chave" }
        return (0 until arr.length()).map { n ->
            val v = arr.optString(n, ""); require(v.length <= maxItem) { "Campo longo: $chave" }; v
        }
    }

    /** Lê o rascunho enviado pelo editor avulso. */
    fun lerAcao(json: JSONObject): ExecucaoTarefas.Acao {
        fun inteiro(key: String): Int { val v=json.opt(key); require(v is Int && (v as Int) in 0..100000) { "Valor inválido: $chave" }; return v }
        fun text(key: String, max: Int): String { val v=json.optString(key,""); require(v.length<=max) { "Campo longo: $chave" }; return v }
        val type = runCatching { ExecucaoTarefas.Tipo.valueOf(json.getString("type")) }.getOrElse { error("Tipo de tarefa inválido.") }
        // Chamada e' OPCIONAL: o editor so' manda o campo em acoes do tipo CHAMADA,
        // e rascunhos antigos nem tinham o campo. Ausente vale 0 (mesma regra do
        // ArmazenamentoFluxos). Antes, toda acao que nao fosse de chamada morria no
        // envio com "Valor inválido: callDuration" -- o texto simples da aba
        // ENVIOS nunca enviava.
        val callDuration = (json.opt("callDuration") as? Number)?.toInt() ?: 0
        require(callDuration in 0..100000) { "Valor inválido: callDuration" }
        val options = json.optJSONArray("options") ?: JSONArray()
        // Enquete aceita 12 opcoes; a lista interativa usa uma opcao para o botao e
        // mais ate' 30 linhas, entao o teto aqui e' o da lista (31).
        require(options.length()<=31) { "Muitas opções." }
        val list = (0 until options.length()).map { require(options.opt(it) is String) { "Opção inválida na tarefa." }; options.getString(it) }
        val localizacao = json.optJSONObject("localizacao") ?: JSONObject()
        require(localizacao.opt("current")==null || localizacao.opt("current") is Boolean) { "A localização pode ser atual ou fixa." }
        val midiasJson = json.optJSONArray("medias") ?: JSONArray()
        require(midiasJson.length()<=30) { "Muitas mídias." }
        val medias = (0 until midiasJson.length()).map { require(midiasJson.opt(it) is String) { "Mídia inválida na lista da tarefa." }; midiasJson.getString(it) }
        val legendasJson = json.optJSONArray("legendas") ?: JSONArray()
        require(legendasJson.length()<=30) { "Muitas legendas." }
        val legendas = (0 until legendasJson.length()).map { require(legendasJson.opt(it) is String) { "Legenda inválida na lista da tarefa." }; legendasJson.getString(it) }
        // 031: contatos/grupos escolhidos na tela. Cada JID e validado no ExecucaoTarefas.
        val alvosJson = json.optJSONArray("target") ?: JSONArray()
        // Eliminar grupos usa a mesma lista: o limite de 100 vale para os dois.
        require(alvosJson.length()<=ExecucaoTarefas.MAX_ALVOS_AVATAR) { "Alvos demais para esta tarefa." }
        val target = (0 until alvosJson.length()).map { require(alvosJson.opt(it) is String) { "Destinatário inválido na lista da tarefa." }; alvosJson.getString(it) }
        return ExecucaoTarefas.Acao(type, text("content",5000), list, text("legenda",5000),
            json.optBoolean("visualizacaoUnica",false), json.optBoolean("comprimir",false), json.optBoolean("encaminhada",false),
            inteiro("duracao"), inteiro("digitando"), inteiro("closingMinutes"),
            localizacao.optBoolean("current",false), localizacao.optString("latitude",""), localizacao.optString("longitude",""),
            text("statusId",200), medias, legendas, target, text("buttonsImage",500),
            text("buttonsTitle",60), text("footerButtons",60),
            // Tarefas novas: nome/tipo da chave no cartao Pix, mencoes (telefones ou
            // "@everyone") e os caminhos do carrossel com o rotulo do botao.
            text("pixTitular",60), text("pixKeyType",40), lerLista(json,"mencoes",200,20),
            text("carrosselImagens",4000), text("carouselButton",20), lerLista(json,"carrosselTitulos",60,10),
            // Chamada: teto de duracao da API (3600) -- o ExecucaoTarefas corta em 600.
            callDuration, text("callAudioUrl",500))
    }

    /**
     * Dispara a lista inteira. Cada destinatário é independente: uma falha não
     * interrompe os demais, e o resultado diz quantos foram e quais falharam.
     *
     * Uma tarefa com galeria manda TODAS as mídias: cada token vira um envio com a
     * sua legenda. Antes só o primeiro token saía, e as outras imagens ficavam no rascunho.
     */
    /**
     * Consultas (031/032) nao tem destinatario: rodam uma vez e devolvem o JSON.
     * Uma falha nao interrompe as outras, igual ao envio.
     */
    fun consultar(c: Context, dispositivo: String, actions: List<ExecucaoTarefas.Acao>,
                  intervalSeconds: Int, aoMudar: (String) -> Unit): Consulta {
        val parts = JSONArray(); val falhas = mutableListOf<String>()
        for ((indice, action) in actions.withIndex()) {
            if (indice>0 && intervalSeconds>0) Thread.sleep(intervalSeconds*1000L)
            aoMudar("enviando")
            // 031 com contatos/grupos: um avatar por alvo, cada um numa entrada propria da
            // mesma tarefa. Antes so o numero digitado era consultado.
            // Grupo e criacao/promocao: UMA chamada para a tarefa inteira (a API recebe
            // todos os participantes juntos). O progresso por participante e emitido
            // dentro do Despachante, na mesma janela.
            // Grupo que ja existe (foto/nome/anuncio/sair) tambem e UMA chamada por
            // tarefa: em GRUPO_SAIR a lista de grupos roda de uma vez, com uma linha
            // por grupo emitida pelo Despachante.
            // Nome do perfil e marcar como lida tambem sao UMA chamada por tarefa: nao
            // tem conversa (o alvo e o dispositivo) e os alvos vao dentro da propria acao.
            if (action.type==ExecucaoTarefas.Tipo.CRIAR_GRUPO || action.type==ExecucaoTarefas.Tipo.GERENCIAR_ADMIN
                || action.mexeEmGrupo() || action.tarefaDaConta() || action.mexeEmConversa()) {
                runCatching { DespachanteFluxos.consultar(c, dispositivo, paraMotor(action, ""), aoMudar) }
                    .onSuccess { parts.put(JSONObject().put(action.type.name, it)) }
                    .onFailure { falhas.add("Tarefa ${indice + 1} · ${action.type.name}: ${textoErro(it)}") }
                continue
            }
            // 031 com contatos/grupos escolhidos: um avatar por alvo.
            val target = if (action.type==ExecucaoTarefas.Tipo.OBTER_AVATAR) action.target else emptyList()
            if (target.isEmpty()) {
                // O numero digitado e o proprio rotulo do progresso.
                val label = action.content.ifBlank { "Tarefa ${indice + 1}" }
                runCatching { DespachanteFluxos.consultar(c, dispositivo, paraMotor(action, ""), aoMudar) }
                // "contato|pos/total|nome|estado" chega do AgendaContatos; o resto e fase.
                    .onSuccess {
                        parts.put(JSONObject().put(action.type.name, it))
                        if (action.type==ExecucaoTarefas.Tipo.OBTER_AVATAR) aoMudar("contato|1/1|$rotulo|ok")
                    }
                    .onFailure {
                        falhas.add("Tarefa ${indice + 1} · ${action.type.name}: ${textoErro(it)}")
                        if (action.type==ExecucaoTarefas.Tipo.OBTER_AVATAR) aoMudar("contato|1/1|$rotulo|falhou")
                    }
                continue
            }
            val motor = paraMotor(action, "")
            for ((position, jid) in target.withIndex()) {
                // A janela mostra QUEM esta sendo consultado: numero ou grupo, com posicao.
                aoMudar("contato|${position + 1}/${target.size}|${jid}|processando")
                runCatching {
                    DespachanteFluxos.consultar(c, dispositivo,
                        MotorFluxo.Acao(motor.type, motor.content, motor.options, null, "", null, 0, null, null, listOf(jid)),
                        aoMudar)
                }.onSuccess {
                    parts.put(JSONObject().put(action.type.name, it))
                    // Fecha a linha deste alvo na janela: sem isso ela ficava em
                    // "Consultando..." ate o fim e o progresso nunca andava.
                    aoMudar("contato|${position + 1}/${target.size}|$jid|ok")
                }.onFailure {
                    falhas.add("Avatar $jid: ${textoErro(it)}")
                    aoMudar("contato|${position + 1}/${target.size}|$jid|falhou")
                }
            }
        }
        return Consulta(JSONObject().put("query", parts).toString(), falhas)
    }

    fun enviarMidias(c: Context, account: String, dispositivo: String, target: ExecucaoTarefas.Destinatario,
                     action: ExecucaoTarefas.Acao, intervalSeconds: Int, aoMudar: (String) -> Unit,
                     aoOperar: (Int, Int) -> Unit = { _, _ -> }): Int {
        val tokens = action.tokensMidia()
        if (tokens.size <= 1) { aoOperar(1, 1); executar(c, account, dispositivo, target, action, intervalSeconds, aoMudar); return 1 }
        var enviados = 0
        tokens.forEachIndexed { position, token ->
            aoOperar(position + 1, tokens.size)
            val uma = ExecucaoTarefas.Acao(action.type, token, action.options, action.legendaDe(position),
                action.visualizacaoUnica, action.comprimir, action.encaminhada, action.duracaoSegundos,
                action.digitandoSegundos, action.closingMinutes, action.localizacaoAtual,
                action.latitude, action.longitude, action.statusId)
            executar(c, account, dispositivo, target, uma, intervalSeconds, aoMudar)
            enviados++
        }
        return enviados
    }

    /**
     * Dispara a lista inteira. Cada destinatário é independente: uma falha não
     * interrompe os demais, e o resultado diz quantos foram e quais falharam.
     */
    fun executar(c: Context, account: String, dispositivo: String, target: ExecucaoTarefas.Destinatario,
                 action: ExecucaoTarefas.Acao, intervalSeconds: Int, aoMudar: (String) -> Unit): String {
        require(intervalSeconds in 0..10) { "Intervalo inválido." }
        verificarConta(c, account, dispositivo)
        require(!c.getSharedPreferences("api_local", Context.MODE_PRIVATE).getBoolean("wca_pausado", false)) { "WCA está pausado." }
        if (action.type==ExecucaoTarefas.Tipo.LOCALIZACAO) {
            // Falha explicita e cedo: sem permissao ou com o GPS desligado o envio
            // nao pode sair, e o usuario precisa saber exatamente o que ajustar.
            check(LocalizacaoDispositivo.permitida(c)) { "Ative a permissão de localização para o WCA nas configurações do Android." }
            check(LocalizacaoDispositivo.ligada(c)) { "Ative a localização do aparelho (GPS) e tente de novo." }
        }
        val efetiva = if (action.type==ExecucaoTarefas.Tipo.APAGAR && action.content!="ID")
            throw IllegalArgumentException("Este alvo precisa de um perfil: a mensagem do evento ou a última enviada não existem em tarefa avulsa.")
        else action
        // Avatar/agenda/conta: le a API e devolve o JSON na hora, sem chat e sem envio.
        if (action.query()) {
            aoMudar("enviando")
            // Tarefa de conta nao tem conversa: o chat e o proprio numero conectado.
            // A acao leva os alvos escolhidos (marcar como lida age em cada um deles).
            val contaNumero = account.substringBefore('@').substringBefore(':')
            val json=DespachanteFluxos.consultar(c, dispositivo,
                paraMotor(action, if (action.tarefaDaConta()) contaNumero else ""), aoMudar)
            if (intervalSeconds>0) Thread.sleep(intervalSeconds*1000L)
            return json
        }
        // Publicar e apagar status sobem para status@broadcast, independente da conversa
        // escolhida. Sem incluir o apagar, ele ia para o numero da conta e o Despachante
        // recusava com "Destino do status inválido". (A consulta ja saiu no return acima.)
        val chat = if (action.noStatus()) "status@broadcast" else ExecucaoTarefas.jidEfetivo(target)
        aoMudar("digitando")
        // 1.1.95: a aba ENVIOS nao tem aviso acionando ninguem, mas a variavel que a pessoa criou
        // tem texto proprio e vale em qualquer tarefa -- foi a decisao do usuario. Sem esta passada
        // o {nome_criado} partia cru para o WhatsApp, exatamente o que a janela promete evitar.
        // A fonte do aviso e' null de proposito: nao ha evento, entao nada de nome de mensagem.
        val motor = VariaveisEvento.preencher(paraMotor(efetiva, chat), null, VariaveisDoAparelho.source(c, null))
        if (motor.taskText?.digitandoSegundos ?: 0 > 0) {
            fun presenca(p: String) {
                val r=ApiLocal.requisicao(c,"POST","/send/chat-presence",dispositivo,JSONObject().put("phone",chat).put("action",p).toString())
                check(r.optString("code")=="SUCCESS") { "A API não confirmou o indicador de digitação." }
            }
            presenca("start")
            try { Thread.sleep((motor.taskText?.digitandoSegundos ?: 0)*1000L) } finally { runCatching { presenca("stop") } }
        }
        // "Obter a localização atual" precisa ser resolvida ANTES de montar: o montar
        // recebe apenas coordenadas e recusa loc.atual. O editor de perfis faz isso em
        // DespachanteFluxos.enviar; aqui a montagem e chamada direto, entao faltava.
        val efetivo = if (motor.type==MotorFluxo.TipoAcao.LOCALIZACAO && motor.tarefaLocalizacao?.current==true) {
            val (lat,lon)=LocalizacaoDispositivo.obter(c)
            MotorFluxo.Acao(motor.type, motor.content, motor.options, motor.taskText,
                motor.respostaId, motor.image, 0, MotorFluxo.TarefaLocalizacao.fixa(lat,lon))
        } else motor
        // Chamada: com arquivo da galeria vai em multipart (a API nao abre o caminho do
        // telefone); com URL, ou sem audio, continua no JSON.
        if (efetivo.type==MotorFluxo.TipoAcao.CHAMADA) {
            aoMudar("enviando")
            val (mensagem, id) = DespachanteFluxos.enviarChamada(c, dispositivo, chat, efetivo)
            if (intervalSeconds>0) Thread.sleep(intervalSeconds*1000L)
            check(mensagem.isNotBlank()) { "A API não confirmou a chamada." }
            return id
        }
        // Carrossel da galeria sobe em multipart; os demais tipos continuam no JSON.
        if (efetivo.type==MotorFluxo.TipoAcao.CARROSSEL) {
            aoMudar("enviando")
            val (mensagem, id) = DespachanteFluxos.enviarCarrossel(c, dispositivo, chat, efetivo)
            if (intervalSeconds>0) Thread.sleep(intervalSeconds*1000L)
            check(mensagem.isNotBlank()) { "A API não confirmou o envio." }
            return id
        }
        val (rota, body) = DespachanteFluxos.montar(c, chat, efetivo)
        aoMudar("enviando")
        val resposta = ApiLocal.requisicao(c, "POST", rota, dispositivo, body.toString())
        check(resposta.optString("code")=="SUCCESS") { "A API não confirmou o envio." }
        if (intervalSeconds>0) Thread.sleep(intervalSeconds*1000L)
        return resposta.optJSONObject("results")?.optString("message_id").orEmpty()
    }
}
