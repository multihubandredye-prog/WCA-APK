package com.wca.independente

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Consulta automática ou manual; respostas inconclusivas não rebaixam licença. */
object PremiumOnline {
    data class Resultado(val mensagem: String, val state: LicencaLocal.State? = null, val confirmado: Boolean = false, val cancelado: Boolean = false)
    private const val BASE = "https://wca-apk-api.vercel.app"
    private fun call(path: String, body: JSONObject? = null): JSONObject {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        connection.connectTimeout = 10000; connection.readTimeout = 20000; connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/json")
        if (body == null) { connection.useCaches = false; connection.setRequestProperty("Cache-Control", "no-cache") }
        if (body != null) {
            connection.requestMethod = "POST"; connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            check(text.length <= 200_000) { "Resposta inválida." }
            val data = JSONObject(text)
            // Consulta (body == null) continua tolerante: resposta parcial não
            // deve apagar a licença local. Escrita não: sem success:true o pedido
            // ou o cancelamento NÃO aconteceu, e fingir que aconteceu é o que
            // gerava fila fantasma.
            val escritaOk = body == null || successConfirmed(data)
            val leituraOk = body != null || data.opt("success")?.toString()?.lowercase() != "false"
            check(code in 200..299 && escritaOk && leituraOk) { data.optString("error", "Não foi possível concluir a solicitação.").take(200) }
            return data
        } finally { connection.disconnect() }
    }
    /** Só devolve true quando o servidor afirma success (booleano ou a string "true");
     * campo ausente ou null NÃO é confirmação. */
    private fun successConfirmed(data: JSONObject): Boolean = when (val s = data.opt("success")) {
        is Boolean -> s
        is String -> s.trim().equals("true", ignoreCase = true)
        else -> false
    }
    /**
     * Consulta silenciosa do número principal JA conectado, sem exigir que exista.
     * Usada na abertura do aplicativo e periodicamente enquanto ele está aberto:
     * mantém nome, validade e dias restantes sempre atualizados sem o usuário
     * precisar tocar em "VERIFICAR ACESSO PREMIUM".
     *
     * Devolve null quando não há número principal — nesse caso não há o que
     * verificar e nada é alterado.
     */
    @Synchronized fun refreshSilently(context: Context): Resultado? {
        val phone = runCatching { RegistroDispositivos.telefonePrincipal(context) }.getOrDefault("")
        if (phone.length !in 10..15) return null
        val data = runCatching { call("/?phone=$phone") }.getOrNull() ?: return null
        storeResponse(context, data)
        return applyResponse(context, data, phone)
    }

    /**
     * Aplica status e validade de uma resposta JA recebida, sem ir à rede.
     *
     * Existe porque o cartao de pedido recebe o corpo completo de ``/api?phone=``
     * (status, expiracao, nome) no instante em que descobre que o pedido foi
     * atendido. Antes esse payload era descartado: o cartao sumia e a validade na
     * tela so mudava no ciclo de 6h do MonitorLicencaJob ou apertando
     * "VERIFICAR PREMIUM", entao quem renovava continuava vendo o prazo velho.
     *
     * Mesmas guardas de ``atualizarSilencioso``: status que nao e premium/expired
     * nao toca na licença, e estado incoerente com a data nao promove nem rebaixa.
     */
    @Synchronized fun applyResponse(context: Context, data: JSONObject, phone: String = RegistroDispositivos.telefonePrincipal(context)): Resultado? {
        if (phone.length !in 10..15) return null
        val status = data.optString("status").lowercase()
        if (status != "premium" && status != "expired") return null
        val expiration = runCatching { LocalDate.parse(data.getString("expiracao")) }.getOrNull() ?: return null
        // Estado e data incoerentes não rebaixam nem promovem a licença.
        if (status == "premium" && expiration.isBefore(LocalDate.now())) return null
        if (status == "expired" && !expiration.isBefore(LocalDate.now())) return null
        if (RegistroDispositivos.telefonePrincipal(context) != phone) return null
        val state = runCatching { LicencaLocal.salvarVerificada(context, data.optString("name", data.optString("nameText", data.optString("nome", ""))), expiration) }.getOrNull()
            ?: return null
        if (status == "premium") runCatching { ControleLicenca.limparCancelamento(context, phone) }
        runCatching { LembreteLicenca.aoRenovar(context.applicationContext) }
        return Resultado("PREMIUM", state, confirmado = true)
    }

