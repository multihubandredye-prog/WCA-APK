package com.wca.independente.tarefas

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/**
 * Notificação dos aplicativos do aparelho, para o gatilho NOTIFICACAO (15/12).
 *
 * O pedido no aparelho foi o do Tasker: "identificar notificação de algum aplicativo"
 * e acionar um perfil por ela. Duas coisas precisam existir para isso funcionar, e as
 * duas dependem de quem segura o telefone:
 *
 *  - o ACESSO ÀS NOTIFICAÇÕES, que o Android só entrega depois que a pessoa abre
 *    Ajustes > Aplicativos > Acesso especial > Aplicativos de notificação e escolhe o
 *    WCA. Não existe pedido de permissão programático aqui: o que existe é levar a
 *    pessoa até a tela.
 *  - a lista dos APLICATIVOS INSTALADOS, que no Android 11+ é filtrada pelo
 *    QUERY_ALL_PACKAGES. Aqui ela é limitada aos aplicativos que abrem alguma coisa
 *    (têm intent de lançamento): é o que a pessoa reconhece como "os meus apps", e a
 *    lista deixa de ter trezentos itens de serviço.
 *
 * Nada aqui decide se o perfil roda: isto traduz a notificação em campos (pacote, app,
 * título, texto, subtexto, linhas, categoria, carimbo) e diz se ela é nova. A
 * comparação com o gatilho está em MotorFluxo.notificacaoCasa.
 */
object NotificacoesApp {

    /** Os campos que chegam ao motor. Nomes curtos e estáveis: são o contrato. */
    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria", "carimbo")

    /** As variáveis que a pessoa escreve na tarefa: {notif_titulo}, {notif_app}... */
    val VARIAVEIS = mapOf(
        "notif_app" to "app", "notif_pacote" to "pacote", "notif_titulo" to "titulo",
        "notif_texto" to "texto", "notif_sub" to "subtexto", "notif_linhas" to "linhas",
        "notif_categoria" to "categoria", "notif_hora" to "carimbo",
    )

    /** O acesso às notificações está liberado para este aplicativo? */
    fun acessoLiberado(c: Context): Boolean = runCatching {
        // O ajuste seguro e' a fonte da verdade do proprio sistema (e o que
        // NotificationManagerCompat consulta por dentro -- este projeto nao tem
        // dependencia do androidx, entao a leitura aqui e' a unica caminho honesto).
        // Cada entrada vem como "pacote/.Classe" ou "pacote/classe completa".
        val salvos = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: ""
        salvos.split(":").any { it.substringBefore('/').trim() == c.packageName }
    }.getOrDefault(false)

