package com.wca.independente.flash

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.wca.independente.MainActivity
import com.wca.independente.tarefas.LeitorFluxos
import com.wca.independente.tarefas.MotorFluxo
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Flash de teste: mostra na tela os dados do evento que o webhook acabou de
 * entregar.
 *
 * Duas origens, uma fila só:
 *  - a tarefa FLASH de um perfil (dados do evento que acionou o perfil);
 *  - o modo de diagnóstico global (qualquer evento recebido, mesmo sem perfil).
 *
 * O perfil roda no serviço, longe de qualquer Activity. Por isso a exibição tem
 * dois caminhos e usa sempre o mais discreto que funciona:
 *  - com a permissão de sobreposição -> janela flutuante por cima de qualquer
 *    aplicativo (arrasta, redimensiona nos dois eixos e conta o tempo);
 *  - sem ela e com o WCA na tela   -> a MainActivity mostra o cartão na hora;
 *  - sem ela e com o WCA fechado   -> notificação do sistema (o Android 10+
 *    proíbe abrir Activity a partir do segundo plano).
 *
 * A fila aguenta uma sequência longa (30, 50 mensagens seguidas): os cartões
 * aparecem um após o outro, cada um pelo tempo configurado. O teto existe só
 * para o serviço não crescer sem limite se ninguém fechar o WCA; quando passa
 * dele, saem os mais antigos (um flash de teste muito atrasado não ajuda).
 */
object FlashEventos {
    const val CANAL = "wca_flash"
    /** Tempo padrão quando a tarefa não informa os segundos. */
    const val SEGUNDOS_PADRAO = 5
    /** Tamanho do cartão: começa em 80% da altura e 92% da largura. */
    const val ALTURA_PADRAO = .8f
    const val ALTURA_MINIMA = .12f
    const val ALTURA_MAXIMA = .95f
    const val LARGURA_PADRAO = .92f
    const val LARGURA_MINIMA = .2f
    const val LARGURA_MAXIMA = 1f
    /** Id do aviso do cartão (um só; nunca acumula na barra). */
    const val ID_AVISO = 1990
    /** Mantém no máximo esta quantidade de cartões na fila (ficam os mais novos). */
    private const val FILA_MAXIMA = 200
    /** Id do aviso que mantém o processo vivo enquanto a fila não esvazia. */
    private const val AVISO_FILA = 1977
    private const val CANAL_FILA = "wca_flash_fila"