    /**
     * Ultima resposta de /api ja recebida (para o cartao nao repetir a consulta).
     *
     * 17/12: guardada TAMBEM em disco -- antes vivia so' em memoria e o cartao
     * "Pedido Premium pendente" sumia da tela principal ao reabrir ou atualizar o
     * aplicativo com o pedido ainda pendente.
     */
    @Volatile private var ultimaResposta: JSONObject? = null
    private fun storeResponse(context: Context, data: JSONObject) {
        ultimaResposta = data
        runCatching {
            context.getSharedPreferences("premium_online", Context.MODE_PRIVATE)
                .edit().putString("ultima_resposta", data.toString()).apply()
        }
    }
    fun recentResponse(context: Context): JSONObject? {
        val emMemoria = ultimaResposta
        if (emMemoria != null) return emMemoria
        val bruto = runCatching {
            context.getSharedPreferences("premium_online", Context.MODE_PRIVATE).getString("ultima_resposta", null)
        }.getOrNull()
        if (bruto == null) return null
        val doDisco = runCatching { JSONObject(bruto) }.getOrNull()
        if (doDisco != null) ultimaResposta = doDisco
        return doDisco
    }

    @Synchronized fun verifyLicense(context: Context, progresso: (String) -> Unit = {}): Resultado {
        val phone = RegistroDispositivos.telefonePrincipal(context)
        require(phone.length in 10..15) { "Conecte primeiro um número principal." }
        progresso("Preparando consulta ao servidor…")
        runCatching { call("/?phone=$phone") }
        progresso("Aguardando resposta do servidor…")
        Thread.sleep(2000)
        progresso("Consultando assinatura do número principal…")
        val data = call("/?phone=$phone")
        check(RegistroDispositivos.telefonePrincipal(context) == phone) { "O número principal mudou durante a consulta. Verifique novamente." }
        // Guardado para o cartao de pedido: evita uma terceira requisicao logo depois.
        storeResponse(context, data)
        val status = data.optString("status").lowercase()
        // Assinatura confirmada ou vencida: o lembrete é recalculado na hora,
        // para não sobrar aviso de uma data antiga.
        runCatching { LembreteLicenca.aoRenovar(context.applicationContext) }
        if (status == "premium" || status == "expired") {
            val expiration = LocalDate.parse(data.getString("expiracao"))
            check(status != "expired" || expiration.isBefore(LocalDate.now())) { "O estado e a data da assinatura são inconsistentes." }
            check(status != "premium" || !expiration.isBefore(LocalDate.now())) { "O estado e a data da assinatura são inconsistentes." }
            progresso("Atualizando estado da assinatura…")
            val state = LicencaLocal.salvarVerificada(context, data.optString("name", data.optString("nameText", data.optString("nome", ""))), expiration)
            if (status == "premium") ControleLicenca.limparCancelamento(context, phone)
            val date = state.expiracao.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"))
            return Resultado("${if (state.expired) "ASSINATURA EXPIRADA" else "PREMIUM ATIVO"}\n${state.name}\nVálido até $date", state, confirmado = true)
        }
        if (status == "cancelled") {
            ControleLicenca.cancelarConfirmado(context, phone)
            return Resultado("Assinatura cancelada. Renove para voltar a utilizar o WCA.", confirmado = true, cancelado = true)
        }
        return Resultado("O servidor retornou: ${status.ifBlank { "indisponível" }}. A licença anterior foi preservada; confira novamente ou fale com o suporte.")
    }
    /** Consulta somente leitura. Versões do servidor podem não informar registered. */
    fun checkRenewal(context: Context, telefone: String): JSONObject {
        require(telefone.length in 10..15 && telefone == RegistroDispositivos.telefonePrincipal(context)) { "O número principal mudou." }
        val resposta = call("/api?phone=$telefone&_=${System.currentTimeMillis()}")
        check(telefone == RegistroDispositivos.telefonePrincipal(context)) { "O número principal mudou." }
        storeResponse(context, resposta)
        val status = resposta.optString("status").lowercase()
        check(status in listOf("premium", "expired", "cancelled", "pending_activation", "teste")) { "Resposta do servidor não reconhecida." }
        if (resposta.has("registered")) check(resposta.opt("registered") is Boolean) { "Resposta do servidor inválida." }
        if (resposta.has("pendingRequests")) check(resposta.optJSONArray("pendingRequests") != null) { "Lista de pedidos inválida." }
        if (resposta.has("pendingRequest") && !resposta.isNull("pendingRequest")) check(resposta.optJSONObject("pendingRequest") != null) { "Pedido inválido." }
        return resposta
    }
    /** Normalização do pedido mais recente, conforme normalizePremiumPendingData da Central. */
    fun pendingOrder(data: JSONObject): JSONObject? {
        // A lista da consulta pública já vem filtrada pelo servidor desde a
        // correção do VERCEL-API (pedido pago não volta na fila). O filtro local
        // abaixo continua valendo para respostas antigas em cache e para quando
        // a API ainda não foi atualizada.
        if (alreadyHandled(data)) return null
        val list = data.optJSONArray("pendingRequests")
        if (list != null && list.length() > 0) return list.optJSONObject(list.length() - 1)
        val item = data.optJSONObject("pendingRequest")
        if (item != null && item.optString("status") == "pending_activation") return item
        return if (data.optString("status") == "pending_activation") data else null
    }

