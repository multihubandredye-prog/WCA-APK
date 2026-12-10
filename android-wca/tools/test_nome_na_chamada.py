# -*- coding: utf-8 -*-
"""Prova executada: `{name}` numa chamada encerrada sai o nome da agenda.

O pedido de 10/12, 17:05 foi "quando alguém liga pra mim, dá pra usar variável de nome num
perfil que responde depois que a chamada foi encerrada?". A resposta não pode ser opinião:
este teste compila o `ParserTasker` + `VariaveisEvento` de verdade e roda a cadeia inteira do
aplicativo (registro -> variáveis -> fonte com reserva da agenda -> aplicar no texto), com o
mesmo corpo de aviso que a API manda em call.offer / call.terminate.

Precisa de JDK e do org.json (o `ParserTasker` usa JSONObject). Sem eles o teste se
auto-pula, igual tools/test_deduplicacao_eventos.py.
"""
import os
import pathlib
import shutil
import subprocess
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
TESTE = RAIZ / 'android-wca/tools/tarefas-tests/TesteNomeNaChamada.java'
FONTES = [JAVA / 'receiver/ParserTasker.java',
          JAVA / 'tarefas/VariaveisEvento.java',
          JAVA / 'tarefas/MotorFluxo.java',
          JAVA / 'tarefas/TarefaTexto.java',
          JAVA / 'tarefas/FiltroOrigens.java']

TEM_JDK = bool(shutil.which('javac') and shutil.which('java'))


@unittest.skipUnless(TEM_JDK and JAR.exists(), 'JDK e org.json necessarios')
class NomeNaChamadaTest(unittest.TestCase):
    def test_o_nome_de_quem_liga_chega_na_mensagem(self):
        with tempfile_dir() as out:
            c = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', str(JAR), '-d', out]
                               + [str(f) for f in FONTES] + [str(TESTE)],
                               capture_output=True, text=True, timeout=600)
            self.assertEqual(0, c.returncode, 'nao compilou:\n' + c.stderr[-2000:])
            r = subprocess.run(['java', '-cp', out + os.pathsep + str(JAR), 'TesteNomeNaChamada'],
                               capture_output=True, text=True, timeout=300)
            saida = r.stdout + r.stderr
            self.assertEqual(0, r.returncode, saida[-2500:])
            self.assertIn('TODOS OS CASOS PASSARAM', saida)
            for nome in ('name na chamada (agenda)', 'desconhecido vira texto vazio',
                         'FromName do aviso vence', 'chamada de grupo nao inventa nome'):
                self.assertIn('OK   ' + nome, saida, nome)


class OTesteJavaExiste(unittest.TestCase):
    """Sem o JDK a classe acima se pula; esta aqui sempre roda e avisa se o arquivo sumir."""

    def test_a_lista_de_casos_esta_no_repositorio(self):
        self.assertTrue(TESTE.exists(), 'Sem a lista de casos: tools/tarefas-tests/TesteNomeNaChamada.java')
        texto = TESTE.read_text(encoding='utf-8')
        for chave in ('comNomeDaAgenda', 'ParserTasker.parse', 'call.terminate', 'VariaveisEvento.aplicar'):
            self.assertIn(chave, texto, 'a cadeia testada mudou: %s' % chave)


import contextlib  # noqa: E402


@contextlib.contextmanager
def tempfile_dir():
    import tempfile
    with tempfile.TemporaryDirectory() as d:
        yield d
