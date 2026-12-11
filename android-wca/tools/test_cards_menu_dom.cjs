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
  w.document.querySelector('[data-add-regra]').click();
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
  assert(w.document.querySelector('section.branch-node .submenu-panel p.muted'),
    'o submenu novo deveria comecar vazio, com a dica de tocar no +');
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
  w.document.querySelector('[data-add-regra]').click();
  w.eval("const o=atual.etapas[0].opcoes[0];o.resposta='1';caminhoResposta(atual,o,'REGRA');render()");
  // textContent de <body> inclui o miolo de <script>: so' o que esta' na tela conta.
  // rotulo de botao de icone mora em aria-label/title, entao ele entra na varredura.
  const espelho = w.document.body.cloneNode(true);
  espelho.querySelectorAll('script,style').forEach(n => n.remove());
  const texto = espelho.textContent + ' ' + [...espelho.querySelectorAll('[aria-label],[title]')]
    .map(x => (x.getAttribute('aria-label') || '') + ' ' + (x.getAttribute('title') || '')).join(' ');
  assert(!/Bloco|bloco/.test(texto), 'ainda cita bloco: ' + (texto.match(/.{0,40}bloco.{0,40}/i) || ['?'])[0]);
  // nao basta "nao ter bloco": o vocabulario novo tem de estar na tela de fato
  for (const rotulo of ['+ ADICIONAR REGRA', 'REMOVER MENU', 'Menu inicial', 'Ir para um menu', 'Nome do card']) {
    assert(texto.includes(rotulo), 'falta na tela o rotulo ' + rotulo);
  }
  w.document.close();
  console.log('OK    sumiu a nomenclatura de bloco da tela');
}

// 8) um + por card (print de 10/12, 21:55: "fica esse monte de + ... ta muito confuso").
//    Cada card de regra tem UM botao de adicionar, na secao Submenu dele. 23:05: o item do submenu
//    NAO e' um segundo card -- o card de dentro e' o card da regra, aninhado no de fora.
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  const somaPorPainel = () => [...w.document.querySelectorAll('.submenu-panel')]
    .map(x => x.querySelectorAll(':scope > [data-add-regra]').length);
  assert.deepEqual(somaPorPainel(), [1], 'o card deveria ter um unico + de submenu: ' + JSON.stringify(somaPorPainel()));
  assert(!!w.document.querySelector('.submenu-head h3') &&
         w.document.querySelector('.submenu-head h3').textContent === 'Submenu', 'a secao nao se chama Submenu');
  assert(!w.document.body.textContent.includes('GRUPO DE RESPOSTAS'), 'o botao de grupo voltou');
  assert(!w.document.querySelector('.submenu-card'), 'havia card de submenu sem ninguem ter criado');
  // 11/12: o + mora no FIM da lista do card, entao "o primeiro da pagina" e' o do card mais
  // fundo. Todo clique aqui escolhe o + do painel que o teste quer mexer.
  const painelRaiz = () => w.document.querySelector('section.card .submenu-panel');
  const addDo = (painel) => painel.querySelector(':scope > [data-add-regra]');
  const cardsDoPainel = (x) => x.querySelectorAll(':scope > section.branch-node').length;
  addDo(painelRaiz()).click();
  assert.deepEqual(somaPorPainel(), [1, 1], 'criar um item mudou a conta de +: ' + JSON.stringify(somaPorPainel()));
  const lixoPorCard = () => [...w.document.querySelectorAll('section.branch-node')]
    .map(x => [...x.children].filter(f => f.classList.contains('stage-header'))
      .reduce((s, h) => s + h.querySelectorAll('.icon-trash').length, 0));
  assert.deepEqual(lixoPorCard(), [1], 'cada card de dentro precisa de um so botao de remover: ' + JSON.stringify(lixoPorCard()));
  addDo(painelRaiz()).click();
  assert.deepEqual(somaPorPainel(), [1, 1, 1], 'o + se acumulou: ' + JSON.stringify(somaPorPainel()));
  // o + do card de dentro soma no card de dentro, nunca na lista do pai
  assert.equal(cardsDoPainel(painelRaiz()), 2, 'cards dentro do card pai: ' + cardsDoPainel(painelRaiz()));
  const primeiroFilho = painelRaiz().querySelector(':scope > section.branch-node');
  addDo(primeiroFilho.querySelector(':scope > .stage-content > .submenu-panel')).click();
  assert.equal(cardsDoPainel(painelRaiz()), 2, 'o + do filho mexeu na lista do pai');
  assert(w.document.querySelectorAll('section.branch-node .submenu-panel > section.branch-node').length >= 1,
    'o card de dentro nao ganhou o proprio card');
  // 23:05: nao existe mais "card da opcao" separado do "card da regra" -- um card so'
  // 11/12, 07:46 (prints do AutoResponder): o + de regra e a ULTIMA linha da lista dentro do
  // card -- nao cabecalho de secao -- e o unico botao de criar regra solto na tela e' o FAB
  // redondo do canto, como na tela de regras do aplicativo.
  for (const s of [...w.document.querySelectorAll('.submenu-panel')])
    assert.equal(s.lastElementChild.dataset.addRegra, '1', 'o + nao e a ultima linha do card');
  assert.equal([...w.document.querySelectorAll('[data-add-regra]')].length,
    w.document.querySelectorAll('.submenu-panel').length, 'nem todo card tem o proprio +');
  const fabs = w.document.querySelectorAll('[data-fab-regra]');
  assert.equal(fabs.length, 1, 'a tela deveria ter um unico + flutuante: ' + fabs.length);
  assert.equal(fabs[0].textContent, '+', 'o FAB nao e' + ' um +');
  assert.equal(fabs[0].getAttribute('aria-label'), 'Adicionar regra', 'o FAB perdeu o nome acessivel');
  assert(!w.document.querySelector('section [data-fab-regra]'), 'o FAB foi desenhado dentro de um card');
  assert.equal(w.document.querySelectorAll('.submenu-card').length, 0,
    'voltou o card de opcao duplicando o card da regra');
  const vinculos = [...w.document.querySelectorAll('section.branch-node .op-vinculo')];
  assert.equal(vinculos.length, 3, 'cada card de dentro deveria ter o proprio Receber/Enviar: ' + vinculos.length);
  for (const v of vinculos) {
    const rotulos = [...v.querySelectorAll('label')].map(l => l.textContent.trim());
    assert.deepEqual(rotulos, ['Receber', 'Descrição', 'Enviar'], 'campos do card de dentro: ' + JSON.stringify(rotulos));
  }
  // "o icone demais para ir adicionando": nenhum + nasce fora da secao Submenu do card
  for (const s of [...w.document.querySelectorAll('section.branch-node')]) {
    assert.equal([...s.querySelectorAll('button')].filter(b => b.classList.contains('add-response')).length, 0,
      'voltou o + por linha');
    const soltos = [...s.querySelectorAll('.stage-content button')].filter(b =>
      !b.closest('.submenu-head') && !b.closest('.stage-header') && !b.classList.contains('select-trigger') &&
      !b.closest('.task-panel') && !b.closest('.op-vinculo') && !b.classList.contains('submenu-add') &&
      !b.classList.contains('help'));
    assert.deepEqual(soltos.map(b => b.getAttribute('aria-label') || b.textContent.trim()), [],
      'botao solto dentro do card de dentro: ' + soltos.map(b => b.textContent.trim()).join(','));
  }
  w.document.close();
  console.log('OK    um + por card, card da regra aninhado no card de fora');
}

