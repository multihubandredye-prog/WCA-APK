# -*- coding: utf-8 -*-
"""Prova de pixel (chromium): o que a pessoa ve' ao abrir um menu de 3 niveis.

Pedido de 10/12, 20:30: "o icone demais para ir adicionando, ele vai criando por cima do
outro e ta' ficando muito confuso". No editor antigo o submenu era desenhado DENTRO da
linha da opcao, com os campos de todos os niveis abertos ao mesmo tempo. Agora cada nivel
e' um card com nome proprio e comeca fechado -- a tela mostra o titulo de cada card, e os
campos so' aparecem quando a pessoa toca no card.

Isto aqui mede o efeito real no chromium (layout de verdade): quantos controles ficam
visiveis na tela com os cards fechados, o recuo do titulo de cada card e o que acontece
depois do toque.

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

# Monta MENU DE SERVICO -> IMÃ DE GELADEIRA -> CAMISA, cada um com uma resposta, e depois
# fecha tudo: e' o estado de quem abre o perfil guardado (blocosAbertos nasce vazio).
MONTAR = """() => {
  atual.conta = '5511999999999'; atual.dispositivo = 'd';
  atual.gatilhos[0].texto = 'pp'; atual.atendimento = true;
  atual.etapas[0].nome = 'MENU DE SERVIÇOS';
  let pai = atual.etapas[0];
  const nomes = ['IMÃ DE GELADEIRA', 'CAMISA'];
  for (const nome of nomes) {
    prepararRegras(pai);
    const o = { resposta: String(pai.opcoes.length + 1), descricao: '', destino: '', regra: pai.regras[0].id };
    pai.opcoes.push(o);
    caminhoResposta(atual, o, 'REGRA');
    pai = atual.etapas.find(x => x.id === o.destino);
    pai.nome = nome;
  }
  // fecha tudo: os cards de dentro nascem fechados para quem reabre o perfil
  [...atual.etapas].forEach(x => blocosAbertos.delete(x));
  render();
  return atual.etapas.length;
}"""

MEDIR = """() => {
  const visiveis = (x) => [...x.querySelectorAll('input,button,select,textarea')]
    .filter(n => { for (let a = n; a; a = a.parentElement) {
      if (a.hidden) return false;
      const s = getComputedStyle(a);
      if (s.display === 'none' || s.visibility === 'hidden') return false;
    } return true; }).length;
  const cards = [...document.querySelectorAll('section.card, section.branch-node')].map(s => {
    const titulo = s.querySelector('.stage-toggle h2, .stage-toggle h3');
    const corpo = s.querySelector('.stage-content');
    const aberto = !!corpo && !corpo.hidden;
    const r = titulo ? titulo.getBoundingClientRect() : null;
    return {
      titulo: titulo ? titulo.textContent : '',
      fechado: !aberto,
      // s6 o corpo: o cabecalho do card tem sempre o botao de abrir e a lixeira
      campos_visiveis: corpo ? visiveis(corpo) : 0,
      na_tela: r ? r.width > 0 : false,
      x_do_titulo: r ? Math.round(r.x) : -1,
      y_do_titulo: r ? Math.round(r.y) : -1,
      // a linha do caminho nao pode ser desenhada por cima do titulo do card
      sobrepoe_trilha: (() => {
        const b = s.querySelector(':scope > .branch-path');  // a trilha deste card, nao de um mais fundo
        if (!r || !b) return false;
        const q = b.getBoundingClientRect();
        return q.width > 0 && r.x < q.right && q.x < r.right && r.y < q.bottom && q.y < r.bottom;
      })(),
      // cabecalho do grupo de respostas: .rule-card > .stage-header > h3 (o titulo do card
      // mora em .stage-toggle, e os cards de dentro tem h3 proprio -- nao contar esses)
      rotulos_regra: [...s.querySelectorAll('.rule-card > .stage-header > h3')].map(x => x.textContent.trim()).filter(Boolean),
    };
  });
  return { cards, alturas: document.documentElement.scrollHeight };
}"""

CLICAR = """(titulo) => {
  const b = [...document.querySelectorAll('.stage-toggle')].find(x => x.textContent.trim().startsWith(titulo));
  if (!b) return false;
  b.click();
  return true;
}"""


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--png', default='')
    args = ap.parse_args()
    from playwright.sync_api import sync_playwright

    falhas = []
    with sync_playwright() as p:
        navegador = p.chromium.launch()
        contexto = navegador.new_context(viewport={'width': 390, 'height': 900})
        pagina = contexto.new_page()
        pagina.add_init_script(PONTE)
        pagina.goto('file://' + str(PAGINA))
        pagina.wait_for_timeout(500)
        pagina.evaluate("() => iniciar()")
        pagina.wait_for_timeout(300)
        # iniciar() abre o catalogo de gatilhos por cima: quem monta menu ja' passou por la
        pagina.evaluate("() => voltarEditor()")
        pagina.wait_for_timeout(300)
        quantidade = pagina.evaluate(MONTAR)
        pagina.wait_for_timeout(300)
        fechado = pagina.evaluate(MEDIR)
        print('cards montados:', quantidade)
        for c in fechado['cards']:
            print('  %-34s fechado=%s campos_visiveis=%2d x=%3d'
                  % (c['titulo'][:34], c['fechado'], c['campos_visiveis'], c['x_do_titulo']))
        print('  altura da tela fechada:', fechado['alturas'], 'px')

        if args.png:
            pathlib.Path(args.png).mkdir(parents=True, exist_ok=True)
            pagina.screenshot(path='%s/cards-fechados.png' % args.png, full_page=True)

        if quantidade != 3:
            falhas.append('deveriam existir 3 cards, vieram %s' % quantidade)
        titulos = [c['titulo'] for c in fechado['cards']]
        for esperado in ('Regra 1 · MENU DE SERVIÇOS', 'Regra 2 · IMÃ DE GELADEIRA', 'Regra 3 · CAMISA'):
            if esperado not in titulos:
                falhas.append('card sem titulo identificado: falta %r em %s' % (esperado, titulos))
        # o ponto do pedido: quem reabre o perfil ve' titulos, nao uma parede de campos
        if sum(c['campos_visiveis'] for c in fechado['cards']) > 0:
            falhas.append('com os cards fechados ha %d campos na tela'
                          % sum(c['campos_visiveis'] for c in fechado['cards']))
        for c in fechado['cards']:
            if not c['fechado']:
                falhas.append('%r deveria comecar fechado' % c['titulo'][:28])

        # abre o primeiro: os cards de dentro continuam fechados (uma linha cada)
        assert pagina.evaluate(CLICAR, 'Regra 1 · MENU'), 'o toque em Regra 1 nao funcionou'
        pagina.wait_for_timeout(300)
        raiz_aberta = pagina.evaluate(MEDIR)
        por_titulo = {c['titulo']: c for c in raiz_aberta['cards']}
        dentro = [c for t, c in por_titulo.items() if t.startswith(('Regra 2', 'Regra 3'))]
        print('  Regra 1 aberta: campos=%d | cards de dentro: %s'
              % (por_titulo['Regra 1 · MENU DE SERVIÇOS']['campos_visiveis'],
                 [(c['titulo'][:24], c['fechado'], c['campos_visiveis'], c['x_do_titulo']) for c in dentro]))
        if args.png:
            pagina.screenshot(path='%s/cards-regra1.png' % args.png, full_page=True)
        if por_titulo['Regra 1 · MENU DE SERVIÇOS']['campos_visiveis'] < 3:
            falhas.append('aberta, a Regra 1 mostra poucos campos (%d)'
                          % por_titulo['Regra 1 · MENU DE SERVIÇOS']['campos_visiveis'])
        for c in dentro:
            if not c['fechado'] or c['campos_visiveis'] > 0:
                falhas.append('%r vazou campos com o card fechado (%d visiveis)'
                              % (c['titulo'][:24], c['campos_visiveis']))
        # o card de dentro aparece como UMA LINHA; o seguinte, um nivel mais fundo, so'
        # aparece quando o pai dele abre -- e' isso que acaba com o empilhamento
        filho = [c for c in dentro if c['titulo'].startswith('Regra 2')][0]
        neto = [c for c in dentro if c['titulo'].startswith('Regra 3')][0]
        if not filho['na_tela']:
            falhas.append('Regra 2 deveria aparecer (fechada) dentro de Regra 1')
        if neto['na_tela']:
            falhas.append('Regra 3 apareceu antes de o pai dela abrir')
        print('  uma linha por card: Regra 2 visivel=%s | Regra 3 visivel=%s (esperado so'
              % (filho['na_tela'], neto['na_tela']) + ' a primeira)')

        # abre o do meio: so' ele abre; o de dentro continua uma linha
        assert pagina.evaluate(CLICAR, 'Regra 2 · IMÃ'), 'o toque em Regra 2 nao funcionou'
        pagina.wait_for_timeout(300)
        meio_aberto = {c['titulo']: c for c in pagina.evaluate(MEDIR)['cards']}
        meio = meio_aberto['Regra 2 · IMÃ DE GELADEIRA']
        fim = meio_aberto['Regra 3 · CAMISA']
        print('  Regra 2 aberta: campos=%d | Regra 3: fechado=%s campos=%d recuo x=%d'
              % (meio['campos_visiveis'], fim['fechado'], fim['campos_visiveis'], fim['x_do_titulo']))
        if args.png:
            pagina.screenshot(path='%s/cards-regra2.png' % args.png, full_page=True)
        if meio['campos_visiveis'] < 3:
            falhas.append('aberta, a Regra 2 mostra poucos campos (%d)' % meio['campos_visiveis'])
        if not fim['fechado'] or fim['campos_visiveis'] > 0:
            falhas.append('abrir a Regra 2 abriu a Regra 3 junto')
        print('  altura da pagina com tudo fechado:', fechado['alturas'], 'px')

        # 3) nome nao duplicado: "Regra N" so' existe como titulo de card, e a trilha nao
        #    e' desenhada em cima do titulo
        etapas_por_titulo = [(nome, ({x['titulo']: x for x in d['cards']} if isinstance(d, dict) and 'cards' in d else d))
                             for nome, d in [('fechado', fechado), ('regra1', raiz_aberta), ('regra2', meio_aberto)]]
        for _, etapa in etapas_por_titulo:
            for titulo, c in etapa.items():
                for rotulo in c.get('rotulos_regra', []):
                    if rotulo.startswith('Regra'):
                        falhas.append('grupo dentro do card %r se chama %r (confunde com o card)'
                                      % (titulo[:26], rotulo[:26]))
                if c['sobrepoe_trilha']:
                    falhas.append('a trilha do card %r esta' % titulo[:26] + ' por cima do titulo')
        print('  cabecalhos de grupo na tela:',
              [c['rotulos_regra'] for c in meio_aberto.values() if c['rotulos_regra']])

        navegador.close()

    if args.png:
        print('  previas em', args.png)
    for f in falhas:
        print('FALHA:', f)
    print('CARDS DO MENU — %s' % ('OK' if not falhas else '%d FALHAS' % len(falhas)))
    return 1 if falhas else 0


if __name__ == '__main__':
    sys.exit(main())
