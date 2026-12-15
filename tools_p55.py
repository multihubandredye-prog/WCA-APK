# -*- coding: utf-8 -*-
"""1.1.123 -- o cartao diz por que a API nao sobe (16/12, 20:31).

A nota do changelog nos cinco idiomas ficou de fora daqui e foi registrada depois no tools_p56.py.

Print da tela inicial (Aplicativo 1.1.122, "ASSINATURA EXPIRADA · Teste / Venceu em 11/12/2026"):
"fiz umas vezes instalacao do aplicativo e quando fui tentar instalar tudo de novo nao ta meio que
iniciando api por algum motivo". Nao era "algum motivo" nao: a licenca vencida barra o
`ApiLocal.iniciar()` na primeira linha, e o aplicativo nem tenta subir o binario. O problema e' que
a tela escondia isso -- o relogio da pagina chama `ApiLocal.status()`, que nao sabia de bloqueio
nenhum e escrevia "API OFFLINE -- ainda nao iniciada pelo aplicativo" por cima do motivo.
"""
import json
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main')
API = RAIZ / 'java/com/wca/independente/ApiLocal.kt'
SRV = RAIZ / 'java/com/wca/independente/ServicoApi.kt'
GUIA = RAIZ / 'assets/ajuda-wca.html'
CL = pathlib.Path('resources/changelog.txt')
TESTE = pathlib.Path('android-wca/tools/test_controle_licenca.py')
CONF = pathlib.Path('android-wca/tools/conferir_apk.py')
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
passos = []

# as quatro frases que a tela passa a mostrar quando a licenca nao deixa a API subir
LINHAS_BLOQUEIO = [
    ('API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
     'OFFLINE API — Trial period expired. Activate Premium to continue.',
     'API HORS LIGNE — La période d’essai a expiré. Activez Premium pour continuer.',
     'API OFFLINE: Il periodo di prova è scaduto. Attiva Premium per continuare.',
     'OFFLINE API — Испытательный период истёк. Активируйте Премиум, чтобы продолжить.'),
    ('API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
     'OFFLINE API — Premium subscription expired. Renew to use WCA again.',
     'API HORS LIGNE — L’abonnement Premium a expiré. Renouvelez pour utiliser à nouveau WCA.',
     'API OFFLINE: Abbonamento Premium scaduto. Rinnova per utilizzare nuovamente WCA.',
     'OFFLINE API — Премиум-подписка истекла. Продлите подписку, чтобы снова использовать WCA.'),
    ('API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
     'OFFLINE API — Premium subscription cancelled. Renew to use WCA again.',
     'API HORS LIGNE — Abonnement Premium annulé. Renouvelez pour utiliser à nouveau WCA.',
     'API OFFLINE: Abbonamento Premium annullato. Rinnova per utilizzare nuovamente WCA.',
     'OFFLINE API — Премиум-подписка отменена. Продлите подписку, чтобы снова использовать WCA.'),
    ('API OFFLINE — Não foi possível verificar a licença local.',
     'OFFLINE API — Unable to verify local license.',
     'API HORS LIGNE — Impossible de vérifier la licence locale.',
     'API OFFLINE: Impossibile verificare la licenza locale.',
     'OFFLINE API — Невозможно проверить локальную лицензию.'),
]

