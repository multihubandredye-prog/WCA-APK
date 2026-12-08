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
        self.assertIn('json = runCatching { registro.toString(2) }', self.flash)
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

    def test_paleta_com_amostras(self):
        self.assertIn('PALETA_FLASH', self.html)
        self.assertIn('paleta-cor', self.html)
        self.assertIn('Cor em código hexadecimal', self.html)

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
        self.assertIn("tipo==='FLASH')delete tarefa.tarefaTexto", html)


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
