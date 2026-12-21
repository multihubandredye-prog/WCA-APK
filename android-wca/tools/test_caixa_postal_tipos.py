# -*- coding: utf-8 -*-
"""1.1.185 — pedido de 20/12:

(a) o histórico separa chamadas de áudio e de vídeo (n áudios + m vídeos = DUAS
    linhas) e nada de verde chamativo no nome/tipo das linhas;
(b) a chamada de vídeo PRECISA ser encerrada — antes o meowcaller não apresenta
    chamadas de vídeo ao autoAnswer e o Hangup nunca rodava: gravava no
    histórico e ficava tocando. Agora o encerramento acontece no próprio
    protocolo (RejectCall dentro do handleCallOffer), respeitando a política;
(c) opção "Tipos de chamada" para tratar Áudio e vídeo (padrão), só áudio ou só
    vídeo — áudio tratado atende com o recado; vídeo tratado é encerrado.
"""
import json
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
ASSETS = RAIZ / 'android-wca/app/src/main/assets'
WHATS = RAIZ / 'api/infrastructure/whatsapp'


class HistoricoSeparaAudioDeVideo(unittest.TestCase):
    def test_o_agrupamento_inclui_o_tipo(self):
        codigo = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('val tipo = x.optString("tipo")', codigo,
                      'cada linha carrega o proprio tipo')
        self.assertIn('val chave = num + "|" + tipo', codigo,
                      'audio e video do mesmo numero sao grupos separados')
        self.assertIn('grupos[chave]', codigo,
                      'a contagem (N) conta por grupo numero+tipo')


class LinhasSemVerdeChamativo(unittest.TestCase):
    def test_nome_e_tipo_das_linhas_em_tom_normal(self):
        html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.assertIn('.chamada strong{color:#d3e5e2}', html,
                      'o nome da linha fica em tom normal')
        self.assertIn('.chamada small{color:#8fa6aa;opacity:1}', html,
                      'o tipo da linha fica em tom normal, sem destaque')
        inicio = html.find('.chamada strong{color:#d3e5e2}')
        bloco = html[inicio:inicio + 220]
        for destaque in ('#b5fb2a', '#c6fa66', '#a1e030', '#1c3423'):
            self.assertNotIn(destaque, bloco, 'nada de verde chamativo na linha')


class TiposDeChamadaNaTela(unittest.TestCase):
    def test_card_tipos_com_tres_opcoes(self):
        html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.assertIn('Tipos de chamada', html)
        self.assertIn('data-tipo="audio_video"', html)
        self.assertIn('data-tipo="audio"', html)
        self.assertIn('data-tipo="video"', html)
        self.assertIn('>Áudio e vídeo</button>', html)
        self.assertIn('>Só áudio</button>', html)
        self.assertIn('>Só vídeo</button>', html)

    def test_opcao_ativa_no_verde_das_demas(self):
        # Pedido de 21/12: a opcao escolhida em "Tipos de chamada" fica em verde
        # IGUAL as outras opcoes marcadas do aplicativo (o mesmo verde do .mode.active).
        html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.assertIn('.tipo.active{background:#1c3423;border-color:#a1e030;color:#c6fa66}', html,
                      'a opcao escolhida usa o mesmo verde das outras opcoes marcadas')
        self.assertIn('.mode.active,.device.active,.delay.active{background:#1c3423;border-color:#a1e030;color:#c6fa66}', html)

    def test_estado_padrao_dica_e_salvamento(self):
        html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.assertIn("tipoSel='audio_video'", html, 'o padrao e audio e video')
        self.assertIn('p.call_types', html, 'a politica carrega call_types')
        self.assertIn('call_types:tipoSel', html, 'salvar manda call_types na politica')
        self.assertIn("b.dataset.tipo===tipoSel", html, 'o render marca a opcao escolhida')
        self.assertIn("tipoSel=b.dataset.tipo", html, 'o clique troca a opcao')
        self.assertIn('id="tipoHelp"', html, 'a dica muda com a opcao')
        self.assertIn('Chamadas de áudio são atendidas com o recado. Chamadas de vídeo são encerradas.', html)
        self.assertIn('Só chamadas de áudio são atendidas com o recado. Chamadas de vídeo tocam normalmente.', html)
        self.assertIn('Só chamadas de vídeo são encerradas. Chamadas de áudio tocam normalmente.', html)


class VideoEncerradaNoProtocolo(unittest.TestCase):
    def test_a_oferta_de_video_e_encerrada_com_rejectcall(self):
        codigo = (WHATS / 'event_call.go').read_text(encoding='utf-8')
        self.assertIn('signaling.OfferHasVideo(evt.Data)', codigo,
                      'só chamadas de vídeo seguem para o encerramento')
        self.assertIn('policy.TrataVideo()', codigo,
                      'respeita a opcao Tipos de chamada')
        self.assertIn('client.RejectCall(rejectCtx, evt.CallCreator, evt.CallID)', codigo,
                      'encerra no protocolo, sem depender do meowcaller')
        self.assertIn('Voicemail ended incoming video call', codigo,
                      'o fim fica no log da API')

    def test_o_autoanswer_respeita_os_tipos(self):
        codigo = (WHATS / 'incoming_audio.go').read_text(encoding='utf-8')
        self.assertIn('video && !policy.TrataVideo()', codigo,
                      'video nao elegivel toca normalmente')
        self.assertIn('!video && !policy.TrataAudio()', codigo,
                      'audio nao elegivel toca normalmente')

    def test_a_politica_guarda_call_types(self):
        codigo = (WHATS / 'auto_call_policy.go').read_text(encoding='utf-8')
        self.assertIn('`json:"call_types"`', codigo)
        self.assertIn('func (p AutoCallPolicy) TrataAudio()', codigo)
        self.assertIn('func (p AutoCallPolicy) TrataVideo()', codigo)


class GuiaEIdiomas(unittest.TestCase):
    def test_o_guia_explica_os_tipos(self):
        guia = (ASSETS / 'ajuda-wca.html').read_text(encoding='utf-8')
        self.assertIn('<td>Tipos de chamada</td>', guia)
        self.assertIn('Chamada de áudio tratada é atendida com o recado; chamada de vídeo tratada é encerrada.', guia)

    def test_as_chaves_novas_estao_nos_cinco_idiomas(self):
        chaves = [
            'Tipos de chamada',
            'O que tratar',
            'Áudio e vídeo',
            'Só áudio',
            'Só vídeo',
            'Chamadas de áudio são atendidas com o recado. Chamadas de vídeo são encerradas.',
            'Só chamadas de áudio são atendidas com o recado. Chamadas de vídeo tocam normalmente.',
            'Só chamadas de vídeo são encerradas. Chamadas de áudio tocam normalmente.',
            'Escolha o que a caixa postal trata: Áudio e vídeo (padrão), só áudio ou só vídeo. '
            'Chamada de áudio tratada é atendida com o recado; chamada de vídeo tratada é '
            'encerrada. O tipo não escolhido toca normalmente.',
        ]
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            dados = json.loads((ASSETS / 'idiomas' / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            for chave in chaves:
                self.assertIn(chave, dados, '%s: falta %r' % (idioma, chave))


if __name__ == '__main__':
    unittest.main()
