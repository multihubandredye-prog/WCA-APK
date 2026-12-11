/*
 * 20 regras uma dentro da outra, por TELAS (GIF de 11/12, 08:34).
 *
 * O problema que esta guarda fecha: no desenho antigo, cada nivel custava ~14px de largura e, com
 * 20 niveis abertos na mesma pagina, sobravam 55px para escrever. Agora cada regra e' uma tela: o
 * card de dentro e' uma linha curta que abre a tela da proxima regra. Descer 20 niveis nao pode
 * encolher nada, e subir tem de devolver a lista.
 *
 * A largura de verdade e' medida no navegador real por tools/test_arvore_navegador.cjs e
 * tools/provar_cards_menu.py; aqui fica a estrutura (uma tela = um corpo de regra).
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const d = new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html', 'utf8'), {
  runScripts: 'dangerously',
  beforeParse(w) { w.FluxosBridge = { carregar() {}, salvar() {} }; w.confirm = () => true; w.scrollTo = () => {} }
}), w = d.window;
w.iniciar();
w.eval("atual.conta='1';atual.dispositivo='d';atual.gatilhos[0].texto='x';atual.atendimento=true;render()");

const PROFUNDIDADE = 20;
const titulos = [];
w.document.querySelector('.rule-row').click();          // tela da Regra 1
titulos.push(w.document.querySelector('.regra-titulo strong').textContent.trim());
for (let n = 0; n < PROFUNDIDADE; n++) {
  const b = w.document.querySelector('.submenu-panel > [data-add-regra]');
  assert(b, 'a tela do nivel ' + n + ' nao tem o + de criar card dentro');
  b.click();
  const rows = w.document.querySelectorAll('.submenu-panel > .rule-row');
  assert.equal(rows.length, 1, 'a tela do nivel ' + n + ' criou mais de um card: ' + rows.length);
  rows[0].click();
  titulos.push(w.document.querySelector('.regra-titulo strong').textContent.trim());
  const linha = [...w.document.querySelectorAll('.stage-content label')].find((x) => x.textContent.trim() === 'Receber');
  assert(linha, 'o nivel ' + (n + 1) + ' nao abriu o proprio campo Receber');
  linha.nextElementSibling.value = String(n + 1);
  linha.nextElementSibling.dispatchEvent(new w.Event('input', { bubbles: true }));
}

assert.equal(w.eval('atual.etapas.length'), PROFUNDIDADE + 1, 'etapas: ' + w.eval('atual.etapas.length'));
assert.equal(w.eval('rotaRegras.length'), PROFUNDIDADE + 1, 'a rota nao desceu os 20 degraus');
// UMA tela = UM corpo de regra: nao existe mais pilha de 20 niveis na pagina
assert.equal(w.document.querySelectorAll('.stage-content').length, 1, 'mais de um corpo de regra na tela');
assert.equal(w.document.querySelectorAll('.submenu-panel').length, 1, 'mais de uma secao de submenu na tela');
assert.equal(w.document.querySelectorAll('.submenu-card').length, 0, 'voltou card de opcao');
// o ultimo card ainda se numera e diz onde esta -- mas o numero e' do PAI, nao da lista de etapas:
// uma cadeia de 21 telas com um card em cada diz Regra 1 > Opcao 1 > Submenu 1 > Submenu 1...
const titulo = w.document.querySelector('.regra-titulo strong').textContent.trim();
assert.equal(titulo, 'Submenu 1', 'o card mais fundo nao herdou o escopo do pai: ' + titulo);
assert(!/^Regra 2[01]/.test(titulo), 'o numero voltou a continuar a contagem global: ' + titulo);
assert.deepEqual(titulos.slice(0, 4), ['Regra 1', 'Opção 1', 'Submenu 1', 'Submenu 1'],
  'a sequencia de titulos das primeiras telas: ' + JSON.stringify(titulos.slice(0, 4)));
const sub = w.document.querySelector('.regra-titulo .branch-path').textContent;
assert(sub.includes('Nível ' + (PROFUNDIDADE + 1)), 'a tela nao diz o nivel: ' + sub);
assert(sub.includes('Regra 1') && sub.includes('›'), 'a trilha nao cita o caminho: ' + sub);
// o fundo da arvore comeca vazio: um + e a dica, nenhuma linha curta
assert(w.document.querySelector('.submenu-panel > [data-add-regra]'), 'o fundo nao tem + para continuar');
assert.equal(w.document.querySelectorAll('.submenu-panel > .rule-row').length, 0, 'o fundo ja tinha card de dentro');
assert(w.document.querySelector('.submenu-panel p.muted'), 'o card vazio nao diz como comecar');
// e o Receber deste card e a resposta que o pai espera do cliente
assert.equal([...w.document.querySelectorAll('.op-vinculo input')][0].value, String(PROFUNDIDADE),
  'o Receber do fundo nao e a resposta da opcao do pai');

// subir tudo: 21 degraus de voltar devolvem a tela de regras, com um card de raiz so
let degraus = 0;
while (w.document.querySelector('.btn-voltar')) { w.document.querySelector('.btn-voltar').click(); degraus++; }
assert.equal(degraus, PROFUNDIDADE + 1, 'o voltar subiu ' + degraus + ' de ' + (PROFUNDIDADE + 1));
assert.equal(w.document.querySelectorAll('.rule-row').length, 1, 'a lista nao voltou a ter um card de raiz');
assert.equal(w.document.querySelectorAll('.stage-content').length, 0, 'a lista desenhou corpo de regra');
assert.equal(w.eval('rotaRegras.length'), 0, 'a rota nao esvaziou');

// e a cadeia continua intacta nos dados: cada card aponta para o proximo
const cadeia = w.eval(`(() => {let e=atual.etapas.find(x=>x.id===atual.inicio);const ids=[];while(e){ids.push(e.id);const o=(e.opcoes||[])[0];e=o?atual.etapas.find(x=>x.id===o.destino):null}return ids})()`);
assert.equal(cadeia.length, PROFUNDIDADE + 1, 'a cadeia salva tem ' + cadeia.length + ' cards');

d.window.close();
console.log('Submenu: 20 regras por tela, um corpo por tela, voltar ate a lista OK');
