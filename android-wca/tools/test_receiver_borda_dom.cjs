// Pedido do usuário (print de RECEBIMENTOS): as bordas dos mini cartões estavam
// "desalinhadas, rápidas e quebradas" — tinham faixas repetidas e giro de 5 s, bem
// diferente das outras telas. O pedido é simples: REPLICAR a animação já existente.
//
// A animação de referência é a dos cartões da aba ENVIOS (tools/assets/avulso.css):
// gradiente de duas camadas, background-size 250% 250% e volta de 6 s.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/receiver-eventos.html', 'utf8');
const css = (html.match(/<style>([\s\S]*?)<\/style>/) || [, ''])[1].replace(/\/\*[\s\S]*?\*\//g, '');
const avulso = fs.readFileSync('android-wca/tools/assets/avulso.css', 'utf8');

// 1) nada de animação do cartão presa a prefers-reduced-motion (era a causa do cartão parado)
assert.equal(/@media\s*\(\s*prefers-reduced-motion/.test(css), false,
  'a borda dos cartões não pode depender da preferência de movimento do aparelho');

// 2) mesmo gradiente da referência, nos mínimos detalhes
const regraCartao = (css.match(/\.card\{[^}]*\}/g) || []).find(r => /animation:\s*perfil-borda/.test(r));
assert(regraCartao, 'faltou a animação da borda no .card');
assert.match(avulso, /linear-gradient\(115deg,#285464,#11a5c0,#b5fb2a,#285464\)/,
  'a referência (ENVIOS) usa este gradiente');
assert.match(regraCartao, /linear-gradient\(115deg,#285464,#11a5c0,#b5fb2a,#285464\)/,
  'o cartão precisa usar exatamente o mesmo gradiente da referência');
assert.match(regraCartao, /background-size:100% 100%,250% 250%/, 'mesmo background-size da referência');
assert.match(regraCartao, /animation:perfil-borda 6s linear infinite/, 'mesma duração (6 s) da referência');

// 3) o keyframes é o mesmo das outras telas
assert.match(css, /@keyframes perfil-borda\{to\{background-position:0 0,250% 250%\}\}/,
  'o keyframes precisa ser igual ao das outras telas');

// 4) nada do que deixou a animação rápida/quebrada
assert.equal(/repeating-linear-gradient/.test(css), false, 'sem faixas repetidas: era o que picotava a borda');
assert.equal(/conic-gradient/.test(css), false, 'sem conic-gradient girando: ficava rápido demais');
assert.equal(/perfil-giro/.test(css), false, 'sem animação de rotação paralela');

// 5) respeita o ajuste de animações do app
assert.match(css, /body\.sem-animacao \.card\{animation:none!important\}/);
assert.match(html, /window\.wcaAnimacoes/, 'a página precisa ler o ajuste de animações do app');
function abrir(extra) {
  return new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) { w.scrollTo = () => {}; Object.assign(w, extra || {}); }});
}
const comAnimacao = abrir({wcaAnimacoes: true}), doc = comAnimacao.window.document;
comAnimacao.window.mostrar(JSON.stringify({eventos:[{recebido_no_apk: Date.now(), variaveis: {event: 'message', message_text: 'oi'}, dados: {}}],total:([{recebido_no_apk: Date.now(), variaveis: {event: 'message', message_text: 'oi'}, dados: {}}]).length}));
assert.equal(doc.querySelectorAll('.card').length, 1, 'o cartão do recebimento precisa ser montado');
assert.equal(doc.body.classList.contains('sem-animacao'), false, 'com animações ligadas o cartão anima');
const semAnimacao = abrir({wcaAnimacoes: false});
semAnimacao.window.mostrar('{"eventos":[],"total":0}');
assert.equal(semAnimacao.window.document.body.classList.contains('sem-animacao'), true,
  'com animações desligadas no app o cartão não pode animar');

// 6) a tela nativa entrega o ajuste antes da página rodar
const tela = fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt', 'utf8');
assert.match(tela, /window\.wcaAnimacoes=\$\{com\.wca\.independente\.IdiomaWca\.animacoes\(activity\)\}/,
  'TelaReceiver precisa injetar o ajuste de animações');

console.log('Borda dos recebimentos: mesma animação das outras telas (gradiente, 250%, 6 s) OK');
