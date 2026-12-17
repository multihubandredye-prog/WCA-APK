"""Trava do pagamento Pix automático (cobrança dinâmica Asaas), 17/12/2026.

O copia-e-cola estático não avisa ninguém quando é pago. A tela de renovação
ganhou um bloco de cobrança DINÂMICA: o provedor emite a cobrança (valor
travado + QR) e, quando o pagamento cai, o servidor ativa a assinatura sozinho
(webhook ou a própria consulta de situação). Estes pinos seguram o encaixe:

- PremiumOnline: as duas rotas novas e a exigência do CPF do pagador;
- RenovacaoPremium: os métodos da ponte JS que a tela chama;
- renovacao-premium.html: o bloco na tela e o polling de situação;
- catálogos: as frases novas presentes nos CINCO idiomas (o auditor de
  mensagens exige a chave em pt; as demais telas traduzem por ela).
"""
import json
import unittest
from pathlib import Path

BASE = Path(__file__).resolve().parents[1] / 'app' / 'src' / 'main'
JAVA = BASE / 'java/com/wca/independente'
ASSETS = BASE / 'assets'
IDIOMAS = ASSETS / 'idiomas'

FRASES_NOVAS = [
    'PAGAMENTO AUTOMÁTICO',
    'Gere a cobrança, pague e a ativação acontece sozinha.',
    'CPF do pagador',
    'GERAR COBRANÇA',
    'COPIAR CÓDIGO PIX',
    'Aguardando pagamento…',
    'Pagamento confirmado! Ativação automática concluída.',
    'Não foi possível gerar a cobrança. Tente novamente.',
    'Gerando cobrança…',
    'O QR Code ainda está sendo gerado. Toque em verificar em instantes.',
    'PIX COPIA E COLA',
    'Pagando neste mesmo celular? Toque em COPIAR CÓDIGO PIX e cole no seu app do banco. O QR Code é para pagar de outro aparelho.',
    'Pagar com QR Code',
    'Ocultar QR Code',
]


class RedeAsaasTest(unittest.TestCase):
    def setUp(self):
        self.online = (JAVA / 'PremiumOnline.kt').read_text(encoding='utf-8')

    def test_rotas_do_provedor(self):
        self.assertIn('call("/api/premium/asaas-cobranca", body)', self.online)
        self.assertIn('call("/api/premium/asaas-status?paymentId=', self.online)

    def test_cpf_do_pagador_e_exigido_antes_da_rede(self):
        # O Asaas só emite cobrança Pix com CPF/CNPJ do pagador; a recusa aqui
        # evita ida à rede que terminaria em erro do provedor.
        self.assertIn('Informe o CPF ou CNPJ do pagador.', self.online)
        self.assertIn('cpfDigitos.length == 11 || cpfDigitos.length == 14', self.online)

    def test_telefone_principal_nao_troca_no_meio(self):
        self.assertIn('phone == telefoneEsperado', self.online)


class PonteRenovacaoTest(unittest.TestCase):
    def setUp(self):
        self.tela = (JAVA / 'RenovacaoPremium.kt').read_text(encoding='utf-8')

    def test_metodos_da_ponte(self):
        self.assertIn('@JavascriptInterface fun gerarCobranca(', self.tela)
        self.assertIn('@JavascriptInterface fun consultarCobranca(', self.tela)
        self.assertIn('web.evaluateJavascript("cobranca($json)", null)', self.tela)
        self.assertIn('web.evaluateJavascript("cobrancaStatus($json)", null)', self.tela)

    def test_respostas_somente_com_dialogo_aberto(self):
        # O worker é desligado ao fechar; nada de callback em WebView destruído.
        self.assertIn('dialog.isShowing) {', self.tela)
        self.assertIn('worker.isShutdown', self.tela)


class TelaCobrancaTest(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'renovacao-premium.html').read_text(encoding='utf-8')

    def test_bloco_de_cobranca_na_tela(self):
        for marca in ('id="payBox"', 'id="cpf"', 'id="gerarCobranca"',
                      'id="qrImg"', 'id="copiaCola"', 'id="copiarCodigo"',
                      'id="cobStatus"', 'id="copiaTitulo"', 'id="payDica"'):
            self.assertIn(marca, self.html)

    def test_qr_code_so_apos_o_botao(self):
        # 17/12: o QR embutido roubava a atencao do copia-e-cola. Agora o copia-e-cola
        # e' o caminho principal e o QR so' aparece ao tocar em "Pagar com QR Code".
        self.assertIn('id="qrBotao"', self.html)
        self.assertIn('<div id="qrWrap" class="hidden"><img id="qrImg"', self.html)
        self.assertLess(self.html.index('id="copiarCodigo"'), self.html.index('id="qrBotao"'),
                        'o copia-e-cola tem de vir ANTES do botao do QR')

    def test_pedido_analisado_so_apos_envio(self):
        # 17/12: "O pedido sera analisado..." so' aparece depois que o pedido existe.
        aviso = 'O pedido será analisado pelo desenvolvedor antes da ativação.'
        self.assertIn(aviso, self.html)
        inicio = self.html.index('id="pendingActions"')
        fim = self.html.index('id="editPending"')
        self.assertLess(inicio, self.html.index(aviso), 'o aviso fica dentro de pendingActions')
        self.assertLess(self.html.index(aviso), fim, 'o aviso vem antes das acoes do pedido')

    def test_geracao_e_polling(self):
        self.assertIn('PremiumForm.gerarCobranca(', self.html)
        self.assertIn('PremiumForm.consultarCobranca(cobrancaAtual.paymentId)', self.html)
        # Pago = confirmação na tela + renovação do estado do pedido.
        self.assertIn("d.paid||d.status==='PAGO'", self.html)
        self.assertIn('PremiumForm.consultar()', self.html)

    def test_copia_e_cola_nao_e_truncada(self):
        # Bug de 17/12: a ponte copiava take(120) (tamanho da chave) e o banco
        # rejeitava o código cortado. Pix copia-e-cola chega a 777 caracteres.
        self.assertIn('@JavascriptInterface fun copiarCopiaECola(codigo: String)', (JAVA / 'RenovacaoPremium.kt').read_text(encoding='utf-8'))
        self.assertNotIn('chave.trim().take(120)', (JAVA / 'RenovacaoPremium.kt').read_text(encoding='utf-8'))
        self.assertIn('PremiumForm.copiarCopiaECola(cobrancaAtual.copiaECola)', self.html)

    def test_qr_e_copia_e_cola(self):
        self.assertIn("data:image/png;base64,", self.html)
        self.assertIn('PremiumForm.copiarCopiaECola(', self.html)


class CatalogosCobrancaTest(unittest.TestCase):
    def test_frases_nos_cinco_idiomas(self):
        for lang in ('pt', 'en', 'it', 'fr', 'ru'):
            dados = json.loads((IDIOMAS / f'{lang}.json').read_text(encoding='utf-8'))
            for frase in FRASES_NOVAS:
                self.assertIn(frase, dados, f'{lang}: falta {frase!r}')
                self.assertTrue(str(dados[frase]).strip(), f'{lang}: {frase!r} vazia')

    def test_cinco_catalogos_continuam_equilibrados(self):
        tamanhos = {lang: len(json.loads((IDIOMAS / f'{lang}.json').read_text(encoding='utf-8')))
                    for lang in ('pt', 'en', 'it', 'fr', 'ru')}
        self.assertEqual(len(set(tamanhos.values())), 1, tamanhos)


if __name__ == '__main__':
    unittest.main()
