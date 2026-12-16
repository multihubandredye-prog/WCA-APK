# -*- coding: utf-8 -*-
"""1.1.125 -- guia, tela de recebimentos, catalogos, guardas e changelog das portas fechadas."""
import json
import pathlib

BASE = pathlib.Path('android-wca/app/src/main')
HTML = BASE / 'assets/receiver-eventos.html'
GUIA = BASE / 'assets/ajuda-wca.html'
CL = pathlib.Path('resources/changelog.txt')
TESTE_L = pathlib.Path('android-wca/tools/test_controle_licenca.py')
TESTE_R = pathlib.Path('android-wca/tools/test_redirecionamento_modo.py')
CONF = pathlib.Path('android-wca/tools/conferir_apk.py')
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
passos = []

DIAG = ('Licença vencida; renove o Premium para o WCA agir.',
        'Licence expired; renew Premium for WCA to act.',
        'Licence expirée ; renouvelez Premium pour que WCA agisse.',
        'Licenza scaduta; rinnova Premium affinché WCA agisca.',
        'Лицензия истекла; продлите Премиум, чтобы WCA действовал.')

ITEM3_VELHO = (
 'Enquanto a licença não está valendo, a notificação persistente do WCA mostra “API online; renove a '
 'licença para enviar.”, e nenhuma rotina de perfil, envio avulso ou caixa postal toca no WhatsApp — '
 'as listas de conexões, o cadastro e o estado da API seguem funcionando.')
ITEM3 = (
 'Enquanto a licença não está valendo, a notificação persistente do WCA mostra “API online; renove a '
 'licença para enviar.”, nenhum perfil dispara — nem o de horário, nem o de notificação — e o aviso '
 'que chega do WhatsApp é recusado antes de entrar: não aparece em RECEBIMENTOS, não vira aviso na '
 'barra e não acende o Flash. O cadastro do número, as conexões, o QR e as telas seguem funcionando.',
 'While the licence is not active, the persistent WCA notification shows “API online; renew the licence '
 'to send.”, no profile fires — not the timed one, not the notification one — and the alert that '
 'arrives from WhatsApp is refused before it gets in: it does not appear in RECEIPTS, does not become '
 'a status bar notice and does not light the Flash. Registering the number, the connections, the QR '
 'and the screens keep working.',
 'Tant que la licence n’est pas valable, la notification persistante de WCA affiche « API en ligne ; '
 'renouvelez la licence pour envoyer. », aucun profil ne se déclenche — ni l’horaire, ni la '
 'notification — et l’avis qui arrive de WhatsApp est refusé avant d’entrer : il ne paraît pas dans '
 'RÉCEPTIONS, ne devient pas une notification de la barre et n’allume pas le Flash. L’enregistrement '
 'du numéro, les connexions, le QR et les écrans continuent de fonctionner.',
 'Finché la licenza non è valida, la notifica persistente di WCA mostra «API online; rinnova la '
 'licenza per inviare.», nessun profilo scatta — né quello a orario né quello a notifica — e l’avviso '
 'che arriva da WhatsApp viene rifiutato prima di entrare: non appare in RICEVIMENTI, non diventa '
 'avviso nella barra e non accende il Flash. La registrazione del numero, le connessioni, il QR e le '
 'schermate continuano a funzionare.',
 'Пока лицензия не действует, постоянное уведомление WCA пишет «API в сети; продлите лицензию, чтобы '
 'отправлять.», ни один профиль не срабатывает — ни по времени, ни по уведомлению, — и уведомление, '
 'приходящее из WhatsApp, отклоняется до входа: не появляется в ПРИЁМАХ, не становится уведомлением в '
 'строке и не зажигает Flash. Регистрация номера, подключения, QR и экраны продолжают работать.')

BULA_VELHO = ('O aplicativo continua abrindo, cadastrando o número e mostrando as conexões; o que fica '
              'bloqueado é o que mexe no WhatsApp, e cada ação devolve o motivo.')
