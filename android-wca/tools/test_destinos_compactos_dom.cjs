// Lista "Quem vai receber": com muitos escolhidos ela precisa virar uma faixa
// (3 linhas + busca + "e mais N"). Antes, 50 contatos deixavam 50 linhas
// empurrando o formulario inteiro (print 22:09).
const assert = require('node:assert/strict'), fs = require('fs'), path = require('path'), {JSDOM} = require('jsdom');
const RAIZ = path.resolve(__dirname, '..', 'app', 'src', 'main', 'assets');
const html = fs.readFileSync(path.join(RAIZ, 'tarefas-avulsas.html'), 'utf8');

function abrir() {
  const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
    w.scrollTo = () => {}; w.confirm = () => true; w.wcaAnimacoes = false;
    w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, salvarEnvio() {}, listarEnvios() {},
      apagarEnvio() {}, limparEnvios() {}, escolherMidia() {}, miniatura() {},
      permissaoLocalizacao: () => true, localizacaoLigada: () => true,
      permissaoAgenda: () => false, pedirPermissaoAgenda() {}};
  }});
  const w = d.window;
  w.eval('iniciar()');
  w.eval("AV.contas=[{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}];AV.conta='558197573129';AV.dispositivo='d1';");
  w.eval("seletorTarefa=atual.etapas[0];adicionarTarefa('TEXTO');seletorTarefa=null;");
  return w;
}
function escolher(w, quantos) {
  w.eval("AV.escolhidos=Array.from({length:" + quantos + "},(_,i)=>'55819'+String(i).padStart(8,'0')+'@s.whatsapp.net');AV.destinos=[];AV.marcados=[];AV.filtroDestinos='';AV.destinosAbertos=false;desenharAvulso();");
}
const doc = w => w.document;

// 1) poucos escolhidos continuam todos a vista, sem busca
{
  const w = abrir(); escolher(w, 4);
  assert.equal(doc(w).querySelectorAll('.destino-linha').length, 4);
  assert.equal(doc(w).querySelector('.destinos-faixa input'), null, 'com 4 nao precisa de busca');
  assert(![...doc(w).querySelectorAll('#app button')].some(b => /VER TODOS/.test(b.textContent)),
    'com 4 nao precisa de VER TODOS');
  assert(!doc(w).querySelector('.destino-acoes-lista button'), 'sem botao extra com 4 escolhidos');
  w.close();
}

// 2) 50 escolhidos: 3 linhas, busca, "e mais 47" e VER TODOS
{
  const w = abrir(); escolher(w, 50);
  assert.equal(doc(w).querySelectorAll('.destino-linha').length, 3, 'a lista precisa abrir compacta');
  assert(doc(w).querySelector('.destinos-faixa input'), 'a busca precisa aparecer');
  assert(/e mais 47/.test(doc(w).body.textContent), 'precisa dizer quantos ficaram fora da tela');
  const ver = [...doc(w).querySelectorAll('#app button')].find(b => /VER TODOS/.test(b.textContent));
  assert(ver, 'precisa do botao VER TODOS');
  // O botao nao pode nascer dentro da caixa que rola: era ela que o cortava.
  assert(ver.parentElement.classList.contains('destino-acoes-lista'), 'VER TODOS fora da lista que rola');
  assert(!doc(w).querySelector('.destino-lista button'), 'nada de botao dentro da caixa que rola');
  assert(doc(w).querySelector('.destino-resto').textContent.includes('e mais 47'), 'a contagem fica fora da caixa');
  ver.click();
  assert.equal(doc(w).querySelectorAll('.destino-linha').length, 50, 'VER TODOS mostra a lista inteira');
  const recolher = [...doc(w).querySelectorAll('#app button')].find(b => /RECOLHER LISTA/.test(b.textContent));
  assert(recolher && recolher.parentElement.classList.contains('destino-acoes-lista'), 'RECOLHER tambem fica fora da caixa');
  assert.equal(doc(w).querySelector('.destino-resto').textContent.trim(), '', 'aberta, a contagem some');
  w.close();
}

// 3) a busca acha pelo numero e pelo nome, e nao perde a selecao
{
  const w = abrir(); escolher(w, 50);
  w.eval("AV.escolhidos[7]='120363412109613871@g.us'");
  const busca = doc(w).querySelector('.destinos-faixa input');
  busca.value = '5581900000007';
  busca.dispatchEvent(new w.Event('input', {bubbles: true}));
  assert.equal(doc(w).querySelectorAll('.destino-linha').length, 1, 'a busca precisa filtrar');
  busca.value = 'nao-existe-xyz';
  busca.dispatchEvent(new w.Event('input', {bubbles: true}));
  assert(/Nenhum destinatário com esse nome ou número/.test(doc(w).body.textContent));
  assert.equal(w.eval('AV.escolhidos.length'), 50, 'filtrar nao pode apagar a selecao');
  w.close();
}

// 3b) a linha segue a logica do seletor: checkbox, nome e avatar na mesma linha
{
  const w = abrir(); escolher(w, 3);
  const linha = doc(w).querySelector('.destino-linha');
  const filhos = [...linha.children].map(e => e.tagName.toLowerCase());
  assert.deepEqual(filhos, ['input','div','span'], 'ordem: bolinha, texto, avatar — como no seletor');
  assert(linha.querySelector('.picker-avatar'), 'a linha precisa do avatar do seletor');
  assert.equal(linha.querySelector('.picker-avatar').textContent.length, 1, 'avatar com a inicial');
  assert(linha.querySelector('.destino-info strong') && linha.querySelector('.destino-info small'), 'nome e jid no meio');
  const css = fs.readFileSync(path.join(RAIZ, '..', '..', '..', '..', 'tools', 'assets', 'avulso.css'), 'utf8');
  assert(/\.destino-linha\{display:flex;align-items:center/.test(css), 'a linha precisa ser flex (lado a lado)');
  w.close();
}

// 4) marcar todos continua marcando os 50, mesmo com a lista recolhida
{
  const w = abrir(); escolher(w, 50);
  const marcar = [...doc(w).querySelectorAll('#app input[type=checkbox]')].find(i => /Marcar todos/.test(i.parentElement.textContent));
  marcar.checked = true; marcar.onchange();
  assert.equal(w.eval('AV.marcados.length'), 50, 'Marcar todos vale para a lista inteira');
  assert([...doc(w).querySelectorAll('#app button')].some(b => /REMOVER \(50\)/.test(b.textContent)));
  w.close();
}

console.log('test_destinos_compactos_dom: 5 cenarios OK');
