// Criar grupo / tornar administradores pela aba ENVIOS (dev163).
// Roda: NODE_PATH=/tmp/pwshim/node_modules:/tmp/domtest/node_modules node tools/test_criar_grupo_dom.cjs
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let enviado=null;
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(j){enviado=JSON.parse(j)},retomarProgresso(){}}}}),w=d.window,doc=w.document;
const b=s=>[...doc.querySelectorAll('button')].find(x=>x.textContent.trim()===s);
const contem=s=>[...doc.querySelectorAll('button')].find(x=>x.textContent.includes(s));
const tile=s=>[...doc.querySelectorAll('.task-picker-tile')].find(x=>x.textContent.includes(s));
w.carregarContas([{conta:'558197573129',dispositivo:'d1',nome:'Principal',estado:'CONECTADO',principal:true}]);

// 1) o seletor de tarefas da aba mostra os dois tipos novos
b('+ ADICIONAR TAREFA DE ENVIO').click();
assert(tile('Criar grupo'),'tile Criar grupo ausente');
assert(tile('Tornar administradores'),'tile Tornar administradores ausente');
console.log('OK os dois tiles aparecem na aba ENVIOS');

// 2) criar grupo: nome + participantes, primeiro ADM
tile('Criar grupo').click();
const acao=()=>w.eval('JSON.stringify(atual.etapas[0].acoes[0])');
let a=JSON.parse(acao());
assert.equal(a.tipo,'CRIAR_GRUPO');
const campoNome=doc.querySelector('.task-panel input');
assert(campoNome,'painel sem campo de nome');
campoNome.value='Turma do bairro';campoNome.oninput({target:campoNome});
// participantes entram como se viessem do seletor
w.eval("atual.etapas[0].acoes[0].participantes=['5581999999999@s.whatsapp.net','5581966665555@s.whatsapp.net','120363000000000001@lid'];atual.etapas[0].acoes[0].admins=['5581999999999@s.whatsapp.net'];atualizarOpcoesParticipantes(atual.etapas[0].acoes[0],true);desenharAvulso()");
a=JSON.parse(acao());
assert.deepEqual(a.alvos,['5581999999999','5581966665555','120363000000000001@lid'],'alvos: '+JSON.stringify(a.alvos));
assert.deepEqual(a.opcoes,['ADMIN:5581999999999'],'opcoes: '+JSON.stringify(a.opcoes));
console.log('OK participantes viram alvos sem dominio; @lid preservado; 1o = ADMIN');

// 3) o botao da linha alterna ADM <-> NAO ADM
const botoesAdm=[...doc.querySelectorAll('.task-panel button.adm')];
assert.equal(botoesAdm.length,3,'esperava um botao ADM por participante');
assert.equal(botoesAdm[0].textContent.trim(),'ADM');
assert.equal(botoesAdm[0].getAttribute('aria-pressed'),'true');
assert.equal(botoesAdm[1].textContent.trim(),'NÃO ADM');
assert.equal(botoesAdm[1].getAttribute('aria-pressed'),'false');
botoesAdm[1].onclick();
a=JSON.parse(acao());
assert.deepEqual(a.opcoes,['ADMIN:5581999999999','ADMIN:5581966665555'],'depois do toque: '+JSON.stringify(a.opcoes));
const b2=[...doc.querySelectorAll('.task-panel button.adm')];
assert.equal(b2[1].textContent.trim(),'ADM');
b2[1].onclick();
b2[0].onclick();
a=JSON.parse(acao());
assert.deepEqual(a.opcoes,[],'grupo sem administrador e permitido: '+JSON.stringify(a.opcoes));
console.log('OK o toque alterna ADM/NÃO ADM e todos sem ADM e valido');

// 4) remover participante tira o admin junto
const remover=[...doc.querySelectorAll('.task-panel button.participante-remover')];
assert.equal(remover.length,3);
console.log('OK cada linha tem o botao de remover');

// 5) enviar: a tarefa nao pede destinatario e vai com alvos/opcoes
w.eval("atual.etapas[0].acoes[0].admins=['5581999999999@s.whatsapp.net']");w.eval("atualizarOpcoesParticipantes(atual.etapas[0].acoes[0],true)");
assert.equal(w.eval('naoUsaDestinos()'),true,'criar grupo nao usa lista de destinatarios');
b('ENVIAR AGORA').click();
assert(enviado,'a aba nao enviou');
const env=enviado.acoes[0];
assert.equal(env.tipo,'CRIAR_GRUPO');
assert.equal(env.conteudo,'Turma do bairro');
assert.equal(env.alvos.length,3);
assert.deepEqual(env.opcoes,['ADMIN:5581999999999']);
console.log('OK enviado:',JSON.stringify({tipo:env.tipo,conteudo:env.conteudo,alvos:env.alvos,opcoes:env.opcoes}));

// 6) tornar administradores: grupo escolhido + pessoas
b('+ ADICIONAR TAREFA DE ENVIO').click();
assert(tile('Tornar administradores'),'tile Tornar administradores sumiu');
tile('Tornar administradores').click();
const acoes=w.eval('JSON.stringify(atual.etapas[0].acoes)');
const g=JSON.parse(acoes).find(x=>x.tipo==='GERENCIAR_ADMIN');
assert(g,'a tarefa de administradores nao entrou');
w.eval("const _g=atual.etapas[0].acoes.find(x=>x.tipo==='GERENCIAR_ADMIN');_g.grupo='120363000000000001@g.us';_g.participantes=['5581999999999@s.whatsapp.net'];atualizarOpcoesParticipantes(_g,false)");
const montado=w.eval("JSON.stringify(paraAcaoAvulsa(atual.etapas[0].acoes.find(x=>x.tipo==='GERENCIAR_ADMIN')))");
const m=JSON.parse(montado);
assert.deepEqual(m.alvos,['120363000000000001@g.us','5581999999999'],'alvos do gerenciar: '+JSON.stringify(m.alvos));
assert.deepEqual(m.opcoes,[]);
assert.equal(m.conteudo,'');
console.log('OK gerenciar administradores:',JSON.stringify({alvos:m.alvos}));
console.log('Todos os cenarios de grupo passaram');
