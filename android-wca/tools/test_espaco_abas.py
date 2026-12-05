import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class EspacoAbasTest(unittest.TestCase):
    """O conteudo de cada aba precisa de respiro em relacao a fileira de abas."""

    def test_abas_tem_margem_inferior(self):
        s = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        trecho = s[s.index('card.addView(tabs'):]
        trecho = trecho[:trecho.index('})') + 2]
        self.assertIn('topMargin', trecho)
        self.assertIn('bottomMargin', trecho)
        # precisa ser um valor real, nao zero
        self.assertNotIn('bottomMargin = 0', trecho)

    def test_cartao_de_instalacao_tem_espaco_abaixo(self):
        s = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        trecho = s[s.index('cartaoProgresso = CartaoProgresso(this)'):]
        trecho = trecho[:trecho.index('})\n') + 3]
        self.assertIn('bottomMargin', trecho)


if __name__ == '__main__':
    unittest.main()
