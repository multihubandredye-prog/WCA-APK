import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class AtualizacaoInstalaTest(unittest.TestCase):
    """Baixar e instalar por dentro do app, com progresso (lógica do NOTAS-GL)."""

    def setUp(self):
        self.inst = (BASE / 'java/com/wca/independente/InstaladorAtualizacao.kt').read_text()
        self.janela = (BASE / 'java/com/wca/independente/BaixarAtualizacao.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.atual = (BASE / 'java/com/wca/independente/Atualizacoes.kt').read_text()
        self.manifesto = (BASE / 'AndroidManifest.xml').read_text()

    def test_usa_o_instalador_do_android_com_progresso(self):
        self.assertIn('PackageInstaller.SessionParams.MODE_FULL_INSTALL', self.inst)
        self.assertIn('setAppPackageName(app.packageName)', self.inst)
        self.assertIn('progresso(pct)', self.inst)
        self.assertIn('sessao.commit(pendente.intentSender)', self.inst)

    def test_pending_intent_mutavel_com_intent_explicito(self):
        """Android 14+ só aceita mutável com destino explícito (nossa classe)."""
        self.assertIn('FLAG_MUTABLE', self.inst)
        self.assertIn('Intent(app, InstalacaoReceiver::class.java)', self.inst)
        self.assertIn('.InstalacaoReceiver', self.manifesto)

    def test_abre_a_tela_de_confirmacao_do_sistema(self):
        self.assertIn('PackageInstaller.STATUS_PENDING_USER_ACTION', self.inst)
        self.assertIn('Intent.EXTRA_INTENT', self.inst)
        self.assertIn('context.startActivity(proxima)', self.inst)
        self.assertIn('STATUS_SUCCESS', self.inst)

    def test_pede_liberacao_de_origem_desconhecida(self):
        self.assertIn('canRequestPackageInstalls', self.inst)
        self.assertIn('ACTION_MANAGE_UNKNOWN_APP_SOURCES', self.inst)
        self.assertIn('REQUEST_INSTALL_PACKAGES', self.manifesto)

    def test_so_baixa_de_endereco_aprovado(self):
        for host in ('api.github.com', 'github.com', 'release-assets.githubusercontent.com', 'objects.githubusercontent.com'):
            self.assertIn(host, self.inst)
        self.assertIn('check(aprovado(url))', self.inst)
        # o GitHub manda para um endereco assinado: segue redirecionamento a mao
        self.assertIn('instanceFollowRedirects = false', self.inst)

    def test_janela_mostra_progresso_e_ja_comeca(self):
        self.assertIn('ProgressBar', self.janela)
        self.assertIn('Baixando a versão $versaoNova… $pct%', self.janela)
        self.assertIn('comecar()', self.janela)
        self.assertIn('InstaladorAtualizacao.podeInstalar(activity)', self.janela)

    def test_botao_do_menu_baixa_em_vez_de_abrir_o_repositorio(self):
        janela = (BASE / 'java/com/wca/independente/NovidadesAtualizacao.kt').read_text()
        self.assertIn('BAIXAR E INSTALAR', janela)
        self.assertIn('baixarAtualizacao = BaixarAtualizacao(this, worker, versaoApp, nova)', self.main)
        self.assertIn('baixarAtualizacao?.abrir()', self.main)
        # o aviso nao pode mais mandar o usuario para a pagina da release
        trecho = self.main[self.main.index('private fun verificarAtualizacoes'):]
        trecho = trecho[:trecho.index('private fun abrirSuporte')]
        self.assertNotIn('releases/latest', trecho)
        self.assertNotIn('Intent.ACTION_VIEW', trecho)

    def test_guarda_link_e_tamanho_do_apk(self):
        self.assertIn('browser_download_url', self.atual)
        self.assertIn('fun apkParaInstalar', self.atual)
        self.assertIn('"app_url"', self.atual)

    def test_versao_da_api_vem_da_pasta_preparada(self):
        """A versao ficava em filesDir/api, pasta que nunca existiu."""
        atual = (BASE / 'java/com/wca/independente/Atualizacoes.kt').read_text()
        self.assertIn('Preparacao.pastaPreparada(context)', atual)
        self.assertNotIn('File(context.filesDir, "api")', atual)
        preparo = (BASE / 'java/com/wca/independente/Preparacao.kt').read_text()
        # a pasta real e raiz/wca-core/release-<id> e o manifest grava "tag"
        self.assertIn('writeText(JSONObject().put("tag", r.tag)', preparo)
        self.assertIn('"wca-core"', preparo)

    def test_permissao_de_instalar_aparece_na_tela_inicial(self):
        self.assertIn('val instalacaoFaltando = !InstaladorAtualizacao.podeInstalar(this)', self.main)
        self.assertIn('PERMITIR INSTALAR ATUALIZAÇÕES', self.main)
        self.assertIn('InstaladorAtualizacao.abrirPermissao(this)', self.main)

    def test_retoma_o_download_ao_voltar_da_permissao(self):
        janela = (BASE / 'java/com/wca/independente/BaixarAtualizacao.kt').read_text()
        self.assertIn('fun aoVoltar()', janela)
        self.assertIn('if (permitido) comecar()', janela)
        self.assertIn('baixarAtualizacao?.aoVoltar()', self.main)

    def test_api_continua_com_fluxo_proprio(self):
        """Só o aplicativo se instala por aqui; a API tem release separada."""
        self.assertIn('A API tem release própria', self.inst)


if __name__ == '__main__':
    unittest.main()
