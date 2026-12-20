package com.wca.independente

import android.app.Activity
import android.app.Dialog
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ExecutorService

/** Interface local; somente requisições explícitas ao serviço de avaliações da Central. */
class Avaliacoes(private val activity: Activity, private val worker: ExecutorService) {
    private val handler = Handler(Looper.getMainLooper())
    private val endpoint = "https://vercel-api-wca-reviews.vercel.app/api/reviews"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun phone() = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
    private fun request(method: String, query: String = "", body: JSONObject? = null): JSONObject {
        val c = URL(endpoint + query).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 10_000; c.readTimeout = 20_000; c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json"); c.useCaches = false
        try {
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8"); c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            val status = c.responseCode
            val stream = if (status in 200..299) c.inputStream else c.errorStream
            val bytes = java.io.ByteArrayOutputStream()
            stream?.use { input ->
                val buf = ByteArray(8192)
                while (true) { val n = input.read(buf); if (n < 0) break; check(bytes.size() + n <= 2_000_000) { "Resposta muito grande." }; bytes.write(buf, 0, n) }
            }
            val json = runCatching { JSONObject(bytes.toString("UTF-8")) }.getOrElse { error("Resposta inválida do serviço de avaliações.") }
            check(status in 200..299 && json.optBoolean("success", false)) { json.optString("message", json.optString("error", "Não foi possível concluir (HTTP $status). ")).take(240) }
            return json
        } finally { c.disconnect() }
    }
    private fun sanitizedReviews(json: JSONObject, current: String): JSONArray {
        val data = json.optJSONArray("data") ?: error("Lista de avaliações indisponível.")
        check(data.length() <= 5000) { "Lista de avaliações muito grande." }
        val out = JSONArray()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val raw = item.opt("note"); val note = when (raw) {
                is Number -> raw.toInt()
                // Notas antigas salvas como estrelas (compatibilidade de dados).
                is String -> raw.toIntOrNull() ?: raw.count { it == '⭐' }
                else -> 0
            }.coerceIn(0, 5)
            val r = JSONObject().put("id", item.optString("id").take(200)).put("user", item.optString("user", "Anônimo").take(60))
                .put("text", item.optString("text").take(1000)).put("note", note).put("likes", item.optInt("likes", 0).coerceAtLeast(0))
                .put("createdAt", item.optString("createdAt").take(80)).put("mine", item.optString("phone").filter { it.isDigit() } == current)
            val liked = item.optJSONArray("likedBy")
            r.put("liked", liked != null && (0 until liked.length()).any { liked.optString(it).filter(Char::isDigit) == current })
            r.put("status", item.optString("status").take(40))
            val replies = JSONArray(); val seen = mutableSetOf<String>()
            fun addReply(rawReply: Any?, forceDeveloper: Boolean = false) {
                val obj = rawReply as? JSONObject
                val content = when (rawReply) {
                    is String -> rawReply
                    is JSONObject -> sequenceOf("text", "reply", "message", "resposta").map { rawReply.optString(it, "") }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                    else -> ""
                }.trim().take(1000)
                if (content.isBlank()) return
                val role = if (!forceDeveloper && obj?.optString("role", obj.optString("type")) == "user") "user" else "developer"
                val date = obj?.optString("repliedAt", obj.optString("createdAt", obj.optString("updatedAt", obj.optString("date", obj.optString("data"))))).orEmpty().take(80)
                if (!seen.add("$role|$content|$date")) return
                val owner = role == "user" && obj?.optString("phone").orEmpty().filter(Char::isDigit) == current
                replies.put(JSONObject().put("id", obj?.optString("id").orEmpty().take(200)).put("role", role)
                    .put("user", obj?.optString("user").orEmpty().ifBlank { if (role == "user") "Usuário" else "Desenvolvedor" }.take(60))
                    .put("text", content).put("date", date).put("mine", owner)
                    .put("editedAt", obj?.optString("editedAt").orEmpty().take(80))
                    .put("parentReplyId", obj?.optString("parentReplyId", obj.optString("replyTo", obj.optString("parentId", obj.optString("responderPara")))).orEmpty().take(200)))
            }
            val source = item.optJSONArray("replies")
            if (source != null) for (j in 0 until minOf(source.length(), 100)) addReply(source.opt(j))
            val legacyReply = sequenceOf("reply", "developerReply", "adminReply", "response", "resposta")
                .mapNotNull { key -> item.opt(key)?.takeUnless { it == JSONObject.NULL } }.firstOrNull()
            addReply(legacyReply, true)
            r.put("replies", replies); out.put(r)
        }
        return out
    }
    fun abrir() {
        val current = phone()
        if (current.length !in 7..15) {
            DialogoWca.Builder(activity).setTitle("Conexão necessária").setMessage("Conecte um número principal para avaliar o aplicativo.").setPositiveButton("FECHAR", null).show(); return
        }
        val license = runCatching { LicencaLocal.atual(activity) }.getOrNull()
        val name = license?.nome?.takeUnless { it == "Teste" }.orEmpty()
        val initial = JSONObject().put("phone", current).put("name", name)
        val html = activity.assets.open("avaliacoes.html").bufferedReader().use { it.readText() }
            .replace("__DADOS_INICIAIS__", Base64.encodeToString(initial.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        val web = WebView(activity)
        val dialog = object : DialogoAnimado(activity) {
            override fun aoFechar() { web.removeJavascriptInterface("ReviewBridge"); web.destroy() }
        }
        web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web.setBackgroundColor(Color.TRANSPARENT); web.settings.javaScriptEnabled = true; WebViewEscala.dialogo(web)
        web.settings.allowFileAccess = false; web.settings.allowContentAccess = false; web.settings.blockNetworkLoads = true
        web.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true }
        var knownReviews: JSONArray? = null // Acesso somente pelo executor sequencial.
        web.addJavascriptInterface(object {
            @JavascriptInterface fun close() { handler.post { if (dialog.isShowing) dialog.dismiss() } }
            @JavascriptInterface fun action(action: String, input: String) {
                if (action !in setOf("list", "post", "edit", "delete", "like", "comment", "edit_reply", "delete_reply") || input.length > 5000) return
                worker.execute {
                    val result = runCatching {
                        check(phone() == current) { "O número principal mudou. Abra as avaliações novamente." }
                        val data = JSONObject(input)
                        if (action == "list") {
                            val items = sanitizedReviews(request("GET"), current); knownReviews = items
                            JSONObject().put("ok", true).put("kind", "list").put("items", items)
                        } else {
                            val known = knownReviews ?: error("Atualize a lista antes de continuar.")
                            val id = data.optString("id").take(200)
                            if (action != "post") require(id.isNotBlank()) { "Avaliação inválida." }
                            val review = (0 until known.length()).mapNotNull { known.optJSONObject(it) }.firstOrNull { it.optString("id") == id }
                            if (action == "post") require((0 until known.length()).count { known.optJSONObject(it)?.optBoolean("mine") == true } < 5) { "Limite de 5 avaliações atingido." }
                            else require(review != null) { "Avaliação não encontrada. Atualize a lista." }
                            if (action in setOf("edit", "delete", "comment", "edit_reply", "delete_reply")) require(review?.optBoolean("mine") == true) { "Esta avaliação não pertence ao número principal." }
                            val query = "?id=${enc(id)}&phone=${enc(current)}"
                            when (action) {
                                "post", "edit" -> {
                                    val user = data.optString("user").trim(); val text = data.optString("text").trim(); val note = data.optInt("note")
                                    require(user.length in 2..50 && text.length in 2..1000 && note in 1..5 && !text.contains('<') && !text.contains('>') && !text.any { it.code in 0..8 || it.code in 11..12 || it.code in 14..31 || it.code in 127..159 }) { "Confira o nome, as estrelas e o comentário." }
                                    val body = JSONObject().put("user", user).put("text", text).put("note", note).put("phone", current)
                                    if (action == "post") request("POST", body = body) else request("PUT", query, body)
                                }
                                "delete" -> request("DELETE", query)
                                "like" -> request("PUT", "?id=${enc(id)}&action=like&phone=${enc(current)}", JSONObject().put("action", "like").put("phone", current))
                                "comment", "edit_reply", "delete_reply" -> {
                                    val replies = review?.optJSONArray("replies") ?: JSONArray()
                                    val replyId = data.optString("replyId").take(200)
                                    val parentId = data.optString("parentReplyId").take(200)
                                    if (action == "comment") {
                                        require((0 until replies.length()).mapNotNull { replies.optJSONObject(it) }.any { it.optString("role") == "developer" && it.optString("id") == parentId }) { "Resposta do desenvolvedor não encontrada. Atualize a lista." }
                                    } else {
                                        require(replyId.isNotBlank() && (0 until replies.length()).mapNotNull { replies.optJSONObject(it) }.any { it.optString("id") == replyId && it.optBoolean("mine") }) { "Mensagem não encontrada ou não pertence ao número principal." }
                                    }
                                    val body = JSONObject().put("action", action).put("phone", current)
                                    if (action != "delete_reply") {
                                        val reply = data.optString("reply").replace("\r\n", "\n").replace('\r', '\n').trim()
                                        require(reply.length in 1..1000 && !reply.contains('<') && !reply.contains('>') && !reply.any { it.code in 0..8 || it.code in 11..12 || it.code in 14..31 || it.code in 127..159 }) { "Confira o texto da resposta." }
                                        body.put("reply", reply)
                                    }
                                    val suffix = if (action == "comment") {
                                        body.put("user", review?.optString("user").orEmpty()).put("parentReplyId", parentId); ""
                                    } else { body.put("replyId", replyId); "&replyId=${enc(replyId)}" }
                                    request("PUT", "?id=${enc(id)}&action=${enc(action)}$suffix", body)
                                }
                            }
                            JSONObject().put("ok", true).put("kind", action).put("message", "Operação confirmada pelo serviço.")
                        }
                    }.getOrElse {
                        val msg = if (action != "list" && it is java.net.SocketTimeoutException) "O serviço demorou para responder. A operação pode ter sido concluída; atualize a lista antes de tentar novamente." else it.message?.take(240) ?: "Não foi possível acessar as avaliações."
                        JSONObject().put("ok", false).put("message", msg)
                    }
                    handler.post { if (dialog.isShowing && !activity.isDestroyed) web.evaluateJavascript("response(${JSONObject.quote(result.toString())})", null) }
                }
            }
        }, "ReviewBridge")
        dialog.setContentView(web); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // Tela inteira inclusive em cima (20/12): a barra de status não pode abrir
        // um vão sobre o quadro; a janela cobre a faixa do topo até o notch.
        dialog.window?.setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN, android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (android.os.Build.VERSION.SDK_INT >= 27) { val a = dialog.window?.attributes; if (a != null) { a.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; dialog.window?.attributes = a } }
        dialog.setOnShowListener { dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
        web.loadDataWithBaseURL("https://avaliacoes.wca.invalid/", MolduraDialogo.aplicar(html, activity), "text/html", "UTF-8", null); dialog.show()
    }
}
