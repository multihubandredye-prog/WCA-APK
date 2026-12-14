# -*- coding: utf-8 -*-
"""Aprovou no painel -> a validade tem de mudar na hora, sem esperar o ciclo de 6h.

Caso real (14/12/2026): o pedido `req-mxmmupml-5b7b0574` foi aprovado às
09:43 (de Brasília) e a API passou a responder `status: premium` /
`expiracao: 2027-01-14`. No aplicativo o cartão de pedido sumiu -- porque
`PedidoPremiumHome.aplicar` viu `pending == null` -- mas o corpo da resposta,
que já trazia a data nova, foi descartado junto. A tela continuou mostrando o
prazo velho até o `MonitorLicencaJob` (periodicidade de 6h) ou até alguém
tocar em "VERIFICAR PREMIUM".

A correção não adiciona requisição: extrai de `atualizarSilencioso` o
`aplicarResposta(context, data, phone)` e chama ele no instante em que o
cartão vai embora, com o payload que já está em mãos.

Como no resto da suíte, a regra é reimplementada aqui em Python (kotlinc não
existe no ambiente); se a regra mudar em `PremiumOnline.kt`, este teste muda
junto. As datas vêm da resposta real medida na API.

    python3 android-wca/tools/test_aplicar_resposta_apos_pedido.py
"""
import pathlib
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
ONLINE = (APP / 'app/src/main/java/com/wca/independente/PremiumOnline.kt').read_text()
CARTAO = (APP / 'app/src/main/java/com/wca/independente/PedidoPremiumHome.kt').read_text()


def deve_aplicar(data, hoje, phone_local, phone_consultado):
    """Mesma decisão de PremiumOnline.aplicarResposta. None = não toca na licença."""
    if not (10 <= len(phone_consultado) <= 15):
        return None
    status = (data.get('status') or '').lower()
    if status not in ('premium', 'expired'):
        return None
    expiracao = data.get('expiracao')
    if not expiracao:
        return None
    # Estado e data incoerentes não rebaixam nem promovem.
    if status == 'premium' and expiracao < hoje:
        return None
    if status == 'expired' and expiracao >= hoje:
        return None
    if phone_local != phone_consultado:
        return None
    return {'tipo': 'premium', 'expiracao': expiracao}


class AplicarRespostaTest(unittest.TestCase):
    def test_a_resposta_do_dia_aplica_a_data_nova(self):
        got = deve_aplicar({'status': 'premium', 'expiracao': '2027-01-14', 'nome': 'Andredye'},
                           '2026-12-14', '558197573129', '558197573129')
        self.assertEqual(got['expiracao'], '2027-01-14')

    def test_incoerencia_premium_com_data_passada_nao_promove(self):
        self.assertIsNone(deve_aplicar({'status': 'premium', 'expiracao': '2026-12-01'},
                                       '2026-12-14', '558197573129', '558197573129'))

    def test_incoerencia_expired_com_data_futura_nao_rebaixa(self):
        self.assertIsNone(deve_aplicar({'status': 'expired', 'expiracao': '2027-01-14'},
                                       '2026-12-14', '558197573129', '558197573129'))

    def test_modo_teste_nao_vira_premium(self):
        # Status fora de premium/expired não pode sobrescrever a licença local.
        self.assertIsNone(deve_aplicar({'status': 'trial', 'expiracao': '2027-01-14'},
                                       '2026-12-14', '558197573129', '558197573129'))

    def test_numero_que_mudou_durante_a_consulta_nao_aplica(self):
        self.assertIsNone(deve_aplicar({'status': 'premium', 'expiracao': '2027-01-14'},
                                       '2026-12-14', '5581999990000', '558197573129'))


class LigacaoTest(unittest.TestCase):
    def test_aplicar_resposta_existe(self):
        self.assertIn('fun aplicarResposta(context: Context, data: JSONObject', ONLINE)

    def test_atualizar_silencioso_delega_sem_duplicar_a_regra(self):
        self.assertIn('return aplicarResposta(context, data, phone)', ONLINE)
        # As guardas têm um corpo só: duplicar é como as duas metades divergem.
        self.assertEqual(ONLINE.count('if (status != "premium" && status != "expired") return null'), 1)
        self.assertEqual(
            ONLINE.count('if (RegistroDispositivos.telefonePrincipal(context) != phone) return null'), 1)

    def test_cartao_aplica_antes_de_esconder(self):
        i = CARTAO.find('if (pending == null) {')
        self.assertGreater(i, -1, 'o cartão precisa continuar escondendo quando não há pedido')
        bloco = CARTAO[i:i + 700]
        fim = bloco.find('view.visibility = View.GONE')
        self.assertGreater(fim, -1)
        chamada = bloco.find('PremiumOnline.aplicarResposta(')
        self.assertGreater(chamada, -1, 'sumir o cartão sem aplicar a resposta deixa a validade velha na tela')
        self.assertLess(chamada, fim, 'aplica primeiro, esconde depois')
        self.assertIn('data, phone)', bloco, 'usa o número já lido, não uma nova consulta')

    def test_nada_de_requisicao_nova_nesse_caminho(self):
        i = CARTAO.find('if (pending == null) {')
        bloco = CARTAO[i:i + CARTAO[i:].find('return') + 1]
        for proibido in ('call(', 'consultarRenovacao(', 'PremiumOnline.verificar('):
            self.assertNotIn(proibido, bloco, f'{proibido} acrescentaria rede onde já há resposta')


if __name__ == '__main__':
    unittest.main()
