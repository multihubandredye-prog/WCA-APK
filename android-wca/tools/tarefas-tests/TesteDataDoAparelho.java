import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.TarefaTexto;
import com.wca.independente.tarefas.FiltroOrigens;
import com.wca.independente.tarefas.VariaveisEvento;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * A data e a hora das variaveis tem que ser as do APARELHO, em qualquer regiao.
 *
 * Medida em JVM de verdade (javac + java, sem Android), porque as variaveis de data
 * sao as unicas em que dois aparelhos diferentes podem responder coisas diferentes ao
 * mesmo evento -- e a referencia nao pode ser o proprio codigo (o TesteVariaveisEvento
 * confere {time} contra new SimpleDateFormat("HH:mm:ss") -- a mesma linha que gera a
 * variavel, entao ela nunca acusaria fuso errado nem formato de outra regiao).
 *
 * Aqui a referencia e java.time no fuso do aparelho, o mesmo relogio que a pessoa ve na
 * barra de status, e a data escrita como a pessoa ve no calendario do telefone.
 *
 *   cd android-wca
 *   javac -encoding UTF-8 -cp ~/.cache/wca-java/json.jar -d /tmp/cls_data \\
 *     app/src/main/java/com/wca/independente/receiver/ParserTasker.java \\
 *     app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java \\
 *     app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java \\
 *     app/src/main/java/com/wca/independente/tarefas/TarefaTexto.java \\
 *     app/src/main/java/com/wca/independente/tarefas/FiltroOrigens.java \\
 *     tools/tarefas-tests/TesteDataDoAparelho.java
 *   for TZ in America/Sao_Paulo Europe/Lisbon Asia/Tokyo America/Los_Angeles; do
 *     for LOC in pt-BR en-US de-DE; do
 *       java -cp /tmp/cls_data:$HOME/.cache/wca-java/json.jar \\
 *         -Duser.timezone=$TZ -Duser.language=${LOC%%-*} -Duser.country=${LOC#*-} TesteDataDoAparelho
 *     done
 *   done
 *
 * Saida: linhas OK/FALHA + o que cada variavel entregou no fuso/regiao em execucao.
 */
public final class TesteDataDoAparelho {
    private static int falhas = 0;

    /** 2026-12-10T15:00:00Z -- 12:00 em Sao Paulo, 16:00 em Lisboa, 00:00 de 11 em Tquio. */
    private static final long MS = 1765378800000L;   // 10/12/2025 15:00 UTC

    private static VariaveisEvento.Fonte fonte(final Map<String, String> mapa) {
        return new VariaveisEvento.Fonte() {
            public String valor(String chave) { return mapa.get(chave); }
        };
    }

    private static Map<String, String> comCarimbo(String carimbo) {
        Map<String, String> m = new HashMap<>();
        m.put("sender_name", "Maria");
        m.put("message_text", "oi");
        m.put("recebido_em", carimbo);
        return m;
    }

    /** A resposta do aparelho, calculada por java.time -- nada a ver com SimpleDateFormat. */
    private static java.time.ZonedDateTime relogioDoAparelho() {
        return java.time.Instant.ofEpochMilli(MS).atZone(java.time.ZoneId.systemDefault());
    }

    private static String esperadoHora() {
        return relogioDoAparelho().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
    }

    private static String esperadoData() {
        return relogioDoAparelho().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private static String esperadoDiaSemana() {
        return relogioDoAparelho().format(java.time.format.DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()));
    }

    private static void checa(String rotulo, String obtido, String esperado) {
        boolean sim = esperado.equals(obtido);
        if (!sim) falhas++;
        System.out.println((sim ? "OK   " : "FALHA") + " " + rotulo + " -> [" + obtido + "]"
                + (sim ? "" : "  esperado no relogio do aparelho: [" + esperado + "]"));
    }

    /** A variavel entra no meio de uma frase: o que se compara e o que ela entregou. */
    private static String render(String molde, Map<String, String> evento) {
        String saida = VariaveisEvento.aplicar("Antes [" + molde + "] depois", fonte(evento));
        int a = saida.indexOf("["), b = saida.lastIndexOf("]");
        return (a >= 0 && b > a) ? saida.substring(a + 1, b) : "<<nada>>";
    }

    private static void caso(String rotulo, Map<String, String> evento, String molde, String esperado) {
        checa(rotulo, render(molde, evento), esperado);
    }

    public static void main(String[] args) {
        System.out.println("== fuso " + TimeZone.getDefault().getID()
                + " | regiao " + Locale.getDefault()
                + " | relogio: " + relogioDoAparelho() + " ==");

        // 1. {time} e {date} tem que bater com o relogio que a pessoa ve no telefone.
        caso("{time} no fuso do aparelho", comCarimbo(String.valueOf(MS)), "{time}", esperadoHora());
        caso("{date} no fuso do aparelho", comCarimbo(String.valueOf(MS)), "{date}", esperadoData());
        caso("{datetime}", comCarimbo(String.valueOf(MS)), "{datetime}", esperadoData() + " " + esperadoHora());
        caso("{week_day} no idioma do aparelho", comCarimbo(String.valueOf(MS)), "{week_day}", esperadoDiaSemana());

        // 2. epoch em segundos (o formato do WhatsApp) e em milissegundos: o mesmo instante.
        caso("{time} de um carimbo em segundos", comCarimbo(String.valueOf(MS / 1000L)), "{time}", esperadoHora());
        caso("{date} de um carimbo em segundos", comCarimbo(String.valueOf(MS / 1000L)), "{date}", esperadoData());

        // 3. ISO com fuso != o do aparelho: converte para o fuso local, nao mostra a hora de la.
        //    2026-12-10T15:00:00+05:30 = 09:30Z = 06:30 em Sao Paulo / 19:30 em Tquio.
        Map<String, String> icao = comCarimbo("2025-12-10T15:00:00+05:30");
        String isoEsperado = java.time.OffsetDateTime.parse("2025-12-10T15:00:00+05:30")
                .atZoneSameInstant(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
        caso("{time} de um ISO em outro fuso vira a hora daqui", icao, "{time}", isoEsperado);

        // 4. ISO sem fuso escrito (o app trata como hora local do telefone -- 1.1.73).
        Map<String, String> semFuso = comCarimbo("2025-12-10T12:00:00");
        caso("{time} de um ISO sem fuso e a hora local", semFuso, "{time}", "12:00:00");
        caso("{date} de um ISO sem fuso e a data local", semFuso, "{date}", "10/12/2025");

        // 5. Carimbo ilegivel: a variavel sai vazia (nao sai lixo nem 1970).
        caso("{time} sem carimbo", comCarimbo("ontem a tarde"), "{time}", "");
        caso("{time} sem nenhum carimbo", comCarimbo(""), "{time}", "");

        // 5b. recebido_em ilegivel nao apaga a data: o carimbo do payload assume.
        Map<String, String> duasChaves = comCarimbo("nao e data");
        duasChaves.put("timestamp_payload", String.valueOf(MS / 1000L));
        caso("carimbo do payload assume quando recebido_em e lixo", duasChaves, "{time}", esperadoHora());

        // 5c. Duas maquinas, dois carimbos: "2025-12-10 15:00:00Z" e "2025-12-10".
        caso("ISO com espaco e Z", comCarimbo("2025-12-10 15:00:00Z"), "{time}", esperadoHora());
        caso("so a data", comCarimbo("2025-12-10"), "{date}", "10/12/2025");
        // 12:00 escrito sem fuso = 12:00 do relogio do telefone (nao 12:00 UTC).
        caso("data brasileira com hora", comCarimbo("10/12/2025 12:00"), "{time}", "12:00:00");
        caso("data brasileira com hora e fuso", comCarimbo("10/12/2025 15:00:00+00:00"), "{time}", esperadoHora());

        // 5d. So' received_em no aviso (sem carimbo de reserva): o Z e a fracao de segundo
        //     tem que ser lidos, nao descartados. Este caso e' o que distingue o tratamento
        //     do Z -- sem ele o harness passa mesmo se alguem apagar o ramo.
        caso("ISO com Z vira a hora daqui", comCarimbo("2025-12-10T15:00:00Z"), "{time}", esperadoHora());
        caso("ISO com Z e milissegundos", comCarimbo("2025-12-10T15:00:00.123Z"), "{time}", esperadoHora());
        caso("ISO com Z e offset minusculo", comCarimbo("2025-12-10T15:00:00z"), "{date}", esperadoData());
        caso("data sem fuso nenhum", comCarimbo("2025-12-10T12:00:00"), "{time}", "12:00:00");

        // 6. {timestamp} continua o numero de milissegundos do instante, qualquer que seja o fuso.
        caso("{timestamp} e o instante", comCarimbo(String.valueOf(MS / 1000L)), "{timestamp}", String.valueOf(MS));

        System.out.println(falhas == 0 ? "TODOS OS CASOS PASSARAM" : (falhas + " FALHAS"));
        System.exit(falhas == 0 ? 0 : 1);
    }
}
