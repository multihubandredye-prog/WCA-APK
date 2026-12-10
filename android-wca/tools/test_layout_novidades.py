# -*- coding: utf-8 -*-
"""Mede o layout REAL da janela de novidades no chromium headless.

O resto da suíte confere texto do arquivo -- e texto de CSS no arquivo nao garante nada na
tela: foi assim que a 1.1.67 prometeu uma caixa mais alta que o cascade amassava de volta, e
que o botao VARIÁVEIS ficou ligado por rotulo e nao aparecia. Entao aqui o HTML e' montado a
partir das partes literais do proprio template do Kotlin (nada e' reescrito a mao) e medido
com getBoundingClientRect: os botoes continuam dentro do cartao quando a nota do changelog tem
1.500 caracteres?

Cenario: viewport de 360x562 css px, que e' o cartao a 72% de uma tela de celular -- o mesmo
numero que dialog.window.setLayout usa em NovidadesAtualizacao.abrir().

O que a medicao NAO cobre: o corte de texto (fun resumo), o VER TUDO condicionado ao corte e
as traduzoes. Isso fica nos testes de arquivo.
"""
import os
import unittest

BASE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
JANELA = os.path.join(BASE, 'app', 'src', 'main', 'java', 'com', 'wca', 'independente', 'NovidadesAtualizacao.kt')

# A nota de verdade, a mais longa do changelog do aplicativo: foi ela que estourou a janela na
# foto do usuario (10/12, 15:02). Usar o texto real tira a duvida de se a sonda mede o caso.
def _notas():
    raiz = os.path.abspath(os.path.join(BASE, '..', 'resources', 'changelog.txt'))
    texto = open(raiz, encoding='utf-8').read()
    return [l[2:].strip() for l in texto.splitlines() if l.startswith('\u27aa ')]


NOTAS_REAIS = _notas()
NOTA = max(NOTAS_REAIS, key=len) if NOTAS_REAIS else ''
assert len(NOTA) > 1200, 'a nota mais longa do changelog deveria passar de 1200 caracteres, veio %d' % len(NOTA)

# As 14 interpolacoes do template, cada uma com o valor deste cenario. Expressao exata -> texto.
VALORES = [
    ('t("Atualização disponível")', 'Atualização disponível'),
    ('t("Aplicativo:")', 'Aplicativo:'),
    ('esc(versaoAtual)', '1.1.68'),
    ('esc(versaoNova)', '1.1.69'),
    ('\n        if (versaoApi != null && novaApi != null) "<br>API: <b>${esc(versaoApi)} → '
     '${esc(novaApi)}</b>" else ""\n    ', ''),
    ('t("O QUE MUDOU")', 'O QUE MUDOU'),
    ('if (notas.isEmpty()) "<p class=\'vazio\'>${t("Esta versão não trouxe lista de '
     'mudanças.")}</p>"\n    else "<ul>" + itens(notas, false) + "</ul>"',
     '<ul>' + ('<li>' + NOTA + '</li>' * 3) + '</ul>'),
    ('t("TODAS AS MUDANÇAS")', 'TODAS AS MUDANÇAS'),
    ('itens(notas, true)', '<ul>' + ('<li>' + NOTA + '</li>' * 3) + '</ul>'),
    ('if (precisaAbrir()) "<button type=\'button\' class=\'mais\' id=\'botaoMais\' '
     'onclick=\'alternar()\'>${t("VER TUDO")}</button>" else ""',
     "<button type='button' class='mais' id='botaoMais' onclick='alternar()'>VER TUDO</button>"),
    # a mesma interpolacao antes do corte existir (a janela que o usuario fotografou)
    ('if (notas.size > maximoResumo) "<button type=\'button\' class=\'mais\' id=\'botaoMais\' '
     'onclick=\'alternar()\'>${t("VER TUDO")}</button>" else ""',
     "<button type='button' class='mais' id='botaoMais' onclick='alternar()'>VER TUDO</button>"),
    ('t("DEPOIS")', 'DEPOIS'),
    ('if (versaoNova.isBlank()) t("ATUALIZAR API") else t("BAIXAR E INSTALAR")', 'BAIXAR E INSTALAR'),
    ('JSONObject.quote(t("MOSTRAR MENOS"))', '"MOSTRAR MENOS"'),
    ('JSONObject.quote(t("VER TUDO"))', '"VER TUDO"'),
]

