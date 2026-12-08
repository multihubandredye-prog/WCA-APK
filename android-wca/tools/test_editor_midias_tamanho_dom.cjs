// Editor de perfis: janelas de midia no tamanho da tela, previa legivel e o
// "A cada" da faixa de horario DESMARCADO por padrao.
//
// Print de 08/12 (16:44): a janela "Midias da tarefa" ocupava ~60% da tela e a
// legenda cabia numa linha; a imagem ampliada usava a miniatura de 240px
// esticada (borrada) e ficava em cima do botao FECHAR; e a faixa de horario
// abria com "A cada" marcado, repetindo o envio de hora em hora sem querer.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const RAIZ = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(RAIZ, 'app/src/main/assets/tarefas-editor.html'), 'utf8');
const css = html.slice(html.indexOf('<style>'), html.indexOf('</style>'));

// 1) Janelas de trabalho grandes (quase a tela toda) e sem teto de 46rem.
// 1a) TAREFAS SALVAS tambem acompanha a tela (era 46rem x 82vh: cabiam duas
// linhas). A conta e feita no arquivo da aba ENVIOS, onde a janela existe.
const avulsasCss = (() => {
  const a = fs.readFileSync(path.join(RAIZ, 'app/src/main/assets/tarefas-avulsas.html'), 'utf8');
  return a.slice(a.indexOf('<style>'), a.indexOf('</style>'));
})();
const salvos = /\.salvos-dialog\{\s*width:min\(100%,([0-9]+)rem\);\s*max-width:([0-9]+)vw;\s*(?:min-height:([0-9]+)vh;\s*)?max-height:([0-9]+)vh/.exec(avulsasCss);
assert.ok(salvos, 'faltou o bloco de tamanho de .salvos-dialog');
assert.ok(Number(salvos[1]) >= 90, 'TAREFAS SALVAS ainda estreita: ' + salvos[1] + 'rem');
assert.ok(Number(salvos[2]) >= 94, 'TAREFAS SALVAS ainda nao usa a largura da tela: ' + salvos[2] + 'vw');
assert.ok(Number(salvos[3] || 0) >= 60, 'TAREFAS SALVAS pode encolher demais com poucos envios: ' + salvos[3] + 'vh');
assert.ok(Number(salvos[4]) >= 88, 'TAREFAS SALVAS ainda baixa: ' + salvos[4] + 'vh');
assert.ok(/\.salvos-lista\{[^}]*flex:1/.test(avulsasCss), 'a lista de envios precisa rolar dentro da janela');

// 1b) O seletor de tarefas com 2 colunas (3 colunas quebravam o texto) e com a
// barra de rolagem desenhada fora da grade -- ela encostava nos cartoes da direita.
assert.ok(/\.task-picker-grid\{display:grid;grid-template-columns:repeat\(2,/.test(css), 'o seletor de tarefas ficou com 3 colunas de novo');
assert.ok(/\.task-picker-corpo\{[^}]*overflow-y:auto/.test(css), 'a lista do seletor precisa rolar dentro da janela');
assert.ok(/\.task-picker-corpo\{[^}]*scrollbar-gutter:stable/.test(css), 'a barra de rolagem precisa ter canaleta propria');
assert.ok(/\[hidden\]\{display:none!important\}/.test(css), 'item escondido continua ocupando lugar na grade');
assert.ok(/\.task-picker-dialog\{[^}]*overflow:hidden/.test(css), 'quem rola e o corpo do seletor, nao a janela');
// A janela do seletor abre por cima das outras e o texto novo fica visivel.
assert.ok(/\.task-picker-overlay\{position:fixed;inset:0;z-index:1500/.test(css), 'seletor precisa abrir acima das outras janelas');

for (const seletor of ['.galeria-overlay>.galeria-dialog', '.catalog-dialog', '.select-dialog', '.task-picker-dialog']) {
  const re = new RegExp(seletor.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\{[^}]*\\}');
  // O seletor pode ter mais de um bloco (tema, animacao...): vale o de tamanho.
  const blocos = [...css.matchAll(new RegExp(seletor.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\{[^}]*\\}', 'g'))].map(m => m[0]);
  assert.ok(blocos.length, 'faltou o bloco de ' + seletor);
  const tamanho = blocos.find(b => /max-height/.test(b));
  assert.ok(tamanho, seletor + ' sem bloco de tamanho');
  assert.ok(!/46rem|42rem|80vw/.test(tamanho), seletor + ' continua estreita: ' + tamanho.slice(0, 90));
  // Cada janela continua com a altura da tela; a do seletor de tarefas passou a
  // 94vh e a do catalogo/selecao, 88vh.
  assert.ok(/max-height:(88|94)vh/.test(tamanho), seletor + ' sem altura de tela');
  assert.ok(/68rem/.test(tamanho), seletor + ' sem largura ampliada');
}
// Corpo da galeria rola por dentro, entao a janela pode ser alta.
assert.ok(/\.galeria-list[^{]*\{[^}]*flex:1/.test(css), 'a lista de midias precisa rolar dentro da janela');
// Miniatura do cartao e caixa de legenda maiores.
assert.ok(/\.image-preview-card img\{[^}]*width:13rem/.test(css), 'miniatura pequena demais');
assert.ok(/\.image-preview-card textarea\{[^}]*min-height:9rem/.test(css), 'caixa de legenda pequena demais');
// Previa: a imagem ocupa o espaco e nao encosta no botao.
assert.ok(/\.image-view-overlay \.image-view-media\{[^}]*flex:1/.test(css), 'previa sem area propria');
assert.ok(/\.image-view-overlay img\{[^}]*max-height:100%/.test(css), 'previa limitada a 72vh');

// 2) Comportamento no DOM.
let salvosJson = [];
const dom = new JSDOM(html, {
  runScripts: 'dangerously',
  beforeParse(w) {
    const previas = [];
    w.FluxosBridge = {
      carregar() {}, salvar(x) { salvosJson.push(JSON.parse(x)); },
      miniatura() {}, previa(token) { previas.push(token); },
    };
    w.__previas = previas;
    w.confirm = () => true;
  },
});
const w = dom.window;
w.iniciar();
w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.etapas=[{id:'e1',acoes:[],opcoes:[]}];atual.inicio='e1';atual.tipoGatilho='EVENTO';atual.gatilhos=[];atual.gatilhos.push({tipo:'TEXTO',texto:'oi'});render()");

// 2a) "A cada" desmarcado ao expandir a faixa de horario.
w.eval("atual.horarioAtivo=true;atual.intervaloFaixaMin=undefined;janelaExpandida=true;render()");
const rotulos = [...w.document.querySelectorAll('label')].filter(l => l.textContent.trim() === 'A cada');
assert.ok(rotulos.length, 'faltou o A cada');
const caixa = rotulos[0].querySelector('input[type=checkbox]');
assert.ok(caixa, 'o A cada precisa de caixa');
assert.equal(caixa.checked, false, 'A cada nao pode abrir marcado');

// Um perfil que JA' tem repeticao salva continua aparecendo marcado.
w.eval("atual.intervaloFaixaMin=60;render()");
const rotulos2 = [...w.document.querySelectorAll('label')].filter(l => l.textContent.trim() === 'A cada');
assert.equal(rotulos2[0].querySelector('input[type=checkbox]').checked, true, 'repeticao salva precisa continuar marcada');

// 2b) Previa: imagem grande pedida ao aplicativo e o toque na imagem nao fecha.
w.eval("cacheMiniaturas['a'.repeat(32)]='data:image/jpeg;base64,AA';abrirPreviaMidia(cacheMiniaturas['a'.repeat(32)],'foto','a'.repeat(32))");
const overlay = w.document.querySelector('.image-view-overlay');
assert.ok(overlay, 'previa nao abriu');
assert.ok(overlay.querySelector('img'), 'faltou a imagem');
assert.equal(overlay.querySelector('img').dataset.previa, 'a'.repeat(32), 'a previa precisa pedir a imagem grande');
assert.ok(w.__previas.includes('a'.repeat(32)), 'o aplicativo nao foi chamado para a imagem grande');
overlay.querySelector('img').click();
assert.ok(w.document.querySelector('.image-view-overlay'), 'tocar na imagem nao pode fechar a previa');
w.eval("previaRecebida('a'.repeat(32),'BB')");
assert.match(overlay.querySelector('img').src, /BB$/, 'a imagem grande nao substituiu a miniatura');
overlay.click();
assert.ok(!w.document.querySelector('.image-view-overlay'), 'tocar no fundo precisa fechar');

// 3) A aba ENVIOS usa os mesmos dialogos: confere a largura ampliada e o helper.
const avulsas = fs.readFileSync(path.join(RAIZ, 'app/src/main/assets/tarefas-avulsas.html'), 'utf8');
assert.ok(/\.galeria-overlay>\.galeria-dialog\{width:min\(100%,68rem\);max-height:88vh/.test(avulsas), 'galeria da aba ENVIOS continua estreita');
assert.ok(/\.select-dialog\{width:min\(100%,68rem\)/.test(avulsas), 'seletor da aba ENVIOS continua estreito');
assert.ok(/function abrirPreviaMidia\(endereco,alt,token\)/.test(avulsas), 'aba ENVIOS sem a previa grande');
assert.ok(/function previaRecebida\(/.test(avulsas), 'aba ENVIOS sem o retorno da imagem grande');
// As duas telas pedem a imagem grande ao aplicativo.
for (const fonte of [html, avulsas]) {
  assert.ok(/ponte\.previa\(token\)/.test(fonte), 'sem chamada a previa');
}

dom.window.close();
console.log('Editor: janelas grandes, previa legivel e A cada desmarcado OK');
