import pathlib
import unittest

BASE = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'

class AvisosTest(unittest.TestCase):
    def test_central_remota_fallback_cache_e_dispensar_por_texto(self):
        s = (BASE/'java/com/wca/independente/Avisos.kt').read_text()
        for item in ('api.github.com/repos/multihubandredye-prog/WCA-APK/contents/wca-resources/updates/avisos?ref=main',
                     'raw.githubusercontent.com/multihubandredye-prog/WCA-APK/main/wca-resources/updates/avisos',
                     '600_000L', 'SHA-256', 'AtomicFile', 'tentativaEm', 'anterior?.id == id',
                     'anterior.dispensado', 'copy(dispensado = true)', 'check(novo.id == estado.id',
                     'Não exibir este aviso novamente', 'e.target.closest', 'textContent', 'Base64.encodeToString',
                     'settings.blockNetworkLoads = true', 'fun pausar()', 'worker.shutdown()'):
            self.assertIn(item,s)
        self.assertNotIn('Tasker/projects_task', s)
        self.assertNotIn('reinstalação limpa', s)
    def test_ligado_ao_ciclo_e_preserva_rodape(self):
        s = (BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        for item in ('Avisos(this, overlay)', 'avisos.iniciar()', 'avisos.pausar()', 'avisos.encerrar()', 'avisoPublicoVisivel'):
            self.assertIn(item,s)
        self.assertNotIn('Quando você escolher abrir o WhatsApp', s)

if __name__ == '__main__': unittest.main()
