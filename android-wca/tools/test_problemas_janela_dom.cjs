/*
 * A janela "O QUE FALTA PARA SALVAR" no navegador de verdade (rodada de 12/12, 11:36).
 *
 * O relato: "faço todo o menu e clico ali para salvar... não aparece nada" — o SALVAR PERFIL parava
 * no primeiro problema e a reclamação caía na linha de status do rodapé, atras da tela das regras que
 * a pessoa ja' tinha aberto. Entao e' o aparelho, nao o jsdom, que tem de responder: a janela nova
 * precisa ficar POR CIMA da .tela-menu (a janela de escolha de 1.1.97 nasceu atras dela, o dedo nao a
 * encontrava e cada toque punha outra copia), o toque real no item precisa fechar a janela e cair no
 * campo, e o campo precisa estar de fato visivel depois do salto (scrollIntoView so' existe em
 * navegador de verdade).
 *
 * Sem o navegador baixado o arquivo se declara pulado (exit 0) para nao virar falha falsa no harness.
 */
const assert = require('node:assert/strict');

const PW = '/home/user/wca-apk/android-wca/tools/node_modules/playwright';
const HTML = 'file:///home/user/wca-apk/android-wca/app/src/main/assets/tarefas-editor.html';

let casos = 0;
const falhas = [];

async function caso(nome, fn) {
  casos++;
  try { await fn(); console.log('OK    ', nome); }
  catch (e) {
    falhas.push(nome);
    console.log('FALHOU', nome, '\n      ', String(e && e.message || e).split('\n')[0].slice(0, 240));
  }
}

// Perfil com tres cards (raiz -> Opcao 1 -> Submenu 2) e um defeito em cada nivel: gatilho sem texto,
// link errado no card do meio e imagem sem arquivo no card fundo.
function QUEBRAR() {
  iniciar();
  atual.conta = '5511999999999'; atual.dispositivo = 'd'; atual.atendimento = true;
  atual.gatilhos = [{ tipo: 'TEXTO', comparacao: 'IGUAL', texto: '' }];
  atual.etapas = [
    { id: 'r1', nome: 'Raiz', interno: false, opcoes: [{ texto: 'ir', tipo: 'menu', destino: 'c2' }],
      acoes: [{ tipo: 'TEXTO', conteudo: 'oi', opcoes: [], tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [] } }] },
    { id: 'c2', nome: 'Opção 1', interno: true, opcoes: [{ texto: 'mais', tipo: 'menu', destino: 'c3' }],
      acoes: [{ tipo: 'LINK', conteudo: 'site errado', opcoes: [], tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [] } }] },
    { id: 'c3', nome: 'Submenu 2', interno: true, opcoes: [],
      acoes: [{ tipo: 'IMAGEM', conteudo: '', opcoes: [], tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [] } }] },
  ];
  atual.inicio = 'r1';
  render();
}

const CENTRO = (pg, sel, qual) => pg.evaluate(({ s, q }) => {
  const alvos = [...document.querySelectorAll(s)];
  const e = alvos[q || 0];
  if (!e) throw new Error('sumiu ' + s + ' (ha ' + alvos.length + ')');
  const r = e.getBoundingClientRect();
  if (r.width < 4 || r.height < 4) {
    throw new Error(s + ' esta escondido (mede ' + Math.round(r.width) + 'x' + Math.round(r.height) + ')');
  }
  return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
}, { s: sel, q: qual || 0 });

const SALVAR = (pg) => pg.evaluate(() => {
  const b = [...document.querySelectorAll('button')].find((x) => /SALVAR PERFIL/.test(x.textContent || ''));
  if (!b) throw new Error('sumiu o botao SALVAR PERFIL');
  const r = b.getBoundingClientRect();
  if (r.width < 4 || r.height < 4) throw new Error('o botao SALVAR PERFIL esta escondido');
  const noPonto = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);
  if (!(b === noPonto || b.contains(noPonto))) {
    throw new Error('algo esta na frente do SALVAR PERFIL: ' + String((noPonto && noPonto.className) || (noPonto && noPonto.tagName) || 'nada'));
  }
  return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
});

