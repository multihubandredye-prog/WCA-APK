import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
KT = ROOT / 'java/com/wca/independente'

# 16/12, 20:55 -- os motivos que a licenca devolve: barram o USO do WhatsApp, nao o
# processo da API. Sem a API no ar nao da para cadastrar o numero principal, e sem numero
# nao ha como pedir a renovacao.
RAZOES_LICENCA = (
    'Período de teste expirado. Ative o Premium para continuar.',
    'Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'Não foi possível verificar a licença local.',
)
# o que a notificacao persistente do ServicoApi escreve
AVISOS_DO_SERVICO = (
    'API online; renove a licença para enviar.',
    'API indisponível; nova tentativa em breve.',
    'API indisponível; verificando novamente.',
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
        # 16/12, 20:55: com a licenca vencida o aplicar() derrubava a API, e sem API nao ha
        # como cadastrar o numero principal -- que identifica a licencia no servidor.
        self.assertNotIn('ApiLocal.pararParaTroca()', monitor,
                       'a licenca voltou a derrubar a API: sem cadastro nao existe renovacao')
        self.assertNotIn('deleteRecursively', monitor)
        self.assertIn('ControleLicenca.motivo(context)', api)
    def test_a_licenca_barra_o_uso_e_nao_o_aplicativo(self):
        # 16/12, 20:55, print com o teste vencido (Aplicativo 1.1.123): "nao faz o menor sentido, a api
        # deveria iniciar normalmente, porque como e' que eu vou fazer o cadastro do meu telefone se a
        # api nao inicia mesmo estando no modo de teste vencido?". O pedido de Premium e' identificado
        # pelo numero principal: sem a API no ar a pessoa nao cadastra, e sem cadastrar nao renova. A
        # licenca passou a valer no exigirLicenca(), por rota -- GET e /devices liberados, o resto do
        # WhatsApp bloqueado -- e nao mais no processo.
        api = (KT / 'ApiLocal.kt').read_text()
        lic = (KT / 'ControleLicenca.kt').read_text()
        srv = (KT / 'ServicoApi.kt').read_text()
        main = (KT / 'MainActivity.kt').read_text()
        guia = (ROOT / 'assets/ajuda-wca.html').read_text(encoding='utf-8')
        iniciar = api[api.index('private fun tentarIniciar'):]
        iniciar = iniciar[:iniciar.index('\n        sincronizarPorta(context)')]
        self.assertNotIn('ControleLicenca', iniciar, 'o iniciar() voltou a pedir licenca valida')
        status = api[api.index('fun status(context: Context): String'):]
        status = status[:status.index('\n    }')]
        self.assertNotIn('ControleLicenca', status, 'o status() voltou a culpar a licenca')
        self.assertIn('ultimoMotivo', status, 'o motivo real da tentativa tem de continuar na tela')
        helper = api[api.index('private fun rotaDePreparo'):]
        helper = helper[:helper.index('\n    fun requisicao')]
        self.assertIn('method.equals("GET", ignoreCase = true)', helper)
        self.assertIn('path == "/devices" || path.startsWith("/devices/")', helper,
                      'o cadastro do telefone voltou a depender da licenca')
        self.assertIn('val bloqueio = ControleLicenca.motivo(context)', helper)
        self.assertEqual(3, api.count('exigirLicenca(context, '), 'algum requisicao* ficou sem gate')
        self.assertNotIn('check(ControleLicenca.motivo(context) == null)', api,
                         'sobrou gate que bloqueia ate a leitura')
        corpo = lic[lic.index('fun aplicar('):]
        corpo = corpo[:corpo.index('\n    }')]
        self.assertIn('= motivo(context)', corpo, 'o aplicar() voltou a mexer no processo')
        self.assertNotIn('pararParaTroca', corpo, 'o aplicar() voltou a derrubar a API')
        laco = srv[srv.index('private fun monitorar()'):]
        laco = laco[:laco.index('\n    }')]
        self.assertNotIn('if (bloqueio != null) {', laco, 'o servico voltou a desistir de monitorar')
        self.assertIn('estado.startsWith("API ONLINE") && bloqueio != null', laco)
        self.assertIn('notificacao(IdiomaWca.t(applicationContext, texto))', laco)
        primeira = '\n'.join(main[main.index('private fun podeInstalarPrimeira()'):].split('\n')[:4])
        self.assertNotIn('ControleLicenca', primeira, 'o cadastro voltou a depender da licenca')
        # 16/12, 00:31: "continuo recebendo as informacoes do Receiver ... basicamente ali nas telas
        # ta tudo ativo" -- as quatro portas do whatsapp, nao so' o envio
        rcv = (KT / 'receiver/ServidorReceiver.kt').read_text()
        motor = (KT / 'tarefas/GerenciadorFluxos.kt').read_text()
        self.assertIn('if (com.wca.independente.ControleLicenca.motivo(context) != null) {\n'
                      '                    resposta("200 OK"); recusou("licença vencida"); return', rcv,
                      'o evento voltou a entrar no historico com a licenca vencida')
        self.assertIn('private fun licencaTrava(c: Context)', motor)
        self.assertIn('if (licencaTrava(context)) { informar("LICENCA_VENCIDA");return }', motor,
                      'a porta do evento de mensagem abriu')
        self.assertIn('if (licencaTrava(c)) { runCatching { diagnostico("LICENCA_VENCIDA") }; return }', motor,
                      'o gatilho de notificacao voltou a rodar sem licenca')
        self.assertIn('if (licencaTrava(c)) { runCatching { avisar("LICENCA_VENCIDA") }; return }', motor,
                      'o perfil de horario voltou a rodar sem licenca')
        html = (ROOT / 'assets/receiver-eventos.html').read_text(encoding='utf-8')
        self.assertIn("LICENCA_VENCIDA:'Licença vencida; renove o Premium para o WCA agir.'", html,
                      'a tela nao explica o codigo de recusa')
        for frase in ('a API continua subindo normal', 'cadastrando o número e mostrando as conexões'):
            self.assertIn(frase, guia, 'a guia parou de explicar a divisao')
        self.assertNotIn('não inicia a API', guia, 'a guia continua dizendo que a licenca barra a API')
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ROOT / ('assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8'))
            for razao in RAZOES_LICENCA:
                self.assertIn(razao, d, 'faltou o motivo da licenca em %s' % idioma)
                self.assertNotIn('API OFFLINE — ' + razao, d,
                                 '%s ainda tem a linha que dizia que a licenca segura a API' % idioma)
            for aviso in AVISOS_DO_SERVICO:
                self.assertIn(aviso, d, 'faltou o aviso da notificacao em %s' % idioma)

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


