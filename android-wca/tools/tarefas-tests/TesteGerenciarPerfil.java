import com.wca.independente.tarefas.MotorFluxo;
import static com.wca.independente.tarefas.MotorFluxo.*;
import java.util.*;

/**
 * Regras da função GERENCIAR_PERFIL (14/12, desenho do Tasker): um item por perfil-alvo
 * em `opcoes`, cada um podendo trazer o próprio modo ("INVERTER:vip"). Sem prefixo vale
 * `content` -- que e' exatamente o formato que a versao 1.1.107 gravava, entao rascunho
 * velho continua executando.
 */
public class TesteGerenciarPerfil {
    static void ok(boolean b, String o) { if (!b) throw new AssertionError(o); }
    static void recusa(String modo, List<String> target, String espera) {
        try { new Acao(TipoAcao.GERENCIAR_PERFIL, modo, target); throw new AssertionError("aceitou: " + espera); }
        catch (IllegalArgumentException e) { ok(e.getMessage().contains(espera), "mensagem errada: " + e.getMessage()); }
    }
    static Acao aceita(String modo, List<String> target) {
        Acao a = new Acao(TipoAcao.GERENCIAR_PERFIL, modo, target);
        ok(a.gerenciaPerfil(), "predicado não marcou a ação de perfil");
        return a;
    }
    public static void main(String[] args) {
        // 1) formato novo: cada perfil com o próprio modo
        Acao a = aceita("ATIVAR", Arrays.asList("ATIVAR:vip", "DESATIVAR:suporte", "INVERTER:PROPRIO"));
        ok(a.perfilDoAlvo("INVERTER:PROPRIO").equals("PROPRIO"), "perfilDoAlvo errou o id");
        ok(a.modoDoAlvo("DESATIVAR:suporte").equals("DESATIVAR"), "modoDoAlvo errou o modo");
        ok(a.perfilDoAlvo("promo").equals("promo"), "id sem prefixo deveria passar inteiro");
        ok(a.modoDoAlvo("promo").equals("ATIVAR"), "id sem prefixo deveria herdar o modo da tarefa");

        // 2) formato da versao 1.1.107 continua valendo (modo unico na tarefa)
        aceita("DESATIVAR", Arrays.asList("PROPRIO"));
        ok(aceita("DESATIVAR", Arrays.asList("x1")).modoDoAlvo("x1").equals("DESATIVAR"),
          "item sem prefixo deveria herdar o modo da tarefa");
        aceita("INVERTER", Arrays.asList("a1", "b2", "c3"));
        aceita("ATIVAR", Arrays.asList("promo-1", "vip.2", "suporte_3", "x:4".replace(":", "")));

        // 3) recusas
        recusa("LIGAR", Arrays.asList("a1"), "Modo do perfil inválido");
        recusa("", Arrays.asList("a1"), "Conteúdo vazio");   // vazio: a regra geral do motor chega antes
        recusa("ativar", Arrays.asList("a1"), "Modo do perfil inválido");   // minusculo nao e' modo
        recusa("ATIVAR", Arrays.asList("FOO:vip"), "Modo do perfil inválido");
        recusa("ATIVAR", List.of(), "Escolha de um a vinte perfis");
        recusa("ATIVAR", Arrays.asList("a1", ""), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("a1", "x".repeat(81)), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("ATIVAR:"), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("vi:p"), "Modo do perfil inválido");   // ':' separa o modo: "vi" nao e' modo
        recusa("ATIVAR", Arrays.asList("a1", "com espaço"), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("a1", "a1"), "Identificador de perfil inválido");        // repetido
        recusa("ATIVAR", Arrays.asList("vip", "ATIVAR:vip"), "Identificador de perfil inválido"); // repetido com prefixo
        recusa("ATIVAR", Arrays.asList("PROPRIO", "INVERTER:PROPRIO"), "Identificador de perfil inválido");
        List<String> muitos = new ArrayList<>(); for (int i = 0; i < 21; i++) muitos.add("p" + i);
        recusa("ATIVAR", muitos, "Escolha de um a vinte perfis");
        List<String> exatos = new ArrayList<>(); for (int i = 0; i < 20; i++) exatos.add("ATIVAR:p" + i);
        aceita("DESATIVAR", exatos);   // fronteira conferida: 20 entra, 21 nao

        // 4) "este perfil" junto dos outros agora e' valido: cada um tem o proprio modo
        aceita("ATIVAR", Arrays.asList("INVERTER:PROPRIO", "DESATIVAR:vip"));

        // 5) outras tarefas seguem livres: a regra nova nao vale para o mundo inteiro
        new Acao(TipoAcao.TEXTO, "olá", Arrays.asList("com espaço", "INVERTER:x"));
        new Acao(TipoAcao.ENQUETE, "pergunta", Arrays.asList("sim", "não"));
        ok(!new Acao(TipoAcao.TEXTO, "olá", List.of()).gerenciaPerfil(), "ação de texto virou gerenciamento de perfil");
        ok(!Acao.ehModoPerfil("PROPRIO"), "PROPRIO nao e' modo");
        ok(Acao.ehModoPerfil("INVERTER"), "INVERTER tem de ser modo");

        System.out.println("GERENCIAR_PERFIL — " + (4) + " groups de regras, fronteiras e não-regressão OK");
    }
}
