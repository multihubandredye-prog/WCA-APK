# -*- coding: utf-8 -*-
"""Por que o contador dos RECEBIMENTOS congelou antes de chegar em 5.000 (10/12, 19:56).

O pedido de 09/12 foi claro: guardar 5.000 avisos. O teto de EVENTOS esta la
(MAX_EVENTOS = 5_000), mas havia um teto de ARQUIVO por baixo dele: MAX_BYTES = 12 MB.
Um registro do historico nao e' pequeno -- ele carrega o body do webhook E as ~90 chaves
que o ParserTasker extrai dele -- entao ~2.200 avisos ja' passam de 12 MB. O corte por
bytes rodava antes do corte por linhas e o contador parava ali: foi exatamente o
"200 / 2261" que nao subia, relatado na captura de 10/12, 19:56.

Medido (tools/tarefas-tests/MedeHistorico.java, JVM, mesmo org.json):
    2261 registros -> 14,87 MB      (estourava os 12 MB antigos: o teto era o arquivo)
    5000 registros -> 33,01 MB      (por isso o teto novo e' 36 MB, nao um chutometro)

O custo de voltar a' baixa nao pode ser pago a cada aviso: varrer e re-serializar 5.000
registros mede 602 ms na JVM. Por isso o corte por bytes so' roda depois de uma folga
(SLACK_BYTES = 40 MB) e volta a' baixa ate' 36 MB -- o trabalho fica amortizado em
quinhentas mensagens, nao em uma.
"""
from __future__ import annotations

