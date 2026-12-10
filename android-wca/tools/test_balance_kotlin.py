# -*- coding: utf-8 -*-
"""Chaves e parenteses do Kotlin/Java, no arquivo inteiro.

A guarda de literais (test_sintaxe_kotlin.py) olha linha por linha: ela ve string que nao
fecha, mas nao ve funcao que nao fecha. Motivo real para este arquivo existir: numa edicao
desta versao a funcao itens() de NovidadesAtualizacao ficou sem fechar e o template html()
continuava perfeito -- a sonda de layout le justamente o html(), entao ela passou. So' o
balanco do arquivo inteiro acusa, e isso estava reservado para o CI.

Para contar chaves de verdade o lexer precisa atravessar o arquivo sabendo que:
  - string tripla e' texto, inclusive aspas e chaves de JSON la dentro;
  - comentario de bloco aninha em Kotlin (/* assim /* pode */ terminar */);
  - interpolacao ${...} e' CODIGO dentro da string: as chaves dela contam, e pode haver
    outra string la dentro.
"""
import os
import unittest

RAIZ = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'java'))
ASPAS, QUEBRA, BARRA = chr(34), chr(39), chr(92)


def _corda(texto, i, saida):
    """i na aspas de abertura de string simples. Emite o miolo de ${...} como codigo."""
    n = len(texto)
    i += 1
    while i < n:
        c = texto[i]
        if c == BARRA:
            i += 2
            continue
        if c == ASPAS:
            return i + 1
        if c == '$' and texto[i + 1:i + 2] == '{':
            saida.append('{')
            i = _bloco(texto, i + 2, saida)
            continue
        i += 1
    return n


def _caractere(texto, i):
    """i na aspas simples de abertura de um caractere."""
    n = len(texto)
    i += 1
    while i < n:
        if texto[i] == BARRA:
            i += 2
            continue
        if texto[i] == QUEBRA:
            return i + 1
        i += 1
    return n


def _bloco(texto, i, saida, raiz=False, fundo=0):
    """Anda pelo codigo.

    `fundo` conta as chaves abertas depois de entrar. Numa interpolacao pode haver lambda com
    chave propria -- "${a.map { "${it}" }}" -- entao o } que fecha a interpolacao e' o que zera
    o contador, nao o primeiro que aparece.
    """
    n = len(texto)
    while i < n:
        c = texto[i]
        t2, t3 = texto[i:i + 2], texto[i:i + 3]
        if t3 == ASPAS * 3:
            j = texto.find(ASPAS * 3, i + 3)
            i = n if j < 0 else j + 3
            continue
        if t2 == '//':
            j = texto.find(chr(10), i)
            i = n if j < 0 else j
            continue
        if t2 == '/*':
            fundo, i = 1, i + 2
            while i < n and fundo:
                if texto[i:i + 2] == '/*':
                    fundo, i = fundo + 1, i + 2
                elif texto[i:i + 2] == '*/':
                    fundo, i = fundo - 1, i + 2
                else:
                    i += 1
            continue
        if c == ASPAS:
            i = _corda(texto, i, saida)
            continue
        if c == QUEBRA:
            i = _caractere(texto, i)
            continue
        if c == '{':
            saida.append(c)
            fundo += 1
            i += 1
            continue
        if c in ')}':
            saida.append(c)
            i += 1
            if c == '}':
                if not raiz and fundo == 0:
                    return i
                fundo -= 1
            continue
        saida.append(c)
        i += 1
    return i


def despir(texto):
    """So' o que e' codigo: sem strings, sem comentarios, com as chaves de ${...} incluidas."""
    saida = []
    _bloco(texto, 0, saida, raiz=True)
    return ''.join(saida)


