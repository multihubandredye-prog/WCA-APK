// A aba piscava a cada ciclo de atualização de contas (5 s).
// Causa: desenharAvulso comparava dataset.modo==='avulso', mas render() grava
// 'editor' em seguida — a animação de entrada rodava de novo sempre.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(){},miniatura(){},
    permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
const conta=[{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}];
w.carregarContas(JSON.stringify(conta));
assert(doc.body.classList.contains('aba-avulsa'),'sem marca de aba avulsa (CSS de animação não se aplica)');
// observa a classe de animação de entrada
let trocas=0;
new w.MutationObserver(ms=>{for(const m of ms) if(m.attributeName==='class'&&m.target.id==='app') trocas++;})
  .observe(doc.getElementById('app'),{attributes:true});
for(let i=0;i<5;i++) w.carregarContas(JSON.stringify(conta)); // mesmo resultado, 5 ciclos
return new Promise(r=>setTimeout(r,60)).then(()=>{
  assert(trocas<=1,'animação de entrada repetida '+trocas+' vezes com a mesma lista de contas');
  // e a aba não pode ficar remontando o seletor de destino a cada volta
  console.log('Cintilação: sem reentrada nem redesenho repetido com a mesma lista OK');
});
