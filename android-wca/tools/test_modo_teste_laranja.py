import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class ModoTesteLaranjaTest(unittest.TestCase):
    """O modo teste precisa se distinguir visualmente do Premium."""

    def setUp(self):
        self.premium = (BASE / 'java/com/wca/independente/Premium.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_cores_definidas(self):
        self.assertIn('val verde = 0xffb5fb2a', self.premium)
        self.assertIn('val laranja = 0xffffa726', self.premium)

    def test_teste_usa_laranja(self):
        corpo = self.premium[self.premium.index('val emTeste'):]
        corpo = corpo[:corpo.index('label.setTextColor')]
        self.assertIn('laranja', corpo)
        self.assertIn('verde', corpo)

    def test_premium_perto_de_vencer_nao_fica_laranja(self):
        """Laranja e do modo teste. No Premium quem avisa e o vermelho dos dias."""
        corpo = self.premium[self.premium.index('val emTeste'):]
        corpo = corpo[:corpo.index('label.setTextColor')]
        # o alerta de vencimento nao pode pintar a linha inteira de laranja
        self.assertNotIn('alerta -> laranja', corpo)
        self.assertIn('diasValidade.setTextColor(if (alerta && !emTeste) vermelho else cor)', self.premium)
        self.assertIn('private val vermelho = 0xffff5252', self.premium)
        # no teste a validade continua laranja, so os dias ficam vermelhos
        self.assertNotIn('alerta && !emTeste) vermelho else laranja', self.premium)

    def test_botao_de_renovar_nao_repete_o_aviso(self):
        # Pedido de 21/12: a contagem de dias ja aparece no topo do cartao; o
        # botao Renovar Premium nao repete "RENOVE: X dias restantes".
        botao = (BASE / 'java/com/wca/independente/BotaoRenovacaoPremium.kt').read_text()
        self.assertNotIn('RENOVE', botao)
        self.assertNotIn('avisoPerto', botao)
        self.assertNotIn('botaoRenovar.avisoPerto', self.premium)

    def test_legenda_do_botao_e_fixa(self):
        """Sem o aviso repetido, a legenda fica so no texto fixo, sem piscar."""
        botao = (BASE / 'java/com/wca/independente/BotaoRenovacaoPremium.kt').read_text()
        self.assertIn('Renovar assinatura e manter acesso', botao)
        self.assertIn('textoLegenda', botao)
        self.assertNotIn('comecarPisca', botao)
        self.assertNotIn('PropertyValuesHolder', botao)

    def test_domino_nao_repete_mais(self):
        """07/12: a repetição de 1 s foi recusada junto com a cascata de abertura.

        O teste antigo cobrava justamente o ciclo periódico. Ele ficou ao
        contrário de propósito: se alguém reintroduzir o intervalo, quebra aqui.
        """
        self.assertNotIn('INTERVALO_DOMINO_MS', self.main)
        self.assertNotIn('ondaPeriodica', self.main)
        # A abertura também não dispara mais a onda.
        self.assertNotIn('abas.onda()', self.main)
        # A mola da troca de aba continua no lugar.
        self.assertIn('animator.toque(index)', self.main)

    def test_texto_do_teste_continua_explicito(self):
        self.assertIn('MODO TESTE', self.premium)

    def test_campo_do_numero_espera_a_conexao(self):
        corpo = self.main[self.main.index('val preparando'):]
        corpo = corpo[:corpo.index('primeiroNumero.isEnabled')]
        self.assertIn('conexao em andamento', corpo.lower().replace('conexão em andamento','conexao em andamento'))
        # o campo so aparece depois de preparar
        self.assertIn('primeiraListaVazia && !preparando', corpo)


if __name__ == '__main__':
    unittest.main()
