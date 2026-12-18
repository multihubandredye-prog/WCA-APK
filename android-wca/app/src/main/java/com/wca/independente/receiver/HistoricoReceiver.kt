package com.wca.independente.receiver

import android.content.Context
import android.util.AtomicFile
import com.wca.independente.IdiomaWca
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Armazenamento privado. Não expõe ou inicia um endpoint.
 *
 * ### Por que o histórico é uma FITA (11/12, 10:54)
 *
 * O pedido foi claro: "tá demorando uma eternidade para realizar a identificação de
 * quando é recebida a mensagem e para realizar o envio, como se o aplicativo tivesse
 * bastante pesado". Medindo o `HistoricoReceiver` de verdade -- o arquivo kotlin desta
 * pasta, compilado e rodado na JVM (tools/receiver-tests/CronoHistorico.java), com o
 * histórico cheio de 4.999 avisos (32 MB) -- cada aviso chegado custava:
 *
 *     jaExiste   1117 ms   (reabria e reparseava os 32 MB inteiros)
 *     adicionar  1604 ms   (reabria DE NOVO, re-serializava cada registro para medir
 *                           bytes e reescrevia o arquivo inteiro)
 *     diagnostico 1537 ms  (mais uma reabertura + reescrita completa do recibo)
 *     ----------------------------------------------------------  4.258 ms por aviso
 *     listar      443 ms   (a aba RECEBIMENTOS faz isso a cada 3 s; o relógio da tela
 *                           inicial, a cada 5 s)
 *
 * Num celular de verdade isso é mais de um segundo por mensagem dentro da fila do
 * receptor -- com três mensagens seguidas a terceira esperava ~13 s, e o envio ia
 * junto porque tudo corre sob o mesmo lock. Então a gravação deixou de ser
 * "re-escrever o mundo" e passou a ser UMA linha acrescentada no fim do arquivo. O
 * índice (chave de duplicação, original, data, diagnóstico) é um segundo arquivo de
 * linhas curtas, relido uma vez por execução -- nunca por aviso.
 *
 * ### O teto: chegou em 5.000, recomeça
 *
 * "quando chega a 5.000 mensagens lá no recebimento não tá resetando, sempre que
 * chegar a 5.000 é para resetar" (11/12, 10:54). Antes `adicionar` cortava pela
 * cabeça (janela rolante): o contador parava em 5.000 e os 32 MB continuavam sendo
 * reescritos aviso por aviso. Agora o limite fecha o ciclo: ao completar [MAX_EVENTOS]
 * o histórico é reiniciado, a tela diz isso na linha de ajuste, e o contador volta a
 * subir do um.
 */
object HistoricoReceiver {
    private val lock = Any()
    /**
     * Quantos eventos o histórico guarda (era 50; o usuario pedia 5.000 -- 09/12; em
     * 18/12 pediu para dobrar, 10.000). Chegar aqui AGORA significa recomeçar, não
     * empurrar os mais antigos para fora.
     */
    const val MAX_EVENTOS = 10_000
    /**
     * Teto de tamanho do arquivo, em bytes.
     *
     * Estourar nao recusa mais a chegada: a leitura poda os registros mais antigos
     * ate' caber (10/12 -- lancar aqui calava o receptor inteiro).
     *
     * 10/12, 19:56: com 12 MB o teto de eventos NUNCA era o MAX_EVENTOS pedido --
     * medindo registros do proprio formato (body + as ~90 chaves de variaveis), 2.261
     * eventos ja' dao 14,9 MB, entao o contador congelava em ~2.200 e o usuario via
     * "200 / 2261" sem subir nunca, recebendo mensagens ou nao. 36 MB e' o que 5.000
     * eventos desse tamanho precisam (33 MB medidos).
     *
     * 11/12, 10:54: com a fita, o teto de bytes so' e' atingido por corpos grandes
     * (midia pesada). Ele continua valendo como seguranca, mas o corte passou a ser
     * raro -- o que manda e' o MAX_EVENTOS, que agora REINICIA o historico.
     *
     * 18/12: o teto de eventos dobrou (10.000). 5.000 registros medem 33,01 MB, entao
     * 10.000 precisam de ~66 MB -- o teto dobra junto, para 72 MB.
     */
    const val MAX_BYTES = 72_000_000L
    /**
     * Folga de reescrita: o corte por bytes so' roda quando o arquivo passa de 76 MB e
     * ai' volta a' baixa de 72 MB. Sem folga, com o historico cheio cada mensagem nova
     * estouraria o teto em um registro e reescreveria os 72 MB inteiros -- 670 ms de JSON
     * (medido na JVM, na epoca de 36 MB) + escrita de flash a cada aviso chegado. Com
     * folga o trabalho fica amortizado em ~500 mensagens.
     */
    private const val SLACK_BYTES = 76_000_000L
    private fun file(context: Context) = File(context.filesDir, "receiver/historico.json")
    /** A FITA: um evento por linha. E o indice de linhas curtas que a acompanha. */
    private fun fita(context: Context) = File(context.filesDir, "receiver/historico.jsonl")
    private fun indice(context: Context) = File(context.filesDir, "receiver/historico.indice")
    private const val TAB = "\t"

