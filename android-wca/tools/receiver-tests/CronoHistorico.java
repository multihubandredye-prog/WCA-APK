import android.content.Context;
import com.wca.independente.receiver.HistoricoReceiver;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Roda o HistoricoReceiver REAL (o kotlin do app) na JVM.
 *
 * Dois pedidos do usuario, medidos aqui e nao deduzidos do fonte (11/12, 10:54):
 *  - "ta demorando uma eternidade para identificar a mensagem recebida": na 1.1.85,
 *    com o historico cheio, cada aviso custava 4.258 ms (jaExiste 1117 + adicionar
 *    1604 + diagnostico 1537), porque o arquivo de 32 MB era reaberto, re-serializado
 *    e reescrito TRES vezes por mensagem;
 *  - "chegou a 5.000 nao ta resetando, e para resetar": o adicionar() cortava pela
 *    cabeca (janela rolante). Agora o teto fecha o ciclo.
 *
 * A medicao usa o historico cheio (4.500 avisos = 28 MB); as conferencias de
 * comportamento rodam em historico pequeno, porque listar() completo de 28 MB e'
 * justamente o que nao cabe na memoria do teste -- e o app nao chama mais isso.
 *
 *   javac -encoding UTF-8 -cp json.jar -d out CronoHistorico.java
 *   java -Xmx1400m -cp out:json.jar:kotlin-stdlib.jar CronoHistorico
 */
public final class CronoHistorico {
    static int falhas = 0;

    static void confere(String o, boolean ok) {
        System.out.printf("  %-6s %s%n", ok ? "ok" : "FALHA", o);
        if (!ok) falhas++;
    }

    static long ms(long nanos) {
        return nanos / 1000000;
    }

    /** 12/12: poe o processo no estado que o usuario tinha -- carregado, contador no teto. */
    static void forcarTotal(int n) throws Exception {
        Field t = HistoricoReceiver.class.getDeclaredField("total");
        t.setAccessible(true);
        t.setInt(HistoricoReceiver.INSTANCE, n);
        Field c = HistoricoReceiver.class.getDeclaredField("carregado");
        c.setAccessible(true);
        c.setBoolean(HistoricoReceiver.INSTANCE, true);
    }

    /** Fora do "carregado": a proxima chamada reabre do disco, como uma execucao nova. */
    static void reabrir() throws Exception {
        Field f = HistoricoReceiver.class.getDeclaredField("carregado");
        f.setAccessible(true);
        f.setBoolean(HistoricoReceiver.INSTANCE, false);
    }

