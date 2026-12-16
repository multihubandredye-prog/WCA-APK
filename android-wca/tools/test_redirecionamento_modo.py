# -*- coding: utf-8 -*-
"""Redirecionamento do aviso para outra porta: ligar/desligar, paridade com RECEBIMENTOS
e o intervalo entre envios que nao pode atrasar conversa alheia.

Tudo aqui e ancora no codigo real (Kotlin nao compila neste ambiente -- compila no CI,
e foi assim que as outras guards foram escritas), mas cada ancora e conferida por
mutacao: o teste precisa falhar quando o comportamento some.
"""
import json
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
ASSETS = RAIZ / 'android-wca/app/src/main/assets'


class ModoRedirecionamentoTest(unittest.TestCase):
    def setUp(self):
        self.api = (JAVA / 'ApiLocal.kt').read_text(encoding='utf-8')
        self.tela = (JAVA / 'ConfiguracoesApi.kt').read_text(encoding='utf-8')
        self.env = (ASSETS / 'wca-default.env').read_text(encoding='utf-8')

    def test_o_padrao_e_desligado_desde_16_12(self):
        # 16/12, pedido do usuario: "a questao dos redirecionamento de porta eu quero
        # que por padrao fique desativado". Antes (10/12) sem a chave valia o modo
        # antigo (ligado); agora quem nao escolheu nao manda nada -- e escolher
        # "Como a API" e' explicito.
        self.assertIn('const val MODO_API = "ligado"', self.api)
        self.assertIn('const val MODO_APLICATIVO = "pelo_aplicativo"', self.api)
        self.assertIn('const val MODO_DESLIGADO = "desligado"', self.api)
        self.assertIn('MODO_API, MODO_APLICATIVO, MODO_DESLIGADO -> lido', self.api,
                      'os tres valores escolhidos na tela tem que valer como estao')
        self.assertIn('else -> MODO_DESLIGADO', self.api,
                      'sem a chave (ou valor desconhecido) o padrao e desligado')
        self.assertNotIn('else -> MODO_API', self.api,
                         'o padrao antigo (ligado) foi revogado em 16/12')
        self.assertIn('WCA_REDIRECIONAMENTO_MODO=desligado', self.env)
        self.assertEqual(1, self.env.count('WCA_REDIRECIONAMENTO_MODO='),
                         'chave duplicada no .env quebra a gravacao da tela')
        self.assertIn('add("WCA_REDIRECIONAMENTO_MODO=desligado")', self.api,
                      'configuracao antiga sem a chave ganha o padrao novo')

    def test_o_arquivo_com_chave_repetida_e_corrigido_sozinho(self):
        # 16/12: o .env do aparelho do usuario nasceu do padrao antigo, com
        # WCA_REDIRECIONAMENTO_MODO DUPLICADA, e todo salvamento morria em
        # "Chave duplicada" sem explicar nada. O app repara antes de ler, tanto
        # ao iniciar a API quanto ao abrir as Configuracoes.
        self.assertIn('fun repararDuplicidades(config: File)', self.api)
        self.assertIn('repararDuplicidades(config)', self.api,
                      'prepararConfiguracao tem que reparar antes de ler')
        self.assertIn('runCatching { ApiLocal.repararDuplicidades(file) }', self.tela,
                      'abrir a janela tem que reparar antes de mostrar')
        # fica a ULTIMA repeticao: e' a que a tela mostra e a que a pessoa escolheu
        self.assertIn('chave == null || ultima[chave] == i', self.api)
        self.assertIn('.antes-deduplicar', self.api, 'a correcao guarda backup')

    def test_a_mensagem_de_erro_nomeia_o_campo_e_a_chave(self):
        # O usuario: "nao entendi qual seria essa chave, deveria especificar melhor".
        self.assertNotIn('Chave duplicada: $key. Nenhuma alteração foi gravada.', self.tela,
                         'a frase crua nao explica nada')
        self.assertIn('IdiomaWca.t(activity, "Nada foi salvo: a configuração")', self.tela)
        self.assertIn('fields.firstOrNull { it.key == key }?.titulo', self.tela,
                      'a mensagem tem que nomear o campo da tela')
        self.assertIn('IdiomaWca.t(activity, "está com a linha repetida no arquivo .env. '
                      'O aplicativo corrige a repetição sozinho; reabra esta janela e salve de novo.")', self.tela)
        catalogos = {i: json.loads((ASSETS / 'idiomas' / ('%s.json' % i)).read_text(encoding='utf-8'))
                     for i in ('pt', 'en', 'fr', 'it', 'ru')}
        for chave in ('Nada foi salvo: a configuração',
                      'está com a linha repetida no arquivo .env. '
                      'O aplicativo corrige a repetição sozinho; reabra esta janela e salve de novo.'):
            for idioma, d in catalogos.items():
                with self.subTest(chave=chave[:28], idioma=idioma):
                    self.assertIn(chave, d)
                    self.assertTrue(d[chave].strip())

    def test_a_api_somente_na_nada_fora_do_modo_api(self):
        i = self.api.index('fun redirecionamentoDe(context: Context): String')
        corpo = self.api[i:self.api.index('\n    }', i)]
        self.assertIn('if (modoRedirecionamento(context) != MODO_API) return ""', corpo,
                      'com o modo desligado a API continuaria postando')

    def test_o_aplicativo_somente_no_modo_aplicativo(self):
        i = self.api.index('fun destinoDoAplicativo(context: Context): String')
        corpo = self.api[i:self.api.index('\n    }', i)]
        self.assertIn('if (modoRedirecionamento(context) != MODO_APLICATIVO) return ""', corpo,
                      'o aviso sairia duas vezes: pela API e pelo aplicativo')
        # as duas saidas usam o MESMO endereco, montado uma unica vez no arquivo
        self.assertIn('return enderecoRedirecionamento(context)', corpo,
                      'o aplicativo pode apontar para outra porta que a tela mostra')
        ini = self.api.index('fun redirecionamentoDe(context: Context): String')
        self.assertIn('return enderecoRedirecionamento(context)', self.api[ini:i],
                      'a API e o aplicativo podem divergir no destino')
        leitor = self.api[self.api.index('private fun enderecoRedirecionamento'):]
        leitor = leitor[:leitor.index('\n    }')]
        for chave in ('WCA_REDIRECIONAMENTO_PORTA', 'WCA_REDIRECIONAMENTO_CAMINHO',
                      'return "http://127.0.0.1:$p$caminho"', 'portaValida('):
            self.assertIn(chave, leitor, 'falta %s no endereco compartilhado' % chave)
        # o arquivo monta outras urls locais tambem; o destino do redirecionamento e um so
        self.assertEqual(1, self.api.count('http://127.0.0.1:$p$caminho'),
                         'o endereco do redirecionamento nao pode ser montado em dois lugares')

    def test_a_tela_da_api_oferece_os_tres_modos(self):
        self.assertIn('Campo("WCA_REDIRECIONAMENTO_MODO", "Redirecionar para outra porta", '
                      '"Redirecionamento do webhook", "opcoes"', self.tela)
        self.assertIn('ligado:Como a API|pelo_aplicativo:Pelo aplicativo '
                      '(igual a RECEBIMENTOS)|desligado:Desligado (padrao)', self.tela,
                      '(padrao) tem que estar no Desligado desde 16/12')
        # vem antes da porta: quem desliga nao precisa procurar os outros campos
        self.assertLess(self.tela.index('WCA_REDIRECIONAMENTO_MODO'),
                        self.tela.index('WCA_REDIRECIONAMENTO_PORTA'))
        catalogos = {i: json.loads((ASSETS / 'idiomas' / ('%s.json' % i)).read_text(encoding='utf-8'))
                     for i in ('pt', 'en', 'fr', 'it', 'ru')}
        for chave in ('Redirecionar para outra porta',
                     'ligado:Como a API|pelo_aplicativo:Pelo aplicativo '
                     '(igual a RECEBIMENTOS)|desligado:Desligado (padrao)',
                     'Como a API', 'Desligado (padrao)'):
            for idioma, d in catalogos.items():
                with self.subTest(chave=chave[:28], idioma=idioma):
                    self.assertIn(chave, d)
                    self.assertTrue(d[chave].strip())


