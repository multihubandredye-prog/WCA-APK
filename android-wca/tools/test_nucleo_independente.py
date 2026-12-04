from pathlib import Path
import unittest
BASE=Path(__file__).resolve().parents[1]/'app/src/main'
class NucleoIndependenteTest(unittest.TestCase):
    def test_nucleo_separado_e_verificado(self):
        p=(BASE/'java/com/wca/independente/Preparacao.kt').read_text()
        api=(BASE/'java/com/wca/independente/ApiLocal.kt').read_text()
        self.assertFalse((BASE/'assets/core/whatsapp-wca-independente.bin').exists())
        self.assertIn('whatsapp-wca-independente-arm64.bin',p)
        self.assertIn('f04ac375c5f411dbddf9462aa683018874ecd83cc36bd59ac6d64930521804cf',p)
        self.assertIn('binarioIndependenteValido(preparedBin)',p)
        self.assertIn('binarioIndependenteValido(installed)',p)
        self.assertIn('android.util.AtomicFile(installed)',p)
        self.assertIn('Preparacao.nucleoIndependente(context, binDir, report)',api)
        self.assertNotIn('context.assets.open("core/',api)
