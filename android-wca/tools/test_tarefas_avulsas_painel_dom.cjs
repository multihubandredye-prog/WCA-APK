// Painel de envio no modelo do multi-envios-disparos-wca:
// um bloco por tarefa, uma linha por operacao (destinatario + midia).
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(){},miniatura(){},
    permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));

// duas tarefas para o mesmo destinatario
w.envioProgresso(0,1,'@AndredyeAdm',1,2,'LOCALIZACAO');
w.envioFase(0,'enviando',1,'0|0');
w.envioOperacao('0|0',1,'@AndredyeAdm',1,1,'LOCALIZACAO');
assert(doc.querySelector('.progresso-overlay'),'painel não abriu');
assert.equal(doc.querySelectorAll('.progresso-item').length,1,'um bloco por tarefa');
assert.equal(doc.querySelectorAll('.progresso-op').length,1,'uma linha de operação');
assert.match(doc.querySelector('.progresso-titulo').textContent,/Tarefa 1/,'título diz a tarefa');
assert.match(doc.querySelector('.progresso-alvo').textContent,/@AndredyeAdm/,'mostra o destinatário');
assert.match(doc.querySelector('.progresso-alvo').textContent,/localização/i,'mostra o tipo do que está indo');

// três mídias da tarefa 2
w.envioProgresso(0,1,'@AndredyeAdm',2,2,'IMAGEM');
w.envioFase(0,'enviando',2,'1|0');
for(let pos=1;pos<=3;pos++) w.envioOperacao('1|0',2,'@AndredyeAdm',pos,3,'IMAGEM');
const bloco2=[...doc.querySelectorAll('.progresso-item')].find(b=>b.dataset.chave==='1|0');
assert.equal(bloco2.querySelectorAll('.progresso-op').length,3,'3 operações para 3 mídias');
assert.match(bloco2.textContent,/imagem 2\/3/i,'numera a mídia dentro da tarefa');
assert.match(bloco2.querySelector('.progresso-titulo').textContent,/Imagem/,'título do bloco mostra o tipo');

// resultado: verde e vermelho por operação
w.envioOperacaoFim('0|0',1,'@AndredyeAdm',1,true,'');
// a tarefa 2 tinha 3 midias: o Android fecha uma operacao por midia
w.envioOperacaoFim('1|0',2,'@AndredyeAdm',1,true,'');
w.envioOperacaoFim('1|0',2,'@AndredyeAdm',1,true,'');
w.envioOperacaoFim('1|0',2,'@AndredyeAdm',1,false,'Número inválido');
const bloco1=[...doc.querySelectorAll('.progresso-item')].find(b=>b.dataset.chave==='0|0');
assert(bloco1.classList.contains('done'),'bloco da tarefa 1 concluído');
assert.equal(bloco1.querySelector('.progresso-estado').textContent,'Enviado');
assert(bloco2.classList.contains('failed'),'bloco da tarefa 2 com falha');
assert.match(bloco2.textContent,/Número inválido/,'motivo aparece na operação');

w.envioResultado(true,'',2,2,'[]');
assert.equal(doc.querySelector('.progresso-pct').textContent,'100%');
console.log('Painel: bloco por tarefa, linha por operação, resultado por envio OK');
