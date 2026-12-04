import com.wca.independente.tarefas.JanelaHorario;
import java.time.*;
import java.util.*;
public class TesteJanelaHorario {
 static long tempo(String s) { return ZonedDateTime.parse(s+"-03:00[America/Sao_Paulo]").toInstant().toEpochMilli(); }
 static void ok(boolean x) {if(!x)throw new AssertionError();}
 public static void main(String[] args) {
  ZoneId z=ZoneId.of("America/Sao_Paulo"); Set<Integer> seg=Set.of(1);
  ok(JanelaHorario.permite(tempo("2026-09-14T10:00:00"),z,"09:00","18:00",seg));
  ok(!JanelaHorario.permite(tempo("2026-09-14T18:00:00"),z,"09:00","18:00",seg));
  ok(JanelaHorario.permite(tempo("2026-09-15T01:00:00"),z,"22:00","06:00",seg));
  ok(!JanelaHorario.permite(tempo("2026-09-15T06:00:00"),z,"22:00","06:00",seg));
  ok(!JanelaHorario.permite(tempo("2026-09-16T01:00:00"),z,"22:00","06:00",seg));
  ok(JanelaHorario.permite(tempo("2026-09-14T04:00:00"),z,"00:00","00:00",seg));
  System.out.println("Horários: dias, virada de meia-noite e limites OK");
 }
}
