package com.wca.independente

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.app.Notification
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Lembrete de fim de licença.
 *
 * A partir de 5 dias restantes, avisa a cada 2 horas com uma notificação. Clicar
 * nela abre o aplicativo já na tela de renovação. Vale para o Premium (vencimento
 * da assinatura) e para o teste de 7 dias.
 *
 * As notificações nunca são agendadas em duplicidade: cada vez que o lembrete é
 * recalculado, o anterior é cancelado antes.
 */
object LembreteLicenca {
    private const val CANAL = "wca_licenca_aviso"
    private const val AVISO = 30707
    private const val ALARME = 30708
    const val DIAS_DE_AVISO = 5L
    private const val INTERVALO_MS = 2L * 60 * 60 * 1000

    fun hoje(): LocalDate = LocalDate.now()

    /** Dias inteiros até a data final; negativo quando já venceu. */
    fun diasRestantes(expiracao: LocalDate): Long = ChronoUnit.DAYS.between(hoje(), expiracao)

    /** Data no formato usado nas mensagens (dd/MM). */
    fun dataCurta(expiracao: LocalDate): String =
        expiracao.format(DateTimeFormatter.ofPattern("dd/MM"))

    /**
     * Texto do aviso. Curto, explicativo e no mesmo tom do restante do aplicativo.
     * `premium` muda apenas o "o que acontece" quando o prazo termina.
     */
    fun mensagem(context: Context, dias: Long, expiracao: LocalDate, premium: Boolean): String {
        // Notificacao e' montada fora da tela: a traducao precisa ser explicita.
        val quando = when {
            dias < 0L -> IdiomaWca.t(context, "A licença venceu em") + " ${dataCurta(expiracao)}."
            dias == 0L -> IdiomaWca.t(context, "A licença vence hoje") + " (${dataCurta(expiracao)})."
            dias == 1L -> IdiomaWca.t(context, "Falta 1 dia para a licença vencer, em") + " ${dataCurta(expiracao)}."
            else -> IdiomaWca.t(context, "Faltam") + " $dias " + IdiomaWca.t(context, "dias para a licença vencer, em") + " ${dataCurta(expiracao)}."
        }
        val consequencia = if (premium)
            IdiomaWca.t(context, "Renove para manter o acesso sem interrupção.")
        else
            IdiomaWca.t(context, "Ative o Premium para continuar usando depois dessa data.")
        return "$quando $consequencia"
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun canalCriado(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CANAL, "Aviso de licença", NotificationManager.IMPORTANCE_DEFAULT)
        canal.description = "Avisa quando faltam 5 dias ou menos para a licença vencer."
        manager(context).createNotificationChannel(canal)
    }

    private fun pendenteAbrirRenovacao(context: Context): PendingIntent {
        val abrir = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ABRIR_RENOVACAO, true)
        return PendingIntent.getActivity(context, AVISO, abrir, sinalizador())
    }

    private fun sinalizador(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT

    fun notificacoesPermitidas(context: Context): Boolean {
        val m = manager(context) ?: return false
        if (!m.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = m.getNotificationChannel(CANAL) ?: return false
            return canal.importance != NotificationManager.IMPORTANCE_NONE
        }
        return true
    }

    /** Cancela tudo: usado quando a licença é renovada ou quando falta mais de 5 dias. */
    fun cancelar(context: Context) {
        runCatching { manager(context).cancel(AVISO) }
        val alarme = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            alarme.cancel(PendingIntent.getBroadcast(context, ALARME,
                Intent(context, LembreteLicencaReceiver::class.java), sinalizador()))
        }
    }

    /** Mostra a notificação agora, com os dias que faltam. */
    fun avisar(context: Context, dias: Long, expiracao: LocalDate, premium: Boolean) {
        if (!notificacoesPermitidas(context)) return
        canalCriado(context)
        val titulo = IdiomaWca.t(context, if (premium) "WCA · assinatura a vencer" else "WCA · teste a vencer")
        val texto = mensagem(context, dias, expiracao, premium)
        // API nativa do Android: o projeto não usa AndroidX em nenhum módulo.
        val construtor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, CANAL)
        else
            @Suppress("DEPRECATION") Notification.Builder(context)
        val notificacao = construtor
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(@Suppress("DEPRECATION") Notification.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(pendenteAbrirRenovacao(context))
            .build()
        runCatching { manager(context).notify(AVISO, notificacao) }
    }

    /**
     * Recalcula o lembrete: agenda o próximo aviso ou cancela quando não há o que
     * avisar. Seguro para chamar quantas vezes quiser.
     */
    @Synchronized
    fun reagendar(context: Context) {
        val licenca = runCatching { LicencaLocal.atual(context) }.getOrNull() ?: return cancelar(context)
        val dias = diasRestantes(licenca.expiracao)
        if (dias > DIAS_DE_AVISO) return cancelar(context)
        val premium = licenca.tipo == "premium"
        // Já avisa na hora em que entra na faixa, sem esperar as duas horas.
        avisar(context, dias, licenca.expiracao, premium)
        agendar(context)
    }

    private fun agendar(context: Context) {
        val alarme = context.getSystemService(AlarmManager::class.java) ?: return
        val quando = System.currentTimeMillis() + INTERVALO_MS
        val destino = PendingIntent.getBroadcast(context, ALARME,
            Intent(context, LembreteLicencaReceiver::class.java), sinalizador())
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                alarme.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, destino)
            else
                alarme.set(AlarmManager.RTC_WAKEUP, quando, destino)
        }
    }

    /** Reagenda a partir de uma nova validade (renovação confirmada). */
    fun aoRenovar(context: Context) {
        cancelar(context)
        reagendar(context)
    }
}

/** Recebe o alarme de 2 em 2 horas e republica o aviso. */
class LembreteLicencaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            LembreteLicenca.reagendar(context)
            return
        }
        val licenca = runCatching { LicencaLocal.atual(context) }.getOrNull() ?: return
        val dias = LembreteLicenca.diasRestantes(licenca.expiracao)
        if (dias > LembreteLicenca.DIAS_DE_AVISO) { LembreteLicenca.cancelar(context); return }
        LembreteLicenca.avisar(context, dias, licenca.expiracao, licenca.tipo == "premium")
        // A cada disparo do alarme, o próximo é reagendado.
        LembreteLicenca.reagendar(context)
    }
}
