# -*- coding: utf-8 -*-
"""O historico dos RECEBIMENTOS virou FITA -- e o custo por aviso parou de crescer.

Pedido do usuario (11/12, 10:54): "ta demorando uma eternidade para realizar a
identificacao de quando e recebida a mensagem e para realizar o envio, como se o
aplicativo tivesse bastante pesado... quando eu saio da tela ele recarrega tudo...
e quando chega a 5.000 mensagens la no recebimento nao ta resetando, sempre que
chegar a 5.000 e para resetar".

Medido no arquivo kotlin REAL do app (compilado com kotlinc e rodado na JVM, com o
historico cheio), o caminho de cada aviso na 1.1.85 era:

    jaExiste 1117 ms | adicionar 1604 ms | diagnostico 1537 ms  -> 4.258 ms por aviso
    listar    443 ms  (a aba RECEBIMENTOS a cada 3 s; o relogio da tela inicial a cada 5 s)

Motivo: cada POST reabria, reparseava, re-serializava e REESCREVIA o arquivo inteiro
(32 MB com 4.999 avisos). A fila do receptor sao 3 threads sob o MESMO lock, entao a
quarta mensagem esperava ~17 s -- e o envio, que disputa a mesma CPU, ia junto.

A correcao: a cada aviso, UMA linha e acrescentada na fita + UMA linha curta no indice.
O indice (chave de duplicacao, original, data, recibo) reabre uma vez por execucao. E
o teto fecha o ciclo: ao completar MAX_EVENTOS o historico REECOMECA (era janela
rolante, o contador parava em 5.000 e o arquivo continuava sendo reescrito aviso por
aviso).

O caso com JVM roda `tools/receiver-tests/CronoHistorico.java` contra o
`HistoricoReceiver.kt` do app; sem kotlinc ele se pula (como os casos de JDK), mas as
guardas de texto continuam valendo no CI.
"""
from __future__ import annotations

import os
import pathlib
import re
import shutil
import subprocess
import tempfile
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
RECEIVER = RAIZ / 'app/src/main/java/com/wca/independente/receiver'
HIST = (RECEIVER / 'HistoricoReceiver.kt').read_text(encoding='utf-8')
TELA = (RECEIVER / 'TelaReceiver.kt').read_text(encoding='utf-8')
SERV = (RECEIVER / 'ServidorReceiver.kt').read_text(encoding='utf-8')
MAIN = (RAIZ / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
JAR = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
STUB = RAIZ / 'tools/receiver-tests/stub-android'
CRONO = RAIZ / 'tools/receiver-tests/CronoHistorico.java'


def kotlinc():
    achado = os.environ.get('WCA_KOTLINC') or shutil.which('kotlinc')
    return pathlib.Path(achado) if achado and pathlib.Path(achado).exists() else None


def stdlib(kc):
    for candidato in (kc.parent.parent / 'lib' / 'kotlin-stdlib.jar',):
        if candidato.exists():
            return candidato
    return None


def corpo(nome, texto=HIST):
    i = texto.index(nome)
    saldo, j = 0, texto.index('{', i)
    k = j
    while k < len(texto):
        if texto[k] == '{':
            saldo += 1
        elif texto[k] == '}':
            saldo -= 1
            if saldo == 0:
                return texto[i:k + 1]
        k += 1
    raise AssertionError('%s sem fim' % nome)


class FitaRodandoNaJvm(unittest.TestCase):
    """Roda o HistoricoReceiver de verdade: tempo por aviso + reset dos 5.000."""

    @staticmethod
    def _roda():
        kc = kotlinc()
        if not (kc and shutil.which('javac') and shutil.which('java') and JAR.exists()):
            return None, 'sem kotlinc/javac/org.json (WCA_KOTLINC)'
        lib = stdlib(kc)
        if not lib:
            return None, 'sem kotlin-stdlib.jar ao lado do kotlinc'
        with tempfile.TemporaryDirectory() as out:
            java = [str(RECEIVER / 'RegistroEvento.java')] + [str(x) for x in STUB.rglob('*.java')]
            c = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', str(JAR), '-d', out] + java,
                               capture_output=True, text=True, timeout=600)
            if c.returncode:
                return None, 'javac stubs: ' + c.stderr[-700:]
            k = subprocess.run([str(kc), '-nowarn', '-classpath', '%s:%s' % (JAR, out), '-d', out,
                                str(RECEIVER / 'HistoricoReceiver.kt')],
                               capture_output=True, text=True, timeout=900)
            if k.returncode:
                return None, 'kotlinc: ' + k.stderr[-700:]
            j = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', '%s:%s:%s' % (JAR, out, lib), '-d', out, str(CRONO)],
                               capture_output=True, text=True, timeout=600)
            if j.returncode:
                return None, 'javac crono: ' + j.stderr[-700:]
            r = subprocess.run(['java', '-Xmx1400m', '-cp', '%s:%s:%s' % (out, JAR, lib), 'CronoHistorico'],
                               capture_output=True, text=True, timeout=900)
            return r.stdout + r.stderr, ''

    def test_o_aviso_cheg_a_em_milissegundos_e_nao_em_segundos(self):
        saida, treta = self._roda()
        if saida is None:
            self.skipTest(treta)
        # 12/12: o padrao estava desatualizado desde a 1.1.86. Sem kotlinc no caminho este caso
        # era 'ok' sem medir nada; com kotlinc ele so' reclamava do formato. A linha real vira
        # 'TOTAL de uma mensagem chegada (dedupe + gravar + recibo): 10 ms'.
        m = re.search(r'TOTAL de uma mensagem chegada \(dedupe \+ gravar \+ recibo\): (\d+) ms', saida)
        self.assertIsNotNone(m, 'o medidor mudou de formato:\n' + saida[-600:])
        custo = int(m.group(1))
        # na 1.1.85 a mesma medicao deu 4.258 ms
        self.assertLess(custo, 400, 'cada aviso voltou a custar %d ms' % custo)

    def test_tudo_que_a_fita_promete_cumpre(self):
        saida, treta = self._roda()
        if saida is None:
            self.skipTest(treta)
        self.assertNotIn('FALHA ', saida, 'comportamento quebrado:\n' + saida[-1200:])
        self.assertIn('FITA — TUDO OK', saida, saida[-1200:])


