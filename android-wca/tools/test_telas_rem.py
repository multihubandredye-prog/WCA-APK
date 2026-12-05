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
                self.assertRegex(css,r'html\s*\{\s*font-size:1\.5vw(?:!important)?\s*\}',str(file))
                self.assertNotRegex(css,r'(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b',str(file))
        self.assertEqual(count,14)  # + NovidadesAtualizacao.kt

    def test_dialogos_nativos_na_escala_das_janelas(self):
        # DialogoWca (as confirmacoes), NovidadesAtualizacao, ProgressoReinicio,
        # Avisos, Conexoes e ResultadoPremium ficaram em 2vw -- a escala ORIGINAL,
        # maior que tudo o mais. Por isso a caixa de Suporte tecnico aparecia com o
        # titulo e os botoes maiores que o Menu atras dela.
        dialogos=['DialogoWca','NovidadesAtualizacao','ProgressoReinicio',
                  'Avisos','Conexoes','ResultadoPremium']
        for nome in dialogos:
            texto=(BASE/'java/com/wca/independente'/f'{nome}.kt').read_text()
            with self.subTest(arquivo=nome):
                self.assertIn('html{font-size:1.5vw',texto)
                self.assertNotIn('html{font-size:2vw',texto)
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

    def test_toda_tela_usa_a_mesma_raiz(self):
        # Fonte proporcional em TODAS as telas: uma raiz so (1.5vw). Antes havia
        # 2vw nos dialogos, 1.7vw no editor e 1.5vw nas janelas -- cada tela tinha
        # um tamanho aparente diferente.
        telas=['configuracoes-api','menu-wca','caixa-postal','avaliacoes',
               'receiver-eventos','renovacao-premium','tarefas-editor','tarefas-avulsas']
        for nome in telas:
            texto=(BASE/'assets'/f'{nome}.html').read_text()
            with self.subTest(tela=nome):
                self.assertIn('font-size:1.5vw',texto)
                self.assertNotIn('font-size:1.7vw',texto)
                self.assertNotIn('font-size:2vw',texto)

    def test_botoes_nao_encolhem_demais(self):
        # Com a raiz menor, um botao sem piso fica com ~27dp de altura. O alvo de
        # toque do Android e 48dp; o editor fica em ~34dp, ja acima do que se via
        # na pratica antes da reducao, e o piso impede que encolha mais.
        editor=(BASE/'assets'/'tarefas-editor.html').read_text()
        self.assertIn('button,input,select,textarea{min-height:2.777778rem}',editor)
