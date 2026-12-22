package com.wca.independente.tarefas

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Onde as variáveis criadas pela pessoa ficam guardadas: no aparelho.
 *
 * Não ficam dentro do perfil porque o pedido é outro — quem cria "text_message_show" quer usar
 * a mesma variável em qualquer perfil deste aparelho (1.1.95, resposta pedida na hora: escopo
 * do aparelho inteiro). O arquivo é o mesmo SharedPreferences das escolhas do aplicativo
 * ("configuracoes_aplicativo"), então entra no backup junto com idioma e tema, e ler é caro
 * uma vez por envio: o GerenciadorFluxos pega a lista uma única vez antes do laço de tarefas.
 *
 * A regra de ouro vem do VariaveisProprias: o que se grava é sempre a forma canônica
 * (nome normalizado, sem repetição, até 50), então o arquivo nunca guarda nome que o motor
 * não trocaria no texto.
 */
object VariaveisDoAparelho {

    private const val ARQUIVO = "configuracoes_aplicativo"
    private const val CHAVE = "variaveis_proprias"

    private fun prefs(c: Context) = c.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    /** A lista guardada, já limpa. Arquivo corrompido ou vazio = lista vazia. */
    fun listar(c: Context): List<Pair<String, String>> =
        runCatching { VariaveisProprias.analisar(prefs(c).getString(CHAVE, "")) }.getOrDefault(emptyList())

    /** O documento para a tela: sempre a mesma ordem, sempre a forma canônica. */
    fun json(c: Context): String = VariaveisProprias.serializar(listar(c))

    /**
     * Grava o documento que a tela mandou. Null = gravou; qualquer outra coisa é a frase que
     * a tela mostra, e nada é escrito nesse caso.
     *
     * A recusa é por nome, uma de cada vez: a pessoa precisa saber qual dos que digitou não
     * serve, e não levar um "erro genérico" depois de apertar ADICIONAR.
     */
    fun save(c: Context, bruto: String?): String? {
        val root = try { JSONObject(bruto ?: "") } catch (invalido: Exception) {
            return "Não foi possível guardar as variáveis."
        }
        val list = root.optJSONArray("variaveis") ?: JSONArray()
        if (list.length() > VariaveisProprias.MAX) return "O limite de 50 variáveis próprias foi atingido."
        val vistos = ArrayList<String>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val name = item.optString("name", item.optString("nameText", item.optString("nome", "")))
            val treta = VariaveisProprias.motivo(name, vistos)
            if (treta != null) return treta
            if (item.optString("value", "").length > VariaveisProprias.VALOR_MAX)
                return "O texto da variável é longo demais."
            vistos.add(name)
        }
        val canonicos = VariaveisProprias.analisar(bruto)
        val pronto = VariaveisProprias.serializar(canonicos)
        val editor = prefs(c).edit()
        if (canonicos.isEmpty()) editor.remove(CHAVE) else editor.putString(CHAVE, pronto)
        return if (editor.applySafe()) null else "Não foi possível guardar as variáveis."
    }

    /** A fonte de troca para este envio, ou null quando ninguém criou variável alguma. */
    fun source(c: Context, evento: VariaveisEvento.Fonte?): VariaveisEvento.Fonte? =
        VariaveisProprias.source(listar(c), evento)

    /**
     * apply() não devolve falha nenhuma, e o editor prometeu "guardado" na tela. commit() é a
     * resposta honesta: o SharedPreferences escreve no disco do app, num arquivo de alguns
     * kilobytes, e isso acontece quando a pessoa toca em ADICIONAR — não em cada tecla.
     */
    private fun android.content.SharedPreferences.Editor.applySafe(): Boolean =
        try { commit() } catch (falha: Exception) { false }
}