    static JSONObject evento(int i) throws Exception {
        JSONObject payload = new JSONObject()
                .put("ID", "3A6B" + i + "WA").put("From", "558198765" + (i % 1000) + "@s.whatsapp.net")
                .put("FromName", "Contato Que Envia Mensagens De Teste " + i)
                .put("Timestamp", 1765378800 + i).put("Type", "image").put("IsGroup", false)
                .put("Message", "🔥 *Caixa Térmica 18 Litros Azul Marinho* Acesse o link e garanta https://example.com/produto/abc123?ref=wa&utm=1")
                .put("Image", new JSONObject().put("Url", "https://mmg.whatsapp.net/x/abcdef.jpeg").put("Mimetype", "image/jpeg").put("FileLength", 88123));
        JSONObject body = new JSONObject().put("Event", "message").put("Type", "image_message").put("Payload", payload)
                .put("Account", "5581000000000").put("Device", "1").put("Session", "sess-abc");
        JSONObject dados = new JSONObject().put("body", body)
                .put("headers", new JSONObject().put("X-Signature", "sha256=deadbeef"));
        JSONObject vars = new JSONObject();
        for (int k = 0; k < 90; k++) vars.put("chave_" + k, "valor do campo " + k + " com um texto de tamanho medio " + i);
        return new JSONObject().put("recebido_no_apk", System.currentTimeMillis())
                .put("recebido_local", new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()))
                .put("dados", dados).put("variaveis", vars).put("diagnostico", "PENDENTE")
                .put("diagnostico_id", String.format("%032x", i));
    }

    /** O harness escreve fitas de 30 MB: tudo que ele cria sai quando a JVM termina. */
    static final java.util.List<File> criados = new java.util.ArrayList<>();
    static boolean gancho = false;

    static File dirHistorico(String sementeLegado, int n) throws Exception {
        File dir = Files.createTempDirectory("wca-fita").toFile();
        criados.add(dir);
        if (!gancho) {
            gancho = true;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { for (File x : criados) apaga(x); }));
        }
        File sub = new File(dir, "receiver");
        sub.mkdirs();
        if (n > 0) {
            JSONArray base = new JSONArray();
            for (int i = 0; i < n; i++) base.put(evento(i));
            Files.write(new File(sub, sementeLegado).toPath(), base.toString().getBytes(StandardCharsets.UTF_8));
        }
        return dir;
    }

    public static void main(String[] args) throws Exception {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 4500;

        // ============ 1) o peso, com o historico cheio (array legado -> fita) ============
        File dir = dirHistorico("historico.json", n);
        Context c = new Context(dir);
        System.out.printf("historico legado: %d avisos, %.2f MB%n", n,
                new File(dir, "receiver/historico.json").length() / 1048576.0);

        long m0 = System.nanoTime();
        HistoricoReceiver.INSTANCE.jaExiste(c, evento(800_000));   // paga a migracao, uma vez so
        long m1 = System.nanoTime();
        System.out.printf("  migracao do array legado (uma vez por instalacao): %d ms%n", ms(m1 - m0));
        confere("a fita nasceu do array legado", new File(dir, "receiver/historico.jsonl").isFile());
        confere("o array legado nao fica sobrando", !new File(dir, "receiver/historico.json").exists());

        long t0 = System.nanoTime();
        boolean eraNovo = !HistoricoReceiver.INSTANCE.jaExiste(c, evento(900_000));
        long t1 = System.nanoTime();
        HistoricoReceiver.INSTANCE.adicionar(c, evento(900_000), "{\"oi\":1}".getBytes(StandardCharsets.UTF_8));
        long t2 = System.nanoTime();
        HistoricoReceiver.INSTANCE.diagnostico(c, String.format("%032x", 3), "SEM_PERFIL");
        long t3 = System.nanoTime();
        JSONArray fatia = HistoricoReceiver.INSTANCE.listarUltimos(c, 200);
        long t4 = System.nanoTime();
        int hoje = HistoricoReceiver.INSTANCE.recebidasHoje(c);
        long t5 = System.nanoTime();

        long custo = ms(t1 - t0) + ms(t2 - t1) + ms(t3 - t2);
        System.out.printf("  jaExiste %d ms | adicionar %d ms | diagnostico %d ms | fatia de 200 %d ms | recebidasHoje %d ms%n",
                ms(t1 - t0), ms(t2 - t1), ms(t3 - t2), ms(t4 - t3), ms(t5 - t4));
        System.out.printf("  TOTAL de uma mensagem chegada (dedupe + gravar + recibo): %d ms%n", custo);
        confere("uma mensagem custa menos de 400 ms (medido: " + custo + " ms; na 1.1.85 eram 4.258)", custo < 400);
        confere("o numero da tela inicial nao reabre o historico (" + ms(t5 - t4) + " ms)", ms(t5 - t4) < 50);
        System.out.printf("     fatia: %d itens | primeiro=%s ultimo=%s%n", fatia.length(),
                fatia.getJSONObject(0).optString("diagnostico_id"), fatia.getJSONObject(fatia.length() - 1).optString("diagnostico_id"));
        confere("a pagina vem na ordem antiga -> nova", fatia.length() == 200
                && fatia.getJSONObject(fatia.length() - 1).optString("diagnostico_id").equals(String.format("%032x", 900_000)));
        confere("todos os " + n + " avisos continuam guardados", HistoricoReceiver.INSTANCE.totalGuardados(c) == n + 1);
        confere("hoje conta os avisos do dia", hoje == n + 1);
        confere("o aviso novo nao era repetido", eraNovo);
        HistoricoReceiver.INSTANCE.adicionar(c, evento(900_001), null);
        confere("o aviso repetido e' reconhecido", HistoricoReceiver.INSTANCE.jaExiste(c, evento(900_001)));
        confere("evento sem identificador nunca e' repetido",
                !HistoricoReceiver.INSTANCE.jaExiste(c, new JSONObject().put("dados", new JSONObject())));
        confere("a tela nao reabre mais o arquivo inteiro: a fatia custa " + ms(t4 - t3) + " ms", ms(t4 - t3) < 400);

        // ============ 2) behavior: recibo, original, travessia (historico pequeno) ============
        reabrir();
        File dir2 = dirHistorico(null, 0);
        Context c2 = new Context(dir2);
        JSONObject e1 = evento(1), e2 = evento(2);
        HistoricoReceiver.INSTANCE.adicionar(c2, e1, "{\\\"a\\\":1}".getBytes(StandardCharsets.UTF_8));
        HistoricoReceiver.INSTANCE.adicionar(c2, e2, null);
        HistoricoReceiver.INSTANCE.diagnostico(c2, String.format("%032x", 1), "ENVIO_CONFIRMADO");
        HistoricoReceiver.INSTANCE.diagnostico(c2, "b".repeat(32), "DUPLICADO");   // id que nao existe
        JSONArray d2 = HistoricoReceiver.INSTANCE.listarUltimos(c2, 10);
        confere("o recibo caiu no evento certo", "ENVIO_CONFIRMADO".equals(d2.getJSONObject(0).optString("diagnostico")));
        confere("recibo de id inexistente nao inventa evento", d2.length() == 2);
        String oid = d2.getJSONObject(0).optString("original_id");
        confere("o original exato volta", "{\\\"a\\\":1}".equals(HistoricoReceiver.INSTANCE.lerOriginal(c2, oid)));
        confere("caminho fora do diretorio e' recusado", HistoricoReceiver.INSTANCE.lerOriginal(c2, "../historico.json") == null);

        // reabertura: contador, janela de duplicacao e recibo voltam do disco
        reabrir();
        confere("reabrindo, o contador volta do disco", HistoricoReceiver.INSTANCE.totalGuardados(c2) == 2);
        confere("reabrindo, o recibo continua", "ENVIO_CONFIRMADO".equals(
                HistoricoReceiver.INSTANCE.listarUltimos(c2, 10).getJSONObject(0).optString("diagnostico")));
        confere("reabrindo, a janela de duplicacao continua", HistoricoReceiver.INSTANCE.jaExiste(c2, evento(1)));

        // ============ 3) caimento no meio: indice apagado, a FITA manda ============
        new File(dir2, "receiver/historico.indice").delete();
        reabrir();
        confere("sem indice, o contador volta do tamanho da fita", HistoricoReceiver.INSTANCE.totalGuardados(c2) == 2);
        confere("e a janela de duplicacao e' reconstuida", HistoricoReceiver.INSTANCE.jaExiste(c2, evento(2)));
        JSONArray aposReconstrucao = HistoricoReceiver.INSTANCE.listarUltimos(c2, 10);
        System.out.printf("     apos reconstruir o indice: %d avisos | diagnostico[0]=%s%n",
                aposReconstrucao.length(), aposReconstrucao.getJSONObject(0).optString("diagnostico"));
        // O RECIBO e metadado do indice (o status do cartao), o aviso em si mora na fita:
        // perder o indice nao pode perder mensagem nenhuma, e e' isso que se cobra aqui.
        confere("reconstruir o indice nao perde aviso", aposReconstrucao.length() == 2);
        confere("reconstruir o indice reconstroi a pagina na ordem certa",
                aposReconstrucao.getJSONObject(0).optString("diagnostico_id").equals(String.format("%032x", 1)));

        // ============ 4) O PEDIDO: chegou em 5.000, reseta ============
        reabrir();
        int limite = HistoricoReceiver.MAX_EVENTOS;
        int i = 1_000_000;
        while (HistoricoReceiver.INSTANCE.totalGuardados(c) < limite - 1) {
            if (i > 1_010_000) { confere("oenchimento parou sem chegar ao teto", false); break; }
            JSONObject ev = evento(i);
            ev.put("diagnostico_id", String.format("%032x", i));
            HistoricoReceiver.INSTANCE.adicionar(c, ev, null);
            i++;
        }
        int asVesperas = HistoricoReceiver.INSTANCE.totalGuardados(c);
        // O aviso que FECHA o ciclo entra na fita nova como registro numero 1: zerar sem
        // aproveitar o recem-chegado jogaria fora a mensagem que o usuario esta' esperando.
        JSONObject extra = evento(2_000_000);
        extra.put("diagnostico_id", String.format("%032x", 2_000_000));
        HistoricoReceiver.INSTANCE.adicionar(c, extra, null);
        int fechou = HistoricoReceiver.INSTANCE.totalGuardados(c);
        System.out.printf("  as vesperas: %d | depois do aviso que fecha o ciclo: %d%n", asVesperas, fechou);
        confere("o teto e' alcanado (as vesperas estava em " + asVesperas + ")", asVesperas == limite - 1);
        confere("chegar em 5.000 reseta na hora, sem esperar o proximo aviso (voltou para " + fechou + ")",
                fechou == 1);
        confere("a linha de aviso diz que reiniciou", HistoricoReceiver.INSTANCE.ajusteDetalhado().contains("5.000"));
        confere("a janela de duplicacao sobrevive ao corte (o aviso da vez nao entra duas vezes)",
                HistoricoReceiver.INSTANCE.jaExiste(c, extra));
        confere("um aviso nunca visto depois do corte entra na fita nova",
                !HistoricoReceiver.INSTANCE.jaExiste(c, evento(3_000_000)));
        long fitaPos = new File(dir, "receiver/historico.jsonl").length();
        System.out.printf("  fita depois do corte: %d bytes%n", fitaPos);
        confere("o arquivo voltou a ser pequeno", fitaPos < 20_000);
        confere("o aviso que fechou o ciclo e o primeiro da fita nova",
                HistoricoReceiver.INSTANCE.listarUltimos(c, 10).length() == 1
                        && HistoricoReceiver.INSTANCE.listarUltimos(c, 10).getJSONObject(0)
                        .optString("diagnostico_id").equals(String.format("%032x", 2_000_000)));
        // E o caso do telefone do usuario: 5.000 JA' gravados, nenhuma mensagem nova chegando.
        // Nesse arquivo o ciclo fecha na LEITURA, porque abrir a tela nao escreve nada.
        File dir4 = dirHistorico("historico.json", 0);
        java.io.PrintWriter pw = new java.io.PrintWriter(new File(dir4, "receiver/historico.jsonl"), "UTF-8");
        for (int z = 0; z < limite; z++) pw.println(evento(5_000_000 + z).toString());
        pw.close();
        Context c4 = new Context(dir4);
        reabrir();
        int soLendo = HistoricoReceiver.INSTANCE.totalGuardados(c4);
        confere("um arquivo com os 5.000 completos fecha o ciclo ao ser lido (leu " + soLendo + ")",
                soLendo < limite);
        confere("e a tela nao fica parada em 5.000", soLendo == 0);
        confere("o arquivo cheio foi trocado por uma fita nova",
                new File(dir4, "receiver/historico.jsonl").length() == 0L);
        confere("a linha de aviso diz que recomecou", HistoricoReceiver.INSTANCE.ajusteDetalhado().contains("5.000"));
        reabrir();
        HistoricoReceiver.INSTANCE.adicionar(c4, evento(6_000_000), null);
        confere("e o historico volta a receber do um", HistoricoReceiver.INSTANCE.totalGuardados(c4) == 1);

        // ============ 4b) 12/12: os dois caminhos que deixavam "5000 / 5000" parado ============
        // (a) INDICE ILEGIVEL com a fita no teto. carregar() marca carregado=true antes de ler o
        // indice: se a leitura falha e a funcao sai sem contar a fita, o teto fica pendurado no
        // cabecalho ate' reiniciar o aplicativo -- e' o relato do usuario, e carregado nunca mais
        // deixa o carregar() cair ali de novo.
        File dir5 = dirHistorico("historico.json", 0);
        java.io.PrintWriter pw5 = new java.io.PrintWriter(new File(dir5, "receiver/historico.jsonl"), "UTF-8");
        for (int z = 0; z < limite; z++) pw5.println(evento(7_000_000 + z).toString());
        pw5.close();
        File ind5 = new File(dir5, "receiver/historico.indice");
        java.io.PrintWriter pwi5 = new java.io.PrintWriter(ind5, "UTF-8");
        for (int z = 0; z < limite; z++) pwi5.println("E\t\t\t2026-12-11");
        pwi5.close();
        boolean ilegivel = ind5.setReadable(false) && !ind5.canRead();
        Context c5 = new Context(dir5);
        reabrir();
        if (ilegivel) {
            int comIndiceRuim = HistoricoReceiver.INSTANCE.totalGuardados(c5);
            confere("indice ilegivel com a fita no teto nao deixa a tela em 5.000 (leu " + comIndiceRuim + ")",
                    comIndiceRuim < limite);
            confere("e a fita no teto vira uma fita nova",
                    new File(dir5, "receiver/historico.jsonl").length() == 0L);
            ind5.setReadable(true);
            HistoricoReceiver.INSTANCE.adicionar(c5, evento(8_000_000), null);
            confere("depois disso o historico volta a receber",
                    HistoricoReceiver.INSTANCE.totalGuardados(c5) == 1);
        } else {
            System.out.println("  (este sistema nao deixa simular indice ilegivel -- pulando)");
        }

        // (b) O TETO VISTO POR UMA TELA JA' CARREGADA. O corte mora em carregar(), que roda uma
        // vez por execucao; com o processo vivo (a API recebendo, o usuario abrindo a aba) o
        // contador pode estar no teto sem que ninguem conte de novo. Toda leitura fecha o ciclo.
        File dir6 = dirHistorico("historico.json", 0);
        java.io.PrintWriter pw6 = new java.io.PrintWriter(new File(dir6, "receiver/historico.jsonl"), "UTF-8");
        for (int z = 0; z < limite; z++) pw6.println(evento(9_000_000 + z).toString());
        pw6.close();
        Context c6 = new Context(dir6);
        reabrir();
        HistoricoReceiver.INSTANCE.totalGuardados(c6);        // aquece o estado (o ciclo fecha)
        forcarTotal(HistoricoReceiver.MAX_EVENTOS);           // de novo no teto, processo vivo
        int lidoNoTeto = HistoricoReceiver.INSTANCE.listarUltimos(c6, 200).length();
        confere("abrir a tela com o contador no teto fecha o ciclo na hora (leu " + lidoNoTeto + ")",
                lidoNoTeto < limite);
        confere("e o numero do titulo desce do teto", HistoricoReceiver.INSTANCE.totalGuardados(c6) == 0);

        // (c) A LINHA DE AVISO CHEGA NA TELA. Antes a frase do corte so' aparecia quando a lista
        // estava VAZIA (mostrarNota), entao quem tinha 4.000 avisos nunca via o reset acontecer.
        forcarTotal(HistoricoReceiver.MAX_EVENTOS);
        HistoricoReceiver.INSTANCE.listarUltimos(c6, 200);
        String frase = HistoricoReceiver.INSTANCE.avisoDoCiclo(10L * 60 * 1000);
        confere("o corte dos 5.000 e' explicado na linha fixa do cabecalho", frase.contains("5.000"));
        // janela de -1 ms = "so' vale o que aconteceu no futuro", ou seja: qualquer corte
        // passado e' velho. Prova que a linha obedece a janela sem depender de dormir 10 min.
        confere("e a explicacao sai quando o corte ja' nao explica o numero",
                HistoricoReceiver.INSTANCE.avisoDoCiclo(-1L).isEmpty());

        // ============ 5) limpar ============
        HistoricoReceiver.INSTANCE.limpar(c);
        confere("limpar zera o historico", HistoricoReceiver.INSTANCE.totalGuardados(c) == 0
                && HistoricoReceiver.INSTANCE.listar(c).length() == 0);
        HistoricoReceiver.INSTANCE.adicionar(c, evento(7), null);
        confere("depois de limpar continua recebendo", HistoricoReceiver.INSTANCE.totalGuardados(c) == 1);

        // ============ 6) array legado corrompido: quarentena, e o receptor segue ============
        reabrir();
        File dir3 = dirHistorico("historico.json", 0);
        Files.write(new File(dir3, "receiver/historico.json").toPath(), "[ isso nao e json".getBytes(StandardCharsets.UTF_8));
        Context c3 = new Context(dir3);
        int antes = new File(dir3, "receiver").list().length;
        HistoricoReceiver.INSTANCE.adicionar(c3, evento(5), null);
        String[] sobrou = new File(dir3, "receiver").list();
        boolean quarentena = false;
        for (String x : sobrou) if (x.startsWith("historico-inservivel-")) quarentena = true;
        confere("array ilegivel vai para quarentena (nada e' jogado fora)", quarentena && sobrou.length > antes);
        confere("e o receptor continua recebendo", HistoricoReceiver.INSTANCE.listar(c3).length() >= 1);

        System.out.println(falhas == 0 ? "FITA — TUDO OK" : "FITA — " + falhas + " FALHAS");
        if (falhas > 0) System.exit(1);
    }

    static void apaga(File f) {
        if (f == null || !f.exists()) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) { if (x.isDirectory()) apaga(x); else x.delete(); }
        f.delete();
    }
}
