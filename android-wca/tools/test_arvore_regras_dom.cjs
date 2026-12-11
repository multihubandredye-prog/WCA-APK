/*
 * A arvore do menu de atendimento no jeito do AutoResponder (print de 10/12, 21:55).
 *
 * O pedido: "quero que a logica de adicionar os menus seja igual a do AutoResponder ... e feito
 * em cards, nao com icone demais, um abaixo do outro". Antes disso o submenu era desenhado DENTRO
 * da linha da opcao (.branch-wrap com trilho e recuo de 3,6rem por nivel) e cada card vinha com
 * uma regra ja' criada dentro -- "card em cima de card". Agora: um + por card, cada item e um card
 * de submenu, e o card de dentro e IRMAO do item (logo abaixo), nao filho dele.
 *
 * As guardas velhas de .branch-wrap foram embora junto com o .branch-wrap: o que importa agora e
 * a arvore de dados (destino -> card filho) continuar intacta e o desenho ficar em uma pilha.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html', 'utf8');

function abrir() {
  let sent;
  const d = new JSDOM(html, {
    runScripts: 'dangerously',
    beforeParse(w) { w.FluxosBridge = { carregar() {}, salvar(s) { sent = JSON.parse(s) } }; w.confirm = () => true; w.scrollTo = () => {} }
  });
  const w = d.window;
  w.iniciar();
  w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos[0].texto='pp';atual.atendimento=true;blocosAbertos.add(atual.etapas[0]);render()");
  return { w, salvo: () => sent };
}
// 11/12: cada card tem o + no FIM da propria lista, entao a ordem da pagina e' do mais fundo
// para o mais raso. Os testes escolhem o + pelo painel, nunca pelo indice global.
const painelDo = (x) => x.querySelector(':scope > .stage-content > .submenu-panel');
const mais = (w, n) => n === 0 ? addRaiz(w)
  : [...painelRaiz(w).querySelectorAll(':scope > section.branch-node')][n - 1] &&
    painelDo([...painelRaiz(w).querySelectorAll(':scope > section.branch-node')][n - 1]).querySelector(':scope > [data-add-regra]');
const itens = (x) => x.querySelectorAll(':scope > section.branch-node').length;
const painelRaiz = (w) => w.document.querySelector('section.card .submenu-panel');
const addRaiz = (w) => painelRaiz(w).querySelector(':scope > [data-add-regra]');

// 1) o + cria UM item de submenu e o card dele, comecando vazio (nada de regra pronta dentro)
{
  const { w } = abrir();
  assert(mais(w, 0), 'o card nao tem botao de adicionar submenu');
  mais(w, 0).click();
  assert.equal(w.eval('atual.etapas.length'), 2, 'o item nao criou o card de dentro');
  assert.equal(w.eval('atual.etapas[0].opcoes.length'), 1);
  assert.equal(w.eval('atual.etapas[1].opcoes.length'), 0, 'o card novo nasceu com item dentro');
  assert.equal(w.eval('atual.etapas[1].interno'), true, 'o card de dentro nao esta marcado como interno');
  assert.equal(w.eval('atual.etapas[0].opcoes[0].destino'), w.eval('atual.etapas[1].id'));
  assert.equal(w.eval('atual.etapas[0].opcoes[0].tipoCaminho'), 'REGRA');
  w.document.close();
  console.log('OK    o + cria o item de submenu e o card vazio dele');
}

// 2) 10/12, 23:05: o card de dentro E o card da opcao -- um card so', aninhado dentro do card de
//    fora. Nao existe mais o par "card da opcao" + "card da regra" (era a mesma frase escrita duas
//    vezes na pilha, o "parecendo que criou por cima do outro").
{
  const { w } = abrir();
  mais(w, 0).click();
  const p = painelRaiz(w);
  const filho = p.querySelector(':scope > section.branch-node');
  assert(filho, 'faltou o card de dentro');
  assert(!p.querySelector(':scope > .submenu-card'), 'voltou o card de opcao separado do card da regra');
  assert(filho.closest('section.card'), 'o card de dentro nao esta dentro do card de fora');
  assert(filho.querySelector('.op-vinculo input'), 'o card de dentro nao carrega o Receber da opcao');
  // e ele tem a propria secao Submenu com o proprio +
  assert(filho.querySelector('.submenu-head'), 'o card de dentro nao tem secao Submenu');
  assert.equal(painelDo(filho).querySelectorAll(':scope > [data-add-regra]').length, 1,
    'o card de dentro deveria ter exatamente um +');
  assert(painelDo(filho).lastElementChild.dataset.addRegra === '1',
    'o + do card de dentro nao e a ultima linha da lista');
  w.document.close();
  console.log('OK    o card de dentro e o proximo da pilha, com o proprio +');
}

// 3) dois itens = dois cards empilhados; adicionar dentro do segundo nao mexe no primeiro
{
  const { w } = abrir();
  mais(w, 0).click();
  mais(w, 0).click();
  assert.equal(itens(painelRaiz(w)), 2, 'dois toques deveriam dar dois cards de submenu');
  assert.equal(w.eval('atual.etapas.length'), 3);
  // o + do card de dentro (indice 1 da lista de botoes)
  mais(w, 1).click();
  assert.equal(itens(painelRaiz(w)), 2, 'o + do filho mexeu na lista do pai');
  assert.equal(w.document.querySelectorAll('section.branch-node .submenu-panel > section.branch-node').length, 1);
  assert.equal(w.eval('atual.etapas.length'), 4);
  // aninhamento de verdade: o neto mora dentro do filho, que mora dentro do card de fora
  assert(w.document.querySelector('section.card .submenu-panel > section.branch-node .submenu-panel > section.branch-node'),
    'o neto nao nasceu dentro do filho');
  assert.equal(w.document.querySelectorAll('.submenu-card').length, 0, 'voltou card de opcao');
  w.document.close();
  console.log('OK    submenu dentro de submenu, cada + no seu card');
}

// 4) a cadeia sobrevive ao salvar: e' isso que LeitorFluxos/MotorFluxo vao ler
{
  const { w, salvo } = abrir();
  mais(w, 0).click();
  w.eval("atual.etapas[0].opcoes[0].resposta='B';atual.etapas[1].nome='PERFURADO';render()");
  mais(w, 1).click();
  w.eval("atual.etapas[1].opcoes[0].resposta='3';caminhoResposta(atual,atual.etapas[1].opcoes[0],'TAREFAS');seletorTarefa=atual.etapas[2];adicionarTarefa('TEXTO');atual.etapas[2].acoes[0].conteudo='Oi';render();salvar()");
  const f = salvo().fluxos[0];
  assert.equal(f.etapas.length, 3);
  assert.equal(f.etapas[0].opcoes[0].destino, f.etapas[1].id);
  assert.equal(f.etapas[1].opcoes[0].destino, f.etapas[2].id);
  assert.equal(f.etapas[1].nome, 'PERFURADO');
  assert.equal(f.etapas[2].acoes[0].conteudo, 'Oi');
  const campo = (rotulo) => {
    const l = [...w.document.querySelectorAll('.op-vinculo label')].find(x => x.textContent.trim() === rotulo);
    return l && l.nextElementSibling;
  };
  assert(campo('Receber'), 'o item nao tem campo Receber');
  assert.equal(campo('Receber').value, 'B', 'Receber nao mostra a resposta do item');
  assert(campo('Enviar') || w.document.querySelectorAll('.op-vinculo .select-trigger').length, 'o card de dentro nao tem Enviar');
  assert(w.document.body.textContent.includes('Receber') && w.document.body.textContent.includes('Enviar'));
  w.document.close();
  console.log('OK    Receber/Enviar vao para o perfil salvo na ordem certa');
}

// 5) trocar o Enviar para "Ir para um menu" (AutoResponder: Go to rule) apaga o filho privado
{
  const { w } = abrir();
  mais(w, 0).click();
  assert.equal(w.eval('atual.etapas.length'), 2);
  w.eval("caminhoResposta(atual,atual.etapas[0].opcoes[0],'BLOCO')");
  assert.equal(w.eval('atual.etapas.length'), 1, 'o caminho privado ficou orphan');
  assert.equal(w.eval('atual.etapas[0].opcoes[0].destino'), w.eval('atual.etapas[0].id'));
  w.document.close();
  console.log('OK    apontar para um menu existente limpa o card de dentro');
}

// 6) o vocabulario antigo (grupo de respostas / regra dentro do card) nao volta
for (const sumido of ["tr('+ GRUPO DE RESPOSTAS')", "tr('Grupo de respostas ')", "tr('Adicionar resposta')",
                      "tr('Ao receber esta resposta')", "'branch-wrap'"]) {
  assert(!html.includes(sumido), 'a estrutura antiga voltou: ' + sumido);
}
assert(html.includes(".submenu-card{"), 'o card de submenu nao tem estilo proprio');
assert(html.includes("tr('+ ADICIONAR REGRA')") && html.includes("tr('Submenu')"));
console.log('OK    a nomenclatura de grupo/regra sumiu do editor');

console.log('\nSubmenu aninhado: um + por card, card da regra dentro do card de fora, cadeia salva OK');
