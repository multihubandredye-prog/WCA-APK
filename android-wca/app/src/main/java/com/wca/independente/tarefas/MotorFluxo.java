package com.wca.independente.tarefas;

import java.util.*;

/** Núcleo puro de decisão: não grava estado, não recebe webhook e não envia mensagens. */
public final class MotorFluxo {
    private MotorFluxo() {}
    public enum Comparacao { IGUAL, CONTEM, INICIA }
    public enum Origem { INDIVIDUAL, GRUPO, AMBOS }
    public enum TipoEvento { TEXTO, IMAGEM, AUDIO, VIDEO, DOCUMENTO, FIGURINHA, ENQUETE, RESPONDIDA_ENQUETE, RESPONDIDA_STATUS, LINK, LOCALIZACAO, APAGADA, HORARIO, QUALQUER, BOAS_VINDAS, MIDIA,
    /** Toque num botão interativo (quick reply) da mensagem que o perfil enviou. */
    BOTAO,
    /** Toque no botão de um cartão do carrossel enviado (IDs reservados carousel_1..10). */
    CARROSSEL,
    /** Chamada recebida (webhook `call.offer`). Aceita filtro de tipo e de números. */
    CHAMADA,
    /**
     * Chamada recebida que a API recusou sozinha (`AutoRejected` no `call.offer`).
     *
     * Serve para responder justamente a quem ligou e não foi atendido; o gatilho
     * "Chamada recebida" continua valendo para ela tambem, porque toda chamada
     * recusada foi recebida.
     */
    CHAMADA_RECUSADA,
    /** Chamada encerrada (webhook `call.terminate`). O payload nao traz o tipo. */
    CHAMADA_ENCERRADA,
    /**
     * Notificacao postada por um aplicativo do aparelho (15/12, pedido do usuario).
     *
     * Nao e' evento de WhatsApp: quem entrega e o ServicoNotificacoes (acesso de
     * notificacao), e o perfil roda pelo caminho da ocorrencia -- o mesmo do horario
     * marcado, porque ali ja' existe a regra "sem conversa de origem, destinatario
     * explicito em cada tarefa".
     */
    NOTIFICACAO }
    public enum TipoAcao { TEXTO, IMAGEM, AUDIO, VIDEO, DOCUMENTO, ENQUETE, LINK, LOCALIZACAO, APAGAR,
                           APAGAR_STATUS, APAGAR_STATUS_ID, STATUS_TEXTO, STATUS_IMAGEM, STATUS_VIDEO, RESPONDER_STATUS,
                           /** Tarefas que nao enviam mensagem: foto do numero e fotos da agenda. */
                           OBTER_AVATAR, ADICIONAR_AVATAR_AGENDA, REMOVER_AVATAR_AGENDA,
                           /** Controle dos perfis do proprio aplicativo: ligar/desligar sem enviar nada. */
                           GERENCIAR_PERFIL,
                           /** Grupos: criar um grupo novo e/ou tornar participantes administradores. */
                           CRIAR_GRUPO, GERENCIAR_ADMIN,
                           /** Grupo existente: foto, nome, modo anuncio e sair (eliminar). */
                           GRUPO_IMAGEM, GRUPO_NOME, GRUPO_ANUNCIO, GRUPO_SAIR,
                           /** Configurações do grupo: bloquear edição e definir o tópico. */
                           GRUPO_RESTRICAO, GRUPO_TOPICO,
                           /** Conversa: fixar/desafixar no topo da lista (047). */
                           FIXAR_CONVERSA,
                           /** Conversa: mensagens temporarias, 0 desliga (048). */
                           MENSAGEM_TEMPORARIA,
                           /** Conta: nome exibido no WhatsApp e conversas marcadas como lidas. */
                           PERFIL_NOME, MARCAR_LIDA,
                           /** Mensagem com botões interativos (POST /send/buttons). */
                           BOTOES_INTERATIVOS,
                           /** Lista interativa (POST /send/list): secoes com linhas. */
                           LISTA_INTERATIVA,
                           /** Cartao Pix (POST /send/pix-card): imagem, chave e botao de copiar. */
                           PIX_CARD,
                           /** Mencao fantasma (POST /send/message com "mentions"). */
                           MENCAO_FANTASMA,
                           /** Carrossel de imagens (POST /send/carousel): 2 a 10 imagens. */
                           CARROSSEL,
                           /** Flash de teste: mostra na tela os dados do evento recebido. */
                           FLASH,
                           /** Chamada (POST /send/call): toca o numero e toca o audio escolhido. */
                           CHAMADA,
                           /**
                            * Encerrar a chamada que esta tocando (POST /call/reject).
                            *
                            * Nao pede texto nem arquivo: o identificador da chamada chega no
                            * evento (CallID) e e' injetado em GerenciadorFluxos pelo mesmo
                            * caminho do APAGAR (campo respostaId).
                            */
                           ENCERRAR_CHAMADA }
    public enum Operador { E, OU }

    /** Formatos que a API consegue identificar pelo tipo da mensagem. Documentos usam a extensão do nome do arquivo. */
    public static final Set<String> FORMATOS_IMAGEM = Set.of(".jpg", ".png", ".webp", ".gif");
    public static final Set<String> FORMATOS_AUDIO = Set.of(".ogg", ".opus", ".mp3", ".mpeg", ".m4a", ".aac", ".amr", ".wav");
    public static final Set<String> FORMATOS_VIDEO = Set.of(".mp4", ".3gp", ".mov", ".mkv", ".avi", ".webm");

    /** Normaliza uma extensão para comparação (.jpeg vira .jpg). Não valida nem decide confiança. */
    public static String canonico(String extensao) {
        String e = extensao == null ? "" : extensao.trim().toLowerCase(Locale.ROOT);
        if (e.equals(".jpeg")) return ".jpg";
        if (e.equals(".3gpp")) return ".3gp";
        if (e.equals(".quicktime")) return ".mov";
        return e;
    }

    /** Coordenadas de uma tarefa de localizacao: fixas ou obtidas do aparelho no momento do envio. */
    public static final class TarefaLocalizacao {
        public final boolean currentFlow;
        public final double latitude, longitude;
        public static TarefaLocalizacao fixa(String latitude, String longitude) {
            double lat, lon;
            try { lat = Double.parseDouble(latitude.trim().replace(',', '.')); lon = Double.parseDouble(longitude.trim().replace(',', '.')); }
            catch (RuntimeException e) { throw new IllegalArgumentException("Coordenadas inválidas"); }
            return new TarefaLocalizacao(false, lat, lon);
        }
        public static TarefaLocalizacao currentFlow() { return new TarefaLocalizacao(true, 0, 0); }
        private TarefaLocalizacao(boolean currentFlow, double latitude, double longitude) {
            if (!currentFlow) {
                if (!(latitude >= -90 && latitude <= 90) || !(longitude >= -180 && longitude <= 180))
                    throw new IllegalArgumentException("Coordenadas fora do intervalo");
            }
            this.currentFlow = currentFlow; this.latitude = latitude; this.longitude = longitude;
        }
        /** Texto aceito pela API; sempre com ponto decimal e sem notacao cientifica. */
        public static String formatar(double valor) { return new java.math.BigDecimal(Double.toString(valor)).stripTrailingZeros().toPlainString(); }
    }
    public static final class Acao {
        public final TipoAcao type;
        public final String content;
        public final List<String> options;
        public final TarefaTexto taskText;
        public final String respostaId;
        public final Imagem image;
        public final TarefaLocalizacao tarefaLocalizacao;
        /** Alvo da exclusao: EVENTO (mensagem recebida), PROPRIA (ultimo envio do perfil) ou ID. */
        public String alvoExclusao() { return content.isEmpty() ? "EVENTO" : content; }
        /** Identificador informado quando o alvo e ID (vazio nos demais alvos). */
        public String idExclusao() { return taskText==null ? "" : taskText.mensagem; }
        /**
         * Cabecalho da mensagem com botoes: titulo, rodape e imagem.
         *
         * Vao em campos proprios (e nao em `taskText.destinatarios`) para que a
         * lista de destinatarios continue servindo ao envio escolhido na tela.
         * A imagem aceita token de 32 hex da galeria ou uma URL http(s).
         */
        public final String buttonsImage, buttonsTitle, footerButtons;
        /**
         * Cartao Pix: nome do titular e tipo da chave (CPF, CNPJ, e-mail...).
         *
         * Sao textos de apresentacao: a API recebe a chave no botao de copiar e o
         * corpo da mensagem, que aqui e' montado como "Nome - CPF".
         */
        public final String pixTitular, pixKeyType;
        /**
         * Mencao fantasma: telefones/JIDs que recebem a notificacao sem aparecer no
         * texto. "@everyone" marca todos os participantes do grupo.
         */
        public final java.util.List<String> mencoes;
        /**
         * Carrossel: caminhos das imagens separados por virgula (mesmo formato da
         * API), o rotulo do botao de cada cartao e os titulos opcionais.
         */
        public final String carrosselImagens, carouselButton;
        public final java.util.List<String> carrosselTitulos;
        /**
         * Flash do PERFIL (16/12, cobrado com o print da 'Caixa de Diálogo' do Tasker):
         * titulo e texto que a pessoa escreve, com as variaveis trocadas na hora.
         *
         * Vazios, o cartao e' o automatico de sempre -- todos os campos do evento. O
         * pedido e' poder exibir so' o que interessa (apenas o titulo de um aviso, por
         * exemplo), entao o texto livre substitui a lista de campos quando existe.
         *
         * Vao como campos atribuidos depois do construtor, e nao parametros dele: a
         * classe tem 35 chamadas ao construtor no projeto e nenhuma outra tarefa tem
         * a ver com o flash.
         */
        public String flashTitle = "", flashText = "";
        /**
         * Chamada (POST /send/call): duracao maxima em segundos e a URL publica do
         * audio que deve tocar quando a pessoa atender.
         *
         * O arquivo escolhido na galeria continua em `conteudo` (o token de 32
         * hex, como nas tarefas de midia): o aplicativo le o arquivo e manda em
         * base64, porque a API nao enxerga o armazenamento do telefone.
         */
        public final int callDuration;
        public final String callAudioUrl;

