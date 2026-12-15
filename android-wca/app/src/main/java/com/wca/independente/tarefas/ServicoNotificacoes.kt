package com.wca.independente.tarefas

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Escuta as notificações do aparelho (gatilho NOTIFICACAO, 15/12).
 *
 * O Android só entrega as notificações a este serviço depois que a pessoa libera o
 * Ajustes > Aplicativos > Acesso especial > Aplicativos de notificação. Enquanto ela
 * não libera, nada aqui roda: o editor diz isso na cara do seletor de aplicativo em
 * vez de deixar o perfil silenciosamente sem funcionar.
 *
 * Regras desta porta:
 *  - a notificação do próprio WCA fica de fora (a fila de mensagens e o flash de teste
 *    postam no aparelho; um perfil não pode se acionar a si mesmo por aqui);
 *  - notificação persistente fica de fora; conteúdo repetido desce marcado como
 *    update (nova=false), e quem decide usar isso é o gatilho do perfil;
 *  - nada é gravado nem enviado daqui: só o mapa de campos vai para o motor, que decide
 *    se algum perfil casa com ele. Nenhum dado de notificação sai do aparelho.
 */
class ServicoNotificacoes : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        val app = applicationContext
        if (n.packageName == app.packageName) return
        val campos = runCatching { NotificacoesApp.campos(app, n) }.getOrNull() ?: return
        if (NotificacoesApp.persistente(n)) return
        // A marca "nova" nao descarta o aviso aqui: ela segue no mapa para o motor decidir,
        // gatilho por gatilho -- quem desligou "so' notificacoes novas" quer ser acionado
        // tambem pelo update. O carimbo do update e' a hora da chegada: o do re-poste seria o
        // mesmo postTime do aviso anterior e a reserva do banco chamaria aquilo de duplicado.
        val nova = NotificacoesApp.nova(campos)
        val enviado = if (nova) campos + mapOf("nova" to "true")
            else campos + mapOf("nova" to "false", "carimbo" to System.currentTimeMillis().toString())
        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) {} }
    }

    /** Removida não aciona nada na primeira fatia; apagar da memória fica para depois. */
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}
}
