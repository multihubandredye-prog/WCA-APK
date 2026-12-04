// Regressão do print dev126: a ponte Kotlin manda a lista de contas como STRING JSON
// (carregarContas('[...]')), mas o JS avulso exigia um array e descartava tudo.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const pedidosCatalogo=[];
const CONTAS=JSON.stringify([
  {conta:'558197573129',dispositivo:'d1',nome:'Principal',estado:'CONECTADO',principal:true},
  {conta:'5581911112222',dispositivo:'d2',nome:'Secundária',estado:'CONECTADO'}
]);
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(dev,tipo){pedidosCatalogo.push([dev,tipo])},
    enviar(){},escolherMidia(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
// exatamente o que o Android faz: uma string, não um array
w.carregarContas(CONTAS);
// a conta virou cartao proprio no topo, no formato do editor de perfis
const linhas=[...doc.querySelectorAll('#app .account-row')];
assert.equal(linhas.length,2,'deveriam aparecer as 2 contas: '+linhas.length);
assert(linhas[0].textContent.includes('558197573129'),'conta principal ausente');
const marcada=doc.querySelector('#app .account-row.selected');
assert(marcada,'nenhuma conta marcada de cara');
assert(marcada.textContent.includes('558197573129'),'a marcada deveria ser a principal');
assert.equal(doc.querySelector('#app').textContent.includes('Nenhuma conta conectada'),false,
  'tela ainda diz que não há conta conectada');
// o catálogo só é pedido quando o seletor abre (não mais ao carregar as contas)
assert.deepEqual(pedidosCatalogo,[]);
[...doc.querySelectorAll('button')].find(b=>b.textContent.includes('ESCOLHER CONTATOS')).click();
assert.deepEqual(pedidosCatalogo,[['d1','contatos'],['d1','grupos']]);
[...doc.querySelectorAll('button')].find(b=>b.textContent.includes('CANCELAR')).click();
// lista vazia não é resposta final: a tela continua buscando (o núcleo pode estar subindo)
w.carregarContas(JSON.stringify([]));
assert(doc.querySelector('#app').textContent.includes('Buscando contas…'),'deveria continuar buscando');
assert.equal(doc.querySelector('#app').textContent.includes('Nenhuma conta conectada'),false);
// e o formato antigo (array) segue aceito, para a ponte antiga
w.carregarContas([{conta:'5581900000000',dispositivo:'d9',nome:'Terceira',estado:'CONECTADO'}]);
assert.equal(doc.querySelectorAll('#app .account-row').length,1);
// a principal vem marcada mesmo quando nao e a primeira da lista
w.carregarContas(JSON.stringify([
  {conta:'5581911112222',dispositivo:'d2',nome:'Comercial',estado:'CONECTADO'},
  {conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO',principal:true}]));
const sel1=doc.querySelector('#app .account-row.selected');
assert(sel1,'sem conta marcada');
assert(sel1.textContent.includes('558197573129'),'deveria marcar a principal, nao a primeira');
// clicar em outra conta troca a selecao
[...doc.querySelectorAll('#app .account-row')].find(r=>r.textContent.includes('Comercial')).click();
const sel2=doc.querySelector('#app .account-row.selected');
assert(sel2.textContent.includes('5581911112222'),'troca de conta nao marcou a escolhida');
// conta ainda conectando: avisa e nao deixa escolher contatos nem enviar
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTANDO'}]));
assert(doc.querySelector('#app').textContent.includes('ainda está conectando'),'sem aviso de conta conectando');
const escolherBtn=[...doc.querySelectorAll('button')].find(x=>x.textContent.includes('ESCOLHER CONTATOS'));
assert(escolherBtn.disabled,'deixou escolher contatos com conta desconectada');
// quando a conta conecta, a tela se ajusta sozinha (sem sair e voltar)
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO'}]));
const escolherBtn2=[...doc.querySelectorAll('button')].find(x=>x.textContent.includes('ESCOLHER CONTATOS'));
assert.equal(escolherBtn2.disabled,false,'botao continuou bloqueado depois de conectar');
assert.equal(doc.querySelector('#app').textContent.includes('ainda está conectando'),false,'aviso nao sumiu');
console.log('Contas avulsas: string JSON, array, vazio, principal, troca e conectando OK');
