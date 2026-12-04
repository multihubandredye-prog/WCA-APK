// Grupo existente na aba ENVIOS (dev164): foto, nome, anuncio e sair.
// Roda: NODE_PATH=/tmp/pwshim/node_modules:/tmp/domtest/node_modules node tools/test_grupo_existente_dom.cjs
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const GRUPO='120363000000000001@g.us', OUTRO='120363000000000002@g.us';
let enviado=null, galeria=0, pedidos=[], miniaturas=[];
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(j){enviado=JSON.parse(j)},
    retomarProgresso(){},escolherMidia(){galeria++},avatarDoGrupo(dev,jid){pedidos.push(jid)},
    miniaturaDoGrupo(jid,token){miniaturas.push(jid+'|'+token)}}}}),w=d.window,doc=w.document;
const b=s=>[...doc.querySelectorAll('button')].find(x=>x.textContent.trim()===s);
const tile=s=>[...doc.querySelectorAll('.task-picker-tile')].find(x=>x.textContent.includes(s));
const acao=()=>JSON.parse(w.eval('JSON.stringify(atual.etapas[0].acoes[0])'));
const add=s=>{b('+ ADICIONAR TAREFA DE ENVIO').click();assert(tile(s),'tile ausente: '+s);tile(s).click()};
w.carregarContas([{conta:'558197573129',dispositivo:'d1',nome:'Principal',estado:'CONECTADO',principal:true}]);

// 1) os quatro tiles existem e so na aba ENVIOS
for(const t of ['Alterar avatar do grupo','Alterar nome do grupo','Modo anúncio do grupo','Eliminar grupos']){
  b('+ ADICIONAR TAREFA DE ENVIO').click();assert(tile(t),'tile ausente: '+t);
}
b('CANCELAR').click();
console.log('OK os quatro tiles aparecem na aba ENVIOS');

// 2) foto: escolher o grupo (um so), escolher da galeria e remover
add('Alterar avatar do grupo');
let a=acao();assert.equal(a.tipo,'GRUPO_IMAGEM');
assert.deepEqual(a.alvos,[]);
assert.equal(w.eval('naoUsaDestinos()'),true,'foto do grupo nao usa lista de destinatarios');
// Um grupo escolhido: marcar o segundo TROCA a escolha (limite 1) em vez de somar.
w.eval(`abrirSeletorDestinos([],j=>{atual.etapas[0].acoes[0].alvos=j.slice(0,1);desenharAvulso()},['grupos'],1)`);
assert(w.eval('seletor.limite')===1,'o seletor precisa de limite 1');
w.eval(`catalogoRecebido(seletor.id,'grupos',JSON.stringify([{jid:'${GRUPO}',nome:'Grupo A'},{jid:'${OUTRO}',nome:'Grupo B'}]),'')`);
const caixas=[...doc.querySelectorAll('#lista-catalogo input[type=checkbox]')];
assert.equal(caixas.length,2,'lista do seletor sem os dois grupos');
caixas[0].checked=true;caixas[0].onchange();
caixas[1].checked=true;caixas[1].onchange();
assert.deepEqual([...w.eval('[...seletor.selecionados]')],[OUTRO],'marcar outro troca o anterior');
w.eval('fecharSeletor(true)');
a=acao();assert.deepEqual(a.alvos,[OUTRO],'um grupo so: '+JSON.stringify(a.alvos));
// a galeria recebe o clique
const escolher=b('ESCOLHER IMAGEM');assert(escolher,'botao de galeria ausente');
escolher.click();assert.equal(galeria,1,'escolherMidia nao foi chamado');
w.eval("midiasRecebidas(JSON.stringify(['0123456789abcdef0123456789abcdef']))");
a=acao();assert.equal(a.conteudo,'0123456789abcdef0123456789abcdef','token da imagem');
// A foto ATUAL do grupo aparece no painel assim que ele e escolhido.
assert(pedidos.includes(OUTRO),'o app nao pediu a foto atual do grupo: '+JSON.stringify(pedidos));
assert(doc.querySelector('.grupo-foto-atual'),'quadro da foto atual ausente');
w.eval(`avatarDoGrupoRecebido('${OUTRO}','AAAA')`);
const img=doc.querySelector('img[data-foto-grupo]');
assert(img && img.src.startsWith('data:image/jpeg;base64,'),'a foto atual nao pintou');
console.log('OK foto atual do grupo: pedida e exibida');

