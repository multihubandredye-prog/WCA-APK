"""Travas do resumo e dos atalhos da tela inicial (pedido de 09/12).

O print mostrava mais de um terco da tela vazia entre o cartao principal e o
anel do WhatsApp. A solucao aprovada foi o resumo do que existe no aparelho
mais quatro atalhos. A dica do dia foi descartada pelo proprio usuario (daria
manutencao e repetiria com o tempo), entao o teste tambem garante que ela nao
voltou escondida no codigo.
"""
import re
import unittest
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
MAIN = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
RESUMO = (ROOT / 'app/src/main/java/com/wca/independente/CartaoResumo.kt').read_text(encoding='utf-8')
ATALHOS = (ROOT / 'app/src/main/java/com/wca/independente/AtalhosRapidos.kt').read_text(encoding='utf-8')


class ResumoNaTelaInicialTest(unittest.TestCase):
    def test_resumo_fica_logo_abaixo_do_cartao(self):
        # Nao pode ir para o rodape: o rodape e' fixo no fundo (FrameLayout), e o
        # vazio estava ENTRE o cartao e o anel. O resumo entra no "conteudo".
        trecho = MAIN[MAIN.index('resumoApp = CartaoResumo(this)'):]
        self.assertIn('conteudo.addView(resumoApp', trecho)

    def test_numeros_vem_do_que_ja_existe_no_aparelho(self):
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp()'):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('ArmazenamentoFluxos.listar(applicationContext)', trecho)
        self.assertIn('ArmazenamentoEnvios.listar(applicationContext)', trecho)
        self.assertIn('HistoricoReceiver.listar(applicationContext)', trecho)
        # Leitura de banco/arquivo fora da thread da tela.
        self.assertIn('worker.execute', trecho)
        self.assertIn('ui {', trecho)
        # Qualquer falha vira 0: o resumo nunca derruba a tela.
        self.assertEqual(trecho.count('getOrDefault(0)'), 3)

    def test_contador_de_perfis_conta_so_ativos(self):
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp()'):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('optBoolean("ativo") == true', trecho)

    def test_sem_dica_do_dia(self):
        for fonte in (MAIN, RESUMO, ATALHOS):
            self.assertNotIn('Dica do dia', fonte)


class AtalhosTest(unittest.TestCase):
    def test_quatro_atalhos_com_destino_de_verdade(self):
        for id_ in ('"novo"', '"perfis"', '"conexoes"', '"atualizar"'):
            self.assertIn(id_, ATALHOS)
        trecho = MAIN[MAIN.index('AtalhosRapidos(this) { id ->'):]
        trecho = trecho[:trecho.index('}.let')] if '}.let' in trecho else trecho[:1200]
        self.assertIn('"novo" -> selecionarAba?.invoke(3)', trecho)
        self.assertIn('"perfis" -> selecionarAba?.invoke(2)', trecho)
        self.assertIn('"conexoes" -> selecionarAba?.invoke(1)', trecho)
        self.assertIn('"atualizar" -> verificarAtualizacoes(true)', trecho)

    def test_icone_vetorial_em_cada_atalho(self):
        for nome in ('ic_atalho_novo', 'ic_atalho_perfis', 'ic_atalho_conexoes', 'ic_atalho_atualizar'):
            self.assertIn(nome, ATALHOS)
            arquivo = ROOT / 'app/src/main/res/drawable' / (nome + '.xml')
            self.assertTrue(arquivo.exists(), nome)
            self.assertIn('<vector', arquivo.read_text(encoding='utf-8'))

    def test_resumo_depois_de_usar_um_atalho(self):
        self.assertIn('atualizarResumoApp()', MAIN)
        self.assertGreaterEqual(MAIN.count('atualizarResumoApp()'), 3)


class ResumoTraduzidoTest(unittest.TestCase):
    def test_rotulos_no_catalogo(self):
        import json
        d = json.loads((ROOT / 'app/src/main/assets/idiomas/pt.json').read_text(encoding='utf-8'))
        for frase in ('Resumo do aplicativo', 'Atalhos', 'Novo envio', 'Perfis', 'Conexões',
                      'Atualizar', 'perfil ativo', 'perfis ativos', 'envio salvo', 'envios salvos',
                      'recebido', 'recebidos', 'Aplicativo'):
            self.assertIn(frase, d, frase)


if __name__ == '__main__':
    unittest.main()
