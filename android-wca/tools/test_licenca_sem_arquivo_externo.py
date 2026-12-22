import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class LicencaSemArquivoExternoTest(unittest.TestCase):
    """A licenca nunca pode depender de arquivo fora do aplicativo."""

    def setUp(self):
        self.licenca = (BASE / 'java/com/wca/independente/LicencaLocal.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_nao_le_o_arquivo_da_central(self):
        self.assertNotIn('system_cache', self.licenca)
        self.assertNotIn('mode-system', self.licenca)
        self.assertNotIn('/storage/emulated', self.licenca)

    def test_usa_apenas_o_estado_do_proprio_aplicativo(self):
        corpo = self.licenca[self.licenca.index('fun current('):]
        self.assertIn('filesDir', self.licenca)
        self.assertIn('stored != null', corpo)

    def test_aviso_de_arquivos_nao_menciona_licenca_como_dependencia(self):
        trecho = self.main[self.main.index('if (storageMissing) shortcut'):]
        trecho = trecho[:900]
        self.assertIn('caixa postal', trecho)
        self.assertIn('A licença não depende', trecho)

    def test_permissoes_de_armazenamento_continuam_para_a_caixa_postal(self):
        # CaixaPostal ainda precisa ler o audio escolhido pelo usuario
        caixa = (BASE / 'java/com/wca/independente/CaixaPostal.kt').read_text()
        self.assertIn('/storage/emulated', caixa)


if __name__ == '__main__':
    unittest.main()