# os tres itens novos da lista "A API nao fica ONLINE" -- texto puro, sem <b>: cada
# fragmento visivel do guia e' chave de catalogo (test_guia_ajuda.test_todo_texto_visivel_tem_traducao)
GUIA_ITENS = [
    ('As três primeiras linhas acima são o caminho normal. Se a licença estiver vencida ou '
     'cancelada, porém, o WCA não inicia a API: o cartão da tela inicial escreve o motivo no lugar '
     'do estado, do tipo “API OFFLINE — Período de teste expirado”, e a faixa acima diz ASSINATURA '
     'EXPIRADA. Renove o Premium e o botão volta a funcionar sozinho.',
     'The first three lines above are the normal path. If the licence has expired or been cancelled, '
     'though, WCA does not start the API: the home card writes the reason in place of the state, like '
     '“OFFLINE API — Trial period expired”, and the banner above reads EXPIRED SUBSCRIPTION. Renew '
     'Premium and the button works again on its own.',
     'Les trois premières lignes ci-dessus sont le chemin normal. Mais si la licence a expiré ou a été '
     'annulée, WCA ne démarre pas l’API : la carte de l’accueil écrit le motif à la place de l’état, du '
     'type « API HORS LIGNE — La période d’essai a expiré », et le bandeau du haut indique ABONNEMENT '
     'EXPIRÉ. Renouvelez Premium et le bouton refonctionne seul.',
     'Le prime tre righe qui sopra sono il percorso normale. Se però la licenza è scaduta o annullata, '
     'WCA non avvia l’API: il riquadro della schermata iniziale scrive il motivo al posto dello stato, '
     'tipo “API OFFLINE: Il periodo di prova è scaduto”, e la fascia in alto dice ABBONAMENTO SCADUTO. '
     'Rinnova Premium e il pulsante torna a funzionare da solo.',
     'Первые три строки выше — обычный путь. Но если лицензия истекла или отменена, WCA не запускает '
     'API: карточка на главном экране пишет причину вместо состояния, например «OFFLINE API — '
     'Испытательный период истёк», а плашка сверху говорит ИСТЕЧЕННАЯ ПОДПИСКА. Продлите Премиум, и '
     'кнопка снова заработает сама.'),
    ('Reinstalar o aplicativo não reativa o período de teste: o prazo vem do servidor, atrelado ao '
     'número principal, e não ao arquivo instalado. Desinstalar e instalar de novo só muda o caminho '
     'pelo qual o mesmo prazo chega.',
     'Reinstalling the app does not restart the trial period: the deadline comes from the server, tied '
     'to the main number, not to the installed file. Uninstalling and installing again only changes the '
     'route by which the same deadline arrives.',
     'Réinstaller l’application ne relance pas la période d’essai : le délai vient du serveur, lié au '
     'numéro principal, et non au fichier installé. Désinstaller puis réinstaller ne change que le '
     'chemin par lequel le même délai arrive.',
     'Reinstallare l’applicazione non riavvia il periodo di prova: la scadenza arriva dal server, '
     'legata al numero principale, non al file installato. Disinstallare e reinstallare cambia solo il '
     'cammino con cui arriva la stessa scadenza.',
     'Переустановка приложения не перезапускает испытательный период: срок приходит с сервера и привязан '
     'к основному номеру, а не к установленному файлу. Удалить и установить заново — значит лишь сменить '
     'путь, по которому приходит тот же срок.'),
    ('Enquanto a API está bloqueada pela licença, a notificação persistente do WCA mostra o mesmo '
     'motivo do cartão, e nenhuma rotina de perfil, recebimento ou caixa postal roda.',
     'While the licence keeps the API blocked, the persistent WCA notification shows the same reason as '
     'the card, and no profile, receipt or mailbox routine runs.',
     'Tant que la licence bloque l’API, la notification persistante de WCA affiche le même motif que la '
     'carte, et aucune routine de profil, de réception ni de boîte vocale ne tourne.',
     'Finché la licenza blocca l’API, la notifica persistente di WCA mostra lo stesso motivo del '
     'riquadro e nessuna routine di profilo, ricevimenti o casella vocale gira.',
     'Пока лицензия блокирует API, постоянное уведомление WCA показывает ту же причину, что и карточка, '
     'и ни одна процедура профиля, приёмов или голосовой почты не работает.'),
]

