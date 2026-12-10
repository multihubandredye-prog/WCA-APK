
/* ===================== ABA DE TAREFAS AVULSAS =====================
   Reaproveita todo o editor (tiles, painéis, mídia, validação) e acrescenta:
   destinatários numa caixa unica (numeros e grupos), conta, intervalo e o disparo. */
window.abaAvulsa=true;
const AV={contas:[],conta:null,dispositivo:'',destinos:[],escolhidos:[],catalogo:{contatos:[],grupos:[]},
  carregandoCat:false,pedidosCat:{},fase:'',progresso:null,resultado:null,contasEstado:'carregando',tentativas:0,marcados:[],timerContas:null};
// Um "perfil" temporario em memoria: o editor inteiro funciona sobre ele, nada e salvo.
atual={id:'avulso',nome:'Tarefa avulsa',conta:'',dispositivo:'',ativo:true,origem:'INDIVIDUAL',tipoGatilho:'QUALQUER',
  gatilhos:[{tipo:'QUALQUER',texto:'',comparacao:'IGUAL',formatos:[]}],operadorGatilhos:'OU',etapas:[{id:'unica',acoes:[],opcoes:[]}],inicio:'unica'};
documento={versao:1,fluxos:[atual]};
// O #status herdado do editor fica oculto nesta aba (visibility:hidden), entao
// tudo que era "aviso" nunca aparecia. Agora vira toast na base da tela.
function aviso(msg,tipo){
  const s=$('status');if(s)s.textContent=msg||'';
  toast(msg,tipo);
}
let toastTimer=null,toastAtual=null;
function toast(msg,tipo){
  const texto=String(msg||'').trim();
  if(!texto)return;
  const corpo=tr(texto);
  if(toastAtual&&toastAtual.isConnected&&toastAtual.textContent===corpo){
    // Mesma mensagem repetida: so reinicia o relogio, sem piscar.
    clearTimeout(toastTimer);
  }else{
    if(toastAtual&&toastAtual.isConnected)toastAtual.remove();
    const no=el('div',undefined,'toast');
    no.setAttribute('role','status');
    no.setAttribute('aria-live','polite');
    if(tipo)no.dataset.tipo=tipo;
    no.textContent=corpo;
    document.body.append(no);
    toastAtual=no;
  }
  toastTimer=setTimeout(()=>{if(toastAtual){toastAtual.remove();toastAtual=null}},tipo==='erro'?6000:3200);
}
function normalizaDestino(v){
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
function rotuloDestino(jid){
  const doEditor=[...(catalogos[AV.dispositivo+':contatos']||[]),...(catalogos[AV.dispositivo+':grupos']||[])];
  const achado=[...doEditor,...(AV.catalogo.contatos||[]),...(AV.catalogo.grupos||[])].find(x=>x.jid===jid);
  return achado&&achado.nome?achado.nome:'';
}
function lerCaixa(){
  const bruto=$('destinos-caixa').value;
  const invalidos=[];
  for(const pedaco of bruto.split(/[\n,;]+/)){const t=pedaco.trim();if(!t)continue;const j=normalizaDestino(t);if(j)AV.destinos.push(j);else invalidos.push(t)}
  if(invalidos.length){aviso('Não reconheci: '+invalidos.slice(0,3).join(', ')+(invalidos.length>3?'…':'')+' Use número com DDD e código do país ou o JID do grupo.');return false}
  aviso('');return true;
}
function destinosFinais(){
  const mapa=new Map();
  for(const j of AV.destinos)mapa.set(j,{jid:j,rotulo:rotuloDestino(j)});
  for(const j of AV.escolhidos)mapa.set(j,{jid:j,rotulo:rotuloDestino(j)});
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
const DESTINOS_VISIVEIS=6;
function desenharDestinos(box){
  // Consulta (avatar/agenda) e status nao usam lista de destinatarios: mostrar a lista
  // "Quem vai receber" so confundia ("Envio sem destinatários" x "Obter avatar").
  if(naoUsaDestinos())return;
  const card=cartaoAvulso();
  card.append(el('h2',tr('Quem vai receber')));
  card.append(el('p',tr('Escolha os contatos e grupos da conta selecionada acima.'),'muted'));
  const finais=destinosFinais();
  // Marcados que sairam da lista nao podem continuar contando.
  AV.marcados=AV.marcados.filter(j=>finais.some(d=>d.jid===j));
  // Busca so' faz sentido quando ha' gente demais para ler de uma vez.
  const compacto=finais.length>DESTINOS_VISIVEIS;
  // Quem casa com a busca de agora (a funcao e' chamada de novo a cada tecla).
  const filtrar=()=>{
    const q=String(AV.filtroDestinos||'').trim().toLocaleLowerCase();
    return q?finais.filter(d=>((d.rotulo||'')+' '+d.jid).toLocaleLowerCase().includes(q)):finais;
  };
  let visiveis=filtrar();
  if(compacto){
    const campo=el('input');
    campo.type='search';
    campo.value=AV.filtroDestinos||'';
    campo.placeholder=tr('Buscar por nome ou número');
    campo.setAttribute('aria-label',tr('Buscar destinatário'));
    campo.oninput=()=>{
      AV.filtroDestinos=campo.value;
      const atualizar=AV.renderListaDestinos;
      if(atualizar)atualizar();
    };
    const faixa=el('div',undefined,'destinos-faixa');
    faixa.append(campo);
    card.append(faixa);
  }
  card.append(el('h3',tr('Lista')+' ('+finais.length+')'));
  if(finais.length){
    const removerMarcados=()=>{
      const alvo=new Set(AV.marcados);
      AV.destinos=AV.destinos.filter(x=>!alvo.has(x));
      AV.escolhidos=AV.escolhidos.filter(x=>!alvo.has(x));
      AV.marcados=[];desenharAvulso();
    };
    const todos=finais.length>0&&AV.marcados.length===finais.length;
    const barra=el('div',undefined,'destino-barra');
    const marcarTudo=el('label',undefined,'destino-marcar-tudo');
    const checkTudo=el('input');checkTudo.type='checkbox';checkTudo.checked=todos;
    checkTudo.setAttribute('aria-label',tr('Marcar todos os destinatários'));
    checkTudo.onchange=()=>{AV.marcados=checkTudo.checked?finais.map(d=>d.jid):[];desenharAvulso()};
    marcarTudo.append(checkTudo,document.createTextNode(tr(' Marcar todos')));
    barra.append(marcarTudo);
    if(AV.marcados.length){
      barra.append(button(tr('REMOVER')+' ('+AV.marcados.length+')',removerMarcados,'danger'));
    }
    card.append(barra);
    const lista=el('div',undefined,'destino-lista');
    // A caixa rola por dentro. Antes o "VER TODOS" ficava DENTRO dela: aparecia
    // cortado no fim da caixa e so' surgia arrastando a lista (print 22:25).
    const resumo=el('p',tr(''),'muted destino-resto');
    const acoesLista=el('div',undefined,'destino-acoes-lista');
    card.append(lista,resumo,acoesLista);
    // Quantos ficam a vista: com poucos, todos; com muitos, os 3 primeiros ate' abrir.
    const abertos=()=>!compacto||AV.destinosAbertos||(AV.filtroDestinos||'').trim();
    const desenhar=()=>{
      lista.replaceChildren();
      visiveis=filtrar();
      const mostrar=abertos()?visiveis:visiveis.slice(0,3);
      mostrar.forEach(d=>{
        const marcado=AV.marcados.includes(d.jid);
        const linha=el('label',undefined,'destino-linha'+(marcado?' marcado':''));
        const check=el('input');check.type='checkbox';check.checked=marcado;
        check.setAttribute('aria-label',tr('Selecionar')+' '+(d.rotulo||d.jid));
        check.onchange=()=>{
          if(check.checked){if(!AV.marcados.includes(d.jid))AV.marcados.push(d.jid)}
          else AV.marcados=AV.marcados.filter(x=>x!==d.jid);
          desenharAvulso();
        };
        // Mesma logica do seletor de contatos e grupos: a bolinha fica a' ESQUERDA,
        // o nome no meio e o avatar a' direita. Antes o checkbox vinha solto em cima
        // da linha, sem o avatar e desalinhado do resto do projeto (print 22:41).
        const info=el('div',undefined,'destino-info');
        info.append(el('strong',d.rotulo||d.jid),el('small',d.jid));
        const avatar=el('span',(d.rotulo||d.jid||'?').slice(0,1).toUpperCase(),'picker-avatar');
        linha.append(check,info,avatar);
        lista.append(linha);
      });
      if(!mostrar.length)lista.append(el('p',tr('Nenhum destinatário com esse nome ou número.'),'muted'));
      resumo.textContent='';
      acoesLista.replaceChildren();
      if(compacto&&!abertos()&&visiveis.length>3){
        resumo.textContent=tr('e mais ')+(visiveis.length-3)+' '+tr('destinatário(s)');
        acoesLista.append(button(tr('VER TODOS')+' ('+visiveis.length+')',()=>{AV.destinosAbertos=true;desenhar()},''));
      }else if(compacto&&abertos()&&!((AV.filtroDestinos||'').trim())&&visiveis.length>3){
        acoesLista.append(button(tr('RECOLHER LISTA'),()=>{AV.destinosAbertos=false;desenhar()},''));
      }
    };
    desenhar();
    AV.renderListaDestinos=desenhar;
  } else card.append(el('p',tr('Nenhum destinatário na lista.'),'muted'));
  const pronta=!!(AV.contas.find(c=>c.dispositivo===AV.dispositivo)||{}).estado&&AV.contas.find(c=>c.dispositivo===AV.dispositivo).estado==='CONECTADO';
  const escolher=button(finais.length?tr('ALTERAR SELEÇÃO'):tr('ESCOLHER CONTATOS E GRUPOS'),()=>abrirSeletorDestinos(),'primary');
  if(!pronta)escolher.disabled=true;
  card.append(escolher);
  // Com tarefa so de status a lista nao e usada: avisar antes da lista de destinatarios
  // evita o "De 1 a 100" brigando com "Serão 0 destinatários" logo abaixo.
  const acoesAgora=(atual.etapas[0].acoes||[]);
  const soNoStatusAgora=acoesAgora.length>0&&acoesAgora.every(function(a){
    return ['STATUS_TEXTO','STATUS_IMAGEM','STATUS_VIDEO','APAGAR_STATUS','APAGAR_STATUS_ID'].indexOf(a.tipo)>=0;
  });
  card.append(el('p',soNoStatusAgora
    ? tr('Suas tarefas são de status: ele vai para os contatos do próprio número, sem usar esta lista.')
    : tr('Até 100 destinatários por envio.'),'muted'));
  // Avulsos: um número ou JID que não está na agenda. Fica discreto para não virar mural.
  const detalhe=el('details');
  detalhe.append(el('summary',tr('Número ou grupo avulso')));
  detalhe.append(el('p',tr('Para quem não está na lista da conta. Aceita 5581999999999 ou 1234567890-1111111111@g.us.'),'muted'));
  const caixa=el('textarea');caixa.id='destinos-caixa';caixa.rows=2;
  caixa.placeholder='5581999999999\n1234567890-1111111111@g.us';
  caixa.setAttribute('aria-label',tr('Número ou grupo avulso'));
  detalhe.append(caixa,button(tr('ADICIONAR ESTE DESTINO'),()=>{
    const antes=destinosFinais().length;
    lerCaixa();
    if(destinosFinais().length>antes)caixa.value='';
  }));
  card.append(detalhe);
  box.append(card);
}
// TIPOS_GRUPO vem do editor (lista unica, logo acima); o gerador falha se ela
// nao estiver la. Duplicar aqui deixava a aba com dois arrays diferentes.
const TIPOS_SEM_DESTINO=['STATUS_TEXTO','STATUS_IMAGEM','STATUS_VIDEO','APAGAR_STATUS','APAGAR_STATUS_ID',
  'OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN',
  // Conta: usam o proprio dispositivo, nao tem conversa de destino.
  'PERFIL_NOME','MARCAR_LIDA',
  // Conversas escolhidas na PROPRIA tarefa (o cartao tem "Escolher contatos e
  // grupos"). Sem isto a tela pedia a mesma escolha duas vezes -- uma na lista
  // "Quem vai receber" e outra dentro da tarefa, e o envio recusava a lista.
  'FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',
  // Eliminar grupos JA escolhe os grupos dentro do cartao (um por cartao). Sem
  // isto a aba pedia a mesma coisa duas vezes e o envio recusava a lista do topo.
  'GRUPO_SAIR',...TIPOS_GRUPO];
const TIPOS_CONSULTA=['OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN','PERFIL_NOME','MARCAR_LIDA','FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',...TIPOS_GRUPO];
/** A lista de tarefas inteira dispensa destinatario? (status/consulta) */
function naoUsaDestinos(){
  const acoes=(atual&&atual.etapas&&atual.etapas[0]&&atual.etapas[0].acoes)||[];
  return acoes.length>0&&acoes.every(function(a){return TIPOS_SEM_DESTINO.indexOf(a.tipo)>=0});
}
/** Cartao novo da aba: nasce com a animacao de entrada para a tela abrir animando. */
/**
 * Sem permissao de contatos, 029/030 nao rodam. O aviso mora DENTRO da tarefa, com o
 * botao que pede a permissao na hora (antes nada acontecia ao disparar).
 */
function avisoAgenda(box){
  if(typeof window.AvulsoBridge==='undefined'||!window.AvulsoBridge.permissaoAgenda)return null;
  let ok=false;try{ok=!!window.AvulsoBridge.permissaoAgenda()}catch(e){}
  if(ok)return null;
  const caixa=el('div',undefined,'notice agenda-permissao');
  caixa.append(el('p',tr('O Android ainda não liberou o acesso aos contatos. Sem isso a tarefa não roda.')));
  caixa.append(button(tr('PERMITIR ACESSO AOS CONTATOS'),()=>{
    try{window.AvulsoBridge.pedirPermissaoAgenda&&window.AvulsoBridge.pedirPermissaoAgenda()}
    catch(e){aviso(tr('Peça a permissão nas configurações do Android.'),'erro')}
  }));
  caixa.dataset.pendente='1';
  box.append(caixa);
  return caixa;
}
/** Resposta do Android ao pedido de contatos: some o aviso e a aba volta a enviar. */
function permissaoAgendaResposta(ok){
  document.querySelectorAll('.agenda-permissao').forEach(function(no){
    if(ok){no.remove();return}
    no.dataset.negada='1';
    const p=no.querySelector('p');
    if(p)p.textContent=tr('A permissão foi negada. Abra as configurações do Android e libere Contatos para o WCA.');
  });
  if(ok)toast(tr('Acesso aos contatos liberado.'),'ok');
}
function cartaoAvulso(){return el('div',undefined,'card avulso-entra')}
function desenharContaAvulsa(box){
  const card=cartaoAvulso();
  card.append(el('h2',tr('Conta que envia')));
  if(!AV.contas.length){
    const tentando=AV.contasEstado==='carregando'||!!AV.timerContas;
    card.append(el('p',tentando?tr('Buscando contas…'):AV.contasEstado==='erro'?tr('Não foi possível carregar as contas.'):tr('Nenhuma conta conectada.'),'muted'));
    card.append(button(AV.contasEstado==='carregando'?tr('BUSCANDO CONTAS…'):tr('TENTAR NOVAMENTE'),()=>{
      AV.contasEstado='carregando';AV.tentativas=0;clearTimeout(AV.timerContas);AV.timerContas=null;desenharAvulso();
      if(window.AvulsoBridge&&window.AvulsoBridge.carregarContas)window.AvulsoBridge.carregarContas();
    }),AV.contasEstado==='carregando'?undefined:el('p',tr('Confira Conexões e se há um aparelho conectado.'),'muted'));
    box.append(card);return;
  }
  const lista=el('div',undefined,'accounts-list');
  lista.setAttribute('role','radiogroup');
  lista.setAttribute('aria-label',tr('Conta WhatsApp'));
  AV.contas.forEach(c=>{
    const conectando=c.estado==='CONECTANDO';
    const marcada=AV.dispositivo===c.dispositivo;
    const row=el('button',undefined,'account-row'+(marcada?' selected':''));
    row.type='button';
    if(conectando)row.disabled=true;
    row.setAttribute('role','radio');
    row.setAttribute('aria-checked',String(marcada));
    const avatar=el('span',undefined,'account-avatar');
    if(c.avatar&&/^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(c.avatar)){const img=el('img');img.src=c.avatar;img.alt='';avatar.append(img)}
    else avatar.textContent=(c.nome||'?').slice(0,1).toUpperCase();
    const info=el('span',undefined,'account-info');
    info.append(el('strong',c.nome||c.conta),el('small',conectando?tr('Conectando…'):c.conta));
    const marca=el('span',undefined,'account-check');
    if(!conectando)marca.append(icone(marcada?'confirmar':'desmarcar'));
    row.append(avatar,info,marca);
    row.onclick=()=>{
      if(AV.dispositivo===c.dispositivo)return;
      AV.dispositivo=c.dispositivo;AV.conta=c.conta;
      // Trocar de conta troca o catalogo: a lista anterior nao vale para outro aparelho.
      desenharAvulso();
    };
    lista.append(row);
  });
  card.append(lista);
  const atual=AV.contas.find(c=>c.dispositivo===AV.dispositivo);
  if(atual&&atual.estado==='CONECTANDO'){
    const avisoConta=el('div',undefined,'notice');
    avisoConta.append(el('p',tr('Esta conta ainda está conectando. O envio só funciona quando ela ficar conectada.')));
    avisoConta.append(button(tr('ATUALIZAR CONTAS'),()=>{
      AV.contasEstado='carregando';desenharAvulso();
      if(window.AvulsoBridge&&window.AvulsoBridge.carregarContas)window.AvulsoBridge.carregarContas();
    }));
    card.append(avisoConta);
  }
  box.append(card);
}

/**
 * Abre a tela de contatos e grupos.
 * [iniciais]/[aoEscolher] servem a tarefa "Obter avatar", que tem lista propria:
 * o seletor devolve a escolha para ela em vez de mexer nos destinatarios do envio.
 */
function abrirSeletorDestinos(iniciais,aoEscolher,tiposPedidos,limitePedido){
  if(!AV.dispositivo){aviso(tr('Escolha a conta que envia antes de selecionar contatos.'));return}
  const escalar=typeof iniciais==='function'&&aoEscolher===undefined;   // chamada antiga: abrirSeletorDestinos()
  const paraAvatar=Array.isArray(iniciais)?iniciais:(Array.isArray(aoEscolher)?aoEscolher:null);
  const devolver=escalar?iniciais:(typeof aoEscolher==='function'?aoEscolher:null);
  // Uma pilha para a tela de contatos: a tarefa "Obter avatar" pode abrir o seletor e o
  // botao voltar do Android precisa devolver para a aba exatamente como estava.
  if(!AV.pilhaSeletor)AV.pilhaSeletor=[];
  AV.pilhaSeletor.push({y:window.scrollY||0});
  // `avulso:true` diz ao fecharSeletor que esta tela e o proprio #app da aba (nao um
  // overlay do editor); sem isso ele chamava trocarTela() e a aba piscava ao concluir.
  // Criar grupo usa so contatos; "Tornar administradores" abre direto nos grupos.
  const tipos=Array.isArray(tiposPedidos)&&tiposPedidos.length?tiposPedidos:['contatos','grupos'];
  // Limite 1 = escolha unica: as tarefas de foto/nome/anuncio agem num grupo por vez.
  // Antes o limite era sempre 100 e o usuario conseguia marcar varios grupos.
  const limite=Number.isInteger(limitePedido)&&limitePedido>0?limitePedido:100;
  const s={id:++sequenciaCatalogo,destino:true,avulso:true,device:AV.dispositivo,tipos:tipos,
    aba:tipos[0],selecionados:new Set((paraAvatar?paraAvatar:destinosFinais().map(d=>d.jid)).slice(0,limite)),limite:limite,
    consulta:'',erros:{},carregando:{},mostrados:100};
  s.aplicar=(jids)=>{
    // Com devolver (foto/nome/anuncio/eliminar grupos), a escolha e o GRUPO-ALVO da
    // tarefa: nao pode entrar em AV.destinos, que sao os destinatarios do envio.
    if(devolver){devolver([...jids]);return}
    // Mantém os avulsos digitados e troca só o que veio do catálogo.
    const avulsos=AV.destinos.filter(j=>!rotuloDestino(j));
    AV.escolhidos=[...jids];
    AV.destinos=avulsos.filter(j=>!s.selecionados.has(j));
  };
  s.retornoY=window.scrollY||0;
  seletor=s;
  render();
  window.scrollTo(0,0);
  for(const tipo of s.tipos)buscarCatalogo(tipo,false);
}

function desenharEnvio(box){
  const card=cartaoAvulso();
  // A caixa do envio vivia sempre aberta, empurrando o resultado da consulta para
  // baixo. Agora ela fica recolhida (so o resumo) e abre em "Mais configurações".
  const aberto=!!AV.envioAberto;
  // ATENCAO: `el(tag, texto, classe)` -- passar o handler como 2o argumento imprimia
  // o codigo da funcao dentro do cartao. O clique entra por onclick.
  const cab=el('button',undefined,'envio-cabecalho');
  cab.type='button';cab.setAttribute('aria-expanded',String(aberto));
  cab.onclick=()=>{AV.envioAberto=!aberto;desenharAvulso()};
  const info=el('div',undefined,'envio-info');
  info.append(el('h2',tr('Envio')));
  info.append(el('p',tr('Pausa de ')+String(AV.intervalo??1)+tr('s entre destinatários e ')+String(AV.intervaloTarefas??0)+tr('s entre tarefas.'),'muted'));
  const seta=el('span',undefined,'stage-chevron');seta.append(icone(aberto?'chevron-cima':'chevron-baixo'));
  cab.append(info,seta);
  card.append(cab);
  if(aberto){
    const ajustes=el('div',undefined,'envio-ajustes');
    const inte=el('input');inte.type='number';inte.min='0';inte.max='10';inte.value=String(AV.intervalo??1);
    inte.setAttribute('aria-label',tr('Intervalo entre destinatários'));
    inte.oninput=()=>{AV.intervalo=Number(inte.value)||0};
    ajustes.append(el('label',tr('Intervalo entre destinatários (segundos)')),inte,el('p',tr('De 0 a 10. Ajuda a não parecer disparo em massa.'),'muted'));
    const pausa=el('input');pausa.type='number';pausa.min='0';pausa.max='600';pausa.value=String(AV.intervaloTarefas??0);
    pausa.setAttribute('aria-label',tr('Intervalo entre tarefas'));
    pausa.oninput=()=>{AV.intervaloTarefas=Math.max(0,Math.min(600,Number(pausa.value)||0))};
    ajustes.append(el('label',tr('Intervalo entre tarefas (segundos)')),pausa,
      el('p',tr('De 0 a 600. Espera esta pausa depois de cada tarefa, antes de começar a próxima.'),'muted'));
    card.append(ajustes);
  }
  const total=destinosFinais().length;
  card.append(el('p',tr('Serão ') + total + tr(' destinatários. Os envios ficam em TAREFAS SALVAS, prontos para repetir.'),'muted'));
  const disparar=button(AV.fase==='enviando'?tr('ENVIANDO…'):tr('ENVIAR AGORA'),()=>enviarTudo(),'primary');
  disparar.disabled=AV.fase==='enviando';
  const barra=el('div',undefined,'envio-acoes');
  barra.append(disparar);
  // A janela de progresso se reabre sozinha ao voltar para a tela (retomada); nao ha
  // botao proprio: o usuario pediu para tirar.
  barra.append(button(tr('TAREFAS SALVAS'),()=>abrirSalvos()));
  card.append(barra);
  if(AV.progresso)card.append(AV.progresso);
  if(AV.resultado)card.append(AV.resultado);
  box.append(card);
}
function abrirSalvos(){
  if(document.querySelector('.salvos-overlay'))return;
  const fundo=el('div',undefined,'salvos-overlay'),caixa=el('div',undefined,'salvos-dialog');
  caixa.setAttribute('role','dialog');caixa.setAttribute('aria-modal','true');caixa.setAttribute('aria-label',tr('Tarefas salvas'));
  const head=el('div',undefined,'galeria-head');
  head.append(el('h2',tr('Tarefas salvas')));
  caixa.append(head,el('p',tr('Envios que você já disparou ficam aqui prontos para repetir.'),'muted'));
  const lista=el('div',undefined,'salvos-lista');caixa.append(lista);
  const rodape=el('div',undefined,'catalog-actions');
  // MESCLAR REPETIDAS: mesmo destino e mesmas tarefas viram um envio so.
  const mesclar=button(tr('MESCLAR REPETIDAS'),()=>mesclarSalvos(),'mesclar-repetidas');
  if((AV.salvos||[]).length<2)mesclar.setAttribute('hidden','1');
  rodape.append(mesclar);
  // LIMPAR TUDO zera a lista guardada no aparelho.
  const limpar=button(tr('LIMPAR TUDO'),()=>{
    if(!(AV.salvos||[]).length)return;
    if(!window.confirm(tr('Apagar todas as tarefas salvas?')))return;
    const ponte=window.AvulsoBridge;
    if(ponte&&ponte.limparEnvios)ponte.limparEnvios();
    else aviso(tr('Limpeza indisponível.'));
  },'danger limpar-tudo');
  if(!(AV.salvos||[]).length)limpar.setAttribute('hidden','1');
  rodape.append(limpar,button(tr('FECHAR'),()=>fecharJanela(fundo)));
  caixa.append(rodape);
  fundo.append(caixa);
  fundo.addEventListener('click',ev=>{if(ev.target===fundo)fecharJanela(fundo)});
  document.body.append(fundo);
  renderSalvos(lista,fundo);
  if(window.AvulsoBridge&&window.AvulsoBridge.listarEnvios)window.AvulsoBridge.listarEnvios();
}
function enviosSalvos(json){
  let lista=[];try{lista=JSON.parse(json||'[]')}catch(e){}
  AV.salvos=Array.isArray(lista)?lista:[];
  const no=document.querySelector('.salvos-lista');
  if(no)renderSalvos(no,document.querySelector('.salvos-overlay'));
  const limpar=document.querySelector('.limpar-tudo');
  if(limpar){if((AV.salvos||[]).length)limpar.removeAttribute('hidden');else limpar.setAttribute('hidden','1')}
  const mesclar=document.querySelector('.mesclar-repetidas');
  if(mesclar){if((AV.salvos||[]).length>1)mesclar.removeAttribute('hidden');else mesclar.setAttribute('hidden','1')}
}

/**
 * Assinatura do que caracteriza um envio repetido: mesma conta, mesmos destinos e
 * os mesmos ajustes de envio (intervalo e nome). Assim, duas tarefas iguais salvas
 * na mesma hora contam como repetidas.
 */
function assinaturaEnvio(item){
  const conta=(item.conta||'')+'|'+(item.dispositivo||'');
  const destinos=(item.destinos||[]).map(function(d){return d&&d.jid?d.jid:String(d||'')}).sort();
  return conta+'|'+destinos.join(',')+'|'+(item.intervaloSegundos||0)+'|'+(item.intervaloTarefasSegundos||0)+'|'+(item.nome||'').trim();
}

/**
 * Mescla os envios repetidos do jeito que os gerenciadores de arquivo fazem com
 * arquivos duplicados: fica UM envio por combinacao (conta, destinos, ajustes).
 *
 * Nada e perdido: as tarefas que existem nas copias antigas sao juntadas no que fica,
 * sem repetir a mesma tarefa. O que era a mesma tarefa salva varias vezes vira uma so.
 */
function mesclarSalvos(){
  const lista=(AV.salvos||[]).slice();
  if(lista.length<2)return;
  const porAssinatura={};
  lista.forEach(function(item){
    const chave=assinaturaEnvio(item);
    if(!porAssinatura[chave])porAssinatura[chave]=[];
    porAssinatura[chave].push(item);
  });
  let repetidos=0, tarefasJuntadas=0;
  const finais=[];
  Object.keys(porAssinatura).forEach(function(chave){
    const grupo=porAssinatura[chave];
    const ordenado=grupo.slice().sort(function(a,b){return (Number(b.quando)||0)-(Number(a.quando)||0)});
    const base=ordenado[0];
    if(grupo.length>1){
      repetidos+=grupo.length-1;
      const vistas={};
      const acoes=[];
      // Base primeiro (na ordem dela); depois as tarefas que so aparecem nas copias.
      ordenado.forEach(function(item){
        (Array.isArray(item.acoes)?item.acoes:[]).forEach(function(a){
          const marca=JSON.stringify(a);
          if(vistas[marca])return;
          vistas[marca]=true;
          acoes.push(a);
        });
      });
      tarefasJuntadas=acoes.length-(Array.isArray(base.acoes)?base.acoes.length:0);
      base.acoes=acoes;
    }
    finais.push(base);
  });
  if(!repetidos){aviso(tr('Nenhuma tarefa repetida.'));return}
  const pergunta=tr('Mesclar ')+repetidos+' '+tr('tarefa(s) repetida(s)?')+
    (tarefasJuntadas>0?' '+tarefasJuntadas+' '+tr('tarefa(s) diferente(s) serão mantidas.'):'');
  if(!window.confirm(pergunta))return;
  const ponte=window.AvulsoBridge;
  if(!ponte||!ponte.salvarEnvio||!ponte.apagarEnvio){aviso(tr('Mesclagem indisponível.'));return}
  const manter={};
  finais.forEach(function(item){manter[item.id]=true});
  // Apaga as copias velhas primeiro; depois regrava as que ficaram com as tarefas juntadas.
  // Cada chamada e enfileirada pela ponte, entao a ordem se mantem.
  lista.forEach(function(item){
    if(!manter[item.id])ponte.apagarEnvio(item.id);
  });
  finais.forEach(function(item){ponte.salvarEnvio(JSON.stringify(item))});
  aviso(repetidos+' '+tr('tarefa(s) repetida(s) removida(s).'));
  if(ponte.listarEnvios)ponte.listarEnvios();
}
function renderSalvos(no,fundo){
  no.replaceChildren();
  const lista=AV.salvos||[];
  if(!lista.length){no.append(el('p',tr('Nenhum envio salvo ainda. Ao enviar, ele fica guardado aqui.'),'muted'));return}
  lista.forEach(item=>{
    const linha=el('div',undefined,'salvo-item');
    const devolver=el('div',undefined,'salvo-info');
    const acoes=Array.isArray(item.acoes)?item.acoes:[];
    const destinos=Array.isArray(item.destinos)?item.destinos:[];
    const quando=item.quando?new Date(item.quando):null;
    devolver.append(el('strong',(item.nome||'').trim()||(acoes.length+' tarefa(s) · '+destinos.length+' destinatário(s)')));
    devolver.append(el('small',tr(quando?quando.toLocaleDateString()+' '+quando.toLocaleTimeString().slice(0,5):'Envio salvo')));
    const abrir=button(tr('USAR'),()=>{carregarEnvio(item);fecharJanela(fundo)});
    const apagar=button(tr('APAGAR'),()=>{if(window.AvulsoBridge&&window.AvulsoBridge.apagarEnvio)window.AvulsoBridge.apagarEnvio(item.id)},'danger');
    linha.append(devolver,abrir,apagar);
    no.append(linha);
  });
}
function carregarEnvio(item){
  try{
    const acoes=(item.acoes||[]).map(a=>{const cp=JSON.parse(JSON.stringify(a));return cp});
    atual.etapas[0].acoes=acoes;
    AV.destinos=(item.destinos||[]).map(d=>String(d.jid||''));
    AV.escolhidos=[];AV.marcados=[];
    if(item.dispositivo){AV.dispositivo=item.dispositivo;AV.conta=item.conta||AV.conta}
    AV.intervalo=Number(item.intervaloSegundos)||0;
    AV.intervaloTarefas=Number(item.intervaloTarefasSegundos)||0;
    AV.resultado=null;AV.progresso=null;AV.painel=null;
    tarefasAbertas=new WeakSet();
    desenharAvulso();
    aviso(tr('Envio carregado. Ajuste o que quiser e envie de novo.'),'ok');
  }catch(e){aviso(e.message)}
}
function envioSalvo(id){
  if(!id)return;
  AV.ultimoSalvo=id;
  toast(tr('Envio salvo em TAREFAS SALVAS.'),'ok');
  if(document.querySelector('.salvos-overlay')&&window.AvulsoBridge&&window.AvulsoBridge.listarEnvios)window.AvulsoBridge.listarEnvios();
}
function enviarTudo(){
  AV.resultado=null;
  if(!AV.contas.length){aviso(tr('Nenhuma conta conectada.'),'erro');return}
  if(!AV.dispositivo||!AV.conta){aviso(tr('Escolha a conta que envia.'),'erro');return}
  const contaAtual=AV.contas.find(c=>c.dispositivo===AV.dispositivo);
  if(!contaAtual||contaAtual.estado!=='CONECTADO'){aviso(tr('A conta escolhida ainda está conectando. Aguarde ela ficar conectada e atualize.'),'erro');return}
  const caixa=$('destinos-caixa');if(caixa&&caixa.value.trim()&&!lerCaixa())return;
  const destinos=destinosFinais();
  const acoes=atual.etapas[0].acoes;
  if(!acoes.length){aviso(tr('Adicione pelo menos uma tarefa.'),'erro');return}
  // Publicar e apagar status agem no status do proprio numero (status@broadcast) e
  // nao precisam de destinatario. Os demais tipos precisam de pelo menos um.
  const semDestino=TIPOS_SEM_DESTINO;
  // Consulta (031/029/030) tambem nao usa destinatario: roda uma vez e mostra o resultado.
  const consulta=TIPOS_CONSULTA;
  // Avatar sem numero digitado consulta os contatos/grupos escolhidos: a consulta
  // tem alvo proprio e nao usa a lista de destinatarios de envio.
  const soConsulta=acoes.every(function(a){return consulta.indexOf(a.tipo)>=0});
  if(acoes.some(function(a){return consulta.indexOf(a.tipo)>=0})&&!soConsulta){
    aviso(tr('Consulta não se mistura com tarefas de envio.'),'erro');return}
  if(soConsulta&&acoes.length>1){aviso(tr('Deixe só uma consulta por vez.'),'erro');return}
  // Avatar: numero digitado OU contatos/grupos escolhidos. Sem nenhum dos dois nao ha
  // o que consultar; o recado diz exatamente o que falta em vez de um erro generico.
  if(soConsulta&&acoes[0]&&acoes[0].tipo==='OBTER_AVATAR'
     &&!String(acoes[0].conteudo||'').trim()&&!(acoes[0].avatarSelecionados||acoes[0].alvos||[]).length){
    aviso(tr('Obter avatar: digite o número ou escolha contatos e grupos.'),'erro');return}
  const soNoStatus=acoes.every(function(a){return semDestino.indexOf(a.tipo)>=0});
  if(!soConsulta&&!soNoStatus&&!destinos.length){aviso(tr('Adicione pelo menos um destinatário.'),'erro');return}
  // Apagar status nao depende de destinatario e pode conviver com outras tarefas:
  // cada tarefa e executada em separado. Apagar mensagem por ID tambem pode.
  if(acoes.some(a=>a.tipo==='APAGAR')&&destinos.length>1){aviso(tr('Apagar mensagem age numa conversa so: use um destinatário por vez.'));return}
  const a=acoes[0];
  if(a.tipo==='APAGAR'&&(a.conteudo||'EVENTO')!=='ID'){aviso(tr('Em tarefa avulsa, escolha "Uma mensagem pelo identificador".'));return}
  try{
    // Cada tipo da agenda tem a sua exigencia (029 aceita '' ou SO_SEM_FOTO; 030 nao
    // guarda texto), mas o validador do editor exige conteudo em todo tipo. A copia
    // abaixo serve so para a validacao: o envio usa o valor de paraAcaoAvulsa.
    validar({...atual,conta:AV.conta,dispositivo:AV.dispositivo,
      etapas:atual.etapas.map(function(e){return {...e,acoes:e.acoes.map(function(x){
        // 029: '' (todos) e SO_SEM_FOTO sao os unicos valores aceitos pela validacao.
        if(x.tipo==='ADICIONAR_AVATAR_AGENDA')
          return {...x,conteudo:String(x.conteudo||'').toUpperCase().indexOf('SO_SEM_FOTO')>=0?'SO_SEM_FOTO':''};
        if(x.tipo==='REMOVER_AVATAR_AGENDA')return {...x,conteudo:'ok'};
        // 031 com contatos/grupos escolhidos vem sem numero: a checagem de conteudo do
        // editor nao se aplica (a consulta tem alvo proprio, validado acima).
        if(x.tipo==='OBTER_AVATAR'&&!String(x.conteudo||'').trim())return {...x,conteudo:'0000000000'};
        return x;
      })}}),
      gatilhos:[{tipo:'QUALQUER',texto:'',comparacao:'IGUAL',formatos:[]}]})
  }catch(e){if(!mostrarErroCampo(e))aviso(e.message);return}
  // Todas as tarefas seguem juntas: antes ia so a primeira ("acao") e as outras eram
  // descartadas no envio, mesmo aparecendo na tela.
  const corpo={conta:AV.conta,dispositivo:AV.dispositivo,intervaloSegundos:Math.max(0,Math.min(10,Number(AV.intervalo)||0)),
    intervaloTarefasSegundos:Math.max(0,Math.min(600,Number(AV.intervaloTarefas)||0)),
    destinos:destinos,
    acao:paraAcaoAvulsa(a),
    acoes:acoes.map(paraAcaoAvulsa)};
  // Consulta nao "prepara" nada: mostra o painel com o painel em "Consultando…".
  const soConsultaAntes=acoes.every(function(x){return TIPOS_CONSULTA.indexOf(x.tipo)>=0});
  AV.fase='enviando';AV.progresso=soConsultaAntes?null:el('p',tr('Preparando…'),'muted');AV.resultado=null;desenharAvulso();
  // Consulta/agenda nao tem destinatario para listar: a janela ja nasce com o bloco da
  // tarefa, senao ficava em 0% com "Enviando..." e o usuario nao via nada acontecer.
  AV.emConsulta=soConsulta;
  if(soConsulta){
    // O disparo zera tudo: o mesmo indice de tarefa repetido nao passava pelo guarda
    // do consultaProgresso e o painel novo ja abria com as operacoes da consulta velha.
    AV.painelOps=0;AV.painelFeitas=0;AV.painelFalhou=false;
    AV.consultaOps=new Set();AV.consultaProgresso=null;AV.tipoConsulta=a.tipo;AV.tiposPorTarefa={1:a.tipo};
    painelEnvio();
    if(AV.painelTitulo)AV.painelTitulo.textContent=tr(a.tipo==='ADICIONAR_AVATAR_AGENDA'||a.tipo==='REMOVER_AVATAR_AGENDA'?'Progresso do serviço':'Progresso do envio');
    // Reaproveita o bloco se a janela ficou aberta de uma consulta anterior, mas
    // descarta as linhas antigas para nao herdar "Encontrado" do disparo passado.
    const bloco=blocoTarefa('consulta',1,a.tipo);
    const ops=bloco.querySelector('.progresso-ops');if(ops)ops.replaceChildren();
    const estado=bloco.querySelector('.progresso-estado');if(estado)estado.textContent=tr('Aguardando');
  // Consulta/servico roda de uma vez, sem destinatario: diz que comecou em vez de
  // ficar "Aguardando" a tarefa inteira (parecia que nada ia acontecer).
  AV.consultaIniciada=true;
    if(AV.painelResumo)AV.painelResumo.textContent=tr('Consultando…');
  }
  // Todo envio fica guardado: o botao TAREFAS SALVAS recarrega tudo pronto.
  if(window.AvulsoBridge&&window.AvulsoBridge.salvarEnvio){
    try{window.AvulsoBridge.salvarEnvio(JSON.stringify({...corpo,nome:AV.nomeEnvio||''}))}catch(e){}
  }
  window.AvulsoBridge.enviar(JSON.stringify(corpo));
}
function paraAcaoAvulsa(a){
  const t=a.tarefaTexto||{};
  // A galeria guarda varias midias; sem isso so a primeira imagem saia no envio.
  // Foto do grupo usa UM token em `conteudo` e nao carrega midia de envio: era o
  // tarefaImagem que sobrava de outra tarefa que deixava o envio preso na primeira
  // imagem mesmo depois de escolher outra na galeria.
  const md=a.tipo==='GRUPO_IMAGEM'?null:(a.tarefaImagem||a.tarefaVideo||a.tarefaAudio||a.tarefaDocumento);
  let midias=[],legendas=[];
  if(md){const chave=a.tipo==='IMAGEM'?'imagens':a.tipo==='VIDEO'?'videos':a.tipo==='AUDIO'?'audios':'documentos';
    const lista=Array.isArray(md[chave])?md[chave]:(a.conteudo?[{token:a.conteudo,legenda:md.legenda||''}]:[]);
    midias=lista.map(x=>x.token).filter(t=>/^[a-f0-9]{32}$/.test(t));
    legendas=lista.map(x=>x.legenda||'').slice(0,midias.length);}
  // Agenda: o valor do seletor ("Só os que estão sem foto") e texto de tela; o Android
  // so aceita '' ou 'SO_SEM_FOTO'. Mandar o rotulo traduzido dava "Modo da agenda inválido".
  let conteudo=a.conteudo||'';
  if(a.tipo==='ADICIONAR_AVATAR_AGENDA'){
    // O seletor guarda o valor; se vier o rotulo (versao antiga salva), reconhece.
    const bruto=String(conteudo).toUpperCase();
    conteudo=bruto.indexOf('SO_SEM_FOTO')>=0||bruto.indexOf('SEM FOTO')>=0?'SO_SEM_FOTO':'';}

  if(a.tipo==='REMOVER_AVATAR_AGENDA')conteudo='';
  // Numero do participante: mantem @lid (o identificador inteiro) e so cai o dominio
  // padrao do WhatsApp. Grupo nunca e participante.
  const paraNumero=j=>{const t=String(j||'').trim();return t.endsWith('@g.us')?'':t.replace(/@s\.whatsapp\.net$/,'')};
  // Obter avatar (031): o numero digitado e opcional. Com contatos/grupos escolhidos,
  // a lista vai no envio e o Android consulta cada um (contato ou grupo).
  // avatarSelecionados e o campo da tela; alvos e o mesmo dado quando a tarefa veio
  // de um perfil salvo. Sem os dois, o envio da aba perdia a lista escolhida.
  const escolhidos=(a.avatarSelecionados&&a.avatarSelecionados.length?a.avatarSelecionados:a.alvos)||[];
  // Grupo: os participantes/administradores escolhidos viram alvos (sem @) e a
  // opcao ADMIN:<jid> diz quem entra promovido. Gerenciar manda o grupo no alvos[0].
  let alvos=a.tipo==='OBTER_AVATAR'?[...new Set([String(conteudo||''),...escolhidos.map(j=>String(j).replace(/@.*$/,''))])].filter(Boolean):[];
  // Tarefas que escolhem as conversas dentro do PROPRIO cartao (marcar como lida,
  // fixar, mensagens temporarias). Os JIDs vao inteiros: o Android compara em
  // `alvos` e o despachante aceita @s.whatsapp.net, @lid e @g.us.
  // Sem este ramo o envio chegava sem alvo nenhum: "Escolha ao menos um contato
  // ou grupo", mesmo com o grupo marcado na tela (print 18:02).
  if(a.tipo==='MARCAR_LIDA'||a.tipo==='FIXAR_CONVERSA'||a.tipo==='MENSAGEM_TEMPORARIA'){
    alvos=[...new Set((escolhidos.map(j=>String(j||'').trim()).filter(Boolean)))];
  }
  let opcoes=a.opcoes||[];
  if(a.tipo==='CRIAR_GRUPO'){
    alvos=(a.participantes||a.alvos||[]).map(paraNumero).filter(Boolean);
    opcoes=(a.admins||[]).map(paraNumero).filter(j=>j&&alvos.includes(j)).map(j=>'ADMIN:'+j);
  }
  if(a.tipo==='GERENCIAR_ADMIN'){
    // O grupo mantem o @g.us: e ele que diz para onde vao as promocoes.
    alvos=[String(a.grupo||''),...(a.participantes||a.alvos||[]).map(paraNumero)].filter(Boolean);
    opcoes=[];
  }
  if(TIPOS_GRUPO.indexOf(a.tipo)>=0){
    // Grupo existente: os alvos sao JIDs @g.us inteiros (um so, menos em eliminar).
    alvos=[...new Set((a.alvos||[]).map(j=>String(j||'').trim()).filter(j=>/@g\.us$/.test(j)))];
    // Sair nao leva opcao: o corpo do /group/leave so tem group_id.
    if(a.tipo==='GRUPO_SAIR')opcoes=[];
    else opcoes=[];
    if(a.tipo==='GRUPO_IMAGEM')conteudo=/^[a-f0-9]{32}$/.test(String(conteudo))?conteudo:'';
  }
  return {tipo:a.tipo,conteudo:conteudo,opcoes:opcoes,alvos:alvos,legenda:(md||{}).legenda||'',midias:midias,legendas:legendas,
    visualizacaoUnica:!!(a.tarefaImagem||a.tarefaVideo||{}).visualizacaoUnica,comprimir:!!(a.tarefaImagem||a.tarefaVideo||{}).comprimir,
    encaminhada:!!t.encaminhada,duracao:Number(t.duracao)||0,digitando:Number(t.digitando)||0,encerramentoMinutos:Number(a.encerramentoMinutos)||0,
    localizacao:a.localizacao?{atual:!!a.localizacao.atual,latitude:String(a.localizacao.latitude||'').replace(',','.'),longitude:String(a.localizacao.longitude||'').replace(',','.')}:{atual:false},
    statusId:(a.statusId&&a.statusId.mensagem)||(a.tipo==='APAGAR'?(a.tarefaTexto&&a.tarefaTexto.mensagem)||'':''),
    // Botoes interativos: corpo em conteudo/opcoes e o cabecalho em campos proprios.
    // So' vai o que existir, para nao poluir as outras tarefas.
    // Lista e cartao Pix reaproveitam o mesmo cabecalho dos botoes, e no Pix a
    // mensagem que acompanha a chave vai em `mensagem` (a chave e' o conteudo).
    ...(['BOTOES_INTERATIVOS','PIX_CARD'].indexOf(a.tipo)>=0
      ?{imagemBotoes:String(a.midiaBotoes||''),tituloBotoes:String(a.tituloBotoes||''),rodapeBotoes:String(a.rodapeBotoes||''),
        ...(a.tipo==='PIX_CARD'?{mensagem:String((a.tarefaTexto||{}).mensagem||''),
          pixTitular:String(a.pixTitular||''),pixTipoChave:String(a.pixTipoChave||'')}:{})}:{}),
    // Mencao fantasma: os alvos vao em `mentions` (telefones com DDI ou @everyone).
    ...(a.tipo==='MENCAO_FANTASMA'?{mencoes:(Array.isArray(a.mencoes)?a.mencoes:[]).map(x=>String(x||'').trim()).filter(Boolean)}:{}),
    // Carrossel: caminhos em `carrosselImagens`, titulos em ordem e o rotulo do botao.
    ...(a.tipo==='CARROSSEL'?{carrosselImagens:String(a.carrosselImagens||''),carrosselBotao:String(a.carrosselBotao||''),
      carrosselTitulos:(Array.isArray(a.carrosselTitulos)?a.carrosselTitulos:[]).map(x=>String(x||''))}:{}),
    // Chamada: o token do arquivo ja' vai em `conteudo`; duracao e URL tem campo proprio.
    ...(a.tipo==='CHAMADA'?{chamadaDuracao:Number(a.chamadaDuracao)||0,chamadaAudioUrl:String(a.chamadaAudioUrl||'').trim()}:{})};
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
  let dados=null;
  try{dados=JSON.parse(json||'{}')}catch(e){return}
  const chamadas=Array.isArray(dados.chamadas)?dados.chamadas:[];
  if(!chamadas.length)return;
  AV.painel=null;AV.painelOps=0;AV.painelFeitas=0;AV.painelFalhou=false;
  AV.consultaOps=new Set();AV.consultaProgresso=null;AV.consultaTotal=0;AV.consultaPos=0;
  // O modo vem do Android: consulta e envio tem chaves e rotulos diferentes.
  AV.painelServico=dados.modo==='consulta';
  // E consulta de SERVICO (029/030) ou de avatar (031)? muda o rotulo "Salvo"/"Encontrado".
  AV.tipoConsulta=null;
  const primeira=chamadas.find(c=>/consultaProgresso\(1,\s*'[^']*'(?:,\s*'[^']*'){0,2}/.test(c))||'';
  // O tipo exato (031 avatar x 029/030 agenda) vem da tarefa que esta na tela.
  const tarefaAtual=(atual&&atual.etapas&&atual.etapas[0]&&atual.etapas[0].acoes||[])[0];
  AV.tipoConsulta=tarefaAtual?tarefaAtual.tipo:null;
  AV.tiposPorTarefa=AV.tipoConsulta?{1:AV.tipoConsulta}:AV.tiposPorTarefa;
  AV.horarioServico=dados.modo==='consulta'&&AV.tipoConsulta!=='OBTER_AVATAR';
  chamadas.forEach(function(js){
    try{
      // As chamadas sao as mesmas funcoes da tela; rodar de novo reconstroi as linhas.
      (new Function(js))();
    }catch(e){}
  });
  progressoAtualizar();   // barra, porcentagem e resumo coerentes com o ponto retomado
  return true
}

function painelEnvio(){
  if(AV.painel&&AV.painel.isConnected)return AV.painel;
  const fundo=el('div',undefined,'progresso-overlay'),caixa=el('div',undefined,'progresso-dialog');
  caixa.setAttribute('role','dialog');caixa.setAttribute('aria-modal','true');caixa.setAttribute('aria-label',tr('Progresso do envio'));
  const head=el('div',undefined,'progresso-head');
  const titulo=el('div');
  // A janela servia tanto para envio quanto para consulta e o titulo dizia sempre
  // "Progresso do envio", mesmo quando nada estava sendo enviado a ninguem.
  AV.painelTitulo=el('h2',tr(AV.tipoConsulta&&AV.painelServico?'Progresso do serviço':'Progresso do envio'));
  titulo.append(AV.painelTitulo);
  AV.painelResumo=el('p',tr('Enviando…'),'muted');
  titulo.append(AV.painelResumo);
  AV.painelPct=el('span','0%','progresso-pct');
  head.append(titulo,AV.painelPct);
  const trilha=el('div',undefined,'progresso-trilha');AV.painelBarra=el('div',undefined,'progresso-barra');trilha.append(AV.painelBarra);
  AV.painelLista=el('div',undefined,'progresso-lista');
  const rodape=el('div',undefined,'progresso-rodape');
  rodape.append(button(tr('FECHAR'),()=>{
    // Guarda as linhas antes de fechar: o envio continua rodando no Android e o usuario
    // precisava do FECHAR para mexer no app, mas sem perder o que ja tinha andado.
    if(AV.painelLista)AV.progressoGuardado={blocos:[...AV.painelLista.children].map(b=>b.cloneNode(true)),
      ops:AV.painelOps||0,feitas:AV.painelFeitas||0,falhou:!!AV.painelFalhou};
    if(AV.painel)fecharJanela(AV.painel);
  }));
  caixa.append(head,trilha,AV.painelLista,rodape);fundo.append(caixa);
  fundo.addEventListener('click',ev=>{if(ev.target===fundo&&AV.painel){fecharJanela(AV.painel);AV.painel=null}});
  document.body.append(fundo);
  AV.painel=fundo;AV.painelOps=0;AV.painelFeitas=0;
  return fundo;
}
function progressoAtualizar(){
  const total=AV.painelOps||1,feitas=AV.painelFeitas||0;
  let pct=Math.min(100,Math.floor(feitas*100/total));
  // 2 de 340 contatos da 0% no chao da divisao e o painel parecia travado, que era
  // justamente a queixa. Um alvo ja concluido conta como 1%.
  if(feitas>0&&pct===0)pct=1;
  AV.painelBarra.style.width=pct+'%';AV.painelPct.textContent=pct+'%';
  if(feitas>=total)AV.painelResumo.textContent=tr(AV.painelFalhou?'Concluído com pendências':'Concluído');
  else AV.painelResumo.textContent=tr(AV.emConsulta?'Consultando…':'Enviando…')+' '+feitas+'/'+total;
}
function blocoTarefa(chave,indice,tipo){
  painelEnvio();
  if(!tipo&&AV.tiposPorTarefa)tipo=AV.tiposPorTarefa[indice];
  // dataset guarda TEXTO: comparar com o numero da tarefa criava um bloco novo a cada
  // atualizacao, e o progresso aparecia repetido (ou parado) em vez de andar.
  let bloco=[...AV.painelLista.children].find(x=>String(x.dataset.chave)===String(chave));
  if(!bloco){
    bloco=el('div',undefined,'progresso-item');
    bloco.dataset.chave=chave;
    const cab=el('div',undefined,'progresso-titulo');
    const nomeBloco=el('span');
    nomeBloco.append(document.createTextNode(tr('Tarefa')+' '+indice));
    if(tipo&&ROTULO_TIPO[tipo])nomeBloco.append(el('b',tr(ROTULO_TIPO[tipo]),'task-type'));
    cab.append(nomeBloco,el('span',tr('Aguardando'),'progresso-estado'));
    bloco.append(cab,el('div',undefined,'progresso-ops'));
    AV.painelLista.append(bloco);
    if(typeof bloco.scrollIntoView==='function')bloco.scrollIntoView({block:'nearest'});
  }
  return bloco;
}
function envioProgresso(i,total,rotulo,tarefa,qtd,tipo){
  AV.rotuloAtual=rotulo;
  if(!AV.tiposPorTarefa)AV.tiposPorTarefa={};
  if(tarefa&&tipo)AV.tiposPorTarefa[tarefa]=tipo;
}
function envioFase(i,fase,tarefa,chave){
  if(!chave)return;
  const bloco=blocoTarefa(chave,tarefa||1);
  const estado=bloco.querySelector('.progresso-estado');
  if(estado)estado.textContent=tr(fase==='digitando'?'Digitando…':'Enviando…');
}
/**
 * Progresso das consultas de agenda: uma linha por contato, com a foto e o nome que
 * o Android mandou. Antes a janela ficava em "Enviando..." e nao andava.
 * formato: indice|total|nome|estado  (estado: processando|ok|sem_foto|pulou|falhou)
 */
function consultaProgresso(tarefa,nome,estado){
  // O Android manda "pos/total · alvo" (ex.: "2/3 · 55819..."). O total vem do proprio
  // Android, entao o percentual nasce certo em vez de crescer so com o que ja chegou.
  let posicao=0,total=0,alvo=String(nome||'');
  const partes=/^(\d+)\/(\d+) · (.*)$/.exec(alvo);
  if(partes){posicao=Number(partes[1]);total=Number(partes[2]);alvo=partes[3]}
  // consultaProgresso so roda nas consultas: o resumo do painel e "Consultando…", nunca
  // "Enviando…" (some quando o disparo nao passou por enviarTudo, ex. teste ou retomada).
  AV.emConsulta=true;
  // Cada consulta zera a contagem: sem isto, os contatos da consulta ANTERIOR ficavam
  // no Set e o painel novo ja nascia com operacoes que ninguem ia fazer.
  if(!AV.consultaOps||AV.consultaProgresso!=tarefa){AV.consultaOps=new Set();AV.consultaProgresso=tarefa}
  // Mesma chave que o envioFase('consulta') do Android usa. Com a chave 1 aqui, a
  // fase criava um bloco e os contatos criavam OUTRO: dois blocos e progresso em 0%.
  const bloco=blocoTarefa('consulta',tarefa||1,AV.tipoConsulta);
  // A primeira mensagem e so a FASE: guarda o nome para o painel nao ficar em 0%.
  if(AV.painelPct&&AV.painelPct.textContent==='0%'){
    if(AV.painelResumo)AV.painelResumo.textContent=tr('Consultando…');
  }
  const avatar=AV.tipoConsulta==='OBTER_AVATAR'
    ||(AV.tiposPorTarefa&&AV.tiposPorTarefa[1]==='OBTER_AVATAR');
  // Tarefa de grupo: "processando" e o proprio envio (foto/nome/anuncio/sair), nao
  // uma consulta -- antes a linha ficava em "Consultando…" e depois "Foto salva".
  const grupo=AV.tipoConsulta==='GRUPO_IMAGEM'||AV.tipoConsulta==='GRUPO_NOME'
    ||AV.tipoConsulta==='GRUPO_ANUNCIO'||AV.tipoConsulta==='GRUPO_SAIR'
    ||(AV.tiposPorTarefa&&/^GRUPO_/.test(String(AV.tiposPorTarefa[1]||'')));
  bloco.querySelector('.progresso-estado').textContent=
    grupo?(estado==='processando'?tr('Enviando…'):estado==='ok'?tr('Concluído'):estado==='falhou'?tr('Falhou'):tr('Aguardando'))
    :estado==='processando'?tr('Consultando…'):estado==='ok'?tr(avatar?'Foto encontrada':'Foto salva'):estado==='pulou'?tr('Já tinha foto'):estado==='falhou'?tr('Falhou'):tr('Sem foto');
  const ops=bloco.querySelector('.progresso-ops');
  // Consulta de avatar com varios contatos: o Android nao manda "quantos" no inicio,
  // entao o total do painel e o numero de ALVOS DISTINTOS ja vistos. Antes o total
  // ficava preso em 1 e o progresso ficava em 0% mesmo com tudo concluido.
  if(!AV.consultaOps)AV.consultaOps=new Set();
  // O Android refaz a posicao 1..N a cada disparo: quando a posicao volta para 1, o
  // total recomeca do zero para o percentual seguir o disparo novo.
  // `consultaProgresso` chega como 12/340, 13/340…; so a posicao 1 abre um disparo novo.
  if(posicao>1&&total>0&&total===AV.consultaTotal){
    if(total!==AV.painelOps)AV.painelOps=total;
    progressoAtualizar()
  }else if(total>0&&(posicao<=1||total!==AV.consultaTotal)){
    AV.painelOps=total;AV.consultaTotal=total;
    if(posicao<=1){AV.painelFeitas=0;AV.consultaOps=new Set()}
    progressoAtualizar()
  }
  if(alvo&&!AV.consultaOps.has(alvo)){AV.consultaOps.add(alvo);progressoAtualizar()}
  // O Android manda "processando" e depois o resultado do MESMO contato: a segunda
  // mensagem completa a linha aberta em vez de criar outra.
  const aberta=[...ops.children].find(x=>x.dataset.contato===alvo&&!x.classList.contains('done')&&!x.classList.contains('failed'));
  let linha=aberta;
  if(!linha){
    const id='c|'+(AV.consultaSeq=(AV.consultaSeq||0)+1);
    linha=el('div',undefined,'progresso-op');linha.dataset.id=id;linha.dataset.contato=alvo;
    if(posicao)linha.dataset.posicao=String(posicao);
  } else {
    linha.className='progresso-op';
    linha.replaceChildren();
  }
  // Nome do catalogo quando a conta ja conhece o contato; senao o JID/numero.
  const rotulo=(alvo&&typeof rotuloDestino==='function'&&rotuloDestino(alvo))||alvo||tr('Contato');
  const nomeLinha=el('span',rotulo,'progresso-alvo');
  if(alvo)nomeLinha.title=alvo;
  // 031 nao grava nada: "ok" no avatar significa foto ENCONTRADA (o rotulo "Salvo" era
  // da agenda e confundia o resultado da consulta).
  const ehAvatar=AV.tipoConsulta==='OBTER_AVATAR'
    ||(AV.tiposPorTarefa&&AV.tiposPorTarefa[1]==='OBTER_AVATAR');
  const res=el('span',tr(estado==='processando'?'Consultando…':estado==='ok'?(ehAvatar?'Encontrado':'Salvo'):estado==='pulou'?'Pulado':estado==='falhou'?'Falhou':'Sem foto'),'progresso-res');
  linha.append(nomeLinha,res);
  if(!aberta)ops.append(linha);
  if(estado==='ok')linha.classList.add('done');
  else if(estado==='falhou'){linha.classList.add('failed');AV.painelFalhou=true}
  else if(estado!=='processando')linha.classList.add('done');
  // O total de operacoes e o numero de alvos distintos (o Set acima); somar +1 aqui
  // de novo contava o mesmo contato duas vezes e o percentual nunca fechava.
  if(estado!=='processando'){AV.painelFeitas=(AV.painelFeitas||0)+1;AV.painelOps=Math.max(AV.painelOps||0,AV.consultaOps.size);progressoAtualizar()}
  if(typeof linha.scrollIntoView==='function')linha.scrollIntoView({block:'nearest'});
}
function envioOperacao(chave,tarefa,destino,pos,quantos,tipo){
  const bloco=blocoTarefa(chave,tarefa,tipo);
  const ops=bloco.querySelector('.progresso-ops');
  const id=chave+'|'+pos;
  let linha=[...ops.children].find(x=>x.dataset.id===id);
  if(!linha){
    linha=el('div',undefined,'progresso-op');linha.dataset.id=id;
    // "Enviando imagem para @Fulano": antes so o destinatario aparecia, sem dizer o que ia.
    const rotulo=ROTULO_TIPO[tipo]?tr(ROTULO_TIPO[tipo]).toLowerCase():tr('mensagem');
    const alvo=(quantos>1?tr(rotulo)+' '+pos+'/'+quantos:tr(rotulo))+' → '+destino;
    linha.append(el('span',alvo,'progresso-alvo'),el('span',tr('Enviando…'),'progresso-res'));
    ops.append(linha);
    AV.painelOps=(AV.painelOps||0)+1;progressoAtualizar();
  }
  bloco.querySelector('.progresso-estado').textContent=tr('Enviando…');
}
function envioOperacaoFim(chave,tarefa,destino,quantos,ok,motivo){
  const bloco=blocoTarefa(chave,tarefa);
  const ops=bloco.querySelector('.progresso-ops');
  const linhas=[...ops.children];
  // O Android manda quantas midias a tarefa tinha: as operacoes dessa leva sao as
  // ultimas "quantos" linhas ainda abertas. Fechar so a ultima generica errava a ordem.
  // A leva desta tarefa e o fim do array; a ultima aberta pertence a ela.
  let linha=null;
  for(let k=linhas.length-1;k>=0;k--){const x=linhas[k];if(!x.classList.contains('done')&&!x.classList.contains('failed')){linha=x;break}}
  if(linha){
    linha.classList.add(ok?'done':'failed');
    const res=linha.querySelector('.progresso-res');
    res.textContent=tr(ok?'Enviado':'Falhou');
    if(!ok){linha.querySelector('.progresso-alvo').textContent+=' — '+motivo;AV.painelFalhou=true}
  }
  AV.painelFeitas=(AV.painelFeitas||0)+1;progressoAtualizar();
  const blocoFeito=[...ops.children].every(x=>x.classList.contains('done')||x.classList.contains('failed'));
  if(blocoFeito){
    bloco.className='progresso-item '+(ops.querySelector('.progresso-op.failed')?'failed':'done');
    bloco.querySelector('.progresso-estado').textContent=tr(ops.querySelector('.progresso-op.failed')?'Há envio não confirmado':'Enviado');
  }
}
function envioResultado(ok,erro,enviados,total,falhas){
  AV.fase='';let lista=[];try{lista=JSON.parse(falhas||'[]')}catch(e){}
  // Fecha o painel deixando o resumo no cartao de Envio.
  if(AV.painelBarra){AV.painelBarra.style.width='100%';AV.painelPct.textContent='100%'}
  if(AV.painelResumo)AV.painelResumo.textContent=tr(ok?'Concluído':'Envio interrompido');
  // O painel so fecha no FECHAR ou clicando fora: fechar sozinho escondia o
  // resultado justamente quando o usuario ia conferir o que falhou.
  if(AV.painelPct)AV.painelPct.textContent='100%';
  AV.rotuloAtual='';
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
  lista.slice(0,20).forEach(f=>falhou.push((f.rotulo?f.rotulo+': ':'')+(f.erro||'')));
  AV.progresso=null;AV.resultado=card;desenharAvulso();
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
const TITULO_CONSULTA={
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
function resumoConsulta(tipo,bruto){
  let dados=null;try{dados=JSON.parse(bruto)}catch(e){}
  const titulo=TITULO_CONSULTA[tipo]?tr(TITULO_CONSULTA[tipo]):tr(ROTULO_TIPO[tipo]||tipo);
  if(!dados||typeof dados!=='object')return {titulo:titulo,texto:String(bruto||'').slice(0,400)};
  if(tipo==='OBTER_AVATAR'){
    // Vários contatos/grupos: a lista vem em {avatares:[...]}.
    if(Array.isArray(dados.avatares)){
      const lista=dados.avatares.map(d=>{
        const url=String(d.url||'');
        return {url:url,local:String(d.local_url||''),id:String(d.local_id||''),arquivo:String(d.arquivo||''),
          numero:String(d.numero||''),tipo:String(d.tipo||''),alvo:String(d.alvo||'')};
      });
      const comFoto=lista.filter(x=>x.url).length;
      return {titulo:titulo,extra:lista,texto:comFoto+'/'+lista.length+' '+tr('fotos encontradas.')};
    }
    const url=String(dados.url||'');
    // local_url e a foto ja baixada pelo app (consulta.wca.invalid). O WebView nao
    // alcanca a API em 127.0.0.1: sem ela a foto nao aparecia de jeito nenhum.
    const local=String(dados.local_url||'');
    const id=String(dados.local_id||'');
    const arquivo=String(dados.arquivo||'');
    const numero=String(dados.numero||'');
    // tipo diz se o alvo e contato ou grupo (o Android manda nas consultas por lista).
    const tipoAlvo=String(dados.tipo||'');
    // alvo e o JID completo (contato ou grupo): com ele a tela acha o NOME no catalogo.
    const alvo=String(dados.alvo||'');
    return {titulo:titulo,url:url,local:local,id:id,arquivo:arquivo,numero:numero,tipo:tipoAlvo,alvo:alvo,
      texto:url?(arquivo?tr('Foto salva em ')+arquivo:tr('Foto encontrada.')):tr('Este número não tem foto visível.')};
  }
  if(tipo==='ADICIONAR_AVATAR_AGENDA'){
    return {titulo:titulo,texto:tr('Contatos: ')+(dados.total_contatos??'?')+' · '+tr('atualizados: ')+(dados.atualizados??0)
      +' · '+tr('já tinham foto: ')+(dados.pulados??0)+' · '+tr('sem foto no WhatsApp: ')+(dados.sem_foto??0)};
  }
  if(tipo==='REMOVER_AVATAR_AGENDA'){
    return {titulo:titulo,texto:tr('Fotos removidas: ')+(dados.removidos??0)+(dados.falhas?(' · '+tr('falhas: ')+dados.falhas):'')};
  }
  /* ---- conversas: mensagens temporarias e fixar ---- */
  if(tipo==='MENSAGEM_TEMPORARIA'){
    const n=Array.isArray(dados.conversas)?dados.conversas.length:0;
    const dur=duracaoTemporaria(dados.timer_seconds);
    return {titulo:titulo,texto:n
      ? (n===1?tr('Conversa alterada: '):tr('Conversas alteradas: ')+n+' · ')+dur
      : tr('Nenhuma conversa alterada.')};
  }
  if(tipo==='FIXAR_CONVERSA'){
    const n=Array.isArray(dados.fixadas)?dados.fixadas.length:0;
    const acao=dados.pinned?tr('Conversa fixada'):tr('Conversa desafixada');
    return {titulo:titulo,texto:n?acao+(n>1?' ('+n+')':''):tr('Nenhuma conversa alterada.')};
  }
  /* ---- grupos ---- */
  if(tipo==='CRIAR_GRUPO'){
    const admins=Array.isArray(dados.admins)?dados.admins.length:0;
    return {titulo:titulo,detalhe:(dados.nome?dados.nome+' · ':'')+String(dados.grupo||''),
      texto:tr('Participantes: ')+(dados.participantes??0)+' · '+tr('administradores: ')+admins,
      aviso:String(dados.aviso||''),grupo:String(dados.grupo||'')};
  }
  if(tipo==='GERENCIAR_ADMIN'){
    const admins=Array.isArray(dados.admins)?dados.admins:null;
    return {titulo:titulo,detalhe:String(dados.grupo||''),
      texto:admins?(admins.length+'/'+admins.length+' '+tr('promovidos')):tr('Administradores promovidos'),
      grupo:String(dados.grupo||'')};
  }
  if(tipo==='GRUPO_IMAGEM')return {titulo:titulo,texto:dados.foto?tr('Foto do grupo alterada'):tr('Foto do grupo removida'),detalhe:String(dados.grupo||''),grupo:String(dados.grupo||'')};
  if(tipo==='GRUPO_NOME')return {titulo:titulo,texto:tr('Nome do grupo alterado'),detalhe:(dados.nome?dados.nome+' · ':'')+String(dados.grupo||'')};
  if(tipo==='GRUPO_ANUNCIO')return {titulo:titulo,texto:dados.announce?tr('Modo anúncio ativado'):tr('Modo anúncio desativado'),detalhe:String(dados.grupo||'')};
  if(tipo==='GRUPO_RESTRICAO')return {titulo:titulo,texto:dados.locked?tr('Só administradores podem editar as informações do grupo.'):tr('Todos os participantes podem editar as informações do grupo.'),detalhe:String(dados.grupo||'')};
  if(tipo==='GRUPO_TOPICO'){
    const t=String(dados.topico||'');
    return {titulo:titulo,texto:t?tr('Novo tópico: ')+'"'+t+'"':tr('Tópico do grupo removido.'),detalhe:String(dados.grupo||'')};
  }
  if(tipo==='GRUPO_SAIR'){
    const saiu=dados.saiu??0, total=dados.grupos??0;
    return {titulo:titulo,texto:tr('Saída dos grupos'),detalhe:saiu+'/'+total,aviso:String(dados.aviso||'')};
  }
  if(tipo==='PERFIL_NOME')return {titulo:titulo,texto:tr('O nome do perfil agora é ')+(dados.perfil||'')+'.'};
  if(tipo==='MARCAR_LIDA'){
    const n=Array.isArray(dados.alvos)?dados.alvos.length:0;
    return {titulo:titulo,texto:n?tr('Conversas marcadas como lidas: ')+n:tr('Nenhuma conversa marcada.')};
  }
  // Tipo sem frase propria: mostra o JSON curto como ultimo recurso, mas com o
  // titulo certo (nunca um rotulo de outra tarefa).
  return {titulo:titulo,texto:String(bruto||'').slice(0,400)};
}
function envioConsultas(json,falhas,tipoUnico){
  AV.fase='';let lista=[];try{lista=JSON.parse(falhas||'[]')}catch(e){}
  let consultas=[];try{consultas=JSON.parse(json||'{}').consultas||[]}catch(e){}
  if(AV.painelResumo)AV.painelResumo.textContent=tr(lista.length?'Consulta com falhas':'Consulta concluída');
  AV.emConsulta=false;
  AV.rotuloAtual='';
  const avisos=[];
  const card=el('div',undefined,'card');
  card.append(el('h2',tr('Resultado das tarefas')));
  const avatares=[];
  // Uma caixa por TAREFA (nao por tipo): o titulo e' o da propria tarefa e embaixo
  // aparece a frase com o que a API devolveu. Fotos (avatar) ficam juntas no fim,
  // para a tarefa de avatar nao perder a galeria.
  consultas.forEach(c=>{
    Object.keys(c).forEach(tipo=>{
      const r=resumoConsulta(tipo,c[tipo]);
      if(tipo==='OBTER_AVATAR'){
        // Um alvo devolve uma foto; varios devolvem {avatares:[...]}. Antes so o
        // primeiro formato aparecia e os contatos escolhidos ficavam invisiveis.
        const listaFotos=Array.isArray(r.extra)?r.extra:[r];
        listaFotos.forEach(um=>{
          const foto=um.local||um.url;   // local primeiro: o WebView nao abre 127.0.0.1
          avatares.push({numero:um.numero||'',alvo:um.alvo||'',url:foto,remota:um.url||'',local:um.local||'',id:um.id||'',arquivo:um.arquivo||'',tipo:um.tipo||''});
        });
        const caixa=el('div',undefined,'consulta-saida');
        caixa.append(el('strong',r.titulo),el('p',r.texto,'muted'));
        card.append(caixa);
        avisos.push(r.titulo+': '+r.texto);
        return
      }
      // Depois de trocar a foto do grupo, o quadro "Foto atual do grupo" precisa
      // buscar de novo: sem isto a tela seguia mostrando a foto velha.
      if(tipo==='GRUPO_IMAGEM'&&r.grupo){
        delete fotosDeGrupo[r.grupo];delete pedidosDeGrupo[r.grupo];
        if(typeof pedirFotoDoGrupo==='function')setTimeout(()=>pedirFotoDoGrupo(r.grupo),600);
      }
      const caixa=el('div',undefined,'consulta-saida');
      caixa.append(el('strong',r.titulo));
      // detalhe = identificador (grupo/conversa): fica discreto, acima da frase.
      if(r.detalhe)caixa.append(el('p',r.detalhe,'muted'));
      caixa.append(el('p',r.texto,'muted'));
      if(r.aviso)caixa.append(el('p',r.aviso,'notice'));
      card.append(caixa);
      avisos.push(r.titulo+(r.texto?': '+r.texto:''));
    });
  });
  if(avatares.length){
    // A foto ABRE na tela, como uma imagem escolhida no WhatsApp. Baixar virou opcao
    // do visualizador, nao a unica saida da consulta.
    const linha=el('div',undefined,'avatar-linha');
    avatares.forEach((av,i)=>{
      const foto=button('',()=>abrirAvatar(av),'avatar-item');
      foto.type='button';
      foto.setAttribute('aria-label',tr('Ver a foto')+(av.numero?' de '+av.numero:''));
      if(av.url){
        const img=el('img',undefined,'consulta-avatar');img.alt=foto.getAttribute('aria-label');img.src=av.url;
        foto.append(img);
      }else{
        const vazio=el('span',undefined,'avatar-vazio');
        vazio.append(el('b','?'),el('small','sem foto'));
        foto.append(vazio);
      }
      // O rotulo embaixo da foto e sempre o alvo (contato ou grupo). O circulo com
      // "?" ja diz que nao ha foto; trocar o rotulo por "sem foto visivel" escondia
      // QUAL contato/grupo falhou quando a consulta tinha varios.
      const nomeAlvo=(av.alvo&&typeof rotuloDestino==='function')?rotuloDestino(av.alvo):'';
      const rotuloAlvo=nomeAlvo||(av.tipo==='grupo'?tr('grupo')+' '+av.numero:av.numero);
      const legenda=el('small',rotuloAlvo||tr('sem foto visível'));
      if(av.alvo)legenda.title=av.alvo;
      foto.append(legenda);
      linha.append(foto);
      avisos.push(tr('Avatar')+(av.numero?' '+av.numero:'')+': '+(av.url?tr('foto encontrada.'):tr('sem foto visível.')));
    });
    card.append(linha);
    // Toque/Enter abre em tela cheia; um aviso discreto explica que a foto e grande.
    card.append(el('p',tr('Toque na foto para ver grande.')+(avatares.some(a=>a.url)?tr(' Na tela cheia você pode salvar em Download.'):''),'muted'));
  }
  if(!consultas.length&&!lista.length)card.append(el('p',tr('A consulta não devolveu dados.'),'muted'));
  AV.progresso=null;AV.resultado=card;desenharAvulso();
  // Sem foto nao ha o que ver: abre so quando alguma consulta trouxe imagem. Uma
  // consulta com VARIOS contatos nao abre a primeira foto sozinha: o resultado fica
  // na tela (uma foto por contato) e o usuario toca na que quiser ver grande.
  const comFoto=avatares.filter(av=>av.url);
  if(avatares.length===1&&comFoto.length===1)abrirAvatar(comFoto[0]);
  if(lista.length)toast(tr('Consulta falhou: ')+lista[0].erro,'erro');
  else if(avisos.length)toast(avisos.join(' · '),'ok');
}
/**
 * Salva a foto da consulta em Download. A ponte grava os bytes que o app ja baixou:
 * o WebView nao tem download e nao alcanca a API. Sem a ponte (navegador comum),
 * abre a imagem em outra aba como ultimo recurso.
 */
function salvarFotoDaConsulta(av){
  const ponte=window.AvulsoBridge;
  if(ponte&&ponte.salvarAvatar&&av.id){
    let nome='';try{nome=ponte.salvarAvatar(av.numero||'',av.id||'',av.remota||'')||''}catch(e){nome=''}
    if(nome){
      av.arquivo=nome;
      // O botao da tela cheia passa a oferecer baixar de novo.
      document.querySelectorAll('.image-view-overlay button, .avatar-dialog button').forEach(function(b){
        if(/SALVAR EM DOWNLOAD/.test(b.textContent))b.textContent=tr('BAIXAR DE NOVO');
      });
      toast(tr('Foto salva em Download: ')+nome,'ok');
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
function abrirAvatar(av){
  if(document.querySelector('.avatar-overlay'))return;
  // O editor ja tem um visualizador de imagem (image-view-overlay). Se ele existir,
  // a foto da consulta entra nele: uma janela so para todas as imagens do app.
  if(typeof window.abrirImagemDaConsulta==='function'){
    window.abrirImagemDaConsulta({...av,baixar:function(){salvarFotoDaConsulta(av)}});
    return
  }
  const fundo=el('div',undefined,'avatar-overlay'),caixa=el('div',undefined,'avatar-dialog');
  caixa.setAttribute('role','dialog');caixa.setAttribute('aria-modal','true');
  caixa.setAttribute('aria-label',tr('Foto do perfil'));caixa.dataset.numero=av.numero||'';
  const head=el('div',undefined,'galeria-head');
  head.append(el('h2',av.numero?tr('Foto do perfil')+' · '+av.numero:tr('Foto do perfil')));
  const fechar=button(tr('FECHAR'),()=>fecharJanela(fundo));head.append(fechar);
  caixa.append(head);
  if(av.url){
    const img=el('img',undefined,'avatar-grande');img.alt=tr('Foto do perfil')+(av.numero?' '+av.numero:'');img.src=av.url;
    caixa.append(img);
  }else{
    caixa.append(el('p',tr('Este número não tem foto visível no WhatsApp.'),'muted'));
  }
  const acoes=el('div',undefined,'catalog-actions');
  if(av.arquivo)acoes.append(el('p',tr('Salva em Download como ')+av.arquivo,'muted'));
  const baixar=button(av.arquivo?tr('BAIXAR DE NOVO'):tr('SALVAR EM DOWNLOAD'),()=>{
    salvarFotoDaConsulta(av);
    baixar.textContent=tr('BAIXAR DE NOVO');
  },'primary');
  acoes.append(baixar);
  caixa.append(acoes);
  fundo.append(caixa);
  fundo.addEventListener('click',ev=>{if(ev.target===fundo)fecharJanela(fundo)});
  document.body.append(fundo);
  animarEntrada(fundo,'janela');
}

function carregarContas(lista){
  // A ponte do Android manda uma string JSON; a versao do editor (acima) tambem.
  // Aceitar as duas formas evita a lista chegar vazia e a tela dizer "Nenhuma conta conectada".
  let recebidas=lista;
  if(typeof recebidas==='string'){try{recebidas=JSON.parse(recebidas)}catch(e){recebidas=[]}}
  const assinatura=JSON.stringify(recebidas||[]);
  const mudou=assinatura!==AV.assinaturaContas;
  AV.assinaturaContas=assinatura;
  AV.contas=Array.isArray(recebidas)?recebidas:[];
  AV.contasEstado='pronto';
  // Sem conta escolhida, marca a principal (ou a primeira): e a que o envio vai usar.
  if(!AV.contas.some(c=>c.dispositivo===AV.dispositivo)){
    const escolhida=AV.contas.find(c=>c.principal)||AV.contas.find(c=>c.estado==='CONECTADO')||AV.contas[0];
    AV.dispositivo=escolhida?escolhida.dispositivo:'';AV.conta=escolhida?escolhida.conta:'';
  }
  // Lista vazia nao e resposta final: com o nucleo subindo, a API devolve "sem contas" por
  // alguns segundos. Antes isso parava o ciclo e a tela ficava em "Nenhuma conta conectada"
  // ate sair e voltar. Agora continua tentando enquanto estiver vazio.
  AV.contasEstado='pronto';
  if(AV.contas.length){AV.tentativas=0;clearTimeout(AV.timerContas);AV.timerContas=null}
  else repetirContasAvulso();
  if(!AV.dispositivo&&AV.contas.length){const c=AV.contas.find(x=>x.principal)||AV.contas[0];AV.dispositivo=c.dispositivo;AV.conta=c.conta}
  // Lista igual a anterior: nao redesenha. O ciclo de 5 s redezenhava a aba inteira
  // a cada resposta e a tela piscava, parecendo que algo estava sendo recarregado.
  if(mudou||!AV.desenhou)desenharAvulso();
}
function erroContas(){AV.contasEstado='erro';desenharAvulso();repetirContasAvulso()}
function repetirContasAvulso(){
  if(AV.timerContas)return;
  if(AV.tentativas>=20)return;
  if(!window.AvulsoBridge||!window.AvulsoBridge.carregarContas)return;
  AV.tentativas=(AV.tentativas||0)+1;
  // Espera cresce um pouco (1,5s ate 4s) para nao martelar a API enquanto ela sobe.
  const atraso=Math.min(4000,1500+AV.tentativas*250);
  AV.timerContas=setTimeout(()=>{
    AV.timerContas=null;
    if(!window.AvulsoBridge)return;
    // Se o usuario esta no seletor, nao redesenha a aba: so busca.
    window.AvulsoBridge.carregarContas();
  },atraso);
}
function midiasRecebidas(lista,msg){
  let itens=[];try{itens=JSON.parse(lista||'[]')}catch(e){}
  // Foto do GRUPO: uma imagem, guardada em conteudo. A miniatura volta pela ponte
  // (avatarDoGrupoRecebido com o terceiro argumento) e aparece no proprio painel.
  if(fotoPendente){
    const a=fotoPendente;fotoPendente=null;
    const token=itens.length?String(itens[0]):'';
    if(token){
      a.conteudo=token;a.fotoRemovida=false;
      // Tarefa de foto do grupo nao usa midia de envio: o que sobrar de outra
      // tarefa (tarefaImagem) fazia o envio repetir a mesma imagem antiga.
      delete a.tarefaImagem;delete a.midia;
      const jid=(a.alvos&&a.alvos[0])||'';
      miniaturasDeGrupo[jid]=miniaturasDeGrupo[jid]||{};
      const ponte=(typeof ponteAvulsa==='function'&&ponteAvulsa())||window.AvulsoBridge||window.FluxosBridge;
      if(ponte&&ponte.miniaturaDoGrupo&&jid)try{ponte.miniaturaDoGrupo(jid,token)}catch(e){}
      else if(ponte&&ponte.miniatura)try{ponte.miniatura(token)}catch(e){}
      revalidarGrupo(a);
    }
    if(msg)aviso(msg);
    desenharAvulso();
    return
  }
  if(pendente){
    const a=pendente;
    // GRUPO_IMAGEM le `conteudo`; cair aqui gravaria em tarefaImagem e a foto
    // escolhida se perderia (a tela nunca mudava da primeira imagem).
    if(a&&a.tipo==='GRUPO_IMAGEM'){if(itens.length){a.conteudo=String(itens[0])}pendente=null;if(msg)aviso(msg);desenharAvulso();return}
    // Imagem do CABECALHO dos botoes interativos: guarda em midiaBotoes. Sem este
    // ramo o token caia no generico abaixo e ia para `conteudo`, trocando o texto
    // da mensagem pelo codigo da imagem (e a foto nunca aparecia no envio).
    if(a&&(a.tipo==='BOTOES_INTERATIVOS'||a.tipo==='PIX_CARD')){
      if(itens.length)a.midiaBotoes=String(itens[0]);
      pendente=null;if(msg)aviso(msg);desenharAvulso();return
    }
    // Carrossel: ate 10 imagens, cada uma com o proprio titulo.
    if(a&&a.tipo==='CARROSSEL'){
      const lista=String(a.carrosselImagens||'').split(',').map(x=>x.trim()).filter(Boolean);
      if(!Array.isArray(a.carrosselTitulos))a.carrosselTitulos=[];
      for(const token of itens){
        if(lista.length<10){lista.push(String(token));a.carrosselTitulos.push('')}
      }
      a.carrosselImagens=lista.join(',');
      pendente=null;if(msg)aviso(msg);desenharAvulso();return
    }
    // Chamada: o arquivo e' o audio que vai TOCAR durante a chamada, nao uma midia a
    // enviar. Vai direto em `conteudo`, sem lista nem legenda.
    if(a&&a.tipo==='CHAMADA'){if(itens.length)a.conteudo=String(itens[0]);pendente=null;if(msg)aviso(msg);desenharAvulso();return}
    const chave=a.tipo==='IMAGEM'?'tarefaImagem':a.tipo==='VIDEO'?'tarefaVideo':a.tipo==='AUDIO'?'tarefaAudio':'tarefaDocumento';
    const nome=a.tipo==='IMAGEM'?'imagens':a.tipo==='VIDEO'?'videos':a.tipo==='AUDIO'?'audios':'documentos';
    a[chave]=a[chave]||{legenda:'',visualizacaoUnica:false,comprimir:false};
    a[chave][nome]=(a[chave][nome]||[]).concat(itens.map(id=>({token:id,legenda:''})));
    if(itens.length)a.conteudo=a[chave][nome][0].token;
    pendente=null}
  if(msg)aviso(msg);
  desenharAvulso();
}
function voltarEditor(){return false}
function salvar(){}
/**
 * A aba desenha de novo depois de qualquer mudanca. Resultado e progresso pertencem
 * a lista que os gerou: se a lista ficou vazia (usuario removeu as tarefas), nao ha
 * por que continuar mostrando "Tipo não suportado" ou "Envio interrompido".
 */
function limparResultadoSeVazio(){
  const acoes=(atual&&atual.etapas&&atual.etapas[0]&&atual.etapas[0].acoes)||[];
  // Durante o envio/consulta a lista de tarefas pode estar vazia de proposito
  // (a tarefa e montada no envio): nao apagar o progresso no meio.
  if(acoes.length||AV.fase==='enviando')return;
  AV.resultado=null;AV.progresso=null;AV.painel=null;AV.painelLista=null;AV.painelBarra=null;
  AV.painelPct=null;AV.painelResumo=null;AV.painelFalhou=false;AV.painelFeitas=0;AV.fase='';
}
function solicitarEditor(){}
function excluir(){}
function alternarPerfil(){}
function prepararNovo(){$('app').replaceChildren();desenharAvulso();return false}

// Chamado no fim de todo render da aba. Idempotente: nunca duplica cartoes.
/**
 * Foto ATUAL dos grupos ja consultados: `{jid: 'data:image/jpeg;base64,...'}`.
 * Vazio ("" ou ausente) = o grupo nao tem foto visivel. Consulta.segundos evita
 * pedir a mesma foto a cada redesenho.
 */
const fotosDeGrupo={};
const pedidosDeGrupo={};
/** Miniaturas das imagens escolhidas para um grupo: `{jid: {token: 'data:...'}}`.
 *  A galeria devolve so o token; sem a miniatura o painel dizia "1 / 1" sem
 *  mostrar qual foto ia ser enviada. */
const miniaturasDeGrupo={};
/** Tarefa de foto do grupo que esta esperando a galeria. Separada de `pendente`:
 *  o retorno de midiasRecebidas gravaria o token em tarefaImagem, e a foto do
 *  grupo le `conteudo` (por isso a troca ficava presa na primeira imagem). */
let fotoPendente=null;
/** Pede ao Android a miniatura de um token ja escolhido (reenvio salvo). */
function pedirMiniaturaDoGrupo(jid,token){
  if(!/^[a-f0-9]{32}$/.test(String(token||'')))return;
  const p=(typeof ponteAvulsa==='function'&&ponteAvulsa())||window.AvulsoBridge||window.FluxosBridge;
  // A ponte especifica ja devolve a imagem no quadro certo (avatarDoGrupoRecebido);
  // a generica miniatura() so serve de reserva.
  if(p&&p.miniaturaDoGrupo&&jid){try{p.miniaturaDoGrupo(jid,token)}catch(e){return}}
  else if(p&&p.miniatura)try{p.miniatura(token)}catch(e){}
  // O Android devolve em miniaturaRecebida(token,base64): guarda para este grupo.
  if(!window.__fotoGrupoMiniatura){
    window.__fotoGrupoMiniatura=true;
    const anterior=window.miniaturaRecebida;
    window.miniaturaRecebida=function(tok,b64){
      if(typeof anterior==='function')anterior(tok,b64);
      const t=(atual&&atual.etapas&&atual.etapas[0]&&atual.etapas[0].acoes||[])
        .find(a=>a&&a.tipo==='GRUPO_IMAGEM'&&String(a.conteudo||'')===String(tok||''));
      if(t&&t.alvos&&t.alvos[0]){
        miniaturasDeGrupo[t.alvos[0]]=miniaturasDeGrupo[t.alvos[0]]||{};
        miniaturasDeGrupo[t.alvos[0]][tok]='data:image/jpeg;base64,'+b64;
        document.querySelectorAll('img[data-foto-escolhida]').forEach(img=>{
          if(img.dataset.fotoEscolhida===t.alvos[0])img.src=miniaturasDeGrupo[t.alvos[0]][tok];
        });
      }
    };
  }
}
/** Pede ao Android a foto atual do grupo (a WebView nao alcanca a API local). */
function pedirFotoDoGrupo(jid){
  if(!jid||!/@g\.us$/.test(jid))return;
  const p=(typeof ponteAvulsa==='function'&&ponteAvulsa())||window.AvulsoBridge||window.FluxosBridge;
  if(!p||!p.avatarDoGrupo||!AV.dispositivo)return;
  const agora=Date.now();
  if(pedidosDeGrupo[jid]&&agora-pedidosDeGrupo[jid]<30000)return;
  pedidosDeGrupo[jid]=agora;
  try{p.avatarDoGrupo(AV.dispositivo,jid)}catch(e){}
}
/** Resposta da ponte: guarda e redesenha so o quadro da foto. */
function avatarDoGrupoRecebido(jid,base64,escolhida){
  if(!jid)return;
  // `escolhida` (opcional) e a miniatura da imagem que o usuario acabou de
  // escolher para este grupo: sem ela o painel so dizia "1 / 1".
  if(escolhida&&/^[A-Za-z0-9+/=]+$/.test(String(escolhida))){
    miniaturasDeGrupo[jid]=miniaturasDeGrupo[jid]||{};
    const tarefa=tarefaDaFoto(jid);
    if(tarefa&&tarefa.conteudo)miniaturasDeGrupo[jid][tarefa.conteudo]='data:image/jpeg;base64,'+escolhida;
    else miniaturasDeGrupo[jid].__ultima='data:image/jpeg;base64,'+escolhida;
    document.querySelectorAll('img[data-foto-escolhida]').forEach(img=>{
      if(img.dataset.fotoEscolhida===jid)img.src=miniaturaDoGrupo(jid,tarefa?tarefa.conteudo:'');
      pintarEscolhida(img);
    });
    return
  }
  const valido=/^[A-Za-z0-9+/=]+$/.test(String(base64||''));
  fotosDeGrupo[jid]=valido&&base64?'data:image/jpeg;base64,'+base64:'';
  // Redesenha sem perder a rolagem: troca so os quadros que ja estao na tela.
  document.querySelectorAll('img[data-foto-grupo]').forEach(img=>{
    if(img.dataset.fotoGrupo===jid){if(fotosDeGrupo[jid])img.src=fotosDeGrupo[jid];else img.removeAttribute('src')}
  });
  document.querySelectorAll('[data-foto-vazia]').forEach(no=>{
    if(no.dataset.fotoVazia===jid)no.hidden=!!fotosDeGrupo[jid];
  });
  document.querySelectorAll('img[data-foto-grupo]').forEach(img=>{
    if(img.dataset.fotoGrupo===jid)img.hidden=!fotosDeGrupo[jid];
  });
}
/** Existe foto atual guardada para o grupo (o quadro nao esta em "?"). */
function temFotoDoGrupo(jid){return !!fotosDeGrupo[jid]}
/** Esconde o vazio/pendente do quadro da NOVA foto quando a imagem chega. */
function pintarEscolhida(img){
  const quadro=img&&img.parentElement;
  if(!quadro)return;
  const pendente=quadro.querySelector('.grupo-foto-pendente');
  if(pendente)pendente.hidden=!!img.src&&img.src.indexOf('data:')===0;
  img.hidden=!img.src;
}
/** Mantem alvos e a lista de grupos em sincronia sem recarregar a tela inteira. */
function revalidarGrupo(a){
  if(!a||!Array.isArray(a.alvos))a&&(a.alvos=[]);
  if(a&&a.tipo==='GRUPO_IMAGEM'){a.grupo=a.alvos[0]||'';a.grupos=a.alvos.slice();}
  else if(a&&a.tipo!=='GRUPO_SAIR'){a.grupo=a.alvos[0]||'';}
  return a
}
/** Tarefa de foto do grupo que tem este jid escolhido (para achar o token certo). */
function tarefaDaFoto(jid){
  const acoes=(atual&&atual.etapas&&atual.etapas[0]&&atual.etapas[0].acoes)||[];
  return acoes.find(a=>a&&a.tipo==='GRUPO_IMAGEM'&&Array.isArray(a.alvos)&&a.alvos.indexOf(jid)>=0)||null
}
/** Miniatura da imagem escolhida para o grupo: a do token que esta na tarefa. */
function miniaturaDoGrupo(jid,token){
  const m=miniaturasDeGrupo[jid]||{};
  return m[String(token||'')]||m.__ultima||''
}
/** Quadro redondo com a foto atual do grupo (ou "?" quando ainda nao chegou/nao tem). */
function quadroFotoDoGrupo(jid){
  const caixa=el('div',undefined,'grupo-foto-atual');
  const img=el('img',undefined,'grupo-foto-img');
  img.alt=tr('Foto atual do grupo');
  img.dataset.fotoGrupo=jid;
  if(fotosDeGrupo[jid])img.src=fotosDeGrupo[jid];else img.hidden=true;
  const vazio=el('span',undefined,'avatar-vazio');
  vazio.dataset.fotoVazia=jid;
  vazio.hidden=!!fotosDeGrupo[jid];
  vazio.append(el('b','?'),el('small',tr('sem foto')));
  caixa.append(img,vazio);
  return caixa;
}

/** Grupo que ja existe: foto, nome, modo anuncio e sair (eliminar).
 *  As tres primeiras agem num grupo por vez (seletor com limite 1); eliminar aceita
 *  varios. Sai na aba ENVIOS como as demais consultas, sem gatilho. */
/** Reescreve so o resumo do painel da tarefa (o <span> do cabecalho). */
function atualizarResumoDoPainel(box,a){
  const det=box&&box.closest&&box.closest('.task-panel');
  const span=det&&det.querySelector('.task-summary .muted');
  if(span)span.textContent=resumoTarefa(a);
}
function grupoExistenteDaTarefa(box,a){
if(a.tipo==='GRUPO_IMAGEM'||a.tipo==='GRUPO_NOME'||a.tipo==='GRUPO_ANUNCIO'||a.tipo==='GRUPO_SAIR'||a.tipo==='GRUPO_RESTRICAO'||a.tipo==='GRUPO_TOPICO'){
  if(!Array.isArray(a.alvos))a.alvos=[];
  // Grupo escolhido antes de recarregar o rascunho continua valendo.
  if(!a.alvos.length&&Array.isArray(a.grupos)&&a.grupos.length)a.alvos=a.grupos.slice();
  const escolherGrupos=(limite)=>{
    const destino=v=>{a.alvos=limite===1?v.slice(0,1):v.slice();if(limite===1)a.grupo=a.alvos[0]||'';
        // Grupo novo: busca a foto atual para o painel mostrar o que esta la.
        if(a.tipo==='GRUPO_IMAGEM')a.alvos.forEach(pedirFotoDoGrupo);
        pintar();};
    if(typeof abrirSeletorDestinos==='function'&&typeof AV!=='undefined'&&AV&&AV.dispositivo){
      abrirSeletorDestinos(a.alvos.slice(),destino,['grupos'],limite);return
    }
    abrirSeletor(a.alvos.slice(),['grupos'],limite,destino);
  };
  const lista=el('div',undefined,'participantes-lista');
  const pintar=()=>{
    lista.replaceChildren();
    if(!a.alvos.length)lista.append(el('p',tr('Nenhum grupo escolhido.'),'muted'));
    a.alvos.forEach(function(jid){
      const linha=el('div',undefined,'participante-linha');
      const info=el('span',undefined,'participante-info');
      const nome=(typeof rotuloDestino==='function'&&rotuloDestino(jid))||'';
      info.append(el('strong',nome||jid),el('small',jid));
      const rem=button('×',()=>{a.alvos=a.alvos.filter(x=>x!==jid);if(a.tipo!=='GRUPO_SAIR')a.grupo=a.alvos[0]||'';pintar()},'danger participante-remover');
      rem.setAttribute('aria-label',tr('Remover grupo')+' '+(nome||jid));
      linha.append(info,rem);lista.append(linha);
    });
  };
  const rotuloBotao=()=>{
    if(a.tipo==='GRUPO_SAIR')return tr('ESCOLHER GRUPOS');
    return tr(a.alvos.length?'TROCAR GRUPO':'ESCOLHER GRUPO');
  };
  // O botao precisa dizer o texto certo depois de cada escolha; recriar e mais
  // simples que manter referencia e trocar o rotulo.
  const areaBotao=el('div');
  const desenharBotao=()=>{
    areaBotao.replaceChildren(button(rotuloBotao(),()=>escolherGrupos(a.tipo==='GRUPO_SAIR'?100:1)));
  };
  const enveloparPintar=()=>{desenharBotao();pintar()};
  desenharBotao();pintar();
  box.append(areaBotao,lista);

  if(a.tipo==='GRUPO_IMAGEM'){
    box.append(el('p',tr('Troca a foto do grupo ou deixa o grupo sem foto. Escolha um grupo por vez.'),'muted'));
    // Foto ATUAL do grupo escolhido: sem isso o usuario trocava no escuro.
    if(a.alvos.length){
      const atual=el('div',undefined,'grupo-foto-linha');
      const texto=el('div',undefined,'grupo-foto-texto');
      const nome=(typeof rotuloDestino==='function'&&rotuloDestino(a.alvos[0]))||a.alvos[0];
      texto.append(el('strong',tr('Foto atual do grupo')),el('small',nome,undefined));
      atual.append(quadroFotoDoGrupo(a.alvos[0]),texto);
      box.append(atual);
      pedirFotoDoGrupo(a.alvos[0]);
    }
    // A foto do grupo e UMA imagem: nada de galeria nem de token na tela.
    const escolhida=String(a.conteudo||'');
    // A imagem escolhida aparece AQUI, na propria tarefa: antes a tela dizia so
    // "1 / 1" e o usuario nao via qual foto ia ser enviada.
    if(escolhida){
      const alvo=a.alvos[0]||'';
      // ANTES -> DEPOIS, lado a lado: a foto de hoje e a que vai entrar. Antes a
      // imagem escolhida aparecia solta embaixo, sem relacao com a atual.
      const comparacao=el('div',undefined,'grupo-foto-troca');
      const antes=el('div',undefined,'grupo-foto-coluna');
      antes.append(el('small',tr('Foto atual'),'grupo-foto-rotulo'),quadroFotoDoGrupo(alvo));
      const seta=el('span','→','grupo-foto-seta');
      seta.setAttribute('aria-hidden','true');
      const depois=el('div',undefined,'grupo-foto-coluna');
      const imagem=el('img',undefined,'grupo-foto-img');
      imagem.alt=tr('Nova foto');
      imagem.dataset.fotoEscolhida=alvo;
      const src=miniaturaDoGrupo(alvo,escolhida);
      if(src)imagem.src=src;
      else imagem.hidden=true;
      const quadroNovo=el('div',undefined,'grupo-foto-atual');
      const pendenteNovo=el('span','…','grupo-foto-pendente');
      pendenteNovo.hidden=!!src;
      quadroNovo.append(imagem,pendenteNovo);
      depois.append(el('small',tr('Nova foto'),'grupo-foto-rotulo'),quadroNovo);
      comparacao.append(antes,seta,depois);
      box.append(comparacao);
      // A ponte da aba manda a miniatura logo depois da escolha; aqui so falta
      // quando a tarefa veio de um envio salvo (a miniatura nao acompanha o rascunho).
      if(!src)pedirMiniaturaDoGrupo(alvo,escolhida);
    }
    box.append(el('p',escolhida?tr('Imagem escolhida')+' · 1 / 1':tr('Nenhuma imagem escolhida'),'muted'));
    const linha=el('div',undefined,'envio-acoes');
    const escolher=button(tr(a.conteudo?'TROCAR IMAGEM':'ESCOLHER IMAGEM'),()=>{
      if(!a.alvos.length){aviso(tr('Escolha o grupo antes da imagem.'));return}
      // A foto do grupo NAO pode usar a pendencia generica: aquele retorno grava
      // em tarefaImagem e o token nunca chegava em `conteudo`, entao trocar a foto
      // de novo ficava preso na primeira imagem ate reabrir o app.
      fotoPendente=a;
      const ponte=(typeof ponteAvulsa==='function'&&ponteAvulsa())||window.AvulsoBridge||window.FluxosBridge;
      if(ponte&&ponte.escolherMidia)ponte.escolherMidia('IMAGEM');
      else aviso(tr('Não foi possível abrir a galeria.'));
    });
    // Remover a foto e uma TAREFA: troca a imagem ou deixa o grupo sem foto.
    // Recarregar a tela aqui apagava o resto do que estava montado.
    const remover=button(tr('REMOVER FOTO'),()=>{a.conteudo='';a.fotoRemovida=true;revalidarGrupo(a);desenharAvulso()},'danger');
    linha.append(escolher,remover);
    box.append(linha);
    const explicacao=a.conteudo?tr('A foto será trocada pela imagem escolhida.')
      :(a.fotoRemovida?tr('A foto do grupo será removida.'):tr('Sem imagem, tocar em ENVIAR AGORA remove a foto do grupo.'));
    box.append(el('p',explicacao,'muted'));
  }
  if(a.tipo==='GRUPO_NOME'){
    box.append(el('p',tr('Troca o nome do grupo escolhido. Escolha um grupo por vez.'),'muted'));
    const campo=vincular(a,'conteudo',input(box,tr('Novo nome do grupo'),a.conteudo||'',v=>{
      a.conteudo=String(v||'').slice(0,100);atualizarResumoDoPainel(box,a)},false));
    campo.setAttribute('maxlength','100');
  }
  if(a.tipo==='GRUPO_RESTRICAO'){
    box.append(el('p',tr('Bloqueada: só administradores mudam nome, foto e descrição. Desbloqueada: todos os participantes podem editar. Escolha um grupo por vez.'),'muted'));
    if(!a.conteudo)a.conteudo='1';
    const secaoRestricao=el('div',undefined,'loc-modo');
    [['1',tr('Bloquear a edição')],['0',tr('Liberar a edição')]].forEach(function(par){
      const b=button(par[1],()=>{a.conteudo=par[0];render()},a.conteudo===par[0]?'primary':'');
      b.setAttribute('aria-pressed',String(a.conteudo===par[0]));
      secaoRestricao.append(b);
    });
    box.append(secaoRestricao);
  }
  if(a.tipo==='GRUPO_TOPICO'){
    box.append(el('p',tr('A descrição aparece para todos os participantes. Deixe vazio para remover o tópico. Escolha um grupo por vez.'),'muted'));
    const campoTopico=vincular(a,'conteudo',input(box,tr('Texto do tópico'),a.conteudo||'',v=>{
      a.conteudo=String(v||'').slice(0,512);atualizarResumoDoPainel(box,a)},true));
    campoTopico.setAttribute('maxlength','512');
    if(a.conteudo)box.append(button(tr('REMOVER TÓPICO'),()=>{a.conteudo='';render()}));
  }
  if(a.tipo==='GRUPO_ANUNCIO'){
    box.append(el('p',tr('No modo anúncio só os administradores podem falar no grupo. Escolha um grupo por vez.'),'muted'));
    const opcoes=[['1',tr('Ativar o modo anúncio')],['0',tr('Desativar o modo anúncio')]];
    if(!a.conteudo)a.conteudo='1';
    const secao=el('div',undefined,'loc-modo');
    opcoes.forEach(function(par){
      const b=button(par[1],()=>{a.conteudo=par[0];render()},a.conteudo===par[0]?'primary':'');
      b.setAttribute('aria-pressed',String(a.conteudo===par[0]));
      secao.append(b);
    });
    box.append(secao);
  }
  if(a.tipo==='GRUPO_SAIR'){
    // Sair remove o grupo (e a conversa) da conta. A API nao tem "apagar para todos":
    // se esta conta for a ultima participante, o grupo deixa de existir.
    box.append(el('p',tr('Sai dos grupos escolhidos: a conversa some da sua conta. Se você for o último participante, o grupo deixa de existir. Pode escolher vários.'),'muted'));
  }
  // Mantem alvos e a lista de grupos em sincronia quando o painel redesenha.
  if(typeof a.grupos!=='object')a.grupos=a.alvos;
  enveloparPintar();
}
}

/**
 * Painel de criar grupo / tornar administradores na aba ENVIOS. O gerador substitui o
 * ramo vazio do editor por uma chamada a esta funcao (o editor de perfis nao tem os
 * tiles, mas o patch precisa casar nos dois arquivos).
 */
function grupoDaTarefa(box,a){
  if(TIPOS_GRUPO.indexOf(a.tipo)>=0){grupoExistenteDaTarefa(box,a);return}
  if(a.tipo==='CRIAR_GRUPO'){
    box.append(el('p',tr('Cria um grupo novo com os participantes escolhidos. O primeiro entra como administrador; toque em ADM / NÃO ADM para mudar quem administra.'),'muted'));
    vincular(a,'conteudo',input(box,tr('Nome do grupo'),a.conteudo||'',v=>a.conteudo=String(v||'').slice(0,100),false));
    ajudaParticipantes(box,a,true);
    return;
  }
  const cardGrupo=el('div',undefined,'grupo-alvo');
  const pintarGrupo=()=>{
    cardGrupo.replaceChildren();
    if(!a.grupo){
      cardGrupo.append(el('p',tr('Escolha o grupo que vai receber os administradores.'),'muted'));return
    }
    const atualNome=rotuloDestino(a.grupo)||'';
    cardGrupo.append(el('p',tr('Grupo escolhido'),'muted'),el('strong',atualNome||a.grupo));
    if(atualNome)cardGrupo.append(el('small',a.grupo));
  };
  const escolherGrupo=button(tr('ESCOLHER GRUPO'),()=>{
    const destino=v=>{a.grupo=v&&v[0]?String(v[0]):'';pintarGrupo();atualizarOpcoesParticipantes(a,false)};
    if(typeof abrirSeletorDestinos==='function'&&typeof AV!=='undefined'&&AV&&AV.dispositivo){
      abrirSeletorDestinos(a.grupo?[a.grupo]:[],destino,['grupos']);return
    }
    abrirSeletor(a.grupo?[a.grupo]:[],['grupos'],1,destino);
  });
  box.append(escolherGrupo,cardGrupo);
  pintarGrupo();
  ajudaParticipantes(box,a,false);
}

function completarAvulso(root){
  const area=root||$('app');
  area.querySelectorAll('[data-avulso]').forEach(x=>x.remove());
  limparResultadoSeVazio();
  // Ordem da aba: conta, destinatarios, tarefas (desenhadas pelo render), envio.
  const conta=el('div');conta.dataset.avulso='conta';
  desenharContaAvulsa(conta);
  const destinatarios=el('div');destinatarios.dataset.avulso='destinatarios';
  desenharDestinos(destinatarios);
  const envio=el('div');envio.dataset.avulso='envio';
  desenharEnvio(envio);
  area.insertBefore(conta,area.firstChild);
  area.insertBefore(destinatarios,conta.nextSibling);
  area.append(envio);
  // A aba foi redesenhada (fechou/abriu, voltou de outra tela): se havia um envio
  // rodando, a janela volta no ponto em que estava em vez de aparecer em 0%.
  if(window.AvulsoBridge&&typeof window.AvulsoBridge.retomarProgresso==='function'&&!AV.painelRetomado){
    AV.painelRetomado=true;
    try{window.AvulsoBridge.retomarProgresso()}catch(e){}
  }
}
// A aba avulsa usa AvulsoBridge; o codigo herdado do editor procura FluxosBridge.
// Sem este apelido, botoes como "SELECIONAR ARQUIVOS" nao faziam nada.
function ponteAvulsa(){return window.AvulsoBridge||null}
(function ligarPonteAvulsa(){
  if(!window.AvulsoBridge)return;
  // Nao sobrescreve uma ponte real do editor, se houver.
  if(window.FluxosBridge===window.AvulsoBridge)return;
  if(window.FluxosBridge&&window.FluxosBridge!==window.AvulsoBridge)return;
  try{window.FluxosBridge=window.AvulsoBridge}catch(e){}
})();
const ROTULO_TIPO={TEXTO:'Texto',IMAGEM:'Imagem',VIDEO:'Vídeo',AUDIO:'Áudio',DOCUMENTO:'Arquivo',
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
function resumoTarefa(a){
  const t=a.tarefaTexto||{};
  if(a.tipo==='TEXTO')return (a.conteudo||'').slice(0,60);
  if(a.tipo==='IMAGEM'||a.tipo==='VIDEO'||a.tipo==='AUDIO'||a.tipo==='DOCUMENTO'){
    const md=a.tarefaImagem||a.tarefaVideo||a.tarefaAudio||a.tarefaDocumento||{};
    const chave=a.tipo==='IMAGEM'?'imagens':a.tipo==='VIDEO'?'videos':a.tipo==='AUDIO'?'audios':'documentos';
    const n=Array.isArray(md[chave])&&md[chave].length?md[chave].length:(a.conteudo?1:0);
    const nome=a.tipo==='IMAGEM'?(n>1?'imagens':'imagem'):a.tipo==='VIDEO'?(n>1?'vídeos':'vídeo'):
      a.tipo==='AUDIO'?(n>1?'áudios':'áudio'):(n>1?'arquivos':'arquivo');
    return n?(n+' '+tr(nome)):tr('Nenhuma mídia');
  }
  if(a.tipo==='STATUS_TEXTO'||a.tipo==='RESPONDER_STATUS')return (a.conteudo||'').slice(0,60);
  if(a.tipo==='STATUS_IMAGEM'||a.tipo==='STATUS_VIDEO'){
    const md=a.tarefaImagem||a.tarefaVideo||{};
    return (md.legenda||'').slice(0,60)||(a.conteudo?'1 mídia':'Nenhuma mídia');
  }
  if(a.tipo==='CHAMADA'){const partes=[a.conteudo?tr('Áudio selecionado'):tr('Nenhum áudio selecionado')];
    if(a.chamadaAudioUrl)partes.push(tr('URL do áudio'));if(a.chamadaDuracao)partes.push(a.chamadaDuracao+' s');return partes.join(' · ')}
  if(a.tipo==='LINK')return (a.conteudo||'').slice(0,60);
  if(a.tipo==='ENQUETE')return (a.conteudo||'').slice(0,60);
  if(a.tipo==='LOCALIZACAO')return tr(a.localizacao&&a.localizacao.atual?'Localização atual':'Localização fixa');
  if(a.tipo==='OBTER_AVATAR'){
    const quantos=(a.avatarSelecionados||a.alvos||[]).length;
    if(a.conteudo)return (a.conteudo||'').slice(0,40)+(quantos?' + '+quantos:'');
    return quantos?quantos+' '+tr(quantos===1?'contato ou grupo':'contatos ou grupos'):tr('Escolha o número ou os contatos');}
  if(a.tipo==='ADICIONAR_AVATAR_AGENDA')return tr(a.conteudo==='SO_SEM_FOTO'?'Só os contatos sem foto':'Todos os contatos');
  if(a.tipo==='REMOVER_AVATAR_AGENDA')return tr('Apaga as fotos da agenda');
  if(a.tipo==='PERFIL_NOME')return (a.conteudo||'').slice(0,60)||tr('Nome do perfil');
  if(a.tipo==='MARCAR_LIDA'){
    const n=(a.alvos||a.avatarSelecionados||[]).length;
    return (a.conteudo||tr('A mensagem recebida'))+' · '+(n?n+' '+tr(n===1?'contato ou grupo':'contatos ou grupos'):tr('Escolha os contatos ou grupos'));}
  if(a.tipo==='CRIAR_GRUPO'){
    const n=(a.participantes||a.alvos||[]).length,adm=(a.admins||[]).length;
    return (a.conteudo||tr('Sem nome'))+' · '+n+' '+tr(n===1?'participante':'participantes')+(adm?' · '+adm+' ADM':'');}
  if(a.tipo==='GERENCIAR_ADMIN'){
    const n=(a.participantes||[]).length;
    return (n?n+' '+tr(n===1?'administrador':'administradores'):tr('Escolha o grupo'))+(a.grupo?' · '+a.grupo:'');}
  if(a.tipo==='GRUPO_IMAGEM'){
    const grupo=(a.alvos||[])[0];
    const alvo=grupo?(rotuloDestino(grupo)||grupo):tr('Escolha o grupo');
    return (a.conteudo?tr('Trocar a foto'):tr('Remover a foto'))+' · '+alvo;}
  if(a.tipo==='GRUPO_NOME'){
    // Enquanto o nome nao e digitado, o resumo mostra so o grupo escolhido.
    const nome=String(a.conteudo||'').trim(), grupo=a.alvos&&a.alvos.length?(rotuloDestino(a.alvos[0])||a.alvos[0]):'';
    return [nome||tr('Sem nome'),grupo].filter(Boolean).join(' · ');}
  if(a.tipo==='GRUPO_ANUNCIO')return (a.conteudo==='0'?tr('Desativar'):tr('Ativar'))+' · '+(rotuloDestino((a.alvos||[])[0])||tr('Escolha o grupo'));
  if(a.tipo==='GRUPO_SAIR'){
    const n=(a.alvos||[]).length;
    return n?n+' '+tr(n===1?'grupo':'grupos'):tr('Escolha os grupos');}
  return (t.mensagem||'').slice(0,60);
}
/**
 * Depois de adicionar uma tarefa, garante que ela (a ultima) apareca aberta.
 * O render do editor nao reaplica a abertura no painel ja existente, entao o
 * painel novo ficava recolhido.
 */
function abrirUltimaTarefa(){
  const paineis=$('app').querySelectorAll('.task-panel');
  if(!paineis.length)return;
  const ultimo=paineis[paineis.length-1];
  ultimo.open=true;
  ultimo.scrollIntoView&&ultimo.scrollIntoView({block:'nearest'});
}
/**
 * Botao voltar do Android na aba ENVIOS: fecha o que esta por cima, de dentro
 * para fora, como um app normal. Devolve true quando fechou alguma coisa.
 */
window.avulsoVoltar=function(){
  // A tela de contatos/grupos NAO e overlay: abrirSeletorDestinos() troca o #app
  // inteiro (render). Por isso ela nao aparecia no querySelector abaixo e o voltar
  // pulava direto para fechar a janela. O estado real esta na variavel `seletor`.
  if(typeof seletor!=='undefined'&&seletor){
    // Mesmo caminho do CANCELAR: descarta a selecao e volta para a aba ENVIOS.
    fecharSeletor(false);
    return true
  }
  const seletorTarefa=document.querySelector('.task-picker-overlay');
  if(seletorTarefa){
    // Mesmo caminho do CANCELAR: limpa o estado do seletor e redesenha a aba.
    if(typeof fecharSeletorTarefa==='function')fecharSeletorTarefa();
    else fecharJanela(seletorTarefa);
    return true
  }
  const camadas=['.avatar-overlay','.galeria-overlay','.salvos-overlay','.catalog-overlay','.progresso-overlay','.select-overlay','.exit-overlay','.map-overlay','.image-view-overlay','.remove-overlay'];
  for(const seletorCamada of camadas){
    const no=document.querySelector(seletorCamada);
    if(no){fecharJanela(no);return true}
  }
  const aberto=document.querySelector('details.task-panel[open]');
  if(aberto){
    // Mesmo caminho do toque no cabecalho: recolhe e tira de tarefasAbertas,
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
window.avulsoTemCamada=function(){
  try{
    if(typeof seletorTarefa!=='undefined'&&seletorTarefa)return true;
    if(typeof seletor!=='undefined'&&seletor)return true;
    // Durante a saida animada o estado ja e null, mas o cartao ainda esta na tela:
    // o voltar seguinte nao pode fechar o app no meio da animacao.
    if(document.querySelector('.picker-card'))return true;
    if(typeof galeria!=='undefined'&&galeria)return true;
  }catch(e){}
  return !!document.querySelector('.avatar-overlay,.task-picker-overlay,.galeria-overlay,.salvos-overlay,.catalog-overlay,'+
    '.progresso-overlay,.select-overlay,.exit-overlay,.map-overlay,.image-view-overlay,.remove-overlay,'+
    '.picker-card,details.task-panel[open]');
};
/** O painel antigo marcava um dos cabecalhos como atalho de teclado (bug do editor). */
function limparAtalhoDoSeletor(){
  document.querySelectorAll('.task-panel[data-tarefa-nova]').forEach(function(p){p.removeAttribute('data-tarefa-nova')});
}
function desenharAvulso(){
  if(!window.AvulsoBridge)return;
  const area=$('app');
  AV.desenhou=true;
  document.body.classList.add('aba-avulsa');
  // O render() do editor troca dataset.modo para 'editor' logo depois; comparar
  // 'avulso' aqui dava sempre diferente e a animacao de entrada rodava a cada
  // redesenho (a cada 5 s o ciclo de contas), fazendo a tela piscar.
  if(!AV.animou){
    AV.animou=true;
    area.classList.remove('view-enter');
    void area.offsetWidth;
    area.classList.add('view-enter')
  }
  camposErro=new WeakMap();
  if(seletor){render();return}
  // O render() do editor limpa #app e desenha o cartao de Tarefas. Os cartoes
  // avulsos entram depois e o de destinatarios vai para o topo.
  render();
  if(AV.abrirUltima){AV.abrirUltima=false;abrirUltimaTarefa()}
  limparAtalhoDoSeletor();
  // Abertura animada: por um instante depois de a aba abrir, todo cartao novo recebe
  // a animacao de entrada. Passado esse instante (o ciclo de contas redesenha a cada
  // 5 s) nada mais anima, então a tela nao fica piscando.
  if(!AV.abriuEm)AV.abriuEm=Date.now();
  if(Date.now()-AV.abriuEm<1800){
    Array.prototype.slice.call(area.querySelectorAll('.card')).forEach(function(card,ordem){
      if(card.classList.contains('avulso-entra'))return;
      card.classList.add('avulso-entra');
      card.style.animationDelay=(ordem*0.06)+'s';
    });
  }
}
desenharAvulso();
window.AvulsoBridge.carregarContas();