BULA = (
 'O aplicativo continua abrindo, cadastrando o número e mostrando as conexões; o que fica bloqueado é '
 'o que mexe no WhatsApp — o envio falha com o motivo, e o que chega é recusado antes de entrar em '
 'RECEBIMENTOS.',
 'The app keeps opening, registering the number and showing the connections; what gets blocked is what '
 'touches WhatsApp — sending fails with the reason, and what arrives is refused before it enters RECEIPTS.',
 'L’application continue de s’ouvrir, d’enregistrer le numéro et d’afficher les connexions ; ce qui '
 'est bloqué, c’est ce qui touche WhatsApp — l’envoi échoue avec le motif, et ce qui arrive est refusé '
 'avant d’entrer dans RÉCEPTIONS.',
 'L’applicazione continua ad aprirsi, a registrare il numero e a mostrare le connessioni; quello che '
 'viene bloccato è ciò che tocca WhatsApp — l’invio fallisce con il motivo, e ciò che arriva viene '
 'rifiutato prima di entrare in RICEVIMENTI.',
 'Приложение по-прежнему открывается, регистрирует номер и показывает подключения; блокируется то, '
 'что трогает WhatsApp — отправка падает с причиной, а входящее отклоняется до попадания в ПРИЁМЫ.')

NOTA = ('A licença vencida agora fecha as quatro portas do WhatsApp, não só o envio. Antes, desde a '
        '1.1.124, o aplicativo deixava o evento entrar: ele era gravado em RECEBIMENTOS, virava aviso '
        'na barra, acendia o Flash e chegava aos perfis, e o perfil de horário nem passava por ali. '
        'Agora, sem licença válida, o aviso é recusado na entrada (a contagem de recusos da própria '
        'tela mostra o motivo), nenhum perfil dispara — horário, notificação ou retomada — e cada '
        'tentativa de enviar responde com o motivo. O que continua aberto é o caminho de volta: iniciar '
        'a API, cadastrar o número, ver as conexões, o QR, as telas e pedir a renovação.')


NOTA_TR = (
 'The expired licence now closes the four WhatsApp doors, not just sending. Before -- since 1.1.124 -- '
 'the app still let the event in: it was stored in RECEIPTS, became a status bar notice, lit the Flash '
 'and reached the profiles, and the timed profile never went through any of those paths. Now, with no '
 'valid licence, the alert is refused at the entrance (the refusal count on the screen itself shows the '
 'reason), no profile fires -- timed, notification or resumed -- and every attempt to send answers with '
 'the reason. What stays open is the way back: starting the API, registering the number, viewing the '
 'connections, the QR, the screens and asking for renewal.',
 'La licence expirée ferme maintenant les quatre portes de WhatsApp, pas seulement l’envoi. Avant — '
 'depuis la 1.1.124 — l’application laissait encore entrer l’événement : il était gravé dans RÉCEPTIONS, '
 'devenait une notification de la barre, allumait le Flash et parvenait aux profils, et le profil horaire '
 'ne passait même pas par là. Désormais, sans licence valide, l’avis est refusé à l’entrée (le comptage '
 'des refus de l’écran affiche le motif), aucun profil ne se déclenche — horaire, notification ou '
 'reprise — et chaque tentative d’envoi répond avec le motif. Reste ouvert le chemin du retour : démarrer '
 'l’API, enregistrer le numéro, voir les connexions, le QR, les écrans et demander la rénovation.',
 'La licenza scaduta ora chiude le quattro porte di WhatsApp, non solo l’invio. Prima — dalla 1.1.124 — '
 'l’applicazione lasciava ancora entrare l’evento: veniva salvato in RICEVIMENTI, diventava avviso nella '
 'barra, accendeva il Flash e raggiungeva i profili, e il profilo a orario non passava nemmeno di lì. Ora, '
 'senza licenza valida, l’avviso viene rifiutato all’ingresso (il conteggio dei rifiuti della schermata '
 'stessa mostra il motivo), nessun profilo scatta — orario, notifica o ripresa — e ogni tentativo di invio '
 'risponde con il motivo. Resta aperta la strada del ritorno: avviare l’API, registrare il numero, vedere '
 'le connessioni, il QR, le schermate e chiedere il rinnovo.',
 'Истёкшая лицензия теперь закрывает четыре двери WhatsApp, а не только отправку. Раньше — с 1.1.124 — '
 'приложение всё ещё пропускало событие: оно попадало в ПРИЁМЫ, становилось уведомлением в строке, '
 'зажигало Flash и доходило до профилей, а профиль по времени вообще туда не заходил. Теперь без '
 'действительной лицензии уведомление отклоняется на входе (счёт отказов на самом экране показывает '
 'причину), ни один профиль не срабатывает — по времени, по уведомлению или при возобновлении, — и каждая '
 'попытка отправить отвечает причиной. Открытым остаётся путь назад: запустить API, зарегистрировать '
 'номер, смотреть подключения, QR, экраны и запросить продление.',
)

