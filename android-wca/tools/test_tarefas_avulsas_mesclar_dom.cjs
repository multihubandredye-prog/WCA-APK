// Mesclar repetidas e animação de abertura da aba ENVIOS.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const apagados=[],salvos=[];
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){
  w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},
    salvarEnvio(j){salvos.push(JSON.parse(j))},listarEnvios(){},apagarEnvio(id){apagados.push(id)},
    escolherMidia(){},miniatura(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};
}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));

// 1) A aba abre animando: todos os cartões (inclusive o de Tarefas, que vem do editor).
const cartoes=[...doc.querySelectorAll('#app .card')];
assert(cartoes.length>=3,'a aba deve ter cartões');
assert(cartoes.every(c=>c.classList.contains('avulso-entra')),'todo cartão entra animando');
assert(cartoes.some(c=>/Tarefas/.test(c.textContent)),'o cartão de Tarefas também entra animando');
// Redesenhar (o ciclo de contas) não pode duplicar cartões nem reanimar.
const antes=[...doc.querySelectorAll('#app .card')].length;
w.eval('desenharAvulso()');
assert.equal([...doc.querySelectorAll('#app .card')].length,antes,'redesenhar não pode duplicar cartões');
// Depois do instante de abertura, um desenho novo não anima (senão a tela pisca).
w.eval('AV.abriuEm=Date.now()-5000');
w.eval('desenharAvulso()');
const novos=[...doc.querySelectorAll('#app .card')].filter(c=>!c.classList.contains('avulso-entra'));
assert(novos.length>0,'fora do instante de abertura, o cartão não deve reanimar');

// 2) MESCLAR REPETIDAS aparece só com 2 ou mais envios.
const N=a=>JSON.stringify([{tipo:'TEXTO',conteudo:a,opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}]);
const base={conta:'558197573129',dispositivo:'d1',destinos:[{jid:'5581888888888@s.whatsapp.net',rotulo:''}],intervaloSegundos:1,nome:''};
w.abrirSalvos();
w.enviosSalvos(JSON.stringify([{id:'a',quando:2000,acoes:JSON.parse(N('oi')),...base}]));
const botao=doc.querySelector('.mesclar-repetidas');
assert(botao,'o botão MESCLAR REPETIDAS deve existir');
assert(botao.hasAttribute('hidden'),'com um envio só, o botão fica escondido');

// três envios iguais (mesmo destino e ajustes) + um de outro destino
w.enviosSalvos(JSON.stringify([
  {id:'a',quando:1000,acoes:JSON.parse(N('oi')),...base},
  {id:'b',quando:2000,acoes:JSON.parse(N('oi')),...base},
  {id:'c',quando:3000,acoes:JSON.parse(N('tudo bem')),...base},
  {id:'d',quando:4000,acoes:JSON.parse(N('oi')),...base,destinos:[{jid:'5581777776666@s.whatsapp.net',rotulo:''}]}
]));
assert(!doc.querySelector('.mesclar-repetidas').hasAttribute('hidden'),'com repetidos o botão aparece');

w.eval("document.querySelector('.mesclar-repetidas').click()");

// 3) Apaga as cópias velhas e mantém o mais recente, juntando as tarefas diferentes.
assert.deepEqual(apagados.sort(),['a','b'],'deve apagar as duas cópias antigas do mesmo destino');
assert.equal(salvos.length,2,'regrava os dois grupos que ficam');
const doGrupo=salvos.find(s=>s.id==='c');
assert(doGrupo,'o mais recente do grupo é o que fica');
const textos=doGrupo.acoes.map(a=>a.conteudo);
assert.equal(textos.length,2,'as tarefas diferentes são mantidas, sem repetir');
assert(textos.includes('oi')&&textos.includes('tudo bem'),'mantém "oi" e "tudo bem"');

// 4) Sem repetidos, avisa e não apaga nada.
apagados.length=0;salvos.length=0;
w.enviosSalvos(JSON.stringify([
  {id:'x',quando:1,acoes:JSON.parse(N('um')),...base},
  {id:'y',quando:2,acoes:JSON.parse(N('dois')),...base,destinos:[{jid:'5581777776666@s.whatsapp.net',rotulo:''}]}
]));
w.eval("document.querySelector('.mesclar-repetidas').click()");
assert.deepEqual(apagados,[],'não pode apagar quando não há repetidos');
assert.equal(salvos.length,0,'não pode regravar quando não há repetidos');

console.log('Mesclar repetidas e abertura animada OK');
