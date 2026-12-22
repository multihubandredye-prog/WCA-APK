
/* ===================== ABA DE TAREFAS AVULSAS =====================
   Reaproveita todo o editor (tiles, painéis, mídia, validação) e acrescenta:
   destinatários numa caixa unica (numeros e grupos), conta, intervalo e o disparo. */
window.standaloneTab=true;
const Standalone={contas:[],account:null,dispositivo:'',target:[],escolhidos:[],catalogo:{contacts:[],groups:[]},
  carregandoCat:false,pedidosCat:{},fase:'',progresso:null,resultado:null,accountsState:'carregando',tentativas:0,marcados:[],timerContas:null};
// Um "perfil" temporario em memoria: o editor inteiro funciona sobre ele, nada e salvo.
currentFlow={id:'avulso',nameText:'Tarefa avulsa',account:'',dispositivo:'',active:true,origem:'INDIVIDUAL',tipoGatilho:'QUALQUER',
  gatilhos:[{type:'QUALQUER',text:'',comparison:'IGUAL',formatos:[]}],operadorGatilhos:'OU',etapas:[{id:'unica',actions:[],options:[]}],inicio:'unica'};
doc={versao:1,fluxos:[currentFlow]};
// O #status herdado do editor fica oculto nesta aba (visibility:hidden), entao
// tudo que era "aviso" nunca aparecia. Agora vira toast na base da tela.
function warning(msg,type){
  const s=$('status');if(s)s.textContent=msg||'';
  toast(msg,type);
}
// O toast agora vive no editor (compartilhado entre PERFIS e ENVIOS): entra
// pela esquerda, fica 5 s e sai pela direita. Aqui so' resta o aviso() que o
// chama -- e o #status herdado segue oculto nesta aba.
function normalizaTarget(v){
  let t=String(v||'').trim();
  if(!t)return '';
  // JID de grupo: o hifen faz parte do identificador, entao a limpeza nao pode tocar nele.
  if(/^-?\d{5,20}(-\d{1,20})?@g\.us$/.test(t))return t;
  if(/^\d{5,20}@s\.whatsapp\.net$/.test(t))return t;
  if(/^\d{5,20}@lid$/.test(t))return t;
  // Numero digitado: aceita +55 (81) 9 7777-6666 e devolve so os digitos.
  t=t.replace(/[^0-9]/g,'');
  if(t.length>=5&&t.length<=20)return t+'@s.whatsapp.net';
  return '';
}
function targetLabel(jid){
  const editor=[...(catalogos[Standalone.dispositivo+':contacts']||[]),...(catalogos[Standalone.dispositivo+':groups']||[])];
  const achado=[...editor,...(Standalone.catalogo.contacts||[]),...(Standalone.catalogo.groups||[])].find(x=>x.jid===jid);
  return achado&&achado.nameText?achado.nameText:'';
}
function readBox(){
  const bruto=$('target-box').value;
  const invalidos=[];
  for(const pedaco of bruto.split(/[\n,;]+/)){const t=pedaco.trim();if(!t)continue;const j=normalizaTarget(t);if(j)Standalone.target.push(j);else invalidos.push(t)}
  if(invalidos.length){warning('Não reconheci: '+invalidos.slice(0,3).join(', ')+(invalidos.length>3?'…':'')+' Use número com DDD e código do país ou o JID do grupo.');return false}
  warning('');return true;
}
function targetFinais(){
  const mapa=new Map();
  for(const j of Standalone.target)mapa.set(j,{jid:j,label:targetLabel(j)});
  for(const j of Standalone.escolhidos)mapa.set(j,{jid:j,label:targetLabel(j)});
  return [...mapa.values()];
}
/**
 * Como a lista de destinatarios aparece na tela:
 *
 *  - ate 6 escolhidos: como sempre foi, todos visiveis para conferir;
 *  - mais que isso: a lista vira uma FAIXA (os 3 primeiros + "e mais N") com o botao
 *    EDITAR, e o campo de busca aparece para achar um nome no meio de 100.
 *
 * Antes, escolher 50 contatos deixava 50 linhas empurrando o formulario inteiro para
 * baixo, e com 100 a tela virava um mural (print 22:09).
 */
const VISIBLE_TARGETS=6;
function renderTarget(box){
  // Consulta (avatar/agenda) e status nao usam lista de destinatarios: mostrar a lista
  // "Quem vai receber" so confundia ("Envio sem destinatários" x "Obter avatar").
  if(naoUsesTarget())return;
  const card=cartaoStandalone();
  card.append(el('h2',tr('Quem vai receber')));
  card.append(el('p',tr('Escolha os contatos e grupos da conta selecionada acima.'),'muted'));
  const finais=targetFinais();
  // Marcados que sairam da lista nao podem continuar contando.
  Standalone.marcados=Standalone.marcados.filter(j=>finais.some(d=>d.jid===j));
  // Busca so' faz sentido quando ha' gente demais para ler de uma vez.
  const compacto=finais.length>VISIBLE_TARGETS;
  // Quem casa com a busca de agora (a funcao e' chamada de novo a cada tecla).
  const filtrar=()=>{
    const q=String(Standalone.filtroDestinos||'').trim().toLocaleLowerCase();
    return q?finais.filter(d=>((d.label||'')+' '+d.jid).toLocaleLowerCase().includes(q)):finais;
  };
  let visible=filtrar();
  if(compacto){
    const field=el('input');
    field.type='search';
    field.value=Standalone.filtroDestinos||'';
    field.placeholder=tr('Buscar por nome ou número');
    field.setAttribute('aria-label',tr('Buscar destinatário'));
    field.oninput=()=>{
      Standalone.filtroDestinos=field.value;
      const update=Standalone.renderTargetsList;
      if(update)update();
    };
    const faixa=el('div',undefined,'target-faixa');
    faixa.append(field);
    card.append(faixa);
  }
  card.append(el('h3',tr('Lista')+' ('+finais.length+')'));
  if(finais.length){
    const removeMarcados=()=>{
      const target=new Set(Standalone.marcados);
      Standalone.target=Standalone.target.filter(x=>!target.has(x));
      Standalone.escolhidos=Standalone.escolhidos.filter(x=>!target.has(x));
      Standalone.marcados=[];renderStandalone();
    };
    const all=finais.length>0&&Standalone.marcados.length===finais.length;
    const bar=el('div',undefined,'target-bar');
    const markAll=el('label',undefined,'target-mark-all');
    const checkAll=el('input');checkAll.type='checkbox';checkAll.checked=all;
    checkAll.setAttribute('aria-label',tr('Marcar todos os destinatários'));
    checkAll.onchange=()=>{Standalone.marcados=checkAll.checked?finais.map(d=>d.jid):[];renderStandalone()};
    markAll.append(checkAll,document.createTextNode(tr(' Marcar todos')));
    bar.append(markAll);
    if(Standalone.marcados.length){
      bar.append(button(tr('REMOVER')+' ('+Standalone.marcados.length+')',removeMarcados,'danger'));
    }
    card.append(bar);
    const list=el('div',undefined,'target-list');
    // A caixa rola por dentro. Antes o "VER TODOS" ficava DENTRO dela: aparecia
    // cortado no fim da caixa e so' surgia arrastando a lista (print 22:25).
    const summary=el('p',tr(''),'muted destino-resto');
    const actionList=el('div',undefined,'target-action-list');
    card.append(list,summary,actionList);
    // Quantos ficam a vista: com poucos, todos; com muitos, os 3 primeiros ate' abrir.
    const opens=()=>!compacto||Standalone.destinosAbertos||(Standalone.filtroDestinos||'').trim();
    const render=()=>{
      list.replaceChildren();
      visible=filtrar();
      const show=opens()?visible:visible.slice(0,3);
      show.forEach(d=>{
        const marcado=Standalone.marcados.includes(d.jid);
        const row=el('label',undefined,'target-row'+(marked?' marcado':''));
        const check=el('input');check.type='checkbox';check.checked=marked;
        check.setAttribute('aria-label',tr('Selecionar')+' '+(d.label||d.jid));
        check.onchange=()=>{
          if(check.checked){if(!Standalone.marcados.includes(d.jid))Standalone.marcados.push(d.jid)}
          else Standalone.marcados=Standalone.marcados.filter(x=>x!==d.jid);
          renderStandalone();
        };
        // Mesma logica do seletor de contatos e grupos: a bolinha fica a' ESQUERDA,
        // o nome no meio e o avatar a' direita. Antes o checkbox vinha solto em cima
        // da linha, sem o avatar e desalinhado do resto do projeto (print 22:41).
        const info=el('div',undefined,'target-info');
        info.append(el('strong',d.label||d.jid),el('small',d.jid));
        const avatar=el('span',(d.label||d.jid||'?').slice(0,1).toUpperCase(),'picker-avatar');
        row.append(check,info,avatar);
        list.append(row);
      });
      if(!show.length)list.append(el('p',tr('Nenhum destinatário com esse nome ou número.'),'muted'));
      summary.textContent='';
      actionList.replaceChildren();
      if(compacto&&!opens()&&visible.length>3){
        summary.textContent=tr('e mais ')+(visible.length-3)+' '+tr('destinatário(s)');
        actionList.append(button(tr('VER TODOS')+' ('+visible.length+')',()=>{Standalone.destinosAbertos=true;render()},''));
      }else if(compacto&&opens()&&!((Standalone.filtroDestinos||'').trim())&&visible.length>3){
        actionList.append(button(tr('RECOLHER LISTA'),()=>{Standalone.destinosAbertos=false;render()},''));
      }
    };
    render();
    Standalone.renderTargetsList=render;
  } else card.append(el('p',tr('Nenhum destinatário na lista.'),'muted'));
  const ready=!!(Standalone.contas.find(c=>c.dispositivo===Standalone.dispositivo)||{}).state&&Standalone.contas.find(c=>c.dispositivo===Standalone.dispositivo).state==='CONECTADO';
  const choose=button(finais.length?tr('ALTERAR SELEÇÃO'):tr('ESCOLHER CONTATOS E GRUPOS'),()=>openSelectorTarget(),'primary');
  if(!ready)choose.disabled=true;
  card.append(choose);
  // Com tarefa so de status a lista nao e usada: avisar antes da lista de destinatarios
  // evita o "De 1 a 100" brigando com "Serão 0 destinatários" logo abaixo.
  const actionNow=(currentFlow.etapas[0].actions||[]);
  const soNoStatusNow=actionNow.length>0&&actionNow.every(function(a){
    return ['STATUS_TEXTO','STATUS_IMAGEM','STATUS_VIDEO','APAGAR_STATUS','APAGAR_STATUS_ID'].indexOf(a.type)>=0;
  });
  card.append(el('p',soNoStatusNow
    ? tr('Suas tarefas são de status: ele vai para os contatos do próprio número, sem usar esta lista.')
    : tr('Até 100 destinatários por envio.'),'muted'));
  // Avulsos: um número ou JID que não está na agenda. Fica discreto para não virar mural.
  const detail=el('details');
  detail.append(el('summary',tr('Número ou grupo avulso')));
  detail.append(el('p',tr('Para quem não está na lista da conta. Aceita 5581999999999 ou 1234567890-1111111111@g.us.'),'muted'));
  const entry=el('textarea');entry.id='target-box';entry.rows=2;
  entry.placeholder='5581999999999\n1234567890-1111111111@g.us';
  entry.setAttribute('aria-label',tr('Número ou grupo avulso'));
  detail.append(entry,button(tr('ADICIONAR ESTE DESTINO'),()=>{
    const antes=targetFinais().length;
    readBox();
    if(targetFinais().length>antes)entry.value='';
  }));
  card.append(detail);
  box.append(card);
}
// GROUP_TYPES vem do editor (lista unica, logo acima); o gerador falha se ela
// nao estiver la. Duplicar aqui deixava a aba com dois arrays diferentes.
const TYPES_WITHOUT_TARGET=['STATUS_TEXTO','STATUS_IMAGEM','STATUS_VIDEO','APAGAR_STATUS','APAGAR_STATUS_ID',
  'OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN',
  // Conta: usam o proprio dispositivo, nao tem conversa de destino.
  'PERFIL_NOME','MARCAR_LIDA',
  // Conversas escolhidas na PROPRIA tarefa (o cartao tem "Escolher contatos e
  // grupos"). Sem isto a tela pedia a mesma escolha duas vezes -- uma na lista
  // "Quem vai receber" e outra dentro da tarefa, e o envio recusava a lista.
  'FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',
  // Eliminar grupos JA escolhe os grupos dentro do cartao (um por cartao). Sem
  // isto a aba pedia a mesma coisa duas vezes e o envio recusava a lista do topo.
  'GRUPO_SAIR',...GROUP_TYPES];
const QUERY_TYPES=['OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN','PERFIL_NOME','MARCAR_LIDA','FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',...GROUP_TYPES];
/** A lista de tarefas inteira dispensa destinatario? (status/consulta) */
function naoUsesTarget(){
  const actions=(currentFlow&&currentFlow.etapas&&currentFlow.etapas[0]&&currentFlow.etapas[0].actions)||[];
  return actions.length>0&&actions.every(function(a){return TYPES_WITHOUT_TARGET.indexOf(a.type)>=0});
}
/** Cartao novo da aba: nasce com a animacao de entrada para a tela abrir animando. */
/**
 * Sem permissao de contatos, 029/030 nao rodam. O aviso mora DENTRO da tarefa, com o
 * botao que pede a permissao na hora (antes nada acontecia ao disparar).
 */
