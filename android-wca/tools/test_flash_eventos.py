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
        self.assertIn('ALTURA_MINIMA = .25f', self.flash)
        self.assertIn('ALTURA_MAXIMA = .95f', self.flash)
        self.assertIn('coerceIn(ALTURA_MINIMA, ALTURA_MAXIMA)', self.flash)

    def test_tela_usa_o_tamanho_salvo(self):
        trecho = self.tela[self.tela.index('private fun exibirFlash('):self.tela.index('private fun encerrarFlash')]
        self.assertIn('FlashEventos.altura(this)', trecho)
        self.assertNotIn('heightPixels * .8f', trecho)

    def test_alca_segura_e_arrasta(self):
        trecho = self.tela[self.tela.index('private fun exibirFlash('):self.tela.index('private fun encerrarFlash')]
        self.assertIn('ACTION_MOVE', trecho)
        self.assertIn('aplicarAlturaFlash', trecho)
        self.assertIn('definirAltura', trecho)
        # Arrastar não pode fechar o cartão no meio do gesto.
        self.assertIn('setOnTouchListener', trecho)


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
