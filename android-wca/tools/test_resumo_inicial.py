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
        self.assertIn('abaixoDoCartao.addView(resumoApp', trecho)
        self.assertIn('conteudo.addView(abaixoDoCartao)', trecho)

    def test_resumo_e_atalhos_so_na_aba_instalacao(self):
        # Print de 09/12 11:53: os blocos apareciam embaixo da aba CONEXOES,
        # repetindo o que a propria aba mostra. Agora somem com o painel.
        self.assertIn('abaixoDoCartao.visibility = panel.visibility', MAIN)
        # A atribuicao vem logo DEPOIS da linha que decide o painel.
        i = MAIN.index('abaixoDoCartao.visibility = panel.visibility')
        contexto = MAIN[i-160:i+120]
        self.assertIn('panel.visibility = if (index == 0) View.VISIBLE else View.GONE', contexto)
        # E o grupo e' criado e pendurado no conteudo antes de tudo isso.
        antes = MAIN[:MAIN.index('abaixoDoCartao.visibility = panel.visibility')]
        self.assertIn('val abaixoDoCartao = LinearLayout(this)', antes)
        self.assertIn('conteudo.addView(abaixoDoCartao)', antes)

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
    def test_cinco_atalhos_com_destino_de_verdade(self):
        for id_ in ('"novo"', '"tarefas"', '"conexoes"', '"envios"', '"recebimentos"'):
            self.assertIn(id_, ATALHOS)
        trecho = MAIN[MAIN.index('AtalhosRapidos(this) { id ->'):]
        trecho = trecho[:trecho.index('}.let')] if '}.let' in trecho else trecho[:1400]
        self.assertIn('"novo" -> selecionarAba?.invoke(3)', trecho)
        self.assertIn('"tarefas" -> selecionarAba?.invoke(2)', trecho)
        self.assertIn('"conexoes" -> selecionarAba?.invoke(1)', trecho)
        self.assertIn('"envios" -> selecionarAba?.invoke(3)', trecho)
        self.assertIn('"recebimentos" -> selecionarAba?.invoke(4)', trecho)

    def test_atualizar_saiu(self):
        # Pedido de 09/12: "Verificar atualizações" no atalho confundia com
        # atualizar os dados da tela.
        self.assertNotIn('"atualizar"', ATALHOS)
        self.assertNotIn('"atualizar" ->', MAIN)
        self.assertFalse((ROOT / 'app/src/main/res/drawable/ic_atalho_atualizar.xml').exists())

    def test_icone_vetorial_em_cada_atalho(self):
        for nome in ('ic_atalho_novo', 'ic_atalho_perfis', 'ic_atalho_conexoes',
                     'ic_atalho_envios', 'ic_atalho_recebimentos'):
            self.assertIn(nome, ATALHOS)
            arquivo = ROOT / 'app/src/main/res/drawable' / (nome + '.xml')
            self.assertTrue(arquivo.exists(), nome)
            self.assertIn('<vector', arquivo.read_text(encoding='utf-8'))

    def test_resumo_depois_de_usar_um_atalho(self):
        self.assertIn('atualizarResumoApp()', MAIN)
        self.assertGreaterEqual(MAIN.count('atualizarResumoApp()'), 3)


class HistoricoGrandeTest(unittest.TestCase):
    """Pedido de 09/12: 50 eventos era pouco; o limite passou a 5.000."""

    def setUp(self):
        self.historico = (ROOT / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text(encoding='utf-8')

    def test_limite_de_5000(self):
        self.assertIn('const val MAX_EVENTOS = 5_000', self.historico)
        self.assertIn('require(arr.length() <= MAX_EVENTOS)', self.historico)
        self.assertIn('(current.length() - (MAX_EVENTOS - 1))', self.historico)

    def test_trava_de_bytes_continua(self):
        # O arquivo cresce: o limite de bytes e' a proteção que sobrou.
        self.assertIn('MAX_BYTES', self.historico)

    def test_aba_nao_manda_base64(self):
        # 5.000 fotos em base64 = centenas de MB de texto na ponte do WebView.
        tela = (ROOT / 'app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('preview_arquivo', tela)
        self.assertNotIn('MiniaturasReceiver.ler(', tela)
        self.assertIn('allowFileAccess=true', tela)
        html = (ROOT / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')
        self.assertIn('preview_arquivo', html)
        self.assertNotIn('preview_data', html)


class RecebidasHojeTest(unittest.TestCase):
    """O resumo passou a contar o DIA, pela data local do aparelho."""

    def test_data_local_gravada_em_cada_evento(self):
        registro = (ROOT / 'app/src/main/java/com/wca/independente/receiver/RegistroEvento.java').read_text(encoding='utf-8')
        self.assertIn('"recebido_local"', registro)
        self.assertIn('SimpleDateFormat("yyyy-MM-dd"', registro)

    def test_contagem_usa_a_data_local(self):
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp()'):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('recebido_local', trecho)
        self.assertIn('TimeZone.getDefault()', trecho)
        self.assertIn('recebida hoje', RESUMO)

    def test_resumo_recarrega_depois_das_janelas(self):
        # Limpar histórico e editar perfil não podem exigir sair e entrar no app.
        for alvo in ('dialogoReceiver = null; telaRecebimentos = null }; atualizarResumoApp()',
                     'dialogoEnvios = null; telaEnvios = null }; atualizarResumoApp()',
                     'dialogoListaPerfis=null;atualizarResumoApp()'):
            self.assertIn(alvo, MAIN)
        self.assertIn('telaRecebimentos?.atualizarAgora(); atualizarResumoApp()', MAIN)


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
