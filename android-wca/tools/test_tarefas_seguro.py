import json, pathlib, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]/"app/src/main"
class SegurancaTarefasTest(unittest.TestCase):
 def test_execucao_requer_ativacao_do_usuario(self):
  ger=(ROOT/"java/com/wca/independente/tarefas/GerenciadorFluxos.kt").read_text()
  self.assertIn("private const val EXECUCAO_LIBERADA = true",ger)
  self.assertNotIn('getBoolean("autorizada",false)',ger)
  self.assertIn("if (e.enviadoPorMim) { val motivo=dbh.motivoEco(db,e)",ger)
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  self.assertIn("ativo:true",editor)
  self.assertNotIn("Ativar este perfil? Ele poderá enviar",editor)
  self.assertIn("window.confirm",editor)
  self.assertNotIn("autorizada(context)",ger)
  self.assertIn("it.fluxo.ativo",ger)
  self.assertIn("recuperarInterrompidos()",ger)
  self.assertIn("matches.size==1",ger)
  receiver=(ROOT/"java/com/wca/independente/receiver/ServidorReceiver.kt").read_text()
  self.assertLess(receiver.index("MessageDigest.isEqual"), receiver.index("GerenciadorFluxos.receber"))
 def test_arquivo_privado_e_deduplicacao(self):
  storage=(ROOT/"java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text()
  self.assertNotIn('(?U)',storage)
  self.assertIn('Character.isWhitespace',storage)
  self.assertIn("c.filesDir",storage);self.assertIn("AtomicFile",storage);self.assertIn("MAX_MEDIA",storage)
  banco=(ROOT/"java/com/wca/independente/tarefas/BancoTarefas.kt").read_text()
  self.assertIn("PRIMARY KEY(conta,conversa,autor,evento)",banco)
  self.assertIn("estado='BLOQUEADO' WHERE estado='EXECUTANDO'",banco)
  self.assertIn("#app",(ROOT/"java/com/wca/independente/IdiomaWca.kt").read_text())

 def test_agendamento_com_repeticao_em_janela(self):
  agenda=(ROOT/"java/com/wca/independente/tarefas/AgendaAndroid.kt").read_text()
  for v in ('intervaloAgendamento','horaFimAgendamento','proximaHorarios','intervalo in 1..720','plusMinutes(intervalo.toLong())'):
   self.assertIn(v,agenda)
  storage=(ROOT/"java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text()
  for v in ('intervaloAgendamento','horaFimAgendamento','Informe repetição de 1 a 720 minutos.','Informe o término da repetição.','O término precisa ser depois do início.'):
   self.assertIn(v,storage)
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ('Repetir a cada (minutos)','Repetir até','repeat-end','trigger-add-row','.trigger-tabs{display:flex','.trigger-tab.active{background:#285f36'):
   self.assertIn(v,editor)
 def test_faixa_unificada_com_repeticao(self):
  agenda=(ROOT/"java/com/wca/independente/tarefas/AgendaAndroid.kt").read_text()
  for v in ('fun proximaFaixa','intervaloFaixaMin','proximaFaixa(f,'):
   self.assertIn(v,agenda)
  self.assertIn('proximaFaixa', (ROOT/"java/com/wca/independente/tarefas/AgendaSemanal.java").read_text())
  storage=(ROOT/"java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text()
  for v in ('intervaloFaixaMin','Informe a repetição de 1 a 1440 minutos.','arr.length() in 0..8'):
   self.assertIn(v,storage)
  self.assertIn('intervaloFaixaMin',(ROOT/"java/com/wca/independente/tarefas/LeitorFluxos.kt").read_text())
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ('ivFaixaOk','resumo-faixa','refrescarResumoFaixa','Minutos','Horas','.trigger-head .stage-toggle{gap:','unit-toggle','field-row','white-space:normal','repetirContas','Conectando…'):
   self.assertIn(v,editor)
  self.assertNotIn('AGENDAMENTO',editor)
  self.assertNotIn('unit-tabs',editor)
  catalogo=(ROOT/"java/com/wca/independente/tarefas/CatalogoTarefas.kt").read_text()
  for v in ('"CONECTADO"','"CONECTANDO"','connecting'):
   self.assertIn(v,catalogo)
 def test_tarefas_audio_arquivo_ponta_a_ponta(self):
  J="java/com/wca/independente/tarefas/"
  motor=(ROOT/(J+"MotorFluxo.java")).read_text()
  for v in ("IMAGEM, AUDIO, VIDEO, DOCUMENTO, ENQUETE","tipo!=TipoAcao.AUDIO && tarefaTexto.digitandoSegundos>0","(tipo==TipoAcao.AUDIO && imagem!=null)","(tipo==TipoAcao.DOCUMENTO && imagem!=null)"):
   self.assertIn(v,motor)
  leitor=(ROOT/(J+"LeitorFluxos.kt")).read_text()
  for v in ('"tarefaAudio"','"tarefaDocumento"','"audios"','"documentos"'):
   self.assertIn(v,leitor)
  arm=(ROOT/(J+"ArmazenamentoFluxos.kt")).read_text()
  for v in ('"audios"','"documentos"',"Digitação exige legenda em cada arquivo.",'"audio/mpeg", "audio/mp3"','mime=="application/pdf"','mimeEsperado=="document") 50L'):
   self.assertIn(v,arm)
  desp=(ROOT/(J+"DespachanteFluxos.kt")).read_text()
  for v in ('TipoAcao.DOCUMENTO->"file"','body.put("file_name","arquivo.pdf")','acao.tipo!=MotorFluxo.TipoAcao.DOCUMENTO'):
   self.assertIn(v,desp)
  tela=(ROOT/(J+"TelaTarefas.kt")).read_text()
  for v in ('"DOCUMENTO"->"document"','Não foi possível importar o áudio.','Não foi possível importar o arquivo.'):
   self.assertIn(v,tela)
  main=(ROOT/"java/com/wca/independente/MainActivity.kt").read_text()
  for v in ('"document")','"application/pdf"',"EXTRA_ALLOW_MULTIPLE, true"):
   self.assertIn(v,main)
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("opcao('Áudio'","opcao('Arquivo'","au.audios","dc.documentos","'ADICIONAR ÁUDIOS'","'ADICIONAR ARQUIVOS'","Mostrar gravando antes de enviar"):
   self.assertIn(v,editor)
  pt=json.loads((ROOT/"assets/idiomas/pt.json").read_text())
  for k in ('Arquivo','Enviar um áudio','Enviar um arquivo','SELECIONAR ÁUDIOS','SELECIONAR ARQUIVOS','Nenhum áudio selecionado','Nenhum arquivo selecionado','Limite de 30 áudios por tarefa.','Limite de 30 arquivos por tarefa.','Usar a mesma legenda em todos os arquivos','Selecione um áudio.','Selecione um arquivo.','Enviar áudio para','Enviar arquivo para','REMOVER ÁUDIO','REMOVER ARQUIVO','Mostrar gravando antes de enviar'):
   self.assertIn(k,pt)
 def test_gatilho_midias_unificado(self):
  motor=(ROOT/"java/com/wca/independente/tarefas/MotorFluxo.java").read_text()
  for v in ("BOAS_VINDAS, MIDIA","EnumSet.of(TipoEvento.IMAGEM,TipoEvento.AUDIO,TipoEvento.VIDEO,TipoEvento.DOCUMENTO)","case MIDIA:"):
   self.assertIn(v,motor)
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  # A lista do catalogo ganhou BOTAO na frente de QUALQUER; o teste confere a
  # sequencia a partir de QUALQUER, que continua a mesma.
  for v in ("FORMATOS_MIDIA=","MIDIA:'Mídias'","'QUALQUER','LINK','MIDIA'","grupoE","Limite de 10 formatos por gatilho."):
   self.assertIn(v,editor)
  self.assertNotIn("QUALQUER','IMAGEM','AUDIO','VIDEO','DOCUMENTO'",editor)
  arm=(ROOT/"java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text()
  self.assertIn("val grupo={ t: MotorFluxo.TipoEvento",arm)
  pt=json.loads((ROOT/"assets/idiomas/pt.json").read_text())
  for k in ('Mídias','Fotos, áudios, vídeos e arquivos recebidos, com filtro de formato','Limite de 10 formatos por gatilho.'):
   self.assertIn(k,pt)
 def test_tarefa_de_video_ponta_a_ponta(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("opcao('Vídeo','video','VIDEO'","tarefaVideo={legenda:'',visualizacaoUnica:false,comprimir:false}","escolherMidia('VIDEO')","a.tipo==='VIDEO'?'Selecione um vídeo.'","a.tipo==='VIDEO'?'Enviar vídeo para'",
   "'ADICIONAR VÍDEOS':'SELECIONAR VÍDEOS'","vd.videos","Limite de 30 vídeos por tarefa.","Usar a mesma legenda em todos os vídeos","Legenda para todos os vídeos","Visualizar vídeo"):
   self.assertIn(v,editor)
  motor=(ROOT/"java/com/wca/independente/tarefas/MotorFluxo.java").read_text()
  self.assertIn("(tipo==TipoAcao.VIDEO && imagem!=null)",motor)
  leitor=(ROOT/"java/com/wca/independente/tarefas/LeitorFluxos.kt").read_text()
  self.assertIn('"tarefaVideo"',leitor)
  for v in ('"videos"',"chaveMidia","TipoAcao.IMAGEM || it.tipo==MotorFluxo.TipoAcao.VIDEO"):
   self.assertIn(v,leitor)
  arm=(ROOT/"java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text()
  self.assertIn('"video/mp4", "video/3gpp", "video/3gp"',arm)
  self.assertIn("Arquivo excede 50 MB.",arm)
  for v in ('"videos"',"Digitação exige legenda em cada vídeo.","chaveComum"):
   self.assertIn(v,arm)
  desp=(ROOT/"java/com/wca/independente/tarefas/DespachanteFluxos.kt").read_text()
  self.assertIn("maxMidia",desp)
  tela=(ROOT/"java/com/wca/independente/tarefas/TelaTarefas.kt").read_text()
  self.assertIn("Não foi possível importar o vídeo.",tela)
  pt=json.loads((ROOT/"assets/idiomas/pt.json").read_text())
  for k in ('Enviar um vídeo','SELECIONAR VÍDEO','Enviar vídeo para','Selecione um vídeo.','Comprimir vídeo','REMOVER VÍDEO',
   'ADICIONAR VÍDEOS','SELECIONAR VÍDEOS','Usar a mesma legenda em todos os vídeos','Legenda para todos os vídeos','Limite de 30 vídeos por tarefa.','Visualizar vídeo'):
   self.assertIn(k,pt)
  tela=(ROOT/"java/com/wca/independente/tarefas/TelaTarefas.kt").read_text()
  self.assertIn("MediaMetadataRetriever",tela)
 def test_erros_nos_campos_e_status_no_topo(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("insertBefore(status,document.body.firstChild)","#status:empty{display:none}","erroCampo('Confira a seleção de conversas.',f,'origensPermitidas')","ruimFaixa","ruimHora","ruimOp||e"):
   self.assertIn(v,editor)
  self.assertNotIn("footer.append(status,",editor)
 def test_agendamento_aponta_tarefa_sem_destinatarios(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("vincular(a,'destino',select(","semConversaDeOrigem(f)",
            "Escolha ao menos um destinatário para esta tarefa.",
            "limparErroCampo('destinatarios',a)"):
   self.assertIn(v,editor)
  pt=json.loads((ROOT/"assets/idiomas/pt.json").read_text())
  self.assertIn('Escolha ao menos um destinatário para esta tarefa.',pt)
 def test_ramos_profundos_sem_recuo_que_engole_a_tela(self):
  # 10/12, 21:55: "vai ficando um abaixo do outro ... ta muito esquisito, muito confuso". O ramo
  # antigo empilhava 3,6rem de recuo por nivel (.branch-wrap) e foi apagado junto com a tela; o
  # fundo do submenu agora e' RASO (card e moldura sem padding lateral), porque cada nivel custava
  # ~14px de largura - com 20 niveis abertos sobravam 69px para escrever. Medido em
  # tools/provar_cards_menu.py: o painel mais fundo passa a x=86 / largura=240 em 411px.
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("section.branch-node.fundo{padding:.3rem .25rem","submenu-card'+(nivel>=3?' raso':'')",
            "e.interno?(nivel>=3?'branch-node fundo':'branch-node')"):
   self.assertIn(v,editor)
  for morto in (".branch-wrap","padding:0 0 .4rem 3.6rem","recuo-por-nivel"):
   self.assertNotIn(morto,editor)
 def test_resumo_faixa_em_linha_propria_e_novo_ativo(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ("span.resumo-faixa{flex:1 1 100%;order:3}",".stage-chevron{margin-left:auto}","inicio:etapa.id,ativo:true"):
   self.assertIn(v,editor)
 def test_faixa_sozinha_ativa_repeticao(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  # A faixa sozinha continua ligando a repeticao; o caminho sem "A cada" (Inicio =
  # Fim) e' o envio unico por dia e nao pode ser barrado.
  for v in ("if(modo==='substituir'){(atual.gatilhos","primario.disabled=!catalogo.selecionados.size","f.intervaloFaixaMin=60",
            "const umPorDia=String(f.horarioInicio||'')===String(f.horarioFim||'')"):
   self.assertIn(v,editor)
  pt=json.loads((ROOT/"assets/idiomas/pt.json").read_text())
  self.assertIn('Na faixa de horário, ative o A cada, use Início = Fim ou adicione um gatilho.',pt)
 def test_previa_do_perfil_na_lista(self):
  editor=(ROOT/"assets/tarefas-editor.html").read_text()
  for v in ('previaPerfil','profile-preview','→',"tr(n===1?'tarefa':'tarefas')"):
   self.assertIn(v,editor)
 def test_aba_integrada_e_catalogo_restrito(self):
  main=(ROOT/"java/com/wca/independente/MainActivity.kt").read_text()
  self.assertIn("card.addView(tarefasPanel",main)
  self.assertNotIn("if (index == 2) { abrirTarefas()",main)
  tela=(ROOT/"java/com/wca/independente/tarefas/TelaTarefas.kt").read_text()
  self.assertIn('/user/my/contacts?filter=chatted',tela)
  self.assertIn('/user/my/groups',tela)
  self.assertIn('tipo !in setOf("contatos","grupos")',tela)
