const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(){}}}}),w=d.window;
// 12/12, 11:36: o SALVAR abriu a janela do que falta; a dica aparece ao tocar no item, que e' o que
// a pessoa faz na vida real. Sem o toque, a guarda cobriria o comportamento anterior a 1.1.98.
const tocarFalta=(w,re)=>{if(!w.document.querySelector('.problemas-overlay'))return '';
  const it=[...w.document.querySelectorAll('.problemas-item')].find((x)=>!re||re.test(x.textContent));
  if(!it)return '';const txt=it.textContent;it.click();return txt};
const b=s=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===s);
// cabeçalho espaçado por CSS, resumo com quebra de linha e fileiras de campo
for(const regra of ['.trigger-head strong{display:flex','.trigger-head .stage-toggle{gap:','.trigger-head .stage-toggle>span.muted{flex:','white-space:normal','.field-row{display:flex','.unit-toggle{','.account-row[disabled]','span.resumo-faixa{flex:1 1 100%;order:3}','.stage-chevron{margin-left:auto}'])assert(html.includes(regra),regra);
w.iniciar();[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Texto específico').click();b('CRIAR PERFIL').click();
b('+ ADICIONAR GATILHO').click();
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Faixa de horário').click();
const resumo=()=>w.document.querySelector('.resumo-faixa').textContent;
assert.match(resumo(),/09:00–18:00/);
// resumo atualiza ao editar horas e dias, sem render geral
const tempos=[...w.document.querySelectorAll('.trigger-card input[type=time]')];
const antes=w.document.querySelector('.resumo-faixa');
tempos[0].value='10:30';tempos[0].dispatchEvent(new w.Event('input',{bubbles:true}));
assert.match(resumo(),/10:30–18:00/);assert.equal(w.document.querySelector('.resumo-faixa'),antes);
const dias=[...w.document.querySelectorAll('.week-grid .week-day input')];
dias[2].checked=true;dias[2].dispatchEvent(new w.Event('change',{bubbles:true}));
dias[4].checked=true;dias[4].dispatchEvent(new w.Event('change',{bubbles:true}));
assert.match(resumo(),/Qua Sex/);
// A cada estilo Tasker: marcado mostra valor + unidade
let chk=w.document.querySelector('.repeat-row input[type=checkbox]');
assert.equal(chk.checked,false);
assert.equal(w.document.querySelectorAll('.repeat-row input[type=number]').length,0);
chk.checked=true;chk.dispatchEvent(new w.Event('change',{bubbles:true}));
assert.equal(w.eval('atual.intervaloFaixaMin'),60);
assert.match(resumo(),/a cada 1 h/);
let num=w.document.querySelector('.repeat-row input[type=number]');
assert.equal(num.value,'1');
// botão único alterna h/m; unidade à esquerda, dígitos à direita, ajuda na fileira
let un=w.document.querySelector('.unit-toggle');
assert.equal(un.textContent,'h');assert.equal(un.getAttribute('aria-label'),'Horas');
assert.deepEqual([...w.document.querySelector('.repeat-row').children].map(x=>x.tagName),['LABEL','BUTTON','INPUT','DETAILS']);
un.click();un=w.document.querySelector('.unit-toggle');
assert.equal(un.textContent,'m');assert.equal(un.getAttribute('aria-label'),'Minutos');
assert(w.document.querySelector('.repeat-row .help summary'));
num=w.document.querySelector('.repeat-row input[type=number]');
assert.equal(num.value,'1');assert.equal(w.eval('atual.intervaloFaixaMin'),1);
num.value='90';num.dispatchEvent(new w.Event('input',{bubbles:true}));
assert.equal(w.eval('atual.intervaloFaixaMin'),90);
assert.match(resumo(),/a cada 90 min/);
// validação: repetição fora da faixa e bloco inicial sem destinatários fixos
w.eval("atual.conta='5511';atual.dispositivo='dev1';atual.gatilhos[0].texto='oi'");
num.value='0';num.dispatchEvent(new w.Event('input',{bubbles:true}));
assert.throws(()=>w.eval('validar(atual)'),/repetição/);
num.value='30';num.dispatchEvent(new w.Event('input',{bubbles:true}));
assert.throws(()=>w.eval('validar(atual)'),/destinatários/);
w.eval("atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'Oi',opcoes:[],tarefaTexto:{destino:'USUARIOS',destinatarios:['5581999999999'],encaminhada:false,duracao:0,digitando:0}})");
w.eval('validar(atual)');
assert(w.eval('perfilTexto(atual)'));
// Início/Fim com ajuda própria à direita; conta conectando desabilitada com estado
assert.equal(w.document.querySelectorAll('.field-row').length,2);
assert.equal(w.document.querySelectorAll('.field-row .help summary').length,2);
w.eval("carregarContas(JSON.stringify([{conta:'5511',dispositivo:'d1',nome:'Eu',estado:'CONECTADO'},{conta:'',dispositivo:'d2',nome:'Linha 2',estado:'CONECTANDO'}]))");
const rows=[...w.document.querySelectorAll('.account-row')];
assert.equal(rows.length,2);assert.equal(rows[0].disabled,false);assert.equal(rows[1].disabled,true);
assert.match(rows[1].textContent,/Conectando…/);
// aviso antigo some ao adicionar gatilho
w.eval("$('status').textContent='Escolha ao menos um gatilho.'");
b('+ ADICIONAR GATILHO').click();
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Mídias').click();
assert.equal(w.document.querySelector('#status').textContent,'');
// desmarcar remove a repetição e o resumo volta ao filtro
chk=w.document.querySelector('.repeat-row input[type=checkbox]');
chk.checked=false;chk.dispatchEvent(new w.Event('change',{bubbles:true}));
assert(!('intervaloFaixaMin' in w.eval('atual')));
assert(!resumo().includes('a cada'));
// A cada sem destinatários avisa na tarefa e o erro aponta o campo
w.eval("atual.intervaloFaixaMin=30;atual.etapas[0].acoes[0].tarefaTexto.destino='CONVERSA_DO_EVENTO';atual.etapas[0].acoes[0].tarefaTexto.destinatarios=[];render()");
// a explicacao virou a bolinha de ajuda da faixa (nao ha mais .notice ali)
assert([...w.document.querySelectorAll('.help-bubble')].some(x=>/destinatários definidos nas tarefas/.test(x.textContent)),
  'a faixa com A cada precisa dizer que envia para os destinatários das tarefas');
w.salvar();tocarFalta(w,/destinatário/);
assert.match(w.document.querySelector('.erro-campo').textContent,/Escolha ao menos um destinatário para esta tarefa\.?/);
assert.equal(w.document.querySelector('#status').textContent,'');
w.eval("atual.etapas[0].acoes[0].tarefaTexto.destino='USUARIOS';atual.etapas[0].acoes[0].tarefaTexto.destinatarios=['5581999999999'];render();salvar()");
assert(w.eval('!!gravando'));
d.window.close();console.log('Faixa: resumo vivo, A cada horas/minutos, validação e aviso OK');
