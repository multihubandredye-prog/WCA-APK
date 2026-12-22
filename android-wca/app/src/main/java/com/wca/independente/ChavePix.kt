package com.wca.independente

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * "Chave Pix" de pagamento do pedido premium (16/12).
 *
 * A fonte única é o servidor (GET /api/premium/pix): trocou de banco, o
 * administrador grava a chave nova em /api/admin/pix e todos os aplicativos
 * mostram a chave nova na próxima abertura da tela de pagamento -- nenhum APK
 * novo e nenhum contato individual.
 *
 * O perigo é o contrário: um aparelho mostrar a chave ANTIGA e o pagamento cair
 * na conta antiga. Por isso as regras:
 *  - servidor respondeu -> mostra e guarda em cache local;
 *  - sem rede, cache de até 7 dias -> mostra o cache (chave recente);
 *  - sem rede e cache velho (ou nunca houve) -> NÃO mostra chave nenhuma;
 *  - nunca falou com o servidor -> reserva de fábrica, só nesse caso.
 */
object ChavePix {
    data class KeyData(
        val key: String,
        val titular: String,
        val type: String,
        val atualizadaEm: String,
        val fabrica: Boolean = false
    )

    /**
     * Reserva de fábrica: o primeiro uso não pode ficar sem chave enquanto o
     * servidor ainda não tem nenhuma configurada. Depois da primeira resposta do
     * servidor, o cache manda -- e a reserva some, para nunca competir com uma
     * chave trocada.
     */
    val RESERVA = KeyData("+5581997573129", "Andredye Oliveira Melo", "telefone", "", fabrica = true)

    private const val PREFS = "chave_pix"
    private const val SETE_DIAS_MS = 7L * 24 * 60 * 60 * 1000
    private val worker = Executors.newSingleThreadExecutor()

    private fun prefs(contexto: Context) = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Cache local da última chave recebida do servidor (null = nunca recebeu). */
    fun cacheAtual(contexto: Context): KeyData? = runCatching {
        val p = prefs(contexto)
        val key = p.getString("key", "").orEmpty()
        if (key.isBlank()) return@runCatching null
        KeyData(key, p.getString("titular", "").orEmpty(), p.getString("type", "").orEmpty(), p.getString("atualizadaEm", "").orEmpty())
    }.getOrNull()

    /**
     * O que a tela deve mostrar AGORA, sem rede: cache recente; reserva de fábrica
     * se nunca houve cache; nada (null) se o cache existe mas está velho.
     */
    fun paraExibirAgora(contexto: Context): KeyData? {
        val cache = cacheAtual(contexto) ?: return RESERVA
        val recebida = prefs(contexto).getLong("recebidaEm", 0L)
        return if (recebida > 0 && System.currentTimeMillis() - recebida <= SETE_DIAS_MS) cache else null
    }

    /**
     * Busca a chave no servidor em segundo plano e entrega a decisão final
     * (dados ou null = não mostrar chave). O callback roda na thread de
     * trabalho -- quem desenha UI deve repassar para a principal.
     */
    fun buscar(contexto: Context, pronto: (KeyData?) -> Unit) {
        val app = contexto.applicationContext
        worker.execute {
            val recebida = runCatching { download() }.getOrNull()
            if (recebida != null) {
                prefs(app).edit()
                    .putString("key", recebida.key).putString("titular", recebida.titular)
                    .putString("type", recebida.type).putString("atualizadaEm", recebida.atualizadaEm)
                    .putLong("recebidaEm", System.currentTimeMillis()).apply()
                pronto(recebida)
                return@execute
            }
            // Servidor não respondeu (ou ainda não tem chave configurada).
            pronto(paraExibirAgora(app))
        }
    }

    /** Cópia para a área de transferência + confirmação curta (o texto da tela). */
    fun copiar(activity: Activity, data: KeyData) {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Chave Pix", formatar(data)))
        AvisoCurto.show(activity, IdiomaWca.t(activity, "Chave Pix copiada"))
    }

    /**
     * Linha do cartão: telefone vira só o número nacional ("81997573129"), igual
     * ao cartão de referência que o usuário trouxe. O que se COPIA é o MESMO
     * texto que a tela mostra -- nada de surpresa na hora de colar.
     */
    fun formatar(data: KeyData): String {
        val c = data.key
        if (c.startsWith("+55") && c.length in 13..14 && c.substring(2).all { it.isDigit() }) return c.substring(3)
        return c
    }

    /** JSON pronto para o HTML do diálogo de renovação. */
    fun json(data: KeyData?): JSONObject =
        if (data == null) JSONObject().put("ok", false)
        else JSONObject().put("ok", true).put("key", data.key).put("titular", data.titular)
            .put("type", data.type).put("row", formatar(data))

    /** Cópia de um texto já resolvido (usado pelo diálogo, que sabe o que mostra). */
    fun copiarTexto(activity: Activity, text: String, warning: String = "Chave Pix copiada") {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Chave Pix", text))
        AvisoCurto.show(activity, IdiomaWca.t(activity, warning))
    }

    private fun download(): KeyData? {
        val conexao = URL("https://wca-apk-api.vercel.app/api/premium/pix").openConnection() as HttpURLConnection
        try {
            conexao.requestMethod = "GET"
            conexao.connectTimeout = 5000
            conexao.readTimeout = 5000
            check(conexao.responseCode == 200) { "Servidor respondeu ${conexao.responseCode}" }
            val body = conexao.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            if (!json.optBoolean("success")) return null
            if (!json.optBoolean("configured")) return null // sem chave no servidor: reserva de fábrica
            val key = json.optString("key").trim()
            if (key.isBlank()) return null
            return KeyData(key, json.optString("holder").trim(), json.optString("type").trim(), json.optString("updatedAt").trim())
        } finally {
            conexao.disconnect()
        }
    }
}
