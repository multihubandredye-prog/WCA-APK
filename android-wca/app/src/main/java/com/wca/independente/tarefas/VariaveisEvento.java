package com.wca.independente.tarefas;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Variaveis do evento dentro do texto das tarefas.
 *
 * O usuario escreve "{name}", "{number}", "{time}" (ou qualquer nome do parser de
 * webhook) numa mensagem, legenda, pergunta de enquete ou resposta; na hora de
 * enviar o aplicativo troca pelo valor chegado naquele evento. 10/12: "olá Andre,
 * esse é o seu número 558197573129 confirmado às 12:00:00".
 *
 * Decisoes que importam:
 *  - nome desconhecido fica INTACTO. "Promoção {20%}" ou um JSON colado no texto
 *    nao podem ser destruidos por uma chave que o aplicativo nao conhece;
 *  - sem evento (tarefa avulsa, agenda) nada e substituido: so' o perfil acionado
 *    por mensagem/chamada tem dados para devolver;
 *  - {chave} vira texto VAZIO quando a variavel existe mas veio vazia -- o
 *    contrario deixaria "{poll_question}" solto na mensagem do cliente;
 *  - os nomes curtos sao apelidos; todo nome do parser (sender_name, poll_question,
 *    caption_image...) vale direto, entao nada aqui limita o que ja' chega da API.
 *
 * Sem organizacao JSON nesta classe de proposito: ela so' enxerga a interface Fonte,
 * entao da para compilar e executar num JDK comum (e' assim que os testes rodam).
 */
public final class VariaveisEvento {

    /** Onde procurar o valor de uma chave. Null = a chave nao existe no evento. */
    public interface Fonte {
        String valor(String chave);
    }

    /** Nome salvo no telefone para um numero; vazio quando a agenda nao conhece. */
    public interface Agenda {
        String nome(String numero);
    }

    private static final String[] CHAVES_DE_NOME = {"sender_name", "contact_display_name", "push_name"};

    /**
     * Fonte que, quando o aviso traz o nome VAZIO, procura o nome salvo na agenda do
     * aparelho.
     *
     * O aviso de CHAMADA entrega o numero (Payload.From) mas quase nunca o nome --
     * FromName vem junto de mensagem. Resultado no teste do usuario (10/12, 14:04):
     * "Teste{name}" saiu como "Teste", sem o nome de quem ligou. A agenda local sabe
     * quem e aquele numero, entao ela e' a reserva natural.
     *
     * Regras que importam: chave que o evento nao tem continua devolvendo null (o texto
     * fica intacto -- mesma regra de "Promocao {20%}"); e sem numero nao se consulta
     * nada, para nao pagar o preco de uma busca vazia.
     */
    public static Fonte comNomeDaAgenda(final Fonte base, final Agenda agenda) {
        if (base == null || agenda == null) return base;
        return chave -> {
            String valor = base.valor(chave);
            if (valor == null || valor.length() > 0) return valor;
            boolean eNome = false;
            for (int i = 0; i < CHAVES_DE_NOME.length; i++) if (CHAVES_DE_NOME[i].equals(chave)) eNome = true;
            if (!eNome) return valor;
            String numero = numeroDeQuemEnviou(base);
            if (numero == null || numero.length() == 0) return valor;
            String salvo = agenda.nome(numero);
            return salvo == null ? valor : salvo;
        };
    }

    /** O numero de quem acionou, nas formas que o webhook usa. */
    public static String numeroDeQuemEnviou(Fonte base) {
        String[] chaves = {"sender_number", "call_sender_number", "from_number"};
        for (int i = 0; i < chaves.length; i++) {
            String v = base.valor(chaves[i]);
            if (v != null && v.length() > 0) return v;
        }
        String chat = base.valor("chat_id");
        if (chat == null) return "";
        int s = chat.indexOf("@s.whatsapp.net");
        if (s > 0) return chat.substring(0, s);
        int d = chat.indexOf("@lid");
        if (d > 0) return chat.substring(0, d);
        return "";        // grupo: o nome certo e' o do grupo, nao um contato
    }

    /** Apelidos amigaveis -> nome da variavel do webhook (minusculo). */
    private static String apelido(String chave) {
        switch (chave) {
            case "name": case "nome": case "sender": case "autor": case "contato": return "sender_name";
            case "number": case "numero": case "telefone": case "phone": return "sender_number";
            case "message": case "texto": case "mensagem": return "message_text";
            case "group": case "grupo": case "group_name": case "nome_grupo": return "group_name";
            case "group_jid": case "jid_grupo": case "id_grupo": return "group_jid";
            case "is_group": case "e_grupo": return "is_group";
            case "event": case "evento": return "event";
            case "type": case "tipo": return "type_message";
            case "message_id": case "id_mensagem": return "message_id";
            case "poll_question": case "pergunta": return "poll_question";
            case "poll_answer": case "resposta": return "poll_response_vote";
            case "button": case "botao": case "buttons_selected_text": return "buttons_selected_text";
            case "list_item": case "lista_escolhida": return "list_selected_title";
            case "quoted": case "citada": return "quoted_body";
            case "replied_to": case "respondida": return "replied_to_id";
            case "interactive_text": case "interativa": return "interactive_body";
            case "lid": return "from_lid";
            case "device": case "dispositivo": return "device_id";
            case "chat": case "conversa": return "chat_id";
            default: return chave;
        }
        }

    /** As legendas vem em cinco chaves diferentes; "{caption}" usa a primeira que existir. */
    private static final String[] LEGENDAS = {"caption_image", "caption_video", "caption_audio",
                                              "caption_document", "caption_video_note"};

    private static final String[] CARIMBOS = {"recebido_em", "timestamp_payload", "timestamp_body",
                                              "event_timestamp", "timestamp"};

    /** O texto so' mexe com chaves entre {} -- sem elas, nada e' reescrito. */
    public static boolean temVariavel(String texto) {
        return texto != null && texto.indexOf('{') >= 0 && texto.indexOf('}') > texto.indexOf('{');
    }

    /**
     * Troca cada {chave} pelo valor do evento.
     *
     * Uma chave que o aplicativo nao conhece fica como foi escrita: e' melhor um
     * "{20%}" intacto do que um texto destruido. Chave conhecida e vazia vazio.
     */
    public static String aplicar(String texto, Fonte fonte) {
        if (fonte == null || !temVariavel(texto)) return texto;
        StringBuilder out = new StringBuilder(texto.length() + 16);
        int i = 0;
        while (i < texto.length()) {
            char c = texto.charAt(i);
            if (c != '{') { out.append(c); i++; continue; }
            int fim = texto.indexOf('}', i + 1);
            // Sem fechamento, ou nome com espaco/caractere estranho: deixa o texto estar.
            if (fim < 0 || fim - i - 1 > 40) { out.append(c); i++; continue; }
            String nome = texto.substring(i + 1, fim);
            if (nome.isEmpty() || !nome.matches("[a-z0-9_]+")) { out.append(c); i++; continue; }
            String achada = procurar(nome.toLowerCase(java.util.Locale.ROOT), fonte);
            if (achada == null) { out.append(texto, i, fim + 1); i = fim + 1; continue; }
            out.append(achada);
            i = fim + 1;
        }
        return out.toString();
    }

    /**
     * Troca SÓ as chaves que a fonte responde, sem apelido e sem nome especial.
     *
     * Serve a variavel propria do usuario (1.1.95): quem cria "text_message_show" com um
     * texto quer exatamente aquele nome trocado, e nada mais. As duas regras que importam:
     *  - nome que a fonte nao tem (devolve null) fica escrito como esta, entao um
     *    "{name}" dentro do valor da variavel propria segue intacto para a passada do
     *    evento trocar depois;
     *  - o molde do nome e' o mesmo de aplicar(): minusculo, [a-z0-9_], ate 40. Sem isso
     *    "{20%}" ou "{Oi Fulano}" nao seriam reescritos aqui nem la.
     */
    public static String aplicarFixas(String texto, Fonte fonte) {
        if (fonte == null || !temVariavel(texto)) return texto;
        StringBuilder out = new StringBuilder(texto.length() + 16);
        int i = 0;
        while (i < texto.length()) {
            char c = texto.charAt(i);
            if (c != '{') { out.append(c); i++; continue; }
            int fim = texto.indexOf('}', i + 1);
            if (fim < 0 || fim - i - 1 > 40) { out.append(c); i++; continue; }
            String nome = texto.substring(i + 1, fim);
            if (nome.isEmpty() || !nome.matches("[a-z0-9_]+")) { out.append(c); i++; continue; }
            String achada = fonte.valor(nome.toLowerCase(java.util.Locale.ROOT));
            if (achada == null) { out.append(texto, i, fim + 1); i = fim + 1; continue; }
            out.append(achada);
            i = fim + 1;
        }
        return out.toString();
    }

    /**
     * O nome e' respondido pelo evento? (apelido, data, legenda, qualquer chave do parser)
     *
     * Medido no proprio aplicar(): se "{nome}" continuar escrito depois da troca, o motor
     * nao conhece aquele nome. Serve para a variavel propria nunca roubar um nome que ja
     * tem dueno -- "{name}" de quem acionou vale mais que uma variavel criada a mão com o
     * mesmo nome. Sem evento (tarefa avulsa, tarefa de horario) nada e' conhecido, entao a
     * variavel propria responde tudo o que a pessoa criou.
     */
    public static boolean conhecida(String nome, Fonte fonte) {
        if (fonte == null || nome == null) return false;
        String molde = "{" + nome + "}";
        if (!temVariavel(molde)) return false;
        return !molde.equals(aplicar(molde, fonte));
    }

    /** As duas passadas de uma vez: primeiro a variavel propria, depois a do evento. */
    private static String trocar(String campo, Fonte evento, Fonte proprias) {
        if (campo == null) return null;
        String texto = proprias == null ? campo : aplicarFixas(campo, proprias);
        return evento == null ? texto : aplicar(texto, evento);
    }

    /** Null = chave desconhecida (o texto fica intacto); "" = existe mas veio vazia. */
    private static String procurar(String nome, Fonte fonte) {
        if (nome.equals("caption") || nome.equals("legenda")) {
            for (String chave : LEGENDAS) {
                String v = fonte.valor(chave);
                if (v != null && !v.isEmpty()) return v;
            }
            return "";
        }
        if (nome.equals("time") || nome.equals("hora")) return formatado(fonte, "HH:mm:ss");
        if (nome.equals("date") || nome.equals("data")) return formatado(fonte, "dd/MM/yyyy");
        if (nome.equals("datetime") || nome.equals("data_hora") || nome.equals("data_e_hora")) return formatado(fonte, "dd/MM/yyyy HH:mm:ss");
        // "semana" e "week_day" virao aqui (10/12, 18:2x): a pessoa escreve o dia da semana
        // como ve na tela ("Dia da semana"), nao como o codigo do webhook.
        if (nome.equals("weekday") || nome.equals("week_day") || nome.equals("dia_semana") || nome.equals("dia_da_semana") || nome.equals("semana")) return formatado(fonte, "EEEE");
        if (nome.equals("year") || nome.equals("ano")) return formatado(fonte, "yyyy");
        if (nome.equals("month") || nome.equals("mes")) return formatado(fonte, "MM");
        if (nome.equals("day") || nome.equals("dia")) return formatado(fonte, "dd");
        if (nome.equals("timestamp") || nome.equals("carimbo")) {
            long ms = carimbo(fonte);
            return ms > 0 ? String.valueOf(ms) : "";
        }
        String direta = fonte.valor(nome);
        if (direta != null) return direta;
        String alias = apelido(nome);
        return alias.equals(nome) ? null : fonte.valor(alias);
    }

    private static String formatado(Fonte fonte, String padrao) {
        long ms = carimbo(fonte);
        if (ms <= 0) return "";
        return new java.text.SimpleDateFormat(padrao, java.util.Locale.getDefault()).format(new Date(ms));
    }

    /**
     * Momento do evento em milissegundos, no fuso do APARELHO.
     *
     * Aceita epoch em segundos ou milissegundos, e os formatos de data-hora que a API
     * entrega (ISO com "Z", com offset tipo +05:30, sem fuso, e "aaaa-MM-dd HH:mm:ss").
     * A conversao para o fuso do telefone e' obrigatoria: um offset escrito no aviso nao
     * e a hora da pessoa -- 15:00+05:30 sao 12:00 aqui (pedido de 10/12, 18:2x).
     */
    public static long carimbo(Fonte fonte) {
        for (String chave : CARIMBOS) {
            long ms = daData(fonte.valor(chave));
            if (ms > 0L) return ms;
        }
        return 0L;
    }

    /**
     * Um carimbo de texto -> milissegundos, no fuso do aparelho; 0 quando nao e' data
     * legivel. Nada aqui inventa relogio: se o aviso traz "+05:30" ou "Z", converte para o
     * fuso do telefone; se nao traz fuso nenhum, e' a hora local do telefone -- a mesma
     * regra do carimbo do evento em GerenciadorFluxos, para {time} e o historico do
     * RECEBIMENTOS nao divergirem.
     */
    static long daData(String bruto) {
        String v = bruto == null ? "" : bruto.trim();
        if (v.isEmpty()) return 0L;
        // So' digitos (ou sinal + digitos, que e' epoch): 10-11 = segundos, 12+ = milissegundos.
        if (v.matches("[+-]?\\d+")) {
            String digitos = v.replaceFirst("^[+-]", "");
            if (digitos.length() < 10 || digitos.length() > 17 || v.startsWith("-")) return 0L;
            try {
                long n = Long.parseLong(digitos);
                return digitos.length() <= 11 ? n * 1000L : n;
            } catch (NumberFormatException ignora) {
                return 0L;
            }
        }
        // Data escrita: separa o fuso, limpa a fracao de segundo, e so' troca o espaco por
        // 'T' na ISO (yyyy-MM-dd) -- em "10/12/2025 12:00" o espaco faz parte do molde.
        String fuso = "";
        java.util.regex.Matcher m = FUSO_FINAL.matcher(v);
        // "2025-12-10" tem sinal negativo? nao: o fuso so' e' reconhecido depois dos minutos
        // da hora, para o traco do ano e o do dia brasileiro nao serem lidos como offset.
        if (m.find()) { fuso = m.group(); v = v.substring(0, m.start()); }
        else if (v.endsWith("Z") || v.endsWith("z")) { fuso = "+00:00"; v = v.substring(0, v.length() - 1); }
        int ponto = v.indexOf('.');
        if (ponto > 9) {
            int ate = ponto + 1;
            while (ate < v.length() && Character.isDigit(v.charAt(ate))) ate++;
            v = v.substring(0, ponto) + v.substring(ate);
        }
        v = v.trim().replace(' ', 'T');
        if (!fuso.isEmpty() && !fuso.contains(":")) fuso = fuso.substring(0, 3) + ":" + fuso.substring(3);
        String comFuso = v + fuso;
        for (String molde : MOLDES) {
            try {
                java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern(molde);
                if (molde.indexOf('X') >= 0) {          // fuso escrito no aviso: converte
                    return java.time.OffsetDateTime.parse(comFuso, fmt).toInstant().toEpochMilli();
                }
                if (molde.indexOf('H') >= 0) {          // sem fuso: hora local do telefone
                    return java.time.LocalDateTime.parse(v, fmt).atZone(java.time.ZoneId.systemDefault())
                            .toInstant().toEpochMilli();
                }
                return java.time.LocalDate.parse(v, fmt).atStartOfDay(java.time.ZoneId.systemDefault())
                        .toInstant().toEpochMilli();   // so a data
            } catch (RuntimeException tentaOutro) { }
        }
        return 0L;
    }

    /**
     * Do mais completo para o mais curto; o primeiro que casar manda. O 'X' e' o unico
     * simbolo que aceita "+05:30", "+0530" e "+05" (o 'Z' do padrao nao aceita sinal com
     * dois digitos). Espaco so' sobra em "dd/MM/yyyy HH:mm" -- na ISO ja virou 'T'.
     */
    /** Fuso so' depois de HH:mm -- nao confunde "25-12-2025" nem "2025-12-10" com offset. */
    private static final java.util.regex.Pattern FUSO_FINAL =
            java.util.regex.Pattern.compile("[+-]\\d{2}:?\\d{2}$");

    private static final String[] MOLDES = {
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ssXX", "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mmXXX", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm",
        "dd/MM/yyyy'T'HH:mm:ssXXX", "dd/MM/yyyy'T'HH:mmXXX", "dd/MM/yyyy'T'HH:mm:ss",
        "dd/MM/yyyy'T'HH:mm",
        "dd/MM/yyyy HH:mm:ss", "dd/MM/yyyy HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm",
        "dd/MM/yyyy", "yyyy-MM-dd",
    };

    /** Reescreve a tarefa inteira com os valores do evento (o que tem texto digitado). */
    public static MotorFluxo.Acao preencher(MotorFluxo.Acao a, Fonte fonte) {
        return preencher(a, fonte, null);
    }

    /**
     * Reescreve a tarefa com a variavel propria do usuario (proprias) e com a do evento (fonte).
     *
     * A ordem importa: primeiro o nome criado pela pessoa, depois o valor que chegou no aviso.
     * Assim o valor de uma variavel propria pode trazer "{name}" dentro e sair com o nome de
     * quem acionou, sem que a passada do evento precise conhecer os nomes criados a mão.
     *
     * Com fonte null -- tarefa avulsa, tarefa de horario -- so' a variavel propria mexe no
     * texto: e' o pedido de 1.1.95, ja que o valor de uma variavel propria nao depende de
     * ninguem acionar nada. As duas null devolvem a tarefa como veio, entao quem nao criou
     * variavel nenhuma continua com o texto palavra por palavra.
     */
    public static MotorFluxo.Acao preencher(MotorFluxo.Acao a, Fonte fonte, Fonte proprias) {
        if (a == null || (fonte == null && proprias == null)) return a;
        String conteudo = trocar(a.conteudo, fonte, proprias);
        // O flash do perfil nao tem mensagem de envio: o que a pessoa escreve fica
        // nestes dois campos, e eles passam pelo MESMO trocacao do resto da tarefa.
        String flashTitulo = trocar(a.flashTitulo, fonte, proprias);
        String flashTexto = trocar(a.flashTexto, fonte, proprias);
        List<String> opcoes = new ArrayList<>(a.opcoes.size());
        for (String o : a.opcoes) opcoes.add(trocar(o, fonte, proprias));
        String titulo = trocar(a.tituloBotoes, fonte, proprias);
        String rodape = trocar(a.rodapeBotoes, fonte, proprias);
        String botao = trocar(a.carrosselBotao, fonte, proprias);
        String titular = trocar(a.pixTitular, fonte, proprias);
        String tipoChave = trocar(a.pixTipoChave, fonte, proprias);
        List<String> titulos = new ArrayList<>(a.carrosselTitulos.size());
        for (String t : a.carrosselTitulos) titulos.add(trocar(t, fonte, proprias));
        String legendaOriginal = a.imagem == null ? null : a.imagem.legenda;
        String legenda = legendaOriginal == null ? null : trocar(legendaOriginal, fonte, proprias);
        MotorFluxo.Imagem imagem = legendaOriginal == null ? null
            : new MotorFluxo.Imagem(legenda, a.imagem.visualizacaoUnica, a.imagem.comprimir);
        TarefaTexto texto = a.tarefaTexto;
        String mensagemDeTexto = texto == null ? null : trocar(texto.mensagem, fonte, proprias);
        // Objects.equals em tudo: com uma passada so' de variavel propria a tarefa pode chegar
        // aqui com conteudo null (era o caminho que nem entrava neste metodo antes).
        if (texto != null && !java.util.Objects.equals(mensagemDeTexto, texto.mensagem)) {
            texto = new TarefaTexto(texto.destino, texto.destinatarios, mensagemDeTexto,
                texto.encaminhada, texto.duracaoSegundos, texto.digitandoSegundos, texto.categoria,
                texto.citarMensagem, texto.idCitar);
        }
        boolean mexeu = !java.util.Objects.equals(conteudo, a.conteudo) || !opcoes.equals(a.opcoes)
            || !java.util.Objects.equals(titulo, a.tituloBotoes)
            || !java.util.Objects.equals(rodape, a.rodapeBotoes)
            || !java.util.Objects.equals(botao, a.carrosselBotao)
            || !java.util.Objects.equals(titular, a.pixTitular)
            || !java.util.Objects.equals(tipoChave, a.pixTipoChave)
            || !titulos.equals(a.carrosselTitulos) || !java.util.Objects.equals(legenda, legendaOriginal)
            || texto != a.tarefaTexto
            || !java.util.Objects.equals(flashTitulo, a.flashTitulo)
            || !java.util.Objects.equals(flashTexto, a.flashTexto);
        if (!mexeu) return a;
        MotorFluxo.Acao saida = new MotorFluxo.Acao(a.tipo, conteudo, opcoes, texto, a.respostaId, imagem,
            a.encerramentoMinutos, a.tarefaLocalizacao, a.idStatus, a.alvos, a.imagemBotoes, titulo, rodape,
            titular, tipoChave, a.mencoes, a.carrosselImagens, botao, titulos, a.chamadaDuracao, a.chamadaAudioUrl);
        saida.flashTitulo = flashTitulo; saida.flashTexto = flashTexto;
        return saida;
    }

    private VariaveisEvento() { }
}
