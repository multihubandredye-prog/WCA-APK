package com.wca.independente.tarefas;

import com.wca.independente.tarefas.FiltroOrigens;
import com.wca.independente.tarefas.MotorFluxo;
import java.util.*;

/**
 * Tarefas avulsas, sem perfil e sem gatilho: a mesma açao do editor de perfis,
 * disparada na hora para uma lista de destinatários. Núcleo puro: não grava,
 * não fala com a rede e não conhece Android, para poder ser testado aqui.
 */
public final class ExecucaoTarefas {
    private ExecucaoTarefas() {}

    public enum Tipo { TEXTO, IMAGEM, AUDIO, VIDEO, DOCUMENTO, ENQUETE, LINK, LOCALIZACAO, APAGAR, APAGAR_STATUS, APAGAR_STATUS_ID,
        /** Publica no status do proprio numero (status@broadcast). */
        STATUS_TEXTO, STATUS_IMAGEM, STATUS_VIDEO,
        /** Responde a um status de outra pessoa citando o identificador dele. */
        RESPONDER_STATUS,
        /** Tarefas da referencia que nao enviam mensagem: foto do numero e fotos da agenda. */
        OBTER_AVATAR, ADICIONAR_AVATAR_AGENDA, REMOVER_AVATAR_AGENDA,
        /** Grupos: criar grupo com participantes e promover administradores. */
        CRIAR_GRUPO, GERENCIAR_ADMIN,
        /** Grupo existente: foto, nome, modo anuncio e sair do grupo (eliminar). */
        GRUPO_IMAGEM, GRUPO_NOME, GRUPO_ANUNCIO, GRUPO_SAIR,
        /** 038 e 039: bloqueio de edicao e topico (descricao) do grupo. */
        GRUPO_RESTRICAO, GRUPO_TOPICO,
        /** Conversa: fixar no topo (047) e mensagens temporarias (048). */
        FIXAR_CONVERSA, MENSAGEM_TEMPORARIA,
        /** Conta: nome exibido no WhatsApp e marcar mensagem como lida. */
        PERFIL_NOME, MARCAR_LIDA,
        /** Mensagem com botões interativos (POST /send/buttons). */
        BOTOES_INTERATIVOS,
        /** Lista interativa (POST /send/list): secoes com linhas. */
        LISTA_INTERATIVA,
        /** Cartao Pix (POST /send/pix-card): imagem + botao de copiar a chave. */
        PIX_CARD,
        /** Mencao fantasma (POST /send/message com "mentions"). */
        MENCAO_FANTASMA,
        /** Carrossel de imagens (POST /send/carousel): de 2 a 10 imagens. */
        CARROSSEL,
        /** Chamada (POST /send/call): toca o número e toca um áudio quando atendem. */
        CHAMADA }

    /** Linha da lista interativa: os mesmos limites da API em /send/list. */
    public static final int MAX_TITULO_LINHA = 24;
    public static final int MAX_DESCRICAO_LINHA = 72;
    public static final int MAX_LINHAS_LISTA = 30;

    /** Limite de contatos/grupos numa consulta de avatar (a lista da aba aceita 100). */
    public static final int MAX_ALVOS_AVATAR = 100;
    /** Botoes por mensagem interativa (o mesmo limite da API). */
    public static final int MAX_BOTOES = 3;
    /** Titulo de botao: a API corta em 20 caracteres. */
    public static final int MAX_TITULO_BOTAO = 20;

    /** Um destinatário: número, LID ou grupo, já normalizado pelo catálogo. */
    public static final class Destinatario {
        public final String jid, rotulo;
        public Destinatario(String jid, String rotulo) {
            this.jid = Objects.requireNonNull(jid); this.rotulo = rotulo == null ? "" : rotulo;
            requireJid(jid);
        }
    }

