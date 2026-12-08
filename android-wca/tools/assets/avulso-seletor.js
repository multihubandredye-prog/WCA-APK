function buscarCatalogo(tipo,forcar){
  if(!seletor)return;
  const chave=seletor.device+':'+tipo;
  if(!forcar&&catalogos[chave]){renderSeletor();return}
  // A aba avulsa usa AvulsoBridge; o editor usa FluxosBridge. O seletor serve aos dois.
  const ponte=seletor.destino?window.AvulsoBridge:window.FluxosBridge;
  if(!ponte||!ponte.buscarCatalogo){seletor.erros[tipo]=tr('Consulta de contatos indisponível.');renderSeletor();return}
  seletor.carregando[tipo]=true;delete seletor.erros[tipo];renderSeletor();
  ponte.buscarCatalogo(seletor.device,tipo,seletor.id);
}
function catalogoRecebido(id,tipo,json,erro){
  // O id volta da ponte como numero; comparar como texto cobre as duas formas.
  if(!seletor||String(id)!==String(seletor.id)||!seletor.tipos.includes(tipo))return;seletor.carregando[tipo]=false;if(erro)seletor.erros[tipo]=erro;else try{const dados=JSON.parse(json);if(!Array.isArray(dados))throw Error();catalogos[seletor.device+':'+tipo]=dados}catch(e){seletor.erros[tipo]=tr('Não foi possível ler a lista.')}renderSeletor()}
function fecharSeletor(aplicar){if(!seletor)return;if(aplicar){if(seletor.selecionados.size>seletor.limite){$('status').textContent=tr('Seleção excede o limite.');return}seletor.aplicar([...seletor.selecionados])}// `avulso` (e nao `destino`) diz que a tela do seletor e o proprio #app da aba: o
  // seletor da tarefa "Obter avatar" tambem usa a lista da aba, mas nao e overlay.
  const y=seletor.retornoY,avulso=!!seletor.avulso;
  if(avulso&&AV.pilhaSeletor&&AV.pilhaSeletor.length)AV.pilhaSeletor.pop();
  seletor=null;
  // Saida animada: a tela do seletor e o proprio #app, entao marca o cartao e so
  // redesenha quando o keyframe termina (ou na hora, se animacoes estao desligadas).
  // getAnimations() diz que o motor realmente anima; sem ele (ou com animacoes
  // desligadas) a tela fecha na hora, sem esperar um animationend que nao vem.
  const cartao=$('app')&&$('app').querySelector('.picker-card');
  const esperar=!!cartao&&typeof cartao.getAnimations==='function'&&!document.body.classList.contains('sem-animacao');
  const seguir=()=>{
    if(avulso){if(y!=null)window.scrollTo(0,y);desenharAvulso();return}
    trocarTela('conversas',()=>{render();window.scrollTo(0,y||0)})};
  if(!esperar){seguir();return}
  cartao.classList.add('saindo');
  let feito=false;const bem=()=>{if(feito)return;feito=true;seguir()};
  cartao.addEventListener('animationend',ev=>{if(ev.animationName==='wca-seletor-saida')bem()});
  setTimeout(bem,320)}
function renderSeletor(){if(!seletor)return;const root=$('app');root.replaceChildren();const s=seletor,c=el('div',undefined,'card picker-card');root.append(c);c.append(el('h2',tr('Escolher contatos e grupos')),el('p',tr('Conta selecionada')+': '+((AV.contas.find(x=>x.dispositivo===s.device)||{}).nome||s.device),'muted'));if(s.limite===1)c.append(el('p',tr('Escolha um só: marcar outro troca o anterior.'),'muted'));
 // A aba ENVIOS usa o MESMO seletor do editor: com marcarTipo, contatos e grupos
 // aparecem juntos e cada linha mostra o tipo (igual ao editor de perfis).
 if(s.marcarTipo)s.aba='todos';
 const tabs=el('div',undefined,'picker-tabs');tabs.setAttribute('role','tablist');if(!s.marcarTipo){['contatos','grupos'].forEach(tipo=>{const tab=button(tipo==='contatos'?tr('Contatos'):tr('Grupos'),()=>{s.aba=tipo;s.consulta='';s.mostrados=100;renderSeletor()},'picker-tab'+(s.aba===tipo?' active':''));tab.setAttribute('role','tab');tab.setAttribute('aria-selected',String(s.aba===tipo));tab.disabled=!s.tipos.includes(tipo);if(tab.disabled)tab.title=tr('Indisponível para o tipo de conversa ou tarefa escolhido.');tabs.append(tab)})};if(tabs.children.length)c.append(tabs);else c.append(el('p',tr('Contatos e grupos na mesma lista: a tarefa envia para os do mesmo tipo. Ao escolher os dois, cada tipo vira uma tarefa.'),'muted'));if(s.tipos.length===1)c.append(el('p',tr('As abas disponíveis dependem do tipo de conversa ou tarefa.'),'muted'));const busca=input(c,tr('Pesquisar por nome ou número'),s.consulta,v=>{s.consulta=v;s.mostrados=100;renderListaCatalogo(false)});busca.setAttribute('autocomplete','off');c.append(button(tr('ATUALIZAR LISTA'),()=>{
    buscarCatalogo(s.aba,true);
    // As contas tambem podem ter mudado: recarrega, e o catalogo volta quando a resposta chegar.
    if(s.destino&&window.AvulsoBridge&&window.AvulsoBridge.carregarContas){AV.contasEstado='carregando';window.AvulsoBridge.carregarContas()}
  }),el('p','','muted'));c.lastChild.id='catalogo-contagem';const escolhidos=el('div');escolhidos.id='selecionados-catalogo';c.append(escolhidos);const lista=el('div');lista.id='lista-catalogo';lista.setAttribute('tabindex','0');lista.setAttribute('aria-label',tr('Lista de contatos e grupos'));c.append(lista);lista.onscroll=()=>{if(lista.scrollTop+lista.clientHeight>=lista.scrollHeight-40&&s.mostrados<s.totalFiltrado){s.mostrados+=100;renderListaCatalogo(true)}};
  if(s.destino){
    const acoes=el('div',undefined,'footer-actions');
    acoes.append(button(tr('CANCELAR'),()=>fecharSeletor(false)));
    const concluir=button(tr('CONCLUIR')+' ('+s.selecionados.size+')',()=>fecharSeletor(true),'save-button');
    concluir.id='concluir-seletor';acoes.append(concluir);
    c.append(acoes);
  }renderListaCatalogo(false)}
