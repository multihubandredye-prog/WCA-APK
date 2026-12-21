import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
A = '{http://schemas.android.com/apk/res/android}'

class PermissoesTest(unittest.TestCase):
    def test_only_current_required_permissions_declared(self):
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        names = {x.get(A+'name') for x in root.findall('uses-permission')}
        self.assertEqual(names, {'android.permission.SCHEDULE_EXACT_ALARM', 'android.permission.RECEIVE_BOOT_COMPLETED', 'android.permission.INTERNET', 'android.permission.POST_NOTIFICATIONS', 'android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS', 'android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_SPECIAL_USE', 'android.permission.MANAGE_EXTERNAL_STORAGE', 'android.permission.READ_EXTERNAL_STORAGE', 'android.permission.ACCESS_FINE_LOCATION', 'android.permission.ACCESS_COARSE_LOCATION', 'android.permission.READ_CONTACTS', 'android.permission.WRITE_CONTACTS', 'android.permission.REQUEST_INSTALL_PACKAGES', 'android.permission.SYSTEM_ALERT_WINDOW',
            # 15/12: o seletor de aplicativo do gatilho de notificacao lista os apps do
            # aparelho (Android 11+ filtra o PackageManager sem isto).
            'android.permission.QUERY_ALL_PACKAGES'})
        servicos = {x.get(A+'name'): x for x in root.iter('service')}
        escuta = servicos.get('.tarefas.ServicoNotificacoes')
        self.assertIsNotNone(escuta, 'sumiu o servico que recebe as notificacoes')
        self.assertEqual(escuta.get(A+'permission'), 'android.permission.BIND_NOTIFICATION_LISTENER_SERVICE')
        self.assertEqual(escuta.get(A+'exported'), 'false')
        acoes = {i.get(A+'name') for i in escuta.iter('action')}
        self.assertIn('android.service.notification.NotificationListenerService', acoes)
        read = next(x for x in root.findall('uses-permission') if x.get(A+'name') == 'android.permission.READ_EXTERNAL_STORAGE')
        self.assertEqual(read.get(A+'maxSdkVersion'), '29')
        ui = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        # O acesso a arquivos serve só à caixa postal; a licença não depende dele.
        self.assertIn('if (storageMissing) shortcut', ui)
        self.assertIn('A licença não depende dessa permissão', ui)
        self.assertNotIn('mode-system', ui)
        # A licença não pode mais ser lida de fora do aplicativo.
        licenca = (BASE / 'java/com/wca/independente/LicencaLocal.kt').read_text()
        self.assertNotIn('system_cache', licenca)
        self.assertNotIn('/storage/emulated', licenca)
        self.assertNotIn('da Central', ui)
        # Localização: pedido em runtime, aviso para ligar o aparelho e ponte para o editor.
        self.assertIn('Manifest.permission.ACCESS_FINE_LOCATION', ui)
        self.assertIn('ACTION_LOCATION_SOURCE_SETTINGS', ui)
        self.assertIn('LocalizacaoDispositivo', ui)
        # Contatos (029/030): pedido em runtime e aviso só quando alguma tarefa usa a agenda.
        self.assertIn('AgendaContatos.usadaEmAlgumPerfil(this)', ui)
        self.assertIn('AgendaContatos.PERMISSAO_LER', ui)
    def test_acesso_as_notificacoes_segue_a_tela_de_permissoes(self):
        """O acesso às notificações é permissão do Android, e entra na mesma lista.

        Cobrado no aparelho em 16/12: "a permissão tem que seguir a mesma lógica das
        permissões de quando o aplicativo é instalado do zero... tem que ser onde exibe
        as outras permissões". Então o pedido vive em atualizarPermissoes(), condicionado
        a existir perfil que espera um aviso -- como localização e contatos --, e o
        formulário do perfil não tem botão próprio de permission
        """
        ui = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        bloco = ui[ui.index('private fun atualizarPermissoes()'):ui.index('override fun onResume()')]
        self.assertIn('NotificacoesApp.usadaEmAlgumPerfil(this)', bloco)
        self.assertIn('NotificacoesApp.acessoLiberado(this)', bloco)
        self.assertIn('if (ouvinteFaltando) shortcut("PERMITIR ACESSO ÀS NOTIFICAÇÕES"', bloco)
        # a guarda de "nada faltando" conta o ouvinte junto das outras
        self.assertIn('!ouvinteFaltando', bloco)
        # o atalho leva à tela do Android onde o acesso é ligado
        self.assertIn('NotificacoesApp.abrirAcesso(this)', bloco)
        # e o formulario do perfil nao tem botao de permissao proprio
        editor = (BASE / 'assets/tarefas-editor.html').read_text()
        self.assertNotIn("tr('ABRIR AJUSTES')", editor)
        self.assertIn('Essa permissão aparece na tela inicial do aplicativo', editor)
        notif = (BASE / 'java/com/wca/independente/tarefas/NotificacoesApp.kt').read_text()
        self.assertIn('fun usadaEmAlgumPerfil(c: Context)', notif)
        self.assertIn('"NOTIFICACAO"', notif)
        self.assertIn('lancavel', notif)
        self.assertIn('fun icone(c: Context, pacote: String)', notif)
        # nenhuma dependencia do androidx neste modulo: o acesso e lido no ajuste seguro
        # (a build 1.1.112 caiu justamente chamando NotificationManagerCompat)
        self.assertNotIn('import androidx', notif)          # nada de androidx neste modulo
        self.assertNotIn('androidx.core', notif.split('/**')[0])  # nem em import, nem em uso
        ponte = (BASE / 'java/com/wca/independente/tarefas/TelaTarefas.kt').read_text()
        self.assertIn('fun iconeAplicativo(pacote: String)', ponte)

    def test_buttons_are_conditioned_and_resume_rechecks(self):
        src = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        for value in ['if (missingInternet) shortcut', 'if (notificationsMissing) shortcut', 'if (batteryRestricted) shortcut', 'isIgnoringBatteryOptimizations(packageName)', 'Notificacoes.ativadas(this)', 'onResume()', 'requestPermissions(', 'ACTION_APP_NOTIFICATION_SETTINGS', 'ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS']:
            self.assertIn(value, src)
        # Acessibilidade saiu do app: nao pede, nao verifica e nao libera tela por ela.
        for proibido in ('AssistenteAcessibilidade', 'ACTION_ACCESSIBILITY_SETTINGS', 'accessibilityMissing'):
            self.assertNotIn(proibido, src)
        self.assertNotIn('ABRIR CONFIGURAÇÕES DO APP', src)
        self.assertNotIn('API LOCAL • EXPERIMENTAL', src)
    def test_foreground_service_is_private_and_declared(self):
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        service = next(x for x in root.find('application').findall('service') if x.get(A+'name') == '.ServicoApi')
        self.assertEqual(service.get(A+'exported'), 'false')
        self.assertEqual(service.get(A+'foregroundServiceType'), 'specialUse')
        s = (BASE / 'java/com/wca/independente/ServicoApi.kt').read_text()
        self.assertIn('startForeground(', s)
        self.assertIn('setOngoing(true)', s)
        self.assertIn('START_STICKY', s)

    def test_accessibility_service_is_gone(self):
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        nomes = {x.get(A+'name') for x in root.find('application').findall('service')}
        self.assertNotIn('.AssistenteAcessibilidade', nomes)
        self.assertFalse((BASE / 'java/com/wca/independente/AssistenteAcessibilidade.kt').exists())
        self.assertFalse((BASE / 'res/xml/wca_acessibilidade.xml').exists())
        # Nenhum componente pode ficar exposto a outros aplicativos alem da tela principal.
        for no in list(root.find('application').findall('service')) + list(root.find('application').findall('receiver')):
            self.assertEqual(no.get(A+'exported'), 'false', no.get(A+'name'))
    def test_connection_opens_whatsapp_without_assistant(self):
        s = (BASE / 'java/com/wca/independente/Conexoes.kt').read_text()
        self.assertIn('whatsapp://settings/linked_devices', s)
        self.assertIn('cole o código copiado', s)
        self.assertNotIn('AssistenteAcessibilidade', s)
    def test_launcher_has_png_fallbacks(self):
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        self.assertEqual(root.find('application').get(A+'icon'), '@mipmap/ic_launcher')
        self.assertEqual(root.find('application').get(A+'roundIcon'), '@mipmap/ic_launcher_round')
        activity = root.find('application/activity')
        self.assertIsNone(activity.get(A+'icon'))
        for d in ('mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi'):
            for name in ('ic_launcher', 'ic_launcher_round', 'ic_launcher_foreground'):
                self.assertTrue((BASE / f'res/mipmap-{d}/{name}.png').is_file())
        for name in ('ic_launcher', 'ic_launcher_round'):
            adaptive = (BASE / f'res/mipmap-anydpi-v26/{name}.xml').read_text()
            self.assertIn('@mipmap/ic_launcher_foreground', adaptive)
            self.assertIn('@color/ic_launcher_background', adaptive)
    def test_dialogs_use_local_html_without_remote_access(self):
        files = ('MainActivity.kt', 'Conexoes.kt', 'Premium.kt')
        for name in files:
            source = (BASE / 'java/com/wca/independente' / name).read_text()
            self.assertNotIn('AlertDialog.Builder(', source)
        source = (BASE / 'java/com/wca/independente/DialogoWca.kt').read_text()
        for item in ('settings.blockNetworkLoads = true', 'settings.allowFileAccess = false', 'shouldOverrideUrlLoading', "class='plans'", 'esc(view.text.toString())', 'display.heightPixels * 0.80f', 'overflow-y:auto', 'SOFT_INPUT_ADJUST_RESIZE'):
            self.assertIn(item, source)
    def test_notification_does_not_promise_running_service(self):
        src = (BASE / 'java/com/wca/independente/Notificacoes.kt').read_text()
        self.assertIn('wca_api_foreground', src)
        self.assertNotIn('apiRespondeu', src)
        self.assertNotIn('setOngoing(true)', src)

