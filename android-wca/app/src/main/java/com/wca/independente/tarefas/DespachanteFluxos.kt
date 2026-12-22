package com.wca.independente.tarefas

import android.content.Context
import android.util.Base64
import com.wca.independente.ApiLocal
import org.json.JSONArray
import org.json.JSONObject

/** Chama exclusivamente a API local; não faz repetição automática de resultado incerto. */
object DespachanteFluxos {
    fun verificarConta(c: Context, config: LeitorFluxos.Config) {
        val arr=ApiLocal.listaDispositivos(ApiLocal.requisicao(c,"GET","/devices"))
        val ok=(0 until arr.length()).any { i ->
            val d=arr.optJSONObject(i) ?: return@any false
            d.optString("id")==config.dispositivo && d.optString("state").equals("logged_in",true) &&
                d.optString("jid").substringBefore('@').substringBefore(':')==config.fluxo.account
        }
        check(ok) { "Conta configurada não está conectada." }
    }
    internal fun montar(c: Context,chat: String,action: MotorFluxo.Acao): Pair<String,JSONObject> {
        val body=JSONObject().put("phone",chat)
        val route=when(action.type) {
            MotorFluxo.TipoAcao.TEXTO -> { body.put("message",action.content); action.taskText?.let { body.put("is_forwarded",it.encaminhada).put("duration",it.duracaoSegundos); if(it.citarMensagem) { require(action.respostaId.isNotBlank()) { "Mensagem para citação indisponível." }; body.put("reply_message_id",action.respostaId) } }; "/send/message" }
            MotorFluxo.TipoAcao.ENQUETE -> {
                // Mesmo payload da referencia: pergunta e opcoes, no maximo 1 voto por pessoa.
                body.put("question",action.content).put("options",JSONArray(action.options)).put("max_answer",1)
                // Enquete nao expira: o prazo desta tarefa e o encerramento da votacao.
                // O WhatsApp so aceita esse encerramento em grupo; em conversa individual o prazo e ignorado.
                if(action.closingMinutes>0 && chat.endsWith("@g.us")) {
                    body.put("duration",0)
                    body.put("end_time",System.currentTimeMillis()+action.closingMinutes*60_000L)
                }
                action.taskText?.let { body.put("is_forwarded",it.encaminhada) }
                "/send/poll"
            }
            MotorFluxo.TipoAcao.LINK -> {
                // opcoes[0] = titulo do preview, opcoes[1] = descricao (podem ficar vazias).
                body.put("link",action.content)
                if(action.options.isNotEmpty() && action.options[0].isNotBlank()) body.put("title",action.options[0])
                if(action.options.size>1 && action.options[1].isNotBlank()) body.put("description",action.options[1])
                action.taskText?.let { t ->
                    body.put("is_forwarded",t.encaminhada).put("duration",t.duracaoSegundos)
                    if(t.citarMensagem) { require(action.respostaId.isNotBlank()) { "Mensagem para citação indisponível." }; body.put("reply_message_id",action.respostaId) }
                }
                "/send/json/link"
            }
            MotorFluxo.TipoAcao.LOCALIZACAO -> {
                // A localizacao atual e resolvida antes de chamar montar; aqui so as coordenadas.
                val loc=action.tarefaLocalizacao ?: error("Localização ausente.")
                require(!loc.current) { "Localização atual não resolvida." }
                body.put("latitude",MotorFluxo.TarefaLocalizacao.formatar(loc.latitude))
                    .put("longitude",MotorFluxo.TarefaLocalizacao.formatar(loc.longitude))
                "/send/location"
            }
            MotorFluxo.TipoAcao.APAGAR -> {
                // O identificador chega em acao.respostaId; sem ele nada e enviado.
                require(action.respostaId.matches(Regex("[0-9A-Za-z._-]{1,200}"))) { "Identificador da mensagem indisponível." }
                "/message/" + java.net.URLEncoder.encode(action.respostaId,"UTF-8") + "/revoke"
            }
            MotorFluxo.TipoAcao.APAGAR_STATUS -> {
                // Ramo "apagar todos os status" da 003: o corpo da referencia manda only phone,
                // e o nucleo ignora o campo e varre status@broadcast do proprio dispositivo.
                require(chat=="status@broadcast") { "Destino do status inválido." }
                "/message/revoke_status_full"
            }
            MotorFluxo.TipoAcao.APAGAR_STATUS_ID -> {
                // O ramo "por ID" da 003 chamava o mesmo endpoint completo; aqui o identificador
                // e de fato usado, com a revogacao pontual que o nucleo ja expoe.
                val idStatus=action.idStatusInformado()
                require(idStatus.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Identificador do status indisponível." }
                require(chat=="status@broadcast") { "Destino do status inválido." }
                "/message/" + java.net.URLEncoder.encode(idStatus,"UTF-8") + "/revoke"
            }
            MotorFluxo.TipoAcao.STATUS_TEXTO -> {
                // Publicar status usa os endpoints normais apontando para status@broadcast.
                require(chat=="status@broadcast") { "Destino do status inválido." }
                body.put("message",action.content)
                "/send/message"
            }
            MotorFluxo.TipoAcao.RESPONDER_STATUS -> {
                // A citacao aqui e o status respondido (chega em respostaId): o nucleo so
                // cita quando o identificador existe no chatstorage.
                require(action.respostaId.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Status respondido indisponível." }
                body.put("message",action.content).put("reply_message_id",action.respostaId)
                "/send/message"
            }
            MotorFluxo.TipoAcao.IMAGEM,MotorFluxo.TipoAcao.AUDIO,MotorFluxo.TipoAcao.VIDEO,MotorFluxo.TipoAcao.DOCUMENTO,
            MotorFluxo.TipoAcao.STATUS_IMAGEM,MotorFluxo.TipoAcao.STATUS_VIDEO -> {
                if (action.type==MotorFluxo.TipoAcao.STATUS_IMAGEM || action.type==MotorFluxo.TipoAcao.STATUS_VIDEO)
                    require(chat=="status@broadcast") { "Destino do status inválido." }
                val f=ArmazenamentoFluxos.arquivoMidia(c,action.content); val maxMidia=if(action.type==MotorFluxo.TipoAcao.VIDEO || action.type==MotorFluxo.TipoAcao.STATUS_VIDEO || action.type==MotorFluxo.TipoAcao.DOCUMENTO) 50L*1024*1024 else 25L*1024*1024; require(f.length() in 1..maxMidia) { "O arquivo é grande demais para o envio." }
                val field=when(action.type){ MotorFluxo.TipoAcao.IMAGEM,MotorFluxo.TipoAcao.STATUS_IMAGEM->"image";MotorFluxo.TipoAcao.AUDIO->"audio";MotorFluxo.TipoAcao.DOCUMENTO->"file";else->"video" }
                body.put("${field}_path",Base64.encodeToString(f.readBytes(),Base64.NO_WRAP))
                if(action.type==MotorFluxo.TipoAcao.DOCUMENTO) body.put("file_name","file.pdf")
                action.image?.let { im ->
                    if(im.legenda.isNotBlank()) body.put("caption",im.legenda)
                    if(action.type!=MotorFluxo.TipoAcao.DOCUMENTO) body.put("view_once",im.visualizacaoUnica).put("compress",im.comprimir)
                    action.taskText?.let { t -> body.put("duration",t.duracaoSegundos).put("is_forwarded",t.encaminhada) }
                }
                "/send/json/$field"
            }
            MotorFluxo.TipoAcao.BOTOES_INTERATIVOS -> {
                // POST /send/buttons: corpo, botoes e os campos opcionais.
                body.put("body",action.content)
                montarBotoes(c,body,action)
                "/send/buttons"
            }
            MotorFluxo.TipoAcao.LISTA_INTERATIVA -> {
                // POST /send/list: mensagem, botao que abre a lista e as linhas. A
                // lista e' um tipo de mensagem proprio do WhatsApp: nao cabe dentro
                // do envio de botoes, mas reaproveita o mesmo cabecalho (imagem,
                // titulo e rodape).
                montarLista(c,body,action)
                "/send/list"
            }
            MotorFluxo.TipoAcao.PIX_CARD -> {
                // POST /send/pix-card: imagem, chave e botao "copiar".
                // `conteudo` e' a chave Pix; a mensagem que acompanha vem da
                // tarefa de texto e cai em `body` (a API usa "Chave Pix" quando vazio).
                body.put("pix_key",action.content)
                // "Nome do titular - Tipo da chave" vai como texto do cartão; o corpo
                // digitado pelo usuário tem prioridade quando existe.
                val apresentacao = listOf(action.pixTitular, action.pixKeyType).filter { it.isNotBlank() }.joinToString(" · ")
                val mensagem=action.taskText?.mensagem.orEmpty()
                val bodyText = mensagem.ifBlank { apresentacao }
                if(bodyText.isNotBlank() && bodyText!=action.content) body.put("body",bodyText)
                if(action.buttonsTitle.isNotEmpty()) body.put("title",action.buttonsTitle)
                if(action.footerButtons.isNotEmpty()) body.put("footer",action.footerButtons)
                anexarImagemCabecalho(c,body,action)
                "/send/pix-card"
            }
            MotorFluxo.TipoAcao.MENCAO_FANTASMA -> {
                // POST /send/message com "mentions": as pessoas são notificadas sem o
                // "@número" aparecer no texto. "@everyone" é expandido pela API para
                // todos os participantes do grupo.
                body.put("message", action.content)
                // A mencao fantasma exige ao menos um alvo; o formato de cada um ja' foi
                // conferido no MotorFluxo (telefone com DDI ou "@everyone").
                require(action.mencoes.isNotEmpty()) { "Escolha quem será mencionado." }
                body.put("mentions", JSONArray(action.mencoes))
                action.taskText?.let { t -> if (t.encaminhada) body.put("is_forwarded", true) }
                "/send/message"
            }
            MotorFluxo.TipoAcao.CARROSSEL -> {
                // POST /send/carousel: corpo, caminhos das imagens e o rótulo do botão.
                // Os títulos são opcionais e vão na ordem das imagens. Quando as imagens
                // vem da galeria do app, o envio troca este JSON por multipart (ver
                // enviarCarrossel): a API so' aceita arquivo que ela consegue abrir.
                val paths = action.carrosselImagens.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                require(paths.size in 2..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "O carrossel precisa de 2 a 10 imagens." }
                // Nesta rota a API abre o arquivo direto: cada caminho tem de existir e
                // ser absoluto. Imagem da galeria do app vai por multipart (enviarCarrossel).
                for (path in paths)
                    require(path.startsWith("/") && java.io.File(path).isFile) { "Arquivo do carrossel não encontrado no celular: $path" }
                body.put("body", action.content)
                body.put("image_paths", paths.joinToString(","))
                if (action.carouselButton.isNotEmpty()) body.put("button_text", action.carouselButton)
                if (action.carrosselTitulos.isNotEmpty()) {
                    require(action.carrosselTitulos.size == paths.size) { "Um título para cada imagem do carrossel." }
                    body.put("card_titles", JSONArray(action.carrosselTitulos))
                }
                "/send/carousel"
            }
            MotorFluxo.TipoAcao.ENCERRAR_CHAMADA -> {
                // POST /call/reject: a mesma rota e os mesmos campos do projeto base
                // (github.com/aldinokemal/go-whatsapp-web-multidevice), com caller_jid e
                // call_id. O chat e' quem ligou (callTargets acima), nunca o JID do grupo;
                // a API ainda troca o numero pelo JID bruto da oferta quando o conhece.
                require(action.content.matches(Regex("[0-9A-Za-z._-]{1,200}"))) { "Identificador da chamada indisponível." }
                require(chat.matches(Regex("[0-9A-Za-z@._-]{5,80}"))) { "Número de quem ligou inválido." }
                body.put("caller_jid", chat)
                body.put("call_id", action.content)
                "/call/reject"
            }
            MotorFluxo.TipoAcao.CHAMADA -> {
                // POST /send/call: o numero discado e' o proprio destino da tarefa.
                // `duration` e' opcional (sem ele a API usa 15 segundos) e o audio pode
                // vir de uma URL publica. Com arquivo da galeria o envio nao passa por
                // aqui: vai em multipart em enviarChamada, porque a API roda em outro
                // espaco e nao consegue abrir o caminho do telefone.
                if (action.content.isNotBlank()) error("A chamada com arquivo da galeria sobe em multipart.")
                require(action.callAudioUrl.isEmpty() || action.callDuration >= 0) { "Chamada inválida." }
                if (action.callAudioUrl.isNotEmpty()) body.put("audio_url", action.callAudioUrl)
                if (action.callDuration > 0) body.put("duration", action.callDuration)
                "/send/call"
            }
            // FLASH não envia nada: o GerenciadorFluxos monta o cartão direto e
            // nunca chama o transporte. O ramo existe para o erro ser explícito
            // caso alguém chegue aqui por engano (teste, chamada manual).
            MotorFluxo.TipoAcao.FLASH -> error("O Flash não envia mensagem.")
            else -> error("Ação não suportada.")
        }
        return route to body
    }
    /**
     * Campos da mensagem com botões interativos (POST /send/buttons).
     *
     * `opcoes` ja' vem validado pelo MotorFluxo no formato
     * `tipo|titulo|identificador|valor`. O identificador so' vale nos botoes de
     * resposta (quick reply): e' ele que volta no clique e que o gatilho compara.
     * O valor guarda a URL, o telefone ou o codigo a copiar.
     *
     * O titulo e o rodape do cabecalho vem de `buttonsTitle`/`footerButtons`.
     * A imagem, quando existe, esta em `buttonsImage`: um token da galeria vira
     * data URI base64 e uma URL http(s) vai como esta' (a API baixa).
     */
    internal fun montarBotoes(c: Context, body: JSONObject, action: MotorFluxo.Acao) {
        val buttons=JSONArray()
        for (option in action.options) {
            val parts=option.split("|",limit=4)
            require(parts.size>=2) { "Botão em formato inválido." }
            val type=parts[0].trim().lowercase(java.util.Locale.ROOT)
            val title=parts[1].trim()
            require(title.isNotEmpty() && title.length<=MotorFluxo.MAX_TITULO_BOTAO) { "Título do botão inválido." }
            val item=JSONObject().put("type",type).put("title",title)
            val identificador=if(parts.size>2) parts[2].trim() else ""
            val valor=if(parts.size>3) parts[3].trim() else ""
            when(type) {
                "reply" -> if(identificador.isNotEmpty()) item.put("id",identificador)
                "cta_url" -> item.put("url",valor)
                "cta_call" -> item.put("phone_number",valor)
                "copy" -> item.put("copy_code",valor)
                else -> error("Tipo de botão inválido: $type")
            }
            buttons.put(item)
        }
        require(buttons.length() in 1..MotorFluxo.MAX_BOTOES) { "A mensagem aceita de 1 a 3 botões." }
        body.put("buttons",buttons)

        if(action.buttonsTitle.isNotEmpty()) body.put("title",action.buttonsTitle)
        if(action.footerButtons.isNotEmpty()) body.put("footer",action.footerButtons)
        action.taskText?.let { if(it.encaminhada) body.put("is_forwarded",true).put("duration",it.duracaoSegundos) }
        // Encaminhamento e digitacao copiados inutilmente morriam fora do if e
        // viravam codigo solto; a versao final mantem so' o is_forwarded.
        anexarImagemCabecalho(c,body,action)
    }

    /**
     * Imagem de cabecalho das mensagens interativas (botoes, lista e cartao Pix).
     * O token da galeria vira data URI base64 e a URL http(s) vai como esta'.
     */
    internal fun anexarImagemCabecalho(c: Context, body: JSONObject, action: MotorFluxo.Acao) {
        val source=action.buttonsImage
        if(source.isEmpty()) return
        when {
            // URL http(s): a API baixa a imagem e sobe como cabecalho (limite de 5 MB).
            source.startsWith("http://") || source.startsWith("https://") -> body.put("image_url",source)
            // Token da galeria (32 hex): vira data URI, o outro formato aceito pela API.
            else -> {
                val f=ArmazenamentoFluxos.arquivoMidia(c,source)
                require(f.length() in 1..MAX_CABECALHO) { "A imagem de cabeçalho passa de 5 MB." }
                val bytes=f.readBytes()
                val b64=Base64.encodeToString(bytes,Base64.NO_WRAP)
                // O mime vem dos primeiros bytes: a API aceita data:image/*.
                val mime=bytes.let { bytes ->
                    when {
                        bytes.size>8 && bytes[0]==0x89.toByte() && bytes[1]==0x50.toByte() -> "image/png"
                        bytes.size>12 && bytes[0]==0x52.toByte() && bytes[1]==0x49.toByte() -> "image/webp"
                        bytes.size>6 && bytes[0]==0x47.toByte() && bytes[1]==0x49.toByte() -> "image/gif"
                        else -> "image/jpeg"
                    }
                }
                body.put("image_url","data:$mime;base64,$b64")
            }
        }
    }

    /**
     * Campos da lista interativa (POST /send/list).
     *
     * `opcoes[0]` e' o botao: "rotulo" ou "rotulo|1" (pagina) ou
     * "rotulo|1|Ver mais". As demais sao linhas "titulo|descricao|row_id".
     * A API corta a lista em 10 linhas por secao; acima disso o paginate
     * divide o catalogo em paginas de 9 e reserva uma linha para "Ver mais".
     */
    internal fun montarLista(c: Context, body: JSONObject, action: MotorFluxo.Acao) {
        require(action.options.isNotEmpty()) { "A lista precisa do botão que abre as opções." }
        val header=action.options[0].split("|",limit=3)
        val label=header[0].trim()
        require(label.isNotEmpty() && label.length<=MotorFluxo.MAX_TITULO_BOTAO) { "Título do botão da lista inválido." }
        val paginar=MotorFluxo.paginaLista(action.options)
        val pageLabel=if(header.size>2 && header[2].trim().isNotEmpty()) header[2].trim() else "Ver mais"

        val rows=JSONArray()
        for(i in 1 until action.options.size) {
            val parts=action.options[i].split("|",limit=3)
            val title=parts.getOrNull(0)?.trim().orEmpty()
            require(title.isNotEmpty() && title.length<=MotorFluxo.MAX_TITULO_LINHA) { "Título da linha da lista inválido." }
            val item=JSONObject().put("title",title)
            val descricao=parts.getOrNull(1)?.trim().orEmpty()
            require(descricao.length<=MotorFluxo.MAX_DESCRICAO_LINHA) { "Descrição da linha da lista longa demais." }
            if(descricao.isNotEmpty()) item.put("description",descricao)
            val id=parts.getOrNull(2)?.trim().orEmpty()
            if(id.isNotEmpty()) item.put("row_id",id)
            rows.put(item)
        }
        require(rows.length()>0) { "A lista precisa de ao menos uma linha." }

        body.put("description",action.content)
        body.put("button_text",label)
        body.put("sections",JSONArray().put(JSONObject().put("rows",rows)))
        if(paginar) {
            body.put("paginate",true)
            body.put("page_size",MotorFluxo.LINHAS_POR_PAGINA)
            body.put("pagination_label",pageLabel)
        }
        if(action.buttonsTitle.isNotEmpty()) body.put("title",action.buttonsTitle)
        if(action.footerButtons.isNotEmpty()) body.put("footer",action.footerButtons)
        action.taskText?.let { if(it.encaminhada) body.put("is_forwarded",true) }
        // Nada de imagem: /send/list monta um ListMessage, que nao tem cabecalho
        // com foto. Mandar image_url aqui nao teria efeito nenhum.
    }

    /** Imagem de cabeçalho: 5 MB, o mesmo limite da API. */
    private const val MAX_CABECALHO = 5L*1024*1024

    /** Avatar e agenda (029/030/031): rodam uma vez e devolvem JSON; não enviam nada. */
    internal fun consultar(c: Context, dispositivo: String, action: MotorFluxo.Acao,
                           aoMudar: (String) -> Unit = {}): String = when(action.type) {
        MotorFluxo.TipoAcao.OBTER_AVATAR -> {
            // 031 tem duas formas:
            //  - numero digitado (conteudo): GET /user/avatar?phone=<numero>;
            //  - contatos/grupos escolhidos (alvos): cada JID vai como veio, porque o
            //    MESMO endpoint aceita usuario (@s.whatsapp.net), LID (@lid) e grupo
            //    (<id>@g.us) -- e assim que a Central busca a foto de grupo.
            // Com lista e numero juntos, a lista vem primeiro e o numero entra no fim;
            // a tela do editor so mostra um dos dois campos, entao na pratica vem um so.
            val numero=action.content.trim()
            require(numero.isEmpty() || numero.matches(Regex("[0-9]{5,20}"))) { "Informe o número para buscar o avatar." }
            // %lid da 031: true consulta o numero no formato @lid; false usa o numero comum.
            val query = LinkedHashSet<String>()
            action.target.forEach { jid ->
                // Grupo e LID vao inteiros; numero vira so digitos (o LID escolhido manda).
                when {
                    jid.endsWith("@g.us") -> query.add(jid)
                    jid.endsWith("@lid") -> query.add(jid)
                    else -> query.add(if(action.options.contains("LID")) "${jid.substringBefore('@')}@lid" else jid.substringBefore('@'))
                }
            }
            if (numero.isNotEmpty()) query.add(if(action.options.contains("LID")) "$numero@lid" else numero)
            require(query.isNotEmpty()) { "Informe o número ou escolha contatos e grupos do avatar." }
            val saidas = JSONArray()
            var ultimoErro: String? = null
            for (target in query) {
                val referente = if (target.endsWith("@g.us")) "group" else "contato"
                // Progresso por alvo: a janela mostra o nome/JID que esta sendo consultado.
                runCatching {
                val r=ApiLocal.requisicao(c,"GET","/user/avatar?phone=$target&is_preview=false&is_community=false",dispositivo,null)
                check(r.optString("code")=="SUCCESS") { "A API não devolveu o avatar." }
                val url = r.optJSONObject("results")?.optString("url").orEmpty()
                // A foto e baixada AQUI: o WebView nao alcanca 127.0.0.1 e nao baixa arquivos.
                // local_url e o que a tela mostra; local_id permite o Download sem nova conexao.
                val id = ArquivosConsulta.newId()
                val local = if (url.isBlank()) "" else ArquivosConsulta.save(c, id, url)
                // O numero mostrado embaixo da foto: digitos do contato ou o JID do grupo.
                val label = target.substringBefore('@')
                val saida = JSONObject().put("url", url).put("numero", label).put("target", target).put("type", referente)
                if (local.isNotBlank()) saida.put("local_url", local).put("local_id", id)
                // save_to_download da 031: guarda a foto em Download/avatar-<numero>.jpg.
                if (action.options.contains("SALVAR")) {
                    val nameText = if (local.isBlank()) "" else ArquivosConsulta.salvarEmDownload(
                        c, label, ArquivosConsulta.bytes(c, id) ?: ByteArray(0))
                    saida.put("file", nameText)
                }
                saidas.put(saida)
                }.onFailure { ultimoErro = "$target: ${textoErro(it)}" }
            }
            // Um alvo so continua devolvendo o objeto simples (formato da 031 original).
            // Vários devolvem a lista, para o resultado mostrar uma foto por contato/grupo.
            if (saidas.length() > 1) JSONObject().put("avatars", saidas).toString()
            else (saidas.optJSONObject(0)?.toString() ?: error(ultimoErro ?: "A API não devolveu o avatar."))
        }
        MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA -> {
            // 029: grava na agenda as fotos do WhatsApp (todas ou so as que faltam).
            require(AgendaContatos.permitida(c)) { "Permita o acesso aos contatos para atualizar as fotos da agenda." }
            AgendaContatos.update(c, dispositivo, action.content == "SO_SEM_FOTO", aoMudar)
        }
        MotorFluxo.TipoAcao.CRIAR_GRUPO -> {
            criarGrupo(c, dispositivo, action, aoMudar)
        }
        MotorFluxo.TipoAcao.GERENCIAR_ADMIN -> {
            // alvos[0] e o grupo; o resto sao os participantes. Todos saem promovidos.
            val group=action.target.firstOrNull().orEmpty()
            val persons=action.target.drop(1)
            require(group.isNotEmpty() && persons.isNotEmpty()) { "Escolha o grupo e ao menos um participante." }
            promoverAdministradores(c, dispositivo, group, persons, aoMudar)
        }
        MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA -> {
            // 030: apaga as fotos que estao na agenda (nao mexe no WhatsApp).
            require(AgendaContatos.permitida(c)) { "Permita o acesso aos contatos para remover as fotos da agenda." }
            AgendaContatos.remove(c, aoMudar)
        }
        // Grupo que ja existe: foto, nome, modo anuncio e sair (eliminar).
        MotorFluxo.TipoAcao.GRUPO_IMAGEM -> alterarFoto(c, dispositivo, action.grupoAlvo(), action.content, aoMudar)
        MotorFluxo.TipoAcao.GRUPO_NOME -> alterarNome(c, dispositivo, action.grupoAlvo(), action.content, aoMudar)
        MotorFluxo.TipoAcao.GRUPO_ANUNCIO -> modoAnuncio(c, dispositivo, action.grupoAlvo(), action.content=="1", aoMudar)
        MotorFluxo.TipoAcao.GRUPO_SAIR -> sairDeGrupos(c, dispositivo, action.target, aoMudar)
        MotorFluxo.TipoAcao.GRUPO_RESTRICAO -> bloquearEdicao(c, dispositivo, action.grupoAlvo(), action.content=="1", aoMudar)
        MotorFluxo.TipoAcao.GRUPO_TOPICO -> alterarTopico(c, dispositivo, action.grupoAlvo(), action.content, aoMudar)
        MotorFluxo.TipoAcao.PERFIL_NOME -> alterarNomeDoPerfil(c, dispositivo, action.content, aoMudar)
        MotorFluxo.TipoAcao.MARCAR_LIDA -> marcarComoLida(c, dispositivo, action, aoMudar)
        MotorFluxo.TipoAcao.FIXAR_CONVERSA -> fixarConversa(c, dispositivo, action, aoMudar)
        MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA -> mensagemTemporaria(c, dispositivo, action, aoMudar)
        else -> error("Esta tarefa não é uma consulta.")
    }
    /**
     * Carrossel com imagens da galeria do app: cada token vira um arquivo e tudo sobe
     * de uma vez em multipart (campo `images`), que e' o formato que a API abre sem
     * depender do caminho absoluto do celular. Com caminho absoluto ou URL, o JSON de
     * montar() ja' basta.
     */
    internal fun enviarCarrossel(c: Context, dispositivo: String, chat: String, action: MotorFluxo.Acao): Pair<String,String> {
        val paths = action.carrosselImagens.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        require(paths.size in 2..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "O carrossel precisa de 2 a 10 imagens." }
        val daGaleria = paths.all { it.matches(Regex("[a-f0-9]{32}")) }
        // Misturar token da galeria com caminho absoluto nao tem envio possivel: o
        // multipart sobe arquivos e o JSON so' aceita caminho. Recusa antes de sair.
        require(daGaleria || paths.none { it.matches(Regex("[a-f0-9]{32}")) }) {
            "Escolha todas as imagens da galeria ou todas por caminho do celular."
        }
        if (!daGaleria) {
            val (rota, body) = montar(c, chat, action)
            val r = ApiLocal.requisicao(c, "POST", rota, dispositivo, body.toString())
            check(r.optString("code") == "SUCCESS") { r.optString("message").ifBlank { "A API não confirmou o carrossel." } }
            return r.optString("message").ifBlank { "Carrossel enviado." } to
                (r.optJSONObject("results")?.optString("message_id").orEmpty())
        }
        val arquivos = paths.map { ArmazenamentoFluxos.arquivoMidia(c, it) }
        val campos = linkedMapOf("phone" to chat, "body" to action.content)
        if (action.carouselButton.isNotBlank()) campos["button_text"] = action.carouselButton
        if (action.carrosselTitulos.isNotEmpty()) {
            require(action.carrosselTitulos.size == paths.size) { "Um título para cada imagem do carrossel." }
            campos["card_titles"] = JSONArray(action.carrosselTitulos).toString()
        }
        val r = ApiLocal.requisicaoMultipartVarios(c, dispositivo, "/send/carousel", campos, arquivos, "images")
        check(r.optString("code") == "SUCCESS") { r.optString("message").ifBlank { "A API não confirmou o carrossel." } }
        return r.optString("message").ifBlank { "Carrossel enviado." } to
            (r.optJSONObject("results")?.optString("message_id").orEmpty())
    }

    /**
     * Chamada (POST /send/call): toca o numero e, quando ha' arquivo, toca o audio
     * depois que a pessoa atende.
     *
     * A API aceita tres fontes excludentes de audio: arquivo em multipart (campo
     * `audio`), URL publica (`audio_url`) ou nenhuma -- sem audio a chamada apenas
     * toca. O arquivo escolhido na galeria sobe em multipart, como no carrossel.
     *
     * A resposta nao traz message_id: o identificador util e' o `call_id`, que e' o
     * que volta para o historico de envios.
     */
    internal fun enviarChamada(c: Context, dispositivo: String, chat: String, action: MotorFluxo.Acao): Pair<String,String> {
        val token=action.content.trim()
        if (token.isEmpty()) {
            val (rota,body)=montar(c,chat,action)
            val r=ApiLocal.requisicao(c,"POST",rota,dispositivo,body.toString())
            check(r.optString("code")=="SUCCESS") { r.optString("message").ifBlank { "A API não confirmou a chamada." } }
            return (r.optString("message").ifBlank { "Chamada iniciada." }) to
                (r.optJSONObject("results")?.optString("call_id").orEmpty())
        }
        require(token.matches(Regex("[a-f0-9]{32}"))) { "Áudio da chamada inválido." }
        require(action.callAudioUrl.isEmpty()) { "Escolha um arquivo de áudio ou uma URL, não os dois." }
        val file=ArmazenamentoFluxos.arquivoMidia(c, token)
        require(file.isFile) { "Áudio da chamada não encontrado no aparelho." }
        val campos=linkedMapOf<String,String>("phone" to chat)
        if (action.callDuration>0) campos["duration"]=action.callDuration.toString()
        val r=ApiLocal.requisicaoMultipart(c, dispositivo, "/send/call", campos, file, "audio", file.name, "audio/mpeg")
        check(r.optString("code")=="SUCCESS") { r.optString("message").ifBlank { "A API não confirmou a chamada." } }
        return (r.optString("message").ifBlank { "Chamada iniciada." }) to
            (r.optJSONObject("results")?.optString("call_id").orEmpty())
    }

    /**
     * [conferirConta] = false pula o GET /devices.
     *
     * Quem envia em lote (10 grupos x 6 imagens) ja' conferiu a conta no inicio:
     * repetir a conferencia a cada mensagem dobrava as idas a API local sem
     * acrescentar seguranca nenhuma (a conta nao muda no meio do lote).
     */
    fun enviar(c: Context,config: LeitorFluxos.Config,chat: String,action: MotorFluxo.Acao,conferirConta: Boolean = true): String {
        // "Obter localização atual" pede as coordenadas novas a cada envio.
        val efetiva=if(action.type==MotorFluxo.TipoAcao.LOCALIZACAO && action.tarefaLocalizacao?.current==true) {
            val (lat,lon)=LocalizacaoDispositivo.obter(c)
            MotorFluxo.Acao(action.type,action.content,action.options,action.taskText,action.respostaId,action.image,0,MotorFluxo.TarefaLocalizacao.fixa(lat,lon))
        } else action
        val digitar=efetiva.taskText?.digitandoSegundos ?: 0
        if (digitar>0) {
            fun presenca(acaoPresenca: String) {
                val r=ApiLocal.requisicao(c,"POST","/send/chat-presence",config.dispositivo,JSONObject().put("phone",chat).put("action",acaoPresenca).toString())
                check(r.optString("code")=="SUCCESS") { "A API não confirmou o indicador de digitação." }
            }
            presenca("start")
            try { Thread.sleep(digitar*1000L) } finally { runCatching { presenca("stop") } }
        }
        val currentFlow=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==config.fluxo.id && it.fluxo.active && it.textoSomente() && it.revisao==config.revisao }
        check(currentFlow!=null && !c.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_pausado",false)) { "Perfil alterado, desativado ou WCA pausado." }
        // Carrossel com imagens da galeria: multipart com os arquivos (o JSON logo
        // abaixo so' serve para caminho absoluto ou URL).
        if (efetiva.type==MotorFluxo.TipoAcao.CARROSSEL)
            return enviarCarrossel(c,config.dispositivo,chat,efetiva).second
        // Chamada: o audio da galeria sobe em multipart; URL e "so tocar" vao no JSON.
        if (efetiva.type==MotorFluxo.TipoAcao.CHAMADA)
            return enviarChamada(c,config.dispositivo,chat,efetiva).second
        val (route,body)=montar(c,chat,efetiva)
        val result=ApiLocal.requisicao(c,"POST",route,config.dispositivo,body.toString())
        check(result.optString("code")=="SUCCESS") { "A API não confirmou o envio." }
        // Revogar não devolve message_id: o chamador não pode gravar "" como última mensagem.
        if (efetiva.type==MotorFluxo.TipoAcao.APAGAR || efetiva.type==MotorFluxo.TipoAcao.APAGAR_STATUS || efetiva.type==MotorFluxo.TipoAcao.APAGAR_STATUS_ID || efetiva.type==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) return ""
        return result.optJSONObject("results")?.optString("message_id").orEmpty()
    }

    /**
     * Cria o grupo com os participantes escolhidos e, em seguida, promove os que a
     * tela marcou como administrador. A API devolve o JID do grupo em results.group_id;
     * se ele nao vier, a promocao e abortada (ninguem sabe em qual grupo mexer).
     */
    private fun criarGrupo(c: Context, dispositivo: String, action: MotorFluxo.Acao, aoMudar: (String) -> Unit): String {
        val nameText=action.content.trim()
        val participantes=action.target.distinct()
        require(nameText.isNotEmpty()) { "Informe o nome do grupo." }
        require(participantes.isNotEmpty()) { "Escolha ao menos um participante." }
        // Quem entra: numero com DDD/DDI. A API espera o JID, entao o mesmo tratamento
        // que o envio usa (@s.whatsapp.net) e aplicado aqui.
        val body=JSONObject().put("title",nameText).put("participants",
            JSONArray().also { arr -> participantes.forEach { arr.put(jidDeParticipante(it)) } })
        val resposta=ApiLocal.requisicao(c,"POST","/group",dispositivo,body.toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não criou o grupo." } }
        val group=resposta.optJSONObject("results")?.optString("group_id").orEmpty()
        require(group.isNotBlank()) { "A API criou o grupo mas não devolveu o identificador." }
        // O grupo aparece na janela antes da promocao; sem isso o painel ficava mudo
        // enquanto a API criava e so mostrava os admins no fim. O grupo ocupa a
        // posicao 1 e os participantes as seguintes, igual ao gerenciar.
        val total=participantes.size+1
        aoMudar("contato|1/$total|$group|processando")
        participantes.forEachIndexed { position, jid -> aoMudar("contato|${position + 2}/$total|$jid|processando") }
        // ADMIN:<jid> na lista de opcoes diz quem entra promovido. Sem nenhuma marcacao,
        // o grupo nasce sem administrador (a tela sempre marca o primeiro).
        val admins=action.options.filter { it.startsWith("ADMIN:") }.map { it.removePrefix("ADMIN:") }
            .filter { participantes.contains(it) }.distinct()
        var warning=""
        if (admins.isNotEmpty()) {
            // O primeiro participante entra como administrador; se esta chamada falhar, o
            // grupo existe mas continua sem admin — a resposta diz isso em vez de sumir.
            runCatching { promoverAdministradores(c, dispositivo, group, admins.map { jidDeParticipante(it) }, aoMudar) }
                .onFailure { warning="O grupo foi criado, mas os administradores não: ${it.message?.take(160).orEmpty()}" }
        }
        // Grupo criado: as linhas dos participantes fecham aqui; a promocao, se houver,
        // reabre as mesmas posicoes com o progresso dos administradores.
        aoMudar("contato|1/$total|$group|ok")
        participantes.forEachIndexed { position, jid -> aoMudar("contato|${position + 2}/$total|$jid|ok") }
        val saida=JSONObject().put("group",group).put("nameText",nameText).put("participantes",participantes.size)
            .put("admins",admins)
        if (warning.isNotEmpty()) saida.put("warning",warning)
        return saida.toString()
    }

    /** Promove participantes a administrador pelo endpoint /group/participants/promote. */
    private fun promoverAdministradores(c: Context, dispositivo: String, group: String,
                                        persons: List<String>, aoMudar: (String) -> Unit): String {
        require(persons.isNotEmpty()) { "Escolha ao menos um participante." }
        val jids=persons.map { jidDeParticipante(it) }
        // Uma linha por pessoa na janela: a promocao e rapida, mas o usuario precisa ver
        // quem entrou e quem ficou de fora quando um dos numeros e invalido na conta.
        // O grupo aparece primeiro; cada participante entra depois, com o mesmo formato
        // "pos/total|alvo|estado" usado pelas consultas.
        val total=jids.size+1
        aoMudar("contato|1/$total|$group|processando")
        jids.forEachIndexed { position, jid -> aoMudar("contato|${position + 2}/$total|$jid|processando") }
        val body=JSONObject().put("group_id",group).put("participants",JSONArray().also { arr -> jids.forEach { arr.put(it) } })
        val resposta=ApiLocal.requisicao(c,"POST","/group/participants/promote",dispositivo,body.toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não promoveu os administradores." } }
        aoMudar("contato|1/$total|$group|ok")
        jids.forEachIndexed { position, jid -> aoMudar("contato|${position + 2}/$total|$jid|ok") }
        return JSONObject().put("group",group).put("admins",persons).toString()
    }

    // ------------------------------------------------------------------ grupo existente

    /** Foto do grupo: POST multipart /group/photo. Sem arquivo, a API remove a foto. */
    private fun alterarFoto(c: Context, dispositivo: String, group: String, token: String,
                            aoMudar: (String) -> Unit): String {
        require(group.endsWith("@g.us")) { "Escolha o grupo." }
        val temFoto=token.isNotBlank()
        if (temFoto) {
            val original=ArmazenamentoFluxos.arquivoMidia(c,token)
            aoMudar("contato|1/1|$group|processando")
            // Antes de enviar, a imagem vira um JPEG que caiba no limite da API.
            // A checagem de 10 MB era feita no arquivo ORIGINAL da galeria: uma foto
            // de celular (12 MB, 4000 px) era recusada mesmo cabendo depois de
            // reduzida. A foto do grupo nem precisa de resolucao alta.
            val file=prepararFotoDoGrupo(c,original)
            val resposta=try {
                ApiLocal.requisicaoMultipart(c,dispositivo,"/group/photo",
                    mapOf("group_id" to group), file, "photo", "photo.jpg")
            } finally {
                // O temporario da compressao nao fica no aparelho depois do envio.
                if (file!==original) runCatching { file.delete() }
            }
            require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não alterou a foto do grupo." } }
            aoMudar("contato|1/1|$group|ok")
            return JSONObject().put("group",group).put("photo",true)
                .put("picture_id",resposta.optJSONObject("results")?.optString("picture_id").orEmpty()).toString()
        }
        aoMudar("contato|1/1|$group|processando")
        val resposta=ApiLocal.requisicaoMultipart(c,dispositivo,"/group/photo",
            mapOf("group_id" to group), null, "photo", "")
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não removeu a foto do grupo." } }
        aoMudar("contato|1/1|$group|ok")
        return JSONObject().put("group",group).put("photo",false).toString()
    }

    /**
     * Deixa a foto pronta para o /group/photo: JPEG de no maximo 1024 px no lado
     * maior. Se o arquivo original ja e pequeno e cabe no limite, ele vai como esta
     * (sem reencodar e perder qualidade). O temporario e apagado no fim.
     */
    private fun prepararFotoDoGrupo(c: Context, original: java.io.File): java.io.File {
        val limite=10L*1024*1024
        val menorLado=640
        if (original.length() in 1..limite/2) {
            // Ja e pequena: tenta ler as dimensoes; se cabe folgado, vai direto.
            val bounds=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
            android.graphics.BitmapFactory.decodeFile(original.absolutePath,bounds)
            if (bounds.outWidth in 1..menorLado*2 && bounds.outHeight in 1..menorLado*2) {
                require(original.length() in 1..limite) { "A imagem do grupo deve ter até 10 MB." }
                return original
            }
        }
        val image=runCatching { android.graphics.BitmapFactory.decodeFile(original.absolutePath) }.getOrNull()
            ?: error("Não foi possível ler a imagem escolhida. Use PNG ou JPEG.")
        val lado=1024
        val reduzida=if(image.width>lado || image.height>lado) {
            val f=lado.toFloat()/Math.max(image.width,image.height)
            android.graphics.Bitmap.createScaledBitmap(image,(image.width*f).toInt().coerceAtLeast(1),
                (image.height*f).toInt().coerceAtLeast(1),true).also { if(it!==image) image.recycle() }
        } else image
        val pasta=java.io.File(c.cacheDir,"photo-group").apply { mkdirs() }
        val saida=java.io.File(pasta,"group-"+System.nanoTime()+".jpg")
        var qualidade=88
        while (true) {
            saida.outputStream().use { out -> reduzida.compress(android.graphics.Bitmap.CompressFormat.JPEG,qualidade,out) }
            if (saida.length()<=limite || qualidade<=40) break
            qualidade-=12
        }
        reduzida.recycle()
        require(saida.length() in 1..limite) { "A imagem do grupo deve ter até 10 MB." }
        return saida
    }

    /** Nome do grupo: POST /group/name com o nome novo em conteudo. */
    private fun alterarNome(c: Context, dispositivo: String, group: String, nameText: String,
                            aoMudar: (String) -> Unit): String {
        require(group.endsWith("@g.us")) { "Escolha o grupo." }
        val new=nameText.trim()
        require(new.isNotEmpty() && new.length<=100) { "Informe o novo nome do grupo." }
        aoMudar("contato|1/1|$group|processando")
        val resposta=ApiLocal.requisicao(c,"POST","/group/name",dispositivo,
            JSONObject().put("group_id",group).put("name",new).toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não alterou o nome do grupo." } }
        aoMudar("contato|1/1|$group|ok")
        return JSONObject().put("group",group).put("nameText",new).toString()
    }

    /**
     * 047 -- fixa (ou desafixa) a conversa no topo da lista.
     *
     * A API expoe POST /chat/{jid}/pin com {"pinned": true|false}. Uma chamada por
     * contato/grupo escolhido, com uma linha de progresso para cada um, igual ao
     * marcar como lida. `conteudo` guarda "1" (fixar) ou "0" (desafixar).
     */
    private fun fixarConversa(c: Context, dispositivo: String, action: MotorFluxo.Acao,
                              aoMudar: (String) -> Unit): String {
        val targets=action.target.filter { it.isNotBlank() }
        require(targets.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
        val pin=action.content=="1"
        val done=JSONArray(); var falhas=0; var last=""
        targets.forEachIndexed { indice, jid ->
            aoMudar("contato|${indice+1}/${targets.size}|$jid|processando")
            val path="/chat/"+java.net.URLEncoder.encode(jid,"UTF-8")+"/pin"
            val r: JSONObject? = runCatching {
                ApiLocal.requisicao(c,"POST",path,dispositivo,
                    JSONObject().put("chat_jid",jid).put("pinned",pin).toString())
            }.getOrNull()
            if (r?.optString("code")=="SUCCESS") {
                done.put(jid); aoMudar("contato|${indice+1}/${targets.size}|$jid|ok")
            } else {
                falhas++; last=r?.optString("message").orEmpty()
                aoMudar("contato|${indice+1}/${targets.size}|$jid|falhou")
            }
        }
        check(falhas==0) { if(last.isNotBlank()) last else "A API não confirmou a fixação em $falhas de ${targets.size} conversa(s)." }
        return JSONObject().put("fixadas",done).put("pinned",pin).toString()
    }

    /**
     * 048 -- define o tempo das mensagens temporarias em cada conversa escolhida.
     *
     * A API expoe POST /chat/{jid}/disappearing com {"timer_seconds": N}. Valores
     * aceitos (segundos): 0 desliga, 86400 = 24 h, 604800 = 7 dias, 7776000 = 90
     * dias. `conteudo` guarda o valor escolhido.
     */
    private fun mensagemTemporaria(c: Context, dispositivo: String, action: MotorFluxo.Acao,
                                   aoMudar: (String) -> Unit): String {
        val targets=action.target.filter { it.isNotBlank() }
        require(targets.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
        val segundos=action.content.toLongOrNull()
        require(segundos==0L || segundos==86400L || segundos==604800L || segundos==7776000L) {
            "Duração das mensagens temporárias inválida."
        }
        val done=JSONArray(); var falhas=0; var last=""
        targets.forEachIndexed { indice, jid ->
            aoMudar("contato|${indice+1}/${targets.size}|$jid|processando")
            val path="/chat/"+java.net.URLEncoder.encode(jid,"UTF-8")+"/disappearing"
            // Guarda tambem o motivo da falha: antes o erro da API era descartado
            // pelo getOrNull() e a tela mostrava so' "A API não confirmou a
            // alteração em 1 de 1 conversa(s).", sem dizer o porquê.
            var erroApi=""
            val r: JSONObject? = runCatching {
                ApiLocal.requisicao(c,"POST",path,dispositivo,
                    JSONObject().put("chat_jid",jid).put("timer_seconds",segundos).toString())
            }.onFailure { erroApi=it.message.orEmpty() }.getOrNull()
            if (r?.optString("code")=="SUCCESS") {
                // A API responde SUCCESS quando o pedido foi aceito. A resposta traz a
                // duracao registrada: Quando ela vem e
                // nao e' a pedida, a tarefa nao pode aparecer como confirmada; quando
                // nao vem, vale o SUCCESS (o pedido foi aceito pela API).
                val segundosNoServidor=(r.optJSONObject("results") ?: JSONObject()).optInt("timer_seconds",-1)
                if (segundosNoServidor>=0 && segundosNoServidor.toLong()!=segundos) {
                    falhas++; last="O WhatsApp não confirmou a nova duração."
                    aoMudar("contato|${indice+1}/${targets.size}|$jid|falhou")
                } else {
                    done.put(jid); aoMudar("contato|${indice+1}/${targets.size}|$jid|ok")
                }
            } else {
                falhas++; last=r?.optString("message").orEmpty().ifBlank { erroApi }
                aoMudar("contato|${indice+1}/${targets.size}|$jid|falhou")
            }
        }
        check(falhas==0) { if(last.isNotBlank()) last else "A API não confirmou a alteração em $falhas de ${targets.size} conversa(s)." }
        return JSONObject().put("conversas",done).put("timer_seconds",segundos).toString()
    }

    /**
     * Nome exibido no WhatsApp (POST /user/pushname).
     *
     * O numero vem do proprio dispositivo da tarefa -- e' a conta conectada, nao um
     * destinatario. Mesmo contrato da tarefa do Tasker: {"push_name": "..."}.
     */
    private fun alterarNomeDoPerfil(c: Context, dispositivo: String, nameText: String,
                                    aoMudar: (String) -> Unit): String {
        require(nameText.isNotBlank() && nameText.length <= 139) { "Informe o novo nome do perfil." }
        aoMudar("contato|1/1|perfil|processando")
        val resposta=ApiLocal.requisicao(c,"POST","/user/pushname",dispositivo,
            JSONObject().put("push_name",nameText).toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não alterou o nome do perfil." } }
        aoMudar("contato|1/1|perfil|ok")
        return JSONObject().put("perfil",nameText).toString()
    }

    /**
     * Marca como lida a mensagem em cada contato/grupo escolhido.
     *
     * A API so aceita um identificador por chamada (POST /message/{id}/read), entao
     * a tarefa repete a chamada para cada alvo. O identificador vem do campo opcional
     * da tarefa; quando ele esta vazio, usa a mensagem que acionou o perfil.
     */
    private fun marcarComoLida(c: Context, dispositivo: String, action: MotorFluxo.Acao,
                               aoMudar: (String) -> Unit): String {
        val targets=action.target.filter { it.isNotBlank() }
        require(targets.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
        val id=action.content.ifBlank { action.respostaId }
        // Sem identificador e sem mensagem de origem (tarefa avulsa, por exemplo) a
        // falha diz o que falta, em vez de recorrer a um "indisponível" generico.
        require(id.isNotBlank()) { "Informe o identificador da mensagem: esta tarefa não tem uma mensagem recebida de origem." }
        require(id.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Identificador da mensagem inválido." }
        // Contato so com digitos: a tela manda o JID inteiro, mas um perfil antigo
        // pode ter guardado so o numero (o editor aceita os dois).
        fun jid(v: String) = when {
            v.matches(Regex("[0-9]{5,20}")) -> "$v@s.whatsapp.net"
            // Formato interno do WhatsApp para status/broadcast: mantem o sufixo.
            v.matches(Regex("[0-9]{5,20}@broadcast")) -> v
            else -> v
        }
        val done=org.json.JSONArray(); var falhas=0; var last=""
        targets.forEachIndexed { indice, alvoBruto ->
            val target=jid(alvoBruto)
            aoMudar("contato|${indice+1}/${targets.size}|$target|processando")
            val path="/message/"+java.net.URLEncoder.encode(id,"UTF-8")+"/read"
            val r: JSONObject? = runCatching {
                ApiLocal.requisicao(c,"POST",path,dispositivo,JSONObject().put("phone",target).toString())
            }.getOrNull()
            if (r!=null && r.optString("code")=="SUCCESS") {
                done.put(target); aoMudar("contato|${indice+1}/${targets.size}|$target|ok")
            } else {
                falhas++; last=(r?.optString("message").orEmpty()).ifBlank { "A API não marcou como lida." }
                aoMudar("contato|${indice+1}/${targets.size}|$target|falhou")
            }
        }
        // Se nenhum alvo foi marcado, o erro sobe com o motivo real da API. Se parte
        // falhou, a tarefa tambem falha, mas o texto diz quantos ficaram de fora.
        require(done.length()>0) { last.ifBlank { "A API não marcou como lida." } }
        if (falhas>0) error("$falhas de ${targets.size} contatos/grupos não foram marcados: $last")
        return JSONObject().put("mensagem",id).put("target",done).toString()
    }

    /** Modo anúncio: POST /group/announce com announce=true (ligar) ou false (desligar). */
    private fun modoAnuncio(c: Context, dispositivo: String, group: String, turnOn: Boolean,
                            aoMudar: (String) -> Unit): String {
        require(group.endsWith("@g.us")) { "Escolha o grupo." }
        aoMudar("contato|1/1|$group|processando")
        val resposta=ApiLocal.requisicao(c,"POST","/group/announce",dispositivo,
            JSONObject().put("group_id",group).put("announce",turnOn).toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não mudou o modo anúncio." } }
        aoMudar("contato|1/1|$group|ok")
        return JSONObject().put("group",group).put("announce",turnOn).toString()
    }

    /**
     * 038: restrição do grupo. "Bloquear" impede que participantes comuns mudem nome,
     * foto e descrição (só administradores); "desbloquear" devolve a edição a todos.
     * Rota: POST /group/locked { group_id, locked }.
     */
    private fun bloquearEdicao(c: Context, dispositivo: String, group: String, bloquear: Boolean,
                               aoMudar: (String) -> Unit): String {
        require(group.endsWith("@g.us")) { "Escolha o grupo." }
        aoMudar("contato|1/1|$group|processando")
        val resposta=ApiLocal.requisicao(c,"POST","/group/locked",dispositivo,
            JSONObject().put("group_id",group).put("locked",bloquear).toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não alterou a restrição do grupo." } }
        aoMudar("contato|1/1|$group|ok")
        return JSONObject().put("group",group).put("locked",bloquear).toString()
    }

    /**
     * 039: tópico (descrição) do grupo. Texto vazio REMOVE o tópico existente — mesmo
     * comportamento da Central: POST /group/topic { group_id, topic }.
     */
    private fun alterarTopico(c: Context, dispositivo: String, group: String, topico: String,
                              aoMudar: (String) -> Unit): String {
        require(group.endsWith("@g.us")) { "Escolha o grupo." }
        val text=topico.trim()
        require(text.length<=512) { "Tópico muito longo." }
        aoMudar("contato|1/1|$group|processando")
        val resposta=ApiLocal.requisicao(c,"POST","/group/topic",dispositivo,
            JSONObject().put("group_id",group).put("topic",text).toString())
        require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não alterou o tópico do grupo." } }
        aoMudar("contato|1/1|$group|ok")
        return JSONObject().put("group",group).put("topico",text).toString()
    }

    /**
     * Eliminar grupos: a API nao tem rota para apagar um grupo, so para sair dele
     * (POST /group/leave). Para a conta que dispara, o grupo some da lista; se ela era
     * a ultima participante, o grupo deixa de existir. Uma chamada por grupo, com uma
     * linha no progresso para cada um.
     */
    private fun sairDeGrupos(c: Context, dispositivo: String, groups: List<String>,
                             aoMudar: (String) -> Unit): String {
        val target=groups.distinct()
        require(target.isNotEmpty()) { "Escolha ao menos um grupo." }
        target.forEach { require(it.endsWith("@g.us")) { "Grupo inválido: $it" } }
        val total=target.size
        val falhas=JSONArray()
        target.forEachIndexed { position, group ->
            aoMudar("contato|${position + 1}/$total|$group|processando")
            runCatching {
                // LeaveGroupRequest so tem group_id: nada de delete_media (a API ignora
                // campos extras, e prometer apagar historico na tela seria mentira).
                val body=JSONObject().put("group_id",group)
                val resposta=ApiLocal.requisicao(c,"POST","/group/leave",dispositivo,body.toString())
                require(resposta.optString("code")=="SUCCESS") { resposta.optString("message").ifBlank { "A API não confirmou a saída." } }
            }.onSuccess {
                aoMudar("contato|${position + 1}/$total|$group|ok")
            }.onFailure { erro ->
                aoMudar("contato|${position + 1}/$total|$group|falhou")
                falhas.put(JSONObject().put("group",group).put("erro",erro.message?.take(160).orEmpty()))
            }
        }
        val saida=JSONObject().put("groups",target.size).put("saiu",target.size - falhas.length())
        if (falhas.length()>0) {
            saida.put("falhas",falhas)
            saida.put("warning","Saí de ${target.size - falhas.length()} de ${target.size} grupo(s).")
        }
        return saida.toString()
    }

    /** Numero digitado ganha @s.whatsapp.net; LID escolhido na lista fica como esta. */
    private fun jidDeParticipante(bruto: String): String {
        val t=bruto.trim()
        if (t.endsWith("@g.us")) throw IllegalArgumentException("Um grupo não pode ser participante de outro grupo.")
        if (t.endsWith("@lid") || t.endsWith("@s.whatsapp.net")) return t
        require(t.matches(Regex("[0-9]{5,20}"))) { "Participante inválido: $t" }
        return "$t@s.whatsapp.net"
    }
}
