"""Flash de teste: fila longa, tamanho redimensionável e o aviso com o app fechado.

O Flash existe para testar. Três coisas nele já quebraram na prática e ficam
presas aqui:

1. A fila não aguentava uma sequência longa (30, 50 eventos seguidos).
2. O cartão tinha tamanho fixo (80%) e atrapalhava o teste feito dentro do
   WhatsApp; agora ele é redimensionado pela alça e o tamanho fica salvo.
3. Com o app fechado o cartão fica na barra de avisos; se cada evento fechasse
   o anterior na hora, uma sequência longa sumiria sem ser lida.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
FLASH = ROOT / 'app/src/main/java/com/wca/independente/flash/FlashEventos.kt'
TELA = ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt'


class FilaTest(unittest.TestCase):
    def setUp(self):
        self.fonte = FLASH.read_text(encoding='utf-8')

    def test_fila_aguenta_sequencia_longa(self):
        limite = int(re.search(r'FILA_MAXIMA = (\d+)', self.fonte).group(1))
        self.assertGreaterEqual(limite, 200, '30, 50 eventos seguidos precisam caber na fila')

    def test_aviso_espera_o_tempo_do_cartao(self):
        trecho = self.fonte[self.fonte.index('private fun notificar'):]
        # O próximo cartão só entra depois do tempo (ou do toque), não na hora.
        self.assertIn('postDelayed', trecho)
        self.assertIn('cartao.segundos * 1000L', trecho)

    def test_um_aviso_por_vez(self):
        trecho = self.fonte[self.fonte.index('private fun entregar'):self.fonte.index('fun concluido')]
        self.assertIn('emAviso', trecho, 'o mesmo cartão não pode ser notificado duas vezes')
        self.assertIn('ocupado', trecho, 'o cartão na tela segura a fila')

    def test_cartao_guardado_sobrevive_ao_processo(self):
        # Tocar na notificação com o processo morto: a fila em memória se perdeu.
        self.assertIn('fun guardar(', self.fonte)
        self.assertIn('fun exibirGuardado(', self.fonte)
        self.assertIn('atual_', self.fonte)
        # Guardado velho não interessa.
        self.assertIn('300_000L', self.fonte)

    def test_processo_vivo_enquanto_ha_fila(self):
        self.assertIn('ensureAgendador', self.fonte)
        self.assertIn('encerrarFilaSeVazia', self.fonte)
        self.assertIn('setOngoing(true)', self.fonte)


class TamanhoTest(unittest.TestCase):
    def setUp(self):
        self.flash = FLASH.read_text(encoding='utf-8')
        self.tela = TELA.read_text(encoding='utf-8')

    def test_tamanho_comeca_em_80_e_e_salvo(self):
        self.assertIn('ALTURA_PADRAO = .8f', self.flash)
        trecho = self.flash[self.flash.index('fun altura('):self.flash.index('fun definirAltura')]
        self.assertIn('getFloat("altura"', trecho)
        trecho = self.flash[self.flash.index('fun definirAltura'):][:400]
        self.assertIn('putFloat("altura"', trecho)

    def test_limites_do_redimensionamento(self):
        # Vertical e horizontal, cada um com o seu limite.
        self.assertIn('ALTURA_MINIMA = .12f', self.flash)
        self.assertIn('ALTURA_MAXIMA = .95f', self.flash)
        self.assertIn('LARGURA_MINIMA = .2f', self.flash)
        self.assertIn('LARGURA_MAXIMA = 1f', self.flash)
        self.assertIn('coerceIn(ALTURA_MINIMA, ALTURA_MAXIMA)', self.flash)
        self.assertIn('coerceIn(LARGURA_MINIMA, LARGURA_MAXIMA)', self.flash)

    def test_posicao_salva(self):
        # Mover a janela para cima/para baixo também fica guardado.
        self.assertIn('fun posicaoX(', self.flash)
        self.assertIn('fun definirPosicao(', self.flash)

    def test_tela_usa_o_tamanho_salvo(self):
        trecho = self.tela[self.tela.index('private fun exibirFlash('):self.tela.index('private fun encerrarFlash')]
        self.assertIn('FlashEventos.altura(this)', trecho)
        self.assertNotIn('heightPixels * .8f', trecho)

    def test_alca_segura_e_arrasta_nos_dois_eixos(self):
        trecho = self.tela[self.tela.index('private fun exibirFlash('):self.tela.index('private fun encerrarFlash')]
        self.assertIn('ACTION_MOVE', trecho)
        # Largura e altura juntas, e o tamanho salvo nos dois eixos.
        self.assertIn('aplicarTamanhoFlash', trecho)
        self.assertIn('definirTamanho', trecho)
        metodo = self.tela[self.tela.index('private fun aplicarTamanhoFlash'):][:900]
        self.assertIn('params.width', metodo)
        self.assertIn('params.height', metodo)
        # Arrastar não pode fechar o cartão no meio do gesto.
        self.assertIn('setOnTouchListener', trecho)

    def test_titulo_move_o_cartao(self):
        trecho = self.tela[self.tela.index('private fun exibirFlash('):self.tela.index('private fun encerrarFlash')]
        self.assertIn('tituloFlash.setOnTouchListener', trecho)
        self.assertIn('definirPosicao', trecho)
        # Sem mudar a gravidade o arrasto não anda (o cartão fica centrado).
        self.assertIn('Gravity.TOP or android.view.Gravity.START', trecho)


class JanelaFlutuanteTest(unittest.TestCase):
    """Fora do app: janela sobre outros aplicativos, e nao notificacao acumulada."""

    def setUp(self):
        self.flash = FLASH.read_text(encoding='utf-8')
        self.janela = (ROOT / 'app/src/main/java/com/wca/independente/flash/JanelaFlash.kt').read_text(encoding='utf-8')
        self.servico = (ROOT / 'app/src/main/java/com/wca/independente/flash/ServicoFlash.kt').read_text(encoding='utf-8')
        self.manifesto = (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')

    def test_permissao_de_sobreposicao(self):
        self.assertIn('SYSTEM_ALERT_WINDOW', self.manifesto)
        self.assertIn('Settings.canDrawOverlays', self.janela)
        self.assertIn('TYPE_APPLICATION_OVERLAY', self.janela)

    def test_janela_vem_antes_da_notificacao(self):
        trecho = self.flash[self.flash.index('private fun entregar'):self.flash.index('fun concluido')]
        antes = trecho.index('JanelaFlash.abrir')
        depois = trecho.index('notificar(')
        self.assertLess(antes, depois, 'a janela deve ser tentada antes do aviso')

    def test_contagem_regressiva_fecha_sozinha(self):
        self.assertIn('iniciarContagem', self.janela)
        self.assertIn('restante -= 1', self.janela)
        self.assertIn('fechar(c)', self.janela)

    def test_arrasta_pelo_titulo(self):
        self.assertIn('titulo.setOnTouchListener', self.janela)
        self.assertIn('updateViewLayout', self.janela)
        self.assertIn('definirPosicao', self.janela)

    def test_redimensiona_nos_dois_eixos(self):
        self.assertIn('larguraInicial', self.janela)
        self.assertIn('alturaInicial', self.janela)
        self.assertIn('definirTamanho', self.janela)

    def test_toque_abre_pelo_servico(self):
        # Activity a partir do segundo plano e' bloqueada no Android 10+.
        self.assertIn('PendingIntent.getService', self.flash)
        self.assertIn('ServicoFlash::class.java', self.flash)
        self.assertIn('startForeground', self.servico)

    def test_aviso_nao_acumula(self):
        # Id fixo: um aviso por vez na barra (o "3" do print era isso).
        self.assertIn('gerenciador.notify(ID_AVISO', self.flash)
        self.assertIn('const val ID_AVISO', self.flash)

    def test_fechar_libera_a_fila(self):
        self.assertIn('FlashEventos.concluido(this, cartao)', self.servico)
        # Sem tela do WCA, a janela aberta continua segurando a fila.
        trecho = self.flash[self.flash.index('fun registrar('):][:900]
        self.assertIn('!JanelaFlash.ativa()', trecho)


class JsonDoCartaoTest(unittest.TestCase):
    """O JSON completo precisa estar no cartão para copiar/expandir."""

    def setUp(self):
        self.flash = FLASH.read_text(encoding='utf-8')
        self.janela = (ROOT / 'app/src/main/java/com/wca/independente/flash/JanelaFlash.kt').read_text(encoding='utf-8')
        self.tela = TELA.read_text(encoding='utf-8')

    def test_cartao_guarda_o_json(self):
        self.assertIn('val json: String = ""', self.flash)
        # O JSON do modo global usa o ORIGINAL da API quando o receiver o entrega.
        self.assertIn('json = original ?: runCatching { registro.toString(2) }', self.flash)
        self.assertIn('jsonDoEvento(e)', self.flash)

    def test_janela_tem_copiar_e_expandir(self):
        self.assertIn('ClipboardManager', self.janela)
        self.assertIn('Expandir JSON', self.janela)
        self.assertIn('Recolher JSON', self.janela)
        # Copiar/expandir nao fecha o cartao no meio do teste.
        self.assertNotIn('fechar(c)', self.janela[self.janela.index('acompanhar.setOnClickListener'):][:400])

    def test_cartao_do_app_tambem(self):
        self.assertIn('Expandir JSON', self.tela)
        self.assertIn('cartao.json', self.tela)

    def test_cabecalho_tem_barra_de_arrasto(self):
        # O cabecalho era da mesma cor do corpo; agora tem faixa e linha.
        self.assertIn('Arraste para mover', self.janela)
        self.assertIn('separador', self.janela)
        self.assertIn('Arraste para mover', self.tela)


class PaletaDeCoresTest(unittest.TestCase):
    """O input type=color nao abre dentro do WebView: a paleta e' local."""

    def setUp(self):
        self.html = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')

    def test_sem_input_type_color(self):
        trecho = self.html[self.html.index("if(a.tipo==='FLASH')"):]
        trecho = trecho[:trecho.index("if(a.tipo==='MARCAR_LIDA')")]
        self.assertNotIn("type='color'", trecho)

    def test_paleta_global_nos_editores(self):
        # Pedido: uma paleta global (roda de cores), nao 14 amostras fixas.
        # O editor abre a MESMA roda das Configuracoes pela ponte do Android.
        self.assertIn('escolherCor', self.html)
        self.assertIn('cor-amostra', self.html)
        self.assertIn('corPendente', self.html)

    def test_rodape_nao_some(self):
        # Bug: ao trocar de conta o SALVAR desaparecia ate tocar embaixo.
        self.assertIn('function garantirRodape()', self.html)
        self.assertIn('function render(){garantirRodape();', self.html)


