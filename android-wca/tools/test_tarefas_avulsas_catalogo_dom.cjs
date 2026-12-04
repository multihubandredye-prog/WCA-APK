// Regressão dos prints dev129: o seletor ficava em "Carregando lista…" para sempre.
// Duas causas: a ponte mandava (id, json) e o Android entrega argumentos como TEXTO.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const pedidos=[];
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={
    carregarContas(){},enviar(){},escolherMidia(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true,
    // reproduz o WebView: todos os argumentos chegam como string
    buscarCatalogo(dev,tipo,req){pedidos.push([String(dev),String(tipo),String(req)])}
  };}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO',principal:true}]));
[...doc.querySelectorAll('button')].find(b=>b.textContent.includes('ESCOLHER CONTATOS')).click();
assert.equal(pedidos.length,2,'deveria pedir contatos e grupos');
// o id chega como texto, igual ao WebView
const [dev,tipo,idTexto]=pedidos[0];
assert.equal(dev,'d1');assert.equal(tipo,'contatos');
// resposta com a assinatura real (id, tipo, json, erro) — e id como texto
w.catalogoRecebido(idTexto,tipo,JSON.stringify([{jid:'5581999999999@s.whatsapp.net',nome:'Fulano'}]),'');
assert.equal(doc.querySelector('#lista-catalogo').textContent.includes('Fulano'),true,'contato não apareceu: '+doc.querySelector('#lista-catalogo').textContent.slice(0,80));
assert.equal(doc.querySelector('#lista-catalogo').textContent.includes('Carregando lista…'),false,'ficou carregando');
// grupos também
w.catalogoRecebido(pedidos[1][2],'grupos',JSON.stringify([{jid:'120363000000000000@g.us',nome:'Grupo X'}]),'');
w.eval("seletor.aba='grupos';renderSeletor()");
assert.equal(doc.querySelector('#lista-catalogo').textContent.includes('Grupo X'),true,'grupo não apareceu');
// erro explícito vira mensagem, não espera eterna
w.catalogoRecebido(w.eval('seletor.id'),'grupos','[]','A API não confirmou a consulta.');
assert.equal(doc.querySelector('#lista-catalogo').textContent.includes('Não foi possível carregar'),true,'erro não foi mostrado');
assert.equal(doc.querySelector('#lista-catalogo').textContent.includes('Carregando lista…'),false,'erro ainda mostra carregando');
console.log('Catálogo avulso: assinatura real, id como texto, contatos, grupos e erro OK');
