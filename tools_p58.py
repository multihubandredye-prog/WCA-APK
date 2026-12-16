# -*- coding: utf-8 -*-
"""1.1.124 -- guia, catalogos, guardas e changelog do "licenca barra o uso, nao o aplicativo".

Continua o tools_p57.py (mexeu so' no codigo). Aqui: as frases da guia que passaram a mentir depois
da troca, as chaves de catalogo correspondentes, as guardas presas no desenho antigo
(test_controle_licenca e conferir_apk) e a nota do changelog.
"""
import json
import pathlib

BASE = pathlib.Path('android-wca/app/src/main')
GUIA = BASE / 'assets/ajuda-wca.html'
CL = pathlib.Path('resources/changelog.txt')
TESTE = pathlib.Path('android-wca/tools/test_controle_licenca.py')
CONF = pathlib.Path('android-wca/tools/conferir_apk.py')
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
passos = []

# ------------------------------------------------------------ os textos (pt, en, fr, it, ru)
ITEM1 = (
 'Com a licença vencida ou cancelada a API continua subindo normal: o que o WCA segura é o uso — '
 'enviar mensagem, criar grupo, mexer em contato ou responder chamada. O cartão do Premium mostra o '
 'estado da licença no alto da tela, e cada tentativa de enviar devolve o aviso de renovar. Cadastrar '
 'o número, ver as conexões e o QR continuam funcionando.',
 'With the licence expired or cancelled the API still comes up normally: what WCA holds back is the '
 'use — send a message, create a group, touch a contact or answer a call. The Premium card shows the '
 'licence state at the top of the screen, and every attempt to send returns the renew notice. '
 'Registering the number, viewing the connections and the QR keep working.',
 'Avec la licence expirée ou annulée, l’API démarre toujours normalement : ce que WCA retient, c’est '
 'l’usage — envoyer un message, créer un groupe, toucher un contact ou répondre à un appel. La carte '
 'Premium affiche l’état de la licence en haut de l’écran, et chaque tentative d’envoi renvoie l’avis '
 'de renouveler. Enregistrer le numéro, voir les connexions et le QR continuent de fonctionner.',
 'Con la licenza scaduta o annullata l’API continua ad avviarsi normalmente: quello che WCA trattiene '
 'è l’uso — inviare messaggio, creare gruppo, toccare un contatto o rispondere a una chiamata. Il '
 'riquadro Premium mostra lo stato della licenza in alto nello schermo, e ogni tentativo di invio '
 'risponde con l’avviso di rinnovare. Registrare il numero, vedere le connessioni e il QR continuano '
 'a funzionare.',
 'При истёкшей или отменённой лицензии API по-прежнему поднимается нормально: WCA удерживает '
 'использование — отправить сообщение, создать группу, тронуть контакт или ответить на звонок. '
 'Карточка Премиум показывает состояние лицензии сверху экрана, и каждая попытка отправить возвращает '
 'предупреждение продлить. Зарегистрировать номер, смотреть подключения и QR тоже продолжают работать.')
ITEM1_VELHO = (
 'As três primeiras linhas acima são o caminho normal. Se a licença estiver vencida ou cancelada, '
 'porém, o WCA não inicia a API: o cartão da tela inicial escreve o motivo no lugar do estado, do tipo '
 '“API OFFLINE — Período de teste expirado”, e a faixa acima diz ASSINATURA EXPIRADA. Renove o Premium '
 'e o botão volta a funcionar sozinho.')

