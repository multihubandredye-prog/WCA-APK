const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
let saved,dom=new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8'),{runScripts:'dangerously',beforeParse(w){w.FluxosBridge={carregar(){},salvar(s){saved=JSON.parse(s)},escolherMidia(){}};w.confirm=()=>true}}),w=dom.window;
w.iniciar();let f=w.atual; // global lexical binding is not a window property
w.eval("atual.atendimento=true;atual.nome='Suporte';atual.conta='5511';atual.dispositivo='dev1';atual.gatilhos[0].texto='Oi';atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'Olá',opcoes:[]});atual.etapas.push({id:'destino',acoes:[],opcoes:[]});atual.etapas[0].opcoes.push({resposta:'1',destino:'destino'});render();salvar()");
assert.equal(saved.fluxos[0].nome,'Suporte');assert.equal(saved.fluxos[0].ativo,true);assert.equal(saved.fluxos[0].etapas[0].opcoes[0].destino,'destino');w.salvo(true,'OK');assert.match(w.document.body.textContent,/Suporte/);
w.carregar(JSON.stringify({versao:1,fluxos:[{...saved.fluxos[0],nome:'<img src=x onerror=alert(1)>'}]}));assert.equal(w.document.querySelectorAll('img').length,0);
// 11/12, 18:04: a confirmacao do perfil saiu do Android e virou uma camada do documento
// (confirmarJanela): recusar e aceitar sao os dois botoes da caixa, na ordem.
const recusarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[0].click();
assert(!q.document.querySelector('.remove-overlay'),'CANCELAR nao fechou a caixa')};

const aceitarCaixa=(q)=>{const b=[...q.document.querySelectorAll('.remove-overlay .exit-actions button')];
assert.equal(b.length,2,'a caixa de confirmacao nao abriu');b[1].click();
assert(!q.document.querySelector('.remove-overlay'),'CONTINUAR nao fechou a caixa')};
w.carregar(JSON.stringify({versao:1,fluxos:saved.fluxos}));w.eval('excluir(documento.fluxos[0])');assert.equal(saved.fluxos.length,1,'excluir sem confirmar ja apagou');aceitarCaixa(w);assert.equal(saved.fluxos.length,0);w.salvo(true,'OK');assert.match(w.document.body.textContent,/Nenhum perfil criado/);
w.FluxosBridge.execucaoDisponivel=()=>true;
w.iniciar();w.eval("atual.conta='5511';atual.dispositivo='dev1';atual.gatilhos[0].texto='oi';atual.modoOrigem='SELECIONADAS';atual.origensPermitidas=['5581999999999','1234567890@g.us'];validar(atual)");assert.equal(w.eval('atual.origensPermitidas.length'),2);w.eval("atual.origensPermitidas=['id-invalido']");assert.throws(()=>w.eval('validar(atual)'),/JIDs/);w.iniciar();w.eval("atual.conta='5511';atual.dispositivo='dev1';atual.tipoGatilho='HORARIO';atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'Oi',opcoes:[],tarefaTexto:{destino:'USUARIOS',destinatarios:['5581999999999'],encaminhada:false,duracao:0,digitando:0}});render();validar(atual)");assert.match(w.document.body.textContent,/Repetição/);
w.eval("atual.intervaloAgendamento=120;render()");
assert(!w.document.querySelector('.repeat-end').hidden);
assert.throws(()=>w.eval('validar(atual)'),/término/);
w.eval("atual.horaFimAgendamento='07:00'");
assert.throws(()=>w.eval('validar(atual)'),/depois do início/);
w.eval("atual.horaFimAgendamento='20:00';validar(atual)");
w.eval("atual.intervaloAgendamento=1.5");
assert.throws(()=>w.eval('validar(atual)'),/1 a 720/);
w.eval("delete atual.intervaloAgendamento;render()");
assert(w.document.querySelector('.repeat-end').hidden);
const rotuloRep=[...w.document.querySelectorAll('label')].find(l=>l.textContent==='Repetir a cada (minutos)');
rotuloRep.nextElementSibling.value='45';rotuloRep.nextElementSibling.dispatchEvent(new w.Event('input',{bubbles:true}));
assert(!w.document.querySelector('.repeat-end').hidden);
w.eval("delete atual.intervaloAgendamento;render()");w.eval('atual.ativo=true;validar(atual)');w.iniciar();w.eval('atual.atendimento=true;render()');let remover=[...w.document.querySelectorAll('button')].find(b=>b.getAttribute('aria-label')==='REMOVER MENU');assert(remover);remover.click();assert(w.document.querySelector('.remove-overlay').textContent.includes('Regra 1'));w.document.querySelector('.remove-overlay button.danger').click();assert.equal(w.eval('atual.etapas.length'),0);w.document.querySelector('.rules-gate').click();w.document.querySelector('.tela-menu .criar-regras').click();w.document.querySelector('.tm-close').click();assert.equal(w.eval('atual.etapas.length'),1);assert.equal(w.eval('atual.inicio'),w.eval('atual.etapas[0].id'));
w.eval('atual=null;render()');assert(!w.document.body.textContent.includes('LIBERAR RESPOSTAS'));assert(!w.document.body.textContent.includes('PAUSAR RESPOSTAS'));
w.close();console.log('Editor: rascunhos, etapas, ações e proteção de conteúdo OK');
