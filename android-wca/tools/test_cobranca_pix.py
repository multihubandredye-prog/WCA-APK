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

    def test_cpf_lembrado_com_icone_de_seguranca(self):
        # 17/12: caixinha para guardar o CPF no aparelho + "?" com a explicacao
        # honesta (vai ao processador que emite o Pix; salvo so' no aparelho).
        self.assertIn('id="lembrarCpf"', self.html)
        self.assertIn('id="cpfInfo"', self.html)
        self.assertIn("$('lembrarCpf').getAttribute('aria-checked')", self.html)

    def test_caixinha_redonda_do_padrao_do_app(self):
        # 17/12, segunda rodada: a caixa nativa branca ficou esquisita — o app usa
        # a caixa REDONDA (event-dot + aria-checked) das configuracoes.
        self.assertIn('class="lembrarCpf"', self.html)
        self.assertIn('.lembrarCpf .event-dot', self.html)
        self.assertIn('border-radius:50%', self.html)

    def test_nota_do_desenvolvedor_fora_do_pagamento(self):
        # 17/12, segunda rodada: a nota nao pode ficar junto do copia-e-colla (que e'
        # automatico); ela sobe para a zona do pedido, junto da caixa de status.
        aviso = 'O pedido será analisado pelo desenvolvedor antes da ativação.'
        self.assertIn('id="pedidoNota"', self.html)
        self.assertLess(self.html.index('id="retry"'), self.html.index(aviso),
                        'a nota fica junto da caixa do pedido')
        self.assertLess(self.html.index(aviso), self.html.index('id="payBox"'),
                        'a nota vem ANTES do bloco de pagamento')
        self.assertIn("PremiumForm.gerarCobranca($('name').value.trim(),$('cpf').value.trim(),$('lembrarCpf').getAttribute('aria-checked')==='true')", self.html)
        self.assertIn('PremiumForm.infoSegurancaCpf()', self.html)

    def test_copia_e_cola_antes_da_chave_manual(self):
        # O PAGAMENTO AUTOMATICO (copia-e-cola) vem ANTES do cartao da chave.
        self.assertLess(self.html.index('id="payBox"'), self.html.index('id="pixCard"'),
                        'a chave manual tem de vir depois do copia-e-cola')

    def test_qr_alinhado_e_com_espacamento(self):
        # 17/12, terceira rodada: o botao do QR saiu colado e fora do alinhamento
        # dos demais. O bloco vira flex (igual ao payBox) e o botao ocupa a largura.
        self.assertIn('#cobrancaArea{display:flex;flex-direction:column;gap:.55em}', self.html)
        self.assertIn('#qrBotao{width:100%}', self.html)

    def test_pedido_pendente_sobrevive_a_reabertura(self):
        # 17/12, terceira rodada: o cartao do pedido sumia ao reabrir/atualizar o
        # app porque a ultima resposta vivia so' em memoria. Agora persiste.
        on = (JAVA / 'PremiumOnline.kt').read_text(encoding='utf-8')
        self.assertIn('fun guardarResposta(', on)
        self.assertIn('putString("ultima_resposta"', on)
        self.assertIn('fun respostaRecente(context: Context)', on)
        self.assertIn('guardarResposta(context, data)', on)
        self.assertIn('guardarResposta(context, resposta)', on)
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('respostaRecente(applicationContext)', main)
        # Nenhuma chamada sem contexto: o CI ja' caiu uma vez por causa disso.
        self.assertNotIn('respostaRecente()', main)

    def test_acoes_nao_coladas(self):
        # 17/12, quarta rodada: CANCELAR/CONTINUAR sao irmaos em .actions e o
        # van de 1.1rem lia como "colado". O dobro separa os pares de botoes.
        # Quinta rodada: a linha tambem saia colada DOS PLANOS acima (parecia a
        # terceira linha da grade) -- margin-top afasta do conteudo anterior.
        self.assertIn('.actions{display:flex;gap:2.222222rem;margin-top:2.222222rem}', self.html)

    def test_confirmacao_nao_fica_em_branco(self):
        # 17/12, quarta rodada: a saida do resumo usava fill:'forwards' e prendia
        # o sumario em opacidade 0; ao voltar para a confirmacao, as informacoes
        # do usuario apareciam em branco (intermitente: so' quando ja' se tinha
        # saido da tela antes). Entrada e saida agora cancelam animacoes presas.
        self.assertEqual(self.html.count('cx.getAnimations().forEach(a=>a.cancel())'), 2,
                         'entrarConfirmacao e sairConfirmacao tem de limpar animacoes presas')

    def test_jaAtendido_nao_esconde_pedido_antigo(self):
        # 17/12, quarta rodada: "mesmo plano e valor em qualquer data" escondia
        # todo pedido novo de quem renova sempre (400/400 todo ano). Pagamento
        # so' atende pedido com data igual ou posterior (ou fromRequest).
        on = (JAVA / 'PremiumOnline.kt').read_text(encoding='utf-8')
        self.assertIn('if (pedidoEm > 0L && pagoEm >= pedidoEm) return true', on)
        self.assertNotIn('valorPedido == p.optString("amount")', on)

    def test_pedido_re_tenta_quando_telefone_ainda_nao_pronto(self):
        # 17/12, quarta rodada: na reabertura o arquivo de dispositivos ainda
        # podia nao responder e o aplicar descartava o pedido em silencio.
        home = (JAVA / 'PedidoPremiumHome.kt').read_text(encoding='utf-8')
        self.assertIn('private fun aplicar(data: JSONObject, tentativas: Int = 4)', home)
        self.assertIn('handler.postDelayed({ if (!fechado) aplicar(data, tentativas - 1) }, 900)', home)
        self.assertIn('if (phone.isNotBlank() && numero.isNotBlank() && phone != numero) return@post', home)

    def test_pedido_atendido_verifica_assinatura_so(self):
        # 17/12 quinta rodada: o cartao sumia quando o pedido era aceito, mas os
        # dias restantes so' atualizavam no "VERIFICAR PREMIUM" a mao. A deteccao
        # do atendimento agora dispara a verificacao automatica da assinatura.
        home = (JAVA / 'PedidoPremiumHome.kt').read_text(encoding='utf-8')
        self.assertIn('private val aoPedidoAtendido: (pago: Boolean) -> Unit = {}', home)
        self.assertIn('aoPedidoAtendido(true)', home)
        self.assertIn('if (tinhaPedido && !fechado) aoPedidoAtendido(false)', home)
        # Um mesmo pedido nao dispara a verificacao duas vezes.
        self.assertIn('if (!fechado && id != pedidoAtendidoVerificado)', home)
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('private fun verificarPremiumAutomatico(pago: Boolean)', main)
        self.assertIn('PremiumOnline.verificar(applicationContext) { }', main)
        self.assertIn('premium.render()', main)
        # Aviso so' quando o historico confirma o pagamento (nao mente).
        self.assertIn('Pedido Premium atendido. Assinatura verificada.', main)

    def test_qr_code_so_apos_o_botao(self):
        # 17/12: o QR embutido roubava a atencao do copia-e-cola. Agora o copia-e-cola
        # e' o caminho principal e o QR so' aparece ao tocar em "Pagar com QR Code".
        self.assertIn('id="qrBotao"', self.html)
        self.assertIn('<div id="qrWrap" class="hidden"><img id="qrImg"', self.html)
        self.assertLess(self.html.index('id="copiarCodigo"'), self.html.index('id="qrBotao"'),
                        'o copia-e-cola tem de vir ANTES do botao do QR')

    def test_pedido_analisado_so_apos_envio(self):
        # 17/12: "O pedido sera analisado..." so' aparece depois que o pedido existe
        # (nasce escondido e o consulta() mostra junto do pedido pendente).
        aviso = 'O pedido será analisado pelo desenvolvedor antes da ativação.'
        self.assertIn(aviso, self.html)
        self.assertIn('id="pedidoNota" style="display:none"', self.html)
        self.assertIn("$('pedidoNota').style.display=pending?'block':'none'", self.html)

    def test_cpf_guardado_so_com_a_caixinha(self):
        kt = (JAVA / 'RenovacaoPremium.kt').read_text(encoding='utf-8')
        self.assertIn('putBoolean("lembrar_cpf", lembrar)', kt)
        self.assertIn('p.remove("cpf")', kt)
        self.assertIn('infoSegurancaCpf()', kt)

    def test_cartao_da_home_empurra_o_copia_e_cola(self):
        home = (JAVA / 'PedidoPremiumHome.kt').read_text(encoding='utf-8')
        self.assertIn('PAGAR COM PIX COPIA E COLA', home)
        # A chave manual desce para depois dos botoes.
        self.assertLess(home.index('view.addView(botoes'), home.index('view.addView(cartaoPix.view'))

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


class AguardaRetornoTest(unittest.TestCase):
    def test_aguarda_retorno_so_no_copiar_chave(self):
        # 17/12 18:55: "Aguarde o retorno do desenvolvedor." acompanha APENAS a
        # parte manual de copiar a chave Pix -- nunca o copia-e-colla automatico.
        self.assertIn('IdiomaWca.t(activity, "Aguarde o retorno do desenvolvedor.")',
                      (JAVA / 'CartaoPix.kt').read_text(encoding='utf-8'))
        self.assertNotIn('Aguarde o retorno do desenvolvedor.',
                         (JAVA / 'PedidoPremiumHome.kt').read_text(encoding='utf-8'))
        self.assertNotIn('Aguarde o retorno do desenvolvedor.',
                         (JAVA / 'RenovacaoPremium.kt').read_text(encoding='utf-8'))
        html = (ASSETS / 'renovacao-premium.html').read_text(encoding='utf-8')
        self.assertIn('id="pixAguarda"', html)
        self.assertIn("$('pixAguarda').textContent=trUi('Aguarde o retorno do desenvolvedor.')", html)
        self.assertEqual(html.count('Aguarde o retorno do desenvolvedor.'), 1)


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
