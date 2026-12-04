const assert=require('node:assert/strict'),fs=require('fs');
const A='android-wca/app/src/main/assets/';
// Cada tela de confirmacao precisa animar na abertura E no fechamento.
// O WebView do aparelho nao toca animacao CSS de elementos que ja existem no
// DOM quando sao revelados: por isso as telas usam regra de entrada ligada ao
// estado de abertura (classe/atributo alternado) ou WAAPI na abertura.
const casos=[
 {arquivo:'avaliacoes.html', entrada:'.confirm:not(.hide)>div{animation:wcaConfirmarEntrada',
  saida:'.confirm>div.wca-saindo{animation:wcaConfirmarSaida', chave:'@keyframes wcaConfirmarEntrada',
  marca:"box.classList.remove('wca-saindo')"},
 {arquivo:'configuracoes-api.html', entrada:'.overlay[data-aberta]>.confirm{animation:wcaConfirmarEntrada',
  saida:'.overlay>.confirm.wca-saindo{animation:wcaConfirmarSaida', chave:'@keyframes wcaConfirmarEntrada',
  marca:"setAttribute('data-aberta','')"},
 {arquivo:'renovacao-premium.html', entrada:'#confirm:not(.hidden)>.summary{animation:wcaConfirmarEntrada',
  saida:'#confirm>.summary.wca-saindo{animation:wcaConfirmarSaida', chave:'@keyframes wcaConfirmarEntrada',
  marca:'function entrarConfirmacao'},
 {arquivo:'caixa-postal.html', entrada:'.overlay:not([hidden])>.selected{animation:wcaConfirmarEntrada',
  saida:'.overlay>.selected.wca-saindo{animation:wcaConfirmarSaida', chave:'@keyframes wcaConfirmarEntrada',
  marca:'function animarAbertura'},
];
for(const c of casos){
  const html=fs.readFileSync(A+c.arquivo,'utf8');
  for(const m of [c.chave,c.entrada,c.saida,c.marca])
    assert(html.includes(m), c.arquivo+': falta '+m);
  // o sistema NAO desliga: abrir e fechar seguem a chave do app, senao a
  // janela abriria animada e fecharia seca em aparelhos com reduzir movimento
  assert(!html.includes('prefers-reduced-motion:reduce'), c.arquivo+': sistema desligando animacao');
}
// editor de tarefas: confirmacao de remocao entra pela mesma via das outras janelas
const ed=fs.readFileSync(A+'tarefas-editor.html','utf8');
assert(ed.includes("document.body.append(fundo);animarEntrada(fundo,'janela');cancelar.focus()"),
  'confirmarRemocao deve animar a abertura');
assert(ed.includes("document.body.append(fundo);render();animarEntrada(fundo,'janela')"),
  'seletor de tarefas deve animar a abertura');
// a animacao global injetada pelo app cobre as janelas exibidas por atributo
const moldura=fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/MolduraDialogo.kt','utf8');
assert(moldura.includes('.overlay[data-aberta]>.confirm,.overlay[data-aberta]>.selected{animation:wcaEntrada .32s ease-out both!important}'),
  'MolduraDialogo deve animar confirmacoes reexibidas');
console.log('Confirmacoes abrem e fecham animadas em todas as telas OK');
