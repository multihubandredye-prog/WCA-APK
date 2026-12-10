// Garante que TODO tipo do catalogo monta o proprio painel: nenhum cai em
// "Tarefa antiga indisponivel" e nenhum fica sem os campos que lhe pertencem.
// Regressao da 1.0.39: um `}` perdido quebrava Restricao/Topico do grupo.
const fs=require('fs');
const path=require('path');
const {JSDOM}=require('jsdom');
const raiz=path.resolve(__dirname,'..','app','src','main','assets');
const avisos=[];
function abrir(arquivo){
  const html=fs.readFileSync(path.join(raiz,arquivo),'utf8');
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(x){x.scrollTo=()=>{};x.confirm=()=>true;x.alert=()=>{};
    if(arquivo==='tarefas-avulsas.html')x.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};else x.FluxosBridge={carregar(){},atualizarContas(){},salvar(){},contarAtendimentos(){}};}});
  return d.window;
}
const casos={
  TEXTO:['Mensagem'],IMAGEM:['SELECIONAR IMAGENS'],VIDEO:['SELECIONAR VÍDEOS'],AUDIO:['SELECIONAR ÁUDIOS'],
  DOCUMENTO:['SELECIONAR ARQUIVOS'],ENQUETE:['Pergunta da enquete'],LINK:['Link (https://...)'],
  LOCALIZACAO:['Obter a localização atual'],APAGAR:['A mensagem que acionou o perfil'],APAGAR_STATUS:['Revoga todos os status'],
  APAGAR_STATUS_ID:['Identificador do status'],STATUS_TEXTO:['Texto do status'],STATUS_IMAGEM:['SELECIONAR IMAGENS'],
  STATUS_VIDEO:['SELECIONAR VÍDEOS'],RESPONDER_STATUS:['Resposta ao status'],OBTER_AVATAR:['Número (só dígitos, com DDI)'],
  ADICIONAR_AVATAR_AGENDA:['Quais contatos'],REMOVER_AVATAR_AGENDA:['Apaga as fotos de perfil'],
  CRIAR_GRUPO:['Nome do grupo'],GERENCIAR_ADMIN:['ESCOLHER GRUPO'],GRUPO_IMAGEM:['ESCOLHER GRUPO'],GRUPO_NOME:['Novo nome do grupo'],
  GRUPO_ANUNCIO:['ESCOLHER GRUPO'],GRUPO_SAIR:['ESCOLHER GRUPOS'],GRUPO_RESTRICAO:['Bloquear a edição'],
  GRUPO_TOPICO:['Texto do tópico'],
  // a chamada e' a unica tarefa que nao manda mensagem: o painel e' o audio (opcional)
  // e o tempo do toque, e o numero vem da conversa que acionou o perfil
  CHAMADA:['Duração máxima da chamada','URL pública do áudio (opcional)']
};
// FLASH so' existe no editor de perfil: e' um diagnostico do evento que acionou
// o perfil, e a aba ENVIOS nao tem evento.
const exclusivosDoEditor={FLASH:['Segundos na tela','Cor do título e da borda','USAR O TEMA']};
for(const arquivo of ['tarefas-editor.html','tarefas-avulsas.html']){
  const x=abrir(arquivo);
  const doArquivo=arquivo==='tarefas-editor.html'?{...casos,...exclusivosDoEditor}:casos;
  for(const [tipo,marca] of Object.entries(doArquivo)){
    x.eval(`atual={id:'x',nome:'P',conta:'c',dispositivo:'d',tipoGatilho:'PALAVRA',gatilhos:[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}],etapas:[{id:'e1',acoes:[{tipo:'${tipo}',conteudo:'',alvos:[],opcoes:['a','b'],tarefaImagem:{},tarefaVideo:{},tarefaAudio:{},tarefaDocumento:{}}],opcoes:[],mostrarMenu:false}],inicio:'e1',origensPermitidas:[],modoOrigem:'TODAS',horarioAtivo:false,modoAgendamento:'SEMANAL',ativo:true}`);
    let erro=null;
    try{ x.eval('render()'); }catch(e){ erro=String(e.message||e); }
    const sub=x.document.querySelector('.task-panel .sub');
    const texto=sub?sub.textContent.replace(/\s+/g,' '):'';
    if(erro) avisos.push(`${arquivo} ${tipo}: render falhou (${erro})`);
    else if(!sub) avisos.push(`${arquivo} ${tipo}: painel nao montado`);
    else{
      if(/Tarefa antiga indisponível/.test(texto)) avisos.push(`${arquivo} ${tipo}: aviso de tarefa antiga`);
      for(const m of marca) if(!texto.includes(m)) avisos.push(`${arquivo} ${tipo}: falta "${m}"`);
    }
  }
  // Topico com texto preenchido precisa liberar REMOVER TOPICO.
  x.eval("atual.etapas[0].acoes=[{tipo:'GRUPO_TOPICO',conteudo:'Descrição já escrita',alvos:[]}];render()");
  const t=x.document.querySelector('.task-panel .sub').textContent;
  if(!t.includes('REMOVER TÓPICO')) avisos.push(`${arquivo} GRUPO_TOPICO: falta "REMOVER TÓPICO" com texto preenchido`);
  x.close();
}
if(avisos.length){ console.error(avisos.join('\n')); process.exit(1); }
console.log('painéis de tarefa: todos os 27 tipos montam os próprios campos nos 2 editores');
