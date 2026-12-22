package com.wca.independente.tarefas

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/** Rascunhos e mídias privados. Nunca modifica Tasker, configurações da API ou histórico. */
object ArmazenamentoFluxos {
    private val lock = Any()
    private const val MAX_JSON = 2_000_000
    private const val MAX_MEDIA = 25L * 1024L * 1024L
    private fun pasta(c: Context) = File(c.filesDir, "tarefas")
    private fun file(c: Context) = File(pasta(c), "fluxos.json")
    private fun mediaDir(c: Context) = File(pasta(c), "medias")
    private val token = Regex("[a-f0-9]{32}")

    /**
     * Mesmos bytes, mesma resposta.
     *
     * 11/12, 10:54: "tenta recarregar todas as informacoes, meio que nao tivesse
     * mantendo em segundo plano". Os perfis (ate' 2 MB, validados campo a campo em
     * `validar`) eram lidos e conferidos de novo a cada tique de 5 s do relogio da tela
     * inicial, a cada troca de aba, a cada mensagem recebida (agenda, localizacao) -- o
     * custo crescia com o tamanho do arquivo, igual ao historico. A leitura fica na
     * memoria enquanto o arquivo e' o mesmo (tamanho + data de alteracao), e qualquer
     * escrita nossa derruba a memoria na hora: salvar um perfil e ler em seguida sempre
     * ve o perfil novo.
     */
    private var lidoMarca = ""
    private var lidoTexto = ""

    fun listar(c: Context): String = synchronized(lock) {
        val f = file(c)
        if (!f.exists()) { lidoMarca = ""; lidoTexto = ""; return@synchronized JSONObject().put("version", 1).put("flows", JSONArray()).toString() }
        check(f.isFile && f.length() in 1..MAX_JSON.toLong()) { "Arquivo de fluxos inválido; dados preservados." }
        val marca = f.length().toString() + '@' + f.lastModified().toString()
        if (marca == lidoMarca && lidoTexto.isNotEmpty()) return@synchronized lidoTexto
        f.readText(Charsets.UTF_8).also { validate(c, it); lidoTexto = it; lidoMarca = marca }
    }

    /**
     * Quem quer saber que a lista de perfis mudou enquanto ela esta aberta.
     *
     * A gravacao e' um caminho so' (salvar), entao um registro aqui alcanca todo mundo:
     * a tarefa GERENCIAR_PERFIL, o interruptor da tela e o editor salvando por tras da
     * lista. Ouvinte e' guardado por referencia, o anuncio sai FORA do lock e cada um e'
     * chamado em runCatching -- uma janela ja' fechada nao pode estragar a gravacao.
     */
    private val ouvintes = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun aoMudar(ouvinte: () -> Unit) { ouvintes.addIfAbsent(ouvinte) }
    fun deixarDeOuvir(ouvinte: () -> Unit) { ouvintes.remove(ouvinte) }
    private fun anunciarMudanca() { for (o in ouvintes) runCatching { o() } }

    /** Valida todo o documento antes de substituir o anterior. */
    fun save(c: Context, json: String) = synchronized(lock) {
        validate(c, json)
        // Perfis já existentes com nomes iguais continuam carregáveis; não introduzir novos pares duplicados.
        val antigos=if(file(c).exists()) paresNomesRepetidos(file(c).readText(Charsets.UTF_8)) else emptySet()
        require(paresNomesRepetidos(json).all { it in antigos }) { "Já existe um perfil com este nome." }
        val dir = pasta(c); check(dir.isDirectory || dir.mkdirs()) { "Pasta de tarefas indisponível." }
        val a = AtomicFile(file(c)); val out = a.startWrite()
        try { out.write(json.toByteArray(Charsets.UTF_8)); a.finishWrite(out); LeitorFluxos.invalidar(); lidoMarca = ""; lidoTexto = "" }
        catch (e: Exception) { a.failWrite(out); throw e }
        anunciarMudanca()
    }

    /**
     * Resultado de trocar o estado de perfis: `confirmados` sao os ids que o arquivo do
     * aparelho mostra no estado pedido (mudou agora ou ja estava igual); `faltando` sao os
     * ids que nao existem na lista. Nada e anunciado como sucesso sem relida.
     */
    data class EstadoPerfis(val confirmados: List<String>, val mudados: List<String>, val faltando: List<String>)

