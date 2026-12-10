# -*- coding: utf-8 -*-
"""Guarda de literais dos arquivos Kotlin.

Nao ha kotlinc no ambiente de desenvolvimento, entao a primeira compilacao acontece no CI.
Nesta versao tres erros chegaram ate' la, dois do mesmo tipo: um escape mal escrito dentro de
um literal. `removeSurrounding("\")` engole a aspas que fecharia a string e o resto da linha
vira texto; `'\\''` deixa uma aspas simples sobrando. Nem o Python nem o grep veem isso - a
linha parece normal.

O arquivo anda pelo codigo como o lexer: string comum, string tripla, bloco de comentario,
caractere com escape, interpolacao. O que ele pega e' o que o kotlinc recusa na hora. O que
ele nao pega, e nunca vai pegar: constante que nao existe, tipo inferred ambiguo - esses
continuam sendo trabalho do compilador, por isso o CI e' a prova final.
"""
import os
import unittest

RAIZ = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'java'))
ASPAS, APOS, BARRA = chr(34), chr(39), chr(92)


def varrer(linha, estado=None):
    """Percorre uma linha de Kotlin. Retorna (estado para a proxima linha, problemas).

    estados: None, 'bloco', 'triplo', 'string', 'char0' (ainda sem conteudo), 'char1'.
    """
    i, n, problemas = 0, len(linha), []
    while i < n:
        c = linha[i]
        if estado is None:
            if linha[i:i + 2] == '//':
                return None, problemas
            if linha[i:i + 2] == '/*':
                estado, i = 'bloco', i + 2
                continue
            if linha[i:i + 3] == ASPAS * 3:
                estado, i = 'triplo', i + 3
                continue
            if c == ASPAS:
                estado, i = 'string', i + 1
                continue
            if c == APOS:
                estado, i = 'char0', i + 1
                continue
            i += 1
            continue
        if estado == 'bloco':
            if linha[i:i + 2] == '*/':
                estado, i = None, i + 2
            else:
                i += 1
            continue
        if estado == 'triplo':
            if linha[i:i + 3] == ASPAS * 3:
                estado, i = None, i + 3
            else:
                i += 1
            continue
        if estado == 'string':
            if c == BARRA:
                i += 2                     # o escape come a letra seguinte
                continue
            if c == ASPAS:
                estado, i = None, i + 1
                continue
            i += 1
            continue
        if estado == 'char0':
            if c == APOS:
                problemas.append('caractere vazio (%s)' % linha[max(0, i - 2):i + 2])
                estado, i = None, i + 1
                continue
            if c == BARRA:                # \uXXXX sao seis caracteres, outros escapes dois
                largo = linha[i + 1:i + 2] == 'u'
                estado, i = 'char1', i + (6 if largo else 2)
            else:
                estado, i = 'char1', i + 1
            continue
        if estado == 'char1':
            if c == APOS:
                estado, i = None, i + 1
                continue
            problemas.append('caractere com mais de uma letra (%s)' % linha[max(0, i - 2):i + 3])
            fecha = linha.find(APOS, i)    # recupera para o resto da linha
            if fecha < 0:
                estado, i = None, n
            else:
                estado, i = None, fecha + 1
            continue
        i += 1
    if estado == 'string':
        problemas.append('string aberta e nao fechada na linha (%s)' % linha[-40:])
    elif estado in ('char0', 'char1'):
        problemas.append('caractere sem fechamento (%s)' % linha[-40:])
    return estado, problemas


def ler(caminho, binario=False):
    with open(caminho, 'rb' if binario else 'r', encoding=None if binario else 'utf-8') as f:
        return f.read()


def arquivos():
    for diretorio, _pastas, nomes in os.walk(RAIZ):
        for nome in sorted(nomes):
            if nome.endswith('.kt'):
                yield os.path.join(diretorio, nome)


def analisar(texto):
    estado, problemas = None, []
    for numero, linha in enumerate(texto.split('\n'), 1):
        estado, novos = varrer(linha, estado)
        for p in novos:
            problemas.append('%d: %s | %s' % (numero, p, linha.strip()[:70]))
    return problemas


