package com.wca.independente

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Notificação de atualização disponível.
 *
 * Mesma mecânica do aviso de licença: um alarme acorda o aplicativo de tempos em
 * tempos e consulta o GitHub no máximo uma vez por hora. Ao tocar na notificação,
 * o aplicativo abre com o aviso de atualização na tela.
 */
object NotificacaoAtualizacao {
    private const val CANAL = "wca_atualizacoes"
    private const val AVISO = 30720
    private const val ALARME = 30721
    private const val AVISO_PORTA = 30722
    const val INTERVALO_MS = 60L * 60 * 1000

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun canalCriado(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CANAL, "Atualizações do WCA", NotificationManager.IMPORTANCE_DEFAULT)
        canal.description = "Avisa quando houver uma versão nova do aplicativo ou da API."
        manager(context).createNotificationChannel(canal)
    }

    private fun sinalizador(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT

    fun permitido(context: Context): Boolean {
        val m = manager(context) ?: return false
        if (!m.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val c = m.getNotificationChannel(CANAL) ?: return false
            return c.importance != NotificationManager.IMPORTANCE_NONE
        }
        return true
    }

    fun mostrar(context: Context, titulo: String, texto: String) {
        if (!permitido(context)) return
        canalCriado(context)
        val abrir = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ABRIR_ATUALIZACOES, true)
        val destino = PendingIntent.getActivity(context, AVISO, abrir, sinalizador())
        val construtor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, CANAL) else @Suppress("DEPRECATION") Notification.Builder(context)
        val n = construtor
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(@Suppress("DEPRECATION") Notification.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(destino)
            .build()
        runCatching { manager(context).notify(AVISO, n) }
    }

    /**
     * Aviso de que a API do aplicativo subiu em outra porta (16/12, pedido do usuario).
     *
     * Quando a porta configurada esta' ocupada -- por exemplo pela API do projeto Tasker --,
     * o aplicativo usa a seguinte livre e esta notificacao diz qual ficou valendo, para ele
     * saber onde conectar. Usa ID proprio para nao apagar a notificacao de atualizacao.
     */
    fun mostrarPorta(context: Context, pedida: Int, efetiva: Int) {
        if (!permitido(context)) return
        canalCriado(context)
        val abrir = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val destino = PendingIntent.getActivity(context, AVISO_PORTA, abrir, sinalizador())
        val construtor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, CANAL) else @Suppress("DEPRECATION") Notification.Builder(context)
        val texto = IdiomaWca.t(context, "A porta configurada estava em uso por outra execução. Nada de fora do aplicativo foi alterado.") +
            " (porta $efetiva, a $pedida estava em uso)"
        val n = construtor
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(IdiomaWca.t(context, "API do aplicativo iniciada na porta seguinte livre"))
            .setContentText(texto)
            .setStyle(@Suppress("DEPRECATION") Notification.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(destino)
            .build()
        runCatching { manager(context).notify(AVISO_PORTA, n) }
    }

    fun cancelar(context: Context) {
        runCatching { manager(context).cancel(AVISO) }
        val alarme = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            alarme.cancel(PendingIntent.getBroadcast(context, ALARME,
                Intent(context, AtualizacaoReceiver::class.java), sinalizador()))
        }
    }

    /** Agenda a próxima verificação (uma hora depois). */
    fun agendar(context: Context) {
        val alarme = context.getSystemService(AlarmManager::class.java) ?: return
        val quando = System.currentTimeMillis() + INTERVALO_MS
        val destino = PendingIntent.getBroadcast(context, ALARME,
            Intent(context, AtualizacaoReceiver::class.java), sinalizador())
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                alarme.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, destino)
            else alarme.set(AlarmManager.RTC_WAKEUP, quando, destino)
        }
    }

    /** Verifica agora (em segundo plano) e mantém o alarme da próxima hora. */
    fun verificarAgora(context: Context, forcar: Boolean = false) {
        val app = context.applicationContext
        Thread {
            runCatching {
                val n = Atualizacoes.verificar(app, forcar)
                if (n != null) Atualizacoes.avisarSeNovo(app, n)
            }
            agendar(app)
        }.start()
    }
}

/** Recebe o alarme de uma hora e verifica as atualizações. */
class AtualizacaoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            NotificacaoAtualizacao.agendar(context)
            return
        }
        NotificacaoAtualizacao.verificarAgora(context)
    }
}
