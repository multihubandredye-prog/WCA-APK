package com.wca.independente

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Instalação da própria atualização, com download e progresso.
 *
 * O APK vai direto para uma sessão do PackageInstaller: nada fica salvo em
 * pasta pública e o Android confere a assinatura na hora de instalar (um APK
 * adulterado simplesmente não instala). O usuário só vê a tela de confirmação
 * do sistema e toca em INSTALAR.
 *
 * Só o aplicativo se atualiza por aqui. A API tem release própria e continua
 * sendo preparada pelo fluxo que já existe (Preparacao), com os dois binários
 * conferidos por sha256.
 */
object InstaladorAtualizacao {
    const val PREF = "atualizacao_instalacao"
    const val CHAVE_PENDENTE = "resultado_pendente"
    const val CHAVE_OK = "resultado_ok"
    const val CHAVE_MENSAGEM = "resultado_mensagem"

    private const val LIMITE = 300 * 1024 * 1024
    private val hostsAprovados = setOf(
        "api.github.com", "github.com",
        "release-assets.githubusercontent.com", "objects.githubusercontent.com"
    )

    /** O Android só deixa instalar se esta opção estiver liberada para o app. */
    fun podeInstalar(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) true
        else context.packageManager.canRequestPackageInstalls()
    }.getOrDefault(false)

    /** Abre a tela do Android que libera "instalar apps desta origem". */
    fun abrirPermissao(context: Context) {
        runCatching {
            val destino = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            else Intent(Settings.ACTION_SECURITY_SETTINGS)
            destino.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(destino)
        }
    }

    /** Resultado da última instalação, entregue à tela quando o app volta. */
    fun resultadoPendente(context: Context): Pair<Boolean, String>? {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!p.getBoolean(CHAVE_PENDENTE, false)) return null
        val ok = p.getBoolean(CHAVE_OK, false)
        val texto = p.getString(CHAVE_MENSAGEM, "").orEmpty()
        p.edit().clear().apply()
        return ok to texto
    }

    private fun aprovado(url: URL): Boolean =
        url.protocol == "https" && url.host?.lowercase() in hostsAprovados

    /** Segue redirecionamento à mão: o GitHub entrega o arquivo num endereço assinado. */
    private fun abrir(endereco: String): HttpURLConnection {
        var url = URL(endereco)
        for (salto in 0..4) {
            check(aprovado(url)) { "Endereço de download não permitido." }
            val conexao = url.openConnection() as HttpURLConnection
            conexao.connectTimeout = 15000
            conexao.readTimeout = 30000
            conexao.instanceFollowRedirects = false
            conexao.setRequestProperty("Accept", "application/octet-stream")
            conexao.setRequestProperty("User-Agent", "WCA-APK")
            val codigo = conexao.responseCode
            if (codigo in 300..399) {
                val destino = conexao.getHeaderField("Location")
                conexao.disconnect()
                check(!destino.isNullOrBlank()) { "Redirecionamento sem destino." }
                url = URL(url, destino)
                continue
            }
            check(codigo in 200..299) { "O servidor respondeu $codigo." }
            return conexao
        }
        throw IllegalStateException("Redirecionamentos demais.")
    }

    /**
     * Baixa o APK para a sessão de instalação. `progresso` recebe 0..100 e é
     * chamado poucas vezes (a cada 5%), direto da thread de trabalho: quem usa
     * decide como voltar para a tela.
     */
    fun baixarEInstalar(context: Context, endereco: String, tamanho: Long, progresso: (Int) -> Unit) {
        val app = context.applicationContext
        if (!podeInstalar(app)) throw IllegalStateException("INSTALAR_SEM_PERMISSAO")
        var sessao: PackageInstaller.Session? = null
        try {
            progresso(0)
            val gerenciador = app.packageManager.packageInstaller
            val parametros = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            parametros.setAppPackageName(app.packageName)
            val id = gerenciador.createSession(parametros)
            sessao = gerenciador.openSession(id)

            val saida = sessao.openWrite("wca-atualizacao", 0, if (tamanho in 1..LIMITE.toLong()) tamanho else -1)
            val conexao = abrir(endereco)
            val entrada = conexao.inputStream
            val total = if (tamanho > 0) tamanho else conexao.contentLengthLong
            val buffer = ByteArray(64 * 1024)
            var enviados = 0L
            var ultimoPasso = -1
            while (true) {
                val lidos = entrada.read(buffer)
                if (lidos < 0) break
                saida.write(buffer, 0, lidos)
                enviados += lidos
                check(enviados <= LIMITE) { "Arquivo maior que o esperado." }
                if (total > 0) {
                    val pct = ((enviados * 100) / total).toInt().coerceIn(0, 100)
                    if (pct / 5 != ultimoPasso / 5) { progresso(pct); ultimoPasso = pct }
                }
            }
            entrada.close(); conexao.disconnect()
            sessao.fsync(saida); saida.close()
            progresso(100)

            // O PackageInstaller exige PendingIntent MUTÁVEL, e o Android 14+ só
            // aceita mutável com Intent explícito: daí o receptor declarado no
            // manifesto. É ele que abre a tela de confirmação do sistema.
            val intencao = Intent(app, InstalacaoReceiver::class.java)
            val sinalizadores = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.app.PendingIntent.FLAG_MUTABLE else 0)
            val pendente = android.app.PendingIntent.getBroadcast(app, id, intencao, sinalizadores)
            sessao.commit(pendente.intentSender)
            sessao = null
        } catch (erro: Throwable) {
            runCatching { sessao?.abandon() }
            throw erro
        }
    }
}

/** Resultado da instalação: guarda o desfecho e abre a tela de confirmação do Android. */
class InstalacaoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val estado = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val mensagem = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (estado) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val proxima = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") (intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent)
                if (proxima == null) {
                    salvar(context, false, "O Android não abriu a tela de instalação.")
                    return
                }
                proxima.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(proxima) }
                    .onFailure { salvar(context, false, "Não foi possível abrir a tela de instalação.") }
            }
            PackageInstaller.STATUS_SUCCESS -> salvar(context, true, "Aplicativo atualizado.")
            else -> salvar(context, false, mensagem.ifBlank { "A instalação não foi concluída." })
        }
    }

    private fun salvar(context: Context, ok: Boolean, mensagem: String) {
        context.getSharedPreferences(InstaladorAtualizacao.PREF, Context.MODE_PRIVATE).edit()
            .putBoolean(InstaladorAtualizacao.CHAVE_PENDENTE, true)
            .putBoolean(InstaladorAtualizacao.CHAVE_OK, ok)
            .putString(InstaladorAtualizacao.CHAVE_MENSAGEM, mensagem)
            .apply()
    }
}