function warningAgenda(box){
  if(typeof window.AvulsoBridge==='undefined'||!window.AvulsoBridge.permissaoAgenda)return null;
  let ok=false;try{ok=!!window.AvulsoBridge.permissaoAgenda()}catch(e){}
  if(ok)return null;
  const noticeBox=el('div',undefined,'notice agenda-permissao');
  noticeBox.append(el('p',tr('O Android ainda não liberou o acesso aos contatos. Sem isso a tarefa não roda.')));
  noticeBox.append(button(tr('PERMITIR ACESSO AOS CONTATOS'),()=>{
    try{window.AvulsoBridge.pedirPermissaoAgenda&&window.AvulsoBridge.pedirPermissaoAgenda()}
    catch(e){warning(tr('Peça a permissão nas configurações do Android.'),'erro')}
  }));
  noticeBox.dataset.pending='1';
  box.append(noticeBox);
  return noticeBox;
}
/** Resposta do Android ao pedido de contatos: some o aviso e a aba volta a enviar. */
function permissionAgendaReply(ok){
  document.querySelectorAll('.agenda-permissao').forEach(function(no){
    if(ok){no.remove();return}
    no.dataset.negada='1';
    const p=no.querySelector('p');
    if(p)p.textContent=tr('A permissão foi negada. Abra as configurações do Android e libere Contatos para o WCA.');
  });
  if(ok)toast(tr('Acesso aos contatos liberado.'),'ok');
}
function cartaoStandalone(){return el('div',undefined,'card avulso-entra')}
function renderAccountStandalone(box){
  const card=cartaoStandalone();
  card.append(el('h2',tr('Conta que envia')));
  if(!Standalone.contas.length){
    const tentando=Standalone.accountsState==='carregando'||!!Standalone.timerContas;
    card.append(el('p',tentando?tr('Buscando contas…'):Standalone.accountsState==='erro'?tr('Não foi possível carregar as contas.'):tr('Nenhuma conta conectada.'),'muted'));
    card.append(button(Standalone.accountsState==='carregando'?tr('BUSCANDO CONTAS…'):tr('TENTAR NOVAMENTE'),()=>{
      Standalone.accountsState='carregando';Standalone.tentativas=0;clearTimeout(Standalone.timerContas);Standalone.timerContas=null;renderStandalone();
      if(window.AvulsoBridge&&window.AvulsoBridge.loadAccount)window.AvulsoBridge.loadAccount();
    }),Standalone.accountsState==='carregando'?undefined:el('p',tr('Confira Conexões e se há um aparelho conectado.'),'muted'));
    box.append(card);return;
  }
  const list=el('div',undefined,'accounts-list');
  list.setAttribute('role','radiogroup');
  list.setAttribute('aria-label',tr('Conta WhatsApp'));
  Standalone.contas.forEach(c=>{
    const conectando=c.state==='CONECTANDO';
    const marcada=Standalone.dispositivo===c.dispositivo;
    const row=el('button',undefined,'account-row'+(marcada?' selected':''));
    row.type='button';
    if(conectando)row.disabled=true;
    row.setAttribute('role','radio');
    row.setAttribute('aria-checked',String(marcada));
    const avatar=el('span',undefined,'account-avatar');
    if(c.avatar&&/^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(c.avatar)){const img=el('img');img.src=c.avatar;img.alt='';avatar.append(img)}
    else avatar.textContent=(c.nameText||'?').slice(0,1).toUpperCase();
    const info=el('span',undefined,'account-info');
    info.append(el('strong',c.nameText||c.account),el('small',conectando?tr('Conectando…'):c.account));
    const marca=el('span',undefined,'account-check');
    if(!conectando)marca.append(icon(marcada?'confirmar':'desmarcar'));
    row.append(avatar,info,marca);
    row.onclick=()=>{
      if(Standalone.dispositivo===c.dispositivo)return;
      Standalone.dispositivo=c.dispositivo;Standalone.account=c.account;
      // Trocar de conta troca o catalogo: a lista anterior nao vale para outro aparelho.
      renderStandalone();
    };
    list.append(row);
  });
  card.append(list);
  const currentFlow=Standalone.contas.find(c=>c.dispositivo===Standalone.dispositivo);
  if(currentFlow&&currentFlow.state==='CONECTANDO'){
    const accountWarning=el('div',undefined,'notice');
    accountWarning.append(el('p',tr('Esta conta ainda está conectando. O envio só funciona quando ela ficar conectada.')));
    accountWarning.append(button(tr('ATUALIZAR CONTAS'),()=>{
      Standalone.accountsState='carregando';renderStandalone();
      if(window.AvulsoBridge&&window.AvulsoBridge.loadAccount)window.AvulsoBridge.loadAccount();
    }));
    card.append(accountWarning);
  }
  box.append(card);
}

/**
 * Abre a tela de contatos e grupos.
 * [iniciais]/[onChoose] servem a tarefa "Obter avatar", que tem lista propria:
 * o seletor devolve a escolha para ela em vez de mexer nos destinatarios do envio.
 */
function openSelectorTarget(iniciais,onChoose,tiposPedidos,limitePedido){
  if(!Standalone.dispositivo){warning(tr('Escolha a conta que envia antes de selecionar contatos.'));return}
  const escalar=typeof iniciais==='function'&&onChoose===undefined;   // chamada antiga: openSelectorTarget()
  const avatar=Array.isArray(iniciais)?iniciais:(Array.isArray(onChoose)?onChoose:null);
  const devolver=escalar?iniciais:(typeof onChoose==='function'?onChoose:null);
  // Uma pilha para a tela de contatos: a tarefa "Obter avatar" pode abrir o seletor e o
  // botao voltar do Android precisa devolver para a aba exatamente como estava.
  if(!Standalone.pilhaSeletor)Standalone.pilhaSeletor=[];
  Standalone.pilhaSeletor.push({y:window.scrollY||0});
  // `avulso:true` diz ao closeSelector que esta tela e o proprio #app da aba (nao um
  // overlay do editor); sem isso ele chamava switchScreen() e a aba piscava ao concluir.
  // Criar grupo usa so contatos; "Tornar administradores" abre direto nos grupos.
  const types=Array.isArray(tiposPedidos)&&tiposPedidos.length?tiposPedidos:['contacts','groups'];
  // Limite 1 = escolha unica: as tarefas de foto/nome/anuncio agem num grupo por vez.
  // Antes o limite era sempre 100 e o usuario conseguia marcar varios grupos.
  const limite=Number.isInteger(limitePedido)&&limitePedido>0?limitePedido:100;
  const s={id:++sequenciaCatalogo,target:true,avulso:true,device:Standalone.dispositivo,types:types,
    aba:types[0],selecionados:new Set((avatar?avatar:targetFinais().map(d=>d.jid)).slice(0,limite)),limite:limite,
    query:'',erros:{},carregando:{},mostrados:100};
  s.apply=(jids)=>{
    // Com devolver (foto/nome/anuncio/eliminar grupos), a escolha e o GRUPO-ALVO da
    // tarefa: nao pode entrar em AV.destinos, que sao os destinatarios do envio.
    if(devolver){devolver([...jids]);return}
    // Mantém os avulsos digitados e troca só o que veio do catálogo.
    const standalones=Standalone.target.filter(j=>!targetLabel(j));
    Standalone.escolhidos=[...jids];
    Standalone.target=standalones.filter(j=>!s.selecionados.has(j));
  };
  s.retornoY=window.scrollY||0;
  seletor=s;
  render();
  window.scrollTo(0,0);
  for(const type of s.types)searchCatalog(type,false);
}

function renderSend(box){
  const card=cartaoStandalone();
  // A caixa do envio vivia sempre aberta, empurrando o resultado da consulta para
  // baixo. Agora ela fica recolhida (so o resumo) e abre em "Mais configurações".
  const aberto=!!Standalone.openSend;
  // ATENCAO: `el(tag, texto, classe)` -- passar o handler como 2o argumento imprimia
  // o codigo da funcao dentro do cartao. O clique entra por onclick.
  const cab=el('button',undefined,'send-header');
  cab.type='button';cab.setAttribute('aria-expanded',String(aberto));
  cab.onclick=()=>{Standalone.openSend=!aberto;renderStandalone()};
  const info=el('div',undefined,'send-info');
  info.append(el('h2',tr('Envio')));
  info.append(el('p',tr('Pausa de ')+String(Standalone.intervalo??1)+tr('s entre destinatários e ')+String(Standalone.tasksInterval??0)+tr('s entre tarefas.'),'muted'));
  const seta=el('span',undefined,'stage-chevron');seta.append(icon(aberto?'chevron-cima':'chevron-bottom'));
  cab.append(info,seta);
  card.append(cab);
  if(aberto){
    const setting=el('div',undefined,'send-setting');
    const inte=el('input');inte.type='number';inte.min='0';inte.max='10';inte.value=String(Standalone.intervalo??1);
    inte.setAttribute('aria-label',tr('Intervalo entre destinatários'));
    inte.oninput=()=>{Standalone.intervalo=Number(inte.value)||0};
    setting.append(el('label',tr('Intervalo entre destinatários (segundos)')),inte,el('p',tr('De 0 a 10. Ajuda a não parecer disparo em massa.'),'muted'));
    const pausa=el('input');pausa.type='number';pausa.min='0';pausa.max='600';pausa.value=String(Standalone.tasksInterval??0);
    pausa.setAttribute('aria-label',tr('Intervalo entre tarefas'));
    pausa.oninput=()=>{Standalone.tasksInterval=Math.max(0,Math.min(600,Number(pausa.value)||0))};
    setting.append(el('label',tr('Intervalo entre tarefas (segundos)')),pausa,
      el('p',tr('De 0 a 600. Espera esta pausa depois de cada tarefa, antes de começar a próxima.'),'muted'));
    card.append(setting);
  }
  const total=targetFinais().length;
  card.append(el('p',tr('Serão ') + total + tr(' destinatários. Os envios ficam em TAREFAS SALVAS, prontos para repetir.'),'muted'));
  const disparar=button(Standalone.fase==='enviando'?tr('ENVIANDO…'):tr('ENVIAR AGORA'),()=>sendAll(),'primary');
  disparar.disabled=Standalone.fase==='enviando';
  const bar=el('div',undefined,'send-action');
  bar.append(disparar);
  // A janela de progresso se reabre sozinha ao voltar para a tela (retomada); nao ha
  // botao proprio: o usuario pediu para tirar.
  bar.append(button(tr('TAREFAS SALVAS'),()=>openSaved()));
  card.append(bar);
  if(Standalone.progresso)card.append(Standalone.progresso);
  if(Standalone.resultado)card.append(Standalone.resultado);
  box.append(card);
}
function openSaved(){
  if(document.querySelector('.saved-overlay'))return;
  const background=el('div',undefined,'saved-overlay'),box=el('div',undefined,'saved-dialog');
  box.setAttribute('role','dialog');box.setAttribute('aria-modal','true');box.setAttribute('aria-label',tr('Tarefas salvas'));
  const head=el('div',undefined,'gallery-head');
  head.append(el('h2',tr('Tarefas salvas')));
  box.append(head,el('p',tr('Envios que você já disparou ficam aqui prontos para repetir.'),'muted'));
  const list=el('div',undefined,'saved-list');box.append(list);
  const footer=el('div',undefined,'catalog-actions');
  // MESCLAR REPETIDAS: mesmo destino e mesmas tarefas viram um envio so.
  const mesclar=button(tr('MESCLAR REPETIDAS'),()=>mesclarSaved(),'mesclar-repetidas');
  if((Standalone.salvos||[]).length<2)mesclar.setAttribute('hidden','1');
  footer.append(mesclar);
  // LIMPAR TUDO zera a lista guardada no aparelho.
  const limpar=button(tr('LIMPAR TUDO'),()=>{
    if(!(Standalone.salvos||[]).length)return;
    if(!window.confirm(tr('Apagar todas as tarefas salvas?')))return;
    const bridge=window.AvulsoBridge;
    if(bridge&&bridge.clearSends)bridge.clearSends();
    else warning(tr('Limpeza indisponível.'));
  },'danger limpar-tudo');
  if(!(Standalone.salvos||[]).length)limpar.setAttribute('hidden','1');
  footer.append(limpar,button(tr('FECHAR'),()=>closeWindow(background)));
  box.append(footer);
  background.append(box);
  background.addEventListener('click',ev=>{if(ev.target===background)closeWindow(background)});
  document.body.append(background);
  renderSaved(list,background);
  if(window.AvulsoBridge&&window.AvulsoBridge.listSends)window.AvulsoBridge.listSends();
}
function savedSend(json){
  let list=[];try{list=JSON.parse(json||'[]')}catch(e){}
  Standalone.salvos=Array.isArray(list)?list:[];
  const no=document.querySelector('.saved-list');
  if(no)renderSaved(no,document.querySelector('.saved-overlay'));
  const limpar=document.querySelector('.limpar-tudo');
  if(limpar){if((Standalone.salvos||[]).length)limpar.removeAttribute('hidden');else limpar.setAttribute('hidden','1')}
  const mesclar=document.querySelector('.mesclar-repetidas');
  if(mesclar){if((Standalone.salvos||[]).length>1)mesclar.removeAttribute('hidden');else mesclar.setAttribute('hidden','1')}
}

/**
 * Assinatura do que caracteriza um envio repetido: mesma conta, mesmos destinos e
 * os mesmos ajustes de envio (intervalo e nome). Assim, duas tarefas iguais salvas
 * na mesma hora contam como repetidas.
 */
function sendSignature(item){
  const account=(item.account||'')+'|'+(item.dispositivo||'');
  const target=(item.target||[]).map(function(d){return d&&d.jid?d.jid:String(d||'')}).sort();
  return account+'|'+target.join(',')+'|'+(item.intervalSeconds||0)+'|'+(item.tasksIntervalSeconds||0)+'|'+(item.nameText||'').trim();
}

/**
 * Mescla os envios repetidos do jeito que os gerenciadores de arquivo fazem com
 * arquivos duplicados: fica UM envio por combinacao (conta, destinos, ajustes).
 *
 * Nada e perdido: as tarefas que existem nas copias antigas sao juntadas no que fica,
 * sem repetir a mesma tarefa. O que era a mesma tarefa salva varias vezes vira uma so.
 */
