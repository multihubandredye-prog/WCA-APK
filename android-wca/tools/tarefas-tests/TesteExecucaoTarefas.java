import com.wca.independente.tarefas.ExecucaoTarefas;
import com.wca.independente.tarefas.ExecucaoTarefas.Acao;
import com.wca.independente.tarefas.ExecucaoTarefas.Destinatario;
import com.wca.independente.tarefas.ExecucaoTarefas.Tipo;
import java.util.*;
import static com.wca.independente.tarefas.ExecucaoTarefas.*;

public class TesteExecucaoTarefas {
 static void ok(boolean b) { if (!b) throw new AssertionError(); }
 static void rejeita(Runnable r) {
  try { r.run(); throw new AssertionError("aceitou caso inválido"); }
  catch (IllegalArgumentException esperado) {}
 }
 static Acao acao(Tipo t, String conteudo, List<String> opcoes) {
  return new Acao(t, conteudo, opcoes, "", false, false, false, 0, 0, 0, false, "", "", "");
 }
 public static void main(String[] args) {
  // 1. Destinatário: número, LID e grupo convivem na mesma lista.
  Destinatario usuario=new Destinatario("5581999999999", "Fulano");
  Destinatario grupo=new Destinatario("120363000000000000@g.us", "Grupo");
  ok(jidEfetivo(usuario).equals("5581999999999@s.whatsapp.net"));
  ok(jidEfetivo(grupo).equals("120363000000000000@g.us"));
  ok(jidEfetivo(new Destinatario("5581999999999@s.whatsapp.net","")).equals("5581999999999@s.whatsapp.net"));
  rejeita(() -> new Destinatario("abc", ""));
  rejeita(() -> new Destinatario("", ""));
  rejeita(() -> new Destinatario("123", "")); // curto demais
  rejeita(() -> new Destinatario("5581999999999@x.y", "")); // domínio desconhecido

  // 2. Junção da caixa + catálogo, sem repetir e preservando a ordem.
  List<Destinatario> juntos=juntar(List.of(usuario,grupo),List.of(new Destinatario("5581999999999","duplicado"),new Destinatario("5581888888888","Outro")));
  ok(juntos.size()==3);
  ok(juntos.get(0).rotulo.equals("Fulano"));
  ok(jidEfetivo(juntos.get(1)).equals("120363000000000000@g.us"));
  ok(jidEfetivo(juntos.get(2)).equals("5581888888888@s.whatsapp.net"));
  // limite de 100
  List<Destinatario> cem=new ArrayList<>();
  for(int i=0;i<100;i++) cem.add(new Destinatario("55819999900"+String.format("%02d",i),""));
  ok(juntar(cem,List.of()).size()==100);
  rejeita(() -> juntar(new ArrayList<>(cem){{add(new Destinatario("55819999999",""));}}, List.of()));

  // 3. Ações válidas por tipo.
  ok(acao(Tipo.TEXTO,"Olá",List.of()).usaDestinatarios());
  ok(new Acao(Tipo.IMAGEM,"a".repeat(32),List.of(),"legenda",false,true,false,0,0,0,false,"","","").usaDestinatarios());
  ok(acao(Tipo.ENQUETE,"Pergunta?",List.of("A","B")).usaDestinatarios());
  ok(acao(Tipo.LINK,"https://exemplo.com",List.of()).usaDestinatarios());
  rejeita(() -> acao(Tipo.TEXTO,"   ",List.of()));
  rejeita(() -> acao(Tipo.TEXTO,"oi",List.of("sobra")));
  rejeita(() -> acao(Tipo.ENQUETE,"P?",List.of("A")));
  rejeita(() -> acao(Tipo.ENQUETE,"P?",List.of("A"," ")));
  rejeita(() -> acao(Tipo.LINK,"ftp://x",List.of()));
  rejeita(() -> new Acao(Tipo.IMAGEM,"nao-e-token",List.of(),"",false,false,false,0,0,0,false,"","",""));
  // digitando e duração fora da faixa
  rejeita(() -> new Acao(Tipo.TEXTO,"oi",List.of(),"",false,false,false,0,31,0,false,"","",""));
  rejeita(() -> new Acao(Tipo.TEXTO,"oi",List.of(),"",false,false,false,91,0,0,false,"","",""));

  // 4. Localização: atual sem coordenadas; fixa dentro da faixa.
  ok(new Acao(Tipo.LOCALIZACAO,"",List.of(),"",false,false,false,0,0,0,true,"","","").localizacaoAtual);
  ok(new Acao(Tipo.LOCALIZACAO,"",List.of(),"",false,false,false,0,0,0,false,"-23,5505","-46,6333","").latitude.equals("-23,5505"));
  rejeita(() -> new Acao(Tipo.LOCALIZACAO,"",List.of(),"",false,false,false,0,0,0,false,"91","0",""));
  rejeita(() -> new Acao(Tipo.LOCALIZACAO,"",List.of(),"",false,false,false,0,0,0,false,"0","-181",""));

  // 5. Apagar em tarefa avulsa: só por identificador (o resto depende de perfil).
  ok(!new Acao(Tipo.APAGAR,"ID",List.of(),"",false,false,false,0,0,0,false,"","","ABCD1234").usaDestinatarios());
  Acao porId=new Acao(Tipo.APAGAR,"ID",List.of(),"",false,false,false,0,0,0,false,"","","ABCD1234");
  ok(porId.statusId.equals("ABCD1234"));
  rejeita(() -> new Acao(Tipo.APAGAR,"ID",List.of(),"",false,false,false,0,0,0,false,"","",""));
  rejeita(() -> new Acao(Tipo.APAGAR,"EVENTO",List.of(),"",false,false,false,0,0,0,false,"","","x"));
  rejeita(() -> new Acao(Tipo.APAGAR,"PROPRIA",List.of(),"",false,false,false,0,0,0,false,"","","x"));
  // status
  ok(!acao(Tipo.APAGAR_STATUS,"",List.of()).usaDestinatarios());
  ok(new Acao(Tipo.APAGAR_STATUS_ID,"",List.of(),"",false,false,false,0,0,0,false,"","","ABC123").statusId.equals("ABC123"));
  rejeita(() -> new Acao(Tipo.APAGAR_STATUS_ID,"",List.of(),"",false,false,false,0,0,0,false,"","",""));

  // 6. Encerramento de enquete só existe na enquete.
  ok(new Acao(Tipo.ENQUETE,"P?",List.of("A","B"),"",false,false,false,0,0,30,false,"","","").encerramentoMinutos==30);
  rejeita(() -> new Acao(Tipo.TEXTO,"oi",List.of(),"",false,false,false,0,0,30,false,"","",""));

  System.out.println("Execução avulsa: destinatários, tipos, localização, apagar e enquete OK");
 }
}
