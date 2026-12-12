/*
 * Citação com ID informado + tempo de repetição do gatilho no atendimento.
 *
 * Roda de verdade o editor (jsdom): abre um perfil de atendimento, cria uma tarefa
 * de citação, troca a fonte da citação, salva e lê o JSON que segue para a ponte.
 * O que se cobra é o comportamento, não o texto do fonte.
 */
const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const html=fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8');

function abrir(){
  let enviado=null;
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){
    w.FluxosBridge={carregar(){},salvar(s){enviado=JSON.parse(s)},atualizarContas(){},permissaoAlarme:()=>true};
    w.confirm=()=>true;w.scrollTo=()=>{};w.alert=()=>{};
  }}),w=d.window;
  w.iniciar();
  w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.nome='Citação';atual.atendimento=true;"
        +"atual.gatilhos[0].tipo='TEXTO';atual.gatilhos[0].texto='oi';"
        +"seletorTarefa=atual.etapas[0];adicionarTarefa('CITACAO');atual.etapas[0].acoes[0].conteudo='Olá';"
        +"render();document.querySelector('.rule-row').click()");
  return {w,doc:w.document,dado:()=>enviado,fechar:()=>w.close(),
          // no celular quem libera o travamento e o Kotlin (salvo(ok)); na previa o
          // bridge e' mudo, entao o teste libera a fila antes de cada nova tentativa.
          limpo:()=>{enviado=null;w.eval('gravando=null');w.document.getElementById('app').classList.remove('busy');
                     const s=w.document.getElementById('status');if(s)s.textContent=''}};
}
function disparador(doc,rotulo){return [...doc.querySelectorAll('.select-trigger')].find(b=>b.getAttribute('aria-label')===rotulo)}
function escolher(w,rotulo,texto){
  const b=disparador(w.document,rotulo);assert(b,'sem o seletor '+rotulo);
  b.click();
  const item=[...w.document.querySelectorAll('.select-item')].find(x=>x.textContent.trim().startsWith(texto));
  assert(item,'sem a opcao '+texto+' em '+rotulo);item.click();
}
function campo(doc,rotulo){
  const l=[...doc.querySelectorAll('label')].find(x=>x.textContent===rotulo);
  assert(l,'sem o rotulo '+rotulo);
  const c=l.nextElementSibling;assert(c,'sem o campo de '+rotulo);return c;
}
const statusDaTela=w=>(w.document.getElementById('status')||{textContent:''}).textContent;
/** O editor engole o erro e o mostra na tela: no campo (`.erro-campo`) ou no rodape. */
function tentarSalvar(t){
  t.limpo();
  t.w.salvar();
  // 1.1.98: o salvar lista as faltas numa janela; a lista entra no texto que os casos inspecionam
  const lista=[...t.w.document.querySelectorAll('.problemas-item,.problemas-estouro')].map(x=>x.textContent).join(' | ');
  const bolhas=[...t.w.document.querySelectorAll('.erro-campo')].map(x=>x.textContent).join(' | ');
  return {enviado:t.dado(),erro:(lista+' '+bolhas+' '+statusDaTela(t.w)).trim()};
}
const tarefaCitacao=c=>c.fluxos[0].etapas[0].acoes[0].tarefaTexto;

// 1. Padrao: citacao automatica, sem campo de ID e sem escolha de destinatario.
{
  const t=abrir();
  assert.equal(t.dado(),null,'nada foi salvo ainda');
  assert(disparador(t.w.document,'Mensagem a citar'),'a tela oferece a fonte da citacao');
  assert.equal(t.w.eval("fonteCitar(atual.etapas[0].acoes[0].tarefaTexto)"),'GATILHO');
  const r1=tentarSalvar(t);
  assert.equal(r1.enviado!==null,true,'o caminho automatico precisa salvar: '+r1.erro);
  assert.equal(tarefaCitacao(r1.enviado).citarMensagem,true);
  assert.equal(tarefaCitacao(t.dado()).idMensagemCitar,undefined,'sem fonte, o ID nao vai no JSON');
  assert.equal(tarefaCitacao(t.dado()).destino,'CONVERSA_DO_EVENTO');
  t.fechar();
}

// 2. MANUAL com ID valido: o campo aparece, o destino volta a ser escolha e o JSON leva os dois.
{
  const t=abrir();
  escolher(t.w,'Mensagem a citar','Um ID de mensagem informado');
  const id=campo(t.w.document,'Identificador da mensagem');
  id.value=' 3EB0A1B2C3D4E5F6 ';id.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  assert(disparador(t.w.document,'Enviar texto para'),'com ID o destino pode ser escolhido');
  const r2=tentarSalvar(t);
  assert.notEqual(r2.enviado,null,'citacao com ID precisa salvar: '+r2.erro);
  const tf=tarefaCitacao(r2.enviado);
  assert.equal(tf.fonteCitar,'MANUAL');
  assert.equal(tf.idMensagemCitar,'3EB0A1B2C3D4E5F6','o ID entra limpo');
  t.fechar();
}

