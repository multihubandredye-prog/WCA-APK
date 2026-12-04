import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
KT = ROOT / 'java/com/wca/independente'

class ControleLicencaTest(unittest.TestCase):
    def test_monitor_preserva_estado_ambiguo_e_sessoes(self):
        online = (KT / 'PremiumOnline.kt').read_text()
        monitor = (KT / 'ControleLicenca.kt').read_text()
        api = (KT / 'ApiLocal.kt').read_text()
        self.assertIn('Thread.sleep(2000)', online)
        self.assertIn('A licença anterior foi preservada', online)
        self.assertIn('status == "cancelled"', online)
        self.assertIn('6L * 60 * 60 * 1000', monitor)
        self.assertIn('.setPersisted(true)', monitor)
        self.assertIn('scheduler.getPendingJob(JOB)', monitor)
        self.assertIn('ApiLocal.pararParaTroca()', monitor)
        self.assertNotIn('deleteRecursively', monitor)
        self.assertIn('ControleLicenca.motivo(context)', api)
    def test_resultado_premium_exibe_prazo_sem_inventar_estado(self):
        r = (KT / 'ResultadoPremium.kt').read_text()
        p = (KT / 'PremiumOnline.kt').read_text()
        self.assertIn('ChronoUnit.DAYS.between', r)
        self.assertIn('state, confirmado = true', p)
        for v in ('NÃO FOI POSSÍVEL CONFIRMAR', 'ASSINATURA EXPIRADA', 'PREMIUM ATIVO', 'Base64.encodeToString', 'textContent', '@keyframes'):
            self.assertIn(v, r)
        self.assertIn('estado: LicencaLocal.State?', p)

    def test_verificacao_de_conexao_e_limitada_a_tela(self):
        m = (KT / 'MainActivity.kt').read_text()
        for v in ('verificacaoConexaoEmAndamento', 'geracaoAviso', '8000L else 1000L', 'if (telaVisivel && !pollEmAndamento'):
            self.assertIn(v, m)
        # O servico de acessibilidade deixou de existir: a conexao e manual, dentro do WhatsApp.
        self.assertFalse((KT / 'AssistenteAcessibilidade.kt').exists())

    def test_modal_tocar_fora_nao_confirma_acao(self):
        dialog = (KT / 'DialogoWca.kt').read_text()
        self.assertIn('WcaDialog.fechar()', dialog)
        self.assertIn("!e.target.closest('.frame')", dialog)
        configs = (ROOT / 'assets/configuracoes-api.html').read_text()
        self.assertIn("e.target===e.currentTarget)fecharConfirm()", configs)
        self.assertIn("e.target===e.currentTarget)document.getElementById('eventNo').click()", configs)
