// RECEBIMENTOS: o contador de lote tem que crescer ao rolar (10/12, 19:13).
//
// "aparentemente não tá contando direito ... em vez de carregar ali de 50 em 50 ... quando eu
// arrasto ele só some também". Medindo: desde a 1.1.46 o pedirMais() nunca carregava um segundo
// lote -- `lote.pedindo` virava true e nao havia lugar nenhum que o devolvesse a false, e
// `lote.linhas`/`lote.total` nao eram preenchidos por nada, entao a guarda `lote.linhas >=
// lote.total` ja era "0 >= 0" = true na primeira rolagem. A tela ficava em "50 / 2262" para
// sempre, com a pessoa rolando e nada chegando.
//
// Este arquivo roda a pagina de verdade no jsdom (o mesmo HTML que o WebView executa, com o
// mostrar() recebendo a MESMA string JSON que o Kotlin manda por evaluateJavascript) e confere:
//   1. cada rolagem e cada toque chamam a ponte -- nao so' o primeiro;
//   2. quando o lote maior chega, o contador vira "250 / 2262", os cartoes aparecem e o botao
//      sai de "Carregando…";
//   3. sem ponte o pedido se solta (nada fica travado em 'pedindo');
//   4. no fim do historico o contador mostra o total puro e para de pedir;
//   5. historico vazio nao dispara pedido nenhum.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/receiver-eventos.html', 'utf8');

const TOTAL = 2262;
function evento(i) {
  return {recebido_no_apk: 1765000000000 + i,
          variaveis: {event: 'message', type_message: 'text_message', sender_name: 'Contato ' + i,
                      sender_number: '55819' + (100000 + i), message_text: 'oi ' + i,
                      chat_id: '55819' + (100000 + i) + '@s.whatsapp.net', is_group: 'false'},
          dados: {body: {Event: 'message', Payload: {ID: 'M' + i, From: '55819' + (100000 + i) + '@s.whatsapp.net',
                                                     Type: 'text', Message: 'oi ' + i}}}};
}
/** Do jeitinho que o TelaReceiver entrega: mostrar("<string JSON quotada>"). */
function lote(n) {
  return JSON.stringify({eventos: Array.from({length: n}, (_, i) => evento(i)), total: TOTAL, limite: n});
}

/** comPonte=false: nao ha' ponte. silenciosa=true: a ponte existe mas nunca entrega nada. */
const abrir = (comPonte = true, silenciosa = false) => {
  const chamadas = [];
  const d = new JSDOM(html, {runScripts: 'dangerously', pretendToBeVisual: true, beforeParse(w) {
    w.wcaAnimacoes = false;
    w.ReceiverBridge = comPonte
      ? {resumo: () => '{"escutando":true,"porta":9009,"aceitos":2262}',
         carregarMais: () => { if (!silenciosa) chamadas.push(chamadas.length + 1); },
         copiarOriginal() {}, miniatura: () => ''}
      : {resumo: () => '{}'};
  }});
  return {w: d.window, chamadas};
};
const status = (w) => w.document.getElementById('status').textContent.trim();
const mais = (w) => w.document.querySelector('button.mais');
const cartoes = (w) => w.document.querySelectorAll('#list .card').length;
const entregar = (w, json) => w.eval('mostrar(' + JSON.stringify(json) + ')');

// O jsdom nao mede layout: scrollHeight/clientHeight ficam 0 e a conta do rolar nunca casaria.
// Os valores abaixo sao um telefone de 360x800 com a lista cheia (rolada ate' o fundo).
function rolar(w, extra = 0) {
  const scroll = pagina(w, extra);
  scroll.scrollTop = 19200;
  scroll.wcaRolagem = false;
  scroll.dispatchEvent(new w.Event('scroll'));
  return scroll;
}
/** Altura do rolagem: pagina longa (o normal depois do primeiro lote) ou curta demais. */
function pagina(w, extra = 0) {
  const scroll = w.document.querySelector('.scroll');
  Object.defineProperty(scroll, 'scrollHeight', {configurable: true, get: () => 20000 + extra});
  Object.defineProperty(scroll, 'clientHeight', {configurable: true, get: () => 800});
  Object.defineProperty(scroll, 'scrollTop', {configurable: true, writable: true, value: 0});
  return scroll;
}