ITEM3 = (
 'Enquanto a licença não está valendo, a notificação persistente do WCA mostra “API online; renove a '
 'licença para enviar.”, e nenhuma rotina de perfil, envio avulso ou caixa postal toca no WhatsApp — '
 'as listas de conexões, o cadastro e o estado da API seguem funcionando.',
 'While the licence is not active, the persistent WCA notification shows “API online; renew the licence '
 'to send.”, and no profile, one-off send or mailbox routine touches WhatsApp — the connection lists, '
 'the registration and the API state keep working.',
 'Tant que la licence n’est pas valable, la notification persistante de WCA affiche « API en ligne ; '
 'renouvelez la licence pour envoyer. », et aucune routine de profil, d’envoi ponctuel ni de boîte '
 'vocale ne touche WhatsApp — les listes de connexions, l’enregistrement et l’état de l’API continuent '
 'de fonctionner.',
 'Finché la licenza non è valida, la notifica persistente di WCA mostra «API online; rinnova la '
 'licenza per inviare.», e nessuna routine di profilo, invio singolo o casella vocale tocca WhatsApp — '
 'le liste di connessioni, la registrazione e lo stato dell’API continuano a funzionare.',
 'Пока лицензия не действует, постоянное уведомление WCA показывает «API в сети; продлите лицензию, '
 'чтобы отправлять.», и ни одна процедура профиля, одиночной отправки или голосовой почты не трогает '
 'WhatsApp — списки подключений, регистрация и состояние API продолжают работать.')
ITEM3_VELHO = ('Enquanto a API está bloqueada pela licença, a notificação persistente do WCA mostra o '
 'mesmo motivo do cartão, e nenhuma rotina de perfil, recebimento ou caixa postal roda.')

BULA = (
 'O aplicativo continua abrindo, cadastrando o número e mostrando as conexões; o que fica bloqueado é '
 'o que mexe no WhatsApp, e cada ação devolve o motivo.',
 'The app keeps opening, registering the number and showing the connections; what gets blocked is what '
 'touches WhatsApp, and each action returns the reason.',
 'L’application continue de s’ouvrir, d’enregistrer le numéro et d’afficher les connexions ; ce qui '
 'est bloqué, c’est ce qui touche WhatsApp, et chaque action renvoie le motif.',
 'L’applicazione continua ad aprirsi, a registrare il numero e a mostrare le connessioni; quello che '
 'viene bloccato è ciò che tocca WhatsApp, e ogni azione restituisce il motivo.',
 'Приложение по-прежнему открывается, регистрирует номер и показывает подключения; блокируется то, '
 'что трогает WhatsApp, и каждое действие возвращает причину.')

AVISOS = [
 ('API online; renove a licença para enviar.',
  'API online; renew the licence to send.',
  'API en ligne ; renouvelez la licence pour envoyer.',
  'API online; rinnova la licenza per inviare.',
  'API в сети; продлите лицензию, чтобы отправлять.'),
 ('API indisponível; nova tentativa em breve.',
  'API unavailable; trying again soon.',
  'API indisponible ; nouvelle tentative bientôt.',
  'API non disponibile; nuovo tentativo a breve.',
  'API недоступна; скоро новая попытка.'),
 ('API indisponível; verificando novamente.',
  'API unavailable; checking again.',
  'API indisponible ; vérification en cours.',
  'API non disponibile; verifica di nuovo.',
  'API недоступна; проверяю снова.'),
]

RAZOES_LICENCA = (
 'Período de teste expirado. Ative o Premium para continuar.',
 'Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
 'Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
 'Não foi possível verificar a licença local.')
COMBINADAS = tuple('API OFFLINE — ' + r for r in RAZOES_LICENCA)

NOTA = ('A licença vencida deixou de bloquear a API. Com o teste expirado o aplicativo não subia mais '
        'o processo, a caixa de cadastro do telefone sumia e o pedido de Premium — identificado pelo '
        'número principal — ficava sem caminho: era preciso renovar para usar, mas sem poder usar não '
        'havia como renovar. Agora a API sobe, e cadastro, conexões, QR e estado continuam funcionando '
        'com a licença vencida; o que fica barrado é o que mexe no WhatsApp (enviar mensagem, criar '
        'grupo, mexer em contato, responder chamada), e cada tentativa responde com o motivo. Quando é '
        'esse o caso, a notificação persistente passa a dizer “API online; renove a licença para '
        'enviar.”, e o guia explica a divisão.')
