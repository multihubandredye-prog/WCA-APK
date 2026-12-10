/*
 * Quanto pesa, em bytes, o historico dos RECEBIMENTOS -- e por que o teto de arquivo
 * precisa ficar ACIMA do teto de eventos pedido (5.000), em 10/12, 19:56.
 *
 * Cada registro guarda o body do webhook e as ~90 chaves que o ParserTasker extrai dele,
 * entao um aviso custa ~6,6 KB, nao "algumas centenas de bytes". Com MAX_BYTES = 12 MB o
 * corte por bytes acontecia perto de 1.800-2.300 registros e o contador da aba congelava
 * ali (o "200 / 2261" que nao subia), muito antes dos 5.000.
 *
 *   javac -encoding UTF-8 -cp ~/.cache/wca-java/json.jar -d /tmp/cls_mede \
 *     tools/tarefas-tests/MedeHistorico.java
 *   java -Xmx512m -cp /tmp/cls_mede:~/.cache/wca-java/json.jar MedeHistorico
 */
import org.json.*; import java.nio.charset.Charset; import java.util.*;
public final class MedeHistorico {
  static JSONObject evento(int i) throws Exception {
    JSONObject payload = new JSONObject()
      .put("ID","3A6B" + i + "WA").put("From","558198765" + (i%1000) + "@s.whatsapp.net")
      .put("FromName","Contato Que Envia Mensagens De Teste " + i)
      .put("Timestamp", 1765378800 + i).put("Type","image").put("IsGroup",false)
      .put("Message","🔥 *Caixa Térmica 18 Litros Azul Marinho* Acesse o link abaixo e garanta sua compra 🚀 https://example.com/produto/abc123?ref=wa&utm=1")
      .put("Image", new JSONObject().put("Url","https://mmg.whatsapp.net/x/abcdef.jpeg").put("Mimetype","image/jpeg").put("FileLength",88123))
      .put("Caption","🔥 *Caixa Térmica 18 Litros Azul Marinho*");
    JSONObject body = new JSONObject().put("Event","message").put("Type","image_message").put("Payload",payload)
      .put("Account","5581000000000").put("Device","1").put("Session","sess-abc");
    JSONObject dados = new JSONObject().put("body",body).put("headers",new JSONObject().put("X-Signature","sha256=deadbeef"));
    // ~90 chaves de variavel, como ParserTasker entrega
    JSONObject vars = new JSONObject();
    for (int k=0;k<90;k++) vars.put("chave_" + k, "valor do campo " + k + " com um texto de tamanho medio " + i);
    vars.put("message_text","🔥 *Caixa Térmica 18 Litros Azul Marinho* Acesse o link abaixo e garanta sua compra 🚀");
    vars.put("sender_name","Contato Que Envia Mensagens De Teste " + i);
    return new JSONObject().put("recebido_no_apk",1765378800000L+i).put("recebido_local","10/12/2026 19:55")
      .put("dados",dados).put("variaveis",vars).put("diagnostico","OK").put("diagnostico_id","a3f1")
      .put("original_id","0123456789abcdef0123456789abcdef.json").put("miniatura","mini-0123456789abcdef.jpg");
  }
  public static void main(String[] a) throws Exception {
    for (int n : new int[]{2261, 5000}) {
      JSONArray arr = new JSONArray(); for (int i=0;i<n;i++) arr.put(evento(i));
      long t0=System.nanoTime(); String s=arr.toString(); long t1=System.nanoTime();
      System.out.printf("%5d registros -> %7.2f MB | serializar %4d ms%n", n, s.length()/1048576.0, (t1-t0)/1000000);
    }
    // custo de varrer os mais novos ate' caber em X bytes
    JSONArray arr = new JSONArray(); for (int i=0;i<5000;i++) arr.put(evento(i));
    long t0=System.nanoTime(); int guardados=0; long bytes=2; for(int i=arr.length()-1;i>=0;i--){JSONObject o=arr.optJSONObject(i); if(o==null)continue; long c=o.toString().length()+1; if(bytes+c>32_000_000L && guardados>0) break; bytes+=c; guardados++;} long t1=System.nanoTime();
    System.out.printf("varredura de 5000 p/ caber em 32MB -> %d registros, %d ms%n", guardados, (t1-t0)/1000000);
  }
}
