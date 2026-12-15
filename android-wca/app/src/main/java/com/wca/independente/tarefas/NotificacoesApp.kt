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
    val CAMPOS = listOf("pacote", "app", "titulo", "texto", "subtexto", "linhas", "categoria",
        "carimbo", "hora", "data", "data_hora", "nao_lidas")

    /** As variáveis que a pessoa escreve na tarefa: {notif_title}, {notif_app}... */
    /**
     * Os nomes em portugues que foram os unicos ate o 1.1.121.
     *
     * O nome canonico agora e' ingles, como em todo o resto do aplicativo ({time}, {date},
     * {caption}, {group_name}), mas cartao escrito antes disso nao pode virar texto literal na
     * tela: {notif_titulo} continua trocando, do mesmo jeito que {hora} e {data} continuam
     * valendo ao lado de {time} e {date} em VariaveisEvento.apelido. Ficam aqui, e nao na
     * janela nem na guia -- a pessoa so' ve o nome ingles.
     */
    private val ANTIGAS = mapOf(
        "notif_pacote" to "pacote", "notif_titulo" to "titulo", "notif_texto" to "texto",
        "notif_linhas" to "linhas", "notif_categoria" to "categoria", "notif_grupo" to "grupo",
        "notif_nao_lidas" to "nao_lidas", "notif_hora" to "hora", "notif_data" to "data",
        "notif_data_hora" to "data_hora",
    )

    val VARIAVEIS = mapOf(
        "notif_app" to "app", "notif_package" to "pacote", "notif_title" to "titulo",
        "notif_text" to "texto", "notif_sub" to "subtexto", "notif_lines" to "linhas",
        "notif_category" to "categoria", "notif_group" to "grupo",
        // O nome promete uma hora, e e' o que a pessoa vai ver: `carimbo` e' o
        // postTime em milissegundos (serve ao banco e a trilha), mas num texto de tarefa
        // 13 digitos nao servem para nada. As tres formas seguem a regra da casa
        // (VariaveisEvento: {time}, {date}, {datetime}).
        // 16/12, 18:43, print do cartao: "a variavel ta mostrando tambem as mensagens nao lidas,
        // seria melhor colocar uma variavel separada para isso". O contador que o WhatsApp escreve
        // dentro do titulo saiu do titulo e passou a ter nome proprio.
        "notif_unread" to "nao_lidas",
        "notif_time" to "hora", "notif_date" to "data", "notif_datetime" to "data_hora",
    ) + ANTIGAS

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

    /** O carimbo do aviso em texto, nos tres formatos que a pessoa pode pedir. */
    private fun hora(millis: Long, molde: String): String = runCatching {
        java.text.SimpleDateFormat(molde, java.util.Locale.getDefault()).format(java.util.Date(millis))
    }.getOrDefault(millis.toString())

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
        val bruto = texto(ex?.get(Notification.EXTRA_TITLE), 400)
        // "Divulgação 02 (135 mensagens): ~Diego" -> titulo "Divulgação 02: ~Diego", contador "135"
        val particao = MotorFluxo.separarContagemDoTitulo(bruto)
        val titulo = particao[0]
        val naoLidas = particao[1]
        val corpo = if (grande.isNotEmpty()) grande else curto
        // 16/12, 18:08: a marca do Android sozinha nao diz que e' resumo. No aparelho com
        // agrupamento por conversa todo aviso de chat vem marcado, e a chave ligada comia
        // mensagem normal. A palavra final passou a ser do nucleo, que olha a contagem no
        // texto -- e e' la (MotorFluxo.pareceResumo) que isso pode ser medido na JVM.
        val resumo = MotorFluxo.pareceResumo(runCatching { sbn.isGroup }.getOrDefault(false), titulo, corpo)
        return mapOf(
            "pacote" to pacote, "app" to texto(app, 120),
            "titulo" to titulo, "nao_lidas" to naoLidas,
            "texto" to corpo,
            "subtexto" to texto(ex?.get(Notification.EXTRA_SUB_TEXT), 400),
            "linhas" to texto(linhas, 1200),
            "categoria" to texto(n.category, 60),
            "carimbo" to sbn.postTime.toString(),
            "hora" to hora(sbn.postTime, "HH:mm:ss"), "data" to hora(sbn.postTime, "dd/MM/yyyy"),
            "data_hora" to hora(sbn.postTime, "dd/MM/yyyy HH:mm:ss"),
            "tag" to (sbn.tag ?: ""), "id" to sbn.id.toString(),
            // A linha que junta os avisos do mesmo chat: a marca do Android (API 24, o
            // "Group Summary" do Tasker) e' so' a primeira metade. Sem ela nada e' resumo;
            // com ela, ainda precisa parecer uma contagem.
            "grupo" to (if (resumo) "true" else "false"),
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

    /** O ServicoNotificacoes esta' conectado agora? (o Android manda conectar/Desconectar). */
    @Volatile private var ouvinteVivo = false
    fun ouvinteConectado(): Boolean = ouvinteVivo
    fun marcarOuvinte(vivo: Boolean) { ouvinteVivo = vivo }

    /**
     * Pede ao sistema que reconecte o ouvinte de notificações.
     *
     * Atualizar o APK derruba o binder do ouvinte e o Android nao refaz a conexao
     * sozinho: o acesso continua marcado como ligado na lista de Ajustes, Settings.Secure
     * continua respondendo "sim", e nenhum aviso chega. requestRebind e' a unica chamada
     * segura antes de estar conectado (API 24+; o minSdk daqui e' 26), e nao faz nada
     * quando a conexao ja' existe -- entao pode ser chamada em toda abertura de tela.
     */
    fun reconectar(c: Context): Boolean = runCatching {
        if (!acessoLiberado(c)) return@runCatching false
        android.service.notification.NotificationListenerService.requestRebind(
            android.content.ComponentName(c, ServicoNotificacoes::class.java))
        true
    }.getOrDefault(false)

    private const val TRILHA = 12

    private fun prefsAvisos(c: Context) =
        c.getSharedPreferences("wca_avisos_recentes", Context.MODE_PRIVATE)

    /**
     * Guarda os ultimos avisos que o WCA viu, com a resposta do motor (pacote, app,
     * titulo, hora e resultado). Fica em disco de proposito: o aviso chega quando a
     * pessoa esta' em outro aplicativo, e ela so' vai abrir o editor depois.
     */
    /**
     * `substituir`=true atualiza a linha do mesmo aviso em vez de abrir outra. E' o caso do
     * tempo de espera: a chegada grava "ADIADO" e o resultado real chega segundos depois --
     * duas linhas para um aviso só fariam a trilha parecer lista de erros.
     */
    fun registrarAviso(c: Context, campos: Map<String, String>, resultado: String, substituir: Boolean = false) = runCatching {
        val linha = JSONObject()
            .put("pacote", campos["pacote"] ?: "")
            .put("app", texto(campos["app"] ?: "", 60))
            .put("titulo", texto(campos["titulo"] ?: "", 90))
            .put("quando", campos["carimbo"]?.toLongOrNull() ?: System.currentTimeMillis())
            .put("novo", campos["nova"] ?: "true")
            .put("grupo", campos["grupo"] ?: "false")
            .put("resultado", resultado)
        val antigos = runCatching { JSONArray(prefsAvisos(c).getString("avisos", "[]") ?: "[]") }.getOrDefault(JSONArray())
        if (substituir) {
            for (i in 0 until antigos.length()) {
                val x = antigos.optJSONObject(i) ?: continue
                if (x.optString("pacote") == linha.optString("pacote") &&
                    x.optLong("quando") == linha.optLong("quando")) {
                    x.put("resultado", resultado)
                    prefsAvisos(c).edit().putString("avisos", antigos.toString()).apply()
                    return@runCatching
                }
            }
        }
        val saida = JSONArray().put(linha)
        for (i in 0 until minOf(antigos.length(), TRILHA - 1)) saida.put(antigos.get(i))
        prefsAvisos(c).edit().putString("avisos", saida.toString()).apply()
    }.getOrDefault(Unit)

    /** A trilha, do mais novo para o mais velho, em JSON. */
    fun avisosRecentes(c: Context): String = runCatching {
        prefsAvisos(c).getString("avisos", "[]") ?: "[]"
    }.getOrDefault("[]")

    fun limparAvisos(c: Context) = runCatching {
        prefsAvisos(c).edit().remove("avisos").apply()
    }.getOrDefault(Unit)

    @Volatile private var listaCache: String? = null

    /**
     * Todos os aplicativos do aparelho: [{pacote, nome, lancavel}], ordenado pelo nome.
     *
     * O seletor do editor mostra primeiro os que abrem alguma coisa -- e' o que a pessoa
     * reconhece como "meus apps" -- e tem a chave "todos os aplicativos" para os que só
     * postam aviso e nunca aparecem na launcher. A marca vai junto de cada linha, numa
     * lista só: trocar a chave na tela nao custa outra leitura do PackageManager.
     *
     * Le-se uma vez por execucao do aplicativo (instalar app novo no meio de um cadastro
     * de perfil e' raro) e o teto de 900 protege o tablet carregado de servicos; a janela
     * pinta 60 por pagina, entao a WebView nunca recebe a lista inteira no DOM.
     */
    fun instalados(c: Context): String {
        listaCache?.let { return it }
        val saida = runCatching {
            val pm = c.packageManager
            val json = JSONArray()
            pm.getInstalledApplications(0)
                .map { info ->
                    Triple(info.packageName,
                        texto(runCatching { pm.getApplicationLabel(info) }.getOrDefault(info.packageName), 120),
                        runCatching { pm.getLaunchIntentForPackage(info.packageName) != null }.getOrDefault(false))
                }
                .sortedBy { it.second.lowercase(java.util.Locale.ROOT) }
                .take(900)
                .forEach { (pacote, nome, lancavel) ->
                    json.put(JSONObject().put("pacote", pacote).put("nome", nome).put("lancavel", lancavel))
                }
            json.toString()
        }.getOrDefault("[]")
        if (saida != "[]") listaCache = saida
        return saida
    }

    /**
     * O icone de um aplicativo, em data URL (PNG de 96 px) para a WebView desenhar direto.
     *
     * Nao vai na lista: 900 icones empacotados de uma vez pesariam megabytes na ponte. A
     * janela pede o icone de cada linha que aparece, e guarda o que ja recebeu.
     */
    private val icones = java.util.LinkedHashMap<String, String>()

    fun icone(c: Context, pacote: String): String {
        if (!pacote.matches(Regex("[A-Za-z0-9._+-]{1,200}"))) return ""
        synchronized(icones) { icones[pacote]?.let { return it } }
        val url = runCatching {
            val desenho = c.packageManager.getApplicationIcon(pacote)
            val lado = 96
            val bmp = android.graphics.Bitmap.createBitmap(lado, lado, android.graphics.Bitmap.Config.ARGB_8888)
            val tela = android.graphics.Canvas(bmp)
            desenho.setBounds(0, 0, lado, lado)
            desenho.draw(tela)
            val bytes = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bytes)
            bmp.recycle()
            "data:image/png;base64," + android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
        }.getOrDefault("")
        synchronized(icones) {
            if (icones.size > 160) icones.clear()
            icones[pacote] = url
        }
        return url
    }

    @Volatile private var cacheUsada: Pair<Long, Boolean>? = null

    /**
     * Algum perfil espera notificacao de algum aplicativo?
     *
     * Mesma regra da localizacao e dos contatos (16/12): o acesso as notificacoes e' uma
     * permissao do aparelho, entao entra na lista de "PERMISSOES NECESSARIAS" da primeira
     * abertura -- e so' ali, quando algum perfil realmente vai precisar. Ler o arquivo
     * cru, e nao o LeitorFluxos: um perfil ainda invalido tambem precisa do aviso.
     */
    fun usadaEmAlgumPerfil(c: Context): Boolean = runCatching {
        val arquivo = java.io.File(java.io.File(c.filesDir, "tarefas"), "fluxos.json")
        val marca = if (arquivo.isFile) arquivo.lastModified() else -1L
        val anterior = cacheUsada
        if (anterior != null && anterior.first == marca) anterior.second
        else {
            val achou = temAvisoDeApp(JSONObject(ArmazenamentoFluxos.listar(c)))
            cacheUsada = marca to achou
            achou
        }
    }.getOrDefault(false)

    private fun temAvisoDeApp(raiz: JSONObject): Boolean {
        val fluxos = raiz.optJSONArray("fluxos") ?: return false
        for (i in 0 until fluxos.length()) {
            val f = fluxos.optJSONObject(i) ?: continue
            if (f.optString("tipoGatilho") == "NOTIFICACAO") return true
            val gs = f.optJSONArray("gatilhos") ?: continue
            for (j in 0 until gs.length()) {
                if (gs.optJSONObject(j)?.optString("tipo") == "NOTIFICACAO") return true
            }
        }
        return false
    }
}
