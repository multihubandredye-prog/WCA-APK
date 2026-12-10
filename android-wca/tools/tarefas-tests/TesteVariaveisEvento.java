import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.TarefaTexto;
import com.wca.independente.tarefas.VariaveisEvento;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Roda de verdade (javac + java, sem Android) o motor de variaveis das tarefas.
 *
 * O pedido do usuario (10/12): escrever "ola {name} esse e o seu numero {number}
 * confirmado as {time}" na tarefa e receber isso preenchido com o que chegou no
 * evento. Cada checagem abaixo usa o objeto real (MotorFluxo.Acao), nao uma copia
 * da logica em outro language.
 */
public final class TesteVariaveisEvento {
    private static int falhas = 0;
    private static final long MS = 1765375200000L;   // 10/12/2026 12:00:00 no fuso do aparelho? nao: fixo abaixo

    private static VariaveisEvento.Fonte fonte(Map<String, String> mapa) {
        return chave -> mapa.get(chave);
    }

    private static Map<String, String> evento() {
        Map<String, String> m = new java.util.HashMap<>();
        m.put("sender_name", "Andre");
        m.put("sender_number", "558197573129");
        m.put("message_text", "oi, tudo bem?");
        m.put("recebido_em", String.valueOf(MS));
        m.put("group_name", "Familia");
        m.put("group_jid", "1203630@g.us");
        m.put("is_group", "true");
        m.put("poll_question", "");
        m.put("caption_image", "");
        m.put("caption_video", "video do dia");
        m.put("poll_response_vote", "Sim");
        m.put("buttons_selected_text", "Opção 2");
        return m;
    }

    private static void checa(String rotulo, String obtido, String esperado) {
        if (!esperado.equals(obtido)) {
            falhas++;
            System.out.println("FALHOU " + rotulo + "\n  esperado: [" + esperado + "]\n  obtido  : [" + obtido + "]");
        }
    }

    private static String hora(String padrao) {
        return new SimpleDateFormat(padrao, Locale.getDefault()).format(new Date(MS));
    }