(async () => {
let falhas = 0;
async function checa(rotulo, fn) {
  try { await fn(); console.log('OK    ' + rotulo); }
  catch (e) { falhas++; console.log('FALHA ' + rotulo + '\n      ' + String(e.message).split('\n')[0]); }
}

await checa('a primeira pagina pinta os cartoes e o contador', () => {
  const {w} = abrir();
  entregar(w, lote(50));
  assert.equal(cartoes(w), 50);
  assert.equal(status(w), '', 'dentro do aplicativo a lista nao repete a frase: ' + status(w));
  assert.ok(mais(w), 'sem botao de carregar mais');
  assert.equal(w.eval('lote.total'), TOTAL, 'lote.total nao foi preenchido');
  assert.equal(w.eval('lote.linhas'), 50, 'lote.linhas nao foi preenchido');
});

await checa('rolar chama a ponte, e nao so uma vez', () => {
  const {w, chamadas} = abrir();
  entregar(w, lote(50));
  // na pagina recem-montada ainda nao houve rolagem, mas a lista cabe na tela e o aplicar
  // pede o lote seguinte sozinho (e o 'Carregando…' e' o estado honesto desse momento).
  assert.equal(chamadas.length, 1, 'a pagina montada nao pediu o lote seguinte');
  assert.equal(w.eval('lote.pedindo'), false, 'o pedido do lote chegou e o pedindo nao se soltou');
  pagina(w);                              // a partir daqui a lista e' maior que a tela
  entregar(w, lote(150));
  assert.equal(chamadas.length, 1, 'com a lista rolav el, o aplicar nao pode pedir lote: ' + chamadas.length);
  assert.equal(status(w), '', 'contador errado: ' + status(w));
  assert.equal(w.eval('lote.linhas'), 150, 'a linha fixa nao recebeu 150 de 2262');
  assert.equal(cartoes(w), 150);
  assert.equal(mais(w).textContent, 'Carregar mais', 'botao errado apos o lote: ' + mais(w).textContent);
  rolar(w);
  assert.equal(chamadas.length, 2, 'a rolagem nao chamou a ponte: ' + chamadas.length);
  assert.equal(w.eval('lote.pedindo'), true, 'pedindo deveria ficar travado ate o lote chegar');
  entregar(w, lote(250));
  assert.equal(w.eval('lote.pedindo'), false, 'o pedindo nao se soltou quando o lote chegou');
  rolar(w);
  assert.equal(chamadas.length, 3, 'depois do primeiro lote a ponte morreu: ' + chamadas.length);
  assert.equal(status(w), '', 'contador errado: ' + status(w));
  assert.equal(w.eval('lote.linhas'), 250, 'a linha fixa nao recebeu 250 de 2262');
});

await checa('tocar no botao depois de um lote carregado pede de novo', () => {
  const {w, chamadas} = abrir();
  entregar(w, lote(50));                       // 1 pedido automatico da pagina curta
  assert.equal(chamadas.length, 1);
  pagina(w);
  entregar(w, lote(150));
  mais(w).click();
  assert.equal(chamadas.length, 2, 'o toque no botao nao chamou a ponte: ' + chamadas.length);
  entregar(w, lote(250));
  mais(w).click();
  assert.equal(chamadas.length, 3, 'o segundo toque no botao nao chamou a ponte: ' + chamadas.length);
  entregar(w, lote(350));
  assert.equal(status(w), '', 'contador errado: ' + status(w));
  assert.equal(w.eval('lote.linhas'), 350, 'a linha fixa nao recebeu 350 de 2262');
});

await checa('o botao sai de Carregando quando o lote chega', () => {
  const {w} = abrir();
  entregar(w, lote(50));
  pagina(w);
  entregar(w, lote(150));
  assert.equal(mais(w).textContent, 'Carregar mais', 'apos o lote: ' + mais(w).textContent);
  mais(w).click();
  assert.match(mais(w).textContent, /Carregando/);
  assert.equal(mais(w).disabled, true);
  entregar(w, lote(250));
  assert.equal(mais(w).textContent, 'Carregar mais', 'o botao ficou preso em: ' + mais(w).textContent);
  assert.equal(mais(w).disabled, false);
});

await checa('sem ponte o pedido se solta e nao trava a tela', () => {
  const {w} = abrir(false);
  entregar(w, lote(50));                      // o auto-pedir ja' consumiu o lote armado
  assert.equal(w.eval('lote.pedindo'), false, 'sem ponte o primeiro pedido tem que se soltar');
  entregar(w, lote(150));
  w.eval('pedirMais()');
  assert.equal(w.eval('lote.pedindo'), false, 'sem ponte o pedindo tem que voltar a false');
  assert.equal(mais(w).textContent, 'Carregar mais');
});

await checa('a ponte muda, mas o relogio de seguranca solta o botao', () => {
  // e' o caso do celular em background / leitura atrasada: o pedido saiu, nada voltou,
  // e a tela nao pode ficar muda em 'Carregando…' para sempre.
  const {w} = abrir(true, true);
  entregar(w, lote(50));
  assert.equal(mais(w).textContent, 'Carregando…', 'o pedido nao apareceu no botao');
  return new Promise(res => setTimeout(res, 4300)).then(() => {
    assert.equal(mais(w).textContent, 'Carregar mais', 'o relogio nao soltou o botao: ' + mais(w).textContent);
    assert.equal(w.eval('lote.pedindo'), false, 'o pedindo travou depois do relogio');
  });
});

await checa('no fim do historico a lista fica muda e para de pedir', () => {
  const {w, chamadas} = abrir();
  entregar(w, lote(TOTAL));
  assert.equal(status(w), '', 'no fim a lista repetiu algo no lugar da linha fixa: ' + status(w));
  assert.equal(w.eval('lote.linhas'), TOTAL, 'a linha fixa nao recebeu 2262 de 2262');
  assert.equal(mais(w), null, 'o botao nao deveria existir quando nao falta nada');
  rolar(w);
  assert.equal(chamadas.length, 0, 'pediu lote com o historico todo na tela');
});

await checa('historico vazio nao dispara pedido nenhum', () => {
  const {w, chamadas} = abrir();
  entregar(w, JSON.stringify({eventos: [], total: 0, limite: 200}));
  assert.match(status(w), /Nenhum evento/, 'status: ' + status(w));
  rolar(w, -19900);
  assert.equal(chamadas.length, 0, 'pediu mais com zero eventos guardados');
});

console.log(falhas ? '\n' + falhas + ' FALHAS' : '\nLOTE DOS RECEBIMENTOS — TODOS OS CASOS PASSARAM');
process.exit(falhas ? 1 : 0);
})();