function mesclarSaved(){
  const list=(Standalone.salvos||[]).slice();
  if(list.length<2)return;
  const signature={};
  list.forEach(function(item){
    const key=sendSignature(item);
    if(!signature[key])signature[key]=[];
    signature[key].push(item);
  });
  let repetidos=0, mergedTasks=0;
  const finais=[];
  Object.keys(signature).forEach(function(key){
    const group=signature[key];
    const ordenado=group.slice().sort(function(a,b){return (Number(b.quando)||0)-(Number(a.quando)||0)});
    const base=ordenado[0];
    if(group.length>1){
      repetidos+=group.length-1;
      const vistas={};
      const actions=[];
      // Base primeiro (na ordem dela); depois as tarefas que so aparecem nas copias.
      ordenado.forEach(function(item){
        (Array.isArray(item.actions)?item.actions:[]).forEach(function(a){
          const marca=JSON.stringify(a);
          if(vistas[marca])return;
          vistas[marca]=true;
          actions.push(a);
        });
      });
      mergedTasks=actions.length-(Array.isArray(base.actions)?base.actions.length:0);
      base.actions=actions;
    }
    finais.push(base);
  });
  if(!repetidos){warning(tr('Nenhuma tarefa repetida.'));return}
  const question=tr('Mesclar ')+repetidos+' '+tr('tarefa(s) repetida(s)?')+
    (mergedTasks>0?' '+mergedTasks+' '+tr('tarefa(s) diferente(s) serão mantidas.'):'');
  if(!window.confirm(question))return;
  const bridge=window.AvulsoBridge;
  if(!bridge||!bridge.saveSend||!bridge.deleteSend){warning(tr('Mesclagem indisponível.'));return}
  const manter={};
  finais.forEach(function(item){manter[item.id]=true});
  // Apaga as copias velhas primeiro; depois regrava as que ficaram com as tarefas juntadas.
  // Cada chamada e enfileirada pela ponte, entao a ordem se mantem.
  list.forEach(function(item){
    if(!manter[item.id])bridge.deleteSend(item.id);
  });
  finais.forEach(function(item){bridge.saveSend(JSON.stringify(item))});
  warning(repetidos+' '+tr('tarefa(s) repetida(s) removida(s).'));
  if(bridge.listSends)bridge.listSends();
}
function renderSaved(no,background){
  no.replaceChildren();
  const list=Standalone.salvos||[];
  if(!list.length){no.append(el('p',tr('Nenhum envio salvo ainda. Ao enviar, ele fica guardado aqui.'),'muted'));return}
  list.forEach(item=>{
    const row=el('div',undefined,'saved-item');
    const devolver=el('div',undefined,'saved-info');
    const actions=Array.isArray(item.actions)?item.actions:[];
    const target=Array.isArray(item.target)?item.target:[];
    const quando=item.quando?new Date(item.quando):null;
    devolver.append(el('strong',(item.nameText||'').trim()||(actions.length+' tarefa(s) · '+target.length+' destinatário(s)')));
    devolver.append(el('small',tr(quando?quando.toLocaleDateString()+' '+quando.toLocaleTimeString().slice(0,5):'Envio salvo')));
    const abrir=button(tr('USAR'),()=>{loadSend(item);closeWindow(background)});
    const deleteBtn=button(tr('APAGAR'),()=>{if(window.AvulsoBridge&&window.AvulsoBridge.deleteSend)window.AvulsoBridge.deleteSend(item.id)},'danger');
    row.append(devolver,abrir,deleteBtn);
    no.append(row);
  });
}
function loadSend(item){
  try{
    const actions=(item.actions||[]).map(a=>{const cp=JSON.parse(JSON.stringify(a));return cp});
    currentFlow.etapas[0].actions=actions;
    Standalone.target=(item.target||[]).map(d=>String(d.jid||''));
    Standalone.escolhidos=[];Standalone.marcados=[];
    if(item.dispositivo){Standalone.dispositivo=item.dispositivo;Standalone.account=item.account||Standalone.account}
    Standalone.intervalo=Number(item.intervalSeconds)||0;
    Standalone.tasksInterval=Number(item.tasksIntervalSeconds)||0;
    Standalone.resultado=null;Standalone.progresso=null;Standalone.panel=null;
    openTasks=new WeakSet();
    renderStandalone();
    warning(tr('Envio carregado. Ajuste o que quiser e envie de novo.'),'ok');
  }catch(e){warning(e.message)}
}
function savedSend(id){
  if(!id)return;
  Standalone.lastSaved=id;
  toast(tr('Envio salvo em TAREFAS SALVAS.'),'ok');
  if(document.querySelector('.saved-overlay')&&window.AvulsoBridge&&window.AvulsoBridge.listSends)window.AvulsoBridge.listSends();
}
function sendAll(){
  Standalone.resultado=null;
  if(!Standalone.contas.length){warning(tr('Nenhuma conta conectada.'),'erro');return}
  if(!Standalone.dispositivo||!Standalone.account){warning(tr('Escolha a conta que envia.'),'erro');return}
  const currentAccount=Standalone.contas.find(c=>c.dispositivo===Standalone.dispositivo);
  if(!currentAccount||currentAccount.state!=='CONECTADO'){warning(tr('A conta escolhida ainda está conectando. Aguarde ela ficar conectada e atualize.'),'erro');return}
  const box=$('target-box');if(box&&box.value.trim()&&!readBox())return;
  const target=targetFinais();
  const actions=currentFlow.etapas[0].actions;
  if(!actions.length){warning(tr('Adicione pelo menos uma tarefa.'),'erro');return}
  // Publicar e apagar status agem no status do proprio numero (status@broadcast) e
  // nao precisam de destinatario. Os demais tipos precisam de pelo menos um.
  const noTarget=TYPES_WITHOUT_TARGET;
  // Consulta (031/029/030) tambem nao usa destinatario: roda uma vez e mostra o resultado.
  const query=QUERY_TYPES;
  // Avatar sem numero digitado consulta os contatos/grupos escolhidos: a consulta
  // tem alvo proprio e nao usa a lista de destinatarios de envio.
  const soQuery=actions.every(function(a){return query.indexOf(a.type)>=0});
  if(actions.some(function(a){return query.indexOf(a.type)>=0})&&!soQuery){
    warning(tr('Consulta não se mistura com tarefas de envio.'),'erro');return}
  if(soQuery&&actions.length>1){warning(tr('Deixe só uma consulta por vez.'),'erro');return}
  // Avatar: numero digitado OU contatos/grupos escolhidos. Sem nenhum dos dois nao ha
  // o que consultar; o recado diz exatamente o que falta em vez de um erro generico.
  if(soQuery&&actions[0]&&actions[0].type==='OBTER_AVATAR'
     &&!String(actions[0].content||'').trim()&&!(actions[0].selectedAvatars||actions[0].target||[]).length){
    warning(tr('Obter avatar: digite o número ou escolha contatos e grupos.'),'erro');return}
  const soNoStatus=actions.every(function(a){return noTarget.indexOf(a.type)>=0});
  if(!soQuery&&!soNoStatus&&!target.length){warning(tr('Adicione pelo menos um destinatário.'),'erro');return}
  // Apagar status nao depende de destinatario e pode conviver com outras tarefas:
  // cada tarefa e executada em separado. Apagar mensagem por ID tambem pode.
  if(actions.some(a=>a.type==='APAGAR')&&target.length>1){warning(tr('Apagar mensagem age numa conversa so: use um destinatário por vez.'));return}
  const a=actions[0];
  if(a.type==='APAGAR'&&(a.content||'EVENTO')!=='ID'){warning(tr('Em tarefa avulsa, escolha "Uma mensagem pelo identificador".'));return}
  try{
    // Cada tipo da agenda tem a sua exigencia (029 aceita '' ou SO_SEM_FOTO; 030 nao
    // guarda texto), mas o validador do editor exige conteudo em todo tipo. A copia
    // abaixo serve so para a validacao: o envio usa o valor de standaloneAction.
    validate({...current,account:Standalone.account,dispositivo:Standalone.dispositivo,
      etapas:currentFlow.etapas.map(function(e){return {...e,actions:e.actions.map(function(x){
        // 029: '' (todos) e SO_SEM_FOTO sao os unicos valores aceitos pela validacao.
        if(x.type==='ADICIONAR_AVATAR_AGENDA')
          return {...x,content:String(x.content||'').toUpperCase().indexOf('SO_SEM_FOTO')>=0?'SO_SEM_FOTO':''};
        if(x.type==='REMOVER_AVATAR_AGENDA')return {...x,content:'ok'};
        // 031 com contatos/grupos escolhidos vem sem numero: a checagem de conteudo do
        // editor nao se aplica (a consulta tem alvo proprio, validado acima).
        if(x.type==='OBTER_AVATAR'&&!String(x.content||'').trim())return {...x,content:'0000000000'};
        return x;
      })}}),
      gatilhos:[{type:'QUALQUER',text:'',comparison:'IGUAL',formatos:[]}]})
  }catch(e){if(!showErrorField(e))warning(e.message);return}
  // Todas as tarefas seguem juntas: antes ia so a primeira ("acao") e as outras eram
  // descartadas no envio, mesmo aparecendo na tela.
  const body={account:Standalone.account,dispositivo:Standalone.dispositivo,intervalSeconds:Math.max(0,Math.min(10,Number(Standalone.intervalo)||0)),
    tasksIntervalSeconds:Math.max(0,Math.min(600,Number(Standalone.tasksInterval)||0)),
    target:target,
    action:standaloneAction(a),
    actions:actions.map(standaloneAction)};
  // Consulta nao "prepara" nada: mostra o painel com o painel em "Consultando…".
  const onlyQueryBefore=actions.every(function(x){return QUERY_TYPES.indexOf(x.type)>=0});
  Standalone.fase='enviando';Standalone.progresso=onlyQueryBefore?null:el('p',tr('Preparando…'),'muted');Standalone.resultado=null;renderStandalone();
  // Consulta/agenda nao tem destinatario para listar: a janela ja nasce com o bloco da
  // tarefa, senao ficava em 0% com "Enviando..." e o usuario nao via nada acontecer.
  Standalone.emConsulta=soQuery;
  if(soQuery){
    // O disparo zera tudo: o mesmo indice de tarefa repetido nao passava pelo guarda
    // do queryProgresso e o painel novo ja abria com as operacoes da consulta velha.
    Standalone.painelOps=0;Standalone.painelFeitas=0;Standalone.panelFailed=false;
    Standalone.consultaOps=new Set();Standalone.queryProgresso=null;Standalone.tipoConsulta=a.type;Standalone.typesPerTask={1:a.type};
    sendPanel();
    if(Standalone.panelTitle)Standalone.panelTitle.textContent=tr(a.type==='ADICIONAR_AVATAR_AGENDA'||a.type==='REMOVER_AVATAR_AGENDA'?'Progresso do serviço':'Progresso do envio');
    // Reaproveita o bloco se a janela ficou aberta de uma consulta anterior, mas
    // descarta as linhas antigas para nao herdar "Encontrado" do disparo passado.
    const block=taskBlock('query',1,a.type);
    const ops=block.querySelector('.progresso-ops');if(ops)ops.replaceChildren();
    const state=block.querySelector('.progress-state');if(state)state.textContent=tr('Aguardando');
  // Consulta/servico roda de uma vez, sem destinatario: diz que comecou em vez de
  // ficar "Aguardando" a tarefa inteira (parecia que nada ia acontecer).
  Standalone.consultaIniciada=true;
    if(Standalone.panelSummary)Standalone.panelSummary.textContent=tr('Consultando…');
  }
  // Todo envio fica guardado: o botao TAREFAS SALVAS recarrega tudo pronto.
  if(window.AvulsoBridge&&window.AvulsoBridge.saveSend){
    try{window.AvulsoBridge.saveSend(JSON.stringify({...body,nameText:Standalone.sendName||''}))}catch(e){}
  }
  window.AvulsoBridge.enviar(JSON.stringify(body));
}
function standaloneAction(a){
  const t=a.taskText||{};
  // A galeria guarda varias midias; sem isso so a primeira imagem saia no envio.
  // Foto do grupo usa UM token em `conteudo` e nao carrega midia de envio: era o
  // taskImage que sobrava de outra tarefa que deixava o envio preso na primeira
  // imagem mesmo depois de escolher outra na galeria.
  const md=a.type==='GRUPO_IMAGEM'?null:(a.taskImage||a.taskVideo||a.taskAudio||a.taskDocument);
  let medias=[],legendas=[];
  if(md){const key=a.type==='IMAGEM'?'imagens':a.type==='VIDEO'?'videos':a.type==='AUDIO'?'audios':'documentos';
    const list=Array.isArray(md[key])?md[key]:(a.content?[{token:a.content,legenda:md.legenda||''}]:[]);
    medias=list.map(x=>x.token).filter(t=>/^[a-f0-9]{32}$/.test(t));
    legendas=list.map(x=>x.legenda||'').slice(0,medias.length);}
  // Agenda: o valor do seletor ("Só os que estão sem foto") e texto de tela; o Android
  // so aceita '' ou 'SO_SEM_FOTO'. Mandar o rotulo traduzido dava "Modo da agenda inválido".
  let content=a.content||'';
  if(a.type==='ADICIONAR_AVATAR_AGENDA'){
    // O seletor guarda o valor; se vier o rotulo (versao antiga salva), reconhece.
    const bruto=String(content).toUpperCase();
    content=bruto.indexOf('SO_SEM_FOTO')>=0||bruto.indexOf('SEM FOTO')>=0?'SO_SEM_FOTO':'';}

  if(a.type==='REMOVER_AVATAR_AGENDA')content='';
  // Numero do participante: mantem @lid (o identificador inteiro) e so cai o dominio
  // padrao do WhatsApp. Grupo nunca e participante.
  const number=j=>{const t=String(j||'').trim();return t.endsWith('@g.us')?'':t.replace(/@s\.whatsapp\.net$/,'')};
  // Obter avatar (031): o numero digitado e opcional. Com contatos/grupos escolhidos,
  // a lista vai no envio e o Android consulta cada um (contato ou grupo).
  // selectedAvatars e o campo da tela; alvos e o mesmo dado quando a tarefa veio
  // de um perfil salvo. Sem os dois, o envio da aba perdia a lista escolhida.
  const escolhidos=(a.selectedAvatars&&a.selectedAvatars.length?a.selectedAvatars:a.target)||[];
  // Grupo: os participantes/administradores escolhidos viram alvos (sem @) e a
  // opcao ADMIN:<jid> diz quem entra promovido. Gerenciar manda o grupo no alvos[0].
  let target=a.type==='OBTER_AVATAR'?[...new Set([String(content||''),...escolhidos.map(j=>String(j).replace(/@.*$/,''))])].filter(Boolean):[];
  // Tarefas que escolhem as conversas dentro do PROPRIO cartao (marcar como lida,
  // fixar, mensagens temporarias). Os JIDs vao inteiros: o Android compara em
  // `alvos` e o despachante aceita @s.whatsapp.net, @lid e @g.us.
  // Sem este ramo o envio chegava sem alvo nenhum: "Escolha ao menos um contato
  // ou grupo", mesmo com o grupo' marcado' na tela (print 18:02).
  if(a.type==='MARCAR_LIDA'||a.type==='FIXAR_CONVERSA'||a.type==='MENSAGEM_TEMPORARIA'){
    target=[...new Set((escolhidos.map(j=>String(j||'').trim()).filter(Boolean)))];
  }
  let options=a.options||[];
  if(a.type==='CRIAR_GRUPO'){
    target=(a.participantes||a.target||[]).map(number).filter(Boolean);
    options=(a.admins||[]).map(number).filter(j=>j&&target.includes(j)).map(j=>'ADMIN:'+j);
  }
  if(a.type==='GERENCIAR_ADMIN'){
    // O grupo mantem o @g.us: e ele que diz para onde vao as promocoes.
    target=[String(a.group||''),...(a.participantes||a.target||[]).map(number)].filter(Boolean);
    options=[];
  }
  if(GROUP_TYPES.indexOf(a.type)>=0){
    // Grupo existente: os alvos sao JIDs @g.us inteiros (um so, menos em eliminar).
    target=[...new Set((a.target||[]).map(j=>String(j||'').trim()).filter(j=>/@g\.us$/.test(j)))];
    // Sair nao leva opcao: o corpo do /group/leave so tem group_id.
    if(a.type==='GRUPO_SAIR')options=[];
    else options=[];
    if(a.type==='GRUPO_IMAGEM')content=/^[a-f0-9]{32}$/.test(String(content))?content:'';
  }
  return {type:a.type,content:content,options:options,target:target,legenda:(md||{}).legenda||'',medias:medias,legendas:legendas,
    visualizacaoUnica:!!(a.taskImage||a.taskVideo||{}).visualizacaoUnica,comprimir:!!(a.taskImage||a.taskVideo||{}).comprimir,
    encaminhada:!!t.encaminhada,duracao:Number(t.duracao)||0,digitando:Number(t.digitando)||0,closingMinutes:Number(a.closingMinutes)||0,
    localizacao:a.localizacao?{current:!!a.localizacao.current,latitude:String(a.localizacao.latitude||'').replace(',','.'),longitude:String(a.localizacao.longitude||'').replace(',','.')}:{current:false},
    statusId:(a.statusId&&a.statusId.mensagem)||(a.type==='APAGAR'?(a.taskText&&a.taskText.mensagem)||'':''),
    // Botoes interativos: corpo em conteudo/opcoes e o cabecalho em campos proprios.
    // So' vai o que existir, para nao poluir as outras tarefas.
    // Lista e cartao Pix reaproveitam o mesmo cabecalho dos botoes, e no Pix a
    // mensagem que acompanha a chave vai em `mensagem` (a chave e' o conteudo).
    ...(['BOTOES_INTERATIVOS','PIX_CARD'].indexOf(a.type)>=0
      ?{buttonsImage:String(a.mediaButtons||''),buttonsTitle:String(a.buttonsTitle||''),footerButtons:String(a.footerButtons||''),
        ...(a.type==='PIX_CARD'?{mensagem:String((a.taskText||{}).mensagem||''),
          pixTitular:String(a.pixTitular||''),pixKeyType:String(a.pixKeyType||'')}:{})}:{}),
    // Mencao fantasma: os alvos vao em `mentions` (telefones com DDI ou @everyone).
    ...(a.type==='MENCAO_FANTASMA'?{mencoes:(Array.isArray(a.mencoes)?a.mencoes:[]).map(x=>String(x||'').trim()).filter(Boolean)}:{}),
    // Carrossel: caminhos em `carrosselImagens`, titulos em ordem e o rotulo do botao.
    ...(a.type==='CARROSSEL'?{carrosselImagens:String(a.carrosselImagens||''),carouselButton:String(a.carouselButton||''),
      carrosselTitulos:(Array.isArray(a.carrosselTitulos)?a.carrosselTitulos:[]).map(x=>String(x||''))}:{}),
    // Chamada: o token do arquivo ja' vai em `conteudo`; duracao e URL tem campo proprio.
    ...(a.type==='CHAMADA'?{callDuration:Number(a.callDuration)||0,callAudioUrl:String(a.callAudioUrl||'').trim()}:{})};
}
// Painel de envio (modelo do multi-envios-disparos-wca): um bloco por TAREFA e,
// dentro dele, uma linha por operacao (destinatario + midia). Antes era uma linha
// por destinatario, sem dizer o que estava indo nem o resultado de cada envio.

