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
        public final boolean atual;
        public final double latitude, longitude;
        public static TarefaLocalizacao fixa(String latitude, String longitude) {
            double lat, lon;
            try { lat = Double.parseDouble(latitude.trim().replace(',', '.')); lon = Double.parseDouble(longitude.trim().replace(',', '.')); }
            catch (RuntimeException e) { throw new IllegalArgumentException("Coordenadas inválidas"); }
            return new TarefaLocalizacao(false, lat, lon);
        }
        public static TarefaLocalizacao atual() { return new TarefaLocalizacao(true, 0, 0); }
        private TarefaLocalizacao(boolean atual, double latitude, double longitude) {
            if (!atual) {
                if (!(latitude >= -90 && latitude <= 90) || !(longitude >= -180 && longitude <= 180))
                    throw new IllegalArgumentException("Coordenadas fora do intervalo");
            }
            this.atual = atual; this.latitude = latitude; this.longitude = longitude;
        }
        /** Texto aceito pela API; sempre com ponto decimal e sem notacao cientifica. */
        public static String formatar(double valor) { return new java.math.BigDecimal(Double.toString(valor)).stripTrailingZeros().toPlainString(); }
    }
    public static final class Acao {
        public final TipoAcao tipo;
        public final String conteudo;
        public final List<String> opcoes;
        public final TarefaTexto tarefaTexto;
        public final String respostaId;
        public final Imagem imagem;
        public final TarefaLocalizacao tarefaLocalizacao;
        /** Alvo da exclusao: EVENTO (mensagem recebida), PROPRIA (ultimo envio do perfil) ou ID. */
        public String alvoExclusao() { return conteudo.isEmpty() ? "EVENTO" : conteudo; }
        /** Identificador informado quando o alvo e ID (vazio nos demais alvos). */
        public String idExclusao() { return tarefaTexto==null ? "" : tarefaTexto.mensagem; }
        /**
         * Cabecalho da mensagem com botoes: titulo, rodape e imagem.
         *
         * Vao em campos proprios (e nao em `tarefaTexto.destinatarios`) para que a
         * lista de destinatarios continue servindo ao envio escolhido na tela.
         * A imagem aceita token de 32 hex da galeria ou uma URL http(s).
         */
        public final String imagemBotoes, tituloBotoes, rodapeBotoes;
        /**
         * Cartao Pix: nome do titular e tipo da chave (CPF, CNPJ, e-mail...).
         *
         * Sao textos de apresentacao: a API recebe a chave no botao de copiar e o
         * corpo da mensagem, que aqui e' montado como "Nome - CPF".
         */
        public final String pixTitular, pixTipoChave;
        /**
         * Mencao fantasma: telefones/JIDs que recebem a notificacao sem aparecer no
         * texto. "@everyone" marca todos os participantes do grupo.
         */
        public final java.util.List<String> mencoes;
        /**
         * Carrossel: caminhos das imagens separados por virgula (mesmo formato da
         * API), o rotulo do botao de cada cartao e os titulos opcionais.
         */
        public final String carrosselImagens, carrosselBotao;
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
        public String flashTitulo = "", flashTexto = "";
        /**
         * Chamada (POST /send/call): duracao maxima em segundos e a URL publica do
         * audio que deve tocar quando a pessoa atender.
         *
         * O arquivo escolhido na galeria continua em `conteudo` (o token de 32
         * hex, como nas tarefas de midia): o aplicativo le o arquivo e manda em
         * base64, porque a API nao enxerga o armazenamento do telefone.
         */
        public final int chamadaDuracao;
        public final String chamadaAudioUrl;

        /** Botao de resposta: id que volta no clique (vazio usa o titulo). */
        public String idDoBotao(int indice) {
            if (indice<0 || indice>=opcoes.size()) return "";
            String[] partes=opcoes.get(indice).split("\\|",-1);
            if (partes.length<3) return "";
            String tipo=partes[0].trim().toLowerCase(java.util.Locale.ROOT);
            return tipo.equals("reply") ? partes[2].trim() : "";
        }
        /** Publicar status: sobe para o status do proprio numero, sem destinatarios. */
        public boolean publicaStatus() { return tipo==TipoAcao.STATUS_TEXTO || tipo==TipoAcao.STATUS_IMAGEM || tipo==TipoAcao.STATUS_VIDEO; }
        /** Leitura: age em contatos/grupos escolhidos, sem enviar mensagem. */
        public boolean marcaLida() { return tipo==TipoAcao.MARCAR_LIDA; }
        /** Nome do perfil: mexe na conta, sem chat e sem destinatario. */
        public boolean nomeDoPerfil() { return tipo==TipoAcao.PERFIL_NOME; }
        /** Gerenciar perfil: muda o estado ATIVO dos perfis gravados, sem chat e sem enviar. */
        public boolean gerenciaPerfil() { return tipo==TipoAcao.GERENCIAR_PERFIL; }
        /** Consulta, acao na agenda ou grupo: sem destinatario, sem chat e sem mensagem. */
        public boolean consulta() { return tipo==TipoAcao.OBTER_AVATAR || tipo==TipoAcao.ADICIONAR_AVATAR_AGENDA
            || tipo==TipoAcao.REMOVER_AVATAR_AGENDA || tipo==TipoAcao.CRIAR_GRUPO || tipo==TipoAcao.GERENCIAR_ADMIN
            || mexeEmGrupo() || marcaLida() || nomeDoPerfil() || mexeEmConversa(); }
        /**
         * Tarefas que agem numa conversa (contato ou grupo) sem enviar mensagem.
         *
         * Fixar conversa e mensagem temporaria usam os contatos/grupos escolhidos em
         * `alvos` e o valor em `conteudo` -- o mesmo desenho de marcar como lida.
         */
        public boolean mexeEmConversa() { return tipo==TipoAcao.FIXAR_CONVERSA || tipo==TipoAcao.MENSAGEM_TEMPORARIA; }
        /** Tarefas que agem num grupo que ja existe: foto, nome, modo anuncio e sair. */
        public boolean mexeEmGrupo() { return tipo==TipoAcao.GRUPO_IMAGEM || tipo==TipoAcao.GRUPO_NOME
            || tipo==TipoAcao.GRUPO_ANUNCIO || tipo==TipoAcao.GRUPO_SAIR
            // Restricao e topico tambem mexem num grupo existente. Faltavam aqui: a
            // acao caia no ramo de ENVIO, o perfil pedia destinatario e a tarefa
            // nunca rodava (o "noStatus" chegava a mandar para status@broadcast).
            || tipo==TipoAcao.GRUPO_RESTRICAO || tipo==TipoAcao.GRUPO_TOPICO; }
        /** Grupo alvo: o primeiro alvo que e um JID de grupo (vazio antes do app juntar). */
        public String grupoAlvo() { for (String a : alvos) if (a!=null && a.endsWith("@g.us")) return a; return ""; }
        /** Criar grupo / promover administrador: mexem na conta, nao no status. */
        public boolean grupo() { return tipo==TipoAcao.CRIAR_GRUPO || tipo==TipoAcao.GERENCIAR_ADMIN || mexeEmGrupo(); }
        /** "Tornar administrador" age sempre num grupo que ja existe: o JID vem em alvos. */
        public boolean promover() { return tipo==TipoAcao.GERENCIAR_ADMIN; }
        /** Tambem mexe no status (publica ou apaga): o chat tem que ser status@broadcast. */
        public boolean noStatus() { return publicaStatus() || tipo==TipoAcao.APAGAR_STATUS || tipo==TipoAcao.APAGAR_STATUS_ID
            || (consulta() && !grupo()); }
        /** Identificador do status; existe apenas nos dois tipos de apagar status. */
        public final TarefaTexto idStatus;
        /** Identificador informado em "apagar status por ID" (vazio no modo completo). */
        public String idStatusInformado() { return idStatus==null ? "" : idStatus.mensagem; }
        /** Encerramento automatico da enquete em minutos; 0 dispensa o prazo. */
        public final int encerramentoMinutos;
        /** 031: contatos/grupos escolhidos na tela; cada um e consultado e devolve uma foto. */
        public final List<String> alvos;
        /** Mesma regra de ArmazenamentoFluxos.array(a,"opcoes",20): acima disso o
         *  arquivo inteiro e recusado, entao o editor e o motor usam este teto. */
        public static final int MAX_PERFIS = 20;
        /** Os tres modos da funcao de perfis; o editor e o arquivo usam exatamente estes. */
        public static boolean ehModoPerfil(String v) { return "ATIVAR".equals(v) || "DESATIVAR".equals(v) || "INVERTER".equals(v); }
        /** O perfil-alvo de um item de opcoes: "INVERTER:vip" -> "vip"; "vip" -> "vip". */
        public String perfilDoAlvo(String alvo) { int i = alvo.indexOf(':'); return i < 0 ? alvo : alvo.substring(i + 1); }
        /** O modo de um item de opcoes; sem prefixo vale o modo da tarefa (rascunho antigo). */
        public String modoDoAlvo(String alvo) { int i = alvo.indexOf(':'); return i < 0 ? conteudo : alvo.substring(0, i); }
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes) {
            this(tipo,conteudo,opcoes,null);
        }
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto) {
            this(tipo,conteudo,opcoes,tarefaTexto,"");
        }
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,null);
        }
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,0);
        }
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,null,null);
        }
        /** Apagar status: o identificador opcional chega em tarefaTexto, como no "apagar mensagem". */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaTexto idStatus) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,null,idStatus);
        }
        /** Localizacao fixa ou atual; nunca aceita destinatarios por citacao. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,tarefaLocalizacao,null);
        }
        /** Construtor completo: localizacao e identificador de status sao mutuamente exclusivos. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,tarefaLocalizacao,idStatus,List.of());
        }
        /** Igual ao completo, com os alvos do avatar (031) quando a tarefa traz contatos/grupos. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,tarefaLocalizacao,idStatus,alvos,"");
        }
        /** Completo + imagem de cabecalho dos botoes interativos. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos, String midiaBotoes) {
            this(tipo,conteudo,opcoes,tarefaTexto,respostaId,imagem,encerramentoMinutos,tarefaLocalizacao,idStatus,alvos,midiaBotoes,"","");
        }
        /**
         * Atalho para carrossel e mencao fantasma, que tem campos proprios:
         * [mencoes] para a mencao e [imagens/botao/titulos] para o carrossel.
         */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos, List<String> mencoes, String imagens, String botao, List<String> titulos) {
            this(tipo, conteudo, opcoes, tarefaTexto, respostaId, imagem, encerramentoMinutos, tarefaLocalizacao, idStatus, alvos, "", "", "", "", "", mencoes, imagens, botao, titulos);
        }

        /** Completo + cabecalho dos botoes interativos (imagem, titulo e rodape). */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos, String midiaBotoes, String tituloBotoes, String rodapeBotoes) {
            this(tipo, conteudo, opcoes, tarefaTexto, respostaId, imagem, encerramentoMinutos, tarefaLocalizacao, idStatus, alvos, midiaBotoes, tituloBotoes, rodapeBotoes, "", "", java.util.List.of(), "", "", java.util.List.of());
        }

        /**
         * Atalho da tarefa de chamada: `conteudo` e o token do arquivo (vazio = so'
         * tocar ou audio por URL), mais a duracao em segundos e a URL publica.
         */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, int chamadaDuracao, String chamadaAudioUrl) {
            this(tipo, conteudo, opcoes, null, "", null, 0, null, null, List.of(), "", "", "", "", "",
                 List.of(), "", "", List.of(), chamadaDuracao, chamadaAudioUrl);
        }

        /** Completo sem os campos da chamada: quem nao disca continua usando os mesmos 19 argumentos. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos, String midiaBotoes, String tituloBotoes, String rodapeBotoes, String pixTitular, String pixTipoChave, List<String> mencoes, String carrosselImagens, String carrosselBotao, List<String> carrosselTitulos) {
            this(tipo, conteudo, opcoes, tarefaTexto, respostaId, imagem, encerramentoMinutos, tarefaLocalizacao, idStatus, alvos, midiaBotoes, tituloBotoes, rodapeBotoes, pixTitular, pixTipoChave, mencoes, carrosselImagens, carrosselBotao, carrosselTitulos, 0, "");
        }

        /** Completo + cartao Pix (titular/tipo da chave), mencao fantasma, carrossel e chamada. */
        public Acao(TipoAcao tipo, String conteudo, List<String> opcoes, TarefaTexto tarefaTexto, String respostaId, Imagem imagem, int encerramentoMinutos, TarefaLocalizacao tarefaLocalizacao, TarefaTexto idStatus, List<String> alvos, String midiaBotoes, String tituloBotoes, String rodapeBotoes, String pixTitular, String pixTipoChave, List<String> mencoes, String carrosselImagens, String carrosselBotao, List<String> carrosselTitulos, int chamadaDuracao, String chamadaAudioUrl) {
            // tipo/conteudo primeiro: os campos novos abaixo usam `tipo` para decidir
            // se aceitam o valor (Pix guarda titular; carrossel guarda os caminhos).
            this.tipo = Objects.requireNonNull(tipo);
            this.conteudo = Objects.requireNonNull(conteudo);
            this.alvos=alvos==null?List.of():List.copyOf(alvos);
            // Mencao fantasma: telefones/JIDs no formato internacional ou "@everyone".
            this.mencoes=mencoes==null?List.of():List.copyOf(mencoes);
            for (String m : this.mencoes) {
                if (m==null || m.trim().isEmpty() || m.length()>200) throw new IllegalArgumentException("Menção vazia");
                if (!m.equals("@everyone") && !m.replaceAll("\\D","").matches("[0-9]{5,20}"))
                    throw new IllegalArgumentException("Menção precisa do número completo (DDI + DDD + número)");
            }
            // Cartao Pix: titular e tipo da chave so' aparecem no cartao.
            this.pixTitular = tipo==TipoAcao.PIX_CARD && pixTitular!=null ? pixTitular.trim() : "";
            this.pixTipoChave = tipo==TipoAcao.PIX_CARD && pixTipoChave!=null ? pixTipoChave.trim() : "";
            if (this.pixTitular.length()>60 || this.pixTipoChave.length()>40) throw new IllegalArgumentException("Titular ou tipo da chave longo demais");
            // Carrossel: caminhos separados por virgula (o mesmo formato de /send/carousel).
            this.carrosselImagens = tipo==TipoAcao.CARROSSEL && carrosselImagens!=null ? carrosselImagens.trim() : "";
            this.carrosselBotao = tipo==TipoAcao.CARROSSEL && carrosselBotao!=null ? carrosselBotao.trim() : "";
            this.carrosselTitulos = tipo==TipoAcao.CARROSSEL && carrosselTitulos!=null ? List.copyOf(carrosselTitulos) : List.of();
            if (this.carrosselBotao.length()>20) throw new IllegalArgumentException("O botão do carrossel vai até 20 caracteres");
            // Chamada (POST /send/call): duracao maxima e URL publica do audio. Vazio
            // nos dois casos a API so toca o telefone (dura o padrao dela, 15s).
            boolean deChamada = tipo==TipoAcao.CHAMADA;
            this.chamadaDuracao = deChamada ? chamadaDuracao : 0;
            this.chamadaAudioUrl = deChamada && chamadaAudioUrl!=null ? chamadaAudioUrl.trim() : "";
            if (deChamada && (this.chamadaDuracao < 0 || this.chamadaDuracao > 600)) throw new IllegalArgumentException("A chamada dura de 1 a 600 segundos");
            if (!this.chamadaAudioUrl.isEmpty() && !this.chamadaAudioUrl.matches("(?i)^https?://\\S{3,}$")) throw new IllegalArgumentException("URL do áudio da chamada inválida");
            this.tarefaLocalizacao=tarefaLocalizacao;
            if (tipo==TipoAcao.LOCALIZACAO && tarefaLocalizacao==null) throw new IllegalArgumentException("Localização ausente");
            if (tipo!=TipoAcao.LOCALIZACAO && tarefaLocalizacao!=null) throw new IllegalArgumentException("Localização inesperada");
            this.imagem=imagem;
            // Cabecalho da mensagem interativa (botoes, lista ou cartao Pix): token
            // da galeria ou URL http(s). Vazio e' valido.
            boolean botoes = tipo==TipoAcao.BOTOES_INTERATIVOS || tipo==TipoAcao.LISTA_INTERATIVA || tipo==TipoAcao.PIX_CARD;
            this.imagemBotoes = botoes && midiaBotoes!=null ? midiaBotoes.trim() : "";
            if (!this.imagemBotoes.isEmpty() && !(this.imagemBotoes.matches("[a-f0-9]{32}")
                || this.imagemBotoes.matches("(?i)^https?://\\S{3,}$"))) throw new IllegalArgumentException("Imagem do cabeçalho inválida");
            this.tituloBotoes = botoes && tituloBotoes!=null ? tituloBotoes.trim() : "";
            this.rodapeBotoes = botoes && rodapeBotoes!=null ? rodapeBotoes.trim() : "";
            if (this.tituloBotoes.length()>60 || this.rodapeBotoes.length()>60) throw new IllegalArgumentException("Título ou rodapé longo demais");
            if (imagem!=null && (tipo!=TipoAcao.IMAGEM && tipo!=TipoAcao.VIDEO && tipo!=TipoAcao.AUDIO && tipo!=TipoAcao.DOCUMENTO && tipo!=TipoAcao.STATUS_IMAGEM && tipo!=TipoAcao.STATUS_VIDEO || tarefaTexto==null || tarefaTexto.citarMensagem)) throw new IllegalArgumentException("Imagem inválida");
            if (imagem!=null && tipo!=TipoAcao.AUDIO && tarefaTexto.digitandoSegundos>0 && imagem.legenda.trim().isEmpty()) throw new IllegalArgumentException("Digitação exige legenda");
            this.respostaId=Objects.requireNonNull(respostaId);
            // Responder ao status manda o identificador do status (vem de idStatus, sem citar mensagem).
            boolean respostaStatus = tipo==TipoAcao.RESPONDER_STATUS;
            if (respostaStatus) {
                if (tarefaTexto==null || tarefaTexto.citarMensagem || tarefaTexto.destino!=TarefaTexto.Destino.CONVERSA_DO_EVENTO
                    || tarefaTexto.duracaoSegundos!=0 || tarefaTexto.digitandoSegundos!=0) throw new IllegalArgumentException("Resposta ao status inválida");
            } else if (!respostaId.isEmpty() && tipo == TipoAcao.APAGAR) {
                // APAGAR recebe em respostaId o identificador que chegou no evento (ou o digitado
                // na tarefa): nao e' citacao, a tarefa nao manda texto nenhum. Sem esta excecao a
                // tarefa "Apagar mensagem" morria aqui com "Citação inválida" e o perfil parava
                // em ERRO_PROCESSAMENTO -- defeito achado ao ligar "Encerrar chamada" no mesmo
                // caminho, em 12/12/2026, e travado por teste em TesteChamadaMotor.java.
                if (!respostaId.matches("[0-9A-Za-z._-]{1,200}")) throw new IllegalArgumentException("Identificador da mensagem inválido");
            } else if (!respostaId.isEmpty() && (tarefaTexto==null || !tarefaTexto.citarMensagem || respostaId.length()>200)) {
                throw new IllegalArgumentException("Citação inválida");
            }
            this.tarefaTexto=tarefaTexto;
            if (tarefaTexto!=null && (!((tipo==TipoAcao.TEXTO) || (tipo==TipoAcao.IMAGEM && imagem!=null) || (tipo==TipoAcao.VIDEO && imagem!=null) || (tipo==TipoAcao.AUDIO && imagem!=null) || (tipo==TipoAcao.DOCUMENTO && imagem!=null) || tipo==TipoAcao.APAGAR || tipo==TipoAcao.STATUS_TEXTO || (tipo==TipoAcao.STATUS_IMAGEM && imagem!=null) || (tipo==TipoAcao.STATUS_VIDEO && imagem!=null) || tipo==TipoAcao.RESPONDER_STATUS || tipo==TipoAcao.BOTOES_INTERATIVOS || tipo==TipoAcao.LISTA_INTERATIVA || tipo==TipoAcao.PIX_CARD || tipo==TipoAcao.MENCAO_FANTASMA || tipo==TipoAcao.CARROSSEL) || !tarefaTexto.mensagem.equals(tipo==TipoAcao.APAGAR || tipo==TipoAcao.PIX_CARD ? tarefaTexto.mensagem : conteudo))) throw new IllegalArgumentException("Tarefa de texto inválida");
            if (tarefaTexto!=null && tipo==TipoAcao.APAGAR && tarefaTexto.citarMensagem) throw new IllegalArgumentException("Exclusão não cita mensagem");
            // "Apagar mensagem" usa tarefaTexto; "apagar status" usa idStatus, que nunca cita nem
            // tem destinatarios. Cada tipo so aceita o seu proprio campo.
            boolean status=tipo==TipoAcao.APAGAR_STATUS || tipo==TipoAcao.APAGAR_STATUS_ID;
            boolean respondeStatus=tipo==TipoAcao.RESPONDER_STATUS;
            if (idStatus!=null && !(status || respondeStatus)) throw new IllegalArgumentException("Identificador de status inesperado");
            if (status && idStatus==null) throw new IllegalArgumentException("Identificador de status ausente");
            if (status && tarefaTexto!=null) throw new IllegalArgumentException("Status não usa tarefa de envio");
            // Responder ao status cita o status que ACIONOU o perfil: o identificador chega no
            // evento. O campo do rascunho e opcional e serve so para o teste/conferencia.
            if (respondeStatus && idStatus!=null && !idStatus.mensagem.isEmpty()
                && !idStatus.mensagem.matches("[0-9A-Za-z._-]{1,200}")) throw new IllegalArgumentException("Status respondido inválido");
            this.idStatus = idStatus;
            if (tipo == TipoAcao.LOCALIZACAO) {
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Localização sem texto");
            } else if (tipo == TipoAcao.APAGAR) {
                if (!conteudo.isEmpty() && !conteudo.matches("EVENTO|PROPRIA|ID")) throw new IllegalArgumentException("Alvo de exclusão inválido");
            } else if (tipo == TipoAcao.APAGAR_STATUS) {
                // Revoga todos os status ativos: o ramo da 003 nao pede identificador.
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Status completo sem identificador");
            } else if (tipo == TipoAcao.OBTER_AVATAR) {
                // 031: o conteudo e o numero consultado e os alvos sao contatos/grupos
                // escolhidos. Um dos dois basta; nada e enviado.
                if (!conteudo.isEmpty() && !conteudo.matches("[0-9]{5,20}")) throw new IllegalArgumentException("Número do avatar inválido");
                if (conteudo.isEmpty() && this.alvos.isEmpty()) throw new IllegalArgumentException("Informe o número ou escolha contatos e grupos do avatar");
            } else if (tipo == TipoAcao.ADICIONAR_AVATAR_AGENDA) {
                // 029: conteudo vazio (todas) ou "SO_SEM_FOTO".
                if (!conteudo.isEmpty() && !conteudo.equals("SO_SEM_FOTO")) throw new IllegalArgumentException("Modo da agenda inválido");
            } else if (tipo == TipoAcao.REMOVER_AVATAR_AGENDA) {
                // 030: nao tem campo nenhum.
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Remover fotos sem texto");
            } else if (tipo == TipoAcao.CRIAR_GRUPO) {
                // Nome do grupo em conteudo; participantes em alvos. O primeiro participante
                // entra como administrador quando a tela o marcou (opcao "ADMIN").
                if (conteudo.trim().isEmpty() || conteudo.length() > 100) throw new IllegalArgumentException("Informe o nome do grupo");
                if (alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um participante");
                if (alvos.size() > MAX_PARTICIPANTES_GRUPO) throw new IllegalArgumentException("Participantes demais para o grupo");
                for (String alvo : alvos) requireParticipante(alvo);
                // ADMIN:<jid> marca QUEM entra promovido; o padrao da tela e o primeiro
                // participante. As entradas precisam apontar para alguem da lista.
                for (String o : opcoes) {
                    if (!o.startsWith("ADMIN:")) throw new IllegalArgumentException("Opção do grupo inválida");
                    String quem = o.substring(6);
                    requireParticipante(quem);
                    if (!alvos.contains(quem)) throw new IllegalArgumentException("Administrador fora da lista de participantes");
                }
            } else if (tipo == TipoAcao.GERENCIAR_ADMIN) {
                // Tornar administrador: o grupo vem em alvos.get(0) e os demais alvos sao
                // os participantes promovidos. Contem tambem o grupo ja existente da conta.
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Promover administradores nao usa texto");
                if (alvos.size() < 2) throw new IllegalArgumentException("Escolha o grupo e ao menos um participante");
                if (alvos.size() > MAX_ADMINS_GRUPO + 1) throw new IllegalArgumentException("Administradores demais");
                requireGrupo(alvos.get(0));
                for (int i = 1; i < alvos.size(); i++) requireParticipante(alvos.get(i));
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("Opção de administrador inválida");
            } else if (tipo == TipoAcao.APAGAR_STATUS_ID) {
                // Revogar status usa /message/{id}/revoke, que exige um id valido.
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Status por ID sem campos extras");
                // Mesma regra do armazenamento: identificador entre 3 e 200 caracteres seguros.
                // Vazio e barrado aqui porque o status por ID nunca funciona sem mensagem alvo.
                if (!idStatus.mensagem.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Informe o identificador do status");
            } else if (tipo == TipoAcao.GRUPO_NOME) {
                // Nome novo em conteudo; aceita grupo vazio aqui e recusa na hora da chamada.
                if (conteudo.trim().isEmpty() || conteudo.length() > 100) throw new IllegalArgumentException("Informe o novo nome do grupo");
            } else if (tipo == TipoAcao.GRUPO_IMAGEM) {
                // Vazio remove a foto; com valor, e o token da imagem importada.
                if (!conteudo.isEmpty() && !conteudo.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Imagem do grupo inválida");
            } else if (tipo == TipoAcao.GRUPO_ANUNCIO) {
                // "1" liga (so administradores falam), "0" desliga.
                if (!conteudo.equals("1") && !conteudo.equals("0")) throw new IllegalArgumentException("Escolha ativar ou desativar o modo anúncio");
            } else if (tipo == TipoAcao.GRUPO_RESTRICAO) {
                // 038: "1" bloqueia a edicao, "0" libera.
                if (!conteudo.equals("1") && !conteudo.equals("0")) throw new IllegalArgumentException("Escolha bloquear ou liberar a edição do grupo");
            } else if (tipo == TipoAcao.FIXAR_CONVERSA) {
                // 047 (pin_conversation): conteudo "1" fixa, "0" desafixa; alvos sao os
                // contatos/grupos escolhidos na tela.
                if (!conteudo.equals("1") && !conteudo.equals("0")) throw new IllegalArgumentException("Escolha fixar ou desafixar a conversa");
                if (alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (tipo == TipoAcao.MENSAGEM_TEMPORARIA) {
                // 048 (disappearing_message): 0 desliga, 86400 = 24 h, 604800 = 7 dias,
                // 7776000 = 90 dias -- os mesmos valores que a API aceita.
                if (!conteudo.equals("0") && !conteudo.equals("86400") && !conteudo.equals("604800") && !conteudo.equals("7776000"))
                    throw new IllegalArgumentException("Duração das mensagens temporárias inválida");
                if (alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (tipo == TipoAcao.MARCAR_LIDA) {
                // Marcar como lida nao ENVIA nada: `conteudo` carrega o identificador da
                // mensagem (opcional; vazio = a que acionou o perfil) e os contatos/grupos
                // ficam em alvos. Sem este ramo a tarefa caia no "Conteúdo vazio" e o
                // perfil nao salvava (relato 15:57).
                if (conteudo.length() > 200) throw new IllegalArgumentException("Identificador da mensagem muito longo");
                if (alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo");
            } else if (tipo == TipoAcao.PERFIL_NOME) {
                // Nome do perfil: vem em conteudo; o armazenamento ja' barrou vazio e
                // longo demais, aqui so' falta o ramo para nao cair no texto comum.
                if (conteudo.trim().isEmpty() || conteudo.length() > 139) throw new IllegalArgumentException("Informe o novo nome do perfil");
            } else if (tipo == TipoAcao.GRUPO_TOPICO) {
                // Topico vazio LIMPA a descricao do grupo: e' um uso valido.
                if (conteudo.length() > 512) throw new IllegalArgumentException("Tópico muito longo");
            } else if (tipo == TipoAcao.BOTOES_INTERATIVOS) {
                // Botoes interativos: `conteudo` e' o corpo da mensagem e cada opcao
                // tem o formato "tipo|titulo|id|valor" (ver montarBotoes). A imagem
                // opcional vai como cabecalho da mensagem.
                if (conteudo.trim().isEmpty() || conteudo.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto da mensagem com botões");
                if (opcoes.size() < 1 || opcoes.size() > MAX_BOTOES) throw new IllegalArgumentException("A mensagem aceita de 1 a 3 botões");
                java.util.Set<String> ids = new java.util.HashSet<>();
                for (String o : opcoes) {
                    String[] partes = o == null ? new String[0] : o.split("\\|", -1);
                    if (partes.length < 2) throw new IllegalArgumentException("Use o formato tipo|título|identificador|valor em cada botão");
                    String titulo = partes[1].trim();
                    if (titulo.isEmpty() || titulo.length() > MAX_TITULO_BOTAO) throw new IllegalArgumentException("O título do botão deve ter de 1 a 20 caracteres");
                    String tipoBotao = partes[0].trim().toLowerCase(java.util.Locale.ROOT);
                    String sexta = partes.length > 2 ? partes[2].trim() : "";
                    String valor = partes.length > 3 ? partes[3].trim() : "";
                    switch (tipoBotao) {
                        case "reply":
                            // O id devolvido no clique e' o que o gatilho compara: sem id
                            // a API usa o proprio titulo, e assim o casamento continua.
                            String id = sexta.isEmpty() ? titulo : sexta;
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
            } else if (tipo == TipoAcao.LISTA_INTERATIVA) {
                // Lista interativa: `conteudo` e' a mensagem, a primeira opcao e' o
                // rotulo do botao que abre a lista e as demais sao as linhas no
                // formato "titulo|descricao|row_id" (descricao e id opcionais).
                // Os limites abaixo sao os mesmos que a API aplica em /send/list.
                if (conteudo.trim().isEmpty() || conteudo.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto da mensagem da lista");
                int linhasReais = 0;
                java.util.Set<String> idsLinha = new java.util.HashSet<>();
                for (int i = 0; i < opcoes.size(); i++) {
                    String o = opcoes.get(i);
                    String[] partes = o == null ? new String[0] : o.split("\\|", -1);
                    if (i == 0) {
                        // Opcao 0: [rotulo do botao, "1" quando pagina, rotulo da paginacao].
                        String rotulo = partes.length > 0 ? partes[0].trim() : "";
                        if (rotulo.isEmpty() || rotulo.length() > MAX_TITULO_BOTAO)
                            throw new IllegalArgumentException("O botão da lista deve ter de 1 a 20 caracteres");
                        continue;
                    }
                    String titulo = partes.length > 0 ? partes[0].trim() : "";
                    String descricao = partes.length > 1 ? partes[1].trim() : "";
                    String id = partes.length > 2 ? partes[2].trim() : "";
                    if (titulo.isEmpty() || titulo.length() > MAX_TITULO_LINHA)
                        throw new IllegalArgumentException("O título da linha deve ter de 1 a 24 caracteres");
                    if (descricao.length() > MAX_DESCRICAO_LINHA)
                        throw new IllegalArgumentException("A descrição da linha vai até 72 caracteres");
                    if (id.isEmpty()) id = titulo;
                    if (id.length() > 200 || !idsLinha.add(id))
                        throw new IllegalArgumentException("Duas linhas da lista com o mesmo identificador");
                    linhasReais++;
                }
                if (linhasReais < 1) throw new IllegalArgumentException("A lista precisa de ao menos uma linha");
                if (linhasReais > MAX_LINHAS_LISTA && !paginaLista(opcoes))
                    throw new IllegalArgumentException("Acima de 30 linhas ative a paginação");
                // ListMessage so' tem titulo, mensagem, rodape, botao e secoes.
                if (!imagemBotoes.isEmpty())
                    throw new IllegalArgumentException("A lista não tem imagem de cabeçalho");
            } else if (tipo == TipoAcao.PIX_CARD) {
                // Cartao Pix: `conteudo` e' a chave Pix (o codigo do botao copiar) e
                // a imagem do cabecalho e' obrigatoria.
                if (conteudo.trim().isEmpty() || conteudo.length() > 200)
                    throw new IllegalArgumentException("Informe a chave Pix (até 200 caracteres)");
                if (imagemBotoes.isEmpty())
                    throw new IllegalArgumentException("O cartão Pix precisa de uma imagem");
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("O cartão Pix não usa linhas");
            } else if (tipo == TipoAcao.ENCERRAR_CHAMADA) {
                // "Encerrar chamada" nao ENVIA mensagem: `conteudo` carrega o identificador da
                // chamada que chegou no evento. E' o mesmo caminho de MARCAR_LIDA -- o construtor
                // com [respostaId] e' reservado a citacao e recusaria esta tarefa.
                if (!conteudo.isEmpty() && !conteudo.matches("[0-9A-Za-z._-]{1,200}"))
                    throw new IllegalArgumentException("Identificador da chamada inválido");
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("Encerrar chamada não usa linhas");
            } else if (tipo == TipoAcao.CHAMADA) {
                // "Realizar chamada": `conteudo` e o token do arquivo escolhido (a
                // legenda nao existe, a API nao aceita texto na chamada) e o resto vai
                // nos campos proprios. Sem arquivo e sem URL, a chamada so toca.
                if (!conteudo.isEmpty() && !conteudo.matches("[a-f0-9]{32}"))
                    throw new IllegalArgumentException("Escolha um arquivo de áudio ou deixe a chamada sem áudio");
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("A chamada não usa linhas");
                if (!alvos.isEmpty()) throw new IllegalArgumentException("A chamada usa os destinatários da tela");
            } else if (tipo == TipoAcao.MENCAO_FANTASMA) {
                // Mencao fantasma: a mensagem e' o `conteudo` e os alvos vao em
                // `mentions`. Sem lista, "@everyone" marca todos do grupo.
                if (conteudo.trim().isEmpty() || conteudo.length() > 4096)
                    throw new IllegalArgumentException("Escreva a mensagem da menção");
                if (mencoes.isEmpty()) throw new IllegalArgumentException("Escolha quem será mencionado (ou @everyone)");
                // Os alvos vao em `mentions`; nenhuma linha de menu.
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("A menção não usa linhas");
            } else if (tipo == TipoAcao.CARROSSEL) {
                // Carrossel: `conteudo` e' o corpo do cartao e carrosselImagens tem os
                // caminhos separados por virgula (2 a 10, como a API exige).
                if (conteudo.trim().isEmpty() || conteudo.length() > 1024)
                    throw new IllegalArgumentException("Escreva o texto do carrossel");
                java.util.List<String> caminhos = new java.util.ArrayList<>();
                for (String c : carrosselImagens.split(",")) if (!c.trim().isEmpty()) caminhos.add(c.trim());
                if (caminhos.size() < 2 || caminhos.size() > MAX_IMAGENS_CARROSSEL)
                    throw new IllegalArgumentException("O carrossel precisa de 2 a 10 imagens");
                // Tres origens: token da galeria do app (32 hex), caminho absoluto do
                // celular que a API consegue abrir, ou URL. Nao misturar os tipos: o
                // envio da galeria sobe TODAS em multipart.
                int daGaleria = 0;
                for (String c : caminhos) {
                    if (c.matches("[a-f0-9]{32}")) { daGaleria++; continue; }
                    // A API do carrossel NAO baixa link: `image_paths` tem de ser um
                    // caminho absoluto do celular (PNG ou JPEG). Quem escolhe da galeria
                    // do app sobe os arquivos em multipart.
                    String baixo = c.toLowerCase(java.util.Locale.ROOT);
                    boolean caminho = c.startsWith("/") && (baixo.endsWith(".png") || baixo.endsWith(".jpg") || baixo.endsWith(".jpeg"));
                    if (!caminho)
                        throw new IllegalArgumentException("As imagens do carrossel precisam ser PNG ou JPEG da galeria ou um caminho do celular");
                }
                if (daGaleria > 0 && daGaleria != caminhos.size())
                    throw new IllegalArgumentException("Escolha todas as imagens da galeria ou todas por caminho do celular");
                if (!carrosselTitulos.isEmpty() && carrosselTitulos.size() != caminhos.size())
                    throw new IllegalArgumentException("Um título para cada imagem do carrossel");
                // Sem título, a API usa o nome do arquivo; o token da galeria nao tem nome.
                if (daGaleria == caminhos.size() && carrosselTitulos.isEmpty())
                    throw new IllegalArgumentException("Informe o título de cada imagem do carrossel");
                for (String t : carrosselTitulos) if (t!=null && t.length()>60) throw new IllegalArgumentException("Título do cartão longo demais");
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("O carrossel não usa linhas");
                if (!imagemBotoes.isEmpty()) throw new IllegalArgumentException("O carrossel não usa imagem de cabeçalho");
            } else if (tipo == TipoAcao.FLASH) {
                // Flash de teste: nao envia nada. `conteudo` guarda os segundos que o
                // cartao fica na tela (vazio usa o padrao) e os campos de tela ficam
                // em `alvos` como "chave=valor" -- a mesma lista que a leitura de
                // contatos/grupos ja' transporta.
                if (!conteudo.isEmpty()) {
                    String segundos = conteudo.trim();
                    if (!segundos.matches("[0-9]{1,3}") || Integer.parseInt(segundos) < 1 || Integer.parseInt(segundos) > 300)
                        throw new IllegalArgumentException("O Flash fica de 1 a 300 segundos");
                }
                if (tarefaTexto != null) throw new IllegalArgumentException("O Flash não envia mensagem");
                if (!opcoes.isEmpty()) throw new IllegalArgumentException("O Flash não usa linhas");
                for (String a : alvos)
                    if (a == null || !a.matches("(cor|texto|fundo)=#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException("Aparência do Flash inválida");
            } else if (tipo == TipoAcao.GRUPO_SAIR) {
                // Pode haver varios grupos numa tarefa; o conteudo nao guarda nada.
                if (!conteudo.isEmpty()) throw new IllegalArgumentException("Eliminar grupos sem texto");
                for (String alvo : alvos) requireGrupo(alvo);
                if (opcoes.size() > 1) throw new IllegalArgumentException("Opções demais para eliminar grupos");
            } else if (conteudo.trim().isEmpty()) throw new IllegalArgumentException("Conteúdo vazio");
            this.opcoes = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(opcoes)));
            // BOTOES_INTERATIVOS ja validou cada opcao no ramo acima.
            if (tipo == TipoAcao.ENQUETE && (this.opcoes.size() < 2 || this.opcoes.stream().anyMatch(x -> x == null || x.trim().isEmpty())))
                throw new IllegalArgumentException("Enquete precisa de pelo menos duas opções");
            if (tipo == TipoAcao.LINK && !this.conteudo.matches("(?i)^(https?://|www\\.)\\S{3,}$"))
                throw new IllegalArgumentException("Link inválido");
            // 031: save_to_download e a unica opcao; as demais consultas nao tem opcao nenhuma.
            if (tipo == TipoAcao.OBTER_AVATAR && !this.opcoes.stream().allMatch(o -> o.equals("SALVAR") || o.equals("LID")))
                throw new IllegalArgumentException("Opção do avatar inválida");
            if ((tipo == TipoAcao.ADICIONAR_AVATAR_AGENDA || tipo == TipoAcao.REMOVER_AVATAR_AGENDA) && !this.opcoes.isEmpty())
                throw new IllegalArgumentException("Opções inesperadas");
            // GERENCIAR_PERFIL guarda um item por perfil-alvo em `opcoes`, cada um com o modo
            // do proprio na frente ("DESATIVAR:vip") -- e' o desenho do Tasker, que o pedido de
            // 14/12 copiou: um perfil pode ligar enquanto outro desliga. Sem prefixo vale
            // `conteudo`, o modo unico que a versao 1.1.107 gravava, entao rascunho velho
            // continua executando igual. Acrescentar um campo Tarefa* novo exigiria tocar
            // dezenas de chamadas do construtor de Acao, que tem vinte parametros posicionais.
            if (tipo == TipoAcao.GERENCIAR_PERFIL) {
                if (!ehModoPerfil(this.conteudo))
                    throw new IllegalArgumentException("Modo do perfil inválido.");
                if (this.opcoes.isEmpty() || this.opcoes.size() > MAX_PERFIS)
                    throw new IllegalArgumentException("Escolha de um a vinte perfis.");
                java.util.Set<String> vistos = new java.util.HashSet<>();
                for (String alvo : this.opcoes) {
                    int sep = alvo.indexOf(':');
                    if (sep >= 0 && !ehModoPerfil(alvo.substring(0, sep)))
                        throw new IllegalArgumentException("Modo do perfil inválido.");
                    String perfil = perfilDoAlvo(alvo);
                    if (!perfil.matches("[0-9A-Za-z_.-]{1,80}") || !vistos.add(perfil))
                        throw new IllegalArgumentException("Identificador de perfil inválido.");
                }
                if (this.imagem != null || this.tarefaTexto != null || this.tarefaLocalizacao != null)
                    throw new IllegalArgumentException("Gerenciar perfil não usa mídia nem mensagem.");
            }
            // Sair do grupo: a unica opcao e apagar o historico local (vai no corpo da API).
            if ((tipo == TipoAcao.GRUPO_IMAGEM || tipo == TipoAcao.GRUPO_NOME || tipo == TipoAcao.GRUPO_ANUNCIO) && !this.opcoes.isEmpty())
                throw new IllegalArgumentException("Opções inesperadas");
            if (tipo == TipoAcao.GRUPO_SAIR && !this.opcoes.stream().allMatch(o -> o.equals("APAGAR_HISTORICO")))
                throw new IllegalArgumentException("Opção de eliminar grupo inválida");
            // CRIAR_GRUPO usa a opcao ADMIN; GERENCIAR_ADMIN nao tem opcao nenhuma.
            if (tipo == TipoAcao.CRIAR_GRUPO && !this.opcoes.stream().allMatch(o -> o.startsWith("ADMIN:")))
                throw new IllegalArgumentException("Opção do grupo inválida");
            if (tipo == TipoAcao.GERENCIAR_ADMIN && !this.opcoes.isEmpty())
                throw new IllegalArgumentException("Opção de administrador inválida");
            this.encerramentoMinutos = encerramentoMinutos;
            // O prazo de votacao existe somente na enquete: no minimo 1 minuto e no maximo 1 ano.
            if (encerramentoMinutos < 0 || encerramentoMinutos > MAX_ENCERRAMENTO_MINUTOS) throw new IllegalArgumentException("Prazo da enquete inválido");
            if (encerramentoMinutos > 0 && tipo != TipoAcao.ENQUETE) throw new IllegalArgumentException("Prazo só existe em enquete");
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
        public final String resposta, destino, descricao;
        /**
         * Grupo de respostas (a "regra" do card) a que esta opcao pertence. Vazio = opcao sem
         * grupo, o caso de todo perfil salvo antes de 10/12 e de quem usa uma lista so'.
         * Cada grupo vira um menu separado na hora de responder: era ai' que o card com mais de
         * uma regra virava uma lista unica misturada (pedido 10/12, 20:30).
         */
        public final String regra;
        public Opcao(String resposta, String destino) { this(resposta, destino, "", ""); }
        public Opcao(String resposta, String destino, String descricao) { this(resposta, destino, descricao, ""); }
        public Opcao(String resposta, String destino, String descricao, String regra) {
            this.resposta = Objects.requireNonNull(resposta).trim();
            this.destino = Objects.requireNonNull(destino); this.descricao = Objects.requireNonNull(descricao).trim();
            this.regra = Objects.requireNonNull(regra).trim();
            if (this.resposta.isEmpty() || destino.isEmpty()) throw new IllegalArgumentException("Opção inválida");
        }
    }
    /** Uma condição de disparo escolhida no catálogo. Formatos vazios aceitam qualquer formato do tipo. */
    public static final class Gatilho {
        public final TipoEvento tipo;
        public final Comparacao comparacao;
        public final String texto;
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
        public final String enquetePergunta, enqueteTitulo;
        public final List<String> enqueteOpcoes;
        /**
         * Filtros do gatilho de chamada: o tipo ("audio", "video" ou vazio = qualquer)
         * e os numeros que acionam (lista vazia = qualquer pessoa).
         *
         * "Quem pode ligar" nao e' filtro do gatilho: e' a lista de conversas do topo do
         * perfil (FiltroOrigens.permiteChamada), a mesma que vale para os outros gatilhos.
         */
        public final String chamadaTipo;
        /**
         * Filtros do gatilho de notificacao (so' NOTIFICACAO): o pacote do aplicativo
         * ("com.whatsapp"), o campo onde a pessoa quer procurar ("TITULO", "TEXTO" ou
         * "AMBOS") e se vale s6 o que e' novo (o Tasker chama de "Novos somente").
         *
         * Fora deste gatilho os tres sao zerados, como o filtro de audio da chamada: a
         * tela pode guardar o que estava marcado antes de trocar de tipo.
         */
        public final String notificacaoApp, notificacaoCampo;
        public final boolean notificacaoNovos;
        /**
         * Ignora o resumo de grupo: a linha que o proprio Android monta juntando os avisos
         * de um chat ("Divulgação 02", "7 novas mensagens"). Nao e' mensagem de ninguem --
         * e' a soma delas -- e muda de texto a cada mensagem nova, entao passa no filtro de
         * "so' notificacoes novas" e acionava o perfil uma segunda vez por conversa.
         */
        public final boolean notificacaoSemGrupo;
        public Gatilho(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos) {
            this(tipo, comparacao, texto, formatos, 0);
        }
        public Gatilho(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos, int cartao) {
            this(tipo, comparacao, texto, formatos, cartao, "", "", List.of());
        }
        public Gatilho(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos, int cartao,
                       String enquetePergunta, String enqueteTitulo, List<String> enqueteOpcoes) {
            this(tipo, comparacao, texto, formatos, cartao, enquetePergunta, enqueteTitulo, enqueteOpcoes, "");
        }
        public Gatilho(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos, int cartao,
                       String enquetePergunta, String enqueteTitulo, List<String> enqueteOpcoes,
                       String chamadaTipo) {
            this(tipo, comparacao, texto, formatos, cartao, enquetePergunta, enqueteTitulo, enqueteOpcoes,
                 chamadaTipo, "", "AMBOS", true, false);
        }
        /** Construtor completo: alem do audio/video da chamada, os filtros da notificacao. */
        public Gatilho(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos, int cartao,
                       String enquetePergunta, String enqueteTitulo, List<String> enqueteOpcoes,
                       String chamadaTipo, String notificacaoApp, String notificacaoCampo,
                       boolean notificacaoNovos, boolean notificacaoSemGrupo) {
            this.tipo = Objects.requireNonNull(tipo);
            this.comparacao = Objects.requireNonNull(comparacao);
            this.texto = Objects.requireNonNull(texto).trim();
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
            this.enqueteTitulo = enqueteTitulo == null ? "" : enqueteTitulo.trim();
            List<String> opcoesEnq = new ArrayList<>();
            if (enqueteOpcoes != null) for (String o : enqueteOpcoes) {
                if (o == null) continue;
                String t = o.trim();
                if (!t.isEmpty() && !opcoesEnq.contains(t)) opcoesEnq.add(t);
            }
            if (opcoesEnq.size() > 12) throw new IllegalArgumentException("Respostas demais");
            this.enqueteOpcoes = Collections.unmodifiableList(opcoesEnq);
            // Filtros da chamada: tipo e numeros. Fora dos tres gatilhos de chamada os
            // campos sao zerados (mesma regra dos filtros de enquete), assim o editor
            // pode guardar o que a tela tinha marcado antes de trocar de gatilho.
            boolean deChamada = tipo == TipoEvento.CHAMADA || tipo == TipoEvento.CHAMADA_RECUSADA
                || tipo == TipoEvento.CHAMADA_ENCERRADA;
            String tipoChamada = chamadaTipo == null ? "" : chamadaTipo.trim().toLowerCase(Locale.ROOT);
            if (tipoChamada.equals("vídeo")) tipoChamada = "video";
            if (!tipoChamada.isEmpty() && !tipoChamada.equals("audio") && !tipoChamada.equals("video"))
                throw new IllegalArgumentException("Tipo de chamada inválido");
            this.chamadaTipo = deChamada ? tipoChamada : "";
            // Notificacao: pacote, campo e "novos somente". Zerados fora do gatilho.
            boolean deNotificacao = tipo == TipoEvento.NOTIFICACAO;
            String appNot = notificacaoApp == null ? "" : notificacaoApp.trim();
            if (!appNot.isEmpty() && !appNot.matches("[A-Za-z0-9._+-]{1,200}"))
                throw new IllegalArgumentException("Aplicativo da notificação inválido");
            String campoNot = notificacaoCampo == null || notificacaoCampo.trim().isEmpty()
                ? "AMBOS" : notificacaoCampo.trim().toUpperCase(Locale.ROOT);
            if (!campoNot.equals("TITULO") && !campoNot.equals("TEXTO") && !campoNot.equals("AMBOS"))
                throw new IllegalArgumentException("Campo da notificação inválido");
            this.notificacaoApp = deNotificacao ? appNot : "";
            this.notificacaoCampo = deNotificacao ? campoNot : "AMBOS";
            this.notificacaoNovos = !deNotificacao || notificacaoNovos;
            // Fora do gatilho de notificacao o valor neutro e' o da casa: nao ignorar
            // nada. (notificacaoNovos fica true por contrato antigo, testado em
            // TesteNotificacaoMotor -- aqui o campo nunca e' consultado de todo.)
            this.notificacaoSemGrupo = deNotificacao && notificacaoSemGrupo;
            if (tipo != TipoEvento.CARROSSEL && cartao != 0) throw new IllegalArgumentException("Cartão fora do carrossel");
            switch (tipo) {
                case TEXTO:
                    if (this.texto.isEmpty() || this.texto.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Texto não usa formatos");
                    break;
                case IMAGEM:
                    if (!this.texto.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_IMAGEM.containsAll(fs)) throw new IllegalArgumentException("Formato de imagem desconhecido");
                    break;
                case AUDIO:
                    if (!this.texto.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_AUDIO.containsAll(fs)) throw new IllegalArgumentException("Formato de áudio desconhecido");
                    break;
                case VIDEO:
                    if (!this.texto.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!FORMATOS_VIDEO.containsAll(fs)) throw new IllegalArgumentException("Formato de vídeo desconhecido");
                    break;
                case DOCUMENTO:
                    if (!this.texto.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case NOTIFICACAO:
                    // Filtro de texto opcional (vazio = qualquer notificacao do app), com o
                    // mesmo teto de 1000 do gatilho de texto. Formato de midia nao faz sentido aqui.
                    if (this.texto.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Notificação não usa formatos");
                    break;
                case MIDIA:
                    if (!this.texto.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case LINK:
                    if (this.texto.length() > 1000) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Link não usa formatos");
                    if (this.comparacao != Comparacao.IGUAL || !this.texto.isEmpty()) {
                        if (this.texto.isEmpty()) throw new IllegalArgumentException("Texto do gatilho inválido");
                    }
                    break;
                case BOTAO:
                    // Texto opcional (vazio = qualquer botão), no maximo 20 como o
                    // titulo que a API aceita.
                    if (this.texto.length() > 20) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Botão não usa formatos");
                    break;
                case CARROSSEL:
                    // Numero do cartao (0 = qualquer) e texto opcional do botao,
                    // com o mesmo limite de 20 do titulo que a API aceita.
                    if (this.texto.length() > MAX_TITULO_BOTAO) throw new IllegalArgumentException("Texto do gatilho inválido");
                    if (!fs.isEmpty()) throw new IllegalArgumentException("Carrossel não usa formatos");
                    if (this.cartao < 0 || this.cartao > MAX_IMAGENS_CARROSSEL) throw new IllegalArgumentException("Cartão do carrossel inválido");
                    break;
                case RESPONDIDA_ENQUETE:
                    // Pergunta/titulo/respostas sao opcionais e so' este gatilho os usa.
                    if (!this.texto.isEmpty() || !fs.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (this.enquetePergunta.length() > 300 || this.enqueteTitulo.length() > 100) throw new IllegalArgumentException("Enquete do gatilho inválida");
                    break;
                case CHAMADA: case CHAMADA_RECUSADA:
                    // Chamada recebida: tipo (audio/video) e lista de numeros, ambos
                    // opcionais -- vazio aceita qualquer chamada de qualquer pessoa.
                    if (!this.texto.isEmpty() || !fs.isEmpty() || !this.enqueteOpcoes.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.enqueteTitulo.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                case CHAMADA_ENCERRADA:
                    // O call.terminate nao entrega CallType: filtrar por audio ou video
                    // aqui nunca casaria. Melhor recusar o perfil agora do que guardar um
                    // gatilho mudo (o filtro de numeros continua valido).
                    if (!this.texto.isEmpty() || !fs.isEmpty() || !this.enqueteOpcoes.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.enqueteTitulo.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    if (!this.chamadaTipo.isEmpty()) throw new IllegalArgumentException("Chamada encerrada não filtra por tipo");
                    break;
                case QUALQUER: case BOAS_VINDAS: case FIGURINHA: case ENQUETE: case RESPONDIDA_STATUS:
                case LOCALIZACAO: case APAGADA:
                    if (!this.texto.isEmpty() || !fs.isEmpty() || !this.enqueteOpcoes.isEmpty()
                        || !this.enquetePergunta.isEmpty() || !this.enqueteTitulo.isEmpty()) throw new IllegalArgumentException("Gatilho inesperado");
                    break;
                default: throw new IllegalArgumentException("Gatilho não suportado");
            }
        }
    }
    public static final class Etapa {
        public final String id;
        /** Nome que a pessoa da' ao card ("MENU DE SERVICO"); e' o titulo do menu enviado. */
        public final String nome;
        public final List<Acao> acoes;
        public final List<Opcao> opcoes;
        public final boolean mostrarMenu;
        public final int posicaoMenu;
        public Etapa(String id, List<Acao> acoes, List<Opcao> opcoes) { this(id, acoes, opcoes, false); }
        public Etapa(String id, List<Acao> acoes, List<Opcao> opcoes, boolean mostrarMenu) { this(id,acoes,opcoes,mostrarMenu,acoes.size(),""); }
        public Etapa(String id, List<Acao> acoes, List<Opcao> opcoes, boolean mostrarMenu, int posicaoMenu) {
            this(id, acoes, opcoes, mostrarMenu, posicaoMenu, "");
        }
        /** Ordem do menu: 0 = antes das tarefas, acoes.size() = depois delas. */
        public Etapa(String id, List<Acao> acoes, List<Opcao> opcoes, boolean mostrarMenu, int posicaoMenu, String nome) {
            if (posicaoMenu<0 || posicaoMenu>acoes.size()) throw new IllegalArgumentException("Ordem de menu inválida");
            this.posicaoMenu=posicaoMenu;
            this.id = Objects.requireNonNull(id); this.mostrarMenu=mostrarMenu;
            if (id.trim().isEmpty()) throw new IllegalArgumentException("Etapa sem ID");
            this.acoes = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(acoes)));
            this.opcoes = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(opcoes)));
            this.nome = Objects.requireNonNull(nome).trim();
            // A resposta unica e' DENTRO do grupo: cada grupo e' um menu, entao "1" no menu 1 e
            // "1" no menu 2 sao coisas diferentes. No card inteiro era isso que impedia duas
            // regras de terem a mesma opcao -- e empurrava tudo para uma lista so'.
            Set<String> vistos = new HashSet<>();
            for (Opcao o : this.opcoes) if (!vistos.add(o.regra + "\u0000" + normalizar(o.resposta))) throw new IllegalArgumentException("Opções duplicadas em um mesmo menu");
        }
        /** Os grupos de resposta do card, na ordem em que aparecem pela primeira vez. */
        public List<List<Opcao>> grupos() {
            Map<String, List<Opcao>> porRegra = new LinkedHashMap<>();
            for (Opcao o : opcoes) porRegra.computeIfAbsent(o.regra, k -> new ArrayList<>()).add(o);
            List<List<Opcao>> saida = new ArrayList<>();
            for (List<Opcao> g : porRegra.values()) saida.add(Collections.unmodifiableList(g));
            return Collections.unmodifiableList(saida);
        }
        /** As mensagens de menu que este card manda: uma por grupo, com o nome na frente. */
        public List<String> textosMenu() { return textosMenu(nome, grupos()); }
        /**
         * O texto de cada menu. Sem nome de card e com um grupo so' sai exatamente a lista de
         * sempre (cada linha "resposta — descricao"), para nenhum perfil antigo
         * mudar de resposta.
         */
        public static List<String> textosMenu(String nome, List<List<Opcao>> grupos) {
            List<String> saida = new ArrayList<>();
            boolean varios = grupos.size() > 1;
            for (int i = 0; i < grupos.size(); i++) {
                StringBuilder b = new StringBuilder();
                String titulo = nome.trim();
                if (!titulo.isEmpty()) b.append('*').append(titulo).append(varios ? " · " + (i + 1) + "*" : "*").append('\n');
                List<Opcao> g = grupos.get(i);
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
        public boolean temLocalizacao() { for (Acao a : acoes) if (a.tipo == TipoAcao.LOCALIZACAO) return true; return false; }
    }
    public static final class Fluxo {
        public final String id, conta, gatilho, inicio;
        public final boolean ativo, incluirProprias, repetirGatilho;
        public final Origem origem;
        public final TipoEvento tipoGatilho;
        public final Comparacao comparacao;
        public final List<Gatilho> gatilhos;
        public final Operador operador;
        public final Map<String, Etapa> etapas;
        public Fluxo(String id, String conta, boolean ativo, Origem origem, TipoEvento tipoGatilho,
                     Comparacao comparacao, String gatilho, String inicio, List<Etapa> etapas) {
            this(id,conta,ativo,origem,tipoGatilho,comparacao,gatilho,inicio,etapas,false,false);
        }
        public Fluxo(String id, String conta, boolean ativo, Origem origem, TipoEvento tipoGatilho,
                     Comparacao comparacao, String gatilho, String inicio, List<Etapa> etapas, boolean incluirProprias, boolean repetirGatilho) {
            this(id,conta,ativo,origem,tipoGatilho,comparacao,gatilho,inicio,etapas,incluirProprias,repetirGatilho,List.of(),Operador.OU);
        }
        /** Perfil com gatilhos do catálogo, combinados por E/OU. Agendamento continua no modo legado. */
        public Fluxo(String id, String conta, boolean ativo, Origem origem, String inicio, List<Etapa> etapas,
                     List<Gatilho> gatilhos, Operador operador, boolean incluirProprias, boolean repetirGatilho) {
            this(id,conta,ativo,origem,TipoEvento.QUALQUER,Comparacao.IGUAL,"",inicio,etapas,incluirProprias,repetirGatilho,gatilhos,operador);
        }
        private Fluxo(String id, String conta, boolean ativo, Origem origem, TipoEvento tipoGatilho,
                      Comparacao comparacao, String gatilho, String inicio, List<Etapa> etapas, boolean incluirProprias, boolean repetirGatilho,
                      List<Gatilho> gatilhos, Operador operador) {
            this.incluirProprias=incluirProprias; this.repetirGatilho=repetirGatilho;
            this.gatilhos = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(gatilhos)));
            this.operador = Objects.requireNonNull(operador);
            if (!this.gatilhos.isEmpty() && (this.gatilhos.size() > 8 || tipoGatilho != TipoEvento.QUALQUER)) throw new IllegalArgumentException("Gatilhos inválidos");
            this.id = Objects.requireNonNull(id); this.conta = Objects.requireNonNull(conta);
            this.ativo = ativo; this.origem = Objects.requireNonNull(origem); this.tipoGatilho = Objects.requireNonNull(tipoGatilho);
            this.comparacao = Objects.requireNonNull(comparacao); this.gatilho = Objects.requireNonNull(gatilho).trim();
            this.inicio = Objects.requireNonNull(inicio);
            if (id.trim().isEmpty() || conta.trim().isEmpty() || inicio.trim().isEmpty()) throw new IllegalArgumentException("Identificação incompleta");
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
            for (Etapa etapa : etapas) if (mapa.put(etapa.id, etapa) != null) throw new IllegalArgumentException("Etapa repetida");
            if (!mapa.containsKey(inicio)) throw new IllegalArgumentException("Etapa inicial ausente");
            for (Etapa e : mapa.values()) for (Opcao o : e.opcoes) if (!mapa.containsKey(o.destino)) throw new IllegalArgumentException("Destino inexistente");
            this.etapas = Collections.unmodifiableMap(mapa);
        }
        public boolean ehMulti() { return !gatilhos.isEmpty(); }
        public boolean temBoasVindas() {
            if (!gatilhos.isEmpty()) return gatilhos.stream().anyMatch(g -> g.tipo == TipoEvento.BOAS_VINDAS);
            return tipoGatilho == TipoEvento.BOAS_VINDAS;
        }
    }
    public static final class Evento {
        public final String conta, conversa, remetente, id, texto, enqueteOriginal, extensao;
        public final Origem origem;
        public final TipoEvento tipo;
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
        public String enquetePergunta = "", enqueteTitulo = "";
        public List<String> enqueteOpcoes = List.of();
        /**
         * Dados da chamada (so' nos eventos CHAMADA e CHAMADA_ENCERRADA).
         *
         * `chamadaTipo` vale "audio" ou "video" no call.offer e vazio no call.terminate
         * (a API nao informa o tipo quando a chamada acaba); `chamadaRecusada` e' o
         * AutoRejected do auto-atendimento; `chamadaMotivo` e' o ShutdownCauser que a API
         * manda no call.terminate ("MySelf", "SenderHungUp", "busy"...). O `id` do evento
         * e' o CallID e o `remetente`, quem ligou -- no call.terminate a API nao repete o
         * From: quem ligou vai em TerminatedBy, e' dai que o interpretador lê.
         */
        public String chamadaTipo = "", chamadaMotivo = "";
        public boolean chamadaRecusada = false;
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,System.currentTimeMillis());
        }
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,instante,"",false);
        }
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,instante,extensao,extensaoConfiavel,Double.NaN,Double.NaN,"");
        }
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,instante,extensao,extensaoConfiavel,latitude,longitude,mensagemApagada,"");
        }
        /** Construtor completo: soma a pergunta/titulo/opcoes da enquete votada. */
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada,
                      String statusRespondido, String enquetePergunta, String enqueteTitulo, List<String> enqueteOpcoes) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,instante,
                 extensao,extensaoConfiavel,latitude,longitude,mensagemApagada,statusRespondido);
            // Campos finais: preenchidos aqui, uma unica vez, apenas para o voto.
            this.enquetePergunta=enquetePergunta==null ? "" : enquetePergunta;
            this.enqueteTitulo=enqueteTitulo==null ? "" : enqueteTitulo;
            this.enqueteOpcoes=Collections.unmodifiableList(new ArrayList<>(enqueteOpcoes==null ? List.of() : enqueteOpcoes));
        }
        /** Construtor do evento de chamada: tipo, recusa automatica e motivo do fim. */
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String statusRespondido, String chamadaTipo, boolean chamadaRecusada, String chamadaMotivo) {
            this(conta,conversa,remetente,id,origem,tipo,enviadoPorMim,texto,escolhasEnquete,enqueteOriginal,instante,
                 "",false,Double.NaN,Double.NaN,"",statusRespondido);
            this.chamadaTipo=chamadaTipo==null ? "" : chamadaTipo;
            this.chamadaRecusada=chamadaRecusada;
            this.chamadaMotivo=chamadaMotivo==null ? "" : chamadaMotivo;
        }
        /** Resposta a status: o identificador do status respondido acompanha o evento. */
        public Evento(String conta, String conversa, String remetente, String id, Origem origem, TipoEvento tipo,
                      boolean enviadoPorMim, String texto, List<String> escolhasEnquete, String enqueteOriginal, long instante,
                      String extensao, boolean extensaoConfiavel, double latitude, double longitude, String mensagemApagada,
                      String statusRespondido) {
            this.latitude=latitude; this.longitude=longitude; this.mensagemApagada=Objects.requireNonNull(mensagemApagada);
            this.statusRespondido=Objects.requireNonNull(statusRespondido);
            this.instante=instante;
            this.conta=Objects.requireNonNull(conta); this.conversa=Objects.requireNonNull(conversa);
            this.remetente=Objects.requireNonNull(remetente); this.id=Objects.requireNonNull(id);
            this.origem=Objects.requireNonNull(origem); this.tipo=Objects.requireNonNull(tipo);
            this.enviadoPorMim=enviadoPorMim; this.texto=Objects.requireNonNull(texto);
            this.enqueteOriginal=Objects.requireNonNull(enqueteOriginal);
            this.escolhasEnquete=Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(escolhasEnquete)));
            this.enquetePergunta=""; this.enqueteTitulo=""; this.enqueteOpcoes=List.of();
            // (o construtor do voto preenche estes campos logo depois)
            this.extensao=Objects.requireNonNull(extensao); this.extensaoConfiavel=extensaoConfiavel;
        }
    }
    public static final class Decisao {
        public final String etapa;
        public final List<Acao> acoes;
        public final List<Opcao> opcoes;
        public final boolean encerrado, mostrarMenu;
        public final int posicaoMenu;
        public final String nome;
        private final List<List<Opcao>> grupos;
        private Decisao(Etapa e) { etapa=e.id; acoes=e.acoes; opcoes=e.opcoes; encerrado=e.opcoes.isEmpty(); mostrarMenu=e.mostrarMenu; posicaoMenu=e.posicaoMenu; nome=e.nome; grupos=e.grupos(); }
        /** Uma mensagem por grupo de resposta do card (10/12, 20:30). */
        public List<String> textosMenu() { return Etapa.textosMenu(nome, grupos); }
    }
    private static String normalizar(String s) { return s.trim().toLowerCase(Locale.ROOT); }
    private static boolean compara(String entrada, String alvo, Comparacao modo) {
        String a=normalizar(entrada), b=normalizar(alvo);
        if (b.isEmpty()) return false;
        switch (modo) { case IGUAL: return a.equals(b); case CONTEM: return a.contains(b); case INICIA: return a.startsWith(b); default: return false; }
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
    public static boolean paginaLista(java.util.List<String> opcoes) {
        if (opcoes == null || opcoes.isEmpty() || opcoes.get(0) == null) return false;
        String[] partes = opcoes.get(0).split("\\|", -1);
        return partes.length > 1 && "1".equals(partes[1].trim());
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
    public static Gatilho gatilhoDeEnquete(TipoEvento tipo, Comparacao comparacao, String texto, List<String> formatos) {
        String bruto = texto == null ? "" : texto.trim();
        if (tipo != TipoEvento.RESPONDIDA_ENQUETE || bruto.isEmpty()) return new Gatilho(tipo, comparacao, "", formatos);
        String[] partes = bruto.split("\\|", -1);
        String pergunta = partes.length > 0 ? partes[0].trim() : "";
        String titulo = partes.length > 1 ? partes[1].trim() : "";
        List<String> opcoes = new ArrayList<>();
        if (partes.length > 2) for (String o : partes[2].split(";")) { String t = o.trim(); if (!t.isEmpty()) opcoes.add(t); }
        return new Gatilho(tipo, comparacao, "", formatos, 0, pergunta, titulo, opcoes);
    }
    public static boolean enqueteCasa(MotorFluxo.Evento evento, MotorFluxo.Gatilho g) {
        if (g==null || g.tipo!=TipoEvento.RESPONDIDA_ENQUETE) return false;
        if (!g.enquetePergunta.isEmpty() && !compara(evento.enquetePergunta, g.enquetePergunta, Comparacao.CONTEM)) return false;
        if (!g.enqueteTitulo.isEmpty() && !compara(evento.enqueteTitulo, g.enqueteTitulo, Comparacao.CONTEM)) return false;
        if (!g.enqueteOpcoes.isEmpty()) {
            for (String escolha : evento.escolhasEnquete) {
                for (String aceita : g.enqueteOpcoes) {
                    if (compara(escolha, aceita, Comparacao.IGUAL) || compara(escolha, aceita, Comparacao.CONTEM)) return true;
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
        if (g.tipo==TipoEvento.CHAMADA) { if (evento.tipo!=TipoEvento.CHAMADA) return false; }
        else if (g.tipo==TipoEvento.CHAMADA_ENCERRADA) { if (evento.tipo!=TipoEvento.CHAMADA_ENCERRADA) return false; }
        else if (g.tipo==TipoEvento.CHAMADA_RECUSADA) { if (evento.tipo!=TipoEvento.CHAMADA || !evento.chamadaRecusada) return false; }
        else return false;
        return g.chamadaTipo.isEmpty() || g.chamadaTipo.equals(evento.chamadaTipo);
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
    public static boolean pareceResumo(boolean marcadoGrupo, String titulo, String texto) {
        if (!marcadoGrupo) return false;
        String alvo = texto == null ? "" : texto.trim();
        if (alvo.isEmpty()) alvo = titulo == null ? "" : titulo.trim();
        return soContagem(alvo);
    }

    /** As palavras que uma linha de contagem pode ter, em todo idioma que o WCA fala. */
    private static final Set<String> VOCAB_RESUMO = new HashSet<>(Arrays.asList(
        "novo", "nova", "novos", "novas", "new", "neue", "neues", "nuovo", "nuova", "nuovi", "nuove",
        "nouveau", "nouvelle", "nouvelles", "nouveaux", "новых", "нового", "новые", "nowych", "nowe",
        "mensagem", "mensagens", "message", "messages", "nachricht", "nachrichten", "messaggio", "messaggi",
        "сообщений", "сообщения", "сообщение", "wiadomosci", "wiadomości",
        "notificação", "notificacao", "notificacoes", "notificações", "notification", "notifications",
        "aviso", "avisos", "recado", "recados", "alerta", "alertas",
        "conteúdo", "conteudo", "oculto", "oculta", "ocultos", "ocultas", "hidden", "escondido",
        "mais", "more", "menos", "other", "others", "outros", "outras", "otros", "autres", "andere",
        "altre", "другие", "restantes", "pendentes", "lidas", "não", "nao", "unread", "sem",
        "e", "and", "y", "et", "und", "de", "da", "dos", "das", "le", "la"));

    /** So' estas palavras, sem numero nenhum, ainda assim sao o resumo com conteudo escondido. */
    private static final Set<String> VOCAB_OCULTO = new HashSet<>(Arrays.asList(
        "conte\u00fado", "conteudo", "oculto", "oculta", "ocultos", "ocultas", "ocultar",
        "hidden", "escondido", "escondida"));

    /** A linha inteira e' numero e vocabulario de contagem? */
    private static boolean soContagem(String linha) {
        if (linha.isEmpty()) return true;   // resumo com o conteudo escondido pelo aplicativo
        // StringTokenizer com os sinais escritos por extenso: sem expressao regular, sem
        // escape para o javac recusar. Cada parte ou e' numero, ou tem de estar no vocabulario.
        java.util.StringTokenizer partes = new java.util.StringTokenizer(
                linha.toLowerCase(Locale.ROOT), " \t\u2026.:,;-+()[]{}\"'");
        int vistas = 0;
        boolean temNumero = false, soOculta = true;
        while (partes.hasMoreTokens()) {
            String parte = partes.nextToken();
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
    public static String[] separarContagemDoTitulo(String titulo) {
        String bruto = titulo == null ? "" : titulo;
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
        if (g == null || g.tipo != TipoEvento.NOTIFICACAO) return false;
        if (!g.notificacaoApp.isEmpty() && !g.notificacaoApp.equalsIgnoreCase(pacote == null ? "" : pacote.trim()))
            return false;
        // "So' notificacoes novas": quem posta de novo um aviso que ja estava na tela nao
        // aciona os perfis com a chave ligada. O ouvinte marca o aviso com nova=false; sem a
        // marca (teste, leitura antiga) o aviso vale como novo.
        if (g.notificacaoNovos && "false".equals(campo(campos, "nova"))) return false;
        // O resumo de grupo nao e' mensagem de ninguem: com a chave ligada ele fica de fora.
        // Sem a marca no mapa (leitura antiga, teste) o aviso vale como individual.
        if (g.notificacaoSemGrupo && "true".equals(campo(campos, "grupo"))) return false;
        if (g.texto.isEmpty()) return true;
        String titulo = campo(campos, "titulo"), texto = campo(campos, "texto");
        String alvo;
        if (g.notificacaoCampo.equals("TITULO")) alvo = titulo;
        else if (g.notificacaoCampo.equals("TEXTO")) alvo = texto;
        else alvo = (titulo + " " + texto + " " + campo(campos, "subtexto") + " " + campo(campos, "linhas")).trim();
        if (alvo.trim().isEmpty()) return false;
        return compara(alvo.trim(), g.texto, g.comparacao);
    }
    /** Campo da notificacao; ausente e' texto vazio, nunca null. */
    public static String campo(java.util.Map<String, String> campos, String chave) {
        if (campos == null) return "";
        String v = campos.get(chave);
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
        if (g==null || (g.tipo!=TipoEvento.BOTAO && g.tipo!=TipoEvento.CARROSSEL)) return false;
        if (g.tipo==TipoEvento.CARROSSEL && g.cartao>0) {
            int cartao = cartaoNoEvento>0 ? cartaoNoEvento : cartaoDoClique(selecionado);
            if (cartao != g.cartao) return false;
        }
        if (g.texto.isEmpty()) return true; // qualquer botao
        if (selecionado==null || selecionado.trim().isEmpty()) return false;
        // "id\ntexto": o gatilho pode citar o identificador OU o rótulo.
        for (String parte : selecionado.split("\n")) {
            if (compara(parte, g.texto, Comparacao.IGUAL) || compara(parte, g.texto, Comparacao.CONTEM)) return true;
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
        switch (g.tipo) {
            case QUALQUER: return MENSAGENS.contains(evento.tipo);
            case BOAS_VINDAS: return boasVindasPermitidas && MENSAGENS.contains(evento.tipo);
            case TEXTO: return evento.tipo == TipoEvento.TEXTO && compara(evento.texto, g.texto, g.comparacao);
            case IMAGEM: case AUDIO: case VIDEO: case DOCUMENTO:
                if (evento.tipo != g.tipo) return false;
                if (g.formatos.isEmpty()) return true;
                // Extensão desconhecida ou não confiável jamais aciona um filtro de formato.
                return evento.extensaoConfiavel && g.formatos.contains(canonico(evento.extensao));
            case MIDIA:
                if (!MIDIAS.contains(evento.tipo)) return false;
                if (g.formatos.isEmpty()) return true;
                return evento.extensaoConfiavel && g.formatos.contains(canonico(evento.extensao));
            case BOTAO: return evento.tipo == TipoEvento.BOTAO && botaoCasa(evento.texto, g);
            case CARROSSEL: return evento.tipo == TipoEvento.CARROSSEL && botaoCasa(evento.texto, g);
            case FIGURINHA: case ENQUETE: case LOCALIZACAO: case APAGADA: case RESPONDIDA_STATUS: return evento.tipo == g.tipo;
            case CHAMADA: case CHAMADA_RECUSADA: case CHAMADA_ENCERRADA: return chamadaCasa(evento, g);
            case RESPONDIDA_ENQUETE: return evento.tipo == TipoEvento.RESPONDIDA_ENQUETE && enqueteCasa(evento, g);
            default: return false;
        }
    }
    public static Optional<Decisao> avaliar(Fluxo fluxo, Evento evento, String etapaAtual, String enqueteAguardada) {
        return avaliar(fluxo, evento, etapaAtual, enqueteAguardada, true);
    }
    /** O chamador isola estado por conta + conversa + remetente e só confirma após tratar a entrega. */
    public static Optional<Decisao> avaliar(Fluxo fluxo, Evento evento, String etapaAtual, String enqueteAguardada, boolean boasVindasPermitidas) {
        if (!fluxo.ativo || (evento.enviadoPorMim && !fluxo.incluirProprias) || evento.id.trim().isEmpty() || evento.conta.trim().isEmpty()
            || evento.conversa.trim().isEmpty() || evento.remetente.trim().isEmpty()
            || !fluxo.conta.equals(evento.conta) || (fluxo.origem != Origem.AMBOS && fluxo.origem != evento.origem)) return Optional.empty();
        if (etapaAtual == null) {
            // Clique em botao sozinho nao inicia um perfil que nao o espera: sem esta
            // guarda, QUALQUER perfil (texto, imagem...) seria acionado por um toque.
            // Perfis com o gatilho BOTAO seguem o caminho normal abaixo.
            boolean esperaBotao = fluxo.ehMulti()
                ? fluxo.gatilhos.stream().anyMatch(g -> g.tipo == TipoEvento.BOTAO || g.tipo == TipoEvento.CARROSSEL)
                : fluxo.tipoGatilho == TipoEvento.BOTAO || fluxo.tipoGatilho == TipoEvento.CARROSSEL;
            if ((evento.tipo == TipoEvento.BOTAO || evento.tipo == TipoEvento.CARROSSEL) && !esperaBotao) return Optional.empty();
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
                if (!MENSAGENS.contains(evento.tipo)) return Optional.empty();
            } else if (fluxo.tipoGatilho == TipoEvento.CHAMADA_RECUSADA) {
                // Perfil de gatilho unico: o evento chega como chamada recebida e a recusa
                // automatica do auto-atendimento vai num campo proprio do evento.
                if (evento.tipo != TipoEvento.CHAMADA || !evento.chamadaRecusada) return Optional.empty();
            } else if (evento.tipo != fluxo.tipoGatilho) return Optional.empty();
            // Resposta a status: o texto do gatilho procura no proprio texto respondido; o
            // identificador do status fica em statusRespondido e nao serve de comparacao.
            if (!fluxo.gatilho.isEmpty() && evento.tipo != TipoEvento.RESPONDIDA_STATUS) {
                boolean corresponde = evento.tipo == TipoEvento.RESPONDIDA_ENQUETE
                    ? enqueteCasa(evento, gatilhoDeEnquete(TipoEvento.RESPONDIDA_ENQUETE, fluxo.comparacao, fluxo.gatilho, List.of()))
                    : (evento.tipo == TipoEvento.BOTAO || evento.tipo == TipoEvento.CARROSSEL)
                        ? botaoCasa(evento.texto, new Gatilho(evento.tipo, fluxo.comparacao, fluxo.gatilho, List.of()))
                        : compara(evento.texto, fluxo.gatilho, fluxo.comparacao);
                if (!corresponde) return Optional.empty();
            }
            return Optional.of(new Decisao(fluxo.etapas.get(fluxo.inicio)));
        }
        Etapa atual = fluxo.etapas.get(etapaAtual);
        if (atual == null) return Optional.empty(); // não reiniciar silenciosamente um fluxo alterado
        // Um voto só pode avançar o menu da enquete efetivamente enviada nesta sessão.
        if (evento.tipo == TipoEvento.RESPONDIDA_ENQUETE && (enqueteAguardada == null || enqueteAguardada.trim().isEmpty()
            || !enqueteAguardada.equals(evento.enqueteOriginal))) return Optional.empty();
        // O texto do menu pode chegar como mensagem ou como voto na enquete enviada nesta etapa.
        List<String> respostas = evento.tipo == TipoEvento.TEXTO ? Collections.singletonList(evento.texto)
            : evento.tipo == TipoEvento.RESPONDIDA_ENQUETE ? evento.escolhasEnquete
            // Clique em botao tambem escolhe ramo: o texto e o ID enviados pelo
            // cliente entram na comparacao com as respostas do bloco.
            : evento.tipo == TipoEvento.BOTAO || evento.tipo == TipoEvento.CARROSSEL ? Collections.singletonList(evento.texto)
            : evento.tipo == TipoEvento.LINK ? Collections.singletonList(evento.texto) : Collections.emptyList();
        // O menu de localizacao mostra as coordenadas em vez de opcoes e nao escolhe ramo.
        Set<String> destinos = new HashSet<>();
        if (atual.temLocalizacao()) return Optional.empty();
        // Clique de botao: "id\ntexto" -- cada parte pode ser a resposta do menu.
        List<String> candidatos = new ArrayList<>();
        for (String r : respostas) { candidatos.add(r); if (r.indexOf('\n')>=0) for (String parte : r.split("\n")) candidatos.add(parte); }
        for (String r : candidatos) for (Opcao o : atual.opcoes) if (compara(r, o.resposta, Comparacao.IGUAL)) destinos.add(o.destino);
        // Dentro de um caminho, uma resposta do bloco que o originou continua valendo: é o menu
        // principal que o cliente está respondendo. Sem isso o atendimento travava em "aguardando".
        if (destinos.size() != 1) {
            Set<String> origens = origensDoCaminho(fluxo, etapaAtual);
            Set<String> doMenu = new HashSet<>();
            for (String id : origens) {
                Etapa menu = fluxo.etapas.get(id);
                if (menu == null) continue;
                for (String r : candidatos) for (Opcao o : menu.opcoes) if (compara(r, o.resposta, Comparacao.IGUAL)) doMenu.add(o.destino);
            }
            // Ambiguidade (mais de um destino possível) nunca escolhe um ramo por conta própria.
            if (destinos.isEmpty() && doMenu.size() == 1) destinos = doMenu;
        }
        if (destinos.size() != 1) return Optional.empty(); // múltiplas escolhas incompatíveis não seguem um ramo arbitrário
        return Optional.of(new Decisao(fluxo.etapas.get(destinos.iterator().next())));
    }
    /** Blocos do fluxo que possuem uma resposta levando ao caminho informado, subindo até a raiz. */
    private static Set<String> origensDoCaminho(Fluxo fluxo, String caminho) {
        Set<String> origens = new LinkedHashSet<>();
        Set<String> visitados = new HashSet<>();
        String atual = caminho;
        while (atual != null && visitados.add(atual)) {
            String alvo = atual;
            String pai = null;
            for (Etapa e : fluxo.etapas.values()) for (Opcao o : e.opcoes) if (o.destino.equals(alvo)) { pai = e.id; break; }
            if (pai == null) break;
            Etapa etapaPai = fluxo.etapas.get(pai);
            if (etapaPai != null && !etapaPai.opcoes.isEmpty()) origens.add(pai);
            atual = pai;
        }
        return origens;
    }
}
