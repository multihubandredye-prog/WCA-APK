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
    static Gatilho g(boolean noGroup) {
        return new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.IGUAL, "", List.of(),
            0, "", "", List.of(), "", "", "AMBOS", true, noGroup);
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
        check(!deTexto.notificationNoGroup, "fora do gatilho de notificacao a chave e' zerada");
        check(deTexto.notificacaoApp.isEmpty() && deTexto.notificationField.equals("AMBOS")
              && deTexto.notificacaoNovos,
              "os filtros vizinhos mantem o contrato de 15/12 (novos=true fora do gatilho)");

        // Resumo com o texto procurado escrito no gatilho: ainda e' resumo, ainda fica fora.
        Gatilho procurando = new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.CONTEM, "mensagens",
            List.of(), 0, "", "", List.of(), "", "", "AMBOS", true, true);
        check(!MotorFluxo.notificacaoCasa(procurando, "com.whatsapp", resumo),
              "achar o texto no resumo nao vence a chave");
        check(MotorFluxo.notificacaoCasa(procurando, "com.whatsapp", aviso("x", "3 mensagens novas", "false")),
              "o mesmo texto numa notificacao individual aciona");

        System.out.println("PARECE RESUMO - a marca do Android sozinha nao basta (16/12, 18:08)");

        // O caso do aparelho: um Xiaomi que agrupa por conversa marca toda mensagem de chat
        // como grupo. A chave ligada passava a calar o perfil inteiro.
        check(!MotorFluxo.pareceResumo(true, "Mari Da Garimpei", "Boa noite!"),
              "mensagem normal com a marca de grupo do sistema nao e' resumo");
        check(!MotorFluxo.pareceResumo(true, "Uber", "Seu motorista chegou"),
              "aviso de aplicativo qualquer passa reto pela chave");
        check(!MotorFluxo.pareceResumo(true, "Grupo", "Paguei as 3 mensagens do grupo"),
              "frase com numero no meio nao e' contagem");

        // As formas que o resumo toma, de idioma a idioma.
        check(MotorFluxo.pareceResumo(true, "Divulgação 02", "7 novas mensagens"), "a contagem em portugues");
        check(MotorFluxo.pareceResumo(true, "Divulgação 02", "Novas mensagens: 7"), "a contagem com o numero depois");
        check(MotorFluxo.pareceResumo(true, "Grupo", "3 new messages"), "ingles");
        check(MotorFluxo.pareceResumo(true, "Grupo", "5 nuovi messaggi"), "italiano");
        check(MotorFluxo.pareceResumo(true, "Grupo", "7 новых сообщений"), "russo");
        check(MotorFluxo.pareceResumo(true, "Grupo", "8 neue Nachrichten"), "alemao");
        check(MotorFluxo.pareceResumo(true, "Grupo", "2 nouveaux messages"), "frances");
        check(MotorFluxo.pareceResumo(true, "Grupo", "+99 mais"), "o contador estourado");
        check(MotorFluxo.pareceResumo(true, "Grupo", "Conteúdo oculto"), "resumo com o content escondido");
        check(!MotorFluxo.pareceResumo(true, "Grupo", ""),
              "sem texto, um titulo que nao e' contagem nao vira resumo (o nameText do chat fica de pe)");
        check(!MotorFluxo.pareceResumo(true, "Divulgação 02", "…"),
              "so' reticencia nao prova nada: o seguro e' deixar o aviso passar");
        check(!MotorFluxo.pareceResumo(false, "Grupo", "7 novas mensagens"),
              "sem a marca do Android nada e' resumo: mensagem individual nunca e' calada");

        // O filtro do gatilho continua lendo o campo "grupo": o que mudou foi quem escreve nele.
        // Aqui e' o contrato do ouvinte reconstituido: marca crua + texto -> campo grupo.
        String titulo = "Mari Da Garimpei", corpo = "Boa noite!";
        Map<String, String> marcado = aviso(titulo, corpo,
            MotorFluxo.pareceResumo(true, titulo, corpo) ? "true" : "false");
        check(MotorFluxo.notificacaoCasa(g(true), "com.whatsapp", marcado),
              "a chave ligada nao deixa o perfil mudo no aparelho que agrupa por conversa");
        Map<String, String> resumoReal = aviso("Divulgação 02", "7 novas mensagens",
            MotorFluxo.pareceResumo(true, "Divulgação 02", "7 novas mensagens") ? "true" : "false");
        check(!MotorFluxo.notificacaoCasa(g(true), "com.whatsapp", resumoReal),
              "o resumo de verdade continua de fora");

        System.out.println(erros == 0 ? "RESUMO DE GRUPO OK" : "RESUMO DE GRUPO: " + erros + " falhas");
        if (erros != 0) System.exit(1);
    }
}
