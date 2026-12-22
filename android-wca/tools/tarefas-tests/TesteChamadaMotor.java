import com.wca.independente.tarefas.MotorFluxo;
import java.util.*;
import com.wca.independente.tarefas.FiltroOrigens;
import com.wca.independente.tarefas.TarefaTexto;
import static com.wca.independente.tarefas.MotorFluxo.*;

/**
 * Gatilho e tarefa de chamada no motor puro.
 *
 * Cobre o que a API entrega de torta: o type vem com acento ("vídeo") quando o
 * usuario digitou a mao e o call.terminate nao traz type nenhum. Tambem fixa a
 * decisao de que chamada recusada e' uma chamada recebida (o gatilho CHAMADA
 * continua casando) e que a tarefa CHAMADA aceita existir sem audio.
 *
 * Quem ligou nao e' mais filtro do gatilho (o campo "Números que acionam" saiu da
 * tela): a lista de conversas do topo do perfil decide, e o ultimo bloco deste teste
 * confere exatamente isso -- chamada em grupo de contato marcado, e o numero casando
 * entre @s.whatsapp.net e @lid.
 */
public class TesteChamadaMotor {
    static void ok(boolean b) { if (!b) throw new AssertionError(); }
    static void recusa(Runnable r) {
        try { r.run(); throw new AssertionError("aceito sem erro"); } catch (IllegalArgumentException esperado) {}
    }
    static Gatilho g(TipoEvento type, String callType) {
        return new Gatilho(type, Comparacao.IGUAL, "", List.of(), 0, "", "", List.of(), callType);
    }
    static Evento chamada(TipoEvento type, String tipoChamada, boolean recusada, String de, String id) {
        return new Evento("conta", de, de, id, Origem.INDIVIDUAL, type, false, "", List.of(), "",
            System.currentTimeMillis(), "", tipoChamada, recusada, "");
    }

