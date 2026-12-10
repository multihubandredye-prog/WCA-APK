# -*- coding: utf-8 -*-
"""Prova de pixel (chromium): a linha "Mostrando 200 de 2262 avisos" fica presa no topo
ao rolar.

Pedido de 10/12, 19:13: "quando eu arrasto ele só some tambem, então deveria ter como criar
uma loja [trava] para ele ficar fixo lá na parte de cima". O CSS diz `position:sticky`
-- tools/test_lotes_recebimentos.py confere a palavra escrita; isto aqui confere o efeito,
medindo o retangulo do contador depois de a lista descer 6.000 px, com cartoes de verdade
passando por baixo.

    python3 tools/provar_contador_fixo.py
    python3 tools/provar_contador_fixo.py --png /home/user/previas-1.1.76

Sai com codigo 1 se o contador sair do topo, se ficar atras dos cartoes (z-index), ou se o
texto dele nao for o do lote. Roda na maquina -- o runner do CI nao tem chromium.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
PAGINA = (RAIZ / 'app/src/main/assets/receiver-eventos.html').resolve()

PONTE = """
window.ReceiverBridge = {
  resumo: () => JSON.stringify({escutando: true, porta: 9009, aceitos: 2262}),
  carregarMais: () => {},
  copiarOriginal: () => {},
  miniatura: () => '',
};
window.wcaTexto = (k) => k;
"""

ENCHER = """(n) => {
  const ev = (i) => ({recebido_no_apk: 1765000000000 + i,
    variaveis: {event: 'message', type_message: 'text_message', sender_name: 'Contato ' + i,
                sender_number: '55819' + (100000 + i), message_text: 'oi ' + i,
                chat_id: '55819' + (100000 + i) + '@s.whatsapp.net', is_group: 'false'},
    dados: {body: {Event: 'message', Payload: {ID: 'M' + i, From: '55819' + (100000 + i) + '@s.whatsapp.net',
                                                 Type: 'text', Message: 'oi ' + i}}}});
  mostrar(JSON.stringify({eventos: Array.from({length: n}, (_, i) => ev(i)), total: 2262, limite: n}));
  return document.querySelectorAll('#list .card').length;
}"""

MEDIR = """() => {
  const scroll = document.querySelector('.scroll'), cab = document.querySelector('.heading'),
        status = document.getElementById('status');
  const r = (e) => { const b = e.getBoundingClientRect(); return {topo: Math.round(b.top), fundo: Math.round(b.bottom)}; };
  const primeiro = document.querySelector('#list .card');
  return {
    rolado: Math.round(scroll.scrollTop),
    altura_do_scroll: Math.round(scroll.scrollHeight),
    contador: status.textContent.trim(),
    cabecalho: r(cab),
    pos_do_contador: r(status),
    primeiro_cartao: primeiro ? r(primeiro) : null,
    // "passou por cima" = um cartao VISIVEL atravessando a faixa do contador. Medir o
    // primeiro cartao da lista nao vale: depois do rolar ele esta' ha' 6.000px acima da tela.
    cartao_sobre_o_contador: (() => {
      const h = cab.getBoundingClientRect();
      for (const c of document.querySelectorAll('#list .card')) {
        const b = c.getBoundingClientRect();
        if (b.bottom > h.top + 1 && b.top < h.bottom - 1 && b.top < window.innerHeight && b.bottom > 0) {
          const no = document.elementFromPoint(Math.round(window.innerWidth / 2), Math.round((h.top + h.bottom) / 2));
          return no ? (no.closest ? !!no.closest('.card') : false) : false;
        }
      }
      return false;
    })(),
    amostra_no_meio_do_contador: (() => {
      const h = cab.getBoundingClientRect();
      const no = document.elementFromPoint(Math.round(window.innerWidth / 2), Math.round((h.top + h.bottom) / 2));
      return no ? (no.className || no.tagName || '?') : 'nenhum';
    })(),
    z_index: getComputedStyle(cab).zIndex,
    posicionamento: getComputedStyle(cab).position,
  };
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
            contexto = navegador.new_context(viewport={'width': largura, 'height': 800})
            pagina = contexto.new_page()
            pagina.add_init_script(PONTE)
            pagina.goto('file://' + str(PAGINA))
            pagina.wait_for_timeout(400)
            cartoes = pagina.evaluate(ENCHER, 200)
            pagina.wait_for_timeout(200)
            antes = pagina.evaluate(MEDIR)
            pagina.evaluate("() => { const s=document.querySelector('.scroll'); s.scrollTop=6000; }")
            pagina.wait_for_timeout(250)
            depois = pagina.evaluate(MEDIR)
            if args.png:
                pathlib.Path(args.png).mkdir(parents=True, exist_ok=True)
                pagina.screenshot(path='%s/recebimentos-%d.png' % (args.png, largura))
            print('--- %dpx ---' % largura)
            print('  cartoes na tela:', cartoes, '| contador:', depois['contador'])
            print('  rolado: %dpx | topo do cabecalho: %d -> %d | z-index: %s | %s'
                  % (depois['rolado'], antes['cabecalho']['topo'], depois['cabecalho']['topo'],
                     depois['z_index'], depois['posicionamento']))
            print('  no meio do contador:', depois['amostra_no_meio_do_contador'],
          '| cartao por cima:', depois['cartao_sobre_o_contador'])
            if depois['rolado'] < 100:
                falhas.append('%dpx: a lista nao rolou (%s)' % (largura, depois['rolado']))
            # o .scroll tem padding-top 1.6rem (~10px): sticky ancora em top:0 do container,
            # entao o contador fica a ~1rem do teto -- nao e' ele ter descido com a lista.
            if depois['cabecalho']['topo'] > 20:
                falhas.append('%dpx: o contador saiu do topo (%dpx)' % (largura, depois['cabecalho']['topo']))
            if depois['contador'] != 'Mostrando 200 de 2262 avisos':
                falhas.append('%dpx: contador errado: %r' % (largura, depois['contador']))
            if depois['posicionamento'] != 'sticky':
                falhas.append('%dpx: o cabecalho nao e sticky: %s' % (largura, depois['posicionamento']))
            if depois['cartao_sobre_o_contador']:
                falhas.append('%dpx: um cartao passou por cima do contador' % largura)
            # o ponto cai na .heading (o recipiente) ou no .count (o texto): os dois sao do
            # contador. Cartao ali em cima significaria que a rolagem passou na frente.
            if str(depois['amostra_no_meio_do_contador']) not in ('heading', 'count'):
                falhas.append('%dpx: no meio do contador tem %r' %
                              (largura, depois['amostra_no_meio_do_contador']))
            contexto.close()
        navegador.close()

    if falhas:
        print('\nFALHAS:')
        for f in falhas:
            print('  -', f)
        return 1
    print('\nCONTADOR FIXO NO TOPO — OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