const MEDIR = (pg) => pg.evaluate(() => ({
  janelas: document.querySelectorAll('.problemas-overlay').length,
  itens: document.querySelectorAll('.problemas-item').length,
  telas: document.querySelectorAll('.tela-menu').length,
  status: (document.getElementById('status') || {}).textContent,
  gravou: window.__gravou || 0,
}));

(async () => {
  let chromium;
  try { chromium = require(PW).chromium; }
  catch (e) { console.log('SEM NAVEGADOR (playwright ausente): ' + e.message.split('\n')[0]); process.exit(0); }
  let b;
  try { b = await chromium.launch(); }
  catch (e) { console.log('SEM NAVEGADOR: ' + String(e.message).split('\n')[0].slice(0, 110)); process.exit(0); }

  const novo = async (comTela) => {
    const pg = await b.newPage({ viewport: { width: 412, height: 915 } });
    await pg.addInitScript(() => {
      window.__gravou = 0;
      window.FluxosBridge = {
        carregar() { return '[]'; },
        salvar() { window.__gravou++; },
        variaveisProprias() { return ''; },
        dispositivos() { return ''; },
      };
      window.confirm = () => true;
    });
    pg.on('pageerror', (e) => { throw new Error('a pagina quebrou: ' + String(e).slice(0, 160)); });
    await pg.goto(HTML);
    await pg.waitForTimeout(260);
    await pg.evaluate(QUEBRAR);
    await pg.evaluate(() => {
      if (document.querySelector('.catalog-overlay') && typeof fecharCatalogo === 'function') fecharCatalogo();
      document.querySelectorAll('.select-overlay,.map-overlay,.remove-overlay,.problemas-overlay').forEach((n) => n.remove());
    });
    await pg.waitForTimeout(220);
    if (comTela) {
      await pg.evaluate(() => {
        const g = document.querySelector('.rules-gate');
        if (!g) throw new Error('sumiu a porta da tela das regras');
        g.click();
      });
      await pg.waitForTimeout(260);
    }
    return pg;
  };

  await caso('a janela do que falta fica por cima da tela das regras aberta', async () => {
    const pg = await novo(true);
    const antes = await MEDIR(pg);
    assert.equal(antes.telas, 1, 'a tela das regras nao abriu como esperado: ' + JSON.stringify(antes));
    await pg.evaluate(() => salvar());
    const quem = await pg.evaluate(() => {
      const fundo = document.querySelector('.problemas-overlay');
      if (!fundo) throw new Error('o salvar nao abriu a janela do que falta');
      const item = document.querySelector('.problemas-item');
      const r = item.getBoundingClientRect();
      const noPonto = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);
      return {
        janelas: document.querySelectorAll('.problemas-overlay').length,
        itens: document.querySelectorAll('.problemas-item').length,
        status: document.getElementById('status').textContent,
        cobre: !!(noPonto && (noPonto === fundo || fundo.contains(noPonto))),
        no_ponto: noPonto ? String(noPonto.className || noPonto.tagName) : null,
        z_problemas: parseInt(getComputedStyle(fundo).zIndex, 10),
        z_tela: parseInt(getComputedStyle(document.querySelector('.tela-menu')).zIndex, 10),
      };
    });
    assert.equal(quem.janelas, 1, 'a janela veio mais de uma vez: ' + JSON.stringify(quem));
    assert(quem.itens >= 3, 'a lista nao trouxe os defeitos dos tres niveis: ' + JSON.stringify(quem));
    assert.equal(quem.status, '', 'o aviso voltou para a linha do rodape: ' + JSON.stringify(quem));
    assert.equal(quem.cobre, true, 'o item nao esta alcancavel pelo dedo; no ponto esta: ' + quem.no_ponto);
    assert(quem.z_problemas > quem.z_tela, 'problemas ' + quem.z_problemas + ' nao esta acima de .tela-menu ' + quem.z_tela);
    await pg.close();
  });

  await caso('toque real no item do card fundo cai no campo, com a dica visivel', async () => {
    const pg = await novo(true);
    await pg.evaluate(() => salvar());
    const p = await pg.evaluate(() => {
      const itens = [...document.querySelectorAll('.problemas-item')];
      const alvo = itens.find((x) => /Submenu/.test(x.textContent || ''));
      if (!alvo) throw new Error('a lista nao tem o item do card fundo: ' + itens.map((x) => x.textContent).join(' // ').slice(0, 220));
      const r = alvo.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    });
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(420);
    const m = await pg.evaluate(() => {
      const dica = document.querySelector('.erro-campo');
      const r = dica ? dica.getBoundingClientRect() : null;
      const ativo = document.activeElement;
      const ra = ativo ? ativo.getBoundingClientRect() : null;
      return {
        janelas: document.querySelectorAll('.problemas-overlay').length,
        rota: rotaRegras.slice(),
        foco: ativo ? ativo.tagName : null,
        invalida: ativo ? ativo.getAttribute('aria-invalid') : null,
        dica: dica ? dica.textContent : null,
        dica_visivel: !!(r && r.height > 4 && r.width > 4),
        campo_na_tela: !!(ra && ra.top >= 0 && ra.bottom <= window.innerHeight),
        painel_fundo: !!document.querySelector('.tela-menu .submenu-panel'),
      };
    });
    assert.equal(m.janelas, 0, 'a janela continuou na tela depois do toque: ' + JSON.stringify(m));
    assert.deepEqual(m.rota, ['r1', 'c2', 'c3'], 'o salto nao desceu ate o card fundo: ' + JSON.stringify(m));
    assert.equal(m.painel_fundo, true, 'a tela das regras nao esta mostrando o Submenu 2: ' + JSON.stringify(m));
    assert(['INPUT', 'BUTTON', 'TEXTAREA', 'SELECT'].includes(m.foco), 'o toque nao caiu num controle: ' + JSON.stringify(m));
    assert.equal(m.invalida, 'true', 'o campo focado nao esta marcado como errado: ' + JSON.stringify(m));
    assert.equal(m.dica_visivel, true, 'a dica vermelha nao tem tamanho na tela: ' + JSON.stringify(m));
    assert.equal(m.campo_na_tela, true, 'o campo focado ficou fora da area visivel: ' + JSON.stringify(m));
    await pg.close();
  });

  await caso('dois toques no SALVAR PERFIL abrem UMA janela, nao duas', async () => {
    const pg = await novo(false);
    const p = await SALVAR(pg);
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(200);
    assert.equal((await MEDIR(pg)).janelas, 1, 'o primeiro toque no SALVAR nao abriu a janela');
    await pg.mouse.click(16, 890);                       // no fundo escuro: fecha
    await pg.waitForTimeout(700);
    assert.equal((await MEDIR(pg)).janelas, 0, 'tocar no fundo nao fechou a janela');
    await pg.mouse.click(p.x, p.y);                      // reabre: tem de ser UMA, nunca duas
    await pg.waitForTimeout(200);
    await pg.mouse.click(p.x, p.y);
    const m = await MEDIR(pg);
    assert.equal(m.janelas, 1, 'a janela do que falta voltou a empilhar: ' + JSON.stringify(m));
    assert(m.itens >= 3, 'a janela abriu sem itens: ' + JSON.stringify(m));
    assert.equal(m.gravou, 0, 'o toque no SALVAR quebrado passou pelo bridge: ' + JSON.stringify(m));
    await pg.close();
  });

  await caso('o voltar do aparelho fecha a janela e deixa a tela das regras no lugar', async () => {
    const pg = await novo(true);
    await pg.evaluate(() => salvar());
    assert.equal((await MEDIR(pg)).janelas, 1, 'a janela nao abriu');
    const respondeu = await pg.evaluate(() => voltarEditor());
    await pg.waitForTimeout(420);
    const m = await MEDIR(pg);
    assert.equal(respondeu, true, 'o voltar nao assumiu a janela do que falta (devolveu ' + respondeu + ')');
    assert.equal(m.janelas, 0, 'o voltar nao fechou a janela do que falta: ' + JSON.stringify(m));
    assert.equal(m.telas, 1, 'o voltar levou a tela das regras junto: ' + JSON.stringify(m));
    assert.equal(m.gravou, 0, 'fechar a janela salvou o perfil: ' + JSON.stringify(m));
    await pg.close();
  });

  await caso('perfil consertado salva pelo dedo, sem janela no caminho', async () => {
    const pg = await novo(false);
    const p = await SALVAR(pg);
    await pg.mouse.click(p.x, p.y);
    assert.equal((await MEDIR(pg)).janelas, 1, 'o perfil quebrado nao abriu a lista');
    await pg.evaluate(() => {
      document.querySelectorAll('.problemas-overlay').forEach((n) => n.remove());
      atual.gatilhos = [{ tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'pp', formatos: [] }];
      atual.operadorGatilhos = 'OU';
      atual.etapas = [{ id: 'r1', nome: 'Raiz', acoes: [{ tipo: 'TEXTO', conteudo: 'oi', opcoes: [], tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [] } }], opcoes: [] }];
      atual.inicio = 'r1';
      render();
    });
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(260);
    const m = await MEDIR(pg);
    assert.equal(m.janelas, 0, 'a janela continuou na tela depois de consertar tudo: ' + JSON.stringify(m) + ' :: '
      + await pg.evaluate(() => [...document.querySelectorAll('.problemas-item')].map((x) => x.textContent.slice(0, 46)).join(' | ')));
    assert.equal(m.gravou, 1, 'o perfil consertado nao foi gravado: ' + JSON.stringify(m));
    await pg.close();
  });

  await caso('saltar para um card abre a tela das regras na pagina do perfil', async () => {
    const pg = await novo(false);
    assert.equal((await MEDIR(pg)).telas, 0, 'a tela das regras ja' + ' estava aberta antes do salto');
    await pg.evaluate(() => salvar());
    const p = await pg.evaluate(() => {
      const itens = [...document.querySelectorAll('.problemas-item')];
      const alvo = itens.find((x) => /Submenu/.test(x.textContent || ''));
      if (!alvo) throw new Error('a lista nao tem o item do card fundo: ' + itens.map((x) => x.textContent).join(' | ').slice(0, 200));
      const r = alvo.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    });
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(420);
    const m = await pg.evaluate(() => ({
      telas: document.querySelectorAll('.tela-menu').length,
      painel: document.querySelectorAll('.tela-menu .submenu-panel').length,
      rota: rotaRegras.slice(),
      foco: document.activeElement.tagName,
      dica: (document.querySelector('.erro-campo') || {}).textContent || null,
      dica_dentro_da_tela: !!(document.querySelector('.erro-campo') && document.querySelector('.erro-campo').closest('.tela-menu')),
      janelas: document.querySelectorAll('.problemas-overlay').length,
    }));
    assert.equal(m.janelas, 0, 'a janela continuou na tela: ' + JSON.stringify(m));
    assert.equal(m.telas, 1, 'o salto para um card nao abriu a tela das regras: ' + JSON.stringify(m));
    assert.deepEqual(m.rota, ['r1', 'c2', 'c3'], 'a rota nao desceu ate o card: ' + JSON.stringify(m));
    assert(m.dica && m.dica_dentro_da_tela, 'a dica nao foi pintada dentro do painel do card: ' + JSON.stringify(m));
    await pg.close();
  });

  console.log('\nJANELA DO QUE FALTA NO NAVEGADOR — ' + casos + ' casos, ' + falhas.length + ' falha(s)');
  if (falhas.length) falhas.forEach((f) => console.log('  - ' + f));
  await b.close();
  process.exit(falhas.length ? 1 : 0);
})();
