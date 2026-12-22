package com.wca.independente.tarefas

import org.json.JSONArray
import org.json.JSONObject

/** Apenas normaliza a resposta autenticada da API; não associa LID a telefone por suposição. */
object CatalogoTarefas {
    fun contas(dispositivos: JSONArray): JSONArray {
        val saida=JSONArray();val vistos=HashSet<String>()
        for (i in 0 until dispositivos.length()) {
            val d=dispositivos.optJSONObject(i) ?: continue
            val account=d.optString("jid").substringBefore('@').substringBefore(':')
            val id=d.optString("id")
            if (id.isBlank() || !vistos.add(id)) continue
            val state=d.optString("state")
            // A tela avulsa considera "pronta" a conta com estado CONECTADO; qualquer outra coisa
            // vira CONECTANDO, para o botao de enviar saber que ainda nao pode disparar.
            if (state.equals("logged_in",true) && account.matches(Regex("[0-9]{5,20}")))
                saida.put(JSONObject().put("account",account).put("dispositivo",id).put("nameText",d.optString("display_name").ifBlank { account }).put("state","CONECTADO"))
            else if (state.equals("connected",true) || state.equals("connecting",true))
                saida.put(JSONObject().put("account",account).put("dispositivo",id).put("nameText",d.optString("display_name").ifBlank { id }).put("state","CONECTANDO"))
        }
        return saida
    }
    fun interpretar(resposta: JSONObject, type: String): JSONArray {
        require(type == "contacts" || type == "groups") { "Escolha contatos ou grupos." }
        check(resposta.optString("code") == "SUCCESS") { "A API não confirmou a consulta." }
        val resultado=resposta.optJSONObject("results") ?: error("Lista indisponível.")
        val list=if (resultado.has("data") && resultado.isNull("data")) JSONArray()
                  else resultado.optJSONArray("data") ?: error("Formato de lista inválido.")
        require(list.length()<=10000) { "Lista de contatos muito grande." }
        val vistos=HashSet<String>();val items=ArrayList<Pair<String,String>>()
        for (i in 0 until list.length()) {
            val o=list.optJSONObject(i) ?: continue
            val bruto=if(type=="groups") o.optString("JID","") else o.optString("jid","")
            val jid=runCatching { FiltroOrigens.normalizar(bruto) }.getOrNull() ?: continue
            if((type=="groups") != jid.endsWith("@g.us") || !vistos.add(jid))continue
            val nameText=(if(type=="groups") o.optString("Name","") else o.optString("name","")).trim().take(200)
            items.add(jid to nameText)
        }
        items.sortWith(compareBy<Pair<String,String>>({it.second.isEmpty()}, {it.second.lowercase(java.util.Locale.ROOT)}, {it.first}))
        val saida=JSONArray();for ((jid,nameText) in items)saida.put(JSONObject().put("jid",jid).put("nameText",nameText))
        return saida
    }
}