class ParidadeDoAvisoTest(unittest.TestCase):
    """O pedido: "as informacoes recebidas no APK nao tem nada a ver com as redirecionadas"."""

    def setUp(self):
        self.r = (JAVA / 'receiver/ServidorReceiver.kt').read_text(encoding='utf-8')
        self.w = (JAVA / 'receiver/RedirecionamentoWca.kt').read_text(encoding='utf-8')

    def test_o_redirecionamento_sai_depois_de_enriquecer(self):
        i = self.r.index('event.put("variaveis", ParserTasker.parse(')
        j = self.r.index('RedirecionamentoWca.enviarAsync(context, event)')
        k = self.r.index('GerenciadorFluxos.receber(context,event)')
        self.assertLess(i, j, 'postaria um aviso sem as variaveis que a tela mostra')
        self.assertLess(j, k, 'o redirecionamento atrasaria a execucao dos perfis')

    def test_o_envio_nao_pode_atrasar_nem_quebrar_o_recebimento(self):
        self.assertIn('runCatching { RedirecionamentoWca.enviarAsync(context, event) }', self.r,
                      'uma porta fechada derrubaria o aceite do evento')
        self.assertIn('Executors.newSingleThreadExecutor', self.w)
        self.assertIn('isDaemon = true', self.w)
        self.assertIn('fila.execute { postar(destino, corpo, segredo(app)) }', self.w)
        self.assertIn('connectTimeout = TIMEOUT_MS', self.w)
        self.assertIn('readTimeout = TIMEOUT_MS', self.w)
        self.assertIn('corpo.length > 2_000_000', self.w, 'sem teto de tamanho a fila incharia')
        self.assertIn('} catch (e: Exception) {', self.w)
        # o registro postado e' o mesmo objeto que foi para o historico
        self.assertIn('fun enviarAsync(context: Context, registro: JSONObject)', self.w)
        self.assertIn('registro.toString()', self.w)

    def test_a_assinatura_e_a_mesma_do_nucleo(self):
        self.assertIn('"HmacSHA256"', self.w)
        self.assertIn('X-Hub-Signature-256', self.w)
        self.assertIn('WHATSAPP_WEBHOOK_SECRET', self.w)
        self.assertIn('if (chave.isEmpty()) return null', self.w,
                      'sem segredo configurado nao se pode assinar com chave vazia')


