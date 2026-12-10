package com.wca.independente.tarefas

import org.json.JSONArray
import org.json.JSONObject

/** Apenas normaliza a resposta autenticada da API; não associa LID a telefone por suposição. */
object CatalogoTarefas {
    fun contas(dispositivos: JSONArray): JSONArray {
        val saida=JSONArray();val vistos=HashSet<String>()
        for (i in 0 until dispositivos.length()) {
            val d=dispositivos.optJSONObject(i) ?: continue
            val conta=d.optString("jid").substringBefore('@').substringBefore(':')
            val id=d.optString("id")
            if (id.isBlank() || !vistos.add(id)) continue
            val estado=d.optString("state")
            // A tela avulsa considera "pronta" a conta com estado CONECTADO; qualquer outra coisa
            // vira CONECTANDO, para o botao de enviar saber que ainda nao pode disparar.
            if (estado.equals("logged_in",true) && conta.matches(Regex("[0-9]{5,20}")))
                saida.put(JSONObject().put("conta",conta).put("dispositivo",id).put("nome",d.optString("display_name").ifBlank { conta }).put("estado","CONECTADO"))
            else if (estado.equals("connected",true) || estado.equals("connecting",true))
                saida.put(JSONObject().put("conta",conta).put("dispositivo",id).put("nome",d.optString("display_name").ifBlank { id }).put("estado","CONECTANDO"))
        }
        return saida
    }
    fun interpretar(resposta: JSONObject, tipo: String): JSONArray {
        require(tipo == "contatos" || tipo == "grupos") { "Escolha contatos ou grupos." }
        check(resposta.optString("code") == "SUCCESS") { "A API não confirmou a consulta." }
        val resultado=resposta.optJSONObject("results") ?: error("Lista indisponível.")
        val lista=if (resultado.has("data") && resultado.isNull("data")) JSONArray()
                  else resultado.optJSONArray("data") ?: error("Formato de lista inválido.")
        require(lista.length()<=10000) { "Lista de contatos muito grande." }
        val vistos=HashSet<String>();val itens=ArrayList<Pair<String,String>>()
        for (i in 0 until lista.length()) {
            val o=lista.optJSONObject(i) ?: continue
            val bruto=if(tipo=="grupos") o.optString("JID","") else o.optString("jid","")
            val jid=runCatching { FiltroOrigens.normalizar(bruto) }.getOrNull() ?: continue
            if((tipo=="grupos") != jid.endsWith("@g.us") || !vistos.add(jid))continue
            val nome=(if(tipo=="grupos") o.optString("Name","") else o.optString("name","")).trim().take(200)
            itens.add(jid to nome)
        }
        itens.sortWith(compareBy<Pair<String,String>>({it.second.isEmpty()}, {it.second.lowercase(java.util.Locale.ROOT)}, {it.first}))
        val saida=JSONArray();for ((jid,nome) in itens)saida.put(JSONObject().put("jid",jid).put("nome",nome))
        return saida
    }
}
