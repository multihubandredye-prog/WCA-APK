package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Aviso público da Central, armazenado apenas no espaço privado deste aplicativo. */
class Avisos(private val activity: Activity, private val overlay: FrameLayout, private val visibilidade: (Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val cache = AtomicFile(File(activity.filesDir, "wca-aviso.json"))
    private val intervalo = 600_000L
    private val limite = 128 * 1024
    private var banner: CartaoAnimado? = null
    private var atual: Estado? = null // Apenas na thread principal.
    private var aberto: Dialog? = null
    private var iniciado = false
    private var consultando = false
    private var encerrado = false
    private val fontes = listOf(
        "https://api.github.com/repos/multihubandredye-prog/WCA-APK/contents/resources/avisos.txt?ref=main",
        "https://raw.githubusercontent.com/multihubandredye-prog/WCA-APK/main/resources/avisos.txt"
    )
    private data class Estado(val texto: String, val id: String, val dispensado: Boolean, val atualizadoEm: Long, val tentativaEm: Long)
    private fun identificar(bruto: String): String = if (bruto.trim().isEmpty()) "" else
        MessageDigest.getInstance("SHA-256").digest(bruto.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private fun ler(): Estado? = runCatching {
        check(cache.baseFile.length() <= limite * 8L)
        val b = cache.readFully(); check(b.size <= limite * 8)
        val d = JSONObject(b.toString(Charsets.UTF_8))
        Estado(d.getString("texto"), d.getString("id"), d.optBoolean("dispensado", false), d.optLong("atualizadoEm"), d.optLong("tentativaEm"))
    }.getOrNull()
    private fun salvar(s: Estado) {
        val json = JSONObject().put("texto", s.texto).put("id", s.id).put("dispensado", s.dispensado)
            .put("atualizadoEm", s.atualizadoEm).put("tentativaEm", s.tentativaEm).toString()
        val out = cache.startWrite()
        try { out.write(json.toByteArray(Charsets.UTF_8)); cache.finishWrite(out) }
        catch (e: Exception) { cache.failWrite(out); throw e }
    }
    private fun lerBytes(c: HttpURLConnection): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        c.inputStream.use { input ->
            val buf = ByteArray(4096)
            while (true) { val n = input.read(buf); if (n < 0) break; check(out.size() + n <= limite * 2); out.write(buf, 0, n) }
        }
        return out.toByteArray()
    }
    private fun textoUtf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    private fun buscar(): String? {
        for ((index, url) in fontes.withIndex()) {
            val texto = runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 10_000; c.readTimeout = 15_000; c.instanceFollowRedirects = false
                    c.setRequestProperty("User-Agent", "WCA-Panel")
                    c.setRequestProperty("Accept", if (index == 0) "application/vnd.github+json" else "text/plain")
                    check(c.responseCode in 200..299)
                    val body = textoUtf8(lerBytes(c))
                    val bytes = if (index == 0) {
                        val obj = JSONObject(body); check(obj.optString("encoding") == "base64")
                        Base64.decode(obj.getString("content"), Base64.DEFAULT)
                    } else body.toByteArray(Charsets.UTF_8)
                    check(bytes.size <= limite)
                    textoUtf8(bytes)
                } finally { c.disconnect() }
            }.getOrNull()
            if (texto != null) return texto
        }
        return null
    }
    private val ciclo = object : Runnable { override fun run() { carregar() } }
    fun iniciar() { if (encerrado) return; iniciado = true; main.removeCallbacks(ciclo); carregar() }
    fun pausar() { iniciado = false; main.removeCallbacks(ciclo) }
    fun encerrar() {
        encerrado = true; pausar(); aberto?.dismiss(); aberto = null
        banner?.let { overlay.removeView(it) }; banner = null
        worker.shutdown()
    }
    private fun carregar() {
        if (!iniciado || encerrado || consultando) return
        consultando = true
        worker.execute {
            val anterior = ler()
            val agora = System.currentTimeMillis()
            val ultima = maxOf(anterior?.atualizadoEm ?: 0L, anterior?.tentativaEm ?: 0L)
            main.post { if (!encerrado && iniciado && anterior != null) render(anterior) }
            val devido = ultima <= 0L || ultima > agora || agora - ultima >= intervalo
            var final = anterior
            if (devido) {
                val bruto = buscar()
                val atualizado = if (bruto != null) {
                    val id = identificar(bruto)
                    Estado(bruto.trim(), id, anterior?.id == id && anterior.dispensado, System.currentTimeMillis(), 0)
                } else (anterior ?: Estado("", "", false, 0, 0)).copy(tentativaEm = System.currentTimeMillis())
                final = atualizado
                runCatching { salvar(atualizado) }
            }
            val resultado = final
            main.post {
                consultando = false
                if (encerrado) return@post
                if (iniciado && resultado != null) render(resultado)
                if (iniciado) {
                    val ultimaFinal = maxOf(resultado?.atualizadoEm ?: 0L, resultado?.tentativaEm ?: 0L)
                    val restante = if (ultimaFinal > 0 && ultimaFinal <= System.currentTimeMillis()) intervalo - (System.currentTimeMillis() - ultimaFinal) else intervalo
                    main.removeCallbacks(ciclo); main.postDelayed(ciclo, restante.coerceIn(1000L, intervalo))
                }
            }
        }
    }
    private fun render(estado: Estado) {
        atual = estado
        val mostrar = estado.texto.isNotBlank() && !estado.dispensado
        if (!mostrar) {
            if (banner != null) { overlay.removeView(banner); banner = null; visibilidade(false) }
            return
        }
        val d = activity.resources.displayMetrics.density
        if (banner == null) {
            val card = CartaoAnimado(activity).apply {
                setPadding((13*d).toInt(), (10*d).toInt(), (13*d).toInt(), (10*d).toInt())
                isClickable = true; isFocusable = true; contentDescription = "Abrir aviso importante"
                setOnClickListener { atual?.let { abrir(it) } }
            }
            // O aviso vive no ponto MAIS BAIXO da tela: acima da assinatura (15dp + a
            // altura do texto) e da barra de navegação. Antes ficava a 52dp e cobria o
            // título das permissões — o conteúdo embaixo dele não podia ser lido.
            val alturaAssinatura = (15 * d).toInt() + (26 * d).toInt()
            val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
            params.setMargins((16*d).toInt(), 0, (16*d).toInt(), alturaAssinatura)
            overlay.addView(card, params); banner = card; visibilidade(true)
        }
        val card = banner ?: return
        card.removeAllViews()
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val icon = TextView(activity).apply {
            text = "!"; Responsivo.tamanho(this, 25f); gravity = Gravity.CENTER; setTypeface(null, Typeface.BOLD); setTextColor(0xff78d6eb.toInt())
            background = GradientDrawable().apply { cornerRadius = 10*d; setColor(0xff173340.toInt()) }
        }
        row.addView(icon, LinearLayout.LayoutParams((40*d).toInt(), (40*d).toInt()).apply { marginEnd = (10*d).toInt() })
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(activity).apply { text = IdiomaWca.t(activity, "Aviso importante"); Responsivo.tamanho(this, 13f); setTypeface(null, Typeface.BOLD); setTextColor(0xffe9f7fb.toInt()) })
        col.addView(TextView(activity).apply { text = estado.texto; Responsivo.tamanho(this, 12f); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(0xffaebfcc.toInt()) })
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(activity).apply { text = IdiomaWca.t(activity, "Expandir"); Responsivo.tamanho(this, 11f); setTypeface(null, Typeface.BOLD); setTextColor(0xff8ddbea.toInt()); setPadding((8*d).toInt(), 0, 0, 0) })
        card.addView(row)
    }
    private fun abrir(estado: Estado) {
        if (aberto?.isShowing == true || activity.isFinishing || activity.isDestroyed) return
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) { override fun aoFechar() { web.removeJavascriptInterface("AvisoBridge"); web.destroy(); if (aberto === this) aberto = null } }
        aberto = dialog
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialogo(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun fechar() { main.post { if (dialog.isShowing) dialog.dismiss() } }
            @JavascriptInterface fun dispensar() {
                worker.execute {
                    val salvo = runCatching {
                        val novo = ler() ?: error("Aviso indisponível.")
                        check(novo.id == estado.id && novo.id.isNotBlank()) { "O aviso foi atualizado. Abra o novo aviso." }
                        val alterado = novo.copy(dispensado = true); salvar(alterado); alterado
                    }
                    main.post {
                        if (encerrado) return@post
                        salvo.onSuccess { if (atual?.id == it.id) render(it); if (dialog.isShowing) dialog.dismiss() }
                            .onFailure { if (dialog.isShowing) web.evaluateJavascript("falhaAoSalvar()", null) }
                    }
                }
            }
        }, "AvisoBridge")
        val encoded = Base64.encodeToString(estado.texto.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val html = """<!doctype html><html lang="pt-br"><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
body{font-size:2.222222rem}
        *{box-sizing:border-box}html,body{height:100%;margin:0;background:transparent;color:#e8f3ef;font-family:system-ui,sans-serif}body{display:flex;align-items:center;justify-content:center;padding:0.694444rem}.frame{width:100%;padding:0.277778rem;border-radius:3.194444rem;background:linear-gradient(120deg,#10a3c8,#b5fb2a,#10a3c8);background-size:220% 220%;animation:orbit 5s linear infinite}@keyframes orbit{to{background-position:220% 220%}}main{background:#0a1822;border-radius:2.916667rem;padding:2.777778rem;display:flex;flex-direction:column;max-height:78vh;box-shadow:0 0 2.777778rem #78bd5444}.icon{text-align:center;color:#ffca58;font-size:3.888889rem}.icon svg{width:1em;height:1em;stroke:currentColor;fill:none;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round;vertical-align:-.12em}h2{text-align:center;color:#b5fb2a;font-size:2.5rem;margin:0.555556rem 0 1.944444rem}.text{white-space:pre-wrap;overflow-wrap:anywhere;overflow-y:auto;line-height:1.5;font-size:1.944444rem;color:#e3f0ee;flex:1;min-height:0}label{display:flex;align-items:center;gap:1.388889rem;color:#d1e1de;font-size:1.805556rem;padding:2.083333rem 0}input{width:2.777778rem;height:2.777778rem;accent-color:#b5fb2a}.err{color:#ffb6c0;font-size:1.666667rem;min-height:1em}button{width:100%;border:0.138889rem solid #315b56;border-radius:1.527778rem;padding:1.805556rem;background:#123941;color:#b5fb2a;font-weight:700}

html{font-size:clamp(5.2px,1.5vw,6.6px)!important}
</style></head><body><div class="frame"><main><div class="icon"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="m10.29 3.86-8.2 14.14A2 2 0 0 0 3.82 21h16.36a2 2 0 0 0 1.73-3l-8.2-14.14a2 2 0 0 0-3.42 0z"/><path d="M12 9v4M12 17h.01"/></svg></div><h2>${IdiomaWca.t(activity, "AVISO IMPORTANTE")}</h2><div class="text" id="texto"></div><label><input id="dispensar" type="checkbox">${IdiomaWca.t(activity, "Não exibir este aviso novamente")}</label><div class="err" id="erro" role="status"></div><button onclick="AvisoBridge.fechar()">${IdiomaWca.t(activity, "FECHAR")}</button></main></div><script>
        document.getElementById('texto').textContent=new TextDecoder().decode(Uint8Array.from(atob('$encoded'),x=>x.charCodeAt(0)));const check=document.getElementById('dispensar');check.addEventListener('change',()=>{if(check.checked){check.disabled=true;AvisoBridge.dispensar()}});function falhaAoSalvar(){check.checked=false;check.disabled=false;document.getElementById('erro').textContent=${org.json.JSONObject.quote(IdiomaWca.t(activity, "Não foi possível salvar sua escolha ou o aviso foi atualizado. Tente novamente."))}}document.body.addEventListener('click',e=>{if(!e.target.closest('.frame'))AvisoBridge.fechar()});
        </script></body></html>"""
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); dialog.setCanceledOnTouchOutside(true)
        dialog.setOnShowListener { val dm = activity.resources.displayMetrics; dialog.window?.setLayout((dm.widthPixels - (32*dm.density).toInt()).coerceAtMost((480*dm.density).toInt()), (dm.heightPixels*.84f).toInt()) }
        web.loadDataWithBaseURL("https://avisos.wca.invalid/", MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null); dialog.show()
    }
}