class SeletorDeTarefasTest(unittest.TestCase):
    """Sem entrar no seletor, o Flash não existia para o usuário."""

    def test_flash_esta_no_seletor_do_editor(self):
        html = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
        trecho = html[html.index('function abrirSeletorTarefa'):]
        self.assertIn("opcao('Flash de teste','flash','FLASH'", trecho)
        # Só no editor de perfil: na aba ENVIOS não há evento que acione.
        # A condição fica na linha anterior ao opcao(...).
        antes = trecho[:trecho.index("opcao('Flash de teste'")].rstrip().splitlines()[-1]
        self.assertIn('!window.abaAvulsa', antes)

    def test_flash_sem_tarefa_de_envio(self):
        # É diagnóstico: não envia, não tem destinatário.
        html = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
        # ENCERRAR_CHAMADA entrou na mesma lista em 10/12: o rascunho com tarefaTexto
        # fazia o salvamento cair em "Failed requirement." no LeitorFluxos (print 09:19).
        self.assertIn(
            "tipo==='FLASH'||tipo==='CHAMADA'||tipo==='ENCERRAR_CHAMADA')delete tarefa.tarefaTexto", html)


class LigacaoTest(unittest.TestCase):
    """A tela precisa se registrar: sem isso o cartão só saía por notificação."""

    def setUp(self):
        self.tela = TELA.read_text(encoding='utf-8')

    def test_tela_se_registra_no_onresume(self):
        trecho = self.tela[self.tela.index('override fun onResume'):]
        self.assertIn('FlashEventos.registrar { cartao -> exibirFlashDaFila(cartao) }', trecho[:1500])

    def test_exibicao_sempre_na_thread_principal(self):
        trecho = self.tela[self.tela.index('private fun exibirFlashDaFila'):][:900]
        self.assertIn('Looper.myLooper() == Looper.getMainLooper()', trecho)
        self.assertIn('runOnUiThread', trecho)
        self.assertIn('telaVisivel', trecho)

    def test_toque_na_notificacao_reabre_o_cartao(self):
        self.assertIn('EXTRA_FLASH', self.tela)
        self.assertIn('exibirGuardado', self.tela)
        trecho = self.tela[self.tela.index('override fun onNewIntent'):][:500]
        self.assertIn('exibirGuardado', trecho)


