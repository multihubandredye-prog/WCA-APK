/*
 * Os cards do menu de atendimento (print de 10/12, 20:30).
 *
 * O pedido: "acabar com essa nomenclatura de bloco... criar um menu de atendimento... dentro
 * da regra numero um ou da numero dois teria como adicionar mais regras e assim por diante, só
 * que tudo isso sendo feito no card, e deixar especificado o que cada card representa, por
 * exemplo no titulo do card". O que estava errado: o submenu era desenhado DENTRO da linha da
 * opcao (branch-wrap com recuo de 3,6rem por nivel) e os cards nao tinham nome -- dois "Bloco 2"
 * de lugares diferentes, com os campos de todos os niveis empilhados na frente.
 *
 * A pagina real roda no jsdom; nada aqui e' simulado com texto copiado do fonte.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const HTML = 'android-wca/app/src/main/assets/tarefas-editor.html';
const ABRIR_MENU = (w) => w.eval(
  "atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos[0].texto='pp';atual.atendimento=true;blocosAbertos.add(atual.etapas[0]);render()");
const rotulos = (w) => [...w.document.querySelectorAll('section .stage-toggle h2, section .stage-toggle h3')].map(x => x.textContent);
const campoNome = (w) => {
  const l = [...w.document.querySelectorAll('.stage-content label')].find(x => x.textContent === 'Nome do card');
  return l && l.nextElementSibling;
};
const Titulo = (nome) => nome;

function montar(nomeRaiz) {
  let sent;
  const d = new JSDOM(fs.readFileSync(HTML, 'utf8'), {
    runScripts: 'dangerously',
    beforeParse(w) { w.FluxosBridge = { carregar() {}, salvar(s) { sent = JSON.parse(s) } }; w.confirm = () => true; w.scrollTo = () => {} }
  });
  const w = d.window;
  w.iniciar();
  ABRIR_MENU(w);
  if (nomeRaiz) { const c = campoNome(w); c.value = nomeRaiz; c.oninput(); }
  return { w, documento: () => sent };
}

// 1) o titulo do card assume o nome digitado, sem re-render e sem perder o numero
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  assert.equal(rotulos(w)[0], 'Regra 1 · MENU DE SERVIÇOS', 'titulo: ' + rotulos(w)[0]);
  const c = campoNome(w); c.value = 'B AUTOCOPIATIVO'; c.oninput();
  assert.equal(rotulos(w)[0], 'Regra 1 · B AUTOCOPIATIVO', 'o titulo nao acompanha a digitacao');
  w.document.close();
  console.log('OK    o titulo do card mostra o nome que esta' + ' sendo digitado');
}

// 2) sem nome, o card ainda se identifica pelo numero (nunca fica em branco)
{
  const { w } = montar('');
  assert.equal(rotulos(w)[0], 'Regra 1', 'card sem nome: ' + rotulos(w)[0]);
  w.document.close();
  console.log('OK    card sem nome continua numerado');
}

// 3) os seletores de destino citam o card pelo nome dele -- nao existe mais "Bloco N" solto
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.eval("atual.etapas.push({id:'outro',acoes:[],opcoes:[],mostrarMenu:true,nome:'IMÃ DE GELADEIRA'});render()");
  const gatilho = [...w.document.querySelectorAll('.select-trigger')].find(x => x.getAttribute('aria-label') === 'Menu inicial');
  assert(gatilho, 'seletor do card inicial sumiu');
  gatilho.click();
  const modal = w.document.querySelector('.select-overlay');
  assert(modal, 'o seletor nao abriu');
  const itens = [...modal.querySelectorAll('.select-item')].map(x => x.textContent);
  assert(itens.some(t => /Regra 2 · IMÃ DE GELADEIRA/.test(t)), 'destino sem nome: ' + JSON.stringify(itens));
  assert(!itens.some(t => /Bloco/.test(t)), 'a palavra "Bloco" voltou: ' + JSON.stringify(itens));
  w.document.close();
  console.log('OK    os destinos citam o card pelo nome');
}

// 4) o card de dentro e' um card fechavel: fechado, nao mostra nenhum campo de edicao
{
  const { w } = montar(Titulo('REGRA 1'));
  w.document.querySelector('[aria-label="Adicionar resposta 1"]').click();
  w.eval("const o=atual.etapas[0].opcoes[0];o.resposta='1';caminhoResposta(atual,o,'REGRA');render()");
  assert.equal(w.eval('atual.etapas.length'), 2, 'o submenu nao virou card');
  // aberto por quem acabou de criar (e' ai que a pessoa vai digitar as opcoes)
  const filho = () => w.document.querySelectorAll('section.branch-node .stage-content')[0];
  assert(filho() && !filho().hidden, 'o card criado deveria estar aberto');
  // visivel de verdade: ignora o que esta' atras de um [hidden] em qualquer ancestral
  const dentro = () => [...filho().querySelectorAll('input,button,select')]
    .filter(x => { for (let a = x; a; a = a.parentElement) if (a.hidden) return false; return true }).length;
  const comCampos = dentro();
  assert(comCampos > 0, 'o card aberto nao tem campos');
  // fecha: os campos somem da tela (era o empilhamento que a pessoa reclamou)
  const alternar = w.document.querySelector('section.branch-node .stage-toggle');
  assert(alternar, 'o card de dentro nao e fechavel');
  alternar.click();
  assert(filho().hidden, 'o card de dentro nao fechou');
  assert.equal(dentro(), 0, 'fechado, ainda ha ' + dentro() + ' campos visiveis (aberto: ' + comCampos + ')');
  const titulos = [...w.document.querySelectorAll('section.branch-node .stage-toggle h3')].map(x => x.textContent);
  assert.deepEqual(titulos, ['Regra 2'], 'titulo do card de dentro: ' + JSON.stringify(titulos));
  w.document.close();
  console.log('OK    o card de dentro fecha e some da tela');
}

// 5) numeracao unica na lista inteira: nunca dois cards com o mesmo numero
{
  const { w } = montar('');
  w.eval(`(() => {
    let pai = atual.etapas[0];
    for (let n = 0; n < 4; n++) {
      prepararRegras(pai);
      const o = { resposta: 'R' + n, descricao: '', destino: '', regra: pai.regras[0].id };
      pai.opcoes.push(o); caminhoResposta(atual, o, 'REGRA');
      pai = atual.etapas.find(x => x.id === o.destino);
    }
    render();
  })()`);
  const todos = [...w.document.querySelectorAll('section .stage-toggle h2, section .stage-toggle h3')].map(x => x.textContent);
  assert.equal(w.eval('atual.etapas.length'), 5);
  assert.equal(todos.length, 5, 'cards desenhados: ' + todos.length);
  assert.deepEqual(todos, ['Regra 1', 'Regra 2', 'Regra 3', 'Regra 4', 'Regra 5'], JSON.stringify(todos));
  w.document.close();
  console.log('OK    cada card da lista tem numero proprio, dentro e fora');
}

// 6) o nome atravessa o salvar: volta no JSON que o MotorFluxo vai ler
{
  const { w, documento } = montar(Titulo('CAMISA'));
  w.eval("salvar()");
  const f = documento() && documento().fluxos && documento().fluxos[0];
  assert(f, 'nada foi salvo');
  assert.equal(f.etapas[0].nome, 'CAMISA', 'o nome nao foi guardado: ' + JSON.stringify(f.etapas[0].nome));
  w.document.close();
  console.log('OK    o nome do card e salvo junto do perfil');
}

// 7) a palavra "bloco" nao aparece em lugar nenhum da tela de atendimento
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[aria-label="Adicionar resposta 1"]').click();
  w.eval("const o=atual.etapas[0].opcoes[0];o.resposta='1';caminhoResposta(atual,o,'REGRA');render()");
  // textContent de <body> inclui o miolo de <script>: so' o que esta' na tela conta.
  // rotulo de botao de icone mora em aria-label/title, entao ele entra na varredura.
  const espelho = w.document.body.cloneNode(true);
  espelho.querySelectorAll('script,style').forEach(n => n.remove());
  const texto = espelho.textContent + ' ' + [...espelho.querySelectorAll('[aria-label],[title]')]
    .map(x => (x.getAttribute('aria-label') || '') + ' ' + (x.getAttribute('title') || '')).join(' ');
  assert(!/Bloco|bloco/.test(texto), 'ainda cita bloco: ' + (texto.match(/.{0,40}bloco.{0,40}/i) || ['?'])[0]);
  // nao basta "nao ter bloco": o vocabulario novo tem de estar na tela de fato
  for (const rotulo of ['+ MENU', 'REMOVER MENU', 'Menu inicial', 'Ir para um menu', 'Nome do card']) {
    assert(texto.includes(rotulo), 'falta na tela o rotulo ' + rotulo);
  }
  w.document.close();
  console.log('OK    sumiu a nomenclatura de bloco da tela');
}

// 8) "Regra N" e' o card, e so' o card. O grupo de respostas de dentro nao rouba o nome,
//    e o cabecalho do grupo so' aparece quando ha mais de um (era ai que a tela empolicava).
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  const cabecalhos = () => [...w.document.querySelectorAll('.rule-card > .stage-header > h3')].map(x => x.textContent.trim());
  assert.deepEqual(cabecalhos(), [], 'um grupo soh nao deveria ter cabecalho: ' + JSON.stringify(cabecalhos()));
  const grupos = w.eval('atual.etapas[0].regras.length');
  assert.equal(grupos, 1);
  [...w.document.querySelectorAll('button')].find(x => x.textContent === '+ GRUPO DE RESPOSTAS').click();
  assert.equal(w.eval('atual.etapas[0].regras.length'), 2);
  assert.deepEqual(cabecalhos(), ['Grupo de respostas 1', 'Grupo de respostas 2'], JSON.stringify(cabecalhos()));
  assert(cabecalhos().every(x => !/^Regra/.test(x)), 'o grupo voltou a se chamar Regra');
  w.document.close();
  console.log('OK    o nome "Regra" ficou só para o card');
}

// 9) a linha do caminho nao mora no cabecalho do card (era ela que era desenhada por cima
//    do titulo); e' filha direta do card, entao nao briga por espaco
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[aria-label="Adicionar resposta 1"]').click();
  w.eval("const o=atual.etapas[0].opcoes[0];o.resposta='1';caminhoResposta(atual,o,'REGRA');render()");
  const cards = [...w.document.querySelectorAll('section.branch-node')];
  assert(cards.length >= 1, 'nenhum card de dentro desenhado');
  for (const s of cards) {
    assert(!s.querySelector('.stage-header .branch-path'), 'a trilha voltou para dentro do cabecalho');
    assert(s.querySelector(':scope > .branch-path'), 'o card de dentro nao tem linha de caminho');
  }
  w.document.close();
  console.log('OK    a trilha do caminho e uma linha propria do card');
}

console.log('\nCARDS DO MENU DE ATENDIMENTO — TODOS OS CASOS PASSARAM');
