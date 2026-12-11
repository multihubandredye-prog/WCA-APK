const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
let sent=[],confirmed=true;const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>confirmed;w.FluxosBridge={carregar(){},salvar(s){sent.push(JSON.parse(s))},execucaoDisponivel(){return true},execucaoAutorizada(){return false},definirExecucao(){return true}};}});
const w=dom.window,find=t=>[...w.document.querySelectorAll('button')].find(b=>b.textContent===t);
w.iniciar();w.voltarEditor();find('+ ADICIONAR TAREFA DE ENVIO').click();w.document.querySelectorAll('.task-picker-tile')[0].click();find('+ ADICIONAR TAREFA DE ENVIO').click();w.document.querySelectorAll('.task-picker-tile')[1].click();
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaTexto.categoria'),'');assert.equal(w.eval('atual.etapas[0].acoes[1].tarefaTexto.citarMensagem'),true);
assert(![...w.document.querySelectorAll('select')].some(s=>[...s.options].some(o=>o.value==='IMAGEM') && [...s.options].some(o=>o.value==='TEXTO') && [...s.options].every(o=>['IMAGEM','TEXTO','AUDIO','VIDEO','ENQUETE'].includes(o.value))));
const forwarded=[...w.document.querySelectorAll('.forward-option input')];assert.equal(forwarded.length,2);forwarded[0].click();forwarded[1].click();assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaTexto.encaminhada'),true);assert.equal(w.eval('atual.etapas[0].acoes[1].tarefaTexto.encaminhada'),true);
w.eval("atual.conta='5511999999999';atual.dispositivo='d1';atual.gatilhos[0].texto='oi';atual.etapas[0].acoes[0].conteudo='a';atual.etapas[0].acoes[1].conteudo='b';salvar()");assert.equal(sent[0].fluxos[0].etapas[0].acoes[0].tarefaTexto.encaminhada,true);assert.equal(sent[0].fluxos[0].etapas[0].acoes[1].tarefaTexto.encaminhada,true);w.salvo(true,'OK');
let toggle=w.document.querySelector('.toggle input');assert(toggle);assert.equal(toggle.checked,true);confirmed=false;toggle.click();assert.equal(sent.length,2);assert.equal(sent[1].fluxos[0].ativo,false);w.salvo(true,'OK');assert.equal(w.document.querySelector('.toggle input').checked,false);assert.equal(w.document.querySelector('#status').textContent,'');
find('EDITAR').click();w.eval("atual.nome='Editado'");assert.equal(w.voltarEditor(),true);find('CANCELAR').click();assert(w.document.body.textContent.includes('Nome do perfil'));assert.equal(w.voltarEditor(),true);find('DESCARTAR').click();assert(w.document.querySelector('.profile-row'));assert.equal(w.voltarEditor(),false);
// 11/12, 18:04: a confirmacao do perfil saiu do Android e virou uma camada do documento
// (confirmarJanela): recusar e aceitar sao os dois botoes da caixa, na ordem.
const recusarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[0].click();
assert(!q.document.querySelector('.remove-overlay'),'CANCELAR nao fechou a caixa')};

const aceitarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[1].click();
assert(!q.document.querySelector('.remove-overlay'),'CONTINUAR nao fechou a caixa')};
find('EXCLUIR').click();recusarCaixa(w);assert.equal(sent.length,2,'excluir sem confirmar ja apagou');find('EXCLUIR').click();aceitarCaixa(w);assert.equal(sent.length,3);assert.equal(sent[2].fluxos.length,0);w.salvo(true,'Perfil salvo.');assert.equal(w.document.querySelectorAll('.profile-row').length,0);assert.equal(w.document.querySelector('#status').textContent,'');
dom.window.close();console.log('Perfis: lista, seletor, exclusão, retorno e duas tarefas OK');
