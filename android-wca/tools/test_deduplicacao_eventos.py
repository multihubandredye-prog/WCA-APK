"""Eventos repetidos: a mesma mensagem nao pode aparecer varias vezes.

Em 08/12 o mesmo aviso apareceu 6 vezes no Flash e na aba RECEBIMENTOS entre
16:14:58 e 16:15:27, com o identificador da mensagem identico e a mensagem que
nem existia no grupo. Nao era retry (`WHATSAPP_WEBHOOK_MAX_ATTEMPTS=1`) nem
recibo (acks desligados), entao o aplicativo passou a nao repetir o que ja'
mostrou.

O que fica preso aqui:

1. A chave de deduplicacao e' (Event, ID): a MESMA mensagem repetida da a
   mesma chave; a edicao/apagada da mesma mensagem (Event diferente) continua
   chegando; evento sem ID (recibo, presenca, chamada) nunca e' deduplicado.
2. A segunda copia e' descartada ANTES do historico, do Flash e dos perfis, e
   responde 200 para a API nao reenviar.
"""
import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
SERVIDOR = ROOT / 'app/src/main/java/com/wca/independente/receiver/ServidorReceiver.kt'
REGISTRO = ROOT / 'app/src/main/java/com/wca/independente/receiver/RegistroEvento.java'
HISTORICO = ROOT / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt'
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', pathlib.Path.home() / '.cache/wca-java/json.jar'))


class ChaveTest(unittest.TestCase):
    def setUp(self):
        self.registro = REGISTRO.read_text(encoding='utf-8')
        self.historico = HISTORICO.read_text(encoding='utf-8')
        self.servidor = SERVIDOR.read_text(encoding='utf-8')

    def test_chave_e_evento_mais_identificador(self):
        trecho = self.registro[self.registro.index('public static String chaveRepetida'):]
        self.assertIn('String evento = body.optString("Event"', trecho)
        self.assertIn('String id = payload.optString("ID"', trecho)
        self.assertIn('return evento + "|" + id', trecho)
        # Sem ID nao ha' como reconhecer repeticao: devolve null e nao deduplica.
        self.assertIn('if (id.isEmpty()', trecho)

    def test_historico_consulta_antes_de_gravar(self):
        self.assertIn('fun jaExiste(context: Context, event: JSONObject): Boolean', self.historico)
        trecho = self.historico[self.historico.index('fun jaExiste'):]
        trecho = trecho[:trecho.index('fun adicionar')]
        self.assertIn('RegistroEvento.chaveRepetida', trecho)

    def test_repetido_para_antes_do_flash_e_dos_perfis(self):
        trecho = self.servidor[self.servidor.index('if (!RegistroEvento.util(event))'):]
        pos_dedupe = trecho.index('HistoricoReceiver.jaExiste(context, event)')
        self.assertIn('resposta("200 OK")', trecho[pos_dedupe:pos_dedupe + 80])
        # A deduplicacao vem ANTES de tudo o que mostra o evento.
        for alvo in ('HistoricoReceiver.adicionar(', 'FlashEventos.mostrarDoRecebimento(',
                     'GerenciadorFluxos.receber('):
            self.assertLess(pos_dedupe, trecho.index(alvo), alvo)


@unittest.skipUnless(shutil.which('javac') and shutil.which('java') and JAR.exists(),
                     'JDK e org.json necessarios')
class JavaTest(unittest.TestCase):
    def test_teste_java_do_registro(self):
        with tempfile.TemporaryDirectory() as tmp:
            subprocess.run(
                ['javac', '-encoding', 'UTF-8', '-cp', str(JAR), '-d', tmp,
                 str(REGISTRO), str(ROOT / 'tools/receiver-tests/TesteRegistroEvento.java')],
                check=True, capture_output=True)
            saida = subprocess.run(
                ['java', '-cp', f'{tmp}{os.pathsep}{JAR}', 'TesteRegistroEvento'],
                check=True, capture_output=True, text=True)
            self.assertIn('Deduplicacao', saida.stdout)


if __name__ == '__main__':
    unittest.main()
