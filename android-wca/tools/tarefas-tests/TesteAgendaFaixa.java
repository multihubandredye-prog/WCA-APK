import com.wca.independente.tarefas.AgendaSemanal;
import java.time.*;
import java.util.*;
public class TesteAgendaFaixa {
 static void igual(String expected, Instant actual) { if(!Instant.parse(expected).equals(actual))throw new AssertionError(expected+" != "+actual); }
 static Instant faixa(String depois, ZoneId zona, int h0, int m0, int h1, int m1, int intervalo, Set<Integer> dias) {
  return AgendaSemanal.proximaFaixa(Instant.parse(depois),zona,LocalTime.of(h0,m0),LocalTime.of(h1,m1),intervalo,dias);
 }
 public static void main(String[] args){
  ZoneId br=ZoneId.of("America/Sao_Paulo");
  igual("2026-09-14T14:00:00Z",faixa("2026-09-14T13:30:00Z",br,9,0,18,0,60,Set.of()));
  igual("2026-09-15T12:00:00Z",faixa("2026-09-14T20:30:00Z",br,9,0,18,0,60,Set.of()));
  igual("2026-09-14T15:00:00Z",faixa("2026-09-14T14:00:00Z",br,9,0,18,0,60,Set.of()));
  igual("2026-09-15T01:00:00Z",faixa("2026-09-15T00:00:00Z",br,22,0,2,0,60,Set.of(1)));
  igual("2026-09-15T04:00:00Z",faixa("2026-09-15T03:30:00Z",br,22,0,2,0,60,Set.of(1)));
  igual("2026-09-22T01:00:00Z",faixa("2026-09-15T04:30:00Z",br,22,0,2,0,60,Set.of(1)));
  igual("2026-09-15T11:00:00Z",faixa("2026-09-14T12:00:00Z",br,8,0,8,0,30,Set.of()));
  igual("2026-09-16T12:00:00Z",faixa("2026-09-14T12:00:00Z",br,9,0,10,0,30,Set.of(3)));
  ZoneId ny=ZoneId.of("America/New_York");
  igual("2026-03-08T07:00:00Z",faixa("2026-03-08T06:00:00Z",ny,1,0,4,0,60,Set.of()));
  try { AgendaSemanal.proximaFaixa(Instant.now(),br,LocalTime.of(9,0),LocalTime.of(18,0),0,Set.of());throw new AssertionError("intervalo 0 aceito"); }
  catch(IllegalArgumentException ok) {}
  try { AgendaSemanal.proximaFaixa(Instant.now(),br,LocalTime.of(9,0),LocalTime.of(18,0),1441,Set.of());throw new AssertionError("intervalo 1441 aceito"); }
  catch(IllegalArgumentException ok) {}
  try { AgendaSemanal.proximaFaixa(Instant.now(),br,LocalTime.of(9,0,30),LocalTime.of(18,0),60,Set.of());throw new AssertionError("segundos aceitos"); }
  catch(IllegalArgumentException ok) {}
  try { AgendaSemanal.proximaFaixa(Instant.now(),br,LocalTime.of(9,0),LocalTime.of(18,0),60,Set.of(8));throw new AssertionError("dia 8 aceito"); }
  catch(IllegalArgumentException ok) {}
  // Inicio = Fim sem "A cada" (intervalo 1): UM envio por dia naquele horario.
  igual("2026-09-14T12:00:00Z",faixa("2026-09-14T11:30:00Z",br,9,0,9,0,1,Set.of()));
  igual("2026-09-15T12:00:00Z",faixa("2026-09-14T12:00:01Z",br,9,0,9,0,1,Set.of()));
  System.out.println("Agenda: faixa com repeticao, dia de inicio, termino exclusivo, Inicio=Fim e fuso OK");
 }
}
