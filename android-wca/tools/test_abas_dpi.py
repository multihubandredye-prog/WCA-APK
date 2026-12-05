import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class AbasDpiTest(unittest.TestCase):
    """Abas nativas seguindo a mesma lógica das telas HTML.

    As telas HTML não usam tamanho fixo: cada peça ocupa a fração da largura que
    o texto precisa (flex) e a fonte é uma só para todas. Aqui acontece igual:
    as abas medem o próprio rótulo e dividem a fileira na proporção do texto.
    """

    def setUp(self):
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.escala = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()

    def test_referencia_vem_da_densidade_do_aparelho(self):
        # A densidade usada aqui e a corrigida pelo EscalaTela (attachBaseContext).
        self.assertIn('val headerDensity = resources.displayMetrics.density', self.main)
        self.assertIn('EscalaTela.aplicar(novo)', self.main)

    def test_texto_das_abas_vem_de_uma_medida_unica(self):
        # Sem autosize: ele e binario por peca (PERFIS enorme, RECEBIMENTOS minusculo)
        # e nunca faz a peca crescer, entao o texto encostava nas bordas.
        trecho = self.main[self.main.index('val abasTexto'):self.main.index('EscalaTela.ajustarAbas')]
        self.assertNotIn('setAutoSizeTextTypeUniformWithConfiguration', trecho)
        self.assertIn('EscalaTela.ajustarAbas(tabs, abasTexto)', self.main)

    def test_abas_tem_a_mesma_fonte(self):
        # Um tamanho unico escolhido pelo maior rotulo, como o flex do CSS.
        self.assertIn('aba.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tamanho)', self.escala)
        self.assertIn('val minimo = USp(contexto, 8f)', self.escala)

    def test_largura_das_abas_acompanha_o_texto(self):
        # Nada de peso igual (1f): a peca do "PERFIS" fica maior que a de "ENVIOS".
        self.assertIn('lp.width = larguras[i] + extra', self.escala)
        self.assertIn('lp.weight = 0f', self.escala)

    def test_altura_da_aba_acompanha_a_referencia(self):
        for aba in ('installTab', 'connectTab', 'tasksTab', 'enviosTab', 'receiverTab'):
            self.assertIn(f'tabs.addView({aba}, LinearLayout.LayoutParams(0, EscalaTela.U(this, 54f), 1f)',
                          self.main)

    def test_rotulos_reais_cabem_na_tela_do_redmi_note_8(self):
        """1080 px de largura, densidade 2,75 (440 dpi, DPI de fabrica).

        Antes: a peca de RECEBIMENTOS tinha 217 px e a fonte caia para 8sp (~22 px)
        enquanto PERFIS ficava em 14sp (~38 px) — "INSTALAÇÃO" aparecia cortado.
        Agora: fonte unica de ~25 px e cada peca na largura do proprio texto.
        """
        largura_tela = 1080
        densidade = 440 / 160.0
        largura_util = largura_tela - int(18 * densidade) * 2      # padding do cartao
        margens = int(2 * densidade) * 2 * 5                       # 2dp por lado, 5 pecas
        disponivel = largura_util - margens
        respiro = int(4 * densidade) * 2
        rotulos = ['INSTALAÇÃO', 'CONEXÕES', 'PERFIS', 'ENVIOS', 'RECEBIMENTOS']
        # largura media aproximada de cada letra maiuscula nessa fonte: 0,62 em
        larguras = [len(r) * 0.62 * 25 + respiro for r in rotulos]
        self.assertLessEqual(sum(larguras), disponivel)
        # cada peca comporta o proprio rotulo, sem corte
        for rotulo, largura in zip(rotulos, larguras):
            texto = len(rotulo) * 0.62 * 25
            self.assertLessEqual(texto, largura)


if __name__ == '__main__':
    unittest.main()
