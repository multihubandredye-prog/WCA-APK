import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.TarefaTexto;
import com.wca.independente.tarefas.OrdemAgenda;
import java.util.*;

/**
 * Ordem dos envios de um perfil agendado e retomada.
 *
 * Caso do print de 20:05: 10 grupos, 2 imagens. O grupo 1 tem de receber as DUAS
 * imagens antes de o grupo 2 receber qualquer coisa.
 */
public class TesteOrdemAgenda {
    static TarefaTexto para(TarefaTexto.Destino destino, List<String> jids) {
        return new TarefaTexto(destino, jids, "conteudo", false, 0, 0);
    }
    /** A mensagem de uma tarefa de midia e' o proprio conteudo (a legenda ou o token). */
    static TarefaTexto midia(TarefaTexto.Destino destino, List<String> jids, String conteudo) {
        return new TarefaTexto(destino, jids, conteudo, false, 0, 0);
    }
    static MotorFluxo.Acao imagem(String token, TarefaTexto t) {
        return new MotorFluxo.Acao(MotorFluxo.TipoAcao.IMAGEM, token, Collections.emptyList(),
            midia(t.destino, t.destinatarios, token), "",
            new MotorFluxo.Imagem("", false, false), 0, null, null, Collections.emptyList(),
            "", "", "", "", "", Collections.emptyList(), "", "", Collections.emptyList());
    }
    static MotorFluxo.Acao texto(String msg, TarefaTexto t) {
        return new MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO, msg, Collections.emptyList(),
            new TarefaTexto(t.destino, t.destinatarios, msg, false, 0, 0), "", null, 0,
            null, null, Collections.emptyList(), "", "", "", "", "", Collections.emptyList(), "", "",
            Collections.emptyList());
    }
    static void igual(Object esperado, Object achado, String caso) {
        if (!esperado.equals(achado)) throw new AssertionError(caso + ": esperado " + esperado + " / achado " + achado);
    }

    public static void main(String[] args) {
        List<String> grupos = List.of("120363000000000111@g.us", "120363000000000222@g.us", "120363000000000333@g.us");
        TarefaTexto t = para(TarefaTexto.Destino.GRUPOS, grupos);

        // 1) duas imagens x tres grupos: grupo por grupo, na ordem da tela
        List<MotorFluxo.Acao> acoes = List.of(imagem("foto1.jpg", t), imagem("foto2.jpg", t));
        List<OrdemAgenda.Item> fila = OrdemAgenda.montar(acoes, Collections.emptySet());
        igual(6, fila.size(), "quantidade de envios");
        igual("120363000000000111@g.us", fila.get(0).destino, "1o destino");
        igual("120363000000000111@g.us", fila.get(1).destino, "2o destino (mesmo grupo)");
        igual("foto1.jpg", fila.get(0).acao.conteudo, "1a imagem");
        igual("foto2.jpg", fila.get(1).acao.conteudo, "2a imagem");
        igual("120363000000000222@g.us", fila.get(2).destino, "so' depois passa para o grupo 2");
        igual("120363000000000333@g.us", fila.get(4).destino, "grupo 3 por ultimo");
        // o antigo (tarefa por tarefa) seria 1,1,1,2,2,2 -- o teste acima barra isso
        igual(3, OrdemAgenda.destinos(acoes).size(), "tres destinos distintos");

        // 2) retomada: o que ja' saiu nao volta
        Set<String> feitos = new HashSet<>(List.of("0|120363000000000111@g.us", "1|120363000000000111@g.us", "0|120363000000000222@g.us"));
        List<OrdemAgenda.Item> resto = OrdemAgenda.montar(acoes, feitos);
        igual(3, resto.size(), "so' o que falta");
        igual("120363000000000222@g.us", resto.get(0).destino, "retoma no grupo que parou");
        igual("foto2.jpg", resto.get(0).acao.conteudo, "retoma na imagem que parou");

        // 3) tarefas mistas: texto para usuarios + imagem para grupos
        List<String> contatos = List.of("5511999990001@s.whatsapp.net");
        MotorFluxo.Acao imgGrupos = imagem("foto.jpg", t);
        MotorFluxo.Acao txtContatos = texto("oi", para(TarefaTexto.Destino.USUARIOS, contatos));
        List<OrdemAgenda.Item> misto = OrdemAgenda.montar(List.of(txtContatos, imgGrupos), Collections.emptySet());
        igual(4, misto.size(), "1 texto x 1 contato + 1 imagem x 3 grupos");
        for (OrdemAgenda.Item it : misto) {
            boolean grupo = it.destino.endsWith("@g.us");
            boolean acaoDeGrupo = it.acao.tarefaTexto.destino == TarefaTexto.Destino.GRUPOS;
            igual(acaoDeGrupo, grupo, "acao de " + it.acao.tarefaTexto.destino + " nao pode cair em " + it.destino);
        }

        // 4) o que nao e' envio nao entra na fila
        // Fixar conversa: nao envia mensagem, mas guarda alvos -- serve para provar
        // que a agenda ignora tipos que nao sao de envio.
        MotorFluxo.Acao lida = new MotorFluxo.Acao(MotorFluxo.TipoAcao.FIXAR_CONVERSA, "1", Collections.emptyList(), null, "", null, 0,
            null, null, List.of("120363000000000111@g.us"), "", "", "", "", "", Collections.emptyList(), "", "", Collections.emptyList());
        igual(false, OrdemAgenda.agendavel(lida), "marcar como lida nao envia");
        igual(true, OrdemAgenda.agendavel(imagem("a.jpg", t)), "imagem entra");
        MotorFluxo.Acao semMidia = new MotorFluxo.Acao(MotorFluxo.TipoAcao.IMAGEM, "x.jpg", Collections.emptyList(), null, "", null, 0,
            null, null, Collections.emptyList(), "", "", "", "", "", Collections.emptyList(), "", "", Collections.emptyList());
        igual(false, OrdemAgenda.agendavel(semMidia), "imagem sem arquivo nao entra");

        // 5) perfil sem destinatario: fila vazia e lista de destinos vazia
        TarefaTexto evento = para(TarefaTexto.Destino.CONVERSA_DO_EVENTO, Collections.emptyList());
        igual(0, OrdemAgenda.destinos(List.of(texto("x", evento))).size(), "conversa do evento nao vale na agenda");

        System.out.println("Agenda: ordem grupo-por-grupo, retomada e tipos OK");
    }
}
