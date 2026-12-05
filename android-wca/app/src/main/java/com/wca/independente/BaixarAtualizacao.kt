package com.wca.independente

import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.util.concurrent.ExecutorService

/**
 * Janela de download da atualização, no mesmo espírito da tela do NOTAS-GL:
 * o usuário vê o progresso em tempo real e, ao terminar, o Android abre a
 * tela de instalação — ele só toca em INSTALAR.
 *
 * Se o app ainda não tem permissão para instalar por conta própria, a janela
 * manda o usuário para a tela do Android que libera isso e volta ao ponto em
 * que estava quando ele retorna.
 */
class BaixarAtualizacao(
    private val activity: Activity,
    private val worker: ExecutorService,
    private val versaoAtual: String,
    private val versaoNova: String
) {
    private val d = activity.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val verde = 0xffb5fb2a.toInt()
    private val cinza = 0xffa9c6b8.toInt()

    private val texto = TextView(activity).apply {
        textSize = 14f; setTextColor(cinza); gravity = Gravity.CENTER
    }
    private val barra = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100; progress = 0
        progressTintList = android.content.res.ColorStateList.valueOf(verde)
        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xff244553.toInt())
    }
    private val painel = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(4))
        addView(texto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(barra, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { topMargin = dp(14) })
    }

    private var dialogo: AlertDialog? = null
    private var baixando = false
    private var concluido = false

    private fun ui(bloco: () -> Unit) =
        activity.runOnUiThread { if (!activity.isDestroyed && !activity.isFinishing) bloco() }

    fun abrir() {
        if (dialogo?.isShowing == true) return
        barra.background = GradientDrawable().apply { cornerRadius = dp(6).toFloat() }
        texto.text = "Baixando a versão $versaoNova… 0%"
        barra.progress = 0
        baixando = false; concluido = false
        dialogo = AlertDialog.Builder(activity)
            .setTitle("Atualizar para $versaoNova")
            .setView(painel)
            .setNegativeButton("CANCELAR") { _, _ -> baixando = false }
            .setPositiveButton("BAIXAR E INSTALAR") { _, _ -> comecar() }
            .create()
        dialogo?.setOnDismissListener { baixando = false; emAndamento = false }
        emAndamento = true
        dialogo?.show()
        // Começa sozinho, como no NOTAS-GL: o toque extra era só o do botão.
        comecar()
    }

    /**
     * Retoma o download quando o app volta da tela de permissão do Android.
     *
     * Antes o usuário liberava a permissão, voltava e nada acontecia: a janela ficava
     * parada e só sair e entrar no app resolvia. Agora, se a janela está aberta e a
     * permissão já foi dada, o download continua sozinho.
     */
    fun aoVoltar() {
        if (baixando || concluido) return
        val aberta = dialogo?.isShowing == true
        val permitido = InstaladorAtualizacao.podeInstalar(activity)
        if (!aberta) {
            // A janela pode ter sido fechada pelo sistema enquanto a tela do Android
            // estava na frente; reabre e continua, em vez de deixar o usuário na mão.
            if (permitido) abrir()
            return
        }
        if (permitido) comecar()
    }

    companion object Estado {
        /** A janela de download está em andamento (para o app saber se deve retomar). */
        @Volatile
        var emAndamento = false

        /** Resultado da instalação, contado quando o app volta (o Android pode encerrá-lo). */
        fun mostrarResultado(activity: Activity) {
            val resultado = InstaladorAtualizacao.resultadoPendente(activity) ?: return
            if (resultado.first) return
            DialogoWca.Builder(activity).setTitle("Instalação não concluída")
                .setMessage(resultado.second.ifBlank { "O Android não concluiu a instalação." })
                .setPositiveButton("OK", null).show()
        }
    }

    private fun comecar() {
        if (baixando || concluido) return
        if (!InstaladorAtualizacao.podeInstalar(activity)) {
            texto.text = "Falta liberar “instalar apps desta origem”. Abrindo a tela do Android — quando você voltar, o download continua sozinho."
            barra.progress = 0
            InstaladorAtualizacao.abrirPermissao(activity)
            return
        }
        val destino = Atualizacoes.apkParaInstalar(activity)
        if (destino == null || destino.first.isBlank()) {
            texto.text = "Não encontrei o arquivo da versão $versaoNova no repositório."
            return
        }
        baixando = true
        texto.text = "Baixando a versão $versaoNova… 0%"
        barra.progress = 0
        worker.execute {
            val erro = runCatching {
                InstaladorAtualizacao.baixarEInstalar(activity.applicationContext, destino.first, destino.second) { pct ->
                    ui {
                        barra.progress = pct
                        texto.text = "Baixando a versão $versaoNova… $pct%"
                    }
                }
            }.exceptionOrNull()
            ui {
                baixando = false
                if (erro == null) {
                    concluido = true
                    texto.text = "Download concluído. Confirme a instalação na tela do Android."
                    barra.progress = 100
                    dialogo?.dismiss()
                } else if (erro.message == "INSTALAR_SEM_PERMISSAO") {
                    texto.text = "Falta liberar “instalar apps desta origem”. Abrindo a tela do Android — quando você voltar, o download continua sozinho."
                    InstaladorAtualizacao.abrirPermissao(activity)
                } else {
                    texto.text = "Não foi possível baixar agora. " + (erro.message ?: "Tente de novo.")
                    barra.progress = 0
                }
            }
        }
    }

}
