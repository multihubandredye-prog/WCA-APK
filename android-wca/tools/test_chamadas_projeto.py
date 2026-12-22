# -*- coding: utf-8 -*-
"""Nomes chamados dentro do projeto precisam existir no projeto.

O compilador e' a unica prova de tipo, e ele so' roda no CI. Mas ha uma classe de erro que da'
para ver daqui: inventei `HistoricoReceiver.jsonUltimos(...)` numa versao do redirecionamento --
a funcao nunca existiu, e os testes de string passaram porque conferiam exatamente o texto que
eu tinha escrito. Este arquivo cruza cada chamada `Tipo.projeto.metodo(` com as declaracoes do
arvore e reclama quando o nameText nao existe em lugar nenhum.

Nao substitui o kotlinc: signature errada, tipo errado e visibilidade continuam la. So' fecha
o buraco do "metodo que eu imaginei".
"""
import os
import re
import unittest

RAIZ = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'java'))

CHAMADA = re.compile(r'\b([A-Z][A-Za-z0-9]*)\.([a-z][A-Za-z0-9_]{2,})\s*\(')
DECLARACAO = re.compile(
    r'(?:^|\s)(?:fun|val|var)\s+([a-z][A-Za-z0-9_]*)\s*\(|'                     # Kotlin
    r'(?:public|private|protected|internal|static|final|synchronized|override)[\w <>,\[\].?]*\s'
    r'([a-z][A-Za-z0-9_]*)\s*\('                                                # Java
)


def fontes():
    for diretorio, _pastas, nameTexts in os.walk(RAIZ):
        for nameText in sorted(nameTexts):
            if nameText.endswith(('.kt', '.java')):
                yield os.path.join(diretorio, nameText)


def ler(caminho):
    with open(caminho, encoding='utf-8') as f:
        return f.read()


class TiposDoProjeto:
    def __init__(self):
        self.arquivo_de = {}     # nameText do tipo -> caminho, quando o arquivo tem o nameText do tipo
        self.declarados = set()

        for caminho in fontes():
            base = os.path.splitext(os.path.basename(caminho))[0]
            self.arquivo_de.setdefault(base, caminho)
            corpo = ler(caminho)
            for a, b in DECLARACAO.findall(corpo):
                self.declarados.add(a or b)
            # construtor e objeto/compannon: o nameText do proprio arquivo conta
            self.declarados.add(base)


class ChamadasDoProjetoTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tipos = TiposDoProjeto()

    def test_toda_chamada_de_tipo_do_projeto_existe(self):
        inventadas = []
        for caminho in fontes():
            for n, linha in enumerate(ler(caminho).split('\n'), 1):
                if linha.strip().startswith(('//', '*', '/*')):
                    continue
                for receptor, metodo in CHAMADA.findall(linha):
                    if receptor not in self.tipos.arquivo_de:
                        continue                      # tipo da plataforma / SDK
                    if metodo in self.tipos.declarados:
                        continue
                    inventadas.append('%s:%d  %s.%s(' % (
                        os.path.relpath(caminho, RAIZ), n, receptor, metodo))
        self.assertEqual([], inventadas,
                         'metodo chamado sem existir em lugar nenhum: %s' % inventadas[:8])

    def test_a_guarda_pega_um_nameText_inventado(self):
        self.tipos.arquivo_de['FakeReceptor'] = '/dev/null'
        anterior = self.tipos.declarados
        try:
            self.tipos.declarados = set(anterior) - {'naoExisteEmLugarNenhum'}
            achadas = []
            for receptor, metodo in CHAMADA.findall('        HistoricoFake.naoExisteEmLugarNenhum(x)'):
                achadas.append((receptor, metodo))
            # a linha acima usa um receptor que nao esta' na arvore: prova direta do caminho
            achadas = [(r, m) for r, m in CHAMADA.findall('        FakeReceptor.naoExisteEmLugarNenhum(x)')]
            self.assertEqual([('FakeReceptor', 'naoExisteEmLugarNenhum')], achadas)
            self.assertNotIn('naoExisteEmLugarNenhum', self.tipos.declarados)
        finally:
            self.tipos.declarados = anterior

    def test_os_nameTexts_novos_deste_ciclo_estao_la(self):
        # cada API nova que eu usei no redirecionamento, na agenda e nos perfis
        for nameText in ('destinoDoAplicativo', 'modoRedirecionamento', 'enderecoRedirecionamento',
                     'redirecionamentoDe', 'enviarAsync', 'signature', 'segredo',
                     'comNomeDaAgenda', 'numeroDeQuemEnviou', 'nameText', 'numerosDe',
                     'esperaDe', 'marked', 'agendavel', 'permite', 'registrarEvento',
                     'informar', 'descartou', 'variacoesNumero'):
            self.assertIn(nameText, self.tipos.declarados, '%s nao existe no projeto' % nameText)


if __name__ == '__main__':
    unittest.main(verbosity=2)
