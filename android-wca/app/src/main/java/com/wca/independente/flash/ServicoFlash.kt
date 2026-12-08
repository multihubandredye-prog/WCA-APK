package com.wca.independente.flash

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

/**
 * Abre o cartão do Flash a partir do toque na notificação.
 *
 * Por que um serviço, e não a tela do WCA: desde o Android 10 o sistema bloqueia
 * abrir uma Activity a partir do segundo plano, e quando o usuário toca no aviso
 * o processo do app pode ter acabado de nascer. O serviço não sofre essa
 * restrição, então o cartão flutuante aparece mesmo com o WCA fechado — em cima
 * do WhatsApp, com contagem regressiva, arrastável e redimensionável.
 *
 * O serviço vive só enquanto o cartão está na tela: conta o tempo e se encerra.
 */
class ServicoFlash : Service() {
    private val tempo = android.os.Handler(android.os.Looper.getMainLooper())
    private var fechando = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Serviço em primeiro plano: o Android 8+ exige o aviso e, com ele, não
        // congela o processo no meio da contagem. O cartão é a própria janela.
        runCatching {
            val canal = android.app.NotificationChannel(
                CANAL_SERVICO, "Flash de teste na tela",
                android.app.NotificationManager.IMPORTANCE_LOW
            )
            canal.description = "Mantém o cartão do Flash visível sobre outros aplicativos."
            canal.setShowBadge(false)
            if (Build.VERSION.SDK_INT >= 26) {
                getSystemService(android.app.NotificationManager::class.java)?.createNotificationChannel(canal)
            }
            val aviso = android.app.Notification.Builder(this, CANAL_SERVICO)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Flash de teste")
                .setContentText("Mostrando o último evento recebido.")
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID_SERVICO, aviso, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(ID_SERVICO, aviso)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val chave = intent?.getStringExtra(FlashEventos.EXTRA_CHAVE).orEmpty()
        val dispensado = intent?.getBooleanExtra(FlashEventos.EXTRA_DISPENSADO, false) == true
        if (dispensado) {
            // O usuário dispensou o aviso antes do tempo: a fila segue.
            FlashEventos.avisoDispensado(this, chave)
            encerrar()
            return START_NOT_STICKY
        }
        val cartao = FlashEventos.cartaoGuardado(this, chave)
        if (cartao == null || !JanelaFlash.disponivel(this)) {
            // Sem permissão de sobreposição: abre a tela do WCA, que ainda mostra o
            // cartão (é um toque do usuário, então a abertura é permitida).
            runCatching {
                startActivity(
                    Intent(this, com.wca.independente.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(com.wca.independente.MainActivity.EXTRA_FLASH, 1)
                )
            }
            encerrar()
            return START_NOT_STICKY
        }
        if (JanelaFlash.ativa()) {
            // Já existe um cartão na tela; o próximo entra quando ele sair.
            encerrar()
            return START_NOT_STICKY
        }
        val abriu = JanelaFlash.abrir(this, cartao) {
            // Terminou o tempo (ou o usuário fechou): a fila segue na hora. Se
            // outro cartão já subiu, este serviço continua de pé para ele.
            FlashEventos.concluido(this, cartao)
            if (!JanelaFlash.ativa()) encerrar()
        }
        if (!abriu) encerrar()
        return START_NOT_STICKY
    }

    private fun encerrar() {
        if (fechando) return
        fechando = true
        tempo.removeCallbacksAndMessages(null)
        JanelaFlash.fechar(this, avisando = false)
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        tempo.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val CANAL_SERVICO = "wca_flash_janela"
        private const val ID_SERVICO = 1991

        fun iniciar(c: Context) {
            val intent = Intent(c, ServicoFlash::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(intent) else c.startService(intent)
            }
        }
    }
}