if __name__ == '__main__':
    unittest.main()


class DesligarFlashTest(unittest.TestCase):
    """Desmarcar "Mostrar todo evento recebido" tem que parar TUDO.

    O problema no aparelho: desmarcar a caixa não impedia o que já estava na
    fila — os cartões continuavam aparecendo um depois do outro.
    """

    def setUp(self):
        self.fila = FLASH.read_text(encoding='utf-8')
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_desligar_limpa_a_fila(self):
        trecho = self.fila[self.fila.index('fun desligar'):self.fila.index('fun enfileirar')]
        self.assertIn('limparFilaGlobal', trecho)
        self.assertIn('putBoolean("ativo", false)', trecho)

    def test_limpeza_alcanca_so_o_modo_global(self):
        trecho = self.fila[self.fila.index('fun limparFilaGlobal'):self.fila.index('fun registrarFechamento')]
        self.assertIn('"evento:"', trecho)
        # Os cartões de perfil continuam: são tarefa do usuário.
        self.assertNotIn('"perfil:"', trecho)
        self.assertIn('esquecer', trecho, 'o guardado voltaria ao tocar no aviso')
        self.assertIn('JanelaFlash.fechar', trecho, 'a janela flutuante também fecha')

    def test_configuracoes_chamam_desligar(self):
        trecho = self.config[self.config.index('Mostrar todo evento recebido'):]
        trecho = trecho[:trecho.index('else com.wca.independente.flash.FlashEventos.desligar')+80]
        self.assertIn('desligar', trecho)

    def test_cartao_na_tela_fecha_ao_desligar(self):
        trecho = self.fila[self.fila.index('fun limparFilaGlobal'):self.fila.index('fun registrarFechamento')]
        self.assertIn('fecharTela', trecho)
        self.assertIn('flashGlobalNaTela', trecho)


