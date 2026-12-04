// A API responde VAZIO enquanto o núcleo sobe. Antes, isso encerrava o ciclo e a aba ficava
// em "Nenhuma conta conectada" até sair e voltar; exige retentativa automática.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let pedidos=0;
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){
  w.scrollTo=()=>{};w.confirm=()=>true;
  // controla o relógio para não esperar de verdade
  const tiques=[];w.setTimeout=(fn,ms)=>{tiques.push(fn);return tiques.length};
  w.clearTimeout=()=>{};
  w.__tiques=tiques;
  w.AvulsoBridge={carregarContas(){pedidos++},buscarCatalogo(){},enviar(){},escolherMidia(){},
    permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};
}});
const w=d.window,doc=w.document;
// 1) resposta vazia: tem que agendar nova tentativa e mostrar "Buscando contas…"
const antes=pedidos;
w.carregarContas(JSON.stringify([]));
assert.equal(pedidos,antes,'a resposta vazia não deveria pedir na hora');
assert.equal(w.__tiques.length,1,'resposta vazia não agendou nova tentativa');
assert(doc.querySelector('#app').textContent.includes('Buscando contas…'),'deveria dizer que está buscando, não "Nenhuma conta conectada"');
assert.equal(doc.querySelector('#app').textContent.includes('Nenhuma conta conectada'),false,'parou em "Nenhuma conta conectada" com lista vazia');
// 2) dispara a tentativa agendada: enquanto vazio, agenda de novo
w.__tiques.pop()();
assert.equal(pedidos,antes+1,'a retentativa não chamou a ponte');
// 3) agora a API responde com a conta: para de tentar
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO',principal:true}]));
assert.equal(doc.querySelectorAll('#app .account-row').length,1,'conta não apareceu');
assert(doc.querySelector('#app').textContent.includes('Andredye'));
// 4) erro também retenta; e o texto é o de erro, não o de "nenhuma conta"
w.erroContas();
assert.equal(w.eval('AV.contasEstado'),'erro','erro não registrado');
assert(w.eval('AV.timerContas!==null'),'erro não agendou nova tentativa');
// 5) há um teto: sem contas para sempre, as tentativas param
for(let i=0;i<40;i++){const t=w.__tiques.pop();if(t)try{t()}catch(e){}}
assert(w.eval('AV.tentativas<=20'),'retentativa sem teto: '+w.eval('AV.tentativas'));
console.log('Retentativa de contas: vazio, retry, sucesso e teto OK');