    private val fila = ArrayDeque<Cartao>()
    /**
     * Enquanto há cartão na fila, um agendador mínimo fica de pé: assim o
     * processo não é congelado no meio de uma sequência de 30, 50 eventos
     * (a notificação precisa de um processo vivo para passar ao próximo).
     */
    private fun ensureAgendador(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        // Com a tela aberta não precisa: quem segura a fila é a própria Activity.
        if (exibidor != null) return
        runCatching {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CANAL_FILA) == null) {
                val canal = NotificationChannel(
                    CANAL_FILA, "Flash de teste em segundo plano",
                    NotificationManager.IMPORTANCE_LOW
                )
                canal.description = "Mantém a fila do Flash andando com o WCA fechado."
                canal.setShowBadge(false)
                nm.createNotificationChannel(canal)
            }
            val intent = Intent(c, ServicoFlash::class.java).setAction(ACAO_FLUTUANTE)
            val pendente = PendingIntent.getService(
                c, 3, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val aviso = android.app.Notification.Builder(c, CANAL_FILA)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Flash de teste")
                .setContentText("Aguardando eventos da fila.")
                .setContentIntent(pendente)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build()
            nm.notify(AVISO_FILA, aviso)
        }
    }

    /** Um aviso por vez: o fechamento agenda o próximo cartão da fila. */
    private val fechamento = android.os.Handler(android.os.Looper.getMainLooper())
    private val lock = Any()

    /** Quem está na tela agora: a MainActivity se registra ao aparecer. */
    @Volatile private var exibidor: Exibidor? = null
    /**
     * Um cartão está na tela. Enquanto isso a fila espera: notificar um evento
     * novo e descartá-lo perderia justamente a mensagem seguinte do teste.
     */
    @Volatile private var ocupado = false
    /** Chave do cartão que já está na barra de avisos (não repetir o mesmo aviso). */
    @Volatile private var emAviso: String? = null

    /** Ação do PendingIntent da notificação: abrir o cartão flutuante (sem UI). */
    const val ACAO_FLUTUANTE = "com.wca.independente.flash.ABRIR"
    /** Extras usados pelo ServicoFlash. */
    const val EXTRA_CHAVE = "flash_chave"
    const val EXTRA_DISPENSADO = "flash_dispensado"

    fun interface Exibidor {
        /** Devolve false quando a tela não pode exibir (Activity fechando). */
        fun exibir(cartao: Cartao): Boolean
    }

    /**
     * Dados de um flash já resolvidos para exibição.
     *
     * @param segundos tempo que o cartão fica na tela (1 a 300).
     * @param cor      cor de destaque do título (#RRGGBB; vazio usa o tema).
     * @param texto    cor do texto (#RRGGBB; vazio usa o tema).
     * @param fundo    cor do cartão (#RRGGBB; vazio usa o tema).
     * @param chave    identifica o evento: a mesma mensagem não aparece duas
     *                 vezes (o perfil e o modo global podem disparar juntos).
     */
    data class Cartao(
        val tipo: String,
        val titulo: String,
        val linhas: List<Pair<String, String>>,
        val segundos: Int,
        val cor: String,
        val texto: String,
        val fundo: String,
        val chave: String,
        /** JSON completo do evento, para copiar/expandir na tela do Flash. */
        val json: String = "",
        /**
         * Miniatura da mídia (arquivo privado em receiver/miniaturas), como no
         * histórico da aba RECEBIMENTOS: imagem, figurinha ou quadro do vídeo.
         * Vazio quando o evento não trouxe mídia.
         */
        val imagem: String = "",
        /** Formato da mídia (Image, Video, VideoNote, Sticker) para o rótulo. */
        val midia: String = ""
    )

    // ------------------------------------------------------------ preferências

    /** Modo global de diagnóstico (Configurações → Flash de teste). Desligado por padrão. */
    fun ligado(c: Context): Boolean = prefs(c).getBoolean("ativo", false)
    fun definirLigado(c: Context, ativo: Boolean) {
        prefs(c).edit().putBoolean("ativo", ativo).apply()
        if (ativo) canal(c)
    }
    fun segundosGlobais(c: Context): Int = prefs(c).getInt("segundos", SEGUNDOS_PADRAO).coerceIn(1, 300)
    fun definirSegundosGlobais(c: Context, segundos: Int) =
        prefs(c).edit().putInt("segundos", segundos.coerceIn(1, 300)).apply()
    /** Quando o WCA está fechado, avisa pela barra de notificações. */
    fun avisos(c: Context): Boolean = prefs(c).getBoolean("avisos", true)
    fun definirAvisos(c: Context, ativo: Boolean) = prefs(c).edit().putBoolean("avisos", ativo).apply()

    // Os avisos sem tipo ("Type": "Unknown") não chegam mais aqui: o receiver os
    // descarta na porta de entrada (RegistroEvento.util). Não existe opção para
    // mostrá-los -- o pedido foi não receber esse tipo de dado.

    /**
     * Cores do modo global (Configurações → Flash de teste).
     *
     * Valem para os cartões que NÃO vêm de um perfil. A tarefa Flash de um perfil
     * continua mandando nas cores dela (título/borda, texto e fundo escolhidos na
     * tarefa); só quando a tarefa não define nada é que estas entram. Vazio = tema.
     */
    fun corGlobal(c: Context): String = prefs(c).getString("cor", "").orEmpty()
    fun textoGlobal(c: Context): String = prefs(c).getString("texto", "").orEmpty()
    fun fundoGlobal(c: Context): String = prefs(c).getString("fundo", "").orEmpty()
    fun definirCorGlobal(c: Context, cor: String) = prefs(c).edit().putString("cor", cor.orEmpty()).apply()
    fun definirTextoGlobal(c: Context, cor: String) = prefs(c).edit().putString("texto", cor.orEmpty()).apply()
    fun definirFundoGlobal(c: Context, cor: String) = prefs(c).edit().putString("fundo", cor.orEmpty()).apply()

    /**
     * Desliga o modo global: o que está na fila sai e, se houver cartão na tela
     * ou na janela flutuante, ele fecha na hora (o aviso da barra também sai).
     * Antes, desmarcar a caixa só impedia os próximos eventos: o que já estava
     * enfileirado continuava aparecendo, um após o outro.
     */
    fun desligar(c: Context) {
        prefs(c).edit().putBoolean("ativo", false).apply()
        limparFilaGlobal(c)
    }

    /**
     * O botão "DESLIGAR" do próprio cartão vale só para o modo global: ele fecha o
     * que está na tela e limpa a fila. O Flash de um perfil (tarefa FLASH) não tem
     * o botão -- desligá-lo ali confundiria o teste do perfil com o do global.
     */
    fun podeDesligar(cartao: Cartao): Boolean = cartao.chave.startsWith("evento:")

    /** Botão DESLIGAR do cartão: desliga o modo global e fecha o cartão na tela. */
    fun desligarDoCartao(c: Context) {
        desligar(c.applicationContext)
    }

    /**
     * Tira da fila tudo que veio do modo global (chave "evento:").
     * Os cartões de perfil (chave "perfil:") seguem: eles são tarefa do usuário.
     */
    fun limparFilaGlobal(c: Context) {
        synchronized(lock) {
            val removidos = fila.filter { it.chave.startsWith("evento:") }
            if (removidos.isEmpty()) return
            fila.removeAll { it.chave.startsWith("evento:") }
            // Guardado em disco: sem isso o cartão voltaria ao tocar no aviso.
            removidos.forEach { runCatching { esquecer(c, it) } }
            runCatching { c.getSystemService(NotificationManager::class.java)?.cancel(ID_AVISO) }
            if (emAviso?.startsWith("evento:") == true) emAviso = null
            if (ocupado && flashGlobalNaTela) { ocupado = false; flashGlobalNaTela = false; fecharTela?.invoke(); avisarSaidaDaTela() }
            runCatching { if (JanelaFlash.ativa()) JanelaFlash.fechar(c, avisando = false) }
            if (fila.isEmpty()) encerrarFilaSeVazia(c)
        }
    }

    /** Marca se o cartão que está na tela (do app) veio do modo global. */
    @Volatile private var flashGlobalNaTela = false
    /** Fecha o cartão que está na tela do app (a MainActivity registra aqui). */
    @Volatile private var fecharTela: (() -> Unit)? = null

    /** A tela informa que sabe fechar o cartão que está mostrando. */
    fun registrarFechamento(acao: (() -> Unit)?) { fecharTela = acao }

    /**
     * Ouvinte extra para "o cartão saiu da tela".
     *
     * Existe para as Configurações: ao tocar em TESTAR FLASH o diálogo some e
     * precisa voltar quando o cartão terminar (no X ou no fim da contagem), e
     * não só quando o relógio do tempo inteiro acabar. É um ouvinte separado de
     * [registrarFechamento] de propósito -- aquele é da tela principal e
     * sobrescrevê-lo tirava o botão DESLIGAR do cartão de teste.
     */
    @Volatile private var aoSairDaTela: (() -> Unit)? = null
    fun registrarSaidaDaTela(acao: (() -> Unit)?) { aoSairDaTela = acao }
    private fun avisarSaidaDaTela() { val a = aoSairDaTela; if (a != null) runCatching { a() } }

    /** A tela avisa de qual origem é o cartão que ela está mostrando. */
    fun marcarCartaoNaTela(chave: String) { flashGlobalNaTela = chave.startsWith("evento:") }

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("flash_eventos", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------- fila

    /**
     * Tamanho do cartão em fração da tela, escolhido arrastando a alça (largura
     * e altura) ou a borda. Fica salvo para os próximos flashes.
     */
    fun altura(c: Context): Float =
        prefs(c).getFloat("altura", ALTURA_PADRAO).coerceIn(ALTURA_MINIMA, ALTURA_MAXIMA)

    fun largura(c: Context): Float =
        prefs(c).getFloat("largura", LARGURA_PADRAO).coerceIn(LARGURA_MINIMA, LARGURA_MAXIMA)

    fun definirAltura(c: Context, fracao: Float) {
        prefs(c).edit().putFloat("altura", fracao.coerceIn(ALTURA_MINIMA, ALTURA_MAXIMA)).apply()
    }

    fun definirLargura(c: Context, fracao: Float) {
        prefs(c).edit().putFloat("largura", fracao.coerceIn(LARGURA_MINIMA, LARGURA_MAXIMA)).apply()
    }

    fun definirTamanho(c: Context, largura: Float, altura: Float) {
        prefs(c).edit()
            .putFloat("largura", largura.coerceIn(LARGURA_MINIMA, LARGURA_MAXIMA))
            .putFloat("altura", altura.coerceIn(ALTURA_MINIMA, ALTURA_MAXIMA))
            .apply()
    }

    /** Posição do centro do cartão em fração da tela (0..1 em cada eixo). */
    fun posicaoX(c: Context): Float = prefs(c).getFloat("posicao_x", .5f).coerceIn(0f, 1f)
    fun posicaoY(c: Context): Float = prefs(c).getFloat("posicao_y", .5f).coerceIn(0f, 1f)

    fun definirPosicao(c: Context, x: Float, y: Float) {
        prefs(c).edit()
            .putFloat("posicao_x", x.coerceIn(0f, 1f))
            .putFloat("posicao_y", y.coerceIn(0f, 1f))
            .apply()
    }

    /** Algum perfil tem a tarefa Flash (para pedir a permissão só quando é usada). */
    fun emAlgumPerfil(c: Context): Boolean = runCatching {
        LeitorFluxos.ler(c).any { cfg ->
            cfg.fluxo.etapas.values.any { e -> e.acoes.any { it.tipo == MotorFluxo.TipoAcao.FLASH } }
        }
    }.getOrDefault(false)

    /** Chamado pela MainActivity enquanto ela está visível. */
    fun registrar(exibidor: Exibidor?) {
        this.exibidor = exibidor
        // Sem tela não há cartão visível; a fila volta a andar pela notificação.
        // O marcador do aviso também cai: é ele que libera a próxima entrega.
        // A janela flutuante não depende da tela do WCA: se ela está aberta, quem
        // está segurando a fila é ela.
        if (exibidor == null && !JanelaFlash.ativa()) {
            ocupado = false
            emAviso = null
        }
    }

    /**
     * Tarefa FLASH de um perfil.
     *
     * `segundos` vazio usa o padrão; `aparencia` traz "cor=#RRGGBB" e
     * "texto=#RRGGBB" (a mesma lista que transporta contatos/grupos).
     */
    fun mostrarDoEvento(c: Context, e: MotorFluxo.Evento, segundos: String, aparencia: List<String>, registro: JSONObject? = null,
                       flashTitulo: String = "", flashTexto: String = "") {
        val cor = aparencia.firstOrNull { it.startsWith("cor=") }?.substring(4).orEmpty()
        val texto = aparencia.firstOrNull { it.startsWith("texto=") }?.substring(6).orEmpty()
        val fundo = aparencia.firstOrNull { it.startsWith("fundo=") }?.substring(6).orEmpty()
        val tempo = segundos.trim().toIntOrNull()?.coerceIn(1, 300) ?: SEGUNDOS_PADRAO
        // A tarefa manda; sem escolha na tarefa, vale a cor do Flash nas Configurações.
        val midia = registro?.let { midiaDoRegistro(c, it) } // par (id, tipo) ou nulo
        enfileirar(
            c,
            montar(
                e, tempo,
                cor.ifBlank { corGlobal(c) },
                texto.ifBlank { textoGlobal(c) },
                fundo.ifBlank { fundoGlobal(c) },
                imagem = midia?.first.orEmpty(),
                midia = midia?.second.orEmpty(),
                tituloLivre = flashTitulo, textoLivre = flashTexto
            )
        )
    }

    /**
     * Modo global: qualquer evento recebido pelo receiver.
     *
     * Recebe o registro do [com.wca.independente.receiver.HistoricoReceiver]
     * (o mesmo da aba RECEBIMENTOS), o único lugar com o payload inteiro.
     */
    /**
     * Cartao de uma notificacao do aparelho (gatilho "Notificacao de aplicativo", 16/12).
     *
     * Aqui nao existe conta, conversa nem remetente: o evento veio do Android, nao do
     * WhatsApp. O cartao mostra os MESMOS campos que o gatilho compara -- aplicativo,
     * pacote, titulo, texto, subtexto, linhas e categoria -- para a pessoa ajustar a
     * comparacao olhando o que de fato chegou, e o JSON continua copiavel.
     */
    fun mostrarDoAviso(c: Context, campos: Map<String, String>, segundos: String, aparencia: List<String>,
                       flashTitulo: String = "", flashTexto: String = "") {
        val cor = aparencia.firstOrNull { it.startsWith("cor=") }?.substring(4).orEmpty()
        val texto = aparencia.firstOrNull { it.startsWith("texto=") }?.substring(6).orEmpty()
        val fundo = aparencia.firstOrNull { it.startsWith("fundo=") }?.substring(6).orEmpty()
        val tempo = segundos.trim().toIntOrNull()?.coerceIn(1, 300) ?: SEGUNDOS_PADRAO
        enfileirar(c, montarDoAviso(campos, tempo, cor.ifBlank { corGlobal(c) }, texto.ifBlank { textoGlobal(c) },
            fundo.ifBlank { fundoGlobal(c) }, flashTitulo, flashTexto))
    }

    fun montarDoAviso(campos: Map<String, String>, segundos: Int, cor: String, texto: String, fundo: String,
                      tituloLivre: String = "", textoLivre: String = ""): Cartao {
        val app = campos["app"].orEmpty().ifBlank { campos["pacote"].orEmpty() }
        val linhas = mutableListOf<Pair<String, String>>()
        linhas += "Aplicativo" to app
        if (campos["pacote"].orEmpty().isNotBlank()) linhas += "Pacote" to campos.getValue("pacote")
        if (campos["titulo"].orEmpty().isNotBlank()) linhas += "Título" to campos.getValue("titulo")
        if (campos["texto"].orEmpty().isNotBlank()) linhas += "Texto" to campos.getValue("texto")
        if (campos["subtexto"].orEmpty().isNotBlank()) linhas += "Subtexto" to campos.getValue("subtexto")
        if (campos["linhas"].orEmpty().isNotBlank()) linhas += "Linhas" to campos.getValue("linhas")
        if (campos["categoria"].orEmpty().isNotBlank()) linhas += "Categoria" to campos.getValue("categoria")
        val quando = campos["carimbo"]?.toLongOrNull() ?: System.currentTimeMillis()
        linhas += "Recebido" to SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(quando))
        val json = runCatching {
            val o = JSONObject()
            for ((chave, valor) in campos) o.put(chave, valor)
            o.toString(2)
        }.getOrDefault("{}")
        val corpo = textoLivre.trim()
        return Cartao(
            tipo = "NOTIFICACAO",
            titulo = tituloLivre.trim().ifBlank { "Aviso: " + app },
            linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo),
            segundos = segundos,
            cor = cor,
            texto = texto,
            fundo = fundo,
            chave = "aviso:" + (campos["pacote"] ?: "") + ":" + (campos["carimbo"] ?: ""),
            json = json
        )
    }

    fun mostrarDoRecebimento(c: Context, registro: JSONObject, original: String? = null) {
        if (!ligado(c)) return
        val cartao = montarDoRegistro(registro, segundosGlobais(c), original, c).copy(
            cor = corGlobal(c), texto = textoGlobal(c), fundo = fundoGlobal(c)
        )
        enfileirar(c, cartao)
    }

    fun enfileirar(c: Context, cartao: Cartao) {
        synchronized(lock) {
            if (fila.any { it.chave == cartao.chave }) return
            while (fila.size >= FILA_MAXIMA) fila.removeFirst()
            fila.addLast(cartao)
        }
        entregar(c.applicationContext)
    }

    /**
     * Um cartão também fica no disco.
     *
     * O receiver roda no processo do app. Se ele estiver morto, o Android sobe o
     * processo só para ele e a notificação fica na barra — mas ao tocar, a
     * MainActivity pode nascer num processo novo, e a fila em memória já se foi.
     * Sem isto, o cartão tocado não teria o que mostrar.
     */
    private fun guardar(c: Context, cartao: Cartao) {
        runCatching {
            val json = JSONObject()
                .put("tipo", cartao.tipo).put("titulo", cartao.titulo)
                .put("segundos", cartao.segundos).put("cor", cartao.cor)
                .put("texto", cartao.texto).put("fundo", cartao.fundo)
                .put("chave", cartao.chave).put("json", cartao.json)
                .put("imagem", cartao.imagem).put("midia", cartao.midia)
            val linhas = org.json.JSONArray()
            cartao.linhas.forEach { linhas.put(org.json.JSONArray().put(it.first).put(it.second)) }
            json.put("linhas", linhas)
            val agora = System.currentTimeMillis()
            val editor = prefs(c).edit()
            // Um cartão tocado depois de muito tempo não interessa mais.
            for ((chave, valor) in prefs(c).all) {
                if (chave.startsWith("atual_") && valor is String) {
                    val dono = chave.removePrefix("atual_")
                    if (agora - prefs(c).getLong("quando_" + dono, 0L) > 300_000L) {
                        editor.remove(chave).remove("quando_" + dono)
                    }
                }
            }
            editor.putString("atual_" + cartao.chave, json.toString())
                .putLong("quando_" + cartao.chave, agora).apply()
        }
    }

    private fun esquecer(c: Context, cartao: Cartao) {
        runCatching {
            prefs(c).edit().remove("atual_" + cartao.chave).remove("quando_" + cartao.chave).apply()
        }
    }

    /** Um cartão está na janela flutuante (usado pelo ServicoFlash e pela tela). */
    fun flutuanteAberta(): Boolean = JanelaFlash.ativa()

    /** Tenta exibir o primeiro da fila: na tela, se ela estiver visível; senão, notifica. */
    private fun entregar(c: Context) {
        val cartao = synchronized(lock) { fila.firstOrNull() } ?: return
        if (ocupado) return // o cartão atual avisa quando sair (concluido)
        if (emAviso == cartao.chave) return // já está na barra, esperando o tempo
        // A janela flutuante vale com o WCA aberto ou fechado: é o único caminho
        // que arrasta e redimensiona nos dois eixos e mostra a contagem. Sem a
        // permissão de sobreposição, cai na tela do app (se visível).
        if (JanelaFlash.disponivel(c)) {
            val abriu = runCatching {
                JanelaFlash.abrir(c, cartao) { concluido(c.applicationContext, cartao) }
            }.getOrDefault(false)
            if (abriu) { ocupado = true; return }
        }
        val atual = exibidor
        if (atual != null && runCatching { atual.exibir(cartao) }.getOrDefault(false)) {
            ocupado = true
            flashGlobalNaTela = cartao.chave.startsWith("evento:")
            return
        }
        if (JanelaFlash.ativa() && cartao.chave.startsWith("evento:")) flashGlobalNaTela = true
        // Sem tela (ou sem permissão de aviso): o cartão sai da fila do mesmo jeito,
        // para uma sequência de eventos não ficar presa num único item. O aviso
        // respeita o tempo do cartão (ou o toque do usuário) antes do próximo.
        if (avisos(c) && permissaoAvisos(c)) {
            ensureAgendador(c)
            val enfileirou = runCatching {
                notificar(c, cartao) { concluido(c.applicationContext, cartao) }
                true
            }.getOrDefault(false)
            if (enfileirou) { emAviso = cartao.chave; return }
        }
        synchronized(lock) { fila.removeAll { it.chave == cartao.chave } }
        encerrarFilaSeVazia(c)
        entregar(c)
    }

    /** A tela avisa que o cartão terminou: o próximo da fila pode aparecer. */
    fun concluido(c: Context, cartao: Cartao) {
        ocupado = false
        avisarSaidaDaTela()
        if (emAviso == cartao.chave) emAviso = null
        synchronized(lock) { fila.removeAll { it.chave == cartao.chave } }
        esquecer(c, cartao)
        encerrarFilaSeVazia(c)
        entregar(c.applicationContext)
    }

    /**
     * Recupera o cartão que estava na notificação (processo recriado ao tocar nela).
     * Devolve null quando não há nada guardado ou quando ele já foi fechado.
     */
    fun avisoGuardado(c: Context): Cartao? = runCatching {
        val todas = prefs(c).all
        var escolhido: Cartao? = null
        var maisNovo = -1L
        for ((chave, valor) in todas) {
            if (!chave.startsWith("atual_") || valor !is String) continue
            val cartao = lerCartao(JSONObject(valor)) ?: continue
            // O guardado mais recente é o que a notificação visível está mostrando.
            val quando = prefs(c).getLong("quando_" + cartao.chave, 0L)
            if (quando >= maisNovo) { maisNovo = quando; escolhido = cartao }
        }
        escolhido
    }.getOrNull()

    /** Sem cartão na fila, o aviso que segurava o processo sai da barra. */
    private fun encerrarFilaSeVazia(c: Context) {
        val vazia = synchronized(lock) { fila.isEmpty() }
        if (!vazia) return
        runCatching {
            c.getSystemService(NotificationManager::class.java)?.cancel(AVISO_FILA)
        }
    }

    private fun lerCartao(json: JSONObject): Cartao? {
        val chave = json.optString("chave")
        if (chave.isBlank()) return null
        val linhas = mutableListOf<Pair<String, String>>()
        val arr = json.optJSONArray("linhas") ?: org.json.JSONArray()
        for (i in 0 until arr.length()) {
            val par = arr.optJSONArray(i) ?: continue
            linhas += par.optString(0) to par.optString(1)
        }
        return Cartao(
            tipo = json.optString("tipo"), titulo = json.optString("titulo"),
            linhas = linhas, segundos = json.optInt("segundos", SEGUNDOS_PADRAO),
            cor = json.optString("cor"), texto = json.optString("texto"),
            fundo = json.optString("fundo"), chave = chave,
            json = json.optString("json"),
            imagem = json.optString("imagem"), midia = json.optString("midia")
        )
    }

    /** Cartão salvo em disco com esta chave (usado pelo ServicoFlash). */
    fun cartaoGuardado(c: Context, chave: String): Cartao? = runCatching {
        val texto = prefs(c).getString("atual_" + chave, null) ?: return null
        lerCartao(JSONObject(texto))
    }.getOrNull()

    /** O usuário dispensou o aviso: o cartão conta como visto e a fila segue. */
    fun avisoDispensado(c: Context, chave: String) {
        if (emAviso == chave) emAviso = null
        if (ocupado) ocupado = false
        val cartao = synchronized(lock) { fila.firstOrNull { it.chave == chave } }
        if (cartao != null) concluido(c, cartao)
        else entregar(c.applicationContext)
    }

    /** Usado pela tela quando nasceu de um toque na notificação. */
    fun exibirGuardado(c: Context) {
        val cartao = avisoGuardado(c) ?: return
        synchronized(lock) { if (fila.none { it.chave == cartao.chave }) fila.addFirst(cartao) }
        entregar(c.applicationContext)
    }

    /** A tela ficou visível: retoma uma fila que tinha ido para a notificação. */
    fun retomar(c: Context) = entregar(c.applicationContext)

    fun tamanho(): Int = synchronized(lock) { fila.size }

    // -------------------------------------------------------------- montagem

    /**
     * Cartão a partir do evento já interpretado pelo MotorFluxo.
     *
     * O interpretador só entrega o que o motor entende; o cartão de teste mostra
     * exatamente isso, mais o que se precisa para conferir um gatilho: tipo,
     * conversa, remetente, identificador e o texto/ID clicado.
     */
    fun montar(e: MotorFluxo.Evento, segundos: Int, cor: String, texto: String, fundo: String,
               imagem: String = "", midia: String = "", tituloLivre: String = "", textoLivre: String = ""): Cartao {
        val linhas = mutableListOf<Pair<String, String>>()
        linhas += "Tipo" to tipoLegivel(e.tipo.name)
        linhas += "Conta" to e.conta
        linhas += "Conversa" to e.conversa
        if (e.origem == MotorFluxo.Origem.GRUPO) linhas += "Grupo" to "Sim"
        linhas += "Remetente" to e.remetente
        if (e.texto.isNotBlank()) {
            val rotulo = when (e.tipo) {
                MotorFluxo.TipoEvento.BOTAO -> "Botão clicado"
                MotorFluxo.TipoEvento.CARROSSEL -> "Cartão clicado"
                else -> "Texto"
            }
            // "carousel_3\nConfirmar": ID e rótulo em linhas separadas, para
            // enxergar exatamente o que o gatilho vai comparar.
            val partes = e.texto.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            linhas += rotulo to partes.joinToString(" · ")
            val cartao = MotorFluxo.cartaoDoClique(e.texto)
            if (cartao > 0) linhas += "Número do cartão" to cartao.toString()
        }
        if (e.escolhasEnquete.isNotEmpty()) linhas += "Votos" to e.escolhasEnquete.joinToString(", ")
        if (e.extensao.isNotBlank()) linhas += "Formato" to e.extensao
        if (e.mensagemApagada.isNotBlank()) linhas += "Mensagem apagada" to e.mensagemApagada
        if (e.statusRespondido.isNotBlank()) linhas += "Status respondido" to e.statusRespondido
        // Chamada: o corpo do evento nao tem texto, entao o cartao mostra o que o
        // gatilho compara (tipo audio/video, recusa do auto-atendimento e motivo do fim).
        if (e.chamadaTipo.isNotBlank()) linhas += "Tipo de chamada" to e.chamadaTipo
        if (e.chamadaRecusada) linhas += "Recusada pelo auto-atendimento" to "Sim"
        if (e.chamadaMotivo.isNotBlank()) linhas += "Motivo do fim" to e.chamadaMotivo
        linhas += "Identificador" to e.id
        linhas += "Recebido" to SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(e.instante))
        val corpo = textoLivre.trim()
        return Cartao(
            tipo = e.tipo.name,
            titulo = tituloLivre.trim().ifBlank { "Evento: " + tipoLegivel(e.tipo.name) },
            // Rotulo vazio = linha solta no cartao (MainActivity e JanelaFlash desenham
            // "rotulo: valor"; sem isto sairia ": meu texto"). O texto livre e' o pedido.
            linhas = if (corpo.isEmpty()) linhas else listOf("" to corpo),
            segundos = segundos,
            cor = cor,
            texto = texto,
            fundo = fundo,
            chave = "perfil:" + e.conta + ":" + e.id,
            json = jsonDoEvento(e),
            imagem = imagem,
            midia = midia
        )
    }

    /**
     * JSON do evento já interpretado, no mesmo formato que a tela mostra.
     *
     * Serve para copiar e conferir o que o motor recebeu quando o cartão veio de
     * uma tarefa FLASH de perfil (nesse caminho não há o payload cru em mãos).
     */
    private fun jsonDoEvento(e: MotorFluxo.Evento): String = runCatching {
        JSONObject()
            .put("Tipo", e.tipo.name)
            .put("Conta", e.conta)
            .put("Conversa", e.conversa)
            .put("Remetente", e.remetente)
            .put("Origem", e.origem.name)
            .put("Texto", e.texto)
            .put("EnviadoPorMim", e.enviadoPorMim)
            .put("Votos", org.json.JSONArray(e.escolhasEnquete))
            .put("EnqueteOriginal", e.enqueteOriginal)
            .put("Identificador", e.id)
            .put("Horario", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault()).format(Date(e.instante)))
            .put("Extensao", e.extensao)
            .put("ExtensaoConfiavel", e.extensaoConfiavel)
            .put("MensagemApagada", e.mensagemApagada)
            .put("StatusRespondido", e.statusRespondido)
            .put("TipoChamada", e.chamadaTipo)
            .put("ChamadaRecusada", e.chamadaRecusada)
            .put("MotivoFim", e.chamadaMotivo)
            .toString(2)
    }.getOrDefault("")

    /**
     * Cartão a partir do registro cru do receiver (modo global).
     *
     * O objetivo é descobrir o que a API mandou: por isso mostra o Event e o Type
     * exatamente como vieram, sem traduzir.
     */
    fun montarDoRegistro(registro: JSONObject, segundos: Int, original: String? = null,
                         contexto: Context? = null): Cartao {
        val dados = registro.optJSONObject("dados") ?: JSONObject()
        val body = dados.optJSONObject("body") ?: JSONObject()
        val p = body.optJSONObject("Payload") ?: JSONObject()
        val v = registro.optJSONObject("variaveis") ?: JSONObject()
        val evento = body.optString("Event")
        val tipo = p.optString("Type")
        // A mesma lista de chaves de mídia do MiniaturasReceiver (histórico).
        val keysMidia = listOf("Image", "Video", "VideoNote", "Sticker")
        val linhas = mutableListOf<Pair<String, String>>()
        fun add(rotulo: String, valor: String) { if (valor.isNotBlank()) linhas += rotulo to valor }
        add("Evento", evento)
        add("Tipo da API", tipo)
        add("Conta", body.optString("DeviceID", v.optString("device_id")))
        add("Conversa", p.optString("ChatID", v.optString("chat_id")))
        add("Remetente", p.optString("From", v.optString("sender_number")))
        add("Nome", p.optString("FromName", v.optString("sender_name")))
        add("Grupo", p.optString("GroupName", v.optString("group_name")))
        add("Mensagem", p.optString("Body", v.optString("message_text")))
        val interativo = p.optJSONObject("CarouselReply") ?: p.optJSONObject("InteractiveReply") ?: p.optJSONObject("ButtonsReply")
        if (interativo != null) {
            add("Resposta interativa", interativo.optString("Type"))
            add("ID selecionado", interativo.optString("SelectedID", v.optString("interactive_selected_id")))
            add("Texto selecionado", interativo.optString("SelectedText", v.optString("interactive_selected_text")))
            val cartao = interativo.optInt("CardIndex", 0)
            if (cartao > 0) add("Número do cartão", cartao.toString())
        }
        add("Identificador", p.optString("ID", v.optString("message_id")))
        add("Horário", p.optString("Timestamp"))
        val diagnostico = registro.optString("diagnostico")
        if (diagnostico.isNotBlank() && diagnostico != "PENDENTE") add("Perfil", diagnostico)
        return Cartao(
            tipo = tipo,
            titulo = "Receiver: " + tipo.ifBlank { evento.ifBlank { "evento" } },
            linhas = linhas,
            segundos = segundos,
            cor = "",
            texto = "",
            fundo = "",
            chave = "evento:" + registro.optLong("recebido_no_apk") + ":" + p.optString("ID"),
            // O JSON e' o ORIGINAL da API, byte a byte: o histórico guarda os bytes
            // exatos em receiver/originais e o cartão passa a usar esses, sem o
            // embrulho do APK (recebido_no_apk/dados/variaveis/diagnóstico).
            json = original ?: runCatching { registro.toString(2) }.getOrDefault(registro.toString()),
            // A mesma miniatura que a aba RECEBIMENTOS mostra (imagem, vídeo, figurinha).
            // Sem ela no histórico, o cartão resolve o arquivo da API e gera a sua
            // (era o motivo de alguns eventos chegarem sem prévia nenhuma).
            imagem = contexto?.let { midiaDoRegistro(it, registro)?.first }.orEmpty()
                .ifBlank { registro.optString("miniatura") },
            midia = keysMidia.firstOrNull { p.has(it) } ?: ""
        )
    }

    /**
     * Miniatura do cartão a partir do registro cru, gerando quando falta.
     *
     * Primeiro usa a que o histórico já gravou (aba RECEBIMENTOS). Se ela não
     * existe -- evento antigo, arquivo podado, ou a API gravou a mídia num
     * caminho que o histórico não aceitou -- o próprio cartão abre o arquivo
     * dentro do runtime do aplicativo e gera uma cópia em
     * `receiver/miniaturas-flash`. Devolve (id, tipo) ou null.
     */
    fun midiaDoRegistro(c: Context, registro: JSONObject): Pair<String, String>? {
        val p = registro.optJSONObject("dados")?.optJSONObject("body")?.optJSONObject("Payload")
            ?: return null
        val key = listOf("Image", "Video", "VideoNote", "Sticker").firstOrNull { p.has(it) } ?: return null
        val pronta = registro.optString("miniatura")
        if (pronta.isNotBlank() && com.wca.independente.receiver.MiniaturasReceiver.arquivo(c, pronta) != null) {
            return pronta to key
        }
        val arquivo = arquivoDaMidia(c, p) ?: return null
        val id = com.wca.independente.receiver.MiniaturasReceiver.gerar(
            c, arquivo, key == "Video" || key == "VideoNote", flash = true
        ) ?: return null
        return id to key
    }

    /** Arquivo de mídia do payload, sempre dentro do runtime privado do app. */
    private fun arquivoDaMidia(c: Context, p: JSONObject): java.io.File? = runCatching {
        val key = listOf("Image", "Video", "VideoNote", "Sticker").firstOrNull { p.has(it) } ?: return null
        val bruto = p.opt(key)
        val candidatos = mutableListOf<String>()
        if (bruto is JSONObject) {
            candidatos += bruto.optString("Path")
            candidatos += bruto.optString("File")
            candidatos += bruto.optString("URL")
        } else if (bruto is String) candidatos += bruto
        // Algumas versões da API mandam o caminho como irmão da mídia.
        candidatos += p.optString("Path")
        candidatos += p.optString("MediaPath")
        val raiz = com.wca.independente.Preparacao.raiz(c).canonicalFile
        val permitidos = setOf("jpg","jpeg","png","webp","gif","mp4","webm","mkv","mov","3gp","mp3","ogg","opus","m4a")
        for (texto in candidatos) {
            val limpo = texto.trim().removePrefix("file://")
            if (limpo.isBlank() || limpo.length > 4096) continue
            val f = (if (limpo.startsWith("/")) java.io.File(limpo) else java.io.File(raiz, "wca-runtime/$limpo")).canonicalFile
            if (!f.path.startsWith(raiz.path + java.io.File.separator)) continue
            if (!f.isFile || f.length() !in 1..100_000_000L) continue
            if (f.extension.lowercase() !in permitidos) continue
            return f
        }
        null
    }.getOrNull()

    /**
     * Miniatura da mídia do cartão, lida do diretório privado do histórico.
     *
     * O nome do arquivo vem do próprio registro (UUID.jpg), como na aba
     * RECEBIMENTOS; qualquer coisa fora desse formato é ignorada. Devolve null
     * quando não há mídia ou o arquivo já foi limpo.
     */
    fun miniatura(c: Context, id: String): android.graphics.Bitmap? = runCatching {
        // Histórico ou pasta do próprio Flash: as duas são privadas do app.
        val f = com.wca.independente.receiver.MiniaturasReceiver.arquivo(c, id) ?: return null
        android.graphics.BitmapFactory.decodeFile(f.absolutePath)
    }.getOrNull()

    fun tipoLegivel(tipo: String): String = when (tipo) {
        "TEXTO" -> "Texto"
        "IMAGEM" -> "Imagem"
        "AUDIO" -> "Áudio"
        "VIDEO" -> "Vídeo"
        "DOCUMENTO" -> "Documento"
        "FIGURINHA" -> "Figurinha"
        "ENQUETE" -> "Enquete"
        "RESPONDIDA_ENQUETE" -> "Voto em enquete"
        "RESPONDIDA_STATUS" -> "Resposta ao status"
        "LINK" -> "Link"
        "LOCALIZACAO" -> "Localização"
        "APAGADA" -> "Mensagem apagada"
        "BOTAO" -> "Clique em botão"
        "CARROSSEL" -> "Clique no carrossel"
        "CHAMADA" -> "Chamada recebida"
        "CHAMADA_RECUSADA" -> "Chamada recusada automaticamente"
        "CHAMADA_ENCERRADA" -> "Chamada encerrada"
        else -> tipo
    }

    // --------------------------------------------------------- notificação

    private fun canal(c: Context): String? {
        if (Build.VERSION.SDK_INT < 26) return CANAL
        val m = c.getSystemService(NotificationManager::class.java) ?: return null
        val canal = NotificationChannel(CANAL, "Flash de teste do WCA", NotificationManager.IMPORTANCE_DEFAULT)
        canal.description = "Mostra os eventos recebidos quando o flash não pode aparecer na tela."
        m.createNotificationChannel(canal)
        return CANAL
    }

    private fun permissaoAvisos(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Devolve false quando o aviso não pôde ser publicado (permissão/canal). */
    private fun notificar(c: Context, cartao: Cartao, aoFechar: () -> Unit): Boolean {
        val gerenciador = c.getSystemService(NotificationManager::class.java) ?: return false
        val resumo = cartao.linhas.joinToString("\n") { if (it.first.isEmpty()) it.second else "${it.first}: ${it.second}" }.take(3500)
        // Tocar no aviso abre a janela flutuante sem passar pela tela do WCA:
        // com o app fechado, abrir a Activity a partir do segundo plano é
        // bloqueado no Android 10+; o serviço não sofre essa restrição.
        val intent = Intent(c, ServicoFlash::class.java)
            .setAction(ACAO_FLUTUANTE)
            .putExtra(EXTRA_CHAVE, cartao.chave)
            .putExtra(MainActivity.EXTRA_FLASH, 1)
        val pendente = PendingIntent.getService(
            c, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val construtor = if (Build.VERSION.SDK_INT >= 26)
            android.app.Notification.Builder(c, canal(c) ?: CANAL)
        else android.app.Notification.Builder(c)
        val notificacao = construtor
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(cartao.titulo)
            .setContentText(cartao.linhas.firstOrNull()?.let { if (it.first.isEmpty()) it.second else "${it.first}: ${it.second}" }.orEmpty())
            .setStyle(android.app.Notification.BigTextStyle().bigText(resumo))
            .setContentIntent(pendente)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        // Dispensar antes do tempo também libera a fila (o PendingIntent precisa
        // ser criado antes de publicar; por isso fica fora do runCatching).
        notificacao.deleteIntent = PendingIntent.getBroadcast(
            c, 2,
            Intent(c, ServicoFlash::class.java).setAction(ACAO_FLUTUANTE)
                .putExtra(EXTRA_CHAVE, cartao.chave).putExtra(EXTRA_DISPENSADO, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            guardar(c, cartao)
            // Id fixo: um aviso por vez na barra, sem o "3" acumulado.
            gerenciador.notify(ID_AVISO, notificacao)
            // Some no tempo do cartão (ou quando o usuário dispensar); então a
            // fila segue, como na tela.
            fechamento.removeCallbacksAndMessages(null)
            fechamento.postDelayed({
                fechamento.removeCallbacksAndMessages(null)
                aoFechar()
            }, cartao.segundos * 1000L)
            true
        }.getOrDefault(false)
    }
}
