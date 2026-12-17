"""Status animado API <-> WhatsApp (17/12) e o icone do aparelho.

O usuario mandou um HTML de exemplo (indicador com dois nos, linha com pacotes
viajando, barra de progresso) e pediu a mesma estrutura e cores -- porem com o
verificado REAL: "nao por um definido por um tempo, e' para realmente [rodar]
enquanto deve verificando a conexao". Por isso os pinos garantem que NENHUM
cronometro proprio decide estado: a ponte window.WCA.definir e' alimentada por
verificando()/atualizar(), que espelham o cicloAviso real e o estado da API.
"""
from __future__ import annotations
import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = ROOT / 'app/src/main'


class StatusConexaoAnimadoTest(unittest.TestCase):
    def setUp(self):
        self.html = (BASE / 'assets/status-conexao.html').read_text(encoding='utf-8')
        self.card = (BASE / 'java/com/wca/independente/CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')

    def test_animacao_sem_cronometro_proprio(self):
        # O exemplo usava 10 s de cronometro; aqui o movimento acompanha a
        # verificacao real -- nenhum timer decide estado.
        self.assertNotIn('setTimeout', self.html)
        self.assertNotIn('setInterval', self.html)
        self.assertNotIn('Date.now', self.html)
        # O "pulo" final do no' limpa a classe pelo fim REAL da animacao.
        self.assertIn('animationend', self.html)

    def test_ponte_recebe_estados_reais(self):
        self.assertIn('window.WCA', self.html)
        self.assertIn('definir', self.html)
        self.assertIn('WCA.definir(', self.card)
        self.assertIn('fun verificando(emAndamento: Boolean)', self.card)
        self.assertIn('fun atualizar(api: String, state: String, phone: String, online: Boolean)', self.card)
        # Escala da interface (DPI) e' app inteiro -- inclusive o diagrama.
        self.assertIn('WebViewEscala.dialogo(web)', self.card)
        # Nada de rede dentro do WebView do diagrama.
        self.assertIn('blockNetworkLoads = true', self.card)

    def test_progresso_por_fase_real(self):
        # O avanco e' por FASE (verificando API / verificando WhatsApp / fim),
        # nunca por tempo decorrido.
        self.assertIn('checando && apiEstado == "chk" -> 0.15', self.card)
        self.assertIn('checando -> 0.5', self.card)
        self.assertIn('else -> 1.0', self.card)

    def test_fases_traduzidas_nos_cinco_catalogos(self):
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            dic = json.loads((BASE / 'assets/idiomas' / f'{idioma}.json').read_text(encoding='utf-8'))
            for chave in ('VERIFICANDO API…', 'API online · verificando WhatsApp…',
                          'WhatsApp: conectado', 'WhatsApp: desconectado'):
                self.assertIn(chave, dic, f'{idioma}.json sem {chave}')


class IconeDoAparelhoTest(unittest.TestCase):
    def test_icone_do_android_com_toque_que_alterna(self):
        # 17/12: a linha "23049PCD81 · Android 17 · ... GB livres" ficava sempre
        # a vista ("muito esquisita"). Agora: icone do Android sozinho; um toque
        # mostra/oculta o resumo.
        info = (BASE / 'java/com/wca/independente/InfoAparelho.kt').read_text(encoding='utf-8')
        self.assertIn('R.drawable.ic_android_aparelho', info)
        self.assertIn('if (resumo.visibility == VISIBLE) GONE else VISIBLE', info)
        self.assertIn('visibility = GONE', info)
        icone = (BASE / 'res/drawable/ic_android_aparelho.xml').read_text(encoding='utf-8')
        self.assertIn('<vector', icone)
        self.assertIn('viewportWidth="24"', icone)