    public static void main(String[] args) {
        VariaveisEvento.Fonte f = fonte(evento());

        // 1. A frase do pedido do usuario, montada com os valores do evento.
        checa("frase pedida", VariaveisEvento.aplicar("ola {name} esse e o seu numero {number} confirmado as {time}", f),
            "ola Andre esse e o seu numero 558197573129 confirmado as " + hora("HH:mm:ss"));

        // 2. Apelido em portugues e nome cru do webhook dao no mesmo lugar.
        checa("apelido pt == nome do webhook", VariaveisEvento.aplicar("{nome}|{sender_name}", f), "Andre|Andre");
        checa("numero", VariaveisEvento.aplicar("{numero} {number}", f), "558197573129 558197573129");
        checa("grupo", VariaveisEvento.aplicar("{grupo} / {group_jid}", f), "Familia / 1203630@g.us");
        checa("resposta da enquete", VariaveisEvento.aplicar("{resposta}", f), "Sim");
        checa("botao escolhido", VariaveisEvento.aplicar("{botao}", f), "Opção 2");

        // 3. Chave que o aplicativo nao conhece fica INTACTA ("Promoção {20%}").
        checa("desconhecida intacta", VariaveisEvento.aplicar("Promoção {20%} e {nao_existe}", f),
            "Promoção {20%} e {nao_existe}");
        // 3b. chave sem fechamento tambem.
        checa("sem fechamento", VariaveisEvento.aplicar("a {name", f), "a {name");
        // 3c. chave com espaco nao e' variavel.
        checa("com espaco", VariaveisEvento.aplicar("{nome do cara}", f), "{nome do cara}");

        // 4. Variavel que EXISTE mas veio vazia vira texto vazio (nao sobra {chave} na mensagem).
        checa("vazia some", VariaveisEvento.aplicar("[{poll_question}]", f), "[]");

        // 5. {caption} varre as cinco chaves de legenda e pega a primeira preenchida.
        checa("legenda da primeira preenchida", VariaveisEvento.aplicar("{caption}", f), "video do dia");
        checa("legenda em pt", VariaveisEvento.aplicar("{legenda}", f), "video do dia");

        // 6. Datas pedidas (data, data+hora, dia do mes).
        checa("data", VariaveisEvento.aplicar("{date}", f), hora("dd/MM/yyyy"));
        checa("data e hora", VariaveisEvento.aplicar("{datetime}", f), hora("dd/MM/yyyy HH:mm:ss"));
        checa("carimbo", VariaveisEvento.aplicar("{timestamp}", f), String.valueOf(MS));
        // 6b. sem carimbo no evento, as chaves de tempo existem mas ficam vazias (nunca {time} solto).
        checa("sem carimbo", VariaveisEvento.aplicar("{time}", fonte(Map.of("sender_name", "X"))), "");

        // 7. tarefa inteira: conteudo, opcoes, legenda e cabecalho; o resto preservado.
        // O construtor de Acao exige tarefaTexto.mensagem == conteudo (MotorFluxo.java:324):
        // substituir so' um dos dois jogaria "Tarefa de texto inválida" no envio real.
        TarefaTexto destino = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, List.of(),
            "Bem-vindo {name}", false, 0, 5, "", false);
        MotorFluxo.Acao texto = new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, "Bem-vindo {name}", List.of(),
            destino, "", null, 0, null, null, List.of(), "", "Titulo {numero}", "Rodape {grupo}",
            "", "", List.of(), "", "", List.of(), 0, "");
        MotorFluxo.Acao trocado = VariaveisEvento.preencher(texto, f);
        checa("conteudo da tarefa", trocado.conteudo, "Bem-vindo Andre");

        checa("mensagem do destino", trocado.tarefaTexto.mensagem, "Bem-vindo Andre");
        checa("invariante mensagem==conteudo", trocado.tarefaTexto.mensagem, trocado.conteudo);
        checa("destino continua o evento", String.valueOf(trocado.tarefaTexto.destino), "CONVERSA_DO_EVENTO");
        checa("digitar preservado", String.valueOf(trocado.tarefaTexto.digitandoSegundos), "5");

        // 7b. Cabecalho da mensagem com botoes: so' o tipo BOTOES guarda titulo e rodape
        //     (o construtor zera nos demais) -- por isso o caso e' montado com o tipo certo.
        TarefaTexto doMenu = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, List.of(),
            "Escolha {name}", false, 0, 0, "", false);
        MotorFluxo.Acao botoes = new MotorFluxo.Acao(MotorFluxo.TipoAcao.BOTOES_INTERATIVOS, "Escolha {name}",
            List.of("reply|Ver {name}|ver"), doMenu, "", null, 0, null, null, List.of(), "",
            "Conta {numero}", "Grupo {grupo}", "", "", List.of(), "", "", List.of(), 0, "");
        MotorFluxo.Acao b2 = VariaveisEvento.preencher(botoes, f);
        checa("titulo dos botoes", b2.tituloBotoes, "Conta 558197573129");
        checa("rodape dos botoes", b2.rodapeBotoes, "Grupo Familia");
        checa("linha do botao", b2.opcoes.get(0), "reply|Ver Andre|ver");

        // 8. opcoes (perguntas de enquete, linhas de lista) entram uma por uma.
        MotorFluxo.Acao enquete = new MotorFluxo.Acao(MotorFluxo.TipoAcao.ENQUETE, "Vote {name}",
            List.of("Sim {numero}", "Não"), null);
        MotorFluxo.Acao e = VariaveisEvento.preencher(enquete, f);
        checa("pergunta", e.conteudo, "Vote Andre");
        checa("opcao 1", e.opcoes.get(0), "Sim 558197573129");
        checa("opcao 2 intacta", e.opcoes.get(1), "Não");

        // 9. nada a substituir => MESMA instancia (o envio nao pode reconstruir a tarefa
        //    de midia a toa: o token do arquivo e a imagem precisam continuar os mesmos).
        MotorFluxo.Acao fixa = new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, "texto sem chave", List.of(), null);
        if (VariaveisEvento.preencher(fixa, f) != fixa) {
            falhas++;
            System.out.println("FALHOU tarefa sem variavel foi reconstruida sem necessidade");
        }

        // 10. tarefa avulsa / agenda (sem evento): nada e tocado.
        if (VariaveisEvento.preencher(texto, null) != texto) {
            falhas++;
            System.out.println("FALHOU sem fonte a tarefa mudou");
        }
        checa("sem fonte", VariaveisEvento.aplicar("{name}", null), "{name}");

        // 11. o texto virou valor: aplicar de novo nao re-substitui o que ja' saiu.
        String uma = VariaveisEvento.aplicar("{name}", f);
        checa("idempotente", VariaveisEvento.aplicar(uma, f), "Andre");

        // 12. legenda de midia substituida sem perder os flags do cartao.
        String token = "0123456789abcdef0123456789abcdef";
        TarefaTexto daMidia = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, List.of(),
            token, false, 0, 0, "", false);
        MotorFluxo.Acao imagem = new MotorFluxo.Acao(MotorFluxo.TipoAcao.IMAGEM, token,
            List.of(), daMidia, "", new MotorFluxo.Imagem("Foto de {name}", false, true));
        MotorFluxo.Acao i = VariaveisEvento.preencher(imagem, f);
        checa("legenda", i.imagem.legenda, "Foto de Andre");
        checa("token da midia preservado", i.conteudo, "0123456789abcdef0123456789abcdef");
        if (!i.imagem.comprimir || i.imagem.visualizacaoUnica) {
            falhas++;
            System.out.println("FALHOU flags da imagem se perderam");
        }

        // 13. 10/12, 14:04: o aviso de CHAMADA traz o numero mas nao o nome. Sem a
        // agenda como reserva, "Teste{name}" ia sair "Teste" -- foi o que apareceu no
        // WhatsApp do usuario. A reserva so' entra quando a chave existe e esta vazia.
        Map<String, String> ligacao = new java.util.HashMap<>();
        ligacao.put("sender_number", "558184752564");
        ligacao.put("sender_name", "");            // a chamada nao trouxe FromName
        ligacao.put("event", "call.offer");
        final String[] consultado = new String[1];
        VariaveisEvento.Fonte comAgenda = VariaveisEvento.comNomeDaAgenda(fonte(ligacao), numero -> {
            consultado[0] = numero;
            return "Andre";
        });
        checa("nome vindo da agenda", VariaveisEvento.aplicar("Teste{name}", comAgenda), "TesteAndre");
        checa("a agenda foi perguntada pelo numero", consultado[0], "558184752564");
        checa("numero nao muda", VariaveisEvento.aplicar("{number}", comAgenda), "558184752564");
        // agenda sem nada para aquele numero: o nome continua vazio (apaga a lacuna),
        // nao vira "{name}" solto na mensagem do cliente.
        checa("agenda muda", VariaveisEvento.aplicar("Teste{name}",
            VariaveisEvento.comNomeDaAgenda(fonte(ligacao), numero -> "")), "Teste");
        // chave que o evento nao tem (null) nao e' enviada para a agenda: fica intacta.
        checa("chave ausente intacta", VariaveisEvento.aplicar("Promocao {20%}", comAgenda), "Promocao {20%}");
        Map<String, String> grupo = new java.util.HashMap<>();
        grupo.put("chat_id", "1203630@g.us");
        grupo.put("sender_name", "");
        final String[] perguntouGrupo = new String[1];
        checa("chamada de grupo nao pergunta contato", VariaveisEvento.aplicar("{name}",
            VariaveisEvento.comNomeDaAgenda(fonte(grupo), numero -> { perguntouGrupo[0] = numero; return "X"; })), "");
        if (perguntouGrupo[0] != null) { falhas++; System.out.println("FALHOU consultou a agenda num grupo"); }
        // sem agenda nao ha reserva nenhuma -- nem erro.
        VariaveisEvento.Fonte crua = fonte(ligacao);
        if (VariaveisEvento.comNomeDaAgenda(crua, null) != crua) {
            falhas++;
            System.out.println("FALHOU sem agenda a fonte deveria ser a mesma");
        }
        checa("sem agenda nada e trocado por nome", VariaveisEvento.aplicar("Teste{name}",
            VariaveisEvento.comNomeDaAgenda(crua, null)), "Teste");

        System.out.println(falhas == 0 ? "TODOS OS CASOS PASSARAM" : falhas + " FALHA(S)");
        if (falhas > 0) System.exit(1);
    }
}