// 3. MANUAL sem ID (ou ID que o WhatsApp nao aceita): o editor barra antes de salvar.
{
  const t=abrir();
  escolher(t.w,'Mensagem a citar','Um ID de mensagem informado');
  const r3a=tentarSalvar(t);
  assert(/identificador/i.test(r3a.erro),'sem ID a citação manual precisa barrar: '+r3a.erro);
  assert.equal(r3a.enviado,null,'nada foi enviado para a ponte');
  const id=campo(t.w.document,'Identificador da mensagem');
  id.value='ab';id.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  const r3b=tentarSalvar(t);
  assert(/identificador/i.test(r3b.erro),'ID curto demais precisa barrar: '+r3b.erro);
  id.value='3EB0!@#$';id.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  const r3c=tentarSalvar(t);
  assert(/identificador/i.test(r3c.erro),'ID com caractere que o WhatsApp nao usa precisa barrar: '+r3c.erro);
  t.fechar();
}

// 4. Voltar para a fonte automatica limpa o ID: o motor nao pode ver um ID velho.
{
  const t=abrir();
  escolher(t.w,'Mensagem a citar','Um ID de mensagem informado');
  const id=campo(t.w.document,'Identificador da mensagem');
  id.value='3EB0A1B2C3D4E5F6';id.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  escolher(t.w,'Mensagem a citar','A recebida no gatilho');
  const r4=tentarSalvar(t);
  assert.notEqual(r4.enviado,null,'a citacao automatica volta a salvar: '+r4.erro);
  const tf=tarefaCitacao(r4.enviado);
  assert.equal(tf.fonteCitar,undefined,'a fonte some do JSON');
  assert.equal(tf.idMensagemCitar,undefined,'o ID velho nao fica parado ai');
  assert.equal(tf.destino,'CONVERSA_DO_EVENTO');
  t.fechar();
}

// 5. Tempo de repeticao: so' aparece com "Repetir gatilho durante atendimento" ligado.
{
  const t=abrir();
  assert.equal(t.w.eval('atual.repetirGatilho'),false,'o padrao nao repoe o gatilho');
  const r5=tentarSalvar(t);
  assert.notEqual(r5.enviado,null,'setup: '+r5.erro);
  // o perfil novo ja' vem com "repetir gatilho" em false; sem tempo, o freio nao existe
  assert.equal(r5.enviado.fluxos[0].repetirGatilho,false);
  t.w.eval("atual.repetirGatilho=true;render()");
  assert(campo(t.w.document,'Repetir o gatilho a cada'),'com a repeticao ligada o tempo aparece');
  assert(disparador(t.w.document,'Unidade'),'e a unidade tambem');
  t.fechar();
}

// 6. Numero + unidade no JSON; vazio nao grava nada; fora da faixa o editor barra.
{
  const t=abrir();
  t.w.eval("atual.repetirGatilho=true;render()");
  const numero=campo(t.w.document,'Repetir o gatilho a cada');
  assert.equal(numero.type,'number','o campo e de numero');
  numero.value='48';numero.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  escolher(t.w,'Unidade','Horas');
  const r6=tentarSalvar(t);
  assert.notEqual(r6.enviado,null,'48 horas precisa salvar: '+r6.erro);
  assert.equal(r6.enviado.fluxos[0].repetirGatilhoValor,48);
  assert.equal(r6.enviado.fluxos[0].repetirGatilhoUnidade,'HORA');
  numero.value='200';numero.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  const r6b=tentarSalvar(t);
  assert.equal(r6b.enviado,null,'nada vai para a ponte com 200 horas');
  assert(/168 horas/.test(r6b.erro),'200 horas esta fora da faixa: '+r6b.erro);
  escolher(t.w,'Unidade','Minutos');
  numero.value='1500';numero.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  const r6c=tentarSalvar(t);
  assert(/1440/.test(r6c.erro),'1500 minutos esta fora da faixa: '+r6c.erro);
  numero.value='';numero.dispatchEvent(new t.w.Event('input',{bubbles:true}));
  const r6d=tentarSalvar(t);
  assert.notEqual(r6d.enviado,null,'vazio vale sem freio, como antes: '+r6d.erro);
  assert.equal(r6d.enviado.fluxos[0].repetirGatilhoValor,undefined,'campo vazio nao vai no JSON');
  assert.equal(r6d.enviado.fluxos[0].repetirGatilhoUnidade,undefined);
  t.fechar();
}

// 7. Desligar a repeticao leva os dois campos embora (na sobra freio invisivel).
{
  const t=abrir();
  t.w.eval("atual.repetirGatilho=true;atual.repetirGatilhoValor=30;atual.repetirGatilhoUnidade='MIN';render()");
  assert.equal(statusDaTela(t.w),'','setup');
  t.w.eval("atual.repetirGatilho=false;delete atual.repetirGatilhoValor;delete atual.repetirGatilhoUnidade;render()");
  assert.equal(disparador(t.w.document,'Unidade'),undefined,'sem repeticao, sem linha de tempo');
  const r5=tentarSalvar(t);
  assert.notEqual(r5.enviado,null,'setup: '+r5.erro);
  // o perfil novo ja' vem com "repetir gatilho" em false; sem tempo, o freio nao existe
  assert.equal(r5.enviado.fluxos[0].repetirGatilho,false);
  assert.equal(t.dado().fluxos[0].repetirGatilhoValor,undefined);
  t.fechar();
}

console.log('Citação com ID e tempo de repetição do gatilho: telas, validação e JSON OK');
