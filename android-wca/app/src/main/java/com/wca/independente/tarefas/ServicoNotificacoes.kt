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
        var adiado = false
        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) { codigo ->
            // Cada aviso que chega deixa uma linha na trilha do cartao do gatilho, com a
            // resposta do motor. E' o que responde "o WCA recebeu e nao fez nada" ou
            // "o Android nao entregou nada" -- hoje as duas coisas sao iguais na tela.
            // Com tempo de espera o primeiro codigo e' ADIADO; o que chega depois (a execucao
            // de verdade) substitui essa linha em vez de abrir uma segunda.
            NotificacoesApp.registrarAviso(app, campos, codigo, substituir = adiado)
            if (codigo == "ADIADO") adiado = true
        } }
    }

    /**
     * O Android so' chama este servico depois que a pessoa libera o acesso, e para de
     * chamar quando o APK e' atualizado -- o binder morre e nao volta sozinho. Marcar
     * a conexao aqui e' o que permite ao aplicativo ver a diferenca entre "acordo com
     * os Ajustes esta ligado" (Settings.Secure) e "o sistema esta entregando".
     */
    override fun onListenerConnected() {
        NotificacoesApp.marcarOuvinte(true)
    }

    override fun onListenerDisconnected() {
        NotificacoesApp.marcarOuvinte(false)
        // Sem isto o ouvinte fica morto ate' a pessoa desligar e ligar o acesso no
        // Ajustes (ou reiniciar o aparelho), que e' o relato classico pos-atualizacao.
        runCatching { NotificacoesApp.reconectar(applicationContext) }
    }

    /** Removida não aciona nada na primeira fatia; apagar da memória fica para depois. */
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}
}
