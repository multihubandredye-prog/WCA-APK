import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class ModoTesteLaranjaTest(unittest.TestCase):
    """O modo teste precisa se distinguir visualmente do Premium."""

    def setUp(self):
        self.premium = (BASE / 'java/com/wca/independente/Premium.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_cores_definidas(self):
        self.assertIn('val verde = 0xffb5fb2a', self.premium)
        self.assertIn('val laranja = 0xffffa726', self.premium)

    def test_teste_usa_laranja(self):
        corpo = self.premium[self.premium.index('val emTeste'):]
        corpo = corpo[:corpo.index('diasValidade.setTextColor')]
        self.assertIn('emTeste -> laranja', corpo)
        self.assertIn('else -> verde', corpo)

    def test_texto_do_teste_continua_explicito(self):
        self.assertIn('MODO TESTE', self.premium)

    def test_campo_do_numero_espera_a_conexao(self):
        corpo = self.main[self.main.index('val preparando'):]
        corpo = corpo[:corpo.index('primeiroNumero.isEnabled')]
        self.assertIn('conexao em andamento', corpo.lower().replace('conexão em andamento','conexao em andamento'))
        # o campo so aparece depois de preparar
        self.assertIn('primeiraListaVazia && !preparando', corpo)


if __name__ == '__main__':
    unittest.main()
