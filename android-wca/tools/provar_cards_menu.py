# -*- coding: utf-8 -*-
"""Prova de pixel (chromium): a lista de cards curtos e a TELA de cada regra (AutoResponder).

Pedido do GIF de 11/12, 08:34: "o card vai ser clicavel ... nao e para ser tudo na tela principal,
meio que vai abrir um novo card, uma nova tela ... quando clicar no card, o card dele e para voce
clicar". No desenho antigo cada nivel era um card dentro do outro na MESMA pagina e, com 20 niveis,
sobravam 245px de largura (e 55px antes do conserto do recuo).

Mede no chromium, com layout de verdade:
  - a tela do perfil mostra cards CURTOS (altura curta, nenhum campo de edicao) e o + flutuante;
  - tocar no card abre a tela da regra, com o cabecalho de voltar, o nome e o nivel escrito;
  - nessa tela o botao de criar card de dentro e a ultima linha da lista dos cards de dentro;
  - descer 20 regras por telas mantem a mesma largura de escrita (nada e desenhado por cima);
  - voltar sobe um degrau por toque e o FAB so existe na tela de regras.

    python3 tools/provar_cards_menu.py
    python3 tools/provar_cards_menu.py --png /home/user/previas-menu
"""
from __future__ import annotations

import argparse
import pathlib
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
PAGINA = (RAIZ / 'app/src/main/assets/tarefas-editor.html').resolve()

PONTE = """
window.FluxosBridge = { carregar() {}, salvar() {}, escolherMidia() {}, miniatura() {} };
window.wcaTexto = (k) => k;
window.confirm = () => true;
window.scrollTo = () => {};
"""

# cria Regra 2 dentro da 1, Regra 3 dentro da 2, Regra 4 dentro da 3 -- tudo pelos botoes reais
SETUP = """() => {
  try { fecharCatalogo() } catch (e) {}     // a pagina abre no catalogo de gatilhos
  editorAberto = true;
  atual.conta = '5511999999999'; atual.dispositivo = 'd';
  atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
  atual.etapas[0].nome = 'MENU DE SERVIÇOS';
  render();
}"""

MONTAR = """() => {
  try { fecharCatalogo() } catch (e) {}
  editorAberto = true;
  atual.conta = '5511999999999'; atual.dispositivo = 'd';
  atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
  render();
  atual.etapas[0].nome = 'MENU DE SERVIÇOS';
  document.querySelector('.rule-row').click();          // tela da Regra 1
  const resposta = ['1', '2', '3'], nome = ['IMÃ DE GELADEIRA', 'CATÁLOGO', 'CONTATO'];
  for (let n = 0; n < 3; n++) {
    document.querySelector('.submenu-panel > [data-add-regra]').click();
    const rows = document.querySelectorAll('.submenu-panel > .rule-row');
    rows[rows.length - 1].click();                      // o card de dentro e clicavel
    const i = document.querySelector('.op-vinculo input');
    i.value = resposta[n]; i.dispatchEvent(new Event('input', { bubbles: true }));
    const c = [...document.querySelectorAll('.stage-content label')].find((x) => x.textContent.trim() === 'Nome do card').nextElementSibling;
    c.value = nome[n]; c.dispatchEvent(new Event('input', { bubbles: true }));
  }
  return { etapas: atual.etapas.length, rota: rotaRegras.length,
           linhas: document.querySelectorAll('.submenu-panel > .rule-row').length };
}"""

VISIVEIS = """(x) => [...x.querySelectorAll('input,button,select,textarea')].filter((n) => {
  for (let a = n; a; a = a.parentElement) {
    if (a.hidden) return false;
    const s = getComputedStyle(a);
    if (s.display === 'none' || s.visibility === 'hidden') return false;
  }
  return true; }).length"""

