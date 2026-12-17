# -*- coding: utf-8 -*-
"""Guardas do PremiumOnline depois do corte para a API própria (14/12).

    python3 android-wca/tools/test_premium_online.py

Duas coisas mudaram e as duas têm de continuar mudadas:

1. A BASE passou a ser ``wca-apk-api.vercel.app`` -- a API que atende o push FCM v1
   e aceita ``userId`` nas rotas administrativas. O ``TrialServidor`` já apontava
   para ela; o ``PremiumOnline`` era o último pedaço preso no servidor antigo.
2. Caminho de escrita (pedido, cancelamento) só é aceito quando o servidor AFIRMA
   ``success: true``. Antes ``data.optBoolean("success", true)`` devolvia ``true``
   também quando o campo não existia, ou seja, resposta vazia contava como
   confirmação -- era assim que a fila ganhava pedido fantasma.

Consulta simples continua tolerante: resposta parcial não pode apagar a licença
local (é o combinado em ``atualizarSilencioso``).
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
ARQUIVO = BASE / 'java/com/wca/independente/PremiumOnline.kt'

API_NOVA = 'https://wca-apk-api.vercel.app'
API_VELHA = 'wca-api-three-alpha.vercel.app'

# Os caminhos que o aplicativo chama existem na API própria (verificados ao vivo
# em 14/12: / e /api devolvem status/expiracao/nome, history devolve activatedAt).
CAMINHOS_CONHECIDOS = ('/?phone=', '/api?phone=', '/api/premium/history',
                       '/api/premium/request', '/api/premium/cancel-request',
                       '/api/premium/asaas-cobranca', '/api/premium/asaas-status')


class PremiumOnlineTest(unittest.TestCase):
    def setUp(self):
        self.s = ARQUIVO.read_text(encoding='utf-8')

    def test_fala_com_a_api_propria(self):
        self.assertIn(f'private const val BASE = "{API_NOVA}"', self.s)

    def test_nao_sobra_referencia_ao_servidor_antigo(self):
        # O corte tem de ser inteiro: metade no servidor novo e metade no antigo
        # é o estado em que o push nunca chega (fila em um, ativação no outro).
        self.assertNotIn(API_VELHA, self.s)

    def test_escrever_exige_success_verdadeiro(self):
        self.assertIn('val escritaOk = body == null || sucessoAfirmado(data)', self.s)
        self.assertIn('check(code in 200..299 && escritaOk && leituraOk)', self.s)

    def test_sucesso_afirmado_nao_e_padrao_generoso(self):
        # Ausente ou null NÃO é confirmação; só booleano true ou a string "true".
        helper = self.s.split('private fun sucessoAfirmado')[1].split('\n    }')[0]
        self.assertIn('is Boolean -> s', helper)
        self.assertIn('is String -> s.trim().equals("true", ignoreCase = true)', helper)
        self.assertIn('else -> false', helper)

    def test_consulta_continua_tolerante(self):
        # GET sem sucesso:false não é rebaixamento; a licença local só muda com
        # resposta que o chamador reconhece (status na lista da Central).
        self.assertIn('val leituraOk = body != null || data.opt("success")?.toString()?.lowercase() != "false"', self.s)

    def test_history_nao_tem_tautologia(self):
        # A linha antiga era `optString("success").equals("true") || optBoolean("success", true)`:
        # sempre verdadeira, portanto nunca recusava nada.
        self.assertNotIn('|| resposta.optBoolean("success", true)', self.s)
        self.assertIn('check(sucessoAfirmado(resposta))', self.s)

    def test_usa_so_os_caminhos_que_a_api_conhece(self):
        chamados = set(re.findall(r'"(/[^"]*?)(?:\?|\")', self.s))
        for caminho in chamados:
            raiz = caminho.split('?')[0]
            self.assertTrue(any(c.startswith(raiz) for c in CAMINHOS_CONHECIDOS),
                            f'{caminho} não é um caminho da API própria')

    def test_aplicativo_nao_carrega_chave_de_administrador(self):
        # A chave fica no gerenciador (cabeçalho x-admin-key). Quem instala o WCA
        # não pode receber poder de aprovar o próprio Premium.
        self.assertNotIn('x-admin-key', self.s)
        self.assertNotIn('ADMIN_KEY', self.s.upper().replace('X-ADMIN-KEY', ''))

    def test_https_obrigatorio(self):
        self.assertTrue(re.search(r'BASE = "https://', self.s), 'BASE tem de ser HTTPS')
        self.assertNotIn('http://', self.s)


if __name__ == '__main__':
    unittest.main(verbosity=2)
