# -*- coding: utf-8 -*-
"""O historico dos RECEBIMENTOS: 10.000 avisos, corte medido e cabecalho sem contagem.

Historia: 09/12 pediu guardar 5.000 avisos; 12/12 fechou o ciclo no teto (recomecar,
nao janela rolante) e subiu a linha da pagina para o cabecalho; 18/12 pediu DOBRAR o
limite (10.000, recomecando ao chegar) e tirar do cabecalho APENAS a contagem que
ficava do lado do titulo ("503 / 5000"). A linha "Mostrando X de Y" continua.

O teto de EVENTOS (MAX_EVENTOS) nunca basta sozinho: ha' um teto de ARQUIVO por baixo
dele. Um registro carrega o body do webhook E as ~90 chaves do ParserTasker, entao
mede ~6,6 KB. Medido (tools/tarefas-tests/MedeHistorico.java, JVM, mesmo org.json):
    2261 registros -> 14,87 MB      (estourava os 12 MB de 10/12: o teto era o arquivo)
    5000 registros -> 33,01 MB      (o teto de 36 MB cobriu os 5.000 pedidos)
    10.000 registros -> ~66 MB      (por isso o teto dobrou junto: 72 MB)

O custo de voltar a' baixa nao pode ser pago a cada aviso: varrer e re-serializar o
historico cheio mede 602 ms na JVM. Por isso o corte por bytes so' roda depois de uma
folga (SLACK_BYTES = 76 MB) e volta a' baixa ate' 72 MB -- o trabalho fica amortizado
em quinhentas mensagens, nao em uma.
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

    def test_os_dez_mil_registros_cabem_no_teto_de_bytes(self):
        saida, treta = self._roda()
        if saida is None:
            self.skipTest(treta)
        m = re.search(r'5000 registros ->\s+([\d.]+) MB', saida)
        self.assertIsNotNone(m, 'o medidor mudou de formato:\n' + saida[-500:])
        # o dobro dos 5.000 medidos = os 10.000 pedidos em 18/12 (mesmo formato de registro)
        preciso = float(m.group(1)) * 1_048_576 * 2
        teto = int(re.search(r'const val MAX_BYTES = ([\d_]+)L', HIST).group(1).replace('_', ''))
        self.assertGreaterEqual(
            teto, int(preciso),
            '10.000 registros (2 x 5.000) precisam de %.2f MB e o teto e de %.2f MB: o '
            'corte por bytes roda antes do teto de eventos de novo'
            % (preciso / 1048576, teto / 1048576))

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
    def test_o_teto_de_bytes_da_espaco_dez_mil_eventos(self):
        m = re.search(r'const val MAX_BYTES = ([\d_]+)L', HIST)
        self.assertIsNotNone(m, 'MAX_BYTES sumiu')
        teto = int(m.group(1).replace('_', ''))
        # 5.000 registros do formato real medem 33,01 MB (MedeHistorico.java); 10.000
        # (pedido de 18/12) precisam de ~66 MB -- o teto tem de cobrir o dobro.
        self.assertGreaterEqual(teto, 66_000_000,
                                'com %d bytes o teto volta a ser o arquivo, nao os 10.000 eventos' % teto)
        self.assertLess(teto, 140_000_000, 'teto absurdo: o historico e' + ' escrito no flash a cada corte')

    def test_o_teto_de_eventos_continua_sendo_o_do_pedido(self):
        # 18/12: o pedido foi dobrar o limite -- 10.000, recomecando ao chegar.
        self.assertIn('const val MAX_EVENTOS = 10_000', HIST)
        # o caminho legado (array) continua podando por linha antes de medir bytes
        self.assertIn('if (saida.length() > MAX_EVENTOS) { saida = podar(saida, MAX_EVENTOS)', HIST)
        # 11/12, 10:54: no caminho da fita, chegar em 5.000 REINICIA o historico -- era o
        # pedido ("sempre que chegar a 5.000 e para resetar"). Antes era janela rolante: o
        # contador parava em 5.000 e os 32 MB eram reescritos aviso por aviso.
        adicionar = corpo('fun adicionar(')
        self.assertIn('if (total >= MAX_EVENTOS) recomecarComOUltimo(context, linha, chave, originalId, event)', adicionar,
                      'chegar em 5.000 deixou de reiniciar o historico')
        # 12/12: o corte tem de vir DEPOIS de gravar. Fechando antes, o contador passava o dia
        # parado em "5000 / 5000" -- so' zerava quando o aviso SEGUINTE chegasse, e quem abria a
        # tela apenas le, nao escreve. O aviso que fecha o ciclo abre a fita nova como numero 1.
        self.assertGreater(adicionar.index('total >= MAX_EVENTOS'), adicionar.index('acrescentar(context, fita(context)'),
                        'o ciclo tem de fechar DEPOIS do aviso entrar, com ele abrindo a fita nova')
        # e o arquivo que ja' esta' completo no disco fecha na leitura, sem esperar mensagem nenhuma
        self.assertIn('fecharCicloSeCheio(context)', corpo('private fun carregar(context: Context)'),
                      'um ciclo completo gravado voltou a ficar pendurado na tela')

    def test_um_arquivo_com_o_ciclo_completo_fecha_na_leitura(self):
        """12/12: "continua lá com o valor 5.000 e não resetou; deveria ter zerado ...
        provavelmente essa informação fica salva no arquivo". Ficava mesmo: o corte só
        acontecia quando o próximo aviso chegasse, e abrir a tela apenas lê. Quem tem os
        5.000 gravados -- migrado da 1.1.85 ou parado no meio do dia -- tem de ver o ciclo
        fechado na primeira leitura, com e sem índice."""
        carregar = corpo('private fun carregar(context: Context)', HIST)
        self.assertEqual(carregar.count('fecharCicloSeCheio(context)'), 3,
                         'o ciclo precisa fechar nos dois caminhos de quem nao tem indice '
                         '(a fita migrada da 1.1.85) e de quem tem')
        fechar = corpo('private fun fecharCicloSeCheio', HIST)
        self.assertIn('if (total < MAX_EVENTOS) return', fechar)
        self.assertIn('reiniciar(context)', fechar)
        # a janela de duplicacao nao pode ir junto com a fita: mensagem vista ha cinco
        # minutos nao deve entrar repetida no historico que acabou de nascer
        self.assertIn('chaves.clear()', fechar, 'o ciclo fechado tem de comecar uma janela nova')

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
        # o lado da paginacao (quanto a pagina desenhou) tambem continua medido junto
        self.assertIn('var onStatus:', TELA)
        self.assertIn('mostrados = fatia.length()', TELA)
        self.assertIn('onStatus?.invoke(mostrados, guardados)', TELA)
        self.assertLess(TELA.index('handler.post {', TELA.index('worker.execute')),
                        TELA.index('onStatus?.invoke('))

    def test_o_titulo_fica_so_com_o_nome_sem_contador(self):
        """18/12: o titulo trazia o total de avisos colado no nome ("503 / 5000").
        O pedido foi tirar APENAS aquela contagem de lado do titulo -- a linha da
        pagina, "Mostrando X de Y", logo abaixo, FICA (confirmado pelo usuario).
        O titulo vira so o nome da tela."""
        abrir = corpo('private fun abrirRecebimentos()', MAIN)
        self.assertIn('val nomeBarra = IdiomaWca.t(this@MainActivity, "RECEBIMENTOS WCA")', abrir)
        self.assertIn('maxLines = 1; text = nomeBarra', abrir)
        self.assertNotIn('pintaContador', abrir)
        self.assertNotIn('"$guardados / $maximo"', abrir)
        self.assertNotIn('SpannableStringBuilder', abrir)
        self.assertNotIn('contadorBarra', abrir)
        self.assertNotIn('Avisos guardados no histórico', abrir)

    def test_a_linha_da_pagina_fica_fixa_abaixo_do_titulo(self):
        """12/12: "quando eu queria que a informacao ficasse abaixo do titulo fixa era essa
        informacao aqui: Mostrando 200 de 3820 avisos". Ela morava dentro da lista, que rola --
        nao era fixa nada. Passa a ser desenhada no cabecalho, na linha debaixo do nome, e sai
        de dentro da lista para nao aparecer duas vezes. 18/12: essa linha FICOU -- o que o
        usuario pediu para tirar foi so a contagem do lado do titulo."""
        abrir = corpo('private fun abrirRecebimentos()', MAIN)
        self.assertIn('val linhaFixa = TextView(this).apply {', abrir)
        self.assertIn('fun pintaLinhaFixa(mostrados: Int, total: Int)', abrir)
        self.assertIn('IdiomaWca.t(this@MainActivity, "Mostrando {a} de {b}")', abrir)
        # o corte do teto precisa aparecer na linha fixa -- antes a frase do ajuste so'
        # era desenhada quando a lista estava vazia, entao ninguem via o reset.
        self.assertIn('HistoricoReceiver.avisoDoCiclo()', abrir)
        self.assertIn('if (ajuste.isEmpty()) frase else frase', abrir)
        self.assertIn('linhaFixa.text = escrito', abrir)
        self.assertIn('.replace("{a}", mostrados.toString()).replace("{b}", total.toString())', abrir)
        # as duas linhas moram na MESMA coluna do cabecalho: nome primeiro, pagina depois
        self.assertIn('cabeca.addView(tituloBarra', abrir)
        self.assertIn('cabeca.addView(linhaFixa', abrir)
        self.assertLess(abrir.index('cabeca.addView(tituloBarra'), abrir.index('cabeca.addView(linhaFixa'),
                        'a linha da pagina tem de ficar DEBAIXO do titulo')
        # e a coluna entra na barra, antes dos botoes -- nao solta na pagina
        self.assertIn('bar.addView(cabeca, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))', abrir)
        self.assertLess(abrir.index('bar.addView(cabeca'), abrir.index('"Limpar"'))
        self.assertNotIn('root.addView(linhaFixa', abrir, 'linha solta abaixo do cabecalho')
        # vem do mesmo ciclo de 3 s, com o lote que a pagina desenhou
        self.assertIn('tela.onStatus = { mostrados, total -> pintaLinhaFixa(mostrados, total) }', abrir)
        self.assertNotIn('HistoricoReceiver.listar', abrir[abrir.index('tela.onStatus'):])
        self.assertIn('var onStatus:', TELA)
        self.assertIn('mostrados = fatia.length()', TELA)
        self.assertIn('onStatus?.invoke(mostrados, guardados)', TELA)
        self.assertLess(TELA.index('handler.post {', TELA.index('worker.execute')),
                        TELA.index('onStatus?.invoke('))
        # dentro do aplicativo a frase nao se repete na lista; no navegador ela continua
        pagina = PAGINA.read_text(encoding='utf-8')
        self.assertIn('const noApp=!!window.ReceiverBridge', pagina)
        self.assertIn("(noApp?'':rows.length<total?tr('Mostrando {a} de {b}')", pagina)
        self.assertIn("if(cab&&cab.style)cab.style.display=noApp&&rows.length?'none':''", pagina)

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
        self.assertIn("tr('Mostrando {a} de {b}')", pagina,
                      'a contagem parcial da pagina perdeu o rotulo que a explica')
        import json
        for idioma in IDIOMAS:
            d = json.loads((RAIZ / ('app/src/main/assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8'))
            self.assertIn('Mostrando {a} de {b}', d, '%s sem o rotulo da contagem' % idioma)


if __name__ == '__main__':
    unittest.main(verbosity=2)
