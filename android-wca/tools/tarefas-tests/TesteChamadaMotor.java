import com.wca.independente.tarefas.MotorFluxo;
import java.util.*;
import static com.wca.independente.tarefas.MotorFluxo.*;

/**
 * Gatilho e tarefa de chamada no motor puro.
 *
 * Cobre o que a API entrega de torta: o tipo vem com acento ("vídeo") quando o
 * usuario digitou a mao, quem liga aparece ora como "55...@s.whatsapp.net"
 * ora como "55...@lid", e o call.terminate nao traz tipo nenhum. Tambem fixa a
 * decisao de que chamada recusada e' uma chamada recebida (o gatilho CHAMADA
 * continua casando) e que a tarefa CHAMADA aceita existir sem audio.
 */
public class TesteChamadaMotor {
    static void ok(boolean b) { if (!b) throw new AssertionError(); }
    static void recusa(Runnable r) {
        try { r.run(); throw new AssertionError("aceito sem erro"); } catch (IllegalArgumentException esperado) {}
    }
    static Gatilho g(TipoEvento tipo, String chamadaTipo, String... numeros) {
        return new Gatilho(tipo, Comparacao.IGUAL, "", List.of(), 0, "", "", List.of(), chamadaTipo, Arrays.asList(numeros));
    }
    static Evento chamada(TipoEvento tipo, String tipoChamada, boolean recusada, String de, String id) {
        return new Evento("conta", de, de, id, Origem.INDIVIDUAL, tipo, false, "", List.of(), "",
            System.currentTimeMillis(), "", tipoChamada, recusada, "");
    }
    static String[] onzeNumeros() {
        String[] r = new String[11];
        for (int i = 0; i < 11; i++) r[i] = "55819999900" + (i < 10 ? "0" + i : "" + i);
        return r;
    }

