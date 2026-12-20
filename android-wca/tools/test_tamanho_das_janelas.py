"""Trava do tamanho das janelas grandes (pedidos de 09/12, 14:10 → 15:00).

14:10 — "essa tela poderia ser mais larga, uns 90% da tela; está muito
espremida". A 1.1.42 mudou a JANELA (Kotlin). 14:35 — "por algum motivo não
deixou a tela mais larga": o print novo mede a caixa visível em x 140..939,
800 px, IGUAL ao print anterior, enquanto a janela de Configurações da API atrás
delas passou de 1037 px (96%) para 966 px (89%) — a janela mexeu, a moldura não,
porque a moldura tinha um teto de largura dentro do próprio CSS.

De onde vinha o 800 (a régua bate casa a casa):
  - `html{font-size:clamp(5.2px,1.5vw,6.6px)}`;
  - janela de 972 px com density ~1,857 → 523 px CSS → 1,5vw = 7,85 px CSS, mas
    o TETO do clamp trava em 6,6 px;
  - `.frame{max-width:65.277778rem}` = 65,277778 × 6,6 = 430,8 px CSS
    = 430,8 × 1,857 = 800 px na tela. Era isso que segurava a caixa em 74%.

15:00 — o usuário mandou Configurações da API inteira e pediu a Caixa postal
"exatamente como o tamanho dessa". As três janelas grandes passaram a dividir a
MESMA regra (96% × 92%), medida no print dele: moldura em x 25..1054 (1030 px
visíveis) e y 199..2324 (2126 px).

20/12 — as Avaliações deixaram de ser janela grande: "é um aplicativo" e a tela
abre inteira (setLayout MATCH_PARENT). A regra única passou a valer para as duas
janelas que restaram (Caixa postal e Configurações da API), e as confirmações da
Caixa postal (LIMPAR, LIGAR) viraram janela pequena como a do RESETAR PADRÃO.
"""
import re
import unittest
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente'
ASSETS = ROOT / 'app/src/main/assets'
CHAMADA = 'TamanhoPainel.aplicar(activity, dialog.window)'
ARQUIVOS_GRANDES = ('CaixaPostal.kt', 'ConfiguracoesApi.kt')
MEDIDAS = {nome: (JAVA / nome).read_text(encoding='utf-8') for nome in ARQUIVOS_GRANDES}
TETO_NOVO = 'max-width:100%'
MOLDURAS = {
    'caixa-postal.html': '.frame',
    'menu-wca.html': '.border',
    'renovacao-premium.html': '.border',
}
DENSIDADE = 1.857  # a do aparelho do usuário (bate com as duas medidas acima)