    /**
     * Liga ou desliga perfis gravados (tarefa GERENCIAR_PERFIL).
     *
     * Grava pelo caminho normal (`salvar`: lock, validacao, AtomicFile e invalidacao do
     * cache do LeitorFluxos) para nao haver dois escritarios brigando nem documento fora
     * das regras. O proximo evento ja le o estado novo; quem esta rodando continua com a
     * foto do momento em que foi acionado, que e o comportamento de todo o resto.
     */
    fun trocarAtivos(c: Context, pedidos: List<Pair<String, String>>): EstadoPerfis = synchronized(lock) {
        // Um par (id do perfil -> modo) por alvo: o mesmo perfil pode ser ligado aqui e
        // desligado em outra tarefa. ultimo vence, mas o caminho ja entrega ids distintos.
        require(pedidos.all { (_, mode) -> mode in setOf("ATIVAR", "DESATIVAR", "INVERTER") }) { "Modo do perfil inválido." }
        val pedido = LinkedHashMap<String, String>()
        for ((id, mode) in pedidos) pedido[id] = mode
        val root = migrarSchema(JSONObject(listar(c)))
        val fluxos = root.getJSONArray("flows")
        val gravados = ArrayList<String>()
        val esperado = HashMap<String, Boolean>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            val id = text(f, "id", 80)
            val mode = pedido[id] ?: continue
            gravados.add(id)
            val antes = f.optBoolean("active", false)
            val after = if (mode == "INVERTER") !antes else mode == "ATIVAR"
            if (antes == after) continue
            f.put("active", after); esperado[id] = after
        }
        if (esperado.isNotEmpty()) save(c, root.toString())
        // Confirmacao pelo aparelho: so entra na lista o que a relida mostra daquele jeito.
        val conferido = migrarSchema(JSONObject(listar(c))).getJSONArray("flows")
        val noEstado = HashMap<String, Boolean>()
        for (i in 0 until conferido.length()) {
            val f = conferido.getJSONObject(i)
            noEstado[text(f, "id", 80)] = f.optBoolean("active", false)
        }
        val confirmados = gravados.filter { target ->
            val quer = esperado[target] ?: noEstado[target]
            noEstado.containsKey(target) && noEstado[target] == quer
        }
        EstadoPerfis(confirmados, esperado.keys.filter { noEstado[it] == esperado[it] }, pedido.keys.toList().filter { !gravados.contains(it) })
    }

    /** Evita flags de regex que não são suportadas pelo ICU de alguns aparelhos Android. */
    private fun normalizarNome(text:String):String {
        val origem=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC)
        val out=StringBuilder();var espaco=false;var i=0
        while(i<origem.length) {
            val cp=Character.codePointAt(origem,i);i+=Character.charCount(cp)
            if(Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp==0xFEFF) { if(out.isNotEmpty())espaco=true }
            else { if(espaco)out.append(' ');out.appendCodePoint(cp);espaco=false }
        }
        return out.toString().lowercase(java.util.Locale.ROOT)
    }
    // Aliases de LEITURA do schema gravado: as chaves e valores em ingles sao os
    // canonicos desde a 1.1.223; o que ja estava salvo em pt entra por aqui e volta
    // a gravar novo. Idempotente -- pode rodar sobre documento ja migrado.
    private val CHAVES_ANTIGAS = mapOf(
        "acoes" to "actions", "alvos" to "target", "arquivo" to "file",
        "atendimento" to "service", "ativo" to "active", "atrasoSegundos" to "delaySeconds",
        "atual" to "current", "avatares" to "avatars", "aviso" to "warning", "avisos" to "warnings",
        "carrosselBotao" to "carouselButton", "chamadaAudioUrl" to "callAudioUrl",
        "chamadaDuracao" to "callDuration", "chamadaNumeros" to "callNumbers",
        "chamadaTipo" to "callType", "comparacao" to "comparison", "consultas" to "query",
        "conta" to "account", "contatos" to "contacts", "conteudo" to "content",
        "dados" to "payload", "destinatarios" to "recipient", "destino" to "target",
        "destinos" to "target", "diasAgendamento" to "scheduleDays", "diasAtivos" to "activeDays",
        "encerramentoMinutos" to "closingMinutes", "enqueteOpcoes" to "pollOptions",
        "enqueteTitulo" to "pollTitle", "estado" to "state", "flashTexto" to "flashText",
        "flashTitulo" to "flashTitle", "grupos" to "groups", "horaAgendada" to "scheduledTime",
        "horaFimAgendamento" to "scheduleEndTime", "horasInatividade" to "inactivityHours",
        "imagem" to "image", "intervaloFaixaMin" to "rangeIntervalMin",
        "intervaloTarefasSegundos" to "tasksIntervalSeconds", "legendaComum" to "commonCaption",
        "midiaBotoes" to "mediaButtons", "midias" to "medias", "modo" to "mode", "nameText" to "name", "versao" to "version", "fluxos" to "flows",
        "etapas" to "steps", "interno" to "internal", "tipoGatilho" to "triggerType",
        "operadorGatilhos" to "triggerOperator", "resposta" to "response",
        "descricao" to "description", "tipoCaminho" to "pathType",
        "modoOrigem" to "originMode", "origensPermitidas" to "allowedOrigins",
        "posicaoMenu" to "menuPosition", "valor" to "value",
        "modoRamo" to "branchMode", "mostrarMenu" to "showMenu", "nome" to "name",
        "notificacaoCampo" to "notificationField", "notificacaoSemGrupo" to "notificationNoGroup",
        "nova" to "new", "novo" to "new", "opcoes" to "options", "pixTipoChave" to "pixKeyType",
        "posicao" to "position", "principal" to "main", "rodapeBotoes" to "footerButtons",
        "rotulo" to "label", "tarefaAudio" to "taskAudio", "tarefaDocumento" to "taskDocument",
        "tarefaImagem" to "taskImage", "tarefaTexto" to "taskText", "tarefaVideo" to "taskVideo",
        "texto" to "text", "tipo" to "type", "tituloBotoes" to "buttonsTitle",
        "usarLegendaComum" to "useCommonCaption"
    )
    private val VALORES_TIPO_ANTIGOS = mapOf("LOCALIZACAO" to "LOCATION", "APAGAR" to "DELETE")
    private val VALORES_OPS_ANTIGOS = mapOf("E" to "AND", "OU" to "OR")

    fun migrarSchema(o: JSONObject): JSONObject {
        migrarObjeto(o)
        return o
    }

    private fun migrarObjeto(o: JSONObject) {
        for (antiga in CHAVES_ANTIGAS.keys.toList()) {
            if (!o.has(antiga)) continue
            val nova = CHAVES_ANTIGAS.getValue(antiga)
            val v = o.opt(antiga)
            if (!o.has(nova) && v != null) o.put(nova, v)
            o.remove(antiga)
        }
        for (k in o.keys().asSequence().toList()) {
            val v = o.opt(k) ?: continue
            when (v) {
                is JSONObject -> migrarObjeto(v)
                is JSONArray -> migrarLista(v)
            }
            if (v is String) {
                if (k == "type" || k == "triggerType") VALORES_TIPO_ANTIGOS[v]?.let { o.put(k, it) }
                else if (k == "triggerOperator") VALORES_OPS_ANTIGOS[v]?.let { o.put(k, it) }
            }
        }
    }

    private fun migrarLista(a: JSONArray) {
        for (i in 0 until a.length()) {
            when (val v = a.opt(i)) {
                is JSONObject -> migrarObjeto(v)
                is JSONArray -> migrarLista(v)
            }
        }
    }
    private fun paresNomesRepetidos(json:String): Set<Pair<String,String>> {
        val arr=migrarSchema(JSONObject(json)).getJSONArray("flows");val names=HashMap<String,MutableList<String>>()
        for(i in 0 until arr.length()) {
            val f=arr.getJSONObject(i);val name=normalizarNome(f.getString("name"))
            names.getOrPut(name) { mutableListOf() }.add(f.getString("id"))
        }
        val pares=mutableSetOf<Pair<String,String>>()
        for(ids in names.values) { ids.sort();for(a in ids.indices)for(b in a+1 until ids.size)pares.add(ids[a] to ids[b]) }
        return pares
    }
    private fun text(o: JSONObject, key: String, max: Int, obrigatorio: Boolean = true): String {
        // Mensagens diferentes para cada motivo: "Campo inválido: conteudo" sozinho
        // nao dizia se a chave faltou, veio com outro tipo ou passou do limite.
        require(o.has(key) && o.opt(key) is String) { "Campo inválido: $key (ausente)" }
        val value = o.getString(key)
        require(value.length <= max) { "Campo inválido: $key (longo demais)" }
        require(!obrigatorio || value.isNotBlank()) { "Campo inválido: $key (vazio)" }
        return value
    }
    private fun array(o: JSONObject, key: String, max: Int): JSONArray {
        val a = o.optJSONArray(key) ?: throw IllegalArgumentException("Lista inválida: $key")
        require(a.length() <= max) { "Lista excede o limite: $key" }
        return a
    }
    fun validate(c: Context, json: String) {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_JSON) { "Fluxos excedem o limite." }
        val root = migrarSchema(JSONObject(json)); require(root.optInt("version", -1) == 1) { "Versão de fluxos não suportada." }
        val fluxos = array(root, "flows", 100); val ids = HashSet<String>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            val id = text(f, "id", 80); require(ids.add(id)) { "Identificador repetido." }
            text(f, "name", 120); val account = text(f, "account", 150); text(f, "dispositivo", 150)
            require(f.opt("active") is Boolean) { "Estado inválido." }
            require(!f.has("horarioAtivo") || f.opt("horarioAtivo") is Boolean) { "O horário ativo precisa ser sim ou não." }
            if (f.optBoolean("horarioAtivo",false)) {
                val ini=text(f,"horarioInicio",5);val fim=text(f,"horarioFim",5)
                require(ini.matches(Regex("[0-2][0-9]:[0-5][0-9]")) && fim.matches(Regex("[0-2][0-9]:[0-5][0-9]"))) { "Informe o horário no formato HH:MM." }
                java.time.LocalTime.parse(ini);java.time.LocalTime.parse(fim)
                val days=array(f,"activeDays",7);val vistos=HashSet<Int>()
                for(n in 0 until days.length()) { val x=days.opt(n);require(x is Int && x in 1..7 && vistos.add(x)) { "Informe os dias da semana (1 a 7), sem repetir." } }
                val rep=f.opt("rangeIntervalMin");require(rep==null || rep is Int && rep in 1..1440) { "Informe a repetição de 1 a 1440 minutos." }
            }
            if(f.has("allowedOrigins")) {
                val list=array(f,"allowedOrigins",500); val vistos=HashSet<String>()
                for(n in 0 until list.length()) { require(list.opt(n) is String) { "Conversa inválida na lista do perfil." }; val valor=list.getString(n);require(valor.length <= 100) { "O nome da conversa é longo demais." };require(vistos.add(FiltroOrigens.normalizar(valor))) { "A mesma conversa está repetida na lista." } }
            }
            if(f.has("originMode")) {
                val mode=text(f,"originMode",20);require(mode in setOf("TODAS","SELECIONADAS")) { "Escolha se o perfil vale para todas as conversas ou só para as selecionadas." }
                val origens=f.optJSONArray("allowedOrigins") ?: JSONArray()
                require((mode=="TODAS" && origens.length()==0) || (mode=="SELECIONADAS" && origens.length()>0)) { "Escolha pelo menos uma conversa ou permita todas." }
            }
            require(!f.has("incluirProprias") || f.opt("incluirProprias") is Boolean) { "As mensagens próprias precisam ser sim ou não." }
            require(!f.has("repetirGatilho") || f.opt("repetirGatilho") is Boolean) { "A repetição do gatilho precisa ser sim ou não." }
            // O tempo de repeticao e' um freio: so' existe com o gatilho repetindo, e
            // a unidade muda a leitura do numero (minutos ate 1440, horas ate 168).
            val valorRep=f.opt("repetirGatilhoValor")
            require(valorRep==null || valorRep is Int && valorRep in 1..1440) { "Informe o tempo de repetição de 1 a 1440." }
            val unidadeRep=f.optString("repetirGatilhoUnidade","MIN")
            require(unidadeRep in setOf("MIN","HORA")) { "Unidade de repetição inválida." }
            require(!(valorRep is Int && !f.optBoolean("repetirGatilho",false))) { "O tempo de repetição só vale com o gatilho repetindo." }
            require(!(unidadeRep=="HORA" && valorRep is Int && valorRep>168)) { "Informe de 1 a 168 horas." }
            // Propriedades do perfil (1.1.116): o tempo de espera e a nota ficam no rascunho
            // cru -- salvar grava o JSON tal como veio --, mas o teto e' checado aqui para o
            // arquivo do aparelho nao guardar valor fora do que a tela e o motor aceitam.
            val espera = f.opt("delaySeconds")
            require(espera == null || espera is Int && espera in 0..3600) { "Informe o tempo de espera de 0 a 3600 segundos." }
            require(!f.has("comentario") || f.opt("comentario") is String && f.getString("comentario").length <= 500) { "A nota do perfil passa de 500 caracteres." }
            val origem = MotorFluxo.Origem.valueOf(text(f, "origem", 20))
            val type = MotorFluxo.TipoEvento.valueOf(text(f, "triggerType", 30))
            val multi=f.has("gatilhos")
            require(!multi || type!=MotorFluxo.TipoEvento.HORARIO) { "Horário marcado não combina com outros gatilhos." }
            val gatilhos=if(!multi) emptyList() else {
                val arr=array(f,"gatilhos",8);require(arr.length() in 0..8) { "Escolha ao menos um gatilho." }
                if(arr.length()==0) {
                    // Perfil com a faixa como unico gatilho: vale com o "A cada"
                    // (repeticao dentro da janela) ou com Inicio = Fim (um envio
                    // por dia naquele horario). Sem nenhum dos dois nao ha quando
                    // rodar -- ai sim a faixa nao serve sozinha.
                    val ativa=f.optBoolean("horarioAtivo",false)
                    val repetition=f.optInt("rangeIntervalMin",0) in 1..1440
                    val horaOk=Regex("[0-2][0-9]:[0-5][0-9]")
                    val oneDay=f.optString("horarioInicio","").matches(horaOk) && f.optString("horarioInicio","")==f.optString("horarioFim","")
                    require(ativa && (repetition || oneDay)) { "Escolha ao menos um gatilho." }
                }
                val op=text(f,"triggerOperator",2);require(op in setOf("AND","OR")) { "Operador de gatilhos inválido." }
                (0 until arr.length()).map { k ->
                    val g=arr.getJSONObject(k)
                    val fg=g.optJSONArray("formatos") ?: JSONArray();require(fg.length()<=10) { "No máximo 10 formatos por gatilho." }
                    val list=(0 until fg.length()).map { n -> require(fg.opt(n) is String) { "Formato de mídia inválido no gatilho." }; fg.getString(n) }
                    require(!g.has("comparison") || g.opt("comparison") is String) { "A comparação do gatilho precisa ser texto." };require(!g.has("text") || g.opt("text") is String) { "O texto do gatilho precisa ser texto." }
                    // Cartao do carrossel: 0 (qualquer) ate 10, so' no gatilho CARROSSEL.
                    val cartao=g.opt("cartao");require(cartao==null || cartao is Int && cartao in 0..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "Cartão do carrossel inválido." }
                    // Resposta de enquete: filtros opcionais (pergunta, titulo e
                    // respostas aceitas). Campo ausente = qualquer enquete/voto.
                    require(!g.has("enquetePergunta") || g.opt("enquetePergunta") is String) { "A pergunta da enquete precisa ser texto." }
                    require(!g.has("pollTitle") || g.opt("pollTitle") is String) { "O título da enquete precisa ser texto." }
                    val opEnq=g.optJSONArray("pollOptions") ?: JSONArray()
                    require(opEnq.length()<=12) { "Respostas demais" }
                    val listaEnq=(0 until opEnq.length()).map { n -> require(opEnq.opt(n) is String) { "Resposta inválida" }; opEnq.getString(n) }
                    // Chamada: so' o filtro de tipo (audio/video). Quem ligou e' a lista
                    // de conversas do topo -- um filtro so'. Um JSON antigo com
                    // "callNumbers" e' lido e esquecido, nunca rejeitado.
                    require(!g.has("callType") || g.opt("callType") is String) { "Tipo de chamada inválido." }
                    // Notificacao de app: pacote e campo tem de ser texto, "novos" tem de ser
                    // booleano. Campo ausente = os padroes (qualquer app, AMBOS, novos).
                    require(!g.has("notificacaoApp") || g.opt("notificacaoApp") is String) { "Aplicativo da notificação inválido." }
                    require(!g.has("notificationField") || g.opt("notificationField") is String) { "Campo da notificação inválido." }
                    require(!g.has("notificationNoGroup") || g.opt("notificationNoGroup") is Boolean) { "O filtro de resumo do grupo precisa ser sim ou não." }
                    require(!g.has("notificacaoNovos") || g.opt("notificacaoNovos") is Boolean) { "O filtro de notificações novas precisa ser sim ou não." }
                    MotorFluxo.Gatilho(MotorFluxo.TipoEvento.valueOf(text(g,"type",30)),MotorFluxo.Comparacao.valueOf(g.optString("comparison","IGUAL")),g.optString("text",""),list,g.optInt("cartao",0),
                        g.optString("enquetePergunta",""),g.optString("pollTitle",""),listaEnq,g.optString("callType",""),
                        g.optString("notificacaoApp",""),g.optString("notificationField","AMBOS"),g.optBoolean("notificacaoNovos",true),g.optBoolean("notificationNoGroup",true))
                }.also { gs ->
                    if(op=="AND") {
                        val group={ t: MotorFluxo.TipoEvento -> if(t in setOf(MotorFluxo.TipoEvento.MIDIA,MotorFluxo.TipoEvento.IMAGEM,MotorFluxo.TipoEvento.AUDIO,MotorFluxo.TipoEvento.VIDEO,MotorFluxo.TipoEvento.DOCUMENTO)) MotorFluxo.TipoEvento.MIDIA else t }
                        val content=gs.mapNotNull { when(it.type) { MotorFluxo.TipoEvento.QUALQUER,MotorFluxo.TipoEvento.BOAS_VINDAS -> null; else -> group(it.type) } }.toSet()
                        require(content.size<=1) { "Esta combinação com E nunca dispara: uma mensagem não pode ser de dois tipos ao mesmo tempo." }
                        for(kind in content) {
                            val lists=gs.filter { group(it.type)==kind }.map { it.formatos.toSet() }.filter { it.isNotEmpty() }
                            if(lists.size>1) require(lists.reduce { acc,s -> acc.intersect(s) }.isNotEmpty()) { "Os formatos escolhidos não combinam com E." }
                        }
                    }
                    if(gs.any { it.type==MotorFluxo.TipoEvento.BOAS_VINDAS }) { val h=f.opt("inactivityHours"); require(h is Int && h in 1..720) { "Informe inatividade de 1 a 720 horas." } }
                }
            }
            if(!multi && type==MotorFluxo.TipoEvento.BOAS_VINDAS) { val h=f.opt("inactivityHours"); require(h is Int && h in 1..720) { "Informe inatividade de 1 a 720 horas." } }
            if(type==MotorFluxo.TipoEvento.HORARIO) {
                val mode=f.optString("modoAgendamento","SEMANAL");require(mode in setOf("SEMANAL","UNICA")) { "Escolha um agendamento semanal ou de única vez." }
                if(mode=="UNICA") { val data=java.time.LocalDate.parse(text(f,"dataAgendada",10));val hour=java.time.LocalTime.parse(text(f,"scheduledTime",5));val offsets=java.time.ZoneId.systemDefault().rules.getValidOffsets(data.atTime(hour));require(offsets.isNotEmpty()) { "Horário inexistente neste fuso." } }
                val hour=text(f,"scheduledTime",5);require(hour.matches(Regex("[0-2][0-9]:[0-5][0-9]"))) { "Informe a hora agendada no formato HH:MM." };java.time.LocalTime.parse(hour)
                val days=array(f,"scheduleDays",7);val vistos=HashSet<Int>()
                for(n in 0 until days.length()) { val x=days.opt(n);require(x is Int && x in 1..7 && vistos.add(x)) { "Informe os dias da semana (1 a 7), sem repetir." } }
                val intervalo=f.opt("intervaloAgendamento");require(intervalo==null || intervalo is Int && intervalo in 1..720) { "Informe repetição de 1 a 720 minutos." }
                if(intervalo is Int) { val fim=f.optString("scheduleEndTime","");require(fim.matches(Regex("[0-2][0-9]:[0-5][0-9]")) && fim.length<=5) { "Informe o término da repetição." };require(java.time.LocalTime.parse(fim).isAfter(java.time.LocalTime.parse(hour))) { "O término precisa ser depois do início." } }
            }
            val comp = MotorFluxo.Comparacao.valueOf(text(f, "comparison", 20))
            val gatilho = text(f, "gatilho", 1000, false); val inicio = text(f, "inicio", 80)
            if(multi) require(type==MotorFluxo.TipoEvento.QUALQUER && gatilho.isEmpty()) { "Gatilhos inválidos." }
            val etapasJson = array(f, "steps", 200); val etapas = ArrayList<MotorFluxo.Etapa>()
            for (j in 0 until etapasJson.length()) {
                val e = etapasJson.getJSONObject(j); val acoesJson = array(e, "actions", 30)
                val opcoesJson = array(e, "options", 50)
                if(e.has("menuPosition")) require(e.opt("menuPosition") is Int && e.getInt("menuPosition") in 0..acoesJson.length()) { "Ordem inválida." }
                val actions = ArrayList<MotorFluxo.Acao>(); val options = ArrayList<MotorFluxo.Opcao>()
                for (k in 0 until acoesJson.length()) {
                    val a = acoesJson.getJSONObject(k)
                    // Dizer QUAL tarefa do perfil falhou: o aviso so mostrava o nome do
                    // campo, sem indicar em qual tarefa do caminho ele estava.
                    val tipoAcao = try { MotorFluxo.TipoAcao.valueOf(text(a, "type", 20)) }
                        catch (erro: Exception) { throw IllegalArgumentException("Tarefa ${k + 1}: ${erro.message}") }
                    // "conteudo" e' opcional na leitura: varios tipos (marcar como lida,
                    // sair de grupos, status) usam a chave VAZIA de proposito, e cada tipo
                    // decide abaixo se aceita vazio. Exigir aqui recusava perfis validos
                    // com "Campo inválido: conteudo" antes de chegar na regra do tipo.
                    val content = try { text(a, "content", 5000, false) }
                        catch (erro: Exception) { throw IllegalArgumentException("Tarefa ${k + 1}: ${erro.message}") }
                    val escolhas = array(a, "options", 20); val list = ArrayList<String>()
                    // Botoes: cada opcao e' "tipo|titulo|id|valor" e pode ter campos
                    // vazios no meio (titulo ainda nao digitado), por isso o limite
                    // maior e a checagem propria no ramo do tipo.
                    val ehBotoes = tipoAcao == MotorFluxo.TipoAcao.BOTOES_INTERATIVOS
                    for (n in 0 until escolhas.length()) {
                        require(escolhas.opt(n) is String) { "Escolha inválida na lista de opções." }; val valor = escolhas.getString(n)
                        if (ehBotoes) require(valor.length <= 600) { "Botão longo demais." }
                        else require(valor.isNotBlank() && valor.length <= 200) { "Opção inválida." }
                        list.add(valor)
                    }
                    if (tipoAcao in setOf(MotorFluxo.TipoAcao.IMAGEM, MotorFluxo.TipoAcao.AUDIO, MotorFluxo.TipoAcao.VIDEO, MotorFluxo.TipoAcao.DOCUMENTO,
                            MotorFluxo.TipoAcao.STATUS_IMAGEM, MotorFluxo.TipoAcao.STATUS_VIDEO)) {
                        require(token.matches(content) && File(mediaDir(c), content).isFile) { "Mídia privada não encontrada." }
                    }
                    if (a.has("taskImage") && a.getJSONObject("taskImage").has("imagens")) {
                        val imagens=a.getJSONObject("taskImage").getJSONArray("imagens");require(imagens.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until imagens.length()) {
                            val item=imagens.getJSONObject(z);val idImagem=text(item,"token",32);val legenda=text(item,"legenda",5000,false)
                            val im=a.getJSONObject("taskImage");val efetiva=if(im.optBoolean("useCommonCaption",false)) text(im,"commonCaption",5000,false) else legenda
                            if(a.getJSONObject("taskText").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada imagem." }
                            require(token.matches(idImagem) && File(mediaDir(c),idImagem).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(imagens.getJSONObject(0).getString("token")==content) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("taskVideo") && a.getJSONObject("taskVideo").has("videos")) {
                        val videos=a.getJSONObject("taskVideo").getJSONArray("videos");require(videos.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until videos.length()) {
                            val item=videos.getJSONObject(z);val idVideo=text(item,"token",32);val legenda=text(item,"legenda",5000,false)
                            val vd=a.getJSONObject("taskVideo");val efetiva=if(vd.optBoolean("useCommonCaption",false)) text(vd,"commonCaption",5000,false) else legenda
                            if(a.getJSONObject("taskText").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada vídeo." }
                            require(token.matches(idVideo) && File(mediaDir(c),idVideo).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(videos.getJSONObject(0).getString("token")==content) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("taskAudio") && a.getJSONObject("taskAudio").has("audios")) {
                        val audios=a.getJSONObject("taskAudio").getJSONArray("audios");require(audios.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until audios.length()) {
                            val item=audios.getJSONObject(z);val idAudio=text(item,"token",32);text(item,"legenda",5000,false)
                            require(token.matches(idAudio) && File(mediaDir(c),idAudio).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(audios.getJSONObject(0).getString("token")==content) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("taskDocument") && a.getJSONObject("taskDocument").has("documentos")) {
                        val documentos=a.getJSONObject("taskDocument").getJSONArray("documentos");require(documentos.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until documentos.length()) {
                            val item=documentos.getJSONObject(z);val idArquivo=text(item,"token",32);val legenda=text(item,"legenda",5000,false)
                            val dc=a.getJSONObject("taskDocument");val efetiva=if(dc.optBoolean("useCommonCaption",false)) text(dc,"commonCaption",5000,false) else legenda
                            if(a.getJSONObject("taskText").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada arquivo." }
                            require(token.matches(idArquivo) && File(mediaDir(c),idArquivo).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(documentos.getJSONObject(0).getString("token")==content) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    val chaveComum=if(a.optJSONObject("taskVideo")?.optBoolean("useCommonCaption",false)==true) "taskVideo" else if(a.optJSONObject("taskDocument")?.optBoolean("useCommonCaption",false)==true) "taskDocument" else if(a.optJSONObject("taskImage")?.optBoolean("useCommonCaption",false)==true) "taskImage" else null
                    val paraValidar=if(chaveComum!=null) JSONObject(a.toString()).also { copy -> copy.getJSONObject(chaveComum).put("legenda",a.getJSONObject(chaveComum).getString("commonCaption")) } else a
                    val encerramento = if (a.has("closingMinutes")) a.opt("closingMinutes") else 0
                    require(encerramento is Int && (encerramento as Int) in 0..MotorFluxo.MAX_ENCERRAMENTO_MINUTOS) { "Prazo da enquete inválido." }
                    require(encerramento == 0 || tipoAcao == MotorFluxo.TipoAcao.ENQUETE) { "Prazo só existe em enquete." }
                    val localizacao = if (tipoAcao == MotorFluxo.TipoAcao.LOCATION) {
                        require(a.opt("localizacao") is JSONObject) { "Localização ausente." }
                        val l = a.getJSONObject("localizacao")
                        require(l.opt("current") is Boolean) { "Modo de localização inválido." }
                        if (l.getBoolean("current")) MotorFluxo.TarefaLocalizacao.current()
                        else MotorFluxo.TarefaLocalizacao.fixa(text(l, "latitude", 20), text(l, "longitude", 20))
                    } else null
                    require(tipoAcao != MotorFluxo.TipoAcao.LOCATION || content.isEmpty()) { "Localização sem texto." }
                    if (tipoAcao == MotorFluxo.TipoAcao.DELETE) {
                        require(content in setOf("", "EVENTO", "PROPRIA", "ID")) { "Alvo de exclusão inválido." }
                        // O editor grava a tarefa como {mensagem:""}; aceitar ausência evita perder perfis antigos.
                        val textoApagar = paraValidar.optJSONObject("taskText") ?: JSONObject().put("mensagem", "")
                        val tarefaApagar = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            textoApagar.optString("mensagem", ""),
                            false, 0, 0, true)
                        require(!tarefaApagar.citarMensagem) { "Exclusão sem parâmetros." }
                        if (content == "ID") require(tarefaApagar.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe o identificador da mensagem." }
                        else require(tarefaApagar.mensagem.isEmpty()) { "Alvo sem identificador." }
                    }
                    if (tipoAcao == MotorFluxo.TipoAcao.PERFIL_NOME) {
                        // Nome exibido no WhatsApp: usa o numero da propria conta, sem
                        // pedir dispositivo. O limite e' o mesmo do campo push_name.
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Nome do perfil não usa tarefa de envio." }
                        require(content.isNotBlank() && content.length <= 139) { "Informe o novo nome do perfil." }
                        require(list.isEmpty()) { "Nome do perfil não usa opções." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, ""))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.MARCAR_LIDA) {
                        // Contatos/grupos escolhidos ficam em "alvos"; o identificador e'
                        // opcional (vazio = usa a mensagem que acionou o perfil).
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Marcar como lida não usa tarefa de envio." }
                        val target=alvosDoAvatar(paraValidar)
                        require(target.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
                        require(target.size <= 100) { "Escolha menos contatos ou grupos." }
                        val regexLida = Regex("[0-9]{5,20}(@(s\\.whatsapp\\.net|lid))?|[0-9]{5,20}(-[0-9]{1,20})?@g\\.us|[0-9]{5,20}@broadcast")
                        // O aviso diz QUAL valor foi recusado: "Contato ou grupo inválido" sozinho
                        // parecia recusar um grupo normal da lista.
                        val invalidoLida = target.firstOrNull { !it.matches(regexLida) }
                        require(invalidoLida == null) { "Contato ou grupo inválido: " + (invalidoLida ?: "").take(60) }
                        if (content.isNotBlank()) require(content.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe um identificador de mensagem válido." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null, target))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.FLASH) {
                        // Flash de teste: nao envia nada. `conteudo` guarda os segundos
                        // (vazio = padrao) e a aparencia vai em `alvos` como
                        // "cor=#RRGGBB"/"texto=#RRGGBB". Os limites sao os do motor.
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "O Flash não usa envio de mensagem." }
                        if (content.isNotBlank())
                            require(content.matches(Regex("[0-9]{1,3}")) && content.toInt() in 1..300) { "O Flash fica de 1 a 300 segundos." }
                        val target = alvosDoAvatar(paraValidar)
                        require(target.size <= 3) { "Aparência do Flash com campos demais." }
                        val invalido = target.firstOrNull { !it.matches(Regex("(cor|text|background)=#[0-9A-Fa-f]{6}")) }
                        require(invalido == null) { "Aparência do Flash inválida: " + (invalido ?: "").take(40) }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, emptyList(), null, "", null, 0, null, null, target))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.FIXAR_CONVERSA || tipoAcao == MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA) {
                        // 047/048: agem nos contatos/grupos escolhidos (alvos), sem
                        // enviar nada. `conteudo` guarda o valor: 1/0 para fixar e a
                        // duracao em segundos para mensagens temporarias.
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Esta tarefa não usa envio de mensagem." }
                        val target=alvosDoAvatar(paraValidar)
                        require(target.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
                        require(target.size <= 100) { "Escolha menos contatos ou grupos." }
                        val invalido=target.firstOrNull { !it.matches(Regex("[0-9A-Za-z._-]+@[a-z.]+")) }
                        require(invalido == null) { "Contato ou grupo inválido: " + (invalido ?: "").take(60) }
                        if (tipoAcao == MotorFluxo.TipoAcao.FIXAR_CONVERSA)
                            require(content == "1" || content == "0") { "Escolha fixar ou desafixar a conversa." }
                        else
                            require(content in setOf("0", "86400", "604800", "7776000")) { "Duração das mensagens temporárias inválida." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null, target))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.RESPONDER_STATUS) {
                        // Responder status: texto normal, sem citar mensagem; o identificador do
                        // status respondido e obrigatorio e vai no campo statusId do rascunho.
                        require(content.isNotBlank()) { "Resposta vazia." }
                        // O identificador do status respondido vem do evento em tempo de execucao;
                        // se o rascunho trouxer um, ele precisa ser valido.
                        val itemStatus = paraValidar.optJSONObject("statusId")
                        val idStatus = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            itemStatus?.optString("mensagem", "") ?: "", false, 0, 0, true)
                        require(idStatus.mensagem.isEmpty() || idStatus.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Identificador do status inválido." }
                        val tarefaResposta = LeitorFluxos.lerTarefaTexto(paraValidar)
                            ?: TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), content, false, 0, 0)
                        require(!tarefaResposta.citarMensagem) { "Responder status não cita mensagem." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, tarefaResposta, "", null, 0, null, idStatus))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS || tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS_ID) {
                        // Seguem o ramo da 003: nenhum texto de envio, so o identificador opcional.
                        require(content.isEmpty()) { "Status não usa texto." }
                        require(!paraValidar.has("taskText")) { "Status não usa tarefa de envio." }
                        val itemStatus = paraValidar.optJSONObject("statusId") ?: JSONObject().put("mensagem", "")
                        val idStatus = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            itemStatus.optString("mensagem", ""), false, 0, 0, true)
                        if (tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS_ID)
                            require(idStatus.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe o identificador do status." }
                        else require(idStatus.mensagem.isEmpty()) { "Status completo sem identificador." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, idStatus))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CRIAR_GRUPO || tipoAcao == MotorFluxo.TipoAcao.GERENCIAR_ADMIN) {
                        // Grupo: nome em "conteudo" e participantes em "alvos". Criar aceita
                        // a opcao ADMIN; gerenciar exige o grupo em alvos[0].
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Grupo não usa tarefa de envio." }
                        val target=alvosDoAvatar(paraValidar)
                        if (tipoAcao == MotorFluxo.TipoAcao.CRIAR_GRUPO) {
                            require(content.isNotBlank() && content.length <= 100) { "Informe o nome do grupo." }
                            require(target.isNotEmpty()) { "Escolha ao menos um participante." }
                            require(target.size <= MotorFluxo.MAX_PARTICIPANTES_GRUPO) { "Participantes demais para o grupo." }
                            target.forEach { MotorFluxo.requireParticipante(it) }
                            // ADMIN:<jid> — quem entra promovido; padrao: o primeiro.
                            list.forEach { item ->
                                require(item.startsWith("ADMIN:")) { "Opção do grupo inválida." }
                                val quem = item.removePrefix("ADMIN:")
                                MotorFluxo.requireParticipante(quem)
                                require(target.contains(quem)) { "Administrador fora da lista de participantes." }
                            }
                        } else {
                            require(content.isEmpty()) { "Promover administradores não usa texto." }
                            require(target.size >= 2) { "Escolha o grupo e ao menos um participante." }
                            require(target.size <= MotorFluxo.MAX_ADMINS_GRUPO + 1) { "Administradores demais." }
                            MotorFluxo.requireGrupo(target[0])
                            target.drop(1).forEach { MotorFluxo.requireParticipante(it) }
                            require(list.isEmpty()) { "Opção de administrador inválida." }
                        }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null, target))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.GRUPO_IMAGEM || tipoAcao == MotorFluxo.TipoAcao.GRUPO_NOME
                        || tipoAcao == MotorFluxo.TipoAcao.GRUPO_ANUNCIO || tipoAcao == MotorFluxo.TipoAcao.GRUPO_SAIR
                        || tipoAcao == MotorFluxo.TipoAcao.GRUPO_RESTRICAO || tipoAcao == MotorFluxo.TipoAcao.GRUPO_TOPICO) {
                        // Grupo existente: sem tarefa de envio e sem destinatarios comuns.
                        require(!paraValidar.has("taskText")) { "Grupo não usa tarefa de envio." }
                        val target=alvosDoAvatar(paraValidar)
                        require(target.all { it.matches(Regex("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us")) }) { "Grupo inválido." }
                        when (tipoAcao) {
                            MotorFluxo.TipoAcao.GRUPO_IMAGEM -> {
                                require(target.size == 1) { "Escolha um grupo." }
                                require(content.isEmpty() || content.matches(Regex("[a-f0-9]{32}"))) { "Imagem do grupo inválida." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_NOME -> {
                                require(target.size == 1) { "Escolha um grupo." }
                                require(content.isNotBlank() && content.length <= 100) { "Informe o novo nome do grupo." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_ANUNCIO -> {
                                require(target.size == 1) { "Escolha um grupo." }
                                require(content == "1" || content == "0") { "Escolha ativar ou desativar o modo anúncio." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_RESTRICAO -> {
                                require(target.size == 1) { "Escolha um grupo." }
                                require(content == "1" || content == "0") { "Escolha bloquear ou desbloquear." }
                                require(list.isEmpty()) { "Restrição do grupo não usa opções." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_TOPICO -> {
                                require(target.size == 1) { "Escolha um grupo." }
                                require(content.length <= 512) { "Tópico muito longo." }
                                require(list.isEmpty()) { "Tópico do grupo não usa opções." }
                            }
                            else -> {
                                require(target.isNotEmpty()) { "Escolha ao menos um grupo." }
                                require(content.isEmpty()) { "Eliminar grupos não usa texto." }
                                require(list.all { it == "APAGAR_HISTORICO" }) { "Opção de eliminar grupo inválida." }
                            }
                        }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null, target))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.GERENCIAR_PERFIL) {
                        // Ligar/desligar perfis do proprio aplicativo: sem tarefa de envio, sem
                        // midia, sem destinatario. O modo vai em `conteudo` e os alvos em `opcoes`
                        // -- sao os dois campos que todo o resto do caminho ja atravessa, e um
                        // campo novo no rascunho quebraria os perfis salvos em versoes anteriores.
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Gerenciar perfil não usa tarefa de envio." }
                        // `conteudo` e o modo padrao (era o unico do 1.1.107); cada item de
                        // `opcoes` pode trazer o modo dele na frente, "DESATIVAR:vip".
                        require(content in setOf("ATIVAR", "DESATIVAR", "INVERTER")) { "Modo do perfil inválido." }
                        require(escolhas.length() in 1..20) { "Escolha de um a vinte perfis." }
                        val modosPerfil = setOf("ATIVAR", "DESATIVAR", "INVERTER")
                        require(list.all { val sep = it.indexOf(':'); (sep < 0 || it.substring(0, sep) in modosPerfil) && it.substring(sep + 1).matches(Regex("[0-9A-Za-z_.-]{1,80}")) }) { "Identificador de perfil inválido." }
                        require(list.map { it.substring(it.indexOf(':') + 1) }.distinct().size == list.size) { "O mesmo perfil não pode aparecer duas vezes." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null, listOf<String>()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR || tipoAcao == MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA || tipoAcao == MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA) {
                        // 029/030/031: sem texto de envio, sem midia, sem destinatario.
                        require(!paraValidar.has("taskText") && !paraValidar.has("image")) { "Consulta não usa tarefa de envio." }
                        if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR) {
                            // 031: numero digitado ou contatos/grupos escolhidos na tela.
                            val target = alvosDoAvatar(paraValidar)
                            require(target.size <= ExecucaoTarefas.MAX_ALVOS_AVATAR) { "Contatos demais para o avatar." }
                            require(target.all { it.matches(Regex("[0-9]{5,20}(@s\\.whatsapp\\.net|@lid)?")) || it.matches(Regex("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us")) }) { "Contato do avatar inválido." }
                            require((content.isEmpty() || content.matches(Regex("[0-9]{5,20}"))) && (content.isNotEmpty() || target.isNotEmpty())) { "Informe o número ou escolha contatos e grupos do avatar." }
                        }
                        else if (tipoAcao == MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA) require(content.isEmpty() || content == "SO_SEM_FOTO") { "Modo da agenda inválido." }
                        else require(content.isEmpty()) { "Remover fotos não usa texto." }
                        require(tipoAcao != MotorFluxo.TipoAcao.OBTER_AVATAR || paraValidar.optJSONArray("options")?.let { o -> (0 until o.length()).all { o.optString(it) in setOf("SALVAR", "LID") } } != false) { "Opção do avatar inválida." }
                        // O ultimo argumento nomeado evita a ambiguidade entre as duas
                        // sobrecargas do construtor (localizacao x idStatus).
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, null, "", null, 0, null, null,
                            if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR) alvosDoAvatar(paraValidar) else emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.BOTOES_INTERATIVOS) {
                        // Mensagem com botoes (POST /send/buttons): o texto vai em
                        // `conteudo`, cada botao em `opcoes` no formato
                        // tipo|titulo|identificador|valor; titulo, rodape e imagem vao
                        // em campos proprios. A imagem aceita o token da galeria ou
                        // uma URL http(s), e os destinatarios continuam livres.
                        require(!paraValidar.has("image")) { "Botões não usam tarefa de imagem." }
                        require(content.isNotBlank() && content.length <= 1024) { "Escreva o texto da mensagem com botões." }
                        require(list.size in 1..MotorFluxo.MAX_BOTOES) { "A mensagem aceita de 1 a 3 botões." }
                        // Cada botao no formato tipo|titulo|identificador|valor; o titulo
                        // tem 1..20 e os ids de resposta nao podem repetir.
                        val idsUsados = HashSet<String>()
                        for (item in list) {
                            val parts = item.split("|", limit = 4)
                            require(parts.size >= 2) { "Botão em formato inválido." }
                            val tipoBotao = parts[0].trim().lowercase(Locale.ROOT)
                            val title = parts[1].trim()
                            require(title.isNotEmpty() && title.length <= MotorFluxo.MAX_TITULO_BOTAO) { "O título do botão deve ter de 1 a 20 caracteres." }
                            val identificador = parts.getOrNull(2)?.trim().orEmpty()
                            val valor = parts.getOrNull(3)?.trim().orEmpty()
                            when (tipoBotao) {
                                "reply" -> {
                                    val id = identificador.ifEmpty { title }
                                    require(idsUsados.add(id)) { "Dois botões de resposta com o mesmo identificador." }
                                }
                                "cta_url" -> require(valor.matches(Regex("(?i)^https?://\\S{3,}$"))) { "O botão de link precisa de um endereço http(s)." }
                                "cta_call" -> require(valor.matches(Regex("[0-9]{5,20}"))) { "O botão de telefone usa só dígitos." }
                                "copy" -> require(valor.isNotEmpty() && valor.length <= 200) { "O botão de copiar precisa do código." }
                                else -> throw IllegalArgumentException("Tipo de botão inválido: " + tipoBotao)
                            }
                        }
                        val buttonsTitle = text(a, "buttonsTitle", 60, false)
                        val footerButtons = text(a, "footerButtons", 60, false)
                        val mediaButtons = if (a.has("mediaButtons")) {
                            // Duas formas, escolhidas na tela: token (galeria) ou URL.
                            val source = text(a, "mediaButtons", 500, false)
                            val okToken = source.matches(token) && File(mediaDir(c), source).isFile
                            val okUrl = source.matches(Regex("(?i)^(https?://)\\S{3,}$"))
                            require(okToken || okUrl) { "Escolha uma imagem da galeria ou informe um endereço http(s)." }
                            source
                        } else ""
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), mediaButtons, buttonsTitle, footerButtons))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.LISTA_INTERATIVA || tipoAcao == MotorFluxo.TipoAcao.PIX_CARD) {
                        // Lista interativa e cartao Pix compartilham o cabecalho dos botoes
                        // (imagem, titulo e rodape). Na lista, `opcoes[0]` e' o botao e as
                        // demais sao linhas "titulo|descricao|row_id"; no Pix, `conteudo`
                        // e' a chave. Os limites sao os mesmos da API.
                        require(!paraValidar.has("image")) { "Mensagem interativa não usa tarefa de imagem." }
                        val buttonsTitle = text(a, "buttonsTitle", 60, false)
                        val footerButtons = text(a, "footerButtons", 60, false)
                        val mediaButtons = if (a.has("mediaButtons")) {
                            val source = text(a, "mediaButtons", 500, false)
                            val okToken = source.matches(token) && File(mediaDir(c), source).isFile
                            val okUrl = source.matches(Regex("(?i)^(https?://)\\S{3,}$"))
                            require(okToken || okUrl) { "Escolha uma imagem da galeria ou informe um endereço http(s)." }
                            source
                        } else ""
                        if (tipoAcao == MotorFluxo.TipoAcao.LISTA_INTERATIVA) {
                            // A lista nao tem imagem de cabecalho (o ListMessage do
                            // WhatsApp nao tem esse campo).
                            require(mediaButtons.isEmpty()) { "A lista não tem imagem de cabeçalho." }
                            require(content.isNotBlank() && content.length <= 1024) { "Escreva o texto da mensagem da lista." }
                            require(list.size >= 2) { "A lista precisa do botão e de ao menos uma linha." }
                            val ids = HashSet<String>()
                            for (i in list.indices) {
                                val parts = list[i].split("|", limit = 3)
                                if (i == 0) {
                                    val label = parts[0].trim()
                                    require(label.isNotEmpty() && label.length <= MotorFluxo.MAX_TITULO_BOTAO) { "O botão da lista deve ter de 1 a 20 caracteres." }
                                    continue
                                }
                                val title = parts[0].trim()
                                require(title.isNotEmpty() && title.length <= MotorFluxo.MAX_TITULO_LINHA) { "O título da linha deve ter de 1 a 24 caracteres." }
                                require((parts.getOrNull(1)?.trim().orEmpty()).length <= MotorFluxo.MAX_DESCRICAO_LINHA) { "A descrição da linha vai até 72 caracteres." }
                                val id = parts.getOrNull(2)?.trim().orEmpty().ifEmpty { title }
                                require(ids.add(id)) { "Duas linhas da lista com o mesmo identificador." }
                            }
                            require(list.size - 1 <= MotorFluxo.MAX_LINHAS_LISTA || MotorFluxo.paginaLista(list)) { "Acima de 30 linhas ative a paginação." }
                        } else {
                            require(content.isNotBlank() && content.length <= 200) { "Informe a chave Pix (até 200 caracteres)." }
                            require(mediaButtons.isNotEmpty()) { "O cartão Pix precisa de uma imagem." }
                            require(list.isEmpty()) { "O cartão Pix não usa linhas." }
                        }
                        // Cartao Pix: nome do titular e tipo da chave (CPF, e-mail...) sao
                        // de apresentacao e vao no corpo do cartao.
                        val pixTitular = text(a, "pixTitular", 60, false)
                        val pixKeyType = text(a, "pixKeyType", 40, false)
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), mediaButtons, buttonsTitle, footerButtons,
                            pixTitular, pixKeyType, emptyList(), "", "", emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CARROSSEL) {
                        // Carrossel (POST /send/carousel): corpo em `conteudo`, caminhos em
                        // `carrosselImagens` (2 a 10, PNG/JPEG) e um titulo opcional por cartao.
                        require(content.isNotBlank() && content.length <= 1024) { "Escreva o texto do carrossel." }
                        val paths = text(a, "carrosselImagens", 4000, false)
                            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        require(paths.size in 2..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "O carrossel precisa de 2 a 10 imagens." }
                        // Tres origens: token da galeria, caminho absoluto do celular ou
                        // URL. O envio da galeria sobe os arquivos em multipart.
                        val daGaleria = paths.count { it.matches(token) }
                        require(daGaleria == 0 || daGaleria == paths.size) { "Escolha todas as imagens da galeria ou todas por caminho do celular." }
                        for (path in paths) {
                            if (path.matches(token)) {
                                require(File(mediaDir(c), path).isFile) { "Imagem do carrossel não encontrada na galeria." }
                                continue
                            }
                            // A API do carrossel nao baixa link: so' caminho absoluto.
                            val bottom = path.lowercase(java.util.Locale.ROOT)
                            val ok = path.startsWith("/") && (bottom.endsWith(".png") || bottom.endsWith(".jpg") || bottom.endsWith(".jpeg"))
                            require(ok) { "As imagens do carrossel precisam ser PNG ou JPEG da galeria ou um caminho do celular." }
                        }
                        val titulos = if (a.has("carrosselTitulos")) {
                            val arr = a.getJSONArray("carrosselTitulos")
                            (0 until arr.length()).map { arr.getString(it) }
                        } else emptyList()
                        require(titulos.isEmpty() || titulos.size == paths.size) { "Um título para cada imagem do carrossel." }
                        require(titulos.all { it.length <= 60 }) { "Título do cartão longo demais." }
                        val button = text(a, "carouselButton", 20, false)
                        require(list.isEmpty()) { "O carrossel não usa linhas." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), emptyList(), paths.joinToString(","), button, titulos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.MENCAO_FANTASMA) {
                        // Mencao fantasma (POST /send/message com "mentions"): a mensagem e'
                        // `conteudo` e as pessoas vao no array; "@everyone" marca o grupo todo.
                        require(content.isNotBlank() && content.length <= 4096) { "Escreva a mensagem da menção." }
                        val arr = if (a.has("mencoes")) a.getJSONArray("mencoes") else org.json.JSONArray()
                        val mencoes = (0 until arr.length()).map { arr.getString(it).trim() }
                        require(mencoes.isNotEmpty()) { "Escolha quem será mencionado (ou @everyone)." }
                        for (m in mencoes) {
                            require(m == "@everyone" || m.replace(Regex("\\D"), "").matches(Regex("[0-9]{5,20}"))) { "Menção precisa do número completo (DDI + DDD + número)." }
                        }
                        require(list.isEmpty()) { "A menção não usa linhas." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), mencoes, "", "", emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CHAMADA) {
                        // Chamada (POST /send/call): `conteudo` e o token do arquivo da
                        // galeria (que precisa existir) ou vazio; a URL publica e a
                        // duracao vao em campos proprios. Sem audio, a chamada so' toca.
                        val token = content.trim()
                        if (token.isNotEmpty()) {
                            require(token.matches(Regex("[a-f0-9]{32}")) && java.io.File(mediaDir(c), token).isFile) { "Áudio da chamada não encontrado no aparelho." }
                            require(!a.has("taskText") && !a.has("taskAudio")) { "A chamada não usa mensagem nem legenda." }
                        }
                        val duracao = if (a.has("callDuration")) a.opt("callDuration") else 0
                        require(duracao is Int && (duracao as Int) in 0..600) { "A chamada dura de 1 a 600 segundos." }
                        val url = text(a, "callAudioUrl", 500, false)
                        require(url.isEmpty() || url.matches(Regex("^(https?://)\\S{3,}\$"))) { "A URL do áudio precisa começar com http:// ou https://" }
                        require(url.isEmpty() || token.isEmpty()) { "Escolha um arquivo de áudio ou uma URL, não os dois." }
                        require(list.isEmpty()) { "A chamada não usa linhas." }
                        actions.add(MotorFluxo.Acao(tipoAcao, token, emptyList(), duracao as Int, url))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.LINK) {
                        // Link: endereco valido em `conteudo`; titulo e descricao do
                        // preview em opcoes[0] e opcoes[1] (podem ficar vazios).
                        require(content.matches(Regex("(?i)^(https?://|www\\.)\\S{3,}$"))) { "Informe um link válido, começando com https://" }
                        require(list.size <= 2) { "Link aceita no máximo título e descrição." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "", null, 0, null, null))
                    } else {
                        // Envio de texto: uma tarefa com mensagem vazia salvaria e depois
                        // nao mandaria nada no aparelho. Midia ja' e' barrada pelo token.
                        if (tipoAcao == MotorFluxo.TipoAcao.TEXTO || tipoAcao == MotorFluxo.TipoAcao.STATUS_TEXTO)
                            require(content.isNotBlank()) { "Tarefa ${k + 1}: preencha a mensagem." }
                        actions.add(MotorFluxo.Acao(tipoAcao, content, list, LeitorFluxos.lerTarefaTexto(paraValidar), "", LeitorFluxos.lerImagem(paraValidar), encerramento as Int, localizacao))
                    }
                }
                for (k in 0 until opcoesJson.length()) {
                    // `regra` tem de chegar aqui tambem: sem ela a validacao do salvamento veria
                    // todas as opcoes num grupo so' e barraria "1" em dois menus diferentes.
                    val o=opcoesJson.getJSONObject(k); options.add(MotorFluxo.Opcao(text(o,"response",200), text(o,"target",80), if (o.has("description")) text(o,"description",200,false) else "", o.optString("regra","")))
                }
                require(actions.count { it.type == MotorFluxo.TipoAcao.ENQUETE } <= 1) { "Cada etapa aceita no máximo uma enquete." }
                // Um status sobe para o proprio numero: publicar dois na mesma etapa
                // mandaria o segundo por cima do primeiro sem o usuario perceber.
                require(actions.count { it.publicaStatus() } <= 1) { "Cada etapa aceita no máximo um status." }
                require(actions.count { it.type == MotorFluxo.TipoAcao.RESPONDER_STATUS } <= 1) { "Cada etapa aceita no máximo uma resposta a status." }
                require(actions.filter { it.type == MotorFluxo.TipoAcao.ENQUETE }.all { it.options.size in 2..12 }) { "A enquete precisa de 2 a 12 opções." }
                require(actions.filter { it.type == MotorFluxo.TipoAcao.LINK }.all { it.content.matches(Regex("(?i)^(https?://|www\\.)\\S{3,}$")) }) { "Link inválido." }
                val enquete=actions.firstOrNull { it.type == MotorFluxo.TipoAcao.ENQUETE }
                if (enquete != null && options.isNotEmpty()) require(options.all { o -> enquete.options.any { it.trim().equals(o.response.trim(),true) } }) { "As respostas da etapa devem corresponder às opções da enquete." }
                require(!e.has("showMenu") || e.opt("showMenu") is Boolean) { "Opção de menu inválida." }
                etapas.add(MotorFluxo.Etapa(text(e,"id",80),actions,options,e.optBoolean("showMenu",false),actions.size,if (e.has("name")) text(e,"name",40,false) else ""))
            }
            require(!f.has("service") || f.opt("service") is Boolean) { "O atendimento precisa ser sim ou não." }
            if(f.has("service") && !f.getBoolean("service")) require(etapas.size==1 && etapas[0].options.isEmpty()) { "Atendimento desativado não pode conter opções ou etapas adicionais." }
            val fluxo=if(multi) MotorFluxo.Fluxo(id,account,f.getBoolean("active"),origem,inicio,etapas,gatilhos,MotorFluxo.Operador.valueOf(f.getString("triggerOperator")),f.optBoolean("incluirProprias",false),f.optBoolean("repetirGatilho",false))
            else MotorFluxo.Fluxo(id,account,f.getBoolean("active"),origem,type,comp,gatilho,inicio,etapas)
            if(type==MotorFluxo.TipoEvento.HORARIO) {
                val initial=fluxo.steps[inicio]!!
                require(etapas.size==1 && initial.options.isEmpty() && initial.actions.isNotEmpty()) { "Agendamento requer tarefas sem atendimento." }
                require(initial.actions.all { (it.type==MotorFluxo.TipoAcao.TEXTO || (it.type==MotorFluxo.TipoAcao.IMAGEM && it.image!=null) || (it.type==MotorFluxo.TipoAcao.VIDEO && it.image!=null) || (it.type==MotorFluxo.TipoAcao.AUDIO && it.image!=null) || (it.type==MotorFluxo.TipoAcao.DOCUMENTO && it.image!=null) || it.type==MotorFluxo.TipoAcao.LOCATION) && it.taskText!=null && it.taskText.target!=TarefaTexto.Destino.CONVERSA_DO_EVENTO }) { "Agendamento requer tarefas de envio com destinatários definidos." }
            }
        }
    }

    /** Copia URI escolhida pelo usuário; o token não revela nome nem caminho de origem. */
    fun importar(c: Context, uri: Uri, mimeEsperado: String): String {
        require(uri.scheme == "content" && mimeEsperado in setOf("image", "audio", "video", "document")) { "O arquivo escolhido não é uma mídia aceita." }
        val mime = c.contentResolver.getType(uri).orEmpty().lowercase(java.util.Locale.ROOT)
        // "document" nao e uma familia de MIME: o PDF chega como application/pdf,
        // entao o startsWith("document/") recusava 100% dos arquivos.
        if (mimeEsperado=="document") require(mime=="application/pdf" || mime.isEmpty() || mime=="application/octet-stream") { "Selecione um documento PDF." }
        else require(mime.startsWith("$mimeEsperado/")) { "Tipo de arquivo não corresponde à ação." }
        if (mimeEsperado=="image") require(mime in setOf("image/jpeg", "image/png")) { "Selecione uma imagem PNG ou JPEG." }
        if (mimeEsperado=="video") require(mime in setOf("video/mp4", "video/3gpp", "video/3gp")) { "Selecione um vídeo MP4 ou 3GP." }
        if (mimeEsperado=="audio") require(mime in setOf("audio/mpeg", "audio/mp3", "audio/ogg", "audio/opus", "audio/m4a", "audio/x-m4a", "audio/mp4", "audio/aac", "audio/wav", "audio/x-wav", "audio/amr", "audio/3gpp")) { "Selecione um áudio MP3, OGG, M4A, WAV, AAC ou AMR." }
        val dir=mediaDir(c); check(dir.isDirectory || dir.mkdirs())
        val id=UUID.randomUUID().toString().replace("-", ""); val target=File(dir,id); val temporario=File(dir,".$id.tmp")
        try {
            val input=c.contentResolver.openInputStream(uri) ?: error("Arquivo indisponível.")
            input.use { source -> FileOutputStream(temporario).use { out ->
                val buffer=ByteArray(32 * 1024); var total=0L; val limiteMidia=if(mimeEsperado=="video" || mimeEsperado=="document") 50L*1024L*1024L else MAX_MEDIA
                while (true) { val n=source.read(buffer); if(n<0) break; if(n==0) continue; total+=n
                    require(total <= limiteMidia) { if(mimeEsperado=="video" || mimeEsperado=="document") "Arquivo excede 50 MB." else "Arquivo excede 25 MB." }; out.write(buffer,0,n)
                }
                require(total>0) { "Arquivo vazio." }; out.fd.sync()
            } }
            // Alguns gerenciadores mandam MIME generico para PDF. Vale o conteudo: "%PDF".
            if (mimeEsperado=="document") {
                val header=ByteArray(4)
                val lidos=java.io.FileInputStream(temporario).use { it.read(header) }
                require(lidos==4 && String(header,Charsets.US_ASCII)=="%PDF") { "Selecione um documento PDF." }
            }
            check(temporario.renameTo(target)) { "Não foi possível guardar a mídia." }
            return id
        } finally { if (temporario.exists()) temporario.delete() }
    }
    fun arquivoMidia(c: Context, id: String): File {
        require(token.matches(id)) { "O identificador da mídia é inválido." }; val f=File(mediaDir(c),id); require(f.isFile) { "Mídia não encontrada." }; return f
    }

    /** 031: contatos/grupos escolhidos na tela (JIDs), vazio quando so ha numero. */
    private fun alvosDoAvatar(action: JSONObject): List<String> =
        action.optJSONArray("target")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList()
}
