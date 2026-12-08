import com.wca.independente.tarefas.MotorFluxo;
import com.wca.independente.tarefas.TarefaTexto;
import java.util.*;
import static com.wca.independente.tarefas.MotorFluxo.*;
public class TesteMotorFluxo {
 static Evento ev(String conta, Origem origem, TipoEvento tipo, boolean proprio, String texto, String... votos) {
  return new Evento(conta,"chat","autor","msg1",origem,tipo,proprio,texto,Arrays.asList(votos),"enquete-1");
 }
 static Evento evx(String conta, TipoEvento tipo, String texto, String extensao, boolean confiavel) {
  return new Evento(conta,"chat","autor","msg1",Origem.INDIVIDUAL,tipo,false,texto,List.of(),"",System.currentTimeMillis(),extensao,confiavel);
 }
 static void ok(boolean b) { if(!b) throw new AssertionError(); }
 public static void main(String[] args) {
  Acao img=new Acao(TipoAcao.IMAGEM,"arquivo-privado",List.of()), texto=new Acao(TipoAcao.TEXTO,"Olá",List.of());
  TarefaTexto ttVid=new TarefaTexto(TarefaTexto.Destino.USUARIOS,List.of("5581999999999"),"tok",false,0,0);
  Acao vid=new Acao(TipoAcao.VIDEO,"tok",List.of(),ttVid,"",new Imagem("leg",false,false));
  ok(vid.imagem!=null&&!vid.imagem.comprimir);
  try { new Acao(TipoAcao.VIDEO,"tok",List.of(),ttVid,"",null);throw new AssertionError("vídeo sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  TarefaTexto ttAud=new TarefaTexto(TarefaTexto.Destino.USUARIOS,List.of("5581999999999"),"tok",false,0,5);
  Acao aud=new Acao(TipoAcao.AUDIO,"tok",List.of(),ttAud,"",new Imagem("",false,false));
  ok(aud.imagem!=null);
  try { new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",new Imagem("",false,false));throw new AssertionError("arquivo sem legenda aceito"); } catch (IllegalArgumentException esperado) {}
  Acao doc=new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",new Imagem("L",false,false));
  ok(doc.imagem!=null);
  try { new Acao(TipoAcao.AUDIO,"tok",List.of(),ttAud,"",null);throw new AssertionError("áudio sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.DOCUMENTO,"tok",List.of(),ttAud,"",null);throw new AssertionError("arquivo sem mídia aceito"); } catch (IllegalArgumentException esperado) {}
  Etapa ordenada=new Etapa("ordem",List.of(texto),List.of(new Opcao("a","ordem")),true,0);
  ok(ordenada.posicaoMenu==0);
  try { new Etapa("erro",List.of(texto),List.of(),true,2);throw new AssertionError("ordem inválida aceita"); } catch (IllegalArgumentException esperado) {}
  Etapa menu=new Etapa("menu",List.of(texto,img,img),List.of(new Opcao("1","submenu"),new Opcao("2","fim")));
  Etapa sub=new Etapa("submenu",List.of(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"))),List.of(new Opcao("A","fim"),new Opcao("B","menu")));
  Etapa fim=new Etapa("fim",List.of(new Acao(TipoAcao.AUDIO,"audio",List.of()),new Acao(TipoAcao.VIDEO,"video",List.of())),List.of());
  Fluxo f=new Fluxo("id","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.CONTEM,"oi","menu",List.of(menu,sub,fim));
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"OI, tudo bem?"),null,null).get().acoes.size()==3);
  ok(MotorFluxo.avaliar(f,ev("outra",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.GRUPO,TipoEvento.TEXTO,false,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,true,"oi"),null,null).isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"1"),"menu",null).get().etapa.equals("submenu"));
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A"),"submenu","enquete-1").get().encerrado);
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.RESPONDIDA_ENQUETE,false,"","A","B"),"submenu","enquete-1").isEmpty());
  ok(MotorFluxo.avaliar(f,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"oi"),"etapa-removida",null).isEmpty());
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
  Decisao noCaminhoA=MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"A"),noMenu.etapa,null).orElseThrow();
  ok(noCaminhoA.etapa.equals("caminho-a"));
  Decisao pulaParaB=MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"B"),noCaminhoA.etapa,null).orElseThrow();
  ok(pulaParaB.etapa.equals("caminho-b")&&pulaParaB.acoes.size()==1);
  // Uma resposta que nao existe em lugar nenhum continua sem decisao.
  ok(MotorFluxo.avaliar(menusAninhados,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"Z"),noCaminhoA.etapa,null).isEmpty());
  Etapa arvoreRaiz=new Etapa("raiz",List.of(),List.of(new Opcao("A","bloco"),new Opcao("B","subregra")),true);
  Etapa subregra=new Etapa("subregra",List.of(),List.of(new Opcao("3","tarefas-resposta"),new Opcao("4","bloco")),true);
  Etapa tarefasResposta=new Etapa("tarefas-resposta",List.of(texto,img),List.of());
  Fluxo perfilArvore=new Fluxo("arvore","conta",true,Origem.INDIVIDUAL,TipoEvento.TEXTO,Comparacao.IGUAL,"pp","raiz",List.of(arvoreRaiz,subregra,tarefasResposta,new Etapa("bloco",List.of(),List.of())));
  Decisao primeiro=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"pp"),null,null).orElseThrow();
  ok(primeiro.etapa.equals("raiz")&&primeiro.mostrarMenu);
  Decisao segundo=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"B"),primeiro.etapa,null).orElseThrow();
  ok(segundo.etapa.equals("subregra")&&segundo.mostrarMenu);
  Decisao terceiro=MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"3"),segundo.etapa,null).orElseThrow();
  ok(terceiro.encerrado&&terceiro.acoes.size()==2&&terceiro.acoes.get(1).tipo==TipoAcao.IMAGEM);
  ok(MotorFluxo.avaliar(perfilArvore,ev("conta",Origem.INDIVIDUAL,TipoEvento.TEXTO,false,"4"),segundo.etapa,null).orElseThrow().etapa.equals("bloco"));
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
  ok(new Acao(TipoAcao.LINK,"https://exemplo.com/p",List.of("Titulo","Descricao")).conteudo.equals("https://exemplo.com/p"));
  try { new Acao(TipoAcao.LINK,"exemplo.com",List.of());throw new AssertionError("link sem protocolo aceito"); } catch (IllegalArgumentException esperado) {}
  try { new Acao(TipoAcao.LINK,"javascript:alert(1)",List.of());throw new AssertionError("esquema perigoso aceito"); } catch (IllegalArgumentException esperado) {}
  // Encerramento automatico da enquete: so na enquete, de 1 minuto a 1 ano.
  Acao enqPrazo=new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,30);
  ok(enqPrazo.encerramentoMinutos==30);
  ok(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B")).encerramentoMinutos==0);
  ok(new Acao(TipoAcao.ENQUETE,"Escolha",List.of("A","B"),null,"",null,MotorFluxo.MAX_ENCERRAMENTO_MINUTOS).encerramentoMinutos==525599);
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
  // Localização: coordenadas fixas, modo atual e rejeição de valores fora da faixa.
  TarefaLocalizacao fixa=TarefaLocalizacao.fixa("-23.5505","-46.6333");
  ok(!fixa.atual&&TarefaLocalizacao.atual().atual);
  Acao loc=new Acao(TipoAcao.LOCALIZACAO,"",List.of(),null,"",null,0,fixa);
  ok(loc.tarefaLocalizacao!=null&&!loc.tarefaLocalizacao.atual);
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
  // Botao com texto e' valido; o que nao pode e' um tipo que nao usa texto ganhar filtro de enquete.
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
  ok(marcarLida.alvos.size()==1 && marcarLida.conteudo.isEmpty());
  // O disparo troca o identificador vazio pelo id da mensagem recebida e mantem os alvos.
  Acao lidaResolvida=new Acao(TipoAcao.MARCAR_LIDA,"ABCDEF123456",List.of(),null,"",null,0,null,null,marcarLida.alvos);
  ok("ABCDEF123456".equals(lidaResolvida.conteudo) && lidaResolvida.alvos.size()==1);
  ok(new Acao(TipoAcao.GRUPO_TOPICO,"",List.of(),null,"",null,0,null,null,List.of("120363413254799783@g.us")).conteudo.isEmpty());
  ok("Novo nome".equals(new Acao(TipoAcao.PERFIL_NOME,"Novo nome",List.of()).conteudo));
  rejeitado=false;try {new Acao(TipoAcao.PERFIL_NOME,"",List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  rejeitado=false;try {new Acao(TipoAcao.MARCAR_LIDA,"",List.of(),null,"",null,0,null,null,List.of());}catch(IllegalArgumentException ex){rejeitado=true;}ok(rejeitado);
  System.out.println("Motor: gatilho, escopo, múltiplas mídias, níveis e enquete OK");
 }
}
