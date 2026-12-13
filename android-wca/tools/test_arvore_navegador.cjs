// Roda o editor num Chromium real: jsdom nao mede cor, recuo nem largura de verdade.
// 11/12, 09:20 — retargeteado para o modelo do GIF do AutoResponder: a tela do perfil e' a LISTA
// de cards curtos, tocar num card ABRE A TELA da regra, e o card de dentro e' outra linha curta
// que abre outra tela. O que a pessoa cobrou continua sendo medido aqui: nada pode ser desenhado
// por cima de nada, o nivel tem de estar ESCRITO (nunca so cor), e descer 6 regras nao pode
// estrangular a largura de escrita (no desenho antigo, 20 niveis sobravam 55px).
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
const raiz=path.resolve(__dirname,'../..');
(async()=>{
 const b=await chromium.launch();const p=await b.newPage({viewport:{width:412,height:900}});
 const erros=[];p.on('pageerror',e=>erros.push(String(e)));
 await p.setContent(fs.readFileSync(path.join(raiz,'android-wca/app/src/main/assets/tarefas-editor.html'),'utf8'));
 await p.evaluate(()=>{window.FluxosBridge={carregar(){},salvar(){}};window.confirm=()=>true;
  try{fecharCatalogo()}catch(e){};try{fecharSeletorTarefa()}catch(e){}});
 await p.evaluate(()=>{
  const f={id:'f1',nome:'P',conta:'5511999999999',dispositivo:'d1',ativo:true,origem:'AMBOS',tipoGatilho:'TEXTO',comparacao:'IGUAL',gatilho:'oi',inicio:'b1',atendimento:true,
   etapas:[{id:'b1',nome:'MENU DE SERVIÇOS',acoes:[{tipo:'TEXTO',conteudo:'Menu',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}],opcoes:[],mostrarMenu:true,posicaoMenu:1}]};
  documento={versao:1,fluxos:[JSON.parse(JSON.stringify(f)),JSON.parse(JSON.stringify(f))]};
  atual=f;editorAberto=true;render();});
 await p.waitForTimeout(400);

 // 1) 11/12, 15:26: a lista saiu da tela do perfil e foi para a TELA DO MENU. O perfil mostra a
 // porta (EDITAR/ADICIONAR REGRAS); um toque nela expoe a fila de cards curtos -- entao o re-targete
 // deste caso comeca pelo toque, e nao mais pela lista nativa da pagina.
 await p.evaluate(()=>{const g=document.querySelector('.rules-gate');if(!g)throw new Error('perfil sem a porta das regras');g.click()});
 await p.waitForTimeout(350);
 const lista=await p.evaluate(()=>{const r=document.querySelector('.rule-row');const rta=r&&r.getBoundingClientRect();
  return {rows:document.querySelectorAll('.rule-row').length,corpos:document.querySelectorAll('.stage-content').length,
   porta:!!document.querySelector('.rules-gate'),nome:r&&r.querySelector('.rule-nome').firstChild.textContent.trim(),
   w:rta&&Math.round(rta.width),x:rta&&Math.round(rta.x),h:rta&&Math.round(rta.height)}});
 if(lista.rows!==1||lista.corpos!==0) throw new Error('a lista nao e cards curtos: '+JSON.stringify(lista));
 if(!lista.porta) throw new Error('a tela do perfil nao tem a porta das regras');
 if(lista.nome!=='Regra 1 · MENU DE SERVIÇOS') throw new Error('o card curto nao cita o nome: '+lista.nome);
 if(lista.h<40||lista.h>160) throw new Error('o card curto nao e curto: '+lista.h+'px de altura');
 console.log('Lista: 1 card curto de '+lista.h+'px ('+lista.w+'px de largura), corpo nenhum, FAB presente: OK');

 // 2) VER MAPA ainda abre da tela de regras e cita o card pelo nome. A tela do menu esta' por
 // cima (modal), entao este toque e' na pagina do perfil: fecha a tela, cobra o mapa, reabre.
 await p.evaluate(()=>{const f=[...document.querySelectorAll('.tela-menu button')].find(b=>/FECHAR/.test(b.textContent));if(!f)throw new Error('tela do menu sem FECHAR');f.click()});
 await p.waitForTimeout(300);
 await p.getByRole('button',{name:/VER MAPA/i}).click();
 await p.waitForTimeout(400);
 if(!await p.evaluate(()=>!!document.querySelector('.map-overlay'))) throw new Error('VER MAPA nao abriu');
 if(!await p.evaluate(()=>/Regra 1 · MENU DE SERVIÇOS/.test(document.querySelector('.map-card').textContent)))
   throw new Error('mapa sem o nome do card: '+await p.evaluate(()=>document.querySelector('.map-card').textContent.slice(0,120)));
 console.log('VER MAPA abre e cita o card pelo nome: OK');
 await p.evaluate(()=>{const f=document.querySelector('.map-overlay');if(f)f.remove()});

 // 3) tocar no card abre a TELA da regra, e e' nela que o + cria o card de dentro
 await p.evaluate(()=>{const g=document.querySelector('.rules-gate');if(!g)throw new Error('porta sumiu depois do mapa');g.click()});
 await p.waitForTimeout(350);
 await p.evaluate(()=>document.querySelector('.rule-row').click());
 await p.waitForTimeout(250);
 if(!await p.evaluate(()=>!!document.querySelector('.regra-topo'))) throw new Error('tocar no card nao abriu a tela da regra');
 await p.evaluate(()=>{document.querySelector('.submenu-panel > [data-add-regra]').click();
  atual.etapas[0].opcoes[0].resposta='Resp|B';const filho=atual.etapas.find(e=>e.id===atual.etapas[0].opcoes[0].destino);filho.nome='IMÃ';render();});
 await p.waitForTimeout(250);
 // 11/12, 15:26: o + do menu desce sozinho para o card novo (descerNoMenu). Para cobrar a LINHA
 // CURTA do card de dentro, tem de subir um degrau -- e e' isso que o botao VOLTAR faz no toque real.
 await p.evaluate(()=>{const v=[...document.querySelectorAll('.tela-menu button')].find(b=>/VOLTAR/.test(b.textContent));if(v)v.click();});
 await p.waitForTimeout(250);
 const linha=await p.evaluate(()=>{const r=document.querySelector('.submenu-panel > .rule-row');
  return {tem:!!r,texto:r&&r.textContent.replace(/\s+/g,' ').trim().slice(0,80)}});
 if(!linha.tem) throw new Error('o + nao criou a linha curta do card de dentro');
 if(!/Opção 1 · IMÃ/.test(linha.texto)||!/Resp\|B/.test(linha.texto)) throw new Error('linha curta sem nome/receber: '+linha.texto);
 console.log('Card de dentro e linha curta: '+linha.texto);

 // 4) a trilha da tela acompanha a digitacao, sem recarregar nada
 await p.evaluate(()=>document.querySelector('.submenu-panel > .rule-row').click());
 await p.waitForTimeout(250);
 const antes=await p.evaluate(()=>document.querySelector('.regra-titulo .branch-path').textContent);
 await p.evaluate(()=>{const i=document.querySelector('.op-vinculo input');i.value='Cliente quer catálogo';i.dispatchEvent(new Event('input',{bubbles:true}))});
 await p.waitForTimeout(200);
 const depois=await p.evaluate(()=>document.querySelector('.regra-titulo .branch-path').textContent);
 if(!depois.includes('Cliente quer catálogo')) throw new Error('a trilha da tela nao acompanhou: '+antes+' -> '+depois);
 if(!/Nível \d/.test(depois)) throw new Error('o nivel nao esta escrito na tela: '+depois);
 console.log('Trilha da tela em tempo real: '+depois.replace(/\s+/g,' '));

 // 5) descer 6 regras por telas: a largura do card nao pode cair (era o estrangulamento do recuo)
 const degraus=[];
 for(let n=0;n<5;n++){
  // 13/12: com a tela do menu, o + JA' desce um degrau (descerNoMenu); o toque extra na linha era o
   // modelo antigo, em que criar nao abria nada. Um clique so', entao, e ele vale pelos dois.
   await p.evaluate(()=>{const m=document.querySelector('.submenu-panel > [data-add-regra]');if(!m)throw new Error('degrau sem + de submenu na tela');m.click()});
  await p.waitForTimeout(180);
  degraus.push(await p.evaluate(()=>{const s=document.querySelector('section.card,section.branch-node');const r=s.getBoundingClientRect();
   const t=document.querySelector('.regra-titulo');const tb=t&&t.getBoundingClientRect();
   return {titulo:document.querySelector('.regra-titulo strong').textContent.trim(),
    corpo:document.querySelectorAll('.stage-content').length,
    w:Math.round(r.width),x:Math.round(r.x),
    escrito:Math.round((document.querySelector('.op-vinculo input')||{getBoundingClientRect(){return{width:0}}}).getBoundingClientRect().width),
    mais:document.querySelectorAll('.submenu-panel > [data-add-regra]').length,
    nivel:(document.querySelector('.regra-titulo .branch-path b')||{}).textContent}}));
 }
 console.log('Descida (largura/x/escrevendo/nivel):',degraus.map(c=>c.w+'/'+c.x+'/'+c.escrito+'/'+c.nivel).join(' > '));
 if(degraus.some(c=>c.corpo!==1)) throw new Error('uma tela desenhou mais de um corpo de regra: '+JSON.stringify(degraus.map(c=>c.corpo)));
 if(degraus.some(c=>c.mais!==1)) throw new Error('tela sem exatamente um +: '+JSON.stringify(degraus.map(c=>c.mais)));
 if(degraus.some(c=>c.w<300)) throw new Error('card estrangulado em alguma tela: '+JSON.stringify(degraus.map(c=>c.w)));
 if(degraus.some(c=>c.escrito<260)) throw new Error('campo de escrita estrangulado: '+JSON.stringify(degraus.map(c=>c.escrito)));
 if(degraus.some(c=>c.x>60)) throw new Error('recuo comeu a tela: '+JSON.stringify(degraus.map(c=>c.x)));
 // cada tela nova comeca sem card de dentro: o + e a dica estao la, a lista nao
 if(await p.evaluate(()=>!document.querySelector('.submenu-panel p.muted'))) throw new Error('tela nova sem a dica de comecar');
 const novos=degraus.map(c=>c.titulo);
 // 12/12: a numera\u00e7\u00e3o passou a contar DENTRO do pai, ent\u00e3o o primeiro card de cada n\u00edvel
 // \u00e9 "Submenu 1" em todos os n\u00edveis -- isso \u00e9 o pedido (linha 31 do changelog), n\u00e3o o bug antigo
 // de dois cards com o mesmo nome na MESMA tela. O que continua proibido \u00e9 a descida n\u00e3o marcar
 // n\u00edvel: cada degrau tem de escrever o seu, sem repetir.
 if(!novos.every(t=>t==='Submenu 1')) throw new Error('o primeiro card de dentro nao se chama "Submenu 1": '+novos.join(' | '));
 const niveis=degraus.map(c=>c.nivel);
 if(new Set(niveis).size!==niveis.length) throw new Error('nivel repetido na descida: '+niveis.join(' | '));
 if(await p.evaluate(()=>document.querySelectorAll('.submenu-card').length)) throw new Error('voltou o card de opcao duplicado');

 // 6) voltar ate o fim devolve a lista, e o FAB volta a aparecer
 let voltas=0;
 while(await p.evaluate(()=>!!document.querySelector('.btn-voltar'))){await p.evaluate(()=>document.querySelector('.btn-voltar').click());await p.waitForTimeout(120);voltas++}
 if(voltas!==7) throw new Error('o voltar subiu '+voltas+' de 7 degraus (Regra 1, Opção 1 e mais 5)');
 if(!await p.evaluate(()=>!!document.querySelector('.rules-gate'))) throw new Error('voltando, sumiu a porta das regras');
 if(await p.evaluate(()=>document.querySelectorAll('.stage-content').length)) throw new Error('a lista voltou com corpo de regra');
 console.log('Voltar 6 degraus devolve a tela de regras: OK');

 if(erros.length) throw new Error('erros de JS: '+erros.join(' | '));
 await b.close();
 console.log('Árvore no navegador real: lista, tela, mapa, trilha e largura OK');
})().catch(e=>{console.error('FALHOU:',e.message);process.exit(1)});
