const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let enviado=null, pedidosCatalogo=[], tipoPedido=null;
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(d,t){pedidosCatalogo.push([d,t])},
    enviar(j){enviado=JSON.parse(j)},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true,
    escolherMidia(t){tipoPedido=t}}}}),w=d.window,doc=w.document;
const b=s=>[...doc.querySelectorAll('button')].find(x=>x.textContent.trim()===s);
const contem=s=>[...doc.querySelectorAll('button')].find(x=>x.textContent.includes(s));
// 1) contas
w.carregarContas([{conta:'558197573129',dispositivo:'d1',nome:'Principal',estado:'CONECTADO',principal:true}]);
// 2) numero avulso (discreto, dentro de "Numero ou grupo avulso")
const caixa=doc.querySelector('#destinos-caixa'); assert(caixa,'sem caixa de avulso');
caixa.value='5581888888888\n+55 (81) 97777-6666\n120363000000000000@g.us';
b('ADICIONAR ESTE DESTINO').click();
assert.equal(w.eval('destinosFinais().length'),3,'avulsos nao entraram');
// a tela principal nao pode virar mural de contatos: os unicos botoes por pessoa sao as lixeiras
assert.equal(doc.querySelectorAll('#app .picker-row').length,0,'lista de contatos vazou para a tela principal');
assert(doc.querySelector('#app').textContent.includes('ALTERAR SELEÇÃO')||doc.querySelector('#app').textContent.includes('ESCOLHER CONTATOS E GRUPOS'),'sem botao de selecao');
// ordem dos cartoes: conta, quem recebe, tarefas, envio
const ordem=[...doc.querySelectorAll('#app > * ')][0] ? [...doc.querySelectorAll('#app > div, #app > section')].map(c=>(c.querySelector('h2,h3')||{}).textContent||'').map(t=>t.trim()).filter(Boolean) : [];
assert.deepEqual(ordem.slice(0,4),['Conta que envia','Quem vai receber','Tarefas','Envio'],'ordem dos cartoes: '+JSON.stringify(ordem));
console.log('OK ordem dos cartoes:',ordem.join(' > '));
console.log('OK avulsos: 2 numeros + 1 grupo');

// 3) seletor de contatos e grupos (o mesmo do editor de perfis)
b('ESCOLHER CONTATOS E GRUPOS').click();
assert(doc.querySelector('#lista-catalogo'),'seletor nao abriu');
assert.equal(pedidosCatalogo.length,2,'deveria pedir contatos e grupos: '+JSON.stringify(pedidosCatalogo));
// assinatura real da ponte: catalogoRecebido(id, tipo, json, erro)
const idCat=w.eval('seletor.id');
w.catalogoRecebido(idCat,'contatos',JSON.stringify([{jid:'5581999999999@s.whatsapp.net',nome:'Fulano'},{jid:'5581966665555@s.whatsapp.net',nome:'Beltrano'}]));
w.catalogoRecebido(idCat,'grupos',JSON.stringify([{jid:'120363000000000001@g.us',nome:'Grupo Y'}]));
console.log('OK catalogo no seletor:',pedidosCatalogo);
assert(doc.querySelector('#lista-catalogo').textContent.includes('Fulano'),'contatos nao apareceram');
// marca Fulano e troca para a aba de grupos
const linhaFulano=[...doc.querySelectorAll('#lista-catalogo .picker-row')].find(r=>r.textContent.includes('Fulano'));
assert(linhaFulano,'linha do contato ausente');
const check=linhaFulano.querySelector('input');check.checked=true;check.onchange();
assert.equal(w.eval('seletor.selecionados.size'),4,'selecao deveria juntar 3 avulsos + Fulano');
contem('CONCLUIR').click();
const finais=w.eval('JSON.stringify(destinosFinais())');
console.log('lista final:',finais);
assert.equal(w.eval('destinosFinais().length'),4,'Fulano nao entrou na lista');
// 3) adiciona uma tarefa de texto pelo seletor do editor
b('+ ADICIONAR TAREFA DE ENVIO').click();
const tiles=[...doc.querySelectorAll('.task-picker-tile strong')].map(x=>x.textContent);
console.log('tiles na aba avulsa:',tiles.length,tiles.slice(0,3));
[...doc.querySelectorAll('.task-picker-tile')].find(x=>x.querySelector('strong').textContent==='Texto').click();
w.eval("atual.etapas[0].acoes[0].conteudo='Olá a todos';render()");
// 4) enviar
w.eval("atual.etapas[0].acoes[0].conteudo='Olá a todos';render()");
const btn=[...doc.querySelectorAll('button')].find(x=>/ENVIAR AGORA/.test(x.textContent));
assert(btn,'sem botao enviar'); btn.click();
console.log('payload:',JSON.stringify(enviado));
assert(enviado,'nao enviou');
assert.equal(enviado.destinos.length,4);
assert.equal(enviado.acao.tipo,'TEXTO');
assert.equal(enviado.acao.conteudo,'Olá a todos');
assert.equal(enviado.conta,'558197573129');
console.log('OK envio montado');
// 5) resultado
w.envioProgresso(0,4,'Fulano');
w.envioResultado(true,'',3,4,JSON.stringify([{rotulo:'Grupo X',erro:'sem permissão'}]));
assert(doc.body.textContent.includes('Envio concluído'));
assert(doc.body.textContent.includes('3/4'));
// A aba avulsa nao herda a moldura do editor: sem rodape "SALVAR PERFIL" e sem o seletor
// "Enviar ... para" (o destino e a lista de cima).
const texto=doc.querySelector('#app').textContent;
assert.equal(texto.includes('SALVAR PERFIL'),false,'rodape do editor vazou para a aba avulsa');
assert.equal(texto.includes('Conversa que acionou'),false,'seletor de destino do editor vazou');
assert.equal(texto.includes('Buscando contas'),false,'cabecalho de contas do editor vazou');
assert.equal(doc.querySelector('#editor-footer').hidden,true,'rodape do editor deveria ficar oculto');
console.log('DOM OK: avulso, seletor do editor, tarefa, envio, resultado e moldura limpa');