    /** Leva a pessoa até a tela do Android onde o acesso é ligado. */
    fun abrirAcesso(c: Context): Boolean = runCatching {
        c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    /** Texto de um extra: nunca null, sempre cortado (vai para a tela e para o rascunho). */
    private fun texto(extra: Any?, limite: Int): String {
        if (extra == null) return ""
        val t = extra.toString().trim()
        return if (t.length > limite) t.substring(0, limite) else t
    }

    /**
     * Os campos de uma notificação postada.
     *
     * O "texto" preferido é o BIG_TEXT (a mensagem inteira de um chat, de um e-mail),
     * caindo para o EXTRA_TEXT quando o aplicativo não usa estilo grande. "linhas"
     * junta as linhas de uma conversa (MessagingStyle) ou a info line. `tag` e `id`
     * não são variáveis: são o que distingue duas notificações do mesmo app.
     */
    fun campos(c: Context, sbn: StatusBarNotification): Map<String, String> {
        val n = sbn.notification
        val ex = n.extras
        val pacote = sbn.packageName ?: ""
        val app = runCatching {
            val pm = c.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pacote, 0)).toString()
        }.getOrDefault(pacote)
        val grande = texto(ex?.get(Notification.EXTRA_BIG_TEXT), 2000)
        val curto = texto(ex?.get(Notification.EXTRA_TEXT), 2000)
        // EXTRA_INFO_LINE e' escondido no SDK (nao compila); o que existe publico e'
        // o texto de info do cartao -- e' a mesma linha curta que a pessoa ve.
        val info = texto(ex?.get(Notification.EXTRA_INFO_TEXT), 600)
        val linhas = runCatching {
            val pilha = ex?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            if (pilha != null && pilha.isNotEmpty()) pilha.joinToString("\n") { it.toString() } else info
        }.getOrDefault(info)
        return mapOf(
            "pacote" to pacote, "app" to texto(app, 120),
            "titulo" to texto(ex?.get(Notification.EXTRA_TITLE), 400),
            "texto" to (if (grande.isNotEmpty()) grande else curto),
            "subtexto" to texto(ex?.get(Notification.EXTRA_SUB_TEXT), 400),
            "linhas" to texto(linhas, 1200),
            "categoria" to texto(n.category, 60),
            "carimbo" to sbn.postTime.toString(),
            "tag" to (sbn.tag ?: ""), "id" to sbn.id.toString(),
        )
    }

    /**
     * Notificação persistente (serviço em execução, chamada em andamento, tocando
     * música) não é "notificação nova": é a mesma linha re-postada a cada tique. É o
     * que o Tasker chama de "Novos somente", e sem isto um perfil dispararia dezenas
     * de vezes sozinho.
     */
    fun persistente(sbn: StatusBarNotification): Boolean {
        val f = sbn.notification.flags
        return (f and Notification.FLAG_ONGOING_EVENT) != 0 || (f and Notification.FLAG_NO_CLEAR) != 0
    }

    /** Memória das últimas notificações entregues: 64 chaves, sem disco e sem fio. */
    private const val MEMORIA = 64
    private val vistas = LinkedHashMap<String, String>()

    /**
     * True na primeira vez que um conteúdo chega; false enquanto ele for o mesmo.
     *
     * O Android chama onNotificationPosted de novo a cada atualização do texto (um chat
     * que muda o resumo, um download que anda). A chave é o que distingue a origem
     * (pacote + tag + id) e o valor é o conteúdo visto por último ali.
     */
    fun nova(campos: Map<String, String>): Boolean = synchronized(vistas) {
        val chave = (campos["pacote"] ?: "") + "|" + (campos["tag"] ?: "") + "|" + (campos["id"] ?: "")
        val conteudo = (campos["titulo"] ?: "") +            (campos["texto"] ?: "") + "|" + (campos["subtexto"] ?: "") + "|" + (campos["linhas"] ?: "")
        val visto = vistas[chave]
        vistas[chave] = conteudo
        if (vistas.size > MEMORIA) {
            // LinkedHashMap comum: corta as mais antigas pela ordem de insercao.
            val velhas = vistas.keys.take(vistas.size - MEMORIA).toList()
            for (k in velhas) vistas.remove(k)
        }
        conteudo != visto
    }

    /**
     * Os aplicativos instalados que abrem alguma coisa: [{pacote, nome}], ordenado pelo
     * nome como a pessoa ve na launcher. Lido no fio da ponte -- e o SharedPreferences
     * do PackageManager, alguns kilobytes, e a janela so' pergunta quando alguem toca
     * no seletor de aplicativo.
     *
     * O teto de 500 e' para nao entregar uma lista de 900 linhas para a WebView num
     * tablet com muitos servicos; o filtro de lancamento ja' derruba a maior parte.
     */
    fun instalados(c: Context): String = runCatching {
        val pm = c.packageManager
        val saida = JSONArray()
        pm.getInstalledApplications(0)
            .filter { runCatching { pm.getLaunchIntentForPackage(it.packageName) != null }.getOrDefault(false) }
            .sortedBy { runCatching { pm.getApplicationLabel(it).toString().lowercase(java.util.Locale.ROOT) }.getOrDefault(it.packageName) }
            .take(500)
            .forEach { info: ApplicationInfo ->
                saida.put(JSONObject()
                    .put("pacote", info.packageName)
                    .put("nome", texto(runCatching { pm.getApplicationLabel(info) }.getOrDefault(info.packageName), 120)))
            }
        saida.toString()
    }.getOrDefault("[]")
}
