import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class LembreteLicencaTest(unittest.TestCase):
    

    def ler(self, nome):
        return (BASE / 'java/com/wca/independente' / nome).read_text()

    def test_comeca_com_cinco_dias(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('DIAS_DE_AVISO = 5L', s)
        self.assertIn('dias > DIAS_DE_AVISO', s)

    def test_repete_a_cada_tres_horas(self):
        # Pedido de 21/12: o lembrete de renovacao passa a cada 3 horas (era 2).
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('3L * 60 * 60 * 1000', s)
        # o alarme é reagendado a cada disparo, senão avisa só uma vez
        self.assertIn('agendar(context)', s)
        self.assertGreaterEqual(s.count('reagendar'), 2)

    def test_usa_alarme_que_acorda_o_aparelho(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('setAndAllowWhileIdle', s)
        self.assertIn('RTC_WAKEUP', s)
        self.assertIn('AlarmManager', s)

    def test_mensagem_explica_e_e_curta(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('Faltam', s)
        self.assertIn('Falta 1 dia', s)
        self.assertIn('vence hoje', s)
        self.assertIn('venceu em', s)
        self.assertIn('Renove para manter', s)

    def test_toque_abre_a_renovacao(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('EXTRA_ABRIR_RENOVACAO', s)
        self.assertIn('setContentIntent', s)
        # e a tela realmente trata o pedido
        tela = self.ler('MainActivity.kt')
        self.assertIn('getBooleanExtra(EXTRA_ABRIR_RENOVACAO', tela)
        self.assertIn('solicitarPremium()', tela)

    def test_canal_com_nome_legivel_e_importancia_certa(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('"Aviso de licença"', s)
        self.assertIn('IMPORTANCE_DEFAULT', s)
        self.assertIn('setAutoCancel(true)', s)

    def test_cancela_quando_nao_ha_mais_o_que_avisar(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('fun cancelar(', s)
        self.assertIn('return cancelar(context)', s)
        self.assertIn('aoRenovar', s)

    def test_nao_usa_androidx(self):
        # o projeto inteiro compila sem AndroidX
        s = self.ler('LembreteLicenca.kt')
        self.assertNotIn('androidx', s)

    def test_respeita_permissoes_de_notificacao(self):
        s = self.ler('LembreteLicenca.kt')
        self.assertIn('notificacoesPermitidas', s)
        self.assertIn('areNotificationsEnabled', s)

    def test_receiver_no_manifesto(self):
        m = (BASE / 'AndroidManifest.xml').read_text()
        self.assertIn('LembreteLicencaReceiver', m)
        self.assertIn('BOOT_COMPLETED', m)
        self.assertIn('android:exported="false"', m)


if __name__ == '__main__':
    unittest.main()