    /**
     * True quando o pedido mais recente já foi pago: existe um pagamento criado
     * DEPOIS do pedido ou com o mesmo plano/valor (o painel grava `fromRequest`).
     *
     * É só um filtro de exibição, conservador de propósito: na dúvida (data
     * ausente ou ilegível) o pedido continua sendo mostrado como pendente, para
     * o usuário nunca perder de vista uma cobrança em aberto.
     */
    fun alreadyHandled(data: JSONObject): Boolean {
        if (data.optString("status").equals("pending_activation", true)) return false
        val pedido = orderList(data).lastOrNull() ?: return false
        val pagamentos = data.optJSONArray("payments") ?: return false
        val pedidoEm = parseInstant(pedido.optString("lastRequestAt").ifBlank { pedido.optString("requestedAt") })
        for (i in 0 until pagamentos.length()) {
            val p = pagamentos.optJSONObject(i) ?: continue
            val pagoEm = parseInstant(p.optString("date"))
            // >= e nao >: quando o painel ativa no mesmo segundo do pedido (o
            // caso real tinha 23 s de diferenca, mas o painel pode ser mais rapido).
            if (pedidoEm > 0L && pagoEm >= pedidoEm) return true
            // Mesmo instante (o painel grava o pedido e o pagamento no mesmo segundo).
            val origem = p.optJSONObject("fromRequest")
            if (origem != null && origem.optString("lastRequestAt") == pedido.optString("lastRequestAt") && pedido.optString("lastRequestAt").isNotBlank()) return true
            // 17/12: a regra antiga tambem aceitava "mesmo plano e valor em
            // qualquer data" -- para quem renova todo ano (400/400), TODO pedido
            // novo casava com o pagamento do ano anterior e o cartao sumia da
            // tela ao atualizar. Sem data confirmando que o pagamento e' DESTE
            // pedido, o pedido continua na tela (na duvida, mostrar cobranca).
        }
        return false
    }

    private fun orderList(data: JSONObject): List<JSONObject> {
        val list = data.optJSONArray("pendingRequests")
        if (list != null && list.length() > 0) return (0 until list.length()).mapNotNull { list.optJSONObject(it) }
        val item = data.optJSONObject("pendingRequest")
        return if (item != null) listOf(item) else emptyList()
    }

