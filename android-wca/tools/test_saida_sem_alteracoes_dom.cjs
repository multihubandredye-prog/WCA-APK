const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
function setup(doc,id=''){let closed=[];const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.editorInicial=id;w.FluxosBridge={carregar(){},fecharEditor(ok){closed.push(ok)},execucaoDisponivel(){return true}}}});dom.window.carregar(JSON.stringify(doc));return {dom,w:dom.window,closed}}
const empty={versao:1,fluxos:[]};
{
 const {w,closed,dom}=setup(empty);w.carregarContas(JSON.stringify([{dispositivo:'d1',conta:'5511999999999',nome:'Conta',principal:true}]));w.voltarEditor();w.voltarEditor();assert.deepEqual(closed,[false]);assert.equal(w.document.querySelector('.exit-overlay'),null);dom.window.close();
}
{
 const {w,closed,dom}=setup(empty);w.eval("atual.nome='Alterado'");w.voltarEditor();w.voltarEditor();assert.deepEqual([...w.document.querySelectorAll('.exit-actions button')].map(x=>x.textContent),['DESCARTAR','CANCELAR','SALVAR E SAIR']);w.document.querySelector('.exit-actions button:nth-child(2)').click();w.eval("atual.nome='Novo perfil'");w.voltarEditor();assert.deepEqual(closed,[false]);dom.window.close();
}
{
 const first=setup(empty);const profile=first.w.eval('JSON.parse(JSON.stringify(atual))');first.dom.window.close();profile.dispositivo='d1';profile.conta='5511999999999';profile.gatilho='oi';const {w,closed,dom}=setup({versao:1,fluxos:[profile]},profile.id);w.voltarEditor();assert.deepEqual(closed,[false]);dom.window.close();
}
console.log('Editor: sem alterações, retorno ao original, seleção automática e ordem dos botões OK');
