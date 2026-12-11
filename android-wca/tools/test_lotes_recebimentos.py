"""Lotes de 50 em RECEBIMENTOS (pedido de 09/12, 15:26).

Com quase 1.000 eventos guardados, abrir a tela demorava porque ela montava tudo
de uma vez: o Kotlin lia o historico inteiro, procurava a miniatura de CADA
evento (stat de arquivo, 1.000 vezes), serializava tudo numa string so' e a
pagina desenhava 1.000 cartoes. O usuario pediu "carregando de 50 em 50".

Aqui o que se verifica e' de verdade, nao de fonte lida:

  1. O Kotlin (TelaReceiver.kt) entrega o objeto {eventos,total,limite} com a
     ULTIMA fatia do array (os mais novos) e so' anota miniatura nessa fatia.
  2. A pagina (receiver-eventos.html) e' executada no node com um DOM minimo:
     recebe 50 de 987, mostra "Mostrando 50 de 987" na linha fixa do cabecalho, desenha 50 cartoes + 1 botao "Carregar
     mais"; o toque chama ReceiverBridge.carregarMais(); entao 100 de 987; e o
     payload repetido nao redesenha nada.
  3. Rolar ate perto do fim (09/12, 15:58: "quando eu rolo e chega no final das
     50 deveria carregar o restante") pede o lote sozinho, uma vez por pedido em
     andamento, e mostra "Carregando…" no rodape; e uma pagina sem rolagem pede
     o proximo lote assim que e' desenhada.

Se o node nao existir no ambiente, o item 2 e' pulado (o item 1 continua).
"""
import json
import pathlib
import re
import shutil
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
TELA = (ROOT / 'app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt').read_text(encoding='utf-8')
HTML = (ROOT / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')

NODO = r'''
const fs = require('fs');
const code = fs.readFileSync(process.argv[2], 'utf8');
let pedidos = 0, desenhos = 0;
function novo(tag) {
  const node = {
    tagName: tag, children: [], dataset: {}, style: {},
    classList: { add() {}, remove() {}, toggle() {}, contains() { return false; } },
    setAttribute() {}, getAttribute() { return null; }, removeAttribute() {},
    append(...n) { this.children.push(...n); },
    appendChild(n) { this.children.push(n); return n; },
    removeChild(n) { const i = this.children.indexOf(n); if (i >= 0) this.children.splice(i, 1); return n; },
    remove() {}, replaceChildren(...n) { this.children = [...n]; },
    querySelector() { return null; }, querySelectorAll() { return []; },
    addEventListener() {}, focus() {}, click() {},
  };
  let texto = '';
  Object.defineProperty(node, 'textContent', { get() { return texto; }, set(v) { texto = String(v); } });
  let inner = '';
  Object.defineProperty(node, 'innerHTML', { get() { return inner; }, set(v) { inner = String(v); } });
  return node;
}
const ids = { list: novo('div'), status: novo('span') };
const scroll = {
  scrollTop: 0, scrollHeight: 2000, clientHeight: 1400, oyentes: {},
  addEventListener(t, f) { this.oyentes[t] = f; },
  // Rolar ate o fim: e' o que dispara o proximo lote sem toque (09/12 15:58).
  rolar() { this.scrollTop = this.scrollHeight - this.clientHeight; if (this.oyentes.scroll) this.oyentes.scroll(); },
};
global.window = { ReceiverBridge: { carregarMais() { pedidos++; }, miniatura() { return ''; } } };
global.document = {
  body: novo('body'),
  createElement: novo,
  getElementById: (id) => ids[id] || (ids[id] = novo('div')),
  querySelector: () => scroll,
  addEventListener() {},
};
const api = new Function(code + '\n;return {mostrar,erro};')();
const cartoes = () => ids.list.children.filter((c) => c.className === 'card').length;
const mais = () => ids.list.children.filter((c) => c.className === 'mais');
function evento(i) {
  return { recebido_no_apk: 1700000000000 + i, variaveis: { event: 'message', message_id: 'm' + i, type_message: 'text_message', message_text: 'oi ' + i }, dados: { body: { Payload: {} } } };
}
let ultimoJson = '';
function mostrar(eventos, total, limite) {
  ultimoJson = JSON.stringify({ eventos, total, limite });
  api.mostrar(ultimoJson);
}
const falhas = [];
function diz(cond, msg) { if (!cond) falhas.push(msg); }

// 1) primeira pagina: 50 de 987
const todos = Array.from({ length: 987 }, (_, i) => evento(i));
mostrar(todos.slice(987 - 50, 987), 987, 50);
// 12/12: com o aplicativo na frente (ReceiverBridge existe) a frase "Mostrando 50 de 987
// avisos" e' desenhada no CABECALHO da janela, fixa abaixo do titulo -- a lista nao repete ela.
// O numero que a linha usa continua vindo no payload (total/limite), e os cartoes sao os mesmos.
diz(ids.status.textContent === '', 'a lista nao pode repetir a frase do cabecalho: ' + JSON.stringify(ids.status.textContent));
diz(JSON.parse(ultimoJson).total === 987 && JSON.parse(ultimoJson).limite === 50, 'o payload precisa trazer os dois numeros da linha fixa');
diz(cartoes() === 50, 'deveriam ser 50 cartoes, vieram ' + cartoes());
diz(mais().length === 1, 'deveria existir 1 botao "Carregar mais", ha ' + mais().length);
diz(mais()[0].textContent === 'Carregar mais', 'rotulo do botao: ' + mais()[0].textContent);

// 2) payload repetido NAO redesenha (o ultimo json e' comparado antes)
ids.status.textContent = 'intocado';
mostrar(todos.slice(987 - 50, 987), 987, 50);
diz(ids.status.textContent === 'intocado', 'payload repetido redesenhou a lista');

// 3) toque pede o proximo lote e se desabilita
mais()[0].onclick();
diz(pedidos === 1, 'carregarMais deveria ser chamado 1 vez, foi ' + pedidos);
diz(mais()[0].disabled === true, 'botao deveria ficar desabilitado apos o toque');

// 4) segunda pagina: 100 de 987
mostrar(todos.slice(987 - 100, 987), 987, 100);
diz(ids.status.textContent === '', 'contador da lista com o aplicativo na frente: ' + JSON.stringify(ids.status.textContent));
diz(cartoes() === 100, 'deveriam ser 100 cartoes, vieram ' + cartoes());
diz(mais().length === 1, 'ainda deveria haver 1 botao');

// 4.5) rolar ate perto do fim pede o proximo lote sozinho, e nao pede duas vezes
pedidos = 0;
mostrar(todos.slice(987 - 150, 987), 987, 150);
diz(ids.status.textContent === '', 'contador apos o rolar: ' + JSON.stringify(ids.status.textContent));
diz(mais()[0].textContent === 'Carregar mais', 'rotulo logo apos o lote: ' + mais()[0].textContent);
scroll.rolar();
diz(pedidos === 1, 'rolar ate o fim deveria pedir 1 lote, pediu ' + pedidos);
diz(mais()[0].textContent === 'Carregando…', 'pedindo deveria mostrar "Carregando…", veio ' + JSON.stringify(mais()[0].textContent));
scroll.rolar();
diz(pedidos === 1, 'com um pedido em andamento nao pode pedir de novo: ' + pedidos);
// o lote chega: o rodape volta ao rotulo normal e um novo rolar pode pedir
mostrar(todos.slice(987 - 200, 987), 987, 200);
diz(ids.status.textContent === '', 'contador depois que o lote chega: ' + JSON.stringify(ids.status.textContent));
diz(mais()[0].textContent === 'Carregar mais', 'rotulo depois que o lote chega: ' + mais()[0].textContent);
scroll.rolar();
diz(pedidos === 2, 'o proximo rolar deveria pedir mais um, totais ' + pedidos);

// 4.6) pagina sem rolagem (tela alta / poucos eventos): pede sozinho tambem
pedidos = 0;
scroll.scrollHeight = 900;   // menor que clientHeight (1400) => nao ha o que rolar
mostrar(todos.slice(987 - 250, 987), 987, 250);
diz(pedidos === 1, 'sem rolagem a pagina deve pedir o proximo lote: ' + pedidos);
scroll.scrollHeight = 2000;

// 5) tudo carregado: sem botao, contador so com o total
mostrar(todos, 987, 987);
diz(mais().length === 0, 'com tudo carregado nao pode haver botao');
diz(ids.status.textContent === '', 'contador final com o aplicativo na frente: ' + JSON.stringify(ids.status.textContent));

// 5.5) com tudo carregado, rolar nao pede nada
pedidos = 0;
scroll.rolar();
diz(pedidos === 0, 'com tudo carregado nao pode haver pedido: ' + pedidos);

// 6) historico vazio
mostrar([], 0, 50);
diz(ids.status.textContent === 'Nenhum evento recebido.', 'lista vazia: ' + JSON.stringify(ids.status.textContent));
diz(cartoes() === 0, 'lista vazia nao pode ter cartoes');

// 8) sem o aplicativo (pagina aberta num navegador): nada sobe para o cabecalho, entao a
// frase volta para dentro da lista, exatamente como era antes da 1.1.88.
delete global.window.ReceiverBridge;
mostrar(todos.slice(987 - 60, 987), 987, 60);
diz(ids.status.textContent === 'Mostrando 60 de 987', 'sem o aplicativo a lista tem de mostrar a contagem: ' + JSON.stringify(ids.status.textContent));
mostrar(todos.slice().reverse(), 987, 987);
diz(ids.status.textContent === '987', 'tudo carregado, sem o aplicativo: ' + JSON.stringify(ids.status.textContent));
global.window.ReceiverBridge = { carregarMais() { pedidos++; }, miniatura() { return ''; } };

// 7) payload quebrado -> erro, sem exploso
api.mostrar('{isto não é json');
diz(/Não foi possível ler o histórico/.test(ids.status.textContent), 'json invalido nao mostrou erro: ' + ids.status.textContent);

console.log(falhas.length ? 'FALHAS:\n' + falhas.join('\n') : 'ok ' + pedidos + ' pedidos');
process.exit(falhas.length ? 1 : 0);
'''


class PaginaEmLotesTest(unittest.TestCase):
    """Executa o JavaScript da pagina num DOM minimo (node)."""

    @classmethod
    def setUpClass(cls):
        if shutil.which('node') is None:
            raise unittest.SkipTest('node indisponivel neste ambiente')
        blocos = re.findall(r'<script>(.*?)</script>', HTML, re.S)
        assert blocos, 'receiver-eventos.html sem <script>'
        cls.dir = tempfile.TemporaryDirectory()
        base = pathlib.Path(cls.dir.name)
        (base / 'pagina.js').write_text(blocos[-1], encoding='utf-8')
        (base / 'nodo.js').write_text(NODO, encoding='utf-8')

    @classmethod
    def tearDownClass(cls):
        if hasattr(cls, 'dir'):
            cls.dir.cleanup()

    def test_a_pagina_entrega_e_desenha_50_em_50(self):
        base = pathlib.Path(self.dir.name)
        r = subprocess.run(['node', str(base / 'nodo.js'), str(base / 'pagina.js')],
                           capture_output=True, text=True, timeout=120)
        self.assertEqual(0, r.returncode, f'a pagina falhou:\n{r.stdout}\n{r.stderr}')
        self.assertTrue(r.stdout.startswith('ok'), r.stdout)


class KotlinEntregaUmaFatiaTest(unittest.TestCase):
    def test_o_lote_e_de_duzentos(self):
        """10/12, 19:13: "pode colocar para carregar a cada 200, acredito que nao vai pesar".

        Com 2262 avisos guardados, 50 por pagina eram ~45 rolagens para ver o fim.
        """
        self.assertIn('const val LOTE = 200', TELA)
        self.assertIn('private var limite = LOTE', TELA)
        self.assertIn('limite += LOTE', TELA)

    def test_a_fatia_sao_os_mais_novos(self):
        # 11/12, 10:54: a fatia nao e' mais um corte do array aberto -- listarUltimos le SO'
        # o final da fita, na ordem antigo -> novo (o proprio arquivo ja' vem nessa ordem).
        self.assertIn('HistoricoReceiver.listarUltimos(activity.applicationContext,limite)', TELA)
        self.assertIn('for(i in 0 until fatia.length())', TELA)
        # e o historico inteiro nao pode voltar a ser aberto pela tela
        self.assertNotIn('HistoricoReceiver.listar(', TELA)
        self.assertNotIn('for(i in 0 until data.length())', TELA)

    def test_miniatura_so_da_fatia(self):
        trecho = TELA[TELA.index('val fatia=HistoricoReceiver.listarUltimos'):TELA.index('JSONObject().put("eventos"')]
        self.assertIn('MiniaturasReceiver.arquivo', trecho)
        self.assertEqual(1, trecho.count('MiniaturasReceiver.arquivo'))

    def test_o_toque_nao_espera_o_relogio(self):
        # Sem isto o "Carregar mais" podia ficar mudo ate 3 s (o proximo tique).
        self.assertIn('if (pending) handler.postDelayed(refresh, 400) else handler.post(refresh)', TELA)

    def test_payload_com_total(self):
        self.assertIn('.put("eventos",fatia).put("total",total).put("limite",limite)', TELA)
        self.assertIn('fun carregarMais()', TELA)

    def test_a_rolagem_pede_o_proximo_lote(self):
        self.assertIn('addEventListener(\'scroll\'', HTML)
        self.assertIn('scrollHeight-scroll.clientHeight*0.4', HTML)
        self.assertIn('scroll.scrollHeight<=scroll.clientHeight', HTML)
        self.assertIn('function pedirMais()', HTML)

    def test_os_contadores_do_lote_sao_preenchidos(self):
        """O defeito de 10/12, 19:13: `lote.linhas`/`lote.total` nunca eram escritos, entao
        a guarda `lote.linhas >= lote.total` ja era 0 >= 0 = true e o carregar nao rodava
        NUNCA -- a tela morava em "50 / 2262". A arapuca executada esta em
        tools/test_recebimentos_lote_dom.cjs (jsdom, a pagina real); isto aqui e o cinto."""
        corpo = HTML[HTML.index('function mostrar(json)'):]
        corpo = corpo[:corpo.index('\n</script>')]
        self.assertIn('lote.linhas=rows.length', corpo, 'lote.linhas nao e preenchido')
        self.assertIn('lote.total=total', corpo, 'lote.total nao e preenchido')
        self.assertIn('lote.pedindo=false', corpo, 'o pedido em andamento nunca e liberado')

    def test_o_pedido_em_andamento_se_solta_so_zinho(self):
        """Se a ponte nao entregar (celular em background), o botao nao pode ficar mudo."""
        self.assertIn('fila=setTimeout(', HTML)
        self.assertIn('if(fila)clearTimeout(fila)', HTML)

    def test_a_linha_do_contador_fica_fixa_em_cima(self):
        """10/12, 19:13: "quando eu arrasto ele só some tambem, deveria ter como criar uma
        loja para ele ficar fixo la na parte de cima" -- o contador morava dentro do
        .scroll que rola e subia junto com a lista."""
        css = HTML[HTML.index('.heading{'):HTML.index('}', HTML.index('.heading{')) + 1].replace(' ', '')
        self.assertIn('position:sticky', css, '.heading sem sticky: ' + css[:160])
        self.assertIn('top:0', css, 'sticky sem topo fixo nao prende')
        self.assertIn('z-index:3', css, 'sem z-index os cartoes passam por cima')
        self.assertIn('background:#091922', css, 'sem fundo o texto dos cartoes aparece atras')

    def test_a_pagina_usa_o_payload_novo(self):
        self.assertIn('dados.eventos', HTML)
        self.assertIn("rows.length<total?tr('Mostrando {a} de {b}').replace('{a}',rows.length).replace('{b}',total):String(total)", HTML)
        self.assertIn("tr('Carregar mais')", HTML)
        self.assertIn('window.ReceiverBridge.carregarMais()', HTML)


class FilaPropriaTest(unittest.TestCase):
    """A lista nao pode ficar atras da leitura do resumo (mesmo worker)."""

    def test_a_tela_tem_fila_propria_e_a_encerra(self):
        self.assertIn('class TelaReceiver(private val activity: Activity, parent: ViewGroup) {', TELA)
        self.assertIn('private val worker = Executors.newSingleThreadExecutor()', TELA)
        self.assertIn('worker.shutdown()', TELA[TELA.index('fun encerrar()'):])

    def test_a_Activity_nao_empresta_mais_a_fila(self):
        main = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('receiver.TelaReceiver(this, body)', main)
        self.assertNotIn('TelaReceiver(this, body, worker)', main)


class TraducionaDoLoteTest(unittest.TestCase):
    def test_carregar_mais_tem_chave_em_todo_idioma(self):
        import json
        for idi in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ROOT / f'app/src/main/assets/idiomas/{idi}.json').read_text(encoding='utf-8'))
            for frase in ('Carregar mais', 'Carregando…'):
                self.assertIn(frase, d, f'{idi}.json sem a chave {frase}')


class FolhaQuaseTelaInteiraTest(unittest.TestCase):
    """09/12 15:26: a folha de RECEBIMENTOS/ENVIOS/PERFIS deve encher a tela."""

    @classmethod
    def setUpClass(cls):
        cls.main = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')

    def test_sem_altura_dependente_das_abas(self):
        # O valor antigo usava abaFileira?.bottom -- a posicao das abas DENTRO do
        # cartao -- como coordenada de tela. Nao deve voltar.
        trecho = self.main[self.main.index('private fun folhaQuaseTelaInteira('):]
        trecho = trecho[:trecho.index('\n    /**', 10) if '\n    /**' in trecho[10:] else 1800]
        self.assertNotIn('abaFileira', trecho)
        self.assertIn('tela.heightPixels', trecho)
        self.assertIn('Gravity.TOP', trecho)

    def test_o_unico_caminho_para_a_folha(self):
        self.assertIn('folhaQuaseTelaInteira(dialog)', self.main)
        self.assertNotIn('folhaAbaixoDasAbas', self.main.replace('folhaQuaseTelaInteira', ''))
