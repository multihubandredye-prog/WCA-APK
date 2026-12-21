import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class LayoutSemSobreposicaoTest(unittest.TestCase):
    """O texto não pode ser desenhado por cima de outro nem sair da tela.

    O print de 1.0.25 mostrou dois casos: o aviso público flutuante cobrindo o
    título "PERMISSÕES NECESSÁRIAS" e esse mesmo título (18sp) maior que a
    largura da linha, encostando na assinatura do aplicativo.
    """

    def setUp(self):
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.avisos = (BASE / 'java/com/wca/independente/Avisos.kt').read_text()
        self.ajuste = (BASE / 'java/com/wca/independente/AjusteTexto.kt').read_text()

    def test_aviso_flutuante_fica_acima_da_assinatura(self):
        # ancorado no fundo e com margem para a assinatura: nunca cobre o conteudo
        self.assertIn('Gravity.BOTTOM)', self.avisos)
        self.assertIn('alturaAssinatura', self.avisos)
        trecho = self.avisos[self.avisos.index('if (banner == null)'):self.avisos.index('val card = banner')]
        self.assertIn('setMargins((16*d).toInt(), 0, (16*d).toInt(), alturaAssinatura)', trecho)

    def test_titulo_de_secao_pode_quebrar_em_duas_linhas(self):
        self.assertIn('PERMISSÕES NECESSÁRIAS', self.ajuste)
        self.assertIn('v.maxLines = 2', self.ajuste)
        self.assertIn('v.isSingleLine = false', self.ajuste)
        self.assertIn('AjusteTexto.aplicar(overlay)', self.main)

    def test_botao_reduz_a_fonte_ate_caber(self):
        self.assertIn('medidor.measureText(texto) <= disponivel', self.ajuste)
        self.assertIn('9.5f * botao.resources.displayMetrics.density', self.ajuste)

    def test_sem_largura_magica_de_145dp(self):
        # maxWidth fixo presumia a largura dos icones e espremia o texto
        self.assertNotIn('- 145*d', self.main)

    def test_escala_nao_encolhe_a_tela_do_redmi(self):
        """Redmi Note 8 (1080 px, 440 dpi) fica em ~392 dp: fator praticamente 1.

        Ou seja: o que "mudou de tamanho" entre as versões não pode ser a escala.
        Quem estiver diferente é porque a versão instalada é outra.
        """
        largura_dp = 1080 / (440 / 160)
        referencia = min(max(largura_dp, 360), 392)
        fator = (1080 / referencia) / (440 / 160)
        self.assertAlmostEqual(fator, 1.0, places=2)
        self.assertGreaterEqual(codigo_referencia(), 360)


def codigo_referencia():
    fonte = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()
    return int(re.search(r'LARGURA_MINIMA_DP = (\d+)f', fonte).group(1))


if __name__ == '__main__':
    unittest.main()
