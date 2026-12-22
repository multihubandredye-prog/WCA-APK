package com.wca.independente.tarefas

import org.json.JSONArray
import org.json.JSONObject

/**
 * A variável que a pessoa cria, com o texto que a pessoa escreve (pedido de 1.1.95).
 *
 * A variável do evento chega de quem acionou o perfil. Esta é outra coisa: um nome escolhido
 * por quem edita ("text_message_show") e um texto guardado no aparelho. Onde o nome aparecer
 * entre chaves — mensagem, legenda, opção de botão, pergunta de enquete, PIX — ele vira o
 * texto salvo, e o texto salvo ainda pode trazer variável do evento dentro ("Olá {name}"),
 * que é trocada na passada seguinte.
 *
 * Regras que importam:
 *  - o nome é sempre minúsculo, começa com letra e só aceita [a-z0-9_]: é o molde que
 *    VariaveisEvento.aplicar reconhece, entao nome fora dele nunca seria trocado no texto;
 *  - nome que o evento já responde não vale (o valor que chegou no aviso é mais forte);
 *  - o valor pode apontar para outra variável própria, e o ciclo (a -> b -> a) se corta
 *    sozinho: o nome em andamento fica escrito como está;
 *  - variável própria é texto, então funciona também na tarefa avulsa e na de horário, onde
 *    não existe evento nenhum — é onde a variável do evento não chega.
 *
 * Sem Android neste arquivo de propósito: é assim que tools/test_variaveis_proprias.py roda
 * este código de verdade na JVM, com o VariaveisEvento compilado do lado.
 */
object VariaveisProprias {

    /** O teto da lista, do tamanho do teto de opções de um card. */
    const val MAX = 50

    /** O mesmo teto de nome que VariaveisEvento.aplicar aceita. */
    const val NOME_MAX = 40

    /** O texto de uma variável: do tamanho de uma mensagem de WhatsApp. */
    const val VALOR_MAX = 2000

    /** {a} -> {b} -> {c}: no quarto degrau para de abrir e deixa escrito. */
    const val PROFUNDIDADE = 4

    /** O molde de criacao: comeca com letra e tem pelo menos duas letras. */
    private val MOLDE = Regex("[a-z][a-z0-9_]{1,39}")

    /** O molde que o motor le (VariaveisEvento.aplicar): [a-z0-9_]+ ate 40. Dentro de um
     *  valor guardado, "{a}" e nome como qualquer outro -- recusar aqui deixaria escrito. */
    private val MOLDE_DO_MOTOR = Regex("[a-z0-9_]{1,40}")

    /**
     * Os nomes que o motor trata por conta própria sem olhar o aviso (data, hora, legenda,
     * carimbo). Copiados de VariaveisEvento.procurar(); tools/test_variaveis_proprias.py le o
     * Java e não deixa esta lista perder um nome -- criar "date" e perder a data seria pior do
     * que recusar o nome.
     */
    val ESPECIAIS = listOf(
        "caption", "legenda", "time", "hora", "date", "data", "datetime", "data_hora",
        "data_e_hora", "weekday", "week_day", "dia_semana", "dia_da_semana", "semana",
        "year", "ano", "month", "mes", "day", "dia", "timestamp", "carimbo"
    )

    /** O nome como o motor lê: sem espaço, sem acento, sem maiúscula, sem o que ele não aceita. */
    @JvmStatic
fun normalizar(bruto: String?): String {
        if (bruto == null) return ""
        val limpo = java.text.Normalizer.normalize(bruto, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return limpo.lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9_]+"), "_")
            .replace(Regex("_+"), "_")
            .replace(Regex("^_+"), "")
            .trimEnd('_')
            .take(NOME_MAX)
    }

    /**
     * Por que este nome não serve. Null = serve.
     *
     * As frases são fixas de propósito: quem mostra o nome digitado é a tela, ao lado do
     * aviso, e uma frase interpolada não é chave de catálogo.
     *
     * Nome de variável do evento é o editor quem recusa -- ele tem a tabela inteira na mão
     * (os 21 nomes amigáveis, os 93 do parser e os apelidos). Aqui ficam os nomes que o
     * motor trata por conta própria sem olhar tabela nenhuma, e o que vale contra o aviso
     * é outra coisa: na hora de enviar, VariaveisProprias.fonte consulta o evento de verdade
     * e deixa o valor do aviso ganhar, entao colisão não rouba nada.
     */
    @JvmStatic
fun motivo(nameText: String, existentes: List<String>): String? {
        if (nameText.isEmpty()) return "A variável precisa de um nome."
        if (!MOLDE.matches(nameText)) return "O nome precisa começar com letra e ter só letra minúscula, número ou traço embaixo."
        if (ESPECIAIS.contains(nameText)) return "Esse nome já mostra a data e a hora do aviso."
        if (existentes.contains(nameText)) return "Você já criou uma variável com esse nome."
        return null
    }

