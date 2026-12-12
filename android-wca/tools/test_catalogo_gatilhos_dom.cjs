const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');let saved;
const d=new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8'),{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(s){saved=JSON.parse(s)}}}}),w=d.window;
// 12/12, 11:36: o SALVAR abriu a janela do que falta; a dica aparece ao tocar no item, que e' o que
// a pessoa faz na vida real. Sem o toque, a guarda cobriria o comportamento anterior a 1.1.98.
const tocarFalta=(w,re)=>{if(!w.document.querySelector('.problemas-overlay'))return '';
  const it=[...w.document.querySelectorAll('.problemas-item')].find((x)=>!re||re.test(x.textContent));
  if(!it)return '';const txt=it.textContent;it.click();return txt};
const b=s=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===s);
w.iniciar();assert(w.document.querySelector('.catalog-icon svg'));assert.equal(b('CRIAR PERFIL').disabled,true);[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Texto específico').click();assert.equal(b('CRIAR PERFIL').disabled,false);b('CRIAR PERFIL').click();assert(w.document.querySelector('.trigger-icon svg'));assert(b('+ ADICIONAR GATILHO').classList.contains('btn-gatilho'));assert(b('+ ADICIONAR TAREFA DE ENVIO').classList.contains('btn-tarefa'));
// sem os 4 separados no catálogo; adiciona mídias e escolhe formatos
b('+ ADICIONAR GATILHO').click();
assert(![...w.document.querySelectorAll('.catalog-item strong')].some(x=>['Imagem','Áudio','Vídeo','Documento ou arquivo'].includes(x.textContent)));
assert(![...w.document.querySelectorAll('.catalog-item strong')].some(x=>x.textContent==='Horário marcado'));
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Mídias').click();
assert.deepEqual([...w.eval('atual.gatilhos.map(g=>g.tipo)')],['TEXTO','MIDIA']);
assert.equal(w.document.querySelectorAll('.trigger-tab').length,2);
const linhaAdd=w.document.querySelector('.trigger-add-row');assert(linhaAdd);
assert.equal(linhaAdd.firstElementChild.textContent,'+ ADICIONAR GATILHO');
assert.equal(linhaAdd.lastElementChild.className,'help');
let chips=[...w.document.querySelectorAll('.trigger-card')][1].querySelectorAll('.format-chip');
assert.equal(chips.length,28);chips[1].click();chips=([...w.document.querySelectorAll('.trigger-card')][1].querySelectorAll('.format-chip'));
assert.equal(chips[1].getAttribute('aria-pressed'),'true');assert.deepEqual([...w.eval('atual.gatilhos[1].formatos')],['.png']);
// E com tipos distintos bloqueia com erro junto ao campo
[...w.document.querySelectorAll('.trigger-tab')].find(x=>x.textContent.includes('(E)')).click();
w.eval("atual.nome='T';atual.conta='1';atual.dispositivo='d';atual.gatilhos[0].texto='oi';atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'x',opcoes:[]})");w.salvar();tocarFalta(w,/dois tipos/);
assert(!saved);assert.match(w.document.querySelector('.erro-campo').textContent,/dois tipos/);
w.eval("atual.operadorGatilhos='OU'");w.salvar();
assert.deepEqual(saved.fluxos[0].gatilhos.map(g=>g.tipo),['TEXTO','MIDIA']);assert.equal(saved.fluxos[0].operadorGatilhos,'OU');assert.equal(saved.fluxos[0].tipoGatilho,'QUALQUER');w.salvo(true,'OK');
// faixa de horário pelo catálogo
w.eval('solicitarEditor(documento.fluxos[0])');b('+ ADICIONAR GATILHO').click();
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Faixa de horário').click();
assert(w.eval('atual.horarioAtivo'));assert(w.document.body.textContent.includes('09:00'));
// extensão livre no cartão Mídias: inválida avisa, válida fora dos chips lista
let mid=[...w.document.querySelectorAll('.trigger-card')].find(x=>x.textContent.includes('Mídias'));
mid.querySelector('.stage-toggle').click();
mid=[...w.document.querySelectorAll('.trigger-card')].find(x=>x.textContent.includes('Mídias'));
let ext=mid.querySelector('input');ext.value='pdf';ext.dispatchEvent(new w.Event('input'));
[...mid.querySelectorAll('button')].find(x=>x.textContent==='ADICIONAR').click();
assert.match(w.document.querySelector('#status').textContent,/extensão válida/);
ext.value='.7z';ext.dispatchEvent(new w.Event('input'));
[...mid.querySelectorAll('button')].find(x=>x.textContent==='ADICIONAR').click();
assert(w.eval('atual.gatilhos[1].formatos.includes(".7z")'));
mid=[...w.document.querySelectorAll('.trigger-card')].find(x=>x.textContent.includes('Mídias'));
assert(mid.textContent.includes('.7z'));
// remove gatilho com confirmação identificada
mid.querySelector('[aria-label="Remover gatilho"]').click();
assert(w.document.querySelector('.remove-overlay').textContent.includes('Mídias'));
w.document.querySelector('.remove-overlay button.danger').click();
assert(!w.eval('atual.gatilhos.some(g=>g.tipo==="MIDIA")'));
// na criacao o agendamento de um horario so' aparece junto (e so' ali: em
// "+ ADICIONAR GATILHO" ele e' filtrado, como conferido la em cima)
w.iniciar();
assert([...w.document.querySelectorAll('.catalog-item strong')].some(x=>x.textContent==='Horário marcado'),
  'a criacao precisa oferecer o horário marcado');
assert.equal(w.eval("itensCatalogo('adicionar').includes('HORARIO')"),false,'adicionar não pode oferecer o agendamento');
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Faixa de horário').click();
b('CRIAR PERFIL').click();
assert.equal(w.eval('atual.tipoGatilho'),'QUALQUER');assert.deepEqual([...w.eval('atual.gatilhos')],[]);assert.equal(w.eval('atual.horarioAtivo'),true);
assert.equal(w.eval('atual.intervaloFaixaMin'),60);assert(w.document.querySelector('.resumo-faixa').textContent.includes('a cada'));
assert(![...w.document.querySelectorAll('.notice')].some(x=>x.textContent.includes('gatilho')));
// sem A cada e sem gatilho, o aviso orienta a ativar a repetição
let chkRep=w.document.querySelector('.repeat-row input[type=checkbox]');chkRep.checked=false;chkRep.dispatchEvent(new w.Event('change',{bubbles:true}));
assert([...w.document.querySelectorAll('.notice')].some(x=>x.textContent.includes('ative o A cada')));
w.eval("atual.nome='F';atual.conta='1';atual.dispositivo='d'");w.salvar();tocarFalta(w,/ative o A cada/);assert.match(w.document.querySelector('.erro-campo').textContent,/ative o A cada/);
w.carregar(JSON.stringify({versao:1,fluxos:[{id:'h',nome:'Legado',conta:'c',dispositivo:'d',origem:'INDIVIDUAL',tipoGatilho:'HORARIO',comparacao:'IGUAL',gatilho:'',horaAgendada:'08:00',modoAgendamento:'SEMANAL',diasAgendamento:[],inicio:'e',ativo:false,etapas:[{id:'e',acoes:[{tipo:'TEXTO',conteudo:'x',opcoes:[]}],opcoes:[],mostrarMenu:false}]}]}));
w.eval('solicitarEditor(documento.fluxos[0])');assert.match(w.document.body.textContent,/Horário marcado/);
// 11/12, 18:04: a confirmacao do perfil saiu do Android e virou uma camada do documento
// (confirmarJanela): recusar e aceitar sao os dois botoes da caixa, na ordem.
const recusarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[0].click();
assert(!q.document.querySelector('.remove-overlay'),'CANCELAR nao fechou a caixa')};

const aceitarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[1].click();
assert(!q.document.querySelector('.remove-overlay'),'CONTINUAR nao fechou a caixa')};
b('USAR GATILHOS DE MENSAGEM').click();assert.equal(w.eval('atual.tipoGatilho'),'HORARIO','trocou sem confirmar');aceitarCaixa(w);assert.deepEqual([...w.eval('atual.gatilhos.map(g=>g.tipo)')],['QUALQUER']);
// legado desconhecido oferece substituição
w.carregar(JSON.stringify({versao:1,fluxos:[{id:'l',nome:'Antigo',conta:'c',dispositivo:'d',origem:'INDIVIDUAL',tipoGatilho:'TIPO_REMOVIDO',comparacao:'IGUAL',gatilho:'A',inicio:'e',ativo:false,etapas:[{id:'e',acoes:[{tipo:'TEXTO',conteudo:'x',opcoes:[]}],opcoes:[]}]}]}));
w.eval('solicitarEditor(documento.fluxos[0])');assert(!w.eval('perfilTexto(atual)'));
b('ESCOLHER GATILHOS').click();[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Qualquer mensagem').click();
b('SUBSTITUIR GATILHOS').click();assert(w.eval('perfilTexto(atual)'));
assert.deepEqual([...w.eval('atual.gatilhos.map(g=>g.tipo)')],['QUALQUER']);
d.window.close();console.log('Catálogo: formatos, E/OU, faixa unificada e legado OK');
