const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.FluxosBridge={carregar(){}}}}),w=d.window;
// saída animada: fundo some e cartão reduz; remoção só no fim
w.iniciar();w.voltarEditor();w.eval('atual.atendimento=true;render()');
w.document.querySelector('[aria-label="REMOVER MENU"]').click();
const overlay=w.document.querySelector('.remove-overlay');let anim,animCartao;
overlay.animate=()=>anim={};
w.document.querySelector('.remove-overlay .exit-dialog').animate=()=>animCartao={};
w.document.querySelector('.remove-overlay button').click();
assert(overlay.isConnected);assert.equal(overlay.style.pointerEvents,'none');
assert.equal(typeof anim.onfinish,'function');assert(animCartao);
anim.onfinish();assert(!overlay.isConnected);assert.equal(w.eval('atual.etapas.length'),1);
// movimento reduzido e chave do app: remoção imediata, sem animação
w.eval('atual.atendimento=true;render()');
w.document.querySelector('[aria-label="REMOVER MENU"]').click();
w.wcaAnimacoes=false;w.document.querySelector('.remove-overlay button').click();
assert(!w.document.querySelector('.remove-overlay'));w.wcaAnimacoes=true;
// transição de telas: seletor de tarefas e seletor de contatos
w.eval('abrirSeletorTarefa(atual.etapas[0])');
assert(w.document.querySelector('.task-picker-overlay'));
assert(w.document.querySelector('.task-picker-overlay .task-picker-dialog'));
assert(w.document.querySelector('.task-picker-grid'));
assert.equal(w.document.querySelectorAll('.task-picker-tile').length,32);
assert.equal(w.document.querySelector('#app').dataset.modo,'editor');
w.voltarEditor();assert(!w.document.querySelector('.task-picker-overlay'));
w.eval("seletor={id:'t',device:'d',tipos:['contatos'],aba:'contatos',consulta:'',mostrados:100,totalFiltrado:0,selecionados:new Set(),carregando:{},erros:{},limite:10,retornoY:0};render()");
assert.equal(w.document.querySelector('#app').dataset.modo,'conversas');
assert(w.document.querySelector('.picker-card'));
// ajuda usa bolha dentro do detalhe (a regra details[open] é conferida no CSS abaixo)
w.eval('seletor=null;render()');
assert(w.document.querySelector('details.help>.help-bubble'));
// cobertura das regras no CSS/JS: entrada, cascata, pastilhas e saída do cartão
for(const regra of ['.task-picker-grid{animation:wca-cartao-entrada','.task-picker-tile{animation:wca-cartao-entrada',
'.task-picker-grid>.task-picker-tile:nth-child(2){animation-delay:.05s','.task-picker-overlay{position:fixed','.task-picker-overlay>.task-picker-dialog','.picker-card{animation:wca-cartao-entrada',
'details[open]>.help-bubble{animation:wca-cartao-entrada','.catalog-icon{display:grid;place-items:center',
'.catalog-dialog>input{margin-bottom:1.4rem}','.trigger-icon{display:grid;place-items:center',
"transform:'translateY(1.4rem) scale(.55)'","{duration:480,easing:'ease-out'}",'no.firstElementChild'])assert(html.includes(regra),regra);
assert.equal(w.document.querySelectorAll('.catalog-overlay').length,0);
// abertura por WAAPI: o WebView do aparelho nao toca a animacao CSS de entrada
assert(html.includes('function animarEntrada'),'helper animarEntrada');
for(const trecho of ["animarEntrada(fundo,'janela');\n  const primeiro=card.querySelector('.task-picker-tile')",
 "document.body.append(fundo);animarEntrada(fundo,'janela');renderListaCatalogoGatilhos()",
 "if(painelTarefaNova===a)painel.dataset.tarefaNova='1'",
 "novo.removeAttribute('data-tarefa-nova');animarEntrada(novo)"])assert(html.includes(trecho),trecho);
const chamadas=[];
w.Element.prototype.animate=function(){chamadas.push(this.className);return{}};
// 11/12: o editor abre na TELA DAS REGRAS — um card curto por regra, sem os palcos do
// formulario inteiro. Sem entrar no card, o painel novo nem chega ao DOM, entao a
// animacao so' pode ser cobrada depois do toque na linha, que e' o caminho real. abrirRegra
// e' local do render(): o toque tem de vir da fila, nao de um eval.
const linha=w.document.querySelector('.rule-row');assert(linha,'editor sem a fila de regras');
linha.click();
assert(w.document.querySelector('.stage-content'),'tocar na linha nao abriu o card da regra');
w.eval('abrirSeletorTarefa(atual.etapas[0])');
assert(chamadas.includes('task-picker-overlay'),'fundo do seletor animado');
assert(chamadas.includes('task-picker-dialog'),'cartao do seletor animado');
chamadas.length=0;
const antes=w.eval('seletorTarefa.acoes.length');
[...w.document.querySelectorAll('.task-picker-tile')][0].click();
assert.equal(w.eval('atual.etapas[0].acoes.length'),antes+1);
assert(chamadas.includes('task-panel'),'painel novo animado: ' + JSON.stringify(chamadas));
assert(!w.document.querySelector('.task-panel[data-tarefa-nova]'),'marca consumida');
chamadas.length=0;w.eval('render()');
assert.equal(chamadas.length,0,'re-render nao reanima');
w.wcaAnimacoes=false;chamadas.length=0;
w.eval("painelTarefaNova=atual.etapas[0].acoes[1];render()");
w.eval('fecharSeletorTarefa()');
assert.equal(chamadas.length,0,'chave do app desliga a animacao');
w.wcaAnimacoes=true;
d.window.close();console.log('Abertura e fechamento animados em todas as janelas OK');
