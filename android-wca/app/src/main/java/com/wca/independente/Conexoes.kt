package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import android.content.Intent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import android.net.Uri
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.ExecutorService

/** Ações de pareamento só ocorrem após escolha explícita do usuário. */
class Conexoes(private val activity: Activity, parent: LinearLayout, private val worker: ExecutorService, private val avatarWorker: ExecutorService, private val aoAtualizar: (org.json.JSONArray) -> Unit, private val aoConectar: () -> Unit) {
    private val density = activity.resources.displayMetrics.density
    private val panel = LayoutEspacado(activity).apply { orientation = LinearLayout.VERTICAL; parent.addView(this) }
    private val list = LayoutEspacado(activity).apply { orientation = LinearLayout.VERTICAL }
    private val status = text("", 14f).apply { visibility = View.GONE }
    // 21/12 noite: sem os arquivos locais (API ainda nao instalada) nao ha' o que
    // consultar -- nenhum texto de "aguardando/consultando" e' mostrado.
    private val listaStatus = text(IdiomaWca.t(activity, "Aguardando consulta à API."), 14f)
        .apply { visibility = if (VereditoInicio.pronto == true) View.VISIBLE else View.GONE }
    private val title = text("Gerenciar Dispositivos", 16f, 0xff1aa3c2.toInt())
    private fun dp(v: Int) = (v * density).toInt()
    private fun surface(color: Int, stroke: Int, radius: Int = 12) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1).coerceAtLeast(1), stroke)
    }
    private fun iconeLixeira(tamanho: Int): android.graphics.drawable.Drawable =
        activity.getDrawable(R.drawable.ic_lixeira_wca)!!.mutate().apply { setBounds(0, 0, dp(tamanho), dp(tamanho)) }
    private var busy = false
    private var atualizacaoPendente = false
    private var currentDevices: List<JSONObject> = emptyList()
    private val monitor = android.os.Handler(android.os.Looper.getMainLooper())
    private var pairingGeneration = 0
    // Telefone usado no pareamento por código; permite renovar o código sozinho
    // quando o contador de 30 s termina (mesma ideia do QR Code).
    private var telefonePareamento = ""
    fun encerrar() { pairingGeneration++; monitor.removeCallbacksAndMessages(null) }
    fun ocupado(): Boolean = busy
    fun exibirIndisponivel(motivo: String?) {
        list.removeAllViews(); currentDevices = emptyList()
        listaStatus.visibility = if (VereditoInicio.pronto == true) View.VISIBLE else View.GONE
        listaStatus.text = motivo ?: IdiomaWca.t(activity, "API indisponível. As conexões serão atualizadas quando voltar a ficar online.")
    }
    init {
        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(activity).apply {
            text = IdiomaWca.t(activity, "Remover todos"); Responsivo.tamanho(this, 12f); setCompoundDrawables(iconeLixeira(15), null, null, null); compoundDrawablePadding = dp(5); contentDescription = IdiomaWca.t(activity, "Remover todos os dispositivos"); setTextColor(0xffe85876.toInt()); setPadding(dp(10), dp(8), dp(10), dp(8))
            background = surface(0xff20121d.toInt(), 0xff592639.toInt()); setOnClickListener { confirmarRemocao(null) }
        })
        panel.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14); bottomMargin = dp(12) })
        panel.addView(status); panel.addView(listaStatus); panel.addView(list)
        panel.addView(TextView(activity).apply {
            text = IdiomaWca.t(activity, "+  CRIAR DISPOSITIVO"); gravity = android.view.Gravity.CENTER; Responsivo.tamanho(this, 15f); letterSpacing = .08f
            setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(0xff1aa3c2.toInt()); setPadding(dp(12),dp(16),dp(12),dp(16))
            background = surface(0xff071d28.toInt(), 0xff163c4b.toInt()); setOnClickListener { confirmarCriacao() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18); bottomMargin = dp(6) })
    }
    private fun ui(block: () -> Unit) = activity.runOnUiThread { if (!activity.isFinishing && !activity.isDestroyed) block() }
    private fun text(value: String, size: Float, color: Int = 0xffd3eeee.toInt()) = TextView(activity).apply {
        this.text = value; textSize = size; setTextColor(color)
        setPadding(0, dp(8), 0, dp(8))
    }
    private fun job(refreshAfter: Boolean = false, operation: () -> Unit) {
        if (busy) return
        busy = true
        worker.execute {
            try { operation() } catch (e: Exception) { ui { status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Não foi possível concluir:") + " " + (e.message ?: IdiomaWca.t(activity, "erro")) } }
            finally { ui {
                busy = false
                if (refreshAfter || atualizacaoPendente) { atualizacaoPendente = false; atualizar(false) }
            } }
        }
    }
    fun atualizar(silencioso: Boolean = false) {
        if (busy) { atualizacaoPendente = true; return }
        if (!silencioso && VereditoInicio.pronto == true) { listaStatus.visibility = View.VISIBLE; listaStatus.text = IdiomaWca.t(activity, "Consultando conexões…") }
        job {
          try {
            val json = ApiLocal.requisicao(activity.applicationContext, "GET", "/devices")
            val devices = ApiLocal.listaDispositivos(json)
            val data = (0 until devices.length()).map { devices.getJSONObject(it) }
            val saved = runCatching { RegistroDispositivos.sincronizar(activity.applicationContext, devices) }.isSuccess
            ui {
                list.removeAllViews()
                currentDevices = data.map { JSONObject(it.toString()) }
                aoAtualizar(devices)
                listaStatus.text = if (!saved) "Não foi possível atualizar o arquivo local de conexões; os dados anteriores foram preservados." else if (data.isEmpty()) "Nenhuma conexão cadastrada nesta API." else ""
                listaStatus.visibility = if (VereditoInicio.pronto != true || listaStatus.text.isBlank()) View.GONE else View.VISIBLE
                val telefonePrincipal = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
                data.forEach { device ->
                    val id = device.optString("id")
                    if (id.isBlank()) return@forEach
                    val jid = device.optString("jid").takeUnless { it == "null" }.orEmpty()
                    val state = device.optString("state", "desconhecido")
                    val shownName = device.optString("display_name").takeUnless { it.isBlank() || it == "null" } ?: jid.substringBefore('@').ifBlank { IdiomaWca.t(activity, "Dispositivo") }
                    val label = when {
                        jid.isNotBlank() && state.equals("logged_in", true) -> "CONECTADO"
                        state.equals("connected", true) || state.equals("connecting", true) -> "CONECTANDO"
                        state.equals("disconnected", true) -> "DESCONECTADO"
                        else -> "NÃO VERIFICADO"
                    }
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(10), dp(10)); background = surface(0xff030e13.toInt(), if (label == "CONECTADO") 0xff8bc51a.toInt() else 0xff244450.toInt(), 16)
                    }
                    val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                    val nameRow = LinhaComSelo(activity)
                    nameRow.addView(text(shownName, 16f).apply {
                        setTypeface(null, android.graphics.Typeface.BOLD); setPadding(0,0,dp(8),0)
                        maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    // LED de estado monocromático.
                    nameRow.addView(TextView(activity).apply {
                        text = if (label == "CONECTADO") "● " + IdiomaWca.t(activity, "ONLINE") else IdiomaWca.t(activity, label); Responsivo.tamanho(this, 10f); setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(if (label == "CONECTADO") 0xffb5fb2a.toInt() else 0xffb3c1c8.toInt()); setPadding(dp(7),dp(3),dp(7),dp(3))
                        background = surface(0xff172813.toInt(), 0xff31451f.toInt())
                    })
                    content.addView(nameRow)
                    val numero = jid.substringBefore('@').substringBefore(':').filter(Char::isDigit)
                    if (numero.isNotBlank()) {
                        val numberRow = LinhaComSelo(activity).apply { setPadding(0,dp(3),0,0) }
                        numberRow.addView(text(numero, 13f, 0xff708796.toInt()).apply { setPadding(0,0,dp(6),0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                        // Sem identidade principal confirmada não inventamos um papel.
                        if (telefonePrincipal.isNotBlank()) {
                            val principal = numero == telefonePrincipal
                            numberRow.addView(TextView(activity).apply {
                                text = IdiomaWca.t(activity, if (principal) "PRIMÁRIO" else "AUXILIAR"); Responsivo.tamanho(this, 9f); letterSpacing = .04f
                                setTypeface(null, android.graphics.Typeface.BOLD)
                                setTextColor(if (principal) 0xffffd949.toInt() else 0xff73cfe5.toInt())
                                setPadding(dp(7),dp(3),dp(7),dp(3))
                                background = surface(if (principal) 0xff302918.toInt() else 0xff122b33.toInt(), if (principal) 0xff695c22.toInt() else 0xff285366.toInt())
                                contentDescription = if (principal) "Conexão primária" else "Conexão auxiliar"
                            })
                        }
                        content.addView(numberRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    }
                    row.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(TextView(activity).apply {
                        text = ""; gravity = android.view.Gravity.CENTER; contentDescription = IdiomaWca.t(activity, "Remover dispositivo"); setCompoundDrawables(null, null, null, null); background = surface(0xff20121d.toInt(),0xff592639.toInt()); setCompoundDrawables(iconeLixeira(22), null, null, null)
                        setTextColor(0xffed4a71.toInt()); setPadding(dp(10),dp(7),dp(10),dp(7)); background = surface(0xff20121d.toInt(),0xff592639.toInt())
                        setOnClickListener { confirmarRemocao(id) }
                    })
                    list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
                    // Não iniciamos novo pareamento de um dispositivo com sessão existente.
                    // Enquanto o pareamento não termina (sem sessão: disconnected,
                    // connecting, connected, starting ou sem estado), os botões continuam
                    // à mão: fechar a janela do QR/código não pode deixar o usuário sem
                    // como voltar. O rótulo CONECTANDO cobre "connecting" E "connected".
                    if (jid.isBlank() && (state.lowercase() == "disconnected" || state.lowercase() == "connecting" || state.lowercase() == "connected" || state.lowercase() == "starting" || state.lowercase().isEmpty())) {
                        list.addView(Button(activity).apply { text = IdiomaWca.t(activity, "CONECTAR POR CÓDIGO"); setOnClickListener { pedirTelefone(id) } })
                        list.addView(Button(activity).apply { text = IdiomaWca.t(activity, "CONECTAR POR QR CODE"); setOnClickListener { pedirQr(id) } })
                    }
                }
            }
          } catch (e: Exception) {
            ui { listaStatus.visibility = if (VereditoInicio.pronto == true) View.VISIBLE else View.GONE; listaStatus.text = IdiomaWca.t(activity, "Não foi possível atualizar as conexões:") + " " + (e.message ?: IdiomaWca.t(activity, "erro")) + ". " + IdiomaWca.t(activity, "Tente novamente.") }
          }
        }
    }
    fun carregarAvatar(id: String, jid: String, view: ImageView, force: Boolean = false, done: ((Boolean) -> Unit)? = null) {
        val expectedTag = view.tag
        avatarWorker.execute {
            var success = false
            try {
                val phone = jid.substringBefore('@').substringBefore(':').filter(Char::isDigit)
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest((id + "|" + jid).toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
                val cache = java.io.File(activity.cacheDir, "avatar-$digest.img")
                val prefs = activity.getSharedPreferences("avatar_cache", Activity.MODE_PRIVATE)
                val checked = prefs.getLong("checked-$digest", 0L)
                val stored = AvatarCache.ler(activity.applicationContext, phone)
                val existing = stored ?: if (cache.isFile && cache.length() in 1..2_000_000) BitmapFactory.decodeFile(cache.absolutePath) else null
                if (stored == null && existing != null) runCatching { AvatarCache.salvar(activity.applicationContext, phone, cache.readBytes()) }
                if (existing != null) ui { if (view.isAttachedToWindow && view.tag == expectedTag) view.setImageBitmap(existing) }
                // O arquivo é mostrado imediatamente. Só revalidamos após um dia;
                // o link temporário, sozinho, não é suficiente para cache confiável.
                if (!force && existing != null && checked > 0 && System.currentTimeMillis() - checked in 0 until 86_400_000L) { success = true; return@execute }
                val attempted = prefs.getLong("attempt-$digest", 0L)
                if (!force && attempted > 0 && System.currentTimeMillis() - attempted in 0 until 3_600_000L) { success = existing != null; return@execute }
                prefs.edit().putLong("attempt-$digest", System.currentTimeMillis()).apply()
                val path = "/user/avatar?phone=${Uri.encode(jid)}&is_preview=false&is_community=false"
                val url = ApiLocal.requisicao(activity.applicationContext, "GET", path, id).optJSONObject("results")?.optString("url").orEmpty()
                val uri = Uri.parse(url)
                val host = uri.host?.lowercase().orEmpty()
                check(uri.scheme == "https" && (host.endsWith(".whatsapp.net") || host.endsWith(".fbcdn.net")))
                if (existing != null && prefs.getString("url-$digest", "") == url) {
                    prefs.edit().putLong("checked-$digest", System.currentTimeMillis()).apply(); success = true; return@execute
                }
                val connection = URL(url).openConnection() as HttpsURLConnection
                connection.instanceFollowRedirects = false; connection.connectTimeout = 5000; connection.readTimeout = 5000
                val bytes = try {
                    check(connection.responseCode == 200 && connection.contentLengthLong <= 2_000_000)
                    connection.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                        while (true) { val n = input.read(buffer); if (n < 0) break; check(out.size() + n <= 2_000_000); out.write(buffer, 0, n) }
                        out.toByteArray()
                    }
                } finally { connection.disconnect() }
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                check(options.outWidth in 1..4096 && options.outHeight in 1..4096)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@execute
                AvatarCache.salvar(activity.applicationContext, phone, bytes)
                val atomic = android.util.AtomicFile(cache)
                val stream = atomic.startWrite()
                try { stream.write(bytes); atomic.finishWrite(stream) } catch (e: Exception) { atomic.failWrite(stream); throw e }
                prefs.edit().putString("url-$digest", url).putLong("checked-$digest", System.currentTimeMillis()).apply()
                ui { if (view.isAttachedToWindow && view.tag == expectedTag) view.setImageBitmap(bitmap) }
                success = true
            } catch (_: Exception) { /* Cache anterior permanece disponível se a rede falhar. */ }
            finally { if (done != null) ui { done(success) } }
        }
    }
    fun iniciarPrimeiraConexao(phone: String, nome: String, podeIniciar: () -> Boolean, progresso: (String) -> Unit) {
        if (busy || phone.length !in 12..13 || !podeIniciar()) return
        progresso("Verificando conexões existentes…")
        job(refreshAfter = true) {
            try {
                check(podeIniciar()) { "As permissões ou o estado da API mudaram." }
                check(!RegistroDispositivos.temRegistros(activity.applicationContext)) { "Já existe uma conexão salva. Use a aba Conexões." }
                val prior = ApiLocal.requisicao(activity.applicationContext, "GET", "/devices")
                val arr = ApiLocal.listaDispositivos(prior)
                check(arr.length() == 0) { "Já existe um dispositivo. Use a aba Conexões." }
                check(podeIniciar()) { "As permissões ou o estado da API mudaram." }
                ApiLocal.configurarNomePrimeiraSessao(activity.applicationContext, nome) { etapa -> ui { progresso(etapa) } }
                check(podeIniciar()) { "As permissões ou o estado da API mudaram." }
                check(!RegistroDispositivos.temRegistros(activity.applicationContext)) { "Já existe uma conexão salva. Use a aba Conexões." }
                check(ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext, "GET", "/devices")).length() == 0) { "Já existe um dispositivo. Use a aba Conexões." }
                ui { progresso("Criando dispositivo…") }
                val result = ApiLocal.requisicao(activity.applicationContext, "POST", "/devices", body = "{}").optJSONObject("results")
                val id = result?.optString("id").orEmpty()
                check(id.isNotBlank()) { "Não foi possível confirmar a criação. Confira a aba Conexões antes de tentar novamente." }
                ui { progresso("Solicitando código de conexão…") }
                val login = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/login-with-code?phone=${Uri.encode(phone)}", id).optJSONObject("results")
                val code = login?.optString("pair_code").orEmpty()
                check(code.matches(Regex("[A-Za-z0-9-]{6,20}"))) { "O código não foi recebido. Use a aba Conexões para continuar com o dispositivo criado." }
                telefonePareamento = phone
                ui { progresso("Código recebido. Confirme no WhatsApp."); mostrarCodigo(id, code, true) }
            } catch (e: Exception) {
                ui { progresso(IdiomaWca.t(activity, "Não foi possível concluir:") + " " + e.message.orEmpty() + " " + IdiomaWca.t(activity, "Confira Conexões antes de tentar novamente.")) }
            }
        }
    }
    private fun confirmarCriacao() {
        val (dialog, card) = modal("CRIAR DISPOSITIVO")
        card.addView(text("Será criado um novo dispositivo nesta API. Nenhuma sessão existente será removida. Continuar?", 14f))
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "CRIAR"); setOnClickListener {
            dialog.dismiss(); status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Criando conexão…")
            job(refreshAfter = true) {
                val result = ApiLocal.requisicao(activity.applicationContext, "POST", "/devices", body = "{}").optJSONObject("results")
                check(!result?.optString("id").isNullOrBlank()) { "A API não retornou o identificador." }
                ui { status.text = IdiomaWca.t(activity, "Dispositivo criado.") }
            }
        } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "CANCELAR"); setOnClickListener { dialog.dismiss() } })
        dialog.show()
    }
    private fun modal(title: String): Pair<Dialog, CartaoAnimado> {
        val dialog = DialogoAnimado(activity)
        val card = CartaoAnimado(activity)
        val heading = text(title, 19f, 0xffb5fb2a.toInt()).apply { gravity = android.view.Gravity.CENTER; setPadding(0, 0, 0, 18) }
        card.addView(heading)
        dialog.setContentView(card)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(.85f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.setOnShowListener {
            val width = (activity.resources.displayMetrics.widthPixels - 32 * activity.resources.displayMetrics.density).toInt()
            dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        return dialog to card
    }
    private fun pedirTelefone(id: String) {
        val (dialog, card) = modal(IdiomaWca.t(activity, "CONECTAR POR CÓDIGO"))
        card.addView(text("Informe o número com código do país e DDD.", 14f))
        val input = EditText(activity).apply { hint = IdiomaWca.t(activity, "Ex.: 5581XXXXXXXXX"); inputType = InputType.TYPE_CLASS_PHONE; setSingleLine() }
        card.addView(input)
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "GERAR CÓDIGO"); setOnClickListener {
            val phone = input.text.toString().filter { it.isDigit() }
            if (phone.length !in 12..13) { input.error = "Informe 12 ou 13 dígitos, com país e DDD."; return@setOnClickListener }
            telefonePareamento = phone
            dialog.dismiss(); status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Solicitando código ao WhatsApp…")
            job(refreshAfter = true) {
                val encoded = Uri.encode(phone)
                val result = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/login-with-code?phone=$encoded", id).optJSONObject("results")
                val code = result?.optString("pair_code").orEmpty()
                check(code.matches(Regex("[A-Za-z0-9-]{6,20}"))) { "A API não retornou um código válido." }
                ui { mostrarCodigo(id, code) }
            }
        } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "CANCELAR"); setOnClickListener { dialog.dismiss() } })
        dialog.show()
    }
    /** Lista os aplicativos de WhatsApp instalados, na ordem em que aparecem no aparelho. */
    private fun whatsappsInstalados(): List<Pair<String, String>> {
        val nomes = linkedMapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.whatsapp.w4b.enterprise" to "WhatsApp Business (empresa)"
        )
        return nomes.filter { (pkg, _) ->
            runCatching { activity.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }.map { (pkg, nome) -> nome to pkg }
    }

    private fun mostrarCodigo(id: String, inicial: String, automatico: Boolean = false) {
        var code = inicial
        status.visibility = View.VISIBLE
        status.text = IdiomaWca.t(activity, "Código recebido. A conclusão depende da confirmação no WhatsApp.")
        // O código vai para a área de transferência assim que aparece: ao abrir o WhatsApp,
        // basta colar. Ele continua visível e selecionável para copiar de novo se preciso.
        copiarCodigo(code, silencioso = true)
        val (dialog, card) = modal("CÓDIGO DE CONEXÃO")

        val chip = TextView(activity).apply {
            text = IdiomaWca.t(activity, "COPIADO AUTOMATICAMENTE")
            Responsivo.tamanho(this, 10.5f); letterSpacing = .08f; gravity = android.view.Gravity.CENTER
            setTextColor(0xffb5fb2a.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(20).toFloat(); setColor(0xff142d2b.toInt()); setStroke(dp(1).coerceAtLeast(1), 0xff3e7a4f.toInt())
            }
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        card.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10)
        })

        val message = text(code, 30f, 0xffb5fb2a.toInt()).apply {
            gravity = android.view.Gravity.CENTER; setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
            letterSpacing = .18f
            setPadding(0, dp(6), 0, dp(6))
        }
        card.addView(message)

        // Contador real: "Válido por 30 s" diminui de segundo em segundo e, ao
        // terminar, um código novo é pedido à API sozinho (máximo de 30 s por código).
        val legenda = text("", 13f).apply {
            gravity = android.view.Gravity.CENTER; setPadding(0, 0, 0, dp(14))
        }
        card.addView(legenda)

        // Guia curto: o usuário termina a conexão sozinho dentro do WhatsApp.
        val guia = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun passo(n: String, texto: String) {
            val linha = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(5), 0, dp(5)) }
            linha.addView(TextView(activity).apply {
                text = n; Responsivo.tamanho(this, 12f); gravity = android.view.Gravity.CENTER; setTextColor(0xffb5fb2a.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(0xff142d2b.toInt()) }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(10); gravity = android.view.Gravity.TOP })
            linha.addView(TextView(activity).apply {
                text = texto; Responsivo.tamanho(this, 13f); setTextColor(0xffc6dcdf.toInt()); setLineSpacing(dp(2).toFloat(), 1f)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            guia.addView(linha)
        }
        passo("1", "Abra o WhatsApp e vá em Configurações › Dispositivos conectados.")
        passo("2", "Toque em “Conectar um dispositivo” e escolha “Conectar com número de telefone”.")
        passo("3", "Cole o código — ele já está copiado — e confirme.")
        card.addView(guia)

        val copy = Button(activity).apply { text = IdiomaWca.t(activity, "COPIAR NOVAMENTE"); setOnClickListener { copiarCodigo(code) } }
        val open = Button(activity).apply { text = IdiomaWca.t(activity, "ABRIR WHATSAPP"); setOnClickListener { escolherWhatsapp(code) } }
        card.addView(copy); card.addView(open)
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "FECHAR"); setOnClickListener { dialog.dismiss() } })

        val relogio = android.os.Handler(android.os.Looper.getMainLooper())
        var restantes = 30
        var renovando = false
        fun pintar() { legenda.text = IdiomaWca.t(activity, "Válido por") + " $restantes s" }
        fun expirarSemRenovacao() {
            message.text = IdiomaWca.t(activity, "Código expirado. Feche e solicite outro.")
            chip.text = IdiomaWca.t(activity, "CÓDIGO EXPIRADO"); chip.setTextColor(0xffffb66e.toInt())
            copy.isEnabled = false; open.isEnabled = false
        }
        fun renovar() {
            if (renovando) return
            val telefone = telefonePareamento
            if (telefone.length !in 12..13) { expirarSemRenovacao(); return }
            renovando = true
            worker.execute {
                val novo = try {
                    val encoded = Uri.encode(telefone)
                    val result = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/login-with-code?phone=$encoded", id).optJSONObject("results")
                    val codigo = result?.optString("pair_code").orEmpty()
                    check(codigo.matches(Regex("[A-Za-z0-9-]{6,20}"))) { "A API não retornou um código válido." }
                    codigo
                } catch (_: Exception) { null }
                ui {
                    renovando = false
                    if (!dialog.isShowing) return@ui
                    if (novo == null) {
                        // Falha temporária: tenta de novo em 3 s, sem congelar o contador.
                        restantes = 3; pintar()
                    } else {
                        code = novo; message.text = novo
                        chip.text = IdiomaWca.t(activity, "COPIADO AUTOMATICAMENTE"); chip.setTextColor(0xffb5fb2a.toInt())
                        copy.isEnabled = true; open.isEnabled = true
                        copiarCodigo(code, silencioso = true)
                        restantes = 30; pintar()
                    }
                }
            }
        }
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                if (restantes <= 0) renovar() else { restantes--; pintar() }
                relogio.postDelayed(this, 1000)
            }
        }
        dialog.setOnDismissListener { relogio.removeCallbacksAndMessages(null); pairingGeneration++; atualizar(true) }
        pintar(); dialog.show(); relogio.postDelayed(tick, 1000); acompanharConexao(id, dialog)
        // Nada de abrir o WhatsApp sozinho: o usuario le o codigo, ve o passo a passo
        // e toca em ABRIR WHATSAPP quando quiser. O codigo ja esta copiado para colar.
        if (automatico) status.text = IdiomaWca.t(activity, "Código copiado. Toque em ABRIR WHATSAPP quando quiser conectar.")
    }
    private fun acompanharConexao(id: String, dialog: Dialog) {
        val generation = ++pairingGeneration
        val deadline = android.os.SystemClock.elapsedRealtime() + 120_000L
        val tick = object : Runnable {
            override fun run() {
                if (generation != pairingGeneration || !dialog.isShowing) return
                if (android.os.SystemClock.elapsedRealtime() >= deadline) { status.text = IdiomaWca.t(activity, "Não foi possível confirmar a conexão no prazo. Atualize a lista."); return }
                worker.execute {
                    var connected = false
                    var saved = true
                    try {
                        val json = ApiLocal.requisicao(activity.applicationContext, "GET", "/devices")
                        val arr = ApiLocal.listaDispositivos(json)
                        connected = (0 until arr.length()).any {
                            val d = arr.getJSONObject(it)
                            d.optString("id") == id && d.optString("state").equals("logged_in", true) && d.optString("jid").let { jid -> jid.isNotBlank() && jid != "null" }
                        }
                        if (connected) saved = runCatching { RegistroDispositivos.sincronizar(activity.applicationContext, arr) }.isSuccess
                    } catch (_: Exception) { /* Aguarda; falha de consulta não prova conexão. */ }
                    ui {
                        if (generation != pairingGeneration || !dialog.isShowing) return@ui
                        if (connected) {
                            dialog.dismiss()
                            status.text = if (saved) IdiomaWca.t(activity, "WhatsApp conectado.") else IdiomaWca.t(activity, "Conectado, mas não foi possível salvar a lista local.")
                            aoConectar()
                        } else monitor.postDelayed(this, 1600)
                    }
                }
            }
        }
        monitor.postDelayed(tick, 1200)
    }
    private fun copiarCodigo(code: String, silencioso: Boolean = false) {
        val clipboard = activity.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText("Código de conexão", code)
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        clipboard.setPrimaryClip(clip)
        if (!silencioso) status.text = IdiomaWca.t(activity, "Código copiado. Confirme a conexão no WhatsApp.")
        // Apaga apenas se ainda for o mesmo código, para não apagar outra cópia do usuário.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (Build.VERSION.SDK_INT >= 28 && clipboard.primaryClip?.getItemAt(0)?.text?.toString() == code) clipboard.clearPrimaryClip()
        }, 60_000)
    }
    private fun escolherWhatsapp(code: String) {
        val options = whatsappsInstalados()
        if (options.isEmpty()) { status.text = IdiomaWca.t(activity, "WhatsApp não encontrado neste aparelho."); return }
        val abrir: (Int) -> Unit = { i ->
            val selected = options[i].second
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://settings/linked_devices")).setPackage(selected)
            runCatching { activity.startActivity(intent) }.onFailure {
                status.text = IdiomaWca.t(activity, "Não foi possível abrir os dispositivos conectados. Abra o WhatsApp manualmente.")
            }.onSuccess {
                // Sem servico de acessibilidade: o codigo so e colado pelo usuario dentro do WhatsApp.
                status.text = IdiomaWca.t(activity, "WhatsApp aberto. Peça “Conectar com número de telefone” e cole o código copiado.")
            }
        }
        // Garante que o código está na área de transferência no momento de abrir.
        copiarCodigo(code, silencioso = true)
        if (options.size == 1) abrir(0)
        else {
            val selector = DialogoAnimado(activity)
            val web = android.webkit.WebView(activity).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return true
                        if (uri.scheme == "wca-select" && uri.host == "choice") {
                            val index = uri.pathSegments.firstOrNull()?.toIntOrNull()
                            if (index != null && index in options.indices) { selector.dismiss(); abrir(index) }
                        } else if (uri.scheme == "wca-select" && uri.host == "cancel") selector.dismiss()
                        return true
                    }
                }
            }
            WebViewEscala.dialogo(web)
            val botoes = options.mapIndexed { i, (nome, _) ->
                "<a href=\"wca-select://choice/$i\">" + nome.uppercase() + "</a>"
            }.joinToString("")
            val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
