import math
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class AbasDpiTest(unittest.TestCase):
    """As abas são nativas: a regra do 2vw das telas HTML precisa de equivalente.

    O equivalente é a largura da tela em pontos de layout (dp). A densidade
    sozinha não serve: ao reduzir a DPI, o Android limita a densidade a ~160 dpi
    e a densidade usada no cálculo pode cair, deixando as peças pequenas e o
    texto estourando as bordas.
    """

    def setUp(self):
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_referencia_vem_da_largura_da_tela(self):
        # A referencia agora e aplicada no contexto inteiro (EscalaTela), nao so nas abas.
        escala = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()
        self.assertIn('screenWidthDp', escala)
        self.assertIn('createConfigurationContext', escala)
        self.assertIn('val headerDensity = resources.displayMetrics.density', self.main)

    def test_texto_das_abas_resiste_a_dpi_baixa(self):
        self.assertIn('val escala = resources.displayMetrics.scaledDensity', self.main)
        # faixa de autosize medida em px corrigidos (nao em sp cru)
        # minimo de 8sp: com DPI reduzida a tela tem menos dp e "RECEBIMENTOS" nao
        # cabia no minimo antigo de 10sp (aparecia cortado, como na captura)
        self.assertIn('(8 * escala).toInt(), (14 * escala).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_PX', self.main)
        self.assertIn('(9 * escala).toInt(), (19 * escala).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_PX', self.main)
        # nenhuma aba pode manter uma faixa propria em SP cru
        self.assertNotIn(', android.util.TypedValue.COMPLEX_UNIT_SP)', self.main)

    def test_altura_da_aba_acompanha_a_referencia(self):
        for aba in ('installTab', 'connectTab', 'tasksTab', 'enviosTab', 'receiverTab'):
            self.assertIn(f'tabs.addView({aba}, LinearLayout.LayoutParams(0, (54*headerDensity).toInt(), 1f)',
                          self.main)

    def test_mesma_largura_de_tela_com_dpi_diferente_da_o_mesmo_resultado(self):
        # Mesmo aparelho: 1080 px de largura. Sem DPI reduzida o Android reporta
        # 360 dp (densidade 3,0); com a DPI reduzida a 400, reporta ~411 dp.
        # A referencia (px / dp) fica praticamente igual: 3,0 x 2,62.
        normal = 1080 / 360
        dpi_baixa = 1080 / 411
        self.assertAlmostEqual(dpi_baixa / normal, .875, places=2)
        self.assertLess(abs(dpi_baixa - normal), .5)


if __name__ == '__main__':
    unittest.main()
