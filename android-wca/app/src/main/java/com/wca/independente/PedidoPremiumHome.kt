package com.wca.independente

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.Executors

/** Resumo independente das abas; mantém último pedido se houver falha de consulta. */
class PedidoPremiumHome(
    private val activity: Activity,
    // Pedido identificado como pago/aceito ou sumido da fila: a assinatura tem
    // de ser verificada AUTOMATICAMENTE (antes so' no toque manual do menu).
    private val aoPedidoAtendido: (pago: Boolean) -> Unit = {},
    private val abrir: () -> Unit
) {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var numero = ""
    private var ultimaConsulta: JSONObject? = null
    private var generation = 0
    private var emAndamento = false
    private var fechado = false
    private var pedidoAtual: JSONObject? = null
    // Id do pedido cujo atendimento ja' disparou a verificacao automatica:
    // impede repetir a consulta quando a mesma resposta e' aplicada de novo.
    private var pedidoAtendidoVerificado: String = ""
    private val d = activity.resources.displayMetrics.density
    val view = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; visibility = View.GONE
        setPadding((14*d).toInt(), (13*d).toInt(), (14*d).toInt(), (13*d).toInt())
        background = GradientDrawable().apply { cornerRadius = 12*d; setColor(0xff1e2921.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xffa18c37.toInt()) }
    }
    private val info = TextView(activity).apply { Responsivo.tamanho(this, 12f); setTextColor(0xffd0ded2.toInt()); setLineSpacing(2*d, 1f) }
    // 16/12: o pedido se paga por Pix e nao havia lugar nenhum com a chave para
    // copiar. O cartao entra aqui porque esta' e' a tela do momento do pagamento.
    private val cartaoPix = CartaoPix(activity)
    init {
        view.addView(TextView(activity).apply { text = IdiomaWca.t(activity, "Pedido Premium pendente"); Responsivo.tamanho(this, 14f); setTextColor(0xffe9d35e.toInt()); setTypeface(null, Typeface.BOLD) })
        view.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin=(8*d).toInt() })
        val botoes = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; weightSum = 2f }
        // Sem CANCELAR aqui o usuario ficava preso: o pedido aparecia na tela principal
        // e a unica forma de desistir estava dentro do "VER PEDIDO". A Central de
        // referencia (central-wca-2.33.html) sempre teve esse botao no cartao.
        // 17/12: o caminho que o usuario quer estimular e' o PIX COPIA E COLA (o
        // automatico, que ativa sozinho). Ele vira o botao principal do cartao; a
        // chave manual (Copar chave Pix) desce para DEPOIS dos botoes.
        botoes.addView(TextView(activity).apply {
            text=IdiomaWca.t(activity, "PAGAR COM PIX COPIA E COLA"); Responsivo.tamanho(this, 12f); gravity=Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xff102a29.toInt()); setPadding(0,(11*d).toInt(),0,(11*d).toInt())
            background=GradientDrawable().apply { cornerRadius=10*d; setColor(0xffc9f56d.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xffc9f56d.toInt()) }; setOnClickListener { abrir() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (6*d).toInt() })
        botoes.addView(TextView(activity).apply {
            text=IdiomaWca.t(activity, "CANCELAR PEDIDO"); Responsivo.tamanho(this, 12f); gravity=Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xffffb4b4.toInt()); setPadding(0,(11*d).toInt(),0,(11*d).toInt())
            background=GradientDrawable().apply { cornerRadius=10*d; setColor(0xff2a1416.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xff8a3a42.toInt()) }
            setOnClickListener { confirmarCancelamento() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        view.addView(botoes, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        view.addView(cartaoPix.view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin=(10*d).toInt() })
    }
    /**
     * O cartao NAO consulta a API por conta propria.
     *
     * Antes ele chamava o servidor a cada 60 s com a tela ligada e de novo (as
     * vezes duas) na abertura do aplicativo, o que com muitos clientes
     * multiplicava requisicoes sem necessidade. Agora o servidor so e' consultado
     * no ciclo de 6 h (MonitorLicencaJob), no botao VERIFICAR PREMIUM e no fluxo
     * do VER PEDIDO. O cartao apenas reflete a ultima resposta recebida.
     */
    fun atualizar(forcar: Boolean = false) {
        if (fechado) return
        if (Looper.myLooper() != Looper.getMainLooper()) { handler.post { if (!fechado) atualizar(forcar) }; return }
        val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        if (phone != numero) { numero = phone; generation++; ultimaConsulta = null; view.visibility = View.GONE; emAndamento = false }
        if (phone.length !in 10..15) return
        if (forcar) renovarAgora { }          // VER PEDIDO / retorno da janela: consulta agora
        else ultimaConsulta?.let { ultimaConsulta = null; aplicar(it) }
    }

    /** Guarda uma resposta de consulta ja feita para o cartao exibir sem ir a rede. */
    fun recebeuPedido(data: JSONObject) {
        if (fechado) return
        // Quem chama (VERIFICAR PREMIUM) esta na thread de trabalho: a interface
        // so pode ser tocada na thread principal, senao o aplicativo fecha.
        handler.post {
            if (fechado) return@post
            // O numero pode ter mudado desde a consulta: nao mostra pedido de outro.
            // Telefone ainda vazio (arquivo de dispositivos nao pronto na reabertura)
            // NAO descarta o pedido: era isso que fazia o cartao sumir ao atualizar.
            val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
            if (phone.isNotBlank() && numero.isNotBlank() && phone != numero) return@post
            if (phone.isNotBlank()) numero = phone
            aplicar(data)
        }
    }

    fun cancelamentoConfirmado() {
        if (fechado) return
        if (Looper.myLooper() != Looper.getMainLooper()) { handler.post { cancelamentoConfirmado() }; return }
        view.visibility = View.GONE; pedidoAtual = null
        // Confirma no servidor que o pedido saiu; o cartao so volta a aparecer se
        // ainda houver algum pedido pendente.
        renovarAgora { }
    }

    /** Aplica a resposta recebida (nenhuma requisicao aqui). */
    private fun aplicar(data: JSONObject, tentativas: Int = 4) {
        // Rede de seguranca: qualquer View mexida fora da thread principal mata o
        // aplicativo ("Only the original thread that created a view hierarchy can
        // touch its views"). Se chegar de outra thread, volta pela thread principal.
        if (Looper.myLooper() != Looper.getMainLooper()) { handler.post { if (!fechado) aplicar(data, tentativas) }; return }
        val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        if (phone.length !in 10..15) {
            // Reabertura: o arquivo de dispositivos ainda nao estava pronto e o
            // cartao simplesmente nao nascia ("sumia ao atualizar o aplicativo").
            // Sem telefone valido nao ha o que consultar, mas ha o que desenhar:
            // tenta de novo ate o registro local responder.
            if (tentativas > 0) handler.postDelayed({ if (!fechado) aplicar(data, tentativas - 1) }, 900)
            return
        }
        val pending = PremiumOnline.pedidoPendente(data)
        if (pending == null) {
            // Sumiu porque foi atendida (ou cancelada). Esta mesma resposta já traz
            // status/expiracao: aplicar aqui é o que evita a tela ficar com o prazo
            // velho até o próximo ciclo de 6h. Nenhuma requisição nova é feita.
            runCatching { PremiumOnline.aplicarResposta(activity.applicationContext, data, phone) }
            val tinhaPedido = pedidoAtual != null
            pedidoAtual = null; view.visibility = View.GONE
            // Pedido que estava na tela e sumiu da fila: atualiza a assinatura
            // sozinho, sem o usuario precisar abrir o menu "VERIFICAR PREMIUM".
            if (tinhaPedido && !fechado) aoPedidoAtendido(false)
            return
        }
        if (emAndamento) return
        emAndamento = true
        val g = ++generation
        worker.execute {
            // A consulta publica nao traz os pagamentos: confirma no historico
            // (publico) se ESTE pedido ja foi pago antes de mostrar o cartao.
            // Se a conferencia falhar (rede), mostra o pedido -- nunca esconder
            // uma cobranca por erro de rede.
            val pago = runCatching { PremiumOnline.pedidoJaPago(activity.applicationContext, pending) }.getOrDefault(false)
            handler.post {
                if (fechado || activity.isDestroyed || generation != g) return@post
                emAndamento = false
                if (pago) {
                    pedidoAtual = null; view.visibility = View.GONE
                    // Pagamento confirmado no historico = pedido ACEITO. E' este
                    // passo que faltava: a assinatura se verificava sozinha em vez
                    // de os dias restantes ficarem velhos ate' o toque manual.
                    val id = pending.optString("requestId")
                    if (!fechado && id != pedidoAtendidoVerificado) {
                        pedidoAtendidoVerificado = id
                        aoPedidoAtendido(true)
                    }
                } else render(data, pending)
            }
        }
    }

    /** Consulta a API agora: botao VERIFICAR PREMIUM, VER PEDIDO e retorno da janela. */
    fun renovarAgora(mostrarErro: (String) -> Unit) {
        if (fechado || emAndamento) return
        val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        if (phone.length !in 10..15) return
        emAndamento = true; val g = ++generation
        worker.execute {
            val result = runCatching { PremiumOnline.consultarRenovacao(activity.applicationContext, phone) }
            handler.post {
                if (fechado || activity.isDestroyed || generation != g) return@post
                emAndamento = false
                result.onSuccess { aplicar(it) }
                    .onFailure { mostrarErro(it.message?.take(160) ?: "Nao foi possivel consultar o pedido Premium.") }
            }
        }
    }

    /**
     * Cancela o pedido mostrado no cartao, direto da tela principal.
     *
     * Mesmo fluxo da Central de referencia e do "VER PEDIDO": confirma, envia ao
     * servidor e so esconde o cartao quando o servidor confirma. Antes, o cartao
     * era apenas informativo -- nao havia como cancelar sem abrir outra janela.
     */
    private fun confirmarCancelamento() {
        val atual = pedidoAtual ?: return
        if (fechado || emAndamento) return
        DialogoWca.Builder(activity).setTitle("Cancelar pedido Premium?")
            .setMessage("O pedido pendente será removido do servidor. Nenhuma cobrança será feita.")
            .setNegativeButton("NÃO", null)
            .setPositiveButton("CANCELAR PEDIDO") { _, _ -> cancelar(atual) }
            .show()
    }

    private fun cancelar(pedido: JSONObject) {
        val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        if (phone.length !in 10..15) return
        emAndamento = true
        worker.execute {
            // Reconfere antes de cancelar: o pedido pode ter sido atendido ou trocado
            // enquanto a janela estava aberta (mesma checagem do VER PEDIDO).
            val result = runCatching {
                val fresco = PremiumOnline.consultarRenovacao(activity.applicationContext, phone)
                val agora = PremiumOnline.pedidoPendente(fresco)
                check(agora != null && agora.optString("requestId") == pedido.optString("requestId")) { "O pedido mudou. Consulte novamente." }
                PremiumOnline.cancelarPedido(activity.applicationContext, phone, pedido.optString("requestId"))
            }
            handler.post {
                emAndamento = false
                if (fechado || activity.isDestroyed) return@post
                val data = result.getOrNull()
                val ok = data?.optBoolean("cancelled") == true
                if (ok) { pedidoAtual = null; view.visibility = View.GONE }
                // O servidor e' a fonte da verdade: recarrega em seguida.
                atualizar(true)
                val msg = when {
                    ok -> data?.optString("message")?.ifBlank { "Pedido cancelado." } ?: "Pedido cancelado."
                    result.isFailure -> result.exceptionOrNull()?.message?.take(160) ?: "Nao foi possivel cancelar o pedido."
                    else -> data?.optString("message")?.ifBlank { "Nao foi possivel cancelar o pedido." } ?: "Nao foi possivel cancelar."
                }
                DialogoWca.Builder(activity).setTitle("Pedido Premium").setMessage(msg).setPositiveButton("FECHAR", null).show()
            }
        }
    }

    private fun render(data: JSONObject, p: JSONObject) {
        pedidoAtual = p
        val plan=p.optString("requestedPlan").ifBlank { p.optString("plan") }.ifBlank { "plano não informado" }.take(60)
        val amount=p.optString("requestedAmount").ifBlank { p.optString("amount") }.take(40)
        val date=p.optString("lastRequestAtBR").ifBlank { "data não informada" }.take(60)
        val count=data.optJSONArray("pendingRequests")?.length() ?: 0
        info.text=(if(count>1) "$count pedidos pendentes. Exibindo o mais recente.\n" else "")+"Plano: $plan"+(if(amount.isNotBlank()) " · Valor: $amount" else "")+"\nEnviado em: $date"
        cartaoPix.carregar()
        view.visibility=View.VISIBLE
    }
    fun encerrar() { fechado=true; generation++; worker.shutdown() }
}
