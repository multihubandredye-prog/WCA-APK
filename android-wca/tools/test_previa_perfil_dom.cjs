const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
assert(html.includes('.profile-info small.profile-preview{'));
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(){}}}}),w=d.window;
const etapa=(id,n)=>({id,acoes:Array.from({length:n},(_,i)=>({tipo:'TEXTO',conteudo:'t'+i,opcoes:[]})),opcoes:[],mostrarMenu:false});
w.carregar(JSON.stringify({versao:1,fluxos:[
 {id:'a',nome:'Promo',conta:'c',dispositivo:'d',origem:'INDIVIDUAL',tipoGatilho:'QUALQUER',comparacao:'IGUAL',gatilho:'',operadorGatilhos:'OU',gatilhos:[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}],horarioAtivo:true,horarioInicio:'09:00',horarioFim:'18:00',diasAtivos:[5,4],intervaloFaixaMin:60,inicio:'e',ativo:true,etapas:[etapa('e',2)]},
 {id:'b',nome:'Alarme',conta:'c',dispositivo:'d',origem:'INDIVIDUAL',tipoGatilho:'HORARIO',comparacao:'IGUAL',gatilho:'',horaAgendada:'08:00',modoAgendamento:'SEMANAL',diasAgendamento:[],inicio:'e',ativo:false,etapas:[etapa('e',1)]},
 {id:'c',nome:'Vazio',conta:'c',dispositivo:'d',origem:'INDIVIDUAL',tipoGatilho:'QUALQUER',comparacao:'IGUAL',gatilho:'',operadorGatilhos:'OU',gatilhos:[],horarioAtivo:false,inicio:'e',ativo:false,etapas:[etapa('e',0)]},
]}));
const prev=[...w.document.querySelectorAll('.profile-preview')].map(x=>x.textContent);
assert.equal(prev.length,3);
assert.equal(prev[0],'Texto específico = oi · Faixa de horário 09:00–18:00 · Qui Sex · a cada 1 h → 2 tarefas');
assert.equal(prev[1],'Horário marcado 08:00 → 1 tarefa');
assert.equal(prev[2],'Escolha ao menos um gatilho. → 0 tarefas');
const filhos=[...w.document.querySelector('.profile-info').children].map(x=>x.tagName+'.'+x.className);
assert.deepEqual(filhos,['STRONG.','SMALL.profile-preview','SMALL.']);
d.window.close();console.log('Prévia: gatilho, faixa, horário e tarefas na lista OK');
