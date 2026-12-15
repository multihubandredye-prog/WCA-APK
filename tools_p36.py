# -*- coding: utf-8 -*-
"""1.1.119 -- guia e changelog depois de tirar a trilha da tela."""
import json
import pathlib

IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
GUIA = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
D = json.loads(pathlib.Path('tools_p36_dados.json').read_text(encoding='utf-8'))
passos = []

RENOME = [
    ('AVISOS RECEBIDOS PELO WCA lista os últimos cinco avisos que o celular entregou ao WCA, com o '
     'resultado de cada um. É o que responde o WCA recebeu e não fez nada.', D['k1']),
    ('Na trilha AVISOS RECEBIDOS PELO WCA cada linha traz uma marca pequena quando é o caso: resumo '
     '(era a linha do grupo) ou reposta (o mesmo conteúdo outra vez).', D['k2']),
    ('NÃO CASOU COM NENHUM PERFIL na tela de recebimentos', D['k3']),
    ('Os rótulos da trilha querem dizer: EXECUTOU; NADA EXECUTOU, que casou mas nenhuma tarefa rodou; '
     'NÃO CASOU COM NENHUM PERFIL; JÁ RODOU ANTES, quando o mesmo evento chegou duas vezes; AGUARDANDO '
     'O TEMPO, com o perfil no tempo de espera; WCA INDISPONÍVEL; WCA OCUPADO, com a fila cheia; e ERRO '
     'NO WCA.', D['k4']),
]

g = GUIA.read_text(encoding='utf-8')
for velho, bloco in RENOME:
    if velho in g:
        g = g.replace(velho, bloco['pt'])
        passos.append('guia: %s' % velho[:34])
assert '<summary>%s<span class="seta">' % D['k3']['pt'] in g, 'o titulo do capitulo nao virou summary'
GUIA.write_text(g, encoding='utf-8')

NOTAS = {
    ('A chave "Ignorar o resumo do grupo" agora vem ligada: o resumo que o Android junta do chat '
     '("7 novas mensagens") deixa de acionar o perfil sozinho, e isso vale também para perfil já '
     'guardado, que não tinha a chave. Desligue se você quer que a linha de resumo conte como aviso.'): {
        'en': ('The "Ignore the group summary" switch now comes on: the summary Android gathers for a chat '
               '("7 new messages") stops firing the profile by itself, and that also applies to a profile '
               'already saved without the switch. Switch it off if you want the summary line to count.'),
        'fr': ('La touche « Ignorer le récapitulatif du groupe » arrive maintenant activée : le récapitulatif '
               'qu’Android réunit pour un fil (« 7 nouveaux messages ») cesse de déclencher le profil tout '
               'seul, et cela vaut aussi pour un profil déjà enregistré sans la touche. Désactivez-la si vous '
               'voulez que la ligne de récapitulatif compte.'),
        'it': ('L’interruttore “Ignora il riepilogo del gruppo” ora arriva attivo: il riepilogo che Android '
               'raccoglie da una chat ("7 nuovi messaggi") smette di attivare il profilo da solo, e questo '
               'vale anche per un profilo già salvato senza l’interruttore. Spegnilo se vuoi che la riga di '
               'riepilogo conti.'),
        'ru': ('Переключатель «Игнорировать сводку группы» теперь включён: сводку, которую Android собирает по '
               'чату («7 новых сообщений»), больше не запускает профиль сам, и это действует тоже для уже '
               'сохранённого профиля без переключателя. Выключите, если хотите, чтобы строка сводки считалась.'),
    },
    ('A lista das variáveis do aviso saiu do cartão do gatilho e foi toda para a guia de ajuda, com '
     'uma linha por variável dizendo o que cada uma contém e em que formato: {notif_app}, '
     '{notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, '
     '{notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}.'): {
        'en': ('The list of alert variables left the trigger card and went whole into the help guide, with one '
               'line per variable saying what it holds and in what format: {notif_app}, {notif_pacote}, '
               '{notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, '
               '{notif_hora}, {notif_data} and {notif_data_hora}.'),
        'fr': ('La liste des variables de l’avis est sortie de la fiche du déclencheur et est partie entière '
               'dans le guide d’aide, avec une ligne par variable disant ce qu’elle contient et sous quel '
               'format : {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, '
               '{notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} et '
               '{notif_data_hora}.'),
        'it': ('L’elenco delle variabili dell’avviso è uscito dalla scheda del trigger ed è andato tutto nella '
               'guida, con una riga per variabile che dice cosa contiene e in che formato: {notif_app}, '
               '{notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, '
               '{notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}.'),
        'ru': ('Список переменных уведомления ушёл из карточки триггера целиком в справку: по строке на '
               'переменную, с указанием что в ней и в каком формате — {notif_app}, {notif_pacote}, '
               '{notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, '
               '{notif_hora}, {notif_data} и {notif_data_hora}.'),
    },
    ('O bloco "AVISOS RECEBIDOS PELO WCA" saiu do cartão do gatilho: as cinco linhas repetidas e o selo '
     '"resumo" ocupavam metade da tela sem dizer nada que os filtros já não digam. O registro dos últimos '
     'cinco avisos continua sendo feito no aparelho, então a lista pode voltar a aparecer quando você quiser.'): {
        'en': ('The "ALERTS RECEIVED BY WCA" block left the trigger card: its five repeated lines and the '
               '"summary" tag took half the screen without saying anything the filters do not already say. The '
               'record of the last five alerts is still kept on the device, so the list can come back when you '
               'want it.'),
        'fr': ('Le bloc « AVIS REÇUS PAR LE WCA » est sorti de la fiche du déclencheur : ses cinq lignes '
               'répétées et la marque « récapitulatif » prenaient la moitié de l’écran sans rien dire que les '
               'filtres ne disent déjà. L’enregistrement des cinq derniers avis continue sur l’appareil, donc '
               'la liste peut revenir quand vous le voulez.'),
        'it': ('Il blocco “AVVISI RICEVUTI DAL WCA” è uscito dalla scheda del trigger: le sue cinque righe '
               'ripetute e il marchio "riepilogo" occupavano metà schermo senza dire nulla che i filtri non '
               'dicano già. La registrazione degli ultimi cinque avvisi continua sul telefono, quindi l’elenco '
               'può tornare quando vuoi.'),
        'ru': ('Блок «УВЕДОМЛЕНИЯ ПОЛУЧЕНЫ WCA» убран из карточки триггера: пять повторяющихся строк и метка '
               '«сводка» занимали полэкрана, не говоря ничего, чего не говорят сами фильтры. Запись последних '
               'пяти уведомлений на устройстве осталась, так что список можно вернуть, когда захотите.'),
    },
}

for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    antes = len(dados)
    for velho, bloco in RENOME:
        if velho in dados:
            valor = dados.pop(velho)
            dados[bloco['pt']] = bloco[i]
    for nota, trad in NOTAS.items():
        dados[nota] = nota if i == 'pt' else trad[i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (i, antes, len(dados)))

CL = pathlib.Path('resources/changelog.txt')
texto = CL.read_text(encoding='utf-8')
novas = list(NOTAS)[::-1]
if novas[0] not in texto:
    linhas = texto.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    CL.write_text('\n'.join(linhas[:1] + ['➪ ' + n for n in novas] + linhas[1:]), encoding='utf-8')
    passos.append('changelog: %d notas' % len(novas))
else:
    passos.append('changelog (ja)')

print('%d passos: %s' % (len(passos), ', '.join(passos)))
