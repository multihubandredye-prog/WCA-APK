package com.wca.independente

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Leitura local equivalente ao estado exibido pela Central; não confirma autenticidade no servidor. */
object LicencaLocal {
    data class State(val tipo: String, val nome: String, val expiracao: LocalDate, val origem: String) {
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
            stream.write(JSONObject().put("tipo", state.tipo).put("nome", state.nome).put("expiracao", state.expiracao.toString()).put("origem", state.origem).toString().toByteArray())
            atomic.finishWrite(stream)
        } catch (e: Exception) { atomic.failWrite(stream); throw e }
    }
    /** Grava o prazo de teste vindo do servidor (chamado em segundo plano). */
    @Synchronized fun salvarTesteServidor(context: Context, nome: String, expiracao: LocalDate): State {
        val state = State("teste", nome.ifBlank { "Teste" }, expiracao, "Teste servidor")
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
    @Synchronized fun atual(context: Context): State {
        // Com acesso concedido pelo usuário, lê o arquivo original sem modificá-lo.
        val shared = File("/storage/emulated/0/.system_cache/.mode-system.log")
        val original = runCatching { if (shared.isFile && shared.length() in 1..8192) parse(shared.readText(), "Arquivo da Central") else null }.getOrNull()
        val stored = runCatching {
            val obj = JSONObject(file(context).readText()); val tipo = obj.getString("tipo")
            check(tipo in listOf("teste", "premium"))
            State(tipo, obj.getString("nome"), LocalDate.parse(obj.getString("expiracao")), obj.getString("origem"))
        }.getOrNull()
        if (original != null && (stored?.origem != "Servidor Premium" || shared.lastModified() > file(context).lastModified())) return original
        if (stored != null) return stored
        check(!file(context).exists()) { "Arquivo de licença local inválido; verifique a licença da Central." }
        // A primeira instalação independente inicia um único período de teste.
        // Este valor local é só provisório: TrialServidor.sincronizar() substitui
        // pela data do servidor assim que houver rede. Nada de rede aqui dentro,
        // porque este método é chamado na thread da interface.
        val trial = State("teste", "Teste", LocalDate.now().plusDays(7), "Teste local")
        save(context, trial); return trial
    }
}
