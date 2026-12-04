// Pedido do usuário (prints do modal de tarefas):
//  - tarefa recém-adicionada abre expandida e mostra o tipo real no cabeçalho;
//  - publicar status não exige destinatário;
//  - "Apagar status" combina com outras tarefas no mesmo envio;
//  - o botão voltar do Android fecha o que está por cima, de dentro para fora.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html', 'utf8');
let enviado = null;
const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
  w.scrollTo = () => {}; w.confirm = () => true;
  w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, enviar(j) { enviado = JSON.parse(j) },
    salvarEnvio() {}, listarEnvios() {}, apagarEnvio() {}, limparEnvios() {},
    escolherMidia() {}, miniatura() {}, permissaoLocalizacao: () => true, localizacaoLigada: () => true};
}});
const w = d.window, doc = w.document;
w.carregarContas(JSON.stringify([{conta: '558197573129', dispositivo: 'd1', nome: 'P', estado: 'CONECTADO', principal: true}]));

function abrirSeletor() { w.eval('abrirSeletorTarefa(atual.etapas[0])'); }
function escolher(titulo) {
  abrirSeletor();
  const tiles = [...doc.querySelectorAll('.task-picker-tile')];
  const alvo = tiles.find(t => t.querySelector('strong').textContent === titulo);
  assert(alvo, 'seletor não oferece ' + titulo);
  alvo.dispatchEvent(new w.Event('click', {bubbles: true}));
}
function ultimoPainel() { const p = doc.querySelectorAll('.task-panel'); return p[p.length - 1]; }

// 1) tarefa nova nasce expandida, com o nome do tipo no cabeçalho
escolher('Status de texto');
assert.equal(ultimoPainel().open, true, 'a tarefa nova precisa abrir expandida');
assert.equal(ultimoPainel().querySelector('.task-type').textContent, 'Status de texto',
  'o cabeçalho mostra o tipo real, não "Tarefa"');

escolher('Status com imagem');
assert.equal(ultimoPainel().open, true, 'a segunda tarefa também abre');
assert.equal(ultimoPainel().querySelector('.task-type').textContent, 'Status com imagem');
assert.equal(doc.querySelectorAll('.task-panel[open]').length, 1, 'abrir uma recolhe a outra');

// 2) publicar status sem destinatário: nada de "Adicione pelo menos um destinatário"
w.eval("atual.etapas[0].acoes=[{tipo:'STATUS_TEXTO',conteudo:'bom dia',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}];"
  + "AV.dispositivo='d1';AV.conta='558197573129';AV.destinos=[];AV.intervaloTarefas=12;");
enviado = null; w.eval('enviarTudo()');
assert(enviado, 'ENVIAR AGORA precisa funcionar com 0 destinatários em tarefa de status');
assert.equal(enviado.destinos.length, 0);
assert.equal(enviado.acoes.length, 1);
assert.equal(enviado.intervaloTarefasSegundos, 12, 'a pausa entre tarefas vai no pedido');
assert(!/destinatário/i.test(doc.querySelector('.toast')?.textContent || ''), 'nada de toast de destinatário');

// 3) "Apagar status" combina com outras tarefas no mesmo envio
w.eval("atual.etapas[0].acoes=[{tipo:'APAGAR_STATUS',conteudo:'',opcoes:[]},"
  + "{tipo:'STATUS_TEXTO',conteudo:'novo',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}];"
  + "AV.destinos=[];");
enviado = null; w.eval('enviarTudo()');
assert(enviado, 'apagar status + status de texto precisa poder ir junto');
assert.deepEqual(enviado.acoes.map(a => a.tipo), ['APAGAR_STATUS', 'STATUS_TEXTO']);
const avisos = [...doc.querySelectorAll('.toast')].map(t => t.textContent).join(' ');
assert(!/não combina/i.test(avisos), 'o aviso "Apagar não combina" não deve existir mais');

// 4) só apagar status também vai sem destinatário
w.eval("atual.etapas[0].acoes=[{tipo:'APAGAR_STATUS',conteudo:'',opcoes:[]}];");
enviado = null; w.eval('enviarTudo()');
assert(enviado && enviado.acoes.length === 1 && enviado.acoes[0].tipo === 'APAGAR_STATUS');

// 5) tarefa de conversa continua exigindo destinatário
w.eval("atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}];");
enviado = null;
w.eval('enviarTudo()');
assert.equal(enviado, null, 'texto para conversa não pode sair sem destinatário');
assert.match([...doc.querySelectorAll('.toast')].map(t => t.textContent).join(' '), /destinatário/i);

// 6) campo de intervalo entre tarefas aparece na seção de envio.
// A caixa do envio agora nasce RECOLHIDA (resumo dos tempos); os campos abrem em
// "Mais configurações" -- antes ela ocupava meia tela o tempo todo.
const resumo = doc.querySelector('.envio-cabecalho');
assert(resumo, 'a secao de envio precisa do cabecalho com o resumo dos tempos');
assert(/entre tarefas/i.test(resumo.textContent), 'o resumo mostra a pausa entre tarefas');
w.eval('AV.envioAberto=true;desenharAvulso()');
const rotulos = [...doc.querySelectorAll('label')].map(l => l.textContent);
assert(rotulos.some(t => /Intervalo entre tarefas/i.test(t)), 'faltou o campo de intervalo entre tarefas ao abrir os ajustes');

// 7) voltar: fecha de dentro para fora e devolve false quando não há nada aberto
assert.equal(typeof w.eval('typeof window.avulsoVoltar'), 'string');
w.eval("atual.etapas[0].acoes=[{tipo:'STATUS_TEXTO',conteudo:'x',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}];desenharAvulso();");
doc.querySelector('.task-panel').open = true;
assert.equal(w.eval('window.avulsoVoltar()'), true, 'com a tarefa aberta, voltar fecha a tarefa');
assert.equal(doc.querySelector('.task-panel').open, false);
// o proximo desenho NAO pode reabrir a tarefa recolhida
w.eval('desenharAvulso()');
assert.equal(doc.querySelector('.task-panel').open, false, 'a tarefa recolhida não volta sozinha no redesenho');
assert.equal(doc.querySelector('.task-panel').dataset.tarefaNova, undefined, 'sem atalho de teclado no cabeçalho');

abrirSeletor();
assert.equal(w.eval('window.avulsoVoltar()'), true, 'com o seletor aberto, voltar fecha o seletor');
assert.equal(doc.querySelector('.task-picker-overlay'), null, 'o seletor fecha sem sair da aba');
assert.equal(w.eval('window.avulsoVoltar()'), false, 'sem nada aberto, voltar devolve false');

console.log('Status sem destinatário, tipo no cabeçalho, tarefa expandida e voltar em camadas OK');