    /** [{"nome":..,"valor":..}] -> lista limpa. Nome repetido: o último texto fica com o nome. */
    @JvmStatic
fun analisar(bruto: String?): List<Pair<String, String>> {
        if (bruto == null || bruto.isBlank()) return emptyList()
        val root = try { JSONObject(bruto) } catch (invalido: Exception) { return emptyList() }
        val list = root.optJSONArray("variaveis") ?: return emptyList()
        val order = ArrayList<String>()
        val values = HashMap<String, String>()
        for (i in 0 until minOf(list.length(), MAX)) {
            val item = list.optJSONObject(i) ?: continue
            val nameText = normalizar(item.optString("nameText", ""))
            if (nameText.isEmpty() || !MOLDE.matches(nameText) || ESPECIAIS.contains(nameText)) continue
            val text = item.optString("valor", "").take(VALOR_MAX)
            if (!values.containsKey(nameText)) order.add(nameText)
            values[nameText] = text
        }
        return order.map { it to values[it].orEmpty() }
    }

    /** O documento canônico que vai para o arquivo e para a tela: sempre a mesma ordem. */
    @JvmStatic
fun serializar(pares: List<Pair<String, String>>): String {
        val list = JSONArray()
        pares.take(MAX).forEach { list.put(JSONObject().put("nameText", it.first).put("valor", it.second)) }
        return JSONObject().put("variaveis", list).toString()
    }

    /** Null quando sobra espaço na lista. */
    @JvmStatic
fun cabeNova(pares: List<Pair<String, String>>): Boolean = pares.size < MAX

    /**
     * A fonte que responde os nomes criados pela pessoa.
     *
     * Null quando não há variável nenhuma -- é o que faz o GerenciadorFluxos passar reto pela
     * tarefa, como passava antes, em quem nunca criou nada. Nome que o evento responde sai
     * null daqui de propósito: a passada do evento é quem troca, e o aviso ganha.
     */
    @JvmStatic
fun source(pares: List<Pair<String, String>>, evento: VariaveisEvento.Fonte?): VariaveisEvento.Fonte? {
        if (pares.isEmpty()) return null
        val mapa = pares.toMap()
        return VariaveisEvento.Fonte { key ->
            val bruto = mapa[key]
            if (bruto == null || VariaveisEvento.conhecida(key, evento)) null
            else resolver(bruto, mapa, evento, mutableSetOf(key), 1)
        }
    }

    /**
     * Abre o texto de uma variável, parando no quarto degrau e em ciclo.
     *
     * O que não é nome criado fica escrito como está -- é a passada do evento que troca
     * "{name}", e aqui não se conhece o aviso.
     */
    private fun resolver(text: String, mapa: Map<String, String>, evento: VariaveisEvento.Fonte?,
                         emAndamento: MutableSet<String>, profundidade: Int): String {
        val saida = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '{') { saida.append(c); i++; continue }
            val fim = text.indexOf('}', i + 1)
            if (fim < 0 || fim - i - 1 > NOME_MAX) { saida.append(c); i++; continue }
            val nameText = text.substring(i + 1, fim)
            val valor = mapa[nameText]
            // A condição fica escrita aqui, numa só frase: jogada num val Boolean intermediario o
            // compilador nao deduz que `valor` nao e' nulo e o build cai (foi o que o CI pegou em
            // 1.1.95 -- localmente o kotlinc de arquivo unico nao chega a reclamar).
            if (valor == null || !MOLDE_DO_MOTOR.matches(nameText) || emAndamento.contains(nameText) ||
                profundidade > PROFUNDIDADE || VariaveisEvento.conhecida(nameText, evento)) {
                saida.append(text, i, fim + 1); i = fim + 1; continue
            }
            saida.append(resolver(valor, mapa, evento, HashSet(emAndamento.apply { add(nameText) }), profundidade + 1))
            i = fim + 1
        }
        return saida.toString()
    }
}
