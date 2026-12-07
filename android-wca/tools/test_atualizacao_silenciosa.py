import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
JAVA = BASE / 'java/com/wca/independente'


class AtualizacaoSilenciosaTest(unittest.TestCase):
    """A assinatura e' conferida no ciclo de 6 h e no botao VERIFICAR PREMIUM.

    Regra nova (1.0.57): abrir o aplicativo NAO consulta o servidor Premium.
    O cartao de pedido tambem nao faz requisicao propria -- ele exibe a ultima
    resposta recebida. Isso evita multiplas chamadas por abertura quando ha
    muitos clientes.
    """

    def setUp(self):
        self.main = (JAVA / 'MainActivity.kt').read_text()
        self.online = (JAVA / 'PremiumOnline.kt').read_text()
        self.cartao = (JAVA / 'PedidoPremiumHome.kt').read_text()
        self.job = (JAVA / 'ControleLicenca.kt').read_text()

    def test_abertura_nao_consulta_o_premium(self):
        trecho = self.main[self.main.index('override fun onCreate'):]
        trecho = trecho[:trecho.index('setContentView') + 2000]
        self.assertNotIn('atualizarSilencioso', trecho,
                         'abrir o aplicativo nao deve consultar o servidor Premium')

    def test_relogio_de_tela_nao_consulta_o_servidor(self):
        self.assertNotIn('CICLOS_POR_CONSULTA_PREMIUM', self.main)
        self.assertNotIn('ciclosPremium', self.main)

    def test_ciclo_de_seis_horas_continua(self):
        self.assertIn('MonitorLicencaJob', self.job)
        self.assertIn('SEIS_HORAS', self.job)
        self.assertIn('PremiumOnline.verificar', self.job)

    def test_botao_verificar_premium_consulta(self):
        self.assertIn('PremiumOnline.verificar(applicationContext)', self.main)

    def test_cartao_nao_faz_requisicao_propria(self):
        corpo = self.cartao[self.cartao.index('fun atualizar'):]
        corpo = corpo[:corpo.index('fun cancelamentoConfirmado')]
        self.assertNotIn('consultarRenovacao', corpo)
        self.assertNotIn('PremiumOnline.pedidoJaPago', corpo)

    def test_cartao_exibe_a_ultima_resposta(self):
        self.assertIn('private fun aplicar(', self.cartao)
        self.assertIn('fun recebeuPedido(', self.cartao)
        self.assertIn('fun renovarAgora(', self.cartao)

    # --- garantias que permanecem (nao confiar em rede) ---
    def test_nao_exige_numero_conectado(self):
        corpo = self.online[self.online.index('fun atualizarSilencioso'):]
        corpo = corpo[:corpo.index('@Synchronized fun verificar')]
        self.assertNotIn('require(', corpo)
        self.assertIn('return null', corpo)

    def test_nao_rebaixa_por_resposta_incoerente(self):
        corpo = self.online[self.online.index('fun atualizarSilencioso'):]
        corpo = corpo[:corpo.index('@Synchronized fun verificar')]
        self.assertIn('if (status == "premium" && expiration.isBefore', corpo)
        self.assertIn('if (status == "expired" && !expiration.isBefore', corpo)

    def test_cartao_so_toca_na_tela_na_thread_principal(self):
        # Bug 1.0.57: o VERIFICAR PREMIUM chama recebeuPedido de dentro do worker,
        # e a atualizacao da View fora da thread principal fecha o aplicativo.
        self.assertIn('Looper.myLooper() != Looper.getMainLooper()', self.cartao)
        corpo = self.cartao[self.cartao.index('fun recebeuPedido'):]
        corpo = corpo[:corpo.index('fun cancelamentoConfirmado')]
        self.assertIn('handler.post', corpo)
        self.assertNotIn('view.visibility', corpo.split('handler.post')[0])

    def test_cartao_nunca_esconde_cobranca_por_erro_de_rede(self):
        corpo = self.cartao[self.cartao.index('private fun aplicar('):]
        corpo = corpo[:corpo.index('fun renovarAgora')]
        self.assertIn('getOrDefault(false)', corpo, 'falha na conferencia mantem o cartao visivel')


if __name__ == '__main__':
    unittest.main()
