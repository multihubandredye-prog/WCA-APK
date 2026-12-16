package com.wca.independente

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Mantém o processo do aplicativo em primeiro plano enquanto a API estiver solicitada. */
class ServicoApi : Service() {
    private val executor = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var encerrando = false
    private var falhas = 0
    private var proximaTentativa = 0L
    private val channel = "wca_api_foreground"
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "API WCA em execução", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(3001, notificacao("Preparando monitoramento da API…"))
        runCatching { ControleLicenca.agendar(applicationContext) }
        executor.execute { runCatching { ControleLicenca.verificarSeDevido(applicationContext) } }
        executor.scheduleWithFixedDelay({ monitorar() }, 0, 30, TimeUnit.SECONDS)
    }
    private fun notificacao(texto: String): Notification {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val abrir = PendingIntent.getActivity(this, 3001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_notificacao_wca)
            .setContentTitle("WCA · API local").setContentText(texto).setContentIntent(abrir)
            .setOngoing(true).setOnlyAlertOnce(true).build()
    }
    private fun monitorar() {
        if (encerrando || getSharedPreferences("api_local", MODE_PRIVATE).getBoolean("wca_pausado", false)) return
        try {
            // 16/12, 20:55: licenca vencida nao e' mais motivo para nao monitorar nada. O servico
            // sobe e mantem a API, e o bloqueio aparece so' como aviso -- quem tem a licenca
            // expirada ainda precisa do aplicativo funcionando para cadastrar o numero e renovar.
            val bloqueio = ControleLicenca.aplicar(applicationContext)
            var estado = ApiLocal.status(applicationContext)
            if (estado.startsWith("API OFFLINE") && android.os.SystemClock.elapsedRealtime() >= proximaTentativa) {
                estado = ApiLocal.iniciar(applicationContext) { }
                if (estado.startsWith("API ONLINE")) { falhas = 0; proximaTentativa = 0L }
                else { falhas++; proximaTentativa = android.os.SystemClock.elapsedRealtime() + minOf(300_000L, 30_000L * (1L shl minOf(falhas - 1, 3))) }
            } else if (estado.startsWith("API ONLINE")) falhas = 0
            val texto = when {
                // A API esta no ar e mesmo assim nada sai: a notificacao tem de dizer isso, ou o
                // "API online" vira a mentira que a tela virou no print de 20:31.
                estado.startsWith("API ONLINE") && bloqueio != null -> "API online; renove a licença para enviar."
                estado.startsWith("API ONLINE") -> "API online. Toque para abrir o WCA."
                falhas >= 3 -> "API indisponível; nova tentativa em breve."
                else -> "API indisponível; verificando novamente."
            }
            getSystemService(NotificationManager::class.java).notify(3001, notificacao(IdiomaWca.t(applicationContext, texto)))
        } catch (_: Exception) { falhas++ }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { encerrando = true; executor.shutdownNow(); super.onDestroy() }
    companion object {
        /** Chamado apenas quando o usuário inicia a API com a tela aberta. */
        fun iniciar(context: android.content.Context) {
            val intent = Intent(context, ServicoApi::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
