// 13/12, 15:30: a caixa postal virou item do menu; antes o botao morava dentro das Configuracoes da
// API. A guarda cobra os tres fatos: o item esta no menu (icone de telefone, logo abaixo de
// "Configurações da API"), tocar nele so pede a acao -- nao salva nem ativa nada --, a tela da API
// ficou limpa (nem secao, nem CSS morto, nem ponte JavaScript), e as duas telas reiniciam a API pelo
// MESMO caminho.
const assert=require('node:assert/strict');const fs=require('fs');const {JSDOM}=require('jsdom');const {TextDecoder}=require('util');
const MENU='android-wca/app/src/main/assets/menu-wca.html';
const API='android-wca/app/src/main/assets/configuracoes-api.html';
const APIKT='android-wca/app/src/main/java/com/wca/independente/ConfiguracoesApi.kt';
const MAIN='android-wca/app/src/main/java/com/wca/independente/MainActivity.kt';

// 1) o item no menu
const html=fs.readFileSync(MENU,'utf8').replace('__PAUSED__','false').replace('__VERSAO__','0');
const chamadas=[];
const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=TextDecoder;w.MenuBridge={action:(id)=>chamadas.push(id)};}});
const doc=dom.window.document;
const item=doc.querySelector('[data-action="voicemail"]');
assert.ok(item,'o menu precisa ter o item da caixa postal');
assert.match(item.querySelector('.title').textContent,/Caixa postal/);
assert.match(item.querySelector('.subtitle').textContent,/Chamadas de/);
assert.ok(item.querySelector('svg path'),'o item tem de vir com o icone de telefone');
const acoes=[...doc.querySelectorAll('.item[data-action]')].map(x=>x.getAttribute('data-action'));
assert.equal(acoes.indexOf('voicemail'),acoes.indexOf('settings')+1,'a caixa postal vem logo abaixo de "Configurações da API"');
item.click();
assert.deepEqual(chamadas,['voicemail'],'tocar no item so pede a acao: sem salvar, sem ativar, sem fechar');

// 2) a tela da API nao fala mais de caixa postal (nem de resto do CSS antigo)
const apiHtml=fs.readFileSync(API,'utf8');
// 'caixaPostal' sozinho nao vale checar: o stub de teste que inventei no inicio deste arquivo contem
// a palavra. O que nao pode sobrar e' a SECAO, o CSS dela e a chamada real da ponte.
for(const fantasma of ['ac-entry','ac-open','acEntryPulse','GERENCIAR CAIXA POSTAL','ConfigBridge.caixaPostal'])
  assert(!apiHtml.includes(fantasma),`a tela da API ainda menciona ${fantasma}`);
assert.ok(apiHtml.includes('CONFIGURAÇÕES DA API'),'a tela da API continuou sendo a tela da API');

// 3) a ponte JavaScript caiu, mas o salvar da tela seguiu reiniciando
const apiKt=fs.readFileSync(APIKT,'utf8');
assert(!/fun caixaPostal\(/.test(apiKt),'a ponte caixaPostal() sobrou sem botao na tela');
assert(apiKt.includes('@JavascriptInterface fun salvar('),'o salvar da tela da API nao pode ter ido junto');

// 4) as duas telas reiniciam pelo mesmo caminho, e o menu entrega a acao
const main=fs.readFileSync(MAIN,'utf8');
assert(main.includes('"voicemail" to { abrirCaixaPostal() }'),'o mapa de acoes do menu nao tem a caixa postal');
assert(main.includes('CaixaPostal(this, worker, ::reiniciarApiDasTelas).abrir()'),'a caixa postal nao usa o reinicio das telas');
assert(main.includes('ConfiguracoesApi(this, worker, ::reiniciarApiDasTelas).abrir()'),'a tela da API nao usa o reinicio das telas');
assert.equal((main.match(/private fun reiniciarApiDasTelas/g)||[]).length,1,'o reinicio compartilhado tem de existir uma vez so');
assert.equal((main.match(/ApiLocal\.reiniciar\(applicationContext, report\)/g)||[]).length,2,'o reinicio com segunda tentativa sumiu');

console.log('Caixa postal: item do menu, tela da API limpa e reinicio compartilhado OK');