class AsJanelasGrandesTemOMesmoTamanhoTest(unittest.TestCase):
    def test_a_chamada_e_identica(self):
        # "exatamente como o tamanho dessa": a mesma linha nas duas, sem fracao
        # propria -- se uma delas ganhar argumento de novo, o encaixe torto volta.
        linhas = {}
        for nome, texto in MEDIDAS.items():
            aches = [l.strip() for l in texto.splitlines() if 'TamanhoPainel.aplicar' in l]
            self.assertEqual(1, len(aches), f'{nome}: esperava uma chamada, achei {aches}')
            self.assertNotIn(CHAMADA + ',', aches[0], f'{nome} voltou a passar tamanho próprio')
            linhas[nome] = aches[0]
        diferentes = [n for n, l in linhas.items() if l != linhas['CaixaPostal.kt']]
        self.assertEqual([], diferentes, 'as janelas grandes não chamam TamanhoPainel do mesmo jeito')

    def test_as_fracoes_medidas_no_print(self):
        painel = (JAVA / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        self.assertIn('const val LARGURA = 0.96f', painel)
        self.assertIn('const val ALTURA = 0.92f', painel)
        self.assertIn('const val LARGURA_MAXIMA_DP = 600f', painel)
        # 96% de 1080 = 1037 px (a moldura do print mede 1030 visíveis)
        self.assertAlmostEqual(1080 * 0.96, 1036.8, places=1)
        # 92% da área útil (~2310 px) = 2125 px (o print mede 2126)
        self.assertAlmostEqual(2310 * 0.92, 2125.2, places=1)

    def test_o_resguardo_de_tablet_nao_aperta_o_telefone(self):
        painel = (JAVA / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        teto = float(re.search(r'LARGURA_MAXIMA_DP = ([0-9]+)f', painel).group(1))
        self.assertLess(1080 * 0.96, teto * DENSIDADE, 'o dp ceiling encostou no telefone')

    def test_as_janelas_usam_a_regra_unica(self):
        for nome, texto in MEDIDAS.items():
            self.assertIn('TamanhoPainel', texto, f'{nome} saiu da regra única')

    def test_sem_teto_em_dp_absoluto(self):
        # dp absoluto na conta antiga era o que não acompanhava a página.
        for nome, texto in MEDIDAS.items():
            for achado in re.findall(r'coerceAtMost\(\s*\(?[0-9]+\s*\*\s*dm\.[sd]', texto):
                self.fail(f'{nome} tem teto em dp ({achado}); use TamanhoPainel')

    def test_caixa_postal_nao_reaproveita_a_variavel_apagada(self):
        # CI da 1.1.38 quebrou por variável que deixou de existir; daqui saiu o `dm`.
        for nome, texto in MEDIDAS.items():
            self.assertNotIn('val dm ', texto, f'{nome} ficou com medir sobrando')
            self.assertNotIn('val dm=', texto, f'{nome} ficou com medir sobrando')


class AvaliacoesTelaInteiraTest(unittest.TestCase):
    """Avaliações (20/12): "é um aplicativo" — a janela abre a tela inteira,
    fora do TamanhoPainel das janelas grandes."""

    def test_avaliacoes_ocupa_a_tela_inteira(self):
        texto = (JAVA / 'Avaliacoes.kt').read_text(encoding='utf-8')
        self.assertNotIn('TamanhoPainel', texto, 'Avaliações voltou para a janela grande')
        self.assertIn('setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)', texto)
        self.assertIn('FLAG_FULLSCREEN', texto, 'a barra de status abriu vão em cima do quadro')

    def test_janelas_de_confirmacao_sao_pequenas(self):
        # LIMPAR e LIGAR (20/12): confirmação em janela pequena, como RESETAR PADRÃO.
        html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.assertIn('#resetOverlay .selected,#clearOverlay .selected,#callOverlay .selected,#delOverlay .selected{', html)
        self.assertIn('width:min(52rem,100%)', html, 'caixas de confirmacao maiores que as antigas 36rem')
        # 20/12 (tarde): o TITULO das confirmacoes segue o padrao do
        # "Desabilitar WCA?" (DialogoWca): verde #b5fb2a, centralizado, 2.638889rem.
        self.assertIn('#resetOverlay h3,#clearOverlay h3,#delOverlay h3{color:#b5fb2a;text-align:center;font-size:2.638889rem', html, 'titulo das confirmacoes fora do padrao')
        api = (ASSETS / 'configuracoes-api.html').read_text(encoding='utf-8')
        self.assertIn('.confirm h3{color:#b5fb2a;text-align:center;font-size:2.638889rem', api, 'as confirmacoes da API fora do padrao')
        av = (ASSETS / 'avaliacoes.html').read_text(encoding='utf-8')
        self.assertIn('.confirm h3{color:#b5fb2a;text-align:center;font-size:2.638889rem', av, 'a confirmacao das Avaliacoes fora do padrao')


class MolduraSegueAJanelaTest(unittest.TestCase):
    """A moldura das páginas não pode ter teto em `rem`: rem fica preso no clamp."""

    def regras(self, html, classe):
        # Uma classe pode aparecer em mais de um bloco <style> (a moldura da
        # Caixa postal tem duas regras); vale checar todas.
        return re.findall(re.escape(classe) + r'\{[^}]*\}', html)

    def test_teto_novo_em_cada_pagina(self):
        for nome, classe in MOLDURAS.items():
            html = (ASSETS / nome).read_text(encoding='utf-8')
            regras = self.regras(html, classe)
            self.assertTrue(regras, f'{nome}: regra {classe} não encontrada')
            self.assertTrue(any(TETO_NOVO in r for r in regras),
                            f'{nome}: a moldura {classe} ainda tem teto próprio, menor que a janela')

    def test_sem_teto_em_rem_na_moldura(self):
        for nome, classe in MOLDURAS.items():
            html = (ASSETS / nome).read_text(encoding='utf-8')
            presas = [r for r in self.regras(html, classe) if re.search(r'max-width:[0-9.]+rem', r)]
            self.assertEqual([], presas,
                             f'{nome}: teto em rem congela a moldura quando o clamp trava a fonte')

    def test_a_conta_que_travava_a_caixa_em_800_px(self):
        # Documenta a causa: rem × teto do clamp, independente da janela.
        self.assertAlmostEqual(65.277778 * 6.6 * DENSIDADE, 800.0, delta=1.5)
        self.assertLess(65.277778 * 6.6 * DENSIDADE, 1080 * 0.96)


class ConstantesDeViewEmTodoOPackageTest(unittest.TestCase):
    """VIEW.VISIBLE/GONE (maiúsculo) não compila em Kotlin (quebrou o CI da 1.1.38)."""

    def test_sem_view_maiusculo(self):
        for arq in sorted(JAVA.rglob('*.kt')):
            texto = arq.read_text(encoding='utf-8')
            for achado in re.findall(r'\bVIEW\.[A-Z_]+', texto):
                self.fail(f'{arq.name}: {achado} não existe; use View.')
