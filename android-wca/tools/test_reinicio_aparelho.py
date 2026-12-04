import pathlib, unittest, xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
A = '{http://schemas.android.com/apk/res/android}'

class ReinicioTest(unittest.TestCase):
    def test_boot_receiver_sobe_a_api(self):
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        nomes = {x.get(A+'name') for x in root.findall('uses-permission')}
        self.assertIn('android.permission.RECEIVE_BOOT_COMPLETED', nomes)
        receptor = next(x for x in root.find('application').findall('receiver')
                        if x.get(A+'name') == '.tarefas.ReinicioAgendaReceiver')
        acoes = {a.get(A+'name') for a in receptor.findall('intent-filter/action')}
        self.assertIn('android.intent.action.BOOT_COMPLETED', acoes)
        # Receber o aviso nao basta: sem exported=false o sistema nao entrega em versoes novas.
        self.assertEqual(receptor.get(A+'exported'), 'false')

    def test_receiver_retoma_api_somente_se_estava_ligada(self):
        s = (BASE / 'java/com/wca/independente/tarefas/AgendaAndroid.kt').read_text()
        self.assertIn('ServicoApi.iniciar(context)', s)
        self.assertIn('getBoolean("wca_ligado",false)', s)
        # Nao pode religar sozinho o que o usuario desligou na tela.
        self.assertIn('putBoolean("wca_pausado", true).putBoolean("wca_ligado", false)', (BASE / 'java/com/wca/independente/MainActivity.kt').read_text())

    def test_servico_de_api_nao_usa_tipo_proibido_no_boot(self):
        # A partir do Android 15 o sistema recusa dataSync/camera/midia/telefone vindos do boot.
        root = ET.parse(BASE / 'AndroidManifest.xml').getroot()
        servico = next(x for x in root.find('application').findall('service') if x.get(A+'name') == '.ServicoApi')
        self.assertEqual(servico.get(A+'foregroundServiceType'), 'specialUse')

if __name__ == '__main__': unittest.main()
