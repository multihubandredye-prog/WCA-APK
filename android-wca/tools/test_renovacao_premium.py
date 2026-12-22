import unittest
from pathlib import Path
BASE=Path(__file__).resolve().parents[1]/'app/src/main'
class RenovacaoPremiumTest(unittest.TestCase):
    def test_consulta_leitura_e_confirmacao(self):
        net=(BASE/'java/com/wca/independente/PremiumOnline.kt').read_text()
        screen=(BASE/'java/com/wca/independente/RenovacaoPremium.kt').read_text()
        html=(BASE/'assets/renovacao-premium.html').read_text()
        self.assertIn('call("/api?phone=$telefone&_=${System.currentTimeMillis()}")',net)
        self.assertIn('if (resposta.has("registered"))',net)
        self.assertIn('!data.has("registered")',screen)
        self.assertIn('equals("teste", true) && !data.has("registered")',screen)
        self.assertNotIn('Consulta concluída, mas o servidor não confirmou',screen)
        for part in ('pendingRequests','pendingRequest','current == null','telefoneEsperado','consultarRenovacao'):
            self.assertIn(part,screen+net)
        self.assertIn('if(d.name&&!dirty)',html)
        self.assertIn('Seus dados' if False else 'serão enviados ao servidor Premium',html)
        self.assertIn('ENVIAR PEDIDO',html)
        for part in ('ACELERAR PEDIDO','EDITAR PLANO','CANCELAR PEDIDO','WhatsApp','Telegram'):
            self.assertIn(part, html)
        for part in ('Uri.encode(mensagem)', 'mesmoPedido', '/api/premium/cancel-request', 'updatePending'):
            self.assertIn(part,screen+net)
        home=(BASE/'java/com/wca/independente/PedidoPremiumHome.kt').read_text()
        self.assertIn('Pedido Premium pendente', home)
        self.assertIn('VER PEDIDO', home)
        # 1.0.57: o cartao deixou de consultar a cada 60 s; ele exibe a ultima
        # resposta e so vai a rede no VER PEDIDO / VERIFICAR PREMIUM / ciclo de 6 h.
        self.assertIn('fun recebeuPedido', home)
        self.assertNotIn('60_000L', home)
        self.assertIn("PremiumForm.consultar()",html)