class GuardaDeTexto(unittest.TestCase):
    """As guardas abaixo valem mesmo sem JVM: elas impedem a volta do re-escrever-tudo."""

    def test_adicionar_acrescenta_uma_linha_e_nao_reescreve_o_arquivo(self):
        adicionar = corpo('fun adicionar(context: Context, event: JSONObject')
        self.assertIn('acrescentar(context, fita(context), linha + "\\n")', adicionar,
                      'adicionar() voltou a nao ser um apendice de linha')
        self.assertNotIn('escrever(context,', adicionar,
                         'adicionar() voltou a reescrever o array inteiro a cada aviso')
        self.assertNotIn('cabiveis(next)', adicionar, 'adicionar() voltou a varrer o historico para medir bytes')

    def test_a_janela_de_duplicacao_mora_na_memoria(self):
        ja = corpo('fun jaExiste(context: Context, event: JSONObject)')
        self.assertIn('chaves.contains(', ja, 'jaExiste() voltou a reabrir o arquivo para responder')
        self.assertNotIn('listar(', ja, 'a deduplicacao voltou a ler o historico inteiro')

    def test_o_recibo_do_evento_nao_reescreve_nada(self):
        diag = corpo('fun diagnostico(context: Context,id: String,codigo: String)')
        self.assertIn('"P$id$TAB$codigo\\n"', diag, 'o recibo voltou a reescrever o historico por uma palavra')
        self.assertNotIn('listar(', diag)

    def test_o_teto_de_5000_agora_reinicia(self):
        adicionar = corpo('fun adicionar(context: Context, event: JSONObject')
        self.assertIn('if (total >= MAX_EVENTOS)', adicionar,
                      'chegar em 5.000 voltou a ser janela rolante: o pedido era resetar')

    def test_os_5000_nao_podem_ficar_parados_na_tela(self):
        """12/12: "só que continua lá com o valor 5.000 e não resetou; deveria ter zerado".
        Resetar so' no aviso seguinte era o buraco: quem abre a tela apenas LE, e se nenhuma
        mensagem chegasse o numero passava o dia inteiro pendurado no teto. O ciclo fecha na
        escrita (com o aviso da vez abrindo a fita nova) E na leitura de um arquivo cheio."""
        adicionar = corpo('fun adicionar(context: Context, event: JSONObject')
        escrever = adicionar.index('acrescentar(context, fita(context), linha + "' + chr(92) + 'n")')
        fechar = adicionar.index('recomecarComOUltimo(context, linha, chave, originalId, event)')
        self.assertGreater(fechar, escrever,
                           'o ciclo voltou a fechar ANTES do aviso entrar: a tela fica em 5.000')
        carregar = corpo('private fun carregar(context: Context)')
        self.assertEqual(carregar.count('fecharCicloSeCheio(context)'), 3,
                         'um caminho de saida do carregar esqueceu de fechar o ciclo dos 5.000')
        # 12/12: os dois buracos do "5000 / 5000 que nao reseta" -- os dois tem de continuar
        # fechando o ciclo, e nenhuma leitura pode ficar de fora dele.
        self.assertNotIn("getOrNull() ?: return", corpo('private fun carregar(context: Context)'),
                         'o carregar voltou a sair sem contar a fita quando o indice nao le')
        fechar_chamadas = [
            corpo('fun listarUltimos(context: Context, quantos: Int)'),
            corpo('fun totalGuardados(context: Context)')]
        for chamada in fechar_chamadas:
            self.assertIn('fecharCicloSeCheio(context)', chamada,
                          'uma leitura voltou a poder mostrar o teto sem fecha-lo')
        compactar = corpo('private fun compactar(context: Context)')
        self.assertIn('lerUltimos(context, MAX_EVENTOS)', compactar,
                      'o corte por bytes voltou a fechar o ciclo pelo caminho de leitura')
        self.assertNotIn('listarUltimos(', compactar,
                         'compactar reentrou no caminho que fecha o ciclo')
        semente = corpo('private fun recomecarComOUltimo')
        self.assertIn('total = 0; bytesFita = 0L', semente,
                      'a gravada que falha voltou a deixar o contador no teto')
        self.assertLess(semente.index('ajustadoEm = System.currentTimeMillis()'),
                        semente.index('} else {'),
                        'o aviso do corte saiu do ramo em que o corte aconteceu')
        self.assertIn('fun avisoDoCiclo', HIST)
        # os tres caminhos que contam o historico tem de fechar o ciclo: sem indice (a migracao
        # da 1.1.85), com indice lido e com indice que nao abre
        self.assertEqual(len([s for s in carregar.split(chr(10)) if 'fecharCicloSeCheio(context)' in s]), 3,
                         'o arquivo com os 5.000 gravados precisa fechar o ciclo tambem sem '
                         'indice (1.1.85 -> 1.1.86), com indice e com indice ilegivel')
        self.assertIn('if (total < MAX_EVENTOS) return', corpo('private fun fecharCicloSeCheio'))
        self.assertIn('o histórico chegou a 10.000 avisos e recomeçou', HIST,
                      'o reinicio tem de ser dito na linha de ajuste')

    def test_a_tela_e_o_relogio_usam_a_fita(self):
        self.assertIn('HistoricoReceiver.listarUltimos(', TELA, 'a aba RECEBIMENTOS voltou a abrir o historico todo')
        self.assertIn('HistoricoReceiver.totalGuardados(', TELA, 'o numero do titulo voltou a vir de uma leitura cheia')
        self.assertIn('HistoricoReceiver.recebidasHoje(', MAIN, 'o relogio da tela inicial voltou a contar dia varrendo o arquivo')
        self.assertNotIn('HistoricoReceiver.listar(', SERV, 'o receptor ainda reabre o historico inteiro em algum ponto')

    def test_a_fita_e_legada_para_o_array_antigo(self):
        carregar = corpo('private fun carregar(context: Context)')
        self.assertIn('migrar(context, legado)', carregar,
                      'sem migracao, quem vinha da 1.1.85 perderia o historico no update')


if __name__ == '__main__':
    unittest.main(verbosity=2)