        /** Botao de resposta: id que volta no clique (vazio usa o titulo). */
        public String idDoBotao(int indice) {
            if (indice<0 || indice>=options.size()) return "";
            String[] parts=options.get(indice).split("\\|",-1);
            if (parts.length<3) return "";
            String type=parts[0].trim().toLowerCase(java.util.Locale.ROOT);
            return type.equals("reply") ? parts[2].trim() : "";
        }
        /** Publicar status: sobe para o status do proprio numero, sem destinatarios. */
        public boolean publicaStatus() { return type==TipoAcao.STATUS_TEXTO || type==TipoAcao.STATUS_IMAGEM || type==TipoAcao.STATUS_VIDEO; }
        /** Leitura: age em contatos/grupos escolhidos, sem enviar mensagem. */
        public boolean marcaLida() { return type==TipoAcao.MARCAR_LIDA; }
        /** Nome do perfil: mexe na conta, sem chat e sem destinatario. */
        public boolean nomeDoPerfil() { return type==TipoAcao.PERFIL_NOME; }
        /** Gerenciar perfil: muda o estado ATIVO dos perfis gravados, sem chat e sem enviar. */
        public boolean gerenciaPerfil() { return type==TipoAcao.GERENCIAR_PERFIL; }
        /** Consulta, acao na agenda ou grupo: sem destinatario, sem chat e sem mensagem. */
        public boolean query() { return type==TipoAcao.OBTER_AVATAR || type==TipoAcao.ADICIONAR_AVATAR_AGENDA
            || type==TipoAcao.REMOVER_AVATAR_AGENDA || type==TipoAcao.CRIAR_GRUPO || type==TipoAcao.GERENCIAR_ADMIN
            || mexeEmGrupo() || marcaLida() || nomeDoPerfil() || mexeEmConversa(); }
        /**
         * Tarefas que agem numa conversa (contato ou grupo) sem enviar mensagem.
         *
         * Fixar conversa e mensagem temporaria usam os contatos/grupos escolhidos em
         * `alvos` e o valor em `conteudo` -- o mesmo desenho de marcar como lida.
         */
        public boolean mexeEmConversa() { return type==TipoAcao.FIXAR_CONVERSA || type==TipoAcao.MENSAGEM_TEMPORARIA; }
        /** Tarefas que agem num grupo que ja existe: foto, nome, modo anuncio e sair. */
        public boolean mexeEmGrupo() { return type==TipoAcao.GRUPO_IMAGEM || type==TipoAcao.GRUPO_NOME
            || type==TipoAcao.GRUPO_ANUNCIO || type==TipoAcao.GRUPO_SAIR
            // Restricao e topico tambem mexem num grupo existente. Faltavam aqui: a
            // acao caia no ramo de ENVIO, o perfil pedia destinatario e a tarefa
            // nunca rodava (o "noStatus" chegava a mandar para status@broadcast).
            || type==TipoAcao.GRUPO_RESTRICAO || type==TipoAcao.GRUPO_TOPICO; }
        /** Grupo alvo: o primeiro alvo que e um JID de grupo (vazio antes do app juntar). */
        public String grupoAlvo() { for (String a : target) if (a!=null && a.endsWith("@g.us")) return a; return ""; }
        /** Criar grupo / promover administrador: mexem na conta, nao no status. */
        public boolean group() { return type==TipoAcao.CRIAR_GRUPO || type==TipoAcao.GERENCIAR_ADMIN || mexeEmGrupo(); }
        /** "Tornar administrador" age sempre num grupo que ja existe: o JID vem em alvos. */
        public boolean promover() { return type==TipoAcao.GERENCIAR_ADMIN; }
        /** Tambem mexe no status (publica ou apaga): o chat tem que ser status@broadcast. */
        public boolean noStatus() { return publicaStatus() || type==TipoAcao.APAGAR_STATUS || type==TipoAcao.APAGAR_STATUS_ID
            || (query() && !group()); }
        /** Identificador do status; existe apenas nos dois tipos de apagar status. */
        public final TarefaTexto idStatus;
        /** Identificador informado em "apagar status por ID" (vazio no modo completo). */
        public String idStatusInformado() { return idStatus==null ? "" : idStatus.mensagem; }
        /** Encerramento automatico da enquete em minutos; 0 dispensa o prazo. */
        public final int closingMinutes;
        /** 031: contatos/grupos escolhidos na tela; cada um e consultado e devolve uma foto. */
        public final List<String> target;
        /** Mesma regra de ArmazenamentoFluxos.array(a,"opcoes",20): acima disso o
         *  arquivo inteiro e recusado, entao o editor e o motor usam este teto. */
        public static final int MAX_PERFIS = 20;
        /** Os tres modos da funcao de perfis; o editor e o arquivo usam exatamente estes. */
        public static boolean ehModoPerfil(String v) { return "ATIVAR".equals(v) || "DESATIVAR".equals(v) || "INVERTER".equals(v); }
        /** O perfil-alvo de um item de opcoes: "INVERTER:vip" -> "vip"; "vip" -> "vip". */
        public String perfilDoAlvo(String target) { int i = target.indexOf(':'); return i < 0 ? target : target.substring(i + 1); }
        /** O modo de um item de opcoes; sem prefixo vale o modo da tarefa (rascunho antigo). */
        public String modoDoAlvo(String target) { int i = target.indexOf(':'); return i < 0 ? content : target.substring(0, i); }
        public Acao(TipoAcao type, String content, List<String> options) {
            this(type,content,options,null);
        }
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText) {
            this(type,content,options,taskText,"");
        }
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId) {
            this(type,content,options,taskText,respostaId,null);
        }
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image) {
            this(type,content,options,taskText,respostaId,image,0);
        }
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,null,null);
        }
        /** Apagar status: o identificador opcional chega em taskText, como no "apagar mensagem". */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaTexto idStatus) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,null,idStatus);
        }
        /** Localizacao fixa ou atual; nunca aceita destinatarios por citacao. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,tarefaLocalizacao,null);
        }
        /** Construtor completo: localizacao e identificador de status sao mutuamente exclusivos. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,tarefaLocalizacao,idStatus,List.of());
        }
        /** Igual ao completo, com os alvos do avatar (031) quando a tarefa traz contatos/grupos. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,tarefaLocalizacao,idStatus,target,"");
        }
        /** Completo + imagem de cabecalho dos botoes interativos. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target, String mediaButtons) {
            this(type,content,options,taskText,respostaId,image,closingMinutes,tarefaLocalizacao,idStatus,target,mediaButtons,"","");
        }
        /**
         * Atalho para carrossel e mencao fantasma, que tem campos proprios:
         * [mencoes] para a mencao e [imagens/botao/titulos] para o carrossel.
         */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target, List<String> mencoes, String imagens, String button, List<String> titulos) {
            this(type, content, options, taskText, respostaId, image, closingMinutes, tarefaLocalizacao, idStatus, target, "", "", "", "", "", mencoes, imagens, button, titulos);
        }

        /** Completo + cabecalho dos botoes interativos (imagem, titulo e rodape). */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target, String mediaButtons, String buttonsTitle, String footerButtons) {
            this(type, content, options, taskText, respostaId, image, closingMinutes, tarefaLocalizacao, idStatus, target, mediaButtons, buttonsTitle, footerButtons, "", "", java.util.List.of(), "", "", java.util.List.of());
        }

        /**
         * Atalho da tarefa de chamada: `conteudo` e o token do arquivo (vazio = so'
         * tocar ou audio por URL), mais a duracao em segundos e a URL publica.
         */
        public Acao(TipoAcao type, String content, List<String> options, int callDuration, String callAudioUrl) {
            this(type, content, options, null, "", null, 0, null, null, List.of(), "", "", "", "", "",
                 List.of(), "", "", List.of(), callDuration, callAudioUrl);
        }

        /** Completo sem os campos da chamada: quem nao disca continua usando os mesmos 19 argumentos. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target, String mediaButtons, String buttonsTitle, String footerButtons, String pixTitular, String pixKeyType, List<String> mencoes, String carrosselImagens, String carouselButton, List<String> carrosselTitulos) {
            this(type, content, options, taskText, respostaId, image, closingMinutes, tarefaLocalizacao, idStatus, target, mediaButtons, buttonsTitle, footerButtons, pixTitular, pixKeyType, mencoes, carrosselImagens, carouselButton, carrosselTitulos, 0, "");
        }

        /** Completo + cartao Pix (titular/tipo da chave), mencao fantasma, carrossel e chamada. */
        public Acao(TipoAcao type, String content, List<String> options, TarefaTexto taskText, String respostaId, Imagem image, int closingMinutes, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> target, String mediaButtons, String buttonsTitle, String footerButtons, String pixTitular, String pixKeyType, List<String> mencoes, String carrosselImagens, String carouselButton, List<String> carrosselTitulos, int callDuration, String callAudioUrl) {
            // tipo/conteudo primeiro: os campos novos abaixo usam `tipo` para decidir
            // se aceitam o valor (Pix guarda titular; carrossel guarda os caminhos).
            this.type = Objects.requireNonNull(type);
            this.content = Objects.requireNonNull(content);
            this.target=target==null?List.of():List.copyOf(target);
            // Mencao fantasma: telefones/JIDs no formato internacional ou "@everyone".
            this.mencoes=mencoes==null?List.of():List.copyOf(mencoes);
            for (String m : this.mencoes) {
                if (m==null || m.trim().isEmpty() || m.length()>200) throw new IllegalArgumentException("Menção vazia");
                if (!m.equals("@everyone") && !m.replaceAll("\\D","").matches("[0-9]{5,20}"))
                    throw new IllegalArgumentException("Menção precisa do número completo (DDI + DDD + número)");
            }
            // Cartao Pix: titular e tipo da chave so' aparecem no cartao.
            this.pixTitular = type==TipoAcao.PIX_CARD && pixTitular!=null ? pixTitular.trim() : "";
            this.pixKeyType = type==TipoAcao.PIX_CARD && pixKeyType!=null ? pixKeyType.trim() : "";
            if (this.pixTitular.length()>60 || this.pixKeyType.length()>40) throw new IllegalArgumentException("Titular ou tipo da chave longo demais");
            // Carrossel: caminhos separados por virgula (o mesmo formato de /send/carousel).
            this.carrosselImagens = type==TipoAcao.CARROSSEL && carrosselImagens!=null ? carrosselImagens.trim() : "";
            this.carouselButton = type==TipoAcao.CARROSSEL && carouselButton!=null ? carouselButton.trim() : "";
            this.carrosselTitulos = type==TipoAcao.CARROSSEL && carrosselTitulos!=null ? List.copyOf(carrosselTitulos) : List.of();
            if (this.carouselButton.length()>20) throw new IllegalArgumentException("O botão do carrossel vai até 20 caracteres");
            // Chamada (POST /send/call): duracao maxima e URL publica do audio. Vazio
            // nos dois casos a API so toca o telefone (dura o padrao dela, 15s).
            boolean deChamada = type==TipoAcao.CHAMADA;
            this.callDuration = deChamada ? callDuration : 0;
            this.callAudioUrl = deChamada && callAudioUrl!=null ? callAudioUrl.trim() : "";
            if (deChamada && (this.callDuration < 0 || this.callDuration > 600)) throw new IllegalArgumentException("A chamada dura de 1 a 600 segundos");
            if (!this.callAudioUrl.isEmpty() && !this.callAudioUrl.matches("(?i)^https?://\\S{3,}$")) throw new IllegalArgumentException("URL do áudio da chamada inválida");
            this.tarefaLocalizacao=tarefaLocalizacao;
            if (type==TipoAcao.LOCALIZACAO && tarefaLocalizacao==null) throw new IllegalArgumentException("Localização ausente");
            if (type!=TipoAcao.LOCALIZACAO && tarefaLocalizacao!=null) throw new IllegalArgumentException("Localização inesperada");
            this.image=image;
            // Cabecalho da mensagem interativa (botoes, lista ou cartao Pix): token
            // da galeria ou URL http(s). Vazio e' valido.
            boolean buttons = type==TipoAcao.BOTOES_INTERATIVOS || type==TipoAcao.LISTA_INTERATIVA || type==TipoAcao.PIX_CARD;
            this.buttonsImage = buttons && mediaButtons!=null ? mediaButtons.trim() : "";
            if (!this.buttonsImage.isEmpty() && !(this.buttonsImage.matches("[a-f0-9]{32}")
                || this.buttonsImage.matches("(?i)^https?://\\S{3,}$"))) throw new IllegalArgumentException("Imagem do cabeçalho inválida");
            this.buttonsTitle = buttons && buttonsTitle!=null ? buttonsTitle.trim() : "";
            this.footerButtons = buttons && footerButtons!=null ? footerButtons.trim() : "";
            if (this.buttonsTitle.length()>60 || this.footerButtons.length()>60) throw new IllegalArgumentException("Título ou rodapé longo demais");
            if (image!=null && (type!=TipoAcao.IMAGEM && type!=TipoAcao.VIDEO && type!=TipoAcao.AUDIO && type!=TipoAcao.DOCUMENTO && type!=TipoAcao.STATUS_IMAGEM && type!=TipoAcao.STATUS_VIDEO || taskText==null || taskText.citarMensagem)) throw new IllegalArgumentException("Imagem inválida");
            if (image!=null && type!=TipoAcao.AUDIO && taskText.digitandoSegundos>0 && image.legenda.trim().isEmpty()) throw new IllegalArgumentException("Digitação exige legenda");
            this.respostaId=Objects.requireNonNull(respostaId);
            // Responder ao status manda o identificador do status (vem de idStatus, sem citar mensagem).
            boolean respostaStatus = type==TipoAcao.RESPONDER_STATUS;
            if (respostaStatus) {
                if (taskText==null || taskText.citarMensagem || taskText.target!=TarefaTexto.Destino.CONVERSA_DO_EVENTO
                    || taskText.duracaoSegundos!=0 || taskText.digitandoSegundos!=0) throw new IllegalArgumentException("Resposta ao status inválida");
            } else if (!respostaId.isEmpty() && type == TipoAcao.APAGAR) {
                // APAGAR recebe em respostaId o identificador que chegou no evento (ou o digitado
                // na tarefa): nao e' citacao, a tarefa nao manda texto nenhum. Sem esta excecao a
                // tarefa "Apagar mensagem" morria aqui com "Citação inválida" e o perfil parava
                // em ERRO_PROCESSAMENTO -- defeito achado ao ligar "Encerrar chamada" no mesmo
                // caminho, em 12/12/2026, e travado por teste em TesteChamadaMotor.java.
                if (!respostaId.matches("[0-9A-Za-z._-]{1,200}")) throw new IllegalArgumentException("Identificador da mensagem inválido");
            } else if (!respostaId.isEmpty() && (taskText==null || !taskText.citarMensagem || respostaId.length()>200)) {
                throw new IllegalArgumentException("Citação inválida");
            }
            this.taskText=taskText;
            if (taskText!=null && (!((type==TipoAcao.TEXTO) || (type==TipoAcao.IMAGEM && image!=null) || (type==TipoAcao.VIDEO && image!=null) || (type==TipoAcao.AUDIO && image!=null) || (type==TipoAcao.DOCUMENTO && image!=null) || type==TipoAcao.APAGAR || type==TipoAcao.STATUS_TEXTO || (type==TipoAcao.STATUS_IMAGEM && image!=null) || (type==TipoAcao.STATUS_VIDEO && image!=null) || type==TipoAcao.RESPONDER_STATUS || type==TipoAcao.BOTOES_INTERATIVOS || type==TipoAcao.LISTA_INTERATIVA || type==TipoAcao.PIX_CARD || type==TipoAcao.MENCAO_FANTASMA || type==TipoAcao.CARROSSEL) || !taskText.mensagem.equals(type==TipoAcao.APAGAR || type==TipoAcao.PIX_CARD ? taskText.mensagem : content))) throw new IllegalArgumentException("Tarefa de texto inválida");
            if (taskText!=null && type==TipoAcao.APAGAR && taskText.citarMensagem) throw new IllegalArgumentException("Exclusão não cita mensagem");
            // "Apagar mensagem" usa taskText; "apagar status" usa idStatus, que nunca cita nem
            // tem destinatarios. Cada tipo so aceita o seu proprio campo.
            boolean status=type==TipoAcao.APAGAR_STATUS || type==TipoAcao.APAGAR_STATUS_ID;
            boolean respondeStatus=type==TipoAcao.RESPONDER_STATUS;
            if (idStatus!=null && !(status || respondeStatus)) throw new IllegalArgumentException("Identificador de status inesperado");
            if (status && idStatus==null) throw new IllegalArgumentException("Identificador de status ausente");
            if (status && taskText!=null) throw new IllegalArgumentException("Status não usa tarefa de envio");
            // Responder ao status cita o status que ACIONOU o perfil: o identificador chega no
            // evento. O campo do rascunho e opcional e serve so para o teste/conferencia.
            if (respondeStatus && idStatus!=null && !idStatus.mensagem.isEmpty()
                && !idStatus.mensagem.matches("[0-9A-Za-z._-]{1,200}")) throw new IllegalArgumentException("Status respondido inválido");
            this.idStatus = idStatus;
            if (type == TipoAcao.LOCALIZACAO) {
                if (!content.isEmpty()) throw new IllegalArgumentException("Localização sem texto");
            } else if (type == TipoAcao.APAGAR) {
                if (!content.isEmpty() && !content.matches("EVENTO|PROPRIA|ID")) throw new IllegalArgumentException("Alvo de exclusão inválido");
            } else if (type == TipoAcao.APAGAR_STATUS) {
                // Revoga todos os status ativos: o ramo da 003 nao pede identificador.
                if (!content.isEmpty()) throw new IllegalArgumentException("Status completo sem identificador");
            } else if (type == TipoAcao.OBTER_AVATAR) {
                // 031: o conteudo e o numero consultado e os alvos sao contatos/grupos
                // escolhidos. Um dos dois basta; nada e enviado.
                if (!content.isEmpty() && !content.matches("[0-9]{5,20}")) throw new IllegalArgumentException("Número do avatar inválido");
                if (content.isEmpty() && this.target.isEmpty()) throw new IllegalArgumentException("Informe o número ou escolha contatos e grupos do avatar");
            } else if (type == TipoAcao.ADICIONAR_AVATAR_AGENDA) {
                // 029: conteudo vazio (todas) ou "SO_SEM_FOTO".
                if (!content.isEmpty() && !content.equals("SO_SEM_FOTO")) throw new IllegalArgumentException("Modo da agenda inválido");
            } else if (type == TipoAcao.REMOVER_AVATAR_AGENDA) {
                // 030: nao tem campo nenhum.
                if (!content.isEmpty()) throw new IllegalArgumentException("Remover fotos sem texto");
            } else if (type == TipoAcao.CRIAR_GRUPO) {
                // Nome do grupo em conteudo; participantes em alvos. O primeiro participante
                // entra como administrador quando a tela o marcou (opcao "ADMIN").
                if (content.trim().isEmpty() || content.length() > 100) throw new IllegalArgumentException("Informe o nome do grupo");
                if (target.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um participante");
                if (target.size() > MAX_PARTICIPANTES_GRUPO) throw new IllegalArgumentException("Participantes demais para o grupo");
                for (String entry : target) requireParticipante(entry);
                // ADMIN:<jid> marca QUEM entra promovido; o padrao da tela e o primeiro
                // participante. As entradas precisam apontar para alguem da lista.
                for (String o : options) {
                    if (!o.startsWith("ADMIN:")) throw new IllegalArgumentException("Opção do grupo inválida");
                    String quem = o.substring(6);
                    requireParticipante(quem);
                    if (!target.contains(quem)) throw new IllegalArgumentException("Administrador fora da lista de participantes");
                }
            } else if (type == TipoAcao.GERENCIAR_ADMIN) {
                // Tornar administrador: o grupo vem em alvos.get(0) e os demais alvos sao
                // os participantes promovidos. Contem tambem o grupo ja existente da conta.
                if (!content.isEmpty()) throw new IllegalArgumentException("Promover administradores nao usa texto");
                if (target.size() < 2) throw new IllegalArgumentException("Escolha o grupo e ao menos um participante");
                if (target.size() > MAX_ADMINS_GRUPO + 1) throw new IllegalArgumentException("Administradores demais");
                requireGrupo(target.get(0));
                for (int i = 1; i < target.size(); i++) requireParticipante(target.get(i));
                if (!options.isEmpty()) throw new IllegalArgumentException("Opção de administrador inválida");
            } else if (type == TipoAcao.APAGAR_STATUS_ID) {
                // Revogar status usa /message/{id}/revoke, que exige um id valido.
                if (!content.isEmpty()) throw new IllegalArgumentException("Status por ID sem campos extras");
                // Mesma regra do armazenamento: identificador entre 3 e 200 caracteres seguros.
                // Vazio e barrado aqui porque o status por ID nunca funciona sem mensagem alvo.
                if (!idStatus.mensagem.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Informe o identificador do status");
            } else if (type == TipoAcao.GRUPO_NOME) {
                // Nome novo em conteudo; aceita grupo vazio aqui e recusa na hora da chamada.
                if (content.trim().isEmpty() || content.length() > 100) throw new IllegalArgumentException("Informe o novo nome do grupo");
            } else if (type == TipoAcao.GRUPO_IMAGEM) {
                // Vazio remove a foto; com valor, e o token da imagem importada.
                if (!content.isEmpty() && !content.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Imagem do grupo inválida");
            } else if (type == TipoAcao.GRUPO_ANUNCIO) {
                // "1" liga (so administradores falam), "0" desliga.
                if (!content.equals("1") && !content.equals("0")) throw new IllegalArgumentException("Escolha ativar ou desativar o modo anúncio");
            } else if (type == TipoAcao.GRUPO_RESTRICAO) {
                // 038: "1" bloqueia a edicao, "0" libera.
                if (!content.equals("1") && !content.equals("0")) throw new IllegalArgumentException("Escolha bloquear ou liberar a edição do grupo");
            } else if (type == TipoAcao.FIXAR_CONVERSA) {
                // 047 (pin_conversation): conteudo "1" fixa, "0" desafixa; alvos sao os
                // contatos/grupos escolhidos na tela.
                if (!content.equals("1") && !content.equals("0")) throw new IllegalArgumentException("Escolha fixar ou desafixar a conversa");
                if (target.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (type == TipoAcao.MENSAGEM_TEMPORARIA) {
                // 048 (disappearing_message): 0 desliga, 86400 = 24 h, 604800 = 7 dias,
                // 7776000 = 90 dias -- os mesmos valores que a API aceita.
                if (!content.equals("0") && !content.equals("86400") && !content.equals("604800") && !content.equals("7776000"))
                    throw new IllegalArgumentException("Duração das mensagens temporárias inválida");
                if (target.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (type == TipoAcao.MARCAR_LIDA) {
                // Marcar como lida nao ENVIA nada: `conteudo` carrega o identificador da
                // mensagem (opcional; vazio = a que acionou o perfil) e os contatos/grupos
                // ficam em alvos. Sem este ramo a tarefa caia no "Conteúdo vazio" e o
                // perfil nao salvava (relato 15:57).
                if (content.length() > 200) throw new IllegalArgumentException("Identificador da mensagem muito longo");
                if (target.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (type == TipoAcao.PERFIL_NOME) {
                // Nome do perfil: vem em conteudo; o armazenamento ja' barrou vazio e
                // longo demais, aqui so' falta o ramo para nao cair no texto comum.
                if (content.trim().isEmpty() || content.length() > 139) throw new IllegalArgumentException("Informe o novo nome do perfil");
            } else if (type == TipoAcao.GRUPO_TOPICO) {
                // Topico vazio LIMPA a descricao do grupo: e' um uso valido.
                if (content.length() > 512) throw new IllegalArgumentException("Tópico muito longo");
            } else if (type == TipoAcao.BOTOES_INTERATIVOS) {
                // Botoes interativos: `conteudo` e' o corpo da mensagem e cada opcao
                // tem o formato "tipo|titulo|id|valor" (ver montarBotoes). A imagem
                // opcional vai como cabecalho da mensagem.
                if (content.trim().isEmpty() || content.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto da mensagem com botões");
                if (options.size() < 1 || options.size() > MAX_BOTOES) throw new IllegalArgumentException("A mensagem aceita de 1 a 3 botões");
                java.util.Set<String> ids = new java.util.HashSet<>();
                for (String o : options) {
                    String[] parts = o == null ? new String[0] : o.split("\\|", -1);
                    if (parts.length < 2) throw new IllegalArgumentException("Use o formato tipo|título|identificador|valor em cada botão");
                    String title = parts[1].trim();
                    if (title.isEmpty() || title.length() > MAX_TITULO_BOTAO) throw new IllegalArgumentException("O título do botão deve ter de 1 a 20 caracteres");
                    String tipoBotao = parts[0].trim().toLowerCase(java.util.Locale.ROOT);
                    String sexta = parts.length > 2 ? parts[2].trim() : "";
                    String valor = parts.length > 3 ? parts[3].trim() : "";
                    switch (tipoBotao) {
                        case "reply":
                            // O id devolvido no clique e' o que o gatilho compara: sem id
                            // a API usa o proprio titulo, e assim o casamento continua.
                            String id = sexta.isEmpty() ? title : sexta;
                            if (!ids.add(id)) throw new IllegalArgumentException("Dois botões de resposta com o mesmo identificador");
                            break;
                        case "cta_url":
                            if (!valor.matches("(?i)^(https?://)\\S{3,}$")) throw new IllegalArgumentException("O botão de link precisa de um endereço http(s)");
                            break;
                        case "cta_call":
                            if (!valor.matches("[0-9]{5,20}")) throw new IllegalArgumentException("O botão de telefone precisa do número só com dígitos");
                            break;
                        case "copy":
                            if (valor.isEmpty() || valor.length() > 200) throw new IllegalArgumentException("O botão de copiar precisa do código (até 200 caracteres)");
                            break;
                        default:
                            throw new IllegalArgumentException("Tipo de botão inválido: " + tipoBotao);
                    }
                }
            } else if (type == TipoAcao.LISTA_INTERATIVA) {
                // Lista interativa: `conteudo` e' a mensagem, a primeira opcao e' o
                // rotulo do botao que abre a lista e as demais sao as linhas no
                // formato "titulo|descricao|row_id" (descricao e id opcionais).
                // Os limites abaixo sao os mesmos que a API aplica em /send/list.
                if (content.trim().isEmpty() || content.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto da mensagem da lista");
                int linhasReais = 0;
                java.util.Set<String> idsRow = new java.util.HashSet<>();
                for (int i = 0; i < options.size(); i++) {
                    String o = options.get(i);
                    String[] parts = o == null ? new String[0] : o.split("\\|", -1);
                    if (i == 0) {
                        // Opcao 0: [rotulo do botao, "1" quando pagina, rotulo da paginacao].
                        String label = parts.length > 0 ? parts[0].trim() : "";
                        if (label.isEmpty() || label.length() > MAX_TITULO_BOTAO)
                            throw new IllegalArgumentException("O botão da lista deve ter de 1 a 20 caracteres");
                        continue;
                    }
                    String title = parts.length > 0 ? parts[0].trim() : "";
                    String descricao = parts.length > 1 ? parts[1].trim() : "";
                    String id = parts.length > 2 ? parts[2].trim() : "";
                    if (title.isEmpty() || title.length() > MAX_TITULO_LINHA)
                        throw new IllegalArgumentException("O título da linha deve ter de 1 a 24 caracteres");
                    if (descricao.length() > MAX_DESCRICAO_LINHA)
                        throw new IllegalArgumentException("A descrição da linha vai até 72 caracteres");
                    if (id.isEmpty()) id = title;
                    if (id.length() > 200 || !idsRow.add(id))
                        throw new IllegalArgumentException("Duas linhas da lista com o mesmo identificador");
                    linhasReais++;
                }
                if (linhasReais < 1) throw new IllegalArgumentException("A lista precisa de ao menos uma linha");
                if (linhasReais > MAX_LINHAS_LISTA && !paginaLista(options))
                    throw new IllegalArgumentException("Acima de 30 linhas ative a paginação");
                // ListMessage so' tem titulo, mensagem, rodape, botao e secoes.
                if (!buttonsImage.isEmpty())
                    throw new IllegalArgumentException("A lista não tem imagem de cabeçalho");
            } else if (type == TipoAcao.PIX_CARD) {
                // Cartao Pix: `conteudo` e' a chave Pix (o codigo do botao copiar) e
                // a imagem do cabecalho e' obrigatoria.
                if (content.trim().isEmpty() || content.length() > 200)
                    throw new IllegalArgumentException("Informe a chave Pix (até 200 caracteres)");
                if (buttonsImage.isEmpty())
                    throw new IllegalArgumentException("O cartão Pix precisa de uma imagem");
                if (!options.isEmpty()) throw new IllegalArgumentException("O cartão Pix não usa linhas");
            } else if (type == TipoAcao.ENCERRAR_CHAMADA) {
                // "Encerrar chamada" nao ENVIA mensagem: `conteudo` carrega o identificador da
                // chamada que chegou no evento. E' o mesmo caminho de MARCAR_LIDA -- o construtor
                // com [respostaId] e' reservado a citacao e recusaria esta tarefa.
                if (!content.isEmpty() && !content.matches("[0-9A-Za-z._-]{1,200}"))
                    throw new IllegalArgumentException("Identificador da chamada inválido");
                if (!options.isEmpty()) throw new IllegalArgumentException("Encerrar chamada não usa linhas");
            } else if (type == TipoAcao.CHAMADA) {
                // "Realizar chamada": `conteudo` e o token do arquivo escolhido (a
                // legenda nao existe, a API nao aceita texto na chamada) e o resto vai
                // nos campos proprios. Sem arquivo e sem URL, a chamada so toca.
                if (!content.isEmpty() && !content.matches("[a-f0-9]{32}"))
                    throw new IllegalArgumentException("Escolha um arquivo de áudio ou deixe a chamada sem áudio");
                if (!options.isEmpty()) throw new IllegalArgumentException("A chamada não usa linhas");
                if (!target.isEmpty()) throw new IllegalArgumentException("A chamada usa os destinatários da tela");
            } else if (type == TipoAcao.MENCAO_FANTASMA) {
                // Mencao fantasma: a mensagem e' o `conteudo` e os alvos vao em
                // `mentions`. Sem lista, "@everyone" marca todos do grupo.
                if (content.trim().isEmpty() || content.length() > 4096)
                    throw new IllegalArgumentException("Escreva a mensagem da menção");
                if (mencoes.isEmpty()) throw new IllegalArgumentException("Escolha quem será mencionado (ou @everyone)");
                // Os alvos vao em `mentions`; nenhuma linha de menu.
                if (!options.isEmpty()) throw new IllegalArgumentException("A menção não usa linhas");
            } else if (type == TipoAcao.CARROSSEL) {
                // Carrossel: `conteudo` e' o corpo do cartao e carrosselImagens tem os
                // caminhos separados por virgula (2 a 10, como a API exige).
                if (content.trim().isEmpty() || content.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto do carrossel");
                java.util.List<String> paths = new java.util.ArrayList<>();
                for (String c : carrosselImagens.split(",")) if (!c.trim().isEmpty()) paths.add(c.trim());
                if (paths.size() < 2 || paths.size() > MAX_IMAGENS_CARROSSEL)
                    throw new IllegalArgumentException("O carrossel precisa de 2 a 10 imagens");
                // Tres origens: token da galeria do app (32 hex), caminho absoluto do
                // celular que a API consegue abrir, ou URL. Nao misturar os tipos: o
                // envio da galeria sobe TODAS em multipart.
                int daGaleria = 0;
                for (String c : paths) {
                    if (c.matches("[a-f0-9]{32}")) { daGaleria++; continue; }
                    // A API do carrossel NAO baixa link: `image_paths` tem de ser um
                    // caminho absoluto do celular (PNG ou JPEG). Quem escolhe da galeria
                    // do app sobe os arquivos em multipart.
                    String bottom = c.toLowerCase(java.util.Locale.ROOT);
                    boolean path = c.startsWith("/") && (bottom.endsWith(".png") || bottom.endsWith(".jpg") || bottom.endsWith(".jpeg"));
                    if (!path)
                        throw new IllegalArgumentException("As imagens do carrossel precisam ser PNG ou JPEG da galeria ou um caminho do celular");
                }
                if (daGaleria > 0 && daGaleria != paths.size())
                    throw new IllegalArgumentException("Escolha todas as imagens da galeria ou todas por caminho do celular");
                if (!carrosselTitulos.isEmpty() && carrosselTitulos.size() != paths.size())
                    throw new IllegalArgumentException("Um título para cada imagem do carrossel");
                // Sem título, a API usa o nome do arquivo; o token da galeria nao tem nome.
                if (daGaleria == paths.size() && carrosselTitulos.isEmpty())
                    throw new IllegalArgumentException("Informe o título de cada imagem do carrossel");
                for (String t : carrosselTitulos) if (t!=null && t.length()>60) throw new IllegalArgumentException("Título do cartão longo demais");
                if (!options.isEmpty()) throw new IllegalArgumentException("O carrossel não usa linhas");
                if (!buttonsImage.isEmpty()) throw new IllegalArgumentException("O carrossel não usa imagem de cabeçalho");
            } else if (type == TipoAcao.FLASH) {
                // Flash de teste: nao envia nada. `conteudo` guarda os segundos que o
                // cartao fica na tela (vazio usa o padrao) e os campos de tela ficam
                // em `alvos` como "chave=valor" -- a mesma lista que a leitura de
                // contatos/grupos ja' transporta.
                if (!content.isEmpty()) {
                    String segundos = content.trim();
                    if (!segundos.matches("[0-9]{1,3}") || Integer.parseInt(segundos) < 1 || Integer.parseInt(segundos) > 300)
                        throw new IllegalArgumentException("O Flash fica de 1 a 300 segundos");
                }
                if (taskText != null) throw new IllegalArgumentException("O Flash não envia mensagem");
                if (!options.isEmpty()) throw new IllegalArgumentException("O Flash não usa linhas");
                for (String a : target)
                    if (a == null || !a.matches("(cor|text|background)=#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException("Aparência do Flash inválida");
            } else if (type == TipoAcao.GRUPO_SAIR) {
                // Pode haver varios grupos numa tarefa; o conteudo nao guarda nada.
                if (!content.isEmpty()) throw new IllegalArgumentException("Eliminar grupos sem texto");
                for (String entry : target) requireGrupo(entry);
                if (options.size() > 1) throw new IllegalArgumentException("Opções demais para eliminar grupos");
            } else if (content.trim().isEmpty()) throw new IllegalArgumentException("Conteúdo vazio");
            this.options = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(options)));
            // BOTOES_INTERATIVOS ja validou cada opcao no ramo acima.
            if (type == TipoAcao.ENQUETE && (this.options.size() < 2 || this.options.stream().anyMatch(x -> x == null || x.trim().isEmpty())))
                throw new IllegalArgumentException("Enquete precisa de pelo menos duas opções");
            if (type == TipoAcao.LINK && !this.content.matches("(?i)^(https?://|www\\.)\\S{3,}$"))
                throw new IllegalArgumentException("Link inválido");
            // 031: save_to_download e a unica opcao; as demais consultas nao tem opcao nenhuma.
            if (type == TipoAcao.OBTER_AVATAR && !this.options.stream().allMatch(o -> o.equals("SALVAR") || o.equals("LID")))
                throw new IllegalArgumentException("Opção do avatar inválida");
            if ((type == TipoAcao.ADICIONAR_AVATAR_AGENDA || type == TipoAcao.REMOVER_AVATAR_AGENDA) && !this.options.isEmpty())
                throw new IllegalArgumentException("Opções inesperadas");
            // GERENCIAR_PERFIL guarda um item por perfil-alvo em `opcoes`, cada um com o modo
            // do proprio na frente ("DESATIVAR:vip") -- e' o desenho do Tasker, que o pedido de
            // 14/12 copiou: um perfil pode ligar enquanto outro desliga. Sem prefixo vale
            // `conteudo`, o modo unico que a versao 1.1.107 gravava, entao rascunho velho
            // continua executando igual. Acrescentar um campo Tarefa* novo exigiria tocar
            // dezenas de chamadas do construtor de Acao, que tem vinte parametros posicionais.
            if (type == TipoAcao.GERENCIAR_PERFIL) {
                if (!ehModoPerfil(this.content))
                    throw new IllegalArgumentException("Modo do perfil inválido.");
                if (this.options.isEmpty() || this.options.size() > MAX_PERFIS)
                    throw new IllegalArgumentException("Escolha de um a vinte perfis.");
                java.util.Set<String> vistos = new java.util.HashSet<>();
                for (String entry : this.options) {
                    int sep = entry.indexOf(':');
                    if (sep >= 0 && !ehModoPerfil(entry.substring(0, sep)))
                        throw new IllegalArgumentException("Modo do perfil inválido.");
                    String perfil = perfilDoAlvo(entry);
                    if (!perfil.matches("[0-9A-Za-z_.-]{1,80}") || !vistos.add(perfil))
                        throw new IllegalArgumentException("Identificador de perfil inválido.");
                }
                if (this.image != null || this.taskText != null || this.tarefaLocalizacao != null)
                    throw new IllegalArgumentException("Gerenciar perfil não usa mídia nem mensagem.");
            }
            // Sair do grupo: a unica opcao e apagar o historico local (vai no corpo da API).
            if ((type == TipoAcao.GRUPO_IMAGEM || type == TipoAcao.GRUPO_NOME || type == TipoAcao.GRUPO_ANUNCIO) && !this.options.isEmpty())
                throw new IllegalArgumentException("Opções inesperadas");
            if (type == TipoAcao.GRUPO_SAIR && !this.options.stream().allMatch(o -> o.equals("APAGAR_HISTORICO")))
                throw new IllegalArgumentException("Opção de eliminar grupo inválida");
            // CRIAR_GRUPO usa a opcao ADMIN; GERENCIAR_ADMIN nao tem opcao nenhuma.
            if (type == TipoAcao.CRIAR_GRUPO && !this.options.stream().allMatch(o -> o.startsWith("ADMIN:")))
                throw new IllegalArgumentException("Opção do grupo inválida");
            if (type == TipoAcao.GERENCIAR_ADMIN && !this.options.isEmpty())
                throw new IllegalArgumentException("Opção de administrador inválida");
            this.closingMinutes = closingMinutes;
            // O prazo de votacao existe somente na enquete: no minimo 1 minuto e no maximo 1 ano.
            if (closingMinutes < 0 || closingMinutes > MAX_ENCERRAMENTO_MINUTOS) throw new IllegalArgumentException("Prazo da enquete inválido");
            if (closingMinutes > 0 && type != TipoAcao.ENQUETE) throw new IllegalArgumentException("Prazo só existe em enquete");
        }
    }
    public static final class Imagem {
        public final String legenda;
        public final boolean visualizacaoUnica, comprimir;
        public Imagem(String legenda, boolean visualizacaoUnica, boolean comprimir) {
            this.legenda=Objects.requireNonNull(legenda);
            if (legenda.length()>5000) throw new IllegalArgumentException("Legenda muito longa");
            this.visualizacaoUnica=visualizacaoUnica; this.comprimir=comprimir;
        }
    }
    public static final class Opcao {
        public final String resposta, target, descricao;
        /**
         * Grupo de respostas (a "regra" do card) a que esta opcao pertence. Vazio = opcao sem
         * grupo, o caso de todo perfil salvo antes de 10/12 e de quem usa uma lista so'.
         * Cada grupo vira um menu separado na hora de responder: era ai' que o card com mais de
         * uma regra virava uma lista unica misturada (pedido 10/12, 20:30).
         */
        public final String regra;
        public Opcao(String resposta, String target) { this(resposta, target, "", ""); }
        public Opcao(String resposta, String target, String descricao) { this(resposta, target, descricao, ""); }
        public Opcao(String resposta, String target, String descricao, String regra) {
            this.resposta = Objects.requireNonNull(resposta).trim();
            this.target = Objects.requireNonNull(target); this.descricao = Objects.requireNonNull(descricao).trim();
            this.regra = Objects.requireNonNull(regra).trim();
            if (this.resposta.isEmpty() || target.isEmpty()) throw new IllegalArgumentException("Opção inválida");
        }
    }
    /** Uma condição de disparo escolhida no catálogo. Formatos vazios aceitam qualquer formato do tipo. */
    public static final class Gatilho {
        public final TipoEvento type;
        public final Comparacao comparison;
        public final String text;
        public final List<String> formatos;
        /**
         * Cartao do carrossel (1 a 10) que aciona o gatilho; 0 vale para qualquer
         * cartao. So' o gatilho CARROSSEL usa este campo: todos os cartoes levam o
         * MESMO rotulo de botao, entao o numero do cartao e' o que distingue um
         * clique do outro.
         */
        public final int cartao;
        /**
         * Filtros da resposta de enquete (todos opcionais, so' no gatilho
         * RESPONDIDA_ENQUETE). A API entrega no voto a pergunta, o titulo e as
         * opcoes da enquete; vazio quer dizer "qualquer".
         */
        public final String enquetePergunta, pollTitle;
        public final List<String> pollOptions;
        /**
         * Filtros do gatilho de chamada: o tipo ("audio", "video" ou vazio = qualquer)
         * e os numeros que acionam (lista vazia = qualquer pessoa).
         *
         * "Quem pode ligar" nao e' filtro do gatilho: e' a lista de conversas do topo do
         * perfil (FiltroOrigens.permiteChamada), a mesma que vale para os outros gatilhos.
         */
        public final String callType;
        /**
         * Filtros do gatilho de notificacao (so' NOTIFICACAO): o pacote do aplicativo
         * ("com.whatsapp"), o campo onde a pessoa quer procurar ("TITULO", "TEXTO" ou
         * "AMBOS") e se vale s6 o que e' novo (o Tasker chama de "Novos somente").
         *
         * Fora deste gatilho os tres sao zerados, como o filtro de audio da chamada: a
         * tela pode guardar o que estava marcado antes de trocar de tipo.
         */
        public final String notificacaoApp, notificationField;
        public final boolean notificacaoNovos;
        /**
         * Ignora o resumo de grupo: a linha que o proprio Android monta juntando os avisos
         * de um chat ("Divulgação 02", "7 novas mensagens"). Nao e' mensagem de ninguem --
         * e' a soma delas -- e muda de texto a cada mensagem nova, entao passa no filtro de
         * "so' notificacoes novas" e acionava o perfil uma segunda vez por conversa.
         */
        public final boolean notificationNoGroup;
        public Gatilho(TipoEvento type, Comparacao comparison, String text, List<String> formatos) {
            this(type, comparison, text, formatos, 0);
        }
        public Gatilho(TipoEvento type, Comparacao comparison, String text, List<String> formatos, int cartao) {
            this(type, comparison, text, formatos, cartao, "", "", List.of());
        }
        public Gatilho(TipoEvento type, Comparacao comparison, String text, List<String> formatos, int cartao,
                       String enquetePergunta, String pollTitle, List<String> pollOptions) {
            this(type, comparison, text, formatos, cartao, enquetePergunta, pollTitle, pollOptions, "");
        }
        public Gatilho(TipoEvento type, Comparacao comparison, String text, List<String> formatos, int cartao,
                       String enquetePergunta, String pollTitle, List<String> pollOptions,
                       String callType) {
            this(type, comparison, text, formatos, cartao, enquetePergunta, pollTitle, pollOptions,
                 callType, "", "AMBOS", true, false);
        }
        /** Construtor completo: alem do audio/video da chamada, os filtros da notificacao. */
        public Gatilho(TipoEvento type, Comparacao comparison, String text, List<String> formatos, int cartao,
                       String enquetePergunta, String pollTitle, List<String> pollOptions,
                       String callType, String notificacaoApp, String notificationField,
                       boolean notificacaoNovos, boolean notificationNoGroup) {
            this.type = Objects.requireNonNull(type);
            this.comparison = Objects.requireNonNull(comparison);
            this.text = Objects.requireNonNull(text).trim();
            List<String> fs = new ArrayList<>();
            for (String f : Objects.requireNonNull(formatos)) {
                String c = canonico(Objects.requireNonNull(f));
                if (!c.matches("\\.[a-z0-9]{1,10}")) throw new IllegalArgumentException("Formato inválido");
                if (!fs.contains(c)) fs.add(c);
            }
            if (fs.size() > 10) throw new IllegalArgumentException("Formatos demais");
            this.formatos = Collections.unmodifiableList(fs);
            this.cartao = cartao;
            this.enquetePergunta = enquetePergunta == null ? "" : enquetePergunta.trim();
            this.pollTitle = pollTitle == null ? "" : pollTitle.trim();
            List<String> opcoesEnq = new ArrayList<>();
            if (pollOptions != null) for (String o : pollOptions) {
                if (o == null) continue;
                String t = o.trim();
                if (!t.isEmpty() && !opcoesEnq.contains(t)) opcoesEnq.add(t);
            }
            if (opcoesEnq.size() > 12) throw new IllegalArgumentException("Respostas demais");
            this.pollOptions = Collections.unmodifiableList(opcoesEnq);
            // Filtros da chamada: tipo e numeros. Fora dos tres gatilhos de chamada os
            // campos sao zerados (mesma regra dos filtros de enquete), assim o editor
            // pode guardar o que a tela tinha marcado antes de trocar de gatilho.
            boolean deChamada = type == TipoEvento.CHAMADA || type == TipoEvento.CHAMADA_RECUSADA
                || type == TipoEvento.CHAMADA_ENCERRADA;
            String tipoChamada = callType == null ? "" : callType.trim().toLowerCase(Locale.ROOT);
            if (tipoChamada.equals("vídeo")) tipoChamada = "video";
            if (!tipoChamada.isEmpty() && !tipoChamada.equals("audio") && !tipoChamada.equals("video"))
                throw new IllegalArgumentException("Tipo de chamada inválido");
            this.callType = deChamada ? tipoChamada : "";
            // Notificacao: pacote, campo e "novos somente". Zerados fora do gatilho.
            boolean deNotificacao = type == TipoEvento.NOTIFICACAO;
            String appNot = notificacaoApp == null ? "" : notificacaoApp.trim();
            if (!appNot.isEmpty() && !appNot.matches("[A-Za-z0-9._+-]{1,200}"))
                throw new IllegalArgumentException("Aplicativo da notificação inválido");
            String campoNot = notificationField == null || notificationField.trim().isEmpty()
                ? "AMBOS" : notificationField.trim().toUpperCase(Locale.ROOT);
            if (!campoNot.equals("TITULO") && !campoNot.equals("TEXTO") && !campoNot.equals("AMBOS"))
                throw new IllegalArgumentException("Campo da notificação inválido");
            this.notificacaoApp = deNotificacao ? appNot : "";
            this.notificationField = deNotificacao ? campoNot : "AMBOS";
            this.notificacaoNovos = !deNotificacao || notificacaoNovos;
            // Fora do gatilho de notificacao o valor neutro e' o da casa: nao ignorar
            // nada. (notificacaoNovos fica true por contrato antigo, testado em
            // TesteNotificacaoMotor -- aqui o campo nunca e' consultado de todo.)
            this.notificationNoGroup = deNotificacao && notificationNoGroup;
            if (type != TipoEvento.CARROSSEL && cartao != 0) throw new IllegalArgumentException("Cartão fora do carrossel");
            switch (type) {
                case TEXTO:
                    if (this.text.isEmpty() || this.text.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Texto não usa formatos");
                    break;
                case IMAGEM:
                    if (!this.text.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_IMAGEM.containsAll(fs)) throw new IllegalArgumentException("Formato de imagem desconhecido");
                    break;
                case AUDIO:
                    if (!this.text.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_AUDIO.containsAll(fs)) throw new IllegalArgumentException("Formato de áudio desconhecido");
                    break;
                case VIDEO:
                    if (!this.text.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_VIDEO.containsAll(fs)) throw new IllegalArgumentException("Formato de vídeo desconhecido");
                    break;
                case DOCUMENTO:
                    if (!this.text.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case NOTIFICACAO:
                    // Filtro de texto opcional (vazio = qualquer notificacao do app), com o
                    // mesmo teto de 1000 do gatilho de texto. Formato de midia nao faz sentido aqui.
                    if (this.text.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Notificação não usa formatos");
                    break;
                case MIDIA:
                    if (!this.text.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case LINK:
                    if (this.text.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Link não usa formatos");
                    if (this.comparison != Comparacao.IGUAL || !this.text.isEmpty()) {
                        if (this.text.isEmpty()) throw new IllegalArgumentException("Texto do gatilho inválido");
                    }
                    break;
                case BOTAO:
                    // Texto opcional (vazio = qualquer botão), no maximo 20 como o
                    // titulo que a API aceita.
                    if (this.text.length() > 20) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Botão não usa formatos");
                    break;
                case CARROSSEL:
                    // Numero do cartao (0 = qualquer) e texto opcional do botao,
                    // com o mesmo limite de 20 do titulo que a API aceita.
                    if (this.text.length() > MAX_TITULO_BOTAO) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Carrossel não usa formatos");
                    if (this.cartao < 0 || this.cartao > MAX_IMAGENS_CARROSSEL) throw new IllegalArgumentException("Cartão do carrossel inválido");
                    break;
                case RESPONDIDA_ENQUETE:
                    // Pergunta/titulo/respostas sao opcionais e so' este gatilho os usa.
                    if (!this.text.isEmpty() || !fs.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (this.enquetePergunta.length() > 300 || this.pollTitle.length() > 100) throw new IllegalArgumentException("Enquete do gatilho inválida");
                    break;
                case CHAMADA: case CHAMADA_RECUSADA:
                    // Chamada recebida: tipo (audio/video) e lista de numeros, ambos
                    // opcionais -- vazio aceita qualquer chamada de qualquer pessoa.
                    if (!this.text.isEmpty() || !fs.isEmpty() || !this.pollOptions.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.pollTitle.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case CHAMADA_ENCERRADA:
                    // O call.terminate nao entrega CallType: filtrar por audio ou video
                    // aqui nunca casaria. Melhor recusar o perfil agora do que guardar um
                    // gatilho mudo (o filtro de numeros continua valido).
                    if (!this.text.isEmpty() || !fs.isEmpty() || !this.pollOptions.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.pollTitle.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!this.callType.isEmpty()) throw new IllegalArgumentException("Chamada encerrada não filtra por tipo");
                    break;
                case QUALQUER: case BOAS_VINDAS: case FIGURINHA: case ENQUETE: case RESPONDIDA_STATUS:
                case LOCALIZACAO: case APAGADA:
                    if (!this.text.isEmpty() || !fs.isEmpty() || !this.pollOptions.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.pollTitle.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                default: throw new IllegalArgumentException("Gatilho não suportado");
            }
        }
    }
    public static final class Etapa {
        public final String id;
        /** Nome que a pessoa da' ao card ("MENU DE SERVICO"); e' o titulo do menu enviado. */
        public final String nameText;
        public final List<Acao> actions;
        public final List<Opcao> options;
        public final boolean showMenu;
        public final int posicaoMenu;
        public Etapa(String id, List<Acao> actions, List<Opcao> options) { this(id, actions, options, false); }
        public Etapa(String id, List<Acao> actions, List<Opcao> options, boolean showMenu) { this(id,actions,options,showMenu,actions.size(),""); }
        public Etapa(String id, List<Acao> actions, List<Opcao> options, boolean showMenu, int posicaoMenu) {
            this(id, actions, options, showMenu, posicaoMenu, "");
        }
        /** Ordem do menu: 0 = antes das tarefas, acoes.size() = depois delas. */
        public Etapa(String id, List<Acao> actions, List<Opcao> options, boolean showMenu, int posicaoMenu, String nameText) {
            if (posicaoMenu<0 || posicaoMenu>actions.size()) throw new IllegalArgumentException("Ordem de menu inválida");
            this.posicaoMenu=posicaoMenu;
            this.id = Objects.requireNonNull(id); this.showMenu=showMenu;
            if (id.trim().isEmpty()) throw new IllegalArgumentException("Etapa sem ID");
            this.actions = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(actions)));
            this.options = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(options)));
            this.nameText = Objects.requireNonNull(nameText).trim();
            // A resposta unica e' DENTRO do grupo: cada grupo e' um menu, entao "1" no menu 1 e
            // "1" no menu 2 sao coisas diferentes. No card inteiro era isso que impedia duas
            // regras de terem a mesma opcao -- e empurrava tudo para uma lista so'.
            Set<String> vistos = new HashSet<>();
            for (Opcao o : this.options) if (!vistos.add(o.regra + "\u0000" + normalizar(o.resposta))) throw new IllegalArgumentException("Opções duplicadas em um mesmo menu");
        }
        /** Os grupos de resposta do card, na ordem em que aparecem pela primeira vez. */
        public List<List<Opcao>> groups() {
            Map<String, List<Opcao>> porRegra = new LinkedHashMap<>();
            for (Opcao o : options) porRegra.computeIfAbsent(o.regra, k -> new ArrayList<>()).add(o);
            List<List<Opcao>> saida = new ArrayList<>();
            for (List<Opcao> g : porRegra.values()) saida.add(Collections.unmodifiableList(g));
            return Collections.unmodifiableList(saida);
        }
        /** As mensagens de menu que este card manda: uma por grupo, com o nome na frente. */
        public List<String> textosMenu() { return textosMenu(nameText, groups()); }
        /**
         * O texto de cada menu. Sem nome de card e com um grupo so' sai exatamente a lista de
         * sempre (cada linha "resposta — descricao"), para nenhum perfil antigo
         * mudar de resposta.
         */
        public static List<String> textosMenu(String nameText, List<List<Opcao>> groups) {
            List<String> saida = new ArrayList<>();
            boolean varios = groups.size() > 1;
            for (int i = 0; i < groups.size(); i++) {
                StringBuilder b = new StringBuilder();
                String title = nameText.trim();
                if (!title.isEmpty()) b.append('*').append(title).append(varios ? " · " + (i + 1) + "*" : "*").append('\n');
                List<Opcao> g = groups.get(i);
                for (int k = 0; k < g.size(); k++) {
                    Opcao o = g.get(k);
                    if (k > 0) b.append('\n');
                    b.append(o.resposta);
                    if (!o.descricao.isEmpty()) b.append(" — ").append(o.descricao);
                }
                saida.add(b.toString());
            }
            return Collections.unmodifiableList(saida);
        }
        /** Localizacao ocupa o menu: nao ha resposta textual que escolha um ramo. */
        public boolean temLocalizacao() { for (Acao a : actions) if (a.type == TipoAcao.LOCALIZACAO) return true; return false; }
    }
    public static final class Fluxo {
        public final String id, account, gatilho, inicio;
        public final boolean active, incluirProprias, repetirGatilho;
        public final Origem origem;
        public final TipoEvento tipoGatilho;
        public final Comparacao comparison;
        public final List<Gatilho> gatilhos;
        public final Operador operador;
        public final Map<String, Etapa> etapas;
        public Fluxo(String id, String account, boolean active, Origem origem, TipoEvento tipoGatilho,
                     Comparacao comparison, String gatilho, String inicio, List<Etapa> etapas) {
            this(id,account,active,origem,tipoGatilho,comparison,gatilho,inicio,etapas,false,false);
        }
        public Fluxo(String id, String account, boolean active, Origem origem, TipoEvento tipoGatilho,
                     Comparacao comparison, String gatilho, String inicio, List<Etapa> etapas, boolean incluirProprias, boolean repetirGatilho) {
            this(id,account,active,origem,tipoGatilho,comparison,gatilho,inicio,etapas,incluirProprias,repetirGatilho,List.of(),Operador.OU);
        }
        /** Perfil com gatilhos do catálogo, combinados por E/OU. Agendamento continua no modo legado. */
        public Fluxo(String id, String account, boolean active, Origem origem, String inicio, List<Etapa> etapas,
                     List<Gatilho> gatilhos, Operador operador, boolean incluirProprias, boolean repetirGatilho) {
            this(id,account,active,origem,TipoEvento.QUALQUER,Comparacao.IGUAL,"",inicio,etapas,incluirProprias,repetirGatilho,gatilhos,operador);
        }
        private Fluxo(String id, String account, boolean active, Origem origem, TipoEvento tipoGatilho,
                      Comparacao comparison, String gatilho, String inicio, List<Etapa> etapas, boolean incluirProprias, boolean repetirGatilho,
                      List<Gatilho> gatilhos, Operador operador) {
            this.incluirProprias=incluirProprias; this.repetirGatilho=repetirGatilho;
            this.gatilhos = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(gatilhos)));
            this.operador = Objects.requireNonNull(operador);
            if (!this.gatilhos.isEmpty() && (this.gatilhos.size() > 8 || tipoGatilho != TipoEvento.QUALQUER)) throw new IllegalArgumentException("Gatilhos inválidos");
            this.id = Objects.requireNonNull(id); this.account = Objects.requireNonNull(account);
            this.active = active; this.origem = Objects.requireNonNull(origem); this.tipoGatilho = Objects.requireNonNull(tipoGatilho);
            this.comparison = Objects.requireNonNull(comparison); this.gatilho = Objects.requireNonNull(gatilho).trim();
            this.inicio = Objects.requireNonNull(inicio);
            if (id.trim().isEmpty() || account.trim().isEmpty() || inicio.trim().isEmpty()) throw new IllegalArgumentException("Identificação incompleta");
            if ((tipoGatilho == TipoEvento.QUALQUER || tipoGatilho == TipoEvento.BOAS_VINDAS) && !this.gatilho.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
            if (tipoGatilho == TipoEvento.TEXTO && this.gatilho.isEmpty()) throw new IllegalArgumentException("Gatilho vazio");
            if ((tipoGatilho == TipoEvento.BOTAO || tipoGatilho == TipoEvento.CARROSSEL) && this.gatilho.length() > 20) throw new IllegalArgumentException("Texto do gatilho inválido");
            // (Os filtros opcionais da resposta de enquete vivem no Gatilho; o fluxo
            // de gatilho unico continua exigindo o texto vazio.)
            // Resposta de enquete: o campo de texto guarda os filtros opcionais no
            // formato "pergunta|titulo|resposta1;resposta2" (vazio = qualquer voto).
            if (tipoGatilho == TipoEvento.RESPONDIDA_ENQUETE && this.gatilho.length() > 600) throw new IllegalArgumentException("Gatilho inesperado");
            // Chamada: os filtros vivem no Gatilho (tipo e numeros); o texto do fluxo
            // de gatilho unico nao tem o que comparar, entao continua vazio.
            if ((tipoGatilho == TipoEvento.CHAMADA || tipoGatilho == TipoEvento.CHAMADA_RECUSADA
                 || tipoGatilho == TipoEvento.CHAMADA_ENCERRADA) && !this.gatilho.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
            Map<String, Etapa> mapa = new LinkedHashMap<>();
            for (Etapa step : etapas) if (mapa.put(step.id, step) != null) throw new IllegalArgumentException("Etapa repetida");
            if (!mapa.containsKey(inicio)) throw new IllegalArgumentException("Etapa inicial ausente");
            for (Etapa e : mapa.values()) for (Opcao o : e.options) if (!mapa.containsKey(o.target)) throw new IllegalArgumentException("Destino inexistente");
            this.etapas = Collections.unmodifiableMap(mapa);
        }
        public boolean ehMulti() { return !gatilhos.isEmpty(); }
        public boolean temBoasVindas() {
            if (!gatilhos.isEmpty()) return gatilhos.stream().anyMatch(g -> g.type == TipoEvento.BOAS_VINDAS);
            return tipoGatilho == TipoEvento.BOAS_VINDAS;
        }
    }
    public static final class Evento {
        public final String account, conversa, remetente, id, text, enqueteOriginal, extensao;
        public final Origem origem;
        public final TipoEvento type;
        public final boolean enviadoPorMim, extensaoConfiavel;
        /** Coordenadas quando o evento e uma localizacao; NaN nos demais tipos. */
        public final double latitude, longitude;
        /** Identificador da mensagem apagada quando o evento e APAGADA. */
        public final String mensagemApagada;
        /** Identificador do status respondido quando o evento e RESPONDIDA_STATUS. */
        public final String statusRespondido;
        public final long instante;
        public final List<String> escolhasEnquete;
        /**
         * Pergunta, titulo e opcoes da enquete votada; so' a API os entrega.
         *
         * Nao sao `final` porque o construtor do voto completa os tres depois de
         * chamar o construtor base (o Java nao deixa atribuir final duas vezes).
         */
        public String enquetePergunta = "", pollTitle = "";
        public List<String> pollOptions = List.of();
        /**
         * Dados da chamada (so' nos eventos CHAMADA e CHAMADA_ENCERRADA).
         *
         * `callType` vale "audio" ou "video" no call.offer e vazio no call.terminate
         * (a API nao informa o tipo quando a chamada acaba); `chamadaRecusada` e' o
         * AutoRejected do auto-atendimento; `chamadaMotivo` e' o ShutdownCauser que a API
         * manda no call.terminate ("MySelf", "SenderHungUp", "busy"...). O `id` do evento
         * e' o CallID e o `remetente`, quem ligou -- no call.terminate a API nao repete o
         * From: quem ligou vai em TerminatedBy, e' dai que o interpretador lê.
         */
        public String callType = "", chamadaMotivo = "";
        public boolean chamadaRecusada = false;
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,System.currentTimeMillis());
        }
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,instante,"",false);
        }
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,instante,extensao,extensaoConfiavel,Double.NaN,Double.NaN,"");
        }
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,instante,extensao,extensaoConfiavel,latitude,longitude,mensagemApagada,"");
        }
        /** Construtor completo: soma a pergunta/titulo/opcoes da enquete votada. */
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada,
                      String statusRespondido, String enquetePergunta, String pollTitle, List<String> pollOptions) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,instante,
                 extensao,extensaoConfiavel,latitude,longitude,mensagemApagada,statusRespondido);
            // Campos finais: preenchidos aqui, uma unica vez, apenas para o voto.
            this.enquetePergunta=enquetePergunta==null ? "" : enquetePergunta;
            this.pollTitle=pollTitle==null ? "" : pollTitle;
            this.pollOptions=Collections.unmodifiableList(new ArrayList<>(pollOptions==null ? List.of() : pollOptions));
        }
        /** Construtor do evento de chamada: tipo, recusa automatica e motivo do fim. */
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String statusRespondido, String callType, boolean chamadaRecusada, String chamadaMotivo) {
            this(account,conversa,remetente,id,origem,type,enviadoPorMim,text,escolhasEnquete,enqueteOriginal,instante,
                 "",false,Double.NaN,Double.NaN,"",statusRespondido);
            this.callType=callType==null ? "" : callType;
            this.chamadaRecusada=chamadaRecusada;
            this.chamadaMotivo=chamadaMotivo==null ? "" : chamadaMotivo;
        }
        /** Resposta a status: o identificador do status respondido acompanha o evento. */
        public Evento(String account, String conversa, String remetente, String id, Origem origem, TipoEvento type,
                      boolean enviadoPorMim, String text, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada,
                      String statusRespondido) {
            this.latitude=latitude; this.longitude=longitude; this.mensagemApagada=Objects.requireNonNull(mensagemApagada);
            this.statusRespondido=Objects.requireNonNull(statusRespondido);
            this.instante=instante;
            this.account=Objects.requireNonNull(account); this.conversa=Objects.requireNonNull(conversa);
            this.remetente=Objects.requireNonNull(remetente); this.id=Objects.requireNonNull(id);
            this.origem=Objects.requireNonNull(origem); this.type=Objects.requireNonNull(type);
            this.enviadoPorMim=enviadoPorMim; this.text=Objects.requireNonNull(text);
            this.enqueteOriginal=Objects.requireNonNull(enqueteOriginal);
            this.escolhasEnquete=Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(escolhasEnquete)));
            this.enquetePergunta=""; this.pollTitle=""; this.pollOptions=List.of();
            // (o construtor do voto preenche estes campos logo depois)
            this.extensao=Objects.requireNonNull(extensao); this.extensaoConfiavel=extensaoConfiavel;
        }
    }
    public static final class Decisao {
        public final String step;
        public final List<Acao> actions;
        public final List<Opcao> options;
        public final boolean encerrado, showMenu;
        public final int posicaoMenu;
        public final String nameText;
        private final List<List<Opcao>> groups;
        private Decisao(Etapa e) { step=e.id; actions=e.actions; options=e.options; encerrado=e.options.isEmpty(); showMenu=e.showMenu; posicaoMenu=e.posicaoMenu; nameText=e.nameText; groups=e.groups(); }
        /** Uma mensagem por grupo de resposta do card (10/12, 20:30). */
        public List<String> textosMenu() { return Etapa.textosMenu(nameText, groups); }
    }
    private static String normalizar(String s) { return s.trim().toLowerCase(Locale.ROOT); }
    private static boolean compara(String entrada, String target, Comparacao mode) {
        String a=normalizar(entrada), b=normalizar(target);
        if (b.isEmpty()) return false;
        switch (mode) { case IGUAL: return a.equals(b); case CONTEM: return a.contains(b); case INICIA: return a.startsWith(b); default: return false; }
    }
    /** Teto do prazo da enquete: 1 ano, o mesmo limite que a API aceita em end_time. */
    public static final int MAX_ENCERRAMENTO_MINUTOS = 525599;
    /** Limites dos grupos: mesmo teto pratico do WhatsApp para criacao e promocao. */
    public static final int MAX_PARTICIPANTES_GRUPO = 50;
    public static final int MAX_ADMINS_GRUPO = 50;
    /** Botoes por mensagem interativa: o mesmo limite do WhatsApp e da API. */
    public static final int MAX_BOTOES = 3;
    /** Imagens por carrossel: o mesmo intervalo de /send/carousel (2 a 10). */
    public static final int MAX_IMAGENS_CARROSSEL = 10;
    /** Titulo de botao: a API corta em 20 caracteres, entao a tela recusa antes. */
    public static final int MAX_TITULO_BOTAO = 20;
    /** Linha de lista: titulo (24) e descricao (72) tem o mesmo limite da API. */
    public static final int MAX_TITULO_LINHA = 24;
    public static final int MAX_DESCRICAO_LINHA = 72;
    /** Linhas por lista sem paginacao (o maximo da API em /send/list). */
    public static final int MAX_LINHAS_LISTA = 30;
    /** Linhas por pagina quando a lista e' paginada: uma vaga fica para "Ver mais". */
    public static final int LINHAS_POR_PAGINA = 9;

    /**
     * A opcao 0 da lista guarda o botao: "rotulo", "rotulo|1" (pagina) e
     * "rotulo|1|rotulo da paginacao". Devolve true quando a lista pagina.
     */
    public static boolean paginaLista(java.util.List<String> options) {
        if (options == null || options.isEmpty() || options.get(0) == null) return false;
        String[] parts = options.get(0).split("\\|", -1);
        return parts.length > 1 && "1".equals(parts[1].trim());
    }

    /**
     * Participante de grupo: numero ou LID (nao aceita grupo).
     * O "1" do @lid e tratado como LID; grupo fica de fora de proposito.
     */
    static void requireParticipante(String jid) {
        if (jid == null || !(jid.matches("[0-9]{5,20}(@s\\.whatsapp\\.net|@lid)?") || jid.matches("-[0-9]{1,20}@lid")))
            throw new IllegalArgumentException("Participante inválido: " + jid);
    }

    /** JID de grupo no formato numero-id@g.us. */
    static void requireGrupo(String jid) {
        if (jid == null || !jid.matches("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us"))
            throw new IllegalArgumentException("Grupo inválido: " + jid);
    }
    private static final EnumSet<TipoEvento> MENSAGENS = EnumSet.of(TipoEvento.TEXTO,TipoEvento.IMAGEM,TipoEvento.AUDIO,TipoEvento.VIDEO,TipoEvento.DOCUMENTO,TipoEvento.FIGURINHA,TipoEvento.ENQUETE,TipoEvento.LINK,TipoEvento.LOCALIZACAO);
    /**
     * Um toque em botao casa pelo ID ou pelo texto exibido.
     *
     * A API devolve os dois em InteractiveReply (SelectedID e SelectedText). O ID
     * e o que o envio definiu; o texto e o que a pessoa viu. Comparar pelos dois
     * cobre os clientes que devolvem so um deles. Sem texto no gatilho, qualquer
     * clique aciona.
     */
    /**
     * O voto casa com os filtros opcionais do gatilho de resposta de enquete.
     *
     * A API entrega no evento a pergunta, o titulo e TODAS as opcoes da enquete
     * (PollQuestion/PollOptions) e as respostas escolhidas (PollVotes). Os tres
     * filtros do gatilho sao opcionais: vazio aceita qualquer enquete/resposta.
     * Comparacao sempre "contem", sem diferenciar maiusculas -- o usuario digita
     * um trecho da pergunta e nao precisa repetir o texto inteiro do WhatsApp.
     */
    /**
     * "pergunta|titulo|resposta1;resposta2" -> filtros do gatilho.
     *
     * O editor grava os filtros da resposta de enquete separados; o fluxo de
     * gatilho unico (formato antigo, com um texto so') usa esta mesma regra.
     */
    public static Gatilho gatilhoDeEnquete(TipoEvento type, Comparacao comparison, String text, List<String> formatos) {
        String bruto = text == null ? "" : text.trim();
        if (type != TipoEvento.RESPONDIDA_ENQUETE || bruto.isEmpty()) return new Gatilho(type, comparison, "", formatos);
        String[] parts = bruto.split("\\|", -1);
        String question = parts.length > 0 ? parts[0].trim() : "";
        String title = parts.length > 1 ? parts[1].trim() : "";
        List<String> options = new ArrayList<>();
        if (parts.length > 2) for (String o : parts[2].split(";")) { String t = o.trim(); if (!t.isEmpty()) options.add(t); }
        return new Gatilho(type, comparison, "", formatos, 0, question, title, options);
    }
    public static boolean enqueteCasa(MotorFluxo.Evento evento, MotorFluxo.Gatilho g) {
        if (g==null || g.type!=TipoEvento.RESPONDIDA_ENQUETE) return false;
        if (!g.enquetePergunta.isEmpty() && !compara(evento.enquetePergunta, g.enquetePergunta, Comparacao.CONTEM)) return false;
        if (!g.pollTitle.isEmpty() && !compara(evento.pollTitle, g.pollTitle, Comparacao.CONTEM)) return false;
        if (!g.pollOptions.isEmpty()) {
            for (String choice : evento.escolhasEnquete) {
                for (String aceita : g.pollOptions) {
                    if (compara(choice, aceita, Comparacao.IGUAL) || compara(choice, aceita, Comparacao.CONTEM)) return true;
                }
            }
            return false;
        }
        return true;
    }
    public static boolean botaoCasa(String selecionado, MotorFluxo.Gatilho g) {
        return botaoCasa(selecionado, g, -1);
    }
    /**
     * A chamada casa com os filtros opcionais do gatilho de chamada.
     *
     * Cada gatilho vale para um evento proprio: "Chamada recebida" casa com o
     * call.offer, "Chamada encerrada" com o call.terminate e "Chamada recusada pelo
     * auto-atendimento" com o call.offer que trouxe AutoRejected. O filtro de tipo
     * (audio/video) e' opcional e so' existe onde a API informa o tipo. Quem ligou nao
     * e' filtro daqui: e' a lista de conversas do perfil (FiltroOrigens.permiteChamada).
     */
    public static boolean chamadaCasa(MotorFluxo.Evento evento, MotorFluxo.Gatilho g) {
        if (g==null || evento==null) return false;
        if (g.type==TipoEvento.CHAMADA) { if (evento.type!=TipoEvento.CHAMADA) return false; }
        else if (g.type==TipoEvento.CHAMADA_ENCERRADA) { if (evento.type!=TipoEvento.CHAMADA_ENCERRADA) return false; }
        else if (g.type==TipoEvento.CHAMADA_RECUSADA) { if (evento.type!=TipoEvento.CHAMADA || !evento.chamadaRecusada) return false; }
        else return false;
        return g.callType.isEmpty() || g.callType.equals(evento.callType);
    }
    /**
     * O aviso e' a linha de resumo que o sistema junta, nao uma mensagem de alguem.
     *
     * Perguntar ao Android se a notificacao e' um resumo nao chega perto de bastar. Em ROM
     * que agrupa por conversa -- o Xiaomi da cobranca de 16/12, 18:08 -- todo aviso de chat
     * chega com a marca de grupo, e a chave "Ignorar o resumo do grupo" passava a comer
     * mensagem normal: nenhum perfil acionava, e desligar a chave era o unico jeito de ver
     * o Flash. Entao o resumo e' reconhecido pelo que ele e': uma contagem ("7 novas
     * mensagens", "Novas mensagens: 7", "+99 mais"). Sobra qualquer palavra fora do
     * vocabulario de contagem = alguem escreveu alguma coisa = nao e' resumo.
     *
     * Errar para o lado de nao reconhecer e' o barato: o resumo que escapa aciona o perfil
     * uma vez a mais, enquanto um aviso classificado por engano cala o perfil inteiro.
     */
    public static boolean pareceResumo(boolean marcadoGrupo, String title, String text) {
        if (!marcadoGrupo) return false;
        String target = text == null ? "" : text.trim();
        if (target.isEmpty()) target = title == null ? "" : title.trim();
        return soContagem(target);
    }

    /** As palavras que uma linha de contagem pode ter, em todo idioma que o WCA fala. */
    private static final Set<String> VOCAB_RESUMO = new HashSet<>(Arrays.asList(
        "new", "new", "novos", "novas", "new", "neue", "neues", "nuovo", "nuova", "nuovi", "nuove",
        "nouveau", "nouvelle", "nouvelles", "nouveaux", "новых", "нового", "новые", "nowych", "nowe",
        "mensagem", "mensagens", "message", "messages", "nachricht", "nachrichten", "messaggio", "messaggi",
        "сообщений", "сообщения", "сообщение", "wiadomosci", "wiadomości",
        "notificação", "notificacao", "notificacoes", "notificações", "notification", "notifications",
        "warning", "warnings", "recado", "recados", "alerta", "alertas",
        "conteúdo", "content", "oculto", "oculta", "ocultos", "ocultas", "hidden", "escondido",
        "mais", "more", "menos", "other", "others", "outros", "outras", "otros", "autres", "andere",
        "altre", "другие", "restantes", "pendentes", "lidas", "não", "nao", "unread", "sem",
        "e", "and", "y", "et", "und", "de", "da", "dos", "das", "le", "la"));

    /** So' estas palavras, sem numero nenhum, ainda assim sao o resumo com conteudo escondido. */
    private static final Set<String> VOCAB_OCULTO = new HashSet<>(Arrays.asList(
        "conte\u00fado", "content", "oculto", "oculta", "ocultos", "ocultas", "ocultar",
        "hidden", "escondido", "escondida"));

    /** A linha inteira e' numero e vocabulario de contagem? */
    private static boolean soContagem(String row) {
        if (row.isEmpty()) return true;   // resumo com o conteudo escondido pelo aplicativo
        // StringTokenizer com os sinais escritos por extenso: sem expressao regular, sem
        // escape para o javac recusar. Cada parte ou e' numero, ou tem de estar no vocabulario.
        java.util.StringTokenizer parts = new java.util.StringTokenizer(
                row.toLowerCase(Locale.ROOT), " \t\u2026.:,;-+()[]{}\"'");
        int vistas = 0;
        boolean temNumero = false, soOculta = true;
        while (parts.hasMoreTokens()) {
            String parte = parts.nextToken();
            if (parte.isEmpty()) continue;
            vistas++;
            if (ehNumero(parte)) { temNumero = true; soOculta = false; continue; }
            if (!VOCAB_RESUMO.contains(parte)) return false;
            if (!VOCAB_OCULTO.contains(parte)) soOculta = false;
        }
        if (vistas == 0) return false;   // sobrou so' sinal grafico: nao da para afirmar
        // com numero e' contagem de avisos; sem numero so' passa se a linha inteira for a
        // frase de conteudo escondido ("Conteudo oculto"), que e' como o resumo chega para
        // quem esconde o texto na tela de bloqueio.
        return temNumero || soOculta;    }

    private static boolean ehNumero(String parte) {
        if (parte.length() == 0) return false;
        for (int i = 0; i < parte.length(); i++) if (!Character.isDigit(parte.charAt(i))) return false;
        return true;
    }

    /**
     * O titulo de um chat chega com o contador de nao lidas escrevido dentro dele:
     * "Divulgação 02 (135 mensagens): ~Diego" (16/12, 18:43, print do cartao do Flash).
     *
     * A contagem nao e' titulo de nada: e' o badge que o aplicativo mantem ali, e ele muda a
     * cada mensagem nova -- entrava no cartao que a pessoa escreveu e fazia o mesmo aviso
     * parecer novidade outra vez na marca de "so' notificacoes novas". Entao o campo titulo
     * sai limpo e o numero ganha campo proprio ("nao_lidas"), vazio quando o aviso nao traz
     * contagem nenhuma.
     *
     * Cai apenas o parentese que e' contagem: "(3 paradas)", "(2019)" ou um "(oi)" no nome do
     * grupo ficam onde estao, porque nao tem palavra de mensagem dentro.
     *
     * @return [titulo sem o contador, contador] -- contador vazio quando nao havia nenhum
     */
    public static String[] separarContagemDoTitulo(String title) {
        String bruto = title == null ? "" : title;
        java.util.regex.Matcher m = CONTAGEM_DO_TITULO.matcher(bruto);
        if (!m.find()) return new String[]{bruto.trim(), ""};
        String limpo = (bruto.substring(0, m.start()) + bruto.substring(m.end())).trim();
        limpo = limpo.replaceAll(" +:", ":").replaceAll(" {2,}", " ").trim();
        return new String[]{limpo, m.group(1)};
    }

    /** O parentese com numero e palavra de mensagem: a unica forma que e' contador. */
    private static final java.util.regex.Pattern CONTAGEM_DO_TITULO = java.util.regex.Pattern.compile(
            " *[(\\[] *([0-9]{1,4})[- ]*(?:(?:novas?|new|neue|nuovi|nuove|nouvelles?|nouveaux|"
            + "новых?|nowych|de|do|der)[- ]*)?(?:mensagens?|messages?|mensajes|mesajes|messaggi|"
            + "nachrichten|notifica[cç][oõ]es?|notifications?|avisos?|recados?|"
            + "сообщени(?:й|я|е)|msgs?)[ -]*[)\\]]",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    /**
     * A notificacao postada casa com os filtros do gatilho de notificacao.
     *
     * O pacote e' comparecido sem caixa (o Android devolve "com.whatsapp", mas a
     * pessoa pode colar de outro lugar). O texto procurado depende do campo
     * escolhido: so' o titulo, so' o corpo, ou os quatro campos juntos -- no
     * "AMBOS" o que importa e' a pessoa achar o que quer sem precisar saber onde
     * o aplicativo da origem escondeu o valor.
     *
     * Campo vazio no gatilho = qualquer notificacao daquele app.
     */
    public static boolean notificacaoCasa(Gatilho g, String pacote, java.util.Map<String, String> campos) {
        if (g == null || g.type != TipoEvento.NOTIFICACAO) return false;
        if (!g.notificacaoApp.isEmpty() && !g.notificacaoApp.equalsIgnoreCase(pacote == null ? "" : pacote.trim()))
            return false;
        // "So' notificacoes novas": quem posta de novo um aviso que ja estava na tela nao
        // aciona os perfis com a chave ligada. O ouvinte marca o aviso com nova=false; sem a
        // marca (teste, leitura antiga) o aviso vale como novo.
        if (g.notificacaoNovos && "false".equals(field(campos, "new"))) return false;
        // O resumo de grupo nao e' mensagem de ninguem: com a chave ligada ele fica de fora.
        // Sem a marca no mapa (leitura antiga, teste) o aviso vale como individual.
        if (g.notificationNoGroup && "true".equals(field(campos, "grupo"))) return false;
        if (g.text.isEmpty()) return true;
        String title = field(campos, "titulo"), text = field(campos, "texto");
        String target;
        if (g.notificationField.equals("TITULO")) target = title;
        else if (g.notificationField.equals("TEXTO")) target = text;
        else target = (title + " " + text + " " + field(campos, "subtexto") + " " + field(campos, "linhas")).trim();
        if (target.trim().isEmpty()) return false;
        return compara(target.trim(), g.text, g.comparison);
    }
    /** Campo da notificacao; ausente e' texto vazio, nunca null. */
    public static String field(java.util.Map<String, String> campos, String key) {
        if (campos == null) return "";
        String v = campos.get(key);
        return v == null ? "" : v;
    }
    /** Somente os digitos de um JID ou de um numero escrito com pontuacao. */
    public static String soDigitos(String valor) {
        return valor==null ? "" : valor.trim().replaceAll("[^0-9]", "");
    }
    /**
     * Mesmo teste do botao, com o cartao de carrossel por perfil.
     *
     * O texto de um clique em carrossel chega como "carousel_N\n<rotulo>". O
     * numero extraido dali e' o que de fato identifica o cartao; `cartaoNoEvento`
     * permite comparar sem reprocessar a string quando o chamador ja' o conhece.
     * Em gatilhos de botao comum o numero e' ignorado.
     */
    public static boolean botaoCasa(String selecionado, MotorFluxo.Gatilho g, int cartaoNoEvento) {
        if (g==null || (g.type!=TipoEvento.BOTAO && g.type!=TipoEvento.CARROSSEL)) return false;
        if (g.type==TipoEvento.CARROSSEL && g.cartao>0) {
            int cartao = cartaoNoEvento>0 ? cartaoNoEvento : cartaoDoClique(selecionado);
            if (cartao != g.cartao) return false;
        }
        if (g.text.isEmpty()) return true; // qualquer botao
        if (selecionado==null || selecionado.trim().isEmpty()) return false;
        // "id\ntexto": o gatilho pode citar o identificador OU o rótulo.
        for (String parte : selecionado.split("\n")) {
            if (compara(parte, g.text, Comparacao.IGUAL) || compara(parte, g.text, Comparacao.CONTEM)) return true;
        }
        return false;
    }
    /** Numero do cartao em "carousel_N" (0 quando o clique nao veio do carrossel). */
    public static int cartaoDoClique(String selecionado) {
        if (selecionado==null || selecionado.trim().isEmpty()) return 0;
        for (String parte : selecionado.split("\n")) {
            String p = parte.trim();
            if (!p.startsWith("carousel_")) continue;
            String numero = p.substring("carousel_".length()).trim();
            if (numero.matches("[0-9]{1,2}")) {
                int n = Integer.parseInt(numero);
                if (n >= 1 && n <= MAX_IMAGENS_CARROSSEL) return n;
            }
        }
        return 0;
    }
    private static final EnumSet<TipoEvento> MIDIAS = EnumSet.of(TipoEvento.IMAGEM,TipoEvento.AUDIO,TipoEvento.VIDEO,TipoEvento.DOCUMENTO);
    private static boolean confere(Gatilho g, Evento evento, boolean boasVindasPermitidas) {
        switch (g.type) {
            case QUALQUER: return MENSAGENS.contains(evento.type);
            case BOAS_VINDAS: return boasVindasPermitidas && MENSAGENS.contains(evento.type);
            case TEXTO: return evento.type == TipoEvento.TEXTO && compara(evento.text, g.text, g.comparison);
            case IMAGEM: case AUDIO: case VIDEO: case DOCUMENTO:
                if (evento.type != g.type) return false;
                if (g.formatos.isEmpty()) return true;
                // Extensão desconhecida ou não confiável jamais aciona um filtro de formato.
                return evento.extensaoConfiavel && g.formatos.contains(canonico(evento.extensao));
            case MIDIA:
                if (!MIDIAS.contains(evento.type)) return false;
                if (g.formatos.isEmpty()) return true;
                return evento.extensaoConfiavel && g.formatos.contains(canonico(evento.extensao));
            case BOTAO: return evento.type == TipoEvento.BOTAO && botaoCasa(evento.text, g);
            case CARROSSEL: return evento.type == TipoEvento.CARROSSEL && botaoCasa(evento.text, g);
            case FIGURINHA: case ENQUETE: case LOCALIZACAO: case APAGADA: case RESPONDIDA_STATUS: return evento.type == g.type;
            case CHAMADA: case CHAMADA_RECUSADA: case CHAMADA_ENCERRADA: return chamadaCasa(evento, g);
            case RESPONDIDA_ENQUETE: return evento.type == TipoEvento.RESPONDIDA_ENQUETE && enqueteCasa(evento, g);
            default: return false;
        }
    }
    public static Optional<Decisao> avaliar(Fluxo fluxo, Evento evento, String currentStep, String enqueteAguardada) {
        return avaliar(fluxo, evento, currentStep, enqueteAguardada, true);
    }
    /** O chamador isola estado por conta + conversa + remetente e só confirma após tratar a entrega. */
    public static Optional<Decisao> avaliar(Fluxo fluxo, Evento evento, String currentStep, String enqueteAguardada, boolean boasVindasPermitidas) {
        if (!fluxo.active || (evento.enviadoPorMim && !fluxo.incluirProprias) || evento.id.trim().isEmpty() || evento.account.trim().isEmpty()
            || evento.conversa.trim().isEmpty() || evento.remetente.trim().isEmpty()
            || !fluxo.account.equals(evento.account) || (fluxo.origem != Origem.AMBOS && fluxo.origem != evento.origem)) return Optional.empty();
        if (currentStep == null) {
            // Clique em botao sozinho nao inicia um perfil que nao o espera: sem esta
            // guarda, QUALQUER perfil (texto, imagem...) seria acionado por um toque.
            // Perfis com o gatilho BOTAO seguem o caminho normal abaixo.
            boolean esperaBotao = fluxo.ehMulti()
                ? fluxo.gatilhos.stream().anyMatch(g -> g.type == TipoEvento.BOTAO || g.type == TipoEvento.CARROSSEL)
                : fluxo.tipoGatilho == TipoEvento.BOTAO || fluxo.tipoGatilho == TipoEvento.CARROSSEL;
            if ((evento.type == TipoEvento.BOTAO || evento.type == TipoEvento.CARROSSEL) && !esperaBotao) return Optional.empty();
            if (fluxo.ehMulti()) {
                boolean resultado = fluxo.operador == Operador.E;
                for (Gatilho g : fluxo.gatilhos) {
                    boolean m = confere(g, evento, boasVindasPermitidas);
                    resultado = fluxo.operador == Operador.E ? resultado && m : resultado || m;
                }
                if (!resultado) return Optional.empty();
                return Optional.of(new Decisao(fluxo.etapas.get(fluxo.inicio)));
            }
            if (fluxo.tipoGatilho == TipoEvento.BOAS_VINDAS && !boasVindasPermitidas) return Optional.empty();
            if (fluxo.tipoGatilho == TipoEvento.QUALQUER || fluxo.tipoGatilho == TipoEvento.BOAS_VINDAS) {
                if (!MENSAGENS.contains(evento.type)) return Optional.empty();
            } else if (fluxo.tipoGatilho == TipoEvento.CHAMADA_RECUSADA) {
                // Perfil de gatilho unico: o evento chega como chamada recebida e a recusa
                // automatica do auto-atendimento vai num campo proprio do evento.
                if (evento.type != TipoEvento.CHAMADA || !evento.chamadaRecusada) return Optional.empty();
            } else if (evento.type != fluxo.tipoGatilho) return Optional.empty();
            // Resposta a status: o texto do gatilho procura no proprio texto respondido; o
            // identificador do status fica em statusRespondido e nao serve de comparacao.
            if (!fluxo.gatilho.isEmpty() && evento.type != TipoEvento.RESPONDIDA_STATUS) {
                boolean corresponde = evento.type == TipoEvento.RESPONDIDA_ENQUETE
                    ? enqueteCasa(evento, gatilhoDeEnquete(TipoEvento.RESPONDIDA_ENQUETE, fluxo.comparison, fluxo.gatilho, List.of()))
                    : (evento.type == TipoEvento.BOTAO || evento.type == TipoEvento.CARROSSEL)
                        ? botaoCasa(evento.text, new Gatilho(evento.type, fluxo.comparison, fluxo.gatilho, List.of()))
                        : compara(evento.text, fluxo.gatilho, fluxo.comparison);
                if (!corresponde) return Optional.empty();
            }
            return Optional.of(new Decisao(fluxo.etapas.get(fluxo.inicio)));
        }
        Etapa currentFlow = fluxo.etapas.get(currentStep);
        if (currentFlow == null) return Optional.empty(); // não reiniciar silenciosamente um fluxo alterado
        // Um voto só pode avançar o menu da enquete efetivamente enviada nesta sessão.
        if (evento.type == TipoEvento.RESPONDIDA_ENQUETE && (enqueteAguardada == null || enqueteAguardada.trim().isEmpty()
            || !enqueteAguardada.equals(evento.enqueteOriginal))) return Optional.empty();
        // O texto do menu pode chegar como mensagem ou como voto na enquete enviada nesta etapa.
        List<String> respostas = evento.type == TipoEvento.TEXTO ? Collections.singletonList(evento.text)
            : evento.type == TipoEvento.RESPONDIDA_ENQUETE ? evento.escolhasEnquete
            // Clique em botao tambem escolhe ramo: o texto e o ID enviados pelo
            // cliente entram na comparacao com as respostas do bloco.
            : evento.type == TipoEvento.BOTAO || evento.type == TipoEvento.CARROSSEL ? Collections.singletonList(evento.text)
            : evento.type == TipoEvento.LINK ? Collections.singletonList(evento.text) : Collections.emptyList();
        // O menu de localizacao mostra as coordenadas em vez de opcoes e nao escolhe ramo.
        Set<String> target = new HashSet<>();
        if (currentFlow.temLocalizacao()) return Optional.empty();
        // Clique de botao: "id\ntexto" -- cada parte pode ser a resposta do menu.
        List<String> candidatos = new ArrayList<>();
        for (String r : respostas) { candidatos.add(r); if (r.indexOf('\n')>=0) for (String parte : r.split("\n")) candidatos.add(parte); }
        for (String r : candidatos) for (Opcao o : currentFlow.options) if (compara(r, o.resposta, Comparacao.IGUAL)) target.add(o.target);
        // Dentro de um caminho, uma resposta do bloco que o originou continua valendo: é o menu
        // principal que o cliente está respondendo. Sem isso o atendimento travava em "aguardando".
        if (target.size() != 1) {
            Set<String> origens = origensDoCaminho(fluxo, currentStep);
            Set<String> doMenu = new HashSet<>();
            for (String id : origens) {
                Etapa menu = fluxo.etapas.get(id);
                if (menu == null) continue;
                for (String r : candidatos) for (Opcao o : menu.options) if (compara(r, o.resposta, Comparacao.IGUAL)) doMenu.add(o.target);
            }
            // Ambiguidade (mais de um destino possível) nunca escolhe um ramo por conta própria.
            if (target.isEmpty() && doMenu.size() == 1) target = doMenu;
        }
        if (target.size() != 1) return Optional.empty(); // múltiplas escolhas incompatíveis não seguem um ramo arbitrário
        return Optional.of(new Decisao(fluxo.etapas.get(target.iterator().next())));
    }
    /** Blocos do fluxo que possuem uma resposta levando ao caminho informado, subindo até a raiz. */
    private static Set<String> origensDoCaminho(Fluxo fluxo, String path) {
        Set<String> origens = new LinkedHashSet<>();
        Set<String> visitados = new HashSet<>();
        String currentFlow = path;
        while (currentFlow != null && visitados.add(currentFlow)) {
            String target = currentFlow;
            String pai = null;
            for (Etapa e : fluxo.etapas.values()) for (Opcao o : e.options) if (o.target.equals(target)) { pai = e.id; break; }
            if (pai == null) break;
            Etapa etapaPai = fluxo.etapas.get(pai);
            if (etapaPai != null && !etapaPai.options.isEmpty()) origens.add(pai);
            currentFlow = pai;
        }
        return origens;
    }
}
