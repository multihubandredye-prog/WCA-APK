import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class TrialServidorTest(unittest.TestCase):
    """O teste de 7 dias precisa ser controlado pelo SERVIDOR, não pelo aparelho."""

    def ler(self, nome):
        return (BASE / 'java/com/wca/independente' / nome).read_text()

    def test_aponta_para_o_servidor_proprio_do_apk(self):
        s = self.ler('TrialServidor.kt')
        self.assertIn('https://wca-apk-api.vercel.app', s)
        # nunca pode falar com o servidor do projeto do Tasker
        self.assertNotIn('wca-api-three-alpha', s)
        self.assertIn('/api/trial', s)

    def test_usa_android_id_estavel(self):
        s = self.ler('TrialServidor.kt')
        self.assertIn('Settings.Secure.ANDROID_ID', s)
        self.assertIn('Settings.Secure.getString', s)
        # precisa de reserva quando o ANDROID_ID não existe
        self.assertIn('Build.MODEL', s)
        self.assertIn('android_id', s)

    def test_nao_trava_a_interface(self):
        # A consulta ao servidor nunca pode acontecer na thread da interface.
        licenca = self.ler('LicencaLocal.kt')
        corpo_atual = licenca.split('fun current(')[1].split('@Synchronized fun')[0]
        self.assertNotIn('TrialServidor.start(context)', corpo_atual)
        self.assertNotIn('TrialServidor.consultar(context)', corpo_atual)
        # e a sincronização é disparada em segundo plano na abertura
        principal = self.ler('MainActivity.kt')
        trecho = principal.split('TrialServidor.sincronizar')[0]
        self.assertIn('worker.execute', trecho[-400:])

    def test_sincronizacao_ocorre_depois_de_premium_existir(self):
        principal = self.ler('MainActivity.kt')
        pos_premium = principal.index('premium = Premium(this')
        pos_sync = principal.index('TrialServidor.sincronizar')
        self.assertLess(pos_premium, pos_sync, 'sincronizar usa premium; precisa vir depois')

    def test_premium_nunca_e_rebaixado(self):
        s = self.ler('TrialServidor.kt')
        trecho = s.split('fun sincronizar(')[1].split('/**')[0]
        self.assertIn('licenca.type != "teste"', trecho)
        self.assertIn('servidor.premium', trecho)

    def test_servidor_indisponivel_nao_quebra_o_app(self):
        s = self.ler('LicencaLocal.kt')
        trecho = s.split('fun current(')[1]
        self.assertIn('LocalDate.now().plusDays(7)', trecho)
        self.assertIn('Teste local', trecho)
        # falha de rede nunca pode lançar exceção para a tela
        trial = self.ler('TrialServidor.kt')
        self.assertIn('catch (e: Exception)', trial)
        # toda chamada de rede/parsing tem tratamento que devolve null
        self.assertGreaterEqual(trial.count('getOrNull()'), 3)
        self.assertIn('?: return null', trial)
        # e o sincronizador nunca propaga exceção para quem chamou
        trecho = trial.split('fun sincronizar(')[1].split('/**')[0]
        self.assertIn('runCatching', trecho)

    def test_prazo_vem_do_servidor_quando_disponivel(self):
        s = self.ler('LicencaLocal.kt')
        self.assertIn('salvarTesteServidor', s)
        self.assertIn('Teste servidor', s)


if __name__ == '__main__':
    unittest.main()
