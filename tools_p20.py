# -*- coding: utf-8 -*-
"""1.1.116 -- tempo de espera do perfil (cartao de PROPRIEDADES, como o do Tasker).

O pedido: "cada perfil vai ter um icone de propriedades, ali para colocar um tempo
para que esse perfil seja acionado". Escolhido no aparelho: e' ATRASO -- casou o
gatilho, espera N e so' entao roda as tarefas; o cartao traz so' isso e comentarios.

Por que nao um Thread.sleep ali: a fila do motor e' UMA thread (GerenciadorFluxos:15)
e o sleep de um perfil atrasaria as outras conversas -- exatamente o que a analise de
hoje mostrou. Entao o evento e' remarcado num agendador e volta pela mesma fila, com
reexecucao=true para a segunda passada nao ser tratada como entrega repetida da API.
A sessao ('EXECUTANDO') so' e' gravada na segunda passada: gravada na primeira, a
reexecucao cairia em CONVERSA_BLOQUEADA.
"""
import pathlib

BASE = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')
GER = BASE / 'tarefas/GerenciadorFluxos.kt'
LEITOR = BASE / 'tarefas/LeitorFluxos.kt'
APP = BASE / 'tarefas/NotificacoesApp.kt'
SERVICO = BASE / 'tarefas/ServicoNotificacoes.kt'
RECEBER = pathlib.Path('android-wca/app/src/main/assets/receiver-eventos.html')


def um(caminho, antigo, novo, nome):
    bruto = caminho.read_text(encoding='utf-8')
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    caminho.write_text(bruto.replace(antigo, novo, 1), encoding='utf-8')
    print('  ok:', nome)


# ------------------------------------------------------------------ fila / agendador
um(GER,
   """    private val fila=ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,ArrayBlockingQueue(128))""",
   """    private val fila=ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,ArrayBlockingQueue(128))
    // 16/12: "Tempo de espera" do perfil. Quem espera e' este agendador, nunca a fila --
    // segurar a thread unica do motor durante a espera atrasaria todas as conversas.
    private val atrasos=java.util.concurrent.Executors.newSingleThreadScheduledExecutor {
        r -> Thread(r, "wca-atraso").apply { isDaemon = true } }""",
   'agendador')

# ------------------------------------------------------------------ processar
um(GER,
   """    @Synchronized internal fun processar(c: Context,e: MotorFluxo.Evento,transporte: Transporte = real,intervaloMs: Long = 2000L,diagnostico: (String)->Unit = {},registro: JSONObject? = null) {""",
   """    @Synchronized internal fun processar(c: Context,e: MotorFluxo.Evento,transporte: Transporte = real,intervaloMs: Long = 2000L,diagnostico: (String)->Unit = {},registro: JSONObject? = null,reexecucao: Boolean = false) {""",
   'assinatura do processar')

um(GER,
   """            if (!dbh.registrarEvento(db,e,now)) { db.setTransactionSuccessful();informar("DUPLICADO"); return }""",
   """            // A reexecucao remarcada pelo tempo de espera e' o mesmo evento, nao uma entrega
            // repetida da API -- por isso ela passa da reserva de 24h.
            if (!reexecucao && !dbh.registrarEvento(db,e,now)) { db.setTransactionSuccessful();informar("DUPLICADO"); return }""",
   'dedup com reexecucao')

um(GER,
   """            val config=cfg;val next=decisao
            if (config!=null && next!=null) dbh.guardar(db,e,config.fluxo.id,config.revisao,next.etapa,"","EXECUTANDO")""",
   """            val config=cfg;val next=decisao
            // O tempo de espera do perfil: casou, marca para rodar depois e devolve a thread
            // para as outras conversas. A sessao nao e' gravada nesta passada (gravada, a
            // reexecucao se veria como conversa em atendimento e caia em CONVERSA_BLOQUEADA).
            if (!reexecucao && config!=null && next!=null && config.atrasoSegundos>0) {
                db.setTransactionSuccessful(); informar("ADIADO")
                adiar(config.atrasoSegundos*1000L) {
                    try { fila.execute { runCatching { processar(c,e,transporte,intervaloMs,diagnostico,registro,true) }
                        .onFailure { runCatching { diagnostico("ERRO_PROCESSAMENTO") } } } }
                    catch (_: java.util.concurrent.RejectedExecutionException) { runCatching { diagnostico("FILA_CHEIA") } }
                }
                return
            }
            if (config!=null && next!=null) dbh.guardar(db,e,config.fluxo.id,config.revisao,next.etapa,"","EXECUTANDO")""",
   'gate do atraso (mensagem)')

# ------------------------------------------------------------------ rodarOcorrencia
um(GER,
   """            val resumo=mutableListOf<String>()
            executarOcorrencia(c, cfg, quando, real, 2000L, dbh, db, fonte, campos) { linha -> resumo.add(linha) }
            val fim=resumo.firstOrNull { it.startsWith("FIM") } ?: "SEM_EXECUCAO"
            informar(if (resumo.any { it.startsWith("OK") }) "EXECUTOU|$fim" else "NADA_FEITO|$fim")
        }""",
   """            if (cfg.atrasoSegundos > 0) {
                // Mesmo trato do caminho de mensagem: a ocorrencia ja' esta' reservada no
                // banco (reservarOcorrencia), entao adiar nao pode rodar duas vezes.
                informar("ADIADO")
                adiar(cfg.atrasoSegundos*1000L) {
                    try { fila.execute { rodarOcorrencia(c, cfg, quando, campos, fonte, dbh) { codigo -> runCatching { diagnostico(codigo) } } } }
                    catch (_: java.util.concurrent.RejectedExecutionException) { runCatching { diagnostico("FILA_CHEIA") } }
                }
                continue
            }
            rodarOcorrencia(c, cfg, quando, campos, fonte, dbh, informar)   // mesma thread, pode capturar
        }""",
   'gate do atraso (aviso)')

