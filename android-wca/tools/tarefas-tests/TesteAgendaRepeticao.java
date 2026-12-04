import com.wca.independente.tarefas.AgendaSemanal;
import java.time.*;
import java.util.*;
public class TesteAgendaRepeticao {
 static void igual(String expected, Instant actual) { if(!Instant.parse(expected).equals(actual))throw new AssertionError(expected+" != "+actual); }
 static List<LocalTime> slots(int h0, int m0, int h1, int m1, int intervalo) {
  List<LocalTime> out=new ArrayList<>();LocalTime t=LocalTime.of(h0,m0),fim=LocalTime.of(h1,m1);
  while(!t.isAfter(fim)) { out.add(t);t=t.plusMinutes(intervalo); }
  return out;
 }
 public static void main(String[] args){
  ZoneId br=ZoneId.of("America/Sao_Paulo");
  List<LocalTime> seg=slots(8,0,20,0,120);
  if(seg.size()!=7||!seg.get(0).equals(LocalTime.of(8,0))||!seg.get(6).equals(LocalTime.of(20,0)))throw new AssertionError(seg.toString());
  igual("2026-09-14T11:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-13T20:00:00Z"),br,seg,Set.of(1)));
  igual("2026-09-14T13:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T11:00:00Z"),br,seg,Set.of(1)));
  igual("2026-09-14T23:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T22:00:00Z"),br,seg,Set.of(1)));
  igual("2026-09-21T11:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T23:00:00Z"),br,seg,Set.of(1)));
  igual("2026-09-14T11:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T10:59:59.999Z"),br,seg,Set.of(1)));
  List<LocalTime> foraOrdem=new ArrayList<>(seg);Collections.reverse(foraOrdem);
  igual("2026-09-14T13:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T11:00:00Z"),br,foraOrdem,Set.of(1)));
  List<LocalTime> min2=slots(8,0,8,6,2);
  igual("2026-09-14T11:02:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T11:01:00Z"),br,min2,Set.of()));
  igual("2026-09-15T11:00:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-09-14T11:06:00Z"),br,min2,Set.of()));
  ZoneId ny=ZoneId.of("America/New_York");
  igual("2026-03-08T07:30:00Z",AgendaSemanal.proximaHorarios(Instant.parse("2026-03-08T06:00:00Z"),ny,List.of(LocalTime.of(2,30),LocalTime.of(3,30)),Set.of()));
  try { AgendaSemanal.proximaHorarios(Instant.now(),br,List.of(),Set.of());throw new AssertionError("vazia aceita"); }
  catch(IllegalArgumentException ok) {}
  try { AgendaSemanal.proximaHorarios(Instant.now(),br,List.of(LocalTime.of(8,0,30)),Set.of());throw new AssertionError("segundos aceitos"); }
  catch(IllegalArgumentException ok) {}
  System.out.println("Agenda: repetição em janela, ordem, fronteira e fuso OK");
 }
}
