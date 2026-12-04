// Regressões reportadas no aparelho (dev154) com a tarefa "Obter avatar" na aba ENVIOS:
//  1) a consulta rodava e caía em "Tipo não suportado" — a ação executável não conhecia
//     os tipos 029/030/031 no switch de validação (o enum tinha, o case não);
//  2) a lista "Quem vai receber" aparecia mesmo em consulta, que não envia nada;
//  3) o resultado saía no lugar do painel de envio, com "Enviados: 0/0" e o erro;
//  4) o painel da tarefa não vinha aberto depois de escolher, e o aviso de "tarefa
//     antiga" aparecia embaixo dos campos.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html', 'utf8');

function abrir() {
  const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
    w.scrollTo = () => {}; w.confirm = () => true; w.wcaAnimacoes = false;
    w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, enviar() {}, salvarEnvio() {}, listarEnvios() {},
      apagarEnvio() {}, limparEnvios() {}, escolherMidia() {}, miniatura() {},
      permissaoLocalizacao: () => true, localizacaoLigada: () => true};
  }});
  const w = d.window;
  w.carregarContas(JSON.stringify([{conta: '558197573129', dispositivo: 'd1', nome: 'P', estado: 'CONECTADO', principal: true}]));
  w.eval("AV.dispositivo='d1';AV.conta='558197573129';");
  return w;
}
function adicionarAvatar(w) {
  w.eval('abrirSeletorTarefa(atual.etapas[0])');
  const tile = [...w.document.querySelectorAll('.task-picker-tile')].find(t => t.textContent.includes('Obter avatar'));
  assert(tile, 'o seletor precisa ter o tile Obter avatar');
  tile.click();
}

// 1) consulta não pede destinatário
{
  const w = abrir(); adicionarAvatar(w);
  // o <script> também fica no body: procurar o cartão, não o texto solto
  assert.equal(!!w.document.querySelector('[data-avulso=destinatarios] .card'), false,
    'consulta não envia nada: a lista de destinatários não deve aparecer');
  assert.equal(w.eval('naoUsaDestinos()'), true, 'a aba precisa saber que a consulta dispensa destinatário');
  w.close();
}

// 2) sem aviso de "tarefa antiga" e com o painel aberto ao escolher
{
  const w = abrir(); adicionarAvatar(w);
  const painel = w.document.querySelector('.task-panel');
  assert.equal(painel.open, true, 'a tarefa recém-criada precisa vir aberta');
  assert.equal(w.document.querySelectorAll('.task-panel .notice').length, 0,
    'os tipos da agenda não podem exibir "Tarefa antiga indisponível"');
  w.close();
}

// 3) toque no cabeçalho abre de verdade (o toggle nativo não pode fechar de novo)
{
  const w = abrir(); adicionarAvatar(w);
  let painel = w.document.querySelector('.task-panel');
  painel.querySelector('summary').dispatchEvent(new w.MouseEvent('click', {bubbles: true, cancelable: true}));
  assert.equal(w.document.querySelector('.task-panel').open, false, 'primeiro toque recolhe');
  w.document.querySelector('.task-panel summary').dispatchEvent(new w.MouseEvent('click', {bubbles: true, cancelable: true}));
  painel = w.document.querySelector('.task-panel');
  assert.equal(painel.open, true, 'segundo toque abre');
  w.close();
}

// 4) resultado da consulta: toast com o texto e cartão fora do bloco de envio
{
  const w = abrir(); adicionarAvatar(w);
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'https://x/avatar.jpg',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  const titulos = [...w.document.querySelectorAll('[data-avulso=envio] h2')].map(h => h.textContent);
  assert(titulos.includes('Resultado da consulta'), 'o cartão do resultado precisa existir: ' + JSON.stringify(titulos));
  assert(!w.document.querySelector('[data-avulso=envio]').textContent.includes('Enviados: 0/0'), 'consulta não tem "Enviados: 0/0"');
  const toast = w.document.querySelector('.toast');
  assert(toast && /foto/i.test(toast.textContent), 'o resultado curto precisa subir em toast');
  const img = w.document.querySelector('.avatar-linha .consulta-avatar');
  assert(img && img.getAttribute('src') === 'https://x/avatar.jpg', 'a foto precisa aparecer no resultado');
  // o visualizador e o mesmo da midia do editor: uma janela so para fotos
  assert(w.document.querySelector('.image-view-overlay'), 'e abrir em tela cheia');
  w.close();
}

