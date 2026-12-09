import com.wca.independente.tarefas.TarefaTexto;
import java.util.*;
import static com.wca.independente.tarefas.TarefaTexto.Destino.*;
public class TesteTarefaTexto {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void falha(Runnable r){try {r.run();throw new AssertionError("deveria falhar");}catch(IllegalArgumentException esperado){}}
 public static void main(String[] args){
  TarefaTexto u=new TarefaTexto(USUARIOS,List.of("5581999999999","123456789@lid"),"Olá",true,86400,3);
  ok(u.resolver(null).equals(List.of("5581999999999@s.whatsapp.net","123456789@lid")) && u.encaminhada && u.digitandoSegundos==3);
  TarefaTexto g=new TarefaTexto(GRUPOS,List.of("1234567890-1234567890@g.us"),"Olá",false,0,0);
  ok(g.resolver(null).size()==1);
  TarefaTexto resposta=new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0);
  ok(resposta.resolver("1234567890@g.us").get(0).endsWith("@g.us"));falha(()->resposta.resolver(null));
  falha(()->new TarefaTexto(GRUPOS,List.of("5581999999999"),"Oi",false,0,0));
  falha(()->new TarefaTexto(USUARIOS,List.of("1234567890@g.us"),"Oi",false,0,0));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999","5581999999999@s.whatsapp.net"),"Oi",false,0,0));
  falha(()->new TarefaTexto(USUARIOS,List.of(),"Oi",false,0,0));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,1,0));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,31));
  TarefaTexto grupoEvento=new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0,"GRUPOS");
  ok(grupoEvento.resolver("1234567890@g.us").size()==1);
  falha(()->grupoEvento.resolver("5581999999999@s.whatsapp.net"));
  TarefaTexto usuarioEvento=new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0,"USUARIOS");
  falha(()->usuarioEvento.resolver("1234567890@g.us"));
  falha(()->new TarefaTexto(GRUPOS,List.of("1234567890@g.us"),"Oi",false,0,0,"USUARIOS"));
  TarefaTexto citacao=new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0,"",true);
  ok(citacao.citarMensagem && citacao.resolver("1234567890@g.us").size()==1);
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",true));
  falha(()->new TarefaTexto(GRUPOS,List.of("1234567890@g.us"),"Oi",false,0,0,"",true));
  ok(!resposta.citarMensagem);
  // Citacao com ID informado: o ID libera o destino escolhido (perfil sem conversa
  // de origem, ex.: horario marcado), mas so' quando o ID e' utilizavel.
  TarefaTexto citId=new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",true," ABC123DEF456 ");
  ok(citId.citarMensagem && citId.idCitar.equals("ABC123DEF456") && citId.resolver(null).size()==1);
  ok(new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0,"",true,"3EB0087G2ASKJ").idCitar.equals("3EB0087G2ASKJ"));
  ok(new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"Oi",false,0,0,"",true).idCitar.equals(""));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",true,"ab"));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",true,"3EB0!@#"));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",true,"   "));
  falha(()->new TarefaTexto(USUARIOS,List.of("5581999999999"),"Oi",false,0,0,"",false,"ABC123"));
  falha(()->new TarefaTexto(CONVERSA_DO_EVENTO,List.of(),"ABC123",false,0,0,"",false,true,"ABC123"));
  System.out.println("Parâmetros de tarefa de texto individual/grupo OK");
 }
}
