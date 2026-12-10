import com.wca.independente.receiver.RegistroEvento;
import org.json.JSONObject;
public class TesteRegistroEvento {
 public static void main(String[] args) throws Exception {
  JSONObject in=new JSONObject("{\"body\":{\"Event\":\"message\",\"Payload\":{\"Body\":\"Olá\",\"LinkThumbnailBase64\":\"abc123\",\"PollEncKey\":\"key\",\"desconhecido\":{\"array\":[{\"JPEGThumbnail\":\"xyz\",\"n\":4}]}}}}");
  JSONObject d=RegistroEvento.preparar(in.toString()).getJSONObject("dados").getJSONObject("body").getJSONObject("Payload");
  if (!d.getString("Body").equals("Olá") || !d.getString("PollEncKey").equals("key") || !d.getString("LinkThumbnailBase64").equals("[miniatura omitida]")) throw new AssertionError();
  if (!d.getJSONObject("desconhecido").getJSONArray("array").getJSONObject(0).getString("JPEGThumbnail").equals("[miniatura omitida]")) throw new AssertionError();
  if (!RegistroEvento.preparar(JSONObject.quote(in.toString())).getJSONObject("dados").has("body")) throw new AssertionError();
  try { RegistroEvento.preparar("texto"); throw new AssertionError("inválido aceito"); } catch (org.json.JSONException | IllegalArgumentException expected) { }
  System.out.println("Normalização: campos desconhecidos preservados, miniaturas omitidas e JSON inválido rejeitado.");
  // Deduplicacao: mesma mensagem repetida tem a MESMA chave; eventos
  // diferentes da mesma mensagem (editada/apagada) e eventos sem ID nao tem.
  JSONObject m=RegistroEvento.preparar("{\"body\":{\"Event\":\"message\",\"Payload\":{\"ID\":\"3EB056\",\"Type\":\"ExtendedTextMessage\"}}}");
  JSONObject m2=RegistroEvento.preparar("{\"body\":{\"Event\":\"message\",\"Payload\":{\"ID\":\"3EB056\",\"Type\":\"ExtendedTextMessage\"}}}");
  String k1=RegistroEvento.chaveRepetida(m), k2=RegistroEvento.chaveRepetida(m2);
  if (k1==null || !k1.equals(k2)) throw new AssertionError("repeticao sem chave igual: "+k1+" / "+k2);
  JSONObject ed=RegistroEvento.preparar("{\"body\":{\"Event\":\"message.edited\",\"Payload\":{\"ID\":\"3EB056\",\"Type\":\"ExtendedTextMessage\"}}}");
  if (k1.equals(RegistroEvento.chaveRepetida(ed))) throw new AssertionError("edicao tratada como repeticao");
  JSONObject semId=RegistroEvento.preparar("{\"body\":{\"Event\":\"message.ack\",\"Payload\":{\"Type\":\"Unknown\"}}}");
  if (RegistroEvento.chaveRepetida(semId)!=null) throw new AssertionError("evento sem ID ganhou chave");
  System.out.println("Deduplicacao: mesma mensagem repetida tem a mesma chave; edicao e evento sem ID ficam de fora.");
  // Chamada: nao tem ID de mensagem, entao o CallID segura a repeticao. A oferta
  // duplicada nao pode ligar duas vezes, e o aviso de fim (mesmo CallID, Event
  // diferente) nao pode ser descartado como repeticao.
  JSONObject oferta=RegistroEvento.preparar("{\"body\":{\"Event\":\"call.offer\",\"Payload\":{\"CallID\":\"ac83f2\",\"From\":\"55819@lid\",\"Type\":\"AudioCallOfferMessage\"}}}");
  JSONObject outra=RegistroEvento.preparar("{\"body\":{\"Event\":\"call.offer\",\"Payload\":{\"CallID\":\"ac83f2\",\"From\":\"55819@lid\",\"Type\":\"AudioCallOfferMessage\"}}}");
  String kc=RegistroEvento.chaveRepetida(oferta);
  if (kc==null || !kc.equals(RegistroEvento.chaveRepetida(outra))) throw new AssertionError("oferta repetida sem chave igual: "+kc);
  JSONObject fim=RegistroEvento.preparar("{\"body\":{\"Event\":\"call.terminate\",\"Payload\":{\"CallID\":\"ac83f2\",\"Type\":\"CallTerminateMessage\"}}}");
  if (kc.equals(RegistroEvento.chaveRepetida(fim))) throw new AssertionError("fim da chamada tratado como repeticao da oferta");
  JSONObject semCallId=RegistroEvento.preparar("{\"body\":{\"Event\":\"call.offer\",\"Payload\":{\"Type\":\"AudioCallOfferMessage\"}}}");
  if (RegistroEvento.chaveRepetida(semCallId)!=null) throw new AssertionError("chamada sem CallID ganhou chave");
  System.out.println("Deduplicacao de chamada: oferta repetida tem a mesma chave, fim da chamada fica de fora.");
 }
}
