package com.wca.independente.tarefas

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class ArmazenamentoEBancoTest {
    private lateinit var c: Context
    @Before fun preparar() { val field=GerenciadorFluxos::class.java.getDeclaredField("banco");field.isAccessible=true;(field.get(null) as? BancoTarefas)?.close();field.set(null,null); c=RuntimeEnvironment.getApplication(); c.deleteDatabase("atendimentos-wca.db"); c.filesDir.resolve("tarefas").deleteRecursively() }
    private fun evento(id: String,chat: String="123@s.whatsapp.net",autor: String="123@s.whatsapp.net") = MotorFluxo.Evento("5511999999999",chat,autor,id,MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,false,"oi", emptyList(),"")
    private fun dados()=JSONObject().put("versao",1).put("fluxos", JSONArray().put(JSONObject().put("id","f1").put("nome","Atendimento").put("conta","5511999999999").put("dispositivo","id-1").put("origem","AMBOS").put("tipoGatilho","TEXTO").put("comparacao","IGUAL").put("gatilho","oi").put("inicio","inicio").put("ativo",false).put("etapas",JSONArray().put(JSONObject().put("id","inicio").put("acoes",JSONArray().put(JSONObject().put("tipo","TEXTO").put("conteudo","Bem-vindo").put("opcoes",JSONArray()))).put("opcoes",JSONArray())))))
    @Test fun salvaELerPreservaArquivoSeEntradaInvalida() {
        val j=dados();ArmazenamentoFluxos.salvar(c,j.toString());val before=ArmazenamentoFluxos.listar(c)
        val bad=dados();bad.getJSONArray("fluxos").getJSONObject(0).put("inicio","ausente")
        try { ArmazenamentoFluxos.salvar(c,bad.toString()); fail("aceitou destino inexistente") } catch (_: IllegalArgumentException) {}
        assertEquals(before,ArmazenamentoFluxos.listar(c)); assertEquals("f1",LeitorFluxos.ler(c)[0].fluxo.id)
    }
    @Test fun midiaInexistenteNaoPodeSerSalva() {
        val j=dados();val action=j.getJSONArray("fluxos").getJSONObject(0).getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        action.put("tipo","IMAGEM").put("conteudo","0".repeat(32))
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("mídia ausente aceita") } catch (_: IllegalArgumentException) {}
        assertEquals(0,JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos").length())
    }
    @Test fun bancoDeduplicaEIsolaAutoresERecuperaInterrupcao() {
        val banco=BancoTarefas(c);val db=banco.writableDatabase;val a=evento("m1"); val b=evento("m1",autor="456@s.whatsapp.net")
        assertTrue(banco.registrarEvento(db,a,10));assertFalse(banco.registrarEvento(db,a,11));assertTrue(banco.registrarEvento(db,b,11))
        banco.guardar(db,a,"f1","rev","menu","poll","EXECUTANDO");banco.guardar(db,b,"f1","rev","menu","","AGUARDANDO")
        banco.recuperarInterrompidos();assertEquals("BLOQUEADO",banco.sessao(db,a)?.estado);assertEquals("AGUARDANDO",banco.sessao(db,b)?.estado);assertEquals(1,banco.totalBloqueadas())
        banco.zerarSessoes();assertNull(banco.sessao(db,a));assertFalse(banco.registrarEvento(db,a,12));banco.close()
    }
    @Test fun fluxoComTransporteSimuladoDeduplicaEVotoPrecisaSerDaEnqueteCorreta() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("incluirProprias",true)
        val first=f.getJSONArray("etapas").getJSONObject(0)
        first.getJSONArray("acoes").put(JSONObject().put("tipo","ENQUETE").put("conteudo","Qual?").put("opcoes",JSONArray().put("A").put("B")))
        first.getJSONArray("opcoes").put(JSONObject().put("resposta","A").put("destino","fim"))
        f.getJSONArray("etapas").put(JSONObject().put("id","fim").put("acoes",JSONArray().put(JSONObject().put("tipo","TEXTO").put("conteudo","Obrigado").put("opcoes",JSONArray()))).put("opcoes",JSONArray()))
        ArmazenamentoFluxos.salvar(c,j.toString())
        val envios=mutableListOf<MotorFluxo.TipoAcao>()
        val falso=object: GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String {
                assertEquals("123@s.whatsapp.net",chat);envios.add(acao.tipo)
                return if(acao.tipo==MotorFluxo.TipoAcao.ENQUETE) "poll-123" else "msg-enviada-${envios.size}"
            }
        }
        GerenciadorFluxos.processar(c,evento("1"),falso,0)
        assertTrue(envios.isEmpty()) // perfil legado com enquete permanece salvo, mas não executa
        // Um menu textual é montado a partir das opções e encaminha para a próxima etapa.
        first.getJSONArray("acoes").remove(1); first.put("mostrarMenu",true)
        first.getJSONArray("opcoes").getJSONObject(0).put("descricao","Suporte")
        ArmazenamentoFluxos.salvar(c,j.toString())
        val conteudos=mutableListOf<String>()
        val menu=object: GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { conteudos.add(acao.conteudo);return "enviada-${conteudos.size}" }
        }
        GerenciadorFluxos.processar(c,evento("menu-1"),menu,0)
        assertEquals(listOf("Bem-vindo","A — Suporte"),conteudos)
        GerenciadorFluxos.processar(c,MotorFluxo.Evento("5511999999999","123@s.whatsapp.net","123@s.whatsapp.net","menu-2",MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,false,"A",emptyList(),""),menu,0)
        assertEquals("Obrigado",conteudos.last())
        var tentativas=0
        val falho=object: GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { tentativas++;throw java.io.IOException("resultado incerto") }
        }
        GerenciadorFluxos.processar(c,evento("4"),falho,0)
        GerenciadorFluxos.processar(c,evento("5"),falho,0)
        assertEquals(1,tentativas)
        val banco=BancoTarefas(c);assertEquals("BLOQUEADO",banco.sessao(banco.readableDatabase,evento("4"))?.estado);banco.close()
    }
    @Test fun copiaMidiaPrivadaERecusaTipoIncorreto() {
        val provider=object : android.content.ContentProvider() {
            override fun onCreate()=true
            override fun getType(uri:android.net.Uri):String = "image/png"
            override fun query(uri:android.net.Uri, projection:Array<out String>?, selection:String?, selectionArgs:Array<out String>?, sortOrder:String?):android.database.Cursor? = null
            override fun insert(uri:android.net.Uri, values:android.content.ContentValues?):android.net.Uri? = null
            override fun delete(uri:android.net.Uri, selection:String?, selectionArgs:Array<out String>?)=0
            override fun update(uri:android.net.Uri, values:android.content.ContentValues?, selection:String?, selectionArgs:Array<out String>?)=0
        }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("midia-teste",provider)
        val uri=android.net.Uri.parse("content://midia-teste/imagem")
        org.robolectric.Shadows.shadowOf(c.contentResolver).registerInputStream(uri,java.io.ByteArrayInputStream(byteArrayOf(1,2,3,4)))
        val id=ArmazenamentoFluxos.importar(c,uri,"image")
        assertTrue(id.matches(Regex("[a-f0-9]{32}")));assertArrayEquals(byteArrayOf(1,2,3,4),ArmazenamentoFluxos.arquivoMidia(c,id).readBytes())
        try { ArmazenamentoFluxos.importar(c,uri,"audio");fail("aceitou MIME incorreto") } catch (_:IllegalArgumentException) {}
        try { ArmazenamentoFluxos.arquivoMidia(c,"../imagem");fail("aceitou caminho") } catch (_:IllegalArgumentException) {}
    }
    @Test fun montaContratosDaApiParaTextoMidiasEEnquete() {
        val chat="123@s.whatsapp.net";val bytes=byteArrayOf(0,1,2,3,4)
        val dir=c.filesDir.resolve("tarefas/midias");dir.mkdirs();val token="a".repeat(32);dir.resolve(token).writeBytes(bytes)
        val texto=DespachanteFluxos.montar(c,chat,MotorFluxo.Acao(MotorFluxo.TipoAcao.TEXTO,"Olá",emptyList()))
        assertEquals("/send/message",texto.first);assertEquals(chat,texto.second.getString("phone"));assertEquals("Olá",texto.second.getString("message"))
        for ((tipo,campo) in listOf(MotorFluxo.TipoAcao.IMAGEM to "image",MotorFluxo.TipoAcao.AUDIO to "audio",MotorFluxo.TipoAcao.VIDEO to "video")) {
            val p=DespachanteFluxos.montar(c,chat,MotorFluxo.Acao(tipo,token,emptyList()));assertEquals("/send/json/$campo",p.first)
            assertArrayEquals(bytes,android.util.Base64.decode(p.second.getString("${campo}_path"),android.util.Base64.NO_WRAP))
        }
        val poll=DespachanteFluxos.montar(c,chat,MotorFluxo.Acao(MotorFluxo.TipoAcao.ENQUETE,"Pergunta",listOf("A","B")))
        assertEquals("/send/poll",poll.first);assertEquals(1,poll.second.getInt("max_answer"));assertEquals("B",poll.second.getJSONArray("options").getString(1))
        // Enquete nao expira: sem prazo nao manda duration nem end_time.
        assertFalse(poll.second.has("duration"));assertFalse(poll.second.has("end_time"))
        // Encerramento automatico: individual ignora, grupo manda end_time em ms; duration sempre 0.
        val prazo=MotorFluxo.Acao(MotorFluxo.TipoAcao.ENQUETE,"Pergunta",listOf("A","B"),null,"",null,30)
        val individual=DespachanteFluxos.montar(c,"5581999999999@s.whatsapp.net",prazo).second
        assertFalse(individual.has("end_time"));assertFalse(individual.has("duration"))
        val grupo=DespachanteFluxos.montar(c,"120363000000000000@g.us",prazo).second
        assertTrue(grupo.has("end_time"));assertEquals(0,grupo.getInt("duration"))
        val emMillis=grupo.getLong("end_time");val agora=System.currentTimeMillis()
        assertTrue(emMillis in agora+30*60_000L-5_000L..agora+30*60_000L+5_000L)
    }
    @Test fun tarefaTextoConfiguradaPreparaOpcoesEDestinosERecusaDadosInvalidos() {
        val j=dados();val a=j.getJSONArray("fluxos").getJSONObject(0).getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        val t=JSONObject().put("destino","USUARIOS").put("destinatarios",JSONArray().put("5581999999999").put("123456789@lid")).put("encaminhada",true).put("duracao",86400).put("digitando",2)
        a.put("tarefaTexto",t);ArmazenamentoFluxos.salvar(c,j.toString())
        val acao=LeitorFluxos.ler(c)[0].fluxo.etapas["inicio"]!!.acoes[0]
        assertEquals(listOf("5581999999999@s.whatsapp.net","123456789@lid"),acao.tarefaTexto.resolver(null))
        val body=DespachanteFluxos.montar(c,"5581999999999@s.whatsapp.net",acao).second
        assertTrue(body.getBoolean("is_forwarded"));assertEquals(86400,body.getInt("duration"))
        t.put("destino","GRUPOS");try { ArmazenamentoFluxos.salvar(c,j.toString());fail("aceitou destinatário de usuário para grupo") } catch (_:IllegalArgumentException) {}
    }
    @Test fun citacaoUsaIdDoEventoEDaMesmaConversa() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true)
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        val t=JSONObject().put("destino","CONVERSA_DO_EVENTO").put("destinatarios",JSONArray()).put("encaminhada",false).put("duracao",0).put("digitando",0).put("citarMensagem",true)
        a.put("tarefaTexto",t);ArmazenamentoFluxos.salvar(c,j.toString())
        val recebido=evento("evento-citado",chat="5581888888888@s.whatsapp.net",autor="5581888888888@s.whatsapp.net")
        val fake=object: GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String {
                assertEquals(recebido.conversa,chat);assertEquals(recebido.id,acao.respostaId)
                val body=DespachanteFluxos.montar(c,chat,acao).second
                assertEquals("evento-citado",body.getString("reply_message_id"));assertEquals("Bem-vindo",body.getString("message"));return "saida"
            }
        }
        GerenciadorFluxos.processar(c,recebido,fake,0)
        val original=LeitorFluxos.ler(c)[0].fluxo.etapas["inicio"]!!.acoes[0]
        assertTrue(original.tarefaTexto.citarMensagem);assertEquals("",original.respostaId)
        try { DespachanteFluxos.montar(c,recebido.conversa,original);fail("citou sem ID") } catch (_:IllegalArgumentException) {}
        t.put("destino","USUARIOS").put("destinatarios",JSONArray().put("5581999999999"))
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("aceitou citação fora da conversa") } catch (_:IllegalArgumentException) {}
    }
    @Test fun imagemPreparaContratoEEnviaParaDestinoEscolhido() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true)
        val dir=c.filesDir.resolve("tarefas/midias");dir.mkdirs();val token="b".repeat(32);val bytes=byteArrayOf(1,2,3);dir.resolve(token).writeBytes(bytes)
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        a.put("tipo","IMAGEM").put("conteudo",token).put("tarefaTexto",JSONObject().put("destino","GRUPOS").put("destinatarios",JSONArray().put("123456789@g.us")).put("encaminhada",true).put("duracao",86400).put("digitando",0))
            .put("tarefaImagem",JSONObject().put("legenda","Olá").put("visualizacaoUnica",true).put("comprimir",true))
        ArmazenamentoFluxos.salvar(c,j.toString());assertTrue(LeitorFluxos.ler(c)[0].textoSomente())
        var enviados=0
        val fake=object:GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String {
                assertEquals("123456789@g.us",chat);val (rota,body)=DespachanteFluxos.montar(c,chat,acao);assertEquals("/send/json/image",rota)
                assertArrayEquals(bytes,android.util.Base64.decode(body.getString("image_path"),android.util.Base64.NO_WRAP));assertEquals("Olá",body.getString("caption"));assertTrue(body.getBoolean("view_once"));assertTrue(body.getBoolean("compress"));assertTrue(body.getBoolean("is_forwarded"));assertEquals(86400,body.getInt("duration"));enviados++;return "imagem-enviada"
            }
        }
        GerenciadorFluxos.processar(c,evento("imagem-entrada",chat="5581888888888@s.whatsapp.net",autor="5581888888888@s.whatsapp.net"),fake,0);assertEquals(1,enviados)
        a.getJSONObject("tarefaImagem").put("legenda","");a.getJSONObject("tarefaTexto").put("digitando",3)
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("digitando sem legenda") } catch (_:IllegalArgumentException) {}
    }
    @Test fun menuAntesDeImagensMantemOrdemLegendasEDestino() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("atendimento",true)
        val e=f.getJSONArray("etapas").getJSONObject(0);e.put("mostrarMenu",true).put("posicaoMenu",0)
        e.getJSONArray("opcoes").put(JSONObject().put("resposta","1").put("descricao","Continuar").put("destino","inicio"))
        val a=e.getJSONArray("acoes").getJSONObject(0);val dir=c.filesDir.resolve("tarefas/midias");dir.mkdirs();val a1="a".repeat(32);val a2="b".repeat(32);dir.resolve(a1).writeBytes(byteArrayOf(1));dir.resolve(a2).writeBytes(byteArrayOf(2))
        val imagens=JSONArray().put(JSONObject().put("token",a1).put("legenda","Primeira")).put(JSONObject().put("token",a2).put("legenda","Segunda"))
        a.put("tipo","IMAGEM").put("conteudo",a1).put("tarefaTexto",JSONObject().put("destino","CONVERSA_DO_EVENTO").put("destinatarios",JSONArray()).put("encaminhada",false).put("duracao",0).put("digitando",0))
            .put("tarefaImagem",JSONObject().put("legenda","Primeira").put("visualizacaoUnica",false).put("comprimir",true).put("imagens",imagens))
        ArmazenamentoFluxos.salvar(c,j.toString())
        val saidas=mutableListOf<String>();val fake=object:GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String {
                val body=DespachanteFluxos.montar(c,chat,acao).second
                saidas.add(if(acao.tipo==MotorFluxo.TipoAcao.IMAGEM) body.getString("caption") else body.getString("message"));return "out-"+saidas.size
            }
        }
        GerenciadorFluxos.processar(c,evento("teste-ordem",chat="5581888888888@s.whatsapp.net",autor="5581888888888@s.whatsapp.net"),fake,0)
        assertEquals(listOf("1 — Continuar","Primeira","Segunda"),saidas)
        a.getJSONObject("tarefaImagem").put("usarLegendaComum",true).put("legendaComum","Compartilhada")
        a.getJSONObject("tarefaTexto").put("digitando",1)
        imagens.getJSONObject(1).put("legenda","")
        ArmazenamentoFluxos.salvar(c,j.toString())
        val carregadas=LeitorFluxos.ler(c).single().fluxo.etapas["inicio"]!!.acoes
        assertEquals(listOf("Compartilhada","Compartilhada"),carregadas.map { it.imagem.legenda })
        a.getJSONObject("tarefaImagem").put("legendaComum","")
        try { ArmazenamentoFluxos.salvar(c,j.toString()); fail("Digitação exige legenda comum") } catch (_: IllegalArgumentException) {}
    }
    @Test fun reservaPersistenteBloqueiaEcoAntesDaConfirmacaoEEmFalha() {
        val b=BancoTarefas(c);val db=b.writableDatabase
        val e=MotorFluxo.Evento("5511999999999","123456789@g.us","5511999999999@s.whatsapp.net","id-enviado",MotorFluxo.Origem.GRUPO,MotorFluxo.TipoEvento.TEXTO,true,"oi",emptyList(),"")
        b.reservarEnvio(db,e.conta,e.conversa);assertTrue(b.ehEnviada(db,e))
        b.recuperarInterrompidos();assertTrue(b.ehEnviada(db,e))
        try { b.reservarEnvio(db,e.conta,e.conversa);fail("reserva sobreposta") } catch (_:IllegalStateException) {}
        b.confirmarEnvio(db,e.conta,e.conversa,e.id);assertTrue(b.ehEnviada(db,e))
        val manual=MotorFluxo.Evento(e.conta,e.conversa,e.remetente,"outra",e.origem,e.tipo,true,"oi",emptyList(),"")
        assertFalse(b.ehEnviada(db,manual));b.close()
    }

    @Test fun horarioSomenteRascunhoComDestinatariosExplicitos() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0)
        f.put("tipoGatilho","HORARIO").put("horaAgendada","08:00").put("diasAgendamento",JSONArray().put(1))
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        a.put("tarefaTexto",JSONObject().put("destino","USUARIOS").put("destinatarios",JSONArray().put("5581999999999")).put("encaminhada",false).put("duracao",0).put("digitando",0))
        ArmazenamentoFluxos.salvar(c,j.toString());assertEquals(MotorFluxo.TipoEvento.HORARIO,LeitorFluxos.ler(c)[0].fluxo.tipoGatilho)
        f.put("ativo",true);ArmazenamentoFluxos.salvar(c,j.toString());assertTrue(LeitorFluxos.ler(c)[0].fluxo.ativo)
        f.put("ativo",false);a.getJSONObject("tarefaTexto").put("destino","CONVERSA_DO_EVENTO").put("destinatarios",JSONArray())
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("aceitou conversa de evento ausente") } catch (_:IllegalArgumentException) {}
    }

    @Test fun enviaTextoParaDestinosEscolhidosESuprimeEcoDeCadaDestino() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("incluirProprias",true)
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        a.put("tarefaTexto",JSONObject().put("destino","USUARIOS").put("destinatarios",JSONArray().put("5581888888888").put("5581777777777"))
            .put("encaminhada",true).put("duracao",0).put("digitando",0))
        ArmazenamentoFluxos.salvar(c,j.toString())
        val chats=mutableListOf<String>();val falso=object:GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { chats.add(chat);return "saida-${chats.size}" }
        }
        val entrada=evento("varios-entrada",chat="5581666666666@s.whatsapp.net",autor="5581666666666@s.whatsapp.net")
        GerenciadorFluxos.processar(c,entrada,falso,0)
        assertEquals(listOf("5581888888888@s.whatsapp.net","5581777777777@s.whatsapp.net"),chats)
        for(i in 0..1) {
            val eco=MotorFluxo.Evento(entrada.conta,chats[i],"5511999999999@s.whatsapp.net","saida-${i+1}",MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,true,"oi",emptyList(),"")
            GerenciadorFluxos.processar(c,eco,falso,0)
        }
        assertEquals(2,chats.size)
    }
    @Test fun migraBancoV1SemApagarSessoesOuEventos() {
        val raw=c.openOrCreateDatabase("antigo.db",0,null)
        raw.execSQL("CREATE TABLE eventos (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, evento TEXT NOT NULL, recebido INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor,evento))")
        raw.execSQL("CREATE TABLE sessoes (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, fluxo TEXT NOT NULL, revisao TEXT NOT NULL, etapa TEXT NOT NULL, enquete TEXT NOT NULL, estado TEXT NOT NULL, atualizado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor))")
        raw.execSQL("INSERT INTO eventos VALUES ('a','b','c','m',1)")
        raw.execSQL("INSERT INTO sessoes VALUES ('a','b','c','f','rev','inicio','','AGUARDANDO',1)")
        raw.version=1;raw.close()
        c.deleteDatabase("atendimentos-wca.db")
        c.getDatabasePath("antigo.db").renameTo(c.getDatabasePath("atendimentos-wca.db"))
        val b=BancoTarefas(c);val db=b.writableDatabase
        assertEquals(5,db.version)
        assertEquals(1,android.database.DatabaseUtils.longForQuery(db,"SELECT count(*) FROM eventos",null))
        assertEquals(1,android.database.DatabaseUtils.longForQuery(db,"SELECT count(*) FROM sessoes",null))
        b.reservarEnvio(db,"a","b");b.confirmarEnvio(db,"a","b","m2");b.close()
    }

    @Test fun somentePerfilAtivoControlaEnvioMesmoComPausaAntiga() {
        c.getSharedPreferences("tarefas_preview48",Context.MODE_PRIVATE).edit().putBoolean("autorizada",false).commit()
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",false);ArmazenamentoFluxos.salvar(c,j.toString())
        val envios=mutableListOf<String>();val fake=object:GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { envios.add(acao.conteudo);return "msg" }
        }
        GerenciadorFluxos.processar(c,evento("inativo"),fake,0);assertTrue(envios.isEmpty())
        f.put("ativo",true);ArmazenamentoFluxos.salvar(c,j.toString())
        GerenciadorFluxos.processar(c,evento("ativo"),fake,0);assertEquals(listOf("Bem-vindo"),envios)
    }

    @Test fun catalogoLidaComNomesTiposVaziosEErroSemInventarLid() {
        val contatos=JSONObject().put("code","SUCCESS").put("results",JSONObject().put("data",JSONArray()
            .put(JSONObject().put("jid","5581999999999@s.whatsapp.net").put("name","Alice"))
            .put(JSONObject().put("jid","123456789@lid").put("name",""))
            .put(JSONObject().put("jid","0@s.whatsapp.net").put("name","Inválido"))))
        val lista=CatalogoTarefas.interpretar(contatos,"contatos")
        assertEquals(2,lista.length());assertEquals("Alice",lista.getJSONObject(0).getString("nome"))
        val grupo=JSONObject().put("code","SUCCESS").put("results",JSONObject().put("data",JSONArray().put(JSONObject().put("JID","1234567890@g.us").put("Name","Grupo"))))
        assertEquals("1234567890@g.us",CatalogoTarefas.interpretar(grupo,"grupos").getJSONObject(0).getString("jid"))
        assertEquals(0,CatalogoTarefas.interpretar(JSONObject().put("code","SUCCESS").put("results",JSONObject().put("data",JSONObject.NULL)),"grupos").length())
        try { CatalogoTarefas.interpretar(JSONObject().put("code","ERROR"),"contatos");fail("aceitou erro") } catch (_:IllegalStateException) {}
    }
    @Test fun modoDeConversasSelecionadasNaoAceitaListaVazia() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0).put("modoOrigem","SELECIONADAS").put("origensPermitidas",JSONArray())
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("seleção vazia virou todas") } catch (_:IllegalArgumentException) {}
        f.getJSONArray("origensPermitidas").put("5581999999999@s.whatsapp.net");ArmazenamentoFluxos.salvar(c,j.toString())
        assertEquals(1,LeitorFluxos.ler(c)[0].origens.size)
    }

    @Test fun listaContasConectadasPermiteAtualizacaoSemMisturarDesconectadas() {
        val arr=JSONArray().put(JSONObject().put("id","a").put("jid","5581999999999:1@s.whatsapp.net").put("state","logged_in").put("display_name","Minha conta"))
            .put(JSONObject().put("id","b").put("jid","5581888888888@s.whatsapp.net").put("state","disconnected"))
        val r=CatalogoTarefas.contas(arr);assertEquals(1,r.length());assertEquals("5581999999999",r.getJSONObject(0).getString("conta"));assertEquals("a",r.getJSONObject(0).getString("dispositivo"))
        arr.getJSONObject(1).put("state","logged_in");assertEquals(2,CatalogoTarefas.contas(arr).length())
    }
    @Test fun perfilLegadoNaoTextualNaoExecutaNemPerdeDados() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("tipoGatilho","IMAGEM").put("gatilho","")
        ArmazenamentoFluxos.salvar(c,j.toString());val config=LeitorFluxos.ler(c)[0];assertFalse(config.textoSomente())
        val chamadas=mutableListOf<String>();val falso=object:GerenciadorFluxos.Transporte {
            override fun verificar(c:Context,config:LeitorFluxos.Config) {}
            override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { chamadas.add(chat);return "1" }
        }
        val e=MotorFluxo.Evento("5511999999999","5581999999999@s.whatsapp.net","5581999999999@s.whatsapp.net","legacy",MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.IMAGEM,false,"",emptyList(),"")
        GerenciadorFluxos.processar(c,e,falso,0);assertTrue(chamadas.isEmpty());assertEquals("IMAGEM",JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos").getJSONObject(0).getString("tipoGatilho"))
    }

    @Test fun agendaReservaDuravelNaoRepeteEProtegeResultadoIncerto() {
        val b=BancoTarefas(c);assertTrue(b.reservarOcorrencia("p1","rev1",1000));assertFalse(b.reservarOcorrencia("p1","rev1",1000))
        assertTrue(b.reservarOcorrencia("p1","rev1",2000));b.finalizarOcorrencia("p1","rev1",2000,true)
        b.recuperarInterrompidos();assertEquals("BLOQUEADO",b.estadoOcorrencia("p1","rev1",1000));assertEquals("CONCLUIDO",b.estadoOcorrencia("p1","rev1",2000))
        b.close();val reaberto=BancoTarefas(c);assertFalse(reaberto.reservarOcorrencia("p1","rev1",1000));assertTrue(reaberto.reservarOcorrencia("p1","rev2",1000));reaberto.close()
    }
    @Test fun migraBancoV3ParaV5SemApagarDados() {
        val db=c.openOrCreateDatabase("atendimentos-wca.db",0,null)
        db.execSQL("CREATE TABLE eventos (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, evento TEXT NOT NULL, recebido INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor,evento))")
        db.execSQL("INSERT INTO eventos VALUES ('a','b','c','m',1)")
        db.execSQL("CREATE TABLE sessoes (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, fluxo TEXT NOT NULL, revisao TEXT NOT NULL, etapa TEXT NOT NULL, enquete TEXT NOT NULL, estado TEXT NOT NULL, atualizado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor))")
        db.execSQL("CREATE TABLE enviadas (conta TEXT NOT NULL, conversa TEXT NOT NULL, mensagem TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,mensagem))")
        db.execSQL("CREATE TABLE reservas_envio (conta TEXT NOT NULL, conversa TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(conta,conversa))")
        db.version=3;db.close()
        val b=BancoTarefas(c);assertEquals(5,b.readableDatabase.version);assertEquals(1,android.database.DatabaseUtils.longForQuery(b.readableDatabase,"SELECT count(*) FROM eventos",null));assertTrue(b.reservarOcorrencia("perfil","rev",1));b.close()
    }

    @Test fun agendaExecutaUmaVezEBloqueiaOcorrenciaRepetida() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);val z=java.time.ZonedDateTime.now().withSecond(0).withNano(0)
        f.put("ativo",true).put("tipoGatilho","HORARIO").put("gatilho","").put("modoAgendamento","UNICA").put("dataAgendada",z.toLocalDate().toString()).put("horaAgendada",z.toLocalTime().toString()).put("diasAgendamento",JSONArray())
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        a.put("tarefaTexto",JSONObject().put("destino","USUARIOS").put("categoria","USUARIOS").put("destinatarios",JSONArray().put("5581999999999")).put("encaminhada",true).put("duracao",0).put("digitando",0))
        ArmazenamentoFluxos.salvar(c,j.toString());val cfg=LeitorFluxos.ler(c)[0];val instante=z.toInstant().toEpochMilli();val chamadas=mutableListOf<String>()
        val fake=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { chamadas.add(chat);return "msg-agendada" } }
        GerenciadorFluxos.processarAgendado(c,"f1",cfg.revisao,instante,fake,0);GerenciadorFluxos.processarAgendado(c,"f1",cfg.revisao,instante,fake,0)
        assertEquals(listOf("5581999999999@s.whatsapp.net"),chamadas)
        f.put("ativo",false);ArmazenamentoFluxos.salvar(c,j.toString());GerenciadorFluxos.processarAgendado(c,"f1",cfg.revisao,instante,fake,0);assertEquals(1,chamadas.size)
    }
    @Test fun agendaCalculaUnicaSemanalEIgnoraPassado() {
        val f=JSONObject().put("modoAgendamento","UNICA").put("dataAgendada","2026-09-16").put("horaAgendada","08:00").put("diasAgendamento",JSONArray())
        val z=java.time.ZoneId.of("America/Sao_Paulo")
        assertEquals(java.time.Instant.parse("2026-09-16T11:00:00Z"),AgendaAndroid.proxima(f,java.time.Instant.parse("2026-09-16T10:00:00Z"),z))
        assertNull(AgendaAndroid.proxima(f,java.time.Instant.parse("2026-09-16T11:00:00Z"),z))
        f.put("modoAgendamento","SEMANAL").put("diasAgendamento",JSONArray().put(3));assertEquals(java.time.Instant.parse("2026-09-23T11:00:00Z"),AgendaAndroid.proxima(f,java.time.Instant.parse("2026-09-16T11:00:00Z"),z))
    }

    @Test fun agendaReplanejaAoReiniciarECancelaPerfilInativo() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);val z=java.time.ZonedDateTime.now().plusMinutes(5).withSecond(0).withNano(0)
        f.put("ativo",true).put("tipoGatilho","HORARIO").put("gatilho","").put("modoAgendamento","UNICA").put("dataAgendada",z.toLocalDate().toString()).put("horaAgendada",z.toLocalTime().toString()).put("diasAgendamento",JSONArray())
        val a=f.getJSONArray("etapas").getJSONObject(0).getJSONArray("acoes").getJSONObject(0)
        a.put("tarefaTexto",JSONObject().put("destino","USUARIOS").put("categoria","USUARIOS").put("destinatarios",JSONArray().put("5581999999999")).put("encaminhada",false).put("duracao",0).put("digitando",0))
        ArmazenamentoFluxos.salvar(c,j.toString());val alarm=c.getSystemService(android.app.AlarmManager::class.java)
        val shadow=org.robolectric.Shadows.shadowOf(alarm);AgendaAndroid.replanejar(c);assertEquals(1,shadow.scheduledAlarms.size)
        AgendaAndroid.replanejar(c);assertEquals(1,shadow.scheduledAlarms.size)
        f.put("ativo",false);ArmazenamentoFluxos.salvar(c,j.toString());AgendaAndroid.replanejar(c);assertEquals(0,shadow.scheduledAlarms.size)
    }

    @Test fun mensagensPropriasOptInEBloqueioDeEcoMesmoComJidAlternativo() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("incluirProprias",false);ArmazenamentoFluxos.salvar(c,j.toString())
        val envios=mutableListOf<String>();val fake=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { envios.add(chat);return "saida-1" } }
        fun propria(id:String,chat:String="123@s.whatsapp.net")=MotorFluxo.Evento("5511999999999",chat,"5511999999999@s.whatsapp.net",id,MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,true,"oi",emptyList(),"")
        GerenciadorFluxos.processar(c,propria("manual-desativada"),fake,0);assertTrue(envios.isEmpty())
        f.put("incluirProprias",true);ArmazenamentoFluxos.salvar(c,j.toString());GerenciadorFluxos.processar(c,propria("manual-ativa"),fake,0);assertEquals(1,envios.size)
        GerenciadorFluxos.processar(c,propria("saida-1","456789@lid"),fake,0);assertEquals(1,envios.size)
        val banco=BancoTarefas(c);banco.reservarEnvio(banco.writableDatabase,"5511999999999","123@s.whatsapp.net")
        GerenciadorFluxos.processar(c,propria("incerta","789123@lid"),fake,0);assertEquals(1,envios.size);banco.close()
    }

    @Test fun perfilRejeitaNomeRepetidoSemPerderDadosExistentes() {
        val j=dados();ArmazenamentoFluxos.salvar(c,j.toString());val outro=JSONObject(j.getJSONArray("fluxos").getJSONObject(0).toString()).put("id","f2").put("nome","  Ａtendimento  ")
        j.getJSONArray("fluxos").put(outro);try { ArmazenamentoFluxos.salvar(c,j.toString());fail("Nome duplicado aceito") } catch (_:IllegalArgumentException) {}
        assertEquals(1,JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos").length())
        outro.put("nome","Suporte");ArmazenamentoFluxos.salvar(c,j.toString());assertEquals(2,LeitorFluxos.ler(c).size)
    }
    @Test fun perfisLegadosComNomeDuplicadoContinuamCarregaveisERenomeaveis() {
        val j=dados();val outro=JSONObject(j.getJSONArray("fluxos").getJSONObject(0).toString()).put("id","f2").put("nome","atendimento")
        j.getJSONArray("fluxos").put(outro);val dir=c.filesDir.resolve("tarefas");dir.mkdirs();dir.resolve("fluxos.json").writeText(j.toString())
        assertEquals(2,LeitorFluxos.ler(c).size);ArmazenamentoFluxos.salvar(c,j.toString())
        val excluir=JSONObject(j.toString());excluir.getJSONArray("fluxos").remove(1);ArmazenamentoFluxos.salvar(c,excluir.toString());assertEquals(1,JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos").length())
        // Refaz o estado legado para verificar também a renomeação sem perda.
        dir.resolve("fluxos.json").writeText(j.toString());outro.put("nome","Suporte");ArmazenamentoFluxos.salvar(c,j.toString());assertEquals("Suporte",JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos").getJSONObject(1).getString("nome"))
    }

    @Test fun boasVindasRespeitaInatividadePorConversaEQualquerMensagem() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0)
        f.put("tipoGatilho","BOAS_VINDAS").put("gatilho","").put("horasInatividade",24).put("ativo",true)
        ArmazenamentoFluxos.salvar(c,j.toString());val envios=mutableListOf<String>()
        val fake=object: GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { envios.add(chat);return "saida-"+envios.size } }
        fun msg(id:String,h:Long,chat:String="123@s.whatsapp.net",tipo:MotorFluxo.TipoEvento=MotorFluxo.TipoEvento.TEXTO,own:Boolean=false)=MotorFluxo.Evento("5511999999999",chat,"123@s.whatsapp.net",id,MotorFluxo.Origem.INDIVIDUAL,tipo,own,"oi",emptyList(),"",h*3600000)
        GerenciadorFluxos.processar(c,msg("1",1),fake,0);assertEquals(1,envios.size)
        GerenciadorFluxos.processar(c,msg("2",2,tipo=MotorFluxo.TipoEvento.IMAGEM),fake,0)
        GerenciadorFluxos.processar(c,msg("3",25),fake,0);assertEquals(1,envios.size)
        GerenciadorFluxos.processar(c,msg("4",49),fake,0);assertEquals(2,envios.size)
        GerenciadorFluxos.processar(c,msg("4",49),fake,0);assertEquals(2,envios.size)
        GerenciadorFluxos.processar(c,msg("5",50,own=true),fake,0)
        GerenciadorFluxos.processar(c,msg("6",74),fake,0);assertEquals(3,envios.size)
        GerenciadorFluxos.processar(c,msg("7",75,chat="456@s.whatsapp.net"),fake,0);assertEquals(4,envios.size)
        f.put("tipoGatilho","QUALQUER");ArmazenamentoFluxos.salvar(c,j.toString())
        GerenciadorFluxos.processar(c,msg("8",76,tipo=MotorFluxo.TipoEvento.AUDIO),fake,0);assertEquals(5,envios.size)
    }
    @Test fun boasVindasRecusaIntervaloInvalido() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("tipoGatilho","BOAS_VINDAS").put("gatilho","").put("horasInatividade",0)
        try { ArmazenamentoFluxos.salvar(c,j.toString());fail("intervalo inválido aceito") } catch (_:IllegalArgumentException) {}
    }
    @Test fun perfilEditadoDescartaSomenteSessaoAguardandoEAplicaGatilhoNovo() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0)
        f.put("tipoGatilho","BOAS_VINDAS").put("gatilho","").put("horasInatividade",24).put("ativo",true).put("incluirProprias",true)
        val etapa=f.getJSONArray("etapas").getJSONObject(0);etapa.getJSONArray("opcoes").put(JSONObject().put("resposta","A").put("destino","inicio"))
        ArmazenamentoFluxos.salvar(c,j.toString());val chamadas=mutableListOf<String>()
        val fake=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { chamadas.add(acao.conteudo);return "saida-${chamadas.size}" } }
        fun propria(id:String,chat:String="123@s.whatsapp.net")=MotorFluxo.Evento("5511999999999",chat,"5511999999999@s.whatsapp.net",id,MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,true,"Okk",emptyList(),"")
        GerenciadorFluxos.processar(c,propria("1"),fake,0);assertEquals(1,chamadas.size)
        f.put("tipoGatilho","TEXTO").put("gatilho","Okk");ArmazenamentoFluxos.salvar(c,j.toString())
        GerenciadorFluxos.processar(c,propria("2"),fake,0);assertEquals(2,chamadas.size)
        val db=BancoTarefas(c);assertEquals("AGUARDANDO",db.sessao(db.readableDatabase,propria("2"))?.estado);db.bloquear(propria("2"));db.close()
        f.put("gatilho","okk");ArmazenamentoFluxos.salvar(c,j.toString())
        GerenciadorFluxos.processar(c,propria("3"),fake,0);assertEquals(3,chamadas.size)
        val banco=BancoTarefas(c);assertEquals("AGUARDANDO",banco.sessao(banco.readableDatabase,propria("3"))?.estado);banco.close()
    }
    @Test fun diagnosticoDistingueProtecoesEEnviosSemAlterarBloqueios() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("incluirProprias",true);ArmazenamentoFluxos.salvar(c,j.toString())
        val msgs=mutableListOf<String>();val fake=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { msgs.add(chat);return "saida-${msgs.size}" } }
        fun propria(id:String,chat:String="123@s.whatsapp.net")=MotorFluxo.Evento("5511999999999",chat,"5511999999999@s.whatsapp.net",id,MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,true,"oi",emptyList(),"")
        var diag="";fun run(e:MotorFluxo.Evento) { GerenciadorFluxos.processar(c,e,fake,0) { diag=it } }
        run(propria("1"));assertEquals("ENVIO_CONFIRMADO",diag);assertEquals(1,msgs.size)
        run(propria("saida-1"));assertEquals("ECO_CONHECIDO",diag);assertEquals(1,msgs.size)
        val b=BancoTarefas(c);b.reservarEnvio(b.writableDatabase,"5511999999999","outro@s.whatsapp.net")
        run(propria("2"));assertEquals("RESERVA_PENDENTE",diag);assertEquals(1,msgs.size)
        b.confirmarEnvio(b.writableDatabase,"5511999999999","outro@s.whatsapp.net","id-reserva")
        b.guardar(b.writableDatabase,propria("3"),"f1","rev","inicio","","BLOQUEADO")
        run(propria("3"));assertEquals("ENVIO_CONFIRMADO",diag);assertEquals(2,msgs.size)
        assertNull(b.sessao(b.readableDatabase,propria("3")));b.close()
    }
    @Test fun diagnosticoInformaFalhaEConflitoSemRepetirEnvio() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true);ArmazenamentoFluxos.salvar(c,j.toString())
        val fail=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,chat:String,acao:MotorFluxo.Acao):String { throw java.io.IOException("resultado incerto") } }
        var diag="";GerenciadorFluxos.processar(c,evento("falha"),fail,0) { diag=it };assertEquals("ENVIO_NAO_CONFIRMADO",diag)
        val db=BancoTarefas(c);assertEquals("BLOQUEADO",db.sessao(db.readableDatabase,evento("falha"))?.estado);db.close()
        val other=JSONObject(f.toString()).put("id","f2").put("nome","Outro");j.getJSONArray("fluxos").put(other);ArmazenamentoFluxos.salvar(c,j.toString())
        GerenciadorFluxos.processar(c,evento("conflito",chat="456@s.whatsapp.net"),fail,0) { diag=it };assertEquals("PERFIS_CONFLITANTES",diag)
    }
    @Test fun conversaComAMesmaContaLiberaSessaoAntigaSemReenviarEvento() {
        val j=dados();val f=j.getJSONArray("fluxos").getJSONObject(0);f.put("ativo",true).put("incluirProprias",true);ArmazenamentoFluxos.salvar(c,j.toString())
        val chat="5511999999999@s.whatsapp.net";fun propria(id:String)=MotorFluxo.Evento("5511999999999",chat,chat,id,MotorFluxo.Origem.INDIVIDUAL,MotorFluxo.TipoEvento.TEXTO,true,"oi",emptyList(),"")
        val b=BancoTarefas(c);b.guardar(b.writableDatabase,propria("antiga"),"f1","revisao-antiga","inicio","","BLOQUEADO");b.close()
        var count=0;val fake=object:GerenciadorFluxos.Transporte { override fun verificar(c:Context,config:LeitorFluxos.Config) {} ;override fun enviar(c:Context,config:LeitorFluxos.Config,destino:String,acao:MotorFluxo.Acao):String { assertEquals(chat,destino);count++;return "saida-$count" } }
        GerenciadorFluxos.processar(c,propria("nova"),fake,0);assertEquals(1,count)
        GerenciadorFluxos.processar(c,propria("nova"),fake,0);assertEquals(1,count)
        GerenciadorFluxos.processar(c,propria("saida-1"),fake,0);assertEquals(1,count)
    }
}
