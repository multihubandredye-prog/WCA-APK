// Decisao do dono do projeto: UMA tile de foto ("Obter avatares"), mas os tres modos
// continuam criaveis. O seletor "O que fazer" dentro do painel troca o tipo da tarefa
// (OBTER_AVATAR / ADICIONAR_AVATAR_AGENDA / REMOVER_AVATAR_AGENDA) sem abrir um tile
// novo para a agenda -- era assim que as duas tarefas de agenda existiam, e elas tinham
// ficado sem porta de entrada na tela (o motor e o guia ainda falavam delas).
const assert=require('node:assert/strict'),fs=require('fs'),path=require('path'),{JSDOM}=require('jsdom');
const raiz=path.resolve(__dirname,'..','app','src','main','assets');

function abrir(arquivo){
  let salvo;
  const html=fs.readFileSync(path.join(raiz,arquivo),'utf8');
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(x){
    x.scrollTo=()=>{};x.confirm=()=>true;x.alert=()=>{};x.requestAnimationFrame=f=>setTimeout(f,0);x.wcaAnimacoes=false;
    if(arquivo==='tarefas-avulsas.html')x.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(j){salvo=j},salvarEnvio(){},listarEnvios(){},
      apagarEnvio(){},limparEnvios(){},escolherMidia(){},miniatura(){},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true,
      permissaoAgenda:()=>true,pedirPermissaoAgenda(){}};
    else x.FluxosBridge={carregar(){},atualizarContas(){},contarAtendimentos(){},escolherMidia(){},salvar(s){salvo=JSON.parse(s)}};
  }});
  const w=d.window;
  w.__salvo=()=>salvo;
  if(arquivo==='tarefas-avulsas.html'){
    w.carregarContas(JSON.stringify([{conta:'558197573129',dispositivo:'d1',nome:'P',estado:'CONECTADO',principal:true}]));
    w.eval("AV.dispositivo='d1';AV.conta='558197573129';");
  }
  return w;
}

function abrirSeletorDeTarefa(w,arquivo){
  if(arquivo==='tarefas-avulsas.html')w.eval('abrirSeletorTarefa(atual.etapas[0])');
  else w.eval(`atual=${JSON.stringify({id:'x',nome:'Foto',conta:'c',dispositivo:'d',origem:'AMBOS',tipoGatilho:'QUALQUER',
    gatilhos:[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}],etapas:[{id:'e1',acoes:[],opcoes:[],mostrarMenu:false}],
    inicio:'e1',origensPermitidas:[],modoOrigem:'TODAS',horarioAtivo:false,modoAgendamento:'SEMANAL',operadorGatilhos:'OU',ativo:true})};render();abrirSeletorTarefa(atual.etapas[0])`);
  const azulejo=[...w.document.querySelectorAll('.task-picker-tile')].find(t=>/Obter avatar/.test(t.textContent));
  assert(azulejo,'o seletor precisa ter a tile Obter avatares');
  assert.equal([...w.document.querySelectorAll('.task-picker-tile')].filter(t=>/fotos da agenda/i.test(t.textContent)).length,0,
    'a agenda nao pode voltar a ter tile propria');
  azulejo.click();
}

// O <select> real fica escondido: o app abre a janela .select-dialog pelos botoes,
// entao o clique vai na opcao escrita (rotulo visivel), como o usuario faz.
function escolher(w,rotulo,opcao){
  const gatilho=[...w.document.querySelectorAll('.select-trigger')].find(b=>b.getAttribute('aria-label')===rotulo);
  assert(gatilho,`seletor "${rotulo}" nao apareceu na tela`);
  gatilho.click();
  const dialogo=w.document.querySelector('.select-overlay');
  assert(dialogo,`a janela do seletor "${rotulo}" nao abriu`);
  const itens=[...dialogo.querySelectorAll('.select-item')];
  const alvo=itens.find(b=>b.textContent.trim()===opcao);
  assert(alvo,`"${opcao}" nao esta no seletor ${rotulo}: `+itens.map(b=>b.textContent.trim()).join(' / '));
  alvo.click();
}
const opcoesDe=(w,rotulo)=>{
  const g=[...w.document.querySelectorAll('.select-trigger')].find(b=>b.getAttribute('aria-label')===rotulo);
  assert(g,`seletor "${rotulo}" nao apareceu`);
  const s=g.nextElementSibling;
  assert(s&&s.tagName==='SELECT',`"${rotulo}" sem <select> ao lado do botao`);
  return [...s.options].map(o=>o.value);
};

const campos=w=>{const p=w.document.querySelector('.task-panel .sub');return (p?p.textContent:'').replace(/\s+/g,' ')};
const tipoDaTarefa=w=>w.eval('atual.etapas[0].acoes[0].tipo');
const textoDoNumero=w=>/Número \(só dígitos, com DDI\)/.test(campos(w));