    public static void main(String[] args) {
        // 1) normalizacao dos filtros do gatilho
        ok(g(TipoEvento.CHAMADA, "vídeo").callType.equals("video"));
        ok(g(TipoEvento.CHAMADA, "AUDIO").callType.equals("audio"));
        ok(g(TipoEvento.CHAMADA, "").callType.equals(""));
        recusa(() -> g(TipoEvento.CHAMADA, "ligacao"));
        // Fora dos tres gatilhos de chamada o filtro de type e' zerado, sem erro.
        Gatilho texto = new Gatilho(TipoEvento.TEXTO, Comparacao.IGUAL, "oi", List.of(), 0,
            "", "", List.of(), "audio");
        ok(texto.callType.isEmpty());

        // 2) o aviso de fim nao conhece o type da chamada
        recusa(() -> g(TipoEvento.CHAMADA_ENCERRADA, "audio"));
        ok(g(TipoEvento.CHAMADA_RECUSADA, "video").callType.equals("video"));

        // 3) chamadaCasa: oferta, recusa e fim
        Evento oferta = chamada(TipoEvento.CHAMADA, "audio", false, "5581912345678@s.whatsapp.net", "c1");
        ok(chamadaCasa(oferta, g(TipoEvento.CHAMADA, "")));
        ok(chamadaCasa(oferta, g(TipoEvento.CHAMADA, "audio")));
        ok(!chamadaCasa(oferta, g(TipoEvento.CHAMADA, "video")));
        ok(!chamadaCasa(oferta, g(TipoEvento.CHAMADA_ENCERRADA, "")));
        ok(!chamadaCasa(oferta, g(TipoEvento.CHAMADA_RECUSADA, "")));
        // Chamada atendida NAO e' recusada: o perfil de recusa fica quieto.
        Evento recusada = chamada(TipoEvento.CHAMADA, "video", true, "5581912345678@lid", "c2");
        ok(chamadaCasa(recusada, g(TipoEvento.CHAMADA, "")));          // recusada tambem foi recebida
        ok(chamadaCasa(recusada, g(TipoEvento.CHAMADA_RECUSADA, "")));
        ok(chamadaCasa(recusada, g(TipoEvento.CHAMADA_RECUSADA, "video")));
        ok(!chamadaCasa(recusada, g(TipoEvento.CHAMADA_RECUSADA, "audio")));
        Evento fim = chamada(TipoEvento.CHAMADA_ENCERRADA, "", false, "5581912345678@s.whatsapp.net", "c1");
        ok(chamadaCasa(fim, g(TipoEvento.CHAMADA_ENCERRADA, "")));
        ok(!chamadaCasa(fim, g(TipoEvento.CHAMADA, "")));
        // 4) o gatilho de chamada nao filtrou ninguem em lugar nenhum: quem liga e' a
        //    lista do topo (bloco 7). Aqui so' o type de evento e o audio/video casam.
        ok(chamadaCasa(oferta, g(TipoEvento.CHAMADA, "")));
        ok(!chamadaCasa(oferta, g(TipoEvento.CHAMADA_RECUSADA, "")));
        ok(!chamadaCasa(fim, g(TipoEvento.CHAMADA, "")));

        // 5) a tarefa de chamada
        Acao muda = new Acao(TipoAcao.CHAMADA, "", List.of(), 0, "");
        ok(muda.content.isEmpty() && muda.callDuration == 0 && muda.callAudioUrl.isEmpty());
        Acao comUrl = new Acao(TipoAcao.CHAMADA, "", List.of(), 30, "https://exemplo.com/oi.mp3");
        ok(comUrl.callDuration == 30 && comUrl.callAudioUrl.equals("https://exemplo.com/oi.mp3"));
        ok(new Acao(TipoAcao.CHAMADA, "0123456789abcdef0123456789abcdef", List.of(), 15, "").content
            .equals("0123456789abcdef0123456789abcdef"));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "arquivo.mp3", List.of(), 15, ""));   // nao e' token
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), 601, ""));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), -1, ""));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), 15, "exemplo.com/oi.mp3"));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of("1"), 15, ""));
        // Fora da chamada os campos nao vazam para outra tarefa.
        Acao saudacao = new Acao(TipoAcao.TEXTO, "Oi", List.of(), 45, "https://exemplo.com/oi.mp3");
        ok(saudacao.callDuration == 0 && saudacao.callAudioUrl.isEmpty());

        // 6) perfil com gatilho e tarefa de chamada, pelo avaliar()
        Etapa step = new Etapa("resposta", List.of(
            new Acao(TipoAcao.TEXTO, "Vi sua ligação, posso ajudar?", List.of()),
            new Acao(TipoAcao.CHAMADA, "", List.of(), 30, "")), List.of());
        Fluxo f = new Fluxo("id", "conta", true, Origem.INDIVIDUAL, TipoEvento.CHAMADA_RECUSADA,
            Comparacao.IGUAL, "", "resposta", List.of(step));
        ok(MotorFluxo.avaliar(f, recusada, null, null).get().actions.size() == 2);
        ok(MotorFluxo.avaliar(f, oferta, null, null).isEmpty());     // atendida nao e' recusada
        // No modo gatilho unico o perfil nao guarda filtros: qualquer recusada aciona.
        ok(MotorFluxo.avaliar(f, chamada(TipoEvento.CHAMADA, "audio", true, "551133334444@lid", "c9"),
            null, null).isPresent());
        Fluxo comFiltro = new Fluxo("filtro", "conta", true, Origem.INDIVIDUAL, "resposta", List.of(step),
            List.of(g(TipoEvento.CHAMADA_RECUSADA, "video")), Operador.OU, false, false);
        ok(MotorFluxo.avaliar(comFiltro, recusada, null, null).get().actions.size() == 2);
        ok(MotorFluxo.avaliar(comFiltro, chamada(TipoEvento.CHAMADA, "audio", true, "5581912345678@lid", "c3"),
            null, null).isEmpty());                                   // audio, e o filtro e' video
        // Qualquer numero vale: o que filtrava era o numero, e isso nao e' mais papel do gatilho.
        ok(MotorFluxo.avaliar(comFiltro, chamada(TipoEvento.CHAMADA, "video", true, "551133334444@lid", "c4"),
            null, null).get().actions.size() == 2);
        // O mesmo gatilho no modo de gatilhos do catalogo tambem funciona.
        Fluxo multi = new Fluxo("multi", "conta", true, Origem.INDIVIDUAL, "resposta", List.of(step),
            List.of(g(TipoEvento.CHAMADA_ENCERRADA, "")), Operador.OU, false, false);
        ok(MotorFluxo.avaliar(multi, fim, null, null).get().actions.size() == 2);
        ok(MotorFluxo.avaliar(multi, chamada(TipoEvento.CHAMADA_ENCERRADA, "", false, "551133334444@s.whatsapp.net", "c8"),
            null, null).get().actions.size() == 2);
        // Chamada nao aciona perfil de mensagem, nem o contrario.
        Fluxo deTexto = new Fluxo("texto", "conta", true, Origem.INDIVIDUAL, TipoEvento.TEXTO,
            Comparacao.CONTEM, "oi", "resposta", List.of(step));
        ok(MotorFluxo.avaliar(deTexto, recusada, null, null).isEmpty());
        ok(MotorFluxo.avaliar(deTexto, new Evento("conta", "5581912345678@s.whatsapp.net",
            "5581912345678@s.whatsapp.net", "m1", Origem.INDIVIDUAL, TipoEvento.TEXTO, false,
            "oi tudo bem?", List.of(), ""), null, null).get().actions.size() == 2);
        // 7) quem pode ligar: a lista de conversas do topo (LeitorFluxos.origemPermite).
        String pessoa = FiltroOrigens.normalizar("5581912345678");
        String grupo  = FiltroOrigens.normalizar("1234567890-1234567890@g.us");
        Set<String> soPessoa = Set.of(pessoa);
        ok(FiltroOrigens.permiteChamada(soPessoa, pessoa, pessoa));          // ligacao particular
        ok(FiltroOrigens.permiteChamada(soPessoa, grupo, pessoa));           // a mesma pessoa, num grupo
        ok(FiltroOrigens.permiteChamada(soPessoa, grupo, "5581912345678@lid"));  // o sufixo nao importa
        ok(!FiltroOrigens.permiteChamada(soPessoa, grupo, "551133334444@lid"));  // estranho no grupo
        ok(!FiltroOrigens.permiteChamada(soPessoa, "551133334444@s.whatsapp.net",
            "551133334444@s.whatsapp.net"));                                 // particular de estranho
        ok(FiltroOrigens.permiteChamada(Set.of(), grupo, "5599999999999@s.whatsapp.net"));
        // Lista vazia aceita tudo; e a mensagem continua no casamento exato de sempre.
        ok(FiltroOrigens.permite(soPessoa, pessoa) && !FiltroOrigens.permite(soPessoa, grupo));
        // 8) encerrar chamada (POST /call/reject). A tarefa nao tem campo de tela: o
        // CallID do evento entra em `content`, o mesmo caminho de MARCAR_LIDA, porque
        // o construtor com respostaId e' reservado a citacao e recusaria a tarefa.
        Acao derrubar = new Acao(TipoAcao.ENCERRAR_CHAMADA, "", List.of());
        ok(derrubar.content.isEmpty() && derrubar.options.isEmpty()
            && derrubar.respostaId.isEmpty() && derrubar.callDuration == 0
            && derrubar.callAudioUrl.isEmpty());
        ok(new Acao(TipoAcao.ENCERRAR_CHAMADA, "7ABC-9", List.of()).content.equals("7ABC-9"));
        recusa(() -> new Acao(TipoAcao.ENCERRAR_CHAMADA, "7ABC 9", List.of()));   // id torto nao passa
        recusa(() -> new Acao(TipoAcao.ENCERRAR_CHAMADA, "", List.of("sim")));    // sem linhas de menu
        // O perfil certo: gatilho de chamada recebida + a tarefa. O aviso de FIM nao o
        // aciona -- encerrar uma chamada que ja caiu nao tem o que fazer.
        Etapa so = new Etapa("resposta", List.of(derrubar), List.of());
        Fluxo derruba = new Fluxo("derruba", "conta", true, Origem.INDIVIDUAL, TipoEvento.CHAMADA,
            Comparacao.IGUAL, "", "resposta", List.of(so));
        ok(MotorFluxo.avaliar(derruba, chamada(TipoEvento.CHAMADA, "audio", false,
            "5581912345678@s.whatsapp.net", "c9"), null, null).get().actions.size() == 1);
        ok(MotorFluxo.avaliar(derruba, fim, null, null).isEmpty());
        // 9) defeito da 1.1.56, corrigido junto: "Apagar mensagem" injeta o id do evento
        // em respostaId e o construtor chamava isso de citacao -> "Citação inválida" e o
        // perfil morria em ERRO_PROCESSAMENTO. Aqui a acao tem de ser aceita.
        TarefaTexto apagar = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,
            List.of(), "", false, 0, 0, "", false, true);
        ok(new Acao(TipoAcao.APAGAR, "EVENTO", List.of(), apagar, "7ABC-9", null, 0, null, null,
            List.of(), "", "", "", "", "", List.of(), "", "", List.of()).respostaId.equals("7ABC-9"));
        recusa(() -> new Acao(TipoAcao.APAGAR, "EVENTO", List.of(), apagar, "id com espaco", null, 0, null, null,
            List.of(), "", "", "", "", "", List.of(), "", "", List.of()));
        // A trava de citacao continua valendo para quem nao e' dos tipos do evento:
        // tarefa de texto com id solto em respostaId tem de continuar recusada.
        TarefaTexto soTexto = new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,
            List.of(), "oi", false, 0, 0);
        recusa(() -> new Acao(TipoAcao.TEXTO, "oi", List.of(), soTexto, "7ABC-9", null, 0, null, null,
            List.of(), "", "", "", "", "", List.of(), "", "", List.of()));
        System.out.println("Chamada: filtro de type, recusa, fim, tarefa sem audio, perfil e a lista do topo, encerrar.");
    }
}
