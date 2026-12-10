# -*- coding: utf-8 -*-
"""Rende o editor no chromium e mede o cartao da tarefa e a janela de variaveis.

Escrito para as duas reclamações de 10/12, 15:46:
  1. "o botao ficou desproporcional, emendado na linha da caixa de texto" -> mede a pilula,
     o espaco ate a caixa e salva um recorte para quem quiser VER;
  2. "com o teclado aberto bagunça a tela" -> simula o teclado reduzindo `visualViewport`
     (e' o que o Android faz) e confere se o cabecalho, a busca e os botoes continuam
     dentro do que esta' visivel.

Uso:  python3 tools/render_janela_variaveis.py [saida.png]
Fora da su-suite: precisa de chromium. Os testes que rodam no CI sao os de arquivo.
"""
import json
import os
import sys

BASE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
EDITOR = os.path.join(BASE, 'app', 'src', 'main', 'assets', 'tarefas-editor.html')

PONTE = "window.FluxosBridge=new Proxy({},{get:function(){return function(){return null}}});"

# Coloca o editor na tela com uma tarefa de TEXTO, pelo caminho real da interface.
INICIAR = "() => { try { iniciar(); return 'ok' } catch (e) { return 'erro: ' + e.message } }"

PREPARAR = """() => {
  const b = document.querySelector('.btn-tarefa');
  if (!b) return 'sem botao de tarefa';
  b.click();
  const alvo = [...document.querySelectorAll('.task-picker-overlay button')]
      .find(x => /^Texto(?! com)/.test((x.textContent || '').trim()));
  if (!alvo) return 'sem opcao TEXTO no seletor';
  alvo.click();
  return 'ok';
}"""

MEDIR_CARTAO = """() => {
  const linha = document.querySelector('.var-linha');
  if (!linha) return { erro: 'sem .var-linha no cartao' };
  const caixa = linha.parentElement.querySelector('textarea, input:not([type=checkbox])');
  const botao = linha.querySelector('button');
  const dica = linha.querySelector('.var-dica');
  const rl = linha.getBoundingClientRect(), rb = botao.getBoundingClientRect();
  const rc = caixa.getBoundingClientRect();
  const cs = getComputedStyle(botao);
  const cd = getComputedStyle(linha);
  return {
    linha_altura: Math.round(rl.height),
    botao_altura: Math.round(rb.height),
    botao_largura: Math.round(rb.width),
    botao_raio: cs.borderRadius,
    botao_fundo: cs.backgroundColor,
    botao_borda: cs.borderColor,
    botao_texto: botao.textContent.trim(),
    espaco_acima_da_caixa: Math.round(rc.top - rb.bottom),
    margem_da_linha: cd.marginTop + ' / ' + cd.marginBottom,
    dica: dica ? dica.textContent.trim() : null,
    alinhado_a_direita: Math.abs(rl.right - rb.right) < 2,
    dentro_da_largura: rl.left >= 0 && rl.right <= document.documentElement.clientWidth + 1,
    fonte_dica: dica ? getComputedStyle(dica).fontSize : null,
    // botao irmao do mesmo cartao: se a altura for muito diferente, esta desproporcional
    altura_botao_vizinho: (function () {
      const outro = [...document.querySelectorAll('button')].find(x => x !== botao && x.offsetParent && !x.closest('.var-linha'));
      return outro ? Math.round(outro.getBoundingClientRect().height) : null;
    })(),
    fonte_raiz: getComputedStyle(document.documentElement).fontSize
  };
}"""

ABRIR_JANELA = """() => {
  const area = document.querySelector('.var-linha');
  if (!area) return 'sem botao';
  area.querySelector('button').click();
  return !!document.querySelector('.var-dialog') ? 'aberta' : 'nao abriu';
}"""

