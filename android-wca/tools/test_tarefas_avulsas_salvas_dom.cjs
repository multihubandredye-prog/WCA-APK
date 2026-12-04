// Tarefas salvas: todo envio fica guardado e pode ser recarregado; o painel
// não fecha sozinho; abrir uma tarefa recolhe as outras.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let salvo=null,enviado=null,pediuLista=0;
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(j){enviado=JSON.parse(j)},
    salvarEnvio(j){salvo=JSON.parse(j)},listarEnvios(){pediuLista++},apagarEnvio(id){w.__apagado=id},
    escolherMidia(){},miniatura(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));
const token='a'.repeat(32);
w.eval(`
  atual.etapas[0].acoes=[
    {tipo:'IMAGEM',conteudo:'${token}',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0},
     tarefaImagem:{imagens:[{token:'${token}',legenda:'oi'}],legenda:'oi'}},
    {tipo:'DOCUMENTO',conteudo:'${token}',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0},
     tarefaDocumento:{documentos:[{token:'${token}',legenda:''}],legenda:''}}];
  AV.dispositivo='d1';AV.conta='558197573129';AV.destinos=['558197573129@s.whatsapp.net'];AV.escolhidos=[];AV.marcados=[];
`);

// 1) enviar guarda o envio
w.eval('enviarTudo()');
assert(salvo,'o envio não foi guardado');
assert.equal((salvo.acoes||[]).length,2,'guarda todas as tarefas');
assert.equal(salvo.destinos.length,1,'guarda os destinatários');
assert(enviado,'o envio também deve seguir');

// 2) abrir uma tarefa recolhe as outras
const paineis=[...doc.querySelectorAll('.task-panel')];
assert(paineis.length>=2,'duas tarefas desenhadas');
paineis[0].open=true; paineis[0].dispatchEvent(new w.Event('toggle'));
paineis[1].open=true; paineis[1].dispatchEvent(new w.Event('toggle'));
assert.equal(paineis[0].open,false,'abrir a tarefa 2 deve recolher a 1');

// 3) o título mostra o tipo
const resumos=[...doc.querySelectorAll('.task-summary')];
assert(resumos.some(r=>r.querySelector('.task-type')),'tipo deve aparecer no cabeçalho');
assert.match(resumos.map(r=>r.textContent).join(' | '),/Imagem/,'mostra Imagem');
assert.match(resumos.map(r=>r.textContent).join(' | '),/Arquivo/,'mostra Arquivo');

// 4) listar e recarregar
w.abrirSalvos();
assert(pediuLista>0,'abrir TAREFAS SALVAS deve pedir a lista');
w.enviosSalvos(JSON.stringify([{id:'x1',quando:Date.now(),nome:'',acoes:salvo.acoes,destinos:salvo.destinos,intervaloSegundos:2}]));
assert(doc.querySelector('.salvo-item'),'a lista deve mostrar o envio');
w.eval("document.querySelector('.salvos-lista .salvo-item button').click()"); // USAR
assert.equal(doc.querySelectorAll('.task-panel').length,2,'recarregar volta as 2 tarefas');
assert.equal(w.eval('AV.intervalo'),2,'intervalo volta junto');

// 5) o painel NÃO fecha sozinho
w.envioFase(0,'enviando',1,'0|0');w.envioOperacao('0|0',1,'@AndredyeAdm',1,1);
w.envioOperacaoFim('0|0',1,'@AndredyeAdm',1,true,'');
w.envioResultado(true,'',1,1,'[]');
return new Promise(r=>setTimeout(r,1600)).then(()=>{
  assert(doc.querySelector('.progresso-overlay'),'o painel não pode fechar sozinho');
  console.log('Tarefas salvas, recolhimento e painel persistente OK');
});
