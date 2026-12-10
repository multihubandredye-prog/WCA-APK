# -*- coding: utf-8 -*-
"""Prova de comportamento (chromium): tocar no cartao insere a variavel E fecha o aviso.

Pedido de 10/12, 18:05, com a captura da janela "Variáveis do aviso": "quando eu clicar em
uma variável ela é adicionada na caixa de texto e a tela fecha". Antes o cartao inseria e
deixava a janela na cara da pessoa, que ainda tinha que fechar a dedo para ver o texto.

Camada de pixel/comportamento: tools/test_layout_variaveis.py so le o arquivo, entao garante
que o fechar() esta escrito; isto aqui garante que ele fecha DE VERDADE -- num chromium de
verdade, com o overlay removido, o texto no campo, o foco devolvido e o reabrir funcionando.

    python3 tools/provar_insercao_fecha.py
    python3 tools/provar_insercao_fecha.py --png /tmp/insercao

Saida nao e' so "ok": mostra o que ficou na caixa e se a janela sumiu mesmo, e sai com
codigo 1 se qualquer largura falhar. Roda na maquina -- o runner do CI nao tem chromium.
"""
from __future__ import annotations

import argparse
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from playwright.sync_api import sync_playwright  # noqa: E402
from render_janela_variaveis import PONTE, EDITOR, INICIAR, PREPARAR  # noqa: E402

LARGURAS = (360, 411, 540, 701)

# Toca no cartao "{name}" (Nome de quem enviou) e no de "{number}", um de cada vez,
# reabrindo a janela no meio: e' o fluxo real de quem monta a mensagem inteira.
CLICAR_UMA = """(nome) => {
  const item = [...document.querySelectorAll('.var-item')]
      .find(b => (b.getAttribute('title') || '') === '{' + nome + '}');
  if (!item) return { erro: 'sem cartao {' + nome + '}' };
  const antes = document.querySelectorAll('textarea').length;
  item.click();
  const caixa = document.activeElement;
  // fecharJanela() anima por ~320ms e so remove o no no fim: medir na hora veria o
  // overlay ainda pendurado. quem decide se fechou e' 'esta cobrindo a tela?'.
  return {
    caixas: antes,
    foco: caixa ? (caixa.tagName || '').toLowerCase() + (caixa.type ? '#' + caixa.type : '') : 'nenhum',
    valor: (caixa && typeof caixa.value === 'string') ? caixa.value : null,
  };
}"""

# Depois da animacao: o no tem que sumir do DOM (ou estar inertico e invisivel).
ESPERAR_E_MEDIR = """() => {
  const visiveis = [...document.querySelectorAll('.var-overlay')].filter(n => {
    const s = getComputedStyle(n);
    return n.isConnected && s.opacity !== '0' && s.visibility !== 'hidden' && s.pointerEvents !== 'none';
  });
  return { no_dom: document.querySelectorAll('.var-overlay').length, cobrindo: visiveis.length };
}"""

ABRIR = """() => {
  const botao = document.querySelector('.var-linha .var-botao') || document.querySelector('.var-linha button');
  if (!botao) return 'sem botao';
  botao.click();
  const vivo = [...document.querySelectorAll('.var-overlay')].some(n => n.isConnected && !n.dataset.fechando);
  return vivo ? 'aberta' : 'nao abriu';
}"""

ESCREVER_ANTES = """() => {
  const caixa = [...document.querySelectorAll('textarea')].pop();
  if (!caixa) return 'sem textarea';
  caixa.focus();
  caixa.value = 'Oi ';
  caixa.selectionStart = caixa.selectionEnd = 3;
  if (caixa.oninput) caixa.oninput();
  else caixa.dispatchEvent(new Event('input', { bubbles: true }));
  return caixa.value;
}"""

