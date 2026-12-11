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
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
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
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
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

// 8) um + por card (print de 10/12, 21:55: "fica esse monte de + ... ta muito confuso").
//    Cada card tem UM botao de adicionar, na secao Submenu. Nao existe mais botao de linha nem
//    de grupo: os cards vao um abaixo do outro, como no AutoResponder.
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  // cada painel de submenu do card (deste e dos de dentro) tem de ter UM + e um botao por item
  const somaPorPainel = () => [...w.document.querySelectorAll('.submenu-panel')]
    .map(x => x.querySelectorAll(':scope > .submenu-head button[aria-label]').length);
  const lixoPorItem = () => [...w.document.querySelectorAll('.submenu-card')]
    .map(x => x.querySelectorAll(':scope > .sc-head .icon-trash').length);
  assert.deepEqual(somaPorPainel(), [1], 'o card deveria ter um unico + de submenu: ' + JSON.stringify(somaPorPainel()));
  assert(!!w.document.querySelector('.submenu-head h3') &&
         w.document.querySelector('.submenu-head h3').textContent === 'Submenu', 'a secao nao se chama Submenu');
  assert(!w.document.body.textContent.includes('GRUPO DE RESPOSTAS'), 'o botao de grupo voltou');
  assert(!w.document.querySelector('.submenu-card'), 'havia card de submenu sem ninguem ter criado');
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
  assert.deepEqual(somaPorPainel(), [1, 1], 'criar um item mudou a conta de +: ' + JSON.stringify(somaPorPainel()));
  assert.deepEqual(lixoPorItem(), [1], 'cada item precisa de um so botao de remover: ' + JSON.stringify(lixoPorItem()));
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
  assert.deepEqual(somaPorPainel(), [1, 1, 1], 'o + se acumulou: ' + JSON.stringify(somaPorPainel()));
  // o + do card de dentro soma no card de dentro, nunca na lista do pai
  const painelRaiz = () => w.document.querySelector('section.card .submenu-panel');
  const itens = (x) => x.querySelectorAll(':scope > .submenu-card').length;
  assert.equal(itens(painelRaiz()), 2, 'itens do card pai: ' + itens(painelRaiz()));
  w.document.querySelectorAll('[aria-label="Adicionar submenu"]')[1].click();
  assert.equal(itens(painelRaiz()), 2, 'o + do filho mexeu na lista do pai');
  assert.equal(w.document.querySelectorAll('section.branch-node .submenu-panel > .submenu-card').length, 1,
    'o card de dentro nao ganhou o proprio item');
  assert(w.document.body.textContent.includes('Receber') && w.document.body.textContent.includes('Enviar'),
    'as linhas do item nao usam Receber/Enviar');
  // "o icone demais para ir adicionando" (10/12, 21:55): dentro do item so' os controles do
  // cabecalho (subir, descer, lixeira). Nenhum + novo pode nascer no corpo do card.
  for (const c of [...w.document.querySelectorAll('.submenu-card')]) {
    // os unicos botoes fora do cabecalho do item sao os seletores (Enviar / Ir para)
    const fora = [...c.querySelectorAll('button')].filter(b => !b.closest('.sc-head') && !b.classList.contains('select-trigger'));
    assert.deepEqual(fora.map(b => b.getAttribute('aria-label') || b.textContent.trim()), [],
      'botao solto dentro do item de submenu');
    assert.equal([...c.querySelectorAll('button')].filter(b => b.classList.contains('add-response')).length, 0,
      'voltou o + por linha');
  }
  w.document.close();
  console.log('OK    um + so por card, itens um abaixo do outro');
}

// 9) a linha do caminho nao mora no cabecalho do card (era ela que era desenhada por cima
//    do titulo); e' filha direta do card, entao nao briga por espaco
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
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

