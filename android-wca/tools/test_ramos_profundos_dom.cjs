/*
 * Vinte niveis de submenu continuam sendo uma pilha de cards (print de 10/12, 21:55).
 *
 * O defeito que a pessoa mostrou: "o icone demais para ir adicionando vai criando por cima do
 * outro e ta muito confuso". No desenho antigo cada nivel era desenhado DENTRO da linha da
 * opcao com 3,6rem de recuo -- no fundo da arvore sobrava meia tela para os campos. No desenho
 * novo (jeito do AutoResponder) cada nivel e' um painel e cada card e' um item da pilha, com
 * um + so por card. Isto aqui monta 20 niveis e confere a pilha de verdade, executando a pagina.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html', 'utf8');
const d = new JSDOM(html, {
  runScripts: 'dangerously',
  beforeParse(w) { w.FluxosBridge = { carregar() {}, salvar() {} }; w.confirm = () => true; w.scrollTo = () => {} }
}), w = d.window;
w.iniciar();
w.eval("atual.conta='1';atual.dispositivo='d';atual.gatilhos[0].texto='x';atual.atendimento=true;blocosAbertos.add(atual.etapas[0]);render()");

// sempre o + mais fundo: cada card novo abre com o proprio submenu no fim do documento
const PROFUNDIDADE = 20;
for (let n = 0; n < PROFUNDIDADE; n++) {
  const botoes = [...w.document.querySelectorAll('[data-add-regra]')];
  assert.equal(botoes.length, n + 1, 'na nivel ' + n + ' havia(m) ' + botoes.length + ' botoes de +');
  botoes[0].click();  // o + do card mais fundo e' o primeiro da pagina: o do pai vem depois
}
w.eval("render()");

assert.equal(w.eval('atual.etapas.length'), PROFUNDIDADE + 1, 'etapas: ' + w.eval('atual.etapas.length'));
assert.equal(w.document.querySelectorAll('.submenu-panel').length, PROFUNDIDADE + 1,
  'um painel de submenu por card, inclusive o da raiz');
assert.equal(w.document.querySelectorAll('section.branch-node').length, PROFUNDIDADE);
// 10/12, 23:05: nao existe card de opcao separado: o card da regra ja e' o item do submenu
assert.equal(w.document.querySelectorAll('.submenu-card').length, 0,
  'voltou o card de opcao duplicando o card da regra');

// a profundidade real da arvore: o ultimo card tem PROFUNDIDADE paineis acima dele
const fundos = [...w.document.querySelectorAll('section.branch-node')];
const maisFundo = fundos[fundos.length - 1];
let dor = 0, x = maisFundo.parentElement;
while (x) { if (x.classList && x.classList.contains('submenu-panel')) dor++; x = x.parentElement; }
assert.equal(dor, PROFUNDIDADE, 'a pilha so' + ' desceu ' + dor + ' paineis');

// aninhamento de verdade, nivel a nivel: cada card mora no painel do card anterior
for (let n = 1; n < fundos.length; n++)
  assert.equal(fundos[n].parentElement, fundos[n - 1].querySelector(':scope > .stage-content > .submenu-panel'),
    'o nivel ' + (n + 1) + ' nao esta dentro do nivel ' + n);

// cada nivel continua dizendo onde esta: a linha do caminho e' do card, nao do cabecalho
assert(w.document.querySelectorAll('.branch-path').length >= PROFUNDIDADE,
  'trilhas: ' + w.document.querySelectorAll('.branch-path').length);
const niveis = [...w.document.querySelectorAll('.branch-path b')].map(x => x.textContent);
assert(niveis.includes('Nível ' + PROFUNDIDADE), 'faltou o nivel mais fundo: ' + niveis.slice(-3).join(' | '));

// numeracao sem colisao em 21 cards
const titulos = [...w.document.querySelectorAll('.stage-toggle h2, .stage-toggle h3')].map(x => x.textContent.trim());
assert.equal(titulos.length, PROFUNDIDADE + 1);
assert.equal(new Set(titulos).size, titulos.length, 'numeros repetidos: ' + titulos.join(' | '));

// um + por card, em nenhum lugar dois botoes de adicionar na mesma linha
const duplicados = [...w.document.querySelectorAll('.submenu-panel')]
  .filter(p => p.querySelectorAll(':scope > [data-add-regra]').length !== 1).length;
assert.equal(duplicados, 0, 'painéis sem exatamente um +: ' + duplicados);

d.window.close();
console.log('Submenu: ' + PROFUNDIDADE + ' niveis em pilha, um + por card, sem card dentro de linha OK');
