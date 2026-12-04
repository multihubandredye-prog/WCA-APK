const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
for(const m of ["galeria=null","function abrirGaleria","function fecharGaleria","function renderGaleria","function cartaoGaleria","function resumoMidias","function listaMidias","CFG_GALERIA","if(galeria)renderGaleria()",".galeria-overlay{position:fixed",".galeria-overlay>.galeria-dialog",".galeria-list{",".media-manage-row","'Gerenciar mídias'","'Mídias da tarefa'","'Nenhuma mídia selecionada.'"])assert(html.includes(m),m);
function boot(){
  let kind='';
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(){},escolherMidia(k){kind=k},miniatura(){}}}}),w=d.window;
  const b=s=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===s);
  w.iniciar();[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Texto específico').click();b('CRIAR PERFIL').click();
  b('+ ADICIONAR TAREFA DE ENVIO').click();
  return {d,w,b,kind:()=>kind};
}
// IMAGEM: cartão compacto, estrutura, comum, adicionar pela galeria, re-render, guarda dupla
{
  const {d,w,b,kind}=boot();
  [...w.document.querySelectorAll('.task-picker-tile')][2].click();
  b('SELECIONAR IMAGENS').click();
  const t1='a'.repeat(32),t2='b'.repeat(32);
  w.midiasRecebidas(JSON.stringify([t1,t2]),'');
  assert.equal(w.document.querySelectorAll('.image-preview-card').length,0);
  assert(w.document.querySelector('.task-panel').textContent.includes('2 / 30'));
  b('Gerenciar mídias').click();
  const ov=w.document.querySelector('.galeria-overlay');
  assert(ov);assert(ov.querySelector('.galeria-dialog'));assert(ov.querySelector('.galeria-list'));
  assert.equal(ov.querySelector('.galeria-dialog').getAttribute('role'),'dialog');
  assert.equal(ov.querySelector('.galeria-dialog').getAttribute('aria-modal'),'true');
  assert.equal(ov.querySelector('.galeria-head .muted').textContent,'2 / 30');
  assert.equal(ov.querySelectorAll('.image-preview-card').length,2);
  const comum=[...ov.querySelectorAll('.forward-option input')].find(x=>x.parentElement.textContent.includes('mesma legenda'));
  const areas=[...ov.querySelectorAll('.image-preview-card textarea')];
  areas[0].value='L1';areas[0].dispatchEvent(new w.Event('input'));
  areas[1].value='L2';areas[1].dispatchEvent(new w.Event('input'));
  comum.click();
  assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaImagem.legendaComum'),'L1');
  assert.equal(w.document.querySelectorAll('.galeria-list .image-preview-card textarea').length,0);
  assert(w.document.querySelector('.galeria-list').textContent.includes('Legenda para todas as imagens'));
  const comum2=[...w.document.querySelectorAll('.galeria-list .forward-option input')].find(x=>x.parentElement.textContent.includes('mesma legenda'));
  comum2.click();
  assert.deepEqual([...w.document.querySelectorAll('.galeria-list .image-preview-card textarea')].map(x=>x.value),['L1','L2']);
  // adicionar a partir da galeria mantém a galeria aberta via hook
  [...w.document.querySelectorAll('.galeria-overlay button')].find(x=>x.textContent==='ADICIONAR IMAGENS').click();
  assert.equal(kind(),'IMAGEM');assert(w.eval('pendente===atual.etapas[0].acoes[0]'));
  w.midiasRecebidas(JSON.stringify(['c'.repeat(32)]),'');
  assert(w.document.querySelector('.galeria-overlay'));
  assert.equal(w.document.querySelectorAll('.galeria-list .image-preview-card').length,3);
  assert.equal(w.document.querySelector('.galeria-head .muted').textContent,'3 / 30');
  // segunda abertura não duplica
  w.eval('abrirGaleria(atual.etapas[0].acoes[0])');
  assert.equal(w.document.querySelectorAll('.galeria-overlay').length,1);
  assert(w.voltarEditor());assert(!w.document.querySelector('.galeria-overlay'));
  d.window.close();
}
// AUDIO: ícones, sem legenda, sem comum, FECHAR
{
  const {d,w,b}=boot();
  [...w.document.querySelectorAll('.task-picker-tile')][4].click();
  b('SELECIONAR ÁUDIOS').click();
  w.midiasRecebidas(JSON.stringify(['c'.repeat(32),'d'.repeat(32)]),'');
  b('Gerenciar mídias').click();
  const ov=w.document.querySelector('.galeria-overlay');
  assert.equal(ov.querySelectorAll('.image-preview-card').length,2);
  assert.equal(ov.querySelectorAll('.image-preview-card svg').length,2);
  assert.equal(ov.querySelectorAll('textarea').length,0);
  assert(!ov.textContent.includes('mesma legenda'));
  b('FECHAR').click();assert(!w.document.querySelector('.galeria-overlay'));
  d.window.close();
}
// DOCUMENTO: ícone + legenda; galeria vazia abre com mensagem
{
  const {d,w,b}=boot();
  [...w.document.querySelectorAll('.task-picker-tile')][5].click();
  b('SELECIONAR ARQUIVOS').click();
  w.midiasRecebidas(JSON.stringify(['e'.repeat(32),'f'.repeat(32)]),'');
  b('Gerenciar mídias').click();
  const ov=w.document.querySelector('.galeria-overlay');
  assert.equal(ov.querySelectorAll('.image-preview-card svg').length,2);
  assert.equal(ov.querySelectorAll('.image-preview-card textarea').length,2);
  assert(w.voltarEditor());
  b('+ ADICIONAR TAREFA DE ENVIO').click();
  [...w.document.querySelectorAll('.task-picker-tile')][5].click();
  w.eval('abrirGaleria(atual.etapas[0].acoes[1])');
  const ov2=w.document.querySelector('.galeria-overlay');
  assert(ov2.textContent.includes('Nenhuma mídia selecionada.'));
  assert([...ov2.querySelectorAll('button')].some(x=>x.textContent==='SELECIONAR ARQUIVOS'));
  assert.equal(ov2.querySelectorAll('.image-preview-card').length,0);
  d.window.close();
}
// VIDEO: visualizar; iniciar limpa a galeria
{
  const {d,w,b}=boot();
  [...w.document.querySelectorAll('.task-picker-tile')][3].click();
  b('SELECIONAR VÍDEOS').click();
  w.midiasRecebidas(JSON.stringify(['a'.repeat(32),'b'.repeat(32)]),'');
  b('Gerenciar mídias').click();
  assert.equal(w.document.querySelectorAll('.galeria-list [aria-label="Visualizar vídeo"]').length,2);
  w.iniciar();assert(!w.document.querySelector('.galeria-overlay'));assert.equal(w.eval('galeria'),null);
  d.window.close();
}
console.log('Galeria: compacta inline, estrutura, comum, hook, vazia e limpeza OK');