# ---------------------------------------------------------------- 1. ApiLocal.status()
a = API.read_text(encoding='utf-8')
ANTIGO = '''    fun status(context: Context): String = synchronized(lock) {
        val p = process ?: return@synchronized (
            if (startupCode != null || startupCause != null) falhaInicial(context)
            else (lastStartupFailure?.let { IdiomaWca.t(context, it) } ?: "API OFFLINE — ainda não iniciada pelo aplicativo.")
        )
        if (!p.isAlive) { process = null; return@synchronized "API OFFLINE — processo encerrado." }
'''
NOVO = '''    fun status(context: Context): String = synchronized(lock) {
        val p = process
        if (p != null && !p.isAlive) { process = null; return@synchronized "API OFFLINE — processo encerrado." }
        if (p == null) {
            // 16/12, 20:31, print da tela inicial: "fiz umas vezes instalacao do aplicativo e
            // quando fui tentar instalar tudo de novo nao ta iniciando a api por algum motivo".
            // Era a licenca vencida (11/12/2026) barrando o inicio(), mas isso a tela nao dizia:
            // o relogio da pagina chama status(), que nao sabia de bloqueio e escrevia "ainda nao
            // iniciada pelo aplicativo" por cima do motivo. Um bloqueio que a pessoa tem de
            // resolver tem de continuar escrito enquanto existir -- e' o mesmo texto que o
            // ServicoApi poe na notificacao persistente.
            val bloqueio = runCatching { ControleLicenca.motivo(context) }.getOrNull()
            if (bloqueio != null) return@synchronized IdiomaWca.t(context, "API OFFLINE — $bloqueio")
            // O motivo da ultima tentativa tambem fica na tela: porta em uso, arquivo que nao foi
            // preparado, binario que este Android nao deixa rodar. So' a morte do processo
            // sobrevivia ao toque.
            val ultima = ultimoMotivo ?: lastStartupFailure
            return@synchronized when {
                startupCode != null || startupCause != null -> falhaInicial(context)
                ultima != null -> IdiomaWca.t(context, ultima)
                else -> "API OFFLINE — ainda não iniciada pelo aplicativo."
            }
        }
'''
if 'val bloqueio = runCatching { ControleLicenca.motivo(context) }' in a:
    passos.append('ApiLocal.status (ja)')
else:
    assert a.count(ANTIGO) == 1, 'ancora 1 nao bate (%d)' % a.count(ANTIGO)
    a = a.replace(ANTIGO, NOVO, 1)
    passos.append('ApiLocal.status: pergunta a licenca e segura o motivo da ultima tentativa')

# ---------------------------------------------------------------- 2. ApiLocal.iniciar()
INI = '''    fun iniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val bloqueio = ControleLicenca.motivo(context)
        if (bloqueio != null) return@synchronized "API OFFLINE — $bloqueio"
'''
NOVA = '''    /**
     * O motivo (em portugues, como o resto do estado guardado) da ultima tentativa que nao
     * conseguiu subir a API. Limpa quando a API fica online.
     */
    private var ultimoMotivo: String? = null

    fun iniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val saida = tentarIniciar(context, report)
        // status() usa essa frase para nao deixar a tela trocar o motivo real por "ainda nao
        // iniciada pelo aplicativo" um segundo depois do toque (16/12, 20:31).
        ultimoMotivo = if (saida.startsWith("API ONLINE")) null else saida
        saida
    }
    private fun tentarIniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val bloqueio = ControleLicenca.motivo(context)
        // A linha inteira e' chave de catalogo nos cinco idiomas: traduzir so' o motivo deixaria
        // "API OFFLINE —" solto em portugues numa tela em ingles.
        if (bloqueio != null) return@synchronized IdiomaWca.t(context, "API OFFLINE — $bloqueio")
'''
if 'private fun tentarIniciar' in a:
    passos.append('ApiLocal.iniciar (ja)')
else:
    assert a.count(INI) == 1, 'ancora 2 nao bate (%d)' % a.count(INI)
    a = a.replace(INI, NOVA, 1)
    passos.append('ApiLocal.iniciar: registra o motivo e traduz a linha do bloqueio')
API.write_text(a, encoding='utf-8')