/**
 * Reconstroi a janela de progresso a partir do que o Android guardou.
 * Sem isto, fechar a aba ENVIOS (ou trocar de tela) apagava a WebView e o painel
 * voltava em 0%/vazio, mesmo com o envio rodando ou ja concluido.
 */
function progressoRetomado(json){
  let datas=null;
  try{datas=JSON.parse(json||'{}')}catch(e){return}
  const chamadas=Array.isArray(datas.chamadas)?datas.chamadas:[];
  if(!chamadas.length)return;
  Standalone.panel=null;Standalone.painelOps=0;Standalone.painelFeitas=0;Standalone.panelFailed=false;
  Standalone.consultaOps=new Set();Standalone.queryProgresso=null;Standalone.consultaTotal=0;Standalone.consultaPos=0;
  // O modo vem do Android: consulta e envio tem chaves e rotulos diferentes.
  Standalone.painelServico=datas.mode==='query';
  // E consulta de SERVICO (029/030) ou de avatar (031)? muda o rotulo "Salvo"/"Encontrado".
  Standalone.tipoConsulta=null;
  const first=chamadas.find(c=>/queryProgresso\(1,\s*'[^']*'(?:,\s*'[^']*'){0,2}/.test(c))||'';
  // O tipo exato (031 avatar x 029/030 agenda) vem da tarefa que esta na tela.
  const currentTask=(currentFlow&&currentFlow.etapas&&currentFlow.etapas[0]&&currentFlow.etapas[0].actions||[])[0];
  Standalone.tipoConsulta=currentTask?currentTask.type:null;
  Standalone.typesPerTask=Standalone.tipoConsulta?{1:Standalone.tipoConsulta}:Standalone.typesPerTask;
  Standalone.horarioServico=datas.mode==='query'&&Standalone.tipoConsulta!=='OBTER_AVATAR';
  chamadas.forEach(function(js){
    try{
      // As chamadas sao as mesmas funcoes da tela; rodar de novo reconstroi as linhas.
      (new Function(js))();
    }catch(e){}
  });
  updateProgress();   // barra, porcentagem e resumo coerentes com o ponto retomado
  return true
}

function sendPanel(){
  if(Standalone.panel&&Standalone.panel.isConnected)return Standalone.panel;
  const background=el('div',undefined,'progresso-overlay'),box=el('div',undefined,'progresso-dialog');
  box.setAttribute('role','dialog');box.setAttribute('aria-modal','true');box.setAttribute('aria-label',tr('Progresso do envio'));
  const head=el('div',undefined,'progresso-head');
  const title=el('div');
  // A janela servia tanto para envio quanto para consulta e o titulo dizia sempre
  // "Progresso do envio", mesmo quando nada estava sendo enviado a ninguem.
  Standalone.panelTitle=el('h2',tr(Standalone.tipoConsulta&&Standalone.painelServico?'Progresso do serviço':'Progresso do envio'));
  title.append(Standalone.panelTitle);
  Standalone.panelSummary=el('p',tr('Enviando…'),'muted');
  title.append(Standalone.panelSummary);
  Standalone.painelPct=el('span','0%','progresso-pct');
  head.append(title,Standalone.painelPct);
  const trilha=el('div',undefined,'progresso-trilha');Standalone.panelBar=el('div',undefined,'progress-bar');trilha.append(Standalone.panelBar);
  Standalone.panelList=el('div',undefined,'progress-list');
  const footer=el('div',undefined,'progress-footer');
  footer.append(button(tr('FECHAR'),()=>{
    // Guarda as linhas antes de fechar: o envio continua rodando no Android e o usuario
    // precisava do FECHAR para mexer no app, mas sem perder o que ja tinha andado.
    if(Standalone.panelList)Standalone.savedProgress={blocos:[...Standalone.panelList.children].map(b=>b.cloneNode(true)),
      ops:Standalone.painelOps||0,feitas:Standalone.painelFeitas||0,falhou:!!Standalone.panelFailed};
    if(Standalone.panel)closeWindow(Standalone.panel);
  }));
  box.append(head,trilha,Standalone.panelList,footer);background.append(box);
  background.addEventListener('click',ev=>{if(ev.target===background&&Standalone.panel){closeWindow(Standalone.panel);Standalone.panel=null}});
  document.body.append(background);
  Standalone.panel=background;Standalone.painelOps=0;Standalone.painelFeitas=0;
  return background;
}
function updateProgress(){
  const total=Standalone.painelOps||1,feitas=Standalone.painelFeitas||0;
  let pct=Math.min(100,Math.floor(feitas*100/total));
  // 2 de 340 contatos da 0% no chao da divisao e o painel parecia travado, que era
  // justamente a queixa. Um alvo ja concluido conta como 1%.
  if(feitas>0&&pct===0)pct=1;
  Standalone.panelBar.style.width=pct+'%';Standalone.painelPct.textContent=pct+'%';
  if(feitas>=total)Standalone.panelSummary.textContent=tr(Standalone.panelFailed?'Concluído com pendências':'Concluído');
  else Standalone.panelSummary.textContent=tr(Standalone.emConsulta?'Consultando…':'Enviando…')+' '+feitas+'/'+total;
}
function taskBlock(key,indice,type){
  sendPanel();
  if(!type&&Standalone.typesPerTask)type=Standalone.typesPerTask[indice];
  // dataset guarda TEXTO: comparar com o numero da tarefa criava um bloco novo a cada
  // atualizacao, e o progresso aparecia repetido (ou parado) em vez de andar.
  let block=[...Standalone.panelList.children].find(x=>String(x.dataset.key)===String(key));
  if(!block){
    block=el('div',undefined,'progresso-item');
    block.dataset.key=key;
    const cab=el('div',undefined,'progress-title');
    const nameBlock=el('span');
    nameBlock.append(document.createTextNode(tr('Tarefa')+' '+indice));
    if(type&&TYPE_LABELS[type])nameBlock.append(el('b',tr(TYPE_LABELS[type]),'task-type'));
    cab.append(nameBlock,el('span',tr('Aguardando'),'progress-state'));
    block.append(cab,el('div',undefined,'progresso-ops'));
    Standalone.panelList.append(block);
    if(typeof block.scrollIntoView==='function')block.scrollIntoView({block:'nearest'});
  }
  return block;
}
function sendProgresso(i,total,label,task,qtd,type){
  Standalone.currentLabel=label;
  if(!Standalone.typesPerTask)Standalone.typesPerTask={};
  if(task&&type)Standalone.typesPerTask[task]=type;
}
function sendFase(i,fase,task,key){
  if(!key)return;
  const block=taskBlock(key,task||1);
  const state=block.querySelector('.progress-state');
  if(state)state.textContent=tr(fase==='digitando'?'Digitando…':'Enviando…');
}
/**
 * Progresso das consultas de agenda: uma linha por contato, com a foto e o nome que
 * o Android mandou. Antes a janela ficava em "Enviando..." e nao andava.
 * formato: indice|total|nome|estado  (estado: processando|ok|sem_foto|pulou|falhou)
 */
function queryProgresso(task,nameText,state){
  // O Android manda "pos/total · alvo" (ex.: "2/3 · 55819..."). O total vem do proprio
  // Android, entao o percentual nasce certo em vez de crescer so com o que ja chegou.
  let position=0,total=0,target=String(nameText||'');
  const parts=/^(\d+)\/(\d+) · (.*)$/.exec(target);
  if(parts){position=Number(parts[1]);total=Number(parts[2]);target=parts[3]}
  // queryProgresso so roda nas consultas: o resumo do painel e "Consultando…", nunca
  // "Enviando…" (some quando o disparo nao passou por sendAll, ex. teste ou retomada).
  Standalone.emConsulta=true;
  // Cada consulta zera a contagem: sem isto, os contatos da consulta ANTERIOR ficavam
  // no Set e o painel novo ja nascia com operacoes que ninguem ia fazer.
  if(!Standalone.consultaOps||Standalone.queryProgresso!=task){Standalone.consultaOps=new Set();Standalone.queryProgresso=task}
  // Mesma chave que o sendFase('consulta') do Android usa. Com a chave 1 aqui, a
  // fase criava um bloco e os contatos criavam OUTRO: dois blocos e progresso em 0%.
  const block=taskBlock('query',task||1,Standalone.tipoConsulta);
  // A primeira mensagem e so a FASE: guarda o nome para o painel nao ficar em 0%.
  if(Standalone.painelPct&&Standalone.painelPct.textContent==='0%'){
    if(Standalone.panelSummary)Standalone.panelSummary.textContent=tr('Consultando…');
  }
  const avatar=Standalone.tipoConsulta==='OBTER_AVATAR'
    ||(Standalone.typesPerTask&&Standalone.typesPerTask[1]==='OBTER_AVATAR');
  // Tarefa de grupo: "processando" e o proprio envio (foto/nome/anuncio/sair), nao
  // uma consulta -- antes a linha ficava em "Consultando…" e depois "Foto salva".
  const group=Standalone.tipoConsulta==='GRUPO_IMAGEM'||Standalone.tipoConsulta==='GRUPO_NOME'
    ||Standalone.tipoConsulta==='GRUPO_ANUNCIO'||Standalone.tipoConsulta==='GRUPO_SAIR'
    ||(AV.typesPerTask&&/^GRUPO_/.test(String(AV.typesPerTask[1]||'')));
  block.querySelector('.progress-state').textContent=
    group?(state==='processando'?tr('Enviando…'):state==='ok'?tr('Concluído'):state==='falhou'?tr('Falhou'):tr('Aguardando'))
    :state==='processando'?tr('Consultando…'):state==='ok'?tr(avatar?'Foto encontrada':'Foto salva'):state==='pulou'?tr('Já tinha foto'):state==='falhou'?tr('Falhou'):tr('Sem foto');
  const ops=block.querySelector('.progresso-ops');
  // Consulta de avatar com varios contatos: o Android nao manda "quantos" no inicio,
  // entao o total do painel e o numero de ALVOS DISTINTOS ja vistos. Antes o total
  // ficava preso em 1 e o progresso ficava em 0% mesmo com tudo concluido.
  if(!Standalone.consultaOps)Standalone.consultaOps=new Set();
  // O Android refaz a posicao 1..N a cada disparo: quando a posicao volta para 1, o
  // total recomeca do zero para o percentual seguir o disparo novo.
  // `queryProgresso` chega como 12/340, 13/340…; so a posicao 1 abre um disparo novo.
  if(position>1&&total>0&&total===Standalone.consultaTotal){
    if(total!==Standalone.painelOps)Standalone.painelOps=total;
    updateProgress()
  }else if(total>0&&(position<=1||total!==Standalone.consultaTotal)){
    Standalone.painelOps=total;Standalone.consultaTotal=total;
    if(position<=1){Standalone.painelFeitas=0;Standalone.consultaOps=new Set()}
    updateProgress()
  }
  if(target&&!Standalone.consultaOps.has(target)){Standalone.consultaOps.add(target);updateProgress()}
  // O Android manda "processando" e depois o resultado do MESMO contato: a segunda
  // mensagem completa a linha aberta em vez de criar outra.
  const aberta=[...ops.children].find(x=>x.dataset.contato===target&&!x.classList.contains('done')&&!x.classList.contains('failed'));
  let row=aberta;
  if(!row){
    const id='c|'+(Standalone.consultaSeq=(Standalone.consultaSeq||0)+1);
    row=el('div',undefined,'progresso-op');row.dataset.id=id;row.dataset.contato=target;
    if(position)row.dataset.position=String(position);
  } else {
    row.className='progresso-op';
    row.replaceChildren();
  }
  // Nome do catalogo quando a conta ja conhece o contato; senao o JID/numero.
  const label=(target&&typeof targetLabel==='function'&&targetLabel(target))||target||tr('Contato');
  const nameRow=el('span',label,'progress-target');
  if(target)nameRow.title=target;
  // 031 nao grava nada: "ok" no avatar significa foto ENCONTRADA (o rotulo "Salvo" era
  // da agenda e confundia o resultado da consulta).
  const ehAvatar=Standalone.tipoConsulta==='OBTER_AVATAR'
    ||(Standalone.typesPerTask&&Standalone.typesPerTask[1]==='OBTER_AVATAR');
  const res=el('span',tr(state==='processando'?'Consultando…':state==='ok'?(ehAvatar?'Encontrado':'Salvo'):state==='pulou'?'Pulado':state==='falhou'?'Falhou':'Sem foto'),'progresso-res');
  row.append(nameRow,res);
  if(!aberta)ops.append(row);
  if(state==='ok')row.classList.add('done');
  else if(state==='falhou'){row.classList.add('failed');Standalone.panelFailed=true}
  else if(state!=='processando')row.classList.add('done');
  // O total de operacoes e o numero de alvos distintos (o Set acima); somar +1 aqui
  // de novo contava o mesmo contato duas vezes e o percentual nunca fechava.
  if(state!=='processando'){Standalone.painelFeitas=(Standalone.painelFeitas||0)+1;Standalone.painelOps=Math.max(Standalone.painelOps||0,Standalone.consultaOps.size);updateProgress()}
  if(typeof row.scrollIntoView==='function')row.scrollIntoView({block:'nearest'});
}
function sendOperation(key,task,target,pos,quantos,type){
  const block=taskBlock(key,task,type);
  const ops=block.querySelector('.progresso-ops');
  const id=key+'|'+pos;
  let row=[...ops.children].find(x=>x.dataset.id===id);
  if(!row){
    row=el('div',undefined,'progresso-op');row.dataset.id=id;
    // "Enviando imagem para @Fulano": antes so o destinatario aparecia, sem dizer o que ia.
    const label=TYPE_LABELS[type]?tr(TYPE_LABELS[type]).toLowerCase():tr('mensagem');
    const target=(quantos>1?tr(label)+' '+pos+'/'+quantos:tr(label))+' → '+target;
    row.append(el('span',target,'progress-target'),el('span',tr('Enviando…'),'progresso-res'));
    ops.append(row);
    Standalone.painelOps=(Standalone.painelOps||0)+1;updateProgress();
  }
  block.querySelector('.progress-state').textContent=tr('Enviando…');
}
function sendOperationFim(key,task,target,quantos,ok,motivo){
  const block=taskBlock(key,task);
  const ops=block.querySelector('.progresso-ops');
  const rows=[...ops.children];
  // O Android manda quantas midias a tarefa tinha: as operacoes dessa leva sao as
  // ultimas "quantos" linhas ainda abertas. Fechar so a ultima generica errava a ordem.
  // A leva desta tarefa e o fim do array; a ultima aberta pertence a ela.
  let row=null;
  for(let k=rows.length-1;k>=0;k--){const x=rows[k];if(!x.classList.contains('done')&&!x.classList.contains('failed')){row=x;break}}
  if(row){
    row.classList.add(ok?'done':'failed');
    const res=row.querySelector('.progresso-res');
    res.textContent=tr(ok?'Enviado':'Falhou');
    if(!ok){row.querySelector('.progress-target').textContent+=' — '+motivo;Standalone.panelFailed=true}
  }
  Standalone.painelFeitas=(Standalone.painelFeitas||0)+1;updateProgress();
  const doneBlock=[...ops.children].every(x=>x.classList.contains('done')||x.classList.contains('failed'));
  if(doneBlock){
    block.className='progresso-item '+(ops.querySelector('.progresso-op.failed')?'failed':'done');
    block.querySelector('.progress-state').textContent=tr(ops.querySelector('.progresso-op.failed')?'Há envio não confirmado':'Enviado');
  }
}
function sendResultado(ok,erro,enviados,total,falhas){
  Standalone.fase='';let list=[];try{list=JSON.parse(falhas||'[]')}catch(e){}
  // Fecha o painel deixando o resumo no cartao de Envio.
  if(Standalone.panelBar){Standalone.panelBar.style.width='100%';Standalone.painelPct.textContent='100%'}
  if(Standalone.panelSummary)Standalone.panelSummary.textContent=tr(ok?'Concluído':'Envio interrompido');
  // O painel so fecha no FECHAR ou clicando fora: fechar sozinho escondia o
  // resultado justamente quando o usuario ia conferir o que falhou.
  if(Standalone.painelPct)Standalone.painelPct.textContent='100%';
  Standalone.currentLabel='';
  const card=el('div',undefined,'card');
  card.append(el('h2',ok?tr('Envio concluído'):tr('Envio interrompido')));
  // "Enviados: 0/0" nao dizia nada: quando o pedido foi recusado antes de sair,
  // o cartao mostra o motivo (que antes ia so para o toast e desaparecia).
  if(!ok&&total===0&&erro)card.append(el('p',String(erro),'muted'));
  else if(total>0)card.append(el('p',tr('Enviados: ')+enviados+'/'+total,'muted'));
  else card.append(el('p',tr('Nenhum envio realizado.'),'muted'));
  // O card guarda so o resumo. Erro mora no toast do topo (mesmo padrao do aviso
  // de API conectada): inline ele ficava preso na tela depois de remover a tarefa.
  const falhou=[];
  if(erro)falhou.push(erro);
  list.slice(0,20).forEach(f=>falhou.push((f.label?f.label+': ':'')+(f.erro||'')));
  Standalone.progresso=null;Standalone.resultado=card;renderStandalone();
  if(falhou.length)toast(falhou.slice(0,3).join(' · '),'erro');
  else if(!ok)toast(tr('Envio interrompido'),'erro');
}
/**
 * Le o JSON de UMA consulta e devolve uma FRASE para o usuario.
 *
 * Cada item chega como {"<TIPO>":"<json da API>"}, e o JSON muda conforme o tipo:
 * avatar devolve {url,...}, agenda devolve contagens, mensagens temporarias
 * devolvem {conversas,timer_seconds}. Antes, todo tipo desconhecido caia no mesmo
 * rotulo ("Fotos removidas"), e a tarefa de mensagens temporarias aparecia com o
 * JSON cru embaixo desse titulo (relato 19:25).
 *
 * Devolve {titulo, texto} sempre; e {extra} quando ha fotos para mostrar.
 */
