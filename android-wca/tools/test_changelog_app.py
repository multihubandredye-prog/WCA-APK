import json
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class JanelasDeVerificacao(unittest.TestCase):
    """As janelas de verificacao nao mostram data/hora da conferencia."""

    def test_tudo_atualizado_sem_ultima_verificacao(self):
        main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        trecho = main[main.index('setTitle("Tudo atualizado")'):]
        trecho = trecho[:trecho.index('return@ui')]
        self.assertNotIn('Última verificação', trecho)
        self.assertIn('Aplicativo: $versaoApp', trecho)
        self.assertIn('API: $versaoApi', trecho)
        # a falha de rede continua explicando o motivo, tambem sem a data
        falha = main[main.index('setTitle("Não foi possível verificar")'):]
        falha = falha[:falha.index('return@ui')]
        self.assertNotIn('Última verificação', falha)
        self.assertIn('Motivo:', falha)


class ChangelogTest(unittest.TestCase):
    """Últimas modificações no mesmo padrão do changelog do projeto WCA."""

    def setUp(self):
        self.arquivo = ROOT / 'resources/changelog.txt'
        self.atual = (BASE / 'java/com/wca/independente/Atualizacoes.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_arquivo_fica_em_resources_no_mesmo_formato(self):
        self.assertTrue(self.arquivo.is_file())
        texto = self.arquivo.read_text(encoding='utf-8')
        # cabeçalho de data entre colchetes, exatamente como no W-C-A_GO
        datas = re.findall(r'^\[(\d{2}/\d{2}/\d{4})\]$', texto, re.M)
        self.assertTrue(datas, 'nenhum cabeçalho [dd/mm/aaaa] encontrado')
        # cada mudança começa com o marcador do projeto
        itens = [l for l in texto.splitlines() if l.startswith('➪ ')]
        self.assertGreaterEqual(len(itens), 5)
        self.assertEqual(len(re.findall(r'^➪ ', texto, re.M)), len(itens))
        # nada de linha solta fora de um bloco de data
        blocos = [b for b in re.split(r'^\[\d{2}/\d{2}/\d{4}\]$', texto, flags=re.M)[1:] if b.strip()]
        self.assertEqual(len(blocos), len(datas))
        for bloco in blocos:
            for linha in bloco.strip().splitlines():
                self.assertTrue(linha.startswith('➪ ') or not linha.strip(), linha)

    def test_aviso_mudou_para_a_pasta_resources(self):
        avisos = (BASE / 'java/com/wca/independente/Avisos.kt').read_text()
        self.assertIn('contents/resources/avisos.txt?ref=main', avisos)
        self.assertIn('/main/resources/avisos.txt', avisos)
        self.assertNotIn('WCA-APK/main/avisos.txt', avisos)
        self.assertTrue((ROOT / 'resources/avisos.txt').is_file())
        self.assertFalse((ROOT / 'avisos.txt').exists())

    def test_app_le_as_notas_da_release_ou_do_changelog(self):
        self.assertIn('fun notas(context: Context', self.atual)
        self.assertIn('releases/tags/$versao', self.atual)
        self.assertIn('resources/changelog.txt', self.atual)
        self.assertIn('private const val MARCADOR = "➪"', self.atual)

    def test_janela_de_atualizacao_mostra_o_que_mudou(self):
        trecho = self.main[self.main.index('private fun verificarAtualizacoes'):]
        trecho = trecho[:trecho.index('private fun abrirSuporte')]
        self.assertIn('Atualizacoes.notas(applicationContext, forcar)', trecho)
        # as notas nao podem ser buscadas na thread da interface
        self.assertLess(trecho.index('Atualizacoes.notas'), trecho.index('ui {'))
        # a exibicao fica na janela propria
        janela = (BASE / 'java/com/wca/independente/NovidadesAtualizacao.kt').read_text()
        self.assertIn('O QUE MUDOU', janela)
        self.assertIn('TODAS AS MUDANÇAS', janela)

    def test_novidades_mostram_tres_linhas_e_o_resto_rola(self):
        janela = (BASE / 'java/com/wca/independente/NovidadesAtualizacao.kt').read_text()
        self.assertIn('private val maximoResumo = 3', janela)
        self.assertIn('overflow-y:auto', janela)
        # a area rolavel tem altura limitada e os botoes ficam fora dela
        self.assertIn('max-height:calc(100vh', janela)
        self.assertIn('display:flex;flex-direction:column;overflow:hidden', janela)
        # Botao sem contagem: o numero aparecia como "$count" na tela.
        # O rotulo do botao agora vem do catalogo (a janela ficava sempre em
        # portugues); o script continua trocando para as duas frases traduzidas.
        self.assertIn('id=\'botaoMais\' onclick=\'alternar()\'>${t("VER TUDO")}</button>', janela)
        self.assertIn('${JSONObject.quote(t("MOSTRAR MENOS"))} : ${JSONObject.quote(t("VER TUDO"))}', janela)
        self.assertNotIn('VER TUDO (', janela)
        self.assertNotIn('$count', janela)
        # nunca ocupa a tela inteira
        self.assertIn('display.heightPixels * 0.72f', janela)
        # texto de fora nao entra como HTML
        self.assertIn('fun esc(valor: String)', janela)
        self.assertIn('&lt;', janela)


if __name__ == '__main__':
    unittest.main()

# Guarda contra o erro recorrente: um replace mal feito apagava o cabecalho de data
# do changelog e o build quebrava so no CI.
#
# ATENCAO: estes dois testes viviam como funcoes de modulo. unittest discover NAO coleta
# funcao solta -- coleta só TestCase -- entao eles nunca rodaram na suite nem no CI, nem a
# guarda "contra o erro recorrente" nem a que eu escrevi agora. Vieram para dentro de uma
# classe e agora doem de verdade (provado com o arquivo corrompido de proposito).
import pathlib as _pathlib


class FormatoDoChangelog(unittest.TestCase):
    def setUp(self):
        self.raiz = _pathlib.Path(__file__).resolve().parents[2]
        self.linhas = (self.raiz / 'resources/changelog.txt').read_text(encoding='utf-8').split(chr(10))

    def test_comeca_com_cabecalho_de_data(self):
        primeira = self.linhas[0].strip()
        self.assertRegex(primeira, r'^\[\d{2}/\d{2}/\d{4}\]$')

    def test_cabecalho_no_formato_exato_com_a_nota_logo_abaixo(self):
        """Eu quebrei as duas regras ao inserir a nota da 1.1.70.

        Montei o cabecalho colchetando a primeira linha, que ja' era cabecalho -> [[16/09/2026]]
        -- o teste antigo passava, porque pedia so' 'comeca e termina com colchete' -- e deixei
        uma linha em branco entre o cabecalho e o ➪.
        """
        cab = [i for i, l in enumerate(self.linhas) if l.strip().startswith('[')]
        self.assertGreaterEqual(len(cab), 70, 'o arquivo perdeu cabecalhos')
        for i in cab:
            self.assertRegex(self.linhas[i].strip(), r'^\[\d{2}/\d{2}/\d{4}\]$')
            self.assertTrue(self.linhas[i + 1].startswith('\u27aa '),
                            'cabecalho %s sem nota na linha de baixo' % self.linhas[i])
        self.assertFalse(any(l.strip().startswith('[[') for l in self.linhas), 'colchete dobrado')
        # notas existem e nenhuma linha de nota fica fora de um bloco de data
        notas = [i for i, l in enumerate(self.linhas) if l.startswith('\u27aa ')]
        self.assertGreaterEqual(len(notas), 240, 'o changelog encolheu')
        cab_set = set(cab)
        for i in notas:
            anterior = max((j for j in cab_set if j < i), default=None)
            self.assertIsNotNone(anterior, 'nota na linha %d sem cabecalho de data acima' % (i + 1))
            entre = self.linhas[anterior + 1:i]
            self.assertFalse(any(l.strip() and not l.startswith('\u27aa ') for l in entre),
                             'linha solta entre cabecalho e nota na linha %d' % (i + 1))

    def test_a_ultima_nota_e_a_primeira_do_catalogo_pt(self):
        """A nota mais nova tem de estar no topo do arquivo E cadastrada no idioma."""
        import json
        notas = [l[2:].strip() for l in self.linhas if l.startswith('\u27aa ')]
        dic = json.loads((_pathlib.Path(__file__).resolve().parents[1] / 'app' / 'src' / 'main' / 'assets' /
                          'idiomas' / 'pt.json').read_text(encoding='utf-8'))
        self.assertIn(notas[0], dic, 'a nota do topo do changelog nao esta' + ' no catalogo pt')


class JanelaDeNovidadesTraduzida(unittest.TestCase):
    """A janela de atualizacao nao usa asset: precisa traduzir pelo catalogo."""

    def test_rotulos_e_notas_passam_pelo_catalogo(self):
        janela = (BASE / 'java/com/wca/independente/NovidadesAtualizacao.kt').read_text()
        self.assertIn('private fun t(texto: String): String = IdiomaWca.t(activity, texto)', janela)
        # cada rotulo fixo usa t(...)
        for rotulo in ('Atualização disponível', 'Aplicativo:', 'O QUE MUDOU',
                       'TODAS AS MUDANÇAS', 'VER TUDO', 'MOSTRAR MENOS',
                       'DEPOIS', 'BAIXAR E INSTALAR', 'ATUALIZAR API',
                       'Esta versão não trouxe lista de mudanças.'):
            self.assertIn('t("%s")' % rotulo, janela, rotulo)
        # e as notas do changelog tambem
        self.assertIn('val traduzida = t(nota)', janela)

    def test_todo_item_do_changelog_tem_traducao(self):
        texto = (ROOT / 'resources/changelog.txt').read_text(encoding='utf-8')
        notas = [l[2:].strip() for l in texto.splitlines() if l.startswith('➪ ')]
        self.assertGreaterEqual(len(notas), 80)
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            dic = json.loads((BASE / f'assets/idiomas/{lang}.json').read_text(encoding='utf-8'))
            faltando = [n for n in notas if n not in dic]
            self.assertEqual(faltando, [], f'{lang}: notas sem traducao: {faltando[:2]}')

if __name__ == "__main__":
    unittest.main()