class LiteraisKotlinTest(unittest.TestCase):
    def test_todo_codigo_fecha_seus_literais(self):
        ruim = []
        for caminho in arquivos():
            for a in analisar(ler(caminho)):
                ruim.append('%s %s' % (os.path.relpath(caminho, RAIZ), a))
        self.assertEqual([], ruim, 'literais quebrados em %d linha(s)' % len(ruim))

    # ---------------------------------------------------------------- o lint tem de doler
    def test_pega_aspas_escapada_engolindo_o_fechamento(self):
        ruim = analisar('        return achado.removeSurrounding("' + BARRA + '")')
        self.assertTrue(ruim, 'literal aberto nao pode passar')
        self.assertIn('string', ruim[0])

    def test_pega_aspas_simples_sobrando(self):
        ruim = analisar("    val x = s.trim('" + ASPAS + "', '" + BARRA + BARRA + "'" + APOS + ")")
        self.assertTrue(ruim, 'uma aspas simples sobrando nao pode passar')

    def test_pega_caractere_com_duas_letras(self):
        self.assertTrue(analisar("    val x = 'ab'"))
        self.assertTrue(analisar('    val x = ' + APOS + APOS))

    # ------------------------------------------------------------------- e nao acusar a toa
    def test_nao_acusa_o_que_o_kotlin_aceita(self):
        validos = [
            '        val a = texto.removeSurrounding("' + BARRA + ASPAS + '")',
            "        val b = s.trim('" + ASPAS + "', '" + BARRA + BARRA + "')",
            "        val c = s.trim('" + ASPAS + "')",
            '        val corpo = "{' + BARRA + ASPAS + 'ok' + BARRA + ASPAS + ': true}"',
            '        val t = """{"chave": "$valor"}"""',
            '        return "http://127.0.0.1:$p$caminho"',
            "        val d = 'a'",
            "        val e = '" + BARRA + ASPAS + "'",
            "        val f = '" + BARRA + BARRA + "'",
            '        // comentario com aspas ' + ASPAS + ' solta',
            '        /* bloco com ' + ASPAS + ' e ' + APOS + ' dentro */',
            '        val g = "nada" + ' + APOS + 'x' + APOS + ' + """multi' + ASPAS + 'linha"""',
        ]
        for linha in validos:
            self.assertEqual([], varrer(linha)[1], 'falso positivo em: %s' % linha)

    def test_string_tripla_pode_atravessar_linhas(self):
        estado = varrer('        val s = """comeca', None)[0]
        self.assertEqual('triplo', estado)
        self.assertIsNone(varrer('acaba"""', estado)[0])
        # e dentro dela aspas simples sao texto
        self.assertEqual([], varrer("nao ' fecha", 'triplo')[1])


class SemCrTest(unittest.TestCase):
    def test_arquivos_sem_quebra_windows(self):
        achados = [os.path.relpath(c, RAIZ) for c in arquivos() if b'\r' in ler(c, binario=True)]
        self.assertEqual([], achados, 'CR no fonte pode quebrar literal no kotlinc')


class NomesQueOCIConfereTest(unittest.TestCase):
    """Coisas que o lint de literais nao ve e por isso ficam presas de outra forma."""

    def setUp(self):
        self.g = os.path.join(RAIZ, 'com', 'wca', 'independente', 'tarefas', 'AgendaContatos.kt')
        self.gcode = ler(self.g)

    def test_a_constante_do_nome_e_a_que_o_sdk_tem(self):
        # `ContactsContract.Phone` e `DISPLAY_NAME_ALT` nao existem: a 1.1.69 quebrou no CI
        # por causa disso. O caminho documentado e' PhoneLookup.DISPLAY_NAME.
        self.assertIn('ContactsContract.PhoneLookup.CONTENT_FILTER_URI', self.gcode)
        self.assertIn('ContactsContract.PhoneLookup.DISPLAY_NAME', self.gcode)
        self.assertNotIn('ContactsContract.Phone.', self.gcode,
                         'contrato inexistente: o kotlinc nao passa')
        self.assertNotIn('DISPLAY_NAME_ALT', self.gcode, 'constante inventada, nao compila')

    def test_classe_do_android_usada_sozinha_tem_import(self):
        import re
        imports = set(re.findall(r'^import ([\w.]+)', self.gcode, re.M))
        faltando = []
        for classe in ('ContactsContract', 'Uri', 'ContentValues', 'Intent', 'MediaStore'):
            # so' o uso SEM prefixo (palavra solta antes do ponto) exige import
            padrao = re.compile(r'(?<![\w.])' + classe + r'\.')
            if not padrao.search(self.gcode):
                continue
            self.assertTrue(any(i.endswith('.' + classe) for i in imports),
                            '%s usado sem import em AgendaContatos' % classe)
        self.assertEqual(faltando, [])


if __name__ == '__main__':
    unittest.main(verbosity=2)
