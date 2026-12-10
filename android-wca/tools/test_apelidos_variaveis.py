# -*- coding: utf-8 -*-
"""Os apelidos mostrados na janela de variaveis batem com o que o motor aceita?

A janela lista, embaixo de cada variavel, as outras maneiras de escrever a mesma coisa
(`{name}` -> `(sender_name) (nome) (sender) (autor) (contato)`). Isso e' promessa: se o
usuario escrever o que esta na tela e o `VariaveisEvento.java` nao conhecer a palavra, o
aviso sai com `{nome}` puro no meio do texto. Entao a tabela do HTML e' conferida contra o
Java, e nao contra uma copia dela mesma.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parent.parent.parent
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/VariaveisEvento.java'
EDITOR = RAIZ / 'android-wca/app/src/main/assets/tarefas-editor.html'


def grupos_do_java():
    """{canonica: {todas as grafias}} -- o switch apelido() e os pares de procurar()."""
    texto = JAVA.read_text(encoding='utf-8')
    saida = {}
    trecho = texto[texto.index('private static String apelido(String chave)'):]
    trecho = trecho[:trecho.index('default: return chave;')]
    for aliases, canonica in re.findall(r'((?:case\s+"[a-z_]+"\s*:\s*)+)return\s+"([a-z_]+)"\s*;', trecho):
        grafias = set(re.findall(r'"([a-z_]+)"', aliases)) | {canonica}
        saida.setdefault(canonica, set()).update(grafias)
    corpo = texto[texto.index('private static String procurar('):]
    corpo = corpo[:corpo.index('String direta = fonte.valor(nome)')]
    for linha in corpo.splitlines():
        grafias = re.findall(r'nome\.equals\("([a-z_]+)"\)', linha)
        if len(grafias) >= 2:
            saida.setdefault(grafias[0], set()).update(grafias)
    return saida


def grupos_do_html():
    """[[canonica, grafia, grafia...], ...] na ordem do arquivo."""
    texto = EDITOR.read_text(encoding='utf-8')
    i = texto.index('const VARIAVEIS_GRUPOS_DE_APELIDO=[')
    bloco = texto[i:texto.index('];', i) + 2]
    return [re.findall(r"'([a-z_]+)'", interna) for interna in re.findall(r"\[([^\]]+)\]", bloco)]


def chaves_mostradas():
    """As variaveis que realmente aparecem na janela: a tabela fixa + a de atravessamento."""
    texto = EDITOR.read_text(encoding='utf-8')
    chaves = set()
    for nome in ('VARIAVEIS_DO_EVENTO', 'VARIAVEIS_CRUZADAS'):
        i = texto.index('const %s=' % nome)
        bloco = texto[i:texto.index('];', i) + 2]
        chaves |= set(re.findall(r"'([a-z_]+)'", bloco))
    return chaves


class ApelidosTest(unittest.TestCase):
    def test_as_tabelas_foram_lidas(self):
        java, js = grupos_do_java(), grupos_do_html()
        self.assertGreaterEqual(len(java), 25, 'a leitura do Java mudou de formato: %d grupos' % len(java))
        self.assertGreaterEqual(len(js), 25, 'a leitura do HTML mudou de formato: %d grupos' % len(js))

    def test_nenhum_apelido_inventado_na_tela(self):
        """Cada pares da tela tem de existir no motor, resolvendo para a mesma variavel."""
        java = grupos_do_java()
        for grupo in grupos_do_html():
            canonica, grafias = grupo[0], grupo[1:]
            self.assertIn(canonica, java, 'o grupo %s nao existe no Java' % canonica)
            aceitaveis = java[canonica] | {canonica}
            # os pares de procurar() nao passam pelo apelido(): a propria canonica vale
            for g in grafias:
                self.assertIn(g, aceitaveis, '%s nao e apelido de %s no motor' % (g, canonica))

    def test_toda_grafia_exibida_na_janela_tem_grupo(self):
        """Palavra que o motor aceita e que aparece na lista tem de mostrar os pares.

        Sem isso a tela vira um quebra-cabeca: em 10/12, 16:30 o usuario procurou onde
        sai o nome de quem enviou e nao achou, porque {name} existia sem dizer que
        {sender_name} e {nome} sao a mesma coisa.
        """
        vistas = chaves_mostradas()
        cobertas = {g for grupo in grupos_do_html() for g in grupo}
        faltando = []
        for canonica, grafias in grupos_do_java().items():
            todas = grafias | {canonica}
            if len(todas) < 2:
                continue
            for chave in todas:
                if chave in vistas and chave not in cobertas:
                    faltando.append(chave)
        self.assertFalse(faltando, 'sem linha de apelidos na janela: %s' % ', '.join(sorted(faltando)))

    def test_os_grupos_do_html_sao_iguais_aos_do_java(self):
        """O conjunto de grafias nao pode crescer nem encolher de um lado para o outro."""
        java = {c: frozenset(v | {c}) for c, v in grupos_do_java().items()}
        for grupo in grupos_do_html():
            self.assertIn(grupo[0], java, 'grupo %s nao existe no motor' % grupo[0])
            self.assertEqual(java[grupo[0]], frozenset(grupo),
                             'grupo %s divergiu do Java: tela %s / motor %s'
                             % (grupo[0], sorted(grupo), sorted(java[grupo[0]])))


if __name__ == '__main__':
    unittest.main(verbosity=2)