class CoresDoFlashTest(unittest.TestCase):
    """Cor do fundo em três lugares: task, tarefa do perfil e Configurações."""

    def setUp(self):
        self.fila = FLASH.read_text(encoding='utf-8')
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.editor = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')

    def test_configuracoes_tem_as_tres_cores(self):
        for funcao in ('definirCorGlobal', 'definirTextoGlobal', 'definirFundoGlobal'):
            self.assertIn(funcao, self.fila)
            self.assertIn(funcao, self.config, 'a tela precisa gravar a cor')

    def test_sem_amostras_fixas_nas_configuracoes(self):
        # Pedido: sem as 14 amostras; so' a roda (paleta completa).
        self.assertNotIn('PALETA_FLASH.forEach', self.config)
        self.assertNotIn('USAR O TEMA', self.config)

    def test_tarefa_do_perfil_tem_cor_de_fundo(self):
        self.assertIn("campoAparencia('fundo'", self.editor)

    def test_tarefa_manda_e_configuracao_completa(self):
        trecho = self.fila[self.fila.index('fun mostrarDoEvento'):self.fila.index('fun mostrarDoRecebimento')]
        self.assertIn('cor.ifBlank { corGlobal(c) }', trecho)
        self.assertIn('fundo.ifBlank { fundoGlobal(c) }', trecho)

    def test_modo_global_usa_as_cores_configuradas(self):
        trecho = self.fila[self.fila.index('fun mostrarDoRecebimento'):self.fila.index('fun enfileirar')]
        self.assertIn('fundoGlobal(c)', trecho)


class CorPersonalizadaTest(unittest.TestCase):
    """A paleta fixa não cobre "cor personalizada": tem que existir a roda."""

    def setUp(self):
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.roda = (ROOT / 'app/src/main/java/com/wca/independente/CirculoDeCores.kt').read_text(encoding='utf-8')

    def test_roda_de_cores_existe_e_e_desenhada(self):
        self.assertIn('SweepGradient', self.roda, 'a roda precisa do matiz completo')
        self.assertIn('HSVToColor', self.roda)
        self.assertIn('onTouchEvent', self.roda)
        self.assertIn('aoEscolher', self.roda)

    def test_configuracoes_abrem_a_roda(self):
        self.assertIn('CirculoDeCores(activity)', self.config)
        self.assertIn('Cor atual', self.config)
        # Sem amostras e sem campo hex: o pedido e' so' tocar e abrir a paleta.
        self.assertNotIn('PALETA_FLASH', self.config)

    def test_tres_cores_com_roda(self):
        self.assertEqual(self.config.count('campoCor(t('), 3)
        self.assertEqual(self.config.count('CirculoDeCores(activity)'), 1)


