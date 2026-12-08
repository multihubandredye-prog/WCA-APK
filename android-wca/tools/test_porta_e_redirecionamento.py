"""Porta da API e redirecionamento do webhook nas Configuracoes da API.

Pedido: poder alterar a porta e o caminho do redirecionamento (ex.: /Tasker)
nas Configuracoes da API, aplicando ao salvar -- mantendo o aplicativo
funcionando como hoje (porta 3000 por padrao e o receptor interno sempre
ligado).

O que fica preso aqui:

1. A porta da API vem de APP_PORT no .env; o padrao continua 3000 e o app
   usa a mesma porta no status, nas requisicoes e no QR code.
2. Trocar a porta e salvar reinicia a API: `reiniciar` compara a porta antiga
   com a nova e encerra o processo antes de subir o novo (sem duas instancias).
3. O redirecionamento e' http://127.0.0.1:<porta><caminho> e entra na lista
   de destinos do WHATSAPP_WEBHOOK; caminho vazio desliga.
4. A janela HTML aceita os tipos `porta` e `caminho` e os valida.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
APILOCAL = ROOT / 'app/src/main/java/com/wca/independente/ApiLocal.kt'
CONFIGAPI = ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApi.kt'
HTML = ROOT / 'app/src/main/assets/configuracoes-api.html'
ENV = ROOT / 'app/src/main/assets/wca-default.env'


class PortaTest(unittest.TestCase):
    def setUp(self):
        self.api = APILOCAL.read_text(encoding='utf-8')

    def test_padrao_continua_3000(self):
        self.assertIn('const val PORTA_PADRAO = 3000', self.api)
        self.assertIn('var porta = PORTA_PADRAO', self.api)
        self.assertIn('?: PORTA_PADRAO', self.api)

    def test_porta_vem_do_env(self):
        self.assertIn('fun portaDe(context: Context): Int', self.api)
        trecho = self.api[self.api.index('fun portaDe'):]
        trecho = trecho[:trecho.index('fun definirPorta')]
        self.assertIn('APP_PORT', trecho)
        self.assertIn('wca-runtime/.env', trecho)

    def test_faixa_valida(self):
        self.assertIn('it in 1024..65535', self.api)

    def test_app_usa_a_porta_configurada(self):
        # Nenhuma chamada pode continuar presa na constante antiga.
        self.assertNotIn('InetSocketAddress("127.0.0.1", PORT)', self.api)
        self.assertNotIn('"--port", PORT.toString()', self.api)
        self.assertEqual(self.api.count('URL("http://127.0.0.1:$porta$path")'), 5)
        self.assertIn('"--port", porta.toString()', self.api)

    def test_sincroniza_antes_de_checar_ocupacao(self):
        # A checagem de ocupacao roda na porta nova: sincronizar depois faria o
        # app olhar a porta antiga e desistir (ou achar livre a porta errada).
        trecho = self.api[self.api.index('fun iniciar('):]
        self.assertLess(trecho.index('sincronizarPorta(context)'), trecho.index('if (isOccupied())'))

    def test_reiniciar_encerra_o_processo_da_porta_antiga(self):
        trecho = self.api[self.api.index('fun reiniciar('):]
        trecho = trecho[:trecho.index('fun imagemQr')]
        self.assertIn('val portaAnterior = porta', trecho)
        self.assertIn('sincronizarPorta(context)', trecho)
        self.assertIn('if (porta != portaAnterior)', trecho)
        self.assertIn('p.destroy()', trecho)
        self.assertIn('iniciar(context, report)', trecho)


class RedirecionamentoTest(unittest.TestCase):
    def setUp(self):
        self.api = APILOCAL.read_text(encoding='utf-8')
        self.env = ENV.read_text(encoding='utf-8')

    def test_endereco_montado(self):
        trecho = self.api[self.api.index('fun redirecionamentoDe'):]
        trecho = trecho[:trecho.index('fun sincronizarPorta')]
        self.assertIn('WCA_REDIRECIONAMENTO_PORTA', trecho)
        self.assertIn('WCA_REDIRECIONAMENTO_CAMINHO', trecho)
        self.assertIn('"http://127.0.0.1:$p$caminho"', trecho)
        # Caminho vazio/invalido desliga o redirecionamento.
        self.assertIn('if (caminho.isEmpty()', trecho)

    def test_entra_nos_destinos_junto_do_receptor_interno(self):
        trecho = self.api[self.api.index('val externos'):]
        trecho = trecho[:trecho.index('builder.environment()["APP_HOST"]')]
        self.assertIn('listOf(redirecionamentoDe(context))', trecho)
        self.assertIn('receiver', trecho)
        self.assertIn('distinct()', trecho)

    def test_env_padrao_traz_o_redirecionamento_do_tasker(self):
        self.assertIn('WCA_REDIRECIONAMENTO_PORTA=3129', self.env)
        self.assertIn('WCA_REDIRECIONAMENTO_CAMINHO=/Tasker', self.env)

    def test_env_antigo_recebe_as_chaves_uma_vez(self):
        # O .env do usuario (1.1.15) nao tem as chaves: sem isso o
        # redirecionamento nao existiria para quem ja' usa o aplicativo.
        trecho = self.api[self.api.index('private fun prepararConfiguracao'):]
        trecho = trecho[:trecho.index('fun configuracaoExiste')]
        self.assertIn('WCA_REDIRECIONAMENTO_PORTA=3129', trecho)
        self.assertIn('WCA_REDIRECIONAMENTO_CAMINHO=/Tasker', trecho)
        self.assertIn('containsMatchIn(texto)', trecho)


class JanelaTest(unittest.TestCase):
    def setUp(self):
        self.config = CONFIGAPI.read_text(encoding='utf-8')
        self.html = HTML.read_text(encoding='utf-8')

    def test_campos_existem(self):
        for chave, tipo in (('APP_PORT', 'porta'),
                            ('WCA_REDIRECIONAMENTO_PORTA', 'porta'),
                            ('WCA_REDIRECIONAMENTO_CAMINHO', 'caminho')):
            m = re.search(r'Campo\("' + chave + r'", "([^"]+)", "([^"]+)", "' + tipo + '"', self.config)
            self.assertIsNotNone(m, f'campo {chave} ({tipo}) ausente')

    def test_validacao_da_porta_e_do_caminho(self):
        trecho = self.config[self.config.index('"porta" ->'):]
        trecho = trecho[:trecho.index('"caminho" ->')]
        self.assertIn('1024..65535', trecho)
        caminho = self.config[self.config.index('"caminho" ->'):]
        caminho = caminho[:caminho.index('else -> {')]
        self.assertIn('startsWith("/")', caminho)
        self.assertIn('contains(\' \')', caminho)

    def test_env_antigo_mostra_o_padrao(self):
        trecho = self.config[self.config.index('val state = values(original)'):]
        trecho = trecho[:trecho.index('val definition')]
        self.assertIn('state["APP_PORT"]', trecho)
        self.assertIn('3129', trecho)
        self.assertIn('/Tasker', trecho)

    def test_salvar_atualiza_a_porta_em_memoria(self):
        # Sem isso o reinicio perguntaria a porta antiga e a API nao voltaria.
        self.assertIn('ApiLocal.portaValida(edits["APP_PORT"]', self.config)
        self.assertIn('ApiLocal.definirPorta(it)', self.config)

    def test_html_aceita_porta_e_caminho(self):
        # A porta abre teclado numerico; o caminho nao ganha maiuscula automatica
        # (o Tasker compara o caminho como ele foi escrito).
        self.assertIn("includes(f.type))input.inputMode='numeric'", self.html)
        self.assertIn("input.autocapitalize='none'", self.html)
        self.assertIn("input.type='text'", self.html)


if __name__ == '__main__':
    unittest.main()
