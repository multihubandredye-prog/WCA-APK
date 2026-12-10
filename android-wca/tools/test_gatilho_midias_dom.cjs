const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');let saved;
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
for(const m of ["FORMATOS_MIDIA=","MIDIA:'Mídias'","MIDIA:'midia'","const base=['TEXTO','BOTAO','CARROSSEL','QUALQUER','LINK','MIDIA'","grupoE","'Limite de 10 formatos por gatilho.'","g.tipo==='MIDIA'","midia:'<rect"])assert(html.includes(m),m);
assert(!html.includes("QUALQUER','IMAGEM','AUDIO','VIDEO','DOCUMENTO'"));
const motor=fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java','utf8');
for(const m of ["BOAS_VINDAS, MIDIA","EnumSet.of(TipoEvento.IMAGEM,TipoEvento.AUDIO,TipoEvento.VIDEO,TipoEvento.DOCUMENTO)","case MIDIA:"])assert(motor.includes(m),m);
const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.scrollTo=()=>{};w.confirm=()=>true;w.FluxosBridge={carregar(){},salvar(s){saved=JSON.parse(s)}}}}),w=d.window;
const b=s=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===s);
w.iniciar();[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Texto específico').click();b('CRIAR PERFIL').click();
w.eval("atual.nome='M';atual.conta='1';atual.dispositivo='d';atual.gatilhos[0].texto='oi';atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'x',opcoes:[]});render()");
b('+ ADICIONAR GATILHO').click();
[...w.document.querySelectorAll('.catalog-item')].find(x=>x.querySelector('strong').textContent==='Mídias').click();
assert.deepEqual([...w.eval('atual.gatilhos.map(g=>g.tipo)')],['TEXTO','MIDIA']);
let card=[...w.document.querySelectorAll('.trigger-card')][1];
assert(card.querySelector('.trigger-icon svg'));
const chips=card.querySelectorAll('.format-chip');
assert.equal(chips.length,28);
chips[12].click();
assert.deepEqual([...w.eval('atual.gatilhos[1].formatos')],['.mp4']);
assert([...w.document.querySelectorAll('.trigger-card')][1].textContent.includes('.mp4'));
// E com texto bloqueia; OU salva com o formato
[...w.document.querySelectorAll('.trigger-tab')].find(x=>x.textContent.includes('(E)')).click();
w.salvar();assert(!saved);assert.match(w.document.querySelector('.erro-campo').textContent,/dois tipos/);
[...w.document.querySelectorAll('.trigger-tab')].find(x=>x.textContent.includes('(OU)')).click();
w.salvar();assert.deepEqual(saved.fluxos[0].gatilhos[1].formatos,['.mp4']);w.salvo(true,'OK');
w.eval('solicitarEditor(documento.fluxos[0])');
// legado IMAGEM renderiza; E no mesmo grupo cobra interseção
w.eval("atual.gatilhos.push({tipo:'IMAGEM',comparacao:'IGUAL',texto:'',formatos:['.jpg']});atual.gatilhos=atual.gatilhos.filter(g=>g.tipo!=='TEXTO');atual.operadorGatilhos='E';render()");
assert(w.document.body.textContent.includes('Imagem'));
w.salvar();assert.match(w.document.querySelector('.erro-campo').textContent,/não combinam/);
w.eval("atual.gatilhos[1].formatos=[];render()");
w.salvar();assert(saved.fluxos[0].gatilhos.length===2);w.salvo(true,'OK');
w.eval('solicitarEditor(documento.fluxos[0])');
// limite de 10 formatos com erro no campo
w.eval("atual.gatilhos[0].formatos=['.mp4','.mp3','.pdf','.jpg','.png','.ogg','.opus','.wav','.doc','.txt','.zip'];render()");
w.salvar();assert.match(w.document.querySelector('.erro-campo').textContent,/Limite de 10 formatos/);
d.window.close();console.log('Mídias: catálogo, chips, E por grupo, legado e limite OK');