// 2b) TROCAR a foto de novo na MESMA tela (o bug: ficava preso na primeira)
const SEGUNDA='fedcba9876543210fedcba9876543210';
b('TROCAR IMAGEM').click();
assert.equal(galeria,2,'a galeria precisou abrir de novo');
w.eval(`midiasRecebidas(JSON.stringify(['${SEGUNDA}']))`);
a=acao();
assert.equal(a.conteudo,SEGUNDA,'a segunda imagem precisa substituir a primeira: '+a.conteudo);
assert(!a.tarefaImagem,'foto do grupo nao pode virar tarefaImagem');
// A miniatura da imagem escolhida aparece na propria tarefa.
assert(miniaturas.some(x=>x.endsWith('|'+SEGUNDA)),'o app nao pediu a miniatura da imagem escolhida: '+JSON.stringify(miniaturas));
w.eval(`avatarDoGrupoRecebido('${OUTRO}','','QUJD')`);
const escolhida=doc.querySelector('img[data-foto-escolhida]');
assert(escolhida && escolhida.src.startsWith('data:image/jpeg;base64,'),'a imagem escolhida nao apareceu no painel');
console.log('OK trocar a foto de novo substitui a anterior na mesma tela');

// 3) remover a foto: botao zera o token
const remover=b('REMOVER FOTO');assert(remover,'botao de remover foto ausente');
remover.click();
a=acao();assert.equal(a.conteudo,'','sem token = remover a foto');
console.log('OK remover a foto zera a imagem');

// 4) nome: um grupo + nome novo
w.eval('atual.etapas[0].acoes.length=0;tarefasAbertas=new WeakSet();desenharAvulso()');
add('Alterar nome do grupo');
w.eval(`atual.etapas[0].acoes[0].alvos=['${GRUPO}'];desenharAvulso()`);
let campo=doc.querySelector('.task-panel input');
assert(campo,'campo do nome ausente');
campo.value='Equipe nova';campo.oninput({target:campo});
a=acao();assert.equal(a.conteudo,'Equipe nova');assert.deepEqual(a.alvos,[GRUPO]);
console.log('OK nome do grupo');

// 5) anuncio: ligar/desligar
w.eval('atual.etapas[0].acoes.length=0;tarefasAbertas=new WeakSet();desenharAvulso()');
add('Modo anúncio do grupo');
w.eval(`atual.etapas[0].acoes[0].alvos=['${GRUPO}'];desenharAvulso()`);
a=acao();assert.equal(a.conteudo,'1','padrao e ativar');
b('Desativar o modo anúncio').click();
a=acao();assert.equal(a.conteudo,'0');
console.log('OK modo anuncio alterna 1/0');

// 6) eliminar: varios grupos + opcao APAGAR_HISTORICO
w.eval('atual.etapas[0].acoes.length=0;tarefasAbertas=new WeakSet();desenharAvulso()');
add('Eliminar grupos');
w.eval(`atual.etapas[0].acoes[0].alvos=['${GRUPO}','${OUTRO}'];desenharAvulso()`);
a=acao();assert.equal(a.alvos.length,2,'eliminar aceita varios');
// Sair nao leva opcao: a API so aceita group_id.
assert.equal(doc.querySelector('.task-panel input[type=checkbox]'),null,'nao deve haver checkbox');
a=acao();assert.deepEqual(a.opcoes,[]);

// 7) enviar: os quatro vao sem destinatario e com os JIDs de grupo
b('ENVIAR AGORA').click();
assert(enviado,'nao enviou');
assert.equal(enviado.acoes[0].tipo,'GRUPO_SAIR');
assert.deepEqual(enviado.acoes[0].alvos,[GRUPO,OUTRO],'alvos: '+JSON.stringify(enviado.acoes[0].alvos));
assert.deepEqual(enviado.acoes[0].opcoes,[],'sair nao manda opcao');
assert.equal(enviado.destinos.length,0,'grupo nao vira destinatario de envio');
console.log('OK enviar sem destinatario: '+JSON.stringify(enviado.acoes[0]));
console.log('Todos os cenarios de grupo existente passaram');