SONDA = """(() => {
  const frame = document.querySelector('.frame').getBoundingClientRect();
  const dentro = (el) => { const r = el.getBoundingClientRect();
    return r.height > 0 && r.top >= frame.top - 1 && r.bottom <= frame.bottom + 1; };
  const resumo = document.getElementById('resumo');
  const acoes = document.querySelector('.actions');
  const botao = document.getElementById('botaoMais');
  const rolagem = document.getElementById('rolagem');
  // nao basta scrollHeight > clientHeight: sem overflow-y o conteudo tambem estoura e fica
  // perdido. A prova de que da' para ler o resto e rolar de verdade, com o proprio scroll.
  const rolaDeVerdade = (el) => { el.scrollTop = 0; el.scrollTop = 100000; const viu = el.scrollTop > 0;
                                  el.scrollTop = 0; return viu; };
  const antes = { botoes: dentro(acoes), titulo: dentro(document.querySelector('h2')),
                  resumoRolando: resumo.scrollHeight > resumo.clientHeight + 1,
                  resumoRolavel: rolaDeVerdade(resumo),
                  ultimoItemDentro: (function(){ const li = resumo.querySelectorAll('li');
                    const r = li[li.length - 1].getBoundingClientRect();
                    return r.bottom <= frame.bottom + 1; })(),
                  alturas: { frame: Math.round(frame.height), resumo: Math.round(resumo.clientHeight) } };
  botao.click();
  const aberta = { botoes: dentro(acoes), rolagemRolando: rolagem.scrollHeight > rolagem.clientHeight + 1,
                   rolagemRolavel: rolaDeVerdade(rolagem) };
  botao.click();
  return { antes, aberta, temNota: resumo.textContent.length };
})()"""


def html_do_template(caminho=JANELA):
    with open(caminho, encoding='utf-8') as f:
        corpo = f.read()
    ini = corpo.index('private fun html(): String = """') + len('private fun html(): String = """')
    fim = corpo.rindex('"""')
    modelo = corpo[ini:fim]
    for expressao, valor in VALORES:
        modelo = modelo.replace('${' + expressao + '}', valor)
    sobras = modelo.split('${')[1:]
    assert not sobras, 'sobrou interpolacao: %s' % [x[:40] for x in sobras]
    return modelo          # o template ja' e' um documento completo


def _chromium_pronto():
    """O CI roda a suite inteira (apk-release.yml) sem playwright nem navegador.

    A medicao de layout e' o teste mais forte que existe aqui, mas nao pode ser o motivo de
    um release falhar por ambiente. Sem browser a classe se declara saltada -- e o proprio
    resultado diz que a CSS nao foi medida, em vez de fingir que passou.
    """
    if os.environ.get('WCA_SEM_CHROMIUM') == '1':
        return False
    try:
        from playwright.sync_api import sync_playwright
    except Exception:
        return False
    try:
        pw = sync_playwright().start()
        b = pw.chromium.launch()
        b.close()
        pw.stop()
        return True
    except Exception:
        return False


