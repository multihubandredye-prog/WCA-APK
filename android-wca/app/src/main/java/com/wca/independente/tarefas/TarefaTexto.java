package com.wca.independente.tarefas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Parâmetros das duas tarefas de texto; não realiza chamadas nem interpreta números como LIDs. */
public final class TarefaTexto {
    public enum Destino { CONVERSA_DO_EVENTO, USUARIOS, GRUPOS }
    public final Destino destino;
    public final String categoria;
    public final List<String> destinatarios;
    public final String mensagem;
    public final boolean encaminhada, citarMensagem;
    /**
     * Identificador da mensagem a citar, quando a citação não é a do gatilho.
     *
     * Vazio significa "cita a mensagem recebida que acionou o perfil" (o caminho
     * antigo). Preenchido, a citação passa a ser aquela mensagem, e o destino pode
     * ser uma lista escolhida: sem evento não há mensagem do gatilho para citar, e
     * era isso que tornava a tarefa impossível num perfil de horário.
     */
    public final String idCitar;
    public final int duracaoSegundos, digitandoSegundos;

    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,"");
    }
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, String categoria) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,categoria,false,false);
    }
    /** A exclusao usa a mensagem como identificador opcional: pode ficar vazia. */
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, boolean identificador) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,"",false,identificador);
    }
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, String categoria, boolean citarMensagem) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,categoria,citarMensagem,false,"");
    }
    /** Citação com identificador próprio (o editor chama de "ID informado"). */
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, String categoria, boolean citarMensagem, String idCitar) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,categoria,citarMensagem,false,idCitar);
    }
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, String categoria, boolean citarMensagem, boolean identificador) {
        this(destino,destinatarios,mensagem,encaminhada,duracaoSegundos,digitandoSegundos,categoria,citarMensagem,identificador,"");
    }
    public TarefaTexto(Destino destino, List<String> destinatarios, String mensagem,
                       boolean encaminhada, int duracaoSegundos, int digitandoSegundos, String categoria, boolean citarMensagem, boolean identificador, String idCitar) {
        this.idCitar = idCitar == null ? "" : idCitar.trim();
        if (!this.idCitar.isEmpty() && !citarMensagem) throw new IllegalArgumentException("Identificador de citação sem citação");
        if (identificador && !this.idCitar.isEmpty()) throw new IllegalArgumentException("Exclusão não cita mensagem");
        if (!this.idCitar.isEmpty() && !this.idCitar.matches("[0-9A-Za-z._-]{3,200}")) throw new IllegalArgumentException("Identificador da mensagem a citar inválido");
        if (citarMensagem && this.idCitar.isEmpty() && destino != Destino.CONVERSA_DO_EVENTO) throw new IllegalArgumentException("Citação exige a conversa do evento");
        if (identificador) {
            this.citarMensagem=false;
            if (categoria == null || !categoria.isEmpty()) throw new IllegalArgumentException("Tipo de tarefa inválido");
            if (destino==null || destinatarios==null || mensagem==null || mensagem.length()>200) throw new IllegalArgumentException("Tarefa de texto incompleta");
            if (duracaoSegundos!=0 || digitandoSegundos!=0) throw new IllegalArgumentException("Exclusão não usa tempo");
            if (!destinatarios.isEmpty()) throw new IllegalArgumentException("Exclusão não tem destinatários");
            this.categoria=""; this.destino=destino; this.destinatarios=Collections.emptyList(); this.mensagem=mensagem;
            this.encaminhada=false; this.duracaoSegundos=0; this.digitandoSegundos=0;
            return;
        }
        this.citarMensagem=citarMensagem;
        if (categoria == null || !(categoria.isEmpty() || categoria.equals("USUARIOS") || categoria.equals("GRUPOS"))) throw new IllegalArgumentException("Tipo de tarefa inválido");
        if (destino != null && destino != Destino.CONVERSA_DO_EVENTO && !categoria.isEmpty() && !destino.name().equals(categoria)) throw new IllegalArgumentException("Tipo e destinatário incompatíveis");
        this.categoria=categoria;
        if (destino == null || destinatarios == null || mensagem == null || mensagem.trim().isEmpty() || mensagem.length()>5000)
            throw new IllegalArgumentException("Tarefa de texto incompleta");
        if (!(duracaoSegundos==0 || duracaoSegundos==86400 || duracaoSegundos==604800 || duracaoSegundos==7776000))
            throw new IllegalArgumentException("Duração inválida");
        if (digitandoSegundos<0 || digitandoSegundos>30) throw new IllegalArgumentException("Duração de digitação inválida");
        if (destinatarios.size()>100) throw new IllegalArgumentException("Destinatários demais");
        Set<String> unicos=new LinkedHashSet<>();
        for(String item : destinatarios) {
            String jid=FiltroOrigens.normalizar(item);
            if (destino==Destino.CONVERSA_DO_EVENTO || (destino==Destino.GRUPOS)!=jid.endsWith("@g.us"))
                throw new IllegalArgumentException("Destinatário não corresponde ao tipo da tarefa");
            if(!unicos.add(jid)) throw new IllegalArgumentException("Destinatário repetido");
        }
        if(destino!=Destino.CONVERSA_DO_EVENTO && unicos.isEmpty()) throw new IllegalArgumentException("Informe destinatários");
        this.destino=destino;this.destinatarios=Collections.unmodifiableList(new ArrayList<>(unicos));
        this.mensagem=mensagem;this.encaminhada=encaminhada;this.duracaoSegundos=duracaoSegundos;this.digitandoSegundos=digitandoSegundos;
    }
    /** Uma execução sem evento só pode usar destinatários explícitos. */
    public List<String> resolver(String conversaEvento) {
        if(destino!=Destino.CONVERSA_DO_EVENTO) return destinatarios;
        if(conversaEvento==null || conversaEvento.trim().isEmpty()) throw new IllegalArgumentException("Conversa do evento indisponível");
        String jid=FiltroOrigens.normalizar(conversaEvento);
        if (!categoria.isEmpty() && categoria.equals("GRUPOS") != jid.endsWith("@g.us")) throw new IllegalArgumentException("Conversa não corresponde ao tipo da tarefa");
        return Collections.singletonList(jid);
    }
}
