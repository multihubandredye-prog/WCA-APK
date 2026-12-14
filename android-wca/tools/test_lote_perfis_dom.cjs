/**
 * Seleção em lote de perfis: ativar/desativar vários de uma vez (14/12, 23:30).
 *
 * O que este arquivo não aceita, porque foi assim que defeitos entraram antes:
 * - "ativar selecionados" que dispare uma gravação por perfil;
 * - anunciar sucesso porque a função foi chamada: o número exibido tem de vir da RELIDA
 *   que a ponte devolve em `carregar`, não do objeto que o editor mandou gravar;
 * - perfil recusado (antigo, sem tarefa) engolido em silêncio;
 * - desligar bloqueado porque o motor está indisponível -- desativar é sempre possível;
 * - caixa recusada deixando um lote pendurado, que o próximo `salvo` leria como resposta.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const EDITOR = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AVULSO = 'android-wca/app/src/main/assets/tarefas-avulsas.html';

const acoes = (n) => Array.from({ length: n }, (_, i) => ({ tipo: 'TEXTO', conteudo: 't' + i, opcoes: [] }));
const PERFIS = [
  { id: 'p1', nome: 'Promo', ativo: false, n: 1 },
  { id: 'p2', nome: 'Antigo', ativo: false, n: 1, semGatilho: true }, // sem gatilho: perfilTexto() devolve false
  { id: 'p3', nome: 'Chefe', ativo: true, n: 1 },
  { id: 'p4', nome: 'Fora', ativo: false, n: 1 },
];
const perfil = (p) => ({
  id: p.id, nome: p.nome, conta: 'c', dispositivo: 'd', origem: 'INDIVIDUAL', tipoGatilho: 'QUALQUER',
  comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
  horarioAtivo: false, inicio: 'e', ativo: p.ativo,
  gatilhos: p.semGatilho ? [] : [{ tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi', formatos: [] }],
  etapas: [{ id: 'e', acoes: acoes(p.n), opcoes: [], mostrarMenu: false }],
});
const base = () => ({ versao: 1, fluxos: PERFIS.map(perfil) });

function montar(liberada = true) {
  const gravados = [];
  let dev = null;
  const dom = new JSDOM(fs.readFileSync(EDITOR, 'utf8'), {
    runScripts: 'dangerously',
    beforeParse(w) {
      w.scrollTo = () => {};
      w.confirm = () => true;
      w.FluxosBridge = {
        carregar() { if (dev) w.carregar(JSON.stringify(dev)); },
        salvar(j) { gravados.push(JSON.parse(j)); },
        execucaoDisponivel() { return liberada; },
      };
    },
  });
  const w = dom.window;
  w.carregar(JSON.stringify(base()));
  const caixa = (i) => [...w.document.querySelectorAll('.profile-check input')][i];
  return {
    w, gravados,
    marcar: (...idx) => idx.forEach((i) => { const c = caixa(i); c.checked = true; c.onchange(); }),
    botao: (t) => [...w.document.querySelectorAll('button')].find((b) => b.textContent === t),
    barra: () => w.document.querySelector('.bulk-bar'),
    status: () => w.document.getElementById('status').textContent,
    aceite: () => w.document.querySelectorAll('.remove-overlay .exit-actions button')[1].click(),
    recusa: () => w.document.querySelectorAll('.remove-overlay .exit-actions button')[0].click(),
    // o que o aparelho responde quando o editor pede a relida
    aparelho: (doc) => { dev = doc; },
    gravou: () => gravados[gravados.length - 1],
    salvoOk: () => { if (!dev) dev = gravados[gravados.length - 1]; w.salvo(true, 'Perfil salvo.'); },
    flags: (doc) => Object.fromEntries(doc.fluxos.map((f) => [f.id, !!f.ativo])),
  };
}

let feitos = 0;
const caso = (titulo, fn) => {
  try { fn(); feitos++; console.log('  OK  ' + titulo); }
  catch (e) { console.log('  FALHA  ' + titulo + '\n        ' + String(e.message).split('\n')[0]); process.exitCode = 1; }
};

caso('a barra existe na lista e começa dizendo que nada foi selecionado', () => {
  const m = montar();
  const barra = m.barra();
  assert(barra, 'não existe .bulk-bar na lista de perfis');
  assert(barra.textContent.includes('Nenhum perfil selecionado.'), 'a barra não diz o estado vazio: ' + barra.textContent);
  for (const t of ['SELECIONAR TODOS', 'LIMPAR SELEÇÃO', 'ATIVAR SELECIONADOS', 'DESATIVAR SELECIONADOS']) assert(m.botao(t), 'falta o botão ' + t);
  assert.equal(m.w.document.querySelectorAll('.profile-check input').length, 4, 'cada perfil deveria ter sua caixa de seleção');
});

caso('a contagem acompanha a tela e os dois utilitários de seleção funcionam', () => {
  const m = montar();
  m.marcar(0, 2);
  assert(m.barra().textContent.includes('2 '), 'a contagem não seguiu a seleção: ' + m.barra().textContent);
  assert.equal(m.w.eval('Array.from(selecao).sort().join(",")'), 'p1,p3', 'o conjunto da tela divergiu do estado');
  m.botao('LIMPAR SELEÇÃO').click();
  assert.equal(m.w.eval('selecao.size'), 0, 'LIMPAR SELEÇÃO não limpou');
  m.botao('SELECIONAR TODOS').click();
  assert.equal(m.w.eval('selecao.size'), 4, 'SELECIONAR TODOS não marcou os quatro');
});

caso('ativar em lote grava UMA vez, só no que podia, e não toca no resto', () => {
  const m = montar();
  m.marcar(0, 1, 2); // Promo (recusável? tem tarefa), Antigo (sem tarefa), Chefe (já ativo)
  const antes = m.gravados.length;
  m.botao('ATIVAR SELECIONADOS').click();
  assert(m.w.document.querySelector('.remove-overlay'), 'a ativação em lote não passou por confirmação');
  m.aceite();
  assert.equal(m.gravados.length, antes + 1, 'em lote fez ' + (m.gravados.length - antes) + ' gravações; tinha de ser uma');
  const f = m.flags(m.gravou());
  assert.equal(f.p1, true, 'p1 não foi ativado na gravação');
  assert.equal(f.p2, false, 'p2, perfil antigo sem tarefa, entrou na gravação');
  assert.equal(f.p3, true, 'p3 já estava ativo e tinha de permanecer');
  assert.equal(f.p4, false, 'p4 não estava selecionado e foi tocado');
  m.salvoOk();
  assert(/1 de 1 perfil ativado\./.test(m.status()), 'o resultado não conta a verdade: ' + m.status());
  assert(m.status().includes('Perfis antigos sem tarefa ficaram de fora: Antigo'), 'a recusa foi escondida: ' + m.status());
  assert.equal(m.w.eval('selecao.size'), 0, 'a seleção sobreviveu ao lote');
});

caso('o número anunciado vem do aparelho: escrita parcial é confessada', () => {
  const m = montar();
  m.marcar(0, 3); // os DOIS precisam mudar: é aqui que "uma única escrita" é provada
  const antes = m.gravados.length;
  m.botao('ATIVAR SELECIONADOS').click(); m.aceite();
  assert.equal(m.gravados.length, antes + 1, 'dois perfis mudaram em ' + (m.gravados.length - antes) + ' gravações; tinha de ser uma');
  const grav = m.gravou();
  m.aparelho({ versao: 1, fluxos: grav.fluxos.map((f) => ({ ...f, ativo: f.id === 'p1' })) }); // p4 se perdeu
  m.w.salvo(true, 'Perfil salvo.');
  assert(/1 de 2/.test(m.status()), 'a contagem não é a da relida: ' + m.status());
  assert(m.status().includes('Não mudaram:'), 'escreveu 2, a relida mostra 1, e o aviso calou: ' + m.status());
  assert(m.status().includes('Fora'), 'o perfil que não mudou não foi nomeado: ' + m.status());
});

caso('gravar falhou: nada é anunciado como feito e a tela não muda', () => {
  const m = montar();
  m.marcar(0);
  m.botao('ATIVAR SELECIONADOS').click(); m.aceite();
  m.w.salvo(false, 'Não foi possível salvar.');
  assert(m.status().includes('Nada foi alterado: o aparelho não gravou.'), 'a falha virou sucesso: ' + m.status());
  assert.equal(m.w.eval('documento.fluxos.find(f=>f.id==="p1").ativo'), false, 'a tela mudou apesar da falha');
  assert.equal(m.w.eval('selecao.size'), 0, 'a seleção ficou presa depois de falha');
});

caso('desativar funciona com o motor indisponível; ativar não', () => {
  const m = montar(false);
  m.marcar(2); // Chefe, já ativo
  m.botao('ATIVAR SELECIONADOS').click();
  assert(!m.w.document.querySelector('.remove-overlay'), 'ativar passou com o motor bloqueado');
  assert(m.status().includes('indisponível nesta versão de testes'), 'o bloqueio não foi dito: ' + m.status());
  const antes = m.gravados.length;
  m.botao('DESATIVAR SELECIONADOS').click();
  assert(m.w.document.querySelector('.remove-overlay'), 'desativar não abriu confirmação');
  m.aceite();
  assert.equal(m.gravados.length, antes + 1, 'desativar foi barrado pelo motor; desligar é sempre possível');
  assert.equal(m.gravou().fluxos.find((f) => f.id === 'p3').ativo, false, 'p3 não foi desativado na gravação');
  m.salvoOk();
  assert(/1 de 1 perfil desativado\./.test(m.status()), 'o desligamento não saiu da relida: ' + m.status());
});

caso('recusar a caixa não grava e não deixa lote pendurado', () => {
  const m = montar();
  m.marcar(0, 3);
  const antes = m.gravados.length;
  m.botao('ATIVAR SELECIONADOS').click(); m.recusa();
  assert.equal(m.gravados.length, antes, 'recusar a caixa ainda gravou');
  assert.equal(m.w.eval('pendenciaLote'), null, 'recusar deixou pendência aberta');
  assert.equal(m.w.eval('selecao.size'), 2, 'recusar deveria manter a seleção para nova tentativa');
});

caso('nada selecionado: o botão avisa e não grava', () => {
  const m = montar();
  const antes = m.gravados.length;
  m.botao('ATIVAR SELECIONADOS').click();
  assert(m.status().includes('Nenhum perfil selecionado.'), 'o vazio não foi dito: ' + m.status());
  assert.equal(m.gravados.length, antes, 'gravou sem nada selecionado');
});

caso('todos já no estado pedido: diz que nada mudou, sem gravar', () => {
  const m = montar();
  m.marcar(2); // Chefe já ativo
  const antes = m.gravados.length;
  m.botao('ATIVAR SELECIONADOS').click();
  assert.equal(m.gravados.length, antes, 'reescreveu o mesmo estado');
  assert(m.status().includes('já estavam assim'), 'não explicou por que não fez nada: ' + m.status());
});

caso('perfil que sumiu não fica fantasma na seleção', () => {
  const m = montar();
  m.marcar(1);
  m.w.carregar(JSON.stringify({ versao: 1, fluxos: base().fluxos.filter((f) => f.id !== 'p2').map((f) => ({ ...f })) }));
  assert.equal(m.w.eval('selecao.has("p2")'), false, 'a seleção guardou um id que não existe mais');
});

caso('a aba ENVIOS (arquivo gerado) recebe exatamente o mesmo lote', () => {
  const avulso = fs.readFileSync(AVULSO, 'utf8'), editor = fs.readFileSync(EDITOR, 'utf8');
  for (const marca of ['function alternarSelecionados(ligar){', 'function barraLote(){', 'function loteConferir(){', 'loteAposSalvar(ok)', "el('label',undefined,'profile-check')"]) {
    assert(avulso.includes(marca), 'o gerado não tem: ' + marca);
  }
  const corpo = (s) => s.slice(s.indexOf(' * Seleção em lote'), s.indexOf('function alternarPerfil(f)')).replace(/\s+/g, '');
  assert(corpo(avulso).length > 500, 'não achei o bloco do lote no gerado');
  assert.equal(corpo(avulso), corpo(editor), 'a aba ENVIOS carrega outra versão do lote');
});

console.log(process.exitCode ? 'LOTE DE PERFIS — houve falha' : 'Lote de perfis: ' + feitos + ' casos, gravação única, relida honesta e paridade com a aba ENVIOS OK');
