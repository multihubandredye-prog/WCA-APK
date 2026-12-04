import com.wca.independente.tarefas.FiltroOrigens;
import java.util.Set;
public class TesteFiltroOrigens {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] a){
  String pessoa=FiltroOrigens.normalizar(" 5581999999999 ");
  String grupo=FiltroOrigens.normalizar("1234567890-1234567890@g.us");
  ok(pessoa.equals("5581999999999@s.whatsapp.net"));
  ok(FiltroOrigens.permite(Set.of(pessoa,grupo),pessoa));
  ok(FiltroOrigens.permite(Set.of(pessoa,grupo),grupo));
  ok(!FiltroOrigens.permite(Set.of(pessoa),"5581999999999@lid"));
  ok(!FiltroOrigens.permite(Set.of(grupo),pessoa));
  ok(FiltroOrigens.permite(Set.of(),pessoa));
  boolean invalido=false;try{FiltroOrigens.normalizar("12345-12345");}catch(IllegalArgumentException e){invalido=true;}ok(invalido);
  System.out.println("Filtro por usuário e grupo OK");
 }
}
