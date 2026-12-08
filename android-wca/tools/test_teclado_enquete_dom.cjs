// Teclado aberto, gatilho de resposta de enquete e o seletor de tarefas.
//
// Print de 08/12 (17:10): com o teclado na tela, a janela do catalogo de
// gatilhos ficava comprimida no alto (o campo de busca ia para baixo do
// teclado e a lista mostrava 5 itens). O gatilho "Resposta de enquete" nao
// pedia nada -- nem a pergunta, nem o titulo, nem qual resposta aciona -- e o
// seletor de tarefas podia ocupar mais a tela.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const RAIZ = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(RAIZ, 'app/src/main/assets/tarefas-editor.html'), 'utf8');
const css = html.slice(html.indexOf('<style>'), html.indexOf('</style>'));

// 1) CSS: janelas nao usam mais a altura encolhida pelo teclado.
assert.ok(/\.catalog-overlay[^{]*\{[^}]*--wca-vv:100vh/.test(css), 'sem a altura visivel do teclado');
assert.ok(/max-height:calc\(var\(--wca-vv\) - 1\.6rem\)/.test(css), 'janelas nao usam a altura visivel');
for (const seletor of ['.catalog-dialog', '.select-dialog', '.galeria-dialog', '.task-picker-dialog']) {
  assert.ok(new RegExp(seletor.replace('.', '\\.') + '[^{]*\\{[^}]*max-height:calc\\(var\\(--wca-vv\\)').test(css), seletor + ' sem altura do teclado');
}
// 2) Seletor de tarefas maior (quase a tela inteira).
const picker = /\.task-picker-dialog\{width:min\(100%,68rem\);max-width:(\d+)vw;max-height:(\d+)vh/.exec(css);
assert.ok(picker, 'faltou o bloco do seletor de tarefas');
assert.ok(Number(picker[1]) >= 96, 'seletor de tarefas ainda estreito');
assert.ok(Number(picker[2]) >= 94, 'seletor de tarefas ainda baixo');

// 3) DOM.
let salvos = [];
const dom = new JSDOM(html, {
  runScripts: 'dangerously',
  beforeParse(w) {
    w.FluxosBridge = { carregar() {}, salvar(x) { salvos.push(JSON.parse(x)); }, miniatura() {} };
    w.confirm = () => true;
  },
});
const w = dom.window;
w.iniciar();
w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos=[];atual.inicio=atual.etapas[0].id;render()");

// 3a) O teclado aberto move a janela, sem recoMPRIMIR: visualViewport simulado.
w.eval(`
  const vv={height:900,offsetTop:0,addEventListener(){},removeEventListener(){}};
  Object.defineProperty(window,'visualViewport',{value:vv,configurable:true});
  abrirCatalogo('adicionar');
`);
let fundo = w.document.querySelector('.catalog-overlay');
assert.ok(fundo, 'catalogo nao abriu');
w.eval("window.visualViewport.height=420;window.visualViewport.offsetTop=480;encaixarJanelas()");
fundo = w.document.querySelector('.catalog-overlay');
assert.equal(fundo.style.height, '420px', 'a janela precisa medir a area visivel, nao a encolhida pelo Android');
assert.equal(fundo.style.top, '480px', 'a janela precisa subir para nao ficar atras do teclado');
assert.equal(fundo.style.getPropertyValue('--wca-vv'), '420px', 'o CSS precisa saber a altura visivel');

// Sem teclado, a janela volta ao lugar.
w.eval("window.visualViewport.height=900;window.visualViewport.offsetTop=0;encaixarJanelas()");
fundo = w.document.querySelector('.catalog-overlay');
assert.equal(fundo.style.height, '900px');
assert.equal(fundo.style.top, '0px');
w.eval("fecharCatalogo()");

// 3b) Resposta de enquete: campos opcionais de pergunta, titulo e respostas.
const gatEnq = () => [...w.document.querySelectorAll('.catalog-item')].find(b => b.textContent.includes('Resposta de enquete'));
w.eval("abrirCatalogo('adicionar')");
gatEnq().click();
assert.equal(w.eval("atual.gatilhos.length"), 1);
assert.equal(w.eval("atual.gatilhos[0].tipo"), 'RESPONDIDA_ENQUETE');
w.eval("gatilhosExpandidos.add(atual.gatilhos[0]);render()");
const texto = () => w.document.body.textContent;
assert.ok(texto().includes('Pergunta da enquete (opcional)'), 'faltou a pergunta opcional');
assert.ok(texto().includes('Título da enquete (opcional)'), 'faltou o titulo opcional');
assert.ok(texto().includes('Resposta que aciona (opcional)'), 'faltou a resposta opcional');
assert.ok(texto().includes('Sem resposta marcada, qualquer voto na enquete aciona o perfil.'), 'faltou o aviso de vazio');

// Adiciona uma resposta aceita e confere o resumo.
w.eval("atual.gatilhos[0].enqueteOpcoes=['Manhã'];atual.gatilhos[0].enquetePergunta='café';render()");
assert.equal(w.eval("resumoGatilho(atual,atual.gatilhos[0])"), 'café · Manhã');
assert.ok(texto().includes('Respostas que acionam'));
assert.ok(texto().includes('USAR QUALQUER ENQUETE'));

// "Usar qualquer enquete" limpa os tres filtros.
w.eval("[...document.querySelectorAll('button')].find(b=>b.textContent==='USAR QUALQUER ENQUETE').click()");
assert.equal(w.eval("atual.gatilhos[0].enqueteOpcoes"), undefined);
assert.equal(w.eval("atual.gatilhos[0].enquetePergunta"), undefined);
assert.equal(w.eval("resumoGatilho(atual,atual.gatilhos[0])"), 'qualquer resposta');

// 3c) Salvar leva os filtros para o app (gatilho unico vira pergunta|titulo|respostas).
w.eval("atual.nome='Perfil enquete';atual.gatilhos=[{tipo:'RESPONDIDA_ENQUETE',comparacao:'IGUAL',texto:'',formatos:[],enquetePergunta:'café',enqueteTitulo:'',enqueteOpcoes:['Manhã','Noite']}]");
w.eval('validar(atual)');
w.eval('salvar()');
const salvo = salvos[salvos.length - 1].fluxos[0];
assert.ok(salvo, 'perfil nao foi salvo');
assert.equal(salvo.gatilhos[0].enquetePergunta, 'café');
assert.deepEqual(salvo.gatilhos[0].enqueteOpcoes, ['Manhã', 'Noite']);
assert.equal(salvo.gatilho, 'café||Manhã;Noite', 'o formato antigo precisa levar os filtros: ' + salvo.gatilho);
assert.equal(salvo.tipoGatilho, 'RESPONDIDA_ENQUETE');

// 3d) Perfil antigo (campo unico) volta para os campos separados.
w.eval("migrarGatilhos({tipoGatilho:'RESPONDIDA_ENQUETE',gatilho:'café|Enquete do dia|Manhã;Tarde'})");
assert.deepEqual(JSON.parse(w.eval("JSON.stringify((()=>{const f={tipoGatilho:'RESPONDIDA_ENQUETE',gatilho:'café|Enquete do dia|Manhã;Tarde'};migrarGatilhos(f);return f.gatilhos[0]})())")),
  { tipo: 'RESPONDIDA_ENQUETE', comparacao: 'IGUAL', texto: '', formatos: [], enquetePergunta: 'café', enqueteTitulo: 'Enquete do dia', enqueteOpcoes: ['Manhã', 'Tarde'] });

dom.window.close();
console.log('Teclado, resposta de enquete e seletor de tarefas OK');