# o que a TELA atual mostra (medidas em pixel)
MEDIR = """() => {
  const visiveis = %s;
  const ret = (x) => { if (!x) return null; const r = x.getBoundingClientRect();
    return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) }; };
  const corpo = document.querySelector('section .stage-content');
  const painel = document.querySelector('.submenu-panel');
  const add = painel && painel.querySelector(':scope > [data-add-regra]');
  const linha = painel && painel.querySelector(':scope > .rule-row');
  const campo = document.querySelector('.op-vinculo input') || document.querySelector('.stage-content input');
  return {
    topo: ret(document.querySelector('.regra-topo')),
    voltar: !!document.querySelector('.btn-voltar'),
    titulo: (document.querySelector('.regra-titulo strong') || {}).textContent,
    nivel: (document.querySelector('.regra-titulo .branch-path b') || {}).textContent,
    trilha: (document.querySelector('.regra-titulo .branch-path') || {}).textContent,
    corpos: document.querySelectorAll('.stage-content').length,
    linhas: document.querySelectorAll('.rule-row').length,
    painel: ret(painel),
    add: ret(add), add_texto: add && add.textContent.trim(),
    mais: document.querySelectorAll('.submenu-panel > [data-add-regra]').length,
    add_e_ultima: !!painel && !!add && painel.lastElementChild === add,
    linha: ret(linha), linha_texto: linha && linha.textContent.replace(/\\s+/g, ' ').trim().slice(0, 60),
    card: ret(document.querySelector('section')),
    campo_receber: ret(campo), escrever: campo ? Math.round(campo.getBoundingClientRect().width) : 0,
    campos: corpo ? visiveis(corpo) : 0,
    fab: ret(document.querySelector('[data-fab-regra]')),
    rodape: ret(document.getElementById('editor-footer')),
  };
}""" % VISIVEIS

# a tela de regras (lista), antes de tocar em qualquer card
LISTA = """() => {
  const ret = (x) => { if (!x) return null; const r = x.getBoundingClientRect();
    return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) }; };
  const rows = [...document.querySelectorAll('.rule-row')];
  return {
    linhas: rows.length,
    curtos: rows.map((r) => Math.round(r.getBoundingClientRect().height)),
    nomes: rows.map((r) => r.querySelector('.rule-nome').firstChild.textContent.trim()),
    recebe: rows.map((r) => r.querySelectorAll('.rule-linha span')[0].textContent.trim()),
    envia: rows.map((r) => r.querySelectorAll('.rule-linha span')[1].textContent.trim()),
    campos: rows.reduce((s, r) => s + r.querySelectorAll('input,textarea,select').length, 0),
    corpo: document.querySelectorAll('.stage-content').length,
    fab: ret(document.querySelector('[data-fab-regra]')),
    rodape: ret(document.getElementById('editor-footer')),
    titulo: (document.querySelector('.rules-head h3') || {}).textContent,
  };
}"""

# descer 20 regras por telas: largura de escrita nao pode cair
FUNDO = """() => {
  const visiveis = %s;
  const N = 20;
  const degraus = [];
  for (let i = 0; i < N; i++) {
    document.querySelector('.submenu-panel > [data-add-regra]').click();
    const rows = document.querySelectorAll('.submenu-panel > .rule-row');
    rows[rows.length - 1].click();
    const c = document.querySelector('section');
    const campo = document.querySelector('.op-vinculo input') || document.querySelector('.stage-content input');
    degraus.push({
      w: Math.round(c.getBoundingClientRect().width),
      x: Math.round(c.getBoundingClientRect().x),
      escrever: Math.round(campo.getBoundingClientRect().width),
      corpo: document.querySelectorAll('.stage-content').length,
      mais: document.querySelectorAll('.submenu-panel > [data-add-regra]').length,
      nivel: document.querySelector('.regra-titulo .branch-path b').textContent,
      titulo: document.querySelector('.regra-titulo strong').textContent,
      campos: visiveis(document.querySelector('section .stage-content')),
    });
  }
  let degrausVoltados = 0;
  while (document.querySelector('.btn-voltar')) { document.querySelector('.btn-voltar').click(); degrausVoltados++; }
  return { degraus, voltar: degrausVoltados,
           linhas_na_lista: document.querySelectorAll('.rule-row').length,
           corpo_na_lista: document.querySelectorAll('.stage-content').length,
           etapas: atual.etapas.length, rota: rotaRegras.length };
}""" % VISIVEIS

