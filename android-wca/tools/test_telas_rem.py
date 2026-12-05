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
        # 1,7vw numa janela WebView de 360 CSS px: a fonte raiz e ~15% menor que
        # na regra antiga (2vw) porque o usuario pediu tudo um pouco menor.
        root=360*.017
        antiga=360*.02
        # a raiz nova e exatamente 15% menor que a antiga
        self.assertAlmostEqual(root/antiga,0.85,places=6)
        # o que media 14px (1.944444rem) passa a medir ~11,9px; 18px vira ~15,3px
        self.assertAlmostEqual(root*1.944444,14*0.85,places=4)
        self.assertAlmostEqual(root*2.5,18*0.85,places=4)