    /** Estado em memoria, reconstruido UMA vez por execucao a partir do indice. */
    private var carregado = false
    private var reconstruido = false
    private var total = 0
    private var hojeContagem = 0
    private var diaAtual = ""
    private var bytesFita = 0L
    private val chaves = LinkedHashSet<String>()
    private val idsVivos = HashSet<String>()
    private val originaisVivos = HashSet<String>()
    /** Recibos de diagnostico que chegaram depois do evento; aplicados na leitura. */
    private val recibos = HashMap<String, String>()

    @Volatile private var ultimoAjuste: String? = null
    /** Codigo tecnico do motivo (not-a-file, read-failed, json-corrupt). */
    @Volatile private var motivoAjuste: String = ""
    /** Quando o ultimo corte dos 5.000 aconteceu (epoch ms). 0 = nunca, nesta execucao. */
    @Volatile private var ajustadoEm = 0L
    /** O codigo tecnico junto, para o usuario conseguir relatar com precisao. */
    fun ajusteDetalhado(): String = if (motivoAjuste.isEmpty()) (ultimoAjuste ?: "") else (ultimoAjuste ?: "") + " (" + motivoAjuste + ")"

    /**
     * A linha do ultimo corte, enquanto ela ainda explica o numero que esta' na tela (12/12,
     * print 16:45: "chegou a 5.000 e nao resetou"). O corte acontecia e ninguem via: a frase do
     * ajuste so' aparecia na pagina quando a lista estava VAZIA. Fora da janela ela e' so'
     * lixo no cabecalho -- o numero que a pessoa ve ja' nao e' mais o do ciclo cortado.
     */
    fun avisoDoCiclo(janelaMillis: Long = 10L * 60 * 1000): String =
        if (ajustadoEm != 0L && System.currentTimeMillis() - ajustadoEm <= janelaMillis) (ultimoAjuste ?: "") else ""