# ---------------------------------------------------------------- 3. ServicoApi
s = SRV.read_text(encoding='utf-8')
DE = 'notify(3001, notificacao(bloqueio))'
PARA = 'notify(3001, notificacao(IdiomaWca.t(applicationContext, bloqueio)))'
if PARA in s:
    passos.append('ServicoApi (ja)')
else:
    assert s.count(DE) == 1, 'ancora 3 nao bate (%d)' % s.count(DE)
    SRV.write_text(s.replace(DE, PARA, 1), encoding='utf-8')
    passos.append('ServicoApi: a notificacao do bloqueio sai no idioma da pessoa')

# ---------------------------------------------------------------- 4. guia
ANCORA = '<li>Verifique se o Android não está otimizando a bateria do WCA.</li>'
g = GUIA.read_text(encoding='utf-8')
if GUIA_ITENS[0][0] in g:
    passos.append('guia (ja)')
else:
    assert g.count(ANCORA) == 1, 'a lista da guia nao bate (%d)' % g.count(ANCORA)
    g = g.replace(ANCORA, ANCORA + '\n' + '\n'.join('<li>%s</li>' % t[0] for t in GUIA_ITENS), 1)
    GUIA.write_text(g, encoding='utf-8')
    passos.append('guia: 3 itens novos em "A API não fica ONLINE"')

# ---------------------------------------------------------------- 5. catalogos
novas = 0
for grupo in LINHAS_BLOQUEIO + [tuple(x) for x in GUIA_ITENS]:
    chave = grupo[0]
    for i, texto in zip(IDIOMAS, grupo):
        p = (RAIZ / ('assets/idiomas/%s.json' % i))
        d = json.loads(p.read_text(encoding='utf-8'))
        if chave not in d:
            d[chave] = texto
            p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
            novas += 1
for i in IDIOMAS:
    d = json.loads(((RAIZ / ('assets/idiomas/%s.json' % i))).read_text(encoding='utf-8'))
    assert len(d) >= 4487, '%s tem %d chaves' % (i, len(d))  # o p56 acrescenta a nota do changelog
passos.append('catalogos: %d entradas novas (7 chaves x 5 idiomas), 4487 cada' % novas)

# ---------------------------------------------------------------- 6. teste
t = TESTE.read_text(encoding='utf-8')
GUARDA = '''    def test_status_da_api_diz_por_que_elanao_sobe(self):
        # 16/12, 20:31, print (Aplicativo 1.1.122, "Venceu em 11/12/2026"): "fiz umas vezes
        # instalacao do aplicativo e quando fui tentar instalar tudo de novo nao ta iniciando a
        # api por algum motivo". A licenca vencida barra o inicio(), mas so' o retorno dizia isso:
        # o relogio da pagina chama status(), que escrevia "ainda nao iniciada pelo aplicativo"
        # por cima do motivo. A tela agora repete o bloqueio enquanto ele existir.
        api = (KT / 'ApiLocal.kt').read_text()
        srv = (KT / 'ServicoApi.kt').read_text()
        guia = (ROOT / 'assets/ajuda-wca.html').read_text(encoding='utf-8')
        corpo = api[api.index('fun status(context: Context): String'):]
        corpo = corpo[:corpo.index('\\n    }')]
        self.assertIn('ControleLicenca.motivo(context)', corpo, 'o status() voltou a ignorar a licença')
        self.assertIn('ultimoMotivo', corpo, 'o motivo da ultima tentativa sumiu do status()')
        self.assertIn('ainda não iniciada pelo aplicativo', corpo)
        self.assertIn('"API OFFLINE — processo encerrado."', corpo, 'a morte do processo tinha de continuar')
        bloco = api[api.index('private fun tentarIniciar'):]
        bloco = bloco[:bloco.index('\\n        val existing')]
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

'''
if 'test_status_da_api_diz_por_que_elanao_sobe' in t:
    passos.append('test_controle_licenca (ja)')
