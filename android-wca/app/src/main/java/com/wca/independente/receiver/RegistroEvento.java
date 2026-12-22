package com.wca.independente.receiver;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.Iterator;
import java.util.Locale;

/** Normalização conservadora: preserva campos desconhecidos, exceto miniaturas base64. */
public final class RegistroEvento {
    private static final int MAX_DEPTH = 40;
    private RegistroEvento() {}
    public static JSONObject preparar(String text) throws Exception {
        if (text == null || text.length() > 2_000_000) throw new IllegalArgumentException("Corpo ausente ou maior que o limite");
        Object parsed = new JSONTokener(text).nextValue();
        if (parsed instanceof String) parsed = new JSONTokener(((String) parsed).trim()).nextValue();
        if (!(parsed instanceof JSONObject)) throw new IllegalArgumentException("Corpo não é um objeto JSON");
        JSONObject safe = (JSONObject) limpar(parsed, 0);
        // A data LOCAL do aparelho vai junto: o resumo conta "recebidas hoje" pelo
        // fuso do usuário. receivedAtTimestamp (UTC) serve para expor no cartão,
        // mas contar o dia por ele errava por até 3 horas no Brasil.
        String local = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date());
        return new JSONObject().put("recebido_no_apk", System.currentTimeMillis())
                .put("recebido_local", local).put("payload", safe);
    }
    /**
     * O evento serve para o aplicativo?
     *
     * "Type": "Unknown" e' o aviso sem tipo da API: recibo de entrega/leitura,
     * presenca, sincronizacao de grupo. Nao e' mensagem: nao aciona perfil, nao
     * tem texto nem midia. Antes ficava no historico (aba RECEBIMENTOS) e, com o
     * modo global, piscava na tela; agora e' descartado na chegada.
     *
     * A mensagem apagada tambem vem com Type "Unknown", mas em
     * "message.revoked": essa CONTINUA valendo (e' um evento de verdade).
     */
    public static boolean util(JSONObject event) {
        if (event == null) return false;
        JSONObject body = event.optJSONObject("payload") == null ? null : event.optJSONObject("payload").optJSONObject("body");
        if (body == null) return false;
        JSONObject payload = body.optJSONObject("Payload");
        if (payload == null) return false;
        String type = payload.optString("Type", "").trim();
        if (!"Unknown".equalsIgnoreCase(type)) return true;
        // Unica excecao: aviso de mensagem apagada.
        return "message.revoked".equals(body.optString("Event", ""));
    }

    /**
     * Chave de deduplicacao do evento, ou null quando o evento pode repetir.
     *
     * O mesmo aviso chegou 6 vezes no Flash/Recebimentos em 08/12 (16:14:58 a
     * 16:15:27), com o MESMO identificador da mensagem e a mensagem sem existir
     * no grupo. A origem nao esta' confirmada (a API anunciou uma vez e o APK
     * recebeu varias), entao o aplicativo passa a nao repetir o que ja' mostrou.
     *
     * A chave e' (Event, ID): a mesma mensagem pode gerar eventos diferentes
     * (editada, apagada), and esses tem de continuar chegando. Na chamada, que nao
     * tem ID de mensagem, vale o CallID: o auto-atendimento manda a mesma oferta
     * mais de uma vez, e sem isso o perfil ligava duas vezes para o mesmo contato.
     * Eventos sem nenhum dos dois (recibos, presenca) devolvem null e seguem o
     * fluxo normal.
     */
    public static String chaveRepetida(JSONObject event) {
        if (event == null) return null;
        JSONObject datas = event.optJSONObject("payload");
        if (datas == null) return null;
        JSONObject body = datas.optJSONObject("body");
        if (body == null) return null;
        String evento = body.optString("Event", "").trim();
        JSONObject payload = body.optJSONObject("Payload");
        if (payload == null) return null;
        String id = payload.optString("ID", "").trim();
        // Chamada nao tem ID de mensagem; o CallID faz o papel. offer e terminate
        // partilham o CallID, mas o Event e' outro -- as duas chaves seguem separadas,
        // entao o aviso de fim nunca e' engolido como repeticao da oferta.
        if (id.isEmpty()) id = payload.optString("CallID", "").trim();
        if (id.isEmpty() || id.length() > 200 || evento.isEmpty()) return null;
        return evento + "|" + id;
    }

    private static Object limpar(Object value, int depth) throws Exception {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("JSON aninhado demais");
        if (value instanceof JSONObject) {
            JSONObject input = (JSONObject) value, output = new JSONObject();
            Iterator<String> keys = input.keys();
            while (keys.hasNext()) {
                String key = keys.next(); Object item = input.opt(key);
                String normalized = key.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
                // Miniaturas em base64 sao omitidas (o historico do APK nao guarda imagem).
                // Botao e lista NAO entram aqui: SelectedID/SelectedText sao o clique
                // do usuario e sem eles o gatilho "Clique em botao" nunca casa.
                if (normalized.contains("thumbnail") || normalized.contains("jpegthumb") || normalized.contains("imagebase64") || normalized.contains("base64image")) {
                    output.put(key, "[miniatura omitida]");
                } else output.put(key, limpar(item, depth + 1));
            }
            return output;
        }
        if (value instanceof JSONArray) {
            JSONArray input = (JSONArray) value, output = new JSONArray();
            for (int i = 0; i < input.length(); i++) output.put(limpar(input.opt(i), depth + 1));
            return output;
        }
        return value == null ? JSONObject.NULL : value;
    }
}