    public static void main(String[] args) {
        // 1) normalizacao dos filtros do gatilho
        ok(g(TipoEvento.CHAMADA, "vídeo").chamadaTipo.equals("video"));
        ok(g(TipoEvento.CHAMADA, "AUDIO").chamadaTipo.equals("audio"));
        ok(g(TipoEvento.CHAMADA, "").chamadaTipo.equals(""));
        ok(g(TipoEvento.CHAMADA, "audio", " 55 (81) 91234-5678 ", "+55 81 91234 5678")
            .chamadaNumeros.equals(List.of("5581912345678")));
        recusa(() -> g(TipoEvento.CHAMADA, "ligacao"));
        recusa(() -> g(TipoEvento.CHAMADA, "audio", "1234"));
        recusa(() -> g(TipoEvento.CHAMADA, "audio", onzeNumeros()));
        // Fora dos tres gatilhos de chamada os campos sao zerados, sem erro.
        Gatilho texto = new Gatilho(TipoEvento.TEXTO, Comparacao.IGUAL, "oi", List.of(), 0,
            "", "", List.of(), "audio", List.of("5581912345678"));
        ok(texto.chamadaTipo.isEmpty() && texto.chamadaNumeros.isEmpty());

        // 2) o aviso de fim nao conhece o tipo da chamada
        recusa(() -> g(TipoEvento.CHAMADA_ENCERRADA, "audio"));
        ok(g(TipoEvento.CHAMADA_ENCERRADA, "", "5581912345678").chamadaNumeros.size() == 1);
        ok(g(TipoEvento.CHAMADA_RECUSADA, "video").chamadaTipo.equals("video"));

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
        // 4) filtro por numero: o sufixo do JID nao importa, e o numero limpo casa
        ok(chamadaCasa(oferta, g(TipoEvento.CHAMADA, "", "5581912345678")));
        ok(chamadaCasa(recusada, g(TipoEvento.CHAMADA_RECUSADA, "", "5581912345678")));
        ok(!chamadaCasa(oferta, g(TipoEvento.CHAMADA, "", "551133334444")));
        ok(!chamadaCasa(fim, g(TipoEvento.CHAMADA_ENCERRADA, "", "551133334444")));

        // 5) a tarefa de chamada
        Acao muda = new Acao(TipoAcao.CHAMADA, "", List.of(), 0, "");
        ok(muda.conteudo.isEmpty() && muda.chamadaDuracao == 0 && muda.chamadaAudioUrl.isEmpty());
        Acao comUrl = new Acao(TipoAcao.CHAMADA, "", List.of(), 30, "https://exemplo.com/oi.mp3");
        ok(comUrl.chamadaDuracao == 30 && comUrl.chamadaAudioUrl.equals("https://exemplo.com/oi.mp3"));
        ok(new Acao(TipoAcao.CHAMADA, "0123456789abcdef0123456789abcdef", List.of(), 15, "").conteudo
            .equals("0123456789abcdef0123456789abcdef"));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "arquivo.mp3", List.of(), 15, ""));   // nao e' token
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), 601, ""));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), -1, ""));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of(), 15, "exemplo.com/oi.mp3"));
        recusa(() -> new Acao(TipoAcao.CHAMADA, "", List.of("1"), 15, ""));
        // Fora da chamada os campos nao vazam para outra tarefa.
        Acao saudacao = new Acao(TipoAcao.TEXTO, "Oi", List.of(), 45, "https://exemplo.com/oi.mp3");
        ok(saudacao.chamadaDuracao == 0 && saudacao.chamadaAudioUrl.isEmpty());

        // 6) perfil com gatilho e tarefa de chamada, pelo avaliar()
        Etapa etapa = new Etapa("resposta", List.of(
            new Acao(TipoAcao.TEXTO, "Vi sua ligação, posso ajudar?", List.of()),
            new Acao(TipoAcao.CHAMADA, "", List.of(), 30, "")), List.of());
        Fluxo f = new Fluxo("id", "conta", true, Origem.INDIVIDUAL, TipoEvento.CHAMADA_RECUSADA,
            Comparacao.IGUAL, "", "resposta", List.of(etapa));
        ok(MotorFluxo.avaliar(f, recusada, null, null).get().acoes.size() == 2);
        ok(MotorFluxo.avaliar(f, oferta, null, null).isEmpty());     // atendida nao e' recusada
        // No modo gatilho unico o perfil nao guarda filtros: qualquer recusada aciona.
        ok(MotorFluxo.avaliar(f, chamada(TipoEvento.CHAMADA, "audio", true, "551133334444@lid", "c9"),
            null, null).isPresent());
        Fluxo comFiltro = new Fluxo("filtro", "conta", true, Origem.INDIVIDUAL, "resposta", List.of(etapa),
            List.of(g(TipoEvento.CHAMADA_RECUSADA, "video", "5581912345678")), Operador.OU, false, false);
        ok(MotorFluxo.avaliar(comFiltro, recusada, null, null).get().acoes.size() == 2);
        ok(MotorFluxo.avaliar(comFiltro, chamada(TipoEvento.CHAMADA, "audio", true, "5581912345678@lid", "c3"),
            null, null).isEmpty());                                   // audio, e o filtro e' video
        ok(MotorFluxo.avaliar(comFiltro, chamada(TipoEvento.CHAMADA, "video", true, "551133334444@lid", "c4"),
            null, null).isEmpty());                                   // numero fora da lista
        // O mesmo gatilho no modo de gatilhos do catalogo tambem funciona.
        Fluxo multi = new Fluxo("multi", "conta", true, Origem.INDIVIDUAL, "resposta", List.of(etapa),
            List.of(g(TipoEvento.CHAMADA_ENCERRADA, "", "5581912345678")), Operador.OU, false, false);
        ok(MotorFluxo.avaliar(multi, fim, null, null).get().acoes.size() == 2);
        ok(MotorFluxo.avaliar(multi, chamada(TipoEvento.CHAMADA_ENCERRADA, "", false, "551133334444@s.whatsapp.net", "c8"),
            null, null).isEmpty());
        // Chamada nao aciona perfil de mensagem, nem o contrario.
        Fluxo deTexto = new Fluxo("texto", "conta", true, Origem.INDIVIDUAL, TipoEvento.TEXTO,
            Comparacao.CONTEM, "oi", "resposta", List.of(etapa));
        ok(MotorFluxo.avaliar(deTexto, recusada, null, null).isEmpty());
        ok(MotorFluxo.avaliar(deTexto, new Evento("conta", "5581912345678@s.whatsapp.net",
            "5581912345678@s.whatsapp.net", "m1", Origem.INDIVIDUAL, TipoEvento.TEXTO, false,
            "oi tudo bem?", List.of(), ""), null, null).get().acoes.size() == 2);
        System.out.println("Chamada: filtros, recusa, fim, tarefa sem audio e perfil pelo avaliar().");
    }
}
