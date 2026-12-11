import android.content.Context;
import com.wca.independente.tarefas.ArmazenamentoEnvios;
import com.wca.independente.tarefas.ArmazenamentoFluxos;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Custo da tela inicial e das trocas de tela (11/12, 10:54: "tenta recarregar todas as
 * informacoes, meio que nao tivesse mantendo em segundo plano").
 *
 * O resumo da home reabria e revalidava o arquivo de perfis a cada 5 s, e cada volta de
 * tela fazia o mesmo. Aqui: o mesmo documento, lido quantas vezes a tela lê, com o custo
 * de uma leitura fria ao lado. Roda na JVM com o ArmazenamentoFluxos real.
 */
public class CronoPerfis {
    static int falhas = 0;

    static void confere(String nome, boolean ok) {
        System.out.println((ok ? "  ok     " : "  FALHA  ") + nome);
        if (!ok) falhas++;
    }

    /** Um perfil no formato que o editor salva (montado com org.json, sem escapar aspas). */
    static org.json.JSONObject perfil(int n) throws Exception {
        org.json.JSONArray etapas = new org.json.JSONArray();
        for (int e = 0; e < 10; e++) {
            org.json.JSONArray acoes = new org.json.JSONArray();
            for (int k = 0; k < 6; k++) {
                acoes.put(new org.json.JSONObject()
                        .put("tipo", "TEXTO")
                        .put("conteudo", "resposta " + k + " gerada para ocupar o corpo do perfil e dar tamanho real")
                        .put("opcoes", new org.json.JSONArray()));
            }
            etapas.put(new org.json.JSONObject()
                    .put("id", "etapa-" + n + "-" + e)
                    .put("acoes", acoes)
                    .put("opcoes", new org.json.JSONArray()));
        }
        return new org.json.JSONObject()
                .put("id", "perfil-" + n)
                .put("nome", "Perfil " + n)
                .put("conta", "55819")
                .put("dispositivo", "dev-" + n)
                .put("ativo", true)
                .put("origem", "AMBOS")
                .put("tipoGatilho", "TEXTO")
                .put("comparacao", "CONTEM")
                .put("gatilho", "oi")
                .put("inicio", "etapa-" + n + "-0")
                .put("etapas", etapas);
    }

    static String documento(int quantos) throws Exception {
        org.json.JSONArray lista = new org.json.JSONArray();
        for (int i = 0; i < quantos; i++) lista.put(perfil(i));
        return new org.json.JSONObject().put("versao", 1).put("fluxos", lista).toString();
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("wca-perf");
        Context c = new Context(tmp.toFile());
        int perfis = args.length > 0 ? Integer.parseInt(args[0]) : 60;
        String doc = documento(perfis);
        long t0 = System.currentTimeMillis();
        ArmazenamentoFluxos.INSTANCE.salvar(c, doc);
        System.out.printf("perfis gravados: %d | %.2f MB | salvar %d ms%n", perfis,
                doc.getBytes(StandardCharsets.UTF_8).length / 1048576.0, System.currentTimeMillis() - t0);

        // --- uma leitura fria (o caminho de antes: reabrir + revalidar tudo) ---
        File f = new File(tmp.toFile(), "tarefas/fluxos.json");
        t0 = System.currentTimeMillis();
        String texto = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        ArmazenamentoFluxos.INSTANCE.validar(c, texto);
        long fria = System.currentTimeMillis() - t0;
        System.out.printf("  custo de UMA leitura fria (reabrir + validar): %d ms%n", fria);

        // --- o relogio da home: 5 s => 12 leituras por minuto ---
        ArmazenamentoFluxos.INSTANCE.listar(c);            // enche a memoria
        t0 = System.currentTimeMillis();
        for (int i = 0; i < 12; i++) ArmazenamentoFluxos.INSTANCE.listar(c);
        long doze = System.currentTimeMillis() - t0;
        System.out.printf("  12 leituras do relogio de 1 minuto: %d ms (antes: %d ms)%n", doze, 12 * fria);
        confere("ler o mesmo arquivo parado custa menos de 1 ms por leitura", doze < 12);

        // --- troca de tela: cada volta do segundo plano relia tudo ---
        t0 = System.currentTimeMillis();
        for (int i = 0; i < 40; i++) ArmazenamentoFluxos.INSTANCE.listar(c);
        confere("40 trocas de tela custam menos de 40 ms no total", System.currentTimeMillis() - t0 < 40);

        // --- o que NAO pode quebrar: salvar e ler em seguida ve o perfil novo ---
        org.json.JSONObject raiz = new org.json.JSONObject(doc);
        raiz.getJSONArray("fluxos").put(perfil(999));
        String mais = raiz.toString();
        ArmazenamentoFluxos.INSTANCE.salvar(c, mais);
        String lido = ArmazenamentoFluxos.INSTANCE.listar(c);
        confere("depois de salvar, a leitura mostra o perfil novo", lido.contains("\"perfil-999\""));
        confere("o numero de perfis do resumo acompanha a escrita",
                new org.json.JSONObject(lido).getJSONArray("fluxos").length() == perfis + 1);

        // --- arquivo tocado por fora (update/backup restaurado) tambem e' visto ---
        Thread.sleep(1200);                       // lastModified tem granularidade de 1 s
        Files.write(f.toPath(), documento(perfis + 3).getBytes(StandardCharsets.UTF_8));
        confere("mudanca externa ao arquivo nao fica escondida no cache",
                new org.json.JSONObject(ArmazenamentoFluxos.INSTANCE.listar(c)).getJSONArray("fluxos").length() == perfis + 3);

        // --- envios avulsos: mesmo caminho, outra tabela ---
        Context c2 = new Context(Files.createTempDirectory("wca-env").toFile());
        for (int i = 0; i < 40; i++) {
            org.json.JSONArray destinos = new org.json.JSONArray().put("5581900000000");
            org.json.JSONArray acoes = new org.json.JSONArray().put(new org.json.JSONObject()
                    .put("tipo", "TEXTO").put("conteudo", "corpo do envio " + i + " repetido para dar corpo"));
            ArmazenamentoEnvios.INSTANCE.salvar(c2, new org.json.JSONObject()
                    .put("id", "e" + i).put("titulo", "envio " + i)
                    .put("destinos", destinos).put("acoes", acoes).toString());
        }
        ArmazenamentoEnvios.INSTANCE.listar(c2);
        t0 = System.currentTimeMillis();
        for (int i = 0; i < 12; i++) ArmazenamentoEnvios.INSTANCE.listar(c2);
        System.out.printf("  12 leituras dos envios salvos: %d ms%n", System.currentTimeMillis() - t0);
        confere("a lista de envios continua completa depois do cache",
                new org.json.JSONArray(ArmazenamentoEnvios.INSTANCE.listar(c2)).length() == 40);
        ArmazenamentoEnvios.INSTANCE.limpar(c2);
        confere("limpar tudo esvazia na hora (o cache nao segura lista velha)",
                new org.json.JSONArray(ArmazenamentoEnvios.INSTANCE.listar(c2)).length() == 0);

        System.out.println(falhas == 0 ? "PERFIS ? TUDO OK" : "PERFIS ? " + falhas + " FALHAS");
        System.exit(falhas == 0 ? 0 : 1);
    }
}
