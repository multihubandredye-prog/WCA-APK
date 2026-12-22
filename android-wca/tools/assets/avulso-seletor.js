function searchCatalog(type,forcar){
  if(!seletor)return;
  const key=seletor.device+':'+type;
  if(!forcar&&catalogos[key]){renderSelector();return}
  // A aba avulsa usa AvulsoBridge; o editor usa FluxosBridge. O seletor serve aos dois.
  const bridge=seletor.target?window.AvulsoBridge:window.FluxosBridge;
  if(!bridge||!bridge.searchCatalog){seletor.erros[type]=tr('Consulta de contatos indisponível.');renderSelector();return}
  seletor.carregando[type]=true;delete seletor.erros[type];renderSelector();
  bridge.searchCatalog(seletor.device,type,seletor.id);
}
function catalogReceived(id,type,json,erro){
  // O id volta da ponte como numero; comparar como texto cobre as duas formas.
  if(!seletor||String(id)!==String(seletor.id)||!seletor.types.includes(type))return;seletor.carregando[type]=false;if(erro)seletor.erros[type]=erro;else try{const datas=JSON.parse(json);if(!Array.isArray(datas))throw Error();catalogos[seletor.device+':'+type]=datas}catch(e){seletor.erros[type]=tr('Não foi possível ler a lista.')}renderSelector()}
function closeSelector(apply){if(!seletor)return;if(apply){if(seletor.selecionados.size>seletor.limite){$('status').textContent=tr('Seleção excede o limite.');return}seletor.apply([...seletor.selecionados])}// `avulso` (e nao `destino`) diz que a tela do seletor e o proprio #app da aba: o
  // seletor da tarefa "Obter avatar" tambem usa a lista da aba, mas nao e overlay.
  const y=seletor.retornoY,avulso=!!seletor.avulso;
  if(avulso&&Standalone.pilhaSeletor&&Standalone.pilhaSeletor.length)Standalone.pilhaSeletor.pop();
  seletor=null;
  // Saida animada: a tela do seletor e o proprio #app, entao marca o cartao e so
  // redesenha quando o keyframe termina (ou na hora, se animacoes estao desligadas).
  // getAnimations() diz que o motor realmente anima; sem ele (ou com animacoes
  // desligadas) a tela fecha na hora, sem esperar um animationend que nao vem.
  const cartao=$('app')&&$('app').querySelector('.picker-card');
  const wait=!!cartao&&typeof cartao.getAnimations==='function'&&!document.body.classList.contains('no-animation');
  const follow=()=>{
    if(avulso){if(y!=null)window.scrollTo(0,y);renderStandalone();return}
    switchScreen('conversas',()=>{render();window.scrollTo(0,y||0)})};
  if(!wait){follow();return}
  cartao.classList.add('saindo');
  let done=false;const bem=()=>{if(done)return;done=true;follow()};
  cartao.addEventListener('animationend',ev=>{if(ev.animationName==='wca-seletor-saida')bem()});
  setTimeout(bem,320)}
function renderSelector(){if(!seletor)return;const root=$('app');root.replaceChildren();const s=seletor,c=el('div',undefined,'card picker-card');root.append(c);c.append(el('h2',tr('Escolher contatos e grupos')),el('p',tr('Conta selecionada')+': '+((Standalone.contas.find(x=>x.dispositivo===s.device)||{}).nameText||s.device),'muted'));if(s.limite===1)c.append(el('p',tr('Escolha um só: marcar outro troca o anterior.'),'muted'));
 // A aba ENVIOS usa o MESMO seletor do editor: com markType, contatos e grupos
 // aparecem juntos e cada linha mostra o tipo (igual ao editor de perfis).
 if(s.markType)s.aba='all';
 const tabs=el('div',undefined,'picker-tabs');tabs.setAttribute('role','tablist');if(!s.markType){['contacts','groups'].forEach(type=>{const tab=button(type==='contacts'?tr('Contatos'):tr('Grupos'),()=>{s.aba=type;s.query='';s.mostrados=100;renderSelector()},'picker-tab'+(s.aba===type?' active':''));tab.setAttribute('role','tab');tab.setAttribute('aria-selected',String(s.aba===type));tab.disabled=!s.types.includes(type);if(tab.disabled)tab.title=tr('Indisponível para o tipo de conversa ou tarefa escolhido.');tabs.append(tab)})};if(tabs.children.length)c.append(tabs);else c.append(el('p',tr('Contatos e grupos na mesma lista: a tarefa envia para os do mesmo tipo. Ao escolher os dois, cada tipo vira uma tarefa.'),'muted'));if(s.types.length===1)c.append(el('p',tr('As abas disponíveis dependem do tipo de conversa ou tarefa.'),'muted'));const search=input(c,tr('Pesquisar por nome ou número'),s.query,v=>{s.query=v;s.mostrados=100;renderListCatalog(false)});search.setAttribute('autocomplete','off');c.append(button(tr('ATUALIZAR LISTA'),()=>{
    searchCatalog(s.aba,true);
    // As contas tambem podem ter mudado: recarrega, e o catalogo volta quando a resposta chegar.
    if(s.target&&window.AvulsoBridge&&window.AvulsoBridge.loadAccount){Standalone.accountsState='carregando';window.AvulsoBridge.loadAccount()}
  }),el('p','','muted'));c.lastChild.id='catalogo-contagem';const escolhidos=el('div');escolhidos.id='selecionados-catalogo';c.append(escolhidos);const list=el('div');list.id='list-catalogo';list.setAttribute('tabindex','0');list.setAttribute('aria-label',tr('Lista de contatos e grupos'));c.append(list);list.onscroll=()=>{if(list.scrollTop+list.clientHeight>=list.scrollHeight-40&&s.mostrados<s.totalFiltrado){s.mostrados+=100;renderListCatalog(true)}};
  if(s.target){
    const actions=el('div',undefined,'footer-actions');
    actions.append(button(tr('CANCELAR'),()=>closeSelector(false)));
    const finish=button(tr('CONCLUIR')+' ('+s.selecionados.size+')',()=>closeSelector(true),'save-button');
    finish.id='finish-seletor';actions.append(finish);
    c.append(actions);
  }renderListCatalog(false)}
