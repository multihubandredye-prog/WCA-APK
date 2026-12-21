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
        self.assertIn('setTimeout(contasTentar,16000)', self.html)
        self.assertIn('setTimeout(contasTentar,24000)', self.html)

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


if __name__ == '__main__':
    unittest.main()