// 10) cada item do submenu e um card, e o card de dentro e desenhado como proximo da lista,
//     um abaixo do outro -- nao dentro da linha do item (era assim que virava "card sobre card").
{
  const { w } = montar(Titulo('MENU DE SERVIÇOS'));
  w.document.querySelector('[aria-label="Adicionar submenu"]').click();
  w.eval("atual.etapas[0].opcoes[0].resposta='1';render()");
  const painel = () => w.document.querySelector('.submenu-panel');
  const linha = () => painel().querySelector('.submenu-card');
  assert(linha(), 'o item nao virou card de submenu');
  assert(!linha().querySelector('section.branch-node'), 'o card de dentro voltou a morar dentro da linha');
  const irmao = painel().querySelector('section.branch-node');
  assert(irmao, 'o card de dentro nao aparece abaixo do item');
  assert.equal([...painel().children].indexOf(irmao), [...painel().children].indexOf(linha()) + 1,
    'o card de dentro nao e o proximo item da lista');
  assert(linha().textContent.includes('Receber') && linha().textContent.includes('Enviar'),
    'o card do item nao mostra Receber/Enviar: ' + linha().textContent.slice(0, 80));
  assert(w.document.querySelectorAll('.submenu-head').length === 2,
    'cada card de submenu tem a propria secao: ' + w.document.querySelectorAll('.submenu-head').length);
  // 22:40 (print): com o nome do card de dentro escrito TAMBEM no item, a pilha mostra a mesma
  // frase duas vezes seguidas e parece que um card foi criado por cima do outro. O item conta o
  // que o cliente manda; o nome do menu fica so' no card de dentro.
  w.eval("atual.etapas[1].nome='IMÃ DE GELADEIRA';render()");
  const titItem = w.document.querySelector('.submenu-card .sc-title').textContent.trim();
  const titDentro = w.document.querySelector('section.branch-node h3').textContent.trim();
  assert(titDentro.includes('IMÃ DE GELADEIRA'), 'o card de dentro nao assume o nome do menu: ' + titDentro);
  assert(titItem !== titDentro, 'item e card de dentro dizem a mesma coisa na pilha: ' + titItem);
  assert(titItem.startsWith('Opção 1'), 'o item deveria comecar com a numeracao: ' + titItem);
  w.document.close();
  console.log('OK    item do submenu e um card; o de dentro vem logo abaixo e nao repete o nome');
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


// 12) "menu com submenu dentro do submedao com outro sub menor" (10/12, 21:55): o fundo da
//     arvore nao pode virar parede de campo nem sumir da tela. Aqui o + e' clicado em sequencia,
//     entao cada card novo fica mais fundo que o anterior.
{
  const { w } = montar(Titulo('MENU FUNDO'));
  const profundidade = 8;
  for (let i = 0; i < profundidade; i++) {
    const b = [...w.document.querySelectorAll('[aria-label="Adicionar submenu"]')];
    assert(b.length >= i + 1, 'nao ha + no nivel ' + (i + 1) + ' (apenas ' + b.length + ')');
    b[b.length - 1].click();
  }
  assert.equal(w.eval('atual.etapas.length'), profundidade + 1, 'cada toque deveria abrir um card mais fundo');
  const cards = [...w.document.querySelectorAll('.submenu-card')];
  assert(cards.length >= profundidade, 'sumiram cards de submenu na descida');
  // cada card de dentro e' irmao do item na mesma secao (empilhado), nao filho da linha:
  // era isso que fazia o formulario do neto aparecer na frente do avo
  const secoesDoCard = [...w.document.querySelectorAll('section.card .submenu-panel')];
  assert(secoesDoCard.length >= 1, 'a secao de submenu do card da raiz sumiu');
  assert(w.document.body.textContent.includes('Regra 9'), 'o card mais fundo nao e' + ' numerado: ' +
    [...w.document.querySelectorAll('.sc-head')].map(x => x.textContent.trim().slice(0, 14)).join(' | '));
  // e continua havendo exatamente um + por secao, em cada um dos 9 cards
  // do 3o nivel em diante o card e a moldura perdem o recuo proprio (classe raso/fundo):
  // sem isso cada nivel custava ~14px e, com 20 abertos, sobravam 69px para escrever
  const cheios = cards.filter((c) => !c.classList.contains('raso'));
  assert.equal(cheios.length, 3, 'so os 3 primeiros cards devem ter recuo proprio: ' +
    cards.map((c) => (c.classList.contains('raso') ? 'r' : 'C')).join(''));
  // a moldura de dentro so' fica rasa junto do card que ela contem (nunca antes, nunca depois)
  for (const c of cards) {
    const mae = c.closest('section.branch-node');
    if (!mae) continue;
    assert.equal(mae.classList.contains('fundo'), c.classList.contains('raso'),
      'card ' + c.querySelector('.sc-title').textContent.trim() + ' e sua moldura discordam sobre o recuo');
  }
  assert(cards[cards.length - 1].closest('section.branch-node').classList.contains('fundo'),
    'a moldura do fundo da arvore nao esta rasa');
  const secoes = [...w.document.querySelectorAll('.submenu-panel')];
  assert.equal(secoes.length, profundidade + 1, 'cada card deveria ter sua secao de submenu');
  for (const s of secoes)
    assert.equal(s.querySelectorAll(':scope > .submenu-head button[aria-label]').length, 1,
      'secao com mais de um botao de +');
  w.document.close();
  console.log('OK    descer 8 niveis de submenu continua legivel, um + por card');
}

console.log('\nCARDS DO MENU DE ATENDIMENTO — TODOS OS CASOS PASSARAM');
