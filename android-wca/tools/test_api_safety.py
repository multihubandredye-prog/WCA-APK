import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'

class ApiSafetyTest(unittest.TestCase):
    def test_startup_is_local_auth_and_not_shell(self):
        s = (BASE / 'java/com/wca/independente/ApiLocal.kt').read_text()
        for value in ['"/system/bin/linker64"', '"127.0.0.1"', '"APP_BASIC_AUTH"', 'without == 401', 'with in 200..299', 'p.destroy()', 'isOccupied()']:
            self.assertIn(value, s)
        self.assertNotIn('net.dinglisch.android.taskerm/files', s)
        self.assertNotIn('ProcessBuilder("/system/bin/sh"', s)
    def test_diagnostics_do_not_expose_process_output(self):
        s = (BASE / 'java/com/wca/independente/ApiLocal.kt').read_text()
        self.assertIn('p.exitValue()', s)
        self.assertIn('diagnostic.compareAndSet', s)
        self.assertNotIn('logcat', s)
        self.assertNotIn('append(line)', s)
    def test_cleartext_only_loopback(self):
        root = ET.parse(BASE / 'res/xml/network_security_config.xml').getroot()
        self.assertEqual(root.find('base-config').get('cleartextTrafficPermitted'), 'false')
        allowed = root.findall('domain-config')
        self.assertEqual(len(allowed), 1)
        self.assertEqual(allowed[0].find('domain').text, '127.0.0.1')
        self.assertEqual(allowed[0].get('cleartextTrafficPermitted'), 'true')
    def test_previous_previews_keep_signing_configuration(self):
        s = (ROOT / 'android-wca/app/build.gradle.kts').read_text()
        self.assertIn('applicationId = "com.wca.automations"', s)
        self.assertIn('signingConfig = signingConfigs.getByName("wcaRelease")', s)
        # A versão sobe a cada prévia; a configuração de assinatura é o que não pode mudar.
        import re
        codigo = int(re.search(r'versionCode\s*=\s*(\d+)', s).group(1))
        # WCA-APK começa em 1; o workflow soma o número da execução (+1000) a cada build.
        self.assertGreaterEqual(codigo, 1)
        # Versionamento novo (WCA-APK): 1.0.0 e seguintes, sem sufixo "dev".
        self.assertRegex(s, r'versionName = "\d+\.\d+\.\d+')
        self.assertEqual(ET.parse(BASE / 'AndroidManifest.xml').getroot().find('application').get('{http://schemas.android.com/apk/res/android}label'), 'wca')

if __name__ == '__main__': unittest.main()
