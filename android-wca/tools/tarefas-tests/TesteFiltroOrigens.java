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
  // Chamada: a mesma lista vale por quem ligou (call.terminate traz o grupo como
  // conversa e o autor separado; a API ainda troca @s.whatsapp.net por @lid).
  String outro="55112222333333@s.whatsapp.net";
  ok(FiltroOrigens.permiteChamada(Set.of(pessoa,grupo),pessoa,pessoa));
  ok(FiltroOrigens.permiteChamada(Set.of(pessoa,grupo),grupo,pessoa));
  ok(FiltroOrigens.permiteChamada(Set.of(pessoa),grupo,"5581999999999@lid"));
  ok(FiltroOrigens.permiteChamada(Set.of("5581999999999@lid"),grupo,pessoa));
  ok(!FiltroOrigens.permiteChamada(Set.of(pessoa),grupo,outro));
  ok(!FiltroOrigens.permiteChamada(Set.of(pessoa),outro,outro));
  String grupo2=FiltroOrigens.normalizar("9876543210-1234567890@g.us");
  ok(!FiltroOrigens.permiteChamada(Set.of(grupo),grupo2,pessoa));  // grupo nao casa por digito
  ok(FiltroOrigens.permiteChamada(Set.of(),grupo,outro));
  // Mensagem continua no casamento exato: aqui o sufixo do autor nao ajuda ninguem.
  ok(!FiltroOrigens.permite(Set.of(pessoa),grupo));
  boolean invalido=false;try{FiltroOrigens.normalizar("12345-12345");}catch(IllegalArgumentException e){invalido=true;}ok(invalido);
  System.out.println("Filtro por usuário e grupo OK");
 }
}
