# -*- coding: utf-8 -*-
"""23/12 — pedido do usuário: na Caixa postal, abaixo de "Chamadas registradas",
um campo para escrever a mensagem de quem ligou. Em branco, nada é enviado;
preenchido, o WCA manda o texto para o número de quem ligou.

Segunda palavra do usuário (23/12, após o primeiro teste): "não é só quando o
usuário recusar a chamada; se ele ligar e tiver ativado para ser encerrado
automaticamente ele tem que receber a mensagem de texto" — ou seja, com a caixa
postal ATIVADA, a mensagem sai para quem ligou tanto faz se a chamada é atendida
com o recado, recusada ou encerrada. A recusa pura (recusa automática de todas)
também responde, mesmo com a caixa desativada.

Terceira palavra do usuário (23/12): "eu preciso que tenha algum tipo de opções
... mandar mensagem quando usuário desligar, quando a gravação for finalizada,
ou a qualquer momento ... colocar um time entre 5 segundos e 30 segundos" — três
momentos de envio: quando quem ligou desligar, quando a gravação terminar de
tocar, ou assim que ligar (com espera de 5 a 30 segundos).

O envio sai pelo mesmo `POST /send/message` das tarefas de envio, uma única vez
por chamada. O texto e as opções valem assim que mudados, sem depender do
SALVAR, e o campo mostra o recibo da última tentativa.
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

    def test_o_campo_deixa_claro_o_branco_e_a_regra(self):
        self.assertIn('Se ficar em branco, nada é enviado.', self.html,
                      'a tela promete o silencio quando o campo esta vazio')
        self.assertIn('quem ligou com a caixa postal ativada recebe esta mensagem', self.html)

    def test_as_tres_opcoes_de_quando_enviar(self):
        self.assertIn('Quando enviar a mensagem', self.html)
        self.assertIn('data-quando="desligar"', self.html)
        self.assertIn('data-quando="gravacao"', self.html)
        self.assertIn('data-quando="ligar"', self.html)
        self.assertIn('QUANDO DESLIGAR', self.html)
        self.assertIn('QUANDO A GRAVAÇÃO TERMINAR', self.html)
        self.assertIn('ASSIM QUE LIGAR', self.html)

    def test_o_temporizador_vai_de_5_a_30_segundos(self):
        self.assertIn('Esperar antes de enviar', self.html)
        self.assertIn('for(let n=5;n<=30;n+=5)', self.html,
                      'botoes de 5 em 5 segundos, de 5 a 30')
        self.assertIn('id="msgEsperaOpcoes"', self.html)

    def test_o_texto_e_as_opcoes_valem_assim_que_mudados(self):
        self.assertIn("Postal.salvarMensagem($('msgRecusa').value)", self.html,
                      'digitar ja grava a mensagem, sem depender do SALVAR')
        self.assertIn('Postal.salvarOpcoesRecusa(msgQuando,msgEspera)', self.html,
                      'tocar na opcao ja grava a escolha')
        self.assertIn("$('msgRecusa').value=x.msgRecusa||''", self.html)
        self.assertIn('msgQuando=', self.html)
        self.assertIn('renderRecusa()', self.html)

    def test_o_recibo_do_ultimo_envio_aparece_na_tela(self):
        self.assertIn('id="msgRecusaStatus"', self.html)
        self.assertIn('function statusRecusa(', self.html)
        self.assertIn('statusRecusa(x.msgRecusaStatus', self.html)


class GuardaNoAparelho(unittest.TestCase):
    def test_o_texto_e_as_opcoes_moram_no_aparelho(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"mensagem_recusa"', codigo, 'o texto tem chave propria')
        self.assertIn('"recusa_quando"', codigo, 'a opcao de quando enviar tem chave propria')
        self.assertIn('"recusa_espera"', codigo, 'a espera de 5 a 30 segundos tem chave propria')
        self.assertIn('fun quando(', codigo)
        self.assertIn('fun espera(', codigo)
        self.assertIn('fun salvarOpcoes(', codigo)

    def test_a_tela_le_grava_e_escolhe(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('MensagemRecusa.texto(activity.applicationContext)', codigo)
        self.assertIn('MensagemRecusa.quando(activity.applicationContext)', codigo)
        self.assertIn('MensagemRecusa.espera(activity.applicationContext)', codigo)
        self.assertIn('@JavascriptInterface fun salvarMensagem(', codigo)
        self.assertIn('@JavascriptInterface fun salvarOpcoesRecusa(', codigo)
        self.assertIn('if (data.has("msgRecusa")) MensagemRecusa.salvar(', codigo,
                      'salvar grava a mensagem mesmo com a caixa desativada')

    def test_em_branco_nao_envia_nada(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('if (msg.isEmpty()) return', codigo,
                      'campo vazio nao pode gerar envio')


class EnvioNaChamada(unittest.TestCase):
    def test_o_webhook_dispara_com_a_caixa_ativada_ou_chamada_recusada(self):
        codigo = (RECEIVER / 'RegistroChamadas.kt').read_text(encoding='utf-8')
        i = codigo.index('atualizarOuCriar(c, if (bruto.isNotEmpty()) bruto else "s"')
        trecho = codigo[i:i + 700]
        self.assertIn('active || p.optBoolean("AutoRejected", false)', trecho,
                      'a caixa ativada dispara em QUALQUER chamada; a recusa pura tambem')
        self.assertIn('MensagemRecusa.aoReceberChamada(', trecho)

    def test_o_fim_da_chamada_dispara_a_espera(self):
        codigo = (RECEIVER / 'RegistroChamadas.kt').read_text(encoding='utf-8')
        self.assertIn('MensagemRecusa.aoEncerrarChamada(c, bruto)', codigo,
                      'o terminate solta a mensagem que esperava o fim da chamada')

    def test_a_reconciliacao_tambem_avisa_so_o_que_e_recente(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('MensagemRecusa.aoReceberChamada(', codigo)
        self.assertIn('5L * 60_000', codigo, 'so chamada recebida ha pouco recebe resposta')

    def test_as_tres_formas_de_enviar(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"desligar"', codigo, 'quando a chamada termina')
        self.assertIn('"gravacao"', codigo, 'quando a gravacao termina de tocar')
        self.assertIn('"ligar"', codigo, 'assim que ligar, com espera')
        self.assertIn('TimeUnit.SECONDS', codigo, 'a espera e agendada')
        self.assertIn('atrasoDaGravacao', codigo, 'a duracao do audio diz a hora do fim da gravacao')
        self.assertIn('MediaMetadataRetriever', codigo)
        self.assertIn('fun aoEncerrarChamada(', codigo)

    def test_o_envio_usa_o_send_message_uma_vez_por_chamada(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"/send/message"', codigo, 'o envio sai pelo mesmo envio das tarefas')
        self.assertIn('"SUCCESS"', codigo, 'so marca como avisado quando a API confirma')
        self.assertIn('"recusa_avisadas"', codigo, 'a lista guarda as chamadas ja avisadas')
        self.assertIn("${dados.numero}@s.whatsapp.net", codigo,
                      'o destinatario e quem ligou, pelo JID da chamada')

    def test_o_recibo_guarda_o_resultado_da_tentativa(self):
        codigo = (JAVA / 'MensagemRecusa.kt').read_text(encoding='utf-8')
        self.assertIn('"recusa_ultimo"', codigo, 'a ultima tentativa fica guardada')
        self.assertIn('fun ultimoEnvio(', codigo)
        self.assertIn('Mensagem enviada para', codigo)
        self.assertIn('Não foi possível enviar a mensagem:', codigo)

    def test_o_texto_nao_entra_no_policy_da_api(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        trecho = codigo[codigo.index('val policy=data.getJSONObject("policy")'):]
        self.assertNotIn('msgRecusa', trecho[:1500],
                         'a mensagem e local: o policy da API nao muda de contrato')


class Traducao(unittest.TestCase):
    def test_os_rotulos_novos_existem_nos_cinco_idiomas(self):
        chaves = [
            'Mensagem para quem ligou',
            'Caixa postal ativada',
            'Texto enviado para quem ligou',
            'Quando enviar a mensagem',
            'QUANDO DESLIGAR',
            'QUANDO A GRAVAÇÃO TERMINAR',
            'ASSIM QUE LIGAR',
            'Esperar antes de enviar',
            'Ex.: Não posso atender agora. Retorno em instantes.',
            'Se ficar em branco, nada é enviado. Se preenchido, quem ligou com a caixa postal ativada recebe esta mensagem.',
            'Mensagem enviada para',
            'Não foi possível enviar a mensagem:',
            'A mensagem sai quando a chamada termina — quem ligou desligou ou a caixa encerrou.',
            'A mensagem sai quando o recado termina de tocar. Se a chamada acabar antes, sai no fim da chamada.',
            'A mensagem sai poucos segundos depois que a chamada chega.',
        ]
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            texto = (IDIOMAS / (lang + '.json')).read_text(encoding='utf-8')
            for chave in chaves:
                self.assertIn('"' + chave + '"', texto, lang + ' sem a chave ' + chave[:40])

    def test_o_changelog_conta_a_novidade(self):
        texto = (RAIZ / 'resources/changelog.txt').read_text(encoding='utf-8')
        self.assertIn('Mensagem para quem ligou', texto)
        self.assertIn('passou a valer também para a chamada atendida com o recado', texto)
        self.assertIn('espera ajustável de 5 a 30 segundos', texto)


if __name__ == '__main__':
    unittest.main()
