import com.wca.independente.tarefas.*;
import org.json.*;
public class TesteInterpretadorEvento {
 static void ok(boolean b) {if(!b)throw new AssertionError();}
 public static void main(String[] args) {
  JSONObject p=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","PollResponseMessage").put("ID","v1").put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net").put("OriginalMessageID","poll-1").put("PollOptions",new JSONArray().put("A").put("B")).put("PollVotes",new JSONArray().put("B"));
  JSONObject b=new JSONObject().put("Event","message.poll_vote").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",p);
  MotorFluxo.Evento e=InterpretadorEvento.ler(b).orElseThrow();
  ok(e.escolhasEnquete.size()==1 && e.escolhasEnquete.get(0).equals("B"));ok(e.enqueteOriginal.equals("poll-1"));ok(e.conta.equals("5511999999999"));
  // Pergunta/titulo/opcoes da enquete acompanham o voto (opcionais).
  p.put("PollQuestion","Café da manhã?").put("PollTitle","Enquete do dia");
  MotorFluxo.Evento comPergunta=InterpretadorEvento.ler(b).orElseThrow();
  ok(comPergunta.enquetePergunta.equals("Café da manhã?") && comPergunta.enqueteTitulo.equals("Enquete do dia"));
  ok(comPergunta.enqueteOpcoes.size()==2 && comPergunta.enqueteOpcoes.get(1).equals("B"));
  p.remove("PollVotes");ok(InterpretadorEvento.ler(b).isEmpty());p.put("PollVotes",new JSONArray().put("B"));
  p.remove("IsFromMe");ok(InterpretadorEvento.ler(b).isEmpty());p.put("IsFromMe",true);ok(InterpretadorEvento.ler(b).orElseThrow().enviadoPorMim);p.put("IsFromMe",false);
  p.put("IsGroup",true);ok(InterpretadorEvento.ler(b).isEmpty());p.put("ChatID","123@g.us");ok(InterpretadorEvento.ler(b).isPresent());
  b.put("Event","message.reaction");ok(InterpretadorEvento.ler(b).isEmpty());
  JSONObject m=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net");
  JSONObject w=new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",m);
  m.put("Type","LinkMessage").put("ID","l1").put("Body","veja isto");MotorFluxo.Evento lm=InterpretadorEvento.ler(w).orElseThrow();ok(lm.tipo==MotorFluxo.TipoEvento.LINK);ok(lm.texto.contains("veja isto"));
  JSONObject lk=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","LinkMessage").put("ID","l2").put("Body","https://exemplo.com/x").put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net");JSONObject wl=new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",lk);ok(InterpretadorEvento.ler(wl).orElseThrow().tipo==MotorFluxo.TipoEvento.LINK);
  JSONObject lg=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","LinkMessage").put("ID","l3").put("Body","https://exemplo.com/g").put("IsFromMe",false).put("IsGroup",true).put("ChatID","999@g.us").put("From","5511888888888@s.whatsapp.net");JSONObject wg=new JSONObject().put("Event","link_message_group").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",lg);ok(InterpretadorEvento.ler(wg).orElseThrow().tipo==MotorFluxo.TipoEvento.LINK);
  m.put("Type","VideoNoteMessage").put("ID","v2").put("Extension",".mp4");MotorFluxo.Evento vn=InterpretadorEvento.ler(w).orElseThrow();ok(vn.tipo==MotorFluxo.TipoEvento.VIDEO&&vn.extensaoConfiavel&&vn.extensao.equals(".mp4"));
  m.put("Type","DocumentMessage").put("ID","d1").put("Extension",".PDF");MotorFluxo.Evento doc=InterpretadorEvento.ler(w).orElseThrow();ok(doc.tipo==MotorFluxo.TipoEvento.DOCUMENTO&&doc.extensaoConfiavel&&doc.extensao.equals(".pdf"));
  m.put("Extension","");ok(InterpretadorEvento.ler(w).orElseThrow().extensaoConfiavel==false);
  m.put("Type","StickerMessage").put("ID","s1").put("Extension",".webp");ok(InterpretadorEvento.ler(w).orElseThrow().tipo==MotorFluxo.TipoEvento.FIGURINHA);
  m.put("Type","ImageMessage").put("ID","i1").put("Extension",".jpg");ok(InterpretadorEvento.ler(w).orElseThrow().extensaoConfiavel==false);
  m.put("Extension",".jpeg");MotorFluxo.Evento jpg=InterpretadorEvento.ler(w).orElseThrow();ok(jpg.extensaoConfiavel&&jpg.extensao.equals(".jpg"));
  m.put("Extension",".png");ok(InterpretadorEvento.ler(w).orElseThrow().extensaoConfiavel);
  m.put("Type","AudioMessage").put("ID","a1").put("Extension",".enc");ok(InterpretadorEvento.ler(w).orElseThrow().extensaoConfiavel==false);
  m.put("Extension",".ogg");ok(InterpretadorEvento.ler(w).orElseThrow().extensaoConfiavel);
  m.put("Type","QuoteMessage").put("ID","q1").put("Body","resposta").put("Image",new JSONObject().put("URL","u"));m.remove("Extension");ok(InterpretadorEvento.ler(w).orElseThrow().tipo==MotorFluxo.TipoEvento.IMAGEM);
  m.remove("Image");ok(InterpretadorEvento.ler(w).orElseThrow().tipo==MotorFluxo.TipoEvento.TEXTO);
  m.put("Type","ContactMessage").put("ID","c1");ok(InterpretadorEvento.ler(w).isEmpty());
  // Localizacao recebida: fixa e em tempo real; coordenadas fora da faixa sao descartadas.
  JSONObject loc=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","LocationMessage").put("ID","loc1").put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net").put("Latitude",-23.5505).put("Longitude",-46.6333);
  JSONObject wloc=new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",loc);
  MotorFluxo.Evento el=InterpretadorEvento.ler(wloc).orElseThrow();ok(el.tipo==MotorFluxo.TipoEvento.LOCALIZACAO);ok(el.latitude==-23.5505&&el.longitude==-46.6333);
  loc.put("Type","LiveLocationMessage");ok(InterpretadorEvento.ler(wloc).orElseThrow().tipo==MotorFluxo.TipoEvento.LOCALIZACAO);
  loc.put("Latitude",91.0);ok(InterpretadorEvento.ler(wloc).isEmpty());
  loc.put("Latitude",-23.5);loc.put("Longitude",-181.0);ok(InterpretadorEvento.ler(wloc).isEmpty());
  loc.put("Longitude",-46.6);loc.remove("Latitude");ok(InterpretadorEvento.ler(wloc).isEmpty());
  // Mensagem apagada: qualquer pessoa (nao filtra RevokedFromMe).
  JSONObject rev=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","Unknown").put("ID","x").put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net").put("RevokedMessageID","ABCD1234-1").put("RevokedFromMe",false);
  JSONObject wrev=new JSONObject().put("Event","message.revoked").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",rev);
  MotorFluxo.Evento er=InterpretadorEvento.ler(wrev).orElseThrow();ok(er.tipo==MotorFluxo.TipoEvento.APAGADA);ok(er.mensagemApagada.equals("ABCD1234-1"));
  rev.put("RevokedFromMe",true);ok(InterpretadorEvento.ler(wrev).orElseThrow().tipo==MotorFluxo.TipoEvento.APAGADA);
  // Qualquer pessoa: mesmo quando o aviso vem marcado como "meu", o evento não é descartado.
  rev.put("IsFromMe",true);MotorFluxo.Evento meuApagada=InterpretadorEvento.ler(wrev).orElseThrow();ok(meuApagada.tipo==MotorFluxo.TipoEvento.APAGADA);ok(!meuApagada.enviadoPorMim);
  rev.put("IsFromMe",false);
  rev.put("RevokedMessageID","");ok(InterpretadorEvento.ler(wrev).isEmpty());
  rev.put("RevokedMessageID","inválido com espaço");ok(InterpretadorEvento.ler(wrev).isEmpty());
  rev.put("RevokedMessageID","ok-1");rev.put("IsGroup",true);rev.put("ChatID","999@g.us");ok(InterpretadorEvento.ler(wrev).orElseThrow().tipo==MotorFluxo.TipoEvento.APAGADA);
  // A API 1.3.52 passou a mandar Type "RevokedMessage"; a anterior mandava "Unknown".
  rev.put("Type","RevokedMessage");ok(InterpretadorEvento.ler(wrev).orElseThrow().tipo==MotorFluxo.TipoEvento.APAGADA);
  rev.put("Type","Message");ok(InterpretadorEvento.ler(wrev).isEmpty());rev.put("Type","Unknown");
  // Clique em cartao de carrossel: a API manda Type proprio e o numero do cartao.
  JSONObject car=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","CarouselResponseMessage").put("ID","car1")
      .put("IsFromMe",false).put("IsGroup",false).put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net")
      .put("CarouselReply",new JSONObject().put("Type","carousel").put("CardIndex",3).put("SelectedID","carousel_3").put("SelectedText","Ver oferta"));
  JSONObject wcar=new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",car);
  MotorFluxo.Evento ec=InterpretadorEvento.ler(wcar).orElseThrow();
  ok(ec.tipo==MotorFluxo.TipoEvento.CARROSSEL);
  ok(ec.texto.equals("carousel_3\nVer oferta"));
  ok(MotorFluxo.cartaoDoClique(ec.texto)==3);
  // Sem SelectedID, o CardIndex basta: o ID do cartao e' reservado (carousel_N).
  car.put("CarouselReply",new JSONObject().put("Type","carousel").put("CardIndex",7).put("SelectedText","Ver oferta"));
  MotorFluxo.Evento ec2=InterpretadorEvento.ler(wcar).orElseThrow();ok(ec2.texto.startsWith("carousel_7"));
  // CardIndex fora da faixa 1..10 nao inventa cartao; sem ID e sem texto e' descartado.
  car.put("CarouselReply",new JSONObject().put("Type","carousel").put("CardIndex",11));
  ok(InterpretadorEvento.ler(wcar).isEmpty());
  // Clique de carrossel nunca vira BOTAO (acionaria os perfis de botao).
  ok(InterpretadorEvento.ler(wcar).map(x->x.tipo==MotorFluxo.TipoEvento.BOTAO).orElse(false)==false);
  // Compatibilidade: API antiga manda o clique com Type generico e carousel_N no ID.
  car.put("Type","ButtonsResponseMessage").put("CarouselReply",new JSONObject().put("Type","carousel").put("SelectedID","carousel_5").put("SelectedText","Comprar"));
  MotorFluxo.Evento velho=InterpretadorEvento.ler(wcar).orElseThrow();ok(velho.tipo==MotorFluxo.TipoEvento.CARROSSEL);ok(MotorFluxo.cartaoDoClique(velho.texto)==5);
  // Botao comum continua BOTAO (o gatilho de botao depende disso).
  car.put("CarouselReply",new JSONObject().put("SelectedID","btn-sim").put("SelectedText","Sim"));
  ok(InterpretadorEvento.ler(wcar).orElseThrow().tipo==MotorFluxo.TipoEvento.BOTAO);
  // Lista interativa: o toque chega como ListResponseMessage/ListReply e vale
  // para o mesmo gatilho de botao (SelectedID = row_id, Title = rotulo).
  JSONObject lst=new JSONObject().put("Timestamp","2026-09-16T12:00:00Z").put("Type","ListResponseMessage").put("ID","li1").put("IsFromMe",false).put("IsGroup",false)
      .put("ChatID","123@s.whatsapp.net").put("From","123@s.whatsapp.net").put("Body","")
      .put("ListReply",new JSONObject().put("Type","list").put("SelectedID","plano_ouro").put("Title","Plano Ouro"));
  MotorFluxo.Evento eLista=InterpretadorEvento.ler(new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",lst)).orElseThrow();
  ok(eLista.tipo==MotorFluxo.TipoEvento.BOTAO);
  ok(eLista.texto.equals("plano_ouro\nPlano Ouro"));
  // Sem ListReply nao da' para saber o que foi escolhido: descarta.
  lst.remove("ListReply");
  ok(InterpretadorEvento.ler(new JSONObject().put("Event","message").put("DeviceID","5511999999999@s.whatsapp.net").put("Payload",lst)).isEmpty());
  System.out.println("Webhook: votos, identidade da enquete e validação de origem OK");
 }
}