class PreviaDeMidiaTest(unittest.TestCase):
    """Imagem/vídeo no cartão do Flash, com a mesma miniatura do RECEBIMENTOS."""

    def setUp(self):
        self.flash = FLASH.read_text(encoding='utf-8')
        self.janela = (ROOT / 'app/src/main/java/com/wca/independente/flash/JanelaFlash.kt').read_text(encoding='utf-8')
        self.tela = TELA.read_text(encoding='utf-8')

    def test_cartao_carrega_a_miniatura(self):
        self.assertIn('val imagem: String = ""', self.flash)
        self.assertIn('val midia: String = ""', self.flash)
        # A miniatura vem do registro (historico) OU e' gerada pelo proprio cartao.
        self.assertIn('midiaDoRegistro', self.flash)

    def test_evento_de_perfil_tambem_leva_a_previa(self):
        # Antes o cartao do perfil (tarefa FLASH) nao mostrava midia nenhuma,
        # mesmo quando o evento que acionou o perfil era uma imagem.
        trecho = self.flash[self.flash.index('fun mostrarDoEvento'):self.flash.index('fun mostrarDoRecebimento')]
        self.assertIn('midiaDoRegistro', trecho)
        gerenciador = (ROOT / 'app/src/main/java/com/wca/independente/tarefas/GerenciadorFluxos.kt').read_text(encoding='utf-8')
        self.assertIn('registro=recebido', gerenciador)
        # 10/12: o texto sai de `enviada` (a copia com as variaveis do evento ja'
        # trocadas), nao de `acao` -- senao o cartao do Flash mostraria "{name}" cru.
        # Quando a tarefa nao tem variavel nenhuma, `enviada` e' o proprio `acao`.
        # 16/12: a acao leva tambem o titulo e o texto livres que a pessoa escreveu na tarefa
        # de Flash do perfil -- sem passar isso o cartao sairia com os campos automaticos.
        self.assertIn('mostrarDoEvento(c,e,enviada.conteudo,enviada.alvos,registro,'
                      'enviada.flashTitulo,enviada.flashTexto)', gerenciador)

    def test_miniatura_vem_do_mesmo_diretorio_do_recebimentos(self):
        trecho = self.flash[self.flash.index('fun miniatura'):]
        self.assertIn('MiniaturasReceiver.arquivo', trecho)
        miniaturas = (ROOT / 'app/src/main/java/com/wca/independente/receiver/MiniaturasReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('"receiver/miniaturas"', miniaturas)
        # Pasta propria para a previa gerada sob demanda: a limpeza do historico
        # apagaria a do Flash no evento seguinte.
        self.assertIn('"receiver/miniaturas-flash"', miniaturas)
        self.assertIn('fun arquivo(', miniaturas)

    def test_janela_e_cartao_mostram_a_previa(self):
        for fonte in (self.janela, self.tela):
            self.assertIn('FlashEventos.miniatura', fonte)
            self.assertIn('ImageView', fonte)
            # Video recebe a marca de reprodução desenhada.
            self.assertIn('PlayMarcador', fonte)

    def test_json_do_flash_e_o_original_da_api(self):
        trecho = self.flash[self.flash.index('fun montarDoRegistro'):self.flash.index('fun miniatura')]
        self.assertIn('original ?: runCatching { registro.toString(2) }', trecho)
        servidor = (ROOT / 'app/src/main/java/com/wca/independente/receiver/ServidorReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('lerOriginal(context, it)', servidor)


class AvisosSemTipoTest(unittest.TestCase):
    """Eventos "Type": "Unknown" (recibos, presenca, sync de grupo) NAO entram.

    Antes eles apareciam na aba RECEBIMENTOS e, com o modo global, piscavam na
    tela. A 1.1.12 passou a descartar na porta de entrada: o pedido foi nao
    receber esse tipo de dado no aplicativo.
    """

    def setUp(self):
        self.registro = (ROOT / 'app/src/main/java/com/wca/independente/receiver/RegistroEvento.java').read_text(encoding='utf-8')
        self.servidor = (ROOT / 'app/src/main/java/com/wca/independente/receiver/ServidorReceiver.kt').read_text(encoding='utf-8')
        self.historico = (ROOT / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text(encoding='utf-8')
        self.flash = FLASH.read_text(encoding='utf-8')
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_descarta_na_chegada(self):
        self.assertIn('public static boolean util(JSONObject event)', self.registro)
        self.assertIn('"Unknown".equalsIgnoreCase(tipo)', self.registro)
        trecho = self.servidor[self.servidor.index('RegistroEvento.preparar'):]
        self.assertIn('if (!RegistroEvento.util(event))', trecho)
        # Responde 200 antes de qualquer gravacao: a API nao deve reenviar.
        linha = trecho[trecho.index('if (!RegistroEvento.util(event))'):]
        # 10/12: a saida passou a contar o descarte (o medidor do receptor), mas o
        # contrato e o mesmo: 200 antes de qualquer gravacao e sem entrar na fila.
        self.assertRegex(linha, r'^if \(!RegistroEvento\.util\(event\)\) \{ resposta\("200 OK"\); descartou\(\); return \}')
        self.assertLess(trecho.index('RegistroEvento.util(event)'), trecho.index('HistoricoReceiver.adicionar'))

    def test_mensagem_apagada_continua_valendo(self):
        # Na API antiga o message.revoked vinha com Type "Unknown" (o corpo do
        # protocolo nao tem campo de conteudo); era um evento real e nao podia
        # ser descartado. Continua valendo para quem ainda usa a API antiga.
        trecho = self.registro[self.registro.index('public static boolean util'):]
        self.assertIn('"message.revoked".equals', trecho)

    def test_apagada_com_tipo_proprio_na_api(self):
        # A API 1.3.52 da um tipo proprio ao apagado ("RevokedMessage") e deixa
        # de mandar "Unknown". O aplicativo aceita os dois nomes.
        interpretador = (ROOT / 'app/src/main/java/com/wca/independente/tarefas/InterpretadorEvento.java').read_text(encoding='utf-8')
        trecho = interpretador[interpretador.index('else if ("message.revoked".equals(evento))'):]
        trecho = trecho[:trecho.index('else if ("message".equals(evento)')]
        self.assertIn('"RevokedMessage".equals(tipo)', trecho)
        self.assertIn('"Unknown".equals(tipo)', trecho)
        # O campo RevokedMessageID continua sendo o mesmo.
        self.assertIn('RevokedMessageID', interpretador)

    def test_historico_nao_mostra_os_antigos(self):
        # O que ja estava gravado some da lista (o arquivo se limpa na proxima chegada).
        trecho = self.historico[self.historico.index('fun listar'):self.historico.index('fun limpar')]
        self.assertIn('RegistroEvento.util(item)', trecho)

    def test_sem_opcao_nas_configuracoes_nem_no_flash(self):
        self.assertNotIn('semTipo', self.flash)
        self.assertNotIn('semTipo', self.config)
        self.assertNotIn('eventos sem tipo', self.config)


class AberturaRapidaTest(unittest.TestCase):
    """Configurações abria com atraso: catálogo relido a cada rótulo."""

    def setUp(self):
        self.idioma = (ROOT / 'app/src/main/java/com/wca/independente/IdiomaWca.kt').read_text(encoding='utf-8')

    def test_catalogo_fica_em_cache(self):
        trecho = self.idioma[self.idioma.index('fun catalogo'):]
        trecho = trecho[:trecho.index('fun t(')]
        self.assertIn('cache', trecho)
        self.assertIn('synchronized', trecho)

    def test_html_usa_uma_varredura(self):
        trecho = self.idioma[self.idioma.index('fun html'):]
        # Duas substituicoes, cada uma no caminho (pt / traduzido) -- e nao uma
        # para o teclado e outra para o idioma, que varria a pagina 2x.
        self.assertEqual(trecho.count('.replace("</head>"'), 2)


class DesligarNoCartaoTest(unittest.TestCase):
    """Pedido: desmarcar o modo global também pelo próprio cartão do Flash."""

    def setUp(self):
        self.flash = FLASH.read_text(encoding='utf-8')
        self.janela = (ROOT / 'app/src/main/java/com/wca/independente/flash/JanelaFlash.kt').read_text(encoding='utf-8')
        self.tela = TELA.read_text(encoding='utf-8')
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_botao_so_no_modo_global(self):
        self.assertIn('fun podeDesligar(cartao: Cartao): Boolean = cartao.chave.startsWith("evento:")', self.flash)

    def test_janela_e_tela_tem_o_botao(self):
        for fonte in (self.janela, self.tela):
            self.assertIn('podeDesligar(cartao)', fonte)
            self.assertIn('DESLIGAR', fonte)
            self.assertIn('desligarDoCartao', fonte)

    def test_configuracoes_nao_duplicam_o_desligar(self):
        # Pedido do usuário: o checkbox "Desligar o Flash de todo evento
        # recebido" saiu -- era o inverso do "Mostrar todo evento recebido".
        # Desligar continua no cartão (DESLIGAR) e pelo "Mostrar todo evento".
        self.assertNotIn('Desligar o Flash de todo evento recebido', self.config)
        self.assertIn('caixa(t("Mostrar todo evento recebido")', self.config)


class TestarFlashNaoFechaConfiguracoesTest(unittest.TestCase):
    """O TESTAR FLASH fechava a tela inteira: agora esconde e volta sozinho."""

    def setUp(self):
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_nao_chama_dismiss_no_botao_de_teste(self):
        trecho = self.config[self.config.index('text=t("TESTAR FLASH")'):]
        trecho = trecho[:trecho.index('text=t("FECHAR")')]
        self.assertNotIn('dialog.dismiss()', trecho)
        self.assertIn('dialog.hide()', trecho)
        self.assertIn('dialog.show()', trecho)

    def test_volta_na_hora_quando_o_cartao_sai(self):
        # Relato de 09/12: fechar o cartao no X deixava as Configuracoes presas
        # ate o fim do relogio. Agora a saida do cartao devolve a tela na hora,
        # e o postDelayed fica so como rede de seguranca.
        trecho = self.config[self.config.index('text=t("TESTAR FLASH")'):]
        trecho = trecho[:trecho.index('text=t("FECHAR")')]
        self.assertIn('FlashEventos.registrarSaidaDaTela { principal.post { voltar() } }', trecho)
        self.assertIn('principal.postDelayed({ voltar()', trecho)

    def test_volta_uma_vez_so(self):
        trecho = self.config[self.config.index('text=t("TESTAR FLASH")'):]
        trecho = trecho[:trecho.index('text=t("FECHAR")')]
        self.assertIn('if (voltou) return', trecho)

    def test_volta_depois_do_tempo_do_cartao(self):
        trecho = self.config[self.config.index('text=t("TESTAR FLASH")'):]
        trecho = trecho[:trecho.index('text=t("FECHAR")')]
        self.assertIn('segundosGlobais(activity)', trecho)
        self.assertIn('postDelayed', trecho)


class MiniaturaNitidaTest(unittest.TestCase):
    """A previa do cartao aparecia embacada (print de 09/12, 11:34)."""

    def setUp(self):
        self.flash = (ROOT / 'app/src/main/java/com/wca/independente/flash/FlashEventos.kt').read_text(encoding='utf-8')
        self.gerador = (ROOT / 'app/src/main/java/com/wca/independente/receiver/MiniaturasReceiver.kt').read_text(encoding='utf-8')

    def test_miniatura_gerada_em_512(self):
        # Era 256 px e o cartao ampliava; agora gera 512 e o cartao mostra 160dp.
        self.assertIn('> 512 || bounds.outHeight/sample > 512', self.gerador)
        self.assertIn('512f / maxOf(bitmap.width, bitmap.height)', self.gerador)
        self.assertNotIn('> 256 ||', self.gerador)

    def test_qualidade_do_jpeg(self):
        self.assertIn('CompressFormat.JPEG,88', self.gerador)
        self.assertNotIn('CompressFormat.JPEG,75', self.gerador)

    def test_previa_maior_no_cartao(self):
        main = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('LinearLayout.LayoutParams(dp(160), dp(160))', main)
        self.assertNotIn('LinearLayout.LayoutParams(dp(96), dp(96))', main)


class FilaNaoTravaTest(unittest.TestCase):
    """Fechar o cartao sem passar por encerrarFlash nao pode prender a fila."""

    def test_fechar_flash_nao_mexe_no_ouvinte_das_configuracoes(self):
        # fecharFlash so' tira a view do cartao. Zerar o ouvinte aqui apagava a
        # volta da tela de Configuracoes sem nem avisa-la.
        main = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        trecho = main[main.index('private fun fecharFlash()'):]
        trecho = trecho[:trecho.index('private fun iniciarAviso()')]
        self.assertNotIn('registrarSaidaDaTela', trecho)

    def test_toda_saida_avisa_pelo_concluido(self):
        flash = (ROOT / 'app/src/main/java/com/wca/independente/flash/FlashEventos.kt').read_text(encoding='utf-8')
        trecho = flash[flash.index('fun concluido('):]
        trecho = trecho[:trecho.index('fun avisoGuardado(')]
        self.assertIn('avisarSaidaDaTela()', trecho)

    def test_configuracoes_usa_ouvinte_proprio(self):
        # registrarFechamento e' da tela principal: usar o mesmo tirava o
        # botao DESLIGAR do cartao de teste.
        flash = (ROOT / 'app/src/main/java/com/wca/independente/flash/FlashEventos.kt').read_text(encoding='utf-8')
        self.assertIn('fun registrarSaidaDaTela(', flash)
        self.assertIn('private fun avisarSaidaDaTela()', flash)
        config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.assertIn('FlashEventos.registrarSaidaDaTela {', config)
        self.assertNotIn('FlashEventos.registrarFechamento {', config)


class CaixasProporcionaisTest(unittest.TestCase):
    """Circulos iguais: miolo/anel proporcionais e mesmos 24dp em toda a tela."""

    def setUp(self):
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_miolo_proporcional(self):
        # Padrão da tela Configurações da API: anel de 22dp, folga de 5dp,
        # ponto de 12dp. Antes eram 24dp com 6dp de folga (e miolo de 7dp).
        trecho = self.config[self.config.index('fun redondo('):self.config.index('fun caixaRedonda(')]
        self.assertIn('val lado=dp(22)', trecho)
        self.assertIn('val recuo=dp(5)', trecho)
        self.assertNotIn('dp(7)', trecho)

    def test_marcado_nao_cresce(self):
        # Print de 08/12 (16:14:20): no aparelho o marcado tinha 58 px e o
        # vazio 40 px (22dp). O marcado era
        # LayerDrawable[anel, InsetDrawable(ponto, 5dp)]: o Inset somava o
        # recuo no tamanho intrinseco e o botao reservava 32dp para ele.
        #
        # Agora os dois estados sao o MESMO LayerDrawable de 22dp, com o ponto
        # recuado por setLayerInset; o InsetDrawable nao pode voltar.
        trecho = self.config[self.config.index('fun redondo('):self.config.index('fun caixaRedonda(')]
        self.assertNotIn('InsetDrawable(', trecho,
                         'InsetDrawable dentro do LayerDrawable cresce o desenho marcado')
        self.assertIn('setLayerInset(1,recuo,recuo,recuo,recuo)', trecho)
        self.assertIn('setLayerSize(0,lado,lado)', trecho)
        self.assertIn('setLayerSize(1,lado-2*recuo,lado-2*recuo)', trecho)
        self.assertIn('camadas.setBounds(0,0,lado,lado)', trecho)
        # O circulo e o ponto existem nos dois estados (sem "if(!marcado) return").
        self.assertNotIn('if(!marcado) return', trecho)

    def test_botoes_reservam_o_mesmo_espaco(self):
        # A caixa de marcar continua no desenho de 22dp; o idioma deixou de ser
        # uma lista de radios e virou campo de selecao (um desenho so').
        self.assertEqual(self.config.count("buttonDrawable=caixaRedonda()"), 1)
        self.assertEqual(self.config.count("buttonDrawable?.setBounds(0,0,dp(22),dp(22))"), 1)
        # 20/12: a medida e' relida a cada montagem (a janela reescala aberta).
        self.assertNotIn('val larguraCaixa', self.config, 'nada de medida cativa fora do dp() vivo')

    def test_caixa_no_padrao_do_painel_da_api(self):
        # O "box" da tela Configurações da API não tem altura mínima e usa
        # recuo de 6dp -- era isso que deixava a caixa alta e "esquisita".
        trecho = self.config[self.config.index('fun caixa(texto'):]
        trecho = trecho[:trecho.index('val dialog')]
        self.assertIn('Responsivo.tamanho(this, 13f)', trecho)
        self.assertIn('setPadding(dp(2),dp(6),dp(6),dp(6))', trecho)
        self.assertNotIn('minHeight=dp(40)', trecho)

    def test_amostra_de_cor_do_mesmo_tamanho(self):
        self.assertIn('dp(22),dp(22)', self.config)
        self.assertIn('minWidth=dp(22)', self.config)
        self.assertNotIn('dp(34)', self.config)

    def test_idiomas_com_a_mesma_largura(self):
        # Antes cada idioma ocupava a largura do proprio texto e a coluna balançava.
        self.assertIn('ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT', self.config)


class PaletaGlobalTest(unittest.TestCase):
    """Uma paleta (roda) para tudo: Configurações e tarefa FLASH dos dois editores."""

    def setUp(self):
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.tarefas = (ROOT / 'app/src/main/java/com/wca/independente/tarefas/TelaTarefas.kt').read_text(encoding='utf-8')
        self.avulso = (ROOT / 'app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt').read_text(encoding='utf-8')
        self.editor = (ROOT / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
        self.avulsas = (ROOT / 'app/src/main/assets/tarefas-avulsas.html').read_text(encoding='utf-8')

    def test_uma_funcao_de_paleta_reutilizada(self):
        self.assertIn('fun paleta(activity: Activity, rotulo: String, atual: String, aoEscolher: (String?) -> Unit)', self.config)
        # Uma roda so', dentro da paleta comum: as Configuracoes e os dois
        # editores chamam a mesma funcao.
        self.assertEqual(self.config.count('CirculoDeCores(activity)'), 1)

    def test_ponte_do_android_nos_dois_editores(self):
        for fonte in (self.tarefas, self.avulso):
            self.assertIn('fun escolherCor(chave: String, atual: String)', fonte)
            self.assertIn('escolherCorResposta', fonte)
            self.assertIn('ConfiguracoesApp.paleta', fonte)

    def test_paginas_abrem_a_roda_e_nao_tem_amostras(self):
        for html in (self.editor, self.avulsas):
            # o painel (render), nao a validacao: o primeiro FLASH do arquivo e' o validador
            trecho = html[html.index("// Flash de teste: um cartao na tela"):]
            trecho = trecho[:trecho.index("if(a.tipo==='MARCAR_LIDA'")]
            self.assertIn("ponte.escolherCor", trecho)
            self.assertNotIn('PALETA_FLASH.forEach', trecho)
            self.assertNotIn('Cor em código hexadecimal', trecho)
            self.assertIn("button(tr('USAR O TEMA')", trecho)

class TempoCompactoTest(unittest.TestCase):
    """O tempo do modo global e' uma caixinha "− 5s +", nao um EditText de tela cheia."""

    def setUp(self):
        self.config = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_sem_campo_de_texto_de_tela_cheia(self):
        self.assertNotIn('EditText(activity)', self.config)
        self.assertNotIn('hint=t("Segundos na tela', self.config)

    def test_caixinha_com_os_dois_botoes(self):
        trecho = self.config[self.config.index('val segundos = TextView(activity)'):]
        self.assertIn('botaoPasso("−", -1)', trecho)
        self.assertIn('botaoPasso("+", 1)', trecho)
        # 1 a 300 segundos, como antes.
        self.assertIn('coerceIn(1, 300)', trecho)

    def test_grava_a_cada_toque(self):
        trecho = self.config[self.config.index('fun mudarSegundos('):]
        trecho = trecho[:trecho.index('fun botaoPasso')]
        self.assertIn('FlashEventos.definirSegundosGlobais(activity, novo)', trecho)

    def test_segurar_acelera(self):
        trecho = self.config[self.config.index('fun botaoPasso('):]
        trecho = trecho[:trecho.index('val passo =')]
        self.assertIn('setOnLongClickListener', trecho)
        self.assertIn('postDelayed(repetidor, 350L)', trecho)
        self.assertIn('removeCallbacks(repetidor)', trecho)

    def test_aviso_nao_fala_em_wca_fechado(self):
        # Pedido de 09/12: a notificacao aparece com o WCA aberto ou fechado; o
        # "com o WCA fechado" no texto confundia.
        self.assertIn('caixa(t("Avisar pela notificação")', self.config)
        self.assertNotIn('Avisar pela notificação com o WCA fechado', self.config)
