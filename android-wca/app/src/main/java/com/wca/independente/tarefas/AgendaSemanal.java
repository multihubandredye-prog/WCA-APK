package com.wca.independente.tarefas;

import java.time.*;
import java.time.zone.ZoneRules;
import java.util.*;

/** Planeja a próxima ocorrência civil. Não cria alarmes nem envia mensagens. */
public final class AgendaSemanal {
    private AgendaSemanal() {}
    /** Dias de 1 (segunda) a 7 (domingo); lista vazia representa todos os dias.
     * Um horário inexistente por mudança de fuso é pulado; em hora repetida usa a primeira ocorrência.
     * O retorno é estritamente posterior ao instante informado. */
    public static Instant proxima(Instant depois, ZoneId zona, LocalTime horario, Set<Integer> dias) {
        return proximaHorarios(depois, zona, List.of(horario), dias);
    }
    /** Variante com vários horários no mesmo dia (repetição dentro de uma janela).
     * Os horários são ordenados; valem as mesmas regras de fuso e dias da versão simples.
     * O retorno é estritamente posterior ao instante informado. */
    public static Instant proximaHorarios(Instant depois, ZoneId zona, List<LocalTime> horarios, Set<Integer> dias) {
        Objects.requireNonNull(depois);Objects.requireNonNull(zona);Objects.requireNonNull(horarios);Objects.requireNonNull(dias);
        if (horarios.isEmpty() || horarios.size()>1440
                || horarios.stream().anyMatch(h -> h==null || h.getSecond()!=0 || h.getNano()!=0)
                || dias.stream().anyMatch(d -> d==null || d<1 || d>7))
            throw new IllegalArgumentException("Agenda inválida");
        List<LocalTime> slots=new ArrayList<>(horarios);Collections.sort(slots);
        LocalDate hoje=depois.atZone(zona).toLocalDate();ZoneRules regras=zona.getRules();
        for (int i=0;i<15;i++) {
            LocalDate data=hoje.plusDays(i);
            if(!dias.isEmpty()&&!dias.contains(data.getDayOfWeek().getValue()))continue;
            for (LocalTime horario : slots) {
                LocalDateTime local=data.atTime(horario);List<ZoneOffset> offsets=regras.getValidOffsets(local);
                if(offsets.isEmpty())continue;
                Instant instante=local.toInstant(offsets.get(0));
                if(instante.isAfter(depois))return instante;
            }
        }
        throw new IllegalStateException("Nenhuma ocorrência encontrada");
    }
    /** Faixa diária com repetição a cada intervalo: a janela pertence ao dia de início, inclusive após meia-noite.
     * Início igual ao fim representa um envio por dia naquele horário; o término é exclusivo.
     * Dias vazios significam todos os dias; valem as mesmas regras de fuso da versão simples.
     * O retorno é estritamente posterior ao instante informado. */
    public static Instant proximaFaixa(Instant depois, ZoneId zona, LocalTime inicio, LocalTime fim, int intervaloMin, Set<Integer> dias) {
        Objects.requireNonNull(depois);Objects.requireNonNull(zona);Objects.requireNonNull(inicio);Objects.requireNonNull(fim);Objects.requireNonNull(dias);
        if (intervaloMin<1 || intervaloMin>1440 || inicio.getSecond()!=0 || inicio.getNano()!=0 || fim.getSecond()!=0 || fim.getNano()!=0
                || dias.stream().anyMatch(d -> d==null || d<1 || d>7))
            throw new IllegalArgumentException("Faixa inválida");
        long duracaoMin=inicio.equals(fim) ? 0 : ((fim.toSecondOfDay()-inicio.toSecondOfDay()+24*3600)%(24*3600))/60;
        long fimExclusivo=inicio.equals(fim) ? 1 : duracaoMin;
        LocalDate hoje=depois.atZone(zona).toLocalDate();ZoneRules regras=zona.getRules();
        Instant melhor=null;
        for (int i=-1;i<8;i++) {
            LocalDate data=hoje.plusDays(i);
            if(!dias.isEmpty()&&!dias.contains(data.getDayOfWeek().getValue()))continue;
            LocalDateTime base=data.atTime(inicio);
            for (long m=0;m<fimExclusivo;m+=intervaloMin) {
                LocalDateTime local=base.plusMinutes(m);List<ZoneOffset> offsets=regras.getValidOffsets(local);
                if(offsets.isEmpty())continue;
                Instant instante=local.toInstant(offsets.get(0));
                if(instante.isAfter(depois)&&(melhor==null||instante.isBefore(melhor)))melhor=instante;
            }
        }
        if(melhor==null)throw new IllegalStateException("Nenhuma ocorrência encontrada");
        return melhor;
    }
}
