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
        self.assertIn('IdiomaWca.t(activity, "Baixando a versão…") + " $versaoNova — $pct%"', self.janela)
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

    def test_botao_muda_durante_o_download(self):
        """"BAIXAR E INSTALAR" não fica disponível enquanto a barra sobe.

        Print da 1.0.36: o botão principal continuava escrito "BAIXAR E
        INSTALAR" com o download em 40%, e tocar nele não fazia nada — parecia
        que o app tinha ignorado o primeiro toque.
        """
        # 1. O botão é clicado por nós: o padrão do Android fecharia a janela.
        self.assertIn('.setPositiveButton("BAIXAR E INSTALAR", null)', self.janela)
        self.assertIn('getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener { comecar() }', self.janela)
        # 2. Existe um único lugar que decide o texto/estado dos botões.
        self.assertIn('private fun atualizarBotoes()', self.janela)
        trecho = self.janela[self.janela.index('private fun atualizarBotoes()'):]
        trecho = trecho[:trecho.index('private fun ui(')]
        self.assertIn('baixando ->', trecho)
        self.assertIn('positivo.text = "BAIXANDO…"', trecho)
        self.assertIn('positivo.isEnabled = false', trecho)
        self.assertIn('concluido ->', trecho)
        self.assertIn('positivo.text = "INSTALANDO…"', trecho)
        # 3. Ele é atualizado ao começar e ao terminar (certo ou errado).
        self.assertIn('baixando = true\n        atualizarBotoes()', self.janela)
        self.assertGreaterEqual(self.janela.count('atualizarBotoes()'), 4)

    def test_cancelar_interrompe_o_download(self):
        """Fechar a janela não pode deixar o download seguir e instalar sozinho."""
        self.assertIn('cancelado = true; baixando = false', self.janela)
        self.assertIn('if (cancelado) throw IllegalStateException("DOWNLOAD_CANCELADO")', self.janela)
        self.assertIn('DOWNLOAD_CANCELADO', self.janela)

    def test_release_de_binarios_nao_some_da_listagem(self):
        """A 1.0.38 perdia a release dos binários: ela saiu da primeira página.

        A listagem de releases vem da mais nova para a mais antiga e cada versão
        do aplicativo ocupa uma posição. Com `per_page=30`, a release da API
        (criada antes de todas as do app) caiu para a 32ª posição e a busca
        passou a varrer só versões do app — tela: "Nenhuma release de binários
        com os dois arquivos e SHA-256 foi encontrada".
        """
        preparo = (BASE / 'java/com/wca/independente/Preparacao.kt').read_text()
        # 1. Página cheia (o máximo que o GitHub devolve) e continuação.
        self.assertIn('releases?per_page=100', preparo)
        self.assertNotIn('releases?per_page=30', preparo)
        self.assertIn('MAX_PAGINAS', preparo)
        self.assertIn('"$REPO&page=$pagina"', preparo)
        # 2. Para quando a página vem vazia (não fica pedindo à toa).
        self.assertIn('if (itens.length() == 0) break', preparo)
        # 3. Falha de rede não vira "não encontrada": o erro de verdade é mostrado.
        self.assertIn('falha = erro', preparo)
        self.assertIn('falha?.let { throw it }', preparo)

    def test_api_continua_com_fluxo_proprio(self):
        """Só o aplicativo se instala por aqui; a API tem release separada."""
        self.assertIn('A API tem release própria', self.inst)


class VerificacaoLocalRapidaTest(unittest.TestCase):
    """16/12: "melhorar essa questao de verificar nos arquivos locais".

    Duas dores: a tela ficava em "Verificando arquivos locais..." sem veredito, e
    cada abertura rehasheava dezenas de MB. Agora o resultado fica escrito, o estado
    do processo resolve primeiro, e a verificacao completa vale para as repeticoes
    sem mudanca (marcador .integridade). A barreira de instalacao continua SHA-256.
    """

    V1 = "Arquivos locais verificados — pronto para usar."
    V2 = "Arquivos locais não encontrados — toque em INSTALAR API."

    def setUp(self):
        self.prep = (BASE / 'java/com/wca/independente/Preparacao.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_veredito_escrito_em_vez_de_sumir(self):
        f = self.main.split('private fun atualizarInstalacao(')[1].split('private fun ')[0]
        # 16/12: o veredito fica escrito (nada de sumir sem resposta). 17/12: a
        # linha de sucesso ficava FIXA na tela e caiu fora -- a checagem agora
        # aparece como ponto verde/vermelho na trilha do diagrama; a FALTA dos
        # arquivos continua escrita aqui (e e' novidade na tela).
        self.assertIn('if (pronto) "" else IdiomaWca.t(this, "%s")' % self.V2, f)
        self.assertIn('arquivosPronto = pronto', f)
        self.assertIn('status.visibility = if (apiOnlineReported || pronto) View.GONE else View.VISIBLE', f)
        self.assertNotIn('status.visibility = View.GONE\n', f, 'a linha nao pode sumir sem veredito')
        self.assertNotIn(self.V1, f, 'a linha de sucesso nao volta a ficar fixa na tela')

    def test_estado_do_processo_sai_antes_da_verificacao_dos_arquivos(self):
        self.assertIn('ui { setApiStatus(api) }\n            val pronto = runCatching { '
                      'Preparacao.pastaPreparada(applicationContext) != null }.getOrDefault(false)',
                      self.main, 'o status rapido tem que resolver antes do SHA-256')

    def test_verificacao_completa_valida_e_o_marcador_pula_a_repeticao(self):
        self.assertIn('fun isValidRapido(dir: File): Boolean', self.prep)
        self.assertIn('File(dir, ".integridade")', self.prep)
        self.assertIn('if (marcador.isFile && marcador.readText() == assinatura) return@runCatching true',
                      self.prep, 'sem mudanca: confia na verificacao anterior')
        self.assertIn('if (!isValid(dir)) {',
                      self.prep, 'com mudanca: SHA-256 completo')
        self.assertIn('gravarMarcadorIntegridade(dir)', self.prep)

    def test_a_barreira_de_instalacao_continua_com_sha(self):
        self.assertIn('check(isValid(dest))', self.prep)
        self.assertIn('check(isValid(tmp))', self.prep)
        # a escolha da pasta ao abrir usa a verificacao rapida
        self.assertIn('isValidRapido(chosen)', self.prep)
        self.assertIn('isValidRapido(it)', self.prep)

    def test_frases_do_veredito_nos_cinco_catalogos(self):
        import json
        for i in ('pt', 'en', 'it', 'fr', 'ru'):
            d = json.loads((BASE / ('assets/idiomas/%s.json' % i)).read_text(encoding='utf-8'))
            self.assertIn(self.V1, d, i)
            self.assertIn(self.V2, d, i)


if __name__ == '__main__':
    unittest.main()
