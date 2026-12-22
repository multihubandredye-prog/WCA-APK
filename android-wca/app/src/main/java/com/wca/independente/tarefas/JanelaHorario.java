package com.wca.independente.tarefas;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/** Dias 1..7 (segunda a domingo); uma janela que atravessa meia-noite pertence ao dia em que começou. */
public final class JanelaHorario {
    private JanelaHorario() {}
    public static boolean permite(long instante, ZoneId fuso, String inicio, String fim, Set<Integer> days) {
        LocalTime a=LocalTime.parse(inicio), b=LocalTime.parse(fim);
        ZonedDateTime local=Instant.ofEpochMilli(instante).atZone(fuso);
        LocalTime hour=local.toLocalTime(); int dia=local.getDayOfWeek().getValue();
        boolean dentro;
        if (a.equals(b)) dentro=true; // mesmo horário significa 24 horas
        else if (a.isBefore(b)) dentro=!hour.isBefore(a) && hour.isBefore(b);
        else { dentro=!hour.isBefore(a) || hour.isBefore(b); if (hour.isBefore(b)) dia=dia==1?7:dia-1; }
        return dentro && (days.isEmpty() || days.contains(dia));
    }
}