const QUERY_TITLE={
  OBTER_AVATAR:'Obter avatar',
  ADICIONAR_AVATAR_AGENDA:'Atualizar fotos da agenda',
  REMOVER_AVATAR_AGENDA:'Remover fotos da agenda',
  CRIAR_GRUPO:'Criar grupo',GERENCIAR_ADMIN:'Tornar administradores',
  GRUPO_IMAGEM:'Alterar avatar do grupo',GRUPO_NOME:'Alterar nome do grupo',
  GRUPO_ANUNCIO:'Modo anúncio do grupo',GRUPO_RESTRICAO:'Restrição do grupo',
  GRUPO_TOPICO:'Tópico do grupo',GRUPO_SAIR:'Eliminar grupos',
  PERFIL_NOME:'Alterar nome do perfil',
  MARCAR_LIDA:'Marcar como lida',
  FIXAR_CONVERSA:'Fixar conversa',
  MENSAGEM_TEMPORARIA:'Mensagens temporárias'};
/** "7 dias" / "24 horas" / "90 dias" — o valor que o usuario escolheu na tarefa. */
function duracaoTemporaria(segundos){
  const s=Number(segundos);
  if(s===0)return tr('desligadas');
  if(s===86400)return tr('24 horas');
  if(s===604800)return tr('7 dias');
  if(s===7776000)return tr('90 dias');
  return s+' s';
}
function summaryQuery(type,bruto){
  let datas=null;try{datas=JSON.parse(bruto)}catch(e){}
  const title=QUERY_TITLE[type]?tr(QUERY_TITLE[type]):tr(TYPE_LABELS[type]||type);
  if(!datas||typeof datas!=='object')return {title:title,text:String(bruto||'').slice(0,400)};
  if(type==='OBTER_AVATAR'){
    // Vários contatos/grupos: a lista vem em {avatares:[...]}.
    if(Array.isArray(datas.avatars)){
      const list=datas.avatars.map(d=>{
        const url=String(d.url||'');
        return {url:url,local:String(d.local_url||''),id:String(d.local_id||''),file:String(d.file||''),
          numero:String(d.numero||''),type:String(d.type||''),target:String(d.target||'')};
      });
      const photo=list.filter(x=>x.url).length;
      return {title:title,extra:list,text:photo+'/'+list.length+' '+tr('fotos encontradas.')};
    }
    const url=String(datas.url||'');
    // local_url e a foto ja baixada pelo app (consulta.wca.invalid). O WebView nao
    // alcanca a API em 127.0.0.1: sem ela a foto nao aparecia de jeito nenhum.
    const local=String(datas.local_url||'');
    const id=String(datas.local_id||'');
    const file=String(datas.file||'');
    const numero=String(datas.numero||'');
    // tipo diz se o alvo e contato ou grupo (o Android manda nas consultas por lista).
    const targetType=String(datas.type||'');
    // alvo e o JID completo (contato ou grupo): com ele a tela acha o NOME no catalogo.
    const target=String(datas.target||'');
    return {title:title,url:url,local:local,id:id,file:file,numero:numero,type:targetType,target:target,
      text:url?(file?tr('Foto salva em ')+file:tr('Foto encontrada.')):tr('Este número não tem foto visível.')};
  }
  if(type==='ADICIONAR_AVATAR_AGENDA'){
    return {title:title,text:tr('Contatos: ')+(datas.total_contatos??'?')+' · '+tr('atualizados: ')+(dados.atualizados??0)
      +' · '+tr('já tinham foto: ')+(datas.pulados??0)+' · '+tr('sem foto no WhatsApp: ')+(datas.sem_foto??0)};
  }
  if(type==='REMOVER_AVATAR_AGENDA'){
    return {title:title,text:tr('Fotos removidas: ')+(datas.removidos??0)+(datas.falhas?(' · '+tr('falhas: ')+datas.falhas):'')};
  }
  /* ---- conversas: mensagens temporarias e fixar ---- */
  if(type==='MENSAGEM_TEMPORARIA'){
    const n=Array.isArray(datas.conversas)?datas.conversas.length:0;
    const dur=duracaoTemporaria(datas.timer_seconds);
    return {title:title,text:n
      ? (n===1?tr('Conversa alterada: '):tr('Conversas alteradas: ')+n+' · ')+dur
      : tr('Nenhuma conversa alterada.')};
  }
  if(type==='FIXAR_CONVERSA'){
    const n=Array.isArray(datas.fixadas)?datas.fixadas.length:0;
    const action=datas.pinned?tr('Conversa fixada'):tr('Conversa desafixada');
    return {title:title,text:n?action+(n>1?' ('+n+')':''):tr('Nenhuma conversa alterada.')};
  }
  /* ---- grupos ---- */
  if(type==='CRIAR_GRUPO'){
    const admins=Array.isArray(datas.admins)?datas.admins.length:0;
    return {title:title,detail:(datas.nameText?datas.nameText+' · ':'')+String(datas.group||''),
      texto:tr('Participantes: ')+(datas.participantes??0)+' · '+tr('administradores: ')+admins,
      aviso:String(datas.aviso||''),group:String(datas.group||'')};
  }
  if(type==='GERENCIAR_ADMIN'){
    const admins=Array.isArray(datas.admins)?datas.admins:null;
    return {title:title,detail:String(datas.group||''),
      texto:admins?(admins.length+'/'+admins.length+' '+tr('promovidos')):tr('Administradores promovidos'),
      grupo:String(datas.grupo||'')};
  }
  if(type==='GRUPO_IMAGEM')return {title:title,text:datas.photo?tr('Foto do grupo alterada'):tr('Foto do grupo removida'),detail:String(datas.group||''),group:String(datas.group||'')};
  if(type==='GRUPO_NOME')return {title:title,text:tr('Nome do grupo alterado'),detail:(datas.nameText?datas.nameText+' · ':'')+String(datas.group||'')};
  if(type==='GRUPO_ANUNCIO')return {title:title,text:datas.announce?tr('Modo anúncio ativado'):tr('Modo anúncio desativado'),detail:String(datas.group||'')};
  if(type==='GRUPO_RESTRICAO')return {title:title,text:datas.locked?tr('Só administradores podem editar as informações do grupo.'):tr('Todos os participantes podem editar as informações do grupo.'),detail:String(datas.group||'')};
  if(type==='GRUPO_TOPICO'){
    const t=String(datas.topico||'');
    return {title:title,text:t?tr('Novo tópico: ')+'"'+t+'"':tr('Tópico do grupo removido.'),detail:String(datas.group||'')};
  }
  if(type==='GRUPO_SAIR'){
    const saiu=datas.saiu??0, total=datas.groups??0;
    return {title:title,text:tr('Saída dos grupos'),detail:saiu+'/'+total,warning:String(datas.warning||'')};
  }
  if(type==='PERFIL_NOME')return {title:title,text:tr('O nome do perfil agora é ')+(datas.perfil||'')+'.'};
  if(type==='MARCAR_LIDA'){
    const n=Array.isArray(datas.target)?datas.target.length:0;
    return {title:title,text:n?tr('Conversas marcadas como lidas: ')+n:tr('Nenhuma conversa marcada.')};
  }
  // Tipo sem frase propria: mostra o JSON curto como ultimo recurso, mas com o
  // titulo certo (nunca um rotulo de outra tarefa).
  return {title:title,text:String(bruto||'').slice(0,400)};
}
function sendQuery(json,falhas,tipoUnico){
  Standalone.fase='';let list=[];try{list=JSON.parse(falhas||'[]')}catch(e){}
  let query=[];try{query=JSON.parse(json||'{}').query||[]}catch(e){}
  if(Standalone.panelSummary)Standalone.panelSummary.textContent=tr(list.length?'Consulta com falhas':'Consulta concluída');
  Standalone.emConsulta=false;
  Standalone.currentLabel='';
  const warnings=[];
  const card=el('div',undefined,'card');
  card.append(el('h2',tr('Resultado das tarefas')));
  const avatars=[];
  // Uma caixa por TAREFA (nao por tipo): o titulo e' o da propria tarefa e embaixo
  // aparece a frase com o que a API devolveu. Fotos (avatar) ficam juntas no fim,
  // para a tarefa de avatar nao perder a galeria.
  query.forEach(c=>{
    Object.keys(c).forEach(type=>{
      const r=summaryQuery(type,c[type]);
      if(type==='OBTER_AVATAR'){
        // Um alvo devolve uma foto; varios devolvem {avatares:[...]}. Antes so o
        // primeiro formato aparecia e os contatos escolhidos ficavam invisiveis.
        const photoList=Array.isArray(r.extra)?r.extra:[r];
        photoList.forEach(um=>{
          const photo=um.local||um.url;   // local primeiro: o WebView nao abre 127.0.0.1
          avatars.push({numero:um.numero||'',target:um.target||'',url:photo,remota:um.url||'',local:um.local||'',id:um.id||'',file:um.file||'',type:um.type||''});
        });
        const box=el('div',undefined,'query-saida');
        box.append(el('strong',r.title),el('p',r.text,'muted'));
        card.append(box);
        warnings.push(r.title+': '+r.text);
        return
      }
      // Depois de trocar a foto do grupo, o quadro "Foto atual do grupo" precisa
      // buscar de novo: sem isto a tela seguia mostrando a foto velha.
      if(type==='GRUPO_IMAGEM'&&r.group){
        delete photoGroup[r.group];delete requestGroup[r.group];
        if(typeof pedirPhotoGroup==='function')setTimeout(()=>pedirPhotoGroup(r.group),600);
      }
      const box=el('div',undefined,'query-saida');
      box.append(el('strong',r.title));
      // detalhe = identificador (grupo/conversa): fica discreto, acima da frase.
      if(r.detail)box.append(el('p',r.detail,'muted'));
      box.append(el('p',r.text,'muted'));
      if(r.warning)box.append(el('p',r.warning,'notice'));
      card.append(box);
      warnings.push(r.title+(r.text?': '+r.text:''));
    });
  });
  if(avatars.length){
    // A foto ABRE na tela, como uma imagem escolhida no WhatsApp. Baixar virou opcao
    // do visualizador, nao a unica saida da consulta.
    const row=el('div',undefined,'avatar-row');
    avatars.forEach((av,i)=>{
      const photo=button('',()=>openAvatar(av),'avatar-item');
      photo.type='button';
      photo.setAttribute('aria-label',tr('Ver a foto')+(av.numero?' de '+av.numero:''));
      if(av.url){
        const img=el('img',undefined,'query-avatar');img.alt=photo.getAttribute('aria-label');img.src=av.url;
        photo.append(img);
      }else{
        const empty=el('span',undefined,'avatar-empty');
        empty.append(el('b','?'),el('small','sem foto'));
        photo.append(empty);
      }
      // O rotulo embaixo da foto e sempre o alvo (contato ou grupo). O circulo com
      // "?" ja diz que nao ha foto; trocar o rotulo por "sem foto visivel" escondia
      // QUAL contato/grupo falhou quando a consulta tinha varios.
      const nameTarget=(av.target&&typeof targetLabel==='function')?targetLabel(av.target):'';
      const labelTarget=nameTarget||(av.type==='group'?tr('grupo')+' '+av.numero:av.numero);
      const legenda=el('small',labelTarget||tr('sem foto visível'));
      if(av.target)legenda.title=av.target;
      photo.append(legenda);
      row.append(photo);
      warnings.push(tr('Avatar')+(av.numero?' '+av.numero:'')+': '+(av.url?tr('foto encontrada.'):tr('sem foto visível.')));
    });
    card.append(row);
    // Toque/Enter abre em tela cheia; um aviso discreto explica que a foto e grande.
    card.append(el('p',tr('Toque na foto para ver grande.')+(avatars.some(a=>a.url)?tr(' Na tela cheia você pode salvar em Download.'):''),'muted'));
  }
  if(!query.length&&!list.length)card.append(el('p',tr('A consulta não devolveu dados.'),'muted'));
  Standalone.progresso=null;Standalone.resultado=card;renderStandalone();
  // Sem foto nao ha o que ver: abre so quando alguma consulta trouxe imagem. Uma
  // consulta com VARIOS contatos nao abre a primeira foto sozinha: o resultado fica
  // na tela (uma foto por contato) e o usuario toca na que quiser ver grande.
  const photo=avatars.filter(av=>av.url);
  if(avatars.length===1&&photo.length===1)openAvatar(photo[0]);
  if(list.length)toast(tr('Consulta falhou: ')+list[0].erro,'erro');
  else if(warnings.length)toast(warnings.join(' · '),'ok');
}
/**
 * Salva a foto da consulta em Download. A ponte grava os bytes que o app ja baixou:
 * o WebView nao tem download e nao alcanca a API. Sem a ponte (navegador comum),
 * abre a imagem em outra aba como ultimo recurso.
 */