FECHAR_TELA = """() => {
  const visiveis = %s;
  const corpo = document.querySelector('section .stage-content');
  const antes = visiveis(corpo);
  document.querySelector('section .stage-toggle').click();
  return { fechado: corpo.hidden, campos: visiveis(corpo), antes,
           titulo: document.querySelector('.regra-titulo strong').textContent };
}""" % VISIVEIS


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--png', default='')
    args = ap.parse_args()
    from playwright.sync_api import sync_playwright

    falhas = []
    with sync_playwright() as p:
        navegador = p.chromium.launch()
        for largura in (360, 411, 701):
            contexto = navegador.new_context(viewport={'width': largura, 'height': 900})
            pagina = contexto.new_page()
            pagina.add_init_script(PONTE)
            pagina.goto('file://' + str(PAGINA))
            pagina.wait_for_timeout(500)
            pagina.evaluate("() => iniciar()")
            pagina.wait_for_timeout(300)
            # A) a tela de regras, antes de mexer em qualquer coisa
            pagina.evaluate(SETUP)
            pagina.wait_for_timeout(250)
            l = pagina.evaluate(LISTA)
            print('--- %dpx ---' % largura)
            print('  lista: %r | %d card(es) curto(s) de %s px | %d campo(s) de edicao | corpo: %d'
                  % (l['titulo'], l['linhas'], l['curtos'], l['campos'], l['corpo']))
            fab = l['fab']
            print('  FAB: %s | rodape y=%s' % ('x=%d y=%d %dx%d' % (fab['x'], fab['y'], fab['w'], fab['h']) if fab else 'AUSENTE',
                  (l['rodape'] or {}).get('y')))
            if l['corpo'] or l['campos']:
                falhas.append('%dpx: a tela de regras desenhou corpo/campo de regra (%s corpos, %s campos)'
                              % (largura, l['corpo'], l['campos']))
            if l['curtos'] and max(l['curtos']) > 170:
                falhas.append('%dpx: o card da lista nao e curto: %s px' % (largura, l['curtos']))
            if not l['fab']:
                falhas.append('%dpx: a tela de regras nao tem o + flutuante' % largura)
            elif fab['h'] < 40 or abs(fab['w'] - fab['h']) > 2:
                falhas.append('%dpx: o + flutuante nao e redondo: %sx%s' % (fab['w'], fab['h']))
            elif fab['x'] + fab['w'] > largura or (l['rodape'] and fab['y'] + fab['h'] > l['rodape']['y']):
                falhas.append('%dpx: o FAB sai da tela ou encosta no rodape: y+h=%s rodape=%s'
                              % (largura, fab['y'] + fab['h'], l['rodape']['y']))
            if args.png:
                pathlib.Path(args.png).mkdir(parents=True, exist_ok=True)
                pagina.evaluate("() => scrollTo(0, 0)")
                pagina.screenshot(path='%s/lista-%d.png' % (args.png, largura))

            # B) criar regras e abrir a tela de cada uma
            montado = pagina.evaluate(MONTAR)
            pagina.wait_for_timeout(300)
            # sobe de volta ate a Regra 1: e' la que a lista de cards de dentro tem de estar
            na_raiz = pagina.evaluate("""() => { while (rotaRegras.length > 1) document.querySelector('.btn-voltar').click(); return rotaRegras.length }""")
            pagina.wait_for_timeout(250)
            m = pagina.evaluate(MEDIR)
            print('  etapas: %d | rota: %d | linhas na tela: %d'
                  % (montado['etapas'], montado['rota'], montado['linhas']))
            print('  tela: %r %s | corpo(s): %d | campos visiveis: %d | escrevendo em %dpx'
                  % (m['titulo'], m['nivel'], m['corpos'], m['campos'], m['escrever']))
            print('  card de dentro: %r' % m['linha_texto'])
            print('  + ADICIONAR REGRA: %r em x=%d y=%d %dx%d | e a ultima linha: %s'
                  % (m['add_texto'], m['add']['x'], m['add']['y'], m['add']['w'], m['add']['h'], m['add_e_ultima']))
            if montado['etapas'] != 4 or montado['rota'] != 4:
                falhas.append('%dpx: 3 cards de dentro deveriam dar 4 regras em 4 telas (%s/%s)'
                              % (largura, montado['etapas'], montado['rota']))
            if m['corpos'] != 1:
                falhas.append('%dpx: a tela mostra %s corpos de regra' % (largura, m['corpos']))
            if na_raiz != 1 or m['linhas'] != 1:
                falhas.append('%dpx: a lista de dentro nao tem um card: %s' % (largura, m['linhas']))
            if m['mais'] != 1 or not m['add_e_ultima']:
                falhas.append('%dpx: o + nao e a ultima linha da tela (%s, ultima=%s)' % (largura, m['mais'], m['add_e_ultima']))
            if not m['add']:
                falhas.append('%dpx: a tela da regra nao tem + ADICIONAR REGRA' % largura)
            elif not (m['card']['x'] - 1 <= m['add']['x'] and m['add']['x'] + m['add']['w'] <= m['card']['x'] + m['card']['w'] + 1):
                falhas.append('%dpx: o + nao esta desenhado dentro do card: add x=%s card x=%s w=%s'
                              % (largura, m['add']['x'], m['card']['x'], m['card']['w']))
            elif m['linha'] and not m['add']['y'] > m['linha']['y']:
                falhas.append('%dpx: o + aparece antes do card de dentro' % largura)
            if 'Regra 1' not in (m['titulo'] or ''):
                falhas.append('%dpx: voltar nao devolveu a Regra 1: %r (%s degraus)' % (largura, m['titulo'], na_raiz))
            if not m['linha_texto'] or 'Opção 1 · IMÃ' not in m['linha_texto']:
                falhas.append('%dpx: a linha curta nao cita a regra de dentro: %r' % (largura, m['linha_texto']))
            if m['fab']:
                falhas.append('%dpx: a tela de uma regra mostra o + flutuante da lista' % largura)
            if m['escrever'] < 260:
                falhas.append('%dpx: o campo de escrita tem %spx' % (largura, m['escrever']))
            if not m['voltar']:
                falhas.append('%dpx: a tela da regra nao tem o botao de voltar' % largura)
            if args.png:
                pagina.query_selector('section').screenshot(path='%s/tela-%d.png' % (args.png, largura))

            # C) fechar pelo titulo esconde os campos da tela
            fechado = pagina.evaluate(FECHAR_TELA)
            print('  tocando no titulo: fechado=%s campos=%d (antes %d)'
                  % (fechado['fechado'], fechado['campos'], fechado['antes']))
            if not fechado['fechado']:
                falhas.append('%dpx: tocar no titulo nao fechou a regra' % largura)
            elif fechado['campos'] > 0:
                falhas.append('%dpx: fechada, a tela ainda mostra %d campos' % (largura, fechado['campos']))

            # D) 20 niveis por telas, em 411px
            if largura == 411:
                f = pagina.evaluate(FUNDO)
                ws = [x['w'] for x in f['degraus']]
                es = [x['escrever'] for x in f['degraus']]
                print('  20 telas: larguras %s...%s | escrevendo %s...%s | corpo por tela %s | + por tela %s'
                      % (ws[:2], ws[-2:], es[:2], es[-2:],
                         sorted({x['corpo'] for x in f['degraus']}), sorted({x['mais'] for x in f['degraus']})))
                print('  titulos: %s | niveis: %s...%s' % ([x['titulo'] for x in f['degraus'][:3]],
                      f['degraus'][3]['nivel'], f['degraus'][-1]['nivel']))
                print('  voltar: %d degraus | lista: %d card(s), %d corpo(s) | etapas %d, rota %d'
                      % (f['voltar'], f['linhas_na_lista'], f['corpo_na_lista'], f['etapas'], f['rota']))
                # as 3 regras de dentro ja' tinham sido criadas na etapa B: 4 + 20 = 24
                if f['etapas'] != 24:
                    falhas.append('fundo: 20 toques deveriam dar 24 regras, deu %s' % f['etapas'])
                if f['voltar'] != 21:
                    falhas.append('fundo: o voltar subiu %s degraus de 21' % f['voltar'])
                if f['corpo_na_lista'] or f['linhas_na_lista'] != 1:
                    falhas.append('fundo: a lista nao voltou a ser lista: %s corpo(s), %s card(s)'
                                  % (f['corpo_na_lista'], f['linhas_na_lista']))
                if f['rota'] != 0:
                    falhas.append('fundo: sobrou rota de %s telas' % f['rota'])
                if any(x['corpo'] != 1 for x in f['degraus']):
                    falhas.append('fundo: alguma tela desenhou mais de um corpo')
                if any(x['mais'] != 1 for x in f['degraus']):
                    falhas.append('fundo: alguma tela sem exatamente um +')
                if min(ws) < 300:
                    falhas.append('fundo: card estreito em alguma tela: %s' % ws)
                if min(es) < 260:
                    falhas.append('fundo: escrita apertada em alguma tela: %s' % es)
                if len({x['titulo'] for x in f['degraus']}) != 20:
                    falhas.append('fundo: titulo repetido em alguma tela')
                if any(not x['campos'] for x in f['degraus']):
                    falhas.append('fundo: tela sem campo nenhum para editar')
            if args.png and largura == 411:
                pagina.evaluate("() => scrollTo(0, 0)")
                pagina.screenshot(path='%s/fundo-411.png' % args.png, full_page=True)
        navegador.close()

    if args.png:
        print('  previas em', args.png)
    for f in falhas:
        print('FALHA:', f)
    print('TELAS DE REGRA — %s' % ('OK' if not falhas else '%d FALHAS' % len(falhas)))
    return 1 if falhas else 0


if __name__ == '__main__':
    sys.exit(main())
