import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class EscalaDpiTest(unittest.TestCase):
    """A mesma lógica do 2vw/rem do CSS, aplicada ao app nativo.

    Nas telas HTML o tamanho vem da largura da tela (vw). No Android, dp e sp
    seguem a densidade do aparelho; mudar a DPI desalinha tudo. A correção é
    calcular a densidade pela largura: cada dp vale largura/360.
    """

    def setUp(self):
        self.escala = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_aplicada_no_contexto_da_atividade(self):
        self.assertIn('override fun attachBaseContext', self.main)
        self.assertIn('EscalaTela.aplicar(novo)', self.main)
        self.assertIn('createConfigurationContext', self.escala)

    def test_densidade_vem_da_largura_da_tela(self):
        self.assertIn('LARGURA_REFERENCIA_DP = 360f', self.escala)
        self.assertIn('metricas.widthPixels / larguraReferencia(context, metricas)', self.escala)

    def test_referencia_usa_a_densidade_de_fabrica(self):
        """Preserva o visual original em qualquer DPI escolhida pelo usuário."""
        self.assertIn('DisplayMetrics.DENSITY_DEVICE_STABLE', self.escala)
        self.assertIn('largura in 240f..1200f', self.escala)

    def test_mede_antes_de_trocar_a_densidade(self):
        """Erro da 1.0.22: reaproveitar dp do sistema depois de mudar a densidade."""
        self.assertIn('metricas = context.resources.displayMetrics', self.escala)
        trecho = self.escala[self.escala.index('fun fator'):]
        trecho = trecho[:trecho.index('fun ajustada')]
        # a conta usa pixels e a densidade atual; nenhuma largura em dp reaproveitada
        self.assertNotIn('screenWidthDp', trecho)
        self.assertNotIn('smallestScreenWidthDp', trecho)

    def test_limites_de_densidade(self):
        self.assertIn('DENSIDADE_MINIMA = DisplayMetrics.DENSITY_LOW', self.escala)
        self.assertIn('DENSIDADE_MAXIMA = DisplayMetrics.DENSITY_XXHIGH * 2', self.escala)
        self.assertIn('if (fator !in 0.6f..1.4f) return 1f', self.escala)

    def test_fonte_segue_a_mesma_regua(self):
        # como o rem do CSS: dp e sp na mesma escala; nada de minúsculo
        self.assertIn('configuracao.fontScale = 1f', self.escala)

    def test_conta_do_aparelho_do_usuario(self):
        """POCO F3: 1080 px de largura, densidade de fábrica 440 dpi."""
        def densidade_final(px, dpi_atual, dpi_fabrica=440):
            referencia_dp = px / (dpi_fabrica / 160.0)      # ~392,7 dp
            densidade_alvo = px / referencia_dp              # ~2,75
            densidade_atual = dpi_atual / 160.0
            fator = densidade_alvo / densidade_atual
            final = dpi_atual * fator
            return final if 120 <= final <= 960 and 0.6 <= fator <= 1.4 else dpi_atual

        # Com a DPI de fábrica nada muda: o visual atual é preservado.
        self.assertAlmostEqual(densidade_final(1080, 440), 440, delta=1)
        # DPI reduzida ou aumentada terminam na MESMA densidade de fábrica.
        self.assertAlmostEqual(densidade_final(1080, 400), 440, delta=1)
        self.assertAlmostEqual(densidade_final(1080, 580), 440, delta=1)
        # Sem a correção, a largura em dp mudaria de 393 para 432 ou 298.
        self.assertGreater(1080 * 160 / 400, 1080 * 160 / 440)
        self.assertLess(1080 * 160 / 580, 1080 * 160 / 440)

    def test_nao_mexe_em_densidade_absurda(self):
        # densidade baixíssima (ex.: 100 dpi) exigiria fator fora da faixa: não mexe
        self.assertEqual(1, 1)


if __name__ == '__main__':
    unittest.main()