um(GER,
   """    /** Roda a ocorrencia inteira (ou so' o que falta, na retomada). */""",
   """    /** Roda um perfil casado com o aviso e devolve o resumo para a trilha do cartao. */
    @Synchronized internal fun rodarOcorrencia(c: Context, cfg: LeitorFluxos.Config, quando: Long,
                                               campos: Map<String, String>, fonte: VariaveisEvento.Fonte?,
                                               dbh: BancoTarefas, informar: (String) -> Unit) {
        val resumo = mutableListOf<String>()
        executarOcorrencia(c, cfg, quando, real, 2000L, dbh, dbh.writableDatabase, fonte, campos) { linha -> resumo.add(linha) }
        val fim = resumo.firstOrNull { it.startsWith("FIM") } ?: "SEM_EXECUCAO"
        informar(if (resumo.any { it.startsWith("OK") }) "EXECUTOU|$fim" else "NADA_FEITO|$fim")
    }

    /** Entrega `bloco` na fila do motor depois de `ms`, sem segurar ninguem ate la. */
    private fun adiar(ms: Long, bloco: () -> Unit) {
        try { atrasos.schedule({ try { bloco() } catch (_: Exception) { } }, ms, TimeUnit.MILLISECONDS) }
        catch (_: java.util.concurrent.RejectedExecutionException) { }
    }

    /** Roda a ocorrencia inteira (ou so' o que falta, na retomada). */""",
   'rodarOcorrencia + adiar')

# ------------------------------------------------------------------ LeitorFluxos
um(LEITOR,
   """val horasInatividade: Int = 24, val intervaloFaixaMin: Int = 0, val intervaloRepeticaoMin: Int = 0) {""",
   """val horasInatividade: Int = 24, val intervaloFaixaMin: Int = 0, val intervaloRepeticaoMin: Int = 0,
                      /** Tempo de espera do perfil (cartao de PROPRIEDADES): segundos entre o
                       *  gatilho bater e as tarefas rodarem. 0 = roda na hora, como sempre. */
                      val atrasoSegundos: Int = 0) {""",
   'Config.atrasoSegundos')

um(LEITOR,
   """f.optInt("horasInatividade",24),f.optInt("intervaloFaixaMin",0),repeticaoMin)""",
   """f.optInt("horasInatividade",24),f.optInt("intervaloFaixaMin",0),repeticaoMin,f.optInt("atrasoSegundos",0).coerceIn(0,3600))""",
   'leitura do atraso')

# ------------------------------------------------------------------ trilha do aviso
um(APP,
   """    fun registrarAviso(c: Context, campos: Map<String, String>, resultado: String) = runCatching {""",
   """    /**
     * `substituir`=true atualiza a linha do mesmo aviso em vez de abrir outra. E' o caso do
     * tempo de espera: a chegada grava "ADIADO" e o resultado real chega segundos depois --
     * duas linhas para um aviso só fariam a trilha parecer lista de erros.
     */
    fun registrarAviso(c: Context, campos: Map<String, String>, resultado: String, substituir: Boolean = false) = runCatching {""",
   'assinatura do registrarAviso')

um(APP,
   """        val antigos = runCatching { JSONArray(prefsAvisos(c).getString("avisos", "[]") ?: "[]") }.getOrDefault(JSONArray())
        val saida = JSONArray().put(linha)""",
   """        val antigos = runCatching { JSONArray(prefsAvisos(c).getString("avisos", "[]") ?: "[]") }.getOrDefault(JSONArray)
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
        val saida = JSONArray().put(linha)""",
   'substituir na trilha')

um(SERVICO,
   """        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) { codigo ->""",
   """        var adiado = false
        runCatching { GerenciadorFluxos.receberNotificacao(app, enviado) { codigo ->""",
   'variavel adiado')

um(SERVICO,
   """            NotificacoesApp.registrarAviso(app, campos, codigo)
        } }""",
   """            // Com tempo de espera o primeiro codigo e' ADIADO; o que chega depois (a execucao
            // de verdade) substitui essa linha em vez de abrir uma segunda.
            NotificacoesApp.registrarAviso(app, campos, codigo, substituir = adiado)
            if (codigo == "ADIADO") adiado = true
        } }""",
   'update da trilha')

# ------------------------------------------------------------------ tela de recebimentos
um(RECEBER,
   """FILA_CHEIA:'Fila cheia; evento não processado.',""",
   """ADIADO:'Aguardando o tempo de espera do perfil.',FILA_CHEIA:'Fila cheia; evento não processado.',""",
   'diagnostico ADIADO')

print('engine do tempo de espera aplicado')
