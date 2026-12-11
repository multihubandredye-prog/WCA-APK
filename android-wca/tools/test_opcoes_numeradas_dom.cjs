const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const d=new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8'),{runScripts:'dangerously',beforeParse(w){w.FluxosBridge={carregar(){}};w.confirm=()=>true;w.scrollTo=()=>{}}}),w=d.window;
w.iniciar();w.eval("atual.atendimento=true;atual.etapas[0].opcoes.push({resposta:'A',descricao:'Teste',destino:atual.inicio},{resposta:'B',descricao:'Outra',destino:atual.inicio});render()");
// 11/12, 08:34 (GIF): a tela principal e' a LISTA das regras; os campos da regra vivem na tela
// dela, aberta ao tocar no card curto. O teste entra nela antes de medir.
w.document.querySelector('.rule-row').click();assert(w.document.querySelector('.regra-topo'),'tocar no card nao abriu a tela da regra');
// Cada item do submenu e' um card (10/12, 21:55). A numeracao que a pessoa precisa ver fica no
// titulo do card -- "Opcao 1 -- A" -- junto com a resposta digitada (22:40: sem a resposta no
// titulo, o item e a regra de dentro tinham o mesmo nome escrito duas vezes na pilha), e os
// campos passam a se chamar Receber/Descricao,
// igual ao AutoResponder. Remover o primeiro renumera o que sobra, sem tocar na resposta.
let options=w.document.querySelectorAll('.submenu-card');assert.equal(options.length,2,'cards de submenu: '+options.length);
const titulo=(x)=>x.querySelector('.sc-title').textContent;
const rotulos=(x)=>[...x.querySelectorAll('label')].map(l=>l.textContent.trim());
assert.equal(titulo(options[0]),'Opção 1 — A','o titulo do item comeca com a numeracao e mostra o que o cliente manda: '+titulo(options[0]));
assert.equal(titulo(options[1]),'Opção 2 — B','titulo do segundo item: '+titulo(options[1]));
assert.deepEqual(rotulos(options[0]),['Receber','Descrição','Enviar','Ir para'],JSON.stringify(rotulos(options[0])));
assert.deepEqual(rotulos(options[1]),['Receber','Descrição','Enviar','Ir para'],JSON.stringify(rotulos(options[1])));
assert.equal(options[0].querySelectorAll('input')[1].placeholder,'Opcional');
assert.equal(options[1].querySelectorAll('input')[1].placeholder,'Opcional');
assert.equal(options[0].querySelector('input').value,'A');assert.equal(options[1].querySelector('input').value,'B');
assert(w.document.querySelector('style').textContent.includes('.submenu-card{border:.14rem solid #2f7d3f'),'o card de submenu nao tem borda propria');
options[0].querySelector('[aria-label="Remover opção"]').click();assert(w.document.querySelector('.remove-overlay').textContent.includes('Resposta: A'));
w.document.querySelector('.remove-overlay button.danger').click();
options=w.document.querySelectorAll('.submenu-card');assert.equal(options.length,1);
assert.equal(titulo(options[0]),'Opção 1 — B','o que sobrou deveria ser renumerado: '+titulo(options[0]));
assert.equal(options[0].querySelector('input').value,'B');assert.equal(w.eval('atual.etapas[0].opcoes[0].resposta'),'B');
d.window.close();console.log('Cards de submenu numerados, sem alterar as respostas OK');
