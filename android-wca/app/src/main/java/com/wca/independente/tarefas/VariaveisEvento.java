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

    private static final String[] CARIMBOS = {"recebido_em", "timestamp_payload", "timestamp_body"};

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
        if (nome.equals("datetime") || nome.equals("data_hora")) return formatado(fonte, "dd/MM/yyyy HH:mm:ss");
        if (nome.equals("weekday") || nome.equals("dia_semana")) return formatado(fonte, "EEEE");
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

    /** Momento do evento em milissegundos; aceita segundos (10 digitos) ou milissegundos. */
    public static long carimbo(Fonte fonte) {
        for (String chave : CARIMBOS) {
            String v = fonte.valor(chave);
            if (v == null) continue;
            String digitos = v.trim().replaceAll("[^0-9]", "");
            if (digitos.length() < 10 || digitos.length() > 17) continue;
            try {
                long n = Long.parseLong(digitos);
                return digitos.length() <= 11 ? n * 1000L : n;
            } catch (NumberFormatException ignora) { }
        }
        return 0L;
    }

    /** Reescreve a tarefa inteira com os valores do evento (o que tem texto digitado). */
    public static MotorFluxo.Acao preencher(MotorFluxo.Acao a, Fonte fonte) {
        if (a == null || fonte == null) return a;
        String conteudo = aplicar(a.conteudo, fonte);
        List<String> opcoes = new ArrayList<>(a.opcoes.size());
        for (String o : a.opcoes) opcoes.add(aplicar(o, fonte));
        String titulo = aplicar(a.tituloBotoes, fonte);
        String rodape = aplicar(a.rodapeBotoes, fonte);
        String botao = aplicar(a.carrosselBotao, fonte);
        String titular = aplicar(a.pixTitular, fonte);
        String tipoChave = aplicar(a.pixTipoChave, fonte);
        List<String> titulos = new ArrayList<>(a.carrosselTitulos.size());
        for (String t : a.carrosselTitulos) titulos.add(aplicar(t, fonte));
        String legendaOriginal = a.imagem == null ? null : a.imagem.legenda;
        String legenda = legendaOriginal == null ? null : aplicar(legendaOriginal, fonte);
        MotorFluxo.Imagem imagem = legendaOriginal == null ? null
            : new MotorFluxo.Imagem(legenda, a.imagem.visualizacaoUnica, a.imagem.comprimir);
        TarefaTexto texto = a.tarefaTexto;
        if (texto != null && !aplicar(texto.mensagem, fonte).equals(texto.mensagem)) {
            texto = new TarefaTexto(texto.destino, texto.destinatarios, aplicar(texto.mensagem, fonte),
                texto.encaminhada, texto.duracaoSegundos, texto.digitandoSegundos, texto.categoria,
                texto.citarMensagem, texto.idCitar);
        }
        boolean mexeu = !conteudo.equals(a.conteudo) || !opcoes.equals(a.opcoes)
            || !titulo.equals(a.tituloBotoes) || !rodape.equals(a.rodapeBotoes) || !botao.equals(a.carrosselBotao)
            || !titular.equals(a.pixTitular) || !tipoChave.equals(a.pixTipoChave)
            || !titulos.equals(a.carrosselTitulos) || !java.util.Objects.equals(legenda, legendaOriginal)
            || texto != a.tarefaTexto;
        if (!mexeu) return a;
        return new MotorFluxo.Acao(a.tipo, conteudo, opcoes, texto, a.respostaId, imagem,
            a.encerramentoMinutos, a.tarefaLocalizacao, a.idStatus, a.alvos, a.imagemBotoes, titulo, rodape,
            titular, tipoChave, a.mencoes, a.carrosselImagens, botao, titulos, a.chamadaDuracao, a.chamadaAudioUrl);
    }

    private VariaveisEvento() { }
}
