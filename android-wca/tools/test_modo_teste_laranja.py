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

    def test_botao_de_renovar_avisa_com_contagem(self):
        botao = (BASE / 'java/com/wca/independente/BotaoRenovacaoPremium.kt').read_text()
        self.assertIn('var avisoPerto', botao)
        self.assertIn('"RENOVE"', botao)
        self.assertIn('pararPisca()', botao)
        self.assertIn('botaoRenovar.avisoPerto = if (alerta) sufixo', self.premium)

    def test_aviso_de_renovacao_e_maior_e_animado(self):
        """Pedido do usuario: ~10% maior e com animacao que salte aos olhos."""
        botao = (BASE / 'java/com/wca/independente/BotaoRenovacaoPremium.kt').read_text()
        # 11 sp -> 12.1 sp (+10%) so quando o aviso esta ativo
        self.assertIn('legenda.textSize = 12.1f', botao)
        self.assertIn('legenda.textSize = 11f', botao)
        self.assertIn('Typeface.BOLD', botao)
        # pulso de escala + brilho, em ciclo curto
        self.assertIn('PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.10f, 1f)', botao)
        self.assertIn('PropertyValuesHolder.ofFloat(View.ALPHA, 1f, .45f, 1f)', botao)
        self.assertIn('duration = 1400', botao)
        # respeita a opcao de desligar animacoes
        self.assertIn('if (!IdiomaWca.animacoes(context)) return', botao)

    def test_domino_repete_a_cada_um_segundo(self):
        self.assertIn('INTERVALO_DOMINO_MS = 1000L', self.main)
        self.assertNotIn('INTERVALO_DOMINO_MS = 5000L', self.main)
        self.assertNotIn('INTERVALO_DOMINO_MS = 3000L', self.main)
        self.assertNotIn('INTERVALO_DOMINO_MS = 2000L', self.main)

    def test_domino_repete_sozinho_enquanto_o_app_esta_na_frente(self):
        self.assertIn('INTERVALO_DOMINO_MS = 1000L', self.main)
        self.assertIn('abas.onda()', self.main)
        self.assertIn('abas.pronta()', self.main)
        # nao repete a onda so por voltar ao app: o ciclo de 5 s cuida disso
        resumo = self.main[self.main.index('override fun onResume()'):]
        resumo = resumo[:resumo.index('private fun abrirRecebimentos')]
        self.assertNotIn('onda(daDireita = true)', resumo)
        self.assertIn('postDelayed(ondaPeriodica', resumo)
        # para quando o app sai da tela
        pausa = self.main[self.main.index('override fun onPause()'):]
        pausa = pausa[:pausa.index('override fun onSaveInstanceState')]
        self.assertIn('removeCallbacks(ondaPeriodica)', pausa)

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
