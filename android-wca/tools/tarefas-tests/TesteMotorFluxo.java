import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.TarefaTexto;
import java.util.*;
import static com.wca.independente.tarefas.MotorFluxo.*;
public class TesteMotorFluxo {
 static Evento ev(String conta, Origem origem, TipoEvento type, boolean proprio, String texto, String... votos) {
  return new Evento(conta,"chat","autor","msg1",origem,type,proprio,texto,Arrays.asList(votos),"enquete-1");
 }
 static Evento evx(String conta, TipoEvento type, String texto, String extensao, boolean confiavel) {
  return new Evento(conta,"chat","autor","msg1",Origem.INDIVIDUAL,type,false,texto,List.of(),"",System.currentTimeMillis(),extensao,confiavel);
 }
 static void ok(boolean b) { if(!b) throw new AssertionError(); }
 public static void main(String[] args) {
  Acao img=new Acao(TipoAcao.IMAGEM,"arquivo-privado",List.of()), texto=new Acao(TipoAcao.TEXTO,"Olá",List.of());
  TarefaTexto ttVid=new TarefaTexto(TarefaTexto.Destino.USUARIOS,List.of("5581999999999"),"tok",false,0,0);
  Acao vid=new Acao(TipoAcao.VIDEO,"tok",List.of(),ttVid,"",new Imagem("leg",false,false));
  ok(vid.image!=null&&!vid.image.comprimir);
  try { new Acao(TipoAcao.VIDEO,"tok",List.of(),ttVid,"",null);throw new AssertionError("vídeo sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  TarefaTexto ttAud=new TarefaTexto(TarefaTexto.Destino.USUARIOS,List.of("5581999999999"),"tok",false,0,5);
  Acao aud=new Acao(TipoAcao.AUDIO,"tok",List.of(),ttAud,"",new Imagem("",false,false));
  ok(aud.image!=null);
  try { new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",new Imagem("",false,false));throw new AssertionError("arquivo sem legenda aceito"); } catch (IllegalArgumentException esperado) {}
  Acao doc=new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",new Imagem("L",false,false));
  ok(doc.image!=null);
  try { new Acao(TipoAcao.AUDIO,"tok",List.of(),ttAud,"",null);throw new AssertionError("áudio sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",null);throw new AssertionError("arquivo sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  Etapa ordenada=new Etapa("ordem",List.of(texto),List.of(new Opcao("a","ordem")),true,0);
  ok(ordenada.posicaoMenu==0);
  try { new Etapa("erro",List.of(texto),List.of(),true,2);throw new AssertionError("ordem inválida aceita"); } catch (IllegalArgumentException esperado) {}
  Etapa menu=new Etapa("menu",List.of(texto,img,img),List.of(new Opcao("1","submenu"),new Opcao("2","fim")));
  Etapa sub=new Etapa("submenu",List.of(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"))),List.of(new Opcao("A","fim"),new Opcao("B","menu")));
  Etapa fim=new Etapa("fim",List.of(new Acao(TipoAcao.AUDIO,"audio",List.of()),new Acao(TipoAcao.VIDEO,"video",List.of())),List.of());
  Fluxo f=new Fluxo("id","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.CONTEM,"oi","menu",List.of(menu,sub,fim));
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"OI, tudo bem?"),null,null).get().actions.size()==3);
  ok(MotorFluxo.avaliar(f,ev("outra",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.GRUPO,TipoEvento.TEXTO,false,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,true,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"1"),"menu",null).get().step.equals("submenu"));
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A"),"submenu","enquete-1").get().encerrado);
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A","B"),"submenu","enquete-1").isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),"step-removida",null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A"),"submenu","outra-enquete").isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A"),"submenu",null).isEmpty());
  Fluxo ambos=new Fluxo("ambos","conta",true,Origem.AMBOS,TipoEvento.TEXTO,Comparacao.IGUAL,"oi","menu",List.of(menu,sub,fim));
  ok(MotorFluxo.avaliar(ambos,ev("conta",Origem.GRUPO,TipoEvento.TEXTO,false,"oi"),null,null).isPresent());
  ok(MotorFluxo.avaliar(ambos,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),null,null).isPresent());
  Fluxo desligado=new Fluxo("off","conta",false,Origem.AMBOS,TipoEvento.TEXTO,Comparacao.IGUAL,"oi","menu",List.of(menu,sub,fim));
  ok(MotorFluxo.avaliar(desligado,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),null,null).isEmpty());
  boolean invalid=false;try {new Fluxo("i","a",true,Origem.GRUPO,TipoEvento.TEXTO,Comparacao.IGUAL,"oi","menu",List.of(menu));}catch(IllegalArgumentException e){invalid=true;}ok(invalid);
  // Resposta do menu principal enquanto o cliente esta dentro de outro caminho (defeito do dev117):
  // antes o motor travava em AGUARDANDO_OPCAO e a tarefa do ramo nunca era executada.
  Etapa caminhoA=new Etapa("caminho-a",List.of(),List.of(new Opcao("voltar","menu-raiz")),true);
  Etapa caminhoB=new Etapa("caminho-b",List.of(texto),List.of());
  Etapa menuRaiz=new Etapa("menu-raiz",List.of(),List.of(new Opcao("A","caminho-a"),new Opcao("B","caminho-b")),true);
  Fluxo menusAninhados=new Fluxo("aninhado","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"oi","menu-raiz",List.of(menuRaiz,caminhoA,caminhoB));
  Decisao noMenu=MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),null,null).orElseThrow();
  Decisao noCaminhoA=MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"A"),noMenu.step,null).orElseThrow();
  ok(noCaminhoA.step.equals("caminho-a"));
  Decisao pulaParaB=MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"B"),noCaminhoA.step,null).orElseThrow();
  ok(pulaParaB.step.equals("caminho-b")&&pulaParaB.actions.size()==1);
  // Uma resposta que nao existe em lugar nenhum continua sem decisao.
  ok(MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"Z"),noCaminhoA.step,null).isEmpty());
  Etapa arvoreRaiz=new Etapa("raiz",List.of(),List.of(new Opcao("A","bloco"),new Opcao("B","subregra")),true);
  Etapa subregra=new Etapa("subregra",List.of(),List.of(new Opcao("3","tarefas-resposta"),new Opcao("4","bloco")),true);
  Etapa tarefasResposta=new Etapa("tarefas-resposta",List.of(texto,img),List.of());
  Fluxo perfilArvore=new Fluxo("arvore","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"pp","raiz",List.of(arvoreRaiz,subregra,tarefasResposta,new Etapa("bloco",List.of(),List.of())));
  Decisao primeiro=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"pp"),null,null).orElseThrow();
  ok(primeiro.step.equals("raiz")&&primeiro.showMenu);
  Decisao segundo=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"B"),primeiro.step,null).orElseThrow();
  ok(segundo.step.equals("subregra")&&segundo.showMenu);
  Decisao terceiro=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"3"),segundo.step,null).orElseThrow();
  ok(terceiro.encerrado&&terceiro.actions.size()==2&&terceiro.actions.get(1).type==TipoAcao.IMAGEM);
  ok(MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"4"),segundo.step,null).orElseThrow().step.equals("bloco"));
  Etapa unica=new Etapa("unica",List.of(texto),List.of());
  Fluxo ou=new Fluxo("ou","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.TEXTO,Comparacao.CONTEM,"pedido",List.of()),new Gatilho(TipoEvento.DOCUMENTO,Comparacao.IGUAL,"",List.of(".pdf"))),Operador.OU,false,false);
  ok(ou.ehMulti()&&!ou.temBoasVindas());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.TEXTO,"meu pedido","",false),null,null).isPresent());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.DOCUMENTO,"",".pdf",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.DOCUMENTO,"",".PDF",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.DOCUMENTO,"",".doc",true),null,null).isEmpty());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.DOCUMENTO,"",".pdf",false),null,null).isEmpty());
  ok(MotorFluxo.avaliar(ou,evx("conta",TipoEvento.TEXTO,"olá","",false),null,null).isEmpty());
  // Link: gatilho por trecho do endereco, link dentro de "qualquer mensagem" e acao de envio.
  Fluxo linkTrecho=new Fluxo("lk","conta",true,Origem.INDIVIDUAL,TipoEvento.LINK,Comparacao.CONTEM,"youtube","unica",List.of(unica));
  ok(MotorFluxo.avaliar(linkTrecho,evx("conta",TipoEvento.LINK,"https://youtube.com/x","",false),null,null).isPresent());
  ok(MotorFluxo.avaliar(linkTrecho,evx("conta",TipoEvento.LINK,"https://exemplo.com","",false),null,null).isEmpty());
  ok(MotorFluxo.avaliar(linkTrecho,evx("conta",TipoEvento.TEXTO,"https://youtube.com/x","",false),null,null).isEmpty());
  Fluxo qualquerLink=new Fluxo("ql","conta",true,Origem.INDIVIDUAL,TipoEvento.QUALQUER,Comparacao.IGUAL,"","unica",List.of(unica));
  ok(MotorFluxo.avaliar(qualquerLink,evx("conta",TipoEvento.LINK,"https://exemplo.com","",false),null,null).isPresent());
  ok(new Acao(TipoAcao.LINK,"https://exemplo.com/p",List.of("Titulo","Descricao")).content.equals("https://exemplo.com/p"));
  try { new Acao(TipoAcao.LINK,"exemplo.com",List.of());throw new AssertionError("link sem protocolo aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.LINK,"javascript:alert(1)",List.of());throw new AssertionError("esquema perigoso aceito"); } catch (IllegalArgumentException esperado) {}
  // Encerramento automatico da enquete: so na enquete, de 1 minuto a 1 ano.
  Acao enqPrazo=new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,30);
  ok(enqPrazo.closingMinutes==30);
  ok(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B")).closingMinutes==0);
  ok(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,MotorFluxo.MAX_ENCERRAMENTO_MINUTOS).closingMinutes==525599);
  try { new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,525600);throw new AssertionError("prazo acima de 1 ano aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.TEXTO,"texto",List.of(),null,"",null,30);throw new AssertionError("prazo fora da enquete aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,-1);throw new AssertionError("prazo negativo aceito"); } catch (IllegalArgumentException esperado) {}
  Fluxo e=new Fluxo("e","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.IMAGEM,Comparacao.IGUAL,"",List.of()),new Gatilho(TipoEvento.BOAS_VINDAS,Comparacao.IGUAL,"",List.of())),Operador.E,false,false);
  ok(e.temBoasVindas());
  ok(MotorFluxo.avaliar(e,evx("conta",TipoEvento.IMAGEM,"",".png",true),null,null,true).isPresent());
  ok(MotorFluxo.avaliar(e,evx("conta",TipoEvento.IMAGEM,"",".png",true),null,null,false).isEmpty());
  ok(MotorFluxo.avaliar(e,evx("conta",TipoEvento.TEXTO,"oi","",false),null,null,true).isEmpty());
  Fluxo formato=new Fluxo("fmt","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.IMAGEM,Comparacao.IGUAL,"",List.of(".jpg",".png"))),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(formato,evx("conta",TipoEvento.IMAGEM,"",".jpeg",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formato,evx("conta",TipoEvento.IMAGEM,"",".jpg",false),null,null).isEmpty());
  ok(MotorFluxo.avaliar(formato,evx("conta",TipoEvento.IMAGEM,"","",false),null,null).isEmpty());
  Fluxo qualquer=new Fluxo("qq","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.QUALQUER,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(qualquer,evx("conta",TipoEvento.DOCUMENTO,"","",false),null,null).isPresent());
  ok(MotorFluxo.avaliar(qualquer,evx("conta",TipoEvento.FIGURINHA,"",".webp",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(qualquer,evx("conta",TipoEvento.RESPONDIDA_ENQUETE,"","",false),null,null).isEmpty());
  boolean rejeitado=false;try {new Gatilho(TipoEvento.IMAGEM,Comparacao.IGUAL,"",List.of(".pdf"));}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  Fluxo formatoV=new Fluxo("fmtv","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.VIDEO,Comparacao.IGUAL,"",List.of(".mp4",".3gp"))),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(formatoV,evx("conta",TipoEvento.VIDEO,"",".mp4",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoV,evx("conta",TipoEvento.VIDEO,"",".3gpp",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoV,evx("conta",TipoEvento.VIDEO,"",".avi",true),null,null).isEmpty());
  rejeitado=false;try {new Gatilho(TipoEvento.VIDEO,Comparacao.IGUAL,"",List.of(".pdf"));}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  Fluxo formatoM=new Fluxo("fmtm","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.MIDIA,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.IMAGEM,"",".png",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.AUDIO,"",".mp3",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.VIDEO,"",".mp4",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.DOCUMENTO,"",".pdf",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.TEXTO,"oi","",false),null,null).isEmpty());
  ok(MotorFluxo.avaliar(formatoM,evx("conta",TipoEvento.FIGURINHA,"",".webp",true),null,null).isEmpty());
  Fluxo formatoM2=new Fluxo("fmtm2","conta",true,Origem.INDIVIDUAL,"unica",List.of(unica),
   List.of(new Gatilho(TipoEvento.MIDIA,Comparacao.IGUAL,"",List.of(".mp4",".mp3",".pdf"))),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(formatoM2,evx("conta",TipoEvento.VIDEO,"",".mp4",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM2,evx("conta",TipoEvento.AUDIO,"",".mp3",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM2,evx("conta",TipoEvento.DOCUMENTO,"",".pdf",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(formatoM2,evx("conta",TipoEvento.IMAGEM,"",".jpg",true),null,null).isEmpty());
  ok(MotorFluxo.avaliar(formatoM2,evx("conta",TipoEvento.VIDEO,"",".mp4",false),null,null).isEmpty());
  rejeitado=false;try {new Gatilho(TipoEvento.MIDIA,Comparacao.IGUAL,"x",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Gatilho(TipoEvento.TEXTO,Comparacao.IGUAL,"",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Gatilho(TipoEvento.HORARIO,Comparacao.IGUAL,"",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // Localização: coordenadas fixas, modo currentFlow e rejeição de valores fora da faixa.
  TarefaLocalizacao fixa=TarefaLocalizacao.fixa("-23.5505","-46.6333");
  ok(!fixa.currentFlow&&TarefaLocalizacao.currentFlow().currentFlow);
  Acao loc=new Acao(TipoAcao.LOCALIZACAO,"",List.of(),null,"",null,0,fixa);
  ok(loc.tarefaLocalizacao!=null&&!loc.tarefaLocalizacao.currentFlow);
  ok("0".equals(TarefaLocalizacao.formatar(0.0))&&"-23.5505".equals(TarefaLocalizacao.formatar(-23.5505)));
  rejeitado=false;try {TarefaLocalizacao.fixa("91","0");}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {TarefaLocalizacao.fixa("0","-181");}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  Acao apagarEvento=new Acao(TipoAcao.APAGAR,"",List.of());
  ok("EVENTO".equals(apagarEvento.alvoExclusao()));
  Acao apagarId=new Acao(TipoAcao.APAGAR,"ID",List.of(),new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"ABCD1234",false,0,0,true),"");
  ok("ABCD1234".equals(apagarId.idExclusao()));
  rejeitado=false;try {new Acao(TipoAcao.APAGAR,"OUTRO",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.LOCALIZACAO,"texto",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // Gatilhos novos: localização e mensagem apagada disparam para qualquer pessoa.
  Fluxo fLoc=new Fluxo("loc","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(loc),List.of())),
   List.of(new Gatilho(TipoEvento.LOCALIZACAO,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(fLoc,evx("conta",TipoEvento.LOCALIZACAO,"",".jpg",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(fLoc,evx("conta",TipoEvento.TEXTO,"oi","",true),null,null).isEmpty());
  Fluxo fApagada=new Fluxo("apagada","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(texto),List.of())),
   List.of(new Gatilho(TipoEvento.APAGADA,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(fApagada,evx("conta",TipoEvento.APAGADA,"","",false),null,null).isPresent());
  ok(MotorFluxo.avaliar(fApagada,evx("conta",TipoEvento.APAGADA,"","",true),null,null).isPresent());
  ok(MotorFluxo.avaliar(fApagada,evx("conta",TipoEvento.TEXTO,"oi","",true),null,null).isEmpty());
  Etapa comLocal=new Etapa("loc",List.of(loc),List.of(new Opcao("a","loc")));
  ok(comLocal.temLocalizacao());
  ok(MotorFluxo.avaliar(fLoc,evx("conta",TipoEvento.LOCALIZACAO,"",".jpg",true),"",null).isEmpty());
  Fluxo fTextoLoc=new Fluxo("textoloc","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(texto),List.of())),
   List.of(new Gatilho(TipoEvento.RESPONDIDA_ENQUETE,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  // Resposta de enquete com filtros: pergunta, titulo e respostas aceitas.
  Gatilho gEnq=new Gatilho(TipoEvento.RESPONDIDA_ENQUETE,Comparacao.IGUAL,"",List.of(),0,"café da manhã","Enquete do dia",List.of("Manhã","Tarde"));
  Fluxo fEnq=new Fluxo("enq","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(texto),List.of())),
   List.of(gEnq),Operador.OU,false,false);
  Evento voto=new Evento("conta","chat","autor","msg1",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"",List.of("Manhã"),"enquete-1",
   System.currentTimeMillis(),"",false,Double.NaN,Double.NaN,"","", "Café da manhã ou almoço?", "Enquete do dia", List.of("Manhã","Tarde","Noite"));
  ok(MotorFluxo.avaliar(fEnq,voto,null,null).isPresent());
  Evento outraOpcao=new Evento("conta","chat","autor","msg2",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"",List.of("Noite"),"enquete-1",
   System.currentTimeMillis(),"",false,Double.NaN,Double.NaN,"","", "Café da manhã ou almoço?", "Enquete do dia", List.of("Manhã","Tarde","Noite"));
  ok(MotorFluxo.avaliar(fEnq,outraOpcao,null,null).isEmpty());
  Evento outraPergunta=new Evento("conta","chat","autor","msg3",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"",List.of("Manhã"),"enquete-2",
   System.currentTimeMillis(),"",false,Double.NaN,Double.NaN,"","", "Outra pergunta", "Enquete do dia", List.of("Manhã","Tarde"));
  ok(MotorFluxo.avaliar(fEnq,outraPergunta,null,null).isEmpty());
  // Gatilho de enquete sem filtro continua aceitando qualquer voto.
  Fluxo fEnqLivre=new Fluxo("enql","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(texto),List.of())),
   List.of(new Gatilho(TipoEvento.RESPONDIDA_ENQUETE,Comparacao.IGUAL,"",List.of())),Operador.OU,false,false);
  ok(MotorFluxo.avaliar(fEnqLivre,outraOpcao,null,null).isPresent());
  // O formato antigo, com filtros no campo de texto unico, tambem casa.
  ok(MotorFluxo.enqueteCasa(voto, MotorFluxo.gatilhoDeEnquete(TipoEvento.RESPONDIDA_ENQUETE,Comparacao.IGUAL,"café|Enquete do dia|Manhã;Noite",List.of())));
  ok(!MotorFluxo.enqueteCasa(outraOpcao, MotorFluxo.gatilhoDeEnquete(TipoEvento.RESPONDIDA_ENQUETE,Comparacao.IGUAL,"café|Enquete do dia|Manhã",List.of())));
  rejeitado=false;try {new Fluxo("x","conta",true,Origem.INDIVIDUAL,"unica",List.of(new Etapa("unica",List.of(texto),List.of())),
   List.of(new Gatilho(TipoEvento.BOTAO,Comparacao.IGUAL,"oi",List.of())),Operador.OU,false,false);}catch(IllegalArgumentException ex){rejeitado=true;}
  // Botao com texto e' valido; o que nao pode e' um type que nao usa texto ganhar filtro de enquete.
  ok(!rejeitado);
  rejeitado=false;try {new Gatilho(TipoEvento.ENQUETE,Comparacao.IGUAL,"",List.of(),0,"pergunta","",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // Apagar status: dois tipos separados, como no projeto da 003 (tarefas 021 e 022).
  TarefaTexto idStatus=new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"ACA7B7B60BCBC9F44C710100B13A3FE3",false,0,0,true);
  Acao statusTodos=new Acao(TipoAcao.APAGAR_STATUS,"",List.of(),null,"",null,0,null,new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"",false,0,0,true));
  ok(statusTodos.idStatusInformado().isEmpty()&&statusTodos.idStatus!=null);
  Acao statusId=new Acao(TipoAcao.APAGAR_STATUS_ID,"",List.of(),null,"",null,0,null,idStatus);
  ok("ACA7B7B60BCBC9F44C710100B13A3FE3".equals(statusId.idStatusInformado()));
  rejeitado=false;try {new Acao(TipoAcao.APAGAR_STATUS_ID,"",List.of(),null,"",null,0,null,new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"",false,0,0,true));}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.APAGAR_STATUS,"",List.of(),null,"",null,0,null,null);}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.APAGAR_STATUS,"texto",List.of(),null,"",null,0,null,new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"",false,0,0,true));}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.APAGAR_STATUS,"",List.of(),null,"",null,0,null,null);}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.APAGAR,"",List.of(),null,"",null,0,null,idStatus);}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // O status nunca herda destinatarios nem "tarefa de envio".
  TarefaTexto comDestino=new TarefaTexto(TarefaTexto.Destino.USUARIOS,List.of("5581999999999"),"oi",false,0,0);
  rejeitado=false;try {new Acao(TipoAcao.APAGAR_STATUS,"",List.of(),comDestino,"",null,0,null,new TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO,List.of(),"",false,0,0,true));}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // Tarefas que nao enviam mensagem nao podem cair no "Conteudo vazio" (relato 15:57).
  Acao marcarLida=new Acao(TipoAcao.MARCAR_LIDA,"",List.of(),null,"",null,0,null,null,List.of("120363413254799783@g.us"));
  ok(marcarLida.target.size()==1 && marcarLida.content.isEmpty());
  // O disparo troca o identificador vazio pelo id da mensagem recebida e mantem os target.
  Acao lidaResolvida=new Acao(TipoAcao.MARCAR_LIDA,"ABCDEF123456",List.of(),null,"",null,0,null,null,marcarLida.target);
  ok("ABCDEF123456".equals(lidaResolvida.content) && lidaResolvida.target.size()==1);
  ok(new Acao(TipoAcao.GRUPO_TOPICO,"",List.of(),null,"",null,0,null,null,List.of("120363413254799783@g.us")).content.isEmpty());
  ok("Novo nameText".equals(new Acao(TipoAcao.PERFIL_NOME,"Novo nameText",List.of()).content));
  rejeitado=false;try {new Acao(TipoAcao.PERFIL_NOME,"",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.MARCAR_LIDA,"",List.of(),null,"",null,0,null,null,List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  // ===== Cards do menu de atendimento: cada regra do card vira um menu (10/12, 20:30) =====
  // O pedido: "os blocos não estão funcionando" + "cada regra um menu próprio". O motor lia a
  // lista de opcoes do card sem olhar a regra, entao dois groups de respostas viravam UMA lista
  // misturada; e como o card inteiro nao podia repetir resposta, dois menus comecando em "1"
  // nem podiam existir.
  Opcao g1a=new Opcao("1","ramo-a","Autocopiativo","grupo-1"), g1b=new Opcao("2","ramo-b","","grupo-1");
  Opcao g2a=new Opcao("1","ramo-c","","grupo-2"), g2b=new Opcao("3","ramo-d","Camisa","grupo-2");
  Etapa doisGrupos=new Etapa("card",List.of(),List.of(g1a,g1b,g2a,g2b),true,0,"MENU DE SERVIÇOS");
  ok(doisGrupos.groups().size()==2);
  ok(doisGrupos.groups().get(0).size()==2 && doisGrupos.groups().get(1).size()==2);
  List<String> menus=doisGrupos.textosMenu();
  if(menus.size()!=2) throw new AssertionError("o card de duas regras mandou "+menus.size()+" menu(s)");
  if(!menus.get(0).equals("*MENU DE SERVIÇOS · 1*\n1 — Autocopiativo\n2")) throw new AssertionError("menu 1: "+menus.get(0));
  if(!menus.get(1).equals("*MENU DE SERVIÇOS · 2*\n1\n3 — Camisa")) throw new AssertionError("menu 2: "+menus.get(1));
  // um grupo so': titulo sem numeracao
  Etapa grupoUnico=new Etapa("unico",List.of(),List.of(new Opcao("1","a","","g1"),new Opcao("2","b","","g1")),true,0,"IMÃ DE GELADEIRA");
  if(!grupoUnico.textosMenu().get(0).equals("*IMÃ DE GELADEIRA*\n1\n2")) throw new AssertionError("grupo unico: "+grupoUnico.textosMenu().get(0));
  // perfil antigo (sem nameText, sem regra) tem de sair exatamente como sempre saiu
  Etapa antigo=new Etapa("antigo",List.of(),List.of(new Opcao("1","a","Primeiro"),new Opcao("2","b")),true,0);
  ok(antigo.groups().size()==1 && antigo.textosMenu().size()==1);
  if(!antigo.textosMenu().get(0).equals("1 — Primeiro\n2")) throw new AssertionError("perfil antigo mudou: "+antigo.textosMenu().get(0));
  // repetida DENTRO do mesmo menu continua barrada
  boolean duplicadaNoMenu=false;
  try { new Etapa("d",List.of(),List.of(new Opcao("1","a","","g1"),new Opcao("1","b","","g1")),true,0,"D"); }
  catch(IllegalArgumentException ex){ duplicadaNoMenu=true; }
  ok(duplicadaNoMenu);
  // a ordem dos groups e' a de aparição, mesmo com as opcoes misturadas no array plano
  Etapa misto=new Etapa("misto",List.of(),List.of(new Opcao("1","a","","gb"),new Opcao("2","b","","ga"),new Opcao("3","c","","gb")),true,0,"");
  ok(misto.groups().size()==2 && misto.groups().get(0).get(0).resposta.equals("1") && misto.groups().get(1).get(0).resposta.equals("2"));
  // runtime: a resposta unica acha o ramo do grupo dela; a ambigua (mesma resposta em dois
  // menus) nao escolhe ramo por conta propria
  Acao fala=new Acao(TipoAcao.TEXTO,"OI",List.of());
  Fluxo cardDoisMenus=new Fluxo("card","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"pp","card",
    List.of(doisGrupos,new Etapa("ramo-a",List.of(fala),List.of()),new Etapa("ramo-b",List.of(fala),List.of()),
            new Etapa("ramo-c",List.of(fala),List.of()),new Etapa("ramo-d",List.of(fala),List.of())));
  MotorFluxo.Decisao entrada=MotorFluxo.avaliar(cardDoisMenus,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"pp"),null,null).get();
  ok("MENU DE SERVIÇOS".equals(entrada.nameText));
  ok(entrada.textosMenu().size()==2);
  // "2" so' existe no menu 1 -> ramo do menu 1; "3" so' existe no menu 2 -> ramo do menu 2
  ok("ramo-b".equals(MotorFluxo.avaliar(cardDoisMenus,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"2"),"card",null).get().step));
  ok("ramo-d".equals(MotorFluxo.avaliar(cardDoisMenus,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"3"),"card",null).get().step));
  ok(MotorFluxo.avaliar(cardDoisMenus,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"1"),"card",null).isEmpty());
  // mesma resposta nos dois menus, mesmo destino: nao e' ambiguidade, segue
  Etapa mesmoDestino=new Etapa("mesmo",List.of(),List.of(new Opcao("1","ramo-a","","g1"),new Opcao("1","ramo-a","","g2")),true,0,"M");
  Fluxo fMesmo=new Fluxo("mesmo","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"pp","mesmo",
    List.of(mesmoDestino,new Etapa("ramo-a",List.of(fala),List.of())));
  ok("ramo-a".equals(MotorFluxo.avaliar(fMesmo,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"1"),"mesmo",null).get().step));
  // ===== O fluxo pedido em 11/12, 13:04: menu -> opcao 3 -> submenu -> opcao -> mais fundo =====
  // "digite 1 para receber o menu ... opcao 2 macarrao, 3 feijao ... escolhida a opcao 3, dentro
  // dela mais opcoes: 1 feijao com arroz, 2 feijao com vinagrete ... e dentro dessa opcao mais
  // opcoes ainda." Cada card e' um menu; a opcao escolhida leva ao card dela.
  Etapa restMenu=new Etapa("menu",List.of(),List.of(new Opcao("1","prato","escolher o prato principal","g1"),
    new Opcao("2","macarrao","macarrão","g1"), new Opcao("3","feijao","feijão","g1")),true,0,"MENU DO RESTAURANTE");
  Etapa restFeijao=new Etapa("feijao",List.of(),List.of(new Opcao("1","com-arroz","feijão com arroz","f1"),
    new Opcao("2","com-vinagrete","feijão com vinagrete","f1")),true,0,"FEIJÃO");
  Etapa restVinagrete=new Etapa("com-vinagrete",List.of(new Acao(TipoAcao.TEXTO,"escolheu vinagrete",List.of())),
    List.of(new Opcao("1","pimenta","com pimenta","v1"), new Opcao("2","sem","sem pimenta","v1")),true,0,"FEIJÃO COM VINAGRETE");
  Fluxo restaurante=new Fluxo("rest","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"cardapio","menu",
    List.of(restMenu,restFeijao,restVinagrete,new Etapa("prato",List.of(fala),List.of()),
            new Etapa("macarrao",List.of(fala),List.of()),new Etapa("com-arroz",List.of(fala),List.of()),
            new Etapa("pimenta",List.of(fala),List.of()),new Etapa("sem",List.of(fala),List.of())));
  MotorFluxo.Decisao abrindo=MotorFluxo.avaliar(restaurante,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"cardapio"),null,null).get();
  if(abrindo.textosMenu().size()!=1) throw new AssertionError("o card inicial deveria mandar UM menu com as 3 opcoes, mandou "+abrindo.textosMenu().size());
  if(!abrindo.textosMenu().get(0).equals("*MENU DO RESTAURANTE*\n1 — escolher o prato principal\n2 — macarrão\n3 — feijão"))
    throw new AssertionError("menu inicial: "+abrindo.textosMenu().get(0));
  MotorFluxo.Decisao noFeijao=MotorFluxo.avaliar(restaurante,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"3"),"menu",null).get();
  ok("feijao".equals(noFeijao.step));
  ok("FEIJÃO".equals(noFeijao.nameText));
  if(!noFeijao.textosMenu().get(0).equals("*FEIJÃO*\n1 — feijão com arroz\n2 — feijão com vinagrete"))
    throw new AssertionError("submenu dentro da opcao 3: "+noFeijao.textosMenu().get(0));
  MotorFluxo.Decisao noVinagrete=MotorFluxo.avaliar(restaurante,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"2"),"feijao",null).get();
  ok("com-vinagrete".equals(noVinagrete.step));
  if(!noVinagrete.textosMenu().get(0).equals("*FEIJÃO COM VINAGRETE*\n1 — com pimenta\n2 — sem pimenta"))
    throw new AssertionError("submenu do submenu: "+noVinagrete.textosMenu().get(0));
  // do terceiro nivel ainda da para descer
  MotorFluxo.Decisao naPimenta=MotorFluxo.avaliar(restaurante,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"1"),"com-vinagrete",null).get();
  ok("pimenta".equals(naPimenta.step));
  ok(naPimenta.textosMenu().isEmpty());
  System.out.println("Motor: menu do restaurante com submenu dentro de submenu OK");
  System.out.println("Motor: cards do menu de atendimento (uma regra, um menu) OK");
  System.out.println("Motor: gatilho, escopo, múltiplas mídias, níveis e enquete OK");
 }
}
