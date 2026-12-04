const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const root='android-wca/app/src/main/',html=fs.readFileSync(root+'assets/tarefas-editor.html','utf8');
for(const lang of ['pt','en','it','fr','ru']){
 const dic=JSON.parse(fs.readFileSync(root+'assets/idiomas/'+lang+'.json','utf8'));
 const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.wcaTexto=s=>dic[s]??s;w.FluxosBridge={carregar(){},salvar(){},contarAtendimentos(){},execucaoDisponivel(){return false}};w.confirm=()=>true;}});
 const w=d.window;w.iniciar();assert.match(w.document.body.textContent,new RegExp(dic['Nome do perfil']));
 w.eval("atual.nome='Mensagem';atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'Sim',opcoes:[]});render()");
 assert.equal(w.document.querySelector('input').value,'Mensagem');assert.equal([...w.document.querySelectorAll('textarea')].some(x=>x.value==='Sim'),true);
 assert(w.document.body.textContent.includes(dic['+ ADICIONAR TAREFA DE ENVIO']));
 d.window.close();console.log('Tarefas: '+lang+' e conteúdo preservado OK');
}
