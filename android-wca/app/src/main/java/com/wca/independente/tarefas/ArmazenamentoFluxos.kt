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
    private fun arquivo(c: Context) = File(pasta(c), "fluxos.json")
    private fun midias(c: Context) = File(pasta(c), "midias")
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
        val f = arquivo(c)
        if (!f.exists()) { lidoMarca = ""; lidoTexto = ""; return@synchronized JSONObject().put("versao", 1).put("fluxos", JSONArray()).toString() }
        check(f.isFile && f.length() in 1..MAX_JSON.toLong()) { "Arquivo de fluxos inválido; dados preservados." }
        val marca = f.length().toString() + '@' + f.lastModified().toString()
        if (marca == lidoMarca && lidoTexto.isNotEmpty()) return@synchronized lidoTexto
        f.readText(Charsets.UTF_8).also { validar(c, it); lidoTexto = it; lidoMarca = marca }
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
    fun salvar(c: Context, json: String) = synchronized(lock) {
        validar(c, json)
        // Perfis já existentes com nomes iguais continuam carregáveis; não introduzir novos pares duplicados.
        val antigos=if(arquivo(c).exists()) paresNomesRepetidos(arquivo(c).readText(Charsets.UTF_8)) else emptySet()
        require(paresNomesRepetidos(json).all { it in antigos }) { "Já existe um perfil com este nome." }
        val dir = pasta(c); check(dir.isDirectory || dir.mkdirs()) { "Pasta de tarefas indisponível." }
        val a = AtomicFile(arquivo(c)); val out = a.startWrite()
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
        require(pedidos.all { (_, modo) -> modo in setOf("ATIVAR", "DESATIVAR", "INVERTER") }) { "Modo do perfil inválido." }
        val pedido = LinkedHashMap<String, String>()
        for ((id, modo) in pedidos) pedido[id] = modo
        val raiz = JSONObject(listar(c))
        val fluxos = raiz.getJSONArray("fluxos")
        val gravados = ArrayList<String>()
        val esperado = HashMap<String, Boolean>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            val id = texto(f, "id", 80)
            val modo = pedido[id] ?: continue
            gravados.add(id)
            val antes = f.optBoolean("ativo", false)
            val depois = if (modo == "INVERTER") !antes else modo == "ATIVAR"
            if (antes == depois) continue
            f.put("ativo", depois); esperado[id] = depois
        }
        if (esperado.isNotEmpty()) salvar(c, raiz.toString())
        // Confirmacao pelo aparelho: so entra na lista o que a relida mostra daquele jeito.
        val conferido = JSONObject(listar(c)).getJSONArray("fluxos")
        val noEstado = HashMap<String, Boolean>()
        for (i in 0 until conferido.length()) {
            val f = conferido.getJSONObject(i)
            noEstado[texto(f, "id", 80)] = f.optBoolean("ativo", false)
        }
        val confirmados = gravados.filter { alvo ->
            val quer = esperado[alvo] ?: noEstado[alvo]
            noEstado.containsKey(alvo) && noEstado[alvo] == quer
        }
        EstadoPerfis(confirmados, esperado.keys.filter { noEstado[it] == esperado[it] }, pedido.keys.toList().filter { !gravados.contains(it) })
    }

    /** Evita flags de regex que não são suportadas pelo ICU de alguns aparelhos Android. */
    private fun normalizarNome(texto:String):String {
        val origem=java.text.Normalizer.normalize(texto,java.text.Normalizer.Form.NFKC)
        val out=StringBuilder();var espaco=false;var i=0
        while(i<origem.length) {
            val cp=Character.codePointAt(origem,i);i+=Character.charCount(cp)
            if(Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp==0xFEFF) { if(out.isNotEmpty())espaco=true }
            else { if(espaco)out.append(' ');out.appendCodePoint(cp);espaco=false }
        }
        return out.toString().lowercase(java.util.Locale.ROOT)
    }
    private fun paresNomesRepetidos(json:String): Set<Pair<String,String>> {
        val arr=JSONObject(json).getJSONArray("fluxos");val nomes=HashMap<String,MutableList<String>>()
        for(i in 0 until arr.length()) {
            val f=arr.getJSONObject(i);val nome=normalizarNome(f.getString("nome"))
            nomes.getOrPut(nome) { mutableListOf() }.add(f.getString("id"))
        }
        val pares=mutableSetOf<Pair<String,String>>()
        for(ids in nomes.values) { ids.sort();for(a in ids.indices)for(b in a+1 until ids.size)pares.add(ids[a] to ids[b]) }
        return pares
    }
    private fun texto(o: JSONObject, key: String, max: Int, obrigatorio: Boolean = true): String {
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
    fun validar(c: Context, json: String) {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_JSON) { "Fluxos excedem o limite." }
        val root = JSONObject(json); require(root.optInt("versao", -1) == 1) { "Versão de fluxos não suportada." }
        val fluxos = array(root, "fluxos", 100); val ids = HashSet<String>()
        for (i in 0 until fluxos.length()) {
            val f = fluxos.getJSONObject(i)
            val id = texto(f, "id", 80); require(ids.add(id)) { "Identificador repetido." }
            texto(f, "nome", 120); val conta = texto(f, "conta", 150); texto(f, "dispositivo", 150)
            require(f.opt("ativo") is Boolean) { "Estado inválido." }
            require(!f.has("horarioAtivo") || f.opt("horarioAtivo") is Boolean) { "O horário ativo precisa ser sim ou não." }
            if (f.optBoolean("horarioAtivo",false)) {
                val ini=texto(f,"horarioInicio",5);val fim=texto(f,"horarioFim",5)
                require(ini.matches(Regex("[0-2][0-9]:[0-5][0-9]")) && fim.matches(Regex("[0-2][0-9]:[0-5][0-9]"))) { "Informe o horário no formato HH:MM." }
                java.time.LocalTime.parse(ini);java.time.LocalTime.parse(fim)
                val dias=array(f,"diasAtivos",7);val vistos=HashSet<Int>()
                for(n in 0 until dias.length()) { val x=dias.opt(n);require(x is Int && x in 1..7 && vistos.add(x)) { "Informe os dias da semana (1 a 7), sem repetir." } }
                val rep=f.opt("intervaloFaixaMin");require(rep==null || rep is Int && rep in 1..1440) { "Informe a repetição de 1 a 1440 minutos." }
            }
            if(f.has("origensPermitidas")) {
                val lista=array(f,"origensPermitidas",500); val vistos=HashSet<String>()
                for(n in 0 until lista.length()) { require(lista.opt(n) is String) { "Conversa inválida na lista do perfil." }; val valor=lista.getString(n);require(valor.length <= 100) { "O nome da conversa é longo demais." };require(vistos.add(FiltroOrigens.normalizar(valor))) { "A mesma conversa está repetida na lista." } }
            }
            if(f.has("modoOrigem")) {
                val modo=texto(f,"modoOrigem",20);require(modo in setOf("TODAS","SELECIONADAS")) { "Escolha se o perfil vale para todas as conversas ou só para as selecionadas." }
                val origens=f.optJSONArray("origensPermitidas") ?: JSONArray()
                require((modo=="TODAS" && origens.length()==0) || (modo=="SELECIONADAS" && origens.length()>0)) { "Escolha pelo menos uma conversa ou permita todas." }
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
            val espera = f.opt("atrasoSegundos")
            require(espera == null || espera is Int && espera in 0..3600) { "Informe o tempo de espera de 0 a 3600 segundos." }
            require(!f.has("comentario") || f.opt("comentario") is String && f.getString("comentario").length <= 500) { "A nota do perfil passa de 500 caracteres." }
            val origem = MotorFluxo.Origem.valueOf(texto(f, "origem", 20))
            val tipo = MotorFluxo.TipoEvento.valueOf(texto(f, "tipoGatilho", 30))
            val multi=f.has("gatilhos")
            require(!multi || tipo!=MotorFluxo.TipoEvento.HORARIO) { "Horário marcado não combina com outros gatilhos." }
            val gatilhos=if(!multi) emptyList() else {
                val arr=array(f,"gatilhos",8);require(arr.length() in 0..8) { "Escolha ao menos um gatilho." }
                if(arr.length()==0) {
                    // Perfil com a faixa como unico gatilho: vale com o "A cada"
                    // (repeticao dentro da janela) ou com Inicio = Fim (um envio
                    // por dia naquele horario). Sem nenhum dos dois nao ha quando
                    // rodar -- ai sim a faixa nao serve sozinha.
                    val ativa=f.optBoolean("horarioAtivo",false)
                    val repeticao=f.optInt("intervaloFaixaMin",0) in 1..1440
                    val horaOk=Regex("[0-2][0-9]:[0-5][0-9]")
                    val umPorDia=f.optString("horarioInicio","").matches(horaOk) && f.optString("horarioInicio","")==f.optString("horarioFim","")
                    require(ativa && (repeticao || umPorDia)) { "Escolha ao menos um gatilho." }
                }
                val op=texto(f,"operadorGatilhos",2);require(op in setOf("E","OU")) { "Operador de gatilhos inválido." }
                (0 until arr.length()).map { k ->
                    val g=arr.getJSONObject(k)
                    val fg=g.optJSONArray("formatos") ?: JSONArray();require(fg.length()<=10) { "No máximo 10 formatos por gatilho." }
                    val lista=(0 until fg.length()).map { n -> require(fg.opt(n) is String) { "Formato de mídia inválido no gatilho." }; fg.getString(n) }
                    require(!g.has("comparacao") || g.opt("comparacao") is String) { "A comparação do gatilho precisa ser texto." };require(!g.has("texto") || g.opt("texto") is String) { "O texto do gatilho precisa ser texto." }
                    // Cartao do carrossel: 0 (qualquer) ate 10, so' no gatilho CARROSSEL.
                    val cartao=g.opt("cartao");require(cartao==null || cartao is Int && cartao in 0..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "Cartão do carrossel inválido." }
                    // Resposta de enquete: filtros opcionais (pergunta, titulo e
                    // respostas aceitas). Campo ausente = qualquer enquete/voto.
                    require(!g.has("enquetePergunta") || g.opt("enquetePergunta") is String) { "A pergunta da enquete precisa ser texto." }
                    require(!g.has("enqueteTitulo") || g.opt("enqueteTitulo") is String) { "O título da enquete precisa ser texto." }
                    val opEnq=g.optJSONArray("enqueteOpcoes") ?: JSONArray()
                    require(opEnq.length()<=12) { "Respostas demais" }
                    val listaEnq=(0 until opEnq.length()).map { n -> require(opEnq.opt(n) is String) { "Resposta inválida" }; opEnq.getString(n) }
                    // Chamada: so' o filtro de tipo (audio/video). Quem ligou e' a lista
                    // de conversas do topo -- um filtro so'. Um JSON antigo com
                    // "chamadaNumeros" e' lido e esquecido, nunca rejeitado.
                    require(!g.has("chamadaTipo") || g.opt("chamadaTipo") is String) { "Tipo de chamada inválido." }
                    // Notificacao de app: pacote e campo tem de ser texto, "novos" tem de ser
                    // booleano. Campo ausente = os padroes (qualquer app, AMBOS, novos).
                    require(!g.has("notificacaoApp") || g.opt("notificacaoApp") is String) { "Aplicativo da notificação inválido." }
                    require(!g.has("notificacaoCampo") || g.opt("notificacaoCampo") is String) { "Campo da notificação inválido." }
                    require(!g.has("notificacaoSemGrupo") || g.opt("notificacaoSemGrupo") is Boolean) { "O filtro de resumo do grupo precisa ser sim ou não." }
                    require(!g.has("notificacaoNovos") || g.opt("notificacaoNovos") is Boolean) { "O filtro de notificações novas precisa ser sim ou não." }
                    MotorFluxo.Gatilho(MotorFluxo.TipoEvento.valueOf(texto(g,"tipo",30)),MotorFluxo.Comparacao.valueOf(g.optString("comparacao","IGUAL")),g.optString("texto",""),lista,g.optInt("cartao",0),
                        g.optString("enquetePergunta",""),g.optString("enqueteTitulo",""),listaEnq,g.optString("chamadaTipo",""),
                        g.optString("notificacaoApp",""),g.optString("notificacaoCampo","AMBOS"),g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",false))
                }.also { gs ->
                    if(op=="E") {
                        val grupo={ t: MotorFluxo.TipoEvento -> if(t in setOf(MotorFluxo.TipoEvento.MIDIA,MotorFluxo.TipoEvento.IMAGEM,MotorFluxo.TipoEvento.AUDIO,MotorFluxo.TipoEvento.VIDEO,MotorFluxo.TipoEvento.DOCUMENTO)) MotorFluxo.TipoEvento.MIDIA else t }
                        val conteudo=gs.mapNotNull { when(it.tipo) { MotorFluxo.TipoEvento.QUALQUER,MotorFluxo.TipoEvento.BOAS_VINDAS -> null; else -> grupo(it.tipo) } }.toSet()
                        require(conteudo.size<=1) { "Esta combinação com E nunca dispara: uma mensagem não pode ser de dois tipos ao mesmo tempo." }
                        for(kind in conteudo) {
                            val listas=gs.filter { grupo(it.tipo)==kind }.map { it.formatos.toSet() }.filter { it.isNotEmpty() }
                            if(listas.size>1) require(listas.reduce { acc,s -> acc.intersect(s) }.isNotEmpty()) { "Os formatos escolhidos não combinam com E." }
                        }
                    }
                    if(gs.any { it.tipo==MotorFluxo.TipoEvento.BOAS_VINDAS }) { val h=f.opt("horasInatividade"); require(h is Int && h in 1..720) { "Informe inatividade de 1 a 720 horas." } }
                }
            }
            if(!multi && tipo==MotorFluxo.TipoEvento.BOAS_VINDAS) { val h=f.opt("horasInatividade"); require(h is Int && h in 1..720) { "Informe inatividade de 1 a 720 horas." } }
            if(tipo==MotorFluxo.TipoEvento.HORARIO) {
                val modo=f.optString("modoAgendamento","SEMANAL");require(modo in setOf("SEMANAL","UNICA")) { "Escolha um agendamento semanal ou de única vez." }
                if(modo=="UNICA") { val data=java.time.LocalDate.parse(texto(f,"dataAgendada",10));val hora=java.time.LocalTime.parse(texto(f,"horaAgendada",5));val offsets=java.time.ZoneId.systemDefault().rules.getValidOffsets(data.atTime(hora));require(offsets.isNotEmpty()) { "Horário inexistente neste fuso." } }
                val hora=texto(f,"horaAgendada",5);require(hora.matches(Regex("[0-2][0-9]:[0-5][0-9]"))) { "Informe a hora agendada no formato HH:MM." };java.time.LocalTime.parse(hora)
                val dias=array(f,"diasAgendamento",7);val vistos=HashSet<Int>()
                for(n in 0 until dias.length()) { val x=dias.opt(n);require(x is Int && x in 1..7 && vistos.add(x)) { "Informe os dias da semana (1 a 7), sem repetir." } }
                val intervalo=f.opt("intervaloAgendamento");require(intervalo==null || intervalo is Int && intervalo in 1..720) { "Informe repetição de 1 a 720 minutos." }
                if(intervalo is Int) { val fim=f.optString("horaFimAgendamento","");require(fim.matches(Regex("[0-2][0-9]:[0-5][0-9]")) && fim.length<=5) { "Informe o término da repetição." };require(java.time.LocalTime.parse(fim).isAfter(java.time.LocalTime.parse(hora))) { "O término precisa ser depois do início." } }
            }
            val comp = MotorFluxo.Comparacao.valueOf(texto(f, "comparacao", 20))
            val gatilho = texto(f, "gatilho", 1000, false); val inicio = texto(f, "inicio", 80)
            if(multi) require(tipo==MotorFluxo.TipoEvento.QUALQUER && gatilho.isEmpty()) { "Gatilhos inválidos." }
            val etapasJson = array(f, "etapas", 200); val etapas = ArrayList<MotorFluxo.Etapa>()
            for (j in 0 until etapasJson.length()) {
                val e = etapasJson.getJSONObject(j); val acoesJson = array(e, "acoes", 30)
                val opcoesJson = array(e, "opcoes", 50)
                if(e.has("posicaoMenu")) require(e.opt("posicaoMenu") is Int && e.getInt("posicaoMenu") in 0..acoesJson.length()) { "Ordem inválida." }
                val acoes = ArrayList<MotorFluxo.Acao>(); val opcoes = ArrayList<MotorFluxo.Opcao>()
                for (k in 0 until acoesJson.length()) {
                    val a = acoesJson.getJSONObject(k)
                    // Dizer QUAL tarefa do perfil falhou: o aviso so mostrava o nome do
                    // campo, sem indicar em qual tarefa do caminho ele estava.
                    val tipoAcao = try { MotorFluxo.TipoAcao.valueOf(texto(a, "tipo", 20)) }
                        catch (erro: Exception) { throw IllegalArgumentException("Tarefa ${k + 1}: ${erro.message}") }
                    // "conteudo" e' opcional na leitura: varios tipos (marcar como lida,
                    // sair de grupos, status) usam a chave VAZIA de proposito, e cada tipo
                    // decide abaixo se aceita vazio. Exigir aqui recusava perfis validos
                    // com "Campo inválido: conteudo" antes de chegar na regra do tipo.
                    val conteudo = try { texto(a, "conteudo", 5000, false) }
                        catch (erro: Exception) { throw IllegalArgumentException("Tarefa ${k + 1}: ${erro.message}") }
                    val escolhas = array(a, "opcoes", 20); val lista = ArrayList<String>()
                    // Botoes: cada opcao e' "tipo|titulo|id|valor" e pode ter campos
                    // vazios no meio (titulo ainda nao digitado), por isso o limite
                    // maior e a checagem propria no ramo do tipo.
                    val ehBotoes = tipoAcao == MotorFluxo.TipoAcao.BOTOES_INTERATIVOS
                    for (n in 0 until escolhas.length()) {
                        require(escolhas.opt(n) is String) { "Escolha inválida na lista de opções." }; val valor = escolhas.getString(n)
                        if (ehBotoes) require(valor.length <= 600) { "Botão longo demais." }
                        else require(valor.isNotBlank() && valor.length <= 200) { "Opção inválida." }
                        lista.add(valor)
                    }
                    if (tipoAcao in setOf(MotorFluxo.TipoAcao.IMAGEM, MotorFluxo.TipoAcao.AUDIO, MotorFluxo.TipoAcao.VIDEO, MotorFluxo.TipoAcao.DOCUMENTO,
                            MotorFluxo.TipoAcao.STATUS_IMAGEM, MotorFluxo.TipoAcao.STATUS_VIDEO)) {
                        require(token.matches(conteudo) && File(midias(c), conteudo).isFile) { "Mídia privada não encontrada." }
                    }
                    if (a.has("tarefaImagem") && a.getJSONObject("tarefaImagem").has("imagens")) {
                        val imagens=a.getJSONObject("tarefaImagem").getJSONArray("imagens");require(imagens.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until imagens.length()) {
                            val item=imagens.getJSONObject(z);val idImagem=texto(item,"token",32);val legenda=texto(item,"legenda",5000,false)
                            val im=a.getJSONObject("tarefaImagem");val efetiva=if(im.optBoolean("usarLegendaComum",false)) texto(im,"legendaComum",5000,false) else legenda
                            if(a.getJSONObject("tarefaTexto").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada imagem." }
                            require(token.matches(idImagem) && File(midias(c),idImagem).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(imagens.getJSONObject(0).getString("token")==conteudo) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("tarefaVideo") && a.getJSONObject("tarefaVideo").has("videos")) {
                        val videos=a.getJSONObject("tarefaVideo").getJSONArray("videos");require(videos.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until videos.length()) {
                            val item=videos.getJSONObject(z);val idVideo=texto(item,"token",32);val legenda=texto(item,"legenda",5000,false)
                            val vd=a.getJSONObject("tarefaVideo");val efetiva=if(vd.optBoolean("usarLegendaComum",false)) texto(vd,"legendaComum",5000,false) else legenda
                            if(a.getJSONObject("tarefaTexto").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada vídeo." }
                            require(token.matches(idVideo) && File(midias(c),idVideo).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(videos.getJSONObject(0).getString("token")==conteudo) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("tarefaAudio") && a.getJSONObject("tarefaAudio").has("audios")) {
                        val audios=a.getJSONObject("tarefaAudio").getJSONArray("audios");require(audios.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until audios.length()) {
                            val item=audios.getJSONObject(z);val idAudio=texto(item,"token",32);texto(item,"legenda",5000,false)
                            require(token.matches(idAudio) && File(midias(c),idAudio).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(audios.getJSONObject(0).getString("token")==conteudo) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    if (a.has("tarefaDocumento") && a.getJSONObject("tarefaDocumento").has("documentos")) {
                        val documentos=a.getJSONObject("tarefaDocumento").getJSONArray("documentos");require(documentos.length() in 1..30) { "A tarefa aceita no máximo 30 arquivos." }
                        for (z in 0 until documentos.length()) {
                            val item=documentos.getJSONObject(z);val idArquivo=texto(item,"token",32);val legenda=texto(item,"legenda",5000,false)
                            val dc=a.getJSONObject("tarefaDocumento");val efetiva=if(dc.optBoolean("usarLegendaComum",false)) texto(dc,"legendaComum",5000,false) else legenda
                            if(a.getJSONObject("tarefaTexto").getInt("digitando")>0) require(efetiva.isNotBlank()) { "Digitação exige legenda em cada arquivo." }
                            require(token.matches(idArquivo) && File(midias(c),idArquivo).isFile) { "Arquivo da mídia não encontrado no aparelho." }
                        }
                        require(documentos.getJSONObject(0).getString("token")==conteudo) { "A primeira mídia escolhida precisa ser a que vai no envio." }
                    }
                    val chaveComum=if(a.optJSONObject("tarefaVideo")?.optBoolean("usarLegendaComum",false)==true) "tarefaVideo" else if(a.optJSONObject("tarefaDocumento")?.optBoolean("usarLegendaComum",false)==true) "tarefaDocumento" else if(a.optJSONObject("tarefaImagem")?.optBoolean("usarLegendaComum",false)==true) "tarefaImagem" else null
                    val paraValidar=if(chaveComum!=null) JSONObject(a.toString()).also { copia -> copia.getJSONObject(chaveComum).put("legenda",a.getJSONObject(chaveComum).getString("legendaComum")) } else a
                    val encerramento = if (a.has("encerramentoMinutos")) a.opt("encerramentoMinutos") else 0
                    require(encerramento is Int && (encerramento as Int) in 0..MotorFluxo.MAX_ENCERRAMENTO_MINUTOS) { "Prazo da enquete inválido." }
                    require(encerramento == 0 || tipoAcao == MotorFluxo.TipoAcao.ENQUETE) { "Prazo só existe em enquete." }
                    val localizacao = if (tipoAcao == MotorFluxo.TipoAcao.LOCALIZACAO) {
                        require(a.opt("localizacao") is JSONObject) { "Localização ausente." }
                        val l = a.getJSONObject("localizacao")
                        require(l.opt("atual") is Boolean) { "Modo de localização inválido." }
                        if (l.getBoolean("atual")) MotorFluxo.TarefaLocalizacao.atual()
                        else MotorFluxo.TarefaLocalizacao.fixa(texto(l, "latitude", 20), texto(l, "longitude", 20))
                    } else null
                    require(tipoAcao != MotorFluxo.TipoAcao.LOCALIZACAO || conteudo.isEmpty()) { "Localização sem texto." }
                    if (tipoAcao == MotorFluxo.TipoAcao.APAGAR) {
                        require(conteudo in setOf("", "EVENTO", "PROPRIA", "ID")) { "Alvo de exclusão inválido." }
                        // O editor grava a tarefa como {mensagem:""}; aceitar ausência evita perder perfis antigos.
                        val textoApagar = paraValidar.optJSONObject("tarefaTexto") ?: JSONObject().put("mensagem", "")
                        val tarefaApagar = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            textoApagar.optString("mensagem", ""),
                            false, 0, 0, true)
                        require(!tarefaApagar.citarMensagem) { "Exclusão sem parâmetros." }
                        if (conteudo == "ID") require(tarefaApagar.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe o identificador da mensagem." }
                        else require(tarefaApagar.mensagem.isEmpty()) { "Alvo sem identificador." }
                    }
                    if (tipoAcao == MotorFluxo.TipoAcao.PERFIL_NOME) {
                        // Nome exibido no WhatsApp: usa o numero da propria conta, sem
                        // pedir dispositivo. O limite e' o mesmo do campo push_name.
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Nome do perfil não usa tarefa de envio." }
                        require(conteudo.isNotBlank() && conteudo.length <= 139) { "Informe o novo nome do perfil." }
                        require(lista.isEmpty()) { "Nome do perfil não usa opções." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, ""))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.MARCAR_LIDA) {
                        // Contatos/grupos escolhidos ficam em "alvos"; o identificador e'
                        // opcional (vazio = usa a mensagem que acionou o perfil).
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Marcar como lida não usa tarefa de envio." }
                        val alvos=alvosDoAvatar(paraValidar)
                        require(alvos.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
                        require(alvos.size <= 100) { "Escolha menos contatos ou grupos." }
                        val regexLida = Regex("[0-9]{5,20}(@(s\\.whatsapp\\.net|lid))?|[0-9]{5,20}(-[0-9]{1,20})?@g\\.us|[0-9]{5,20}@broadcast")
                        // O aviso diz QUAL valor foi recusado: "Contato ou grupo inválido" sozinho
                        // parecia recusar um grupo normal da lista.
                        val invalidoLida = alvos.firstOrNull { !it.matches(regexLida) }
                        require(invalidoLida == null) { "Contato ou grupo inválido: " + (invalidoLida ?: "").take(60) }
                        if (conteudo.isNotBlank()) require(conteudo.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe um identificador de mensagem válido." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null, alvos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.FLASH) {
                        // Flash de teste: nao envia nada. `conteudo` guarda os segundos
                        // (vazio = padrao) e a aparencia vai em `alvos` como
                        // "cor=#RRGGBB"/"texto=#RRGGBB". Os limites sao os do motor.
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "O Flash não usa envio de mensagem." }
                        if (conteudo.isNotBlank())
                            require(conteudo.matches(Regex("[0-9]{1,3}")) && conteudo.toInt() in 1..300) { "O Flash fica de 1 a 300 segundos." }
                        val alvos = alvosDoAvatar(paraValidar)
                        require(alvos.size <= 3) { "Aparência do Flash com campos demais." }
                        val invalido = alvos.firstOrNull { !it.matches(Regex("(cor|texto|fundo)=#[0-9A-Fa-f]{6}")) }
                        require(invalido == null) { "Aparência do Flash inválida: " + (invalido ?: "").take(40) }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, emptyList(), null, "", null, 0, null, null, alvos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.FIXAR_CONVERSA || tipoAcao == MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA) {
                        // 047/048: agem nos contatos/grupos escolhidos (alvos), sem
                        // enviar nada. `conteudo` guarda o valor: 1/0 para fixar e a
                        // duracao em segundos para mensagens temporarias.
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Esta tarefa não usa envio de mensagem." }
                        val alvos=alvosDoAvatar(paraValidar)
                        require(alvos.isNotEmpty()) { "Escolha ao menos um contato ou grupo." }
                        require(alvos.size <= 100) { "Escolha menos contatos ou grupos." }
                        val invalido=alvos.firstOrNull { !it.matches(Regex("[0-9A-Za-z._-]+@[a-z.]+")) }
                        require(invalido == null) { "Contato ou grupo inválido: " + (invalido ?: "").take(60) }
                        if (tipoAcao == MotorFluxo.TipoAcao.FIXAR_CONVERSA)
                            require(conteudo == "1" || conteudo == "0") { "Escolha fixar ou desafixar a conversa." }
                        else
                            require(conteudo in setOf("0", "86400", "604800", "7776000")) { "Duração das mensagens temporárias inválida." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null, alvos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.RESPONDER_STATUS) {
                        // Responder status: texto normal, sem citar mensagem; o identificador do
                        // status respondido e obrigatorio e vai no campo statusId do rascunho.
                        require(conteudo.isNotBlank()) { "Resposta vazia." }
                        // O identificador do status respondido vem do evento em tempo de execucao;
                        // se o rascunho trouxer um, ele precisa ser valido.
                        val itemStatus = paraValidar.optJSONObject("statusId")
                        val idStatus = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            itemStatus?.optString("mensagem", "") ?: "", false, 0, 0, true)
                        require(idStatus.mensagem.isEmpty() || idStatus.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Identificador do status inválido." }
                        val tarefaResposta = LeitorFluxos.lerTarefaTexto(paraValidar)
                            ?: TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(), conteudo, false, 0, 0)
                        require(!tarefaResposta.citarMensagem) { "Responder status não cita mensagem." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, tarefaResposta, "", null, 0, null, idStatus))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS || tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS_ID) {
                        // Seguem o ramo da 003: nenhum texto de envio, so o identificador opcional.
                        require(conteudo.isEmpty()) { "Status não usa texto." }
                        require(!paraValidar.has("tarefaTexto")) { "Status não usa tarefa de envio." }
                        val itemStatus = paraValidar.optJSONObject("statusId") ?: JSONObject().put("mensagem", "")
                        val idStatus = TarefaTexto(TarefaTexto.Destino.CONVERSA_DO_EVENTO, emptyList(),
                            itemStatus.optString("mensagem", ""), false, 0, 0, true)
                        if (tipoAcao == MotorFluxo.TipoAcao.APAGAR_STATUS_ID)
                            require(idStatus.mensagem.matches(Regex("[0-9A-Za-z._-]{3,200}"))) { "Informe o identificador do status." }
                        else require(idStatus.mensagem.isEmpty()) { "Status completo sem identificador." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, idStatus))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CRIAR_GRUPO || tipoAcao == MotorFluxo.TipoAcao.GERENCIAR_ADMIN) {
                        // Grupo: nome em "conteudo" e participantes em "alvos". Criar aceita
                        // a opcao ADMIN; gerenciar exige o grupo em alvos[0].
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Grupo não usa tarefa de envio." }
                        val alvos=alvosDoAvatar(paraValidar)
                        if (tipoAcao == MotorFluxo.TipoAcao.CRIAR_GRUPO) {
                            require(conteudo.isNotBlank() && conteudo.length <= 100) { "Informe o nome do grupo." }
                            require(alvos.isNotEmpty()) { "Escolha ao menos um participante." }
                            require(alvos.size <= MotorFluxo.MAX_PARTICIPANTES_GRUPO) { "Participantes demais para o grupo." }
                            alvos.forEach { MotorFluxo.requireParticipante(it) }
                            // ADMIN:<jid> — quem entra promovido; padrao: o primeiro.
                            lista.forEach { item ->
                                require(item.startsWith("ADMIN:")) { "Opção do grupo inválida." }
                                val quem = item.removePrefix("ADMIN:")
                                MotorFluxo.requireParticipante(quem)
                                require(alvos.contains(quem)) { "Administrador fora da lista de participantes." }
                            }
                        } else {
                            require(conteudo.isEmpty()) { "Promover administradores não usa texto." }
                            require(alvos.size >= 2) { "Escolha o grupo e ao menos um participante." }
                            require(alvos.size <= MotorFluxo.MAX_ADMINS_GRUPO + 1) { "Administradores demais." }
                            MotorFluxo.requireGrupo(alvos[0])
                            alvos.drop(1).forEach { MotorFluxo.requireParticipante(it) }
                            require(lista.isEmpty()) { "Opção de administrador inválida." }
                        }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null, alvos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.GRUPO_IMAGEM || tipoAcao == MotorFluxo.TipoAcao.GRUPO_NOME
                        || tipoAcao == MotorFluxo.TipoAcao.GRUPO_ANUNCIO || tipoAcao == MotorFluxo.TipoAcao.GRUPO_SAIR
                        || tipoAcao == MotorFluxo.TipoAcao.GRUPO_RESTRICAO || tipoAcao == MotorFluxo.TipoAcao.GRUPO_TOPICO) {
                        // Grupo existente: sem tarefa de envio e sem destinatarios comuns.
                        require(!paraValidar.has("tarefaTexto")) { "Grupo não usa tarefa de envio." }
                        val alvos=alvosDoAvatar(paraValidar)
                        require(alvos.all { it.matches(Regex("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us")) }) { "Grupo inválido." }
                        when (tipoAcao) {
                            MotorFluxo.TipoAcao.GRUPO_IMAGEM -> {
                                require(alvos.size == 1) { "Escolha um grupo." }
                                require(conteudo.isEmpty() || conteudo.matches(Regex("[a-f0-9]{32}"))) { "Imagem do grupo inválida." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_NOME -> {
                                require(alvos.size == 1) { "Escolha um grupo." }
                                require(conteudo.isNotBlank() && conteudo.length <= 100) { "Informe o novo nome do grupo." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_ANUNCIO -> {
                                require(alvos.size == 1) { "Escolha um grupo." }
                                require(conteudo == "1" || conteudo == "0") { "Escolha ativar ou desativar o modo anúncio." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_RESTRICAO -> {
                                require(alvos.size == 1) { "Escolha um grupo." }
                                require(conteudo == "1" || conteudo == "0") { "Escolha bloquear ou desbloquear." }
                                require(lista.isEmpty()) { "Restrição do grupo não usa opções." }
                            }
                            MotorFluxo.TipoAcao.GRUPO_TOPICO -> {
                                require(alvos.size == 1) { "Escolha um grupo." }
                                require(conteudo.length <= 512) { "Tópico muito longo." }
                                require(lista.isEmpty()) { "Tópico do grupo não usa opções." }
                            }
                            else -> {
                                require(alvos.isNotEmpty()) { "Escolha ao menos um grupo." }
                                require(conteudo.isEmpty()) { "Eliminar grupos não usa texto." }
                                require(lista.all { it == "APAGAR_HISTORICO" }) { "Opção de eliminar grupo inválida." }
                            }
                        }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null, alvos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.GERENCIAR_PERFIL) {
                        // Ligar/desligar perfis do proprio aplicativo: sem tarefa de envio, sem
                        // midia, sem destinatario. O modo vai em `conteudo` e os alvos em `opcoes`
                        // -- sao os dois campos que todo o resto do caminho ja atravessa, e um
                        // campo novo no rascunho quebraria os perfis salvos em versoes anteriores.
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Gerenciar perfil não usa tarefa de envio." }
                        // `conteudo` e o modo padrao (era o unico do 1.1.107); cada item de
                        // `opcoes` pode trazer o modo dele na frente, "DESATIVAR:vip".
                        require(conteudo in setOf("ATIVAR", "DESATIVAR", "INVERTER")) { "Modo do perfil inválido." }
                        require(escolhas.length() in 1..20) { "Escolha de um a vinte perfis." }
                        val modosPerfil = setOf("ATIVAR", "DESATIVAR", "INVERTER")
                        require(lista.all { val sep = it.indexOf(':'); (sep < 0 || it.substring(0, sep) in modosPerfil) && it.substring(sep + 1).matches(Regex("[0-9A-Za-z_.-]{1,80}")) }) { "Identificador de perfil inválido." }
                        require(lista.map { it.substring(it.indexOf(':') + 1) }.distinct().size == lista.size) { "O mesmo perfil não pode aparecer duas vezes." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null, listOf<String>()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR || tipoAcao == MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA || tipoAcao == MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA) {
                        // 029/030/031: sem texto de envio, sem midia, sem destinatario.
                        require(!paraValidar.has("tarefaTexto") && !paraValidar.has("imagem")) { "Consulta não usa tarefa de envio." }
                        if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR) {
                            // 031: numero digitado ou contatos/grupos escolhidos na tela.
                            val alvos = alvosDoAvatar(paraValidar)
                            require(alvos.size <= ExecucaoTarefas.MAX_ALVOS_AVATAR) { "Contatos demais para o avatar." }
                            require(alvos.all { it.matches(Regex("[0-9]{5,20}(@s\\.whatsapp\\.net|@lid)?")) || it.matches(Regex("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us")) }) { "Contato do avatar inválido." }
                            require((conteudo.isEmpty() || conteudo.matches(Regex("[0-9]{5,20}"))) && (conteudo.isNotEmpty() || alvos.isNotEmpty())) { "Informe o número ou escolha contatos e grupos do avatar." }
                        }
                        else if (tipoAcao == MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA) require(conteudo.isEmpty() || conteudo == "SO_SEM_FOTO") { "Modo da agenda inválido." }
                        else require(conteudo.isEmpty()) { "Remover fotos não usa texto." }
                        require(tipoAcao != MotorFluxo.TipoAcao.OBTER_AVATAR || paraValidar.optJSONArray("opcoes")?.let { o -> (0 until o.length()).all { o.optString(it) in setOf("SALVAR", "LID") } } != false) { "Opção do avatar inválida." }
                        // O ultimo argumento nomeado evita a ambiguidade entre as duas
                        // sobrecargas do construtor (localizacao x idStatus).
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, null, "", null, 0, null, null,
                            if (tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR) alvosDoAvatar(paraValidar) else emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.BOTOES_INTERATIVOS) {
                        // Mensagem com botoes (POST /send/buttons): o texto vai em
                        // `conteudo`, cada botao em `opcoes` no formato
                        // tipo|titulo|identificador|valor; titulo, rodape e imagem vao
                        // em campos proprios. A imagem aceita o token da galeria ou
                        // uma URL http(s), e os destinatarios continuam livres.
                        require(!paraValidar.has("imagem")) { "Botões não usam tarefa de imagem." }
                        require(conteudo.isNotBlank() && conteudo.length <= 1024) { "Escreva o texto da mensagem com botões." }
                        require(lista.size in 1..MotorFluxo.MAX_BOTOES) { "A mensagem aceita de 1 a 3 botões." }
                        // Cada botao no formato tipo|titulo|identificador|valor; o titulo
                        // tem 1..20 e os ids de resposta nao podem repetir.
                        val idsUsados = HashSet<String>()
                        for (item in lista) {
                            val partes = item.split("|", limit = 4)
                            require(partes.size >= 2) { "Botão em formato inválido." }
                            val tipoBotao = partes[0].trim().lowercase(Locale.ROOT)
                            val titulo = partes[1].trim()
                            require(titulo.isNotEmpty() && titulo.length <= MotorFluxo.MAX_TITULO_BOTAO) { "O título do botão deve ter de 1 a 20 caracteres." }
                            val identificador = partes.getOrNull(2)?.trim().orEmpty()
                            val valor = partes.getOrNull(3)?.trim().orEmpty()
                            when (tipoBotao) {
                                "reply" -> {
                                    val id = identificador.ifEmpty { titulo }
                                    require(idsUsados.add(id)) { "Dois botões de resposta com o mesmo identificador." }
                                }
                                "cta_url" -> require(valor.matches(Regex("(?i)^https?://\\S{3,}$"))) { "O botão de link precisa de um endereço http(s)." }
                                "cta_call" -> require(valor.matches(Regex("[0-9]{5,20}"))) { "O botão de telefone usa só dígitos." }
                                "copy" -> require(valor.isNotEmpty() && valor.length <= 200) { "O botão de copiar precisa do código." }
                                else -> throw IllegalArgumentException("Tipo de botão inválido: " + tipoBotao)
                            }
                        }
                        val tituloBotoes = texto(a, "tituloBotoes", 60, false)
                        val rodapeBotoes = texto(a, "rodapeBotoes", 60, false)
                        val midiaBotoes = if (a.has("midiaBotoes")) {
                            // Duas formas, escolhidas na tela: token (galeria) ou URL.
                            val fonte = texto(a, "midiaBotoes", 500, false)
                            val okToken = fonte.matches(token) && File(midias(c), fonte).isFile
                            val okUrl = fonte.matches(Regex("(?i)^(https?://)\\S{3,}$"))
                            require(okToken || okUrl) { "Escolha uma imagem da galeria ou informe um endereço http(s)." }
                            fonte
                        } else ""
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), midiaBotoes, tituloBotoes, rodapeBotoes))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.LISTA_INTERATIVA || tipoAcao == MotorFluxo.TipoAcao.PIX_CARD) {
                        // Lista interativa e cartao Pix compartilham o cabecalho dos botoes
                        // (imagem, titulo e rodape). Na lista, `opcoes[0]` e' o botao e as
                        // demais sao linhas "titulo|descricao|row_id"; no Pix, `conteudo`
                        // e' a chave. Os limites sao os mesmos da API.
                        require(!paraValidar.has("imagem")) { "Mensagem interativa não usa tarefa de imagem." }
                        val tituloBotoes = texto(a, "tituloBotoes", 60, false)
                        val rodapeBotoes = texto(a, "rodapeBotoes", 60, false)
                        val midiaBotoes = if (a.has("midiaBotoes")) {
                            val fonte = texto(a, "midiaBotoes", 500, false)
                            val okToken = fonte.matches(token) && File(midias(c), fonte).isFile
                            val okUrl = fonte.matches(Regex("(?i)^(https?://)\\S{3,}$"))
                            require(okToken || okUrl) { "Escolha uma imagem da galeria ou informe um endereço http(s)." }
                            fonte
                        } else ""
                        if (tipoAcao == MotorFluxo.TipoAcao.LISTA_INTERATIVA) {
                            // A lista nao tem imagem de cabecalho (o ListMessage do
                            // WhatsApp nao tem esse campo).
                            require(midiaBotoes.isEmpty()) { "A lista não tem imagem de cabeçalho." }
                            require(conteudo.isNotBlank() && conteudo.length <= 1024) { "Escreva o texto da mensagem da lista." }
                            require(lista.size >= 2) { "A lista precisa do botão e de ao menos uma linha." }
                            val ids = HashSet<String>()
                            for (i in lista.indices) {
                                val partes = lista[i].split("|", limit = 3)
                                if (i == 0) {
                                    val rotulo = partes[0].trim()
                                    require(rotulo.isNotEmpty() && rotulo.length <= MotorFluxo.MAX_TITULO_BOTAO) { "O botão da lista deve ter de 1 a 20 caracteres." }
                                    continue
                                }
                                val titulo = partes[0].trim()
                                require(titulo.isNotEmpty() && titulo.length <= MotorFluxo.MAX_TITULO_LINHA) { "O título da linha deve ter de 1 a 24 caracteres." }
                                require((partes.getOrNull(1)?.trim().orEmpty()).length <= MotorFluxo.MAX_DESCRICAO_LINHA) { "A descrição da linha vai até 72 caracteres." }
                                val id = partes.getOrNull(2)?.trim().orEmpty().ifEmpty { titulo }
                                require(ids.add(id)) { "Duas linhas da lista com o mesmo identificador." }
                            }
                            require(lista.size - 1 <= MotorFluxo.MAX_LINHAS_LISTA || MotorFluxo.paginaLista(lista)) { "Acima de 30 linhas ative a paginação." }
                        } else {
                            require(conteudo.isNotBlank() && conteudo.length <= 200) { "Informe a chave Pix (até 200 caracteres)." }
                            require(midiaBotoes.isNotEmpty()) { "O cartão Pix precisa de uma imagem." }
                            require(lista.isEmpty()) { "O cartão Pix não usa linhas." }
                        }
                        // Cartao Pix: nome do titular e tipo da chave (CPF, e-mail...) sao
                        // de apresentacao e vao no corpo do cartao.
                        val pixTitular = texto(a, "pixTitular", 60, false)
                        val pixTipoChave = texto(a, "pixTipoChave", 40, false)
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), midiaBotoes, tituloBotoes, rodapeBotoes,
                            pixTitular, pixTipoChave, emptyList(), "", "", emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CARROSSEL) {
                        // Carrossel (POST /send/carousel): corpo em `conteudo`, caminhos em
                        // `carrosselImagens` (2 a 10, PNG/JPEG) e um titulo opcional por cartao.
                        require(conteudo.isNotBlank() && conteudo.length <= 1024) { "Escreva o texto do carrossel." }
                        val caminhos = texto(a, "carrosselImagens", 4000, false)
                            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        require(caminhos.size in 2..MotorFluxo.MAX_IMAGENS_CARROSSEL) { "O carrossel precisa de 2 a 10 imagens." }
                        // Tres origens: token da galeria, caminho absoluto do celular ou
                        // URL. O envio da galeria sobe os arquivos em multipart.
                        val daGaleria = caminhos.count { it.matches(token) }
                        require(daGaleria == 0 || daGaleria == caminhos.size) { "Escolha todas as imagens da galeria ou todas por caminho do celular." }
                        for (caminho in caminhos) {
                            if (caminho.matches(token)) {
                                require(File(midias(c), caminho).isFile) { "Imagem do carrossel não encontrada na galeria." }
                                continue
                            }
                            // A API do carrossel nao baixa link: so' caminho absoluto.
                            val baixo = caminho.lowercase(java.util.Locale.ROOT)
                            val ok = caminho.startsWith("/") && (baixo.endsWith(".png") || baixo.endsWith(".jpg") || baixo.endsWith(".jpeg"))
                            require(ok) { "As imagens do carrossel precisam ser PNG ou JPEG da galeria ou um caminho do celular." }
                        }
                        val titulos = if (a.has("carrosselTitulos")) {
                            val arr = a.getJSONArray("carrosselTitulos")
                            (0 until arr.length()).map { arr.getString(it) }
                        } else emptyList()
                        require(titulos.isEmpty() || titulos.size == caminhos.size) { "Um título para cada imagem do carrossel." }
                        require(titulos.all { it.length <= 60 }) { "Título do cartão longo demais." }
                        val botao = texto(a, "carrosselBotao", 20, false)
                        require(lista.isEmpty()) { "O carrossel não usa linhas." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), emptyList(), caminhos.joinToString(","), botao, titulos))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.MENCAO_FANTASMA) {
                        // Mencao fantasma (POST /send/message com "mentions"): a mensagem e'
                        // `conteudo` e as pessoas vao no array; "@everyone" marca o grupo todo.
                        require(conteudo.isNotBlank() && conteudo.length <= 4096) { "Escreva a mensagem da menção." }
                        val arr = if (a.has("mencoes")) a.getJSONArray("mencoes") else org.json.JSONArray()
                        val mencoes = (0 until arr.length()).map { arr.getString(it).trim() }
                        require(mencoes.isNotEmpty()) { "Escolha quem será mencionado (ou @everyone)." }
                        for (m in mencoes) {
                            require(m == "@everyone" || m.replace(Regex("\\D"), "").matches(Regex("[0-9]{5,20}"))) { "Menção precisa do número completo (DDI + DDD + número)." }
                        }
                        require(lista.isEmpty()) { "A menção não usa linhas." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "",
                            null, 0, null, null, emptyList(), mencoes, "", "", emptyList()))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.CHAMADA) {
                        // Chamada (POST /send/call): `conteudo` e o token do arquivo da
                        // galeria (que precisa existir) ou vazio; a URL publica e a
                        // duracao vao em campos proprios. Sem audio, a chamada so' toca.
                        val token = conteudo.trim()
                        if (token.isNotEmpty()) {
                            require(token.matches(Regex("[a-f0-9]{32}")) && java.io.File(midias(c), token).isFile) { "Áudio da chamada não encontrado no aparelho." }
                            require(!a.has("tarefaTexto") && !a.has("tarefaAudio")) { "A chamada não usa mensagem nem legenda." }
                        }
                        val duracao = if (a.has("chamadaDuracao")) a.opt("chamadaDuracao") else 0
                        require(duracao is Int && (duracao as Int) in 0..600) { "A chamada dura de 1 a 600 segundos." }
                        val url = texto(a, "chamadaAudioUrl", 500, false)
                        require(url.isEmpty() || url.matches(Regex("^(https?://)\\S{3,}\$"))) { "A URL do áudio precisa começar com http:// ou https://" }
                        require(url.isEmpty() || token.isEmpty()) { "Escolha um arquivo de áudio ou uma URL, não os dois." }
                        require(lista.isEmpty()) { "A chamada não usa linhas." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, token, emptyList(), duracao as Int, url))
                    } else if (tipoAcao == MotorFluxo.TipoAcao.LINK) {
                        // Link: endereco valido em `conteudo`; titulo e descricao do
                        // preview em opcoes[0] e opcoes[1] (podem ficar vazios).
                        require(conteudo.matches(Regex("(?i)^(https?://|www\\.)\\S{3,}$"))) { "Informe um link válido, começando com https://" }
                        require(lista.size <= 2) { "Link aceita no máximo título e descrição." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "", null, 0, null, null))
                    } else {
                        // Envio de texto: uma tarefa com mensagem vazia salvaria e depois
                        // nao mandaria nada no aparelho. Midia ja' e' barrada pelo token.
                        if (tipoAcao == MotorFluxo.TipoAcao.TEXTO || tipoAcao == MotorFluxo.TipoAcao.STATUS_TEXTO)
                            require(conteudo.isNotBlank()) { "Tarefa ${k + 1}: preencha a mensagem." }
                        acoes.add(MotorFluxo.Acao(tipoAcao, conteudo, lista, LeitorFluxos.lerTarefaTexto(paraValidar), "", LeitorFluxos.lerImagem(paraValidar), encerramento as Int, localizacao))
                    }
                }
                for (k in 0 until opcoesJson.length()) {
                    // `regra` tem de chegar aqui tambem: sem ela a validacao do salvamento veria
                    // todas as opcoes num grupo so' e barraria "1" em dois menus diferentes.
                    val o=opcoesJson.getJSONObject(k); opcoes.add(MotorFluxo.Opcao(texto(o,"resposta",200), texto(o,"destino",80), if (o.has("descricao")) texto(o,"descricao",200,false) else "", o.optString("regra","")))
                }
                require(acoes.count { it.tipo == MotorFluxo.TipoAcao.ENQUETE } <= 1) { "Cada etapa aceita no máximo uma enquete." }
                // Um status sobe para o proprio numero: publicar dois na mesma etapa
                // mandaria o segundo por cima do primeiro sem o usuario perceber.
                require(acoes.count { it.publicaStatus() } <= 1) { "Cada etapa aceita no máximo um status." }
                require(acoes.count { it.tipo == MotorFluxo.TipoAcao.RESPONDER_STATUS } <= 1) { "Cada etapa aceita no máximo uma resposta a status." }
                require(acoes.filter { it.tipo == MotorFluxo.TipoAcao.ENQUETE }.all { it.opcoes.size in 2..12 }) { "A enquete precisa de 2 a 12 opções." }
                require(acoes.filter { it.tipo == MotorFluxo.TipoAcao.LINK }.all { it.conteudo.matches(Regex("(?i)^(https?://|www\\.)\\S{3,}$")) }) { "Link inválido." }
                val enquete=acoes.firstOrNull { it.tipo == MotorFluxo.TipoAcao.ENQUETE }
                if (enquete != null && opcoes.isNotEmpty()) require(opcoes.all { o -> enquete.opcoes.any { it.trim().equals(o.resposta.trim(),true) } }) { "As respostas da etapa devem corresponder às opções da enquete." }
                require(!e.has("mostrarMenu") || e.opt("mostrarMenu") is Boolean) { "Opção de menu inválida." }
                etapas.add(MotorFluxo.Etapa(texto(e,"id",80),acoes,opcoes,e.optBoolean("mostrarMenu",false),acoes.size,if (e.has("nome")) texto(e,"nome",40,false) else ""))
            }
            require(!f.has("atendimento") || f.opt("atendimento") is Boolean) { "O atendimento precisa ser sim ou não." }
            if(f.has("atendimento") && !f.getBoolean("atendimento")) require(etapas.size==1 && etapas[0].opcoes.isEmpty()) { "Atendimento desativado não pode conter opções ou etapas adicionais." }
            val fluxo=if(multi) MotorFluxo.Fluxo(id,conta,f.getBoolean("ativo"),origem,inicio,etapas,gatilhos,MotorFluxo.Operador.valueOf(f.getString("operadorGatilhos")),f.optBoolean("incluirProprias",false),f.optBoolean("repetirGatilho",false))
            else MotorFluxo.Fluxo(id,conta,f.getBoolean("ativo"),origem,tipo,comp,gatilho,inicio,etapas)
            if(tipo==MotorFluxo.TipoEvento.HORARIO) {
                val inicial=fluxo.etapas[inicio]!!
                require(etapas.size==1 && inicial.opcoes.isEmpty() && inicial.acoes.isNotEmpty()) { "Agendamento requer tarefas sem atendimento." }
                require(inicial.acoes.all { (it.tipo==MotorFluxo.TipoAcao.TEXTO || (it.tipo==MotorFluxo.TipoAcao.IMAGEM && it.imagem!=null) || (it.tipo==MotorFluxo.TipoAcao.VIDEO && it.imagem!=null) || (it.tipo==MotorFluxo.TipoAcao.AUDIO && it.imagem!=null) || (it.tipo==MotorFluxo.TipoAcao.DOCUMENTO && it.imagem!=null) || it.tipo==MotorFluxo.TipoAcao.LOCALIZACAO) && it.tarefaTexto!=null && it.tarefaTexto.destino!=TarefaTexto.Destino.CONVERSA_DO_EVENTO }) { "Agendamento requer tarefas de envio com destinatários definidos." }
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
        val dir=midias(c); check(dir.isDirectory || dir.mkdirs())
        val id=UUID.randomUUID().toString().replace("-", ""); val destino=File(dir,id); val temporario=File(dir,".$id.tmp")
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
                val cabecalho=ByteArray(4)
                val lidos=java.io.FileInputStream(temporario).use { it.read(cabecalho) }
                require(lidos==4 && String(cabecalho,Charsets.US_ASCII)=="%PDF") { "Selecione um documento PDF." }
            }
            check(temporario.renameTo(destino)) { "Não foi possível guardar a mídia." }
            return id
        } finally { if (temporario.exists()) temporario.delete() }
    }
    fun arquivoMidia(c: Context, id: String): File {
        require(token.matches(id)) { "O identificador da mídia é inválido." }; val f=File(midias(c),id); require(f.isFile) { "Mídia não encontrada." }; return f
    }

    /** 031: contatos/grupos escolhidos na tela (JIDs), vazio quando so ha numero. */
    private fun alvosDoAvatar(acao: JSONObject): List<String> =
        acao.optJSONArray("alvos")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList()
}
