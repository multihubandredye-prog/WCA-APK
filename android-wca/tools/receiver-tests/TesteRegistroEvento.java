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
 }
}