def saldo(codigo):
    """None se esta tudo balanceado; senao, uma frase dizendo o que sobrou."""
    fundo = []
    for c in codigo:
        if c in '{(':
            fundo.append(c)
        elif c == '}':
            if not fundo or fundo[-1] != '{':
                return 'chave fechando sem par (abertos: %d)' % len(fundo)
            fundo.pop()
        elif c == ')':
            if not fundo or fundo[-1] != '(':
                return 'parentese fechando sem par (abertos: %d)' % len(fundo)
            fundo.pop()
    if fundo:
        return '%d abre(s) sem fechamento (%s)' % (len(fundo), ''.join(fundo[-4:]))
    return None


def arquivos():
    for diretorio, _pastas, nomes in os.walk(RAIZ):
        for nome in sorted(nomes):
            if nome.endswith(('.kt', '.java')):
                yield os.path.join(diretorio, nome)


def ler(caminho):
    with open(caminho, encoding='utf-8') as f:
        return f.read()


class BalanceamentoTest(unittest.TestCase):
    def test_todos_os_arquivos_estao_balanceados(self):
        ruim = []
        for caminho in arquivos():
            erro = saldo(despir(ler(caminho)))
            if erro:
                ruim.append('%s: %s' % (os.path.relpath(caminho, RAIZ), erro))
        self.assertEqual([], ruim, 'balanceamento errado em %d arquivo(s)' % len(ruim))

    # ------------------------------------------------------------ o lexer tem de acertar
    def test_string_e_comentario_nao_contam(self):
        for trecho in [
            'val s = "ab{c"',
            'val t = """{"chave": {"""',
            'val u = "}" + "}"',
            '/* { { */ val x = 1',
            '/* a /* b */ c */',
            'val v = "}" // {\nval w = 1',
            "val c = '" + chr(123) + "'",
            'val e = "/* { */"',
        ]:
            self.assertIsNone(saldo(despir(trecho)), 'falso alarme em: %r' % trecho)

    def test_interpolacao_conta_como_codigo(self):
        self.assertIsNone(saldo(despir('val x = "${a}"')))
        self.assertIsNone(saldo(despir('val y = "${if (a) "{ }" else ""}"')))
        self.assertIsNone(saldo(despir('val w = "x ${a} y ${b} z"')))
        self.assertIsNone(saldo(despir('val z = "${lista.joinToString("") { "<li>" }}"')))
        # chave de interpolacao aberta dentro da string desbalanceia o arquivo
        self.assertIsNotNone(saldo(despir('val q = "${a" + "b"}')))

    def test_pega_os_erros_de_verdade(self):
        # chave faltando ou sobrando: isso o balanco ve
        self.assertIsNotNone(saldo(despir('fun a() { if (b) { c() } }\n}\n')))
        self.assertIsNotNone(saldo(despir('fun a() { b( } ) }')))
        self.assertIsNotNone(saldo(despir('fun a() { return lista.map { it }')))
        self.assertIsNone(saldo(despir('fun a() { return listOf(1).map { it } }')))

    def test_o_balanco_nao_ve_troca_de_ordem__e_a_guarda_e_estrutural(self):
        # O erro real desta versao (itens() sem fechar, a funcao de baixo por dentro dela e
        # uma chave sobrando no fim) tem contagem PAR: nenhuma contagem de chave acusa. Essa
        # forma tem guarda estrutural em test_layout_novidades.py, no caso
        # test_a_funcao_itens_continua_fechada -- ali a ordem das chaves do trecho importa.
        par = ('    fun itens(): String {\n        return lista.joinToString("") { n ->\n'
               '            "<li>$n</li>"\n        }\n\n    fun outra(): String = ""\n    }\n')
        self.assertIsNone(saldo(despir(par)), 'se um dia o saldo pegar isso, apague este teste')

    def test_a_janela_de_novidades_em_especial(self):
        # o arquivo que eu quebrei: confere direto, para o alarme nao ficar so' no geral
        caminho = os.path.join(RAIZ, 'com', 'wca', 'independente', 'NovidadesAtualizacao.kt')
        self.assertIsNone(saldo(despir(ler(caminho))), 'NovidadesAtualizacao.kt desbalanceado')


if __name__ == '__main__':
    unittest.main(verbosity=2)
