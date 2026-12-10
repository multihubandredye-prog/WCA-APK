// Perfil por horário (faixa "A cada") não tem conversa que o acione: a tarefa de
// envio precisa nascer pedindo os destinatários e o painel precisa mostrar o
// botão ESCOLHER DESTINATÁRIOS mesmo num rascunho antigo salvo com
// CONVERSA_DO_EVENTO. Regressão da 1.0.40: só aparecia o aviso amarelo.
const fs=require('fs'),path=require('path'),{JSDOM}=require('jsdom');
const raiz=path.resolve(__dirname,'..','app','src','main','assets');
const falhas=[];
function abrir(arquivo){
  const html=fs.readFileSync(path.join(raiz,arquivo),'utf8');
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(x){x.scrollTo=()=>{};x.confirm=()=>true;x.alert=()=>{};
    if(arquivo==='tarefas-avulsas.html')x.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};
    else x.FluxosBridge={carregar(){},atualizarContas(){},salvar(){},contarAtendimentos(){}};}});
  return d.window;
}
for(const arquivo of ['tarefas-editor.html','tarefas-avulsas.html']){
  const x=abrir(arquivo);
  const avulsa=arquivo==='tarefas-avulsas.html';
  // 1) tarefa nova em perfil por horario ja nasce com destino explicito.
  // Na aba ENVIOS os destinatarios vem da lista "Quem vai receber" do topo: la o
  // destino continua sendo CONVERSA_DO_EVENTO de proposito.
  x.eval("atual={id:'x',nome:'P',conta:'c',dispositivo:'d',tipoGatilho:'QUALQUER',gatilhos:[{tipo:'QUALQUER',comparacao:'IGUAL',texto:'',formatos:[]}],etapas:[{id:'e1',acoes:[],opcoes:[],mostrarMenu:false}],inicio:'e1',origensPermitidas:[],modoOrigem:'TODAS',horarioAtivo:true,intervaloFaixaMin:60,horarioInicio:'09:00',horarioFim:'18:00',diasAtivos:[]}");
  x.eval("seletorTarefa=atual.etapas[0];adicionarTarefa('TEXTO');seletorTarefa=null");
  // Le sempre pelo DOM: escrever no objeto e ler pelo Node cai em outro realm do jsdom.
  let sub=x.document.querySelector('.task-panel .sub');
  if(!avulsa&&sub&&/Conversa que acionou o perfil/.test(sub.querySelector('.select-trigger')?.textContent||'')) falhas.push(`${arquivo}: tarefa nova nasceu apontando para a conversa do evento`);
  if(!avulsa){
    if(!sub||!/ESCOLHER DESTINATÁRIOS/.test(sub.textContent)) falhas.push(`${arquivo}: tarefa nova sem botão de destinatários`);

    // 2) rascunho antigo com CONVERSA_DO_EVENTO continua mostrando o botao
    x.eval("atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}];render()");
    sub=x.document.querySelector('.task-panel .sub');
    if(!sub||!/ESCOLHER DESTINATÁRIOS/.test(sub.textContent)) falhas.push(`${arquivo}: rascunho antigo escondeu o botão de destinatários`);
    // A explicacao hoje e' a contagem do proprio botao: "0 destinatario(s)
    // selecionado(s)" diz que a tarefa ainda nao tem para quem enviar.
    if(sub&&!/destinatário\(s\) selecionado\(s\)/.test(sub.textContent)) falhas.push(`${arquivo}: rascunho antigo sem dizer que falta destinatário`);

    // 3) perfil normal (sem faixa) segue mostrando "Conversa que acionou o perfil" sem botao
    x.eval("atual.horarioAtivo=false;atual.tipoGatilho='PALAVRA';delete atual.intervaloFaixaMin;atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}];render()");
    sub=x.document.querySelector('.task-panel .sub');
    if(sub&&/ESCOLHER DESTINATÁRIOS/.test(sub.textContent)) falhas.push(`${arquivo}: botão apareceu em perfil com conversa de origem`);
  }
  x.close();
}
if(falhas.length){ console.error(falhas.join('\n')); process.exit(1); }
console.log('agendamento: destinatários aparecem no perfil por horário (2 editores)');
