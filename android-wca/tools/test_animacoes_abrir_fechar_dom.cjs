const assert=require('node:assert/strict'),fs=require('fs');
const A='android-wca/app/src/main/assets/';
const J='android-wca/app/src/main/java/com/wca/independente/';
const ed=fs.readFileSync(A+'tarefas-editor.html','utf8');

// REGRA: toda janela do editor abre E fecha animada, com a inversa da entrada.
// Referencia do app: DialogoAnimado (abrir 480ms escala .55->1 ease-out;
// fechar 400ms escala 1->.55 ease-in).
// --- abertura e fechamento existem, com a curva inversa
assert(ed.includes("function animarEntrada(no,modo)"),'animarEntrada ausente');
assert(ed.includes("{opacity:0,transform:'translateY(1.4rem) scale(.55)'}"),'entrada deve sair de escala .55');
assert(ed.includes("{duration:480,easing:'ease-out'}"),'entrada em 480ms');
assert(ed.includes("function fecharJanela(no)"),'fecharJanela ausente');
assert(ed.includes("{opacity:0,transform:'translateY(1.4rem) scale(.55)'}],{duration:320,easing:'ease-in',fill:'forwards'}")
      || ed.includes("transform:'translateY(1.4rem) scale(.55)'}],{duration:320,easing:'ease-in',fill:'forwards'}"),
       'saida deve ser a inversa (escala .55, ease-in)');

// --- TODA janela criada precisa chamar animarEntrada na abertura
const overlays=[...ed.matchAll(/el\('div',undefined,'([a-z-]*overlay)'\)/g)].map(m=>m[1]);
assert(overlays.length>=7,'esperado ao menos 7 overlays, achei '+overlays.length);
// A janela e' conferida na funcao que a cria (nao num trecho de tamanho fixo: a
// do seletor de tarefas tem mais de 6mil caracteres antes do animarEntrada).
function escopoDaJanela(nome){
  const i=ed.indexOf(`,undefined,'${nome}')`);
  assert(i>0,`${nome}: nenhuma janela criada com esse nome`);
  const inicio=Math.max(0,ed.lastIndexOf(`
function `,i)+1);
  const fim=ed.indexOf(`
function `,i)>0?ed.indexOf(`
function `,i):ed.length;
  return ed.slice(inicio,fim);
}
for(const nome of overlays){
  assert(escopoDaJanela(nome).includes('animarEntrada('), `${nome}: abertura sem animarEntrada`);
}
// --- e fechar via fecharJanela (que anima a saida), nunca remove() direto
for(const nome of overlays){
  const trecho=escopoDaJanela(nome);
  assert(trecho.includes('fecharJanela(') || trecho.includes('fecharCatalogo') || trecho.includes('fecharSeletorTarefa')
         || trecho.includes('fecharGaleria'), `${nome}: fechamento sem animacao`);
}
// --- painel de tarefa: abre animando e fecha com a inversa antes de colapsar
assert(ed.includes('function animarPainel(painel,abrindo,depois)'),'animarPainel ausente');
assert(ed.includes('function fecharPainel(painel)'),'fecharPainel ausente');
assert(ed.includes("if(painel.open){fecharPainel(painel);return}"),'resumo deve fechar animando');
assert(ed.includes('painel.open=true;tarefasAbertas.add(a);animarPainel(painel,true)'),'resumo deve abrir animando');
assert(ed.includes("animarPainel(painel,false,()=>{if(Number.isInteger(e.posicaoMenu)"),'remover tarefa deve sair animando');
// --- troca de tela (lista de perfis <-> editor) anima a saida antes de trocar
assert(ed.includes('function trocarTela(modoOrigem,depois)'),'trocarTela ausente');
assert(ed.includes("trocarTela('lista',"),'abrir perfil deve animar a saida da lista');
assert(ed.includes("trocarTela('editor',"),'sair do editor deve animar a saida');
assert(ed.includes("trocarTela('editor',()=>{seletor="),'abrir contatos deve animar a saida do editor');
assert(ed.includes("trocarTela('conversas',()=>{seletor=null"),'fechar contatos deve animar a saida');

// --- camada nativa: DialogoAnimado e a referencia e vale para todas as janelas
const da=fs.readFileSync(J+'DialogoAnimado.kt','utf8');
assert(da.includes('open class DialogoAnimado'),'DialogoAnimado ausente');
assert(da.includes('if (abrindo) 480L else 400L'),'duracoes do padrao nativo (480/400)');
assert(da.includes('.55f'),'escala inicial .55 no nativo');
// toda tela nativa deve usar DialogoAnimado, nao Dialog puro
const telas=['MenuWca','Premium','ResultadoPremium','CaixaPostal','Avaliacoes','Conexoes',
             'RenovacaoPremium','ConfiguracoesApp','Avisos','ConfiguracoesApi'];
for(const t of telas){
  const src=fs.readFileSync(J+t+'.kt','utf8');
  assert(src.includes('DialogoAnimado'), t+' nao usa DialogoAnimado (ficaria sem animacao de fechar)');
}
// --- confirmacoes das telas HTML: entrada e saida com curvas inversas
for(const [arq,entrada,saida] of [
  ['avaliacoes.html','.confirm:not(.hide)>div{animation:wcaConfirmarEntrada .48s cubic-bezier(.215,.61,.355,1) both','.confirm>div.wca-saindo{animation:wcaConfirmarSaida .32s cubic-bezier(.55,.055,.675,.19) both!important'],
  ['configuracoes-api.html','.overlay[data-aberta]>.confirm{animation:wcaConfirmarEntrada .48s cubic-bezier(.215,.61,.355,1) both','.overlay>.confirm.wca-saindo{animation:wcaConfirmarSaida .32s cubic-bezier(.55,.055,.675,.19) both!important'],
  ['renovacao-premium.html','#confirm:not(.hidden)>.summary{animation:wcaConfirmarEntrada .48s cubic-bezier(.215,.61,.355,1) both','#confirm>.summary.wca-saindo{animation:wcaConfirmarSaida .32s cubic-bezier(.55,.055,.675,.19) both!important'],
  ['caixa-postal.html','.overlay:not([hidden])>.selected{animation:wcaConfirmarEntrada .48s cubic-bezier(.215,.61,.355,1) both','.overlay>.selected.wca-saindo{animation:wcaConfirmarSaida .32s cubic-bezier(.55,.055,.675,.19) both!important'],
]){
  const s=fs.readFileSync(A+arq,'utf8');
  assert(s.includes(entrada), arq+': entrada fora do padrao');
  assert(s.includes(saida), arq+': saida fora do padrao');
}
console.log('Todas as janelas animam ao abrir e ao fechar, com a inversa OK');
