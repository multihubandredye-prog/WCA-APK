const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
let saved=null,pedidos=[];
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){
  w.FluxosBridge={carregar(){},salvar(x){saved=JSON.parse(x)},permissaoLocalizacao(){return w.__perm===true},localizacaoLigada(){return w.__ligada!==false},pedirPermissaoLocalizacao(){pedidos.push('pedir');w.__perm=true;w.eval('permissaoLocalizacaoResposta(true)')},abrirConfiguracaoLocalizacao(){pedidos.push('configurar');w.__ligada=true}};
  w.confirm=()=>true;
}}),w=d.window;
// 12/12, 11:36: o SALVAR abriu a janela do que falta; a dica aparece ao tocar no item, que e' o que
// a pessoa faz na vida real. Sem o toque, a guarda cobriria o comportamento anterior a 1.1.98.
const tocarFalta=(w,re)=>{if(!w.document.querySelector('.problemas-overlay'))return '';
  const it=[...w.document.querySelectorAll('.problemas-item')].find((x)=>!re||re.test(x.textContent));
  if(!it)return '';const txt=it.textContent;it.click();return txt};
const $=q=>w.document.querySelector(q),all=q=>[...w.document.querySelectorAll(q)];
const b=t=>all('button').find(x=>x.textContent===t);
w.iniciar();
// 1) os dois tiles aparecem no seletor de tarefas
w.eval("atual.tipoGatilho='TEXTO'");b('CRIAR PERFIL').click();
b('+ ADICIONAR TAREFA DE ENVIO').click();
const tiles=all('.task-picker-tile').map(x=>x.querySelector('strong').textContent);
assert.equal(tiles.filter(t=>t==='Localização').length,1,'tile de localização');
assert.equal(tiles.filter(t=>t==='Apagar mensagem').length,1,'tile de apagar');
// 2) localizacao atual: sem campos manuais e com aviso de permissao enquanto nao houver
all('.task-picker-tile').find(x=>x.textContent.includes('Localização')).click();
const acao0=w.eval('atual.etapas[0].acoes[0]');
assert.equal(acao0.tipo,'LOCALIZACAO');
assert.deepEqual(JSON.parse(JSON.stringify(acao0.localizacao)),{atual:true,latitude:'',longitude:''});
assert(!all('label').some(x=>/Latitude/.test(x.textContent)),'sem campos quando atual');
assert($('.notice')&&/permita o acesso/.test($('.notice').textContent),'aviso de permissão');
b('PERMITIR LOCALIZAÇÃO').click();
assert.deepEqual(pedidos,['pedir']);
assert(!$('.notice'),'aviso sai depois de permitir');
// 3) latitude/longitude manual, com validacao de faixa
b('Informar latitude e longitude').click();
const entradas=all('.task-panel .sub input');
const campoLat=entradas[0],campoLon=entradas[1];
assert(campoLat&&campoLon,'campos manuais');
campoLat.value='-23,5505';campoLat.dispatchEvent(new w.Event('input',{bubbles:true}));
campoLon.value='-46,6333';campoLon.dispatchEvent(new w.Event('input',{bubbles:true}));
assert.equal(w.eval('atual.etapas[0].acoes[0].localizacao.latitude'),'-23,5505');
w.eval("atual.nome='P1';atual.conta='5581999999999';atual.dispositivo='dev1';atual.gatilhos[0].texto='oi'");
w.eval('salvar()');
const enviado1=saved;w.eval('salvo(true)');
assert(enviado1,'deveria salvar com coordenadas manuais');
assert.equal(enviado1.fluxos[0].etapas[0].acoes[0].localizacao.atual,false);
// 4) coordenada fora da faixa impede salvar
w.eval("atual=null");w.iniciar();
const ruim={id:'x',nome:'P3',conta:'5581999999999',dispositivo:'dev1',origem:'INDIVIDUAL',tipoGatilho:'QUALQUER',gatilhos:[{tipo:'QUALQUER',comparacao:'IGUAL',texto:'',formatos:[]}],operadorGatilhos:'OU',modoOrigem:'TODAS',origensPermitidas:[],inicio:'e',ativo:true,etapas:[{id:'e',acoes:[{tipo:'LOCALIZACAO',conteudo:'',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0},localizacao:{atual:false,latitude:'95',longitude:'-46,6'}}],opcoes:[],mostrarMenu:true}]};
w.eval('atual='+JSON.stringify(ruim));
saved=null;w.eval('salvar()');tocarFalta(w,/latitude/);
assert(!saved,'latitude inválida não salva');
assert.equal(w.document.querySelector('.erro-campo').textContent,'Informe a latitude entre -90 e 90.');
w.eval("atual.etapas[0].acoes[0].localizacao.latitude='-23,5505'");
// 5) apagar mensagem: as tres opcoes e o identificador
w.eval("atual=null");w.iniciar();w.eval("atual.tipoGatilho='TEXTO'");
b('CRIAR PERFIL').click();
b('+ ADICIONAR TAREFA DE ENVIO').click();
all('.task-picker-tile').find(x=>x.textContent.includes('Apagar mensagem')).click();
const ap=w.eval('atual.etapas[0].acoes[0]');
assert.equal(ap.tipo,'APAGAR');assert.equal(ap.conteudo,'EVENTO');
assert(all('button').some(x=>x.textContent==='A mensagem que acionou o perfil'));
assert(all('button').some(x=>x.textContent==='A última mensagem que este perfil enviou'));
assert(all('button').some(x=>x.textContent==='Uma mensagem pelo identificador'));
b('Uma mensagem pelo identificador').click();
const campoId=all('.task-panel .sub input')[0];
campoId.value='ABCD1234-1';campoId.dispatchEvent(new w.Event('input',{bubbles:true}));
w.eval("atual.nome='P2';atual.conta='5581999999999';atual.dispositivo='dev1';atual.gatilhos[0].texto='oi'");
saved=null;w.eval('salvar()');
const enviado2=saved;w.eval('salvo(true)');
assert(enviado2,'deveria salvar exclusão por id');
const perfilEx=enviado2.fluxos.find(f=>f.nome==='P2');assert(perfilEx,'perfil P2 salvo');
const ex=perfilEx.etapas[0].acoes[0];
assert.equal(ex.tipo,'APAGAR');assert.equal(ex.conteudo,'ID');assert.equal(ex.tarefaTexto.mensagem,'ABCD1234-1');
// 6) identificador invalido nao salva (mesmo perfil reaberto, com o campo alterado)
w.eval("atual="+JSON.stringify(perfilEx));
w.eval("atual.etapas[0].acoes[0].tarefaTexto.mensagem='nome com espaço'");
saved=null;w.eval('salvar()');tocarFalta(w,/identificador/);
assert(!saved,'id inválido não salva');
assert.equal(w.document.querySelector('.erro-campo').textContent,'Informe o identificador da mensagem.');
d.window.close();
console.log('Localização e Apagar: tiles, modos, permissão, validação e persistência OK');
