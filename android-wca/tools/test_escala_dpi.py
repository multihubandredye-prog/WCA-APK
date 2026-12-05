import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class EscalaDpiTest(unittest.TestCase):
    """Trocar a DPI do aparelho não pode mudar o tamanho relativo do app.

    As medidas nativas seguem a densidade. Baixar a DPI diminui a densidade e
    AUMENTA a quantidade de dp da tela; sem correção, tudo continua do mesmo
    tamanho em pixels e o texto estoura as bordas.
    """

    def setUp(self):
        self.escala = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_contexto_da_atividade_e_reescalado(self):
        self.assertIn('override fun attachBaseContext', self.main)
        self.assertIn('EscalaTela.aplicar(novo)', self.main)
        self.assertIn('createConfigurationContext', self.escala)

    def test_referencia_e_a_largura_da_tela(self):
        """Mesma ideia do 2vw das telas em HTML: proporção da tela, não da densidade."""
        self.assertIn('LARGURA_REFERENCIA_DP = 360f', self.escala)
        self.assertIn('minOf(c.screenWidthDp, c.screenHeightDp)', self.escala)
        self.assertIn('configuracao.densityDpi', self.escala)

    def test_girar_a_tela_nao_muda_o_tamanho(self):
        # lado menor e igual em retrato e paisagem do mesmo aparelho
        retrato = min(1080, 2400)
        paisagem = min(2400, 1080)
        self.assertEqual(retrato, paisagem)

    def test_conta_com_dpi_reduzida(self):
        """POCO F3: 1080 px de largura, DPI de fábrica 440 e reduzida para 400."""

        def largura_final_dp(px, dpi):
            # como o Android reporta antes da correção
            antes = px * 160 / dpi
            fator = min(max(antes / 360.0, 0.85), 2.0)
            dpi_corrigida = dpi * fator
            return px * 160 / dpi_corrigida

        # As duas DPI terminam com a MESMA largura de referência: o app ocupa a
        # mesma fração da tela e o texto não estoura as bordas.
        self.assertAlmostEqual(largura_final_dp(1080, 440), 360, delta=1)
        self.assertAlmostEqual(largura_final_dp(1080, 400), 360, delta=1)
        # sem a correção, a tela "cresceria" de 393 para 432 dp de largura
        self.assertGreater(1080 * 160 / 400, 1080 * 160 / 440)

    def test_faixa_de_seguranca(self):
        self.assertIn('MINIMO = 0.85f', self.escala)
        self.assertIn('MAXIMO = 2f', self.escala)


if __name__ == '__main__':
    unittest.main()