function renderListaCatalogo(preservar){if(!seletor)return;const s=seletor,lista=$('lista-catalogo'),escolhidos=$('selecionados-catalogo'),contagem=$('catalogo-contagem');if(!lista||!escolhidos)return;const pos=preservar?lista.scrollTop:0,aberto=!!escolhidos.querySelector('details[open]');lista.replaceChildren();escolhidos.replaceChildren();if(contagem)contagem.textContent=s.selecionados.size+' '+tr('selecionado(s)');
  const botaoConcluir=$('concluir-seletor');if(botaoConcluir)botaoConcluir.textContent=tr('CONCLUIR')+' ('+s.selecionados.size+')';if(s.selecionados.size){const details=el('details');details.open=aberto;details.append(el('summary',tr('Ver selecionados')+' ('+s.selecionados.size+')'));const escolhidosLista=el('div',undefined,'chosen-list');[...s.selecionados].forEach(jid=>{const row=el('div',undefined,'chosen-row');row.append(el('span',jid),button(tr('REMOVER'),()=>{s.selecionados.delete(jid);renderListaCatalogo(true)},'danger'));escolhidosLista.append(row)});details.append(escolhidosLista);escolhidos.append(details)}const carregandoAgora=s.marcarTipo?s.tipos.some(t=>s.carregando[t]):s.carregando[s.aba];
  const erroAgora=s.marcarTipo?s.tipos.some(t=>s.erros[t]):s.erros[s.aba];
  if(carregandoAgora)lista.append(el('p',tr('Carregando lista…'),'muted'));if(erroAgora)lista.append(el('p',tr('Não foi possível carregar a lista. Tente atualizar.'),'notice'));
  // Lista combinada (tarefa de envio): contatos e grupos juntos, com o tipo em cada linha.
  const todas=!!s.marcarTipo;const dados=[];
  if(todas){for(const tipo of s.tipos)for(const it of (catalogos[s.device+':'+tipo]||[]))dados.push(Object.assign({},it,{ehGrupo:tipo==='grupos'}))}
  else{for(const it of (catalogos[s.device+':'+s.aba]||[]))dados.push(Object.assign({},it,{ehGrupo:s.aba==='grupos'}))}
  const q=s.consulta.trim().toLocaleLowerCase(),filtrados=dados.filter(x=>((x.nome||'')+' '+x.jid).toLocaleLowerCase().includes(q));s.totalFiltrado=filtrados.length;if(!carregandoAgora&&!erroAgora&&!filtrados.length)lista.append(el('p',tr('Nenhum resultado.'),'muted'));filtrados.slice(0,s.mostrados).forEach(item=>{const label=el('label',undefined,'picker-row'+(s.selecionados.has(item.jid)?' selected':'')),check=el('input');check.type='checkbox';check.checked=s.selecionados.has(item.jid);check.onchange=()=>{if(check.checked){
    // Limite 1 (grupo unico): marcar outro troca a escolha em vez de recusar.
    if(s.limite===1){s.selecionados.clear();s.selecionados.add(item.jid);renderListaCatalogo(true);return}
    if(s.selecionados.size>=s.limite){check.checked=false;$('status').textContent=tr('Seleção excede o limite.');return}
    s.selecionados.add(item.jid)}else s.selecionados.delete(item.jid);renderListaCatalogo(true)};const avatar=el('span',(item.nome||item.jid||'?').slice(0,1).toUpperCase(),'picker-avatar'),texto=el('span',undefined,'picker-info');texto.append(el('strong',item.nome||item.jid),el('small',item.nome?item.jid:''),el('span',item.ehGrupo?tr('GRUPO'):tr('CONTATO'),'picker-tipo'));label.append(avatar,texto,check);lista.append(label)});lista.scrollTop=pos}
