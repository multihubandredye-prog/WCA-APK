"""Trava do tamanho das janelas grandes (pedido de 09/12, 14:10 e 14:35).

09/12 14:10 — "essa tela poderia ser mais larga, uns 90% da tela; está muito
espremida". A 1.1.42 mudou a JANELA (Kotlin). 09/12 14:35 — "por algum motivo
não deixou a tela mais larga": o print novo mede a caixa visível em x 140..939,
800 px, IGUAL ao print anterior, enquanto a janela de Configurações da API atrás
delas passou de 1037 px (96%) para 966 px (89%) — ou seja, a janela mexeu e a
moldura não, porque a moldura tem um teto de largura dentro do próprio CSS.

De onde vem o 800 (a régua bate casa a casa):
  - o HTML tem `html{font-size:clamp(5.2px,1.5vw,6.6px)}`;
  - a janela tem 972 px e a density do app é ~1,857 → 523 px CSS → 1,5vw = 7,85
    px CSS, mas o clamp trava em 6,6 px;
  - `.frame{max-width:65.277778rem}` = 65,277778 × 6,6 = 430,8 px CSS
    = 430,8 × 1,857 = 800 px na tela. Era isso que segurava a caixa em 74%.

Enquanto o teto da moldura estiver em `rem`, ele só é proporcional enquanto o
`1.5vw` está dentro do clamp; em janela larga (ou density baixa) o `rem` vira
régua fixa e a janela pode crescer à vontade que a caixa não acompanha. A
moldura agora é `max-width:100%` (segue a janela) e o resguardo de tablet foi
para o Kotlin, em `LARGURA_MAXIMA_DP` -- que no telefone não encosta.
"""
import re
import unittest
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente'
ASSETS = ROOT / 'app/src/main/assets'
PAINEL = 'TamanhoPainel.aplicar'
ARQUIVOS_GRANDES = ('CaixaPostal.kt', 'ConfiguracoesApi.kt', 'Avaliacoes.kt')
MEDIDAS = {nome: (JAVA / nome).read_text(encoding='utf-8') for nome in ARQUIVOS_GRANDES}
TETO_NOVO = 'max-width:100%'
MOLDURAS = {
    'caixa-postal.html': '.frame',
    'menu-wca.html': '.border',
    'renovacao-premium.html': '.border',
}


class JanelasEmFracaoDaTelaTest(unittest.TestCase):
    def test_as_tres_janelas_usam_a_regra_unica(self):
        for nome, texto in MEDIDAS.items():
            self.assertIn(PAINEL, texto, f'{nome} ainda mede a janela por conta própria')

    def test_sem_teto_em_dp_absoluto(self):
        # dp absoluto na janela é o que não acompanhava a página.
        for nome, texto in MEDIDAS.items():
            for achado in re.findall(r'coerceAtMost\(\s*\(?[0-9]+\s*\*\s*dm\.[sd]', texto):
                self.fail(f'{nome} tem teto em dp ({achado}); use TamanhoPainel')

    def test_as_fracoes_pedidas_pelo_usuario(self):
        painel = (JAVA / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        self.assertIn('const val LARGURA = 0.90f', painel)      # "uns 90% da tela"
        self.assertIn('const val LARGURA_AMPLA = 0.96f', painel)
        self.assertIn('const val ALTURA_MAXIMA = 0.96f', painel)  # "um pouco mais alta"
        self.assertIn('const val ALTURA_MEDIA = 0.92f', painel)

    def test_caixa_postal_nao_reaproveita_a_variavel_apagada(self):
        # CI da 1.1.38 quebrou por variável que deixou de existir; daqui saiu o `dm`.
        for nome, texto in MEDIDAS.items():
            self.assertNotIn('val dm ', texto, f'{nome} ficou com medir sobrando')
            self.assertNotIn('val dm=', texto, f'{nome} ficou com medir sobrando')


class MolduraSegueAJanelaTest(unittest.TestCase):
    """A moldura das páginas não pode ter teto em `rem`: rem fica preso no clamp."""

    def regras(self, html: str, classe: str):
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

    def test_o_resguardo_de_tablet_nao_aperta_o_telefone(self):
        # Evidência do print (09/12 14:35): tela de 1080 px, density do app ~1,857.
        painel = (JAVA / 'TamanhoPainel.kt').read_text(encoding='utf-8')
        self.assertIn('const val LARGURA_MAXIMA_DP = 560f', painel)
        densidade = 1.857
        self.assertLess(1080 * 0.90, 560 * densidade, 'o dp ceiling encostou no telefone')
        # E a conta velha, que travava a caixa em 800 px:
        self.assertAlmostEqual(65.277778 * 6.6 * densidade, 800.0, delta=1.5)

    def test_a_moldura_antes_era_menor_que_a_janela(self):
        # Por isso o usuário não viu nada mudar: janela 1043 -> 972 px, caixa 800 -> 800.
        self.assertGreater(1080 - 20 * 1.857, 800)
        self.assertGreater(1080 * 0.90, 800)


class ConstantesDeViewEmTodoOPackageTest(unittest.TestCase):
    """VIEW.VISIBLE/GONE (maiúsculo) não compila em Kotlin (quebrou o CI da 1.1.38)."""

    def test_sem_view_maiusculo(self):
        for arq in sorted(JAVA.rglob('*.kt')):
            texto = arq.read_text(encoding='utf-8')
            for achado in re.findall(r'\bVIEW\.[A-Z_]+', texto):
                self.fail(f'{arq.name}: {achado} não existe; use View.')
