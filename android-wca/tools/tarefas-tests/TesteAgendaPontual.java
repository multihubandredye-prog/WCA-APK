import com.wca.independente.tarefas.AgendaPontual;
import java.time.*;
public class TesteAgendaPontual {
 static void igual(String esperado, Instant currentFlow){if(!Instant.parse(esperado).equals(currentFlow))throw new AssertionError(currentFlow);}
 static void invalido(Runnable r){try{r.run();throw new AssertionError("aceitou horário inválido");}catch(IllegalArgumentException ok){}}
 public static void main(String[] args){
  ZoneId br=ZoneId.of("America/Sao_Paulo"),ny=ZoneId.of("America/New_York");
  Instant agora=Instant.parse("2026-09-14T10:00:00Z");
  igual("2026-09-14T11:00:00Z",AgendaPontual.calcular(LocalDate.of(2026,9,14),LocalTime.of(8,0),br,agora));
  invalido(()->AgendaPontual.calcular(LocalDate.of(2026,9,14),LocalTime.of(7,0),br,agora));
  invalido(()->AgendaPontual.calcular(LocalDate.of(2026,3,8),LocalTime.of(2,30),ny,Instant.parse("2026-03-01T00:00:00Z")));
  igual("2026-11-01T05:30:00Z",AgendaPontual.calcular(LocalDate.of(2026,11,1),LocalTime.of(1,30),ny,Instant.parse("2026-10-01T00:00:00Z")));
  System.out.println("Agenda pontual: futuro, passado e fuso OK");
 }
}
