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
                self.assertRegex(css,r'html\s*\{\s*font-size:clamp\(5\.2px,1\.5vw,6\.6px\)(?:!important)?\s*\}',str(file))
                # px continua proibido no CSS: as medidas seguem em rem para
                # acompanhar a tela. A unica excecao e o clamp() da raiz, onde o
                # px e o LIMITE (piso e teto) -- e o teto que impede o app de
                # dobrar de tamanho num tablet.
                sem_raiz=re.sub(r'clamp\(5\.2px,1\.5vw,6\.6px\)','',css)
                self.assertNotRegex(sem_raiz,r'(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b',str(file))
        self.assertEqual(count,17)  # + NovidadesAtualizacao.kt + ajuda-wca.html + status-conexao.html + janela do QR (Conexoes.kt)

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
                self.assertIn('html{font-size:clamp(5.2px,1.5vw,6.6px)',texto)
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
                self.assertIn('font-size:clamp(5.2px,1.5vw,6.6px)',texto)
                self.assertNotIn('font-size:1.7vw',texto)
                self.assertNotIn('font-size:2vw',texto)

    def test_raiz_tem_teto_para_tela_larga(self):
        # Sem teto, 1.5vw em 800dp = 12px por rem: num tablet o app inteiro dobra
        # de tamanho e o layout desenhado para telefone estoura. O clamp fixa:
        #   telefone pequeno (360dp) -> 5.4px  (igual a antes)
        #   telefone do usuario (412dp) -> 6.18px (igual a antes)
        #   tablet (800dp) -> 6.6px (deixa de crescer)
        def raiz(largura_dp):
            return min(max(5.2, 0.015 * largura_dp), 6.6)
        self.assertAlmostEqual(raiz(360), 5.4, places=2)
        self.assertAlmostEqual(raiz(412), 6.18, places=2)
        self.assertAlmostEqual(raiz(800), 6.6, places=2)
        self.assertAlmostEqual(raiz(2304), 6.6, places=2)
        for nome in ('tarefas-editor','menu-wca','configuracoes-api','tarefas-avulsas'):
            texto=(BASE/'assets'/f'{nome}.html').read_text()
            with self.subTest(tela=nome):
                self.assertIn('clamp(5.2px,1.5vw,6.6px)',texto)

    def test_botoes_nao_encolhem_demais(self):
        # Com a raiz menor, um botao sem piso fica com ~27dp de altura. O alvo de
        # toque do Android e 48dp; o editor fica em ~34dp, ja acima do que se via
        # na pratica antes da reducao, e o piso impede que encolha mais.
        #
        # textarea ficou FORA de proposito (print de 10/12, 13:43: "as caixas continuam
        # do mesmo tamanho"). Essa regra vinha depois de textarea{min-height:29.16667rem}
        # com a MESMA especificidade e por isso ganhava dela, amassando a caixa de volta
        # a ~34dp. O piso de 44dp protege alvo de toque; caixa de texto nao e' alvo de
        # toque, e superficie de escrita. A cascata inteira e' conferida em
        # test_variaveis_evento.CaixaDeTextoTest.
        editor=(BASE/'assets'/'tarefas-editor.html').read_text()
        self.assertIn('button,input,select{min-height:2.777778rem}',editor)
        self.assertNotIn('button,input,select,textarea{min-height:2.777778rem}',editor)
