package com.wca.independente

import android.content.Context
import android.os.Build
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Teste de 7 dias controlado pelo SERVIDOR, por aparelho.
 *
 * O prazo mora em wca-apk-api.vercel.app, não no aparelho. Limpar os dados do
 * aplicativo e reinstalar NÃO reinicia o teste, porque a data de início fica
 * gravada no servidor vinculada ao identificador do aparelho.
 *
 * Este arquivo só fala com o servidor próprio do APK. Nunca toca no servidor
 * que o projeto do Tasker usa.
 */
object TrialServidor {
    const val BASE = "https://wca-apk-api.vercel.app"

    data class Resultado(
        val status: String,
        val inicio: LocalDate?,
        val expiracao: LocalDate?,
        val diasRestantes: Long,
        val respostaRecebida: Boolean
    ) {
        val expirado: Boolean get() = status == "trial_expirado"
        val emTeste: Boolean get() = status == "trial"
        val premium: Boolean get() = status == "premium"
    }

    /** Identificador estável do aparelho; sobrevive a reinstalação do app. */
    fun idAparelho(context: Context): String {
        val id = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().trim()
        if (id.length >= 8) return id
        // Sem ANDROID_ID, monta um identificador de reserva com dados de hardware
        // que também não mudam ao reinstalar o aplicativo.
        return "hw-" + listOf(Build.BOARD, Build.BRAND, Build.DEVICE, Build.HARDWARE, Build.MODEL)
            .joinToString("-").replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun chamar(metodo: String, caminho: String, corpo: JSONObject? = null): JSONObject? {
        val conexao = runCatching { URL(BASE + caminho).openConnection() as HttpURLConnection }
            .getOrNull() ?: return null
        return try {
            conexao.connectTimeout = 8000
            conexao.readTimeout = 12000
            conexao.instanceFollowRedirects = false
            conexao.setRequestProperty("Accept", "application/json")
            if (corpo == null) {
                conexao.useCaches = false
                conexao.setRequestProperty("Cache-Control", "no-cache")
            } else {
                conexao.requestMethod = "POST"
                conexao.doOutput = true
                conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conexao.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
            }
            val codigo = conexao.responseCode
            val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
            val texto = fluxo?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (texto.length > 200_000) null else runCatching { JSONObject(texto) }.getOrNull()
        } catch (e: Exception) {
            null
        } finally {
            runCatching { conexao.disconnect() }
        }
    }

    private fun ler(data: JSONObject): Resultado {
        fun data(campo: String): LocalDate? =
            runCatching { LocalDate.parse(data.optString(campo)) }.getOrNull()
        return Resultado(
            status = data.optString("status"),
            inicio = data("inicio"),
            expiracao = data("expiracao"),
            diasRestantes = data.optLong("dias_restantes", 0L),
            respostaRecebida = true
        )
    }

    /**
     * Abre o teste na primeira vez, ou devolve o prazo já gravado no servidor.
     * `phone` é opcional: se for assinante Premium, o servidor responde "premium"
     * e nenhum teste é consumido.
     */
    @Synchronized
    fun iniciar(context: Context, phone: String = ""): Resultado? {
        val id = idAparelho(context)
        val corpo = JSONObject().put("android_id", id)
        if (phone.isNotBlank()) corpo.put("phone", phone.filter { it.isDigit() })
        val data = chamar("POST", "/api/trial", corpo) ?: return null
        if (!data.optBoolean("success", false)) return null
        return ler(data)
    }

    /**
     * Chama o servidor em segundo plano e grava a data recebida no estado local.
     * Só atua quando a licença em vigor é de teste: um Premium nunca é rebaixado
     * por causa desta rotina. Devolve true quando o estado mudou.
     */
    fun sincronizar(context: Context, phone: String = "", aoMudar: () -> Unit = {}): Boolean {
        val licenca = runCatching { LicencaLocal.atual(context) }.getOrNull() ?: return false
        // Licenca importada de arquivo nao e sobrescrita pelo teste local: quem trouxe
        // um arquivo de licenca tem o prazo dele, nao um teste de 7 dias.
        if (licenca.tipo != "teste" || licenca.origem == "Arquivo selecionado") return false
        val resposta = if (licenca.origem == "Teste servidor") consultar(context, phone) else iniciar(context, phone)
        val servidor = resposta ?: return false
        if (servidor.premium) return false
        val data = servidor.expiracao ?: return false
        if (licenca.origem == "Teste servidor" && licenca.expiracao == data) return false
        runCatching {
            LicencaLocal.salvarTesteServidor(context, licenca.nome, data)
            aoMudar()
        }
        return true
    }

    /** Consulta sem gravar nada; devolve null quando não há resposta conclusiva. */
    @Synchronized
    fun consultar(context: Context, phone: String = ""): Resultado? {
        val id = idAparelho(context)
        var caminho = "/api/trial?android_id=" + java.net.URLEncoder.encode(id, "UTF-8")
        if (phone.isNotBlank()) caminho += "&phone=" + phone.filter { it.isDigit() }
        val data = chamar("GET", caminho) ?: return null
        if (!data.optBoolean("success", false)) return null
        return ler(data)
    }
}
