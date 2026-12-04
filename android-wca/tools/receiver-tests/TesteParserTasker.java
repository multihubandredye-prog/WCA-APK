import com.wca.independente.receiver.ParserTasker;
import com.wca.independente.receiver.RegistroEvento;
import org.json.JSONObject;
public class TesteParserTasker {
 public static void main(String[] args) throws Exception {
  String[] exemplos = {
   "{\"Event\":\"message\",\"DeviceID\":\"5511999999999@s.whatsapp.net\",\"Payload\":{\"Type\":\"Message\",\"Body\":\"olá\",\"ID\":\"A\",\"From\":\"5511888888888@s.whatsapp.net\",\"IsFromMe\":false}}",
   "{\"Event\":\"message.revoked\",\"DeviceID\":\"x\",\"Payload\":{\"RevokedMessageID\":\"ABC\",\"RevokedFromMe\":false}}",
   "{\"Event\":\"call.offer\",\"DeviceID\":\"x\",\"Payload\":{\"CallID\":\"C1\",\"Type\":\"CallOfferMessage\"}}"
  };
  for(String e:exemplos){JSONObject wrapped = new JSONObject().put("body",new JSONObject(e)); JSONObject vars=ParserTasker.parse(wrapped.toString()); if(!vars.getString("parse_success").equals("true")) throw new AssertionError(vars); if(vars.getString("event").isEmpty()) throw new AssertionError(vars); }
  JSONObject vars=ParserTasker.parse(new JSONObject().put("body",new JSONObject(exemplos[0])).toString());
  if(!vars.getString("message_text").equals("olá") || !vars.getString("message_id").equals("A") || !vars.getString("type_message").equals("text_message")) throw new AssertionError(vars);
  JSONObject safe=RegistroEvento.preparar("{\"body\":{\"Payload\":{\"LinkThumbnailBase64\":\"SECRET\"}}}");
  if(ParserTasker.parse(safe.getJSONObject("dados").toString()).has("thumbnail_base64")) throw new AssertionError();
  System.out.println("Parser Tasker: mensagem, exclusão, chamada e miniaturas verificadas.");
 }
}
