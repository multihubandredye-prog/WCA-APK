package com.wca.independente

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Leitura local equivalente ao estado exibido pela Central; não confirma autenticidade no servidor. */
object LicencaLocal {
    data class State(val type: String, val name: String, val expiracao: LocalDate, val origem: String) {
        val expired: Boolean get() = expiracao.isBefore(LocalDate.now())
    }
    private val br = DateTimeFormatter.ofPattern("dd/MM/uuuu")
    private fun file(context: Context) = File(context.filesDir, "wca-license-state.json")
    private fun parse(text: String, origin: String): State? {
        if (text.length > 8192) return null
        val type = when {
            Regex("MODO\\s+TESTE", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "teste"
            Regex("\\bPREMIUM\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "premium"
            else -> return null
        }
        val name = Regex("Usu[áa]rio:\\s*([^|\\r\\n]+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()?.take(120).orEmpty()
        val date = Regex("Data de Expira[çc][ãa]o:\\s*(\\d{2}/\\d{2}/\\d{4})", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1) ?: return null
        val expiration = runCatching { LocalDate.parse(date, br) }.getOrNull() ?: return null
        return State(type, name.ifBlank { if (type == "teste") "Teste" else "Premium" }, expiration, origin)
    }
    private fun save(context: Context, state: State) {
        val atomic = AtomicFile(file(context)); val stream = atomic.startWrite()
        try {
            stream.write(JSONObject().put("type", state.type).put("name", state.name).put("expiracao", state.expiracao.toString()).put("origem", state.origem).toString().toByteArray())
            atomic.finishWrite(stream)
        } catch (e: Exception) { atomic.failWrite(stream); throw e }
    }
    /** Grava o prazo de teste vindo do servidor (chamado em segundo plano). */
    @Synchronized fun salvarTesteServidor(context: Context, name: String, expiracao: LocalDate): State {
        val state = State("teste", name.ifBlank { "Teste" }, expiracao, "Teste servidor")
        save(context, state); return state
    }
    @Synchronized fun salvarVerificada(context: Context, name: String, expiration: LocalDate): State {
        val state = State("premium", name.trim().take(120).ifEmpty { "Premium" }, expiration, "Servidor Premium")
        save(context, state); return state
    }
    @Synchronized fun importar(context: Context, text: String): State {
        val state = parse(text, "Arquivo selecionado") ?: error("Arquivo de licença inválido ou sem data reconhecível.")
        save(context, state); return state
    }
    /**
     * Lê o estado da licença SEM nunca derrubar a tela.
     *
     * Antes, um arquivo gravado por versões antigas (chave "tipo"/"nome", dos
     * renomes) ou cortado no meio da escrita fazia o parse falhar e um check()
     * transformar isso em exceção: a tela ficava em "LICENÇA INDISPONÍVEL ·
     * verifique o acesso aos arquivos" mesmo com a licença existindo (e vencida,
     * sem nunca aparecer "LICENÇA EXPIRADA"). Agora se lê o que der (inclusive o
     * .bak do AtomicFile), se recupera pelo último estado confirmado no servidor
     * e só se devolve null quando não há nada aproveitável.
     */
    @Synchronized fun current(context: Context): State? {
        // A licença é lida SOMENTE do estado gravado pelo próprio aplicativo. O WCA
        // não lê mais nenhum arquivo externo: quem não tem a Central no aparelho
        // precisa do mesmo comportamento de quem tem.
        val atomic = AtomicFile(file(context))
        val texto = runCatching {
            // openRead() também devolve o .bak quando a escrita anterior foi
            // interrompida no meio.
            atomic.openRead().use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
        val stored = texto?.let { bruto -> runCatching { lerEstado(bruto) }.getOrNull() }
        if (stored != null) return stored
        val existe = file(context).exists() || File(file(context).path + ".bak").exists()
        if (existe) return runCatching { recuperarDoServidor(context) }.getOrNull()
        // A primeira instalação independente inicia um único período de teste.
        // Este valor local é só provisório: TrialServidor.sincronizar() substitui
        // pela data do servidor assim que houver rede. Nada de rede aqui dentro,
        // porque este método é chamado na thread da interface.
        val trial = State("teste", "Teste", LocalDate.now().plusDays(7), "Teste local")
        runCatching { save(context, trial) }
        return trial
    }
    /** Aceita os formatos gravados por versões antigas: "tipo"/"nome" (antes dos
     *  renomes) e nome em name/nameText/nome. O que der para ler é reaproveitado. */
    private fun lerEstado(bruto: String): State? {
        val obj = JSONObject(bruto)
        val type = obj.optString("type", obj.optString("tipo", ""))
        if (type !in listOf("teste", "premium")) return null
        val name = obj.optString("name", obj.optString("nameText", obj.optString("nome", "")))
        val expiration = runCatching { LocalDate.parse(obj.getString("expiracao")) }.getOrNull() ?: return null
        return State(type, name, expiration, obj.optString("origem", "Arquivo local"))
    }
    /** Última resposta do servidor guardada pelo PremiumOnline: recupera a licença
     *  (inclusive já vencida) quando o arquivo local não dá mais para ler, e já
     *  regrava o arquivo para as próximas leituras. */
    private fun recuperarDoServidor(context: Context): State? {
        val bruto = context.getSharedPreferences("premium_online", Context.MODE_PRIVATE)
            .getString("ultima_resposta", null) ?: return null
        val data = JSONObject(bruto)
        val status = data.optString("status").lowercase()
        if (status !in listOf("premium", "expired", "teste")) return null
        val expiration = LocalDate.parse(data.getString("expiracao"))
        val name = data.optString("name", data.optString("nameText", data.optString("nome", "")))
        val state = State(
            if (status == "teste") "teste" else "premium",
            name.ifBlank { if (status == "teste") "Teste" else "Premium" },
            expiration, "Servidor Premium"
        )
        runCatching { save(context, state) }
        return state
    }
}