// 9) a linha do caminho nao mora no cabecalho do card (era ela que era desenhada por cima
//    do titulo); e' filha direta do card, entao nao briga por espaco
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[data-add-regra]').click();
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

// 10) 23:05: a opcao do submenu E o card da regra, desenhado dentro do card de fora. Nao existe
//     mais o par "card da opcao" + "card da regra" (era a frase repetida duas vezes na pilha).
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[data-add-regra]').click();
  w.eval("atual.etapas[0].opcoes[0].resposta='1';render()");
  const painel = () => w.document.querySelector('section.card .submenu-panel');
  const filho = painel().querySelector(':scope > section.branch-node');
  assert(filho, 'o + nao criou o card da regra dentro do card de fora');
  assert(!painel().querySelector(':scope > .submenu-card'),
    'voltou o card de opcao antes do card da regra');
  assert(filho.closest('section.card'), 'o card de dentro nao esta dentro do card de fora');
  assert.equal(filho.querySelectorAll(':scope > .stage-header .stage-toggle').length, 1,
    'o card de dentro nao e clicavel para abrir/fechar');
  const campoReceber = filho.querySelector('.op-vinculo input');
  assert(campoReceber && campoReceber.value === '1', 'o Receber do card de dentro nao e' + ' a resposta da opcao');
  const titulo = filho.querySelector('.stage-toggle h3').textContent.trim();
  assert(titulo.startsWith('Regra 2'), 'o card de dentro nao se apresenta como regra: ' + titulo);
  assert.equal([...w.document.querySelectorAll('h3,h2')].filter(x => x.textContent.trim() === titulo).length, 1,
    'o mesmo titulo aparece mais de uma vez na pilha: ' + titulo);
  assert(w.document.querySelectorAll('.submenu-head').length === 2,
    'cada card de regra tem a propria secao Submenu: ' + w.document.querySelectorAll('.submenu-head').length);
  w.eval("atual.etapas[1].nome='IMÃ DE GELADEIRA';render()");
  const deNovo = w.document.querySelector('section.card .submenu-panel > section.branch-node');
  assert(deNovo.querySelector('.stage-toggle h3').textContent.includes('IMÃ DE GELADEIRA'),
    'o nome digitado nao foi para o titulo do card');
  // digitar no Receber do card de dentro escreve na opcao do pai (e' a resposta do cliente)
  const inp = deNovo.querySelector('.op-vinculo input');
  inp.value = '2'; inp.dispatchEvent(new w.Event('input', { bubbles: true }));
  assert.equal(w.eval('atual.etapas[0].opcoes[0].resposta'), '2', 'o Receber do card nao escreve na opcao do pai');
  w.document.close();
  console.log('OK    opcao do submenu e o proprio card da regra, dentro do card de fora');
}


