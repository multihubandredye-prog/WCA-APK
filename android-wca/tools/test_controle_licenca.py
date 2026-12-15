import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
KT = ROOT / 'java/com/wca/independente'

# as frases que a tela inicial mostra quando a licenca nao deixa a API subir (16/12, 20:31)
LINHAS_BLOQUEIO = (
    'API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
    'API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Não foi possível verificar a licença local.',
)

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
    def test_status_da_api_diz_por_que_elanao_sobe(self):
        # 16/12, 20:31, print (Aplicativo 1.1.122, "Venceu em 11/12/2026"): "fiz umas vezes
        # instalacao do aplicativo e quando fui tentar instalar tudo de novo nao ta iniciando a
        # api por algum motivo". A licenca vencida barra o inicio(), mas so' o retorno dizia isso:
        # o relogio da pagina chama status(), que escrevia "ainda nao iniciada pelo aplicativo"
        # por cima do motivo. A tela agora repete o bloqueio enquanto ele existir.
        api = (KT / 'ApiLocal.kt').read_text()
        srv = (KT / 'ServicoApi.kt').read_text()
        guia = (ROOT / 'assets/ajuda-wca.html').read_text(encoding='utf-8')
        corpo = api[api.index('fun status(context: Context): String'):]
        corpo = corpo[:corpo.index('\n    }')]
        self.assertIn('ControleLicenca.motivo(context)', corpo, 'o status() voltou a ignorar a licença')
        self.assertIn('ultimoMotivo', corpo, 'o motivo da ultima tentativa sumiu do status()')
        self.assertIn('ainda não iniciada pelo aplicativo', corpo)
        self.assertIn('"API OFFLINE — processo encerrado."', corpo, 'a morte do processo tinha de continuar')
        bloco = api[api.index('private fun tentarIniciar'):]
        bloco = bloco[:bloco.index('\n        val existing')]
        self.assertIn('IdiomaWca.t(context, "API OFFLINE — $bloqueio")', bloco,
                      'a linha do bloqueio voltou a sair sem traduzir')
        self.assertIn('ultimoMotivo = if (saida.startsWith("API ONLINE")) null else saida', api)
        self.assertIn('notificacao(IdiomaWca.t(applicationContext, bloqueio))', srv)
        for frase in ('não inicia a API', 'Reinstalar o aplicativo não reativa o período de teste'):
            self.assertIn(frase, guia, 'a guia parou de explicar o bloqueio da licença')
        # as quatro linhas de bloqueio tem de existir no catalogo, nos cinco idiomas
        for i in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads(((ROOT / ('assets/idiomas/%s.json' % i))).read_text(encoding='utf-8'))
            for linha in LINHAS_BLOQUEIO:
                self.assertIn(linha, d, 'faltou a linha de bloqueio em %s' % i)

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
