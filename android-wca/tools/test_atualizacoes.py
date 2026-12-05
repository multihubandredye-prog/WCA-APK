import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class AtualizacoesTest(unittest.TestCase):
    """Verificacao de atualizacoes do app e da API, com tags diferentes."""

    def setUp(self):
        self.u = (BASE / 'java/com/wca/independente/Atualizacoes.kt').read_text()
        self.n = (BASE / 'java/com/wca/independente/NotificacaoAtualizacao.kt').read_text()
        self.m = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.h = (BASE / 'assets/menu-wca.html').read_text()

    def test_distingue_tag_do_app_e_da_api(self):
        # tag numerica pura nas duas trilhas; o que separa e o asset
        self.assertIn(r'Regex("^[0-9]+(\\.[0-9]+){1,3}$")', self.u)
        self.assertIn('endsWith(".apk", true)', self.u)
        self.assertIn('endsWith(".bin")', self.u)
        self.assertNotIn('api-[0-9]+', self.u)

    def test_compara_versao_numericamente(self):
        self.assertIn('fun maisNova(', self.u)
        # 1.0.9 nao pode ser considerada mais nova que 1.0.13
        self.assertIn('toIntOrNull', self.u)

    def test_consulta_no_maximo_uma_vez_por_hora(self):
        self.assertIn('60L * 60 * 1000', self.u)
        # A release da API sai da primeira pagina assim que o app passa da 30a
        # versao; a consulta precisa paginar como Preparacao faz.
        self.assertIn('per_page=100', self.u)
        self.assertIn('MAX_PAGINAS', self.u)
        self.assertIn('&page=', self.u)
        # o botao do menu forca; o automatico respeita a hora
        self.assertIn('forcar', self.u)

    def test_ignora_rascunho_e_pre_release(self):
        self.assertIn('"draft"', self.u)
        self.assertIn('"prerelease"', self.u)

    def test_notificacao_agendada_a_cada_hora(self):
        self.assertIn('60L * 60 * 1000', self.n)
        self.assertIn('setAndAllowWhileIdle', self.n)
        self.assertIn('RTC_WAKEUP', self.n)

    def test_avisa_uma_vez_por_versao(self):
        self.assertIn('avisado', self.u)
        self.assertIn('repetir a cada hora seria ruido', self.u.replace('ruído', 'ruido'))

    def test_item_no_menu_e_acao(self):
        self.assertIn('data-action="update"', self.h)
        self.assertIn('Verificar atualizações', self.h)
        self.assertIn('"update" to { verificarAtualizacoes(true) }', self.m)

    def test_tocar_na_notificacao_abre_o_app(self):
        self.assertIn('EXTRA_ABRIR_ATUALIZACOES', self.n)
        self.assertIn('EXTRA_ABRIR_ATUALIZACOES', self.m)

    def test_receiver_no_manifesto(self):
        mf = (BASE / 'AndroidManifest.xml').read_text()
        self.assertIn('AtualizacaoReceiver', mf)
        self.assertIn('BOOT_COMPLETED', mf)

    def test_versao_da_api_vem_do_manifest_baixado(self):
        self.assertIn('optString("tag"', self.u)


if __name__ == '__main__':
    unittest.main()
