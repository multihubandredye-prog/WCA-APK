# -*- coding: utf-8 -*-
"""Camada de pixel da janela de variaveis: mede estouro, alinhamento e o voltar.

Os guards de texto (tools/test_layout_variaveis.py) garantem que o CSS esta escrito certo;
esta ferramenta garante que o CSS escrito certo faz o que a tela do usuario precisa. Roda
na maquina -- o runner do CI nao tem chromium.

    python3 tools/medir_variaveis.py              # 360 / 411 / 540 / 701 px
    python3 tools/medir_variaveis.py --png /tmp/j # com capturas

Saida: por largura, quantos itens estouram a propria moldura (com o pior excesso), onde
comeca o titulo da secao e onde comeca o texto do cartao, quantos cartoes mostram os
apelidos, e o que o voltar fecha.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from playwright.sync_api import sync_playwright  # noqa: E402
from render_janela_variaveis import PONTE, EDITOR, INICIAR, PREPARAR, ABRIR_JANELA  # noqa: E402

LARGURAS = (360, 411, 540, 701)

MEDIR = r"""() => {
  const estouros = [];
  let pior = 0, exemplo = '';
  for (const it of document.querySelectorAll('.var-item')) {
    const ri = it.getBoundingClientRect();
    for (const f of it.children) {
      const sobra = f.getBoundingClientRect().right - ri.right;
      if (sobra > 0.5) { estouros.push(f.textContent.slice(0, 30));
        if (sobra > pior) { pior = sobra; exemplo = f.textContent.slice(0, 34); } }
    }
  }
  const barras = [...document.querySelectorAll('.var-item code, .var-alias')]
    .filter(n => n.scrollWidth - n.clientWidth > 0.5).length;
  const h3 = document.querySelector('.var-grupo h3');
  const alcance = document.createRange(); alcance.selectNodeContents(h3);
  const textoTitulo = alcance.getBoundingClientRect().left;
  const card = document.querySelector('.var-item');
  const dlg = document.querySelector('.var-dialog').getBoundingClientRect();
  return {
    colunas: getComputedStyle(document.querySelector('.var-grade')).gridTemplateColumns.split(' ').length,
    estouros: estouros.length, pior: Math.round(pior * 10) / 10, exemplo,
    barras_de_rolagem: barras,
    titulo_texto_esq: Math.round(textoTitulo),
    texto_cartao_esq: Math.round(card.querySelector('strong').getBoundingClientRect().left),
    borda_cartao_esq: Math.round(card.getBoundingClientRect().left),
    cartoes_com_apelido: document.querySelectorAll('.var-alias').length,
    itens: document.querySelectorAll('.var-item').length,
    janela: {esq: Math.round(dlg.left), dir: Math.round(dlg.right),
            dentro: dlg.left >= 0 && dlg.right <= innerWidth + 0.5}
  };
}"""

BUSCAR = r"""(termo) => {
  const busca = document.querySelector('.var-busca');
  busca.value = termo;
  let erro = null;
  try { busca.oninput(); } catch (e) { erro = String(e).slice(0, 70); }
  const itens = [...document.querySelectorAll('.var-item')]
    .filter(x => !x.hidden).map(x => x.querySelector('code').textContent);
  const secoes = [...document.querySelectorAll('.var-grupo')].filter(g => !g.hidden)
    .map(g => g.querySelector('h3').textContent);
  const aviso = !document.querySelector('.var-vazio').hidden;
  busca.value = ''; busca.oninput();
  return {erro, itens: itens.slice(0, 6), total: itens.length, secoes, aviso};
}"""

VOLTAR = r"""() => {
  const antes = {};
  document.querySelectorAll('.task-picker-overlay').forEach(n => { antes['task-picker-overlay'] = n; n.remove(); });
  const fundo = document.querySelector('.var-overlay');
  const r = voltarEditor();
  const marcou = !!(fundo && fundo.dataset && fundo.dataset.fechando);
  const sumiu = !document.querySelector('.var-overlay');
  // devolve a janela para a proxima medicao (fecharJanela e' animada: o node pode ainda estar la)
  if (fundo && !document.querySelector('.var-overlay')) document.body.append(fundo);
  return Promise.resolve({retornou: r, comecou_a_fechar: marcou || sumiu,
                          editor_vivo: !!document.querySelector('textarea')});
}"""

VOLTAR_COM_DE_CIMA = r"""() => {
  // fecha e reabre: fecharJanela e' animada, entao o node antigo pode ainda estar no DOM
  // marcando 'fechando' -- medir em cima dele daria falso positivo
  document.querySelectorAll('.var-overlay').forEach(n => n.remove());
  abrirJanelaVariaveis(() => document.querySelector('textarea'));
  const janela = document.querySelector('.var-overlay');
  const falso = document.createElement('div');
  falso.className = 'task-picker-overlay';            // z-index 1500, por cima dos 1400 da janela
  document.body.append(falso);
  const r = fecharOverlayMaisAlto();
  const tocada = (n) => !!(n && n.dataset && n.dataset.fechando);
  const saida = {retornou: r, de_cima_fechou: tocada(falso), janela_intacta: !tocada(janela),
                 z_da_janela: getComputedStyle(janela).zIndex, z_do_cimo: getComputedStyle(falso).zIndex};
  falso.remove();
  if (janela) fecharJanela(janela);
  return saida;
}"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--png', metavar='PREFIXO', help='grava PREFIXO-<largura>.png')
    ap.add_argument('--larguras', default=','.join(str(x) for x in LARGURAS))
    args = ap.parse_args()
    larguras = [int(x) for x in args.larguras.split(',')]
    with sync_playwright() as pw:
        navegador = pw.chromium.launch()
        for largura in larguras:
            pagina = navegador.new_page(viewport={'width': largura, 'height': 1560})
            pagina.add_init_script(PONTE)
            pagina.goto('file://' + EDITOR)
            pagina.wait_for_timeout(500)
            pagina.evaluate(INICIAR)
            pagina.wait_for_timeout(700)
            pagina.evaluate(PREPARAR)
            pagina.wait_for_timeout(700)
            pagina.evaluate(ABRIR_JANELA)
            pagina.wait_for_timeout(600)
            saida = {'largura': largura, 'medidas': pagina.evaluate(MEDIR),
                     'busca_nome': pagina.evaluate(BUSCAR, 'nome'),
                     'busca_contato': pagina.evaluate(BUSCAR, 'contato'),
                     'busca_impossivel': pagina.evaluate(BUSCAR, 'zzzz'),
                     'voltar': pagina.evaluate(VOLTAR),
                     'voltar_com_cima': pagina.evaluate(VOLTAR_COM_DE_CIMA)}
            if args.png:
                caixa = pagina.evaluate("""() => { const b = document.querySelector('.var-dialog').getBoundingClientRect();
                  return {x: Math.max(0, b.x), y: Math.max(0, b.y), width: b.width,
                          height: Math.min(innerHeight, b.height)} }""")
                pagina.evaluate("""() => { document.querySelectorAll('.var-overlay,.task-picker-overlay,'
                  +'.catalog-overlay,.select-overlay,.galeria-overlay,.map-overlay,.image-view-overlay,'
                  +'.remove-overlay,.exit-overlay').forEach(n => n.remove()); }""")
                pagina.evaluate(ABRIR_JANELA)
                pagina.wait_for_timeout(600)
                pagina.screenshot(path='%s-%d.png' % (args.png, largura), clip=caixa)
            pagina.close()
            print(json.dumps(saida, ensure_ascii=False, indent=1))
        navegador.close()
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
