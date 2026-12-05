package com.wca.independente.tarefas

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.wca.independente.R
import java.util.concurrent.Executors

/** Executa uma ocorrência no processo em primeiro plano; não repete resultado incerto. */
class ServicoAgenda:Service() {
    private val fila=Executors.newSingleThreadExecutor()
    override fun onCreate() {
        super.onCreate();val canal="wca_agenda";getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(canal,"Tarefas agendadas",NotificationManager.IMPORTANCE_LOW))
        startForeground(3003,Notification.Builder(this,canal).setSmallIcon(R.drawable.ic_notificacao_wca).setContentTitle("WCA").setContentText("Executando tarefa agendada").build())
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        val id=intent?.getStringExtra("id");val rev=intent?.getStringExtra("rev");val quando=intent?.getLongExtra("quando",0) ?: 0
        fila.execute { try { if(id!=null && rev!=null) runCatching { GerenciadorFluxos.processarAgendado(applicationContext,id,rev,quando) } } finally { stopSelf(startId) } }
        return START_NOT_STICKY
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onDestroy(){fila.shutdown();super.onDestroy()}
    companion object {
        fun iniciar(c:Context,id:String,rev:String,quando:Long) { c.startForegroundService(Intent(c,ServicoAgenda::class.java).putExtra("id",id).putExtra("rev",rev).putExtra("quando",quando)) }
    }
}