function renderListCatalog(preservar){if(!seletor)return;const s=seletor,list=$('list-catalogo'),escolhidos=$('selecionados-catalogo'),contagem=$('catalogo-contagem');if(!list||!escolhidos)return;const pos=preservar?list.scrollTop:0,aberto=!!escolhidos.querySelector('details[open]');list.replaceChildren();escolhidos.replaceChildren();if(contagem)contagem.textContent=s.selecionados.size+' '+tr('selecionado(s)');
  const finishButton=$('finish-seletor');if(finishButton)finishButton.textContent=tr('CONCLUIR')+' ('+s.selecionados.size+')';if(s.selecionados.size){const details=el('details');details.open=aberto;details.append(el('summary',tr('Ver selecionados')+' ('+s.selecionados.size+')'));const escolhidosList=el('div',undefined,'chosen-list');[...s.selecionados].forEach(jid=>{const row=el('div',undefined,'chosen-row');row.append(el('span',jid),button(tr('REMOVER'),()=>{s.selecionados.delete(jid);renderListCatalog(true)},'danger'));escolhidosList.append(row)});details.append(escolhidosList);escolhidos.append(details)}const loadingNow=s.markType?s.types.some(t=>s.carregando[t]):s.carregando[s.aba];
  const errorNow=s.markType?s.types.some(t=>s.erros[t]):s.erros[s.aba];
  if(loadingNow)list.append(el('p',tr('Carregando lista…'),'muted'));if(errorNow)list.append(el('p',tr('Não foi possível carregar a lista. Tente atualizar.'),'notice'));
  // Lista combinada (tarefa de envio): contatos e grupos juntos, com o tipo em cada linha.
  const todas=!!s.markType;const datas=[];
  if(todas){for(const type of s.types)for(const it of (catalogos[s.device+':'+type]||[]))datas.push(Object.assign({},it,{isGroup:type==='groups'}))}
  else{for(const it of (catalogos[s.device+':'+s.aba]||[]))datas.push(Object.assign({},it,{isGroup:s.aba==='groups'}))}
  const q=s.query.trim().toLocaleLowerCase(),filtrados=datas.filter(x=>((x.nameText||'')+' '+x.jid).toLocaleLowerCase().includes(q));s.totalFiltrado=filtrados.length;if(!loadingNow&&!errorNow&&!filtrados.length)list.append(el('p',tr('Nenhum resultado.'),'muted'));filtrados.slice(0,s.mostrados).forEach(item=>{const label=el('label',undefined,'picker-row'+(s.selecionados.has(item.jid)?' selected':'')),check=el('input');check.type='checkbox';check.checked=s.selecionados.has(item.jid);check.onchange=()=>{if(check.checked){
    // Limite 1 (grupo unico): marcar outro troca a escolha em vez de recusar.
    if(s.limite===1){s.selecionados.clear();s.selecionados.add(item.jid);renderListCatalog(true);return}
    if(s.selecionados.size>=s.limite){check.checked=false;$('status').textContent=tr('Seleção excede o limite.');return}
    s.selecionados.add(item.jid)}else s.selecionados.delete(item.jid);renderListCatalog(true)};const avatar=el('span',(item.nameText||item.jid||'?').slice(0,1).toUpperCase(),'picker-avatar'),text=el('span',undefined,'picker-info');text.append(el('strong',item.nameText||item.jid),el('small',item.nameText?item.jid:''),el('span',item.isGroup?tr('GRUPO'):tr('CONTATO'),'picker-type'));label.append(avatar,text,check);list.append(label)});list.scrollTop=pos}
