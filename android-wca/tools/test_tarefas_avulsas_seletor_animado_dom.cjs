// Pedido dev151: a tela "Escolher contatos e grupos" precisa animar ao ABRIR e ao FECHAR.
//
// Ela não é overlay: renderSeletor() troca o #app. A entrada é o keyframe
// wca-seletor-entrada no .picker-card; a saída põe a classe .saindo e espera o
// animationend (com limite por setTimeout) antes de redesenhar a aba.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html', 'utf8');

let enviado = null;
function abrir() {
  const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
    w.scrollTo = () => {}; w.confirm = () => true;
    w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, enviar(j) { enviado = JSON.parse(j) },
      salvarEnvio() {}, listarEnvios() {}, apagarEnvio() {}, limparEnvios() {}, escolherMidia() {}, miniatura() {},
      permissaoLocalizacao: () => true, localizacaoLigada: () => true};
  }});
  const w = d.window;
  w.carregarContas(JSON.stringify([{conta: '558197573129', dispositivo: 'd1', nome: 'P', estado: 'CONECTADO', principal: true}]));
  w.eval("AV.dispositivo='d1';AV.conta='558197573129';");
  return w;
}

// 1) entrada: o cartao do seletor carrega a animacao de entrada da aba
{
  const w = abrir(), doc = w.document;
  w.eval('abrirSeletorDestinos()');
  const card = doc.querySelector('.picker-card');
  assert(card, 'o seletor precisa abrir');
  const css = html.slice(html.lastIndexOf('<style'), html.lastIndexOf('</style>'));
  assert.match(css, /body\.aba-avulsa \.picker-card\{animation:perfil-borda 6s linear infinite,wca-seletor-entrada \.26s ease-out\}/,
    'a entrada do seletor precisa usar o keyframe wca-seletor-entrada junto da borda animada');
  assert.match(css, /@keyframes wca-seletor-entrada\{from\{opacity:0;transform:translateY\(1\.8rem\) scale\(\.97\)\}/,
    'a entrada precisa comecar transparente e subindo, como os cartoes da aba');
  assert.match(css, /@keyframes wca-seletor-saida\{from\{opacity:1;transform:translateY\(0\) scale\(1\)\}to\{opacity:0;transform:translateY\(-1\.2rem\) scale\(\.98\)\}/,
    'a saida precisa desfazer o movimento da entrada');
  assert.match(css, /body\.sem-animacao \.picker-card\{animation:none!important\}/, 'sem-animacao precisa desligar a entrada');
  assert.match(css, /body\.sem-animacao \.picker-card\.saindo\{animation:none!important\}/, 'sem-animacao precisa desligar a saida');
  console.log('OK animacao de entrada do seletor');
}

// 2) saida: classe .saindo + animationend antes de redesenhar a aba
{
  const w = abrir(), doc = w.document;
  w.eval('abrirSeletorDestinos()');
  const card = doc.querySelector('.picker-card');
  // finge que o motor anima, para o fechamento esperar o keyframe terminar
  card.getAnimations = () => [{animationName: 'wca-seletor-saida'}];
  w.eval('fecharSeletor(false)');
  assert.equal(w.eval('seletor'), null, 'o estado do seletor precisa sair antes da animacao');
  assert(card.isConnected, 'o cartao nao pode sumir no mesmo instante: ele anima saindo');
  assert.equal(card.classList.contains('saindo'), true, 'a saida precisa da classe .saindo');
  assert.equal(w.eval('window.avulsoTemCamada()'), true, 'durante a saida ainda ha camada (voltar nao fecha a janela)');
  // fim da animacao: agora sim a aba volta
  const ev = new w.Event('animationend');
  ev.animationName = 'wca-seletor-saida';
  card.dispatchEvent(ev);
  assert.equal(doc.querySelector('.picker-card'), null, 'no fim da animacao a tela de contatos sai');
  assert.equal(w.eval('window.avulsoTemCamada()'), false, 'sem camada depois de fechar');
  console.log('OK animacao de saida do seletor');
}

// 3) sem animacoes: fecha na hora (nao pode travar esperando animationend)
{
  const w = abrir(), doc = w.document;
  w.eval('abrirSeletorDestinos()');
  const card = doc.querySelector('.picker-card');
  card.getAnimations = () => [{animationName: 'wca-seletor-saida'}];
  doc.body.classList.add('sem-animacao');
  w.eval('fecharSeletor(false)');
  assert.equal(doc.querySelector('.picker-card'), null, 'com sem-animacao o fechamento e imediato');
  console.log('OK fechamento imediato com sem-animacao');
}

// 4) as duas tarefas novas aparecem no seletor de tarefas da aba
{
  const w = abrir(), doc = w.document;
  doc.querySelector('.task-picker-tile') || [...doc.querySelectorAll('button')].find(b => /FUNÇÕES|ADICIONAR TAREFA/.test(b.textContent)).click();
  const titulos = [...doc.querySelectorAll('.task-picker-tile strong')].map(x => x.textContent);
  // Uma tarefa so para foto: os modos de agenda saem dentro do painel, nao como tiles
  // separados (mesma decisao de test_tarefas_consulta_avatar_grupos.py).
  assert(titulos.includes('Obter avatares'), 'falta o tile Obter avatares: ' + JSON.stringify(titulos));
  assert(!titulos.includes('Atualizar fotos da agenda'), 'a agenda nao pode voltar a ter tile proprio');
  assert(!titulos.includes('Remover fotos da agenda'), 'a remocao nao pode voltar a ter tile proprio');
  [...doc.querySelectorAll('.task-picker-tile')].find(x => x.querySelector('strong').textContent === 'Obter avatares').click();
  const painel = doc.querySelectorAll('.task-panel');
  assert.equal(painel.length, 1, 'a tarefa precisa entrar na lista');
  assert(doc.querySelector('#app').textContent.includes('Obter avatar'), 'o cabecalho precisa dizer Obter avatar');
  assert.equal(w.eval("atual.etapas[0].acoes[0].tipo"), 'OBTER_AVATAR');
  assert.equal(w.eval("!!atual.etapas[0].acoes[0].tarefaTexto"), false, 'consulta nao carrega tarefa de envio');
  // sem destinatario, a consulta ainda pode ser disparada
  w.eval("atual.etapas[0].acoes[0].conteudo='558197573129'");
  [...doc.querySelectorAll('button')].find(b => /ENVIAR AGORA/.test(b.textContent)).click();
  assert(enviado, 'a consulta precisa ser disparada mesmo sem destinatarios');
  assert.equal(enviado.acoes[0].tipo, 'OBTER_AVATAR');
  assert.equal(enviado.acoes[0].conteudo, '558197573129');
  assert.deepEqual(enviado.destinos, [], 'consulta nao usa destinatario');
  // numero invalido e barrado no proprio campo
  w.eval("atual.etapas[0].acoes[0].conteudo=''");
  w.eval('AV.fase="";enviarTudo()');
  assert.equal(doc.querySelectorAll('.erro-campo').length > 0 || !!doc.querySelector('.toast'), true,
    'sem numero a tela precisa avisar (erro no campo ou toast)');
  console.log('OK tiles e tarefa de consulta');
}

// 5) o resultado da consulta chega no painel
{
  const w = abrir(), doc = w.document;
  // a lista precisa ter a tarefa que gerou o resultado (o resultado pertence a ela)
  w.eval("atual.etapas[0].acoes=[{tipo:'OBTER_AVATAR',conteudo:'558197573129',opcoes:[]}];");
  w.eval("envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'https://x/a.jpg',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')");
  const texto = doc.querySelector('#app').textContent;
  assert(texto.includes('Resultado das tarefas'), 'o painel precisa mostrar o resultado');
  // a foto subiu para a tela cheia; o numero fica no cabecalho dela
  // uma janela so para fotos: o visualizador do proprio editor
  assert(doc.querySelector('.image-view-overlay'), 'a foto precisa abrir em tela cheia');
  const legenda = doc.querySelector('.image-view-overlay p');
  assert(legenda && legenda.textContent.includes('558197573129'),
    'a tela cheia precisa dizer de quem e a foto');
  console.log('OK resultado da consulta no painel');
}
console.log('Seletor animado e tarefas de consulta OK');
