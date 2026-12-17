# -*- coding: utf-8 -*-
"""
16/12 — Chave Pix de pagamento no cartão do pedido e no diálogo de renovação.

O pedido premium se paga por Pix e não existia lugar nenhum com a chave para
copiar. A chave vira dado do SERVIDOR (fonte única: troca de banco = troca em um
lugar, todos os aplicativos mostram a chave nova), com cache local e regras
anti-chave-velha. Ver ChavePix.kt.
"""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
API = ROOT / 'wca-apk-api-own' if (ROOT / 'wca-apk-api-own').is_dir() else Path('/home/user/wca-apk-api-own')


@unittest.skipUnless(API.is_dir(), 'repositório da API não presente neste checkout')
class ChavePixServidorTest(unittest.TestCase):
    """A fonte única mora no servidor: GET público + POST admin."""

    def setUp(self):
        self.pix = (API / 'api/premium/pix.js').read_text(encoding='utf-8')
        self.admin = (API / 'api/admin/index.js').read_text(encoding='utf-8')
        self.despacho = (API / 'api/index.js').read_text(encoding='utf-8')
        self.rotas = (API / 'vercel.json').read_text(encoding='utf-8')

    def test_leitura_publica_vem_do_documento_administrativo(self):
        self.assertIn("getDocument(COLLECTION_ADMIN, 'pix')", self.pix)
        self.assertIn('configured: false', self.pix, 'sem chave configurada: resposta honesta')
        self.assertIn('key: chave', self.pix)

    def test_escrita_somente_pela_rota_administrativa(self):
        self.assertIn("rota === '/api/admin/pix'", self.admin)
        self.assertIn('isAdminRequest(req)', self.admin, 'a chave admin protege a troca')
        self.assertIn('normalizarChavePix', self.admin)
        self.assertIn('Informe o nome do titular da chave.', self.admin)

    def test_normalizacao_aceita_os_formatos_que_o_usuario_digita(self):
        self.assertIn("'+55' + soDigitos", self.admin, 'telefone vira E.164, o que o banco cola')
        self.assertIn("tipo: 'email'", self.admin)
        self.assertIn("tipo: 'aleatoria'", self.admin)
        self.assertIn("tipo: 'cpf'", self.admin)
        self.assertIn("tipo: 'cnpj'", self.admin)

    def test_rotas_publicadas(self):
        self.assertIn("'pix': () => require('./premium/pix')", self.despacho)
        self.assertIn('/api/premium/pix', self.rotas)
        self.assertIn('rota=pix', self.rotas)


class ChavePixRegrasTest(unittest.TestCase):
    """Anti-chave-velha: o app nunca pode mostrar uma chave que já foi trocada."""

    def setUp(self):
        self.pix = (BASE / 'java/com/wca/independente/ChavePix.kt').read_text(encoding='utf-8')
        self.cartao = (BASE / 'java/com/wca/independente/CartaoPix.kt').read_text(encoding='utf-8')
        self.html = (BASE / 'assets/renovacao-premium.html').read_text(encoding='utf-8')

    def test_cache_vale_sete_dias_e_cache_velho_nao_mostra_chave(self):
        self.assertIn('7L * 24 * 60 * 60 * 1000', self.pix)
        f = self.pix.split('fun paraExibirAgora')[1].split('fun buscar')[0]
        self.assertIn('System.currentTimeMillis() - recebida <= SETE_DIAS_MS', f)
        self.assertIn('cache else null', self.pix, 'cache velho: null, sem chave nenhuma')

    def test_reserva_de_fabrica_so_sem_cache(self):
        f = self.pix.split('fun paraExibirAgora')[1].split('fun buscar')[0]
        self.assertIn('cacheAtual(contexto) ?: return RESERVA', f)
        self.assertIn('val RESERVA = Dados("+5581997573129"', self.pix)

    def test_baixar_nao_confia_em_resposta_sem_chave(self):
        f = self.pix.split('private fun baixar')[1]
        self.assertIn('if (!json.optBoolean("configured")) return null', f)
        self.assertIn('if (chave.isBlank()) return null', f)

    def test_mostra_e_copia_o_mesmo_texto_do_cartao_de_referencia(self):
        # 16/12: o usuário quer "81997573129" na tela -- igual ao card do WhatsApp
        # -- e o botão copia exatamente o que está na tela.
        self.assertIn('return c.substring(3)', self.pix, 'telefone perde o +55 na exibição')
        self.assertIn('ClipData.newPlainText("Chave Pix", formatar(dados))', self.pix)
        self.assertIn("copiarChavePix(p.linha||p.chave||'')", self.html)
        self.assertIn('fun copiarTexto', self.pix)


class CartaoVisualTest(unittest.TestCase):
    """O card segue a referência do usuário (Pix do WhatsApp): ícone, nome, celular, copiar."""

    def setUp(self):
        self.cartao = (BASE / 'java/com/wca/independente/CartaoPix.kt').read_text(encoding='utf-8')
        self.home = (BASE / 'java/com/wca/independente/PedidoPremiumHome.kt').read_text(encoding='utf-8')
        self.renov = (BASE / 'java/com/wca/independente/RenovacaoPremium.kt').read_text(encoding='utf-8')
        self.html = (BASE / 'assets/renovacao-premium.html').read_text(encoding='utf-8')

    def test_cartao_na_home_no_momento_do_pagamento(self):
        self.assertIn('private val cartaoPix = CartaoPix(activity)', self.home)
        self.assertIn('view.addView(cartaoPix.view', self.home)
        self.assertIn('cartaoPix.carregar()', self.home)

    def test_dialogo_injeta_e_atualiza_a_chave(self):
        self.assertIn('.put("pix", pixInicial)', self.renov)
        self.assertIn('@JavascriptInterface fun copiarChavePix(chave: String)', self.renov)
        self.assertIn('web.evaluateJavascript("pixDados(', self.renov)

    def test_html_tem_o_card_com_botao_de_copiar(self):
        self.assertIn('id="pixCard"', self.html)
        self.assertIn('PremiumForm.copiarChavePix', self.html)
        self.assertIn("trUi('Copiar chave Pix')", self.html)
        self.assertIn('id="pixAviso"', self.html)

    def test_sem_chave_o_cartao_diz_a_verdade(self):
        self.assertIn('Não foi possível obter a chave Pix agora. Fale com o suporte.', self.cartao)
        self.assertIn('Não foi possível obter a chave Pix agora. Fale com o suporte.', self.html)


class FrasesNoCatalogoTest(unittest.TestCase):
    FRASES = ["Pague com Pix", "Celular", "Copiar chave Pix", "Chave Pix copiada",
              "Não foi possível obter a chave Pix agora. Fale com o suporte."]

    def test_cinco_frases_nos_cinco_catalogos(self):
        for i in ('pt', 'en', 'it', 'fr', 'ru'):
            d = json.loads((BASE / ('assets/idiomas/%s.json' % i)).read_text(encoding='utf-8'))
            for frase in self.FRASES:
                self.assertIn(frase, d, '%s.json sem %r' % (i, frase))


if __name__ == '__main__':
    unittest.main()
