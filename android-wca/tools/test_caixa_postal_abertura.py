# -*- coding: utf-8 -*-
"""Pedido de 21/12 (a caixa postal da 1.1.199):

(a) as contas tem de carregar SOZINHAS ao abrir — sem toque no atualizar;
(b) a tela nao pode esperar a fila comum do app (o download de midias do
    arranque segurava "Carregando WhatsApps..." por minutos);
(c) o menu fecha ao escolher o item e o voltar fecha UMA camada so'.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
JAVA = RAIZ / 'app' / 'src' / 'main' / 'java' / 'com' / 'wca' / 'independente'
ASSETS = RAIZ / 'app' / 'src' / 'main' / 'assets'


class ContasSozinhas(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.kt = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')

    def test_tenta_de_novo_enquanto_estiver_carregando(self):
        self.assertIn('const statusContasInicial', self.html)
        self.assertIn('setTimeout(contasTentar,8000)', self.html)
        self.assertIn("if(contasTentativas<6)setTimeout(contasTentar,15000)", self.html)
        self.assertIn("$('devices').children.length>0", self.html)
        # 21/12 (tarde): a sincronizacao de fundo nao pode enterrar a lista de contas
        self.assertIn('syncRodando.compareAndSet(false, true)', self.kt)
        self.assertIn('leituraMs = 20_000', self.kt)

    def test_a_tela_nao_espera_a_fila_comum_do_app(self):
        self.assertIn('Executors.newFixedThreadPool(4)', self.kt)
        self.assertNotIn('worker.execute', self.kt,
                         'a janela usa a fila dela, nunca a fila comum')
        self.assertIn('fila.shutdown()', self.kt)


class VoltarUmaCamada(unittest.TestCase):
    def test_o_menu_fecha_na_escolha_do_item(self):
        menu = (JAVA / 'MenuWca.kt').read_text(encoding='utf-8')
        self.assertIn('dialog.dismiss()', menu)
        self.assertLess(menu.index('dialog.dismiss()'), menu.index('acoes[id]?.invoke()'),
                        'o menu fecha ANTES de abrir a tela')

    def test_a_trava_de_voltar_e_compartilhada(self):
        animado = (JAVA / 'DialogoAnimado.kt').read_text(encoding='utf-8')
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('fun voltarRecente(): Boolean', animado)
        self.assertIn('override fun onBackPressed()', animado)
        self.assertIn('if (voltarRecente()) return', animado)
        self.assertIn('if (DialogoAnimado.voltarRecente()) return true', main)


class VoltarNaPagina(unittest.TestCase):
    """21/12 (tarde): com a lista de audios aberta, o voltar voltava direto pra
    tela inicial. Agora o voltar (gesto ou o X rotulado "Voltar") fecha primeiro
    a janela de cima da pagina e so sai da caixa postal quando nada esta aberto.
    """

    def setUp(self):
        self.html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.kt = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')

    def test_o_voltar_fecha_a_janela_de_cima_da_pagina(self):
        self.assertIn('function voltarPagina()', self.html)
        self.assertIn("abertos[abertos.length-1].hidden=true", self.html)
        self.assertIn("$('close').onclick=()=>{if(!voltarPagina())Postal.fechar()}", self.html)
        self.assertIn('entregar("voltarPagina()"', self.kt)
        self.assertIn('if (r != "true"', self.kt)
        self.assertIn('dialog.setOnKeyListener', self.kt)

    def test_a_lista_se_atualiza_ao_abrir(self):
        self.assertIn('function abrirListaAudios(pede){if(pede!==false){try{Postal.audios()}', self.html)
        self.assertIn('@JavascriptInterface fun audios()', self.kt)

    def test_a_resposta_da_lista_nao_repede_a_lista(self):
        # 21/12 (tarde): abrirListaAudios pedia a lista fresca e a resposta
        # (atualizarAudios) reabria a lista — pedido infinito que travava o app.
        self.assertIn("if(!$('audioOverlay').hidden)abrirListaAudios(false)", self.html)

    def test_as_contas_nao_ficam_130_s_presas(self):
        api = (JAVA / 'ApiLocal.kt').read_text(encoding='utf-8')
        self.assertIn('leituraMs: Int = 130_000', api)
        self.assertIn('c.readTimeout = leituraMs', api)
        self.assertIn('leituraMs = 20_000', self.kt)


class EntregaAPaginaPronta(unittest.TestCase):
    """21/12 (terceira rodada): estado e contas nasciam ANTES da pagina acabar de
    carregar e a entrega se perdia — a tela abria sem estado, sem contas e com os
    botoes de salvar DESLIGADOS (o "SALVAR E REINICIAR" nao fazia nada)."""

    def setUp(self):
        self.html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.kt = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')

    def test_as_mensagens_esperam_a_pagina(self):
        self.assertIn('fun entregar(js: String', self.kt)
        self.assertIn('@JavascriptInterface fun paginaPronta()', self.kt)
        self.assertIn('paginaCarregada.get()', self.kt)
        self.assertIn('try{Postal.paginaPronta()}catch(_){}', self.html)
        self.assertEqual(self.kt.count('web.evaluateJavascript('), 2,
                         'so o entregar e o paginaPronta falam com a WebView')

    def test_o_reinicio_volta_para_a_tela_inicial(self):
        # 21/12: "deveria ir para tela inicial para ver a reinicializacao mesmo".
        self.assertIn('ui { if (dialog.isShowing) dialog.dismiss() }', self.kt)
        self.assertIn('else AvisoCurto.mostrar(activity, msg)', self.kt)


class FilaComRedeDeSeguranca(unittest.TestCase):
    """21/12 (quarta rodada): a pagina MORRIA num erro de digitacao (tr() no lugar
    de trUi()) antes de pedir os dados — e a fila segurava as respostas pra sempre.
    Agora o carregamento tambem libera a fila, mesmo se a pagina morrer de novo."""

    def setUp(self):
        self.html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.kt = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')

    def test_o_erro_de_digitacao_que_matava_a_pagina(self):
        self.assertIn("trUi('Atualizar WhatsApps')", self.html)
        self.assertNotIn("ariaLabel=tr('", self.html)

    def test_a_fila_tem_rede_de_seguranca(self):
        self.assertIn('fun liberarFila()', self.kt)
        self.assertIn('paginaPronta() { ui { liberarFila() } }', self.kt)
        self.assertIn('postDelayed({ liberarFila() }', self.kt,
                      'se a pagina morrer antes de pedir, o fim do carregamento libera a fila')
        self.assertIn('dispositivosRodando', self.kt,
                      'contas em voo unico: o retry da pagina nao invalida a propria resposta')


if __name__ == '__main__':
    unittest.main()
