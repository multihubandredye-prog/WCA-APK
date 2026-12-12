// Erro de destinatario: so aparece ao SALVAR, fica em vermelho logo abaixo do
// botao ESCOLHER DESTINATARIOS e some assim que a escolha e feita.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.FluxosBridge={carregar(){},salvar(){},execucaoDisponivel:()=>true,permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
// 12/12, 11:36: o SALVAR abriu a janela do que falta; a dica aparece ao tocar no item, que e' o que
// a pessoa faz na vida real. Sem o toque, a guarda cobriria o comportamento anterior a 1.1.98.
const tocarFalta=(w,re)=>{if(!w.document.querySelector('.problemas-overlay'))return '';
  const it=[...w.document.querySelectorAll('.problemas-item')].find((x)=>!re||re.test(x.textContent));
  if(!it)return '';const txt=it.textContent;it.click();return txt};

// perfil por faixa horaria, uma tarefa de texto sem destinatario
w.eval(`iniciar();atual.nome='P';atual.conta='558197573129';atual.dispositivo='d1';
  atual.tipoGatilho='QUALQUER';atual.gatilhos=[{tipo:'QUALQUER',comparacao:'IGUAL',texto:'',formatos:[]}];
  atual.horarioAtivo=true;atual.intervaloFaixaMin=5;atual.horarioInicio='08:00';atual.horarioFim='18:00';
  atual.etapas=[{id:'b1',acoes:[{tipo:'TEXTO',conteudo:'oi',opcoes:[],tarefaTexto:{destino:'USUARIOS',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}],opcoes:[]}];
  atual.inicio='b1';render()`);

const avisosAntes=[...doc.querySelectorAll('.notice')].map(n=>n.textContent).join(' | ');
assert(!/destinat/i.test(avisosAntes),'não deve acusar destinatário antes de tentar salvar: '+avisosAntes);

// salvar sem destinatario -> erro embaixo do botao
w.salvar();
tocarFalta(w);
const erro=doc.querySelector('.erro-campo');
assert(erro,'falta a mensagem de erro ao salvar sem destinatário');
assert.match(erro.textContent,/destinat/i,'mensagem deve falar de destinatário');
assert.equal(erro.getAttribute('role'),'alert');
const botao=[...doc.querySelectorAll('button')].find(b=>/ESCOLHER DESTINATÁRIOS/.test(b.textContent));
assert(botao,'falta o botão ESCOLHER DESTINATÁRIOS');
assert.equal(erro.previousElementSibling,botao,'o erro deve ficar logo abaixo do botão de destinatários');
assert(/rgb\(255, 112, 112\)|rgb\(170, 20, 30\)/.test(erro.style.color),'o erro deve sair em vermelho: '+erro.style.color);

// escolher destinatario pelo seletor -> erro some sem salvar de novo
w.eval(`seletor={id:99,device:'d1',tipos:['contatos'],aba:'contatos',selecionados:new Set(['5581999999999@s.whatsapp.net']),limite:100,aplicar:v=>{atual.etapas[0].acoes[0].tarefaTexto.destinatarios=v},consulta:'',erros:{},carregando:{},mostrados:100,retornoY:0}`);
w.eval('fecharSeletor(true)');
assert(!doc.querySelector('.erro-campo'),'o erro deve sumir depois de escolher o destinatário');
assert.match(doc.body.textContent,/1 destinatário/,'o painel deve mostrar 1 destinatário');

// salvar de novo agora passa
let gravado=null;
w.FluxosBridge.salvar=j=>{gravado=JSON.parse(j)};
w.salvar();
assert(gravado,'com destinatário escolhido o perfil deve salvar');
console.log('Erro de destinatário: só ao salvar, em vermelho abaixo do botão, e some ao escolher OK');
