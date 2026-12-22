"""Pedido Premium já atendido não pode continuar aparecendo como pendente.

Caso real (07/12/2026): o painel ativou o plano — o histórico mostra o pagamento
do dia 07/12 ampliando a validade até 08/01/2027 — mas o documento do usuário
ficou com o pedido na fila (`pending_activation`). O app mostrava o que o
servidor mandava, e o cartão "Pedido Premium pendente" não saía da tela.

A consulta é dinâmica (kotlinc não está disponível aqui), então este teste roda
a mesma regra em Python: se ela mudar em `PremiumOnline`, o teste tem de mudar
junto. As duas datas de referência vêm da resposta real da API.
"""
import pathlib
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
FONTE = (APP / 'app/src/main/java/com/wca/independente/PremiumOnline.kt').read_text()


def pending(data):
    """Mesma decisão de PremiumOnline.pendingOrder."""
    if ja_atendido(data):
        return None
    lista = data.get('pendingRequests') or []
    if lista:
        return lista[-1]
    item = data.get('pendingRequest')
    if item and item.get('status') == 'pending_activation':
        return item
    return None if data.get('status') != 'pending_activation' else data


def ja_atendido(data):
    """Mesma decisão de PremiumOnline.alreadyHandled."""
    if str(data.get('status', '')).lower() == 'pending_activation':
        return False
    pedidos = data.get('pendingRequests') or []
    pedido = pedidos[-1] if pedidos else data.get('pendingRequest')
    if not pedido:
        return False
    pagamentos = data.get('payments') or []
    pedido_em = pedido.get('lastRequestAt') or pedido.get('requestedAt') or ''
    plano = (pedido.get('requestedPlan') or '').strip()
    valor = (pedido.get('requestedAmount') or '').strip()
    for p in pagamentos:
        pago_em = p.get('date') or ''
        if pedido_em and pago_em and pago_em >= pedido_em:
            return True
        origem = p.get('fromRequest') or {}
        if pedido_em and origem.get('lastRequestAt') == pedido_em:
            return True
        if plano and plano == (p.get('plan') or '').strip() and \
                valor and valor == (p.get('amount') or '').strip() and pago_em:
            return True
    return False