import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
HIST = (RAIZ / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text(encoding='utf-8')
TELA = (RAIZ / 'app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt').read_text(encoding='utf-8')
MAIN = (RAIZ / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
PAGINA = RAIZ / 'app/src/main/assets/receiver-eventos.html'
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
NOVA_CHAVE = 'Avisos guardados no histórico'


def corpo(nome: str, texto: str = HIST) -> str:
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


class MedidoNaJvmTest(unittest.TestCase):
    """Roda tools/tarefas-tests/MedeHistorico.java e confere o numero contra o teto escrito.

    Sem JDK o caso se pula (igual tools/test_deduplicacao_eventos.py); a guarda de texto
    acima continua rodando no CI.
    """

    @staticmethod
    def _roda():
        import os
        import shutil
        import subprocess
        import tempfile
        jar = pathlib.Path(os.environ.get('WCA_JSON_JAR', str(pathlib.Path.home() / '.cache/wca-java/json.jar')))
        if not (shutil.which('javac') and shutil.which('java') and jar.exists()):
            return None, 'sem JDK/org.json'
        with tempfile.TemporaryDirectory() as out:
            c = subprocess.run(['javac', '-encoding', 'UTF-8', '-cp', str(jar), '-d', out,
                                str(RAIZ / 'tools/tarefas-tests/MedeHistorico.java')],
                               capture_output=True, text=True, timeout=600)
            if c.returncode:
                return None, c.stderr[-800:]
            r = subprocess.run(['java', '-Xmx512m', '-cp', out + os.pathsep + str(jar), 'MedeHistorico'],
                               capture_output=True, text=True, timeout=300)
            return r.stdout + r.stderr, ''

    def test_cinco_mil_registros_cabem_no_teto_de_bytes(self):
        saida, treta = self._roda()
        if saida is None:
            self.skipTest(treta)
        m = re.search(r'5000 registros ->\s+([\d.]+) MB', saida)
        self.assertIsNotNone(m, 'o medidor mudou de formato:\n' + saida[-500:])
        preciso = float(m.group(1)) * 1_048_576
        teto = int(re.search(r'const val MAX_BYTES = ([\d_]+)L', HIST).group(1).replace('_', ''))
        self.assertGreaterEqual(
            teto, int(preciso),
            '5000 registros precisam de %.2f MB e o teto e de %.2f MB: o contador congela '
            'antes dos 5.000 de novo' % (preciso / 1048576, teto / 1048576))

    def test_o_teto_antigo_e_que_nao_dava_para_os_cinco_mil(self):
        """A prova de que o defeito era este: 12 MB nao comportavam nem os 2.261 da captura."""
        saida, treta = self._roda()
        if saida is None:
            self.skipTest(treta)
        m = re.search(r'2261 registros ->\s+([\d.]+) MB', saida)
        self.assertIsNotNone(m, saida[-500:])
        self.assertGreater(float(m.group(1)), 12_000_000 / 1048576,
                           'se 2.261 registros coubessem em 12 MB, o teto nao era a causa')


class TetoQueCongelavaOContador(unittest.TestCase):
    def test_o_teto_de_bytes_da_espace_cinco_mil_eventos(self):
        m = re.search(r'const val MAX_BYTES = ([\d_]+)L', HIST)
        self.assertIsNotNone(m, 'MAX_BYTES sumiu')
        teto = int(m.group(1).replace('_', ''))
        # 5.000 registros do formato real medem 33,01 MB (tools/tarefas-tests/MedeHistorico.java).
        self.assertGreaterEqual(teto, 33_000_000,
                                'com %d bytes o teto volta a ser o arquivo, nao os 5.000 eventos' % teto)
        self.assertLess(teto, 60_000_000, 'teto absurdo: o historico e' + ' escrito no flash a cada corte')

    def test_o_teto_de_eventos_continua_sendo_o_do_pedido(self):
        self.assertIn('const val MAX_EVENTOS = 5_000', HIST)
        # o caminho legado (array) continua podando por linha antes de medir bytes
        self.assertIn('if (saida.length() > MAX_EVENTOS) { saida = podar(saida, MAX_EVENTOS)', HIST)
        # 11/12, 10:54: no caminho da fita, chegar em 5.000 REINICIA o historico -- era o
        # pedido ("sempre que chegar a 5.000 e para resetar"). Antes era janela rolante: o
        # contador parava em 5.000 e os 32 MB eram reescritos aviso por aviso.
        adicionar = corpo('fun adicionar(')
        self.assertIn('if (total >= MAX_EVENTOS) reiniciar(context)', adicionar,
                      'chegar em 5.000 deixou de reiniciar o historico')
        self.assertLess(adicionar.index('total >= MAX_EVENTOS'), adicionar.index('acrescentar(context, fita(context)'),
                        'o reinicio tem de vir ANTES de acrescentar o aviso da vez')

    def test_a_folga_evita_reescrever_tudo_a_cada_aviso(self):
        ler = corpo('private fun ler(')
        self.assertIn('f.length() > SLACK_BYTES', ler,
                      'sem folga, cada mensagem com o arquivo no teto reserializa ~36 MB')
        slack = int(re.search(r'SLACK_BYTES = ([\d_]+)L', HIST).group(1).replace('_', ''))
        teto = int(re.search(r'const val MAX_BYTES = ([\d_]+)L', HIST).group(1).replace('_', ''))
        self.assertGreater(slack, teto, 'folga menor que o teto nunca daria folga nenhuma')
        self.assertLessEqual(slack - teto, 8_000_000, 'folga grande demais: o arquivo passa muito do teto')

    def test_a_leituraContinua_curando_arquivo_grande(self):
        """O teto novo nao pode reacender o defeito de 1.1.65 (leitura que lanca e cala o receptor)."""
        ler = corpo('private fun ler(')
        self.assertIn('runCatching { f.readText', ler)
        self.assertIn('arquivar(context, f, "json-corrupt")', ler)
        self.assertNotIn('require(', ler, 'a leitura voltou a recusar o arquivo grande')


class ContadorNaBarraDoTitulo(unittest.TestCase):
    def test_a_ponte_devolve_a_capacidade_junto_do_total(self):
        self.assertIn('.put("capacidade",HistoricoReceiver.MAX_EVENTOS)', TELA)
        self.assertIn('var onTotalo:', TELA)
        # e a chamada sai no ciclo de 3 s, na main thread (handler.post), nao na fila de leitura
        pos = TELA.index('onTotalo?.invoke(')
        self.assertLess(TELA.index('handler.post {', TELA.index('worker.execute')), pos)
        self.assertGreater(TELA.index('}', pos), pos)
        # o numero que chega na Activity foi medido na thread de trabalho, junto da lista.
        # Reparsear o payload aqui = abrir ~33 MB de JSON na main thread a cada 3 s.
        self.assertIn('guardados = total', TELA)
        self.assertLess(TELA.index('guardados = total'), pos)
        self.assertIn('onTotalo?.invoke(guardados, HistoricoReceiver.MAX_EVENTOS)', TELA)
        self.assertNotIn('JSONObject(json)', TELA, 'a ponte voltou a parsear o payload na main thread')

    def test_o_numero_fica_abaixo_do_titulo_dentro_do_cabecalho(self):
        """10/12, 19:56 pedia o numero na frente do nome. 11/12, 13:16 mostra o que aquilo
        causou no aparelho: colado no titulo, o "200 / 5.000" empurrava o nome para fora da
        tela (no print o "WCA" desaparece atras da borda). O numero passou a ter a propria
        linha, ABAIXO do titulo, mas dentro do mesmo cabecalho -- continua sem ser aquela
        faixa solta abaixo da barra, que o usuario ja recusou."""
        abrir = corpo('private fun abrirRecebimentos()', MAIN)
        self.assertIn('val nomeBarra = IdiomaWca.t(this@MainActivity, "RECEBIMENTOS WCA")', abrir)
        self.assertIn('fun pintaContador(guardados: Int, maximo: Int)', abrir)
        self.assertIn('"$guardados / $maximo"', abrir)
        # o titulo nao carrega mais nada depois do nome: ele inteiro na linha dele
        self.assertNotIn('SpannableStringBuilder(nomeBarra)', abrir,
                         'numero colado no titulo de novo -- e o nome sai da tela')
        self.assertIn('maxLines = 1; text = nomeBarra', abrir)
        # o numero e' um TextView proprio, em corpo menor e cinza
        self.assertIn('val contadorBarra = TextView(this).apply {', abrir)
        self.assertIn('textSize = 13f; setTextColor(0xff93afb3.toInt())', abrir)
        # as duas linhas moram na MESMA coluna do cabecalho, titulo primeiro, contador depois
        self.assertIn('cabeca.addView(tituloBarra', abrir)
        self.assertIn('cabeca.addView(contadorBarra', abrir)
        self.assertLess(abrir.index('cabeca.addView(tituloBarra'), abrir.index('cabeca.addView(contadorBarra'),
                        'o contador tem de vir DEBAIXO do titulo')
        # e a coluna entra na barra, antes dos botoes -- nao solta na pagina
        self.assertIn('bar.addView(cabeca, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))', abrir)
        self.assertLess(abrir.index('bar.addView(cabeca'), abrir.index('"Limpar"'))
        self.assertNotIn('root.addView(contadorBarra', abrir, 'contador solto abaixo do cabecalho')
        # quem pinta e' a ponte da tela, no ciclo de 3 s: nenhuma leitura extra do historico
        self.assertIn('tela.onTotalo = { guardados, maximo -> pintaContador(guardados, maximo) }', abrir)
        self.assertNotIn('HistoricoReceiver.listar', abrir[abrir.index('tela.onTotalo'):])

    def test_a_descricao_do_contador_esta_nos_cinco_catalogos(self):
        import json
        for idioma in IDIOMAS:
            d = json.loads((RAIZ / ('app/src/main/assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8'))
            self.assertIn(NOVA_CHAVE, d, '%s sem a descricao do contador' % idioma)

    def test_a_contagem_da_pagina_para_de_mostrar_o_lote_como_se_fosse_o_total(self):
        """10/12, 19:13 + 19:56: a linha da pagina mostrava "200 / 2261" (lote/total), o que
        se parecia demais com um total que nao cresce. O titulo mostra guardados/5.000."""
        self.assertIn('guardados', TELA)
        self.assertIn('MAX_EVENTOS', TELA)
        pagina = PAGINA.read_text(encoding='utf-8')
        # o numero solto "linhas / total" nao pode voltar: era ele que parecia travado
        self.assertNotIn("rows.length+' / '+total", pagina,
                         'a pagina voltou a mostrar o lote como se fosse um total')
        self.assertIn("tr('Mostrando {a} de {b} avisos')", pagina,
                      'a contagem parcial da pagina perdeu o rotulo que a explica')
        import json
        for idioma in IDIOMAS:
            d = json.loads((RAIZ / ('app/src/main/assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8'))
            self.assertIn('Mostrando {a} de {b} avisos', d, '%s sem o rotulo da contagem' % idioma)


if __name__ == '__main__':
    unittest.main(verbosity=2)
