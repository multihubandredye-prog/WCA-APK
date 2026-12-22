import com.wca.independente.receiver.ParserTasker;
import com.wca.independente.tarefas.VariaveisEvento;
import com.wca.independente.tarefas.VariaveisEvento.Fonte;
import org.json.JSONObject;

/**
 * Prova de ponta a ponta do pedido de 10/12, 17:05: perfil com gatilho de chamada
 * encerrada respondendo "Oi {name}" com o nameText de quem ligou.
 *
 * Replica exatamente a cadeia do aplicativo:
 *   ServidorReceiver.kt:108   event.put("variaveis", ParserTasker.parse(dados))
 *   GerenciadorFluxos.kt:188  Fonte { chave -> variaveis.has(chave) ? optString(chave,"") : null }
 *   GerenciadorFluxos.kt:194  VariaveisEvento.comNomeDaAgenda(bruta, numero -> agenda.nameText(numero))
 *   VariaveisEvento.aplicar(texto, fonte)   (o MotorFluxo usa este mesmo aplicar no envio)
 *
 * Saida: linhas "CENARIO <n> <texto resultante>" e "FALHA ..." quando algo foge do esperado.
 */
public class TesteNomeNaChamada {

    static String esperado;
    static int erros = 0;

    /** A fonte do aplicativo: chave ausente devolve null, chave vazia devolve "". */
    static Fonte bruta(final JSONObject vars) {
        return new Fonte() {
            public String valor(String chave) {
                return vars.has(chave) ? vars.optString(chave, "") : null;
            }
        };
    }

    static String rodar(String dadosJson, final java.util.Map<String, String> agenda, String texto) throws Exception {
        JSONObject dados = new JSONObject(dadosJson);
        JSONObject vars = ParserTasker.parse(dados.toString());
        Fonte comAgenda = VariaveisEvento.comNomeDaAgenda(bruta(vars), new VariaveisEvento.Agenda() {
            public String nameText(String numero) {
                String salvo = agenda.get(numero);
                return salvo == null ? "" : salvo;
            }
        });
        return VariaveisEvento.aplicar(texto, comAgenda);
    }

    static void caso(String nameText, String obtem, String quer) {
        boolean igual = obtem.equals(quer);
        System.out.println((igual ? "OK   " : "FALHA ") + nameText + " -> [" + obtem + "]" + (igual ? "" : " esperado [" + quer + "]"));
        if (!igual) erros++;
    }

    public static void main(String[] args) throws Exception {
        // 1) ligacao individual encerrada: o aviso traz o numero, nao traz nameText nenhum
        String enc = "{\"body\":{\"Event\":\"call.terminate\",\"Timestamp\":\"2026-12-10T17:05:30.000Z\","
                + "\"Payload\":{\"CallID\":\"ABC123\",\"From\":\"5581987654321@s.whatsapp.net\","
                + "\"IsGroup\":false,\"IsFromMe\":false,\"CallStatus\":\"ended\",\"Type\":\"CallTerminateMessage\","
                + "\"TerminatedBy\":\"5581987654321@s.whatsapp.net\",\"CallType\":\"voice\","
                + "\"ShutdownCauser\":\"5581987654321\"}},\"data\":{\"origem\":\"webhook\"}}";
        java.util.Map<String, String> salva = new java.util.HashMap<String, String>();
        salva.put("5581987654321", "Maria Aparecida");

        caso("name na chamada (agenda)", rodar(enc, salva, "Oi {name}! Vi que voce ligou."), "Oi Maria Aparecida! Vi que voce ligou.");
        caso("nameText/contato/autor sao o mesmo", rodar(enc, salva, "{nameText}|{contato}|{autor}|{sender}"), "Maria Aparecida|Maria Aparecida|Maria Aparecida|Maria Aparecida");
        caso("number na chamada", rodar(enc, salva, "{number}"), "5581987654321");
        caso("sender_name na chamada", rodar(enc, salva, "{sender_name}"), "Maria Aparecida");
        caso("desconhecido vira texto vazio", rodar(enc, new java.util.HashMap<String, String>(), "Oi {name}!"), "Oi !");
        caso("chave que o evento nao tem fica intacta", rodar(enc, salva, "Promocao {20%} {name}"), "Promocao {20%} Maria Aparecida");

        // 2) aviso que ja traz o nameText (FromName): a agenda nao e' consultada
        String comNome = "{\"body\":{\"Event\":\"call.offer\",\"Timestamp\":\"2026-12-10T17:05:30.000Z\","
                + "\"Payload\":{\"CallID\":\"ABC124\",\"From\":\"5581911112222@s.whatsapp.net\",\"FromName\":\"Joaozinho\","
                + "\"IsGroup\":false,\"IsFromMe\":false,\"Type\":\"CallOfferMessage\"}},\"data\":{\"origem\":\"webhook\"}}";
        caso("FromName do aviso vence", rodar(comNome, new java.util.HashMap<String, String>(), "Oi {name}"), "Oi Joaozinho");

        // 3) chamada em grupo: o chat e' o grupo, entao a agenda nao e' varrida atras de nameText
        String grupo = "{\"body\":{\"Event\":\"call.terminate\",\"Timestamp\":\"2026-12-10T17:05:30.000Z\","
                + "\"Payload\":{\"CallID\":\"ABC125\",\"From\":\"1203633@g.us\",\"IsGroup\":true,\"IsFromMe\":false,\"ChatID\":\"1203633@g.us\","
                + "\"TerminatedBy\":\"5581987654321@s.whatsapp.net\",\"Type\":\"CallTerminateMessage\"}},\"data\":{\"origem\":\"webhook\"}}";
        caso("chamada de grupo nao inventa nameText", rodar(grupo, salva, "Oi {name}"), "Oi ");
        caso("grupo: o identificador da conversa existe", new JSONObject(ParserTasker.parse(grupo).toString()).optString("chat_id"), "1203633@g.us");

        // 4) mensagem de texto comum continua igual (regressao)
        String msg = "{\"body\":{\"Event\":\"message\",\"Timestamp\":\"2026-12-10T17:05:30.000Z\","
                + "\"Payload\":{\"ID\":\"MSG1\",\"From\":\"5581987654321@s.whatsapp.net\",\"FromName\":\"Maria Aparecida\","
                + "\"IsGroup\":false,\"IsFromMe\":false,\"Type\":\"text\",\"Message\":\"Pp\"}},\"data\":{\"origem\":\"webhook\"}}";
        caso("mensagem de texto com FromName", rodar(msg, salva, "Oi {name}"), "Oi Maria Aparecida");
        caso("a variavel da chamada existe no conjunto", new JSONObject(ParserTasker.parse(enc).toString()).optString("call_sender_number"), "5581987654321");

        // o que sobra escrito quando a chamada nao traz a chave (importa para o perfil)
        // {group_name} vazio sai limpo; {event} e {type} a chamada tem (call.terminate / call_terminate)
        caso("chaves que a chamada nao traz saem limpas", rodar(enc, salva, "[{group_name}][{event}][{type}]"),
                "[][call.terminate][call_terminate]");

        System.out.println(erros == 0 ? "TODOS OS CASOS PASSARAM" : erros + " FALHAS");
        System.exit(erros == 0 ? 0 : 1);
    }
}