    /** Rascunho: identificador temporário é o token da mídia importada (32 hex) ou vazio. */
    public static final class Acao {
        public final Tipo tipo;
        public final String conteudo;
        public final List<String> opcoes;
        public final String legenda;
        public final boolean visualizacaoUnica, comprimir, encaminhada;
        public final int duracaoSegundos, digitandoSegundos, encerramentoMinutos;
        public final boolean localizacaoAtual;
        public final String latitude, longitude;
        public final String statusId;
        /** Várias mídias na MESMA tarefa (a galeria da aba avulsa); vazio usa só o conteudo. */
        public final List<String> midias;
        public final List<String> legendas;
        /**
         * 031 com contatos/grupos escolhidos: cada alvo e um JID (numero, @lid ou
         * grupo). Vazio consulta so o numero digitado em conteudo.
         */
        public final List<String> alvos;
        /**
         * Cabecalho da mensagem com botoes: imagem (token de 32 hex da galeria ou
         * URL http(s)), titulo e rodape. Nas outras tarefas ficam vazios.
         */
        public final String imagemBotoes, tituloBotoes, rodapeBotoes;

        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId) {
            this(tipo, conteudo, opcoes, legenda, visualizacaoUnica, comprimir, encaminhada,
                 duracaoSegundos, digitandoSegundos, encerramentoMinutos, localizacaoAtual, latitude, longitude, statusId,
                 List.of(), List.of());
        }

        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId,
                    List<String> midias, List<String> legendas) {
            this(tipo, conteudo, opcoes, legenda, visualizacaoUnica, comprimir, encaminhada, duracaoSegundos,
                 digitandoSegundos, encerramentoMinutos, localizacaoAtual, latitude, longitude, statusId,
                 midias, legendas, List.of());
        }

        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId,
                    List<String> midias, List<String> legendas, List<String> alvos) {
            this(tipo, conteudo, opcoes, legenda, visualizacaoUnica, comprimir, encaminhada, duracaoSegundos,
                 digitandoSegundos, encerramentoMinutos, localizacaoAtual, latitude, longitude, statusId,
                 midias, legendas, alvos, "", "", "");
        }

        /** Completo + cabecalho dos botoes interativos (imagem, titulo e rodape). */
        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId,
                    List<String> midias, List<String> legendas, List<String> alvos,
                    String imagemBotoes, String tituloBotoes, String rodapeBotoes) {
            this(tipo, conteudo, opcoes, legenda, visualizacaoUnica, comprimir, encaminhada, duracaoSegundos,
                 digitandoSegundos, encerramentoMinutos, localizacaoAtual, latitude, longitude, statusId,
                 midias, legendas, alvos, imagemBotoes, tituloBotoes, rodapeBotoes,
                 "", "", List.of(), "", "", List.of());
        }

        /** Completo sem os campos da chamada: as tarefas antigas seguem com 26 argumentos. */
        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId,
                    List<String> midias, List<String> legendas, List<String> alvos,
                    String imagemBotoes, String tituloBotoes, String rodapeBotoes,
                    String pixTitular, String pixTipoChave, List<String> mencoes,
                    String carrosselImagens, String carrosselBotao, List<String> carrosselTitulos) {
            this(tipo, conteudo, opcoes, legenda, visualizacaoUnica, comprimir, encaminhada, duracaoSegundos,
                 digitandoSegundos, encerramentoMinutos, localizacaoAtual, latitude, longitude, statusId,
                 midias, legendas, alvos, imagemBotoes, tituloBotoes, rodapeBotoes,
                 pixTitular, pixTipoChave, mencoes, carrosselImagens, carrosselBotao, carrosselTitulos, 0, "");
        }

        /** Completo + campos da chamada (duracao maxima e URL publica do audio). */
        public Acao(Tipo tipo, String conteudo, List<String> opcoes, String legenda, boolean visualizacaoUnica,
                    boolean comprimir, boolean encaminhada, int duracaoSegundos, int digitandoSegundos,
                    int encerramentoMinutos, boolean localizacaoAtual, String latitude, String longitude, String statusId,
                    List<String> midias, List<String> legendas, List<String> alvos,
                    String imagemBotoes, String tituloBotoes, String rodapeBotoes,
                    String pixTitular, String pixTipoChave, List<String> mencoes,
                    String carrosselImagens, String carrosselBotao, List<String> carrosselTitulos,
                    int chamadaDuracao, String chamadaAudioUrl) {
            this.tipo = Objects.requireNonNull(tipo);
            this.conteudo = conteudo == null ? "" : conteudo;
            this.opcoes = Collections.unmodifiableList(new ArrayList<>(opcoes == null ? List.of() : opcoes));
            this.legenda = legenda == null ? "" : legenda;
            this.visualizacaoUnica = visualizacaoUnica; this.comprimir = comprimir; this.encaminhada = encaminhada;
            if (duracaoSegundos < 0 || duracaoSegundos > 90) throw new IllegalArgumentException("Duração inválida");
            if (digitandoSegundos < 0 || digitandoSegundos > 30) throw new IllegalArgumentException("Tempo digitando inválido");
            this.duracaoSegundos = duracaoSegundos; this.digitandoSegundos = digitandoSegundos;
            if (encerramentoMinutos < 0 || encerramentoMinutos > MotorFluxo.MAX_ENCERRAMENTO_MINUTOS) throw new IllegalArgumentException("Prazo da enquete inválido");
            if (encerramentoMinutos > 0 && tipo != Tipo.ENQUETE) throw new IllegalArgumentException("Prazo só existe em enquete");
            this.encerramentoMinutos = encerramentoMinutos;
            this.localizacaoAtual = localizacaoAtual; this.latitude = latitude == null ? "" : latitude; this.longitude = longitude == null ? "" : longitude;
            this.statusId = statusId == null ? "" : statusId;
            this.midias = Collections.unmodifiableList(new ArrayList<>(midias == null ? List.of() : midias));
            this.legendas = Collections.unmodifiableList(new ArrayList<>(legendas == null ? List.of() : legendas));
            // Cabecalho da mensagem interativa: botoes, lista e cartao Pix compartilham
            // os mesmos campos (titulo, rodape e imagem de cabecalho). O carrossel tem
            // imagens proprias e por isso NAO entra aqui.
            boolean botoes = tipo == Tipo.BOTOES_INTERATIVOS || tipo == Tipo.LISTA_INTERATIVA || tipo == Tipo.PIX_CARD;
            this.imagemBotoes = botoes && imagemBotoes != null ? imagemBotoes.trim() : "";
            this.tituloBotoes = botoes && tituloBotoes != null ? tituloBotoes.trim() : "";
            this.rodapeBotoes = botoes && rodapeBotoes != null ? rodapeBotoes.trim() : "";
            if (!this.imagemBotoes.isEmpty() && !(this.imagemBotoes.matches("[a-f0-9]{32}")
                || this.imagemBotoes.matches("(?i)^https?://\\S{3,}$"))) throw new IllegalArgumentException("Imagem do cabeçalho inválida");
            if (this.tituloBotoes.length() > 60 || this.rodapeBotoes.length() > 60)
                throw new IllegalArgumentException("Título ou rodapé longo demais");
            this.alvos = Collections.unmodifiableList(new ArrayList<>(alvos == null ? List.of() : alvos));
            if (this.midias.size() > 30) throw new IllegalArgumentException("Mídias demais");
            if (this.legendas.size() > this.midias.size()) throw new IllegalArgumentException("Legendas demais");
            for (String m : this.midias) if (m == null || !m.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Mídia inválida");
            // Campos proprios das tarefas novas (ver os getters abaixo).
            this.pixTitular = pixTitular == null ? "" : pixTitular.trim();
            this.pixTipoChave = pixTipoChave == null ? "" : pixTipoChave.trim();
            this.mencoes = Collections.unmodifiableList(new ArrayList<>(mencoes == null ? List.of() : mencoes));
            this.carrosselImagens = tipo == Tipo.CARROSSEL && carrosselImagens != null ? carrosselImagens.trim() : "";
            this.carrosselBotao = tipo == Tipo.CARROSSEL && carrosselBotao != null ? carrosselBotao.trim() : "";
            this.carrosselTitulos = Collections.unmodifiableList(new ArrayList<>(carrosselTitulos == null ? List.of() : carrosselTitulos));
            // Chamada: `conteudo' guarda o token do arquivo escolhido (vazio = so tocar
            // ou audio por URL), `chamadaDuracao' e o teto em segundos e a URL publica
            // e' a outra fonte possivel de audio.
            boolean deChamada = tipo == Tipo.CHAMADA;
            this.chamadaDuracao = deChamada ? chamadaDuracao : 0;
            this.chamadaAudioUrl = deChamada && chamadaAudioUrl != null ? chamadaAudioUrl.trim() : "";
            validar();
        }

        /**
         * Cartao Pix: nome do titular e tipo da chave. Sao apresentacao (vao no corpo
         * do cartao); a chave continua em `conteudo` e e' o que o botao copia.
         */
        public String pixTitular = "", pixTipoChave = "";
        /** Mencao fantasma: telefones/JIDs mencionados sem aparecer no texto. */
        public java.util.List<String> mencoes = java.util.List.of();
        /** Carrossel: caminhos separados por virgula, rotulo do botao e titulos. */
        public String carrosselImagens = "", carrosselBotao = "";
        public java.util.List<String> carrosselTitulos = java.util.List.of();
        /** Chamada: duracao maxima em segundos (0 = o padrao da API) e URL do audio. */
        public int chamadaDuracao = 0;
        public String chamadaAudioUrl = "";

        /** Tokens a enviar nesta tarefa: a lista da galeria ou, sem ela, o token unico. */
        public List<String> tokensMidia() {
            // Chamada: o token em `conteudo' e' o audio que vai TOCAR durante a chamada,
            // nao uma mensagem a enviar. Listar aqui faria a tela discar de novo.
            if (tipo == Tipo.CHAMADA) return List.of();
            if (!midias.isEmpty()) return midias;
            return conteudo.isEmpty() ? List.of() : List.of(conteudo);
        }
        /** Legenda que acompanha o token na posicao indicada. */
        public String legendaDe(int posicao) {
            if (!midias.isEmpty() && posicao >= 0 && posicao < legendas.size()) {
                String l = legendas.get(posicao);
                return l == null ? "" : l;
            }
            return posicao <= 0 ? legenda : "";
        }

        private void validar() {
            switch (tipo) {
                case TEXTO:
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 5000) throw new IllegalArgumentException("Mensagem vazia");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Texto sem opções");
                    break;
                case IMAGEM: case AUDIO: case VIDEO: case DOCUMENTO:
                    if (!this.conteudo.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Mídia não importada");
                    if (this.legenda.length() > 5000) throw new IllegalArgumentException("Legenda longa");
                    break;
                case ENQUETE:
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 200) throw new IllegalArgumentException("Pergunta inválida");
                    if (this.opcoes.size() < 2 || this.opcoes.size() > 12) throw new IllegalArgumentException("A enquete precisa de 2 a 12 opções");
                    for (String o : this.opcoes) if (o == null || o.trim().isEmpty() || o.length() > 200) throw new IllegalArgumentException("Opção da enquete inválida");
                    break;
                case LINK:
                    if (!this.conteudo.matches("(?i)^(https?://|www\\.)\\S{3,}$")) throw new IllegalArgumentException("Link inválido");
                    break;
                case LOCALIZACAO:
                    if (this.localizacaoAtual) { if (!this.latitude.isEmpty() || !this.longitude.isEmpty()) throw new IllegalArgumentException("Localização atual sem coordenadas"); }
                    else {
                        double lat = numero(this.latitude), lon = numero(this.longitude);
                        if (Math.abs(lat) > 90 || Math.abs(lon) > 180) throw new IllegalArgumentException("Coordenadas fora da faixa");
                    }
                    break;
                case APAGAR:
                    if (!this.conteudo.matches("PROPRIA|ID")) throw new IllegalArgumentException("Alvo de exclusão inválido");
                    if (this.conteudo.equals("ID") && !this.statusId.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Informe o identificador da mensagem");
                    if (this.conteudo.equals("PROPRIA") && !this.statusId.isEmpty()) throw new IllegalArgumentException("Alvo sem identificador");
                    break;
                case APAGAR_STATUS:
                    if (!this.statusId.isEmpty()) throw new IllegalArgumentException("Status completo sem identificador");
                    break;
                case APAGAR_STATUS_ID:
                    if (!this.statusId.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Informe o identificador do status");
                    break;
                case STATUS_TEXTO:
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 5000) throw new IllegalArgumentException("Status vazio");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Status de texto sem opções");
                    break;
                case STATUS_IMAGEM: case STATUS_VIDEO:
                    if (!this.conteudo.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Mídia do status não importada");
                    if (this.legenda.length() > 5000) throw new IllegalArgumentException("Legenda longa");
                    break;
                case RESPONDER_STATUS:
                    if (!this.statusId.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Informe o identificador do status");
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 5000) throw new IllegalArgumentException("Resposta vazia");
                    break;
                // 031 / 029 / 030: consultas que nao enviam mensagem. Sem elas no switch,
                // o construtor caia no default e recusava tudo com "Tipo não suportado" —
                // o mesmo erro que aparecia ao salvar e ao disparar a consulta.
                case OBTER_AVATAR:
                    // 031: o numero e opcional quando a tarefa traz contatos/grupos escolhidos.
                    if (!this.conteudo.isEmpty() && !this.conteudo.matches("[0-9]{5,20}")) throw new IllegalArgumentException("Número do avatar inválido");
                    for (String alvo : this.alvos) requireJid(alvo);
                    if (this.conteudo.isEmpty() && this.alvos.isEmpty()) throw new IllegalArgumentException("Informe o número ou escolha contatos e grupos do avatar");
                    if (this.alvos.size() > MAX_ALVOS_AVATAR) throw new IllegalArgumentException("Contatos demais para o avatar");
                    break;
                case ADICIONAR_AVATAR_AGENDA:
                    if (!this.conteudo.isEmpty() && !this.conteudo.equals("SO_SEM_FOTO")) throw new IllegalArgumentException("Modo da agenda inválido");
                    break;
                case REMOVER_AVATAR_AGENDA:
                    if (!this.conteudo.isEmpty()) throw new IllegalArgumentException("Remover fotos sem texto");
                    break;
                case CRIAR_GRUPO:
                    // Nome do grupo em conteudo; participantes em alvos. A opcao ADMIN
                    // marca quem entra promovido (a tela manda a lista final).
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 100) throw new IllegalArgumentException("Informe o nome do grupo");
                    if (this.alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um participante");
                    if (this.alvos.size() > MotorFluxo.MAX_PARTICIPANTES_GRUPO) throw new IllegalArgumentException("Participantes demais para o grupo");
                    for (String alvo : this.alvos) MotorFluxo.requireParticipante(alvo);
                    // ADMIN:<jid>: quem entra promovido. Precisa estar entre os alvos.
                    for (String o : this.opcoes) {
                        if (!o.startsWith("ADMIN:")) throw new IllegalArgumentException("Opção do grupo inválida");
                        String quem = o.substring(6);
                        MotorFluxo.requireParticipante(quem);
                        if (!this.alvos.contains(quem)) throw new IllegalArgumentException("Administrador fora da lista de participantes");
                    }
                    break;
                case GERENCIAR_ADMIN:
                    // alvos.get(0) e o grupo; o resto sao os participantes promovidos.
                    if (!this.conteudo.isEmpty()) throw new IllegalArgumentException("Promover administradores nao usa texto");
                    // Sem os jids o size ainda nao conta o grupo (o app junta depois);
                    // por isso a exigencia minima e so ter pelo menos um participante.
                    if (this.alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um participante");
                    if (this.alvos.size() > MotorFluxo.MAX_ADMINS_GRUPO + 1) throw new IllegalArgumentException("Administradores demais");
                    int inicio = 0;
                    if (this.alvos.get(0).endsWith("@g.us")) { MotorFluxo.requireGrupo(this.alvos.get(0)); inicio = 1; }
                    for (int i = inicio; i < this.alvos.size(); i++) MotorFluxo.requireParticipante(this.alvos.get(i));
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Opção de administrador inválida");
                    break;
                case GRUPO_NOME:
                    // Nome novo em conteudo; o grupo alvo em alvos[0].
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha o grupo");
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 100) throw new IllegalArgumentException("Informe o novo nome do grupo");
                    break;
                case GRUPO_IMAGEM:
                    // conteudo vazio = remover a foto; com token = trocar por essa imagem.
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha o grupo");
                    if (!this.conteudo.isEmpty() && !this.conteudo.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Imagem do grupo inválida");
                    break;
                case GRUPO_ANUNCIO:
                    // "1" liga (so administradores falam), "0" desliga.
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha o grupo");
                    if (!this.conteudo.equals("1") && !this.conteudo.equals("0")) throw new IllegalArgumentException("Escolha ativar ou desativar o modo anúncio");
                    break;
                case GRUPO_TOPICO:
                    // "1" define o topicо em conteudo; "0" remove (conteudo vazio).
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha o grupo");
                    if (this.conteudo.length() > 512) throw new IllegalArgumentException("Tópico muito longo");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Opções inesperadas");
                    break;
                case GRUPO_RESTRICAO:
                    // "1" bloqueia a edição das informações do grupo; "0" libera.
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha o grupo");
                    if (!this.conteudo.equals("1") && !this.conteudo.equals("0"))
                        throw new IllegalArgumentException("Escolha bloquear ou desbloquear");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Opções inesperadas");
                    break;
                case GRUPO_SAIR:
                    // Pode haver mais de um grupo: alvos guarda todos (ver grupoDeSaida()).
                    if (!temGrupo()) throw new IllegalArgumentException("Escolha ao menos um grupo");
                    for (String alvo : this.alvos) MotorFluxo.requireGrupo(alvo);
                    if (this.opcoes.size() > 1) throw new IllegalArgumentException("Opções demais para eliminar grupos");
                    if (!this.opcoes.isEmpty() && !this.opcoes.get(0).equals("APAGAR_HISTORICO")) throw new IllegalArgumentException("Opção de eliminar grupo inválida");
                    break;
                case PERFIL_NOME:
                    // Nome exibido no WhatsApp: usa a conta do proprio dispositivo.
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 139) throw new IllegalArgumentException("Informe o novo nome do perfil");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("Nome do perfil sem opções");
                    if (!this.alvos.isEmpty()) throw new IllegalArgumentException("Nome do perfil sem alvos");
                    break;
                case FIXAR_CONVERSA:
                    // 047: "1" fixa, "0" desafixa. Os contatos/grupos vao em alvos.
                    if (!this.conteudo.equals("1") && !this.conteudo.equals("0")) throw new IllegalArgumentException("Escolha fixar ou desafixar a conversa");
                    if (this.alvos.size() > MAX_ALVOS_AVATAR) throw new IllegalArgumentException("Contatos demais para fixar");
                    for (String alvo : this.alvos) requireJid(alvo);
                    break;
                case MENSAGEM_TEMPORARIA:
                    // 048: mesmos valores aceitos pela API (segundos).
                    if (!this.conteudo.equals("0") && !this.conteudo.equals("86400") && !this.conteudo.equals("604800") && !this.conteudo.equals("7776000"))
                        throw new IllegalArgumentException("Duração das mensagens temporárias inválida");
                    if (this.alvos.size() > MAX_ALVOS_AVATAR) throw new IllegalArgumentException("Contatos demais para mensagens temporárias");
                    for (String alvo : this.alvos) requireJid(alvo);
                    break;
                case MARCAR_LIDA:
                    // O identificador e opcional: vazio usa a mensagem que acionou o perfil.
                    // Os alvos podem chegar depois (o app junta as listas antes de chamar).
                    if (!this.conteudo.isEmpty() && !this.conteudo.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Identificador da mensagem inválido");
                    if (this.alvos.size() > MAX_ALVOS_AVATAR) throw new IllegalArgumentException("Contatos demais para marcar como lida");
                    for (String alvo : this.alvos) requireJid(alvo);
                    break;
                case BOTOES_INTERATIVOS: {
                    // Mensagem com botoes: `conteudo` e' o corpo (1..1024) e cada
                    // opcao tem o formato tipo|titulo|identificador|valor.
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 1024)
                        throw new IllegalArgumentException("Escreva o texto da mensagem com botões");
                    if (this.opcoes.size() < 1 || this.opcoes.size() > MAX_BOTOES)
                        throw new IllegalArgumentException("A mensagem aceita de 1 a 3 botões");
                    Set<String> ids = new LinkedHashSet<>();
                    for (String opcao : this.opcoes) {
                        String[] partes = opcao == null ? new String[0] : opcao.split("\\|", -1);
                        if (partes.length < 2) throw new IllegalArgumentException("Botão em formato inválido");
                        String tipoBotao = partes[0].trim().toLowerCase(Locale.ROOT);
                        String titulo = partes[1].trim();
                        if (titulo.isEmpty() || titulo.length() > MAX_TITULO_BOTAO)
                            throw new IllegalArgumentException("O título do botão deve ter de 1 a 20 caracteres");
                        String identificador = partes.length > 2 ? partes[2].trim() : "";
                        String valor = partes.length > 3 ? partes[3].trim() : "";
                        switch (tipoBotao) {
                            case "reply": {
                                // Sem id, a API devolve o proprio titulo no clique.
                                String id = identificador.isEmpty() ? titulo : identificador;
                                if (!ids.add(id)) throw new IllegalArgumentException("Dois botões de resposta com o mesmo identificador");
                                break;
                            }
                            case "cta_url":
                                if (!valor.matches("(?i)^https?://\\S{3,}$")) throw new IllegalArgumentException("O botão de link precisa de um endereço http(s)");
                                break;
                            case "cta_call":
                                if (!valor.matches("[0-9]{5,20}")) throw new IllegalArgumentException("O botão de telefone precisa do número só com dígitos");
                                break;
                            case "copy":
                                if (valor.isEmpty() || valor.length() > 200) throw new IllegalArgumentException("O botão de copiar precisa do código (até 200 caracteres)");
                                break;
                            default: throw new IllegalArgumentException("Tipo de botão inválido: " + tipoBotao);
                        }
                    }
                    if (this.alvos.size() > 100) throw new IllegalArgumentException("Destinatários demais");
                    break;
                }
                case LISTA_INTERATIVA: {
                    // Lista (POST /send/list): `conteudo` e' a mensagem; opcoes[0] e' o
                    // botao ("rotulo" ou "rotulo|1|Ver mais") e as demais sao linhas
                    // "titulo|descricao|row_id". Sem este case a tarefa caia no default
                    // e TODO envio de lista morria com "Tipo não suportado" (print 23:56).
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 1024)
                        throw new IllegalArgumentException("Escreva o texto da mensagem da lista");
                    if (this.opcoes.isEmpty())
                        throw new IllegalArgumentException("A lista precisa do botão que abre as opções");
                    // O ListMessage do WhatsApp nao tem imagem de cabecalho.
                    if (!this.imagemBotoes.isEmpty())
                        throw new IllegalArgumentException("A lista não tem imagem de cabeçalho");
                    int linhas = 0;
                    Set<String> ids = new LinkedHashSet<>();
                    for (int i = 0; i < this.opcoes.size(); i++) {
                        String[] partes = this.opcoes.get(i) == null ? new String[0] : this.opcoes.get(i).split("\\|", -1);
                        if (i == 0) {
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
                        if (id.length() > 200 || !ids.add(id))
                            throw new IllegalArgumentException("Duas linhas da lista com o mesmo identificador");
                        linhas++;
                    }
                    if (linhas < 1) throw new IllegalArgumentException("A lista precisa de ao menos uma linha");
                    if (linhas > MAX_LINHAS_LISTA && !MotorFluxo.paginaLista(this.opcoes))
                        throw new IllegalArgumentException("Acima de 30 linhas ative a paginação");
                    break;
                }
                case PIX_CARD:
                    // Cartao Pix (POST /send/pix-card): a chave vai em `conteudo` e a
                    // imagem do cabecalho e' obrigatoria; o botao de copiar e' da API.
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 200)
                        throw new IllegalArgumentException("Informe a chave Pix (até 200 caracteres)");
                    if (this.imagemBotoes.isEmpty())
                        throw new IllegalArgumentException("O cartão Pix precisa de uma imagem");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("O cartão Pix não usa linhas");
                    // Nome do titular e tipo da chave sao opcionais e so' de apresentacao.
                    if (this.pixTitular.length() > 60 || this.pixTipoChave.length() > 40)
                        throw new IllegalArgumentException("Titular ou tipo da chave longo demais");
                    break;
                case MENCAO_FANTASMA: {
                    // POST /send/message: a mensagem e' `conteudo` e as pessoas vao em
                    // `mentions`. "@everyone" marca todos os participantes do grupo.
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 4096)
                        throw new IllegalArgumentException("Escreva a mensagem da menção");
                    if (this.mencoes.isEmpty())
                        throw new IllegalArgumentException("Escolha quem será mencionado (ou @everyone)");
                    for (String m : this.mencoes) {
                        if (m == null || m.trim().isEmpty() || m.length() > 200)
                            throw new IllegalArgumentException("Menção vazia");
                        if (!m.equals("@everyone") && !m.replaceAll("\\D", "").matches("[0-9]{5,20}"))
                            throw new IllegalArgumentException("Menção precisa do número completo (DDI + DDD + número)");
                    }
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("A menção não usa linhas");
                    break;
                }
                case CHAMADA: {
                    // POST /send/call: o numero discado e' o destinatario da tela (ou a
                    // conversa que acionou o perfil). `conteudo' e o token do arquivo da
                    // galeria e a URL publica e' a outra fonte possivel -- sem nenhuma das
                    // duas a chamada apenas toca, que e' o uso principal (a API gera
                    // silencio e desliga no fim da duracao).
                    if (!this.conteudo.isEmpty() && !this.conteudo.matches("[a-f0-9]{32}"))
                        throw new IllegalArgumentException("Escolha um arquivo de áudio ou deixe a chamada sem áudio");
                    if (!this.chamadaAudioUrl.isEmpty() && !this.chamadaAudioUrl.matches("(?i)^https?://\\S{3,}$"))
                        throw new IllegalArgumentException("A URL do áudio precisa começar com http:// ou https://");
                    if (!this.conteudo.isEmpty() && !this.chamadaAudioUrl.isEmpty())
                        throw new IllegalArgumentException("Escolha um arquivo de áudio ou uma URL, não os dois");
                    if (this.chamadaDuracao < 0 || this.chamadaDuracao > 600)
                        throw new IllegalArgumentException("A chamada dura de 1 a 600 segundos");
                    // A API nao aceita texto nem legenda na chamada: nada de mensagem.
                    if (!this.legenda.isEmpty() || !this.midias.isEmpty() || !this.legendas.isEmpty()
                        || !this.opcoes.isEmpty() || !this.alvos.isEmpty() || !this.statusId.isEmpty()
                        || visualizacaoUnica || comprimir || encaminhada || localizacaoAtual
                        || !this.latitude.isEmpty() || !this.longitude.isEmpty()
                        || duracaoSegundos > 0 || digitandoSegundos > 0 || encerramentoMinutos > 0)
                        throw new IllegalArgumentException("A chamada não usa mensagem nem legenda");
                    break;
                }
                case CARROSSEL: {
                    // POST /send/carousel: 2 a 10 imagens PNG/JPEG em caminhos separados
                    // por virgula; o rotulo do botao vale para todos os cartoes.
                    if (this.conteudo.trim().isEmpty() || this.conteudo.length() > 1024)
                        throw new IllegalArgumentException("Escreva o texto do carrossel");
                    java.util.List<String> caminhos = new java.util.ArrayList<>();
                    for (String c : this.carrosselImagens.split(",")) if (!c.trim().isEmpty()) caminhos.add(c.trim());
                    if (caminhos.size() < 2 || caminhos.size() > MotorFluxo.MAX_IMAGENS_CARROSSEL)
                        throw new IllegalArgumentException("O carrossel precisa de 2 a 10 imagens");
                    // Tres origens: token da galeria do app (32 hex), caminho absoluto
                    // do celular que a API consegue abrir, ou URL. Nao misturar token
                    // com caminho: o envio da galeria sobe TODAS em multipart.
                    int daGaleria = 0;
                    for (String c : caminhos) {
                        if (c.matches("[a-f0-9]{32}")) { daGaleria++; continue; }
                        // A API do carrossel nao baixa link: so' caminho do celular.
                        String baixo = c.toLowerCase(java.util.Locale.ROOT);
                        boolean caminho = c.startsWith("/") && (baixo.endsWith(".png") || baixo.endsWith(".jpg") || baixo.endsWith(".jpeg"));
                        if (!caminho)
                            throw new IllegalArgumentException("As imagens do carrossel precisam ser PNG ou JPEG da galeria ou um caminho do celular");
                    }
                    if (daGaleria > 0 && daGaleria != caminhos.size())
                        throw new IllegalArgumentException("Escolha todas as imagens da galeria ou todas por caminho do celular");
                    if (daGaleria == caminhos.size() && this.carrosselTitulos.isEmpty())
                        throw new IllegalArgumentException("Informe o título de cada imagem do carrossel");
                    if (!this.carrosselTitulos.isEmpty() && this.carrosselTitulos.size() != caminhos.size())
                        throw new IllegalArgumentException("Um título para cada imagem do carrossel");
                    for (String t : this.carrosselTitulos)
                        if (t != null && t.length() > 60) throw new IllegalArgumentException("Título do cartão longo demais");
                    if (this.carrosselBotao.length() > 20)
                        throw new IllegalArgumentException("O botão do carrossel vai até 20 caracteres");
                    if (!this.opcoes.isEmpty()) throw new IllegalArgumentException("O carrossel não usa linhas");
                    if (!this.imagemBotoes.isEmpty())
                        throw new IllegalArgumentException("O carrossel não usa imagem de cabeçalho");
                    break;
                }
                default: throw new IllegalArgumentException("Tipo não suportado");
            }
            // Só estes tipos usam destinatários; os demais agem sobre algo já existente.
            if (!usaDestinatarios() && !opcoes.isEmpty() && tipo != Tipo.ENQUETE && tipo != Tipo.OBTER_AVATAR) {
                // APAGAR_HISTORICO sobrevive ao filtro; qualquer outra opcao e engano.
                if (tipo != Tipo.GRUPO_SAIR || !opcoes.stream().allMatch(o -> o.equals("APAGAR_HISTORICO"))) throw new IllegalArgumentException("Opções inesperadas");
            }
            if (tipo == Tipo.OBTER_AVATAR && !opcoes.stream().allMatch(o -> o.equals("SALVAR") || o.equals("LID"))) throw new IllegalArgumentException("Opção do avatar inválida");
        }

        /** Lista com os grupos alvo: em GRUPO_SAIR podem ser varios; nos demais, um so. */
        public List<String> grupos() { return this.alvos; }

        /**
         * Grupo alvo das tarefas que agem num grupo existente. Antes de o app juntar os
         * jids ele pode vir vazio: GRUPO_IMAGEM/NOME/ANUNCIO aceitam isso na validacao e
         * recusam na hora de chamar a API.
         */
        public String jidGrupo() {
            for (String alvo : this.alvos) if (alvo != null && alvo.endsWith("@g.us")) return alvo;
            return "";
        }

        private boolean temGrupo() { return !jidGrupo().isEmpty(); }

        /** Consultas e acoes na agenda nao tem destinatario. */
        public boolean usaDestinatarios() {
            return tipo != Tipo.APAGAR && tipo != Tipo.APAGAR_STATUS && tipo != Tipo.APAGAR_STATUS_ID
                && tipo != Tipo.PERFIL_NOME && tipo != Tipo.MARCAR_LIDA
                && !consulta() && !publicaStatus();
        }

        /** Os tres tipos que sobem para o status do proprio numero. */
        public boolean publicaStatus() {
            return tipo == Tipo.STATUS_TEXTO || tipo == Tipo.STATUS_IMAGEM || tipo == Tipo.STATUS_VIDEO;
        }

        /**
         * Tarefa de conta: roda uma vez, sem destinatario e com o numero do proprio
         * dispositivo (alterar o nome do perfil, marcar mensagem como lida).
         */
        public boolean tarefaDaConta() { return tipo == Tipo.PERFIL_NOME || tipo == Tipo.MARCAR_LIDA; }

        /**
         * Tarefa que age em conversas escolhidas na tela, sem enviar mensagem.
         *
         * Fixar conversa e mensagem temporaria vao para cada alvo, um a um, como o
         * marcar como lida. O `conteudo` carrega o valor da acao.
         */
        public boolean mexeEmConversa() {
            return tipo == Tipo.FIXAR_CONVERSA || tipo == Tipo.MENSAGEM_TEMPORARIA;
        }

        /** Publica ou apaga status: mexe no status do proprio numero, nao numa conversa. */
        /** Consulta ou acao na agenda: roda uma vez, sem destinatario e sem envio. */
        public boolean consulta() {
            return tipo == Tipo.PERFIL_NOME || tipo == Tipo.MARCAR_LIDA || mexeEmConversa()
                || tipo == Tipo.OBTER_AVATAR || tipo == Tipo.ADICIONAR_AVATAR_AGENDA
                || tipo == Tipo.REMOVER_AVATAR_AGENDA || tipo == Tipo.CRIAR_GRUPO || tipo == Tipo.GERENCIAR_ADMIN
                || mexeEmGrupo();
        }

        /** Tarefas que agem num grupo que ja existe (foto, nome, anuncio, sair). */
        public boolean mexeEmGrupo() {
            return tipo == Tipo.GRUPO_IMAGEM || tipo == Tipo.GRUPO_NOME || tipo == Tipo.GRUPO_ANUNCIO || tipo == Tipo.GRUPO_SAIR
                || tipo == Tipo.GRUPO_RESTRICAO || tipo == Tipo.GRUPO_TOPICO;
        }

        /** Criar grupo / promover administrador: agem na conta, nao no status. */
        public boolean grupo() { return tipo == Tipo.CRIAR_GRUPO || tipo == Tipo.GERENCIAR_ADMIN || mexeEmGrupo(); }
        public boolean noStatus() {
            // Grupo nao publica nada no status: a consulta dele e na conta, nao no broadcast.
            return publicaStatus() || tipo == Tipo.APAGAR_STATUS || tipo == Tipo.APAGAR_STATUS_ID
                || (consulta() && !grupo() && !tarefaDaConta());
        }
    }

    /**
     * O tipo roda sem destinatario? Usado ao guardar um envio: consultas (031/029/030)
     * e status nao tem lista de destinatarios e nao podem ser recusados por isso.
     * Mesma regra de {@link Acao#noStatus()}, mas a partir do tipo, sem precisar
     * montar uma Acao (que valida o conteudo e recusaria a consulta so por contatos).
     */
    public static boolean semDestinatario(Tipo t) {
        return t == Tipo.STATUS_TEXTO || t == Tipo.STATUS_IMAGEM || t == Tipo.STATUS_VIDEO
            || t == Tipo.APAGAR_STATUS || t == Tipo.APAGAR_STATUS_ID
            || t == Tipo.OBTER_AVATAR || t == Tipo.ADICIONAR_AVATAR_AGENDA || t == Tipo.REMOVER_AVATAR_AGENDA
            // Conta: nome do perfil e marcar como lida nao vao para uma conversa.
            || t == Tipo.PERFIL_NOME || t == Tipo.MARCAR_LIDA
            // Grupo cria/promove na conta: nao passa pela lista de destinatarios nem conta
            // na pausa entre envios.
            || t == Tipo.CRIAR_GRUPO || t == Tipo.GERENCIAR_ADMIN
            || t == Tipo.GRUPO_IMAGEM || t == Tipo.GRUPO_NOME || t == Tipo.GRUPO_ANUNCIO || t == Tipo.GRUPO_SAIR
            || t == Tipo.GRUPO_RESTRICAO || t == Tipo.GRUPO_TOPICO;
    }

    private static double numero(String v) {
        try { return Double.parseDouble(v.replace(',', '.')); }
        catch (RuntimeException e) { throw new IllegalArgumentException("Coordenada inválida"); }
    }

    /** Aceita 5 a 20 dígitos (com ou sem @s.whatsapp.net) ou grupo no formato número-id@g.us. */
    public static void requireJid(String jid) {
        if (jid == null) throw new IllegalArgumentException("Destinatário vazio");
        boolean usuario = jid.matches("[0-9]{5,20}(@s\\.whatsapp\\.net|@lid)?");
        boolean grupo = jid.matches("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us");
        if (!usuario && !grupo) throw new IllegalArgumentException("Destinatário inválido: " + jid);
    }

    /** Junta a caixa digitada com os itens escolhidos na lista, sem repetir e preservando a ordem. */
    public static List<Destinatario> juntar(List<Destinatario> digitados, List<Destinatario> escolhidos) {
        LinkedHashMap<String, Destinatario> mapa = new LinkedHashMap<>();
        for (Destinatario d : digitados) mapa.putIfAbsent(FiltroOrigens.normalizar(d.jid), d);
        for (Destinatario d : escolhidos) mapa.putIfAbsent(FiltroOrigens.normalizar(d.jid), d);
        List<Destinatario> saida = new ArrayList<>(mapa.values());
        if (saida.size() > MAX_DESTINATARIOS) throw new IllegalArgumentException("Limite de " + MAX_DESTINATARIOS + " destinatários por envio.");
        return saida;
    }
    public static final int MAX_DESTINATARIOS = 100;

    /** Destino efetivo de um item: número vira @s.whatsapp.net, grupo fica como está. */
    public static String jidEfetivo(Destinatario d) {
        String n = FiltroOrigens.normalizar(d.jid);
        return n.contains("@") ? n : n + "@s.whatsapp.net";
    }
}