    /**
     * Confirma no servidor se o pedido já foi pago.
     *
     * A consulta pública (`/api`) NÃO traz `payments` — sem eles o aplicativo não
     * tem como saber sozinho que um pedido foi atendido, e era por isso que o
     * cartão insistia em aparecer. O histórico (`/api/premium/history`) é público
     * e lista pagamentos e pedidos; é dele que sai a resposta.
     *
     * Lança exceção quando não dá para concluir: nesse caso o chamador mantém o
     * que já estava na tela (nunca esconder uma cobrança por falha de rede).
     */
    fun orderAlreadyPaid(context: Context, pedido: JSONObject): Boolean {
        val resposta = call("/api/premium/history?phone=${RegistroDispositivos.telefonePrincipal(context)}")
        check(successConfirmed(resposta)) { "Resposta não reconhecida." }
        val pagamentos = resposta.optJSONArray("history") ?: return false
        val quando = pedido.optString("lastRequestAt").ifBlank { pedido.optString("requestedAt") }
        val pedidoEm = parseInstant(quando)
        // Sem data legível não dá para afirmar nada: mantém o pedido na tela.
        if (pedidoEm <= 0L) return false
        for (i in 0 until pagamentos.length()) {
            val p = pagamentos.optJSONObject(i) ?: continue
            if (parseInstant(p.optString("activatedAt")) >= pedidoEm) return true
        }
        return false
    }

    /** Epoch em ms de uma data ISO-8601; 0 quando não dá para ler. */
    private fun parseInstant(text: String): Long = runCatching { java.time.Instant.parse(text).toEpochMilli() }.getOrDefault(0L)
    fun cancelOrder(context: Context, telefone: String, requestId: String): JSONObject {
        require(telefone == RegistroDispositivos.telefonePrincipal(context)) { "O número principal mudou." }
        return call("/api/premium/cancel-request", JSONObject().put("phone", telefone).put("requestId", requestId))
    }
    fun requestPurchase(context: Context, name: String, plan: String, amount: String, telefoneEsperado: String, edit: Boolean = false, requestId: String = ""): JSONObject {
        val phone = RegistroDispositivos.telefonePrincipal(context)
        require(phone.length in 10..15 && phone == telefoneEsperado) { "O número principal mudou. Abra a renovação novamente." }
        require(name.trim().length >= 2) { "Informe seu nome." }
        val body = JSONObject().put("name", name.trim()).put("phone", phone).put("plan", plan).put("amount", amount).put("updatePending", edit).put("requestId", requestId)
        val resposta = call("/api/premium/request", body)
        // Quando ja existe um pedido, o servidor devolve `updated = true` e troca o
        // plano DESSE pedido -- nao cria um segundo (era o que gerava a fila com
        // "2 pedidos pendentes"). A Central de referencia funciona assim; o app
        // tratava a resposta como erro e mandava "verifique os pedidos pendentes".
        // Nada a bloquear aqui: o estado resultante e' um unico pedido atualizado.
        return resposta
    }

    /**
     * Gera a cobrança Pix DINÂMICA do pedido (Asaas): valor travado, copia-e-cola
     * e QR. O pagamento ativa a assinatura sozinho -- o webhook do provedor (ou a
     * própria consulta de situação) chama o servidor, que faz a ativação.
     */
    fun createAsaasCharge(context: Context, telefoneEsperado: String, name: String, cpf: String, plan: String, amount: String, requestId: String): JSONObject {
        val phone = RegistroDispositivos.telefonePrincipal(context)
        require(phone.length in 10..15 && phone == telefoneEsperado) { "O número principal mudou." }
        require(name.trim().length >= 2) { "Informe seu nome." }
        val cpfDigitos = cpf.filter { it.isDigit() }
        require(cpfDigitos.length == 11 || cpfDigitos.length == 14) { "Informe o CPF ou CNPJ do pagador." }
        val body = JSONObject().put("phone", phone).put("name", name.trim()).put("cpfCnpj", cpfDigitos)
            .put("plan", plan).put("amount", amount).put("requestId", requestId)
        return call("/api/premium/asaas-cobranca", body)
    }

    /**
     * Situação da cobrança gerada. Além de responder AGUARDANDO/PAGO, o servidor
     * ativa a assinatura se o pagamento caiu e ninguém avisou ainda: a confirmação
     * automática não depende de um único canal.
     */
    fun fetchAsaasCharge(paymentId: String): JSONObject {
        val id = paymentId.trim()
        require(id.isNotBlank() && id.length <= 64 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }) { "Cobrança inválida." }
        return call("/api/premium/asaas-status?paymentId=$id&_=${System.currentTimeMillis()}")
    }
}