// 11) perfil LEGADO (salvo antes desta rodada) pode ter opcoes em duas regras: o card manda
//     dois menus, e a ordem de envio tem de dizer isso em vez de uma linha generica.
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.eval(`atual.etapas[0].opcoes=[
    {resposta:'1',descricao:'',destino:atual.inicio,regra:'a'},
    {resposta:'2',descricao:'',destino:atual.inicio,regra:'b'}];render()`);
  assert(w.document.querySelector('.order-panel'), 'o painel de ordem sumiu do card da raiz');
  assert(w.document.querySelector('.order-panel').textContent.includes('Menu de opções · 2 menus'),
    'a ordem nao conta os dois menus do perfil legado: ' + w.document.querySelector('.order-panel').textContent.slice(0, 160));
  w.document.close();
  console.log('OK    perfil com duas regras anuncia os dois menus enviados');
}


// 12) "menu com submenu dentro do submedao com outro sub menor" (10/12, 23:05). Descer 8 niveis
//     tocando sempre o ultimo +: cada card novo nasce DENTRO do anterior, e continua tendo um
//     unico + e um Receber proprio. O recuo e a moldura somem do 3o nivel em diante para o fundo
//     da arvore continuar tendo tela para escrever (tools/provar_cards_menu.py mede em pixel).
{
  const { w } = montar(Titulo('MENU FUNDO'));
  const profundidade = 8;
  for (let i = 0; i < profundidade; i++) {
    const b = [...w.document.querySelectorAll('[data-add-regra]')];
    assert(b.length >= i + 1, 'nao ha + no nivel ' + (i + 1) + ' (apenas ' + b.length + ')');
    b[0].click();  // o primeiro e' sempre o do card mais fundo: o + do pai vem depois dos filhos
  }
  assert.equal(w.eval('atual.etapas.length'), profundidade + 1, 'cada toque deveria abrir um card dentro do anterior');
  // a cadeia aninhada: filho dentro do pai, neto dentro do filho...
  let atual = w.document.querySelector('section.card .submenu-panel > section.branch-node');
  let degraus = 0;
  const titulos = [];
  while (atual) {
    titulos.push(atual.querySelector('.stage-toggle h3').textContent.trim());
    degraus++;
    assert(atual.querySelector('.op-vinculo input'), 'card do nivel ' + degraus + ' sem campo Receber');
    const panelAqui = atual.querySelector(':scope > .stage-content > .submenu-panel');
    assert(panelAqui, 'nivel ' + degraus + ' sem secao de submenu');
    assert.equal(panelAqui.querySelectorAll(':scope > [data-add-regra]').length, 1,
      'nivel ' + degraus + ' sem exatamente um +');
    atual = atual.querySelector('.submenu-panel > section.branch-node');
  }
  assert.equal(degraus, profundidade, 'a cadeia aninhada parou em ' + degraus + ' niveis: ' + titulos.join(' > '));
  assert.equal(new Set(titulos).size, titulos.length, 'titulos repetidos na pilha: ' + titulos.join(' | '));
  assert(titulos[titulos.length - 1].startsWith('Regra 9'), 'o card mais fundo nao e numerado: ' + titulos.join(' | '));
  // do 3o nivel em diante o card e a moldura perdem o recuo proprio
  const nodes = [...w.document.querySelectorAll('section.branch-node')];
  assert.equal(nodes.filter(x => !x.classList.contains('fundo')).length, 2,
    'so os dois primeiros cards devem ter moldura funda: ' + nodes.map(x => (x.classList.contains('fundo') ? 'F' : 'C')).join(''));
  const secoes = [...w.document.querySelectorAll('.submenu-panel')];
  assert.equal(secoes.length, profundidade + 1, 'cada card deveria ter sua secao de submenu');
  for (const s of secoes)
    assert.equal(s.querySelectorAll(':scope > [data-add-regra]').length, 1,
      'secao com mais de um botao de +');
  assert.equal(w.document.querySelectorAll('.submenu-card').length, 0, 'voltou card de opcao na descida');
  w.document.close();
  console.log('OK    descer 8 niveis aninhados: um + e um Receber por card, sem titulo repetido');
}

console.log('\nCARDS DO MENU DE ATENDIMENTO — TODOS OS CASOS PASSARAM');
