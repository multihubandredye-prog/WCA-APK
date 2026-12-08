/* O botão voltar do Android dentro do editor de perfil.

   Bug relatado: mudar qualquer informação e tocar em voltar fechava a janela na
   hora, sem a tela SALVAR E SAIR / DESCARTAR / CANCELAR. A Activity chamava
   voltarEditor() na tela da LISTA (que roda outra WebView, sem `atual`) em vez de
   na tela do editor; o "false" que voltava era lido como "pode fechar".

   Aqui ficam os três caminhos do editor: sem alteração, com alteração e a tela de
   saída (cancelar mantém, descartar fecha sem salvar, salvar e sair salva). */
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const HTML=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');
const PERFIL=JSON.stringify({versao:1,fluxos:[{id:'p1',nome:'Teste',conta:'5511999999999',dispositivo:'dev',inicio:'e1',
  origem:'AMBOS',tipoGatilho:'QUALQUER',operadorGatilhos:'OU',ativo:true,incluirProprias:false,
  gatilhos:[{tipo:'QUALQUER',comparacao:'IGUAL',texto:'',formatos:[]}],
  etapas:[{id:'e1',acoes:[],opcoes:[],mostrarMenu:true}]}]});

function abrir(){
  const estado={fechou:[],salvos:[]};
  const d=new JSDOM(HTML,{runScripts:'dangerously',beforeParse(w){
    w.scrollTo=()=>{};w.confirm=()=>false;w.editorInicial='p1';w.wcaAnimacoes=false;
    w.FluxosBridge={carregar(){},salvar(s){estado.salvos.push(JSON.parse(s))},fecharEditor(ok){estado.fechou.push(ok)},execucaoDisponivel(){return true}}
  }});
  d.window.carregar(PERFIL);
  return {w:d.window,...estado,d,estado};
}
const botao=(w,t)=>[...w.document.querySelectorAll('button')].find(x=>x.textContent===t);

// 1) Sem alteração: volta direto e a janela fecha como "não salvo".
{
  const {w,fechou}=abrir();
  assert.equal(w.eval('voltarEditor()'),true);
  assert.deepEqual(fechou,[false],'sem alteração não abre a tela de saída');
  assert.equal(w.document.querySelector('.exit-overlay'),null);
}
// 2) Com alteração: a tela de saída aparece e NADA fecha.
{
  const {w,fechou,estado}=abrir();
  w.eval("atual.nome='Mudou'");
  assert.equal(w.eval('voltarEditor()'),true);
  assert.deepEqual(fechou,[],'com alteração a janela não pode fechar');
  const caixa=w.document.querySelector('.exit-overlay');
  assert.ok(caixa,'faltou a tela SALVAR E SAIR / DESCARTAR / CANCELAR');
  for(const t of ['SALVAR E SAIR','DESCARTAR','CANCELAR']) assert.ok(botao(w,t),'faltou '+t);
  // CANCELAR volta para o editor, com a alteração intacta.
  botao(w,'CANCELAR').click();
  assert.equal(w.document.querySelector('.exit-overlay'),null);
  assert.equal(w.eval('atual.nome'),'Mudou');
  assert.deepEqual(fechou,[]);
  // DESCARTAR fecha sem salvar.
  w.eval('voltarEditor()');
  botao(w,'DESCARTAR').click();
  assert.deepEqual(fechou,[false]);
  assert.equal(w.eval('atual'),null);
  assert.equal(estado.salvos.length,0);
}
// 3) SALVAR E SAIR: grava e fecha como salvo.
{
  const {w,fechou,estado}=abrir();
  w.eval("atual.nome='Mudou'");
  w.eval('voltarEditor()');
  botao(w,'SALVAR E SAIR').click();
  assert.equal(estado.salvos.length,1,'SALVAR E SAIR precisa gravar');
  w.eval("salvo(true,'ok')");
  assert.deepEqual(fechou,[true]);
}
// 4) Trocar de conta e voltar também cai na tela de saída (o caso do relato).
{
  const {w,fechou}=abrir();
  w.eval("escolherConta({dispositivo:'dev2',conta:'5511888888888',principal:false})");
  w.eval('voltarEditor()');
  assert.deepEqual(fechou,[],'trocar de conta não pode fechar a janela');
  assert.ok(w.document.querySelector('.exit-overlay'));
  assert.ok(botao(w,'SALVAR E SAIR'));
}
console.log('Voltar no editor: sem alteração, com alteração, cancelar, descartar e salvar OK');
