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
        view.addView(TextView(activity).apply {
            text=IdiomaWca.t(activity, "VER PEDIDO"); textSize=12f; gravity=Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xffc9f56d.toInt()); setPadding(0,(11*d).toInt(),0,(11*d).toInt())
            background=GradientDrawable().apply { cornerRadius=10*d; setColor(0xff102a29.toInt()); setStroke((1*d).toInt().coerceAtLeast(1),0xff4c7455.toInt()) }; setOnClickListener { abrir() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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
    private fun render(data: JSONObject, p: JSONObject) {
        val plan=p.optString("requestedPlan").ifBlank { p.optString("plan") }.ifBlank { "plano não informado" }.take(60)
        val amount=p.optString("requestedAmount").ifBlank { p.optString("amount") }.take(40)
        val date=p.optString("lastRequestAtBR").ifBlank { "data não informada" }.take(60)
        val count=data.optJSONArray("pendingRequests")?.length() ?: 0
        info.text=(if(count>1) "$count pedidos pendentes. Exibindo o mais recente.\n" else "")+"Plano: $plan"+(if(amount.isNotBlank()) " · Valor: $amount" else "")+"\nEnviado em: $date\nAguarde o retorno do desenvolvedor."
        view.visibility=View.VISIBLE
    }
    fun encerrar() { fechado=true; generation++; worker.shutdown() }
}
