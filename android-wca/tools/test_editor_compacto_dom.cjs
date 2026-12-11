const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');let conf=false;const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>conf;w.FluxosBridge={carregar(){},atualizarContas(){}}}}),w=d.window;
w.iniciar();w.carregarContas(JSON.stringify(Array.from({length:4},(_,i)=>({dispositivo:'d'+i,conta:'558199999999'+i,nome:'Conta '+i,principal:i===0}))));
assert.equal(w.document.querySelectorAll('.accounts-list .account-row').length,4);assert.equal(w.eval('atual.dispositivo'),'d0');assert.equal(w.document.querySelector('.accounts-list').style.maxHeight,'');assert.match(html,/\.accounts-list\{max-height:22rem;overflow-y:auto/);
// 11/12, 18:04: a confirmacao do perfil saiu do Android e virou uma camada do documento
// (confirmarJanela): recusar e aceitar sao os dois botoes da caixa, na ordem.
const recusarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[0].click();
assert(!q.document.querySelector('.remove-overlay'),'CANCELAR nao fechou a caixa')};

const aceitarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[1].click();
assert(!q.document.querySelector('.remove-overlay'),'CONTINUAR nao fechou a caixa')};
let own=[...w.document.querySelectorAll('.option-line label')].find(l=>l.textContent.includes('Incluir mensagens'));assert(own);own.querySelector('input').click();assert.equal(w.eval('atual.incluirProprias'),false,'marcou sem confirmar');recusarCaixa(w);assert(!w.eval('atual.incluirProprias'),'CANCELAR marcou');own.querySelector('input').click();aceitarCaixa(w);assert.equal(w.eval('atual.incluirProprias'),true);assert(w.document.querySelectorAll('.help summary').length>=3);assert([...w.document.querySelectorAll('label')].some(l=>l.textContent==='Gatilho'));
w.eval("atual.horarioAtivo=true;janelaExpandida=true;render()");assert.equal(w.document.querySelectorAll('.week-grid').length,1);assert.equal(w.document.querySelectorAll('.week-grid .week-day').length,7);w.eval("atual.horarioAtivo=false;atual.tipoGatilho='HORARIO';atual.modoAgendamento='SEMANAL';render()");assert.equal(w.document.querySelectorAll('.week-grid').length,1);d.window.close();console.log('Editor compacto: contas, próprias, ajuda e dias OK');
