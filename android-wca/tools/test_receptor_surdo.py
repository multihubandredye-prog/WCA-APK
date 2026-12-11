# -*- coding: utf-8 -*-
"""O historico do receptor nao pode emudecer o aplicativo.

10/12, relato "nao ta identificando nada no recebimentos, absolutamente nada
mesmo" (API online, reiniciada, e nem uma mensagem simples entrava).

Causa: HistoricoReceiver.ler() lancava excecao quando o arquivo passava de
MAX_BYTES (ou quando o JSON nao era legivel). ServidorReceiver passa por
listar() -> ler() para decidir se um evento e' repetido, entao a excecao caia no
`catch` amplo do receber(), que respondia "400 Bad Request" e descartava a
chegada inteira. Como o arquivo estragado e' do proprio aplicativo, reiniciar a
API nao resolvia: o receptor ficava surdo para sempre, sem nenhuma mensagem na
tela (a tela tambem so' mostrava "Nenhum evento recebido.").

Estes testes travam os tres pontos: leitura nunca lanca, recusa nunca e' muda, e
o contrato JSON entre o resumo() do Kotlin e a nota desenhada no HTML.
"""
import json
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from extrair_js import funcao as funcao_js

RAIZ = Path(__file__).resolve().parents[1]
RECEIVER = RAIZ / 'app/src/main/java/com/wca/independente/receiver'
HIST = (RECEIVER / 'HistoricoReceiver.kt').read_text(encoding='utf-8')
SERV = (RECEIVER / 'ServidorReceiver.kt').read_text(encoding='utf-8')
TELA = (RECEIVER / 'TelaReceiver.kt').read_text(encoding='utf-8')
HTML = (RAIZ / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')


def corpo_funcao(texto, assinatura):
    """Do `fun nome(...)` ate o fechamento da chave que abre o corpo."""
    i = texto.index(assinatura)
    abre = texto.index('{', i)
    nivel, j = 0, abre
    while j < len(texto):
        if texto[j] == '{':
            nivel += 1
        elif texto[j] == '}':
            nivel -= 1
            if nivel == 0:
                return texto[abre + 1:j]
        j += 1
    raise AssertionError('corpo de %s nao fechado' % assinatura)


class HistoricoNuncaLancaTest(unittest.TestCase):
    def test_a_leitura_nao_pode_lancar_excecao(self):
        ler = corpo_funcao(HIST, 'private fun ler(context: Context): JSONArray')
        self.assertNotIn('require(', ler, 'ler() voltou a lancar: o receptor emudece')
        self.assertNotIn('throw ', ler, 'ler() voltou a lancar: o receptor emudece')
        # os tres modos de se curar continuam presentes
        for marcador in ('arquivar(context, f, "not-a-file")', 'arquivar(context, f, "read-failed")',
                         'arquivar(context, f, "json-corrupt")'):
            self.assertIn(marcador, ler)

    def test_a_chegada_nao_pode_ser_recusada_por_tamanho(self):
        self.assertNotIn('Histórico excede o limite; registro não salvo.', HIST,
                         'adicionar() voltou a recusar o evento por tamanho')
        adicionar = corpo_funcao(HIST, 'fun adicionar(context: Context, event: JSONObject')
        # 11/12, 10:54: com a fita, o aviso novo e' sempre ACRESCENTADO -- ele nao pode ser
        # recusado nem por tamanho nem por "nao cabe". A poda continua existindo, mas sai
        # do caminho de cada POST: so' roda quando a fita passa do teto de bytes.
        self.assertIn('acrescentar(context, fita(context), linha + "\\n")', adicionar,
                      'adicionar() voltou a nao aceitar o aviso chegada')
        self.assertIn('if (bytesFita > SLACK_BYTES) compactar(context)', adicionar,
                      'sumiu o corte por bytes (o que garantia lugar para a novidade)')
        self.assertNotIn('require(', adicionar, 'adicionar() voltou a lancar: o receptor emudece')
        compactar = corpo_funcao(HIST, 'private fun compactar(context: Context)')
        self.assertIn('cabiveis(arr)', compactar, 'a poda nao usa mais o criterio de caber')

    def test_o_evento_mais_novo_nunca_e_abandonado(self):
        cabiveis = corpo_funcao(HIST, 'private fun cabiveis(arr: JSONArray): JSONArray')
        self.assertIn('guardados.isNotEmpty()', cabiveis,
                      'sem esta guarda, um historico acima do limite poderia zerar')

    def test_cada_corte_reporta_o_proprio_motivo(self):
        ler = corpo_funcao(HIST, 'private fun ler(context: Context): JSONArray')
        self.assertIn('motivoAjuste = if (corte == "bytes") "trimmed-bytes" else "trimmed-rows"', ler,
                      'com motivo herdado da quarentena, a tela mentiria sobre o corte')
        self.assertIn('corte = \"linhas\"', ler)
        # a leitura roda a cada POST: nao pode serializar/copiar o arquivo inteiro de graca.
        # 10/12, 19:56: com o teto de bytes acima dos 5.000 eventos, o corte por tamanho nao
        # e' mais o que manda -- entao ele so' roda depois da folga (SLACK_BYTES), e a
        # sentinela de "nunca recusa a leitura" continua de pe (sem require, sem lancar).
        self.assertIn('f.length() > SLACK_BYTES', ler)
        self.assertIn('saida.length() > MAX_EVENTOS', ler)
        self.assertNotIn('bruto.toByteArray', ler, 'medir bytes copiando o texto inteiro custa 12 MB por POST')

    def test_o_arquivo_estragado_e_preservado(self):
        arquivar = corpo_funcao(HIST, 'private fun arquivar(context: Context, origem: File')
        self.assertIn('historico-inservivel-', arquivar)
        self.assertIn('renameTo(destino)', arquivar, 'sem quarentena, o motivo se perde')
        self.assertIn('IdiomaWca.t(context', arquivar, 'frase fora do catalogo de idiomas')

    def test_o_recibo_tambem_nao_pode_ser_recusado_por_tamanho(self):
        # O require do diagnostico() era o mesmo erro em escala menor: no arquivo no
        # teto, o recibo do evento simplesmente nunca era gravado, sem reclamacao.
        self.assertNotIn('require(bytes.size<=MAX_BYTES)', HIST,
                         'diagnostico() voltou a recusar o recibo por tamanho')
        diag = corpo_funcao(HIST, 'fun diagnostico(context: Context,id: String,codigo: String)')
        # O recibo agora e' UMA linha no indice, aplicada na leitura: reescrever o
        # historico inteiro para trocar uma palavra custava 1.537 ms por aviso (medido).
        self.assertIn('"P$id$TAB$codigo\\n"', diag, 'o recibo voltou a reescrever o arquivo')
        self.assertNotIn('listar(', diag, 'o recibo voltou a reabrir o historico todo')

    def test_o_ajuste_fica_visivel_para_a_tela(self):
        self.assertIn('fun ajusteDetalhado(): String', HIST)
        self.assertIn('HistoricoReceiver.ajusteDetalhado()', SERV)


class MedidorDeChegadaTest(unittest.TestCase):
    def test_toda_saida_do_receber_contabiliza(self):
        receber = corpo_funcao(SERV, 'private fun receber(context: Context, socket: Socket')
        self.assertIn('aceitou()', receber)
        self.assertEqual(2, receber.count('descartou()'),
                         'aviso sem tipo e repetido precisam ser contados a parte')
        self.assertIn('recusou(', receber)
        # o catch mudo que escondia tudo esta' fora
        self.assertNotIn('catch (_: Exception) { resposta("400 Bad Request") }', SERV)
        # e o motivo tem de vir da excecao, nao de um rotulo fixo
        self.assertRegex(receber, r'val motivo = \(e\.message \?: ""\)')
        self.assertIn('recusou(if (motivo.isEmpty()) e.javaClass.simpleName else motivo)', receber)

    def test_resumo_entrega_o_que_a_tela_le(self):
        resumo = corpo_funcao(SERV, 'fun resumo(): JSONObject')
        por_kotlin = set(re.findall(r'\.put\("([a-z_]+)"', resumo))
        chaves_usadas = set(re.findall(r'\br\.([a-z_]+)', funcao_js(HTML, 'notaReceptor')))
        self.assertTrue(chaves_usadas, 'a tela nao le nenhuma chave do resumo')
        faltando = sorted(chaves_usadas - por_kotlin)
        self.assertEqual([], faltando, 'resumo() nao devolve: %s' % ', '.join(faltando))

    def test_a_ponte_expoem_resumo_para_a_pagina(self):
        self.assertIn('@JavascriptInterface fun resumo(): String', TELA)
        self.assertIn('ServidorReceiver.resumo()', TELA)


class NotaNaTelaTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if shutil.which('node') is None:
            raise unittest.SkipTest('node indisponivel neste ambiente')

    def roda(self, script):
        with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
            f.write(script)
            caminho = f.name
        try:
            r = subprocess.run(['node', caminho], capture_output=True, text=True, timeout=120)
        finally:
            Path(caminho).unlink()
        return r

    def test_a_nota_explica_a_recusa_em_vez_de_dizer_so_nenhum_evento(self):
        js = '\n'.join([
            "const tr = (x) => String(x);",
            'global.window = { ReceiverBridge: { resumo: () => JSON.stringify({'
            'aceitos: 0, descartados: 0, recusados: 12, motivos: {"Histórico indisponível ou excede o limite.": 12},'
            'escutando: true, porta: 41233, ajuste: "registros antigos removidos do histórico (json-corrupt)" }) } };',
            funcao_js(HTML, 'notaReceptor'),
            "const t = notaReceptor();",
            "if(!t.includes('41233')) throw new Error('porta ausente: ' + t);",
            "if(!t.includes('recusados: 12')) throw new Error('contagem de recusa ausente: ' + t);",
            "if(!t.includes('excede o limite')) throw new Error('motivo da recusa ausente: ' + t);",
            "if(!t.includes('json-corrupt')) throw new Error('auto-cura nao informada: ' + t);",
            "console.log('ok');",
        ])
        r = self.roda(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-500:])
        self.assertTrue(r.stdout.startswith('ok'), r.stdout)

    def test_a_nota_avisa_quando_a_api_nao_manda(self):
        js = '\n'.join([
            "const tr = (x) => String(x);",
            'global.window = { ReceiverBridge: { resumo: () => JSON.stringify({'
            'aceitos: 0, descartados: 0, recusados: 0, motivos: {}, escutando: true, porta: 40211, ajuste: "" }) } };',
            funcao_js(HTML, 'notaReceptor'),
            "const t = notaReceptor();",
            "if(!t.includes('Nenhum aviso chegou da API')) throw new Error('falta o caso API muda: ' + t);",
            "console.log('ok');",
        ])
        r = self.roda(js)
        self.assertEqual(0, r.returncode, r.stdout + r.stderr[-500:])
        self.assertTrue(r.stdout.startswith('ok'), r.stdout)

    def test_a_nota_so_aparece_com_a_lista_vazia(self):
        i = HTML.index("status.textContent=!rows.length?tr('Nenhum evento recebido.')")
        linha = HTML[i:HTML.index('\n', i)]
        self.assertIn('mostrarNota(list,!rows.length)', linha,
                      'a nota precisa acompanhar exatamente o caso "nenhum evento"')
        mostrar = funcao_js(HTML, 'mostrarNota')
        self.assertIn("if(!vazio){if(n)n.remove();return}", mostrar,
                      'a nota continua na tela quando ja\' ha eventos')

    def test_o_javascript_embarcado_projaria(self):
        bloco = re.findall(r'<script>(.*?)</script>', HTML, re.S)
        self.assertTrue(bloco)
        for n, b in enumerate(bloco):
            with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
                f.write(b)
                caminho = f.name
            try:
                r = subprocess.run(['node', '--check', caminho], capture_output=True, text=True, timeout=120)
                self.assertEqual(0, r.returncode, 'bloco %d: %s' % (n, r.stderr[-400:]))
            finally:
                Path(caminho).unlink()


class CatalogoAutoCuraTest(unittest.TestCase):
    FRASES = [
        'arquivo do histórico ilegível posto em quarentena',
        'arquivo do histórico ilegível descartado',
        'registros antigos removidos do histórico',
        'o histórico cresceu demais e os registros mais antigos foram removidos',
        'Nenhum aviso chegou da API ao aplicativo.',
        'Receptor escutando na porta ',
        'Receptor parado na porta ',
        'aceitos', 'descartados', 'recusados',
    ]

    def test_as_frases_estam_em_todos_os_idiomas(self):
        dados = {}
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            dados[idioma] = json.loads((RAIZ / 'app/src/main/assets/idiomas' / ('%s.json' % idioma))
                                       .read_text(encoding='utf-8'))
        for frase in self.FRASES:
            for idioma in dados:
                with self.subTest(frase=frase[:38], idioma=idioma):
                    self.assertIn(frase, dados[idioma])
                    self.assertTrue(dados[idioma][frase].strip())
            self.assertNotEqual(dados['en'][frase], frase, 'sem traducao: ' + frase)


if __name__ == '__main__':
    unittest.main()
