const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
for(const m of ["opcao('Vídeo','video','VIDEO','Enviar um vídeo')","tarefa.tarefaVideo={legenda:'',visualizacaoUnica:false,comprimir:false}","a.tipo==='VIDEO'&&a.tarefaVideo?tr('Vídeo')","escolherMidia('VIDEO')","CFG_GALERIA","'ADICIONAR VÍDEOS','SELECIONAR VÍDEOS'","'Limite de 30 vídeos por tarefa.'","'Usar a mesma legenda em todos os vídeos'","'Legenda para todos os vídeos'","'Visualizar vídeo'","a.tipo==='VIDEO'?'Selecione um vídeo.'","a.tipo==='VIDEO'?'Enviar vídeo para'"])assert(html.includes(m),m);
const minis=[];let kind='';
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(){},escolherMidia(k){kind=k},miniatura(t){minis.push(t)}}}}),w=d.window;
const b=s=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===s);
w.iniciar();[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Texto específico').click();b('CRIAR PERFIL').click();
b('+ ADICIONAR TAREFA DE ENVIO').click();
const tiles=[...w.document.querySelectorAll('.task-picker-tile')];
assert.equal(tiles.length,31);assert.equal(tiles[3].querySelector('strong').textContent,'Vídeo');
assert(tiles[3].querySelector('.task-picker-icon svg'));
tiles[3].click();
assert.equal(w.eval('atual.etapas[0].acoes[0].tipo'),'VIDEO');
assert.deepEqual({...w.eval('atual.etapas[0].acoes[0].tarefaVideo')},{legenda:'',visualizacaoUnica:false,comprimir:false});
assert(b('SELECIONAR VÍDEOS'));assert(w.document.body.textContent.includes('Nenhum vídeo selecionado'));
assert(!w.document.querySelector('.task-panel').textContent.includes('mesma legenda'));
assert(w.document.body.textContent.includes('Comprimir vídeo'));
assert(w.document.body.textContent.includes('Enviar vídeo para'));assert(w.document.body.textContent.includes('Visualização única'));
assert(w.eval('perfilTexto(atual)'));
b('SELECIONAR VÍDEOS').click();assert.equal(kind,'VIDEO');
const t1='a'.repeat(32),t2='b'.repeat(32);
w.midiasRecebidas(JSON.stringify([t1,t2]),'');
assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),t1);
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaVideo.videos.length'),2);
assert(b('ADICIONAR VÍDEOS'));assert(w.document.body.textContent.includes('Vídeo selecionado'));
assert.equal(w.document.querySelectorAll('.image-preview-card').length,0);
assert(w.document.querySelector('.task-panel').textContent.includes('2 / 30'));
b('Gerenciar mídias').click();assert(w.document.querySelector('.galeria-overlay'));
assert.deepEqual(minis,[t1,t2]);
assert.equal(w.document.querySelectorAll('.galeria-list .image-preview-card').length,2);
assert.equal(w.document.querySelectorAll('[aria-label="Visualizar vídeo"]').length,2);
assert(w.document.body.textContent.includes('Legenda 1'));assert(w.document.body.textContent.includes('Legenda 2'));
// legenda individual por vídeo
const areas=[...w.document.querySelectorAll('.image-preview-card textarea')];
areas[0].value='Primeira';areas[0].dispatchEvent(new w.Event('input'));
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaVideo.legenda'),'Primeira');
w.eval("atual.nome='V';atual.conta='1';atual.dispositivo='d';atual.gatilhos[0].texto='oi';atual.etapas[0].acoes[0].tarefaTexto.digitando=5;render();salvar()");
{const ja=w.document.querySelector('.problemas-overlay');
assert(ja,'salvar sem legenda deveria abrir a janela do que falta');
assert.match(ja.textContent,/legenda/);}
areas[1].value='Segunda';areas[1].dispatchEvent(new w.Event('input'));
// legenda comum
const comum=[...w.document.querySelectorAll('.forward-option input')].find(x=>x.parentElement.textContent.includes('mesma legenda'));
comum.click();
assert(w.document.body.textContent.includes('Legenda para todos os vídeos'));
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaVideo.legendaComum'),'Primeira');
w.eval("atual.etapas[0].acoes[0].tarefaVideo.legendaComum='';render();salvar()");
// 12/12 (1.1.98): o SALVAR com problema nao escreve mais a reclamacao dentro do cartao --
// ele abre a janela "O QUE FALTA PARA SALVAR". A cobranca mudou de lugar, nao de sentido:
// a legenda vazia com 'digitando' ligado continua barrando a gravacao.
{const ja=w.document.querySelector('.problemas-overlay');
assert(ja,'salvar sem legenda deveria abrir a janela do que falta');
assert.match(ja.textContent,/legenda/);}
w.eval("atual.etapas[0].acoes[0].tarefaVideo.legendaComum='Geral';render();salvar()");
assert(w.eval('!!gravando'));
// remover um vídeo mantém o outro como principal
w.eval("atual.etapas[0].acoes[0].tarefaVideo.usarLegendaComum=false;render()");
[...w.document.querySelectorAll('.image-preview-card button')].find(x=>x.textContent==='REMOVER VÍDEO').click();
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaVideo.videos.length'),1);
assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),t2);
assert(w.voltarEditor());assert(!w.document.querySelector('.galeria-overlay'));
// limite de 30
b('ADICIONAR VÍDEOS').click();
w.midiasRecebidas(JSON.stringify(Array.from({length:30},(_,i)=>i.toString(16).padStart(32,'0'))),'');
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaVideo.videos.length'),30);
assert.match(w.document.querySelector('#status').textContent,/Limite de 30 vídeos/);
b('Gerenciar mídias').click();
assert.equal(w.document.querySelectorAll('.galeria-list .image-preview-card').length,30);
assert(w.document.querySelector('.galeria-overlay').textContent.includes('30 / 30'));
d.window.close();console.log('Vídeo: múltiplos, legenda individual/comum, remoção e limite OK');
