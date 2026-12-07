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
    public static JSONObject preparar(String texto) throws Exception {
        if (texto == null || texto.length() > 2_000_000) throw new IllegalArgumentException("Corpo ausente ou maior que o limite");
        Object parsed = new JSONTokener(texto).nextValue();
        if (parsed instanceof String) parsed = new JSONTokener(((String) parsed).trim()).nextValue();
        if (!(parsed instanceof JSONObject)) throw new IllegalArgumentException("Corpo não é um objeto JSON");
        JSONObject safe = (JSONObject) limpar(parsed, 0);
        return new JSONObject().put("recebido_no_apk", System.currentTimeMillis()).put("dados", safe);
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
