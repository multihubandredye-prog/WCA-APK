package com.wca.independente

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Chave Pix de pagamento do pedido premium (16/12).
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
    data class Dados(
        val chave: String,
        val titular: String,
        val tipo: String,
        val atualizadaEm: String,
        val fabrica: Boolean = false
    )

    /**
     * Reserva de fábrica: o primeiro uso não pode ficar sem chave enquanto o
     * servidor ainda não tem nenhuma configurada. Depois da primeira resposta do
     * servidor, o cache manda -- e a reserva some, para nunca competir com uma
     * chave trocada.
     */
    val RESERVA = Dados("+5581997573129", "Andredye Oliveira Melo", "telefone", "", fabrica = true)

    private const val PREFS = "chave_pix"
    private const val SETE_DIAS_MS = 7L * 24 * 60 * 60 * 1000
    private val worker = Executors.newSingleThreadExecutor()

    private fun prefs(contexto: Context) = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Cache local da última chave recebida do servidor (null = nunca recebeu). */
    fun cacheAtual(contexto: Context): Dados? = runCatching {
        val p = prefs(contexto)
        val chave = p.getString("chave", "").orEmpty()
        if (chave.isBlank()) return@runCatching null
        Dados(chave, p.getString("titular", "").orEmpty(), p.getString("tipo", "").orEmpty(), p.getString("atualizadaEm", "").orEmpty())
    }.getOrNull()

    /**
     * O que a tela deve mostrar AGORA, sem rede: cache recente; reserva de fábrica
     * se nunca houve cache; nada (null) se o cache existe mas está velho.
     */
    fun paraExibirAgora(contexto: Context): Dados? {
        val cache = cacheAtual(contexto) ?: return RESERVA
        val recebida = prefs(contexto).getLong("recebidaEm", 0L)
        return if (recebida > 0 && System.currentTimeMillis() - recebida <= SETE_DIAS_MS) cache else null
    }

    /**
     * Busca a chave no servidor em segundo plano e entrega a decisão final
     * (dados ou null = não mostrar chave). O callback roda na thread de
     * trabalho -- quem desenha UI deve repassar para a principal.
     */
    fun buscar(contexto: Context, pronto: (Dados?) -> Unit) {
        val app = contexto.applicationContext
        worker.execute {
            val recebida = runCatching { baixar() }.getOrNull()
            if (recebida != null) {
                prefs(app).edit()
                    .putString("chave", recebida.chave).putString("titular", recebida.titular)
                    .putString("tipo", recebida.tipo).putString("atualizadaEm", recebida.atualizadaEm)
                    .putLong("recebidaEm", System.currentTimeMillis()).apply()
                pronto(recebida)
                return@execute
            }
            // Servidor não respondeu (ou ainda não tem chave configurada).
            pronto(paraExibirAgora(app))
        }
    }

    /** Cópia para a área de transferência + confirmação curta. */
    fun copiar(activity: Activity, dados: Dados) {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Chave Pix", dados.chave))
        Toast.makeText(activity, IdiomaWca.t(activity, "Chave Pix copiada"), Toast.LENGTH_SHORT).show()
    }

    /**
     * Linha do cartão: telefone vira "+55 (81) 99757-3129"; as demais chaves
     * aparecem como foram registradas. O que se COPIA continua sendo `chave`
     * (E.164 no telefone), que é o que o banco valida.
     */
    fun formatar(dados: Dados): String {
        val c = dados.chave
        if (dados.tipo == "telefone" && c.startsWith("+55") && c.length in 13..14) {
            val so = c.substring(3)
            val ddd = so.take(2)
            val n = so.substring(2)
            return if (n.length == 9) "+55 ($ddd) ${n.take(5)}-${n.drop(5)}" else "+55 ($ddd) ${n.take(4)}-${n.drop(4)}"
        }
        return c
    }

    /** JSON pronto para o HTML do diálogo de renovação. */
    fun json(dados: Dados?): JSONObject =
        if (dados == null) JSONObject().put("ok", false)
        else JSONObject().put("ok", true).put("chave", dados.chave).put("titular", dados.titular)
            .put("tipo", dados.tipo).put("linha", formatar(dados))

    /** Cópia de um texto já resolvido (usado pelo diálogo, que sabe o que mostra). */
    fun copiarTexto(activity: Activity, texto: String) {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Chave Pix", texto))
        Toast.makeText(activity, IdiomaWca.t(activity, "Chave Pix copiada"), Toast.LENGTH_SHORT).show()
    }

    private fun baixar(): Dados? {
        val conexao = URL("https://wca-apk-api.vercel.app/api/premium/pix").openConnection() as HttpURLConnection
        try {
            conexao.requestMethod = "GET"
            conexao.connectTimeout = 5000
            conexao.readTimeout = 5000
            check(conexao.responseCode == 200) { "Servidor respondeu ${conexao.responseCode}" }
            val corpo = conexao.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(corpo)
            if (!json.optBoolean("success")) return null
            if (!json.optBoolean("configured")) return null // sem chave no servidor: reserva de fábrica
            val chave = json.optString("key").trim()
            if (chave.isBlank()) return null
            return Dados(chave, json.optString("holder").trim(), json.optString("type").trim(), json.optString("updatedAt").trim())
        } finally {
            conexao.disconnect()
        }
    }
}