function savePhotoQuery(av){
  const bridge=window.AvulsoBridge;
  if(bridge&&bridge.saveAvatar&&av.id){
    let nameText='';try{nameText=bridge.saveAvatar(av.numero||'',av.id||'',av.remota||'')||''}catch(e){nameText=''}
    if(nameText){
      av.file=nameText;
      // O botao da tela cheia passa a oferecer baixar de novo.
      document.querySelectorAll('.image-view-overlay button, .avatar-dialog button').forEach(function(b){
        if(/'SALVAR EM DOWNLOAD'/.test(b.textContent))b.textContent=tr('BAIXAR DE NOVO');
      });
      toast(tr('Foto salva em Download: ')+nameText,'ok');
      return true
    }
    toast(tr('Não foi possível salvar a foto em Download.'),'erro');
    return false
  }
  if(av.remota||av.url){
    toast(tr('Não foi possível salvar a foto em Download.'),'erro');
    return false
  }
  return false
}
/** Tela cheia da foto da consulta: fechar, salvar em Download e baixar de novo. */
function openAvatar(av){
  if(document.querySelector('.avatar-overlay'))return;
  // O editor ja tem um visualizador de imagem (image-view-overlay). Se ele existir,
  // a foto da consulta entra nele: uma janela so para todas as imagens do app.
  if(typeof window.openQueryImage==='function'){
    window.openQueryImage({...av,download:function(){savePhotoQuery(av)}});
    return
  }
  const background=el('div',undefined,'avatar-overlay'),box=el('div',undefined,'avatar-dialog');
  box.setAttribute('role','dialog');box.setAttribute('aria-modal','true');
  box.setAttribute('aria-label',tr('Foto do perfil'));box.dataset.numero=av.numero||'';
  const head=el('div',undefined,'gallery-head');
  head.append(el('h2',av.numero?tr('Foto do perfil')+' · '+av.numero:tr('Foto do perfil')));
  const fechar=button(tr('FECHAR'),()=>closeWindow(background));head.append(fechar);
  box.append(head);
  if(av.url){
    const img=el('img',undefined,'avatar-grande');img.alt=tr('Foto do perfil')+(av.numero?' '+av.numero:'');img.src=av.url;
    box.append(img);
  }else{
    box.append(el('p',tr('Este número não tem foto visível no WhatsApp.'),'muted'));
  }
  const actions=el('div',undefined,'catalog-actions');
  if(av.file)actions.append(el('p',tr('Salva em Download como ')+av.file,'muted'));
  const download=button(av.file?tr('BAIXAR DE NOVO'):tr('SALVAR EM DOWNLOAD'),()=>{
    savePhotoQuery(av);
    download.textContent=tr('BAIXAR DE NOVO');
  },'primary');
  actions.append(download);
  box.append(actions);
  background.append(box);
  background.addEventListener('click',ev=>{if(ev.target===background)closeWindow(background)});
  document.body.append(background);
  animateEntry(background,'janela');
}

function loadAccount(list){
  // A ponte do Android manda uma string JSON; a versao do editor (acima) tambem.
  // Aceitar as duas formas evita a lista chegar vazia e a tela dizer "Nenhuma conta conectada".
  let recebidas=list;
  if(typeof recebidas==='string'){try{recebidas=JSON.parse(recebidas)}catch(e){recebidas=[]}}
  const signature=JSON.stringify(recebidas||[]);
  const mudou=signature!==Standalone.assinaturaContas;
  Standalone.assinaturaContas=signature;
  Standalone.contas=Array.isArray(recebidas)?recebidas:[];
  Standalone.accountsState='pronto';
  // Sem conta escolhida, marca a principal (ou a primeira): e a que o envio vai usar.
  if(!Standalone.contas.some(c=>c.dispositivo===Standalone.dispositivo)){
    const chosen=Standalone.contas.find(c=>c.main)||Standalone.contas.find(c=>c.state==='CONECTADO')||Standalone.contas[0];
    Standalone.dispositivo=chosen?chosen.dispositivo:'';Standalone.account=chosen?chosen.account:'';
  }
  // Lista vazia nao e resposta final: com o nucleo subindo, a API devolve "sem contas" por
  // alguns segundos. Antes isso parava o ciclo e a tela ficava em "Nenhuma conta conectada"
  // ate sair e voltar. Agora continua tentando enquanto estiver vazio.
  Standalone.accountsState='pronto';
  if(Standalone.contas.length){Standalone.tentativas=0;clearTimeout(Standalone.timerContas);Standalone.timerContas=null}
  else repeatAccountStandalone();
  if(!Standalone.dispositivo&&Standalone.contas.length){const c=Standalone.contas.find(x=>x.main)||Standalone.contas[0];Standalone.dispositivo=c.dispositivo;Standalone.account=c.account}
  // Lista igual a anterior: nao redesenha. O ciclo de 5 s redezenhava a aba inteira
  // a cada resposta e a tela piscava, parecendo que algo estava sendo recarregado.
  if(mudou||!Standalone.desenhou)renderStandalone();
}
function errorAccount(){Standalone.accountsState='erro';renderStandalone();repeatAccountStandalone()}
function repeatAccountStandalone(){
  if(Standalone.timerContas)return;
  if(Standalone.tentativas>=20)return;
  if(!window.AvulsoBridge||!window.AvulsoBridge.loadAccount)return;
  Standalone.tentativas=(Standalone.tentativas||0)+1;
  // Espera cresce um pouco (1,5s ate 4s) para nao martelar a API enquanto ela sobe.
  const atraso=Math.min(4000,1500+Standalone.tentativas*250);
  Standalone.timerContas=setTimeout(()=>{
    Standalone.timerContas=null;
    if(!window.AvulsoBridge)return;
    // Se o usuario esta no seletor, nao redesenha a aba: so busca.
    window.AvulsoBridge.loadAccount();
  },atraso);
}
function mediaRecebidas(list,msg){
  let items=[];try{items=JSON.parse(list||'[]')}catch(e){}
  // Foto do GRUPO: uma imagem, guardada em conteudo. A miniatura volta pela ponte
  // (avatarGroupReceived com o terceiro argumento) e aparece no proprio painel.
  if(pendingPhoto){
    const a=pendingPhoto;pendingPhoto=null;
    const token=items.length?String(items[0]):'';
    if(token){
      a.content=token;a.removedPhoto=false;
      // Tarefa de foto do grupo nao usa midia de envio: o que sobrar de outra
      // tarefa (taskImage) fazia o envio repetir a mesma imagem antiga.
      delete a.taskImage;delete a.midia;
      const jid=(a.target&&a.target[0])||'';
      miniaturasGroup[jid]=miniaturasGroup[jid]||{};
      const bridge=(typeof bridgeStandalone==='function'&&bridgeStandalone())||window.AvulsoBridge||window.FluxosBridge;
      if(bridge&&bridge.miniaturaGroup&&jid)try{bridge.miniaturaGroup(jid,token)}catch(e){}
      else if(bridge&&bridge.miniatura)try{bridge.miniatura(token)}catch(e){}
      revalidarGroup(a);
    }
    if(msg)warning(msg);
    renderStandalone();
    return
  }
  if(pending){
    const a=pending;
    // GRUPO_IMAGEM le `conteudo`; cair aqui gravaria em taskImage e a foto
    // escolhida se perderia (a tela nunca mudava da primeira imagem).
    if(a&&a.type==='GRUPO_IMAGEM'){if(items.length){a.content=String(items[0])}pending=null;if(msg)warning(msg);renderStandalone();return}
    // Imagem do CABECALHO dos botoes interativos: guarda em mediaButtons. Sem este
    // ramo o token caia no generico abaixo e ia para `conteudo`, trocando o texto
    // da mensagem pelo codigo da imagem (e a foto nunca aparecia no envio).
    if(a&&(a.type==='BOTOES_INTERATIVOS'||a.type==='PIX_CARD')){
      if(items.length)a.mediaButtons=String(items[0]);
      pending=null;if(msg)warning(msg);renderStandalone();return
    }
    // Carrossel: ate 10 imagens, cada uma com o proprio titulo.
    if(a&&a.type==='CARROSSEL'){
      const list=String(a.carrosselImagens||'').split(',').map(x=>x.trim()).filter(Boolean);
      if(!Array.isArray(a.carrosselTitulos))a.carrosselTitulos=[];
      for(const token of items){
        if(list.length<10){list.push(String(token));a.carrosselTitulos.push('')}
      }
      a.carrosselImagens=list.join(',');
      pending=null;if(msg)warning(msg);renderStandalone();return
    }
    // Chamada: o arquivo e' o audio que vai TOCAR durante a chamada, nao uma midia a
    // enviar. Vai direto em `conteudo`, sem lista nem legenda.
    if(a&&a.type==='CHAMADA'){if(items.length)a.content=String(items[0]);pending=null;if(msg)warning(msg);renderStandalone();return}
    const key=a.type==='IMAGEM'?'taskImage':a.type==='VIDEO'?'taskVideo':a.type==='AUDIO'?'taskAudio':'taskDocument';
    const nameText=a.type==='IMAGEM'?'imagens':a.type==='VIDEO'?'videos':a.type==='AUDIO'?'audios':'documentos';
    a[key]=a[key]||{legenda:'',visualizacaoUnica:false,comprimir:false};
    a[key][nameText]=(a[key][nameText]||[]).concat(items.map(id=>({token:id,legenda:''})));
    if(items.length)a.content=a[key][nameText][0].token;
    pending=null}
  if(msg)warning(msg);
  renderStandalone();
}
function backEditor(){if(openFunctionTask){closeScreenFunction();return true}return false}
function save(){}
/**
 * A aba desenha de novo depois de qualquer mudanca. Resultado e progresso pertencem
 * a lista que os gerou: se a lista ficou vazia (usuario removeu as tarefas), nao ha
 * por que continuar mostrando "Tipo não suportado" ou "Envio interrompido".
 */
function limparResultadoSeEmpty(){
  const actions=(currentFlow&&currentFlow.etapas&&currentFlow.etapas[0]&&currentFlow.etapas[0].actions)||[];
  // Durante o envio/consulta a lista de tarefas pode estar vazia de proposito
  // (a tarefa e montada no envio): nao apagar o progresso no meio.
  if(actions.length||Standalone.fase==='enviando')return;
  Standalone.resultado=null;Standalone.progresso=null;Standalone.panel=null;Standalone.panelList=null;Standalone.panelBar=null;
  Standalone.painelPct=null;Standalone.panelSummary=null;Standalone.panelFailed=false;Standalone.painelFeitas=0;Standalone.fase='';
}
function solicitarEditor(){}
function deleteProfile(){}
function toggleProfile(){}
function prepararNew(){$('app').replaceChildren();renderStandalone();return false}

// Chamado no fim de todo render da aba. Idempotente: nunca duplica cartoes.
/**
 * Foto ATUAL dos grupos ja consultados: `{jid: 'data:image/jpeg;base64,...'}`.
 * Vazio ("" ou ausente) = o grupo nao tem foto visivel. Consulta.segundos evita
 * pedir a mesma foto a cada redesenho.
 */
const photoGroup={};
const requestGroup={};
/** Miniaturas das imagens escolhidas para um grupo: `{jid: {token: 'data:...'}}`.
 *  A galeria devolve so o token; sem a miniatura o painel dizia "1 / 1" sem
 *  mostrar qual foto ia ser enviada. */
const miniaturasGroup={};
/** Tarefa de foto do grupo que esta esperando a galeria. Separada de `pendente`:
 *  o retorno de mediaRecebidas gravaria o token em taskImage, e a foto do
 *  grupo le `conteudo` (por isso a troca ficava presa na primeira imagem). */