    /**
     * Le o ARRAY legado (o formato ate' a 1.1.85) sem nunca lancar excecao.
     *
     * Ate' a 1.1.65 este funcao lancava quando o arquivo passava de MAX_BYTES. Como
     * o ServidorReceiver passa por aqui (via listar) para decidir se um evento e'
     * repetido, UMA leitura quebrada transformava cada POST em "400 Bad Request": o
     * aplicativo emudecia de vez, sem aviso em lugar nenhum, e reiniciar a API nao
     * resolvia porque o arquivo estragado e' do proprio aplicativo (relato 10/12).
     * Agora o arquivo se cura sozinho: ilegivel vai para quarentena, grande demais
     * perde os registros mais antigos e continua recebendo.
     *
     * 11/12, 10:54: continua sendo o caminho da MIGRACAO e do corte por bytes -- nunca
     * o caminho de cada aviso. E' isso que fazia o custo crescer com o historico.
     */
    private fun ler(context: Context): JSONArray = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return@synchronized JSONArray()
        if (!f.isFile) return@synchronized arquivar(context, f, "not-a-file")
        // O tamanho acima do teto nao recusa a leitura: ela so' decide se vai podar depois.
        val bruto = runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
            ?: return@synchronized arquivar(context, f, "read-failed")
        val arr = runCatching { JSONArray(bruto) }.getOrNull()
            ?: return@synchronized arquivar(context, f, "json-corrupt")
        var saida = arr
        var corte = ""
        if (saida.length() > MAX_EVENTOS) { saida = podar(saida, MAX_EVENTOS); corte = "linhas" }
        // O corte por linha e' barato (copia o array); o por bytes varre e resserializa tudo,
        // entao so' entra depois da folga -- nunca a cada POST com o arquivo no teto.
        if (saida.length() > MAX_EVENTOS || f.length() > SLACK_BYTES) {
            if (saida.toString().toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
                saida = cabiveis(saida); corte = "bytes"
            }
        }
        if (corte.isEmpty()) return@synchronized saida
        escrever(context, saida)
        motivoAjuste = if (corte == "bytes") "trimmed-bytes" else "trimmed-rows"
        ultimoAjuste = IdiomaWca.t(context, if (corte == "bytes")
            "o histórico cresceu demais e os registros mais antigos foram removidos"
        else "registros antigos removidos do histórico")
        saida
    }
    /** Mantem os `limite` registros mais novos, na ordem original. */
    private fun podar(arr: JSONArray, limite: Int): JSONArray {
        val out = JSONArray()
        for (i in (arr.length() - limite).coerceAtLeast(0) until arr.length()) arr.optJSONObject(i)?.let { out.put(it) }
        return out
    }
    /**
     * Os registros mais novos que cabem em MAX_BYTES.
     *
     * O ultimo evento nunca e' abandonado: se ele sozinho nao cabe, fica assim
     * mesmo -- perder a chegada de agora e' pior do que um arquivo acima do alvo.
     */
    private fun cabiveis(arr: JSONArray): JSONArray {
        val guardados = ArrayList<JSONObject>()
        var bytes = 2L
        var i = arr.length() - 1
        while (i >= 0) {
            val item = arr.optJSONObject(i)
            if (item != null) {
                val custo = item.toString().toByteArray(Charsets.UTF_8).size + 1L
                if (bytes + custo > MAX_BYTES && guardados.isNotEmpty()) break
                bytes += custo
                guardados.add(item)
                if (bytes > MAX_BYTES) break
            }
            i--
        }
        val out = JSONArray()
        for (j in guardados.indices.reversed()) out.put(guardados[j])
        return out
    }
    /** Guarda os bytes do arquivo inutilizavel (para o usuario poder mandar) e recomeca. */
    private fun arquivar(context: Context, origem: File, motivo: String): JSONArray {
        val dir = origem.parentFile
        runCatching { dir?.listFiles()?.filter { it.name.startsWith("historico-inservivel-") }?.forEach { it.delete() } }
        val destino = File(dir, "historico-inservivel-${System.currentTimeMillis()}.json")
        val recuperado = runCatching { origem.renameTo(destino) }.getOrDefault(false)
        motivoAjuste = motivo
        ultimoAjuste = IdiomaWca.t(context, if (recuperado)
            "arquivo do histórico ilegível posto em quarentena"
        else { runCatching { origem.delete() }; "arquivo do histórico ilegível descartado" })
        return JSONArray()
    }
    private fun escrever(context: Context, arr: JSONArray) {
        runCatching {
            val f = file(context)
            if (f.parentFile?.let { it.isDirectory || it.mkdirs() } != true) return@runCatching
            val a = AtomicFile(f); val out = a.startWrite()
            try { out.write(arr.toString().toByteArray(Charsets.UTF_8)); a.finishWrite(out) }
            catch (e: Exception) { a.failWrite(out) }
        }
    }

    private fun hoje(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    /** A data local do evento: o campo novo, ou o carimbo convertido no fuso do aparelho. */
    private fun diaDo(item: JSONObject): String {
        val local = item.optString("recebido_local")
        if (local.isNotBlank()) return local
        val quando = item.optLong("recebido_no_apk", 0L)
        if (quando <= 0L) return ""
        return runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .apply { timeZone = java.util.TimeZone.getDefault() }.format(java.util.Date(quando))
        }.getOrDefault("")
    }

    /**
     * Reconstruita o estado em memoria UMA vez por execucao.
     *
     * So' le o indice (linhas de ~60 bytes). Se ainda existe o ARRAY legado, ele e'
     * migrado para a fita nessa primeira chamada -- o custo de uma vez, na thread que
     * esta' mexendo no historico, em vez de se pagar a cada aviso.
     */
    private fun carregar(context: Context) {
        if (carregado) return
        carregado = true
        // Recomecar do zero toda vez: se um limpar() mexeu no disco por fora, o estado
        // em memoria nao pode continuar contando o que ja' nao existe.
        total = 0; hojeContagem = 0; chaves.clear(); idsVivos.clear(); originaisVivos.clear(); recibos.clear()
        diaAtual = hoje()
        val legado = file(context)
        val fita = fita(context)
        if (!fita.isFile && legado.isFile) migrar(context, legado)
        bytesFita = if (fita.isFile) fita.length() else 0L
        val ind = indice(context)
        if (!ind.isFile) {
            if (contarLinhas(fita(context)) > 0) reconstruir(context)
            fecharCicloSeCheio(context)     // sem indice nao se passa pelo fim do carregar()
            return
        }
        val texto = runCatching { ind.readText(Charsets.UTF_8) }.getOrNull()
            // 12/12, o buraco do "5000 / 5000": carregado=true foi marcado logo acima, entao
            // carregar() nunca mais roda nesta execucao. Sair por aqui sem contar a fita deixava
            // o cabecalho em 5.000 para sempre (ou em zero, com a fita cheia por baixo). Refazer
            // o indice a partir da fita e' o unico caminho que sabe o tamanho real do ciclo.
            ?: run { reconstruir(context); fecharCicloSeCheio(context); return }
        for (linha in texto.split('\n')) {
            if (linha.isEmpty()) continue
            val tipo = linha[0]
            val partes = linha.substring(1).split(TAB)
            if (tipo == 'E' && partes.size >= 4) {
                total++
                if (partes[3] == diaAtual) hojeContagem++
                if (partes[0].isNotEmpty()) chaves.add(partes[0])
                if (partes[1].isNotEmpty()) originaisVivos.add(partes[1])
                if (partes[2].isNotEmpty()) idsVivos.add(partes[2])
            } else if (tipo == 'P' && partes.size >= 2 && idsVivos.contains(partes[0])) {
                recibos[partes[0]] = partes[1]
            }
        }
        // Cada aviso escreve na fita E no indice. Caiu a energia entre as duas linhas?
        // Os dois deixam de bater, e o contador da tela voltaria a mentir -- foi assim
        // que o usuario viu "200 / 2261" parado. Reconstruir o indice a partir da FITA e'
        // o unico caminho que nao descarta um aviso ja' gravado.
        if (!reconstruido && total != contarLinhas(fita(context))) reconstruir(context)
        fecharCicloSeCheio(context)
    }
    /** Quantas linhas a fita tem. So' conta '\n': nada de parsear 32 MB para isso. */
    private fun contarLinhas(f: File): Int {
        if (!f.isFile) return 0
        var n = 0
        runCatching {
            f.inputStream().use { entrada ->
                val buf = ByteArray(64 * 1024)
                var lidos = entrada.read(buf)
                while (lidos > 0) {
                    for (i in 0 until lidos) if (buf[i] == '\n'.code.toByte()) n++
                    lidos = entrada.read(buf)
                }
            }
        }
        return n
    }
    /** Reconstroi o indice lendo a fita uma vez (raro: so' quando os dois divergem). */
    private fun reconstruir(context: Context) {
        val sb = StringBuilder()
        val recibosAntigos = HashMap(recibos)   // o status dos avisos nao se joga fora
        total = 0; hojeContagem = 0; chaves.clear(); idsVivos.clear(); originaisVivos.clear(); recibos.clear()
        recibos.putAll(recibosAntigos)
        reconstruido = true
        runCatching {
            fita(context).forEachLine(Charsets.UTF_8) { linha ->
                if (linha.isEmpty()) return@forEachLine
                val item = runCatching { JSONObject(linha) }.getOrNull() ?: return@forEachLine
                if (!RegistroEvento.util(item)) return@forEachLine
                total++
                if (diaDo(item) == diaAtual) hojeContagem++
                RegistroEvento.chaveRepetida(item)?.let { chaves.add(it) }
                item.optString("original_id").takeIf { it.isNotEmpty() }?.let { originaisVivos.add(it) }
                item.optString("diagnostico_id").takeIf { it.isNotEmpty() }?.let { idsVivos.add(it) }
                sb.append('E').append(RegistroEvento.chaveRepetida(item) ?: "").append(TAB)
                  .append(item.optString("original_id")).append(TAB)
                  .append(item.optString("diagnostico_id")).append(TAB).append(diaDo(item)).append('\n')
            }
        }
        runCatching { FileOutputStream(indice(context)).use { it.write(sb.toString().toByteArray(StandardCharsets.UTF_8)) } }
        motivoAjuste = "rebuilt-index"
        ultimoAjuste = IdiomaWca.t(context, "o índice do histórico foi reconstruído a partir dos avisos gravados")
    }
    /** ARRAY legado -> fita + indice. Roda uma vez, na primeira mensagem depois do update. */
    private fun migrar(context: Context, legado: File) {
        val arr = ler(context)
        if (arr.length() == 0) { runCatching { legado.delete() }; return }
        val sb = StringBuilder()
        val idx = StringBuilder()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (!RegistroEvento.util(item)) continue
            sb.append(item.toString()).append('\n')
            idx.append('E').append(RegistroEvento.chaveRepetida(item) ?: "").append(TAB)
               .append(item.optString("original_id")).append(TAB)
               .append(item.optString("diagnostico_id")).append(TAB).append(diaDo(item)).append('\n')
        }
        val ok = runCatching {
            val f = fita(context); f.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
            FileOutputStream(f).use { it.write(sb.toString().toByteArray(StandardCharsets.UTF_8)) }
            val d = indice(context)
            FileOutputStream(d).use { it.write(idx.toString().toByteArray(StandardCharsets.UTF_8)) }
            true
        }.getOrDefault(false)
        // A fita so' substitui o array depois das duas escritas prontas; se falhou, o
        // array legado continua sendo a fonte e a migracao tenta de novo na proxima vez.
        if (ok) runCatching { legado.delete() }
    }
    /** true quando a linha chegou no disco. Falha vira ajuste visivel, nunca mudez. */
    private fun acrescentar(context: Context, arquivo: File, texto: String): Boolean {
        val ok = runCatching {
            arquivo.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
            FileOutputStream(arquivo, true).use { it.write(texto.toByteArray(StandardCharsets.UTF_8)) }
            true
        }.getOrDefault(false)
        if (!ok) { motivoAjuste = "write-failed"; ultimoAjuste = IdiomaWca.t(context, "o histórico não conseguiu gravar o aviso mais recente") }
        return ok
    }

    /** Quantos avisos estao' guardados agora (le o contador em memoria). */
    fun totalGuardados(context: Context): Int = synchronized(lock) {
        carregar(context); fecharCicloSeCheio(context); total
    }
    /** Quantos chegaram HOJE, no fuso do aparelho -- sem reabrir o historico (11/12, 10:54). */
    fun recebidasHoje(context: Context): Int = synchronized(lock) {
        carregar(context)
        val d = hoje()
        if (d != diaAtual) { diaAtual = d; hojeContagem = contarHoje(context, d) }
        hojeContagem
    }
    /** So' usado quando o dia virou: varre o indice (linhas curtas), nunca a fita. */
    private fun contarHoje(context: Context, d: String): Int {
        total = 0; hojeContagem = 0; chaves.clear(); idsVivos.clear(); originaisVivos.clear(); recibos.clear()
        val texto = runCatching { indice(context).readText(Charsets.UTF_8) }.getOrNull() ?: return 0
        diaAtual = d
        for (linha in texto.split('\n')) {
            if (linha.isEmpty() || linha[0] != 'E') continue
            val partes = linha.substring(1).split(TAB)
            if (partes.size < 4) continue
            total++
            if (partes[3] == d) hojeContagem++
            if (partes[0].isNotEmpty()) chaves.add(partes[0])
            if (partes[1].isNotEmpty()) originaisVivos.add(partes[1])
            if (partes[2].isNotEmpty()) idsVivos.add(partes[2])
        }
        return hojeContagem
    }

    /**
     * Eventos guardados, já sem os avisos sem tipo ("Unknown").
     *
     * As versões até a 1.1.11 gravavam esses avisos aqui. O receptor agora os
     * descarta na chegada, mas o arquivo antigo continuaria mostrando recibos na
     * aba RECEBIMENTOS; o filtro na leitura limpa o que já estava salvo.
     *
     * 11/12, 10:54: a tela nao precisa de tudo -- para ela existe [listarUltimos], que
     * le so' o final da fita. Este funcao continua a leitura completa para quem precisa
     * do historico inteiro (e para os testes).
     */
    fun listar(context: Context): JSONArray = listarUltimos(context, MAX_EVENTOS)

    /**
     * Os `quantos` eventos mais novos, na ordem antiga -> nova.
     *
     * Le o rabo da fita em blocos: o custo e' proporcional ao que a tela vai mostrar,
     * nao ao que esta' gravado. E' o que a aba RECEBIMENTOS pede a cada 3 s.
     */
    fun listarUltimos(context: Context, quantos: Int): JSONArray = synchronized(lock) {
        carregar(context)
        // 12/12: o ciclo tambem fecha AQUI, e nao só quando o estado e' carregado pela primeira
        // vez. `carregado` e' uma vez por execucao do processo -- sem esta linha, um dos
        // caminhos de erro abaixo deixava a tela em "5000 / 5000" ate' alguem reiniciar o
        // aplicativo. Comparar o contador e' O(1): quando nao esta' no teto, nada muda.
        fecharCicloSeCheio(context)
        lerUltimos(context, quantos)
    }

    /** A leitura pura do fim da fita: sem carregar, sem fechar ciclo -- uso interno. */
    private fun lerUltimos(context: Context, quantos: Int): JSONArray = synchronized(lock) {
        val saida = JSONArray()
        if (quantos <= 0) return@synchronized saida
        val f = fita(context)
        if (!f.isFile) return@synchronized lerLegivel(context)   // ainda sem fita: array legado
        val linhas = ArrayDeque<String>()
        runCatching {
            RandomAccessFile(f, "r").use { raf ->
                var pos = raf.length()
                val bloco = 256 * 1024
                val cauda = StringBuilder()
                while (pos > 0L && linhas.size < quantos) {
                    val tamanho = minOf(bloco.toLong(), pos).toInt()
                    pos -= tamanho
                    val buf = ByteArray(tamanho)
                    raf.seek(pos); raf.readFully(buf)
                    cauda.insert(0, String(buf, StandardCharsets.UTF_8))
                    val partes = cauda.toString().split('\n')
                    cauda.setLength(0)
                    if (pos > 0L) cauda.append(partes.firstOrNull() ?: "")
                    // Os blocos vem de tras para frente: cada linha do bloco entra na
                     // FRENTE da lista (assim a pagina sai em ordem antigo -> nova) e o
                     // que passa do pedido sai pela FRENTE -- cortar pelo fim deitaria
                     // fora justamente os avisos mais novos, que sao os que a tela quer.
                    for (i in (partes.size - 1) downTo (if (pos > 0L) 1 else 0)) if (partes[i].isNotEmpty()) linhas.addFirst(partes[i])
                    while (linhas.size > quantos) linhas.removeFirst()
                }
            }
        }
        for (linha in linhas) {
            val item = runCatching { JSONObject(linha) }.getOrNull() ?: continue
            if (!RegistroEvento.util(item)) continue
            recibos[item.optString("diagnostico_id")]?.let { runCatching { item.put("diagnostico", it) } }
            saida.put(item)
        }
        saida
    }
    /** Leitura de emergencia do array legado (antes da primeira migracao). */
    private fun lerLegivel(context: Context): JSONArray {
        val arr = ler(context)
        val limpo = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (RegistroEvento.util(item)) { recibos[item.optString("diagnostico_id")]?.let { runCatching { item.put("diagnostico", it) } }; limpo.put(item) }
        }
        return limpo
    }

    /**
     * Esvazia o historico do receptor (o "Limpar" da tela).
     *
     * Os dois arquivos vaziam por AtomicFile (.new + rename), nunca "apaga e escreve
     * depois": se o aparelho morrer no meio do caminho, o conteudo anterior ainda esta'
     * inteiro. A fita e' truncada ANTES do indice -- cortado no meio, o historico so'
     * pode encolher, e o carregar() refaz o indice quando os dois deixam de bater.
     */
    fun limpar(context: Context) = synchronized(lock) {
        carregar(context)
        val f = fita(context)
        if (f.parentFile?.let { it.isDirectory || it.mkdirs() } == true) {
            val a = AtomicFile(f); val out = a.startWrite()
            try { out.write(ByteArray(0)); a.finishWrite(out) } catch (e: Exception) { a.failWrite(out) }
        }
        vazio(indice(context))
        runCatching { file(context).delete() }        // o array legado nao pode voltar a ser lido
        MiniaturasReceiver.limpar(context, emptySet())
        limparOriginais(context, emptySet())
        esvaziarMemoria(reinicio = false)
    }

    /** Arquivo vazio pelo caminho atomico -- assim o corte dos 5.000 comeca a fita nova. */
    private fun vazio(d: File) = runCatching {
        val a = AtomicFile(d); val out = a.startWrite()
        try { out.write(ByteArray(0)); a.finishWrite(out) } catch (e: Exception) { a.failWrite(out) }
    }

    private fun esvaziarMemoria(reinicio: Boolean) {
        total = 0; bytesFita = 0L
        idsVivos.clear(); originaisVivos.clear(); recibos.clear()
        if (!reinicio) {
            // No corte dos 5.000 as chaves e a contagem do dia ficam: uma mensagem vista ha'
            // cinco minutos nao deve entrar repetida no historico que acabou de nascer, e o
            // dia nao acabou so porque o ciclo do historico acabou.
            hojeContagem = 0
            chaves.clear()
        }
        carregado = true
    }

    /**
     * Fecha o ciclo sem herdar nada: usado quando a FITA encontrada no disco ja' esta'
     * completa (12/12). Quem fecha o ciclo no meio de uma mensagem e'
     * [recomecarComOUltimo], que aproveita o aviso da vez.
     */
    private fun reiniciar(context: Context) {
        vazio(fita(context)); vazio(indice(context))
        runCatching { file(context).delete() }
        MiniaturasReceiver.limpar(context, emptySet())
        limparOriginais(context, emptySet())
        esvaziarMemoria(reinicio = true)
        ajustadoEm = System.currentTimeMillis()
        motivoAjuste = "reset-10000"
        ultimoAjuste = IdiomaWca.t(context, "o histórico chegou a 10.000 avisos e recomeçou")
    }

    /**
     * 12/12, print do usuario: a tela continuava em "5000 / 5000" sem nunca recomecar. O corte
     * so' acontecia no aviso SEGUINTE, mas abrir a tela apenas LE -- com um ciclo completo no
     * arquivo (o historico migrado da 1.1.85, por exemplo) o numero ficava pendurado no teto
     * para sempre se nenhuma mensagem chegasse. Fecha o ciclo na leitura: fita nova, contagem
     * zero, e a linha de aviso diz o que aconteceu.
     */
    private fun fecharCicloSeCheio(context: Context) {
        if (total < MAX_EVENTOS) return
        reiniciar(context)
        chaves.clear(); hojeContagem = 0     // o ciclo que acabou de fechar nao deixa rastro
    }

    /**
     * Fechou o ciclo dos [MAX_EVENTOS]: a fita recomeca, e o aviso que fechou o ciclo e' o
     * registro numero 1 da fita nova. E' o pedido do usuario (11/12, 10:54 + o print de agora):
     * "quando chega a 5.000 tem de resetar" -- nao "quando chega a 5.001".
     *
     * A janela de duplicacao e a contagem do dia continuam vivas (esvaziarMemoria com
     * reinicio = true): uma mensagem vista ha' cinco minutos nao deve entrar repetida no
     * historico que acabou de nascer, e o dia nao acaba porque o ciclo do historico acabou.
     */
    private fun recomecarComOUltimo(context: Context, linha: String, chave: String?, originalId: String?, event: JSONObject) {
        val miniatura = event.optString("miniatura").takeIf { it.isNotEmpty() }
        val diagnostico = event.optString("diagnostico_id").takeIf { it.isNotEmpty() }
        val dia = diaDo(event)
        vazio(fita(context)); vazio(indice(context))
        runCatching { file(context).delete() }
        MiniaturasReceiver.limpar(context, setOfNotNull(miniatura))
        limparOriginais(context, setOfNotNull(originalId))
        esvaziarMemoria(reinicio = true)
        if (acrescentar(context, fita(context), linha + "\n")) {
            acrescentar(context, indice(context),
                "E${chave ?: ""}$TAB${originalId ?: ""}$TAB${diagnostico ?: ""}$TAB$dia\n")
            total = 1
            bytesFita = linha.toByteArray(StandardCharsets.UTF_8).size + 1L
            if (originalId != null) originaisVivos.add(originalId)
            if (diagnostico != null) idsVivos.add(diagnostico)
            ajustadoEm = System.currentTimeMillis()
            motivoAjuste = "reset-10000"
            ultimoAjuste = IdiomaWca.t(context, "o histórico chegou a 10.000 avisos e recomeçou")
        } else {
            // 12/12 (print 16:45): a fita ja' estava esvaziada e a linha nova nao entrou.
            // Deixar o contador em 5.000 era exatamente o "5000 / 5000" que nunca resetava --
            // a tela mostrando o tamanho de um historico que nao existe mais.
            total = 0; bytesFita = 0L
        }
    }

    private fun originais(context: Context) = File(context.filesDir, "receiver/originais")
    private fun limparOriginais(context: Context, ids: Set<String>) {
        originais(context).listFiles()?.filter { it.isFile && it.name.matches(Regex("[0-9a-f]{32}\\.json")) && it.name !in ids }?.forEach { it.delete() }
    }
    /** Disponível apenas para um registro ainda existente; não aceita caminhos. */
    fun lerOriginal(context: Context, id: String): String? = synchronized(lock) {
        if (!id.matches(Regex("[0-9a-f]{32}\\.json"))) return@synchronized null
        carregar(context)
        // O indice diz se o original ainda pertence a um aviso guardado: nao precisa
        // abrir 32 MB para responder "sim" (11/12, 10:54).
        if (!originaisVivos.contains(id)) return@synchronized null
        val f = File(originais(context), id)
        if (!f.isFile || f.length() !in 1..2_000_000L) return@synchronized null
        f.readText(Charsets.UTF_8)
    }
    /**
     * Atualiza só o diagnóstico do evento ainda presente; não recria registros removidos.
     *
     * O recibo e' UMA linha no indice ('P'), aplicada na leitura -- antes ele reabria e
     * reescrevia o historico inteiro (1.537 ms medidos) para mudar uma palavra.
     */
    fun diagnostico(context: Context,id: String,codigo: String) = synchronized(lock) {
        if(!id.matches(Regex("[0-9a-f]{32}")) || !codigo.matches(Regex("[A-Z_]{1,60}"))) return@synchronized
        carregar(context)
        if(!idsVivos.contains(id)) return@synchronized
        acrescentar(context, indice(context), "P$id$TAB$codigo\n")
        recibos[id] = codigo
    }
    /**
     * O evento ja' esta' no historico? (mesmo Event + identificador da mensagem)
     *
     * O historico guarda os [MAX_EVENTOS] ultimos eventos; e' essa a janela de
     * deduplicacao. 11/12, 10:54: a janela virou conjunto em memoria -- antes a
     * resposta vinha reabrindo o arquivo inteiro (1.117 ms medidos).
     * Evento sem identificador nunca e' considerado repetido.
     */
    fun jaExiste(context: Context, event: JSONObject): Boolean {
        val chave = RegistroEvento.chaveRepetida(event) ?: return false
        return synchronized(lock) { carregar(context); chaves.contains(chave) }
    }
    /**
     * Acrescenta o aviso ao fim da fita. Custo proporcional ao AVISO, nao ao historico.
     *
     * Ao fechar os [MAX_EVENTOS] o historico recomeca -- o pedido do usuario na tela de
     * recebimentos. Nada aqui reabre ou re-serializa o arquivo: o corte por bytes
     * continua existindo (corpos de midia grandes), mas so' roda quando a fita passa do
     * teto, o que e' raro.
     */
    fun adicionar(context: Context, event: JSONObject, original: ByteArray? = null) = synchronized(lock) {
        carregar(context)
        // O corte dos 5.000 nao e' mais aqui: ele aconteceria antes do aviso da vez entrar,
        // entao a tela passava o tempo dela mostrando "5000 / 5000" ate' alguem mandar outra
        // mensagem. Fecha o ciclo depois de gravar, com o aviso que o fechou abrindo a fita
        // nova -- nada do que acabou de chegar e' jogado fora.
        // Arquivo privado separado mantém os bytes exatos sem multiplicar o tráfego da WebView.
        // Falhar ao guardar o original não deve interromper o tratamento de mensagens.
        val originalId=if(original!=null && original.size in 1..2_000_000) runCatching {
            val dir=originais(context);check(dir.isDirectory || dir.mkdirs())
            val id=UUID.randomUUID().toString().replace("-","")+".json";val a=AtomicFile(File(dir,id));val out=a.startWrite()
            try { out.write(original);a.finishWrite(out) } catch (e:Exception) { a.failWrite(out);throw e };id
        }.getOrNull() else null
        if(originalId!=null)event.put("original_id",originalId)
        val miniatura = runCatching { MiniaturasReceiver.criar(context, event) }.getOrNull()
        if (miniatura != null) event.put("miniatura", miniatura)
        val chave = RegistroEvento.chaveRepetida(event)
        val linha = event.toString()
        val bytes = linha.toByteArray(StandardCharsets.UTF_8)
        val gravou = acrescentar(context, fita(context), linha + "\n")
        if (!gravou) { if (originalId != null) runCatching { File(originais(context), originalId).delete() }; return@synchronized }
        acrescentar(context, indice(context), "E${chave ?: ""}$TAB${originalId ?: ""}$TAB${event.optString("diagnostico_id")}$TAB${diaDo(event)}\n")
        bytesFita += bytes.size + 1L
        total++
        if (diaAtual != hoje()) diaAtual = hoje()          // execuacao atravessando a meia-noite
        if (diaDo(event) == diaAtual) hojeContagem++
        if (chave != null) chaves.add(chave)
        if (originalId != null) originaisVivos.add(originalId)
        if (event.optString("diagnostico_id").isNotEmpty()) idsVivos.add(event.optString("diagnostico_id"))
        // O limite de bytes nao pode recusar a CHEGADA: o evento novo fica e os mais
        // antigos saem. Recusar era justamente o que calava o receptor para sempre.
        if (bytesFita > SLACK_BYTES) compactar(context)
        if (total >= MAX_EVENTOS) recomecarComOUltimo(context, linha, chave, originalId, event)
    }
    /**
     * Corta a fita quando os corpos grandes a passam do teto: guarda os mais novos que
     * cabem em MAX_BYTES e reescreve uma vez (raro -- nao e' por aviso).
     */
    private fun compactar(context: Context) {
        val arr = lerUltimos(context, MAX_EVENTOS)   // sem fechar ciclo: quem fecha e' adicionar()
        val retidos = cabiveis(arr)
        if (retidos.length() == arr.length()) { bytesFita = 0L; return }
        val sb = StringBuilder(); val idx = StringBuilder()
        for (i in 0 until retidos.length()) {
            val item = retidos.optJSONObject(i) ?: continue
            sb.append(item.toString()).append('\n')
            idx.append('E').append(RegistroEvento.chaveRepetida(item) ?: "").append(TAB)
               .append(item.optString("original_id")).append(TAB)
               .append(item.optString("diagnostico_id")).append(TAB).append(diaDo(item)).append('\n')
        }
        runCatching {
            FileOutputStream(fita(context)).use { it.write(sb.toString().toByteArray(StandardCharsets.UTF_8)) }
            FileOutputStream(indice(context)).use { it.write(idx.toString().toByteArray(StandardCharsets.UTF_8)) }
        }
        total = retidos.length(); hojeContagem = 0; chaves.clear(); idsVivos.clear(); originaisVivos.clear(); recibos.clear()
        for (i in 0 until retidos.length()) {
            val item = retidos.optJSONObject(i) ?: continue
            RegistroEvento.chaveRepetida(item)?.let { chaves.add(it) }
            item.optString("original_id").takeIf { it.isNotEmpty() }?.let { originaisVivos.add(it) }
            item.optString("diagnostico_id").takeIf { it.isNotEmpty() }?.let { idsVivos.add(it) }
            if (diaDo(item) == diaAtual) hojeContagem++
        }
        bytesFita = fita(context).length()
        motivoAjuste = "trimmed-bytes"
        ultimoAjuste = IdiomaWca.t(context, "o histórico cresceu demais e os registros mais antigos foram removidos")
        val permitidos = (0 until retidos.length()).mapNotNull { retidos.optJSONObject(it)?.optString("miniatura") }.filter { it.isNotBlank() }.toSet()
        MiniaturasReceiver.limpar(context, permitidos)
        val originaisPermitidos = (0 until retidos.length()).mapNotNull { retidos.optJSONObject(it)?.optString("original_id") }.filter { it.isNotBlank() }.toSet()
        limparOriginais(context, originaisPermitidos)
    }
}
