package com.wca.independente.tarefas;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Monta a fila de envios de um perfil agendado: grupo por grupo.
 *
 * O usuario pediu expressamente (print 20:05): "o grupo numero um recebe TODAS
 * as imagens, o grupo dois recebe todas, e assim por diante". Antes o laco era
 * por tarefa (todas as acoes no grupo 1, depois todas no grupo 2), e um envio
 * grande passava a sensacao de que so' alguns grupos tinham recebido.
 *
 * Regras:
 *  - a ordem dos destinos e' a da primeira acao que declara destinatarios;
 *  - dentro do destino, a ordem e' a da tela;
 *  - acoes com CONVERSA_DO_EVENTO nao entram (agenda nao tem evento);
 *  - uma acao de USUARIOS nao tenta um grupo e vice-versa;
 *  - o que ja' esta em `feitos` (retomada) e' pulado.
 *
 * Fica em Java puro, sem Android, para o teste poder rodar no CI.
 */
public final class OrdemAgenda {
    private OrdemAgenda() {}

    /** Um envio: posicao da acao na etapa, acao e destino. */
    public static final class Item {
        public final int posicao;
        public final MotorFluxo.Acao acao;
        public final String destino;
        Item(int posicao, MotorFluxo.Acao acao, String destino) {
            this.posicao=posicao; this.acao=acao; this.destino=destino;
        }
    }

    /** A acao entra na agenda? (as mesmas que o motor agendado sabe enviar) */
    public static boolean agendavel(MotorFluxo.Acao a) {
        if (a==null || a.tipo==null) return false;
        switch (a.tipo) {
            case TEXTO: case ENQUETE: case LINK: case LOCALIZACAO:
                return true;
            case IMAGEM: case VIDEO: case AUDIO: case DOCUMENTO:
                return a.imagem!=null;
            default:
                return false;
        }
    }

    /** Ordem dos destinos: a da primeira acao que tem destinatarios proprios. */
    public static List<String> destinos(List<MotorFluxo.Acao> acoes) {
        LinkedHashSet<String> saida=new LinkedHashSet<>();
        for (MotorFluxo.Acao a : acoes) {
            if (!agendavel(a) || a.tarefaTexto==null) continue;
            if (a.tarefaTexto.destino==TarefaTexto.Destino.CONVERSA_DO_EVENTO) continue;
            saida.addAll(a.tarefaTexto.resolver(null));
        }
        return new ArrayList<>(saida);
    }

    /** Fila final: para cada destino, todas as acoes, na ordem da tela. */
    public static List<Item> montar(List<MotorFluxo.Acao> acoes, Set<String> feitos) {
        List<Item> fila=new ArrayList<>();
        for (String destino : destinos(acoes)) {
            boolean grupo=destino.endsWith("@g.us");
            for (int i=0;i<acoes.size();i++) {
                MotorFluxo.Acao a=acoes.get(i);
                if (!agendavel(a) || a.tarefaTexto==null) continue;
                TarefaTexto t=a.tarefaTexto;
                if (t.destino==TarefaTexto.Destino.CONVERSA_DO_EVENTO) continue;
                if (t.destino==TarefaTexto.Destino.GRUPOS && !grupo) continue;
                if (t.destino==TarefaTexto.Destino.USUARIOS && grupo) continue;
                if (!t.destinatarios.contains(destino)) continue;
                if (feitos!=null && feitos.contains(i+"|"+destino)) continue;
                fila.add(new Item(i,a,destino));
            }
        }
        return fila;
    }
}
