package com.wca.independente.tarefas

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** Lê somente configurações já validadas pelo armazenamento privado. */
object LeitorFluxos {
    data class Config(val fluxo: MotorFluxo.Fluxo, val dispositivo: String, val revisao: String,
                      val horarioAtivo: Boolean, val inicio: String, val fim: String, val dias: Set<Int>, val origens: Set<String>, val horasInatividade: Int = 24, val intervaloFaixaMin: Int = 0, val intervaloRepeticaoMin: Int = 0,
                      /** Tempo de espera do perfil (cartao de PROPRIEDADES): segundos entre o
                       *  gatilho bater e as tarefas rodarem. 0 = roda na hora, como sempre. */
                      val atrasoSegundos: Int = 0) {
        /**
         * Tarefas que a execucao automatica do perfil sabe rodar.
         *
         * O nome ficou de quando so' existia texto. Hoje ele governa QUALQUER acao
         * do caminho: uma tarefa fora desta lista (marcar como lida, por exemplo)
         * fazia o perfil inteiro ser ignorado -- sem aviso nenhum na tela.
         * PERFIL_NOME e MARCAR_LIDA ja' tem ramo proprio em Acao e em
         * GerenciadorFluxos/DespachanteFluxos.
         * GERENCIAR_PERFIL entrou aqui pelo mesmo motivo: fora desta lista o
         * perfil inteiro deixa de executar, e nao aparece aviso nenhum na tela.
         */
        fun textoSomente(): Boolean {
            val acoesOk = fluxo.etapas.values.all { etapa -> etapa.acoes.all { it.tipo==MotorFluxo.TipoAcao.TEXTO || it.tipo==MotorFluxo.TipoAcao.PERFIL_NOME || it.tipo==MotorFluxo.TipoAcao.MARCAR_LIDA || it.tipo==MotorFluxo.TipoAcao.GERENCIAR_PERFIL || it.tipo==MotorFluxo.TipoAcao.FIXAR_CONVERSA || it.tipo==MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA || it.tipo==MotorFluxo.TipoAcao.ENQUETE || it.tipo==MotorFluxo.TipoAcao.LINK || it.tipo==MotorFluxo.TipoAcao.LOCALIZACAO || it.tipo==MotorFluxo.TipoAcao.APAGAR || it.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS || it.tipo==MotorFluxo.TipoAcao.APAGAR_STATUS_ID || it.tipo==MotorFluxo.TipoAcao.STATUS_TEXTO || it.tipo==MotorFluxo.TipoAcao.RESPONDER_STATUS || it.tipo==MotorFluxo.TipoAcao.OBTER_AVATAR || it.tipo==MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA || it.tipo==MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA || it.tipo==MotorFluxo.TipoAcao.GRUPO_RESTRICAO || it.tipo==MotorFluxo.TipoAcao.GRUPO_TOPICO || it.tipo==MotorFluxo.TipoAcao.BOTOES_INTERATIVOS || it.tipo==MotorFluxo.TipoAcao.CHAMADA || it.tipo==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA || it.tipo==MotorFluxo.TipoAcao.FLASH || ((it.tipo==MotorFluxo.TipoAcao.IMAGEM || it.tipo==MotorFluxo.TipoAcao.VIDEO || it.tipo==MotorFluxo.TipoAcao.AUDIO || it.tipo==MotorFluxo.TipoAcao.DOCUMENTO || it.tipo==MotorFluxo.TipoAcao.STATUS_IMAGEM || it.tipo==MotorFluxo.TipoAcao.STATUS_VIDEO) && it.tarefaTexto!=null && it.imagem!=null) } }
            if (fluxo.tipoGatilho==MotorFluxo.TipoEvento.HORARIO) return acoesOk
            if (fluxo.ehMulti()) return fluxo.gatilhos.all { it.tipo in setOf(MotorFluxo.TipoEvento.TEXTO,MotorFluxo.TipoEvento.QUALQUER,MotorFluxo.TipoEvento.BOAS_VINDAS,MotorFluxo.TipoEvento.IMAGEM,MotorFluxo.TipoEvento.AUDIO,MotorFluxo.TipoEvento.VIDEO,MotorFluxo.TipoEvento.DOCUMENTO,MotorFluxo.TipoEvento.MIDIA,MotorFluxo.TipoEvento.FIGURINHA,MotorFluxo.TipoEvento.ENQUETE,MotorFluxo.TipoEvento.LINK,MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE,MotorFluxo.TipoEvento.LOCALIZACAO,MotorFluxo.TipoEvento.APAGADA,MotorFluxo.TipoEvento.RESPONDIDA_STATUS,MotorFluxo.TipoEvento.BOTAO,MotorFluxo.TipoEvento.CARROSSEL,
                MotorFluxo.TipoEvento.CHAMADA,MotorFluxo.TipoEvento.CHAMADA_RECUSADA,MotorFluxo.TipoEvento.CHAMADA_ENCERRADA,
                // Notificacao de app: o motor dela e' a ocorrencia (mesma regra do HORARIO),
                // mas fora desta lista o perfil inteiro deixa de executar, sem aviso na tela.
                MotorFluxo.TipoEvento.NOTIFICACAO) } && acoesOk
            return fluxo.tipoGatilho in setOf(MotorFluxo.TipoEvento.TEXTO,MotorFluxo.TipoEvento.QUALQUER,MotorFluxo.TipoEvento.BOAS_VINDAS,MotorFluxo.TipoEvento.IMAGEM,MotorFluxo.TipoEvento.AUDIO,MotorFluxo.TipoEvento.VIDEO,MotorFluxo.TipoEvento.DOCUMENTO,MotorFluxo.TipoEvento.MIDIA,MotorFluxo.TipoEvento.FIGURINHA,MotorFluxo.TipoEvento.ENQUETE,MotorFluxo.TipoEvento.LINK,MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE,MotorFluxo.TipoEvento.LOCALIZACAO,MotorFluxo.TipoEvento.APAGADA,MotorFluxo.TipoEvento.RESPONDIDA_STATUS,MotorFluxo.TipoEvento.BOTAO,MotorFluxo.TipoEvento.CARROSSEL,
                MotorFluxo.TipoEvento.CHAMADA,MotorFluxo.TipoEvento.CHAMADA_RECUSADA,MotorFluxo.TipoEvento.CHAMADA_ENCERRADA,MotorFluxo.TipoEvento.NOTIFICACAO) && acoesOk
        }
        /**
         * Lista de conversas do topo do perfil. Para chamada vale tambem o JID de quem
         * ligou (e os digitos do numero), porque a chamada em grupo chega com ChatID do
         * grupo e a API mexe no sufixo do autor.
         */
        fun origemPermite(e: MotorFluxo.Evento): Boolean =
            if (e.tipo==MotorFluxo.TipoEvento.CHAMADA || e.tipo==MotorFluxo.TipoEvento.CHAMADA_ENCERRADA)
                FiltroOrigens.permiteChamada(origens,e.conversa,e.remetente)
            else FiltroOrigens.permite(origens,e.conversa)
        fun horarioPermite(instante: Long): Boolean = !horarioAtivo || JanelaHorario.permite(instante,java.time.ZoneId.systemDefault(),inicio,fim,dias)
    }
    /** Contatos/grupos escolhidos na tarefa (marcar como lida, grupos, avatar). */
    private fun lerAlvos(a: JSONObject): List<String> {
        val arr=a.optJSONArray("alvos") ?: return emptyList()
        return (0 until arr.length()).map {
            require(arr.opt(it) is String) { "Destinatário da tarefa inválido." }
            arr.getString(it)
        }
    }
    private fun canonical(v: Any?): String = when (v) {
        is JSONObject -> v.keys().asSequence().toList().sorted().joinToString(",", "{", "}") { JSONObject.quote(it)+":"+canonical(v.get(it)) }
        is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canonical(v.get(it)) }
        is String -> JSONObject.quote(v)
        null, JSONObject.NULL -> "null"
        else -> v.toString()
    }
    /**
     * Titulo e texto livres do Flash do perfil (16/12).
     *
     * O corte de tamanho e' o mesmo da tela: o que passar disso seria cortado na hora
     * de desenhar o cartao, entao corta-se ja' na leitura e o perfil salvo e' o que roda.
     */
    private fun aplicarFlash(a: MotorFluxo.Acao, o: JSONObject) {
        a.flashTitulo = o.optString("flashTitulo", "").take(120)
        a.flashTexto = o.optString("flashTexto", "").take(2000)
    }

    fun lerTarefaTexto(a: JSONObject): TarefaTexto? {
        if (!a.has("tarefaTexto")) return null
        // Consultas (031/032) nao tem mensagem: so um numero ou nada.
        if (a.optString("tipo") in setOf("OBTER_AVATAR","ADICIONAR_AVATAR_AGENDA","REMOVER_AVATAR_AGENDA")) return null
        if (a.optString("tipo")=="APAGAR") {
            val t=a.getJSONObject("tarefaTexto")
            return TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), t.optString("mensagem",""), false, 0, 0, true)
        }
        // Chamada: a API nao aceita texto na chamada, entao a tarefa nao traz
        // tarefaTexto nenhum (o token do arquivo fica em `conteudo`).
        // GERENCIAR_PERFIL entrou na lista em 14/12: a tarefa nao tem mensagem nenhuma,
        // e sem ela aqui o require de abaixo recusava o perfil com "Failed requirement.".
        // Tipos sem mensagem que ainda carregam tarefaTexto no rascunho (APAGAR_STATUS
        // guarda so o statusId; marcar como lida e sair de grupo nao enviam nada):
        // antes caia tudo em "Campo inválido: conteudo" e o perfil nao salvava.
        if (a.optString("tipo") in setOf("MARCAR_LIDA","GRUPO_SAIR","APAGAR_STATUS","APAGAR_STATUS_ID",
                "OBTER_AVATAR","ADICIONAR_AVATAR_AGENDA","REMOVER_AVATAR_AGENDA","PERFIL_NOME",
                "CRIAR_GRUPO","GERENCIAR_ADMIN","GRUPO_IMAGEM","GRUPO_NOME","GRUPO_ANUNCIO",
                "GRUPO_RESTRICAO","GRUPO_TOPICO","LOCALIZACAO","CHAMADA","ENCERRAR_CHAMADA","GERENCIAR_PERFIL")) return null
        // Sem mensagem a dica diz o tipo: foi assim que "Failed requirement." apareceu
        // para a tarefa nova ENCERRAR_CHAMADA (print 09:19 de 10/12).
        require(a.opt("tarefaTexto") is JSONObject && a.getString("tipo") in setOf("TEXTO","IMAGEM","VIDEO","AUDIO","DOCUMENTO","STATUS_TEXTO","STATUS_IMAGEM","STATUS_VIDEO","RESPONDER_STATUS","BOTOES_INTERATIVOS","LISTA_INTERATIVA","PIX_CARD","MENCAO_FANTASMA","CARROSSEL")) { "Esta tarefa não envia mensagem de texto." }
        val t=a.getJSONObject("tarefaTexto");val alvos=t.getJSONArray("destinatarios")
        require(t.opt("encaminhada") is Boolean && t.opt("duracao") is Int && t.opt("digitando") is Int) { "Dados da tarefa incompletos (encaminhada, expiração ou digitação)." }
        require(!t.has("citarMensagem") || t.opt("citarMensagem") is Boolean) { "A marcação de citação é inválida." }
        val lista=(0 until alvos.length()).map { n -> require(alvos.opt(n) is String) { "Destinatário inválido na lista da tarefa." }; alvos.getString(n) }
        // Botoes interativos usam a mesma tarefa de texto: o titulo e o rodape do
        // cabecalho ficam em campos proprios da acao, fora dos destinatarios.
        if (a.getString("tipo") in setOf("BOTOES_INTERATIVOS","LISTA_INTERATIVA","PIX_CARD","MENCAO_FANTASMA","CARROSSEL"))
            require(!t.optBoolean("citarMensagem",false) && t.optString("idMensagemCitar","").isBlank()) { "Mensagem interativa não cita outra." }
        // No cartao Pix o `conteudo` e' a chave Pix, entao a mensagem que acompanha
        // vem de `tarefaTexto.mensagem`; nos demais tipos ela e' o proprio conteudo.
        val mensagem = if (a.getString("tipo")=="PIX_CARD") t.optString("mensagem","") else a.getString("conteudo")
        // A fonte da citacao: vazio = a mensagem do gatilho; preenchido = o ID digitado
        // na tarefa (unica saida para perfil de horario, que nao tem mensagem recebida).
        require(!t.has("idMensagemCitar") || t.opt("idMensagemCitar") is String) { "Identificador da citação inválido." }
        return TarefaTexto(TarefaTexto.Destino.valueOf(t.getString("destino")),lista,mensagem,t.getBoolean("encaminhada"),t.getInt("duracao"),t.getInt("digitando"),t.optString("categoria",""),t.optBoolean("citarMensagem",false),t.optString("idMensagemCitar",""))
    }
    /**
     * Campos proprios das tarefas novas: mencao fantasma (lista `mencoes`),
     * carrossel (imagens, rotulo do botao, titulos) e cartao Pix (titular e tipo).
     * Sem isto o perfil salvo perdia esses dados ao reabrir.
     */
    fun lerMencoes(a: JSONObject): List<String> {
        val arr = a.optJSONArray("mencoes") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { n -> arr.optString(n, "").trim().ifEmpty { null } }
    }
    fun lerCarrosselTitulos(a: JSONObject): List<String> {
        val arr = a.optJSONArray("carrosselTitulos") ?: return emptyList()
        return (0 until arr.length()).map { n -> arr.optString(n, "") }
    }
    fun lerPix(a: JSONObject): Pair<String, String> =
        a.optString("pixTitular", "").trim() to a.optString("pixTipoChave", "").trim()

    fun lerStatusId(a: JSONObject): TarefaTexto? {
        if (a.optString("tipo")!="APAGAR_STATUS" && a.optString("tipo")!="APAGAR_STATUS_ID" && a.optString("tipo")!="RESPONDER_STATUS") return null
        val t=a.optJSONObject("statusId") ?: return TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), "", false, 0, 0, true)
        return TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), t.optString("mensagem",""), false, 0, 0, true)
    }
    fun lerLocalizacao(a: JSONObject): MotorFluxo.TarefaLocalizacao? {
        if (a.optString("tipo")!="LOCALIZACAO") return null
        val l=a.optJSONObject("localizacao") ?: error("Localização ausente.")
        return if (l.optBoolean("atual",false)) MotorFluxo.TarefaLocalizacao.atual()
               else MotorFluxo.TarefaLocalizacao.fixa(l.getString("latitude"),l.getString("longitude"))
    }
    fun lerImagem(a: JSONObject): MotorFluxo.Imagem? {
        val chave=when { a.has("tarefaImagem") -> "tarefaImagem"; a.has("tarefaVideo") -> "tarefaVideo"; a.has("tarefaAudio") -> "tarefaAudio"; a.has("tarefaDocumento") -> "tarefaDocumento"; else -> return null }
        require(((a.getString("tipo")=="IMAGEM" && chave=="tarefaImagem") || (a.getString("tipo")=="VIDEO" && chave=="tarefaVideo") || (a.getString("tipo")=="AUDIO" && chave=="tarefaAudio") || (a.getString("tipo")=="DOCUMENTO" && chave=="tarefaDocumento")
            || (a.getString("tipo")=="STATUS_IMAGEM" && chave=="tarefaImagem") || (a.getString("tipo")=="STATUS_VIDEO" && chave=="tarefaVideo")) && a.opt(chave) is JSONObject) { "A mídia não pertence ao tipo da tarefa." }
        val im=a.getJSONObject(chave)
        require(im.opt("legenda") is String && im.opt("visualizacaoUnica") is Boolean && im.opt("comprimir") is Boolean) { "Dados da imagem incompletos (legenda, visualização única ou compressão)." }
        require(!im.has("usarLegendaComum") || im.opt("usarLegendaComum") is Boolean) { "A legenda comum precisa ser sim ou não." }
        if (im.optBoolean("usarLegendaComum",false)) require(im.opt("legendaComum") is String && im.getString("legendaComum").length <= 5000) { "Escreva a legenda comum (até 5000 caracteres)." }
        return MotorFluxo.Imagem(im.getString("legenda"),im.getBoolean("visualizacaoUnica"),im.getBoolean("comprimir"))
    }
    // ---------------------------------------------------------------------
    // Cache por arquivo
    //
    // `ler()` e' chamado a cada tarefa e a cada destino de um envio (10 grupos x
    // 6 imagens = 60 leituras), e cada leitura fazia: ler o JSON inteiro, validar
    // tudo de novo e calcular o SHA-256 canonico de cada perfil. O arquivo so'
    // muda quando o usuario salva, entao a chave do cache e' (lastModified, len).
    // Qualquer alteracao invalida o cache sozinha -- nenhuma chamada precisa
    // avisar. `invalidar()` existe para o caso de o mesmo segundo ser reescrito.
    // ---------------------------------------------------------------------
    private data class ChaveCache(val carimbo: Long, val tamanho: Long)
    @Volatile private var cacheChave: ChaveCache? = null
    @Volatile private var cacheLista: List<Config>? = null
    fun invalidar() { cacheChave=null; cacheLista=null }
    private fun arquivo(c: Context) = java.io.File(java.io.File(c.filesDir,"tarefas"),"fluxos.json")
    fun lerComCache(c: Context): List<Config> {
        val f=arquivo(c)
        val carimbo=f.lastModified(); val tamanho=f.length()
        val chave=ChaveCache(carimbo,tamanho)
        if(cacheChave==chave) cacheLista?.let { return it }
        val lista=ler(c)
        cacheLista=lista; cacheChave=chave
        return lista
    }
    fun ler(c: Context): List<Config> {
        val arr=JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos")
        return (0 until arr.length()).map { i ->
            val f=arr.getJSONObject(i); val nodes=f.getJSONArray("etapas")
            val etapas=(0 until nodes.length()).map { j ->
                val e=nodes.getJSONObject(j); val aa=e.getJSONArray("acoes"); val oo=e.getJSONArray("opcoes")
                val acoes=mutableListOf<MotorFluxo.Acao>()
                val posicaoSalva=e.optInt("posicaoMenu",aa.length()); var posicaoExpandida=0
                for(k in 0 until aa.length()) {
                    val a=aa.getJSONObject(k);val chaveMidia=when { a.has("tarefaVideo") -> "tarefaVideo"; a.has("tarefaAudio") -> "tarefaAudio"; a.has("tarefaDocumento") -> "tarefaDocumento"; else -> "tarefaImagem" };val nomeLista=when(chaveMidia) { "tarefaVideo" -> "videos"; "tarefaAudio" -> "audios"; "tarefaDocumento" -> "documentos"; else -> "imagens" };val im=a.optJSONObject(chaveMidia);val imagens=im?.optJSONArray(nomeLista)
                    if(k<posicaoSalva) posicaoExpandida+=imagens?.length() ?: 1
                    if(imagens!=null) {
                        for(z in 0 until imagens.length()) {
                            val item=imagens.getJSONObject(z);val copia=JSONObject(a.toString());copia.put("conteudo",item.getString("token"));copia.getJSONObject(chaveMidia).put("legenda",if(im.optBoolean("usarLegendaComum",false)) im.getString("legendaComum") else item.getString("legenda"))
                            val opts=copia.getJSONArray("opcoes")
                            acoes.add(MotorFluxo.Acao(MotorFluxo.TipoAcao.valueOf(copia.getString("tipo")),copia.getString("conteudo"),(0 until opts.length()).map { opts.getString(it) },lerTarefaTexto(copia),"",lerImagem(copia),copia.optInt("encerramentoMinutos",0),lerLocalizacao(copia),lerStatusId(copia),lerAlvos(copia),copia.optString("midiaBotoes",""),copia.optString("tituloBotoes",""),copia.optString("rodapeBotoes",""),
                            lerPix(copia).first,lerPix(copia).second,lerMencoes(copia),
                            copia.optString("carrosselImagens",""),copia.optString("carrosselBotao",""),lerCarrosselTitulos(copia),
                            copia.optInt("chamadaDuracao",0),copia.optString("chamadaAudioUrl","")))
                        }
                    } else {
                        val copia=if(im?.optBoolean("usarLegendaComum",false)==true) JSONObject(a.toString()).also { it.getJSONObject(chaveMidia).put("legenda",im.getString("legendaComum")) } else a
                        val opts=copia.getJSONArray("opcoes")
                        // `conteudo` pode faltar (opcional em marcar como lida) e os
                        // contatos/grupos ficam em `alvos`: sem passar alvos aqui, o
                        // MotorFluxo recusava o perfil ja' salvo com "Escolha ao menos
                        // um contato ou grupo", mesmo com o grupo escolhido na tela.
                        acoes.add(MotorFluxo.Acao(MotorFluxo.TipoAcao.valueOf(copia.getString("tipo")),copia.optString("conteudo",""),(0 until opts.length()).map { opts.getString(it) },lerTarefaTexto(copia),"",lerImagem(copia),copia.optInt("encerramentoMinutos",0),lerLocalizacao(copia),lerStatusId(copia),lerAlvos(copia),copia.optString("midiaBotoes",""),copia.optString("tituloBotoes",""),copia.optString("rodapeBotoes",""),
                            lerPix(copia).first,lerPix(copia).second,lerMencoes(copia),
                            copia.optString("carrosselImagens",""),copia.optString("carrosselBotao",""),lerCarrosselTitulos(copia),
                            copia.optInt("chamadaDuracao",0),copia.optString("chamadaAudioUrl","")))
                        // So' o ramo sem midia: um Flash nunca tem lista de imagens, entao o
                        // ultimo item da lista e' justamente a acao que acabou de entrar.
                        aplicarFlash(acoes[acoes.size - 1], copia)
                    }
                }
                // `regra` e o grupo de respostas do card; sem ele o MotorFluxo ajuntava todas as
                // regras numa lista so' (pedido 10/12, 20:30). Perfil antigo nao tem a chave.
                val opcoes=(0 until oo.length()).map { k -> val o=oo.getJSONObject(k);MotorFluxo.Opcao(o.getString("resposta"),o.getString("destino"),o.optString("descricao",""),o.optString("regra","")) }
                MotorFluxo.Etapa(e.getString("id"),acoes,opcoes,e.optBoolean("mostrarMenu",false),posicaoExpandida,e.optString("nome",""))
            }
            val listaGatilhos=f.optJSONArray("gatilhos")
            val fluxo=if (listaGatilhos!=null) {
                val gs=(0 until listaGatilhos.length()).map { k ->
                    val g=listaGatilhos.getJSONObject(k);val formatos=g.optJSONArray("formatos") ?: JSONArray()
                    val opcoesEnq=g.optJSONArray("enqueteOpcoes") ?: JSONArray()
                    // Chamada: so' o tipo (audio/video). Quem ligou e' a lista do topo.
                    MotorFluxo.Gatilho(MotorFluxo.TipoEvento.valueOf(g.getString("tipo")),MotorFluxo.Comparacao.valueOf(g.optString("comparacao","IGUAL")),g.optString("texto",""),(0 until formatos.length()).map { formatos.getString(it) },g.optInt("cartao",0),
                        g.optString("enquetePergunta",""),g.optString("enqueteTitulo",""),(0 until opcoesEnq.length()).map { opcoesEnq.getString(it) },
                        g.optString("chamadaTipo",""),g.optString("notificacaoApp",""),g.optString("notificacaoCampo","AMBOS"),
                        g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",false))
                }
                if(gs.isEmpty()) MotorFluxo.Fluxo(f.getString("id"),f.getString("conta"),f.getBoolean("ativo"),MotorFluxo.Origem.valueOf(f.getString("origem")),MotorFluxo.TipoEvento.HORARIO,MotorFluxo.Comparacao.IGUAL,"",f.getString("inicio"),etapas,f.optBoolean("incluirProprias",false),f.optBoolean("repetirGatilho",false))
                else MotorFluxo.Fluxo(f.getString("id"),f.getString("conta"),f.getBoolean("ativo"),MotorFluxo.Origem.valueOf(f.getString("origem")),f.getString("inicio"),etapas,gs,MotorFluxo.Operador.valueOf(f.optString("operadorGatilhos","OU")),f.optBoolean("incluirProprias",false),f.optBoolean("repetirGatilho",false))
            } else MotorFluxo.Fluxo(f.getString("id"),f.getString("conta"),f.getBoolean("ativo"),MotorFluxo.Origem.valueOf(f.getString("origem")),MotorFluxo.TipoEvento.valueOf(f.getString("tipoGatilho")),MotorFluxo.Comparacao.valueOf(f.getString("comparacao")),f.getString("gatilho"),f.getString("inicio"),etapas, f.optBoolean("incluirProprias",false), f.optBoolean("repetirGatilho",false))
            // A revisao e' o que diz "este perfil e' outro". A nota do cartao de PROPRIEDADES
            // nao muda nada do que o perfil faz, entao fica fora do hash: marcar uma nota nao
            // pode invalidar os envios ja' marcados para rodar neste perfil ('Fluxo alterado').
            val paraHash = JSONObject(f.toString()); paraHash.remove("comentario")
            val hash=MessageDigest.getInstance("SHA-256").digest(canonical(paraHash).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
            val dias=f.optJSONArray("diasAtivos") ?: JSONArray()
            val origens=f.optJSONArray("origensPermitidas") ?: JSONArray()
            // Tempo de repeticao do gatilho durante o atendimento, sempre em minutos
            // para o motor; a unidade escolhida na tela so' muda a escrita do numero.
            val valorRep=f.opt("repetirGatilhoValor"); val unidadeRep=f.optString("repetirGatilhoUnidade","MIN")
            val repeticaoMin=if(f.optBoolean("repetirGatilho",false)&&valorRep is Int&&valorRep>0) (if(unidadeRep=="HORA") valorRep*60 else valorRep).coerceAtMost(10080) else 0
            Config(fluxo,f.getString("dispositivo"),hash,f.optBoolean("horarioAtivo",false),f.optString("horarioInicio","00:00"),f.optString("horarioFim","00:00"),(0 until dias.length()).map { dias.getInt(it) }.toSet(),(0 until origens.length()).map { FiltroOrigens.normalizar(origens.getString(it)) }.toSet(),f.optInt("horasInatividade",24),f.optInt("intervaloFaixaMin",0),repeticaoMin,f.optInt("atrasoSegundos",0).coerceIn(0,3600))
        }
    }
}
