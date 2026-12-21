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


class PortaOcupadaTest(unittest.TestCase):
    """16/12/2026 16:10 — quem usa o aplicativo JUNTO com o projeto do Tasker ja tem a

    3000 ocupada pela API do Tasker. O aplicativo nao pode matar o que nao e' dele e nao
    pode desistir (sem API nao ha cadastro de numero nem pedido de renovacao): ele sobe a
    propria API na porta seguinte livre — 3001, 3002, ... — sem encostar em arquivo,
    configuracao ou processo do Tasker.
    """

    NOVA_FRASE = ("A porta configurada está em uso por outra execução. "
                  "A API do aplicativo vai subir na porta seguinte livre.")

    def setUp(self):
        self.api = APILOCAL.read_text(encoding='utf-8')
        inicio = self.api.index('portaAdotada = null')
        self.bloco = self.api[inicio:self.api.index('report("Verificando arquivos preparados')]

    def test_procura_porta_livre_antes_de_desistir(self):
        self.assertIn('primeiraPortaLivreDepoisDe(pedida)', self.bloco)
        self.assertLess(self.bloco.index('primeiraPortaLivreDepoisDe'),
                        self.bloco.index('Nenhum processo foi alterado'))

    def test_primeiro_tenta_liberar_o_processo_do_propric_app(self):
        # continua valendo: se a porta esta' presa por uma execucao anterior DO aplicativo,
        # encerra-a e tenta a porta configurada de novo antes de pular para a alternativa.
        self.assertLess(self.bloco.index('encerrarEsperando()'),
                        self.bloco.index('primeiraPortaLivreDepoisDe'))

    def test_nao_kill_processo_externo(self):
        # o killProcess so' pode aparecer dentro do ramo do processo antigo do app
        # (antes da busca de porta alternativa); nada de matar a API do Tasker.
        self.assertLess(self.bloco.index('android.os.Process.killProcess'),
                        self.bloco.index('primeiraPortaLivreDepoisDe'))

    def test_aplica_a_porta_escolhida_a_tudo(self):
        # definirPorta troca a variavel que status, requisicoes e QR ja usam, entao nao
        # existe "API na 3001 mas o app olhando a 3000".
        self.assertIn('definirPorta(alternativa)', self.bloco)
        self.assertIn('portaAdotada = pedida to alternativa', self.bloco)
        self.assertIn('fun portaEfetiva(): Int = porta', self.api)

    def test_busca_tem_limite_e_para_na_borda(self):
        self.assertIn('const val PORTAS_ALTERNATIVAS = 20', self.api)
        corpo = self.api[self.api.index('private fun primeiraPortaLivreDepoisDe'):]
        corpo = corpo[:corpo.index('\n    }\n')]
        self.assertIn('repeat(PORTAS_ALTERNATIVAS)', corpo)
        self.assertIn('if (valor > 65535) return null', corpo)
        self.assertIn('if (!ocupadaEm(valor)) return valor', corpo)

    def test_a_busca_e_so_um_probe_de_socket(self):
        corpo = self.api[self.api.index('private fun primeiraPortaLivreDepoisDe'):]
        corpo = corpo[:corpo.index('\n    }\n')]
        for proibido in ('File(', 'AtomicFile', '.env', 'Tasker', 'Process.', 'delete', 'writeText'):
            self.assertNotIn(proibido, corpo, 'a escolha de porta nao pode tocar em: ' + proibido)
        self.assertIn('Socket().use', self.api[self.api.index('private fun ocupadaEm'):])

    def test_sem_porta_livre_a_frase_antiga_continua(self):
        self.assertIn('?: return@synchronized IdiomaWca.t(context, "API OFFLINE — a porta da API '
                      'já está em uso. Nenhum processo foi alterado.") + " (porta $pedida)"', self.bloco)
        self.assertGreaterEqual(self.api.count("API OFFLINE — a porta da API já está em uso. Nenhum processo foi alterado."), 1)

    def test_online_mantem_o_prefixo_que_o_resto_espera(self):
        # `reiniciar`, `iniciar` e MainActivity testam startsWith("API ONLINE"); a porta extra
        # vem depois do ponto, entao o prefixo nao muda.
        base = '"API ONLINE — processo local respondeu autenticado."'
        self.assertEqual(self.api.count(base), 2, 'status() e tentarIniciar() usam a mesma frase')
        for m in re.finditer(re.escape(base), self.api):
            depois = self.api[m.end():m.end() + 3].strip()
            self.assertIn(depois[0], '+)\n', 'a frase precisa continuar comecando com API ONLINE')

    def test_a_frase_nova_esta_nos_cinco_catalogos(self):
        import json
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            dic = json.loads((ROOT / 'app/src/main/assets/idiomas' / (idioma + '.json')).read_text(encoding='utf-8'))
            self.assertIn(self.NOVA_FRASE, dic, idioma + '.json sem a frase da troca de porta')
        chaves = {i: len(json.loads((ROOT / 'app/src/main/assets/idiomas' / (i + '.json')).read_text(encoding='utf-8')))
                  for i in ('pt', 'en', 'it', 'fr', 'ru')}
        self.assertEqual(len(set(chaves.values())), 1, 'catalogos com numero diferente de chaves: %s' % chaves)

    def test_o_receptor_interno_nao_rouba_a_faixa(self):
        # ServidorReceiver usa porta efemera; se um dia ele fixar uma porta na faixa
        # 3001..3020, a busca do aplicativo poderia escolher a porta dele.
        texto = (ROOT / 'app/src/main/java/com/wca/independente/receiver/ServidorReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('localPort', texto)
        fixas = [int(n) for n in re.findall(r'\b(30[0-2][0-9])\b', texto)]
        self.assertEqual(fixas, [], 'ServidorReceiver fixou porta dentro da faixa alternativa: %s' % fixas)




class PortaTrocadaNoBinarioTest(unittest.TestCase):
    """16/12/2026, a segunda captura: o app escolhia 3001 e o binario morria mesmo assim.

    O binario le a flag --port e DEPOIS a sobrescreve com o APP_PORT do .env
    (api/cmd/root.go: initEnvConfig = viper "app_port"). Com o .env dizendo 3000,
    ele tentava a 3000 de novo: "address already in use", codigo 1. No viper a
    variavel de ambiente vence o arquivo, entao o processo filho recebe APP_PORT
    igual a porta escolhida -- e o .env do usuario continua intocado.
    """

    FRASE_AVISO = "Porta em uso nesta execução:"

    def setUp(self):
        self.api = APILOCAL.read_text(encoding='utf-8')
        self.main = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        self.aviso = (ROOT / 'app/src/main/java/com/wca/independente/AvisoCurto.kt').read_text(encoding='utf-8')
        self.notif = (ROOT / 'app/src/main/java/com/wca/independente/NotificacaoAtualizacao.kt').read_text(encoding='utf-8')

    def test_o_processo_filho_recebe_a_porta_escolhida_pelo_ambiente(self):
        # A linha que corrige o codigo 1: APP_PORT no ambiente vence o .env no viper.
        self.assertIn('builder.environment()["APP_PORT"] = porta.toString()', self.api)
        # --port continua vindo junto (binarios antigos).
        self.assertIn('"--port", porta.toString()', self.api)

    def test_o_ambiente_e_so_do_processo_nada_e_gravado(self):
        # A troca de porta continua nao persistindo: o .env nao e' reescrito.
        inicio = self.api.index('portaAdotada = null')
        bloco = self.api[inicio:self.api.index('report("Verificando arquivos preparados')]
        self.assertNotIn('writeText', bloco)
        self.assertNotIn('AtomicFile', bloco)

    def test_aviso_breve_na_tela_quando_a_porta_troca(self):
        # 16/12, pedido literal: "nao deve ser exibido na notificacao... alguma coisa
        # dentro do proprio aplicativo, uma breve informacao, foram 5 segundos".
        self.assertIn('const val DURACAO_MS = 5_000L', self.aviso)
        self.assertIn('handler.postDelayed(remover, DURACAO_MS)', self.aviso)
        self.assertIn('private fun esconder()', self.aviso, 'o aviso tem que sumir sozinho')
        self.assertIn('AvisoCurto.mostrar(this,', self.main)
        # 2a rodada: "so' a informacao da porta que esta' sendo usada no momento".
        self.assertIn('IdiomaWca.t(this, "Porta em uso nesta execução:") + " $efetiva"', self.main)
        self.assertNotIn('→ ${trocada.second}', self.main, 'sem a transicao 3000 -> 3001')

    def test_a_gaveta_fica_so_para_atualizacoes(self):
        # A porta NUNCA vai para a gaveta; "Atualização do WCA" continua sendo o
        # unico uso da notificacao.
        self.assertNotIn('mostrarPorta', self.notif, 'a gaveta nao pode receber a porta')
        self.assertNotIn('mostrarPorta', self.api)
        self.assertNotIn('AVISO_PORTA', self.notif)
        self.assertIn('fun mostrar(context: Context, titulo: String, texto: String)', self.notif)

    def test_frase_do_aviso_nos_cinco_catalogos(self):
        import json
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            dic = json.loads((ROOT / 'app/src/main/assets/idiomas' / (idioma + '.json')).read_text(encoding='utf-8'))
            self.assertIn(self.FRASE_AVISO, dic, idioma + '.json sem a frase do aviso de porta')
            self.assertNotIn("API do aplicativo iniciada na porta seguinte livre", dic,
                             'a frase longa da notificacao antiga saiu de circulacao')

    def test_so_avisa_quando_traz_noticia(self):
        # 17/12: "nao toda vez que abrir o aplicativo" -- o aviso aparece so' na
        # primeira vez apos instalar (nenhuma porta lembrada) ou quando a porta
        # em uso muda; na reabertura com a mesma porta, silencio.
        self.assertIn('val efetiva = ApiLocal.portaEfetiva()', self.main)
        self.assertIn('lembrar.getInt("porta_anunciada", -1) != efetiva', self.main)
        self.assertIn('lembrar.edit().putInt("porta_anunciada", efetiva).apply()', self.main)




class PortaNaTelaDeConfiguracoesTest(unittest.TestCase):
    """16/12, a terceira captura: "consta como 3.000 ainda... nao sei se isso e normal".

    O campo APP_PORT e' a porta CONFIGURADA -- a que o aplicativo tenta primeiro --
    e por isso continua mostrando 3000 com a API rodando na 3001. Para nao ficar
    parecendo errado, a tela mostra tambem a porta em uso desta execucao, com os
    dois numeros, quando houve troca.
    """

    NOTA1 = "Porta em uso nesta execução:"
    NOTA2 = ("A porta do campo é a que o aplicativo tenta primeiro; "
             "a configurada estava ocupada por outra execução.")

    def setUp(self):
        self.api = APILOCAL.read_text(encoding='utf-8')
        self.tela = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApi.kt').read_text(encoding='utf-8')
        self.html = HTML.read_text(encoding='utf-8')

    def test_o_app_expoe_a_troca_de_porta(self):
        self.assertIn('fun trocaDePorta(): Pair<Int, Int>? = portaAdotada', self.api)

    def test_a_tela_monta_a_nota_com_a_porta_em_uso(self):
        self.assertIn('val trocada = ApiLocal.trocaDePorta()', self.tela)
        self.assertIn('if (trocada != null) config.put("notaPorta",', self.tela)
        self.assertIn('" ${trocada.second} — "', self.tela)
        # 2a rodada (16/12): nada de "3000 → 3001"; so' a porta em uso.
        self.assertNotIn('→ ${trocada.second}', self.tela)
        # os dois textos passam pelo catalogo (IdiomaWca.t)
        self.assertIn('IdiomaWca.t(activity, "%s")' % self.NOTA1, self.tela)
        self.assertIn('IdiomaWca.t(activity, "%s")' % self.NOTA2, self.tela)

    def test_o_html_mostra_a_nota_abaixo_do_campo_da_porta(self):
        self.assertIn("if(f.key==='APP_PORT'&&data.notaPorta)", self.html)
        self.assertIn('host.appendChild(nota)', self.html)

    def test_a_nota_nao_aparece_sem_troca(self):
        # notaPorta so' e' preenchida com troca != null; o html nem renderiza sem ela.
        self.assertEqual(1, self.tela.count('put("notaPorta"'))

    def test_frases_da_nota_nos_cinco_catalogos(self):
        import json
        for idioma in ('pt', 'en', 'it', 'fr', 'ru'):
            dic = json.loads((ROOT / 'app/src/main/assets/idiomas' / (idioma + '.json')).read_text(encoding='utf-8'))
            self.assertIn(self.NOTA1, dic, idioma + '.json sem a primeira linha da nota')
            self.assertIn(self.NOTA2, dic, idioma + '.json sem a segunda linha da nota')

    def test_a_ajuda_do_campo_explica_a_troca(self):
        self.assertIn('Se estiver ocupada, o aplicativo sobe na seguinte livre e mostra um aviso breve na tela.', self.tela)


class PortaNasConfiguracoesTest(unittest.TestCase):
    """18/12: o usuario quis ver, na janela de configuracoes do aplicativo, qual
    porta esta conectada no momento (3000, 3001, ...)."""

    def setUp(self):
        self.conf = (ROOT / 'app/src/main/java/com/wca/independente/ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_a_porta_em_uso_aparece_na_janela(self):
        self.assertIn('t("Porta conectada")', self.conf)
        self.assertIn('ApiLocal.portaAtual()', self.conf)
        # o valor vem da porta efetiva em memoria -- nunca relendo o .env na janela
        self.assertNotIn('portaDe(', self.conf)

    def test_a_porta_vira_selos_no_titulo_sem_rotulo_na_tela(self):
        # 20/12: "ficou muito esquisito" a linha "Porta conectada 3000" -- agora
        # e' so o numero, um pouco maior, num selo logo abaixo do titulo. O
        # rotulo continua existindo para o leitor de tela (contentDescription).
        self.assertIn('contentDescription = t("Porta conectada")', self.conf)
        self.assertNotIn('text = t("Porta conectada")', self.conf, 'o rotulo nao pode voltar para a tela')
        # 20/12 (tarde): o selo estava colado no titulo e grande demais --
        # ganhou respiro acima (topMargin) e ficou um pouco menor.
        self.assertIn('gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10); bottomMargin = dp(12)', self.conf)
        self.assertIn('text = porta.toString()\n            Responsivo.tamanho(this, 17f)', self.conf)

    def test_a_chave_esta_nos_cinco_catalogos(self):
        import json
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ROOT / ('app/src/main/assets/idiomas/%s.json' % lang)).read_text(encoding='utf-8'))
            self.assertIn('Porta conectada', d, lang)


if __name__ == '__main__':
    unittest.main()