@unittest.skipUnless(_chromium_pronto(), 'sem chromium: a janela nao foi medida de verdade')
class MedicaoNoChromium(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        from playwright.sync_api import sync_playwright
        cls.playwright = sync_playwright().start()
        cls.browser = cls.playwright.chromium.launch()

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def medir(self, caminho_html):
        pagina = self.browser.new_page(viewport={'width': 360, 'height': 562})
        pagina.goto('file://' + caminho_html)
        resultado = pagina.evaluate(SONDA)
        pagina.close()
        return resultado

    def test_cartao_nao_pode_empurrar_os_botoes_para_fora(self):
        import tempfile
        html = html_do_template()
        # o template real comeca com <!doctype html><html><head><style>: so' injeta o tamanho
        # da janela do dialog (72% de 780) para a medicao bater com o aparelho
        html = html.replace('</head>', '<style>html,body{height:562px}</style></head>', 1)
        with tempfile.NamedTemporaryFile('w', suffix='.html', delete=False, encoding='utf-8') as f:
            f.write(html)
            caminho = f.name
        try:
            m = self.medir(caminho)
        finally:
            os.unlink(caminho)
        self.assertGreater(m['temNota'], 1200, 'a nota longa tem que estar na pagina medida')
        self.assertTrue(m['antes']['botoes'],
                        'com nota longa os botoes DEPOIS/BAIXAR saem do cartao: %s' % m['antes'])
        self.assertTrue(m['antes']['titulo'], 'o titulo foi cortado: %s' % m['antes'])
        self.assertTrue(m['antes']['resumoRolando'],
                        'o resumo nao rola: o texto que passa do quadro esta perdido: %s' % m['antes'])
        self.assertTrue(m['antes']['resumoRolavel'],
                        'o resumo estoura o quadro mas nao tem barra: o resto do texto e perdido: %s' % m['antes'])
        self.assertTrue(m['aberta']['botoes'], 'abriu o VER TUDO e os botoes sumiram: %s' % m['aberta'])
        self.assertTrue(m['aberta']['rolagemRolando'], 'a lista completa nao rola: %s' % m['aberta'])
        self.assertTrue(m['aberta']['rolagemRolavel'], 'a lista completa nao rola de verdade: %s' % m['aberta'])


class ResumoCortadoTest(unittest.TestCase):
    """O corte do resumo e o botao que abre o resto: ficam no arquivo, a sonda nao ve isso."""

    def setUp(self):
        with open(JANELA, encoding='utf-8') as f:
            self.j = f.read()

    def test_nota_longa_e_cortada_no_resumo(self):
        self.assertIn('private val limiteResumo = 240', self.j)
        self.assertIn('private fun resumo(nota: String): String {', self.j)
        self.assertIn('val mostra = if (todas) traduzida else resumo(traduzida)', self.j,
                      'o resumo voltou a imprimir a nota inteira -- e ai os botoes saem da tela')
        self.assertIn("+ \"…\"", self.j, 'sem a reticencia o corte fica invisivel')
        # cortar no espaco: a nota nao pode terminar em meia palavra
        self.assertIn("base.lastIndexOf(' ')", self.j)

    def test_o_botao_aparece_quando_ficou_texto_de_fora(self):
        self.assertIn('if (precisaAbrir()) "<button', self.j,
                      'com nota cortada e so tres itens o botao sumia: o resto era ilegivel')
        self.assertNotIn('if (notas.size > maximoResumo) "<button', self.j,
                         'voltar a contar itens nao cobre nota cortada')
        self.assertIn('notas.take(maximoResumo).any { resumo(t(it)) != t(it).trim() }', self.j)

    def test_o_que_nao_rola_nao_encolhe(self):
        # so' resumo e rolagem encolhem; titulo, versao, botao e acoes ficam inteiros
        self.assertIn('h2,.versao,.mais,.actions{flex:0 0 auto}', self.j)
        self.assertIn('.resumo{flex:1 1 auto;min-height:0;overflow-y:auto', self.j)

    def test_a_nota_inteira_fica_no_title(self):
        self.assertIn('else if (mostra != traduzida) esc(traduzida) else ""', self.j,
                      'cortou e nao deixou o texto inteiro em lugar nenhum')

    def test_a_funcao_itens_continua_fechada(self):
        # A insercao do corte deixou uma chave solta no arquivo: o html() continuava lido
        # pela sonda de layout e nada acusava -- por isso o balanco de chaves agora existe
        # em test_sintaxe_kotlin.py e a Conferencia aqui pega o par.
        ini = self.j.index('private fun itens(lista: List<String>, todas: Boolean): String {')
        ate = self.j[ini:self.j.index('/** Nota longa vira uma frase')]
        self.assertEqual(ate.count('{'), ate.count('}'), 'itens() nao fecha antes da proxima funcao')


if __name__ == '__main__':
    unittest.main(verbosity=2)
