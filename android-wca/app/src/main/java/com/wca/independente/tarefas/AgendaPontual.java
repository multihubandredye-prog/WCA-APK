package com.wca.independente.tarefas;

import java.time.*;
import java.util.*;

/** Cálculo civil de um horário pontual; não registra alarmes nem faz envios. */
public final class AgendaPontual {
    private AgendaPontual() {}
    public static Instant calcular(LocalDate data, LocalTime hora, ZoneId zona, Instant agora) {
        Objects.requireNonNull(data);Objects.requireNonNull(hora);Objects.requireNonNull(zona);Objects.requireNonNull(agora);
        if (hora.getSecond()!=0 || hora.getNano()!=0) throw new IllegalArgumentException("Horário deve ter precisão de minuto");
        LocalDateTime local=data.atTime(hora);
        List<ZoneOffset> offsets=zona.getRules().getValidOffsets(local);
        if (offsets.isEmpty()) throw new IllegalArgumentException("Horário inexistente neste fuso");
        Instant instante=local.toInstant(offsets.get(0));
        if (!instante.isAfter(agora)) throw new IllegalArgumentException("Horário precisa estar no futuro");
        return instante;
    }
}
