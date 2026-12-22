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
        public final int position;
        public final MotorFluxo.Acao action;
        public final String target;
        Item(int position, MotorFluxo.Acao action, String target) {
            this.position=position; this.action=action; this.target=target;
        }
    }

    /** A acao entra na agenda? (as mesmas que o motor agendado sabe enviar) */
    public static boolean agendavel(MotorFluxo.Acao a) {
        if (a==null || a.type==null) return false;
        switch (a.type) {
            case TEXTO: case ENQUETE: case LINK: case LOCALIZACAO:
                return true;
            case IMAGEM: case VIDEO: case AUDIO: case DOCUMENTO:
                return a.image!=null;
            default:
                return false;
        }
    }

    /** Ordem dos destinos: a da primeira acao que tem destinatarios proprios. */
    public static List<String> target(List<MotorFluxo.Acao> actions) {
        LinkedHashSet<String> saida=new LinkedHashSet<>();
        for (MotorFluxo.Acao a : actions) {
            if (!agendavel(a) || a.taskText==null) continue;
            if (a.taskText.target==TarefaTexto.Destino.CONVERSA_DO_EVENTO) continue;
            saida.addAll(a.taskText.resolver(null));
        }
        return new ArrayList<>(saida);
    }

    /** Fila final: para cada destino, todas as acoes, na ordem da tela. */
    public static List<Item> montar(List<MotorFluxo.Acao> actions, Set<String> feitos) {
        List<Item> fila=new ArrayList<>();
        for (String target : target(actions)) {
            boolean group=target.endsWith("@g.us");
            for (int i=0;i<actions.size();i++) {
                MotorFluxo.Acao a=actions.get(i);
                if (!agendavel(a) || a.taskText==null) continue;
                TarefaTexto t=a.taskText;
                if (t.target==TarefaTexto.Destino.CONVERSA_DO_EVENTO) continue;
                if (t.target==TarefaTexto.Destino.GRUPOS && !group) continue;
                if (t.target==TarefaTexto.Destino.USUARIOS && group) continue;
                if (!t.recipient.contains(target)) continue;
                if (feitos!=null && feitos.contains(i+"|"+target)) continue;
                fila.add(new Item(i,a,target));
            }
        }
        return fila;
    }
}