# ---------------------------------------------------------------- 1. tela de recebimentos
h = HTML.read_text(encoding='utf-8')
ANCH = "INDISPONIVEL:'Execução indisponível.',"
if DIAG[0] in h:
    passos.append('receiver-eventos (ja)')
else:
    assert h.count(ANCH) == 1, 'a chave INDISPONIVEL do mapa nao bate'
    HTML.write_text(h.replace(ANCH, ANCH + "LICENCA_VENCIDA:'%s'," % DIAG[0], 1), encoding='utf-8')
    passos.append('receiver-eventos: codigo LICENCA_VENCIDA explicado na tela')

# ---------------------------------------------------------------- 2. guia
g = GUIA.read_text(encoding='utf-8')
if ITEM3[0] in g:
    passos.append('guia (ja)')
else:
    assert g.count('<li>%s</li>' % ITEM3_VELHO) == 1, 'o item 3 da guia nao bate'
    g = g.replace('<li>%s</li>' % ITEM3_VELHO, '<li>%s</li>' % ITEM3[0], 1)
    assert g.count('<li>%s</li>' % BULA_VELHO) == 1, 'a bula da secao 15 nao bate'
    g = g.replace('<li>%s</li>' % BULA_VELHO, '<li>%s</li>' % BULA[0], 1)
    GUIA.write_text(g, encoding='utf-8')
    passos.append('guia: item da secao 18 e bula da secao 15 reescritos (o que entra tambem e recusa)')

# ---------------------------------------------------------------- 3. catalogos
FORA = [ITEM3_VELHO, BULA_VELHO]
ENTRADAS = [ITEM3, BULA, DIAG, tuple([NOTA] + list(NOTA_TR))]
for idioma in IDIOMAS:
    pos = IDIOMAS.index(idioma)
    p = BASE / ('assets/idiomas/%s.json' % idioma)
    d = json.loads(p.read_text(encoding='utf-8'))
    for k in FORA:
        d.pop(k, None)
    for grupo in ENTRADAS:
        d[grupo[0]] = grupo[pos]
    p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
passos.append('catalogos: 2 chaves trocadas e 1 nova (codigo de diagnostico)')

# ---------------------------------------------------------------- 4. guardas
t = TESTE_L.read_text(encoding='utf-8')
if 'as quatro portas do whatsapp' in t:
    passos.append('test_controle_licenca (ja)')
else:
    ANC = "        for frase in ('a API continua subindo normal', 'cadastrando o número e mostrando as conexões'):"
    MAIS = '''        # 16/12, 00:31: "continuo recebendo as informacoes do Receiver ... basicamente ali nas telas
        # ta tudo ativo" -- as quatro portas do whatsapp, nao so' o envio
        rcv = (KT / 'receiver/ServidorReceiver.kt').read_text()
        motor = (KT / 'tarefas/GerenciadorFluxos.kt').read_text()
        self.assertIn('if (com.wca.independente.ControleLicenca.motivo(context) != null) {\\n'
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
        for frase in ('a API continua subindo normal', 'cadastrando o número e mostrando as conexões'):'''
    assert t.count(ANC) == 1, 'a ancora do teste do motor mudou'
    TESTE_L.write_text(t.replace(ANC, MAIS, 1), encoding='utf-8')
    passos.append('test_controle_licenca: as quatro portas')