NOTA_TR = (
 'An expired licence no longer blocks the API. With the trial over the app stopped starting the '
 'process, the phone registration box disappeared and the Premium request -- identified by the main '
 'number -- had no way in: you had to renew to use, and with nothing working you could not renew. Now '
 'the API comes up and registration, connections, QR and state keep working with the licence expired; '
 'what stays blocked is anything that touches WhatsApp (send a message, create a group, change a '
 'contact, answer a call), and every attempt answers with the reason. When that is the case, the '
 'persistent notification reads "API online; renew the licence to send.", and the guide explains the split.',
 'La licence expirée ne bloque plus l’API. Avec l’essai terminé, l’application ne démarrait plus le '
 'processus, la boîte d’enregistrement du téléphone disparaissait et la demande Premium — identifiée '
 'par le numéro principal — restait sans chemin : il fallait renouveler pour utiliser, mais sans rien '
 'pouvoir utiliser, pas moyen de renouveler. Maintenant l’API démarre et l’enregistrement, les '
 'connexions, le QR et l’état continuent de fonctionner avec la licence expirée ; ce qui reste bloqué, '
 'c’est ce qui touche WhatsApp (envoyer un message, créer un groupe, modifier un contact, répondre à un '
 'appel), et chaque tentative répond avec le motif. Quand c’est le cas, la notification persistante '
 'affiche « API en ligne ; renouvelez la licence pour envoyer. », et le guide explique la répartition.',
 'La licenza scaduta non blocca più l’API. Con la prova terminata l’applicazione non avviava più il '
 'processo, la casella di registrazione del telefono spariva e la richiesta Premium — identificata dal '
 'numero principale — restava senza cammino: bisognava rinnovare per usare, ma senza poter usare non si '
 'poteva rinnovare. Ora l’API parte e registrazione, connessioni, QR e stato continuano a funzionare '
 'con la licenza scaduta; quello che resta bloccato è ciò che tocca WhatsApp (inviare messaggio, '
 'creare gruppo, modificare un contatto, rispondere a una chiamata), e ogni tentativo risponde con il '
 'motivo. Quando è questo il caso, la notifica persistente dice «API online; rinnova la licenza per '
 'inviare.», e la guida spiega la divisione.',
 'Истёкшая лицензия больше не блокирует API. После окончания испытания приложение не поднимало '
 'процесс, поле регистрации телефона исчезало, а запрос Премиум — который опознаётся по основному '
 'номеру — оставался без пути: надо было продлить, чтобы пользоваться, но без пользования продлить '
 'было нельзя. Теперь API поднимается, и регистрация, подключения, QR и состояние работают при '
 'истёкшей лицензии; заблокировано то, что трогает WhatsApp (отправить сообщение, создать группу, '
 'менять контакт, ответить на звонок), и каждая попытка отвечает причиной. Когда дело в этом, '
 'постоянное уведомление пишет «API в сети; продлите лицензию, чтобы отправлять.», и руководство '
 'объясняет раздел.')

# ------------------------------------------------------------ 1. guia
g = GUIA.read_text(encoding='utf-8')
if ITEM1[0] in g:
    passos.append('guia (ja)')
else:
    assert g.count('<li>%s</li>' % ITEM1_VELHO) == 1, 'o item 1 da guia nao bate'
    assert g.count('<li>%s</li>' % ITEM3_VELHO) == 1, 'o item 3 da guia nao bate'
    g = g.replace('<li>%s</li>' % ITEM1_VELHO, '<li>%s</li>' % ITEM1[0], 1)
    g = g.replace('<li>%s</li>' % ITEM3_VELHO, '<li>%s</li>' % ITEM3[0], 1)
    ALVO = '<li>Nos dois casos, a janela de renovação abre direto no plano.</li>'
    if BULA[0] not in g:
        assert g.count(ALVO) == 1, 'a lista "cancelada ou expirada" mudou'
        g = g.replace(ALVO, ALVO + '\n<li>%s</li>' % BULA[0], 1)
    GUIA.write_text(g, encoding='utf-8')
    passos.append('guia: 2 itens trocados na secao 18 e 1 item novo na secao 15')

# ------------------------------------------------------------ 2. catalogos
FORA = list(COMBINADAS) + [ITEM1_VELHO, ITEM3_VELHO]
ENTRADAS = [ITEM1, ITEM3, BULA] + AVISOS + [tuple([NOTA] + list(NOTA_TR))]
for idioma in IDIOMAS:
    pos = IDIOMAS.index(idioma)
    p = BASE / ('assets/idiomas/%s.json' % idioma)
    d = json.loads(p.read_text(encoding='utf-8'))
    for k in FORA:
        d.pop(k, None)
    for grupo in ENTRADAS:
        d[grupo[0]] = grupo[pos]
    p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
