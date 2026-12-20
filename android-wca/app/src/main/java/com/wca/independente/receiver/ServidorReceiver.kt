package com.wca.independente.receiver

import android.content.Context
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Receptor privado; portas efêmeras e rota aleatória impedem conflito com Tasker. */
object ServidorReceiver {
    private val lock = Any()
    private var server: ServerSocket? = null
    private var endpoint: String? = null
    private var secret = ""
    private val pool = ThreadPoolExecutor(3, 3, 0L, TimeUnit.SECONDS, ArrayBlockingQueue(32))
    // Medidor da chegada. Sem ele, um POST recusado nao deixa vestigio nenhum: foi
    // assim que o aplicativo emudeceu por semanas sem dizer nada (10/12).
    private var aceitos = 0L
    private var descartados = 0L
    private val recusos = LinkedHashMap<String, Long>()
    private var ultimoPost = 0L
    private fun aceitou() { synchronized(lock) { aceitos++; ultimoPost = System.currentTimeMillis() } }
    private fun descartou() { synchronized(lock) { descartados++; ultimoPost = System.currentTimeMillis() } }
    private fun recusou(motivo: String) {
        synchronized(lock) {
            recusos[motivo] = (recusos[motivo] ?: 0L) + 1L
            ultimoPost = System.currentTimeMillis()
            if (recusos.size > 24) recusos.entries.sortedBy { it.value }.take(recusos.size - 24).forEach { recusos.remove(it.key) }
        }
    }
    /** O que o receptor viu, para a tela de recebimentos explicar em vez de calar. */
    fun resumo(): JSONObject = synchronized(lock) {
        val motivos = JSONObject()
        recusos.entries.sortedByDescending { it.value }.take(4).forEach { motivos.put(it.key, it.value) }
        JSONObject()
            .put("aceitos", aceitos).put("descartados", descartados)
            .put("recusados", recusos.values.sum()).put("motivos", motivos)
            .put("escutando", server?.isClosed == false)
            .put("porta", server?.localPort ?: 0)
            .put("ultimo_post", ultimoPost)
            .put("ajuste", HistoricoReceiver.ajusteDetalhado())
    }
    fun iniciar(context: Context, chave: String): String = synchronized(lock) {
        require(chave.isNotEmpty()) { "Segredo do webhook ausente." }
        if (server?.isClosed == false && chave == secret) return@synchronized endpoint!!
        server?.close(); server = null
        val token = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it.toInt() and 255) }
        val listener = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
        val route = "/wca/$token"; secret = chave; server = listener
        endpoint = "http://127.0.0.1:${listener.localPort}$route"
        Thread({
            while (!listener.isClosed) {
                try { val s = listener.accept(); try { pool.execute { receber(context.applicationContext, s, route, chave) } } catch (_: Exception) { s.close() } }
                catch (_: Exception) { if (!listener.isClosed) break }
            }
        }, "WCA-receiver").apply { isDaemon = true; start() }
        endpoint!!
    }
    private fun receber(context: Context, socket: Socket, route: String, chave: String) {
        socket.use { s ->
            s.soTimeout = 10_000
            fun resposta(code: String) { runCatching { s.getOutputStream().write("HTTP/1.1 $code\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII)); s.getOutputStream().flush() } }
            try {
                val input = s.getInputStream(); val header = java.io.ByteArrayOutputStream()
                var state = 0
                while (state < 4) {
                    val b = input.read(); require(b >= 0 && header.size() < 16384)
                    header.write(b); state = when { state == 0 && b == 13 -> 1; state == 1 && b == 10 -> 2; state == 2 && b == 13 -> 3; state == 3 && b == 10 -> 4; b == 13 -> 1; else -> 0 }
                }
                val lines = header.toString("ISO-8859-1").split("\r\n")
                require(lines.first() == "POST $route HTTP/1.1")
                val headers = mutableMapOf<String,String>()
                for (line in lines.drop(1)) {
                    if (line.isEmpty()) continue
                    val pos = line.indexOf(':'); require(pos > 0)
                    val k = line.substring(0,pos).trim().lowercase(java.util.Locale.ROOT); require(!headers.containsKey(k)); headers[k] = line.substring(pos+1).trim()
                }
                require(!headers.containsKey("transfer-encoding"))
                val length = headers["content-length"]?.toIntOrNull() ?: error("Tamanho ausente")
                require(length in 1..2_000_000)
                val data = ByteArray(length); var off = 0
                while (off < length) { val n = input.read(data,off,length-off); require(n > 0); off += n }
                val raw = headers["x-hub-signature-256"] ?: error("Assinatura ausente")
                require(raw.matches(Regex("sha256=[0-9a-fA-F]{64}")))
                val expected = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(chave.toByteArray(Charsets.UTF_8), "HmacSHA256")) }.doFinal(data)
                val received = raw.substring(7).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                require(MessageDigest.isEqual(expected, received))
                // 16/12, 00:31, print do RECEBIMENTOS com a licenca vencida: "continuo recebendo as
                // informacoes do Receiver ... basicamente ali nas telas ta tudo ativo". A licenca foi
                // para o uso na 1.1.124, e o uso comeca aqui: sem licensa valida o evento do WhatsApp
                // nao entra no historico, nao vira aviso na barra, nao acende o Flash e nao chega aos
                // perfis. Responde 200 (a API nao deve reenviar) e o motivo fica na contagem de
                // recusas, que a propria tela de recebimentos mostra.
                if (com.wca.independente.ControleLicenca.motivo(context) != null) {
                    resposta("200 OK"); recusou("licença vencida"); return
                }
                val event = RegistroEvento.preparar(data.toString(Charsets.UTF_8))
                // Aviso sem tipo ("Type": "Unknown"): recibo de entrega/leitura,
                // presença, sincronização de grupo. Não é mensagem e não serve para
                // nada no aplicativo -- o pedido foi não receber esse tipo de dado.
                // Responde 200 (a API não deve reenviar) e descarta aqui, antes do
                // histórico, do Flash e dos perfis: nem o JSON original é gravado.
                if (!RegistroEvento.util(event)) { resposta("200 OK"); descartou(); return }
                // O MESMO evento chegou varias vezes em 08/12 (seis vezes em meio
                // minuto, mesmo identificador, mensagem que nem existia no grupo).
                // Repetido = ja' esta' no historico: responde 200 (a API nao deve
                // reenviar) e nao repete no historico, no Flash nem nos perfis.
                // A primeira copia continua valendo do mesmo jeito.
                // 1.1.181: o registro das chamadas e' o PRIMEIRO a ver o aviso, antes
                // da deduplicacao do historico: a oferta repetida do atendimento
                // automatico nunca some do registro (que deduplica por conta propria).
                runCatching { RegistroChamadas.receber(context, event) }
                if (HistoricoReceiver.jaExiste(context, event)) { resposta("200 OK"); descartou(); return }
                event.put("variaveis", ParserTasker.parse(event.getJSONObject("dados").toString()))
                val diagnosticoId=java.util.UUID.randomUUID().toString().replace("-", "")
                event.put("diagnostico_id",diagnosticoId).put("diagnostico","PENDENTE")
                HistoricoReceiver.adicionar(context,event,data)
                // 10/12, 14:07: no modo "pelo aplicativo" quem posta e' o proprio
                // aplicativo, com o registro ja' enriquecido (dados + variaveis) -- e' o
                // mesmo JSON que a tela RECEBIMENTOS mostra, entao nao ha mais duas
                // versoes do aviso. Nao atrasa a resposta ao webhook: sai numa thread.
                runCatching { RedirecionamentoWca.enviarAsync(context, event) }
                // Modo de diagnóstico do Flash: mostra TODO evento recebido, sem
                // depender de perfil. Desligado por padrão; só age quando ligado.
                // O JSON do Flash e' o ORIGINAL da API (os mesmos bytes que a aba
                // RECEBIMENTOS copia em "Copiar original"), nao o registro interno.
                val original = runCatching { event.optString("original_id").takeIf { it.isNotBlank() }?.let { HistoricoReceiver.lerOriginal(context, it) } }.getOrNull()
                runCatching { com.wca.independente.flash.FlashEventos.mostrarDoRecebimento(context, event, original) }
                com.wca.independente.tarefas.GerenciadorFluxos.receber(context,event) { codigo ->
                    runCatching { HistoricoReceiver.diagnostico(context,diagnosticoId,codigo) }
                }
                resposta("200 OK")
                aceitou()
            } catch (e: Exception) {
                // O motivo da recusa e' guardado e mostrado na tela: antes, qualquer
                // falha (rota, assinatura, histórico ilegível) viria 400 mudo.
                val motivo = (e.message ?: "").trim().take(90)
                recusou(if (motivo.isEmpty()) e.javaClass.simpleName else motivo)
                resposta("400 Bad Request")
            }
        }
    }
}