r = TESTE_R.read_text(encoding='utf-8')
if 'LICENCA_VENCIDA' in r:
    passos.append('test_redirecionamento_modo (ja)')
else:
    DE = ("        self.assertIn(\"EVENTO_MEU:'Mensagem enviada por você; nenhum perfil ligado aceita mensagem própria.'\", html)")
    PARA = (DE + "\n        # 16/12, 00:31: a recusa por licenca vencida tem de aparecer escrita na tela\n"
            "        self.assertIn(\"LICENCA_VENCIDA:'Licença vencida; renove o Premium para o WCA agir.'\", html)")
    assert r.count(DE) == 1, 'a guarda do codigo de diagnostico mudou'
    ALVO = "                self.assertIn('Mensagem enviada por você; nenhum perfil ligado aceita mensagem própria.', d)"
    assert r.count(ALVO) == 1, 'a guarda do catalogo de diagnosticos mudou'
    r = (r.replace(DE, PARA, 1)
          .replace(ALVO, ALVO + "\n                self.assertIn('Licença vencida; renove o Premium para o WCA agir.', d)", 1))
    TESTE_R.write_text(r, encoding='utf-8')
    passos.append('test_redirecionamento_modo: o codigo novo tem traducao nos 5 idiomas')

c = CONF.read_text(encoding='utf-8')
if 'as portas do whatsapp fecham sem licenca' in c:
    passos.append('conferir_apk (ja)')
else:
    NOVA = """    # 16/12, 00:31: com a licenca vencida o evento ainda entrava no historico, virava aviso na
    # barra, acendia o Flash e o perfil de horario rodava. As portas agora sao quatro, e o codigo
    # de recusa tem de estar no APK e na tela.
    confere('as portas do whatsapp fecham sem licenca',
            tem(dex, 'licencaTrava') and tem(dex, 'LICENCA_VENCIDA') and
            all(tem(dex, n) for n in ('ServidorReceiver', 'GerenciadorFluxos')) and
            all('Licença vencida; renove o Premium para o WCA agir.' in catalogo[i] for i in IDIOMAS)
            and 'LICENCA_VENCIDA' in receiver_html and 'a API continua subindo normal' in ajuda)
"""
    ALVO = "    confere('a licenca barra o uso e nao o aplicativo',"
    assert c.count(ALVO) == 1, 'a conferencia da licenca mudou'
    if "'assets/receiver-eventos.html'" not in c:
        # a pagina do receptor ainda nao era lida na conferencia: le-se junto do guia
        lerc = "    ajuda = z.read('assets/ajuda-wca.html').decode('utf-8')"
        assert c.count(lerc) == 1, 'a leitura da guia no conferir mudou'
        c = c.replace(lerc, lerc + "\n    receiver_html = z.read('assets/receiver-eventos.html').decode('utf-8') "
                                   "if 'assets/receiver-eventos.html' in nomes else ''", 1)
    c = c.replace(ALVO, NOVA + ALVO, 1)
    CONF.write_text(c, encoding='utf-8')
    compile(c, 'conferir_apk.py', 'exec')
    passos.append('conferir_apk: conferencia das quatro portas + codigo na tela')

cl = CL.read_text(encoding='utf-8')
if NOTA in cl:
    passos.append('changelog (ja)')
else:
    assert [l for l in cl.split('\n') if l.startswith('➪ ')][0].startswith('➪ A licença vencida deixou de bloquear a API'), \
        'a nota do topo do changelog mudou'
    linhas = cl.split('\n')
    linhas.insert(1, '➪ ' + NOTA)
    CL.write_text('\n'.join(linhas), encoding='utf-8')
    passos.append('changelog: nota das quatro portas no topo')

for idioma in IDIOMAS:
    d = json.loads((BASE / ('assets/idiomas/%s.json' % idioma)).read_text(encoding='utf-8'))
    assert NOTA in d, 'a nota do changelog nao entrou no catalogo %s' % idioma
    for k in FORA:
        assert k not in d, '%s ainda tem a frase superada' % idioma
print('%d passos:' % len(passos))
for x in passos:
    print('  -', x)