body{font-size:2.222222rem}
                *{box-sizing:border-box}body{margin:0;padding:0.416667rem;background:transparent;font-family:system-ui,sans-serif;color:#d6e6e8}
                .card{padding:3.055556rem;border-radius:3.055556rem;border:0.277778rem solid #b5fb2a;background:#0a1822;box-shadow:0 0 3.055556rem #44bc5570}
                h2{text-align:center;color:#b5fb2a;font-size:2.638889rem;margin:0 0 1.388889rem}p{text-align:center;color:#a7bac1;margin:0 0 2.5rem;font-size:1.944444rem}
                a{display:block;text-decoration:none;text-align:center;color:#b5fb2a;border:0.138889rem solid #315b56;border-radius:1.666667rem;background:#123a42;padding:2.083333rem;margin:1.388889rem 0;font-weight:600}
                .cancel{color:#98aeb5;background:#0b2028}

html{font-size:clamp(5.2px,1.5vw,6.6px)!important}
</style></head><body><div class="card"><h2>ESCOLHA O WHATSAPP</h2><p>Selecione o aplicativo que será conectado.</p>
            $botoes<a class="cancel" href="wca-select://cancel">CANCELAR</a></div></body></html>"""
            selector.setContentView(web)
            selector.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            selector.setOnShowListener { selector.window?.setLayout((activity.resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(440)), dp(330)) }
            selector.setOnDismissListener { web.destroy() }
            web.loadDataWithBaseURL(null, MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null); selector.show()
        }
    }
    private fun confirmarRemocao(id: String?) {
        val all = id == null
        val snapshot = currentDevices.filter { all || it.optString("id") == id }.map { JSONObject(it.toString()) }
        if (snapshot.isEmpty()) { status.text = IdiomaWca.t(activity, "Nenhuma conexão para remover. Atualize a lista."); return }
        // 21/12 noite (pedido, com print): a primeira tela de aviso ("Remover este
        // dispositivo?", com o texto da sessao offline) era uma SEGUNDA confirmacao
        // desnecessaria -- DUAS telas para remover um dispositivo. Agora vai direto
        // para a confirmacao final, a que realmente elimina. As verificacoes de
        // seguranca (lista mudou, estado mudou) continuam dentro do [executarRemocao].
        DialogoWca.Builder(activity).setTitle("Confirmação final")
            .setMessage(if (all) "Confirma a remoção de todas as conexões desta API?" else "Confirma a remoção do dispositivo selecionado?")
            .setNegativeButton("NÃO", null).setPositiveButton("REMOVER") { _, _ -> executarRemocao(snapshot, all) }.show()
    }
    private fun executarRemocao(snapshot: List<JSONObject>, all: Boolean) {
        status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Verificando dispositivos antes da remoção…")
        job(refreshAfter = true) {
            var removed = 0
            val confirmados = mutableListOf<JSONObject>()
            try {
                fun current(): List<JSONObject> {
                    val arr = ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext, "GET", "/devices"))
                    return (0 until arr.length()).map { arr.getJSONObject(it) }
                }
                fun same(a: JSONObject, b: JSONObject): Boolean = a.optString("id") == b.optString("id") && a.optString("jid") == b.optString("jid") && a.optString("state") == b.optString("state")
                val before = current()
                if (all) check(before.map { it.optString("id") }.toSet() == snapshot.map { it.optString("id") }.toSet()) { "A lista mudou. Revise e confirme novamente." }
                snapshot.forEach { old -> check(before.any { same(it, old) }) { "A conexão mudou. Revise e confirme novamente." } }
                snapshot.forEach { d ->
                    val id = d.optString("id"); val state = d.optString("state").lowercase()
                    check(id.isNotBlank()) { "Identificador do dispositivo ausente. Atualize a lista." }
                    // Uma sessão "connecting" (CONECTANDO) também pode e deve ser
                    // removida: era exatamente o caso em que a exclusão era recusada.
                    check(state in listOf("disconnected", "logged_in", "connecting", "connected", "starting", "")) {
                        IdiomaWca.t(activity, "Estado não reconhecido. Atualize a lista e tente novamente.") + " ($state)"
                    }
                    check(current().any { same(it, d) }) { "O estado mudou. Confira a lista." }
                    // O logout só faz sentido com sessão aberta. Se ele falhar (ou se a
                    // sessão nem estiver conectada), a exclusão do dispositivo é feita
                    // de qualquer forma — é ela que efetivamente remove o registro.
                    if (state == "logged_in" || state == "connected" || state == "connecting") {
                        runCatching {
                            val logout = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/logout", id)
                            if (logout.optString("code") != "SUCCESS") throw IllegalStateException("logout")
                        }
                    }
                    val result = ApiLocal.requisicao(activity.applicationContext, "DELETE", "/devices/${Uri.encode(id)}")
                    check(result.optString("code") == "SUCCESS") { "A API não confirmou a remoção; confira a lista." }
                    // Confirma que o dispositivo realmente saiu da lista da API.
                    check(!current().any { it.optString("id") == id }) { "A API ainda mostra este dispositivo. Aguarde alguns segundos e confira a lista." }
                    removed++; confirmados.add(d)
                }
                ui { AvisoCurto.mostrar(activity, "$removed " + IdiomaWca.t(activity, "dispositivo(s) removido(s). Sessões offline podem reaparecer; verifique também no WhatsApp.")) }
            } catch (e: Exception) {
                ui { status.text = IdiomaWca.t(activity, "Remoção não concluída:") + " $removed " + IdiomaWca.t(activity, "removido(s).") + " " + (e.message ?: IdiomaWca.t(activity, "Confira a lista.")) }
            } finally {
                if (confirmados.isNotEmpty()) {
                    val resultado = runCatching {
                        val arr = ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext, "GET", "/devices"))
                        val atuais = (0 until arr.length()).map { arr.getJSONObject(it) }
                        RegistroDispositivos.removerConfirmados(activity.applicationContext, confirmados, atuais)
                    }
                    if (resultado.isFailure) ui { status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Confira as conexões: não foi possível confirmar a atualização do registro local.") }
                }
            }
        }
    }
    private fun pedirQr(id: String) {
        DialogoWca.Builder(activity).setTitle("Gerar QR Code")
            .setMessage("A API solicitará um QR Code de vinculação. Confirme a leitura no WhatsApp do aparelho que será conectado.")
            .setNegativeButton("CANCELAR", null).setPositiveButton("GERAR") { _, _ ->
                status.visibility = View.VISIBLE; status.text = IdiomaWca.t(activity, "Solicitando QR Code…")
                job(refreshAfter = true) {
                    val result = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/login", id).optJSONObject("results")
                    val url = result?.optString("qr_link").orEmpty()
                    val bitmap: Bitmap = ApiLocal.imagemQr(url)
                    ui {
                        status.text = IdiomaWca.t(activity, "QR gerado. Consulte novamente as conexões após a confirmação.")
                        mostrarQr(id, bitmap)
                    }
                }
            }.show()
    }
    /** Janela do QR Code: contador real de 30 s (ao terminar, um QR novo é
     *  pedido sozinho), dois toques ampliam para a tela inteira do aparelho
     *  (e voltam) e a pinça controla o tamanho da imagem. */
    private fun mostrarQr(id: String, primeiro: Bitmap) {
        val display = activity.resources.displayMetrics
        val largura = (display.widthPixels - dp(32)).coerceAtMost(dp(480))
        val altura = (display.heightPixels * 0.80f).toInt()
        val dialog = DialogoAnimado(activity)
        var ampliado = false
        val web = android.webkit.WebView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false; settings.allowContentAccess = false; settings.blockNetworkLoads = true
            WebViewEscala.dialogo(this)
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return true
                    when {
                        uri.scheme == "wca-qr" && uri.host == "fechar" -> dialog.dismiss()
                        uri.scheme == "wca-qr" && uri.host == "ampliar" -> {
                            ampliado = !ampliado
                            if (ampliado) {
                                dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                view?.evaluateJavascript("document.body.classList.add('tela')", null)
                            } else {
                                dialog.window?.setLayout(largura, altura)
                                view?.evaluateJavascript("document.body.classList.remove('tela')", null)
                            }
                        }
                    }
                    return true
                }
            }
        }
        var codigo: Bitmap = primeiro
        var restantes = 30
        var renovando = false
        val relogio = android.os.Handler(android.os.Looper.getMainLooper())
        fun montar() {
            val bytes = java.io.ByteArrayOutputStream().also { codigo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            val prefixo = JSONObject.quote(IdiomaWca.t(activity, "Válido por"))
            val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
body{font-size:2.222222rem}
                *{box-sizing:border-box}html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;font-family:system-ui,sans-serif;color:#d7e9eb}
                body{display:flex;align-items:center;justify-content:center;padding:1.111111rem;overflow:hidden}
                .frame{width:100%;max-height:100%;padding:0.277778rem;background:linear-gradient(120deg,#0f9dcb,#b5fb2a,#0d2030);border-radius:3.194444rem;animation:glow 3s ease-in-out infinite alternate}
                @keyframes glow{from{box-shadow:0 0 1.111111rem #0f9dcb55}to{box-shadow:0 0 2.777778rem #b5fb2a55}}
                main{border-radius:2.916667rem;background:#0a1822;padding:3.055556rem;max-height:calc(100vh - 2.777778rem);overflow-y:auto;overscroll-behavior:contain}
                h2{color:#b5fb2a;text-align:center;font-size:2.638889rem;margin:0 0 1.388889rem}
                .tempo{text-align:center;color:#a7bac1;font-size:1.805556rem;margin:0 0 1.666667rem}
                .qrd{width:38.888889rem;max-width:100%;height:38.888889rem;max-height:54vh;margin:0 auto;overflow:hidden;touch-action:none;display:flex;align-items:center;justify-content:center}
                .qr{max-width:100%;max-height:100%;transform-origin:center center;will-change:transform}
                body.tela .qrd{width:min(94vw,86vh);height:min(94vw,86vh);max-height:none}
                body.tela main{padding:1.388889rem}body.tela h2{margin:0 0 .833333rem}body.tela .tempo{margin:0 0 1.111111rem}
                .actions{display:flex;gap:1.388889rem;margin-top:2.222222rem}.action{flex:1;font:600 1.805556rem system-ui;border-radius:1.527778rem;padding:1.805556rem 1.388889rem;color:#b5fb2a;background:#123941;border:0.138889rem solid #315b56}
html{font-size:clamp(5.2px,1.5vw,6.6px)!important}
</style></head><body><div class="frame"><main><h2>QR Code</h2><div class="tempo" id="restante"></div>
<div class="qrd"><img class="qr" id="qr" alt="QR Code" src='data:image/png;base64,$b64'></div>
<div class="actions"><button class="action" onclick="location.href='wca-qr://fechar'">FECHAR</button></div></main></div>
<script>
var PREFIXO=$prefixo;
function atualizar(n){document.getElementById('restante').textContent=PREFIXO+' '+n+' s'}
atualizar($restantes);
var img=document.getElementById('qr'),area=document.querySelector('.qrd'),esc=1,tx=0,ty=0,ultimo=0,d0=0,pt=null,inicio=null;
function aplicar(){img.style.transform='translate('+tx+'px,'+ty+'px) scale('+esc+')'}
function dist(t){var a=t[0],b=t[1];return Math.sqrt((a.clientX-b.clientX)*(a.clientX-b.clientX)+(a.clientY-b.clientY)*(a.clientY-b.clientY))}
area.addEventListener('touchstart',function(e){
  if(e.touches.length==2){d0=dist(e.touches);pt=null;inicio=null}
  else if(e.touches.length==1){pt=e.touches[0];inicio={x:pt.clientX,y:pt.clientY}}
},{passive:true});
area.addEventListener('touchmove',function(e){
  if(e.touches.length==2&&d0>0){esc=Math.min(4,Math.max(.5,esc*dist(e.touches)/d0));d0=dist(e.touches);aplicar();e.preventDefault()}
  else if(e.touches.length==1&&pt&&esc>1){tx+=e.touches[0].clientX-pt.clientX;ty+=e.touches[0].clientY-pt.clientY;pt=e.touches[0];aplicar();e.preventDefault()}
},{passive:false});
area.addEventListener('touchend',function(e){
  if(e.touches.length==0){
    if(inicio&&e.changedTouches.length==1){
      var fim=e.changedTouches[0];
      if(Math.abs(fim.clientX-inicio.x)<12&&Math.abs(fim.clientY-inicio.y)<12){
        var agora=Date.now();
        if(agora-ultimo<320){esc=1;tx=0;ty=0;aplicar();location.href='wca-qr://ampliar'}
        ultimo=agora;
      }
    }
    d0=0;pt=null;inicio=null;
  }
});
</script></body></html>"""
            web.loadDataWithBaseURL("https://dialogo.wca.invalid/", MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null)
        }
        fun renovar() {
            if (renovando) return
            renovando = true
            worker.execute {
                val novo = try {
                    val result = ApiLocal.requisicao(activity.applicationContext, "GET", "/app/login", id).optJSONObject("results")
                    ApiLocal.imagemQr(result?.optString("qr_link").orEmpty())
                } catch (_: Exception) { null }
                ui {
                    renovando = false
                    if (!dialog.isShowing) return@ui
                    if (novo == null) { restantes = 3; web.evaluateJavascript("atualizar($restantes)", null) }
                    else { codigo = novo; restantes = 30; montar() }
                }
            }
        }
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                if (restantes <= 0) renovar() else { restantes--; web.evaluateJavascript("atualizar($restantes)", null) }
                relogio.postDelayed(this, 1000)
            }
        }
        dialog.setContentView(web)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener { dialog.window?.setLayout(largura, altura) }
        // Voltar sai primeiro da ampliação em tela cheia; de novo, fecha a janela.
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && ampliado && event.action == android.view.KeyEvent.ACTION_UP) {
                ampliado = false
                dialog.window?.setLayout(largura, altura)
                web.evaluateJavascript("document.body.classList.remove('tela')", null)
                true
            } else false
        }
        dialog.setOnDismissListener { relogio.removeCallbacksAndMessages(null); web.destroy(); pairingGeneration++; atualizar(true) }
        montar(); dialog.show(); relogio.postDelayed(tick, 1000); acompanharConexao(id, dialog)
    }
}
