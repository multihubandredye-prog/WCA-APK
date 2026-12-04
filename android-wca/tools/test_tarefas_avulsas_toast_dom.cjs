// As mensagens usavam o #status herdado do editor, que fica oculto nesta aba.
// Resultado: "Envio carregado..." e os erros nunca apareciam.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},salvarEnvio(){},listarEnvios(){},
    escolherMidia(){},miniatura(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));
const status=doc.getElementById('status');
const escondido=w.getComputedStyle(status).visibility==='hidden'||w.getComputedStyle(status).display==='none';

w.aviso('Envio carregado. Ajuste o que quiser e envie de novo.','ok');
let t=doc.querySelector('.toast');
assert(t,'aviso não virou toast');
assert.match(t.textContent,/Envio carregado/);
assert.equal(t.getAttribute('role'),'status','toast precisa ser anunciado');

// erro fica marcado como erro
w.aviso('Adicione pelo menos um destinatário.','erro');
t=doc.querySelector('.toast');
assert.equal(t.dataset.tipo,'erro');

// repetir a mesma mensagem não empilha toasts
w.aviso('Teste repetido');
w.aviso('Teste repetido');
assert.equal(doc.querySelectorAll('.toast').length,1,'mensagem repetida não deve empilhar');

// a faixa amarela herdada (#status) nao aparece mais na aba avulsa
const css=html.match(/body\.aba-avulsa #status\{[^}]*\}/);
assert(css,'faltou esconder o #status do editor na aba avulsa');
assert.match(css[0],/display:none/);
console.log('Toast: avisos visíveis, sem empilhar, com tipo OK');