class InstalacaoPorEtapa(unittest.TestCase):
    """21/12 (instalacao do zero): "precisa das permissoes corretas... tem que
    ser feito por etapa, mostrar uma por uma" -- antes todas as pendencias
    empilhavam na tela junto ("muita informacao de uma vez")."""

    def test_os_atalhos_saem_um_por_vez(self):
        ui = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        self.assertIn('etapasPendentes.add', ui, 'o shortcut coleta; a secao desenha UM passo')
        self.assertIn('etapasAdiadas', ui, 'adiar ("AGORA NAO") nao pode travar a fila')
        self.assertIn('escolhido = etapasPendentes', ui)
        self.assertIn('onWindowFocusChanged', ui,
                      'fechar o dialogo ou voltar das configuracoes re-le as permissoes')
        # os gatilhos continuam condicionados, um por leitura, em ordem
        self.assertIn('if (storageMissing) shortcut', ui)
        self.assertIn('if (ouvinteFaltando) shortcut("PERMITIR ACESSO ÀS NOTIFICAÇÕES"', ui)

    def test_a_palavra_etapa_existe_nos_cinco_catalogos(self):
        import json
        for idi in ('pt', 'en', 'fr', 'it', 'ru'):
            cat = json.loads((BASE / 'assets/idiomas' / f'{idi}.json').read_text(encoding='utf-8'))
            self.assertIn('Etapa', cat, f'{idi} sem a chave Etapa')
            self.assertTrue(str(cat['Etapa']).strip())


if __name__ == '__main__': unittest.main()
