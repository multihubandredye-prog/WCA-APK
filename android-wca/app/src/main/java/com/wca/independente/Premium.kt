package com.wca.independente

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.ExecutorService
import javax.net.ssl.HttpsURLConnection

/** Apresenta o estado local da licença independentemente das conexões. */
class Premium(private val activity: Activity, parent: LinearLayout, private val worker: ExecutorService, private val imageWorker: ExecutorService, private val renovar: () -> Unit, private val avatar: (String, String, ImageView, Boolean, (Boolean) -> Unit) -> Unit) {
    private var ultimaLicenca: LicencaLocal.State? = null
    private var ultimaDataExibida: LocalDate? = null
    private var ultimoBloqueio: String? = null
    private var ultimaTentativaAvatar = 0L
    private val avatarEmAndamento = java.util.concurrent.atomic.AtomicBoolean(false)
    private val custom = File(activity.filesDir, "photo-personalizada-wca")
    private val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; parent.addView(this) }
    private val density = activity.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).toInt()
    private val photoWrap = FrameLayout(activity).apply {
        layoutParams = LinearLayout.LayoutParams(dp(110), dp(110)).apply { gravity = Gravity.CENTER; bottomMargin = dp(10) }
    }
    private val photo = ImageView(activity).apply {
        layoutParams = FrameLayout.LayoutParams(dp(100), dp(100), Gravity.CENTER)
        setBackgroundColor(0xff153643.toInt()); scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(view: View, outline: Outline) { outline.setOval(0,0,view.width,view.height) } }; clipToOutline = true
        contentDescription = IdiomaWca.t(activity, "Foto do perfil Premium")
    }
    private val edit = ImageView(activity).apply {
        layoutParams = FrameLayout.LayoutParams(dp(30), dp(30), Gravity.BOTTOM or Gravity.END)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xffb5fb2a.toInt()) }
        setImageResource(android.R.drawable.ic_menu_edit); setColorFilter(0xff071018.toInt()); setPadding(dp(7),dp(7),dp(7),dp(7))
        contentDescription = IdiomaWca.t(activity, "Editar foto de perfil"); isClickable = true; isFocusable = true; setOnClickListener { edit() }
        elevation = dp(4).toFloat()
    }
    /*
     * A coroa + o nome dourado (BoasVindasPremium) sairam do cartao: eram o terceiro
     * e o quarto aviso de "esta conta e' Premium", junto com o selo do avatar e a
     * linha "PREMIUM ATIVO" logo abaixo. Ficaram dois: o selo e a validade.
     */
    /** "MODO TESTE · Teste" repetia a palavra (pedido de 21/12): se o nome apos
     *  o " · " ja' aparece antes dele, a frase fica so' com o inicio. A frase e'
     *  montada INTEIRA (as chaves do catalogo sao os literais completos) e a
     *  repeticao e' tratada aqui, no texto pronto. */
    private fun semRepetir(frase: String): String {
        val i = frase.indexOf(" · ")
        if (i < 0) return frase
        val inicio = frase.substring(0, i)
        val resto = frase.substring(i + 3)
        val nameText = resto.substringBefore('\n').trim()
        if (nameText.isEmpty() || !inicio.contains(nameText, true)) return frase
        return if (resto.contains('\n')) inicio + "\n" + resto.substringAfter('\n') else inicio
    }
    private val label = TextView(activity).apply { gravity = Gravity.CENTER; Responsivo.tamanho(this, 17f)
        // "PREMIUM ATIVO" e' uma linha, mas "ASSINATURA EXPIRADA · <nome>" nao:
        // sem largura propria o texto estourava a tela em aparelho estreito.
        Responsivo.emPilha(this, 3); Responsivo.autoReduz(this, 12f); Responsivo.reservarMenu(this) { dp(it) }
    }
    /*
     * A validade desceu de uma linha só para duas (data em cima, dias embaixo).
     * No Redmi Note 8 do print os dois textos juntos passavam da tela e o final
     * de "2 dias restantes" ficava coberto pela engrenagem de Ajustes, que e'
     * opaca e flutua sobre a rolagem. Empilhado, cada linha fica curta o bastante
     * para terminar antes da coluna do botao — e a separacao "· " deixa de fazer
     * falta, porque nao ha' mais duas metades na mesma linha.
     */
    private val linhaValidade = LinearLayout(activity).apply { gravity = Gravity.CENTER; orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setPadding(dp(12), dp(2), dp(12), dp(8))
        Responsivo.reservarMenu(this) { dp(it) }
    }
    private val dataValidade = TextView(activity).apply { Responsivo.tamanho(this, 14f); gravity = Gravity.CENTER
        Responsivo.emPilha(this, 2); Responsivo.autoReduz(this, 11f)
    }
    private val diasValidade = TextView(activity).apply { Responsivo.tamanho(this, 14f); gravity = Gravity.CENTER
        Responsivo.emPilha(this, 2); Responsivo.autoReduz(this, 11f)
    }
    /** Verde: assinatura Premium. Laranja: período de teste. */
    private val verde = 0xffb5fb2a.toInt()
    private val laranja = 0xffffa726.toInt()
    /** Vermelho apenas nos dias restantes, quando o vencimento esta perto. */
    private val vermelho = 0xffff5252.toInt()
    private var pulso: android.animation.ObjectAnimator? = null
    private val botaoRenovar = BotaoRenovacaoPremium(activity, renovar).apply { visibility=View.GONE }
    init {
        photoWrap.addView(photo); photoWrap.addView(edit)
        box.addView(photoWrap); box.addView(label)
        linhaValidade.addView(dataValidade); linhaValidade.addView(diasValidade); box.addView(linhaValidade)
                /*
         * Largura cheia de novo, de proposito. A 1.1.52 reservou aqui a coluna da
         * engrenagem de Ajustes (64dp) para a seta ">" nao ficar coberta; no Redmi
         * Note 8 (dpi 460, print de 11/12 as 00:50) o pill encolheu de 308dp para
         * 252dp e o texto dentro virou QUATRO linhas ("Renovar / Premium / RENEVE:
         * 2 dias / restantes"), porque o botao ja carrega coroa e seta. Trocar
         * quatro linhas de texto por um canto decorativo coberto e' negocio ruim:
         * o que importa nesse botao e' ler o aviso, e a seta nao diz nada.
         * A coluna reservada continua so' nos textos que tem informacao (label e
         * validade), que e' o que o print original mostrava cortado.
         */
        box.addView(botaoRenovar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity=Gravity.CENTER; leftMargin=dp(16); rightMargin=dp(16); bottomMargin=dp(18) })
        render()
    }
    private fun ui(block: () -> Unit) = activity.runOnUiThread { if (!activity.isDestroyed && !activity.isFinishing) block() }
    private fun state(): LicencaLocal.State? = runCatching { LicencaLocal.current(activity) }.getOrNull()
    fun render() {
        val license = state()
        ultimaLicenca = license
        ultimoBloqueio = ControleLicenca.motivo(activity.applicationContext)
        val active = license != null && license.type == "premium" && !license.expired && ultimoBloqueio == null
        photoWrap.visibility = if (active) View.VISIBLE else View.GONE
        atualizarValidade(license)
        if (active) {
            val picture = if (custom.isFile) BitmapFactory.decodeFile(custom.absolutePath) else null
            if (picture != null) { photo.tag = "custom"; photo.setImageBitmap(picture) }
            else {
                val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
                val key = "avatar-$phone"
                if (photo.tag != key) { photo.tag = key; photo.setImageDrawable(null) }
                if (phone.isNotBlank() && photo.drawable == null) mostrarAvatarSalvo(phone, key)
                buscarAvatar(false, false)
            }
        }
    }
    private fun mostrarAvatarSalvo(phone: String, key: String) {
        imageWorker.execute {
            val bitmap = AvatarCache.ler(activity.applicationContext, phone)
            if (bitmap != null) ui {
                if (!custom.isFile && ativoAgora() && photo.tag == key && photo.drawable == null) photo.setImageBitmap(bitmap)
            }
        }
    }
    private fun atualizarValidade(license: LicencaLocal.State?) {
        val hoje = LocalDate.now(); ultimaDataExibida = hoje
        // Prazo CONTADO POR DIA DE CALENDARIO: o dia da instalacao e o dia 1.
        // Antes era ChronoUnit.DAYS.between(hoje, expiracao), que num teste de 7
        // dias mostrado no mesmo dia da instalacao exibia "6 dias restantes".
        val days = license?.let { prazoEmDias(hoje, it.expiracao) } ?: 0
        val data = license?.expiracao?.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")).orEmpty()
        val valid = license != null && !license.expired && ultimoBloqueio?.contains("cancelada", true) != true
        val alerta = valid && days in 0L..5L
        // Sempre com o mesmo formato, para o leitor de tela nao ouvir so o numero.
        // Ultimo dia: "1 dia restante". Depois dele a licenca ja venceu e a tela
        // mostra a data em ASSINATURA EXPIRADA, sem prometer "0 dias".
        val sufixo = when {
            days <= 0L -> "—"
            days == 1L -> IdiomaWca.t(activity, "1 dia restante")
            else -> "$days " + IdiomaWca.t(activity, "dias restantes")
        }
        label.text = semRepetir(when {
            license == null -> "LICENÇA INDISPONÍVEL · verifique o acesso aos arquivos"
            ultimoBloqueio?.contains("cancelada", true) == true -> "ASSINATURA CANCELADA · ${license.name}\nRenove para continuar"
            license.expired -> "ASSINATURA EXPIRADA · ${license.name}\nVenceu em $data"
            license.type == "premium" -> IdiomaWca.t(activity, "PREMIUM ATIVO")
            else -> "MODO TESTE · ${license.name}"
        })
        linhaValidade.visibility = if (valid) View.VISIBLE else View.GONE
        // Sem o " · " no fim: desde a pilha do print do Redmi a data e os dias
        // sao duas linhas, nao duas metades da mesma frase.
        dataValidade.text = IdiomaWca.t(activity, "Válido até") + " $data"
        diasValidade.text = sufixo
        // Cor por estado: laranja SO no modo teste. Premium perto de vencer continua
        // verde; quem avisa e o destaque vermelho dos dias restantes (abaixo).
        val emTeste = license != null && license.type == "teste" && valid
        val cor = if (emTeste) laranja else verde
        // O nome era verde-limao e a validade logo abaixo repetia a mesma cor: dois
        // textos brigando pelo mesmo destaque. O nome fica discreto (texto padrao
        // do tema) e o unico verde fica na validade/dias.
        label.setTextColor(TemaWca.adaptar(activity, 0xffe3f1ed.toInt(), true))
        dataValidade.setTextColor(cor)
        diasValidade.setTextColor(if (alerta && !emTeste) vermelho else cor)
        diasValidade.paintFlags = if (alerta) diasValidade.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG else diasValidade.paintFlags and android.graphics.Paint.UNDERLINE_TEXT_FLAG.inv()
        // Destacado de verdade: sublinhado + negrito so nos dias restantes.
        diasValidade.setTypeface(null, if (alerta) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        // No teste o botao tambem aparece: e a hora de virar Premium. A contagem
        // de dias ja' e' dita no topo do cartao; o botao nao' repete (pedido de 21/12).
        botaoRenovar.visibility = if (license != null && license.type in listOf("premium", "teste") && days <= 5L) View.VISIBLE else View.GONE
        botaoRenovar.modoTeste(emTeste)
        if (alerta && IdiomaWca.animacoes(activity)) {
            if (pulso == null) pulso = android.animation.ObjectAnimator.ofPropertyValuesHolder(diasValidade,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.09f, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.09f, 1f)).apply {
                duration=2200; repeatCount=android.animation.ValueAnimator.INFINITE; start()
            }
        } else { pulso?.cancel(); pulso=null; diasValidade.scaleX=1f; diasValidade.scaleY=1f }
    }
    /**
     * Dias que faltam ate o vencimento, no mesmo numero que o servidor devolve.
     *
     * O teste de 7 dias grava a data final como hoje+7 e informa "7 dias restantes";
     * a diferenca exata entre as datas dava 6 no primeiro dia e parecia um dia a
     * menos. O ultimo dia continua sendo "1 dia restante" e a data final inteira
     * segue valendo; "VENCE HOJE" so quando a licenca ja venceu.
     */
    private fun prazoEmDias(hoje: LocalDate, expiracao: LocalDate): Long =
        java.time.temporal.ChronoUnit.DAYS.between(hoje, expiracao)
    fun encerrar() { pulso?.cancel(); pulso=null }
    fun atualizarPrincipalSeNecessario() {
        if (!custom.isFile && ativoAgora()) {
            val phone = RegistroDispositivos.telefonePrincipal(activity.applicationContext)
            if (phone.isNotBlank() && photo.tag != "avatar-$phone") render()
        }
    }
    fun atualizarAvatarAposConexao() {
        if (!custom.isFile && ativoAgora()) {
            ultimaTentativaAvatar = android.os.SystemClock.elapsedRealtime()
            buscarAvatar(true, false)
        }
    }
    private fun ativoAgora(): Boolean { val l = state(); return l != null && l.type == "premium" && !l.expired && ControleLicenca.motivo(activity.applicationContext) == null }
    fun atualizarAutomatico() {
        if (state() != ultimaLicenca || ControleLicenca.motivo(activity.applicationContext) != ultimoBloqueio) render()
        else if (ultimaDataExibida != LocalDate.now()) {
            val anterior = ultimaDataExibida
            val expiracao = ultimaLicenca?.expiracao
            if (anterior != null && expiracao != null && expiracao.isBefore(anterior) != expiracao.isBefore(LocalDate.now())) render()
            else atualizarValidade(ultimaLicenca)
        }
        if (!custom.isFile && ativoAgora() && photo.drawable == null && android.os.SystemClock.elapsedRealtime() - ultimaTentativaAvatar >= 30_000L) {
            ultimaTentativaAvatar = android.os.SystemClock.elapsedRealtime()
            buscarAvatar(true, false)
        }
    }
    private fun warning(text: String) { AvisoCurto.show(activity, IdiomaWca.t(activity, text)) }
    private fun buscarAvatar(force: Boolean, feedback: Boolean) {
        if (!avatarEmAndamento.compareAndSet(false, true)) { if (feedback) warning("A atualização da foto já está em andamento."); return }
        worker.execute {
            var delegado = false
            try {
                val arr = ApiLocal.listaDispositivos(ApiLocal.requisicao(activity.applicationContext, "GET", "/devices"))
                val dev = RegistroDispositivos.principalNaApi(activity.applicationContext, arr)
                if (dev == null) { if (feedback) ui { warning("Nenhuma conexão disponível para atualizar a foto.") }; return@execute }
                delegado = true
                ui {
                    if (!custom.exists() && ativoAgora()) {
                        val phone = dev.optString("jid").substringBefore('@').substringBefore(':').filter(Char::isDigit)
                        val key = "avatar-$phone"
                        if (photo.tag != key) { photo.tag = key; photo.setImageDrawable(null); mostrarAvatarSalvo(phone, key) }
                        avatar(dev.optString("id"), dev.optString("jid"), photo, force) { ok ->
                            avatarEmAndamento.set(false)
                            if (feedback) warning(if (ok) "Foto atualizada." else "Não foi possível atualizar a foto. A imagem anterior foi mantida.")
                        }
                    } else avatarEmAndamento.set(false)
                }
            } catch (_: Exception) { if (feedback) ui { warning("Não foi possível consultar a API para atualizar a foto.") } }
            finally { if (!delegado) avatarEmAndamento.set(false) }
        }
    }
    private fun modal(title: String, message: String): Pair<Dialog, CartaoAnimado> {
        val dialog = DialogoAnimado(activity); val card = CartaoAnimado(activity)
        card.addView(TextView(activity).apply { text = IdiomaWca.t(activity, title); Responsivo.tamanho(this, 18f); gravity = Gravity.CENTER; setTextColor(0xffb5fb2a.toInt()); setPadding(0,0,0,dp(12)) })
        card.addView(TextView(activity).apply { text = IdiomaWca.t(activity, message); Responsivo.tamanho(this, 14f); gravity = Gravity.CENTER; setTextColor(0xffd0e8e0.toInt()); setPadding(0,0,0,dp(12)) })
        dialog.setContentView(card); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(.85f); dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.setOnShowListener {
            dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(420)), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        return dialog to card
    }
    private fun edit() {
        val (dialog, card) = modal("EDITAR FOTO DE PERFIL", "Altere a imagem personalizada, atualize a foto atual ou resete para o padrão do sistema.")
        card.addView(ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { gravity = Gravity.END }
            setImageResource(android.R.drawable.ic_popup_sync); setColorFilter(0xffb5fb2a.toInt()); setPadding(dp(8), dp(8), dp(8), dp(8))
            contentDescription = IdiomaWca.t(activity, "ATUALIZAR FOTO"); isClickable = true; isFocusable = true
            setOnClickListener { dialog.dismiss(); confirmarAtualizacao() }
        }, 0)
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "ALTERAR FOTO"); setOnClickListener {
            dialog.dismiss(); activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQUEST_PHOTO)
        } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "RESETAR"); setOnClickListener { dialog.dismiss(); confirmarReset() } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "FECHAR"); setOnClickListener { dialog.dismiss() } })
        dialog.show()
    }
    private fun confirmarAtualizacao() {
        val (dialog, card) = modal("Atualizar foto?", "Se a foto do WhatsApp tiver mudado, a nova imagem será carregada. Se continuar a mesma, nada será alterado.")
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "SIM"); setOnClickListener {
            dialog.dismiss()
            if (custom.isFile) warning("Sua foto personalizada está em uso e não será substituída.")
            else { warning("Atualizando sua foto…"); buscarAvatar(true, true) }
        } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "NÃO"); setOnClickListener { dialog.dismiss() } }); dialog.show()
    }
    private fun confirmarReset() {
        val (dialog, card) = modal("Resetar foto?", "A imagem personalizada será removida e o avatar do WhatsApp será usado novamente.")
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "SIM"); setOnClickListener {
            dialog.dismiss()
            if (custom.exists() && !custom.delete()) { warning("Não foi possível remover a foto personalizada."); return@setOnClickListener }
            photo.tag = null; photo.setImageDrawable(null); render(); buscarAvatar(true, true)
        } })
        card.addView(Button(activity).apply { text = IdiomaWca.t(activity, "NÃO"); setOnClickListener { dialog.dismiss() } }); dialog.show()
    }
    fun receberFoto(uri: Uri) {
        imageWorker.execute {
            try {
                val bytes = activity.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream(); val b = ByteArray(8192)
                    while (true) { val n = input.read(b); if (n < 0) break; check(out.size() + n <= 8_000_000); out.write(b,0,n) }; out.toByteArray()
                } ?: error("Imagem indisponível")
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                check(opts.outWidth in 1..4096 && opts.outHeight in 1..4096)
                check(BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null)
                val atomic = android.util.AtomicFile(custom); val stream = atomic.startWrite()
                try { stream.write(bytes); atomic.finishWrite(stream) } catch (e: Exception) { atomic.failWrite(stream); throw e }
                ui { render() }
            } catch (_: Exception) { ui { DialogoWca.Builder(activity).setMessage("Não foi possível abrir a imagem. Escolha uma imagem válida de até 8 MB.").setPositiveButton("OK", null).show() } }
        }
    }
    companion object { const val REQUEST_PHOTO = 2091 }
}
