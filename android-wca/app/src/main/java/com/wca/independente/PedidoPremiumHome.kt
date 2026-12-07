package com.wca.independente

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.Executors

/** Resumo independente das abas; mantém último pedido se houver falha de consulta. */
class PedidoPremiumHome(private val activity: Activity, private val abrir: () -> Unit) {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var numero = ""
    private var lastCheck = 0L
    private var generation = 0
    private var emAndamento = false
    private var atualizarAoTerminar = false
    private var fechado = false
    private var pedidoAtual: JSONObject? = null
    private val d = activity.resources.displayMetrics.density
    val view = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; visibility = View.GONE
        setPadding((14*d).toInt(), (13*d).toInt(), (14*d).toInt(), (13*d).toInt())
        background = GradientDrawable().apply { cornerRadius = 12*d; setColor(0xff1e2921.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xffa18c37.toInt()) }
    }
    private val info = TextView(activity).apply { textSize = 12f; setTextColor(0xffd0ded2.toInt()); setLineSpacing(2*d, 1f) }
    init {
        view.addView(TextView(activity).apply { text = IdiomaWca.t(activity, "Pedido Premium pendente"); textSize = 14f; setTextColor(0xffe9d35e.toInt()); setTypeface(null, Typeface.BOLD) })
        view.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin=(8*d).toInt(); bottomMargin=(10*d).toInt() })
        val botoes = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; weightSum = 2f }
        // Sem CANCELAR aqui o usuario ficava preso: o pedido aparecia na tela principal
        // e a unica forma de desistir estava dentro do "VER PEDIDO". A Central de
        // referencia (central-wca-2.33.html) sempre teve esse botao no cartao.
        botoes.addView(TextView(activity).apply {
            text=IdiomaWca.t(activity, "VER PEDIDO"); textSize=12f; gravity=Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xffc9f56d.toInt()); setPadding(0,(11*d).toInt(),0,(11*d).toInt())
            background=GradientDrawable().apply { cornerRadius=10*d; setColor(0xff102a29.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xff4c7455.toInt()) }; setOnClickListener { abrir() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (6*d).toInt() })
        botoes.addView(TextView(activity).apply {
            text=IdiomaWca.t(activity, "CANCELAR PEDIDO"); textSize=12f; gravity=Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xffffb4b4.toInt()); setPadding(0,(11*d).toInt(),0,(11*d).toInt())
            background=GradientDrawable().apply { cornerRadius=10*d; setColor(0xff2a1416.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xff8a3a42.toInt()) }
            setOnClickListener { confirmarCancelamento() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        view.addView(botoes, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    fun atualizar(forcar: Boolean = false) {
        if (fechado) return
        val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
        if (phone != numero) { numero=phone; generation++; lastCheck=0; view.visibility=View.GONE; emAndamento=false }
        if (phone.length !in 10..15) return
        if (emAndamento) { if (forcar) atualizarAoTerminar = true; return }
        val now=SystemClock.elapsedRealtime()
        if (!forcar && lastCheck != 0L && now-lastCheck < 60_000L) return
        lastCheck=now; emAndamento=true; val g=++generation
        worker.execute {
            val result=runCatching { PremiumOnline.consultarRenovacao(activity.applicationContext, phone) }
            handler.post {
                if (fechado || activity.isDestroyed || generation != g) return@post
                emAndamento=false
                if (phone != RegistroDispositivos.telefonePrincipal(activity.applicationContext)) { atualizar(true); return@post }
                if (atualizarAoTerminar) { atualizarAoTerminar = false; atualizar(true); return@post }
                result.onSuccess { data ->
                    val pending=PremiumOnline.pedidoPendente(data)
                    val inconclusivo=data.optString("status").equals("teste",true) && !data.has("registered")
                    if (pending == null) pedidoAtual = null
                    if (pending != null) {
                        // A consulta pública não traz os pagamentos: confirma no
                        // histórico (público) se ESTE pedido já foi pago antes de
                        // mostrar o cartão. Se a conferência falhar (rede), mostra
                        // o pedido — nunca esconder uma cobrança por erro de rede.
                        val pago=runCatching { PremiumOnline.pedidoJaPago(activity.applicationContext, pending) }.getOrDefault(false)
                        if (pago) view.visibility=View.GONE else render(data, pending)
                    }
                    else if (!inconclusivo) view.visibility=View.GONE
                }
            }
        }
    }
    fun recebeuPedido(data: JSONObject) {
        if (fechado) return
        if (RegistroDispositivos.telefonePrincipal(activity.applicationContext) != numero) { atualizar(true); return }
        val pending = PremiumOnline.pedidoPendente(data)
        if (pending != null) render(data, pending)
        atualizar(true)
    }
    fun cancelamentoConfirmado() { if (!fechado) { view.visibility=View.GONE; atualizar(true) } }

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
            .setMessage("O pedido pendente sera removido do servidor. Nenhuma cobranca sera feita.")
            .setNegativeButton("NAO", null)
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
        info.text=(if(count>1) "$count pedidos pendentes. Exibindo o mais recente.\n" else "")+"Plano: $plan"+(if(amount.isNotBlank()) " · Valor: $amount" else "")+"\nEnviado em: $date\nAguarde o retorno do desenvolvedor."
        view.visibility=View.VISIBLE
    }
    fun encerrar() { fechado=true; generation++; worker.shutdown() }
}
