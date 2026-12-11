// Roda o editor num Chromium real: jsdom nao executava 'VER MAPA' nem media cores/recuos.
// Retargeteado em 10/12 (21:55) para o submenu em pilha, jeito AutoResponder: nao existe mais o
// .branch-wrap com trilho colorido por nivel -- agora cada item e' um card e o card de dentro e
// o proximo da pilha. O que continua valendo (e o que a pessoa cobrou) e' o recuo crescer sem
// estrangular a largura, a trilha acompanhar a digitacao e o nivel estar ESCRITO na tela.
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
  atual=f;editorAberto=true;render();
  // tres niveis criados pelos botoes reais do editor, nao por dados escritos a mao
  document.querySelector('[data-add-regra]').click();  // o + mais fundo e' o primeiro da pagina
  const b=atual.etapas[0];
  const item=b.opcoes[0];item.resposta='Resp|B';
  const filho=atual.etapas.find(e=>e.id===item.destino);filho.nome='IMÃ';render();
  document.querySelector('[data-add-regra]').click();  // o + mais fundo e' o primeiro da pagina
  const neto=atual.etapas.find(e=>e.id===filho.opcoes[0].destino);neto.nome='PERFURADO LOCAL';
  blocosVisiveis(atual).forEach(x=>blocosAbertos.add(x));render();});
 await p.waitForTimeout(400);

 // 1) VER MAPA precisa abrir e tem de citar o card pelo nome
 await p.getByRole('button',{name:/VER MAPA/i}).click();
 await p.waitForTimeout(400);
 if(!await p.evaluate(()=>!!document.querySelector('.map-overlay'))) throw new Error('VER MAPA nao abriu');
 if(!await p.evaluate(()=>/Regra 1 · MENU DE SERVIÇOS/.test(document.querySelector('.map-card').textContent)))
   throw new Error('mapa sem o nome do card: '+await p.evaluate(()=>document.querySelector('.map-card').textContent.slice(0,120)));
 console.log('VER MAPA abre e cita o card pelo nome: OK');
 await p.evaluate(()=>{const f=document.querySelector('.map-overlay');if(f)f.remove()});

 // 2) a trilha precisa acompanhar o que se digita, sem recarregar a tela
 await p.evaluate(()=>{const i=[...document.querySelectorAll('input')].find(x=>x.value==='Resp|B');i.value='Cliente quer catálogo';i.dispatchEvent(new Event('input',{bubbles:true}))});
 await p.waitForTimeout(200);
 const trilhas=await p.evaluate(()=>[...document.querySelectorAll('.branch-path')].map(x=>x.textContent));
 if(!trilhas.some(t=>t.includes('Cliente quer catálogo'))) throw new Error('trilha nao acompanhou a digitacao: '+JSON.stringify(trilhas));
 console.log('Trilha em tempo real: OK');

 // 3) o nivel tem de estar ESCRITO (nunca so cor) e a pilha precisa descer: cada card de dentro
 //    um pouco mais a direita que o do pai, sem sair da tela
 const niveis=await p.evaluate(()=>[...document.querySelectorAll('.branch-path b')].map(x=>x.textContent));
 if(!niveis.every(t=>/Nível \d/.test(t))) throw new Error('nivel nao escrito no card');
 // o card da raiz nao tem trilha (ela so' faz sentido dentro de um caminho): 3 cards = Nível 1 e 2
 if(!niveis.includes('Nível 2')) throw new Error('falta o card mais fundo: '+niveis.join(' | '));
 if(!await p.evaluate(()=>/IMÃ|PERFURADO/.test(document.body.textContent))) throw new Error('os nomes dos cards de dentro nao aparecem');
 // 23:05: nao existe mais card de opcao -- o card da regra mora DENTRO do card de fora. A pilha
 // medida e' a cadeia aninhada: filho no painel do pai, neto no painel do filho.
 const pilha=await p.evaluate(()=>{
   const cadeia=[];let x=document.querySelector('section.card .submenu-panel > section.branch-node');
   while(x){const r=x.getBoundingClientRect();cadeia.push({x:Math.round(r.x),y:Math.round(r.y),w:Math.round(r.width),
     receber:!!x.querySelector(':scope > .stage-content > .op-vinculo input'),
     mais:x.querySelectorAll(':scope > .stage-content > .submenu-panel > [data-add-regra]').length});
     x=x.querySelector(':scope > .stage-content > .submenu-panel > section.branch-node')}
   return cadeia});
 console.log('Cadeia aninhada (x,y,largura,receber,+):',pilha.map(c=>c.x+'/'+c.y+'/'+c.w+'/'+(c.receber?'R':'-')+'/'+c.mais).join(' > '));
 if(pilha.length<2) throw new Error('a cadeia aninhada tem poucos cards: '+pilha.length);
 if(pilha.some(c=>!c.receber)) throw new Error('card de dentro sem campo Receber');
 if(pilha.some(c=>c.mais!==1)) throw new Error('card de dentro sem exatamente um +: '+JSON.stringify(pilha.map(c=>c.mais)));
 if(pilha.some((c,i)=>i&&c.y<pilha[i-1].y)) throw new Error('card desenhado em cima do anterior');
 if(await p.evaluate(()=>document.querySelectorAll('.submenu-card').length)) throw new Error('voltou o card de opcao duplicado');

 // 4) a largura nao pode desabar a cada nivel (era o estrangulamento do recuo de 3,6rem)
 const larg=await p.evaluate(()=>[...document.querySelectorAll('.branch-node,.submenu-card')].map(n=>Math.round(n.getBoundingClientRect().width)));
 if(larg.some(w=>w<180)) throw new Error('conteudo estrangulado: '+JSON.stringify(larg));
 const recuo=await p.evaluate(()=>{const xs=[...document.querySelectorAll('.submenu-panel')].map(n=>Math.round(n.getBoundingClientRect().x));return xs});
 if(recuo.some(x=>x>412-120)) throw new Error('recuo comeu a tela: '+JSON.stringify(recuo));
 console.log('Larguras minimas:',Math.min(...larg)+'px | recuo dos paineis:',recuo.join(' > '));

 if(erros.length) throw new Error('erros de JS: '+erros.join(' | '));
 await b.close();
 console.log('Árvore no navegador real: mapa, trilha, pilha abaixo e largura OK');
})().catch(e=>{console.error('FALHOU:',e.message);process.exit(1)});