class IntervaloPorConversaTest(unittest.TestCase):
    """10/12, 14:07: "o delay na resposta esta muito grande".

    O piso de intervalo era uma variavel unica para o aplicativo inteiro: um envio para
    uma conversa atrasava qualquer outra, e o eco do que o proprio aplicativo enviava
    entrava na fila serial dos perfis.
    """

    def setUp(self):
        self.g = (JAVA / 'tarefas/GerenciadorFluxos.kt').read_text(encoding='utf-8')

    def test_nao_ha_mais_relogio_global(self):
        self.assertNotIn('private var ultimaAcao=0L', self.g)
        self.assertIn('private val ultimaAcaoPorConversa=java.util.concurrent.ConcurrentHashMap<String,Long>()',
                      self.g)
        self.assertNotIn('SystemClock.elapsedRealtime()-ultimaAcao', self.g,
                         'sobrou leitura do relogio global')
        self.assertNotIn('ultimaAcao=SystemClock.elapsedRealtime()', self.g,
                         'sobrou escrita no relogio global')
        self.assertIn('if(ultimaAcaoPorConversa.size>512) ultimaAcaoPorConversa.clear()', self.g,
                       'sem teto o mapa cresce com cada conversa vista')

    def test_cada_espera_fala_com_a_sua_conversa(self):
        for chamada in ('esperaDe(e.conversa,intervaloMs)', 'esperaDe(destino,intervaloMs)'):
            self.assertIn(chamada, self.g, chamada)
        for marca in ('marcado(e.conversa)', 'marcado(destino)'):
            self.assertIn(marca, self.g, marca)
        # toda espera passa por esperaDe/marcado: nenhum calculo solto do intervalo
        self.assertGreaterEqual(sites := self.g.count('esperaDe('), 4, 'esperas por conversa: %d' % sites)
        self.assertGreaterEqual(self.g.count('marcado('), 6, 'marcaes por conversa insuficientes')
        # o calculo do intervalo existe uma unica vez no arquivo: dentro de esperaDe
        self.assertEqual(1, self.g.count('intervaloMs-(SystemClock.elapsedRealtime()-ultima)'),
                         'o calculo voltou a existir fora da funcao por conversa')

    def test_o_eco_de_si_mesmo_nao_aciona_perfil(self):
        """Mensagem propia se corta pelo id enviado, nao por IsFromMe (10/12, 16:35).

        A 1.1.70 derrubava todo IsFromMe=true dentro de receber(), antes de olhar os
        perfis. Isso matou a opcao "Incluir mensagens enviadas por mim" do perfil e fez o
        teste mais obvio do aplicativo -- digitar o gatilho no proprio WhatsApp -- parar de
        acionar perfil nenhum. O atalho continua para o caso em que nenhum perfil ligado
        aceita mensagem propia (e ai que ele economizava a fila serial).
        """
        i = self.g.index('fun receber(context: Context, recebido: JSONObject')
        corpo = self.g[i:self.g.index('internal interface Transporte')]
        self.assertNotIn('if ("true".equals(p.optString("IsFromMe"', corpo,
                         'a guarda cega por IsFromMe voltou: o perfil com a opcao de '
                         'incluir mensagens enviadas por mim para de disparar')
        self.assertIn('if (e.enviadoPorMim && !aceitaPropria(context))', corpo)
        self.assertLess(corpo.index('aceitaPropria(context)'), corpo.index('fila.execute'),
                        'o atalho precisa vir antes de tocar na fila serial')
        j = self.g.index('private fun aceitaPropria')
        aceita = self.g[j:self.g.index('\n\n', j)]
        self.assertIn('it.fluxo.ativo', aceita, 'perfil desligado contaria como aceita-propria')
        self.assertIn('it.fluxo.incluirProprias', aceita)
        self.assertIn('it.textoSomente()', aceita, 'perfil com tarefa que o caminho nao roda nao vale de escape')
        self.assertIn('catch (_: Exception) { true }', aceita,
                      'falha ao ler os perfis tem de deixar o evento passar, nao derruba-lo')
        # quem ligou a opcao continua acionando: a decisao e' do motor, por perfil
        motor = (JAVA / 'tarefas/MotorFluxo.java').read_text(encoding='utf-8')
        self.assertIn('evento.enviadoPorMim && !fluxo.incluirProprias', motor)
        # e o eco do que o proprio aplicativo enviou segue cortado pelo identificador
        self.assertIn('motivoEco(db,e)', self.g)
        banco = (JAVA / 'tarefas/BancoTarefas.kt').read_text(encoding='utf-8')
        self.assertIn('ECO_CONHECIDO', banco)
        self.assertIn('SELECT 1 FROM enviadas WHERE conta=? AND mensagem=?', banco)

    def test_um_carimho_ilegivel_nao_desliga_os_perfis(self):
        """Sem ler o Timestamp o caminho todo caia em HORARIO_INVALIDO (10/12, 16:35).

        A API manda o carimho as vezes sem o 'Z', as vezes em epoch. Rejeitar o evento por
        isso tem exatamente a cara de "perfil ativo nao aciona" -- so' que sem aviso nenhum.
        """
        i = self.g.index('fun receber(context: Context, recebido: JSONObject')
        corpo = self.g[i:self.g.index('internal interface Transporte')]
        self.assertIn('carimboDoEvento(p,body) ?: run { informar("HORARIO_INVALIDO"); System.currentTimeMillis() }',
                      corpo, 'carimho ilegivel tem de ficar no diagnostico e seguir com o relogio do telefone')
        self.assertNotIn('HORARIO_INVALIDO");return', corpo, 'carimho ilegivel derrubando o evento')
        self.assertIn('>5*60_000L', corpo, 'a janela contra reenvio antigo nao pode sumir junto')
        j = self.g.index('private fun carimboDoEvento')
        fun = self.g[j:self.g.index('\n    }\n', j)]
        for forma in ('Instant.parse', 'OffsetDateTime.parse', 'LocalDateTime.parse', 'digitos.length in 10..13'):
            self.assertIn(forma, fun, 'formato de carimho nao coberto: %s' % forma)
        self.assertIn('ZoneId.systemDefault()', fun, 'sem fuso tem de ser lido como hora local')
        self.assertIn('call.offer', corpo, 'o aviso de chamada nao pode voltar a depender do Payload')

    def test_a_tela_de_recebimentos_explica_o_codigo(self):
        html = (ASSETS / 'receiver-eventos.html').read_text(encoding='utf-8')
        self.assertIn("EVENTO_MEU:'Mensagem enviada por você; nenhum perfil ligado aceita mensagem própria.'", html)
        # 16/12, 00:31: a recusa por licenca vencida tem de aparecer escrita na tela
        self.assertIn("LICENCA_VENCIDA:'Licença vencida; renove o Premium para o WCA agir.'", html)
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ASSETS / 'idiomas' / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            with self.subTest(idioma=idioma):
                self.assertIn('Mensagem enviada por você; nenhum perfil ligado aceita mensagem própria.', d)
                self.assertIn('Licença vencida; renove o Premium para o WCA agir.', d)


if __name__ == '__main__':
    unittest.main()
