# -*- coding: utf-8 -*-
"""Confere o bloco novo das variaveis contra as 14 paletas do TemaWca.

O pedido do usuario (10/12, 15:46): "tem que alterar atraves do tema". Isso so' e' verdade
se o reescritor de CSS do TemaWca (aplicarHtml -> cssColor -> adaptar) tratar as cores novas
e se o resultado continuar legivel em TODA paleta, inclusive as duas claras (Claro e
Pessego). Este script porta as regras do Kotlin para Python e mede contraste WCAG.

Uso:  python3 tools/verifica_tema_variaveis.py
"""
from __future__ import annotations

import unittest

import colorsys
import pathlib
import re

TEMA = (pathlib.Path(__file__).resolve().parents[1] /
        'app/src/main/java/com/wca/independente/TemaWca.kt').read_text(encoding='utf-8')
EDITOR = (pathlib.Path(__file__).resolve().parents[1] /
          'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')

# ---- as paletas, lidas do proprio Kotlin (nao copiadas: se mudar la, muda aqui) ----
PALETAS = {}
for m in re.finditer(r'Paleta\("(\w+)","([^"]+)",cor\("(#\w{6})"\),cor\("(#\w{6})"\),cor\("(#\w{6})"\),'
                     r'cor\("(#\w{6})"\),cor\("(#\w{6})"\),cor\("(#\w{6})"\),cor\("(#\w{6})"\),cor\("(#\w{6})"\)(,true)?\)',
                     TEMA):
    ident, nome, bg, sup, interno, texto, sec, borda, acento, texto_acento, claro = m.groups()
    PALETAS[ident] = dict(nome=nome, bg=bg, superficie=sup, interno=interno, texto=texto,
                          secundario=sec, borda=borda, acento=acento, textoAcento=texto_acento,
                          claro=claro is not None)
assert len(PALETAS) == 14, len(PALETAS)


def rgb(hex_):
    h = hex_.lstrip('#')
    if len(h) == 8:
        h = h[:6]
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def hsv(cor):
    r, g, b = (c / 255 for c in cor)
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    return h * 360.0, s, v


def adaptar(original, p, texto=False):
    """Porta de TemaWca.adaptar (mesma ordem dos ramos)."""
    alvo = rgb(original)
    for chave in ('bg', 'superficie', 'interno', 'texto', 'secundario', 'borda', 'acento', 'textoAcento'):
        if alvo == rgb(p[chave]):
            return original
    h, s, v = hsv(alvo)
    if s > .45 and (h < 25 or h > 340) and v > .45:
        return original                      # aviso/erro: semantico, nao decoracao
    if v > .55 and s > .42 and 65 <= h <= 190:
        m = p['acento']
    elif texto and v < .28:
        m = p['textoAcento']
    elif texto and v > .70:
        m = p['texto']
    elif texto:
        m = p['secundario']
    elif v < .055:
        m = p['bg']
    elif v < .18:
        m = p['superficie']
    elif v < .32:
        m = p['interno']
    elif v < .55:
        m = p['borda']
    elif s < .25:
        m = p['texto']
    else:
        m = p['acento']
    return m


def luminancia(cor):
    def canal(c):
        c = c / 255.0
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = rgb(cor)
    return 0.2126 * canal(r) + 0.7152 * canal(g) + 0.0722 * canal(b)


def contraste(a, b):
    la, lb = luminancia(a), luminancia(b)
    cima, baixo = max(la, lb), min(la, lb)
    return (cima + 0.05) / (baixo + 0.05)


# ---- os pares que a janela nova mostra na tela ----
PARES = [
    ('botao VARIÁVEIS: texto sobre o fundo', '#dffaf9', '#103542', True, 4.5),
    ('dica "Toque para inserir" sobre o cartao', '#a8bdc1', '#0b202a', True, 3.0),
    ('X do fechar sobre a janela', '#dffaf9', '#0b202a', False, 3.0),
    ('titulo "Variaveis do aviso"', '#b5fb2a', '#0b202a', True, 3.0),
    ('nome da variavel no item', '#eaffda', '#07151e', True, 4.5),
    ('{chave} no item', '#9fd8dd', '#07151e', True, 3.0),
    ('item escolhido: texto sobre o verde', '#eaffda', '#1b3521', True, 4.5),
    ('contador de inseridas', '#b5fb2a', '#0b202a', True, 3.0),
]

