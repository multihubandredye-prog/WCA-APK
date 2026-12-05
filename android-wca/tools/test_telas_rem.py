import pathlib
import re
import unittest
BASE=pathlib.Path(__file__).resolve().parents[1]/'app/src/main'

class TelasRemTest(unittest.TestCase):
    def test_todos_blocos_css_html_local(self):
        files=list((BASE/'assets').glob('*.html'))+list((BASE/'java/com/wca/independente').glob('*.kt'))
        count=0
        for file in files:
            for css in re.findall(r'<style>(.*?)</style>',file.read_text(),re.S|re.I):
                count+=1
                self.assertRegex(css,r'html\s*\{\s*font-size:(?:2|1\.7)vw(?:!important)?\s*\}',str(file))
                self.assertNotRegex(css,r'(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b',str(file))
        self.assertEqual(count,14)  # + NovidadesAtualizacao.kt
    def test_escala_referencia(self):
        # 2vw numa janela WebView de 360 CSS px equivale a 7,2 CSS px por rem.
        root=360*.02
        self.assertAlmostEqual(root*1.944444,14,places=4)
        self.assertAlmostEqual(root*2.5,18,places=4)
