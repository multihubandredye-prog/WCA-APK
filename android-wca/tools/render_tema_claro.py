# -*- coding: utf-8 -*-
"""Renderiza o editor com o CSS ja' reescrito pelo tema (porta de aplicarHtml).

Prova visual do pedido "tem que alterar atraves do tema": o mesmo HTML, com o tema Pessego
(claro) aplicado pelas maos do TemaWca, e o botao VARIÁVEIS + a janela continuam no lugar e
legiveis. Uso:

    python3 tools/render_tema_claro.py pessego /tmp/claro
"""
from __future__ import annotations

import os
import re
import sys

BASE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
sys.path.insert(0, BASE)
sys.path.insert(0, os.path.join(BASE, 'tools'))
EDITOR = os.path.join(BASE, 'app', 'src', 'main', 'assets', 'tarefas-editor.html')

from test_tema_variaveis import PALETAS, TEMA, adaptar  # noqa: E402
from render_janela_variaveis import PONTE, INICIAR, PREPARAR, ABRIR_JANELA  # noqa: E402

DECL = re.compile(r"([a-zA-Z-]+)(\s*:\s*)([^;{}]+)")
CORES = re.compile(r"#[a-fA-F0-9]{3,8}\b")
BLOCO = re.compile(r"(?is)(<style[^>]*>)(.*?)(</style>)")


def aplicar_html(html, ident):
    """Mesma ordem de TemaWca.aplicarHtml: bloco de estilo -> declaracao -> cor."""
    p = PALETAS[ident]

    def dentro(bloco):
        def decl(d):
            prop = d.group(1).lower()
            is_text = prop in ('color', 'fill', 'caret-color')
            if prop == 'color-scheme':
                return d.group(1) + d.group(2) + ('light' if p['claro'] else 'dark')
            def cada(c):
                v = c.group(0)
                x = v[1:]
                if len(x) not in (3, 6, 8):
                    return v
                hex6 = ''.join(ch * 2 for ch in x) if len(x) == 3 else x[:6]
                alpha = x[6:] if len(x) == 8 else ''
                return adaptar('#' + hex6, p, texto=is_text) + alpha
            return d.group(1) + d.group(2) + CORES.sub(cada, d.group(3))
        return DECL.sub(decl, bloco.group(2))

    return BLOCO.sub(lambda b: b.group(1) + dentro(b) + b.group(3), html)


def render(ident, saida):
    from playwright.sync_api import sync_playwright
    html = aplicar_html(open(EDITOR, encoding='utf-8').read(), ident)
    caminho = '/tmp/editor_%s.html' % ident
    with open(caminho, 'w', encoding='utf-8') as f:
        f.write(html)
    resultados = {}
    with sync_playwright() as pw:
        navegador = pw.chromium.launch()
        pagina = navegador.new_page(viewport={'width': 392, 'height': 780}, device_scale_factor=3)
        pagina.add_init_script(PONTE)
        pagina.goto('file://' + caminho)
        pagina.wait_for_timeout(600)
        pagina.evaluate(INICIAR)
        pagina.wait_for_timeout(700)
        resultados['preparo'] = pagina.evaluate(PREPARAR)
        pagina.wait_for_timeout(800)
        pagina.evaluate("() => document.querySelectorAll('.catalog-overlay,.select-overlay,.task-picker-overlay')"
                        ".forEach(x=>x.remove())")
        pagina.wait_for_timeout(200)
        quadro = pagina.evaluate("""() => { const l=document.querySelector('.var-linha');
          const c=l.closest('.card'); const r=c.getBoundingClientRect();
          return {x:Math.max(0,r.x), y:Math.max(0,r.y), width:r.width, height:Math.min(780,r.height)} }""")
        pagina.screenshot(path=saida + '.cartao.png', clip=quadro)
        cores = pagina.evaluate("""() => { const b=document.querySelector('.var-linha button'), l=document.querySelector('.var-linha');
          const cs=getComputedStyle(b); return { fundo: cs.backgroundColor, borda: cs.borderColor,
            texto: cs.color, raio: cs.borderRadius, dica: getComputedStyle(l.querySelector('.var-dica')).color,
            cartao: getComputedStyle(l.closest('.card')).backgroundColor,
            pagina: getComputedStyle(document.body).backgroundColor }; }""")
        pagina.evaluate(ABRIR_JANELA)
        pagina.wait_for_timeout(700)
        pagina.screenshot(path=saida + '.janela.png')
        navegador.close()
    return cores, resultados


if __name__ == '__main__':
    ident = sys.argv[1] if len(sys.argv) > 1 else 'pessego'
    saida = sys.argv[2] if len(sys.argv) > 2 else '/tmp/' + ident
    cores, r = render(ident, saida)
    print(ident, PALETAS[ident]['nome'], '->', cores, r.get('preparo'))
    print('imagens:', saida + '.cartao.png', '/', saida + '.janela.png')