totais = {}
for idioma in IDIOMAS:
    totais[idioma] = len(json.loads((BASE / ('assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8')))
assert len(set(totais.values())) == 1, 'os catálogos divergem: %s' % totais
passos.append('catalogos: %d chaves fora, %d dentro (%d em cada idioma)' % (len(FORA), len(ENTRADAS), totais['pt']))

# ------------------------------------------------------------ 3. teste
t = TESTE.read_text(encoding='utf-8')
if 'test_a_licenca_barra_o_uso_e_nao_o_aplicativo' in t:
    passos.append('test_controle_licenca (ja)')
else:
    DE = "        self.assertIn('ApiLocal.pararParaTroca()', monitor)"
    PARA = ("        # 16/12, 20:55: com a licenca vencida o aplicar() derrubava a API, e sem API nao ha\n"
            "        # como cadastrar o numero principal -- que identifica a licencia no servidor.\n"
            "        self.assertNotIn('ApiLocal.pararParaTroca()', monitor,\n"
            "                       'a licenca voltou a derrubar a API: sem cadastro nao existe renovacao')")
    assert t.count(DE) == 1, 'a guarda do aplicar mudou'
    t = t.replace(DE, PARA, 1)

    ini = t.index('    def test_status_da_api_diz_por_que_elanao_sobe(self):')
    fim = t.index('    def test_resultado_premium_exibe_prazo_sem_inventar_estado(self):')
    NOVO_TESTE = '''    def test_a_licenca_barra_o_uso_e_nao_o_aplicativo(self):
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
        iniciar = iniciar[:iniciar.index('\\n        sincronizarPorta(context)')]
        self.assertNotIn('ControleLicenca', iniciar, 'o iniciar() voltou a pedir licenca valida')
        status = api[api.index('fun status(context: Context): String'):]
        status = status[:status.index('\\n    }')]
        self.assertNotIn('ControleLicenca', status, 'o status() voltou a culpar a licenca')
        self.assertIn('ultimoMotivo', status, 'o motivo real da tentativa tem de continuar na tela')
        helper = api[api.index('private fun rotaDePreparo'):]
        helper = helper[:helper.index('\\n    fun requisicao')]
        self.assertIn('method.equals("GET", ignoreCase = true)', helper)
        self.assertIn('path == "/devices" || path.startsWith("/devices/")', helper,
                      'o cadastro do telefone voltou a depender da licenca')
        self.assertIn('val bloqueio = ControleLicenca.motivo(context)', helper)
        self.assertEqual(3, api.count('exigirLicenca(context, '), 'algum requisicao* ficou sem gate')
        self.assertNotIn('check(ControleLicenca.motivo(context) == null)', api,
                         'sobrou gate que bloqueia ate a leitura')
        corpo = lic[lic.index('fun aplicar('):]
        corpo = corpo[:corpo.index('\\n    }')]
        self.assertIn('= motivo(context)', corpo, 'o aplicar() voltou a mexer no processo')
        self.assertNotIn('pararParaTroca', corpo, 'o aplicar() voltou a derrubar a API')
        laco = srv[srv.index('private fun monitorar()'):]
        laco = laco[:laco.index('\\n    }')]
        self.assertNotIn('if (bloqueio != null) {', laco, 'o servico voltou a desistir de monitorar')
        self.assertIn('estado.startsWith("API ONLINE") && bloqueio != null', laco)
        self.assertIn('notificacao(IdiomaWca.t(applicationContext, texto))', laco)
        primeira = '\\n'.join(main[main.index('private fun podeInstalarPrimeira()'):].split('\\n')[:4])
        self.assertNotIn('ControleLicenca', primeira, 'o cadastro voltou a depender da licenca')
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

'''
    t = t[:ini] + NOVO_TESTE + t[fim:]
    TABELA_OLD = """# as frases que a tela inicial mostra quando a licenca nao deixa a API subir (16/12, 20:31)
LINHAS_BLOQUEIO = (
    'API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
    'API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Não foi possível verificar a licença local.',
)
"""
    TABELA_NOVA = """# 16/12, 20:55 -- os motivos que a licenca devolve: barram o USO do WhatsApp, nao o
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
"""
    assert t.count(TABELA_OLD) == 1, 'a tabela do teste nao bate'
    t = t.replace(TABELA_OLD, TABELA_NOVA, 1)
    TESTE.write_text(t, encoding='utf-8')
    compile(t, 'test_controle_licenca.py', 'exec')
    passos.append('test_controle_licenca: guarda nova da divisao licenca/uso')

# ------------------------------------------------------------ 4. conferir_apk.py
c = CONF.read_text(encoding='utf-8')
if 'a licenca barra o uso e nao o aplicativo' in c:
    passos.append('conferir_apk (ja)')
else:
    TABELA_CONF_OLD = """LINHAS_BLOQUEIO = (
    'API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
    'API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Não foi possível verificar a licença local.',
)
GUIA_BLOQUEIO = (
    'Reinstalar o aplicativo não reativa o período de teste',
    'não inicia a API',
)
"""
    TABELA_CONF_NOVA = """RAZOES_LICENCA = (
    'Período de teste expirado. Ative o Premium para continuar.',
    'Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'Não foi possível verificar a licença local.',
)
COMBINADAS = tuple('API OFFLINE — ' + r for r in RAZOES_LICENCA)
AVISOS_DO_SERVICO = (
    'API online; renove a licença para enviar.',
    'API indisponível; nova tentativa em breve.',
    'API indisponível; verificando novamente.',
)
GUIA_BLOQUEIO = (
    'Reinstalar o aplicativo não reativa o período de teste',
    'a API continua subindo normal',
)
"""
    assert c.count(TABELA_CONF_OLD) == 1, 'a tabela do conferir nao bate'
    c = c.replace(TABELA_CONF_OLD, TABELA_CONF_NOVA, 1)
    CHECK_OLD = """    confere('o bloqueio da licenca aparece na tela',
            all(linha in catalogo[i] for i in IDIOMAS for linha in LINHAS_BLOQUEIO)
            and tem(dex, 'ultimoMotivo') and all(frase in ajuda for frase in GUIA_BLOQUEIO))
"""
    CHECK_NOVO = """    # 16/12, 20:55: com o teste vencido o processo nao subia, a caixa de cadastro sumia e o pedido
    # de Premium (identificado pelo numero principal) ficava sem caminho. O bloqueio passou a ser do
    # uso, por rota -- entao as linhas "API OFFLINE — <licenca>" nao podem mais existir no catalogo,
    # e o gate por rota tem de estar dentro do APK.
    confere('a licenca barra o uso e nao o aplicativo',
            all(razao in catalogo[i] for i in IDIOMAS for razao in RAZOES_LICENCA)
            and not any(linha in catalogo['pt'] for linha in COMBINADAS)
            and all(aviso in catalogo[i] for i in IDIOMAS for aviso in AVISOS_DO_SERVICO)
            and tem(dex, 'exigirLicenca') and tem(dex, 'rotaDePreparo') and tem(dex, 'ultimoMotivo')
            and all(frase in ajuda for frase in GUIA_BLOQUEIO))
"""
    assert c.count(CHECK_OLD) == 1, 'a conferencia do bloqueio nao bate'
    c = c.replace(CHECK_OLD, CHECK_NOVO, 1)
    CONF.write_text(c, encoding='utf-8')
    compile(c, 'conferir_apk.py', 'exec')
    passos.append('conferir_apk: conferencia da divisao licenca/uso')

# ------------------------------------------------------------ 5. changelog
cl = CL.read_text(encoding='utf-8')
if NOTA in cl:
    passos.append('changelog (ja)')
else:
    linhas = cl.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    linhas.insert(1, '➪ ' + NOTA)
    CL.write_text('\n'.join(linhas), encoding='utf-8')
    passos.append('changelog: nota da 1.1.124 no topo')

print('%d passos:' % len(passos))
for x in passos:
    print('  -', x)
