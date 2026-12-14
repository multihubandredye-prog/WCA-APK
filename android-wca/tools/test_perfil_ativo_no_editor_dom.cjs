/**
 * Chave "Perfil ativo" DENTRO do editor do perfil (pedido 14/12, 20:51, print).
 *
 * Regras que este arquivo defende:
 * - o interruptor existe no formulário, não só na lista;
 * - ele é do RASCUNHO: mexer nele não grava nada; grava no SALVAR PERFIL;
 * - enquanto rascunho discorda do aparelho, a tela diz "Aplica ao salvar";
 * - ligar perfil incompleto é recusado NA HORA, com o motivo;
 * - desligar funciona mesmo com o motor indisponível;
 * - perfil já ativo (inclusive os antigos desta prévia) continua salvando: a validação
 *   nova não pode transformar um perfil vivo em perfil que não salva mais.
 */
const assert = require('node:assert/strict'), fs = require('fs'), { JSDOM } = require('jsdom');
const EDITOR = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AVULSO = 'android-wca/app/src/main/assets/tarefas-avulsas.html';

const acoes = (n) => Array.from({ length: n }, (_, i) => ({ tipo: 'TEXTO', conteudo: 't' + i, opcoes: [] }));
const P = (id, nome, ativo, n, gatilhos) => ({
  id, nome, conta: '5511999999999', dispositivo: 'd1', origem: 'INDIVIDUAL', tipoGatilho: 'QUALQUER',
  comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
  gatilhos: gatilhos === undefined ? [{ tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi', formatos: [] }] : gatilhos,
  horarioAtivo: false, inicio: 'e', ativo,
  etapas: [{ id: 'e', acoes: acoes(n), opcoes: [], mostrarMenu: false }],
});

function montar(perfis, liberada = true) {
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
  w.carregar(JSON.stringify({ versao: 1, fluxos: perfis }));
  const caixa = () => w.document.querySelector('.perfil-ativo .toggle input');
  return {
    w, gravados,
    abrir: (i) => { w.document.querySelectorAll('.profile-row')[i].querySelector('.profile-info').click(); },
    caixa, linha: () => w.document.querySelector('.perfil-ativo'),
    aviso: () => w.document.querySelector('.perfil-ativo-aviso'),
    status: () => w.document.getElementById('status').textContent,
    botaoSalvar: () => [...w.document.querySelectorAll('#editor-footer button, button')].find((b) => /SALVAR PERFIL/.test(b.textContent)),
    flags: () => Object.fromEntries(w.eval('documento.fluxos').map((f) => [f.id, !!f.ativo])),
    aparelho: (d) => { dev = d; },
    gravou: () => gravados[gravados.length - 1],
  };
}
let n = 0;
const caso = (t, fn) => { try { fn(); n++; console.log('  OK  ' + t); } catch (e) { console.log('  FALHA  ' + t + '\n        ' + String(e.message).split('\n')[0]); process.exitCode = 1; } };

const ativoOk = () => [P('p1', 'Promo', false, 1)];
const toque = (m) => { const c = m.caixa(); c.checked = !c.checked; c.onchange(); };

caso('o editor do perfil tem a chave, e ela mostra o estado do perfil', () => {
  const m = montar(ativoOk());
  m.abrir(0);
  const linha = m.linha();
  assert(linha, 'não existe .perfil-ativo dentro do editor');
  assert(linha.textContent.includes('Perfil ativo'), 'falta o rótulo: ' + linha.textContent);
  assert.equal(m.caixa().checked, false, 'perfil desativado deveria abrir com a chave desligada');
  assert(!m.aviso(), 'rascunho igual ao gravado não deveria avisar nada');
});

caso('ligar no editor é rascunho: nada é gravado até o SALVAR PERFIL', () => {
  const m = montar(ativoOk());
  m.abrir(0);
  toque(m);
  assert.equal(m.gravados.length, 0, 'ligar no editor gravou sozinho');
  assert.equal(m.w.eval('atual.ativo'), true, 'o rascunho não recebeu a mudança');
  assert(m.aviso() && m.aviso().textContent.includes('Aplica ao salvar'), 'não disse que só aplica ao salvar: ' + (m.aviso() && m.aviso().textContent));
  m.botaoSalvar().click();
  assert.equal(m.gravados.length, 1, 'o SALVAR PERFIL não gravou');
  assert.equal(m.gravou().fluxos.find((f) => f.id === 'p1').ativo, true, 'a gravação não levou o perfil ativo');
  m.aparelho(m.gravou());
  m.w.salvo(true, 'Perfil salvo.');
  assert.equal(m.flags().p1, true, 'depois do salvar a tela ainda mostra o perfil desligado');
});

caso('perfil incompleto é recusado na hora, com o motivo, e a chave volta', () => {
  const m = montar([P('p1', 'Sem gatilho', false, 1, [])]);
  m.abrir(0);
  toque(m);
  assert(m.status().includes('Para ativar, escolha ao menos um gatilho'), 'a recusa não explicou o motivo: ' + m.status());
  assert.equal(m.w.eval('atual.ativo'), false, 'a recusa deixou o rascunho ligado');
  assert.equal(m.caixa().checked, false, 'a caixa ficou marcada apesar da recusa');
  assert.equal(m.gravados.length, 0, 'recusou e ainda gravou');
  assert(!m.aviso(), 'recusado não deveria dizer "aplica ao salvar"');
});

caso('com o motor indisponível é possível desligar, não ligar', () => {
  const m = montar([P('p1', 'Chefe', true, 1)], false);
  m.abrir(0);
  assert.equal(m.caixa().checked, true, 'perfil ativo deveria abrir com a chave ligada');
  toque(m);
  assert.equal(m.w.eval('atual.ativo'), false, 'desligar foi barrado pelo motor');
  assert(m.aviso(), 'desligamento não avisou que aplica ao salvar');
  m.botaoSalvar().click();
  assert.equal(m.gravou().fluxos.find((f) => f.id === 'p1').ativo, false, 'o desligamento não chegou na gravação');
});

caso('perfil antigo JÁ ativo e incompleto: a chave mostra a verdade e não o desliga', () => {
  const m = montar([P('p1', 'Antigo vivo', true, 1, [])]);
  m.abrir(0);
  assert.equal(m.caixa().checked, true, 'a chave mentiu sobre o estado gravado');
  assert(!m.aviso(), 'nada foi tocado e já anunciam mudança');
  assert.equal(m.w.eval('atual.ativo'), true, 'abrir o editor desligou o perfil');
});

caso('regressão impossível: perfil JÁ ativo continua salvando com a chave ligada', () => {
  const m = montar([P('p1', 'Chefe', true, 1)]);
  m.abrir(0);
  assert.equal(m.caixa().checked, true, 'a chave não refletia o perfil ativo');
  m.w.eval("atual.nome='Chefe 2'");
  const antes = m.gravados.length;
  m.botaoSalvar().click();
  assert.equal(m.gravados.length, antes + 1, 'a validação nova recusou um perfil que já estava ativo: ' + m.status());
  assert.equal(m.gravou().fluxos.find((f) => f.id === 'p1').ativo, true, 'desligaram o perfil sem pedir');
});

caso('a recusa de ligar não é a recusa de salvar: perfil incompleto continua editável', () => {
  // gatilho vazio => perfilTexto() falso => ligar é recusado; e o VALIDAR antigo já recusava
  // o salvar. O que tem de valer é: a chave nova não acrescenta NENHUMA recusa ao salvar.
  const m = montar([P('p1', 'Sem gatilho', true, 1, [])]);
  m.abrir(0);
  const antes = m.gravados.length;
  m.botaoSalvar().click();
  assert.equal(m.gravados.length, antes, 'salvou um perfil sem gatilho, o que já era recusado antes');
  assert(m.w.document.querySelector('.problemas-overlay'), 'a recusa antiga deveria abrir a janela de problemas');
  assert.equal(m.w.eval('atual.ativo'), true, 'a recusa de salvar mexeu na chave do perfil ativo');
});

caso('ligar e desligar de novo apaga o aviso (volta a ser o estado gravado)', () => {
  const m = montar(ativoOk());
  m.abrir(0);
  toque(m);
  assert(m.aviso(), 'faltou o aviso depois de ligar');
  toque(m);
  assert.equal(m.w.eval('atual.ativo'), false, 'desligar de novo não voltou');
  assert(!m.aviso(), 'o aviso ficou mesmo com o rascunho igual ao gravado');
});

caso('a aba ENVIOS (gerada) carrega exatamente a mesma chave', () => {
  const av = fs.readFileSync(AVULSO, 'utf8'), ed = fs.readFileSync(EDITOR, 'utf8');
  for (const marca of ["el('div',undefined,'perfil-ativo')", "tr('Aplica ao salvar')", "perfil-ativo-aviso"]) {
    assert(av.includes(marca), 'o gerado não tem: ' + marca);
  }
  const bloco = (s) => s.slice(s.indexOf('const gravado=documento.fluxos.find'), s.indexOf('const proprias=el(')).replace(/\s+/g, '');
  assert(bloco(av).length > 400, 'bloco não encontrado no gerado');
  assert.equal(bloco(av), bloco(ed), 'as duas telas têm versões diferentes da chave');
});

console.log(process.exitCode ? 'CHAVE NO EDITOR — houve falha' : 'Perfil ativo no editor: ' + n + ' casos, rascunho, recusa com motivo e sem regressão OK');
