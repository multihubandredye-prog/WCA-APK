import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.VariaveisEvento;
import com.wca.independente.tarefas.TarefaTexto;
import com.wca.independente.tarefas.VariaveisProprias;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Roda de verdade (javac + kotlinc + java, sem Android) a variável própria da 1.1.95.
 *
 * O pedido (11/12): "criar variáveis ... vamos supor que eu quero uma variável chamada
 * text_message_show e dentro dela eu quero adicionar um valor de texto". Cada checagem usa o
 * VariaveisProprias real e o MotorFluxo.Acao real -- nenhum caso é escrito relendo texto-fonte,
 * porque foi assim que a 1.1.93 deixou passar um marcador que ninguém lia.
 */
public final class TesteVariaveisProprias {
    private static int falhas = 0;

    private static void checa(String rotulo, String obtido, String esperado) {
        if (!esperado.equals(obtido)) {
            falhas++;
            System.out.println("FALHOU " + rotulo + "\n  esperado: [" + esperado + "]\n  obtido  : [" + obtido + "]");
        }
    }

    private static void checa(String rotulo, int obtido, int esperado) {
        if (obtido != esperado) {
            falhas++;
            System.out.println("FALHOU " + rotulo + "\n  esperado: " + esperado + "\n  obtido  : " + obtido);
        }
    }

    private static void checa(String rotulo, boolean obtido, boolean esperado) {
        if (obtido != esperado) {
            falhas++;
            System.out.println("FALHOU " + rotulo + "\n  esperado: " + esperado + "\n  obtido  : " + obtido);
        }
    }

    private static VariaveisEvento.Fonte fonte(Map<String, String> mapa) {
        return chave -> mapa.get(chave);
    }

    private static List<kotlin.Pair<String, String>> pares(String... nomeValor) {
        List<kotlin.Pair<String, String>> saida = new ArrayList<>();
        for (int i = 0; i + 1 < nomeValor.length; i += 2) saida.add(new kotlin.Pair<>(nomeValor[i], nomeValor[i + 1]));
        return saida;
    }

    private static Map<String, String> evento() {
        Map<String, String> m = new java.util.HashMap<>();
        m.put("sender_name", "Andre");
        m.put("sender_number", "558197573129");
        m.put("message_text", "oi, tudo bem?");
        m.put("recebido_em", "1765375200000");
        return m;
    }

    private static String aplicar(String texto, List<kotlin.Pair<String, String>> lista, VariaveisEvento.Fonte evento) {
        VariaveisEvento.Fonte proprias = VariaveisProprias.fonte(lista, evento);
        return VariaveisEvento.aplicarFixas(texto, proprias);
    }

