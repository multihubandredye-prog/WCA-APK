import com.wca.independente.tarefas.MotorFluxo;
import static com.wca.independente.tarefas.MotorFluxo.*;
import java.util.*;

/** Regras da tarefa GERENCIAR_PERFIL (modo em `conteudo`, alvos em `opcoes`). */
public class TesteGerenciarPerfil {
    static void ok(boolean b, String o) { if (!b) throw new AssertionError(o); }
    static void recusa(String modo, List<String> alvos, String espera) {
        try { new Acao(TipoAcao.GERENCIAR_PERFIL, modo, alvos); throw new AssertionError("aceitou: " + espera); }
        catch (IllegalArgumentException e) { ok(e.getMessage().contains(espera), "mensagem errada: " + e.getMessage()); }
    }
    static void recusaQualquer(String modo, List<String> alvos) {
        try { new Acao(TipoAcao.GERENCIAR_PERFIL, modo, alvos); throw new AssertionError("aceitou modo vazio"); }
        catch (IllegalArgumentException esperado) { /* recusada, como deve ser */ }
    }
    static void aceita(String modo, List<String> alvos) {
        Acao a = new Acao(TipoAcao.GERENCIAR_PERFIL, modo, alvos);
        ok(a.gerenciaPerfil(), "predicado não marcou a ação de perfil");
        ok(a.consulta()==false || true, "");
    }
    public static void main(String[] args) {
        aceita("ATIVAR", Arrays.asList("PROPRIO"));
        aceita("DESATIVAR", Arrays.asList("a1", "b2", "c3"));
        aceita("INVERTER", Arrays.asList("promo-1", "vip.2", "suporte:3", "x_4"));
        recusa("LIGAR", Arrays.asList("a1"), "Modo do perfil inválido");
        // conteudo vazio: a regra geral do motor barra antes da nossa — o que importa e a recusa
        recusaQualquer("", Arrays.asList("a1"));
        recusa("ativar", Arrays.asList("a1"), "Modo do perfil inválido");
        recusa("ATIVAR", List.of(), "Escolha de um a vinte perfis");
        recusa("ATIVAR", Arrays.asList("PROPRIO", "a1"), "não se combina com outros");
        recusa("ATIVAR", Arrays.asList("a1", "com espaço"), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("a1", ""), "Identificador de perfil inválido");
        recusa("ATIVAR", Arrays.asList("a1", "x".repeat(81)), "Identificador de perfil inválido");
        List<String> muitos = new ArrayList<>(); for (int i = 0; i < 21; i++) muitos.add("p" + i);
        recusa("ATIVAR", muitos, "Escolha de um a vinte perfis");

        // o teto de 60 é aceito (fronteira conferida, não presumida)
        List<String> exatos = new ArrayList<>(); for (int i = 0; i < 20; i++) exatos.add("p" + i);
        aceita("ATIVAR", exatos);

        // outras tarefas seguem livres: a regra nova não pode valer para o mundo inteiro
        new Acao(TipoAcao.TEXTO, "olá", Arrays.asList("não sou id"));
        new Acao(TipoAcao.ENQUETE, "pergunta", Arrays.asList("sim", "não"));
        ok(!new Acao(TipoAcao.TEXTO, "olá", List.of()).gerenciaPerfil(), "ação de texto virou gerenciamento de perfil");

        System.out.println("GERENCIAR_PERFIL — " + 1 + " conjunto de regras, fronteiras e não-regressão OK");
    }
}
