// dev136: a aba mandava só a primeira tarefa e só a primeira mídia de cada galeria.
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html','utf8');
let enviado=null;
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;
  w.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(j){enviado=JSON.parse(j)},
    escolherMidia(){},miniatura(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};}});
const w=d.window,doc=w.document;
w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));
const toks=Array.from({length:3},(_,i)=>String(i+1).padStart(2,'0').repeat(16));

// monta três tarefas e três imagens na primeira
w.eval(`
  atual.etapas[0].acoes=[
    {tipo:'IMAGEM',conteudo:'${toks[0]}',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}},
    {tipo:'TEXTO',conteudo:'segunda tarefa',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}},
    {tipo:'TEXTO',conteudo:'terceira tarefa',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}]
  atual.etapas[0].acoes[0].tarefaImagem={imagens:[
    {token:'${toks[0]}',legenda:'um'},{token:'${toks[1]}',legenda:'dois'},{token:'${toks[2]}',legenda:'tres'}],legenda:'',visualizacaoUnica:false,comprimir:true};
  AV.dispositivo='d1';AV.conta='558197573129';
  // destinos sao guardados como JID cru; o rotulo vem de rotuloDestino
  AV.destinos=['558197573129@s.whatsapp.net'];AV.escolhidos=[];AV.marcados=[];
`);
w.eval('enviarTudo()');
assert(enviado,'nada foi enviado');
assert.equal(enviado.acoes.length,3,'deveriam seguir as 3 tarefas, foram '+enviado.acoes.length);
assert.equal(enviado.acoes[1].conteudo,'segunda tarefa');
assert.equal(enviado.acoes[2].conteudo,'terceira tarefa');
assert.deepEqual(enviado.acoes[0].midias,toks,'a galeria deve mandar as 3 imagens');
assert.deepEqual(enviado.acoes[0].legendas,['um','dois','tres'],'cada imagem leva sua legenda');
console.log('Múltiplas tarefas: 3 tarefas e 3 imagens seguem no envio OK');
