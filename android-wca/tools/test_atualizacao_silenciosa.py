import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class AtualizacaoSilenciosaTest(unittest.TestCase):
    """A validade precisa se atualizar sem o usuario tocar em verificar."""

    def setUp(self):
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.online = (BASE / 'java/com/wca/independente/PremiumOnline.kt').read_text()

    def test_consulta_ao_abrir_o_aplicativo(self):
        trecho = self.main[self.main.index('onCreate('):]
        trecho = trecho[:trecho.index('setContentView') if 'setContentView' in trecho else 4000]
        self.assertIn('atualizarSilencioso', trecho)

    def test_consulta_periodica_com_a_tela_aberta(self):
        self.assertIn('CICLOS_POR_CONSULTA_PREMIUM', self.main)
        self.assertIn('ciclosPremium', self.main)

    def test_nao_exige_numero_conectado(self):
        corpo = self.online[self.online.index('fun atualizarSilencioso'):]
        corpo = corpo[:corpo.index('@Synchronized fun verificar')]
        # sem "require": nao pode lancar excecao quando ainda nao ha numero
        self.assertNotIn('require(', corpo)
        self.assertIn('return null', corpo)

    def test_nao_rebaixa_por_resposta_incoerente(self):
        corpo = self.online[self.online.index('fun atualizarSilencioso'):]
        corpo = corpo[:corpo.index('@Synchronized fun verificar')]
        self.assertIn('if (status == "premium" && expiration.isBefore', corpo)
        self.assertIn('if (status == "expired" && !expiration.isBefore', corpo)

    def test_nao_roda_na_thread_da_interface(self):
        # as chamadas estao dentro de worker.execute
        for ocorrencia in range(self.main.count('atualizarSilencioso')):
            i = self.main.index('atualizarSilencioso', ocorrencia * 1) if ocorrencia == 0 else -1
        i = self.main.index('PremiumOnline.atualizarSilencioso(applicationContext)')
        antes = self.main[max(0, i-300):i]
        self.assertIn('worker.execute', antes)


if __name__ == '__main__':
    unittest.main()