class UsoBloqueadoSemLicenca(unittest.TestCase):
    """21/12 (pedido com print): com a assinatura expirada/cancelada o app entra
    em modo restrito -- as telas de Envios, Perfis e Recebimentos nao abrem
    (dialogo formal com o motivo da ControleLicenca), o menu deixa ativos Guia
    de Ajuda, Suporte Tecnico, Verificar atualizacoes, Verificar Premium,
    Reiniciar WCA e Assinatura Premium, e o diagrama de status vira o amarelo
    de atencao ("nao deveria ficar Ok ja que ta expirado")."""

    def test_telas_de_envios_perfis_recebimentos_exigem_licenca(self):
        ui = (KT / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('private fun exigirLicenca()', ui)
        self.assertIn('"envios" -> { if (exigirLicenca())', ui)
        self.assertIn('"perfis" -> { if (exigirLicenca())', ui)
        self.assertIn('"recebimentos" -> { if (exigirLicenca())', ui)
        # guardas silenciosas em TODO caminho de abertura (inclusive restores)
        self.assertGreaterEqual(
            ui.count('if (ControleLicenca.motivo(this) != null) return'), 3)

    def test_menu_deixa_ativos_so_os_permitidos(self):
        fonte = (KT / 'MenuWca.kt').read_text(encoding='utf-8')
        self.assertIn(
            'SEM_LICENCA = setOf("settings", "voicemail", "review", "reinstall", "media", "toggle")',
            fonte)
        self.assertIn('__LICENCA__', fonte)
        self.assertIn('ControleLicenca.motivo(activity)', fonte)
        html = (ROOT / 'assets/menu-wca.html').read_text(encoding='utf-8')
        self.assertIn('atualizarLicenca(__LICENCA__)', html)
        # livres: Guia de Ajuda, Suporte Tecnico, Verificar atualizacoes,
        # Verificar Premium, Reiniciar WCA, Assinatura Premium
        self.assertIn(
            "a==='help'||a==='support'||a==='update'||a==='verify'||a==='restart'||a==='premium'",
            html)
        self.assertIn('.item.off', html)

    def test_diagrama_fica_no_amarelo_de_atencao(self):
        cartao = (KT / 'CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')
        self.assertIn('private var licencaBloqueada', cartao)
        self.assertIn('ControleLicenca.motivo(context) != null', cartao)
        self.assertIn('.put("atencao", licencaBloqueada)', cartao)
        self.assertIn('!licencaBloqueada &&', cartao)
        html = (ROOT / 'assets/status-conexao.html').read_text(encoding='utf-8')
        self.assertIn('body.atencao [data-s]{--c:#ffc233!important}', html)
        self.assertIn('o.atencao!==undefined', html)


if __name__ == '__main__':
    unittest.main()
