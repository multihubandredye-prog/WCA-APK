const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const d=new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8'),{runScripts:'dangerously',beforeParse(w){w.FluxosBridge={carregar(){}};w.confirm=()=>true;w.scrollTo=()=>{}}}),w=d.window;
w.iniciar();w.eval("atual.atendimento=true;render()");
// 11/12, 08:34 (GIF do AutoResponder): a tela principal e' a LISTA de cards curtos; o corpo da
// regra (e o abrir/fechar dele) existe na TELA da regra, aberta ao tocar no card.
assert.equal(w.document.querySelectorAll('.rule-row').length,1,'a lista nao mostra a regra do perfil: '+w.document.querySelectorAll('.rule-row').length);
assert(!w.document.querySelector('.regra-topo'),'a tela principal nao deveria ser a tela de uma regra');
w.document.querySelector('.rule-row').click();
assert(w.document.querySelector('.regra-topo'),'tocar no card nao abriu a tela da regra');
let alternar=w.document.querySelector('section .stage-toggle'),conteudo=w.document.querySelector('section .stage-content');
assert(alternar&&conteudo,'a tela da regra nao tem cabecalho fechavel');
assert(!conteudo.hidden,'a tela da regra abriu com o corpo escondido');
alternar.click();assert.equal(alternar.getAttribute('aria-expanded'),'false');assert(conteudo.hidden,'tocar no titulo nao fechou a regra');
w.eval('render()');assert(w.document.querySelector('section .stage-content').hidden,'o fechamento nao sobreviveu ao render');
w.document.querySelector('section .stage-toggle').click();assert(!w.document.querySelector('section .stage-content').hidden,'nao reabriu');
// voltar para a lista e criar pela porta: a lista ganha o card curto, e nada de corpo de regra na raiz
w.document.querySelector('.btn-voltar').click();
assert(!w.document.querySelector('.regra-topo'),'voltar nao devolveu a tela de regras');
assert.equal(w.document.querySelectorAll('section .stage-content').length,0,'a lista desenhou o corpo de uma regra');
w.document.querySelector('.rules-gate').click();w.document.querySelector('.tela-menu .criar-regras').click();w.document.querySelector('.tm-close').click();
assert.equal(w.document.querySelectorAll('.rule-row').length,2,'a porta nao criou o segundo card da lista');
assert.equal(w.eval('atual.etapas.length'),2);
w.document.querySelectorAll('.rule-row')[1].click();
assert(w.document.querySelector('.regra-topo'),'o card criado nao abriu');
assert.equal(w.eval('rotaRegras.length'),1,'a rota deveria ter um degrau so: '+w.eval('JSON.stringify(rotaRegras)'));
d.window.close();console.log('Lista de regras, tela da regra e estado de fechamento OK');