    public static void main(String[] args) {
        // 1. o nameText digitado vira nameText que o motor lê.
        checa("nameText com espaco e maiuscula", VariaveisProprias.normalizar("Text Message Show"), "text_message_show");
        checa("nameText com acento e pontuacao", VariaveisProprias.normalizar("  Preço Extra!! "), "preco_extra");
        checa("nameText com traco de mais", VariaveisProprias.normalizar("pedido#42"), "pedido_42");
        StringBuilder longo = new StringBuilder();
        for (int i = 0; i < 90; i++) longo.append('a');
        checa("nameText e cortado no teto do motor", VariaveisProprias.normalizar(longo.toString()).length(), 40);

        // 2. por que um nameText não serve.
        checa("nameText vazio", VariaveisProprias.motivo("", List.of()), "A variável precisa de um nameText.");
        checa("nameText comeca com numero", VariaveisProprias.motivo("2pedido", List.of()),
            "O nameText precisa começar com letra e ter só letra minúscula, número ou traço embaixo.");
        checa("nameText com uma letra so", VariaveisProprias.motivo("a", List.of()),
            "O nameText precisa começar com letra e ter só letra minúscula, número ou traço embaixo.");
        checa("nameText de data do aviso", VariaveisProprias.motivo("time", List.of()), "Esse nameText já mostra a data e a hora do aviso.");
        checa("nameText repetido", VariaveisProprias.motivo("minha", List.of("minha")),
            "Você já criou uma variável com esse nameText.");
        checa("nameText bom e aceito", VariaveisProprias.motivo("text_message_show", List.of()) == null, true);

        // 3. o documento que vai para o arquivo: sempre a forma canônica.
        String bruto = "{\"variaveis\":["
            + "{\"nameText\":\"Text Message Show\",\"valor\":\"Obrigado, {name}!\"},"
            + "{\"nameText\":\"text_message_show\",\"valor\":\"Obrigado de novo!\"},"
            + "{\"nameText\":\"time\",\"valor\":\"roubar a hora\"},"
            + "{\"nameText\":\"\",\"valor\":\"sem nameText\"}]}";
        List<kotlin.Pair<String, String>> lidas = VariaveisProprias.analisar(bruto);
        checa("analisar deixa um par por nameText", lidas.size() + " " + lidas.get(0).getFirst(), "1 text_message_show");
        checa("analisar fica com o ultimo texto", lidas.get(0).getSecond(), "Obrigado de novo!");
        checa("serializar devolve o mesmo documento", VariaveisProprias.analisar(VariaveisProprias.serializar(lidas)).size(), 1);
        checa("documento vazio nao quebra", VariaveisProprias.analisar("").size() + VariaveisProprias.analisar(null).size()
            + VariaveisProprias.analisar("{}").size() + VariaveisProprias.analisar("{\"variaveis\":{}}").size(), 0);
        List<kotlin.Pair<String, String>> cheias = new ArrayList<>();
        for (int i = 0; i < 80; i++) cheias.add(new kotlin.Pair<>("var" + i, "v" + i));
        checa("analisar corta no teto da lista", VariaveisProprias.analisar(VariaveisProprias.serializar(cheias)).size(),
            VariaveisProprias.MAX);

        // 4. tarefa avulsa e de horário: sem aviso nenhum, a variável própria troca sozinha.
        MotorFluxo.Acao avulsa = new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO,
            "Bom dia! {text_message_show}", List.of(), null);
        MotorFluxo.Acao trocada = VariaveisEvento.preencher(avulsa, null,
            VariaveisProprias.fonte(pares("text_message_show", "Obrigado pela mensagem!"), null));
        checa("avulsa sem evento troca a variavel", trocada.content, "Bom dia! Obrigado pela mensagem!");
        checa("avulsa nao inventa nada no resto", VariaveisEvento.preencher(
            new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, "promoção {20%} e {name}", List.of(), null), null,
            VariaveisProprias.fonte(pares("text_message_show", "x"), null)).content, "promoção {20%} e {name}");

        // 5. quem não criou variável alguma continua com a tarefa intocada (mesmo objeto).
        MotorFluxo.Acao quieta = new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, "qualquer {name}", List.of(), null);
        checa("sem variavel propria a tarefa e a mesma", VariaveisEvento.preencher(quieta, null, null) == quieta, true);
        checa("fonte vazia e null", VariaveisProprias.fonte(List.of(), fonte(evento())) == null, true);

        // 6. o valor pode trazer variável do evento dentro: a passada do evento é logo depois.
        VariaveisEvento.Fonte f = fonte(evento());
        checa("valor com {name} dentro", VariaveisEvento.aplicar(
            VariaveisEvento.aplicarFixas("Oi {text_message_show}",
                VariaveisProprias.fonte(pares("text_message_show", "Andre recebeu: {message_text}"), f)), f),
            "Oi Andre recebeu: oi, tudo bem?");

        // 7. colisão: nameText que o aviso traz é do aviso, não da variável criada.
        List<kotlin.Pair<String, String>> colidindo = pares("sender_name", "ROUBADO");
        checa("com evento o valor do aviso ganha",
            VariaveisEvento.aplicarFixas("{sender_name}", VariaveisProprias.fonte(colidindo, f)), "{sender_name}");
        checa("sem evento a criada responde",
            VariaveisEvento.aplicarFixas("{sender_name}", VariaveisProprias.fonte(colidindo, null)), "ROUBADO");
        checa("apelido do evento tambem e do aviso",
            VariaveisEvento.aplicarFixas("{name}", VariaveisProprias.fonte(pares("name", "ROUBADO"), f)), "{name}");

        // 8. ciclo e profundidade: a variável que aponta para si mesma não trava a tela.
        checa("ciclo simples fica escrito", aplicar("{a}", pares("a", "{b}", "b", "{a}"), null), "{a}");
        checa("variavel que se aponta sozinha", aplicar("{a}", pares("a", "oi {a}"), null), "oi {a}");
        List<kotlin.Pair<String, String>> escada = pares("a", "{b}", "b", "{c}", "c", "{d}", "d", "{e}", "e", "{f}", "f", "fim");
        checa("escada para no teto de profundidade", aplicar("{a}", escada, null), "{f}");
        checa("escada curta abre ate o fim", aplicar("{a}", pares("a", "{b}", "b", "{c}", "c", "pronto"), null), "pronto");

        // 9. o molde do nameText é o mesmo do motor: {Nome} com maiúscula não é variável de ninguém.
        checa("maiuscula nao e trocada", aplicar("{Nome}", pares("nameText", "x"), null), "{Nome}");
        checa("chave sem fechamento fica", aplicar("{nameText", pares("nameText", "x"), null), "{nameText");
        checa("texto sem chave nao e reescrito", aplicar("nada aqui", pares("nameText", "x"), null), "nada aqui");
        checa("sem fonte nada muda", VariaveisEvento.aplicarFixas("{a}", null), "{a}");

        // 10. os outros campos da tarefa entram na mesma passada: pergunta, opcoes, legenda.
        MotorFluxo.Acao enquete = VariaveisEvento.preencher(new MotorFluxo.Acao(MotorFluxo.TipoAcao.ENQUETE,
            "Vote! {text_message_show}", List.of("Sim {text_message_show}", "Não"), null), null,
            VariaveisProprias.fonte(pares("text_message_show", "MENU"), null));
        checa("pergunta da enquete", enquete.content, "Vote! MENU");
        checa("opcao trocada", enquete.options.get(0), "Sim MENU");
        checa("opcao sem chave intacta", enquete.options.get(1), "Não");
        String token = "0123456789abcdef0123456789abcdef";
        TarefaTexto daMidia = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, List.of(),
            token, false, 0, 0, "", false);
        MotorFluxo.Acao comImagem = VariaveisEvento.preencher(new MotorFluxo.Acao(MotorFluxo.TipoAcao.IMAGEM, token,
            List.of(), daMidia, "", new MotorFluxo.Imagem("legenda {text_message_show}", false, true)), null,
            VariaveisProprias.fonte(pares("text_message_show", "MENU"), null));
        checa("legenda da image trocada", comImagem.image.legenda, "legenda MENU");
        checa("flags da image preservadas", comImagem.image.visualizacaoUnica + " " + comImagem.image.comprimir, "false true");
        checa("token da midia preservado", comImagem.content, token);

        System.out.println(falhas == 0 ? "TODOS OS CASOS PASSARAM" : falhas + " FALHA(S)");
        if (falhas > 0) System.exit(1);
    }
}