let pendingPhoto=null;
/** Pede ao Android a miniatura de um token ja escolhido (reenvio salvo). */
function pedirMiniaturaGroup(jid,token){
  if(!/^[a-f0-9]{32}$/.test(String(token||'')))return;
  const p=(typeof bridgeStandalone==='function'&&bridgeStandalone())||window.AvulsoBridge||window.FluxosBridge;
  // A ponte especifica ja devolve a imagem no quadro certo (avatarGroupReceived);
  // a generica miniatura() so serve de reserva.
  if(p&&p.miniaturaGroup&&jid){try{p.miniaturaGroup(jid,token)}catch(e){return}}
  else if(p&&p.miniatura)try{p.miniatura(token)}catch(e){}
  // O Android devolve em miniaturaRecebida(token,base64): guarda para este grupo.
  if(!window.__fotoGrupoMiniatura){
    window.__fotoGrupoMiniatura=true;
    const anterior=window.miniaturaRecebida;
    window.miniaturaRecebida=function(tok,b64){
      if(typeof anterior==='function')anterior(tok,b64);
      const t=(currentFlow&&currentFlow.etapas&&currentFlow.etapas[0]&&currentFlow.etapas[0].actions||[])
        .find(a=>a&&a.type==='GRUPO_IMAGEM'&&String(a.content||'')===String(tok||''));
      if(t&&t.target&&t.target[0]){
        miniaturasGroup[t.target[0]]=miniaturasGroup[t.target[0]]||{};
        miniaturasGroup[t.target[0]][tok]='data:image/jpeg;base64,'+b64;
        document.querySelectorAll('img[data-photo-chosen]').forEach(img=>{
          if(img.dataset.chosenPhoto===t.target[0])img.src=miniaturasGroup[t.target[0]][tok];
        });
      }
    };
  }
}
/** Pede ao Android a foto atual do grupo (a WebView nao alcanca a API local). */
function pedirPhotoGroup(jid){
  if(!jid||!/@g\.us$/.test(jid))return;
  const p=(typeof bridgeStandalone==='function'&&bridgeStandalone())||window.AvulsoBridge||window.FluxosBridge;
  if(!p||!p.groupAvatar||!Standalone.dispositivo)return;
  const now=Date.now();
  if(requestGroup[jid]&&now-requestGroup[jid]<30000)return;
  requestGroup[jid]=now;
  try{p.groupAvatar(Standalone.dispositivo,jid)}catch(e){}
}
/** Resposta da ponte: guarda e redesenha so o quadro da foto. */
function avatarGroupReceived(jid,base64,chosen){
  if(!jid)return;
  // `escolhida` (opcional) e a miniatura da imagem que o usuario acabou de
  // escolher para este grupo: sem ela o painel so dizia "1 / 1".
  if(chosen&&/^[A-Za-z0-9+/=]+$/.test(String(chosen))){
    miniaturasGroup[jid]=miniaturasGroup[jid]||{};
    const task=taskPhoto(jid);
    if(task&&task.content)miniaturasGroup[jid][task.content]='data:image/jpeg;base64,'+chosen;
    else miniaturasGroup[jid].__ultima='data:image/jpeg;base64,'+chosen;
    document.querySelectorAll('img[data-photo-chosen]').forEach(img=>{
      if(img.dataset.chosenPhoto===jid)img.src=miniaturaGroup(jid,task?task.content:'');
      pintarChosen(img);
    });
    return
  }
  const valid=/^[A-Za-z0-9+/=]+$/.test(String(base64||''));
  photoGroup[jid]=valid&&base64?'data:image/jpeg;base64,'+base64:'';
  // Redesenha sem perder a rolagem: troca so os quadros que ja estao na tela.
  document.querySelectorAll('img[data-photo-group]').forEach(img=>{
    if(img.dataset.groupPhoto===jid){if(photoGroup[jid])img.src=photoGroup[jid];else img.removeAttribute('src')}
  });
  document.querySelectorAll('[data-photo-vazia]').forEach(no=>{
    if(no.dataset.emptyPhoto===jid)no.hidden=!!photoGroup[jid];
  });
  document.querySelectorAll('img[data-photo-group]').forEach(img=>{
    if(img.dataset.groupPhoto===jid)img.hidden=!photoGroup[jid];
  });
}
/** Existe foto atual guardada para o grupo (o quadro nao esta em "?"). */
function groupHasPhoto(jid){return !!photoGroup[jid]}
/** Esconde o vazio/pendente do quadro da NOVA foto quando a imagem chega. */
function pintarChosen(img){
  const quadro=img&&img.parentElement;
  if(!quadro)return;
  const pending=quadro.querySelector('.group-photo-pending');
  if(pending)pending.hidden=!!img.src&&img.src.indexOf('data:')===0;
  img.hidden=!img.src;
}
/** Mantem alvos e a lista de grupos em sincronia sem recarregar a tela inteira. */
function revalidarGroup(a){
  if(!a||!Array.isArray(a.target))a&&(a.target=[]);
  if(a&&a.type==='GRUPO_IMAGEM'){a.group=a.target[0]||'';a.groups=a.target.slice();}
  else if(a&&a.type!=='GRUPO_SAIR'){a.group=a.target[0]||'';}
  return a
}
/** Tarefa de foto do grupo que tem este jid escolhido (para achar o token certo). */
function taskPhoto(jid){
  const actions=(currentFlow&&currentFlow.etapas&&currentFlow.etapas[0]&&currentFlow.etapas[0].actions)||[];
  return actions.find(a=>a&&a.type==='GRUPO_IMAGEM'&&Array.isArray(a.target)&&a.target.indexOf(jid)>=0)||null
}
/** Miniatura da imagem escolhida para o grupo: a do token que esta na tarefa. */
function miniaturaGroup(jid,token){
  const m=miniaturasGroup[jid]||{};
  return m[String(token||'')]||m.__ultima||''
}
/** Quadro redondo com a foto atual do grupo (ou "?" quando ainda nao chegou/nao tem). */
function quadroPhotoGroup(jid){
  const box=el('div',undefined,'group-photo-current');
  const img=el('img',undefined,'group-photo-img');
  img.alt=tr('Foto atual do grupo');
  img.dataset.groupPhoto=jid;
  if(photoGroup[jid])img.src=photoGroup[jid];else img.hidden=true;
  const empty=el('span',undefined,'avatar-empty');
  empty.dataset.emptyPhoto=jid;
  empty.hidden=!!photoGroup[jid];
  empty.append(el('b','?'),el('small',tr('sem foto')));
  box.append(img,empty);
  return box;
}

/** Grupo que ja existe: foto, nome, modo anuncio e sair (eliminar).
 *  As tres primeiras agem num grupo por vez (seletor com limite 1); eliminar aceita
 *  varios. Sai na aba ENVIOS como as demais consultas, sem gatilho. */
/** Reescreve so o resumo do painel da tarefa (o <span> do cabecalho). */
function updateSummaryPanel(box,a){
  const det=box&&box.closest&&box.closest('.task-panel');
  const span=det&&det.querySelector('.task-summary .muted');
  if(span)span.textContent=taskSummary(a);
}
function groupExistingTask(box,a){
if(a.type==='GRUPO_IMAGEM'||a.type==='GRUPO_NOME'||a.type==='GRUPO_ANUNCIO'||a.type==='GRUPO_SAIR'||a.type==='GRUPO_RESTRICAO'||a.type==='GRUPO_TOPICO'){
  if(!Array.isArray(a.target))a.target=[];
  // Grupo escolhido antes de recarregar o rascunho continua valendo.
  if(!a.target.length&&Array.isArray(a.groups)&&a.groups.length)a.target=a.groups.slice();
  const chooseGroup=(limite)=>{
    const target=v=>{a.target=limite===1?v.slice(0,1):v.slice();if(limite===1)a.group=a.target[0]||'';
        // Grupo novo: busca a foto atual para o painel mostrar o que esta la.
        if(a.type==='GRUPO_IMAGEM')a.target.forEach(pedirPhotoGroup);
        pintar();};
    if(typeof openSelectorTarget==='function'&&typeof Standalone!=='undefined'&&Standalone&&Standalone.dispositivo){
      openSelectorTarget(a.target.slice(),target,['groups'],limite);return
    }
    openSelector(a.target.slice(),['groups'],limite,target);
  };
  const list=el('div',undefined,'participant-list');
  const pintar=()=>{
    list.replaceChildren();
    if(!a.target.length)list.append(el('p',tr('Nenhum grupo escolhido.'),'muted'));
    a.target.forEach(function(jid){
      const row=el('div',undefined,'participante-row');
      const info=el('span',undefined,'participante-info');
      const nameText=(typeof targetLabel==='function'&&targetLabel(jid))||'';
      info.append(el('strong',nameText||jid),el('small',jid));
      const rem=button('×',()=>{a.target=a.target.filter(x=>x!==jid);if(a.type!=='GRUPO_SAIR')a.group=a.target[0]||'';pintar()},'danger participante-remove');
      rem.setAttribute('aria-label',tr('Remover grupo')+' '+(nameText||jid));
      row.append(info,rem);list.append(row);
    });
  };
  const labelButton=()=>{
    if(a.type==='GRUPO_SAIR')return tr('ESCOLHER GRUPOS');
    return tr(a.target.length?'TROCAR GRUPO':'ESCOLHER GRUPO');
  };
  // O botao precisa dizer o texto certo depois de cada escolha; recriar e mais
  // simples que manter referencia e trocar o rotulo.
  const areaButton=el('div');
  const renderButton=()=>{
    areaButton.replaceChildren(button(labelButton(),()=>chooseGroup(a.type==='GRUPO_SAIR'?100:1)));
  };
  const enveloparPintar=()=>{renderButton();pintar()};
  renderButton();pintar();
  box.append(areaButton,list);

  if(a.type==='GRUPO_IMAGEM'){
    box.append(el('p',tr('Troca a foto do grupo ou deixa o grupo sem foto. Escolha um grupo por vez.'),'muted'));
    // Foto ATUAL do grupo escolhido: sem isso o usuario trocava no escuro.
    if(a.target.length){
      const currentFlow=el('div',undefined,'group-photo-row');
      const text=el('div',undefined,'group-photo-text');
      const nameText=(typeof targetLabel==='function'&&targetLabel(a.target[0]))||a.target[0];
      text.append(el('strong',tr('Foto atual do grupo')),el('small',nameText,undefined));
      currentFlow.append(quadroPhotoGroup(a.target[0]),text);
      box.append(currentFlow);
      pedirPhotoGroup(a.target[0]);
    }
    // A foto do grupo e UMA imagem: nada de galeria nem de token na tela.
    const chosen=String(a.content||'');
    // A imagem escolhida aparece AQUI, na propria tarefa: antes a tela dizia so
    // "1 / 1" e o usuario nao via qual foto ia ser enviada.
    if(chosen){
      const target=a.target[0]||'';
      // ANTES -> DEPOIS, lado a lado: a foto de hoje e a que vai entrar. Antes a
      // imagem escolhida aparecia solta embaixo, sem relacao com a atual.
      const comparison=el('div',undefined,'group-photo-troca');
      const antes=el('div',undefined,'group-photo-column');
      antes.append(el('small',tr('Foto atual'),'group-photo-label'),quadroPhotoGroup(target));
      const seta=el('span','→','group-photo-seta');
      seta.setAttribute('aria-hidden','true');
      const after=el('div',undefined,'group-photo-column');
      const image=el('img',undefined,'group-photo-img');
      image.alt=tr('Nova foto');
      image.dataset.chosenPhoto=target;
      const src=miniaturaGroup(target,chosen);
      if(src)image.src=src;
      else image.hidden=true;
      const quadroNew=el('div',undefined,'group-photo-current');
      const pendingNew=el('span','…','group-photo-pending');
      pendingNew.hidden=!!src;
      quadroNew.append(image,pendingNew);
      after.append(el('small',tr('Nova foto'),'group-photo-label'),quadroNew);
      comparison.append(antes,seta,after);
      box.append(comparison);
      // A ponte da aba manda a miniatura logo depois da escolha; aqui so falta
      // quando a tarefa veio de um envio salvo (a miniatura nao acompanha o rascunho).
      if(!src)pedirMiniaturaGroup(target,chosen);
    }
    box.append(el('p',chosen?tr('Imagem escolhida')+' · 1 / 1':tr('Nenhuma imagem escolhida'),'muted'));
    const row=el('div',undefined,'send-action');
    const choose=button(tr(a.content?'TROCAR IMAGEM':'ESCOLHER IMAGEM'),()=>{
      if(!a.target.length){warning(tr('Escolha o grupo antes da imagem.'));return}
      // A foto do grupo NAO pode usar a pendencia generica: aquele retorno grava
      // em taskImage e o token nunca chegava em `conteudo`, entao trocar a foto
      // de novo ficava preso na primeira imagem ate reabrir o app.
      pendingPhoto=a;
      const bridge=(typeof bridgeStandalone==='function'&&bridgeStandalone())||window.AvulsoBridge||window.FluxosBridge;
      if(bridge&&bridge.chooseMedia)bridge.chooseMedia('IMAGEM');
      else warning(tr('Não foi possível abrir a galeria.'));
    });
    // Remover a foto e uma TAREFA: troca a imagem ou deixa o grupo 'sem foto'.
    // Recarregar a tela aqui apagava o resto do que estava montado.
    const remove=button(tr('REMOVER FOTO'),()=>{a.content='';a.removedPhoto=true;revalidarGroup(a);renderStandalone()},'danger');
    row.append(choose,remove);
    box.append(row);
    const explicacao=a.content?tr('A foto será trocada pela imagem escolhida.')
      :(a.removedPhoto?tr('A foto do grupo será removida.'):tr('Sem imagem, tocar em ENVIAR AGORA remove a foto do grupo.'));
    box.append(el('p',explicacao,'muted'));
  }
  if(a.type==='GRUPO_NOME'){
    box.append(el('p',tr('Troca o nome do grupo escolhido. Escolha um grupo por vez.'),'muted'));
    const field=bind(a,'content',input(box,tr('Novo nome do grupo'),a.content||'',v=>{
      a.content=String(v||'').slice(0,100);updateSummaryPanel(box,a)},false));
    field.setAttribute('maxlength','100');
  }
  if(a.type==='GRUPO_RESTRICAO'){
    box.append(el('p',tr('Bloqueada: só administradores mudam nome, foto e descrição. Desbloqueada: todos os participantes podem editar. Escolha um grupo por vez.'),'muted'));
    if(!a.content)a.content='1';
    const sectionRestricao=el('div',undefined,'loc-mode');
    [['1',tr('Bloquear a edição')],['0',tr('Liberar a edição')]].forEach(function(par){
      const b=button(par[1],()=>{a.content=par[0];render()},a.content===par[0]?'primary':'');
      b.setAttribute('aria-pressed',String(a.content===par[0]));
      sectionRestricao.append(b);
    });
    box.append(sectionRestricao);
  }
  if(a.type==='GRUPO_TOPICO'){
    box.append(el('p',tr('A descrição aparece para todos os participantes. Deixe vazio para remover o tópico. Escolha um grupo por vez.'),'muted'));
    const fieldTopico=bind(a,'content',input(box,tr('Texto do tópico'),a.content||'',v=>{
      a.content=String(v||'').slice(0,512);updateSummaryPanel(box,a)},true));
    fieldTopico.setAttribute('maxlength','512');
    if(a.content)box.append(button(tr('REMOVER TÓPICO'),()=>{a.content='';render()}));
  }
  if(a.type==='GRUPO_ANUNCIO'){
    box.append(el('p',tr('No modo anúncio só os administradores podem falar no grupo. Escolha um grupo por vez.'),'muted'));
    const options=[['1',tr('Ativar o modo anúncio')],['0',tr('Desativar o modo anúncio')]];
    if(!a.content)a.content='1';
    const section=el('div',undefined,'loc-mode');
    options.forEach(function(par){
      const b=button(par[1],()=>{a.content=par[0];render()},a.content===par[0]?'primary':'');
      b.setAttribute('aria-pressed',String(a.content===par[0]));
      section.append(b);
    });
    box.append(section);
  }
  if(a.type==='GRUPO_SAIR'){
    // Sair remove o grupo (e a conversa) da conta. A API nao tem "apagar para todos":
    // se esta conta for a ultima participante, o grupo deixa de existir.
    box.append(el('p',tr('Sai dos grupos escolhidos: a conversa some da sua conta. Se você for o último participante, o grupo deixa de existir. Pode escolher vários.'),'muted'));
  }
  // Mantem alvos e a lista de grupos em sincronia quando o painel redesenha.
  if(typeof a.groups!=='object')a.groups=a.target;
  enveloparPintar();
}
}

