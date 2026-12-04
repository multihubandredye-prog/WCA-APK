// Lista de destinatários com caixas de seleção: remover um ou vários.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(){},
    permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'Andredye',estado:'CONECTADO',principal:true}]));
w.eval(`AV.destinos=['120363183121120020@g.us','5581999999999@s.whatsapp.net','5581888888888@s.whatsapp.net'];
        AV.escolhidos=['5581999999999@s.whatsapp.net'];desenharAvulso();`);
const caixas=()=>[...doc.querySelectorAll('#app .destino-linha input')];
assert.equal(caixas().length,3,'as linhas deveriam ter caixa de seleção');
// nao deve restar botao vazio (a lixeira que nao renderizava)
assert.equal([...doc.querySelectorAll('#app .destino-linha button')].length,0,'ainda há botão de lixeira nas linhas');

// remover UM
caixas()[1].checked=true;caixas()[1].onchange();
assert.equal(w.eval('AV.marcados.length'),1);
const remover=[...doc.querySelectorAll('#app button')].find(b=>/^REMOVER \(1\)/.test(b.textContent.trim()));
assert(remover,'botão REMOVER (1) não apareceu');
remover.click();
assert.equal(w.eval('destinosFinais().length'),2,'sobrau destino depois de remover um');
assert.equal(w.eval("destinosFinais().some(d=>d.jid==='5581999999999@s.whatsapp.net')"),false,'removeu o destino errado');

// remover VARIOS pelo "Marcar todos"
const marcarTudo=doc.querySelector('#app .destino-marcar-tudo input');
marcarTudo.checked=true;marcarTudo.onchange();
assert.equal(w.eval('AV.marcados.length'),2,'marcar todos não marcou tudo');
const remover2=[...doc.querySelectorAll('#app button')].find(b=>/^REMOVER \(2\)/.test(b.textContent.trim()));
assert(remover2,'botão REMOVER (2) não apareceu');
remover2.click();
assert.equal(w.eval('destinosFinais().length'),0,'lista não esvaziou');
assert.equal(w.eval('AV.marcados.length'),0,'marcados ficaram pendurados');
assert(doc.querySelector('#app').textContent.includes('Nenhum destinatário na lista.'));

// marcar todos desmarca todos
w.eval(`AV.destinos=['5581111111111@s.whatsapp.net','5581222222222@s.whatsapp.net'];desenharAvulso();`);
const mt=doc.querySelector('#app .destino-marcar-tudo input');mt.checked=true;mt.onchange();
assert.equal(w.eval('AV.marcados.length'),2);
const mt2=doc.querySelector('#app .destino-marcar-tudo input');
mt2.checked=false;mt2.onchange();
assert.equal(w.eval('AV.marcados.length'),0,'desmarcar todos não limpou');
console.log('Lista avulsa: caixas, remover um, remover vários e marcar todos OK');