class PedidoJaAtendidoTest(unittest.TestCase):
    def resposta_real(self, com_pagamento):
        # recorte fiel da API em 07/12/2026
        dados = {
            'nome': 'Andredye', 'status': 'premium', 'expiracao': '2027-01-08',
            'pendingRequests': [{
                'requestId': 'req-mxd6f7ue-3a94fc7f',
                'status': 'pending_activation',
                'requestedPlan': '1 mês', 'requestedAmount': 'R$ 35,00',
                'lastRequestAt': '2026-12-07T11:17:55.045Z',
            }],
            'pendingRequest': {
                'requestId': 'req-mxd6f7ue-3a94fc7f',
                'status': 'pending_activation',
                'requestedPlan': '1 mês', 'requestedAmount': 'R$ 35,00',
                'lastRequestAt': '2026-12-07T11:17:55.045Z',
            },
        }
        if com_pagamento:
            dados['payments'] = [
                {'date': '2026-11-17T18:53:57.785Z', 'plan': 'premium', 'amount': 'R$ 35,00'},
                {'date': '2026-12-07T11:18:18.854Z', 'plan': 'premium', 'amount': 'R$ 35,00'},
            ]
        return dados

    def test_pedido_pago_deixa_de_ser_pendente(self):
        self.assertIsNone(pending(self.resposta_real(com_pagamento=True)))

    def test_pedido_sem_pagamento_continua_pendente(self):
        # nada de esconder pedido em aberto: só some quando há pagamento
        self.assertIsNotNone(pending(self.resposta_real(com_pagamento=False)))

    def test_pagamento_anterior_ao_pedido_nao_conta(self):
        dados = self.resposta_real(com_pagamento=True)
        dados['payments'] = [
            {'date': '2026-11-17T18:53:57.785Z', 'plan': 'premium', 'amount': 'R$ 35,00'}]
        self.assertIsNotNone(pending(dados))

    def test_pagamento_do_mesmo_instante_conta(self):
        dados = self.resposta_real(com_pagamento=True)
        dados['pendingRequests'][0]['lastRequestAt'] = '2026-12-07T11:18:18.854Z'
        dados['pendingRequest']['lastRequestAt'] = '2026-12-07T11:18:18.854Z'
        self.assertIsNone(pending(dados))

    def test_plano_e_valor_iguais_com_pagamento_contam(self):
        # o painel grava o plano/valor do pedido no pagamento; data ilegível não
        # pode fazer o pedido reaparecer
        dados = self.resposta_real(com_pagamento=True)
        dados['pendingRequests'][0]['lastRequestAt'] = 'sem data'
        dados['pendingRequest']['lastRequestAt'] = 'sem data'
        dados['payments'][-1]['plan'] = '1 mês'
        dados['payments'][-1]['amount'] = 'R$ 35,00'
        self.assertIsNone(pending(dados))

    def test_conta_ainda_nao_ativada_nao_esconde_pedido(self):
        # status pending_activation = o pedido é a única coisa que o usuário tem
        dados = self.resposta_real(com_pagamento=True)
        dados['status'] = 'pending_activation'
        self.assertIsNotNone(pending(dados))

    def test_regra_esta_no_codigo_do_app(self):
        # contrato: a consulta usa alreadyHandled() antes de devolver o pedido
        self.assertIn('fun alreadyHandled(', FONTE)
        self.assertIn('if (alreadyHandled(data)) return null', FONTE)
        self.assertIn('data.optJSONArray("payments")', FONTE)

    def test_conferencia_usa_o_historico_publico(self):
        # A consulta pública (/api) NÃO traz payments — foi por isso que a 1.0.51
        # não resolveu: o app tentava comparar com uma lista que nunca chegava.
        # O histórico é público e lista os pagamentos em `history`.
        self.assertIn('/api/premium/history', FONTE)
        self.assertIn('fun orderAlreadyPaid(', FONTE)
        self.assertIn('optJSONArray("history")', FONTE)
        for tela in ('PedidoPremiumHome.kt', 'RenovacaoPremium.kt'):
            texto = (APP / 'app/src/main/java/com/wca/independente' / tela).read_text()
            with self.subTest(tela=tela):
                self.assertIn('PremiumOnline.orderAlreadyPaid(', texto)

    def test_historico_real_marca_o_pedido_como_pago(self):
        # recorte da resposta real de /api/premium/history em 07/12/2026
        historico = {
            'success': True, 'status': 'premium', 'currentExpiration': '2027-01-08',
            'history': [
                {'activatedAt': '2026-11-17T18:53:57.785Z', 'periodEnd': '2026-12-08'},
                {'activatedAt': '2026-12-07T11:18:18.854Z', 'periodEnd': '2027-01-08'},
            ],
        }
        pedido = {'requestId': 'req-mxd6f7ue-3a94fc7f',
                  'lastRequestAt': '2026-12-07T11:17:55.045Z'}
        pagamentos = historico['history']
        pago = any(p['activatedAt'] >= pedido['lastRequestAt'] for p in pagamentos)
        self.assertTrue(pago, 'o pagamento das 11:18 atende o pedido das 11:17')

    def test_pedido_anterior_ao_ultimo_pagamento_nao_conta(self):
        # pedido novo, feito DEPOIS do último pagamento, continua pendente
        pedido = {'lastRequestAt': '2026-12-20T10:00:00.000Z'}
        pagamentos = [{'activatedAt': '2026-12-07T11:18:18.854Z'}]
        pago = any(p['activatedAt'] >= pedido['lastRequestAt'] for p in pagamentos)
        self.assertFalse(pago)


if __name__ == '__main__':
    unittest.main()


class ErroLegivelTest(unittest.TestCase):
    """A janela de erro precisa dizer o motivo, nao um texto generico."""

    def test_motivo_real_aparece_na_tela(self):
        renovacao = (APP / 'app/src/main/java/com/wca/independente/RenovacaoPremium.kt').read_text()
        self.assertIn('val motivo = result.exceptionOrNull()?.message', renovacao)
        self.assertIn('falha(${JSONObject.quote(motivo)})', renovacao)
        # o texto generico sumiu
        self.assertNotIn('"Não foi possível confirmar o envio. Verifique os pedidos pendentes antes de tentar novamente."',
                         renovacao.split('} else if (dialog.isShowing)')[1][:600])

    def test_falha_reconsulta_o_servidor(self):
        renovacao = (APP / 'app/src/main/java/com/wca/independente/RenovacaoPremium.kt').read_text()
        trecho = renovacao[renovacao.index('falha(${JSONObject.quote(motivo)})'):]
        self.assertIn('consultarStatus()', trecho[:400])

    def test_pedido_existente_e_atualizado_nao_duplicado(self):
        # `updated = true`: o servidor reaproveita o pedido pendente e troca o plano
        renovacao = (APP / 'app/src/main/java/com/wca/independente/RenovacaoPremium.kt').read_text()
        self.assertIn('data.optBoolean("updated", false)', renovacao)
        self.assertIn('O pedido pendente foi atualizado com o novo plano', renovacao)