// 5) removida a última tarefa, o resultado antigo não fica na tela
{
  const w = abrir(); adicionarAvatar(w);
  w.eval(`envioResultado(false,'Tipo não suportado',0,0,'[]')`);
  const envio = () => w.document.querySelector('[data-avulso=envio]').textContent;
  // o erro agora mora no toast; o card guarda o resumo do envio
  assert(envio().includes('Envio interrompido'), 'o resultado aparece antes de remover');
  assert(w.document.querySelector('.toast').textContent.includes('Tipo não suportado'),
    'o erro aparece no toast antes de remover');
  w.eval('atual.etapas[0].acoes.splice(0,1);desenharAvulso()');
  assert(!envio().includes('Tipo não suportado'),
    'sem tarefas, o resultado/erro antigo tem que sair da tela');
  w.close();
}

// 6) falha de envio comum também sai em toast, nunca no card "Envio interrompido"
{
  const w = abrir();
  w.eval("atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',opcoes:[]}]");
  w.eval("envioResultado(false,'Sem conexão com a API',0,1,'[]')");
  const card = [...w.document.querySelectorAll('[data-avulso=envio] h2')].map(h => h.textContent);
  assert(card.includes('Envio interrompido'), 'o resumo continua no card');
  assert.equal(w.document.querySelectorAll('[data-avulso=envio] .notice').length, 0,
    'erro de envio não pode ficar inline no card');
  const toast = w.document.querySelector('.toast');
  assert(toast && toast.textContent.includes('Sem conexão com a API'), 'o erro precisa subir em toast');
  w.close();
}

// 7) erro de consulta também não fica no card
{
  const w = abrir(); adicionarAvatar(w);
  w.eval("envioConsultas('{}',JSON.stringify([{rotulo:'Consulta',erro:'Tipo não suportado'}]),'OBTER_AVATAR')");
  assert.equal(w.document.querySelectorAll('[data-avulso=envio] .notice').length, 0,
    'falha da consulta vai para o toast, não para o card');
  const toast = w.document.querySelector('.toast');
  assert(toast && toast.textContent.includes('Tipo não suportado'), 'a falha precisa aparecer no toast');
  w.close();
}

// 8) a tarefa de avatar não pode vir duplicada (interface desenhada duas vezes)
{
  const w = abrir(); adicionarAvatar(w);
  const sub = w.document.querySelector('.task-panel .sub');
  assert.equal([...sub.querySelectorAll('label')].filter(l => l.textContent.includes('Número')).length, 1,
    'uma única caixa de número por tarefa');
  assert.equal([...sub.querySelectorAll('input[type=checkbox]')].filter(c => c.parentElement.textContent.includes('Salvar')).length, 1,
    'um único "Salvar a foto em Download"');
  w.close();
}

// 9) o resultado abre a foto em tela cheia, com opção de salvar
{
  const w = abrir(); adicionarAvatar(w);
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'https://x/avatar.jpg',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  const dialogo = w.document.querySelector('.image-view-overlay');
  assert(dialogo, 'a foto abre em tela cheia sozinha, sem precisar procurar');
  const img = dialogo.querySelector('img');
  assert(img && img.getAttribute('src') === 'https://x/avatar.jpg', 'a foto grande precisa aparecer');
  assert([...dialogo.querySelectorAll('button')].some(b => /SALVAR EM DOWNLOAD/.test(b.textContent)),
    'a tela cheia precisa oferecer salvar');
  assert.equal(w.document.querySelectorAll('.image-view-overlay').length, 1,
    'uma janela de foto por vez (nada de dois visualizadores)');
  // o voltar do Android fecha primeiro a foto, não a tela inteira
  assert.equal(w.eval('avulsoTemCamada()'), true, 'com a foto aberta, o voltar não pode fechar a aba');
  dialogo.querySelector('button').click();
  assert.equal(w.document.querySelector('.image-view-overlay'), null, 'FECHAR tira a foto da tela');
  w.close();
}

