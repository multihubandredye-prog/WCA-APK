# -*- coding: utf-8 -*-
"""Prova de pixel (chromium): o submenu aninhado dentro do card, como no AutoResponder.

Pedido de 10/12, 23:05: "quando eu clico em cima dele ele já monta outro card dentro dele, não na
tela principal ... pode ter vários submenus um dentro do outro ... os cards são todos iguais, onde
possa executar tarefa, adicionar mais submenu, mesmo que seja um submenu". Antes disso o card da
opcao era IRMAO do card da regra (dois titulos para uma coisa so) e cada nivel custava ~14px de
largura -- com 20 niveis abertos sobravam 55px para escrever.

Mede no chromium, com layout de verdade: um card por opcao, aninhado no de fora, com o Receber
dele; exatamente um + por card; fechar tocando no titulo some com os campos; a arvore de 20 niveis
continua larga o suficiente e nada e' desenhado por cima de nada.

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

MONTAR = """() => {
  // a pagina abre no catalogo de gatilhos: sem fechar isso, tudo fica atras de um [hidden] e o
  // getBoundingClientRect sai zero (a medida viraria mentira)
  try { fecharCatalogo() } catch (e) {}
  editorAberto = true;
  atual.conta = '5511999999999'; atual.dispositivo = 'd';
  atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
  blocosAbertos.add(atual.etapas[0]);
  render();
  atual.etapas[0].nome = 'MENU DE SERVIÇOS';
  const mais = () => {
    const b = [...document.querySelectorAll('[data-add-regra]')];
    b[0].click();          // o + do card mais fundo e' o primeiro: o do pai fica no fim da lista
  };
  mais();                                    // Regra 2 dentro da Regra 1
  atual.etapas[0].opcoes[0].resposta = '1';
  atual.etapas[1].nome = 'IMÃ DE GELADEIRA';
  mais();                                    // Regra 3 dentro da Regra 2
  atual.etapas[1].opcoes[0].resposta = '1';
  atual.etapas[2].nome = 'CAMISA';
  render();
  return { etapas: atual.etapas.length,
           botoes: document.querySelectorAll('[data-add-regra]').length };
}"""

VISIVEIS = """(x) => [...x.querySelectorAll('input,button,select,textarea')].filter((n) => {
  for (let a = n; a; a = a.parentElement) {
    if (a.hidden) return false;
    const s = getComputedStyle(a);
    if (s.display === 'none' || s.visibility === 'hidden') return false;
  }
  return true; }).length"""

MEDIR = """() => {
  const visiveis = %s;
  const ret = (x) => { if (!x) return null; const r = x.getBoundingClientRect(); return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) }; };
  const fab = document.querySelector('[data-fab-regra]');
  const rodape = document.getElementById('editor-footer');
  const addDoCard = (x) => { const p = x.querySelector(':scope > .stage-content > .submenu-panel'); return p && p.querySelector(':scope > [data-add-regra]'); };
  const dentro = (a, b) => !!a && !!b && a.x >= b.x - 1 && a.x + a.w <= b.x + b.w + 1 && a.y >= b.y && a.y + a.h <= b.y + b.h + 1;
  const raiz = document.querySelector('section.card');
  const painel = raiz.querySelector(':scope > .stage-content > .submenu-panel');
  const cards = [...document.querySelectorAll('section.branch-node')];
  const secoes = [...document.querySelectorAll('.submenu-panel')].map((x) => ({
    ret: ret(x),
    mais: x.querySelectorAll(':scope > [data-add-regra]').length,
    itens: x.querySelectorAll(':scope > section.branch-node').length,
    compactos: x.querySelectorAll(':scope > .submenu-card').length }));
  const filho = painel.querySelector(':scope > section.branch-node');
  const corpo = filho.querySelector(':scope > .stage-content');
  const rotulos = [...filho.querySelectorAll(':scope > .stage-content > .op-vinculo label')].map((l) => l.textContent.trim());
  return {
    pilha: [...painel.children].map((x) => Object.assign(ret(x), {
      classe: (x.className || '').split(' ')[0], texto: (x.textContent || '').trim().slice(0, 30) })),
    fab: fab ? ret(fab) : null,
    fab_rotulo: fab ? (fab.getAttribute('aria-label') || '') : '',
    rodape: rodape ? ret(rodape) : null,
    add_dentro_do_card: dentro(ret(addDoCard(raiz)), ret(raiz)),
    add_no_fim: (() => { const c = [...painel.children]; const a = addDoCard(raiz);
      return !!a && c[c.length - 1] === a; })(),
    cards: cards.map(ret),
    titulos: cards.map((x) => ((x.querySelector('.stage-toggle h3') || {}).textContent || '').trim()),
    secoes,
    card_opcao: document.querySelectorAll('.submenu-card').length,
    filho_aberto: !corpo.hidden,
    campos_no_filho: visiveis(corpo),
    vinculo: rotulos,
    receber_certo: (filho.querySelector('.op-vinculo input') || {}).value,
    titulo_filho: ((filho.querySelector('.stage-toggle h3') || {}).textContent || '').trim(),
  };
}""" % VISIVEIS

# "submenu dentro do submenu dentro do outro": 20 niveis, todos abertos
FUNDO = """() => {
  const visiveis = %s;
  const N = 20;
  for (let i = 0; i < N; i++) {
    const b = [...document.querySelectorAll('[data-add-regra]')];
    b[0].click();
  }
  for (let k = 0; k < 60; k++) {
    const fechados = [...document.querySelectorAll('.branch-node .stage-toggle')]
      .filter((x) => x.getAttribute('aria-expanded') === 'false');
    if (!fechados.length) break;
    fechados.forEach((x) => x.click());
  }
  const mede = (x) => { const r = x.getBoundingClientRect(); return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width) }; };
  const cards = [...document.querySelectorAll('section.branch-node')].map((x) => Object.assign(mede(x), {
    fundo: x.classList.contains('fundo'), raso: x.classList.contains('raso'),
    mais: x.querySelectorAll(':scope > .stage-content > .submenu-panel > [data-add-regra]').length,
    vinculo: x.querySelectorAll(':scope > .stage-content > .op-vinculo').length }));
  // a cadeia: cada card tem de morar no painel do anterior
  let degraus = 0, cur = document.querySelector('section.card .submenu-panel > section.branch-node');
  while (cur) { degraus++; cur = cur.querySelector(':scope > .stage-content > .submenu-panel > section.branch-node'); }
  const maisFundo = cards.length ? cards[cards.length - 1] : null;
  return { nodes: cards.length, degraus, larguras: cards.map((c) => c.w), xs: cards.map((c) => c.x),
           ys: cards.map((c) => c.y), fundos: cards.filter((c) => c.fundo).length,
           com_mais: cards.filter((c) => c.mais === 1).length,
           com_vinculo: cards.filter((c) => c.vinculo === 1).length,
           mais_fundo: maisFundo, campos: visiveis(document.getElementById('editor') || document.body) };
}""" % VISIVEIS

FECHAR_FILHO = """() => {
  const visiveis = %s;
  const filho = document.querySelector('section.card .submenu-panel > section.branch-node');
  filho.querySelector('.stage-toggle').click();
  const corpo = filho.querySelector(':scope > .stage-content');
  return { fechado: corpo.hidden, campos: visiveis(corpo),
           card_sumiu_da_tela: !filho.querySelector('input:not([type=checkbox])') || corpo.hidden };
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
            montado = pagina.evaluate(MONTAR)
            pagina.wait_for_timeout(300)
            m = pagina.evaluate(MEDIR)
            print('--- %dpx ---' % largura)
            print('  etapas: %d | botoes de +: %d' % (montado['etapas'], montado['botoes']))
            print('  pilha do card raiz:', ' > '.join('%s y=%d x=%d' % (c['classe'], c['y'], c['x']) for c in m['pilha']))
            print('  secoes:', ' | '.join('x=%d, %d botoes, %d cards, %d compactos'
                                          % (s['ret']['x'], s['mais'], s['itens'], s['compactos']) for s in m['secoes']))
            print('  card de dentro: %r | campos do vinculo %s Receber=%r'
                  % (m['titulo_filho'], m['vinculo'], m['receber_certo']))
            print('  + ADICIONAR REGRA dentro do card: %s | e a ultima linha: %s'
                  % (m['add_dentro_do_card'], m['add_no_fim']))
            print('  FAB: %s x=%d y=%d %dx%d | rodape y=%d' % (m['fab_rotulo'], m['fab']['x'], m['fab']['y'],
                  m['fab']['w'], m['fab']['h'], m['rodape']['y']))
            fechado = pagina.evaluate(FECHAR_FILHO)
            print('  tocando no titulo: fechado=%s campos=%d' % (fechado['fechado'], fechado['campos']))
            if largura == 411:
                f = pagina.evaluate(FUNDO)
                pagina.wait_for_timeout(400)
                print('  20 niveis: %d cards aninhados em %d degraus | larguras %s...%s | xs %s...%s'
                      % (f['nodes'], f['degraus'], f['larguras'][:3], f['larguras'][-2:], f['xs'][:3], f['xs'][-2:]))
                print('  com proprio +: %d | com campo Receber: %d | rasa a partir do 3o: %d | mais fundo x=%d w=%d'
                      % (f['com_mais'], f['com_vinculo'], f['fundos'], f['mais_fundo']['x'], f['mais_fundo']['w']))
                if f['degraus'] != f['nodes']:
                    falhas.append('fundo: ha %d cards mas a cadeia aninhada so' % (f['nodes'], f['nodes']) +
                                  ' desce %d degraus' % f['degraus'])
                if f['nodes'] < 20:
                    falhas.append('fundo: 20 toques no + deveriam dar >=20 cards, deu %s' % f['nodes'])
                if f['com_mais'] != f['nodes']:
                    falhas.append('fundo: nem todo card tem um unico + (%s de %s)' % (f['com_mais'], f['nodes']))
                if f['com_vinculo'] != f['nodes']:
                    falhas.append('fundo: nem todo card tem o proprio Receber (%s de %s)' % (f['com_vinculo'], f['nodes']))
                if min(f['larguras']) < 200:
                    falhas.append('fundo: card estreito demais: %s' % f['larguras'])
                if f['mais_fundo']['w'] < 220:
                    falhas.append('fundo: o card mais fundo tem %spx' % f['mais_fundo']['w'])
            if args.png:
                pathlib.Path(args.png).mkdir(parents=True, exist_ok=True)
                pagina.evaluate("() => scrollTo(0, 0)")
                pagina.screenshot(path='%s/submenu-%d.png' % (args.png, largura), full_page=True)

            if montado['etapas'] != 3:
                falhas.append('%dpx: deveriam existir 3 cards, ha %s' % (largura, montado['etapas']))
            if montado['botoes'] != 3:
                falhas.append('%dpx: um + por card, apareceram %d' % (largura, montado['botoes']))
            if m['card_opcao'] != 0:
                falhas.append('%dpx: voltou o card de opcao separado (%d)' % (largura, m['card_opcao']))
            if m['vinculo'] != ['Receber', 'Descrição', 'Enviar']:  # o Ir para so' aparece apontando para menu existente
                falhas.append('%dpx: o card de dentro nao tem Receber/Descricao/Enviar: %s' % (largura, m['vinculo']))
            if m['receber_certo'] != '1':
                falhas.append('%dpx: o Receber do card de dentro nao e a resposta da opcao: %r' % (largura, m['receber_certo']))
            if len(set(m['titulos'])) != len(m['titulos']):
                falhas.append('%dpx: titulo repetido na pilha: %s' % (largura, m['titulos']))
            ys = [c['y'] for c in m['pilha']]
            if any(ys[i] <= ys[i - 1] for i in range(1, len(ys))):
                falhas.append('%dpx: cards na mesma altura (empilhados por cima): %s' % (largura, ys))
            if not m['filho_aberto']:
                falhas.append('%dpx: o card criado deveria abrir para editar' % largura)
            if m['campos_no_filho'] < 3:
                falhas.append('%dpx: aberto, o card de dentro mostra %d campos' % (largura, m['campos_no_filho']))
            if not fechado['fechado']:
                falhas.append('%dpx: tocar no titulo do card de dentro nao fechou' % largura)
            elif fechado['campos'] > 0:
                falhas.append('%dpx: fechado, o card de dentro ainda mostra %d campos' % (largura, fechado['campos']))
            xs = [s['ret']['x'] for s in m['secoes']]
            if any(xs[i] - xs[i - 1] > 60 for i in range(1, len(xs))):
                falhas.append('%dpx: recuo por nivel grande demais: %s' % (largura, xs))
            if min(c['w'] for c in m['cards']) < 180:
                falhas.append('%dpx: card de regra estreito: %s' % (largura, [c['w'] for c in m['cards']]))
            if any(s['mais'] != 1 for s in m['secoes']):
                falhas.append('%dpx: secao sem exatamente um botao +: %s' % (largura, [s['mais'] for s in m['secoes']]))
            # 11/12, 07:46 (prints do AutoResponder): o criar regra de cada card fica DENTRO do
            # card, no fim da lista; o unico botao fora dos cards e' o FAB redondo do canto.
            if not m['add_dentro_do_card']:
                falhas.append('%dpx: o + ADICIONAR REGRA nao esta desenhado dentro do card' % largura)
            if not m['add_no_fim']:
                falhas.append('%dpx: o + nao e a ultima linha da pilha de cards do card' % largura)
            if not m['fab']:
                falhas.append('%dpx: sumiu o botao flutuante de regra' % largura)
            else:
                fab, rod = m['fab'], m['rodape']
                if fab['w'] < 40 or abs(fab['w'] - fab['h']) > 2:
                    falhas.append('%dpx: o FAB nao e redondo: %sx%s' % (fab['w'], fab['h']))
                if fab['x'] + fab['w'] > largura or fab['x'] < 0:
                    falhas.append('%dpx: o FAB saiu da tela: x=%s w=%s' % (fab['x'], fab['w']))
                if rod and fab['y'] + fab['h'] > rod['y']:
                    falhas.append('%dpx: o FAB encosta no rodape de SALVAR: fab.y+h=%s rodape.y=%s'
                                  % (fab['y'] + fab['h'], rod['y']))
                if m['fab_rotulo'] != 'Adicionar regra':
                    falhas.append('%dpx: o FAB esta sem nome acessivel: %r' % (largura, m['fab_rotulo']))
        navegador.close()

    if args.png:
        print('  previas em', args.png)
    for f in falhas:
        print('FALHA:', f)
    print('SUBMENU ANINHADO — %s' % ('OK' if not falhas else '%d FALHAS' % len(falhas)))
    return 1 if falhas else 0


if __name__ == '__main__':
    sys.exit(main())
