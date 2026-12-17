package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Solicitação explícita e confirmada; consulta não cria pedido nem modifica a licença. */
class RenovacaoPremium(private val activity: Activity, private val phone: String, private val aoAtualizar: (JSONObject?, Boolean) -> Unit) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val consultando = AtomicBoolean(false)
    private val enviando = AtomicBoolean(false)
    private val gerandoCobranca = AtomicBoolean(false)
    @Volatile private var podeEnviar = false
    private val planos = arrayOf("1 mês", "3 meses", "6 meses", "1 ano")
    private val precos = arrayOf("R$ 35,00", "R$ 100,00", "R$ 200,00", "R$ 400,00")
    @Volatile private var pedidoAtual: JSONObject? = null
    private fun mesmoPedido(a: JSONObject, b: JSONObject): Boolean {
        val id = a.optString("requestId"); val other = b.optString("requestId")
        if (id.isNotBlank() || other.isNotBlank()) return id.isNotBlank() && id == other
        return a.optString("lastRequestAt") == b.optString("lastRequestAt") && a.optString("requestedPlan") == b.optString("requestedPlan") && a.optString("requestedAmount") == b.optString("requestedAmount")
    }
    fun abrir() {
        val local = runCatching { LicencaLocal.atual(activity.applicationContext) }.getOrNull()
        val nome = local?.takeIf { it.tipo == "premium" }?.nome?.takeUnless { it.isBlank() || it.equals("Premium", true) || it.equals("Teste", true) }.orEmpty()
        val pixInicial = ChavePix.json(ChavePix.paraExibirAgora(activity.applicationContext))
        val prefsPagamento = activity.getSharedPreferences("pagamento", Context.MODE_PRIVATE)
        val lembrado = prefsPagamento.getBoolean("lembrar_cpf", false)
        val initial = JSONObject().put("name", nome).put("renew", local?.tipo == "premium" || local?.expired == true).put("pix", pixInicial)
            .put("cpf", if (lembrado) prefsPagamento.getString("cpf", "").orEmpty() else "")
            .put("lembrar", lembrado)
        val encoded = Base64.encodeToString(initial.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val web = WebView(activity)
        var pageReady = false
        var pixJson = pixInicial
        var resultadoConsulta: JSONObject? = null
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { web.removeJavascriptInterface("PremiumForm"); web.destroy(); worker.shutdown() }
        }
        fun atualizarConsulta() {
            val result = resultadoConsulta ?: return
            if (pageReady && dialog.isShowing) web.evaluateJavascript("consulta(${result})", null)
        }
        fun consultarStatus() {
            if (!consultando.compareAndSet(false, true)) return
            podeEnviar = false
            worker.execute {
                val result = runCatching {
                    val data = PremiumOnline.consultarRenovacao(activity.applicationContext, phone)
                    val pending = PremiumOnline.pedidoPendente(data)?.takeUnless {
                        // Mesma conferência do cartão: pedido já pago não abre "VER PEDIDO".
                        runCatching { PremiumOnline.pedidoJaPago(activity.applicationContext, it) }.getOrDefault(false)
                    }
                    val inconclusivo = pending == null && data.optString("status").equals("teste", true) && !data.has("registered")
                    if (inconclusivo && pedidoAtual != null) error("Resposta inconclusiva; pedido anterior preservado.")
                    pedidoAtual = pending
                    val serverName = data.optString("nome").ifBlank { data.optString("name") }.trim().take(100)
                        .takeUnless { it.equals("Teste", true) || it.equals("Premium", true) || it == "null" }.orEmpty()
                    // A Central não exige registered. Seu servidor só inclui pendingRequests
                    // quando há pendências; o status teste isolado também pode ser fallback de erro.
                    val uncertain = pending == null && data.optString("status").equals("teste", true) && !data.has("registered")
                    val message = if (pending != null) {
                        val plan = pending.optString("requestedPlan").ifBlank { pending.optString("plan") }.take(50)
                        val amount = pending.optString("requestedAmount").ifBlank { pending.optString("amount") }.take(40)
                        val whenSent = pending.optString("lastRequestAtBR").take(50)
                        "Já existe um pedido para este número." + (if (plan.isNotBlank()) "\nPlano: $plan" else "") + (if (amount.isNotBlank()) " · $amount" else "") + (if (whenSent.isNotBlank()) "\nEnviado em: $whenSent" else "") + "\nAguarde o retorno do desenvolvedor."
                    } else if (uncertain) "Não foi possível confirmar os pedidos pendentes. Confira seus pedidos anteriores antes de enviar."
                    else ""
                    JSONObject().put("name", serverName).put("pending", pending != null).put("uncertain", uncertain).put("error", false).put("message", message).put("plan", pending?.optString("requestedPlan").orEmpty().ifBlank { pending?.optString("plan").orEmpty() })
                }.getOrElse { JSONObject().put("name", "").put("pending", false).put("error", true).put("message", "Não foi possível consultar os pedidos. Tente novamente antes de enviar.") }
                consultando.set(false)
                podeEnviar = !result.optBoolean("error") && !result.optBoolean("pending")
                main.post { if (!activity.isFinishing && !activity.isDestroyed) { resultadoConsulta = result; atualizarConsulta() } }
            }
        }
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialogo(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true; atualizarConsulta()
                web.evaluateJavascript("pixDados($pixJson)", null)
            }
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() { main.post { if (dialog.isShowing) dialog.dismiss() } }
            @JavascriptInterface fun copiarChavePix(chave: String) {
                val texto = chave.trim().take(777)
                if (texto.isBlank()) return
                main.post { if (!activity.isDestroyed) ChavePix.copiarTexto(activity, texto) }
            }
            @JavascriptInterface fun copiarCopiaECola(codigo: String) {
                // Copia-e-cola do Pix chega a 777 caracteres; o corte antigo de 120
                // (do tamanho da chave) truncava o código e o banco rejeitava.
                val texto = codigo.trim().take(777)
                if (texto.isBlank()) return
                main.post { if (!activity.isDestroyed) ChavePix.copiarTexto(activity, texto, "Código Pix copiado") }
            }
            @JavascriptInterface fun consultar() { if (dialog.isShowing && !worker.isShutdown) consultarStatus() }
            @JavascriptInterface fun acelerar(canal: String, nomeDigitado: String) {
                val pedido = pedidoAtual ?: return
                if (canal != "whatsapp" && canal != "telegram") return
                val nome = nomeDigitado.trim().take(100).ifBlank { pedido.optString("name").take(100) }.ifBlank { "Não informado" }
                val plano = pedido.optString("requestedPlan").ifBlank { pedido.optString("plan") }.ifBlank { "Não informado" }.take(60)
                val valor = pedido.optString("requestedAmount").ifBlank { pedido.optString("amount") }.ifBlank { "Não informado" }.take(40)
                val data = pedido.optString("lastRequestAtBR").ifBlank { "Não informado" }.take(60)
                val mensagem = "*WATS-CONNECT-API*\n\nSolicito a aceleração do meu pedido Premium.\n\nNome: $nome\nPlano: $plano\nTelefone: $phone\nValor: $valor\nPedido enviado em: $data"
                val destino = if (canal == "whatsapp") "https://wa.me/5581997573129?text=" else "https://t.me/Andredye?text="
                main.post {
                    if (dialog.isShowing && !activity.isDestroyed) {
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(destino + Uri.encode(mensagem))) ) }
                            .onFailure { DialogoWca.Builder(activity).setMessage("Não foi possível abrir o aplicativo de contato.").setPositiveButton("FECHAR", null).show() }
                    }
                }
            }
            @JavascriptInterface fun cancelarPedido() {
                val anterior = pedidoAtual ?: return
                main.post {
                    if (!dialog.isShowing || activity.isDestroyed) return@post
                    DialogoWca.Builder(activity).setTitle("Cancelar pedido Premium?")
                        .setMessage("Deseja cancelar o pedido pendente mostrado? Essa ação será enviada ao servidor.")
                        .setNegativeButton("NÃO", null).setPositiveButton("CANCELAR PEDIDO") { _, _ ->
                            if (!dialog.isShowing || worker.isShutdown || !enviando.compareAndSet(false, true)) return@setPositiveButton
                            worker.execute {
                                val result = runCatching {
                                    val atual = PremiumOnline.pedidoPendente(PremiumOnline.consultarRenovacao(activity.applicationContext, phone))
                                    check(atual != null && mesmoPedido(anterior, atual)) { "O pedido mudou. Consulte novamente." }
                                    PremiumOnline.cancelarPedido(activity.applicationContext, phone, anterior.optString("requestId"))
                                }
                                enviando.set(false)
                                main.post {
                                    if (!activity.isDestroyed && !activity.isFinishing) {
                                        val cancelado = result.getOrNull()?.optBoolean("cancelled") == true
                                        if (cancelado) pedidoAtual = null
                                        aoAtualizar(null, cancelado)
                                        if (dialog.isShowing) { web.evaluateJavascript("verificando()", null); consultarStatus() }
                                        val msg = result.getOrNull()?.optString("message")?.ifBlank { "Pedido cancelado." }
                                            ?: "Não foi possível confirmar o cancelamento. Consulte novamente antes de tentar outra vez."
                                        DialogoWca.Builder(activity).setTitle("Pedido Premium").setMessage(msg).setPositiveButton("FECHAR", null).show()
                                    }
                                }
                            }
                        }.show()
                }
            }
            @JavascriptInterface fun enviar(nome: String, index: Int, editar: Boolean) {
                val name = nome.trim()
                val anterior = pedidoAtual
                if (name.length !in 2..100 || index !in planos.indices || name.any { it.code < 32 } || (!editar && !podeEnviar) || (editar && anterior == null) || !enviando.compareAndSet(false, true)) return
                worker.execute {
                    val result = runCatching {
                        val latest = PremiumOnline.consultarRenovacao(activity.applicationContext, phone)
                        val atual = PremiumOnline.pedidoPendente(latest)
                        if (editar) check(atual != null && anterior != null && mesmoPedido(anterior, atual)) { "O pedido mudou. Consulte novamente." }
                        else check(atual == null) { "Já existe um pedido pendente para esse número." }
                        PremiumOnline.solicitar(activity.applicationContext, name, planos[index], precos[index], phone, editar, anterior?.optString("requestId").orEmpty())
                    }
                    enviando.set(false)
                    main.post {
                        if (activity.isFinishing || activity.isDestroyed) return@post
                        if (result.isSuccess) {
                            val data = result.getOrThrow()
                            val registro = JSONObject(data.toString()).put("status", "pending_activation")
                            pedidoAtual = registro
                            aoAtualizar(registro, false)
                            if (dialog.isShowing) {
                                web.evaluateJavascript("enviado()", null)
                                consultarStatus()
                            }
                            val aviso = when {
                                data.optBoolean("updated", false) -> "O pedido pendente foi atualizado com o novo plano. Aguarde a confirmação do desenvolvedor."
                                else -> data.optString("message").ifBlank { "Pedido registrado. Aguarde a confirmação do desenvolvedor." }
                            }
                            DialogoWca.Builder(activity).setTitle("Pedido Premium").setMessage(aviso).setPositiveButton("FECHAR", null).show()
                        } else if (dialog.isShowing) {
                            podeEnviar = false
                            // O motivo real vai para a tela: antes, qualquer falha (pedido
                            // mudou, rede, servidor) virava o mesmo texto generico e o
                            // usuario ficava sem saber o que fazer.
                            val motivo = result.exceptionOrNull()?.message?.take(160)
                                ?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível confirmar o envio."
                            web.evaluateJavascript("falha(${JSONObject.quote(motivo)})", null)
                            // A falha pode ter sido "ja existe pedido pendente": mostrar o
                            // pedido certo em vez de deixar o formulario em branco.
                            consultarStatus()
                        } else {
                            val motivo = result.exceptionOrNull()?.message?.take(160) ?: "Não foi possível confirmar o envio."
                            DialogoWca.Builder(activity).setTitle("Pedido Premium").setMessage(motivo).setPositiveButton("FECHAR", null).show()
                        }
                    }
                }
            }            /** 17/12: o "?" explica o destino do CPF com a verdade — ele vai ao
             *  processador de pagamento que emite o Pix e, se marcado, fica salvo
             *  apenas neste aparelho. */
            @JavascriptInterface fun infoSegurancaCpf() {
                main.post {
                    if (!activity.isFinishing && !activity.isDestroyed && dialog.isShowing) {
                        DialogoWca.Builder(activity)
                            .setTitle(IdiomaWca.t(activity, "Como protegemos seu CPF"))
                            .setMessage(IdiomaWca.t(activity, "O CPF serve apenas para gerar a cobrança Pix do pagamento, enviada ao processador de pagamento (Asaas) que emite o Pix. Quando você marca para lembrar, ele fica salvo apenas neste aparelho e não é compartilhado com terceiros nem usado para outras finalidades."))
                            .setPositiveButton("FECHAR", null).show()
                    }
                }
            }
            @JavascriptInterface fun gerarCobranca(nome: String, cpf: String, lembrar: Boolean) {
                val pedido = pedidoAtual ?: return
                // O CPF só fica no aparelho quando a caixinha fica marcada; desmarcada,
                // o que estava salvo é apagado na hora.
                runCatching {
                    val p = activity.getSharedPreferences("pagamento", Context.MODE_PRIVATE).edit()
                    p.putBoolean("lembrar_cpf", lembrar)
                    if (lembrar) p.putString("cpf", cpf.trim().take(18)) else p.remove("cpf")
                    p.apply()
                }
                val name = nome.trim().take(100)
                val plan = pedido.optString("plan").ifBlank { pedido.optString("requestedPlan") }.take(50)
                val amount = pedido.optString("amount").ifBlank { pedido.optString("requestedAmount") }.take(40)
                val requestId = pedido.optString("requestId").take(64)
                if (worker.isShutdown || !gerandoCobranca.compareAndSet(false, true)) return
                worker.execute {
                    val result = runCatching {
                        PremiumOnline.gerarCobrancaAsaas(activity.applicationContext, phone, name, cpf, plan, amount, requestId)
                    }
                    gerandoCobranca.set(false)
                    val json = result.getOrElse {
                        JSONObject().put("success", false).put("error", (it.message ?: "Não foi possível gerar a cobrança.").take(160))
                    }
                    main.post {
                        if (!activity.isFinishing && !activity.isDestroyed && dialog.isShowing) {
                            web.evaluateJavascript("cobranca($json)", null)
                        }
                    }
                }
            }
            @JavascriptInterface fun consultarCobranca(paymentId: String) {
                val id = paymentId.trim().take(64)
                if (id.isBlank() || worker.isShutdown) return
                worker.execute {
                    val result = runCatching { PremiumOnline.consultarCobrancaAsaas(id) }
                    val json = result.getOrElse {
                        JSONObject().put("success", false).put("error", (it.message ?: "").take(160))
                    }
                    main.post {
                        if (!activity.isFinishing && !activity.isDestroyed && dialog.isShowing) {
                            web.evaluateJavascript("cobrancaStatus($json)", null)
                        }
                    }
                }
            }
        }, "PremiumForm")
        val html = activity.assets.open("renovacao-premium.html").bufferedReader().use { it.readText() }.replace("__INITIAL__", encoded)
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); dialog.setCanceledOnTouchOutside(true)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener { val d = activity.resources.displayMetrics; dialog.window?.setLayout((d.widthPixels-(32*d.density).toInt()).coerceAtMost((470*d.density).toInt()), (d.heightPixels*.84f).toInt()) }
        web.loadDataWithBaseURL("https://renovacao.wca.invalid/", MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null)
        dialog.show(); consultarStatus()
        // A chave pode chegar depois de aberto (rede lenta): o HTML recebe a
        // atualização assim que o servidor responder.
        ChavePix.buscar(activity.applicationContext) { dados ->
            val j = ChavePix.json(dados)
            main.post { pixJson = j; if (!activity.isDestroyed && pageReady) web.evaluateJavascript("pixDados($j)", null) }
        }
    }
}
