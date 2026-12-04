package com.wca.independente

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build

/** Somente a notificação contínua do serviço; não cria um segundo aviso. */
object Notificacoes {
    private const val CHANNEL = "wca_api_foreground"
    fun manager(activity: Activity) = activity.getSystemService(NotificationManager::class.java)
    fun preparar(activity: Activity) {
        val channel = NotificationChannel(CHANNEL, "API WCA em execução", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Informa o estado do serviço da API local."
        manager(activity).createNotificationChannel(channel)
    }
    fun ativadas(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val m = manager(activity)
        return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
}