FECHAR_COM_X = """() => {
  const botao = document.querySelector('.var-fechar');
  if (!botao) return { erro: 'sem X' };
  botao.click();
  return { overlay_restou: !!document.querySelector('.var-overlay') };
}"""


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--png', default='', help='pasta para as capturas (antes/depois do toque)')
    args = ap.parse_args()
    pasta = pathlib.Path(args.png) if args.png else None
    if pasta:
        pasta.mkdir(parents=True, exist_ok=True)

    url = 'file://' + EDITOR
    falhas = []
    with sync_playwright() as p:
        navegador = p.chromium.launch()
        for largura in LARGURAS:
            contexto = navegador.new_context(viewport={'width': largura, 'height': 800})
            pagina = contexto.new_page()
            pagina.add_init_script(PONTE)
            pagina.goto(url)
            pagina.wait_for_timeout(400)
            pagina.evaluate(INICIAR)
            pagina.wait_for_timeout(600)
            if pagina.evaluate(PREPARAR) != 'ok':
                falhas.append(f'{largura}px: nao montou a tarefa TEXTO')
                contexto.close()
                continue
            pagina.evaluate("() => document.querySelectorAll('.var-overlay').forEach(n => n.remove())")
            if pagina.evaluate(ESCREVER_ANTES) != 'Oi ':
                falhas.append(f'{largura}px: nao achei a caixa de texto')
                contexto.close()
                continue

            # O editor abre com o catalogos de gatilhos por cima: para a captura mostrar o
            # campo (e nao uma outra janela), limpo os overlays que nao sao o de variaveis.
            pagina.evaluate("""() => document.querySelectorAll('.task-picker-overlay,'
                +'.catalog-overlay,.select-overlay,.galeria-overlay,.map-overlay,'
                +'.image-view-overlay,.remove-overlay,.exit-overlay').forEach(n => n.remove())""")
            caixa = pagina.evaluate("""() => { const c = document.querySelector('textarea');
                if (!c) return null; const r = c.getBoundingClientRect();
                return { x: Math.max(0, r.left - 10), y: Math.max(0, r.top - 60),
                         width: Math.min(window.innerWidth, r.width + 20),
                         height: Math.min(window.innerHeight, r.height + 130) }; }""")
            aberta = pagina.evaluate(ABRIR)
            if aberta != 'aberta':
                falhas.append(f'{largura}px: janela nao abriu ({aberta})')
                contexto.close()
                continue
            if pasta and caixa:
                pagina.screenshot(path=str(pasta / f'1-aviso-aberto-{largura}.png'), clip=caixa)

            um = pagina.evaluate(CLICAR_UMA, 'name')
            pagina.wait_for_timeout(500)
            um['cobrindo'] = pagina.evaluate(ESPERAR_E_MEDIR)
            if pasta and caixa:
                pagina.screenshot(path=str(pasta / f'2-depois-do-toque-{largura}.png'), clip=caixa)
                # a tela inteira: o aviso sumiu de verdade, nao so do recorte
                pagina.screenshot(path=str(pasta / f'2b-tela-{largura}.png'))
            dois = {}
            if not um.get('erro'):
                # reabrir depois do fechar: o segundo toque tem que funcionar igual
                if pagina.evaluate(ABRIR) != 'aberta':
                    falhas.append(f'{largura}px: nao reabriu depois de fechar')
                else:
                    dois = pagina.evaluate(CLICAR_UMA, 'number')
                    pagina.wait_for_timeout(500)
                    dois['cobrindo'] = pagina.evaluate(ESPERAR_E_MEDIR)
            if pasta and caixa:
                pagina.screenshot(path=str(pasta / f'3-duas-variaveis-{largura}.png'), clip=caixa)

            # e o X continua fechando sem inserir nada
            pagina.evaluate(ABRIR)
            pagina.evaluate(FECHAR_COM_X)
            pagina.wait_for_timeout(500)
            tres = pagina.evaluate(ESPERAR_E_MEDIR)

            print(f'--- {largura}px ---')
            print(f'  toque em {{name}}    -> cobrindo a tela: {um.get("cobrindo")}  '
                  f'foco: {um.get("foco")}  caixa: {um.get("valor")!r}')
            print(f'  reabrir + {{number}} -> cobrindo a tela: {dois.get("cobrindo")}  '
                  f'caixa: {dois.get("valor")!r}')
            print(f'  X sem tocar em cartao -> cobrindo a tela: {tres}')

            if um.get('erro') or um.get('cobrindo', {}).get('cobrindo'):
                falhas.append(f'{largura}px: toque em {{name}} nao fechou o aviso ({um})')
            if um.get('valor') != 'Oi {name}':
                falhas.append(f'{largura}px: texto errado no campo: {um.get("valor")!r}')
            if not str(um.get('foco', '')).startswith('textarea'):
                falhas.append(f'{largura}px: o foco nao voltou para a caixa: {um.get("foco")}')
            if dois.get('erro') or dois.get('cobrindo', {}).get('cobrindo'):
                falhas.append(f'{largura}px: segunda insercao nao fecha ({dois})')
            if dois.get('valor') != 'Oi {name}{number}':
                falhas.append(f'{largura}px: reabrir perdeu texto: {dois.get("valor")!r}')
            if tres.get('cobrindo'):
                falhas.append(f'{largura}px: o X nao fechou ({tres})')
            contexto.close()
        navegador.close()

    if falhas:
        print('\nFALHAS:')
        for f in falhas:
            print('  -', f)
        return 1
    print('\nTOQUE INSERE E FECHA — OK em', ', '.join(f'{w}px' for w in LARGURAS))
    return 0


if __name__ == '__main__':
    sys.exit(main())
