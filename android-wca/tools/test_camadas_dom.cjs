/*
 * As camadas das janelas do editor (print de 12/12, 10:27).
 *
 * O relato: "quando eu tento clicar para alterar a opção de abrir um submenu para ir para menu,
 * ele tá exibindo essa opção umas 10, 15 vezes; eu tenho que voltar umas 10, 15 vezes para sair".
 *
 * A medida que confirmou: .tela-menu valia 1250 e .select-overlay 1000. A janela de escolha nascia
 * ATRAS da tela das regras, entao o toque no gatilho nao encontrava o modal (elementFromPoint
 * devolvia o proprio gatilho) e cada dedo novo punha outra copia na pilha. O voltar do aparelho
 * ainda consultava a tela antes das janelas, entao subia um card por vez enquanto a pilha ficava la.
 *
 * Roda no chromium de verdade: hit-testing, fade e Web Animations nao existem no jsdom. Sem o
 * navegador baixado o arquivo se declara pulado (exit 0) para nao virar falha falsa no harness.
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
    console.log('FALHOU', nome, '\n      ', String(e && e.message || e).split('\n')[0].slice(0, 220));
  }
}

// Monta: lista -> tela das regras -> regra nova -> dentro dela -> uma resposta criada.
// Criar regra abre o seletor de gatilhos por cima; o teste fecha tudo para ficar so' a tela.
const MONTAR = async (pg) => {
  await pg.goto(HTML);
  await pg.waitForTimeout(250);
  await pg.evaluate(() => {
    iniciar();
    atual.conta = '5511999999999'; atual.dispositivo = 'd';
    atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
    render();
    document.querySelector('.rules-gate').click();
    document.querySelector('[data-criar-regras]').click();
  });
  await pg.waitForTimeout(200);
  await pg.evaluate(() => { fecharCatalogo(); });
  await pg.waitForTimeout(250);
  await pg.evaluate(() => {
    const mais = [...document.querySelectorAll('button')].find(x => (x.textContent || '').includes('+ ADICIONAR OPÇÃO'));
    if (!mais) throw new Error('sumiu o + ADICIONAR OPÇÃO na regra nova');
    mais.click();
  });
  await pg.waitForTimeout(200);
  await pg.evaluate(() => {
    if (document.querySelector('.catalog-overlay')) fecharCatalogo();
    document.querySelectorAll('.select-overlay,.map-overlay,.remove-overlay').forEach(n => n.remove());
    janelaDeEscolha = null;
  });
  await pg.waitForTimeout(250);
};

const estado = (pg) => pg.evaluate(() => ({
  select: document.querySelectorAll('.select-overlay').length,
  mapa: document.querySelectorAll('.map-overlay').length,
  catalogo: document.querySelectorAll('.catalog-overlay').length,
  telas: document.querySelectorAll('.tela-menu').length,
  degraus: rotaRegras.length,
}));

const centroDoGatilho = (pg) => pg.evaluate(() => {
  const t = [...document.querySelectorAll('.select-trigger')].find(x => x.getAttribute('aria-label') === 'Enviar');
  if (!t) throw new Error('sumiu o gatilho do "Enviar" (sao ' +
    [...document.querySelectorAll('.select-trigger')].map(x => x.getAttribute('aria-label')).join(',') + ')');
  const r = t.getBoundingClientRect();
  return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
});

(async () => {
  // sem navegador a guarda nao mede nada: melhor gritar do que passar fingindo que rodou
  let chromium;
  try { chromium = require(PW).chromium; }
  catch (e) { console.log('SEM NAVEGADOR (playwright ausente): ' + e.message.split('\n')[0]); process.exit(1); }
  let b;
  try { b = await chromium.launch(); }
  catch (e) { console.log('SEM NAVEGADOR: ' + String(e.message).split('\n')[0].slice(0, 110)); process.exit(1); }

  const novo = async () => {
    const pg = await b.newPage({ viewport: { width: 412, height: 915 } });
    await pg.addInitScript(() => {
      window.FluxosBridge = { carregar() {}, salvar() {}, variaveisProprias: () => '', dispositivos: () => '' };
      window.confirm = () => true; window.scrollTo = () => {};
    });
    pg.on('pageerror', e => { throw new Error('a pagina quebrou: ' + String(e).slice(0, 140)); });
    await MONTAR(pg);
    return pg;
  };

  await caso('a janela de escolha fica por cima da tela das regras', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    await pg.mouse.click(p.x, p.y);
    const m = await estado(pg);
    assert.equal(m.select, 1, 'um toque fisico no gatilho nao abriu a janela: ' + JSON.stringify(m));
    const quem = await pg.evaluate(q => {
      const e = document.elementFromPoint(q.x, q.y), fundo = document.querySelector('.select-overlay');
      return { no_ponto: e ? (e.className || e.tagName) : null,
        cobre: !!(e && fundo && (e === fundo || fundo.contains(e))),
        z_select: parseInt(getComputedStyle(fundo).zIndex, 10),
        z_tela: parseInt(getComputedStyle(document.querySelector('.tela-menu')).zIndex, 10) };
    }, p);
    assert.equal(quem.cobre, true, 'o toque no gatilho nao cai no modal: ' + JSON.stringify(quem));
    assert.equal(quem.no_ponto, 'select-overlay', 'quem esta no ponto deveria ser o fundo da janela: ' + JSON.stringify(quem));
    assert(quem.z_select > quem.z_tela, 'select-overlay ' + quem.z_select + ' nao esta acima de .tela-menu ' + quem.z_tela);
    await pg.close();
  });

  await caso('tres toques no gatilho abrem UMA janela, nao tres', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(120);
    await pg.mouse.click(p.x, p.y);
    await pg.waitForTimeout(120);
    await pg.mouse.click(p.x, p.y);
    const m = await estado(pg);
    assert.equal(m.select, 1, 'tres toques empilharam janelas: ' + JSON.stringify(m));
    assert.equal(m.telas, 1, 'a tela das regras se perdeu no meio: ' + JSON.stringify(m));
    await pg.close();
  });

  await caso('tocar no fundo fecha, e sobra zero janela (e reabre depois)', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    await pg.mouse.click(p.x, p.y);
    assert.equal((await estado(pg)).select, 1, 'o primeiro toque nao abriu nada');
    await pg.mouse.click(16, 890);                                  // fora do dialogo, no fundo escuro
    await pg.waitForTimeout(900);
    const m = await estado(pg);
    assert.equal(m.select, 0, 'clicar fora deixou janela na tela: ' + JSON.stringify(m));
    assert.equal(m.telas, 1, 'clicar fora fechou a tela das regras junto: ' + JSON.stringify(m));
    await pg.mouse.click(p.x, p.y);                                 // a trava nao pode virar porta trancada
    assert.equal((await estado(pg)).select, 1, 'depois de fechar uma vez nao abre mais');
    await pg.close();
  });

  await caso('escolher o destino fecha a janela e grava o valor', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    await pg.mouse.click(p.x, p.y);
    const rotulos = await pg.evaluate(() => [...document.querySelectorAll('.select-item')].map(x => x.textContent.trim()));
    const alvo = await pg.evaluate((rs) => {
      const i = rs.findIndex(t => /menu/i.test(t) && !/submenu/i.test(t));
      const no = document.querySelectorAll('.select-item')[i >= 0 ? i : 1];
      const r = no.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2, rotulo: no.textContent.trim() };
    }, rotulos);
    await pg.mouse.click(alvo.x, alvo.y);
    await pg.waitForTimeout(900);
    const m = await estado(pg);
    assert.equal(m.select, 0, 'escolher deixou a janela pendurada: ' + JSON.stringify(m));
    const depois = await pg.evaluate(() => {
      const t = [...document.querySelectorAll('.select-trigger')].find(x => x.getAttribute('aria-label') === 'Enviar');
      return t.textContent.trim();
    });
    assert.equal(depois, alvo.rotulo, 'o gatilho nao passou a mostrar a escolha (esta "' + depois + '", escolheu "' + alvo.rotulo + '")');
    await pg.close();
  });

  await caso('o voltar do aparelho fecha a janela antes de subir de card', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    const antes = await estado(pg);
    await pg.mouse.click(p.x, p.y);
    assert.equal((await estado(pg)).select, 1, 'a janela nao abriu para o teste do voltar');
    const respondeu = await pg.evaluate(() => voltarEditor());
    await pg.waitForTimeout(900);
    const m = await estado(pg);
    assert.equal(respondeu, true, 'o voltar disse que nao havia nada a fechar');
    assert.equal(m.select, 0, 'o voltar nao fechou a janela que esta por cima: ' + JSON.stringify(m));
    assert.equal(m.telas, 1, 'o voltar fechou a tela das regras em vez da janela: ' + JSON.stringify(m));
    assert.equal(m.degraus, antes.degraus, 'o voltar subiu degraus da rota: ia para ' + antes.degraus + ', ficou ' + m.degraus);
    const foco = await pg.evaluate(() => {
      const a = document.activeElement;
      return a ? (a.className || a.tagName) : 'ninguem';
    });
    assert(/select-trigger/.test(foco), 'o voltar fechou a janela mas nao devolveu o foco ao gatilho: ' + foco);
    await pg.close();
  });

  await caso('tocar em VER MAPA tres vezes abre UM mapa, por cima da tela', async () => {
    const pg = await novo();
    const p = await centroDoGatilho(pg);
    await pg.mouse.click(p.x, p.y);
    await pg.evaluate(() => {                                       // escolhe "Ir para um menu"
      const itens = [...document.querySelectorAll('.select-item')];
      const i = itens.findIndex(x => /menu/i.test(x.textContent) && !/submenu/i.test(x.textContent));
      itens[i >= 0 ? i : 1].click();
    });
    await pg.waitForTimeout(900);
    const aberto = await pg.evaluate(() => {
      const v = () => [...document.querySelectorAll('button')].find(x => (x.textContent || '').trim() === 'VER MAPA');
      if (!v()) return 'sem o botao VER MAPA depois de escolher "Ir para um menu"';
      v().click(); v().click(); v().click();
      return null;
    });
    assert.equal(aberto, null, aberto);
    const m = await estado(pg);
    assert.equal(m.mapa, 1, 'o mapa empilhou: ' + JSON.stringify(m));
    // prova fisica: o mapa tapou o proprio botao que o abriu
    const cobre = await pg.evaluate(() => {
      const v = [...document.querySelectorAll('button')].find(x => (x.textContent || '').trim() === 'VER MAPA');
      if (!v) return { motivo: 'sumiu o VER MAPA' };
      const r = v.getBoundingClientRect();
      const e = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);
      const mapa = document.querySelector('.map-overlay');
      return { no_ponto: e ? (e.className || e.tagName) : null, cobre: !!(e && mapa && (e === mapa || mapa.contains(e))),
        z_mapa: parseInt(getComputedStyle(mapa).zIndex, 10),
        z_tela: (() => { const t = document.querySelector('.tela-menu'); return t ? parseInt(getComputedStyle(t).zIndex, 10) : -1 })() };
    });
    assert.equal(cobre.cobre, true, 'o mapa nao ficou por cima de quem o abriu: ' + JSON.stringify(cobre));
    if (cobre.z_tela >= 0) assert(cobre.z_mapa > cobre.z_tela, 'mapa ' + cobre.z_mapa + ' atras da tela ' + cobre.z_tela);
    await pg.close();
  });

  await caso('duas miniaturas tocam, uma previa de imagem abre', async () => {
    const pg = await novo();
    const pixel = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';
    const n = await pg.evaluate((url) => {
      abrirPreviaMidia(url, 'uma'); abrirPreviaMidia(url, 'outra');
      const depoisDaPrevia = document.querySelectorAll('.image-view-overlay').length;
      abrirImagemDaConsulta({ url, numero: '5511999999999' });
      return { depoisDaPrevia, depoisDaConsulta: document.querySelectorAll('.image-view-overlay').length };
    }, pixel);
    assert.equal(n.depoisDaPrevia, 1, 'cada toque numa miniatura empilhou uma previa: ' + JSON.stringify(n));
    assert.equal(n.depoisDaConsulta, 1, 'a foto da consulta virou uma segunda previa: ' + JSON.stringify(n));
    await pg.close();
  });

  await caso('a escada de camadas esta coerente no CSS', async () => {
    const pg = await b.newPage();
    await pg.goto(HTML);
    const css = await pg.evaluate(() => {
      const mapa = {};
      document.querySelectorAll('style').forEach(st => {
        st.textContent.replace(/\.(?:[a-z-]+-overlay|tela-menu)\s*\{[^}]*z-index:\s*(\d+)/g,
          (t) => { const n = t.match(/^\.([a-z-]+)/), v = t.match(/z-index:\s*(\d+)/); if (n && v) mapa['.' + n[1]] = +v[1]; return t; });
      });
      return mapa;
    });
    const precisa = ['.select-overlay', '.map-overlay', '.remove-overlay', '.task-picker-overlay',
      '.var-overlay', '.image-view-overlay', '.catalog-overlay', '.galeria-overlay', '.tela-menu'];
    precisa.forEach(c => assert(css[c] !== undefined, 'sumiu o z-index de ' + c + ': ' + JSON.stringify(css)));
    assert(css['.select-overlay'] > css['.tela-menu'], 'escolha atras da tela das regras: ' + JSON.stringify(css));
    assert(css['.select-overlay'] > css['.catalog-overlay'], 'escolha atras do catalogo');
    assert(css['.select-overlay'] > css['.galeria-overlay'], 'escolha atras da galeria');
    assert(css['.select-overlay'] > css['.var-overlay'], 'escolha atras da janela de variaveis');
    assert(css['.select-overlay'] > css['.task-picker-overlay'], 'escolha atras do seletor de tarefa');
    assert(css['.map-overlay'] > css['.tela-menu'], 'mapa atras da tela das regras');
    assert(css['.select-overlay'] > css['.var-overlay'], 'escolha atras da janela de variaveis: ' + JSON.stringify(css));
    assert(css['.select-overlay'] > css['.image-view-overlay'], 'escolha atras da previa de imagem');
    assert(css['.select-overlay'] > css['.tela-menu'], 'escolha atras da tela das regras');
    assert(css['.remove-overlay'] > css['.select-overlay'], 'a confirmacao destrutiva tem de subir por cima da escolha');
    await pg.close();
  });

  await b.close();
  console.log('\nCAMADAS DAS JANELAS DO EDITOR — ' + casos + ' casos, ' + falhas.length + ' falha(s)');
  falhas.forEach(f => console.log('  - ' + f));
  process.exit(falhas.length ? 1 : 0);
})().catch(e => { console.error('ERRO', e.message); process.exit(1); });
