// Roda o editor num Chromium real: jsdom nao executava 'VER MAPA' nem media cores/recuos.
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
   etapas:[{id:'b1',acoes:[{tipo:'TEXTO',conteudo:'Menu',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}],opcoes:[],mostrarMenu:true,posicaoMenu:1,regras:[{id:'r1'},{id:'r2'}]}]};
  documento={versao:1,fluxos:[JSON.parse(JSON.stringify(f)),JSON.parse(JSON.stringify(f))]};
  atual=f;editorAberto=true;prepararRegras(atual.etapas[0]);
  const b=atual.etapas[0];
  const B={resposta:'B',descricao:'',destino:'',regra:'r2'};b.opcoes.push(B);caminhoResposta(atual,B,'REGRA');
  const rB=atual.etapas.find(e=>e.id===B.destino);
  const rb={resposta:'Resp|B',descricao:'',destino:'',regra:rB.regras[0].id};rB.opcoes.push(rb);caminhoResposta(atual,rb,'TAREFAS');
  blocosVisiveis(atual).forEach(x=>blocosAbertos.add(x));render();});
 await p.waitForTimeout(400);

 // 1) VER MAPA precisa abrir (a funcao usava trilhaCaminho fora de escopo e lancava ReferenceError)
 await p.getByRole('button',{name:/VER MAPA/i}).click();
 await p.waitForTimeout(400);
 if(!await p.evaluate(()=>!!document.querySelector('.map-overlay'))) throw new Error('VER MAPA nao abriu');
 if(!await p.evaluate(()=>/Bloco 1/.test(document.querySelector('.map-card').textContent))) throw new Error('mapa sem conteudo');
 console.log('VER MAPA abre e lista o fluxo: OK');
 await p.evaluate(()=>{const f=document.querySelector('.map-overlay');if(f)f.remove()});

 // 2) a trilha precisa acompanhar o que se digita, sem recarregar a tela
 await p.evaluate(()=>{const i=[...document.querySelectorAll('input')].find(x=>x.value==='Resp|B');i.value='Cliente quer catálogo';i.dispatchEvent(new Event('input',{bubbles:true}))});
 await p.waitForTimeout(200);
 const trilhas=await p.evaluate(()=>[...document.querySelectorAll('.branch-path')].map(x=>x.textContent));
 if(!trilhas.some(t=>t.includes('Cliente quer catálogo'))) throw new Error('trilha nao acompanhou a digitacao: '+JSON.stringify(trilhas));
 console.log('Trilha em tempo real: OK');

 // 3) uma cor por profundidade (nunca so cor: o texto do nivel tambem aparece)
 const cores=await p.evaluate(()=>[...document.querySelectorAll('.branch-wrap')].map(n=>getComputedStyle(n).borderLeftColor));
 if(new Set(cores).size<2) throw new Error('niveis com a mesma cor: '+JSON.stringify(cores));
 const niveis=await p.evaluate(()=>[...document.querySelectorAll('.branch-path b')].map(x=>x.textContent));
 if(!niveis.every(t=>/Nível \d/.test(t))) throw new Error('nivel nao escrito no cabecalho');
 console.log('Cor por profundidade + nivel escrito: OK');

 // 4) a largura nao pode desabar a cada nivel
 const larg=await p.evaluate(()=>[...document.querySelectorAll('.branch-node')].map(n=>Math.round(n.getBoundingClientRect().width)));
 if(larg.some(w=>w<180)) throw new Error('conteudo estrangulado: '+JSON.stringify(larg));
 console.log('Larguras:',larg.map(w=>w+'px').join(' > '));

 if(erros.length) throw new Error('erros de JS: '+erros.join(' | '));
 await b.close();
 console.log('Árvore no navegador real: mapa, trilha em tempo real, cores e largura OK');
})().catch(e=>{console.error('FALHOU:',e.message);process.exit(1)});
