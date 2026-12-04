// Renderiza o editor num navegador real: o jsdom nao aplica CSS, entao defeitos
// de layout (display vencendo [hidden], elemento solto) passam batido por ele.
const assert=require('node:assert/strict'),fs=require('fs'),path=require('path');
const {chromium}=require('playwright');
const html='android-wca/app/src/main/assets/tarefas-editor.html';
(async()=>{
 const b=await chromium.launch();
 try{
  const p=await b.newPage({viewport:{width:412,height:915},deviceScaleFactor:2});
  await p.setContent(fs.readFileSync(html,'utf8'));
  await p.evaluate(()=>{iniciar();});
  await p.waitForTimeout(300);
  await p.evaluate(()=>{try{fecharCatalogo()}catch(e){};try{fecharSeletorTarefa()}catch(e){}});
  await p.evaluate(()=>{
   atual.nome='Teste';atual.conta='5511999999999';atual.dispositivo='d';
   atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi'}];
   atual.etapas=[{id:'e1',acoes:[{tipo:'ENQUETE',conteudo:'Qual?',opcoes:['A','B'],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}],opcoes:[{resposta:'A',destino:'e1'},{resposta:'B',destino:'e1'}],mostrarMenu:false}];
   atual.inicio='e1';render();
  });
  await p.evaluate(()=>document.querySelectorAll('details.task-panel').forEach(x=>x.open=true));
  await p.waitForTimeout(250);

  // 1) Desativado: o tempo NAO pode aparecer (o bug que o print mostrou).
  assert.equal(await p.locator('.poll-end-extras').isVisible(),false,'tempo visivel com a opcao desativada');
  assert.equal(await p.locator('.opcao-box').getAttribute('aria-pressed'),'false');
  assert.equal(await p.locator('.opcao-box-estado').textContent(),'Desativado');

  // 2) Um unico botao, ocupando a largura do painel (nada de tirinha solta).
  const caixa=await p.locator('.opcao-box').boundingBox();
  const painel=await p.locator('details.task-panel').first().boundingBox();
  const referencia=await p.locator('.forward-option').first().boundingBox();
  // O rem do editor encolhe com a largura da tela: comparar com os controles vizinhos.
  assert(caixa.height>=referencia.height*0.8,'botao baixo demais: '+caixa.height+' vs '+referencia.height);
  assert(caixa.width>=painel.width*0.8,'botao nao ocupa a largura: '+caixa.width+' de '+painel.width);
  assert(caixa.x>=painel.x,'botao fora do painel');

  // 3) Ativar revela o tempo, e ele some ao desativar.
  await p.locator('.opcao-box').click();await p.waitForTimeout(200);
  assert.equal(await p.locator('.poll-end-extras').isVisible(),true,'tempo nao apareceu ao ativar');
  assert.equal(await p.locator('.opcao-box-estado').textContent(),'Ativado');
  assert.equal(await p.evaluate(()=>atual.etapas[0].acoes[0].encerramentoMinutos),60);
  assert.equal(await p.locator('.poll-end-extras input').inputValue(),'60');

  await p.locator('.opcao-box').click();await p.waitForTimeout(200);
  assert.equal(await p.locator('.poll-end-extras').isVisible(),false,'tempo continuou visivel ao desativar');
  assert.equal(await p.evaluate(()=>atual.etapas[0].acoes[0].encerramentoMinutos),0);

  // 4) O campo de minutos tem rotulo e sufixo visiveis quando ativo.
  await p.locator('.opcao-box').click();await p.waitForTimeout(200);
  assert.equal(await p.locator('.poll-end-extras>label').textContent(),'Fechar a votação depois de');
  assert.equal(await p.locator('.poll-end-extras span').textContent(),'minutos');
  console.log('Enquete no navegador real: botão único, revelação do tempo e [hidden] OK');
 } finally { await b.close(); }
})().catch(e=>{console.error(e.message);process.exit(1)});