# Teclado: visualViewport encolhe (e' o que o Android faz) e o teclado sobe.
SIMULAR_TECLADO = """(altura) => {
  // O stub precisa ser completo: falta de `width` fez a pagina calcular uma fonte raiz
  // absurda e o dialogo medir 207px -- artefato do teste, nao do layout.
  Object.defineProperty(window, 'visualViewport', {
    configurable: true,
    value: { height: altura, width: window.innerWidth, offsetTop: 0, offsetLeft: 0, scale: 1,
             pageTop: 0, pageLeft: 0, onresize: null, onscroll: null,
             addEventListener: function(){}, removeEventListener: function(){} }
  });
  encaixarJanelas();
  const overlay = document.querySelector('.var-overlay'), dialogo = document.querySelector('.var-dialog');
  const head = document.querySelector('.var-head'), busca = document.querySelector('.var-busca');
  const corpo = document.querySelector('.var-corpo'), rodape = document.querySelector('.var-rodape');
  const larguraAntes = Math.round(dialogo.getBoundingClientRect().width);
  const r = (e) => { const b = e.getBoundingClientRect(); return { topo: Math.round(b.top), fundo: Math.round(b.bottom) }; };
  const visivel = (e) => { const b = r(e); return b.topo >= -1 && b.fundo <= altura + 1; };
  const resultado = {
    altura_simulada: altura,
    largura_antes_do_teclado: larguraAntes,
    dialogo: r(dialogo),
    cabecalho_visivel: visivel(head),
    busca_visivel: visivel(busca),
    rodape_visivel: visivel(rodape),
    corpo_rola: corpo.scrollHeight > corpo.clientHeight + 1,
    itens_total: document.querySelectorAll('.var-item').length,
    itens_visiveis_na_janela: [...document.querySelectorAll('.var-item')].filter(x => {
      const b = x.getBoundingClientRect(); return b.top >= corpo.getBoundingClientRect().top - 1 && b.bottom <= altura + 1;
    }).length,
    dialogo_dentro_da_tela: dialogo.getBoundingClientRect().bottom <= altura + 1 &&
                            dialogo.getBoundingClientRect().top >= -1,
    largura_do_dialogo: Math.round(dialogo.getBoundingClientRect().width)
  };
  // tocar na busca com o teclado aberto: o campo tem de continuar visivel
  busca.focus();
  encaixarJanelas();
  resultado.busca_continua_visivel = visivel(busca);
  return resultado;
}"""

MEDIR_JANELA = """() => {
  const d = document.querySelector('.var-dialog').getBoundingClientRect();
  return { largura: Math.round(d.width), topo: Math.round(d.top), fundo: Math.round(d.bottom),
           tela: window.innerHeight,
           busca_focada: document.activeElement === document.querySelector('.var-busca') };
}"""

VOLTA_TECLADO = """() => {
  Object.defineProperty(window, 'visualViewport', {
    configurable: true,
    value: { height: window.innerHeight, width: window.innerWidth, offsetTop: 0, offsetLeft: 0, scale: 1,
             pageTop: 0, pageLeft: 0, onresize: null, onscroll: null,
             addEventListener: function(){}, removeEventListener: function(){} }
  });
  encaixarJanelas();
  const d = document.querySelector('.var-dialog').getBoundingClientRect();
  return { topo: Math.round(d.top), fundo: Math.round(d.bottom), tela: window.innerHeight };
}"""


def render(caminho_editor=EDITOR, saida=None):
    from playwright.sync_api import sync_playwright
    resultado = {}
    with sync_playwright() as pw:
        navegador = pw.chromium.launch()
        # 392x780 ~ o aparelho do usuario (701x1260 de print a ~1.8x)
        pagina = navegador.new_page(viewport={'width': 392, 'height': 780})
        pagina.add_init_script(PONTE)
        pagina.goto('file://' + caminho_editor)
        pagina.wait_for_timeout(700)
        pagina.evaluate(INICIAR)
        pagina.wait_for_timeout(800)
        resultado['preparo'] = pagina.evaluate(PREPARAR)
        pagina.wait_for_timeout(800)
        resultado['cartao'] = pagina.evaluate(MEDIR_CARTAO)
        resultado['janela'] = pagina.evaluate(ABRIR_JANELA)
        if resultado['janela'] == 'aberta':
            # `animarEntrada` da janela escala o overlay por ~0.2s: medir antes disso
            # dava largura de 207px, artefato da animacao, nao do layout.
            pagina.wait_for_timeout(500)
            resultado['sem_teclado_janela'] = pagina.evaluate(MEDIR_JANELA)
            resultado['teclado'] = pagina.evaluate(SIMULAR_TECLADO, 300)
            resultado['sem_teclado'] = pagina.evaluate(VOLTA_TECLADO)
        pagina.wait_for_timeout(450)
        if resultado['janela'] == 'aberta':
            pagina.screenshot(path=saida + '.janela.png') if saida else None
        if saida:
            alvo = pagina.query_selector('.campo-tarefa') or pagina.query_selector('main')
            (alvo or pagina).screenshot(path=saida + '.cartao.png')
        navegador.close()
    return resultado


if __name__ == '__main__':
    saida = sys.argv[1] if len(sys.argv) > 1 else '/tmp/wca'
    print(json.dumps(render(saida=saida), indent=1, ensure_ascii=False))