else:
    tabela = '''KT = ROOT / 'java/com/wca/independente'

# as frases que a tela inicial mostra quando a licenca nao deixa a API subir (16/12, 20:31)
LINHAS_BLOQUEIO = (
    'API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
    'API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Não foi possível verificar a licença local.',
)
'''
    assert "KT = ROOT / 'java/com/wca/independente'\n" in t, 'o cabecalho do teste mudou'
    t = t.replace("KT = ROOT / 'java/com/wca/independente'\n", tabela, 1)
    if 'import json' not in t:
        t = t.replace('import pathlib', 'import json\nimport pathlib', 1)
    alvo = '    def test_resultado_premium_exibe_prazo_sem_inventar_estado(self):'
    assert t.count(alvo) == 1, 'a ancora do teste mudou'
    TESTE.write_text(t.replace(alvo, GUARDA + alvo, 1), encoding='utf-8')
    passos.append('test_controle_licenca: guarda do motivo na tela')

# ---------------------------------------------------------------- 7. conferir_apk.py
c = CONF.read_text(encoding='utf-8')
if 'o bloqueio da licenca aparece na tela' in c:
    passos.append('conferir_apk (ja)')
else:
    tabela = '''# 16/12, 20:31: com o teste vencido o botao INICIAR API estava barrado, mas a tela dizia
# "ainda nao iniciada pelo aplicativo". As quatro linhas abaixo sao o motivo em cada caso.
LINHAS_BLOQUEIO = (
    'API OFFLINE — Período de teste expirado. Ative o Premium para continuar.',
    'API OFFLINE — Assinatura Premium expirada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Assinatura Premium cancelada. Renove para voltar a utilizar o WCA.',
    'API OFFLINE — Não foi possível verificar a licença local.',
)
GUIA_BLOQUEIO = (
    'Reinstalar o aplicativo não reativa o período de teste',
    'não inicia a API',
)
'''
    assert '\nIDIOMAS = (' in c, 'o conferir nao tem a tupla IDIOMAS'
    c = c.replace('\nIDIOMAS = (', '\n' + tabela.rstrip('\n') + '\nIDIOMAS = (', 1)
    conf = """    confere('o bloqueio da licenca aparece na tela',
            all(linha in catalogo[i] for i in IDIOMAS for linha in LINHAS_BLOQUEIO)
            and tem(dex, 'ultimoMotivo') and all(frase in ajuda for frase in GUIA_BLOQUEIO))
"""
    alvo = "    confere('o flash de segundos em branco salva'"
    assert c.count(alvo) == 1, 'a ancora do conferir mudou'
    c = c.replace(alvo, conf + alvo, 1)
    CONF.write_text(c, encoding='utf-8')
    compile(c, 'conferir_apk.py', 'exec')
    passos.append('conferir_apk: linhas de bloqueio nos 5 idiomas + ultimoMotivo no dex + guia')

# ---------------------------------------------------------------- 8. changelog
NOTA = ('O cartão da tela inicial agora escreve por que a API não sobe. Com o teste vencido ou o '
        'Premium cancelado o botão INICIAR API estava bloqueado, mas a linha dizia "API OFFLINE — '
        'ainda não iniciada pelo aplicativo": o motivo aparecia por um instante e o relógio da página '
        'passava por cima. Enquanto a licença não permitir, fica na tela "API OFFLINE — Período de '
        'teste expirado. Ative o Premium para continuar." (ou a variante de Premium expirado, '
        'cancelado ou licença não verificada), no idioma do aplicativo, e a notificação persistente '
        'mostra o mesmo texto. Reinstalar o WCA não reativa o período de teste: o prazo vem do '
        'servidor, atrelado ao número principal, e não do arquivo instalado.')
cl = CL.read_text(encoding='utf-8')
if NOTA in cl:
    passos.append('changelog (ja)')
else:
    linhas = cl.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    linhas.insert(1, '➪ ' + NOTA)
    CL.write_text('\n'.join(linhas), encoding='utf-8')
    passos.append('changelog: ➪ nota do motivo na tela')

print('%d passos:' % len(passos))
for x in passos:
    print('  -', x)
