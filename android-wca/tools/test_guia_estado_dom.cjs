// Abrir, expandir, fechar e reabrir: a tela tem de voltar igual.
const assert=require('node:assert/strict'), fs=require('fs'), {JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/ajuda-wca.html','utf8');
function abrir(){
  const d=new JSDOM(html,{runScripts:'dangerously',pretendToBeVisual:true,beforeParse(w){
    w.scrollTo=()=>{}; w.AjudaBridge={fechar(){}};
  }});
  return d.window;
}
const w=abrir();
const abertosAoAbrir=[...w.document.querySelectorAll('details[open]')].length;
assert.equal(abertosAoAbrir,0,'o guia precisa nascer todo fechado');
// expande duas caixas e rola
const caixas=[...w.document.querySelectorAll('details')];
caixas[3].open=true; caixas[7].open=true;
w.document.querySelector('main').scrollTop=900;
assert.equal([...w.document.querySelectorAll('details[open]')].length,2);
w.close();
// reabre (novo carregamento, como ao fechar e abrir a janela)
const w2=abrir();
const abertos=[...w2.document.querySelectorAll('details[open]')].length;
const topo=w2.document.querySelector('main').scrollTop;
assert.equal(abertos,0,'ao reabrir, nada pode continuar expandido');
assert.equal(topo,0,'ao reabrir, o guia volta ao topo');
// buscar e limpar tambem zera (a busca tem espera de 120 ms)
const b=w2.document.getElementById('busca');
b.value='pix'; b.dispatchEvent(new w2.Event('input'));
setTimeout(()=>{
  assert([...w2.document.querySelectorAll('details[open]')].length>0,'a busca abre o que casa');
  b.value=''; b.dispatchEvent(new w2.Event('input'));
  setTimeout(()=>{
    assert.equal([...w2.document.querySelectorAll('details[open]')].length,0,'limpar a busca fecha tudo');
    // o serializador escreve "&" como "&amp;" ao ler innerHTML: aqui olha o TEXTO
    assert(!w2.document.body.textContent.includes('&amp;'),'sem &amp; no texto que ia para o catalogo');
    assert(w2.document.body.textContent.includes('Menu — SUPORTE & CONTA'),'titulo do menu com & cru');
    console.log('Guia: abre fechado, volta ao topo e nao guarda o que foi expandido OK');
    w2.close();
  },260);
},260);
