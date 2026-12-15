import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.MotorFluxo.Comparacao;
import com.wca.independente.tarefas.MotorFluxo.Gatilho;
import com.wca.independente.tarefas.MotorFluxo.TipoEvento;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * O resumo de grupo (1.1.117) — a linha "7 novas mensagens" que o Android junta.
 *
 * Cobranca do aparelho (16/12, print do cartao do WCA mostrando "Divulgação 02 /
 * Novas mensagens: 7"): o perfil de notificacao foi acionado pelo resumo do chat, nao
 * pela mensagem de alguem. O resumo muda de texto a cada mensagem, entao passa no filtro
 * de "so' notificacoes novas" e disparava o perfil de novo.
 *
 *   javac -encoding UTF-8 -d out app/src/main/java/com/wca/independente/tarefas/{MotorFluxo,TarefaTexto,FiltroOrigens}.java tools/tarefas-tests/TesteResumoGrupo.java
 *   java -cp out TesteResumoGrupo
 */
public class TesteResumoGrupo {
    static int erros = 0;

    static void check(boolean cond, String oQue) {
        if (!cond) { erros++; System.out.println("  FALHOU: " + oQue); }
        else System.out.println("  ok: " + oQue);
    }

    /** Gatilho de notificacao com a chave de resumo decidida pelo chamada. */
    static Gatilho g(boolean semGrupo) {
        return new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.IGUAL, "", List.of(),
            0, "", "", List.of(), "", "", "AMBOS", true, semGrupo);
    }

    static Map<String, String> aviso(String titulo, String texto, String grupo) {
        Map<String, String> m = new HashMap<>();
        m.put("titulo", titulo); m.put("texto", texto);
        m.put("subtexto", ""); m.put("linhas", "");
        if (grupo != null) m.put("grupo", grupo);
        return m;
    }

    public static void main(String[] args) {
        System.out.println("NOTIFICACAO - o resumo de grupo do Android");

        // O caso do print: WhatsApp Business posta a mensagem e, junto, a linha do grupo.
        Map<String, String> resumo = aviso("Divulgação 02", "7 novas mensagens", "true");
        Map<String, String> msg = aviso("Mari Da Garimpei", "Boa noite!", "false");

        check(!MotorFluxo.notificacaoCasa(g(true), "com.whatsapp.businesa", resumo),
              "com a chave ligada o resumo nao aciona o perfil");
        check(MotorFluxo.notificacaoCasa(g(true), "com.whatsapp.businesa", msg),
              "a mensagem de verdade continua acionando");
        check(MotorFluxo.notificacaoCasa(g(false), "com.whatsapp.businesa", resumo),
              "com a chave desligada o resumo aciona como antes (a pessoa nao e' pega de surpresa)");

        // Sem a marca no mapa (perfil lido de um arquivo antigo, teste do receiver) o
        // aviso vale como individual: a chave ligada nao pode calar o perfil inteiro.
        check(MotorFluxo.notificacaoCasa(g(true), "com.whatsapp", aviso("Pedido", "Pago", null)),
              "mapa sem o campo grupo continua casando com a chave ligada");

        // A chave so' existe no gatilho de notificacao: nos outros ela e' zerada, como o
        // resto dos filtros, para o editor poder guardar o que estava marcado.
        Gatilho deTexto = new MotorFluxo.Gatilho(TipoEvento.TEXTO, Comparacao.IGUAL, "oi", List.of(),
            0, "", "", List.of(), "", "", "AMBOS", true, true);
        check(!deTexto.notificacaoSemGrupo, "fora do gatilho de notificacao a chave e' zerada");
        check(deTexto.notificacaoApp.isEmpty() && deTexto.notificacaoCampo.equals("AMBOS")
              && deTexto.notificacaoNovos,
              "os filtros vizinhos mantem o contrato de 15/12 (novos=true fora do gatilho)");

        // Resumo com o texto procurado escrito no gatilho: ainda e' resumo, ainda fica fora.
        Gatilho procurando = new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.CONTEM, "mensagens",
            List.of(), 0, "", "", List.of(), "", "", "AMBOS", true, true);
        check(!MotorFluxo.notificacaoCasa(procurando, "com.whatsapp", resumo),
              "achar o texto no resumo nao vence a chave");
        check(MotorFluxo.notificacaoCasa(procurando, "com.whatsapp", aviso("x", "3 mensagens novas", "false")),
              "o mesmo texto numa notificacao individual aciona");

        System.out.println(erros == 0 ? "RESUMO DE GRUPO OK" : "RESUMO DE GRUPO: " + erros + " falhas");
        if (erros != 0) System.exit(1);
    }
}
