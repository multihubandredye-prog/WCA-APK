"""Cartao de atualizacao na aba INSTALACAO.

A notificacao de versao nova aparece uma vez e pode ser dispensada; ate agora,
quem nao tocasse nela nunca mais via o aviso. O cartao na tela principal resolve
isso -- e precisa refletir o mesmo estado guardado pela verificacao horaria, sem
consultar a rede de novo (a consulta roda no alarme de uma hora e no menu).
"""
import json
import unittest
from pathlib import Path

APP = Path(__file__).resolve().parents[1] / 'app/src/main'
BASE = APP / 'java/com/wca/independente'
IDIOMAS = APP / 'assets/idiomas'


class CartaoAtualizacaoTest(unittest.TestCase):
    def setUp(self):
        self.cartao = (BASE / 'CartaoAtualizacao.kt').read_text()
        self.main = (BASE / 'MainActivity.kt').read_text()

    def test_cartao_fala_do_estado_guardado(self):
        # Fonte e a mesma da notificacao: nada de nova consulta a cada troca de aba.
        self.assertIn('Atualizacoes.novidades(applicationContext)', self.main)
        self.assertIn('Atualizacoes.versaoDoApp(', self.main)
        self.assertIn('Atualizacoes.versaoDaApi(', self.main)
        trecho = self.main.split('private fun atualizarCartaoAtualizacao()')[1].split('private fun ')[0]
        self.assertNotIn('Atualizacoes.checkForUpdates(', trecho)

    def test_cartao_fica_na_aba_de_instalacao(self):
        self.assertIn('cartaoAtualizacao = CartaoAtualizacao(this)', self.main)
        self.assertIn('panel.addView(cartaoAtualizacao', self.main)
        # aparece junto com o estado da instalacao
        trecho = self.main.split('private fun atualizarInstalacao(')[1].split('private fun ')[0]
        self.assertIn('atualizarCartaoAtualizacao()', trecho)

    def test_consulta_em_segundo_plano_atualiza_o_cartao(self):
        trecho = self.main.split('NotificacaoAtualizacao.verificarAgora(applicationContext)')[1][:400]
        self.assertIn('atualizarCartaoAtualizacao()', trecho)

    def test_cartao_distingue_app_e_api(self):
        for chave in ('appNova', 'apiNova', 'appAtual', 'apiAtual'):
            self.assertIn(chave, self.cartao)
        self.assertIn('Aplicativo ', self.cartao)
        self.assertIn('API ', self.cartao)
        self.assertIn('Só a API mudou', self.cartao)

    def test_cartao_some_quando_nao_ha_novidade(self):
        self.assertIn('if (n == null || !n.temAlgo) { cartaoAtualizacao.ocultar(); return }', self.main)

    def test_botao_abre_a_janela_com_changelog(self):
        # A mesma janela do menu: mostra o que mudou e baixa/instala.
        self.assertIn('verificarAtualizacoes(false)', self.main)

    def test_textos_traduzidos(self):
        textos = [
            'NOVA ATUALIZAÇÃO DISPONÍVEL',
            'Aplicativo e API. Toque para baixar e instalar.',
            'Toque para baixar e instalar a versão nova.',
            'Só a API mudou. Toque para atualizar — as sessões continuam.',
            'INSTALAR API',
            'VER DETALHES E ATUALIZAR',
        ]
        for texto in textos:
            with self.subTest(texto=texto):
                self.assertIn(texto, self.cartao)
        for idioma in ('en', 'fr', 'it', 'ru', 'pt'):
            catalogo = json.loads((IDIOMAS / f'{idioma}.json').read_text())
            for texto in textos:
                self.assertIn(texto, catalogo, f'{idioma}: falta tradução de {texto!r}')


if __name__ == '__main__':
    unittest.main()
