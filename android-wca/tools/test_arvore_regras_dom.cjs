/*
 * A arvore de regras por telas (prints de 10/12 + GIF de 11/12, 08:34).
 *
 * O que este arquivo protege:
 *  - o adicionar da tela cria a opcao e o card dela, e o card aparece como LINHA CURTA na tela do
 *    pai (nunca desenhado por dentro, nunca na tela principal);
 *  - cada linha curta abre a tela da propria regra, com o Receber da opcao do pai la dentro;
 *  - o + de uma tela soma naquela tela, nunca na lista do pai nem na de fora;
 *  - a cadeia sobrevive ao salvar (e' isso que LeitorFluxos/MotorFluxo vao ler);
 *  - apontar uma resposta para um menu existente apaga o card privado;
 *  - o vocabulario velho ('grupo de respostas', 'bloco') nao volta.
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
  w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos[0].texto='pp';atual.atendimento=true;render()");
  return { w, salvo: () => sent };
}
const linhas = (w, raiz) => [...(raiz || w.document).querySelectorAll('.rule-row')].map((r) => ({
  id: r.dataset.regra,
  nome: r.querySelector('.rule-nome').firstChild.textContent.trim(),
  recebe: r.querySelectorAll('.rule-linha span')[0].textContent.trim(),
  envia: r.querySelectorAll('.rule-linha span')[1].textContent.trim(),
}));
const tituloTela = (w) => (w.document.querySelector('.regra-titulo strong') || {}).textContent?.trim() || '';
const campo = (w, rotulo) => {
  const l = [...w.document.querySelectorAll('.stage-content label')].find((x) => x.textContent.trim() === rotulo);
  return l && l.nextElementSibling;
};
const digitar = (w, rotulo, valor) => { const c = campo(w, rotulo); assert(c, 'sem campo ' + rotulo); c.value = valor; c.dispatchEvent(new w.Event('input', { bubbles: true })); };
const entrar = (w, n = 0) => { const r = w.document.querySelectorAll('.rule-row')[n]; assert(r, 'sem card curto ' + (n + 1)); r.click(); };
const painel = (w) => w.document.querySelector('.submenu-panel');
const mais = (w) => { const b = painel(w).querySelector(':scope > [data-add-regra]'); assert(b, 'a tela nao tem o + de criar card dentro'); return b; };
const entrarUltima = (w) => {
  const rows = painel(w).querySelectorAll(':scope > .rule-row');
  const u = rows[rows.length - 1];
  assert(u, 'o + nao criou a linha curta');
  u.click();
};
const voltar = (w) => w.document.querySelector('.btn-voltar').click();

// 1) o + cria UMA linha curta no card, e nada de corpo de regra desenhado por dentro
{
  const { w } = abrir();
  entrar(w);
  assert(mais(w), 'a tela da regra nao tem botao de adicionar');
  mais(w).click();
  assert.equal(w.eval('atual.etapas.length'), 2, 'o item nao criou o card de dentro');
  assert.equal(w.eval('atual.etapas[0].opcoes.length'), 1);
  assert.equal(w.eval('atual.etapas[1].opcoes.length'), 0, 'o card novo nasceu com item dentro');
  assert.equal(w.eval('atual.etapas[1].interno'), true, 'o card de dentro nao esta marcado como interno');
  assert.equal(w.eval('atual.etapas[0].opcoes[0].destino'), w.eval('atual.etapas[1].id'));
  assert.equal(w.eval('atual.etapas[0].opcoes[0].tipoCaminho'), 'REGRA');
  assert.equal(painel(w).querySelectorAll(':scope > .rule-row').length, 1, 'o + nao virou uma linha curta');
  assert.equal(w.document.querySelectorAll('.stage-content').length, 1, 'o card de dentro foi desenhado por dentro do pai');
  assert(!painel(w).querySelector('.op-vinculo'), 'a tela do pai mostra os campos do filho');
  w.document.close();
  console.log('OK    o + cria a opcao e a linha curta do card de dentro');
}

// 2) a linha curta diz o nome do card, o que o cliente manda e o que ele devolve
{
  const { w } = abrir();
  entrar(w);
  mais(w).click();
  const l0 = linhas(w, painel(w))[0];
  assert.equal(l0.nome, 'Opção 1', 'linha sem nome: ' + l0.nome);
  assert.equal(l0.recebe, 'sem texto', 'linha sem Receber: ' + l0.recebe);
  entrar(w, 0);
  assert.equal(tituloTela(w), 'Opção 1', 'a linha nao abriu o card certo: ' + tituloTela(w));
  digitar(w, 'Receber', 'B');
  digitar(w, 'Nome do card', 'PERFURADO');
  voltar(w);
  const l1 = linhas(w, painel(w))[0];
  assert.equal(l1.nome, 'Opção 1 · PERFURADO', 'a linha nao acompanhou o nome: ' + l1.nome);
  assert.equal(l1.recebe, 'B', 'a linha nao acompanhou o Receber: ' + l1.recebe);
  w.document.close();
  console.log('OK    a linha curta cita nome, Receber e resposta do card de dentro');
}

// 3) dois cards de dentro = duas linhas; o + de uma tela soma naquela tela
{
  const { w } = abrir();
  entrar(w);
  mais(w).click();
  mais(w).click();
  assert.equal(painel(w).querySelectorAll(':scope > .rule-row').length, 2, 'dois toques deveriam dar duas linhas');
  assert.equal(w.eval('atual.etapas.length'), 3);
  // 12/12: o numero do card de dentro conta NO PAI -- dois toques no + dao 'Opcao 1' e 'Opcao 2',
  // e nao 'Regra 2' e 'Regra 3' continuando a lista plana das etapas.
  assert.deepEqual(linhas(w, painel(w)).map((x) => x.nome), ['Opção 1', 'Opção 2'], 'numeros dos cards de dentro');
  // entrar no primeiro e criar la dentro: a lista do pai nao muda
  w.document.querySelectorAll('.submenu-panel > .rule-row')[0].click();
  assert.equal(tituloTela(w), 'Opção 1', 'abri o card errado: ' + tituloTela(w));
  mais(w).click();
  assert.equal(w.eval('atual.etapas.length'), 4);
  voltar(w);
  assert.equal(painel(w).querySelectorAll(':scope > .rule-row').length, 2, 'o + do filho mexeu na lista do pai');
  assert.equal(w.eval('atual.etapas[1].opcoes.length'), 1, 'o neto nao nasceu dentro do filho');
  // as setas da linha reordenam sem abrir tela
  const antes = linhas(w, painel(w)).map((x) => x.id);
  painel(w).querySelector('[aria-label="Mover regra para baixo"]').click();
  assert.deepEqual(linhas(w, painel(w)).map((x) => x.id).reverse(), antes, 'as setas nao trocaram a ordem');
  assert.equal(w.document.querySelector('.regra-topo') ? tituloTela(w) : '', 'Regra 1', 'reordenar abriu uma tela');
  w.document.close();
  console.log('OK    cada + na sua tela, cada seta na sua lista');
}

// 4) a cadeia sobrevive ao salvar: e' isso que LeitorFluxos/MotorFluxo vao ler
{
  const { w, salvo } = abrir();
  entrar(w);
  mais(w).click();
  entrarUltima(w);   // tocar na linha curta: e' assim que se chega ao Receber do card novo
  digitar(w, 'Receber', 'B');
  digitar(w, 'Nome do card', 'PERFURADO');
  mais(w).click();
  w.eval("atual.etapas[1].opcoes[0].resposta='3';caminhoResposta(atual,atual.etapas[1].opcoes[0],'TAREFAS');seletorTarefa=atual.etapas[2];adicionarTarefa('TEXTO');atual.etapas[2].acoes[0].conteudo='Oi';render();salvar()");
  const f = salvo().fluxos[0];
  assert.equal(f.etapas.length, 3);
  assert.equal(f.etapas[0].opcoes[0].destino, f.etapas[1].id);
  assert.equal(f.etapas[1].opcoes[0].destino, f.etapas[2].id);
  assert.equal(f.etapas[1].nome, 'PERFURADO');
  assert.equal(f.etapas[2].acoes[0].conteudo, 'Oi');
  assert(w.document.querySelector('.regra-topo'), 'depois de salvar nao estou mais na tela da regra');
  digitar(w, 'Receber', 'B');
  assert(campo(w, 'Enviar') || w.document.querySelectorAll('.op-vinculo .select-trigger').length, 'o card de dentro nao tem Enviar');
  assert(w.document.body.textContent.includes('Receber') && w.document.body.textContent.includes('Enviar'));
  w.document.close();
  console.log('OK    Receber/Enviar vao para o perfil salvo na ordem certa');
}

// 5) trocar o Enviar para "Ir para um menu" (AutoResponder: Go to rule) apaga o filho privado
{
  const { w } = abrir();
  entrar(w);
  mais(w).click();
  assert.equal(w.eval('atual.etapas.length'), 2);
  w.eval("caminhoResposta(atual,atual.etapas[0].opcoes[0],'BLOCO')");
  assert.equal(w.eval('atual.etapas.length'), 1, 'o caminho privado ficou orphan');
  assert.equal(w.eval('atual.etapas[0].opcoes[0].destino'), w.eval('atual.etapas[0].id'));
  assert.equal(painel(w).querySelectorAll(':scope > .rule-row').length, 0, 'sobrou a linha do card apagado');
  w.document.close();
  console.log('OK    apontar para um menu existente limpa o card de dentro');
}

// 6) a lixeira da linha remove a resposta e o card dela, e sobra a lista do pai
{
  const { w } = abrir();
  entrar(w);
  mais(w).click();
  mais(w).click();
  const ids = linhas(w, painel(w)).map((x) => x.id);
  w.document.querySelector('[aria-label="Remover opção"]').click();
  assert(w.document.querySelector('.remove-overlay'), 'remover nao pediu confirmacao');
  w.document.querySelector('.remove-overlay button.danger').click();
  assert.equal(w.eval('atual.etapas.length'), 2, 'o card de dentro nao foi junto');
  assert.equal(painel(w).querySelectorAll(':scope > .rule-row').length, 1, 'sobrou linha na lista');
  assert.deepEqual(linhas(w, painel(w)).map((x) => x.id), [ids[1]], 'a linha removida nao foi a do card tocado');
  // o numero acompanha a lista do PAI (numeroDoCard e' posicao entre os cards de dentro):
  // o que sobou vira 'Opcao 1', sem buraco na contagem.
  assert.deepEqual(linhas(w, painel(w)).map((x) => x.nome), ['Opção 1'], 'a linha que sobrou: ' + JSON.stringify(linhas(w, painel(w))));
  w.document.close();
  console.log('OK    remover a linha leva o card de junto');
}

// 7) o vocabulario antigo (grupo de respostas / bloco / pilha desenhada) nao volta
for (const sumido of ["tr('+ GRUPO DE RESPOSTAS')", "tr('Grupo de respostas ')", "tr('Adicionar resposta')",
                      "tr('Ao receber esta resposta')", "tr('Bloco ')", "'branch-wrap'"]) {
  assert(!html.includes(sumido), 'a estrutura antiga voltou: ' + sumido);
}
assert(html.includes(".submenu-card{"), 'o card de opcao sem regra nao tem estilo proprio');
assert(html.includes("tr('+ ADICIONAR OPÇÃO')") && html.includes("tr('+ ADICIONAR SUBMENU')") && html.includes("tr('Regras')"),
       'o botao de criar card de dentro nao mudou de nome por escopo');
assert(html.includes("function desenharListaRegras(") && html.includes("function linhaRegra("),
  'sumiu a tela de lista de regras');
assert(html.includes("rotaRegras.push(id)") && html.includes("function voltarRegra()"), 'sumiu a navegacao');
console.log('OK    a nomenclatura velha continua fora e a navegacao esta no fonte');

console.log('\nArvore de regras por telas: linha curta, tela propria, cadeia salva OK');
