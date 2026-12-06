"""Responsividade em QUALQUER aparelho (modelo do NOTAS-GL).

O NOTAS-GL funciona bem em telas diferentes porque fixa `textZoom = 100` no
WebView. Sem isso, a "fonte do sistema" do aparelho (a MIUI do Redmi Note 8 sai
de fábrica acima de 100%) entra por cima do CSS: o texto cresce, os cards de
altura fixa estouram e o layout desorganiza — mesmo com todo o CSS em `rem`.

Duas garantias, testadas aqui:
  1. Todo WebView do aplicativo passa por `WebViewEscala` (nenhum esquece).
  2. A raiz do CSS tem piso e teto: acompanha a largura e para de crescer.
"""
import re
import pathlib
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
JAVA = APP / 'app/src/main/java'
BASE = JAVA / 'com/wca/independente'


def webviews():
    # `contemWebView(` so PERGUNTA se ha WebView dentro de uma view; nao cria.
    # Só interessa quem instancia: `WebView(` sem outra palavra antes.
    padrao = re.compile(r'(?<![A-Za-z])WebView\(')
    return [p for p in JAVA.rglob('*.kt') if padrao.search(p.read_text())]


class ResponsividadeTest(unittest.TestCase):
    def test_todo_webview_passa_pelo_helper(self):
        # Um WebView sem `textZoom` neutro ignora a proporção em aparelhos com
        # fonte ampliada — é exatamente o caso do Redmi Note 8.
        for arquivo in webviews():
            texto = arquivo.read_text()
            nome = arquivo.name
            if nome == 'WebViewEscala.kt':
                continue
            with self.subTest(arquivo=nome):
                self.assertIn('WebViewEscala.', texto,
                              f'{nome} cria WebView sem passar por WebViewEscala')

    def test_chamada_do_helper_nao_cai_dentro_do_apply(self):
        # `val web = WebView(activity).apply { ... }`: dentro do bloco o nome
        # `web` ainda NAO existe, entao `WebViewEscala.dialogo(web)` ali nao
        # compila (foi o erro de build da 1.0.50). A chamada tem de vir depois
        # do `}` do apply.
        for arquivo in webviews():
            bruto = arquivo.read_text()
            if 'WebViewEscala.' not in bruto or '.apply' not in bruto:
                continue
            nome = arquivo.name
            # tira comentarios e o conteudo das strings para contar chaves
            limpo = re.sub(r'//[^\n]*', '', bruto)
            limpo = re.sub(r'"""(?:.|\n)*?"""', '""', limpo)
            limpo = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', limpo)
            profundidade, nivel = [], 0
            for linha in limpo.splitlines():
                nivel += linha.count('{') - linha.count('}')
                profundidade.append(nivel)
            criacao = None
            for i, linha in enumerate(limpo.splitlines()):
                if re.search(r'val web\s*=.*WebView\(', linha) and re.search(r'\.apply\s*\{', linha):
                    criacao = i
            if criacao is None:
                continue
            base = profundidade[criacao] - 1  # nivel de fora do apply
            fim = next((i for i in range(criacao, len(profundidade))
                        if profundidade[i] <= base), None)
            with self.subTest(arquivo=nome):
                self.assertIsNotNone(fim, f'{nome}: bloco .apply sem fechamento')
                for i in range(criacao, fim):
                    if 'WebViewEscala.' in limpo.splitlines()[i]:
                        self.fail(f'{nome}:{i + 1} chama o helper dentro do .apply{{}} '
                                  'antes de `web` existir')

    def test_helper_fixa_o_zoom_do_texto(self):
        helper = (BASE / 'WebViewEscala.kt').read_text()
        self.assertIn('TEXT_ZOOM = 100', helper)
        self.assertIn('textZoom = TEXT_ZOOM', helper)
        # telas de trabalho: largura real da janela, sem reprojeção
        self.assertIn('useWideViewPort = true', helper)
        self.assertIn('loadWithOverviewMode = true', helper)
        self.assertIn('fun telaCheia(', helper)
        self.assertIn('fun dialogo(', helper)

    def test_dialogos_e_telas_usam_o_modo_certo(self):
        telas = ['tarefas/TelaTarefas.kt', 'tarefas/TelaEnvioAvulso.kt',
                 'receiver/TelaReceiver.kt']
        for relativo in telas:
            texto = (BASE / relativo).read_text()
            with self.subTest(tela=relativo):
                self.assertIn('WebViewEscala.telaCheia(', texto)
        dialogos = ['DialogoWca.kt', 'NovidadesAtualizacao.kt', 'MenuWca.kt',
                    'Conexoes.kt', 'ConfiguracoesApi.kt']
        for relativo in dialogos:
            texto = (BASE / relativo).read_text()
            with self.subTest(dialogo=relativo):
                self.assertIn('WebViewEscala.dialogo(', texto)

    def test_raiz_acompanha_a_largura_com_limites(self):
        # Mesmo modelo do NOTAS-GL (1.7745vw com referência limitada a ~420dp):
        # a fonte segue a largura, mas tem piso e teto.
        telas = ['tarefas-editor.html', 'menu-wca.html', 'configuracoes-api.html',
                 'caixa-postal.html', 'avaliacoes.html', 'receiver-eventos.html',
                 'renovacao-premium.html', 'tarefas-avulsas.html']
        for nome in telas:
            texto = (APP / 'app/src/main/assets' / nome).read_text()
            with self.subTest(tela=nome):
                self.assertIn('clamp(5.2px,1.5vw,6.6px)', texto)
                self.assertNotIn('font-size:1.5vw)', texto)

    def test_escala_por_aparelho(self):
        # mesma conta do clamp(), para documentar o efeito em cada largura
        def raiz(dp):
            return min(max(5.2, 0.015 * dp), 6.6)
        # telefone estreito: encolhe junto (nada de estourar a largura)
        self.assertAlmostEqual(raiz(300), 5.2, places=2)
        self.assertAlmostEqual(raiz(360), 5.4, places=2)
        # telefone comum: escala do projeto
        self.assertAlmostEqual(raiz(392), 5.88, places=2)   # Redmi Note 8
        self.assertAlmostEqual(raiz(412), 6.18, places=2)   # aparelho do usuário
        # tablet: para de crescer
        self.assertAlmostEqual(raiz(600), 6.6, places=2)
        self.assertAlmostEqual(raiz(1200), 6.6, places=2)


if __name__ == '__main__':
    unittest.main()