def tabela():
    pior = 99.0
    falhas = []
    for ident, p in PALETAS.items():
        linha = []
        for nome, frente, fundo, eh_texto, minimo in PARES:
            f = adaptar(frente, p, texto=eh_texto) if ident != 'padrao' else frente
            d = adaptar(fundo, p) if ident != 'padrao' else fundo
            razao = contraste(f, d)
            pior = min(pior, razao)
            if razao < minimo:
                falhas.append('%s / %s: %.2f:1 (%s sobre %s, minimo %.1f)'
                              % (ident, nome, razao, f, d, minimo))
            linha.append('%.1f' % razao)
        print('%-9s %-16s %s' % (ident, p['nome'] + (' CLARO' if p['claro'] else ''), ' '.join(linha)))
    print('\npior contraste entre todos os pares: %.2f:1' % pior)
    for f in falhas:
        print('  FALHA -', f)
    return pior, falhas

class TemaDasVariaveisTest(unittest.TestCase):
    """As guardas do mesmo calculo: o bloco novo tem de obedecer ao tema e ficar legivel."""

    def test_as_paletas_foram_lidas_do_kotlin(self):
        self.assertEqual(len(PALETAS), 14, 'a leitura das paletas mudou: %d' % len(PALETAS))
        claras = [i for i, p in PALETAS.items() if p['claro']]
        self.assertEqual(sorted(claras), ['claro', 'pessego'],
                         'os temas claros que o usuario testa')

    def test_todo_par_fica_legivel_em_toda_paleta(self):
        pior_nome, pior = None, 99.0
        for ident, p in PALETAS.items():
            for nome, frente, fundo, eh_texto, minimo in PARES:
                f = frente if ident == 'padrao' else adaptar(frente, p, texto=eh_texto)
                d = fundo if ident == 'padrao' else adaptar(fundo, p)
                razao = contraste(f, d)
                if razao < minimo:
                    self.fail('%s / %s: %.2f:1 (%s sobre %s), minimo %.1f' % (ident, nome, razao, f, d, minimo))
                if razao < pior:
                    pior, pior_nome = razao, '%s / %s' % (ident, nome)
        self.assertGreaterEqual(pior, 4.5, 'o pior par caiu a %.2f:1 (%s)' % (pior, pior_nome))

    def test_o_botao_muda_de_cor_com_o_tema(self):
        """Se o fundo do botao nao muda, ele nao esta' indo pelo tema (pedido do usuario)."""
        visto = {}
        for ident, p in PALETAS.items():
            visto[ident] = adaptar('#103542', p)
        self.assertNotEqual(visto['padrao'], visto['claro'], 'o tema claro nao tocou no botao')
        self.assertNotEqual(visto['claro'], visto['pessego'], 'os dois temas claros sao identicos?')
        self.assertEqual(len(set(visto.values())), len(visto),
                         'alguma paleta nao altera o fundo do botao: %s' % visto)

    def test_o_X_do_fechar_tambem_vai_pelo_tema(self):
        vistos = {i: adaptar('#dffaf9', p, texto=False) for i, p in PALETAS.items()}
        self.assertEqual(len(set(vistos.values())), len(vistos), 'o traco do X ficou travado: %s' % vistos)

    def test_o_pintor_de_css_preserva_o_alpha(self):
        """Os 8 digitos das sombras (#00000055) tem de continuar 8 digitos depois do tema."""
        self.assertIn('rgb(adaptar(c,n,texto)),a)', TEMA,
                      'cssColor perdeu a guarda do alpha: as sombras viriam solidas')
        self.assertIn('prop=="color" || prop=="fill"', TEMA,
                      'aplicarHtml deixou de tratar cor de texto diferente de cor de fundo')

    def test_o_bloco_novo_esta_dentro_de_um_style(self):
        """Fora de <style> o aplicarHtml() nao reescreve: a cor ficaria presa no escuro."""
        for alvo in ('.var-linha>button{', '.var-dica{', '.var-fechar svg{'):
            self.assertLess(EDITOR.find('<style'), EDITOR.find(alvo), '%s fora do <style>' % alvo)
            self.assertLess(EDITOR.find(alvo), EDITOR.find('</style>'), '%s fora do <style>' % alvo)


if __name__ == '__main__':
    import unittest
    unittest.main(verbosity=2)
