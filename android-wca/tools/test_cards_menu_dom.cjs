/*
 * As telas de regra do menu de atendimento (prints de 10/12 e o GIF de 11/12, 08:34).
 *
 * O pedido, na ordem em que ele foi ficando claro:
 *  - "criar um menu de atendimento... dentro da regra numero um ou da numero dois teria como
 *    adicionar mais regras e assim por diante, só que tudo isso sendo feito no card";
 *  - "não é para ser tudo na tela principal... meio que vai abrir um novo card, uma nova tela...
 *    quando clicar no card, o card dele é para você clicar".
 *
 * Então: a tela do perfil mostra uma LISTA de cards curtos (nome, o que o cliente manda, o que o
 * card devolve). Tocar num card ABRE A TELA daquela regra. É nessa tela que ficam os campos, as
 * tarefas e os cards de dentro -- que são curtos de novo e abrem a tela da regra seguinte. Nada de
 * desenhar a árvore inteira na tela principal.
 *
 * A pagina real roda no jsdom; nada aqui e' simulado com texto copiado do fonte.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const HTML = 'android-wca/app/src/main/assets/tarefas-editor.html';
const ABRIR_MENU = (w) => w.eval(
  "atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos[0].texto='pp';atual.atendimento=true;render()");

function montar(nomeRaiz) {
  let sent;
  const d = new JSDOM(fs.readFileSync(HTML, 'utf8'), {
    runScripts: 'dangerously',
    beforeParse(w) { w.FluxosBridge = { carregar() {}, salvar(s) { sent = JSON.parse(s) } }; w.confirm = () => true; w.scrollTo = () => {} }
  });
  const w = d.window;
  w.iniciar();
  ABRIR_MENU(w);
  if (nomeRaiz !== undefined) { entrarNaRegra(w); nomear(w, nomeRaiz); }
  return { w, documento: () => sent };
}

// ---- leitura da tela --------------------------------------------------------------------------
// 1.1.93 -- a porta agora e' uma so' e mora no perfil: ADICIONAR REGRAS / EDITAR REGRAS.
// Abrir a tela de um card e' tocar na porta; se a rota ja' ia dentro de um card, a tela
// nasce focada nesse card (a lista so' aparece quando a porta abre no nivel das regras).
const botao = (w) => w.document.querySelector('.rules-gate');
const irParaTela = (w, n = 0) => {
  // dentro da ficha de um card nao h'a porta nenhuma -- a porta e' uma so' e mora no perfil,
  // entao o caminho e' subir ate' o perfil e abrir por la' (e' o caminho do usuario tambem)
  let p = botao(w);
  for (let guarda = 0; !p && guarda < 8; guarda++) {
    const v = w.document.querySelector('.btn-voltar');
    assert(v, 'nem a porta das regras nem o botao de voltar apareceram');
    v.click();
    p = botao(w);
  }
  assert(p, 'sumiu a porta unica das regras');
  p.click();
  const tela = w.document.querySelector('.tela-menu');
  assert(tela, 'a porta nao abriu a tela das regras');
  const linha = tela.querySelectorAll('.rules-corpo .rule-row')[n];
  if (linha) linha.click();
  return w.document.querySelector('.tela-menu');
};
const linhas = (w) => [...w.document.querySelectorAll('.rule-row')].map((r) => ({
  id: r.dataset.regra,
  // o badge "· Menu inicial" e um <small> a parte: o nome e' so' o texto do titulo
  nome: r.querySelector('.rule-nome').firstChild.textContent.trim(),
  recebe: r.querySelectorAll('.rule-linha span')[0].textContent.trim(),
  envia: r.querySelectorAll('.rule-linha span')[1].textContent.trim(),
}));
const tituloTela = (w) => (w.document.querySelector('.regra-titulo strong') || {}).textContent?.trim() || '';
const subtituloTela = (w) => (w.document.querySelector('.regra-titulo small') || {}).textContent?.trim() || '';
const campo = (w, rotulo) => {
  const l = [...w.document.querySelectorAll('.stage-content label')].find((x) => x.textContent.trim() === rotulo);
  return l && l.nextElementSibling;
};
const digitar = (w, rotulo, valor) => {
  const c = campo(w, rotulo);
  assert(c, 'a tela nao tem o campo ' + rotulo);
  c.value = valor; c.dispatchEvent(new w.Event('input', { bubbles: true }));
  return c;
};
const entrarNaRegra = (w, n = 0) => {
  const r = w.document.querySelectorAll('.rule-row')[n];
  assert(r, 'a lista nao tem o card curto ' + (n + 1));
  r.click();
  assert(w.document.querySelector('.regra-topo'), 'tocar no card nao abriu a tela da regra');
};
const voltar = (w) => {
  const b = w.document.querySelector('.btn-voltar');
  assert(b, 'a tela da regra nao tem o botao de voltar');
  b.click();
};
const criarNaTela = (w) => {
  const b = w.document.querySelector('.submenu-panel > [data-add-regra]');
  assert(b, 'a tela da regra nao tem o + de criar card dentro, no fim da lista');
  b.click();
};
const nomear = (w, nome) => { if (nome !== '') digitar(w, 'Nome do card', nome); };
// o + do fim da lista cria o card de dentro (linha curta) e a gente entra nele tocando na linha --
// e' exatamente o fluxo do GIF: adicionou, aparece, toca, abre a tela.
const novoCard = (w) => {
  criarNaTela(w);
  const rows = w.document.querySelectorAll('.submenu-panel > .rule-row');
  const ultimo = rows[rows.length - 1];
  assert(ultimo, 'o + nao criou a linha curta do card de dentro');
  ultimo.click();
  assert(w.document.querySelector('.regra-topo'), 'a linha curta nao abriu a tela da regra');
};

// 1) a tela principal e' a LISTA: um card curto por regra, e nenhum campo de regra desenhado nela
{
  const { w } = montar();
  assert.equal(w.document.querySelectorAll('.rule-row').length, 1, 'cards curtos na lista: ' + w.document.querySelectorAll('.rule-row').length);
  assert.equal(w.document.querySelectorAll('section .stage-content').length, 0,
    'a lista desenhou o corpo de uma regra na tela principal');
  assert(!w.document.querySelector('.regra-topo'), 'a lista nasceu como tela de regra');
  assert(!w.document.querySelector('[data-add-regra]'), 'a lista nao deveria ter o + dentro de card nenhum');
  assert(!!w.document.querySelector('.rules-gate'), 'sumiu a porta unica das regras do perfil');
  // a lista existe no documento (e' ela que viaja para a tela), mas atras da porta ela nao aparece
  const lista = w.document.querySelector('.rules-corpo');
  assert(lista && lista.hidden, 'a lista de regras aparece na tela do perfil');
  assert.equal(w.document.querySelectorAll('[data-criar-regras]').length, 1, 'a tela nao tem a linha de criar regras');
  const l = linhas(w)[0];
  assert.equal(l.nome, 'Regra 1', 'card sem nome nao se numera: ' + l.nome);
  assert(l.recebe.includes('pp'), 'o card curto nao mostra o gatilho: ' + l.recebe);
  w.document.close();
  console.log('OK    a tela principal e a lista de cards curtos, sem corpo de regra');
}

// 2) tocar no card abre a TELA da regra, com o titulo, o subtitulo de nivel e os campos dela
{
  const { w } = montar();
  entrarNaRegra(w);
  assert.equal(tituloTela(w), 'Regra 1', 'titulo da tela: ' + tituloTela(w));
  assert(subtituloTela(w).includes('Regra 1'), 'a tela nao diz onde estou: ' + subtituloTela(w));
  assert(w.document.querySelector('.regra-titulo small b'), 'a tela nao escreve o nivel em destaque');
  assert(subtituloTela(w).includes('Nível 1'), 'a tela nao diz o nivel: ' + subtituloTela(w));
  for (const rotulo of ['Nome do card']) assert(campo(w, rotulo), 'a tela da regra nao tem ' + rotulo);
  assert(!w.document.querySelector('.rule-row'), 'a tela da regra mostra a lista de novo');
  w.document.close();
  console.log('OK    o card e clicavel: abre a tela da regra');
}

// 3) o titulo acompanha o nome digitado, na tela e na lista, e o card sem nome continua numerado
{
  const { w } = montar('MENU DE SERVIÇOS');
  assert.equal(tituloTela(w), 'Regra 1 · MENU DE SERVIÇOS', 'titulo: ' + tituloTela(w));
  digitar(w, 'Nome do card', 'B AUTOCOPIATIVO');
  assert.equal(tituloTela(w), 'Regra 1 · B AUTOCOPIATIVO', 'o titulo nao acompanha a digitacao');
  voltar(w);
  assert.equal(linhas(w)[0].nome, 'Regra 1 · B AUTOCOPIATIVO', 'a lista nao atualizou: ' + linhas(w)[0].nome);
  assert(linhas(w)[0].nome.includes('Regra 1'), 'sumiu o numero do card: ' + linhas(w)[0].nome);
  w.document.close();
  console.log('OK    o nome digitado aparece na tela, na lista e com numero');
}

// 4) os seletores de destino citam o card pelo nome -- nao existe mais "Bloco N" solto
{
  const { w } = montar('MENU DE SERVIÇOS');
  voltar(w);
  w.eval("atual.etapas.push({id:'outro',acoes:[],opcoes:[],mostrarMenu:true,nome:'IMÃ DE GELADEIRA'});render()");
  const gatilho = [...w.document.querySelectorAll('.select-trigger')].find((x) => x.getAttribute('aria-label') === 'Menu inicial');
  assert(gatilho, 'seletor do card inicial sumiu');
  gatilho.click();
  const modal = w.document.querySelector('.select-overlay');
  assert(modal, 'o seletor nao abriu');
  const itens = [...modal.querySelectorAll('.select-item')].map((x) => x.textContent);
  assert(itens.some((t) => /Regra 2 · IMÃ DE GELADEIRA/.test(t)), 'destino sem nome: ' + JSON.stringify(itens));
  assert(!itens.some((t) => /Bloco/.test(t)), 'a palavra "Bloco" voltou: ' + JSON.stringify(itens));
  w.document.close();
  console.log('OK    os destinos citam o card pelo nome');
}

// 5) os cards de dentro sao linhas curtas NA TELA DO PAI, e cada uma abre a tela da sua regra
{
  const { w } = montar('MENU DE SERVIÇOS');
  novoCard(w);
  digitar(w, 'Receber', '1');
  nomear(w, 'IMÃ DE GELADEIRA');
  assert.equal(tituloTela(w), 'Opção 1 · IMÃ DE GELADEIRA', 'a tela do card de dentro: ' + tituloTela(w));
  assert.equal(campo(w, 'Receber').value, '1', 'o Receber do card de dentro nao e a resposta da opcao');
  assert(subtituloTela(w).includes('Nível 2'), 'a tela do filho repetiu o nivel da mae: ' + subtituloTela(w));
  assert(subtituloTela(w).includes('MENU DE SERVIÇOS'), 'a tela nao diz de onde vim: ' + subtituloTela(w));
  voltar(w);
  assert.equal(w.document.querySelectorAll('.submenu-panel').length, 1,
    'a tela de uma regra tem uma secao de submenu so');
  assert(!w.document.querySelector('.op-vinculo'),
    'a tela do pai desenhou os campos do card de dentro');
  assert.equal(linhas(w).filter((x) => x.nome.startsWith('Opção 1')).length, 1,
    'mais de um card de dentro: ' + JSON.stringify(linhas(w).map((x) => x.nome)));
  const l2 = linhas(w).find((x) => x.nome.startsWith('Opção 1'));
  assert.equal(l2.nome, 'Opção 1 · IMÃ DE GELADEIRA', 'a linha curta nao cita o nome: ' + l2.nome);
  assert.equal(l2.recebe, '1', 'a linha curta nao mostra o que o cliente manda: ' + l2.recebe);
  assert(tituloTela(w) === 'Regra 1 · MENU DE SERVIÇOS', 'a linha curta mexeu no titulo: ' + tituloTela(w));
  // e a linha curta leva de volta para a mesma tela
  w.document.querySelector('.submenu-panel > .rule-row').click();
  assert.equal(tituloTela(w), 'Opção 1 · IMÃ DE GELADEIRA', 'a linha curta nao reabriu o card');
  w.document.close();
  console.log('OK    card de dentro e linha curta que abre a propria tela');
}

// 6) a cadeia: Regra 1 > Opção 1 > Submenu 1 > Submenu 1, cada uma na sua tela, e o voltar sobe um degrau
{
  const { w } = montar('MENU FUNDO');
  const nomes = ['IMÃ DE GELADEIRA', 'CATÁLOGO', 'CONTATO'];
  for (let n = 0; n < 3; n++) { novoCard(w); digitar(w, 'Receber', String(n + 1)); nomear(w, nomes[n]); }
  assert.equal(w.eval('atual.etapas.length'), 4, 'cards criados: ' + w.eval('atual.etapas.length'));
  assert.equal(w.eval('rotaRegras.length'), 4, 'a rota nao desceu ate o ultimo: ' + w.eval('rotaRegras.length'));
  assert.equal(tituloTela(w), 'Submenu 1 · CONTATO', 'fim da cadeia: ' + tituloTela(w));
  assert(subtituloTela(w).includes('Nível 4'), 'nivel do ultimo: ' + subtituloTela(w));
  // cada tela mostra so' o card de dentro dela, nunca a pilha toda
  const titulos = [];
  for (let degrau = 0; degrau < 4; degrau++) {
    titulos.push(tituloTela(w));
    assert.equal(w.document.querySelectorAll('.stage-content').length, 1,
      'a tela desenhou mais de um corpo de regra: ' + w.document.querySelectorAll('.stage-content').length);
    voltar(w);   // do ultimo card ate a lista: 4 degraus de voltar
  }
  assert.deepEqual(titulos, ['Submenu 1 · CONTATO', 'Submenu 1 · CATÁLOGO', 'Opção 1 · IMÃ DE GELADEIRA', 'Regra 1 · MENU FUNDO'],
    'a escada de titulos: ' + JSON.stringify(titulos));
  assert(!w.document.querySelector('.regra-topo'), 'depois de voltar tudo nao sobrou na lista');
  assert.equal(w.document.querySelectorAll('.rule-row').length, 1, 'a lista deveria ter um card de raiz so');
  assert.equal(new Set(titulos).size, titulos.length, 'titulo repetido na pilha: ' + titulos.join(' | '));
  w.document.close();
  console.log('OK    cada regra e uma tela; voltar sobe um degrau e numeracao nao repete');
}

// 7) o nome atravessa o salvar: volta no JSON que o MotorFluxo vai ler
{
  const { w, documento } = montar('CAMISA');
  w.eval("salvar()");
  const f = documento() && documento().fluxos && documento().fluxos[0];
  assert(f, 'nada foi salvo');
  assert.equal(f.etapas[0].nome, 'CAMISA', 'o nome nao foi guardado: ' + JSON.stringify(f.etapas[0].nome));
  w.document.close();
  console.log('OK    o nome do card e salvo junto do perfil');
}

// 8) a palavra "bloco" nao aparece em lugar nenhum: nem na lista, nem na tela da regra
{
  const { w } = montar('MENU DE SERVIÇOS');
  criarNaTela(w);
  const espelhoDe = (rotulo) => {
    const espelho = w.document.body.cloneNode(true);
    espelho.querySelectorAll('script,style').forEach((n) => n.remove());
    return espelho.textContent + ' ' + [...espelho.querySelectorAll('[aria-label],[title]')]
      .map((x) => (x.getAttribute('aria-label') || '') + ' ' + (x.getAttribute('title') || '')).join(' ');
  };
  let texto = espelhoDe();
  assert(!/Bloco|bloco/.test(texto), 'ainda cita bloco: ' + (texto.match(/.{0,40}bloco.{0,40}/i) || ['?'])[0]);
  for (const rotulo of ['+ ADICIONAR OPÇÃO', 'REMOVER MENU', 'Nome do card', 'VOLTAR PARA AS REGRAS', 'Opções']) {
    assert(texto.includes(rotulo), 'falta na tela da regra o rotulo ' + rotulo);
  }
  voltar(w);
  texto = espelhoDe();
  assert(!/Bloco|bloco/.test(texto), 'a lista cita bloco: ' + (texto.match(/.{0,40}bloco.{0,40}/i) || ['?'])[0]);
  assert(/ADICIONAR REGRAS|EDITAR REGRAS/.test(texto), 'a porta nao se nomeia no plural: ' + texto.slice(0, 90));
  for (const rotulo of ['Regras', 'Menu inicial']) assert(texto.includes(rotulo), 'falta na lista o rotulo ' + rotulo);
  for (const deDentro of ['+ ADICIONAR OPÇÃO', '+ ADICIONAR SUBMENU'])
    assert(!texto.includes(deDentro), 'a lista desenhou o adicionar de dentro de um card: ' + deDentro);
  w.document.close();
  console.log('OK    sumiu a nomenclatura de bloco da lista e da tela da regra');
}

// 9) um unico adicionar por tela, no FIM da lista de cards de dentro; o da lista e' o FAB
{
  const { w } = montar('MENU DE SERVIÇOS');
  const somaPorPainel = () => [...w.document.querySelectorAll('.submenu-panel')]
    .map((x) => x.querySelectorAll(':scope > [data-add-regra]').length);
  criarNaTela(w);
  assert.deepEqual(somaPorPainel(), [1], 'a tela deveria ter um unico +: ' + JSON.stringify(somaPorPainel()));
  const painel = w.document.querySelector('.submenu-panel');
  assert.equal(painel.lastElementChild.dataset.addRegra, '1', 'o + nao e a ultima linha da lista');
  assert.equal(painel.querySelectorAll(':scope > .rule-row').length, 1, 'o + criou dois cards: ' + painel.querySelectorAll(':scope > .rule-row').length);
  // criar DENTRO do card de dentro nao mexe na lista do pai
  w.document.querySelector('.submenu-panel > .rule-row').click();
  criarNaTela(w);
  assert.equal(w.document.querySelectorAll('.submenu-panel > .rule-row').length, 1,
    'a tela nova criou card em outro lugar');
  voltar(w);
  assert.equal(w.document.querySelectorAll('.submenu-panel > .rule-row').length, 1,
    'o + do filho mexeu na lista do pai: ' + w.document.querySelectorAll('.submenu-panel > .rule-row').length);
  assert.equal(w.document.querySelectorAll('[data-criar-regras]').length, 0,
    'dentro de um card nao pode haver linha de criar regras');
  voltar(w);
  assert.equal(w.document.querySelectorAll('.rules-gate').length, 1, 'voltando, sumiu a porta das regras');
  w.document.close();
  console.log('OK    um adicionar por tela, no fim da lista; o da tela principal e o FAB');
}

// 10) o card de dentro nao e' desenhado por cima de nada: fechar a regra esconde os campos, e o
//     corpo de uma regra nunca aparece duas vezes na mesma tela
{
  const { w } = montar('REGRA 1');
  voltar(w);
  assert.equal(w.document.querySelectorAll('.stage-content').length, 0, 'a lista tem corpo de regra');
  entrarNaRegra(w);
  novoCard(w);
  voltar(w);
  const filho = w.document.querySelector('.submenu-panel > .rule-row');
  assert(filho, 'o card de dentro nao e uma linha curta na tela do pai');
  assert.equal(w.document.querySelectorAll('.stage-content').length, 1, 'a tela tem dois corpos de regra');
  const conteudo = w.document.querySelector('section .stage-content');
  assert(!conteudo.hidden, 'a tela abriu fechada');
  const visiveis = (x) => [...x.querySelectorAll('input,button,select,textarea')].filter((n) => {
    for (let a = n; a; a = a.parentElement) if (a.hidden) return false; return true }).length;
  const comCampos = visiveis(conteudo);
  assert(comCampos > 0, 'a tela aberta nao tem campos');
  w.document.querySelector('section .stage-toggle').click();
  assert(w.document.querySelector('section .stage-content').hidden, 'tocar no titulo nao fechou');
  assert.equal(visiveis(conteudo), 0, 'fechado, ainda ha campos na tela');
  // (a lista ja' foi conferida no caso 1: la nao ha corpo de regra nenhum)
  w.document.close();
  console.log('OK    a tela mostra um corpo de regra so, e ele fecha pelo titulo');
}

// 11) perfil LEGADO (salvo antes desta rodada) pode ter opcoes em duas regras: o card manda
//     dois menus, e a ordem de envio tem de dizer isso em vez de uma linha generica.
{
  const { w } = montar('MENU DE SERVIÇOS');
  w.eval(`atual.etapas[0].opcoes=[
    {resposta:'1',descricao:'',destino:atual.inicio,regra:'a'},
    {resposta:'2',descricao:'',destino:atual.inicio,regra:'b'}];render()`);
  assert(w.document.querySelector('.order-panel'), 'o painel de ordem sumiu da tela da regra');
  assert(w.document.querySelector('.order-panel').textContent.includes('Menu de opções · 2 menus'),
    'a ordem nao conta os dois menus do perfil legado: ' + w.document.querySelector('.order-panel').textContent.slice(0, 160));
  w.document.close();
  console.log('OK    perfil com duas regras anuncia os dois menus enviados');
}

// 12) 8 niveis: descer tocando nos cards e subir pelo voltar, sem jamais desenhar a pilha toda
{
  const { w } = montar('MENU FUNDO');
  const profundidade = 8;
  for (let i = 0; i < profundidade; i++) {
    novoCard(w);
    digitar(w, 'Receber', String(i + 1));
  }
  assert.equal(w.eval('atual.etapas.length'), profundidade + 1, 'cada + deveria abrir uma regra dentro da anterior');
  assert.equal(w.eval('rotaRegras.length'), profundidade + 1, 'a rota nao desceu tudo: ' + w.eval('rotaRegras.length'));
  assert.equal(w.document.querySelectorAll('.stage-content').length, 1, 'a tela desenhou a pilha inteira');
  assert.equal(tituloTela(w), 'Submenu 1', 'o card mais fundo voltou a contar a lista de etapas: ' + tituloTela(w));
  assert(subtituloTela(w).includes('Nível ' + (profundidade + 1)), 'nivel errado: ' + subtituloTela(w));
  let degraus = 0;  // cada voltar sobe um degrau; o ultimo devolve a tela de regras
  while (w.document.querySelector('.btn-voltar')) { voltar(w); degraus++; }
  assert.equal(degraus, profundidade + 1, 'o voltar subiu ' + degraus + ' degraus de ' + (profundidade + 1));
  assert(!w.document.querySelector('.regra-topo'), 'acabou o voltar e continua em tela de regra');
  assert.equal(w.document.querySelectorAll('.rule-row').length, 1, 'a lista nao e mais um card de raiz');
  w.document.close();
  console.log('OK    descer 8 niveis por telas, cada uma com um corpo e um adicionar');
}

// 13) a tela do card de dentro e' uma tela de verdade: cabecalho fechavel, linha do caminho
//     DEBAIXO do cabecalho, setas que reordenam sem abrir nada e nivel que sobrevive a digitacao.
//     (11/12, 09:20: sem stopPropagation na .rule-acoes, o ↑↓ e a lixeira abriam a tela do filho
//     no lugar de mexer na lista; sem o else if(e.interno) o card de dentro perdia o ^ fechavel.)
{
  const { w } = montar('MENU DE SERVIÇOS');
  novoCard(w);
  const secao = w.document.querySelector('section');
  assert(subtituloTela(w).includes('Nível 2'), 'a tela do filho nao diz o nivel: ' + subtituloTela(w));
  assert(secao.classList.contains('branch-node'), 'a tela do card de dentro nao e um no: ' + secao.className);
  // a tela e sempre RASA: o nivel nao pode recuar a largura (e' o que quebrava o fundo do submenu)
  assert(!secao.classList.contains('fundo'), 'a tela de uma regra foi desenhada recuada: ' + secao.className);
  const cab = secao.querySelector(':scope > .stage-header');
  assert(cab, 'o card de dentro nao tem cabecalho na propria tela');
  const alternar = cab.querySelector('.stage-toggle');
  assert(alternar && alternar.getAttribute('aria-expanded') === 'true', 'o cabecalho do card de dentro nao e fechavel');
  assert(alternar.textContent.includes('Opção 1'), 'o cabecalho nao cita o card: ' + alternar.textContent.trim());
  const caminho = secao.querySelector(':scope > .branch-path');
  assert(caminho, 'sumiu a linha do caminho do corpo da regra');
  assert(!caminho.closest('.stage-header'), 'a linha do caminho voltou a ser colada dentro do cabecalho');
  assert(caminho.getAttribute('aria-label'), 'a linha do caminho sem rotulo acessivel');
  digitar(w, 'Nome do card', 'CATÁLOGO');
  assert(subtituloTela(w).includes('Nível 2'), 'digitar o nome apagou o nivel: ' + subtituloTela(w));
  assert(subtituloTela(w).includes('MENU DE SERVIÇOS'), 'digitar o nome apagou a trilha: ' + subtituloTela(w));
  alternar.click();
  assert(secao.querySelector('.stage-content').hidden, 'tocar no cabecalho do card de dentro nao fechou');
  alternar.click();
  assert(!secao.querySelector('.stage-content').hidden, 'reabrir o cabecalho nao devolveu os campos');
  // dois cards de dentro: a SETA da linha reordena a lista sem mudar de tela
  criarNaTela(w); criarNaTela(w);
  const fila = () => [...w.document.querySelectorAll('.submenu-panel > .rule-row')].map((r) => r.dataset.regra);
  const rota = () => w.eval('rotaRegras.slice().join(\"|\")');
  const antes = fila(), naRota = rota();
  assert.equal(antes.length, 2, 'o + da tela nao criou duas linhas: ' + JSON.stringify(antes));
  w.document.querySelector('.submenu-panel > .rule-row [aria-label=\"Mover regra para baixo\"]').click();
  assert.deepEqual(fila(), [antes[1], antes[0]], 'a seta da linha nao reordenou a lista de dentro');
  assert.equal(rota(), naRota, 'a seta da linha abriu a tela do filho');
  assert.equal(tituloTela(w), 'Opção 1 · CATÁLOGO', 'a seta da linha mudou de tela: ' + tituloTela(w));
  // a lixeira da linha pede confirmacao na mesma tela
  w.document.querySelector('.submenu-panel > .rule-row [aria-label=\"Remover opção\"]').click();
  assert(w.document.querySelector('.remove-overlay'), 'a lixeira da linha nao pediu confirmacao');
  assert.equal(rota(), naRota, 'a lixeira da linha abriu a tela em vez de remover');
  w.document.querySelector('.remove-overlay button.danger').click();
  assert.equal(fila().length, 1, 'remover a linha nao tirou o card de dentro');
  assert.equal(rota(), naRota, 'remover a linha mudou de tela');
  w.document.close();
  console.log('OK    a tela do card de dentro: cabecalho fechavel, caminho fora do titulo, setas na linha');
}

// 14) a escada para (print de 11/12, 09:24): o card de dentro pode ter SO uma tarefa de envio.
//     Antes cada card novo nascia modoRamo='REGRA', nao tinha o botao de tarefa e a validacao
//     exigia 'Adicione ao menos uma resposta neste caminho' -- e a resposta nova era outro card
//     com a mesma exigencia. Para sempre.
{
  const { w, documento } = montar('Teste');
  novoCard(w);
  digitar(w, 'Receber', 'Resp');            // e' o que o cliente manda para abrir este card
  assert(w.document.querySelector('.btn-tarefa'), 'a tela do card de dentro nao oferece tarefa de envio');
  assert.equal(w.document.querySelectorAll('[data-add-regra]').length, 1, 'sumiu o + do submenu do card de dentro');
  // vazio ele NAO bloqueia (11/12, 13:04 -- 'a vezes ele pede mais um'): montar um cardapio com
  // submenu dentro de submenu cria varios cards de uma vez, e fechar a gravacao por causa de um
  // card ainda sem resposta jogaria todo o trabalho fora. O aviso e em outro lugar: o badge na
  // linha da lista e a mensagem depois de salvar.
  w.salvar();
  const e0 = [...w.document.querySelectorAll('.erro-campo')].map((x) => x.textContent.trim());
  assert.equal(e0.length, 0, 'card de dentro vazio ainda bloqueia a tela: ' + JSON.stringify(e0));
  assert(!/Adicione ao menos uma resposta/.test(e0.join(' ')), 'voltou a exigencia de resposta infinita');
  w.eval("gravando=null");            // a ponte respondeu; o editor destrava
  // uma tarefa de envio basta: o perfil salva com o card de dentro folha
  w.eval("const a=atual.etapas[atual.etapas.length-1];seletorTarefa=a;adicionarTarefa('TEXTO');a.acoes[0].conteudo='Oi, segue o catálogo';render()");
  w.salvar();
  assert.equal([...w.document.querySelectorAll('.erro-campo')].length, 0, 'card com tarefa ainda da erro');
  const f = documento();
  assert(f, 'com o card de dentro tendo so uma tarefa nada foi salvo');
  assert.equal(f.fluxos[0].etapas.length, 2, 'etapas salvas: ' + f.fluxos[0].etapas.length);
  assert.deepEqual(f.fluxos[0].etapas.map((e) => [e.opcoes.length, e.acoes.length]), [[1, 0], [0, 1]],
    'a folha nao ficou com tarefa sem submenu: ' + JSON.stringify(f.fluxos[0].etapas.map((e) => [e.opcoes.length, e.acoes.length])));
  assert.equal(f.fluxos[0].etapas[1].acoes[0].conteudo, 'Oi, segue o catálogo');
  // a trilha diz o que o card tem
  assert(w.document.querySelector('section .branch-path').textContent.includes('Tarefas deste caminho'),
    'a trilha nao descreve a folha: ' + w.document.querySelector('section .branch-path').textContent.trim());
  // o cabecalho nao pode escrever 'VOLTAR PARA AS REGRAS' duas vezes, e o formulario do perfil
  // tem de sair da frente: a tela da regra e OUTRA tela.
  const voltarBtn = w.document.querySelector('.btn-voltar');
  assert.equal(voltarBtn.textContent.trim(), 'VOLTAR PARA AS REGRAS', 'rotulo do voltar repetido: ' + voltarBtn.textContent.trim());
  assert(w.document.querySelector('#app > .card').hidden, 'o formulario do perfil continua na tela da regra');
  assert(w.document.getElementById('area-contas').hidden, 'a faixa de contas continua acima da tela da regra');
  let degraus = 0;
  while (w.document.querySelector('.btn-voltar') && degraus < 5) { voltar(w); degraus++; }   // Opção 1 -> Regra 1 -> lista
  assert.equal(degraus, 2, 'da folha ate a lista sao 2 degraus, foram ' + degraus);
  assert(!w.document.querySelector('#app > .card').hidden, 'voltou e o perfil nao reapareceu');
  assert(!w.document.getElementById('area-contas').hidden, 'voltou e a faixa de contas nao reapareceu');
  assert.equal(w.document.querySelectorAll('.rule-row').length, 1, 'a lista nao voltou: ' + w.document.querySelectorAll('.rule-row').length);
  w.document.close();
  console.log('OK    o card de dentro pode ser folha: uma tarefa chega, a escada para, o perfil sai da tela');
}

// 15) o cardapio do restaurante (11/12, 13:04): submenu dentro de submenu dentro de submenu.
//     'opcao 3 -> 1 feijao com arroz / 2 feijao com vinagrete' e 'dentro dessa opcao outra submenu'.
//     A tela precisa aguentar a árvore toda e o perfil tem de salvar.
{
  const { w, documento } = montar('MENU DO RESTAURANTE');
  const cardDeDentro = (num, desc) => { novoCard(w); digitar(w, 'Receber', num); digitar(w, 'Descrição', desc); voltar(w); };
  const entrarNo = (i) => {
    const rows = [...w.document.querySelectorAll('.submenu-panel > .rule-row')];
    assert(rows.length > i, 'esta tela nao tem o card de dentro numero ' + (i + 1));
    rows[i].click();
  };
  cardDeDentro('1', 'escolher o prato principal');
  cardDeDentro('2', 'macarrão'); cardDeDentro('3', 'feijão');
  // terceiro nivel: dentro do 'feijao'
  entrarNo(2);
  assert(/›\s*3$/.test(subtituloTela(w)), 'a trilha nao mostra que caiu na opcao 3: ' + subtituloTela(w));
  cardDeDentro('1', 'feijão com arroz');
  cardDeDentro('2', 'feijão com vinagrete');
  // quarto nivel: dentro do 'feijao com arroz' (o primeiro card de dentro)
  entrarNo(0);
  cardDeDentro('1', 'com pimenta');
  w.salvar();
  assert.equal([...w.document.querySelectorAll('.erro-campo')].length, 0,
    'a árvore do cardápio não salvou: ' + JSON.stringify([...w.document.querySelectorAll('.erro-campo')].map((x) => x.textContent.trim())));
  const f = documento().fluxos[0];
  const idx = (id) => f.etapas.findIndex((e) => e.id === id);
  const raiz = f.etapas[idx(f.inicio)];
  assert.deepEqual(raiz.opcoes.map((o) => o.resposta), ['1', '2', '3'], 'o menu do card 1 nao ficou 1/2/3');
  const feijao = f.etapas[idx(raiz.opcoes[2].destino)];
  assert.deepEqual(feijao.opcoes.map((o) => [o.resposta, o.descricao]),
    [['1', 'feijão com arroz'], ['2', 'feijão com vinagrete']], 'o submenu do feijao nao aninhou: ' + JSON.stringify(feijao.opcoes));
  const arroz = f.etapas[idx(feijao.opcoes[0].destino)];
  assert.deepEqual(arroz.opcoes.map((o) => [o.resposta, o.descricao]), [['1', 'com pimenta']],
    'o terceiro nivel de submenu nao aninhou: ' + JSON.stringify(arroz.opcoes));
  assert.equal(f.etapas.length, 7, 'etapas do cardapio: ' + f.etapas.length + ' ' + JSON.stringify(f.etapas.map((e) => e.opcoes.length)));
  w.document.close();
  console.log('OK    cardapio com submenu dentro de submenu dentro de submenu: a tela monta e o perfil salva');
}

// 16) card sem tarefa nao trava nada: nenhum badge na lista, nome no aviso depois de salvar
//     (11/12, 13:04 -- montar o cardapio cria quatro cards mudos de uma vez).
{
  const { w, documento } = montar('MENU DO RESTAURANTE');
  novoCard(w);
  digitar(w, 'Receber', '1'); digitar(w, 'Descrição', 'escolher o prato principal');   // a opcao do pai esta preenchida
  w.eval("document.querySelector('.btn-voltar').click()");     // sobe um degrau para ver a lista
  // 12/12 (prints 16:48 e 16:49): o badge "sem resposta" saida em card que RESPONDE -- ele manda
  // a lista das opcoes como menu, e a propria linha do card ja diz "sem tarefa". Errado e
  // duplicado: cai inteiro.
  assert.equal(w.document.querySelectorAll('.rule-aviso').length, 0,
               'voltou o badge de card mudo na lista: ' + JSON.stringify(
                 [...w.document.querySelectorAll('.rule-aviso')].map((x) => x.textContent.trim())));
  w.salvar();
  assert.equal([...w.document.querySelectorAll('.erro-campo')].length, 0, 'card mudo fechou a gravacao');
  assert(documento(), 'nada foi salvo com um card ainda sem resposta');
  w.eval("salvo(true)");
  const aviso = w.document.getElementById('status').textContent.trim();
  assert(aviso.startsWith('Perfil salvo. Ainda sem tarefa:'), 'o status nao chamou os cards sem tarefa: ' + aviso);
  assert(!/sem resposta/.test(aviso), 'o aviso ainda usa a palavra que saiu da interface: ' + aviso);
  assert(/Opção 1/.test(aviso), 'o aviso nao nomeou o card mudo pelo escopo: ' + aviso);
  assert(!/MENU DO RESTAURANTE/.test(aviso), 'card que ja tem submenu foi chamado de mudo: ' + aviso);
  w.document.close();
  console.log('OK    card sem tarefa salva, sem badge, e e nomeado no aviso');
}
// 17) respondendo tudo, o badge sai da linha e o aviso nao aparece
{
  const { w } = montar('MENU DO RESTAURANTE');
  novoCard(w);
  w.eval("const b=atual.etapas[atual.etapas.length-1];seletorTarefa=b;adicionarTarefa('TEXTO');b.acoes[0].conteudo='Prato do dia';render()");
  w.eval("document.querySelector('.btn-voltar').click()");
  w.eval("const a=atual.etapas.find((e)=>e.id===atual.inicio);if(!a.acoes.length){seletorTarefa=a;adicionarTarefa('TEXTO');a.acoes[0].conteudo='Digite 1 para o menu';render()}");
  assert.equal(w.document.querySelectorAll('.rule-aviso').length, 0, 'sobrou badge na tela de quem ja responde');
  w.salvar();
  w.eval("salvo(true)");
  assert.equal(w.document.getElementById('status').textContent.trim(), '', 'o aviso apareceu sem card mudo: ' + w.document.getElementById('status').textContent.trim());
  w.document.close();
  console.log('OK    sem card mudo: nenhum badge na lista e nenhum aviso depois de salvar');
}
// 18) o voltar do APARELHO sobe um degrau da rota por vez -- ele nao pode fechar o editor
// (relato de 11/12, 13:16: "entro no submenu, clico no botao voltar e ele volta direto para
// o inicio"). Antes o voltarEditor() so' conhecia o editor inteiro.
{
  const { w } = montar();
  w.eval('fecharCatalogo()');          // o perfil novo abre com o catalog de gatilhos na frente
  entrarNaRegra(w); novoCard(w); criarNaTela(w);
  const rows = w.document.querySelectorAll('.submenu-panel > .rule-row');
  rows[rows.length - 1].click();
  assert(w.document.querySelector('.regra-topo'), 'o terceiro nivel nao abriu a tela da regra');
  assert.equal(w.eval('rotaRegras.length'), 3, 'degraus na rota: ' + w.eval('rotaRegras.length'));
  for (const esperado of [2, 1, 0]) {
    assert.equal(w.eval('voltarEditor()'), true, 'o voltar do aparelho devolveu false no meio da rota');
    assert.equal(w.eval('rotaRegras.length'), esperado, 'o voltar do aparelho nao subiu exatamente um degrau');
  }
  assert(!w.document.querySelector('.regra-topo'), 'a rota toda para cima deveria devolver a lista de regras');
  assert(w.eval('atual ? true : false'), 'chegar na lista nao pode fechar o editor');
  w.document.close();
  console.log('OK    o voltar do aparelho sobe um degrau por vez (3 -> 2 -> 1 -> lista)');
}

// 19) o numero do card de dentro conta no PAI (print de 12/12, 14:17: "adiciono a regra 5 e depois
//     na regra 15, regra 20"). Com cinco regras na lista, os filhos da quinta tem de nascer
//     'Opção 1' e 'Opção 2' -- e o neto 'Submenu 1', nunca a continuação da lista plana de etapas.
{
  const { w } = montar();
  // do jeito de agora: a porta, a ultima linha da tela, e VOLTAR PARA AS REGRAS a cada nova
  botao(w).click();
  for (let i = 0; i < 4; i++) {
    w.document.querySelector('.tela-menu .criar-regras').click();
    w.document.querySelector('.tm-voltar').click();
  }
  w.document.querySelector('.tm-close').click();
  assert.equal(linhas(w).length, 5, 'raizes criadas pelo + flutuante: ' + linhas(w).length);
  assert.deepEqual(linhas(w).map((x) => x.nome), ['Regra 1', 'Regra 2', 'Regra 3', 'Regra 4', 'Regra 5'],
    'as raizes perderam a numeração da lista: ' + JSON.stringify(linhas(w).map((x) => x.nome)));
  entrarNaRegra(w, 4);
  assert.equal(tituloTela(w), 'Regra 5', 'toquei na linha 5 e abriu: ' + tituloTela(w));
  criarNaTela(w); criarNaTela(w);
  assert.deepEqual(linhas(w).map((x) => x.nome), ['Opção 1', 'Opção 2'],
    'o card de dentro continuou a contagem global: ' + JSON.stringify(linhas(w).map((x) => x.nome)));
  w.document.querySelector('.submenu-panel > .rule-row').click();
  assert.equal(tituloTela(w), 'Opção 1', 'a linha curta nao abriu o card certo: ' + tituloTela(w));
  criarNaTela(w);
  assert.deepEqual(linhas(w).map((x) => x.nome), ['Submenu 1'],
    'o neto nao entrou no escopo de submenu: ' + JSON.stringify(linhas(w).map((x) => x.nome)));
  w.document.close();
  console.log('OK    cada nivel conta dentro do pai: Regra 5 > Opção 1 > Submenu 1');
}

// 20) as duas notas da pesquisa (12/12): mais de 7 opcoes na tela e o fundo da escada. Sao notas,
//     nao cadeados -- com 8 opcoes e com o terceiro nivel o perfil continua salvando (11/12, 13:04).
{
  const { w, documento } = montar('CARDÁPIO');
  for (let i = 0; i < 7; i++) criarNaTela(w);
  assert.equal(w.document.querySelectorAll('.guia-aviso').length, 0, 'a tela voltou a dar palpite com 7 opcoes');
  criarNaTela(w);
  // cada opcao recebe um numero do proprio cliente: sem isso a conferencia barra as oito
  // respostas vazias repetidas, que e' outra regra (e ja' tem guarda propria no caso 16).
  w.eval("atual.etapas[0].opcoes.forEach((o,i)=>{o.resposta=String(i+1)});render()");
  // 12/12 (print 16:44): "esses tipo de informacao aqui tambem nao sao necessarias". A nota de
  // 7 sumiu; o que tem de continuar la e' o + no fim da lista e o salvar livre (11/12, 13:04).
  assert.equal(w.document.querySelectorAll('.guia-aviso').length, 0, 'a oitava opcao voltou a ganhar nota amarela');
  assert(!w.document.body.textContent.includes('Mais de 7'), 'a nota dos 7 continuou escrita na pagina');
  assert.equal(w.document.querySelectorAll('.submenu-panel > [data-add-regra]').length, 1,
    'o + sumiu depois da nota');
  w.salvar();
  assert.equal([...w.document.querySelectorAll('.erro-campo')].length, 0, 'a nota de 7 bloqueou a gravacao');
  assert(documento(), 'a nota de 7 impediu o salvar');
  w.document.close();

  // a outra nota mora no fundo da escada: o card de terceiro nivel avisa que o filho dele sera o 4o
  const { w: u } = montar('PRATO');
  novoCard(u); novoCard(u);
  const nivelUltimo = () => u.eval('(function(){const e=atual.etapas[atual.etapas.length-1];return nivelInterno(atual,e)})()');
  assert.equal(nivelUltimo(), 3, 'a escada de tres lancos nao deu nivel 3: ' + nivelUltimo());
  assert.equal(u.document.querySelectorAll('.guia-aviso').length, 0, 'o terceiro nivel voltou a dar a nota do quarto');
  assert(!u.document.body.textContent.includes('3º nível'), 'a nota do nivel continuou escrita na pagina');
  assert.equal(u.document.querySelector('.regra-titulo strong').textContent.trim(), 'Submenu 1',
    'o terceiro lanco nao herdou o rotulo de submenu: ' + u.document.querySelector('.regra-titulo strong').textContent.trim());
  assert.equal(u.document.querySelectorAll('.submenu-panel > [data-add-regra]').length, 1,
    'a nota de nivel tirou o + de continuar');
  // o item que nao abre card (so executa tarefas) tambem se chama pelo escopo do card em que esta'
  u.eval("const c=atual.etapas[atual.etapas.length-1];c.opcoes.push({resposta:'R',descricao:'',destino:atual.inicio,tipoCaminho:'BLOCO'});render()");
  const item = u.document.querySelector('.submenu-card .sc-title');
  assert(item, 'o item sem card de dentro nao saiu na tela: ' + u.document.querySelectorAll('.submenu-card').length);
  assert.equal(item.textContent.trim(), 'Submenu 1 — R', 'o item do fundo nao herd o escopo: ' + item.textContent.trim());
  u.salvar();
  assert.equal([...u.document.querySelectorAll('.erro-campo')].length, 0, 'a nota de nivel bloqueou a gravacao');
  u.document.close();
  console.log('OK    as notas amarelas sairam de cena: numeracao, + e salvar seguem livres');
}

// 21) TELA DO MENU (print de 12/12, 16:44): "quando for acionado o sub menu tem um botao para
//     abrir tudo em uma tela separada, uma tela que ocupe todo o espaco da tela, ate porque fica
//     mais profissional". Entao o botao mora no cabecalho da secao e MOVE o painel do submenu --
//     nao clona: copia viva seria um formulario morto.
{
  const { w } = montar('MENU DO RESTAURANTE');
  criarNaTela(w);
  if (w.document.querySelector('.regra-topo')) voltar(w);   // a porta esta' no perfil, nao na ficha
  const abrir = botao(w);
  assert(abrir, 'sumiu a porta unica das regras do perfil');
  assert.equal(abrir.getAttribute('aria-label'), 'Abrir as regras em uma tela separada', 'sem legenda de acessibilidade');
  assert(!w.document.querySelector('.tela-menu'), 'a tela do menu abriu sozinha, sem ninguem pedir');
  abrir.click();
  assert(w.document.querySelector('.tela-menu .rules-corpo'), 'a tela abriu sem a lista de regras');
  assert(!w.document.querySelector('.tela-menu .submenu-panel'), 'a tela abriu dentro de um card sem ninguem pedir');
  w.document.querySelector('.tela-menu .rules-corpo .rule-row').click();
  const tela = w.document.querySelector('.tela-menu');
  assert(tela, 'tocar na regra nao mostrou as opcoes de dentro');
  assert.equal(tela.parentElement, w.document.body, 'a tela do menu ainda esta dentro do conteudo do editor');
  assert(w.document.querySelector('.tm-corpo .submenu-panel'), 'o painel do submenu nao foi para a tela');
  assert.equal(w.document.querySelectorAll('.submenu-panel').length, 1, 'o submenu foi duplicado: ha dois paineis na pagina');
  assert.equal(w.document.getElementById('app').getAttribute('aria-hidden'), 'true', 'o editor atras de uma modal continua alcancavel');
  assert(tela.querySelector('.tm-tit').textContent.includes('Regra 1 · MENU DO RESTAURANTE'),
         'a tela nao diz de qual card e o menu: ' + tela.querySelector('.tm-tit').textContent.trim());
  assert(/Nível 1/.test(tela.querySelector('.tm-sub').textContent), 'a tela nao diz o nivel: ' + tela.querySelector('.tm-sub').textContent.trim());
  assert(tela.querySelector('.tm-sub').textContent.includes('MENU DO RESTAURANTE'),
         'a tela nao repetiu o nome do card no caminho: ' + tela.querySelector('.tm-sub').textContent.trim());
  // o caminho com › aparece quando o card nao e' raiz: aqui ele e' o proprio Regra 1
  assert(!tela.querySelector('.tm-sub').textContent.includes('Nível 2'), 'a raiz disse o nivel errado: ' + tela.querySelector('.tm-sub').textContent.trim());
  assert([...tela.querySelectorAll('button')].some((x) => x.textContent.trim() === 'FECHAR'), 'a tela do menu nao tem FECHAR');
  w.document.close();
  console.log('OK    a porta do perfil: a tela abre, move o painel de verdade e diz quem e o card');
}

// 22) dentro da tela do menu tudo funciona: o + acrescenta, a linha nova e' do perfil (nada de
//     copia morta) e o FECHAR devolve o painel para o lugar de origem.
{
  const { w, documento } = montar('MENU DO RESTAURANTE');
  const maisNaTela = () => w.document.querySelector('.tm-corpo [data-add-regra]');
  assert(!maisNaTela(), 'a tela do menu abriu sozinha, sem ninguem pedir');
  irParaTela(w);
  assert(w.document.querySelector('.tela-menu'), 'a tela nao abriu');
  assert(maisNaTela(), 'o + das opcoes nao veio junto para a tela do menu');
  // 1.1.94 (print de 13/12, 20:14): nao existe mais botao de abrir -- a propria tela das
  // regras mostra as caixas do card, e o + cria e ja' entra no card novo.
  assert(!w.document.querySelector('.tm-open'), 'sobrou o botao de abrir a tela do card');
  assert(w.document.querySelectorAll('.tela-menu input,.tela-menu textarea').length >= 2,
         'a tela das regras nao mostrou as caixas do card: ' + w.document.querySelectorAll('.tela-menu input,.tela-menu textarea').length);
  assert([...w.document.querySelectorAll('.tela-menu label')].some((x) => x.textContent.trim() === 'Nome do card'),
         'sumiu o campo Nome do card da tela das regras');
  const pai = w.eval('focoMenu');
  maisNaTela().click();
  assert(w.document.querySelector('.tela-menu'), 'adicionei uma opcao e a tela do menu fechou');
  assert.notEqual(w.eval('focoMenu'), pai, 'o + nao entrou no card que acabou de criar');
  assert.equal(w.document.querySelector('.tela-menu .tm-tit').textContent.trim(), 'Opção 1',
               'a tela nao mostra o card novo: ' + w.document.querySelector('.tela-menu .tm-tit').textContent.trim());
  w.document.querySelector('.tm-voltar').click();
  assert.equal(w.eval('focoMenu'), pai, 'o voltar nao devolveu ao card de cima');
  assert.equal(w.document.querySelectorAll('.tm-corpo .rule-row').length, 1,
               'a opcao nova nao apareceu na tela: ' + w.document.querySelectorAll('.tm-corpo .rule-row').length);
  assert.equal(w.eval("atual.etapas.find((e)=>e.id===focoMenu).opcoes.length"), 1,
               'a tela do menu nao e o painel do perfil');
  // a resposta digitada: sem ela a conferencia de respostas repetidas barra o salvar (caso 20)
  w.eval("const c=atual.etapas.find((e)=>e.id===focoMenu);c.opcoes[0].resposta='1';render()");
  assert(w.document.querySelector('.tela-menu'), 'escrever na opcao fechou a tela do menu');
  const fechar = [...w.document.querySelectorAll('.tela-menu button')].find((x) => x.textContent.trim() === 'FECHAR');
  fechar.click();
  assert(!w.document.querySelector('.tela-menu'), 'o FECHAR nao fechou a tela do menu');
  assert(!w.document.getElementById('app').hasAttribute('aria-hidden'), 'o editor ficou escondido depois de fechar');
  // o FECHAR e' a saida para o perfil: ele fecha a camada e limpa a rota criada la dentro --
  // o painel nao pode ficar solto atras de uma tela que ja' era
  assert(!w.document.querySelector('.submenu-panel'), 'fechar a tela deixou o painel solto na pagina');
  assert(!!w.document.querySelector('.rules-gate'), 'o FECHAR nao devolveu o perfil com a sua porta');
  assert.equal(w.eval('focoMenu'), null, 'fechar a tela esqueceu de limpar o card focado');
  w.salvar();
  assert.equal([...w.document.querySelectorAll('.erro-campo')].length, 0, 'o que foi feito na tela do menu nao salvou');
  const raiz = documento().fluxos[0].etapas.find((e) => e.nome === 'MENU DO RESTAURANTE');
  assert.equal(raiz.opcoes.length, 1, 'o que foi feito na tela do menu nao foi salvo: ' + JSON.stringify(documento().fluxos[0].etapas.map((e) => e.opcoes.length)));
  w.document.close();
  console.log('OK    a tela das regras abre o card com as caixas: + cria e entra, FECHAR devolve o lugar');
}

// 23) voltar nunca joga para o comeco (regra de 11/12, 13:16): com a tela aberta, o primeiro
//     toque e' subir UM degrau da arvore; a camada so' fecha quando nao ha mais degrau dela.
{
  const { w } = montar();
  w.eval('fecharCatalogo()');
  entrarNaRegra(w); criarNaTela(w);
  const rota = () => w.eval('rotaRegras.length');
  const antes = rota();
  irParaTela(w);
  assert(w.document.querySelector('.tela-menu'), 'a tela do menu nao abriu');
  assert.equal(w.eval('rotaRegras.length'), antes, 'abrir a tela mexeu na rota de cards');
  assert(w.document.querySelector('.tela-menu .submenu-panel'), 'a tela nao mostrou as opcoes do card');
  assert.equal(w.eval('voltarEditor()'), true, 'o voltar devolveu false com a tela do menu aberta');
  assert(w.document.querySelector('.tela-menu'), 'o primeiro voltar fechou a camada inteira, tinha de subir um degrau');
  assert(w.document.querySelector('.tela-menu .rules-corpo'), 'o voltar nao devolveu a lista de regras');
  assert(!w.document.querySelector('.tela-menu .submenu-panel'), 'o voltar subiu mas deixou o painel na tela');
  assert.equal(rota(), 0, 'o primeiro voltar pulou degraus da rota: ' + rota());
  assert.equal(w.eval('voltarEditor()'), true, 'o segundo voltar devolveu false');
  assert(!w.document.querySelector('.tela-menu'), 'o segundo voltar nao fechou a tela do menu');
  assert(!w.document.getElementById('app').hasAttribute('aria-hidden'), 'o editor continuou escondido depois de fechar');
  assert(!!w.document.querySelector('.rules-gate'), 'fechar a tela nao devolveu o perfil');
  w.document.close();
  console.log('OK    voltar: um degrau por vez dentro da tela, a camada fecha no fim -- nunca ao comeco');
}

// 24) a tela do menu pertence a UM card: descer para outro card derruba a tela aberta, e um id que
//     nao existe mais (card removido) nao pode abrir nada. Sem essa guarda o painel do card novo
//     era sequestrado pela tela do pai.
{
  const { w } = montar('MENU DO RESTAURANTE');
  criarNaTela(w);
  irParaTela(w);
  assert(w.document.querySelector('.tela-menu'), 'a tela do menu nao abriu');
  const rotaAntes = w.eval('rotaRegras.length');
  const filho = w.document.querySelector('.tela-menu .submenu-panel > .rule-row');
  assert(filho, 'dentro da tela nao ha linha de opcao: ' + w.document.querySelectorAll('.tela-menu .submenu-panel > .rule-row').length);
  const alvo = filho.dataset.regra;
  filho.click();
  assert.equal(w.eval('rotaRegras.length'), rotaAntes + 1, 'tocar na linha de dentro nao desceu um degrau');
  assert(w.document.querySelector('.tela-menu'), 'descer de card derrubou a tela onde o usuario estava');
  assert.equal(w.document.querySelector('.tela-menu .tm-regra').dataset.telaRegra, alvo, 'a tela nao acompanhou o card novo');
  // 12/12: o painel que a camada mostra tem de ser o do card focado -- e para isso que o marcador
  // data-painel-de existe; sem ele nao ha como conferir isso pela arvore.
  assert.equal(w.document.querySelector('.tela-menu .submenu-panel').dataset.painelDe, w.eval('focoMenu'),
    'a camada mostra o painel de outro card');
  assert.equal(w.document.querySelectorAll('.submenu-panel').length, 1, 'o painel do filho foi copiado');
  assert(!w.document.querySelector('#app .submenu-panel'), 'sobrou painel do pai dentro do editor');
  assert.equal(w.document.getElementById('app').getAttribute('aria-hidden'), 'true', 'a tela deixou de ser modal ao descer');
  const pai = w.eval('rotaRegras[0]');
  w.eval('focoMenu=' + JSON.stringify(pai) + ';render()');
  assert(!w.document.querySelector('.tela-menu'), 'a tela levou o painel de um card que nao e o focado');
  assert.equal(w.eval('telaMenu'), false, 'a tela do card errado continuou aberta');
  irParaTela(w);
  assert(w.document.querySelector('.tela-menu'), 'reabrir a tela nao devolveu nada');
  w.eval("focoMenu='sumiu';render()");
  assert(!w.document.querySelector('.tela-menu'), 'um id de card inexistente abriu a tela do menu');
  assert.equal(w.eval('focoMenu'), null, 'o id sumido nao foi limpo');
  assert.equal(w.eval('telaMenu'), false, 'um id que nao existe deixou a camada aberta');
  w.document.close();
  console.log('OK    descer dentro da tela acompanha o card novo; id sumido nao abre nada');
}


// ---- a porta da tela cheia e a caixa da propria pagina (prints de 11/12, 18:04 e 18:05) ------
const rota = (w) => w.eval('rotaRegras.length');
// 1.1.93: nao existe mais porta dentro do card -- a porta unica e' o botao do perfil
const porta = (w, n = 0) => w.document.querySelector('.rules-gate');
const radio = (w, texto) => {
  const l = [...w.document.querySelectorAll('label')].find((x) => x.textContent.includes(texto));
  assert(l, 'sumiu o radio: ' + texto);
  const c = l.querySelector('input[type=checkbox]');
  assert(c, 'o radio nao e uma caixa de marcar: ' + texto);
  return c;
};
const caixa = (w) => w.document.querySelector('.remove-overlay');
const botoesDaCaixa = (w) => [...w.document.querySelectorAll('.remove-overlay .exit-actions button')];

// 25) o botao de tela cheia mora no card da LISTA: um toque entra no card e ja' abre a janela toda
{
  const { w } = montar();
  const antes = rota(w);
  const alvo = w.document.querySelectorAll('.rule-row')[0].dataset.regra;
  const abrir = porta(w);
  assert(abrir, 'sumiu a porta das regras');
  assert.equal(abrir.dataset.portaRegras, '1', 'a porta nao se marca: o apk nao a reconhece');
  assert.equal(w.document.querySelectorAll('.rules-gate').length, 1, 'a porta nao e una so: ' + w.document.querySelectorAll('.rules-gate').length);
  assert.equal(w.document.querySelectorAll('.regra-tela').length, 0, 'sobrou porta dentro dos cards');
  assert(!caixa(w), 'a porta nao deveria abrir caixa nenhuma');
  abrir.click();
  assert(w.document.querySelector('.tela-menu'), 'a porta nao abriu a tela das regras');
  assert.equal(rota(w), antes, 'abrir a tela das regras nao pode mexer na rota');
  assert(w.document.querySelector('.tela-menu .rules-corpo'), 'a lista de regras nao veio para a tela');
  assert(w.document.querySelector('.tela-menu .criar-regras'), 'dentro da tela falta o + ADICIONAR REGRAS');
  assert(!w.document.querySelector('.tela-menu .submenu-panel'), 'a tela abriu dentro de um card sem ninguem pedir');
  w.document.querySelector('.tela-menu .rules-corpo .rule-row').click();
  assert.equal(rota(w), antes + 1, 'tocar na regra nao entrou nela');
  assert(w.document.querySelector('.tela-menu .submenu-panel'), 'a tela nao mostrou as opcoes da regra');
  assert(!w.document.querySelector('.tela-menu .rules-corpo'), 'tocar na regra deixou a lista na tela');
  assert.equal(w.document.querySelectorAll('.submenu-panel').length, 1, 'o painel foi copiado em vez de mudado de lugar');
  assert(!w.document.querySelector('#app .submenu-panel'), 'sobrou painel atras da tela');
  assert.equal(w.document.querySelectorAll('.tm-open').length, 0, 'sobrou o botao de abrir a tela do card');
  assert(w.document.querySelectorAll('.tela-menu input,.tela-menu textarea').length >= 2,
         'tocar na regra nao abriu as caixas do card na tela');
  assert(w.document.querySelector('.tela-menu .tm-voltar'), 'a tela do card nao tem voltar');
  assert.equal(w.document.querySelector('.tela-menu .tm-voltar').textContent.trim(), 'VOLTAR PARA AS REGRAS',
               'do primeiro degrau o voltar nao diz que vai para as regras: ' + w.document.querySelector('.tela-menu .tm-voltar').textContent.trim());
  w.document.close();
  console.log('OK    uma porta so, no perfil: lista, criar e opcoes vivem dentro da tela');
}

// 26) quantas regras houver, porta continua sendo uma: quem decide o card e' a linha tocada
{
  const { w } = montar();
  assert.equal([...w.document.querySelectorAll('.rules-head button')].length, 1, 'sobrou botao de tela no cabecalho Regras');
  const { w: v } = montar();
  botao(v).click();   // a porta sem tocar em regra nenhuma: quero a LISTA na tela
  for (let i = 0; i < 2; i++) {
    v.document.querySelector('.tela-menu .criar-regras').click();
    v.document.querySelector('.tm-voltar').click();
  }
  assert.equal(v.document.querySelectorAll('.tela-menu .rules-corpo .rule-row').length, 3, 'a tela nao criou as regras novas: ' + v.document.querySelectorAll('.tela-menu .rules-corpo .rule-row').length);
  assert.equal(v.document.querySelectorAll('.rules-gate').length, 1, 'com tres regras apareceram duas portas');
  const terceiro = v.document.querySelectorAll('.tela-menu .rules-corpo .rule-row')[2].dataset.regra;
  v.document.querySelectorAll('.tela-menu .rules-corpo .rule-row')[2].click();
  assert.equal(v.document.querySelector('.tela-menu .tm-regra').dataset.telaRegra, terceiro, 'a terceira regra abriu a primeira');
  w.document.close(); v.document.close();
  console.log('OK    com tres regras na tela continua havendo uma unica porta');
}

// 27) Incluir mensagens enviadas por mim: a caixa aparece NA PAGINA e so' marca depois do CONTINUAR
{
  const { w } = montar();
  const cp = radio(w, 'Incluir mensagens enviadas por mim');
  assert(!cp.checked, 'o radio comeca marcado');
  assert(!w.eval('atual.incluirProprias'), 'o modelo comeca marcando');
  cp.click();
  assert(caixa(w), 'tocar no radio nao abriu nenhuma caixa de confirmacao');
  assert.equal(w.document.querySelector('.remove-overlay h2').textContent.trim(), 'Confirmação', 'titulo: ' + w.document.querySelector('.remove-overlay h2').textContent);
  assert(w.document.querySelector('.remove-overlay p').textContent.includes('Mensagens enviadas por você'), 'a caixa nao explica o que faz');
  assert.deepEqual(botoesDaCaixa(w).map((b) => b.textContent.trim()), ['CANCELAR', 'CONTINUAR'], 'botoes: ' + botoesDaCaixa(w).map((b) => b.textContent.trim()).join(' / '));
  assert(!w.eval('atual.incluirProprias'), 'marcou sem confirmar');
  botoesDaCaixa(w)[0].click();
  assert(!caixa(w), 'CANCELAR nao fechou a caixa');
  assert(!cp.checked, 'CANCELAR deixou o radio marcado');
  assert(!w.eval('atual.incluirProprias'), 'CANCELAR mexeu no modelo');
  cp.click();
  assert(caixa(w), 'na segunda tocada a caixa nao abriu');
  botoesDaCaixa(w)[1].click();
  assert(!caixa(w), 'CONTINUAR deixou a caixa na tela');
  assert.equal(w.eval('atual.incluirProprias'), true, 'CONTINUAR nao marcou');
  assert(cp.checked, 'o radio nao ficou marcado');
  cp.click();
  assert(!caixa(w), 'desmarcar pede confirmacao indevida');
  assert.equal(w.eval('atual.incluirProprias'), false, 'desmarcar nao voltou atras');
  w.document.close();
  console.log('OK    a confirmacao das mensagens proprias e da pagina: so o CONTINUAR marca');
}

// 28) desligar o menu com cards dentro: confirma na pagina e limpa de verdade
{
  const { w } = montar('MENU A');
  criarNaTela(w);
  voltar(w);
  assert(w.eval('atual.etapas.length') > 1, 'o card de dentro nao entrou no modelo');
  const cat = radio(w, 'Usar menu de atendimento');
  assert(cat.checked, 'o menu comeca desligado');
  cat.click();
  assert(caixa(w), 'desligar o menu com cards dentro nao pediu confirmacao');
  assert(w.document.querySelector('.remove-overlay p').textContent.includes('Desativar atendimento'), 'a caixa nao explica: ' + w.document.querySelector('.remove-overlay p').textContent);
  botoesDaCaixa(w)[0].click();
  assert(w.eval('atual.atendimento'), 'CANCELAR desligou o menu');
  assert(w.eval('atual.etapas.length') > 1, 'CANCELAR jogou os cards fora');
  assert(cat.checked, 'CANCELAR deixou o radio desmarcado');
  cat.click();
  assert(caixa(w), 'a segunda tocada nao abriu a caixa');
  botoesDaCaixa(w)[1].click();
  assert.equal(w.eval('atual.atendimento'), false, 'CONTINUAR nao desligou o menu');
  assert.equal(w.eval('atual.etapas.length'), 1, 'sobrou card de dentro');
  assert.equal(w.eval('atual.etapas[0].opcoes.length'), 0, 'sobrou opcao');
  w.document.close();
  console.log('OK    desligar o atendimento confirma na pagina');
}

// 29) o voltar do aparelho fecha a caixa antes de fechar qualquer tela
{
  const { w } = montar();
  const cp = radio(w, 'Incluir mensagens enviadas por mim');
  cp.click();
  assert(caixa(w), 'a caixa nao abriu');
  assert.equal(w.eval('voltarEditor()'), true, 'o voltar nao assumiu a caixa');
  assert(!caixa(w), 'o voltar deixou a caixa na tela');
  assert(!w.eval('atual.incluirProprias'), 'o voltar confirmou no lugar do usuario');
  // tocar fora da moldura tambem cancela
  cp.click();
  assert(caixa(w), 'a caixa nao abriu de novo');
  caixa(w).dispatchEvent(new w.MouseEvent('click', { bubbles: true }));
  assert(!caixa(w), 'tocar fora nao fechou a caixa');
  assert(!w.eval('atual.incluirProprias'), 'tocar fora confirmou');
  w.document.close();
  console.log('OK    voltar e tocar fora fecham a caixa sem confirmar');
}

// 30) a letra da caixa vem do rem da pagina: nenhuma regra de dialogo fixa px
{
  const { w } = montar();
  const css = [...w.document.querySelectorAll('style')].map((s) => s.textContent).join('\n');
  for (const classe of ['.remove-overlay', '.exit-dialog', '.exit-actions button', '.option']) {
    const blocos = css.split('}').filter((b) => b.trim().startsWith(classe + '{'));
    assert(blocos.length, 'sumiu a regra de CSS de ' + classe);
    assert(!/font-size:\s*[0-9.]+px/.test(blocos.join('')), classe + ' fixa a letra em px');
  }
  assert(/font-size:clamp\(/.test(css), 'a pagina nao ajusta o rem pela largura');
  const fonte = fs.readFileSync(HTML, 'utf8');
  assert(!/cp\.onchange=[^]*?window\.confirm/.test(fonte.split('const proprias=')[1].slice(0, 900)), 'o radio das mensagens proprias ainda pede confirmacao ao Android');
  assert(!/window\.confirm/.test(fonte.split('const atendimento=')[1].slice(0, 900)), 'o radio do atendimento ainda pede confirmacao ao Android');
  assert(!/window\.confirm/.test(fonte.split('function excluir(f)')[1].slice(0, 700)), 'excluir ainda pede confirmacao ao Android');
  w.document.close();
  console.log('OK    a caixa usa o rem da pagina, sem px');
}
console.log('\nTELAS DE REGRA DO MENU DE ATENDIMENTO — TODOS OS CASOS PASSARAM');
