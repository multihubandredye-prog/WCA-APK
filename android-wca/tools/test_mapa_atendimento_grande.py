"""Mapa do atendimento (VER MAPA) na regua das janelas grandes.

Print de 09/12, 16:53 — a janela do mapa aparecia com ~31% da altura da tela e
72% da largura, e o pedido foi: "pode ficar extremamente maior, uns 80% da altura
da tela do aparelho, está muito pequena".

A causa não era o teto: `.map-card` tinha `max-height:85vh`, que só limita. Com
um bloco só, a caixa encolhia até o tamanho do conteúdo. Por isso a trava abaixo
exige `height` (não `max-height`) e exige que a lista seja o pedaço elástico
(`flex:1`), senão o botão FECHAR sobe junto com o conteúdo e a janela continua
pequena por dentro.

Medidas do print do aparelho (1080x2400, density 1,857): 92% de 2400 = 2208 px e
96% de 1080 = 1037 px — os mesmos números já aprovados para Caixa postal,
Configurações da API e Avaliações.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
PAGES = ['tarefas-editor.html', 'tarefas-avulsas.html']


def regra(css_alvo, texto):
    m = re.search(r'\.' + css_alvo + r'\{[^}]*\}', texto)
    return m.group(0) if m else ''


class MapaGrandeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.paginas = {nome: (ASSETS / nome).read_text(encoding='utf-8') for nome in PAGES}

    def test_altura_fixa_na_regua_das_janelas_grandes(self):
        for nome, texto in self.paginas.items():
            card = regra('map-card', texto)
            self.assertIn('height:92vh', card, f'{nome}: sem altura fixa, a caixa encolhe de novo')
            self.assertIn('width:min(96vw,96rem)', card, f'{nome}: largura fora da regua de 96%')
            self.assertNotIn('max-height:85vh', card, f'{nome}: o teto antigo continua no arquivo')
            self.assertNotIn('min(100%,55rem)', card, f'{nome}: teto de largura antigo')

    def test_a_lista_e_quem_cresce_e_rola(self):
        for nome, texto in self.paginas.items():
            lista = regra('map-list', texto)
            self.assertIn('flex:1', lista, f'{nome}: sem flex:1 o FECHAR sobe com o conteudo')
            self.assertIn('min-height:0', lista, f'{nome}: sem min-height:0 a lista estoura a janela')
            self.assertIn('overflow-y:auto', lista, f'{nome}: lista grande precisa rolar por dentro')

    def test_a_fundo_nao_empurra_a_janela(self):
        for nome, texto in self.paginas.items():
            overlay = regra('map-overlay', texto)
            self.assertIn('inset:0', overlay, f'{nome}: o fundo precisa cobrir a tela toda')
            self.assertIn('padding:0', overlay, f'{nome}: padding no overlay rouba altura da janela')

    def test_sem_px_e_com_a_mesma_escala_de_fonte(self):
        for nome, texto in self.paginas.items():
            css = ''.join(re.findall(r'<style>(.*?)</style>', texto, re.S | re.I))
            bloco = css[css.index('.map-overlay{'):css.index('.image-view-button')]
            # px so e' permitido no clamp() da fonte raiz (piso e teto), igual ao
            # test_telas_rem.py. Aqui a fatia do mapa nem chega na raiz.
            self.assertNotRegex(bloco, r'(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b',
                                f'{nome}: medida em px nao acompanha a tela')
            self.assertIn('html{font-size:clamp(5.2px,1.5vw,6.6px)', css,
                          f'{nome}: a escala da fonte mudou')

    def test_aba_envios_nao_foi_esquecida(self):
        # tarefas-avulsas.html e' GERADO a partir do editor; se alguem mexeu so' no
        # editor, o CI ("Telas geradas em dia") pega — e este teste pega aqui.
        editor = regra('map-card', self.paginas['tarefas-editor.html'])
        avulso = regra('map-card', self.paginas['tarefas-avulsas.html'])
        self.assertEqual(editor, avulso)


if __name__ == '__main__':
    unittest.main()