// 10) sem foto, o resultado não abre uma janela vazia
{
  const w = abrir(); adicionarAvatar(w);
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  const vazio = w.document.querySelector('.avatar-vazio');
  assert(vazio, 'sem foto a linha mostra o marcador de vazio');
  assert(!w.document.querySelector('.image-view-overlay'), 'sem foto não abre tela cheia');
  w.close();
}

// 11) a foto vem do arquivo local do app (o WebView não alcança a API em 127.0.0.1)
{
  const w = abrir(); adicionarAvatar(w);
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'http://127.0.0.1:3000/f.jpg',local_url:'https://consulta.wca.invalid/abc123/f.jpg',local_id:'abc123',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  const mini = w.document.querySelector('.avatar-linha .consulta-avatar');
  assert.equal(mini.getAttribute('src'), 'https://consulta.wca.invalid/abc123/f.jpg',
    'a miniatura precisa usar a foto já baixada pelo app');
  const grande = w.document.querySelector('.image-view-overlay img');
  assert.equal(grande.getAttribute('src'), 'https://consulta.wca.invalid/abc123/f.jpg',
    'a tela cheia também usa o arquivo local');
  assert.equal(w.document.querySelector('.image-view-overlay a'), null,
    'nada de abrir navegador: a foto aparece dentro do app');
  w.close();
}

// 12) SALVAR EM DOWNLOAD grava pelo app e confirma onde ficou
{
  const w = abrir(); adicionarAvatar(w);
  let pedido = null;
  w.AvulsoBridge.salvarAvatar = (numero, id, remota) => {pedido = {numero, id, remota}; return 'avatar-558197573129.jpg'};
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'http://127.0.0.1:3000/f.jpg',local_url:'https://consulta.wca.invalid/abc123/f.jpg',local_id:'abc123',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  [...w.document.querySelectorAll('.image-view-overlay button')].find(b => /SALVAR EM DOWNLOAD/.test(b.textContent)).click();
  assert.equal(pedido.id, 'abc123', 'o app recebe o id do arquivo já baixado');
  const toast = w.document.querySelector('.toast');
  assert(toast && /avatar-558197573129\.jpg/.test(toast.textContent), 'o toast precisa dizer onde a foto ficou');
  assert([...w.document.querySelectorAll('.image-view-overlay button')].some(b => /BAIXAR DE NOVO/.test(b.textContent)),
    'depois de salvar o botão passa a oferecer baixar de novo');
  w.close();
}

// 13) falha ao salvar avisa no toast em vez de fingir que salvou
{
  const w = abrir(); adicionarAvatar(w);
  w.AvulsoBridge.salvarAvatar = () => '';
  w.eval(`envioConsultas(JSON.stringify({consultas:[{OBTER_AVATAR:JSON.stringify({url:'http://127.0.0.1:3000/f.jpg',local_url:'https://consulta.wca.invalid/abc123/f.jpg',local_id:'abc123',numero:'558197573129'})}]}),'[]','OBTER_AVATAR')`);
  [...w.document.querySelectorAll('.image-view-overlay button')].find(b => /SALVAR EM DOWNLOAD/.test(b.textContent)).click();
  const toast = w.document.querySelector('.toast');
  assert(toast && /Não foi possível salvar/.test(toast.textContent), 'a falha precisa ser avisada');
  w.close();
}

console.log('Aba avulsa: consulta sem destinatário, painel aberto, sem aviso antigo, resultado em toast OK');
