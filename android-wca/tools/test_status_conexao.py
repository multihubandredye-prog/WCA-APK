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
        # verificacao real -- nenhum timer decide estado. 1.1.152: o avanco
        # VISUAL da trilha ganhou respiro entre um ponto e outro (pedido: "dar
        # tempo de ver o progresso"); em 18/12 a tarde o respiro virou 1 segundo
        # por passo. O ritmo e' so' de apresentacao: a fila apenas espaca o que
        # ja' chegou real.
        self.assertNotIn('setInterval', self.html)
        self.assertNotIn('Date.now', self.html)
        self.assertIn('setTimeout(passo,1000)', self.html)
        # O "pulo" final do no' limpa a classe pelo fim REAL da animacao.
        self.assertIn('animationend', self.html)

    def test_ponte_recebe_estados_reais(self):
        self.assertIn('window.WCA', self.html)
        self.assertIn('definir', self.html)
        self.assertIn('WCA.definir(', self.card)
        self.assertIn('fun verificando(emAndamento: Boolean)', self.card)
        # 1.1.149: a trilha de cinco pontos recebe os estados reais.
        self.assertIn('"pontos"', self.card)
        self.assertIn('class="pt"', self.html)
        self.assertIn('id="tr"', self.html)
        self.assertIn('fun atualizar(api: String, state: String, phone: String, online: Boolean, arquivos: String, lista: String)', self.card)
        # Escala da interface (DPI) e' app inteiro -- inclusive o diagrama.
        self.assertIn('WebViewEscala.dialogo(web)', self.card)
        # Nada de rede dentro do WebView do diagrama.
        self.assertIn('blockNetworkLoads = true', self.card)

    def test_progresso_por_fase_real(self):
        # 1.1.154 (pedido de 18/12): cada passo CONCLUI (o ponto cai), espera
        # 1 segundo, e so' entao o proximo passo comeca (18/12: estava rapido
        # demais em 200 ms). O avanco e' por FASE real, nunca por tempo decorrido.
        # 18/12: a barra de progresso que ficava ABAIXO da trilha saiu por pedido
        # (sem sentido para o usuario). A trilha de pontos continua.
        self.assertIn("while(n<5&&MO[n]!=='chk')n++", self.html)
        self.assertIn('ALVO[i]=o.pontos[i]', self.html)
        self.assertIn('aplicou||pendente()', self.html)
        self.assertIn('setTimeout(passo,1000)', self.html)
        self.assertNotIn('-> 0.15', self.card)
        self.assertNotIn('.put("progresso"', self.card)
        self.assertNotIn('class="bar"', self.html)
        self.assertNotIn('.bar{', self.html)
        self.assertNotIn("$('bf')", self.html)

    def test_fases_traduzidas_nos_cinco_catalogos(self):
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            dic = json.loads((BASE / 'assets/idiomas' / f'{idioma}.json').read_text(encoding='utf-8'))
            for chave in ('VERIFICANDO API…', 'API online · verificando WhatsApp…',
                          'WhatsApp: conectado', 'WhatsApp: desconectado',
                          'ARQUIVOS', 'API', 'CONEXÕES', 'WHATSAPP', 'PRONTO', 'OK'):
                self.assertIn(chave, dic, f'{idioma}.json sem {chave}')


class IconeDoAparelhoTest(unittest.TestCase):
    def test_icone_do_android_abre_o_bloco_completo(self):
        # 17/12 18:20: a linha resumo tambem caiu fora ("o icone do Android nao
        # deveria exibir [o resumo]; deveria exibir realmente as informacoes por
        # completo quando clicasse"). O icone sozinho alterna o bloco completo.
        info = (BASE / 'java/com/wca/independente/InfoAparelho.kt').read_text(encoding='utf-8')
        self.assertIn('R.drawable.ic_android_aparelho', info)
        self.assertIn('setOnClickListener { alternar() }', info)
        self.assertIn('detalhes.visibility = if (aberto) VISIBLE else GONE', info)
        self.assertIn('visibility = GONE', info)
        self.assertNotIn('resumoDoAparelho', info)
        icone = (BASE / 'res/drawable/ic_android_aparelho.xml').read_text(encoding='utf-8')
        self.assertIn('<vector', icone)
        self.assertIn('viewportWidth="24"', icone)


class AlturaDoDiagramaTest(unittest.TestCase):
    def test_altura_medida_do_conteudo(self):
        # 17/12 18:20: LayoutParams mede em PX -- os 152 pixels crus cortavam
        # titulo, subtitulo e barra ("comendo as informacoes de baixo"). A
        # altura agora vem do conteudo medido no proprio HTML (CSS px = dp).
        card = (BASE / 'java/com/wca/independente/CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')
        self.assertIn('ajustarAltura()', card)
        self.assertIn('scrollHeight', card)
        self.assertIn('WebViewClient', card)
        self.assertIn('onPageFinished', card)
        self.assertIn('dp((180 * EscalaTela.escalaUsuario(context)).toInt())', card)

    def test_selos_nao_sao_cortados_no_topo(self):
        # 17/12 18:50 (print medido com PIL): o selo ✓/✕ transborda 1,538rem
        # acima do no' e o body so' tinha 0,769rem de padding-top -- o topo do
        # selo saia cortado. O padding agora cobre a saliencia.
        html = (BASE / 'assets/status-conexao.html').read_text(encoding='utf-8')
        self.assertIn('padding:1.923077rem 0.384615rem 1.153846rem', html)
