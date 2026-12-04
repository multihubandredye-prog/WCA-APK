import com.wca.independente.tarefas.AgendaSemanal;
import java.time.*;
import java.util.*;
public class TesteAgendaSemanal {
 static void igual(String expected, Instant actual) { if(!Instant.parse(expected).equals(actual))throw new AssertionError(actual); }
 public static void main(String[] args){
  ZoneId br=ZoneId.of("America/Sao_Paulo");
  igual("2026-09-14T11:00:00Z",AgendaSemanal.proxima(Instant.parse("2026-09-13T20:00:00Z"),br,LocalTime.of(8,0),Set.of(1)));
  igual("2026-09-21T11:00:00Z",AgendaSemanal.proxima(Instant.parse("2026-09-14T11:00:00Z"),br,LocalTime.of(8,0),Set.of(1)));
  igual("2026-09-15T11:00:00Z",AgendaSemanal.proxima(Instant.parse("2026-09-14T11:00:00Z"),br,LocalTime.of(8,0),Set.of()));
  ZoneId ny=ZoneId.of("America/New_York");
  igual("2026-03-09T06:30:00Z",AgendaSemanal.proxima(Instant.parse("2026-03-08T06:00:00Z"),ny,LocalTime.of(2,30),Set.of()));
  igual("2026-11-01T05:30:00Z",AgendaSemanal.proxima(Instant.parse("2026-11-01T04:00:00Z"),ny,LocalTime.of(1,30),Set.of()));
  igual("2026-11-02T06:30:00Z",AgendaSemanal.proxima(Instant.parse("2026-11-01T05:30:00Z"),ny,LocalTime.of(1,30),Set.of()));
  System.out.println("Agenda: semana, fronteira e mudanças de fuso OK");
 }
}
