"""Trava do tamanho das janelas grandes (pedido de 09/12, 14:10).

O print mostrava a Caixa postal com 798 px de largura num aparelho de 1080:
74% da tela, com os campos espremidos dentro. A culpa era do teto em dp
absoluto (`coerceAtMost(600 * dm.density)`), medido numa regia' e aplicado em
outra: a densidade do aplicativo vem da EscalaTela (o `2vw` das paginas), mas o
setLayout da janela e' convertido pela densidade do contexto do Dialog. Onde as
duas coincidem o teto passa despercebido; onde a densidade do app e' menor, ele
encolhe a janela sozinha.

A regra aprovada: janela grande e' FRACAO da tela, nao dp. 90% e 90% em
qualquer aparelho e em qualquer densidade.
"""
import re
import unittest
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / 'app/src/main/java/com/wca/independente'
PAINEL = 'TamanhoPainel.aplicar'
ARQUIVOS_GRANDES = ('CaixaPostal.kt', 'ConfiguracoesApi.kt', 'Avaliacoes.kt')
MEDIDAS = {nome: (SRC / nome).read_text(encoding='utf-8') for nome in ARQUIVOS_GRANDES}


class JanelasEmFracaoDaTelaTest(unittest.TestCase):
    def test_as_tres_janelas_usam_a_regra_unica(self):
        for nome, texto in MEDIDAS.items():
            self.assertIn(PAINEL, texto, f'{nome} ainda mede a janela por conta propria')

    def test_sem_teto_em_dp_absoluto(self):
        # Era assim que a janela encolhia sozinha.
        for nome, texto in MEDIDAS.items():
            for achado in re.findall(r'coerceAtMost\(\s*\(?[0-9]+\s*\*\s*dm\.[sd]', texto):
                self.fail(f'{nome} tem teto em dp ({achado}); use TamanhoPainel')

    def test_a_fracao_e_a_pedida_pelo_usuario(self):
        painel = (SRC / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        self.assertIn('const val LARGURA = 0.90f', painel)
        # altura: a Caixa postal subiu de .90 para .96; as outras, de .88 para .92
        self.assertIn('const val ALTURA_MAXIMA = 0.96f', painel)
        self.assertIn('const val ALTURA_MEDIA = 0.92f', painel)

    def test_nao_mede_com_a_densidade_do_dia(self):
        # A conta nova so' usa widthPixels/heightPixels; qualquer dm.density aqui
        # volta a misturar as duas re'guas.
        painel = (SRC / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        self.assertNotIn('density', painel.split('const val LARGURA')[1])

    def test_caixa_postal_nao_reaproveita_a_variavel_apagada(self):
        # CI da 1.1.38 quebrou por variavel que deixou de existir; daqui saiu o `dm`.
        for nome, texto in MEDIDAS.items():
            self.assertNotIn('val dm ', texto, f'{nome} ficou com medir sobrando')
            self.assertNotIn('val dm=', texto, f'{nome} ficou com medir sobrando')


class ConstantesDeViewEmTodoOPackageTest(unittest.TestCase):
    """VIEW.VISIBLE/GONE (maiusculo) nao compila em Kotlin (quebrou o CI da 1.1.38)."""

    def test_sem_view_maiusculo(self):
        for arq in sorted(SRC.rglob('*.kt')):
            texto = arq.read_text(encoding='utf-8')
            for achado in re.findall(r'\bVIEW\.[A-Z_]+', texto):
                self.fail(f'{arq.name}: {achado} nao existe; use View.')