/**
 * Painel de criar grupo / tornar administradores na aba ENVIOS. O gerador substitui o
 * ramo vazio do editor por uma chamada a esta funcao (o editor de perfis nao tem os
 * tiles, mas o patch precisa casar nos dois arquivos).
 */
function taskGroup(box,a){
  if(GROUP_TYPES.indexOf(a.type)>=0){groupExistingTask(box,a);return}
  if(a.type==='CRIAR_GRUPO'){
    box.append(el('p',tr('Cria um grupo novo com os participantes escolhidos. O primeiro entra como administrador; toque em ADM / NÃO ADM para mudar quem administra.'),'muted'));
    bind(a,'content',input(box,tr('Nome do grupo'),a.content||'',v=>a.content=String(v||'').slice(0,100),false));
    helpParticipant(box,a,true);
    return;
  }
  const cardGroup=el('div',undefined,'group-target');
  const pintarGroup=()=>{
    cardGroup.replaceChildren();
    if(!a.group){
      cardGroup.append(el('p',tr('Escolha o grupo que vai receber os administradores.'),'muted'));return
    }
    const currentName=targetLabel(a.group)||'';
    cardGroup.append(el('p',tr('Grupo escolhido'),'muted'),el('strong',currentName||a.group));
    if(currentName)cardGroup.append(el('small',a.group));
  };
  const chooseGroup=button(tr('ESCOLHER GRUPO'),()=>{
    const target=v=>{a.group=v&&v[0]?String(v[0]):'';pintarGroup();updateOptionParticipant(a,false)};
    if(typeof openSelectorTarget==='function'&&typeof Standalone!=='undefined'&&Standalone&&Standalone.dispositivo){
      openSelectorTarget(a.group?[a.group]:[],target,['groups']);return
    }
    openSelector(a.group?[a.group]:[],['groups'],1,target);
  });
  box.append(chooseGroup,cardGroup);
  pintarGroup();
  helpParticipant(box,a,false);
}

function completarStandalone(root){
  const area=root||$('app');
  area.querySelectorAll('[data-avulso]').forEach(x=>x.remove());
  limparResultadoSeEmpty();
  // Ordem da aba: conta, destinatarios, tarefas (desenhadas pelo render), envio.
  const account=el('div');account.dataset.avulso='account';
  renderAccountStandalone(account);
  const recipient=el('div');recipient.dataset.avulso='recipient';
  renderTarget(recipient);
  const send=el('div');send.dataset.avulso='send';
  renderSend(send);
  area.insertBefore(account,area.firstChild);
  area.insertBefore(recipient,account.nextSibling);
  area.append(send);
  // A aba foi redesenhada (fechou/abriu, voltou de outra tela): se havia um envio
  // rodando, a janela volta no ponto em que estava em vez de aparecer em 0%.
  if(window.AvulsoBridge&&typeof window.AvulsoBridge.retomarProgresso==='function'&&!Standalone.painelRetomado){
    Standalone.painelRetomado=true;
    try{window.AvulsoBridge.retomarProgresso()}catch(e){}
  }
}
// A aba avulsa usa AvulsoBridge; o codigo herdado do editor procura FluxosBridge.
// Sem este apelido, botoes como "SELECIONAR ARQUIVOS" nao faziam nada.
function bridgeStandalone(){return window.AvulsoBridge||null}
(function turnOnBridgeStandalone(){
  if(!window.AvulsoBridge)return;
  // Nao sobrescreve uma ponte real do editor, se houver.
  if(window.FluxosBridge===window.AvulsoBridge)return;
  if(window.FluxosBridge&&window.FluxosBridge!==window.AvulsoBridge)return;
  try{window.FluxosBridge=window.AvulsoBridge}catch(e){}
})();
const TYPE_LABELS={TEXTO:'Texto',IMAGEM:'Imagem',VIDEO:'Vídeo',AUDIO:'Áudio',DOCUMENTO:'Arquivo',
  ENQUETE:'Enquete',LINK:'Link',LOCALIZACAO:'Localização',APAGAR:'Apagar mensagem',
  APAGAR_STATUS:'Apagar status',APAGAR_STATUS_ID:'Apagar status por ID',
  STATUS_TEXTO:'Status de texto',STATUS_IMAGEM:'Status com imagem',STATUS_VIDEO:'Status com vídeo',
  RESPONDER_STATUS:'Responder ao status',OBTER_AVATAR:'Obter avatar',
  ADICIONAR_AVATAR_AGENDA:'Atualizar fotos da agenda',REMOVER_AVATAR_AGENDA:'Remover fotos da agenda',
  CRIAR_GRUPO:'Criar grupo',GERENCIAR_ADMIN:'Tornar administradores',
  GRUPO_IMAGEM:'Alterar avatar do grupo',GRUPO_NOME:'Alterar nome do grupo',
  GRUPO_ANUNCIO:'Modo anúncio do grupo',GRUPO_SAIR:'Eliminar grupos',GRUPO_RESTRICAO:'Restrição do grupo',GRUPO_TOPICO:'Tópico do grupo',
  PERFIL_NOME:'Alterar nome do perfil',MARCAR_LIDA:'Marcar como lida',
  FIXAR_CONVERSA:'Fixar conversa',MENSAGEM_TEMPORARIA:'Mensagens temporárias',CHAMADA:'Realizar chamada'};
function taskSummary(a){
  const t=a.taskText||{};
  if(a.type==='TEXTO')return (a.content||'').slice(0,60);
  if(a.type==='IMAGEM'||a.type==='VIDEO'||a.type==='AUDIO'||a.type==='DOCUMENTO'){
    const md=a.taskImage||a.taskVideo||a.taskAudio||a.taskDocument||{};
    const key=a.type==='IMAGEM'?'imagens':a.type==='VIDEO'?'videos':a.type==='AUDIO'?'audios':'documentos';
    const n=Array.isArray(md[key])&&md[key].length?md[key].length:(a.content?1:0);
    const nameText=a.type==='IMAGEM'?(n>1?'imagens':'image'):a.type==='VIDEO'?(n>1?'vídeos':'vídeo'):
      a.type==='AUDIO'?(n>1?'áudios':'áudio'):(n>1?'arquivos':'file');
    return n?(n+' '+tr(nameText)):tr('Nenhuma mídia');
  }
  if(a.type==='STATUS_TEXTO'||a.type==='RESPONDER_STATUS')return (a.content||'').slice(0,60);
  if(a.type==='STATUS_IMAGEM'||a.type==='STATUS_VIDEO'){
    const md=a.taskImage||a.taskVideo||{};
    return (md.legenda||'').slice(0,60)||(a.content?'1 mídia':'Nenhuma mídia');
  }
  if(a.type==='CHAMADA'){const parts=[a.content?tr('Áudio selecionado'):tr('Nenhum áudio selecionado')];
    if(a.callAudioUrl)parts.push(tr('URL do áudio'));if(a.callDuration)parts.push(a.callDuration+' s');return parts.join(' · ')}
  if(a.type==='LINK')return (a.content||'').slice(0,60);
  if(a.type==='ENQUETE')return (a.content||'').slice(0,60);
  if(a.type==='LOCALIZACAO')return tr(a.localizacao&&a.localizacao.atual?'Localização atual':'Localização fixa');
  if(a.type==='OBTER_AVATAR'){
    const quantos=(a.selectedAvatars||a.target||[]).length;
    if(a.content)return (a.content||'').slice(0,40)+(quantos?' + '+quantos:'');
    return quantos?quantos+' '+tr(quantos===1?'contato ou grupo':'contatos ou grupos'):tr('Escolha o número ou os contatos');}
  if(a.type==='ADICIONAR_AVATAR_AGENDA')return tr(a.content==='SO_SEM_FOTO'?'Só os contatos sem foto':'Todos os contatos');
  if(a.type==='REMOVER_AVATAR_AGENDA')return tr('Apaga as fotos da agenda');
  if(a.type==='PERFIL_NOME')return (a.content||'').slice(0,60)||tr('Nome do perfil');
  if(a.type==='MARCAR_LIDA'){
    const n=(a.target||a.selectedAvatars||[]).length;
    return (a.content||tr('A mensagem recebida'))+' · '+(n?n+' '+tr(n===1?'contato ou grupo':'contatos ou grupos'):tr('Escolha os contatos ou grupos'));}
  if(a.type==='CRIAR_GRUPO'){
    const n=(a.participantes||a.target||[]).length,adm=(a.admins||[]).length;
    return (a.content||tr('Sem nome'))+' · '+n+' '+tr(n===1?'participante':'participantes')+(adm?' · '+adm+' ADM':'');}
  if(a.type==='GERENCIAR_ADMIN'){
    const n=(a.participantes||[]).length;
    return (n?n+' '+tr(n===1?'administrador':'administradores'):tr('Escolha o grupo'))+(a.group?' · '+a.group:'');}
  if(a.type==='GRUPO_IMAGEM'){
    const group=(a.target||[])[0];
    const target=group?(targetLabel(group)||group):tr('Escolha o grupo');
    return (a.content?tr('Trocar a foto'):tr('Remover a foto'))+' · '+target;}
  if(a.type==='GRUPO_NOME'){
    // Enquanto o nome nao e digitado, o resumo mostra so o grupo escolhido.
    const nameText=String(a.content||'').trim(), group=a.target&&a.target.length?(targetLabel(a.target[0])||a.target[0]):'';
    return [nameText||tr('Sem nome'),group].filter(Boolean).join(' · ');}
  if(a.type==='GRUPO_ANUNCIO')return (a.content==='0'?tr('Desativar'):tr('Ativar'))+' · '+(targetLabel((a.target||[])[0])||tr('Escolha o grupo'));
  if(a.type==='GRUPO_SAIR'){
    const n=(a.target||[]).length;
    return n?n+' '+tr(n===1?'group':'groups'):tr('Escolha os grupos');}
  return (t.mensagem||'').slice(0,60);
}
/**
 * Depois de adicionar uma tarefa, garante que ela (a ultima) apareca aberta.
 * O render do editor nao reaplica a abertura no painel ja existente, entao o
 * painel novo ficava recolhido.
 */
function openLastTask(){
  const paineis=$('app').querySelectorAll('.task-panel');
  if(!paineis.length)return;
  const last=paineis[paineis.length-1];
  last.open=true;
  last.scrollIntoView&&last.scrollIntoView({block:'nearest'});
}
/**
 * Botao voltar do Android na aba ENVIOS: fecha o que esta por cima, de dentro
 * para fora, como um app normal. Devolve true quando fechou alguma coisa.
 */
window.standaloneBack=function(){
  // A tela de contatos/grupos NAO e overlay: openSelectorTarget() troca o #app
  // inteiro (render). Por isso ela nao aparecia no querySelector abaixo e o voltar
  // pulava direto para fechar a janela. O estado real esta na variavel `seletor`.
  if(typeof seletor!=='undefined'&&seletor){
    // Mesmo caminho do CANCELAR: descarta a selecao e volta para a aba ENVIOS.
    closeSelector(false);
    return true
  }
  const taskSelector=document.querySelector('.task-picker-overlay');
  if(taskSelector){
    // Mesmo caminho do CANCELAR: limpa o estado do seletor e redesenha a aba.
    if(typeof closeSelectorTask==='function')closeSelectorTask();
    else closeWindow(taskSelector);
    return true
  }
  const camadas=['.avatar-overlay','.gallery-overlay','.saved-overlay','.catalog-overlay','.progresso-overlay','.select-overlay','.exit-overlay','.map-overlay','.image-view-overlay','.remove-overlay'];
  for(const seletorCamada of camadas){
    const no=document.querySelector(seletorCamada);
    if(no){closeWindow(no);return true}
  }
  // 22/12 (pedido): a tela da funcao e' camada propria -- antes o voltar a ignorava
  // e fechava o ENVIOS inteiro; agora ela fecha primeiro e volta para a tarefa.
  if(typeof openFunctionTask!=='undefined'&&openFunctionTask){closeScreenFunction();return true}
  const aberto=document.querySelector('details.task-panel[open]');
  if(aberto){
    // Mesmo caminho do toque no cabecalho: recolhe e tira de openTasks,
    // senao o proximo desenho (ciclo de 5 s) reabriria a tarefa.
    aberto.open=false;
    aberto.dispatchEvent(new Event('toggle'));
    return true;
  }
  return false;
};
/**
 * Ha alguma tela/aba interna aberta na aba ENVIOS? Uma unica fonte para o Kotlin,
 * que antes repetia um querySelector e nao enxergava as telas que trocam o #app
 * (seletor de contatos, por exemplo).
 */
window.standaloneHasLayer=function(){
  try{
    if(typeof taskSelector!=='undefined'&&taskSelector)return true;
    if(typeof seletor!=='undefined'&&seletor)return true;
    // Durante a saida animada o estado ja e null, mas o cartao ainda esta na tela:
    // o voltar seguinte nao pode fechar o app no meio da animacao.
    if(document.querySelector('.picker-card'))return true;
    if(typeof galeria!=='undefined'&&galeria)return true;
    if(typeof openFunctionTask!=='undefined'&&openFunctionTask)return true;
  }catch(e){}
  return !!document.querySelector('.avatar-overlay,.task-picker-overlay,.gallery-overlay,.saved-overlay,.catalog-overlay,'+
    '.progresso-overlay,.select-overlay,.exit-overlay,.map-overlay,.image-view-overlay,.remove-overlay,'+
    '.picker-card,.function-screen,details.task-panel[open]');
};
/** O painel antigo marcava um dos cabecalhos como atalho de teclado (bug do editor). */
function limparShortcutSelector(){
  document.querySelectorAll('.task-panel[data-task-new]').forEach(function(p){p.removeAttribute('data-task-new')});
}
function renderStandalone(){
  if(!window.AvulsoBridge)return;
  const area=$('app');
  Standalone.desenhou=true;
  document.body.classList.add('tab-standalone');
  // O render() do editor troca dataset.modo para 'editor' logo depois; comparar
  // 'avulso' aqui dava sempre diferente e a animacao de entrada rodava a cada
  // redesenho (a cada 5 s o ciclo de contas), fazendo a tela piscar.
  if(!Standalone.animou){
    Standalone.animou=true;
    area.classList.remove('view-enter');
    void area.offsetWidth;
    area.classList.add('view-enter')
  }
  errorField=new WeakMap();
  if(seletor){render();return}
  // O render() do editor limpa #app e desenha o cartao de Tarefas. Os cartoes
  // avulsos entram depois e o de destinatarios vai para o topo.
  render();
  if(Standalone.openLast){Standalone.openLast=false;openLastTask()}
  limparShortcutSelector();
  // Abertura animada: por um instante depois de a aba abrir, todo cartao novo recebe
  // a animacao de entrada. Passado esse instante (o ciclo de contas redesenha a cada
  // 5 s) nada mais anima, então a tela nao fica piscando.
  if(!Standalone.abriuEm)Standalone.abriuEm=Date.now();
  if(Date.now()-Standalone.abriuEm<1800){
    Array.prototype.slice.call(area.querySelectorAll('.card')).forEach(function(card,order){
      if(card.classList.contains('standalone-enter'))return;
      card.classList.add('standalone-enter');
      card.style.animationDelay=(order*0.06)+'s';
    });
  }
}
renderStandalone();
window.AvulsoBridge.loadAccount();
