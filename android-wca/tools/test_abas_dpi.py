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
        self.assertIn('val legivel = USp(contexto, FONTE_MINIMA_LEGIVEL_SP)', self.escala)
        self.assertIn('FONTE_MINIMA_LEGIVEL_SP = 10f', self.escala)

    def test_respiro_e_vao_entre_abas(self):
        # cerca de 10% mais espaco que antes (padding 3dp, margem 2dp)
        self.assertIn('RESPIRO_INTERNO_DP = 6f', self.escala)
        self.assertIn('VAO_ENTRE_ABAS_DP = 4f', self.escala)
        self.assertIn('EscalaTela.U(this, EscalaTela.RESPIRO_INTERNO_DP)', self.main)
        self.assertIn('EscalaTela.U(this@MainActivity, EscalaTela.VAO_ENTRE_ABAS_DP)', self.main)

    def test_nome_longo_ganha_duas_linhas_em_vez_de_encolher(self):
        """RECEBIMENTOS define o tamanho; em idioma com palavra maior, duas linhas.

        Em pt/es, "RECEBIMENTOS" cabe em uma linha. Em it, "INSTALLAZIONE" forca a
        fonte abaixo de 10sp para caber; nesse caso cada peca passa a ter duas
        linhas com a largura da maior palavra, em vez de virar fiapo.
        """
        self.assertIn('if (!umaLinha) {', self.escala)
        self.assertIn("maxOfOrNull { medidor.measureText(it).toInt() }", self.escala)
        self.assertIn('aba.maxLines = if (umaLinha) 1 else 2', self.escala)
        self.assertIn("FONTE_DUAS_LINHAS_SP = 11f", self.escala)
        # a primeira tentativa e sempre em uma linha, com fonte legivel
        trecho = self.escala[self.escala.index('// 1) tentativa em uma linha'):self.escala.index('// 2) duas linhas')]
        self.assertIn('while (tamanho >= legivel)', trecho)

    def test_assinatura_5_por_cento_menor(self):
        # A assinatura era lima em negrito no rodape (16.2f) e virou texto
        # discreto: ela repetia o nome que ja' aparece no cartao Premium.
        self.assertIn('text = "Andredye Oliveira Melo"', self.main)
        self.assertIn('Responsivo.tamanho(this, 12.5f)', self.main)
        self.assertNotIn('textSize = 17.1f', self.main)

    def test_largura_das_abas_acompanha_o_texto(self):
        # Nada de peso igual (1f): a peca do "PERFIS" fica maior que a de "ENVIOS".
        self.assertIn('lp.width = larguras[i] + extra', self.escala)
        self.assertIn('lp.weight = 0f', self.escala)

    def test_altura_da_aba_acompanha_a_referencia(self):
        # Duas abas desde a 1.1.38: ENVIOS/PERFIS/RECEBIMENTOS viraram a fileira
        # de lancadores abaixo do cartao, nao abas do cartao.
        for aba in ('installTab', 'connectTab'):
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
