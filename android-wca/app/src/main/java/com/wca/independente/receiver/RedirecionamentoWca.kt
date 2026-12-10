package com.wca.independente.receiver

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Redirecionamento feito pelo aplicativo (modo "pelo aplicativo" das Configuracoes da API).
 *
 * Por que nao deixar a API fazer: ela posta no instante em que o aviso sai dela, antes de
 * qualquer Enriquecimento. O aplicativo, alguns milissegundos depois, ja' tem o registro
 * com 'dados' e 'variaveis' (as mesmas chaves que o usuario ve em RECEBIMENTOS e que as
 * tarefas usam em {name}, {number}...). Mandando esse registro, a automacao externa ve o
 * mesmo que a tela mostra -- o pedido de 10/12, 14:07.
 *
 * Regras de seguranca do proprio codigo: nunca lanca excecao para fora (o evento já foi
 * aceito e gravado), tem teto de bytes, timeout curto e uma unica thread -- um destino
 * lento nao pode atrasar o atendimento de chamadas nem o resto do recebimento.
 */
object RedirecionamentoWca {
    private const val TIMEOUT_MS = 4000
    private val fila by lazy {
        Executors.newSingleThreadExecutor(ThreadFactory { r ->
            Thread(r, "WCA-redireciona").apply { isDaemon = true }
        })
    }

    /** O que sera' postado, ou null quando nao ha destino configurado. */
    internal fun url(context: Context): String = runCatching {
        com.wca.independente.ApiLocal.destinoDoAplicativo(context)
    }.getOrDefault("")

    /**
     * Dispara o envio. Fora da thread do webhook: uma porta fechada no Tasker custaria
     * 4 segundos de espera em cada aviso, e e' justamente o atraso de que o usuario
     * reclama.
     */
    fun enviarAsync(context: Context, registro: JSONObject) {
        val destino = url(context)
        if (destino.isEmpty()) return
        val corpo = runCatching { registro.toString() }.getOrNull() ?: return
        if (corpo.isEmpty() || corpo.length > 2_000_000) return
        val app = context.applicationContext
        runCatching { fila.execute { postar(destino, corpo, segredo(app)) } }
    }

    private fun segredo(context: Context): String = runCatching {
        val f = java.io.File(com.wca.independente.Preparacao.raiz(context), "wca-runtime/.env")
        Regex("(?m)^[ \\t]*WHATSAPP_WEBHOOK_SECRET[ \\t]*=([^\\r\\n]*)")
            .find(f.takeIf { it.isFile }?.readText().orEmpty())
            ?.groupValues?.get(1)?.trim()?.removeSurrounding("\"") ?: ""
    }.getOrDefault("")

    /** Mesma assinatura que o nucleo usa, para quem já valida continuar validando. */
    internal fun assinatura(corpo: String, chave: String): String? = runCatching {
        if (chave.isEmpty()) return null
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(chave.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        "sha256=" + mac.doFinal(corpo.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }.getOrNull()

    private fun postar(destino: String, corpo: String, chave: String) {
        var conexao: HttpURLConnection? = null
        try {
            conexao = (URL(destino).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-WCA-Origem", "wca-aplicativo")
                assinatura(corpo, chave)?.let { setRequestProperty("X-Hub-Signature-256", it) }
            }
            conexao.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
            conexao.responseCode
        } catch (e: Exception) {
            // Silencioso por desenho: o aviso ja' esta' no historico e nos perfis.
        } finally {
            runCatching { conexao?.disconnect() }
        }
    }
}
