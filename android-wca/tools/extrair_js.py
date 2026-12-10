# -*- coding: utf-8 -*-
"""Extrai funções e listas do HTML embarcado respeitando strings, comentários e regex.

Os testes de tela (test_encerrar_chamada_salva.py) rodam no node o código EXATO do
HTML: para isso precisam recortar `function foo(){...}` do arquivo, e um recorte por
regex quebra nos literais de string com `//`, nos comentários com aspas e nos
regex litterals. Aqui é um scanner, com a mesma regra para `{}` e `[]`.
"""
import re

_ABRE_RE = set('(,=:[!&|?{};+-*/%<>~^')


def _varredura(texto, i, abre, fecha):
    """Retorna o índice do `fecha` que balanceia o primeiro `abre` a partir de i."""
    nivel = 0
    n = len(texto)
    ultimo = ''
    while i < n:
        c = texto[i]
        if c in '"\'`':
            q, i = c, i + 1
            while i < n:
                if texto[i] == '\\':
                    i += 2
                    continue
                if texto[i] == q:
                    break
                i += 1
            i += 1
            continue
        if c == '/' and i + 1 < n and texto[i + 1] == '/':
            while i < n and texto[i] != '\n':
                i += 1
            continue
        if c == '/' and i + 1 < n and texto[i + 1] == '*':
            k = texto.find('*/', i + 2)
            i = (k if k >= 0 else n) + 2
            continue
        if c == '/' and (not ultimo or ultimo[-1] in _ABRE_RE or ultimo == 'return'):
            k = i + 1
            while k < n and texto[k] != '\n':
                if texto[k] == '\\':
                    k += 2
                    continue
                if texto[k] == '[':
                    k += 1
                    while k < n and texto[k] != ']':
                        k += 2 if texto[k] == '\\' else 1
                elif texto[k] == '/':
                    break
                k += 1
            i = k + 1
            continue
        if c == abre:
            nivel += 1
        elif c == fecha:
            nivel -= 1
            if nivel == 0:
                return i
        ultimo = ultimo + c if (c.isalnum() or c == '_') else ('' if c in ' \t\n' else c)
        i += 1
    return -1


def local(texto, nome):
    m = re.search(r'function %s\s*\(' % re.escape(nome), texto)
    return m.start() if m else -1


def funcao(texto, nome):
    """Do `function nome(` até a chave que fecha o corpo."""
    i = local(texto, nome)
    if i < 0:
        raise AssertionError('função %s não existe no arquivo' % nome)
    fim = _varredura(texto, texto.index('{', i), '{', '}')
    if fim < 0:
        raise AssertionError('corpo de %s não fechou' % nome)
    return texto[i:fim + 1]


def lista(texto, nome):
    """`const NOME = [...]` inteiro (com a declaração), para injetar no harness."""
    m = re.search(r'const %s\s*=\s*\[' % re.escape(nome), texto)
    if not m:
        raise AssertionError('const %s não existe no arquivo' % nome)
    fim = _varredura(texto, texto.index('[', m.end() - 1), '[', ']')
    if fim < 0:
        raise AssertionError('lista de %s não fechou' % nome)
    return 'const %s = %s;' % (nome, texto[texto.index('[', m.end() - 1):fim + 1])