for(const arquivo of ['tarefas-editor.html','tarefas-avulsas.html']){
  // 1) comecou como consulta: o numero, a lista de contatos e as duas caixinhas
  {
    const w=abrir(arquivo);abrirSeletorDeTarefa(w,arquivo);
    assert.equal(tipoDaTarefa(w),'OBTER_AVATAR',arquivo);
    assert(textoDoNumero(w),arquivo+': a consulta precisa do campo do numero');
    assert(campos(w).includes('Salvar a foto em Download'),arquivo+': faltou a caixa de salvar');
    assert.equal(campos(w).split('Salvar a foto em Download').length-1,1,arquivo+': caixinha duplicada');
    assert(campos(w).includes('O que fazer'),arquivo+': o painel da foto sem o seletor de modo');
    assert.deepEqual(opcoesDe(w,'O que fazer'),['OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA'],
      arquivo+': os modos de foto mudaram');

    // 2) modo "Atualizar fotos da agenda": o numero sai, entra "Quais contatos"
    escolher(w,'O que fazer','Atualizar fotos da agenda');
    assert.equal(tipoDaTarefa(w),'ADICIONAR_AVATAR_AGENDA',arquivo);
    assert(!textoDoNumero(w),arquivo+': a agenda ainda pede numero de contato');
    assert(!campos(w).includes('Salvar a foto em Download'),arquivo+': a agenda ainda oferece salvar foto');
    assert(campos(w).includes('Quais contatos'),arquivo+': a agenda sem o seletor de quais contatos');
    assert(campos(w).includes('Copia para a agenda do aparelho'),arquivo+': a agenda sem explicacao');

    // 3) "Só os que estão sem foto" e o valor que o motor le
    escolher(w,'Quais contatos','Só os que estão sem foto');
    assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'SO_SEM_FOTO',arquivo);
    escolher(w,'Quais contatos','Atualizar todos');
    assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'',arquivo+'; vazio = atualizar todos');

    // 4) remover fotos: nenhum campo de numero, nenhum destino
    escolher(w,'O que fazer','Remover fotos da agenda');
    assert.equal(tipoDaTarefa(w),'REMOVER_AVATAR_AGENDA',arquivo);
    assert(!textoDoNumero(w),arquivo+': remocao pedindo numero');
    assert(campos(w).includes('Apaga as fotos de perfil'),arquivo+': remocao sem explicacao');
    assert.equal(w.eval('!!atual.etapas[0].acoes[0].tarefaTexto'),false,arquivo+': a foto carregou tarefa de envio');
    if(arquivo==='tarefas-avulsas.html')assert.equal(w.eval('naoUsaDestinos()'),true,arquivo+': a agenda passou a pedir destinatario');

    // 5) volta para a consulta sem deixar o modo da agenda no conteudo
    escolher(w,'O que fazer','Consultar a foto no WhatsApp');
    assert.equal(tipoDaTarefa(w),'OBTER_AVATAR',arquivo);
    assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'',arquivo+': sobrou SO_SEM_FOTO no campo do numero');
    assert(textoDoNumero(w),arquivo+': a consulta nao voltou a ter campo de numero');
    w.close();
  }

  // 6) o que a tela marcou e' o que o motor recebe
  {
    const w=abrir(arquivo);abrirSeletorDeTarefa(w,arquivo);
    w.eval("atual.etapas[0].acoes[0].conteudo='558197573129'");
    escolher(w,'O que fazer','Atualizar fotos da agenda');
    escolher(w,'Quais contatos','Só os que estão sem foto');
    if(arquivo==='tarefas-editor.html'){
      w.eval('gravando=null;salvar()');
      const gravado=w.__salvo();
      assert(gravado,arquivo+': perfil de agenda nao salvou: '+w.document.getElementById('status').textContent);
      const acao=w.__salvo().fluxos[0].etapas[0].acoes[0];
      assert.equal(acao.tipo,'ADICIONAR_AVATAR_AGENDA',JSON.stringify(acao));
      assert.equal(acao.conteudo,'SO_SEM_FOTO',JSON.stringify(acao));
      assert.equal('tarefaTexto' in acao,false,'a agenda guardou destinatarios: '+JSON.stringify(acao));
    }else{
      const disparo=[...w.document.querySelectorAll('button')].find(b=>/ENVIAR AGORA/.test(b.textContent));
      assert(disparo,arquivo+': sem botao ENVIAR AGORA');
      disparo.click();
      const bruto=w.__salvo();
      assert(bruto,arquivo+': a agenda nao disparou');
      const payload=typeof bruto==='string'?JSON.parse(bruto):bruto;
      assert.equal(payload.acoes[0].tipo,'ADICIONAR_AVATAR_AGENDA',JSON.stringify(payload.acoes));
      assert.equal(payload.acoes[0].conteudo,'SO_SEM_FOTO',JSON.stringify(payload.acoes));
    }
    w.close();
  }
}

console.log('modo de foto: uma tile, tres modos, painel e JSON batendo nos dois editores');
