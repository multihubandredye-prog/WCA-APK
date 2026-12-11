# -*- coding: utf-8 -*-
"""Prova de pixel (chromium): a pilha de cards do submenu, como no AutoResponder.

Pedido de 10/12, 21:55: "quero que a logica de adicionar os menus seja a do AutoResponder ...
e feito em cards, nao com icone demais para ir adicionando ... um abaixo do outro, ta muito
esquisito, muito confuso". Antes disso cada nivel era desenhado DENTRO da linha da opcao com
3,6rem de recuo e havia um + por linha, um botao de grupo e o formulario do filho empilhado na
frente do pai -- no fundo da arvore sobrava meia tela.

Isto aqui mede no chromium, com layout de verdade: nada desenhado por cima de nada, um + por
card, o card de dentro fechado nao expoe campo nenhum, o recuo cresce pouco e a largura nao
desaba. tools/test_ramos_profundos_dom.cjs e tools/test_arvore_regras_dom.cjs conferem a
estrutura no jsdom; aqui e' o pixel.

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

# MENU DE SERVICO -> IMÃ DE GELADEIRA -> CAMISA, criado com os proprios botoes do editor
MONTAR = """() => {
  // a pagina abre no catalogo de gatilhos: sem fechar e sem marcar o editor como aberto, tudo
  // fica atras de um [hidden] e o getBoundingClientRect sai zero (a medida virava mentira)
  try { fecharCatalogo() } catch (e) {}
  editorAberto = true;
  atual.conta = '5511999999999'; atual.dispositivo = 'd';
  atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
  // o card da raiz comeca fechado (e' assim que quem reabre o perfil ve): abrir para medir
  blocosAbertos.add(atual.etapas[0]);
  render();
  atual.etapas[0].nome = 'MENU DE SERVIÇOS';
  const mais = () => {
    const b = [...document.querySelectorAll('[aria-label="Adicionar submenu"]')];
    b[b.length - 1].click();
  };
  mais();                                    // item 1 + card IMÃ (aberto por quem criou)
  atual.etapas[0].opcoes[0].resposta = '1';
  atual.etapas[1].nome = 'IMÃ DE GELADEIRA';
  mais();                                    // item dentro do IMÃ + card CAMISA
  atual.etapas[1].opcoes[0].resposta = '1';
  atual.etapas[2].nome = 'CAMISA';
  render();
  return { etapas: atual.etapas.length,
           botoes: document.querySelectorAll('[aria-label="Adicionar submenu"]').length };
}"""

# "menu com submenu dentro do submedao com outro sub menor": desce 20 niveis tocando sempre o
# ultimo + (que e' o do card mais fundo) e mede a pilha la embaixo.
FUNDO = """() => {
  const N = 20;
  for (let i = 0; i < N; i++) {
    const b = [...document.querySelectorAll('[aria-label="Adicionar submenu"]')];
    b[b.length - 1].click();
  }
  // abrir todo o caminho: e' assim que a pessoa ve a arvore inteira de uma vez
  for (let k = 0; k < 40; k++) {
    const fechados = [...document.querySelectorAll('.branch-node .stage-toggle')]
      .filter((x) => x.getAttribute('aria-expanded') === 'false');
    if (!fechados.length) break;
    fechados.forEach((x) => x.click());
  }
  const pilha = [...document.querySelectorAll('.submenu-card')].map((x) => {
    const r = x.getBoundingClientRect();
    return { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width) };
  });
  const visiveis = [...document.querySelectorAll('input,select,button')].filter((n) => {
    const r = n.getBoundingClientRect(); return r.width > 0 && r.height > 0 }).length;
  const painelMaisFundo = [...document.querySelectorAll('.submenu-panel')].pop();
  const r = painelMaisFundo.getBoundingClientRect();
  return { niveis: N, cards: pilha.length, profundidade: pilha,
           painel: { x: Math.round(r.x), w: Math.round(r.width) },
           larguras: pilha.map((c) => c.w), xs: pilha.map((c) => c.x), ys: pilha.map((c) => c.y),
           classes: [...document.querySelectorAll('.submenu-card')].map((c) => c.className.replace('submenu-card', '').trim() || 'cheio'),
           cadeia: (() => { const c = [...document.querySelectorAll('.submenu-card')].pop(); const s = [];
             for (let a = c; a && s.length < 12; a = a.parentElement) { const g = getComputedStyle(a);
               s.push((a.className || a.tagName).split(' ')[0] + ' pad ' + g.paddingLeft + '/' + g.paddingRight + ' mar ' + g.marginLeft + '/' + g.marginRight + ' bord ' + g.borderLeftWidth); }
             return s; })(),
           campos_visiveis: visiveis };
}"""

MEDIR = """() => {
  const visiveis = (x) => [...x.querySelectorAll('input,button,select,textarea')]
    .filter(n => { for (let a = n; a; a = a.parentElement) {
      if (a.hidden) return false;
      const s = getComputedStyle(a);
      if (s.display === 'none' || s.visibility === 'hidden') return false;
    } return true; }).length;
  const ret = (x) => { const r = x.getBoundingClientRect(); return {x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width)}; };
  const painel = document.querySelector('section.card .submenu-panel');
  // a pilha: cada filho direto do painel, na ordem em que aparecem
  const pilha = [...painel.children].map((x) => Object.assign(ret(x), {
    classe: x.className.split(' ')[0], texto: (x.textContent || '').trim().slice(0, 34) }));
  const cards = [...document.querySelectorAll('.submenu-card')].map(ret);
  const secoes = [...document.querySelectorAll('.submenu-panel')].map(x => ({
    ret: ret(x), mais: x.querySelectorAll(':scope > .submenu-head button[aria-label]').length,
    itens: x.querySelectorAll(':scope > .submenu-card').length }));
  const filho = document.querySelector('section.branch-node');
  const corpo = filho.querySelector('.stage-content');
  return {
    pilha, cards, secoes,
    filho_aberto: !corpo.hidden,
    // o cabecalho do card tem sempre o botao de abrir: contar so' o corpo do card
    campos_no_filho: visiveis(corpo),
    titulo_filho: (filho.querySelector('.stage-toggle h3') || {}).textContent,
    campo_receber: !![...document.querySelectorAll('.submenu-card label')].find(x => x.textContent.trim() === 'Receber'),
    campo_enviar: !![...document.querySelectorAll('.submenu-card label')].find(x => x.textContent.trim() === 'Enviar'),
  };
}"""

FECHAR_FILHO = """() => {
  const filho = document.querySelector('section.branch-node');
  filho.querySelector('.stage-toggle').click();
  const corpo = filho.querySelector('.stage-content');
  const visiveis = (x) => [...x.querySelectorAll('input,button,select,textarea')].filter(n => {
    for (let a = n; a; a = a.parentElement) { if (a.hidden) return false;
      const s = getComputedStyle(a); if (s.display === 'none' || s.visibility === 'hidden') return false } return true }).length;
  return { fechado: corpo.hidden, campos: visiveis(corpo) };
}"""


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
            print('  secoes:', ' | '.join('x=%d, %d botoes, %d itens' % (s['ret']['x'], s['mais'], s['itens']) for s in m['secoes']))
            fechado = pagina.evaluate(FECHAR_FILHO)
            print('  card de dentro: %r criado aberto=%s campos=%d -> tocando no titulo: fechado=%s campos=%d'
                  % (m['titulo_filho'], m['filho_aberto'], m['campos_no_filho'],
                     fechado['fechado'], fechado['campos']))
            if largura == 411:
                f = pagina.evaluate(FUNDO)
                pagina.wait_for_timeout(400)
                print('  20 niveis: %d cards | larguras %s | xs %s'
                      % (f['cards'], f['larguras'][:3] + ['...'] + f['larguras'][-2:], f['xs'][:3] + ['...'] + f['xs'][-2:]))
                print('  classes por nivel:', ','.join(f['classes']))
                print('  cadeia do mais fundo:');
                [print('    ', x) for x in f['cadeia']]
                print('  painel mais fundo: x=%d largura=%d | campos visiveis na tela: %d'
                      % (f['painel']['x'], f['painel']['w'], f['campos_visiveis']))
                if min(f['larguras']) < 180:
                    falhas.append('fundo: card estreito demais: %s' % f['larguras'])
                if any(f['ys'][i] <= f['ys'][i - 1] for i in range(1, len(f['ys']))):
                    falhas.append('fundo: cards na mesma altura (empilhados por cima)')
                if len(set(f['ys'])) != len(f['ys']):
                    falhas.append('fundo: dois cards no mesmo y')
                if f['painel']['x'] > 260:
                    falhas.append('fundo: recuo comeu a tela: x=%d' % f['painel']['x'])
            if args.png:
                pathlib.Path(args.png).mkdir(parents=True, exist_ok=True)
                pagina.screenshot(path='%s/submenu-%d.png' % (args.png, largura), full_page=True)

            if montado['etapas'] != 3:
                falhas.append('%dpx: deveriam existir 3 cards, ha %s' % (largura, montado['etapas']))
            if montado['botoes'] != 3:
                falhas.append('%dpx: um + por card, apareceram %d' % (largura, montado['botoes']))
            if not m['campo_receber'] or not m['campo_enviar']:
                falhas.append('%dpx: o item nao tem as linhas Receber/Enviar' % largura)
            # nada desenhado por cima de nada: a pilha desce
            ys = [c['y'] for c in m['pilha']]
            if any(ys[i] <= ys[i - 1] for i in range(1, len(ys))):
                falhas.append('%dpx: cards na mesma altura (empilhados): %s' % (largura, ys))
            if any(c['classe'] == 'submenu-card' and c['y'] == 0 for c in m['pilha']):
                falhas.append('%dpx: card de submenu sem tamanho' % largura)
            # criado aberto (a pessoa vai digitar nele), e FECHADO ao toque no titulo:
            # e' a pilha que nao pode virar parede de campos
            if not m['filho_aberto']:
                falhas.append('%dpx: o card criado deveria abrir para editar' % largura)
            if m['campos_no_filho'] < 3:
                falhas.append('%dpx: aberto, o card de dentro mostra %d campos' % (largura, m['campos_no_filho']))
            if not fechado['fechado']:
                falhas.append('%dpx: tocar no titulo do card de dentro nao fechou' % largura)
            elif fechado['campos'] > 0:
                falhas.append('%dpx: fechado, o card de dentro ainda mostra %d campos'
                              % (largura, fechado['campos']))
            # recuo pequeno e largura viva: era 3,6rem por nivel que estrangulava a tela
            xs = [s['ret']['x'] for s in m['secoes']]
            if any(xs[i] - xs[i - 1] > 40 for i in range(1, len(xs))):
                falhas.append('%dpx: recuo por nivel grande demais: %s' % (largura, xs))
            if min(c['w'] for c in m['cards']) < 180:
                falhas.append('%dpx: card de submenu estreito: %s' % (largura, [c['w'] for c in m['cards']]))
            # um + por secao, um botao de remover por item
            if any(s['mais'] != 1 for s in m['secoes']):
                falhas.append('%dpx: secao sem exatamente um botao +: %s'
                              % (largura, [s['mais'] for s in m['secoes']]))
        navegador.close()

    if args.png:
        print('  previas em', args.png)
    for f in falhas:
        print('FALHA:', f)
    print('SUBMENU EM PILHA — %s' % ('OK' if not falhas else '%d FALHAS' % len(falhas)))
    return 1 if falhas else 0


if __name__ == '__main__':
    sys.exit(main())
