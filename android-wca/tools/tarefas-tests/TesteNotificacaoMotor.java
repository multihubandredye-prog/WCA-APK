import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.MotorFluxo.Comparacao;
import com.wca.independente.tarefas.MotorFluxo.Gatilho;
import com.wca.independente.tarefas.MotorFluxo.TipoEvento;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Regras do gatilho "Notificação de aplicativo" (15/12).
 *
 * Roda num JDK comum porque MotorFluxo nao organiza JSON nem toca Android.
 *   javac -encoding UTF-8 -d out app/src/main/java/com/wca/independente/tarefas/{MotorFluxo,TarefaTexto,FiltroOrigens}.java tools/tarefas-tests/TesteNotificacaoMotor.java
 *   java -cp out TesteNotificacaoMotor
 */
public class TesteNotificacaoMotor {
    static int erros = 0;

    static void check(boolean cond, String oQue) {
        if (!cond) { erros++; System.out.println("  FALHOU: " + oQue); }
        else System.out.println("  ok: " + oQue);
    }

    static Gatilho g(String app, String campo, String comparacao, String texto, boolean novos) {
        return new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.valueOf(comparacao), texto, List.of(),
            0, "", "", List.of(), "", app, campo, novos);
    }

    static Map<String, String> campos(String titulo, String texto, String sub, String linhas) {
        Map<String, String> m = new HashMap<>();
        m.put("titulo", titulo); m.put("texto", texto); m.put("subtexto", sub); m.put("linhas", linhas);
        return m;
    }

    public static void main(String[] args) {
        System.out.println("NOTIFICACAO — gatilho de notificacao de aplicativo");
        Map<String, String> zap = campos("Pedido #42", "O pagamento foi confirmado", "Loja ABC", "item 1");

        check(MotorFluxo.notificacaoCasa(g("", "", "CONTEM", "", true), "com.whatsapp", zap),
              "sem app e sem texto: qualquer notificacao aciona");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "pagamento", true), "com.whatsapp", zap),
              "contem no corpo, achando no texto");

        // "So' notificacoes novas" (15/12): o ouvinte marca o re-poste com nova=false.
        Map<String, String> update = new java.util.LinkedHashMap<>(zap);
        update.put("nova", "false");
        check(!MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "pagamento", true), "com.whatsapp", update),
              "com a chave ligada, o update do mesmo aviso nao aciona");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "pagamento", false), "com.whatsapp", update),
              "com a chave desligada, o update aciona do mesmo jeito");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "pagamento", true), "com.whatsapp",
              new java.util.LinkedHashMap<>(update) {{ put("nova", "true"); }}),
              "nova=true casa normalmente");
        check(!MotorFluxo.notificacaoCasa(g("com.ubercab", "", "CONTEM", "", true), "com.whatsapp", zap),
              "outro aplicativo, outro perfil");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "42", true), "com.whatsapp", zap),
              "o numero do titulo vale no AMBOS");
        check(!MotorFluxo.notificacaoCasa(g("com.whatsapp", "TITULO", "CONTEM", "pagamento", true), "com.whatsapp", zap),
              "filtrando so' o titulo o corpo nao aciona");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "TEXTO", "CONTEM", "pagamento", true), "com.whatsapp", zap),
              "filtrando so' o corpo aciona");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "TITULO", "IGUAL", "Pedido #42", true), "com.whatsapp", zap),
              "titulo igual");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "TITULO", "INICIA", "Pedido", true), "com.whatsapp", zap),
              "titulo comeca com");
        check(!MotorFluxo.notificacaoCasa(g("com.instagram.android", "AMBOS", "CONTEM", "", true), "com.whatsapp", zap),
              "outro aplicativo nao aciona");
        check(MotorFluxo.notificacaoCasa(g("COM.WhatsApp", "AMBOS", "CONTEM", "42", true), "com.whatsapp", zap),
              "o pacote e' comparado sem caixa");
        check(!MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "42", true), "com.whatsapp",
                  campos("", "", "", "")),
              "notificacao sem texto nenhum nao aciona um filtro de texto");
        check(MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "42", true), "  com.whatsapp  ", zap),
              "espaco no pacote nao impede");
        check(!MotorFluxo.notificacaoCasa(g("com.whatsapp", "AMBOS", "CONTEM", "42", true), null, zap),
              "pacote ausente nao aciona filtro de app");
        check(!MotorFluxo.notificacaoCasa(new MotorFluxo.Gatilho(TipoEvento.TEXTO, Comparacao.CONTEM, "x", List.of()),
                  "com.whatsapp", zap),
              "gatilho de outro type nunca casa como notificacao");
        check(MotorFluxo.campo(campos("a", "b", "c", "d"), "titulo").equals("a"), "campo devolve o valor");
        check(MotorFluxo.campo(null, "titulo").equals(""), "campo de mapa ausente e texto vazio");

        // os filtros sao zerados fora do gatilho de notificacao (a tela pode guardar rascunho)
        Gatilho deTexto = new MotorFluxo.Gatilho(TipoEvento.TEXTO, Comparacao.IGUAL, "oi", List.of(),
            0, "", "", List.of(), "", "com.whatsapp", "TITULO", false);
        check(deTexto.notificacaoApp.isEmpty() && deTexto.notificationField.equals("AMBOS") && deTexto.notificacaoNovos,
              "fora de NOTIFICACAO os filtros dao zerados");
        check(g("", "", "CONTEM", "", true).notificationField.equals("AMBOS"), "campo vazio e AMBOS");
        check(g("com.whatsapp", "titulo", "CONTEM", "", true).notificationField.equals("TITULO"),
              "campo e lido sem caixa");

        // o que tem de ser recusado na hora de gravar
        check(recusa(() -> g("com whatsapp!", "AMBOS", "CONTEM", "", true)), "pacote com espaco e pontuacao recusado");
        check(recusa(() -> g("com.whatsapp", "CATEGORIA", "CONTEM", "", true)), "campo que nao existe recusado");
        check(recusa(() -> g("com.whatsapp", "AMBOS", "CONTEM", repete("x", 1001), true)), "filtro de texto acima de 1000 recusado");
        check(recusa(() -> new MotorFluxo.Gatilho(TipoEvento.NOTIFICACAO, Comparacao.CONTEM, "", List.of(".jpg"),
                  0, "", "", List.of(), "", "com.whatsapp", "AMBOS", true)), "notificacao nao usa formato de midia");
        check(!recusa(() -> g("com.whatsapp", "AMBOS", "CONTEM", repete("x", 1000), true)), "o teto de 1000 vale");

        // 7) o aviso nao entra pelo caminho da mensagem: quem so' espera notificacao nao e'
        // acionado por um WhatsApp escrito igual ao aviso (a lista de conversas do perfil
        // continua valendo para o que ele enviar, mas o gatilho em si e' outra porta).
        MotorFluxo.Etapa step = new MotorFluxo.Etapa("e", java.util.List.of(
            new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, "Vi o aviso", java.util.List.of())), java.util.List.of());
        MotorFluxo.Fluxo onlyWarning = new MotorFluxo.Fluxo("aviso", "conta", true, MotorFluxo.Origem.AMBOS, "e",
            java.util.List.of(step), java.util.List.of(g("com.whatsapp", "AMBOS", "CONTEM", "pagamento", true)),
            MotorFluxo.Operador.OU, false, false);
        MotorFluxo.Evento mensagem = new MotorFluxo.Evento("conta", "5581999999999@s.whatsapp.net",
            "5581999999999@s.whatsapp.net", "m1", MotorFluxo.Origem.INDIVIDUAL, TipoEvento.TEXTO, false,
            "O pagamento foi confirmado", java.util.List.of(), "");
        check(MotorFluxo.avaliar(onlyWarning, mensagem, null, null).isEmpty(),
              "mensagem escrita igual ao aviso nao aciona o perfil de notificacao");

        System.out.println(erros == 0 ? "NOTIFICACAO — tudo certo" : "NOTIFICACAO — " + erros + " falha(s)");
        if (erros != 0) System.exit(1);
    }

    interface Fabrica { Gatilho faz(); }

    static boolean recusa(Fabrica f) {
        try { f.faz(); return false; } catch (IllegalArgumentException e) { return true; }
    }

    static String repete(String s, int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append(s); return b.toString(); }
}
