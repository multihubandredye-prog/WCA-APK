# -*- coding: utf-8 -*-
"""23/12 — pedido do usuário: na Caixa postal, abaixo de "Chamadas registradas",
um campo para escrever a mensagem de quem ligou e foi recusado. Em branco, nada
é enviado; preenchido, o WCA manda o texto para o número de quem ligou quando a
chamada é recusada.

A recusa chega ao app pelo webhook `call.offer` com `AutoRejected: true` (a API
recusa todas as chamadas ou encerra a chamada de vídeo pela caixa postal) e o
envio sai pelo mesmo `POST /send/message` das tarefas de envio, uma única vez
por chamada (o atendimento automático repete a oferta).
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
RECEIVER = JAVA / 'receiver'
ASSETS = RAIZ / 'android-wca/app/src/main/assets'
IDIOMAS = ASSETS / 'idiomas'


class CampoNaTela(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')

    def test_o_campo_vem_logo_abaixo_de_chamadas_registradas(self):
        cartao = self.html.index('Chamadas registradas')
        campo = self.html.index('id="msgRecusa"')
        regras = self.html.index('id="rules"')
        self.assertTrue(cartao < campo < regras,
                        'o campo precisa ficar entre Chamadas registradas e as regras')
        self.assertIn('Mensagem para quem ligou', self.html)

    def test_o_campo_deixa_claro_o_branco(self):
        self.assertIn('Se ficar em branco, nada é enviado.', self.html,
                      'a tela promete o silencio quando o campo esta vazio')
        self.assertIn('para quem ligou e teve a chamada recusada', self.html)

    def test_o_texto_vai_e_volta_no_contrato_da_ponte(self):
        self.assertIn("msgRecusa:$('msgRecusa').value.trim()", self.html,
                      'salvar precisa levar o texto para o Kotlin')
        self.assertIn("$('msgRecusa').value=x.msgRecusa||''", self.html,
                      'estadoInicial precisa devolver o texto guardado')
        self.assertIn('maxlength="500"', self.html, 'o campo limita o tamanho')


class GuardaNoAparelho(unittest.TestCase):
    def test_o_texto_nasce_e_mora_no_aparelho(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"mensagem_recusa"', codigo, 'o texto tem chave propria')
        self.assertIn('fun texto(', codigo)
        self.assertIn('fun salvar(', codigo)

    def test_a_tela_le_e_grava_o_texto(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('MensagemRecusa.texto(activity.applicationContext)', codigo,
                      'o estadoInicial devolve a mensagem guardada')
        self.assertIn('if (data.has("msgRecusa")) MensagemRecusa.salvar(', codigo,
                      'salvar grava a mensagem mesmo com a caixa desativada')

    def test_em_branco_nao_envia_nada(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('if (msg.isEmpty()) return', codigo,
                      'campo vazio nao pode gerar envio')


class EnvioNaRecusa(unittest.TestCase):
    def test_o_webhook_da_chamada_recusada_dispara_o_envio(self):
        codigo = (RECEIVER / 'RegistroChamadas.kt').read_text(encoding='utf-8')
        i = codigo.index('atualizarOuCriar(c, if (bruto.isNotEmpty()) bruto else "s"')
        trecho = codigo[i:i + 600]
        self.assertIn('p.optBoolean("AutoRejected", false)', trecho,
                      'so a chamada recusada (AutoRejected) dispara a mensagem')
        self.assertIn('MensagemRecusa.aoRecusarChamada(', trecho,
                      'a recusa dispara o envio')

    def test_a_reconciliacao_tambem_avisa_so_o_que_e_recente(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('meta?.optBoolean("auto_rejected") ?: false', codigo,
                      'a reconciliacao reconhece a chamada recusada')
        self.assertIn('MensagemRecusa.aoRecusarChamada(', codigo)
        self.assertIn('5L * 60_000', codigo, 'so chamada recusada ha pouco recebe resposta')

    def test_o_envio_usa_o_send_message_uma_vez_por_chamada(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"/send/message"', codigo, 'o envio sai pelo mesmo envio das tarefas')
        self.assertIn('"SUCCESS"', codigo, 'so marca como avisado quando a API confirma')
        self.assertIn('"recusa_avisadas"', codigo, 'a lista guarda as chamadas ja avisadas')
        self.assertIn('"$digitos@s.whatsapp.net"', codigo,
                      'o destinatario e quem ligou, pelo JID da chamada')

    def test_o_texto_nao_entra_no_policy_da_api(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        trecho = codigo[codigo.index('val policy=data.getJSONObject("policy")'):]
        self.assertNotIn('msgRecusa', trecho[:1500],
                         'a mensagem e local: o policy da API nao muda de contrato')


class Traducao(unittest.TestCase):
    def test_os_rotulos_novos_existem_nos_cinco_idiomas(self):
        chaves = [
            'Mensagem para quem ligou',
            'Chamada recusada',
            'Texto enviado quando a chamada é recusada',
            'Ex.: Não posso atender agora. Retorno em instantes.',
            'Se ficar em branco, nada é enviado. Se preenchido, o WCA envia esta mensagem para quem ligou e teve a chamada recusada.',
        ]
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            texto = (IDIOMAS / (lang + '.json')).read_text(encoding='utf-8')
            for chave in chaves:
                self.assertIn('"' + chave + '"', texto, lang + ' sem a chave ' + chave[:40])

    def test_o_changelog_conta_a_novidade(self):
        texto = (RAIZ / 'resources/changelog.txt').read_text(encoding='utf-8')
        self.assertIn('Mensagem para quem ligou', texto)


if __name__ == '__main__':
    unittest.main()
