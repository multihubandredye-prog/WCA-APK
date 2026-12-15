import com.wca.independente.tarefas.MotorFluxo;
import java.util.Arrays;

/**
 * O contador de nao lidas que o aplicativo escreve dentro do titulo (1.1.121).
 *
 * Cobranca no aparelho (16/12, 18:43, print do cartao do Flash): a pessoa escreveu
 * {notif_titulo} e o cartao saiu "Divulgação 02 (135 mensagens): ~Diego". "a variavel ta
 * mostrando tambem as mensagens nao lidas, seria melhor colocar uma variavel separada para
 * isso". O numero alem de sobrar no texto muda a cada mensagem -- e era ele que fazia o mesmo
 * aviso parecer novidade de novo na marca de "so' notificacoes novas".
 *
 *   javac -encoding UTF-8 -d out app/src/main/java/com/wca/independente/tarefas/{MotorFluxo,TarefaTexto,FiltroOrigens}.java tools/tarefas-tests/TesteContagemDoTitulo.java
 *   java -Dfile.encoding=UTF-8 -cp out TesteContagemDoTitulo
 */
public class TesteContagemDoTitulo {
    static int erros = 0;

    static void check(boolean cond, String oQue) {
        if (!cond) { erros++; System.out.println("  FALHOU: " + oQue); }
        else System.out.println("  ok: " + oQue);
    }

    static String[] p(String titulo) { return MotorFluxo.separarContagemDoTitulo(titulo); }

    public static void main(String[] args) {
        System.out.println("CONTAGEM DO TITULO - o (135 mensagens) que nao e' titulo");

        check(Arrays.equals(p("Divulgação 02 (135 mensagens): ~Diego"),
                            new String[]{"Divulgação 02: ~Diego", "135"}),
              "o caso do print: titulo limpo e o 135 em campo proprio");
        check(Arrays.equals(p("Família (2 mensagens)"), new String[]{"Família", "2"}),
              "singular em portugues, contagem no fim");
        check(Arrays.equals(p("Grupo [3 new messages]"), new String[]{"Grupo", "3"}),
              "colchete e ingles");
        check(Arrays.equals(p("Chat (12-msgs)"), new String[]{"Chat", "12"}), "forma curta");
        check(Arrays.equals(p("(7 mensagens) Só o resumo"), new String[]{"Só o resumo", "7"}),
              "contagem comecando o titulo");
        check(Arrays.equals(p("Группа (4 сообщения)"), new String[]{"Группа", "4"}), "russo");
        check(Arrays.equals(p("Uber"), new String[]{"Uber", ""}), "titulo sem contagem nao muda");
        check(Arrays.equals(p("Corrida (3 paradas)"), new String[]{"Corrida (3 paradas)", ""}),
              "parentese que nao e' mensagem fica onde esta");
        check(Arrays.equals(p("Show (2019)"), new String[]{"Show (2019)", ""}),
              "ano entre parenteses nao e' contador");
        check(Arrays.equals(p("Oi (:)"), new String[]{"Oi (:)", ""}), "parentese sem palavra de mensagem");
        check(Arrays.equals(p(null), new String[]{"", ""}), "titulo ausente nao quebra");
        check(Arrays.equals(p("   "), new String[]{"", ""}), "titulo so' com espaco");

        // os dois lados do contrato: limpo nao guarda digito de contador, e o numero vem sozinho
        String[] d = p("Divulgação 02 (135 mensagens): ~Diego");
        check(!d[0].contains("135"), "o contador nao ficou no titulo");
        check(d[1].equals("135"), "o contador veio inteiro no campo novo");

        // e nada disso confunde o resumo de grupo: la quem manda e o texto ser uma contagem
        check(!MotorFluxo.pareceResumo(true, "Divulgação 02 (135 mensagens): ~Diego",
                                       "CÂMARA APROVA MEDIDA CONTROVERSA"),
              "aviso com contador no titulo continua sendo mensagem, nao resumo");
        check(MotorFluxo.pareceResumo(true, "Divulgação 02", "7 novas mensagens"),
              "o resumo de verdade continua sendo reconhecido");

        System.out.println(erros == 0 ? "CONTAGEM DO TITULO OK" : "CONTAGEM DO TITULO: " + erros + " falhas");
        if (erros != 0) System.exit(1);
    }
}
