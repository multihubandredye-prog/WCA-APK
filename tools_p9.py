# -*- coding: utf-8 -*-
"""Idiomas da trilha do ouvinte + nota do changelog (1.1.114)."""
import json
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main/assets/idiomas')
PARES = [
    ('AVISOS RECEBIDOS PELO WCA', {
        'en': 'NOTICES THE WCA RECEIVED', 'it': 'AVVISI RICEVUTI DAL WCA',
        'fr': 'AVIS REÇUS PAR LE WCA', 'ru': 'УВЕДОМЛЕНИЯ, КОТОРЫЕ ПРИНЯЛ WCA'}),
    ('ATUALIZAR', {
        'en': 'REFRESH', 'it': 'AGGIORNA', 'fr': 'ACTUALISER', 'ru': 'ОБНОВИТЬ'}),
    ('EXECUTOU', {
        'en': 'RAN', 'it': 'ESEGUITO', 'fr': 'EXÉCUTÉ', 'ru': 'ВЫПОЛНЕНО'}),
    ('NADA EXECUTOU', {
        'en': 'NOTHING RAN', 'it': 'NULLA ESEGUITO', 'fr': 'RIEN EXÉCUTÉ', 'ru': 'НИЧЕГО НЕ ВЫПОЛНЕНО'}),
    ('NÃO CASOU COM NENHUM PERFIL', {
        'en': 'NO PROFILE MATCHED', 'it': 'NESSUN PROFILO CORRISPONDE',
        'fr': 'AUCUN PROFIL NE CORRESPOND', 'ru': 'НИ ОДИН ПРОФИЛЬ НЕ ПОДШЁЛ'}),
    ('JÁ RODOU ANTES', {
        'en': 'ALREADY RAN', 'it': 'GIÀ ESEGUITO', 'fr': 'DÉJÀ EXÉCUTÉ', 'ru': 'УЖЕ ВЫПОЛНЯЛОСЬ'}),
    ('ERRO NO WCA', {
        'en': 'WCA ERROR', 'it': 'ERRORE WCA', 'fr': 'ERREUR WCA', 'ru': 'ОШИБКА WCA'}),
    ('WCA INDISPONÍVEL', {
        'en': 'WCA UNAVAILABLE', 'it': 'WCA NON DISPONIBILE', 'fr': 'WCA INDISPONIBLE', 'ru': 'WCA НЕДОСТУПЕН'}),
    ('WCA OCUPADO', {
        'en': 'WCA BUSY', 'it': 'WCA OCCUPATO', 'fr': 'WCA OCCUPÉ', 'ru': 'WCA ЗАНЯТ'}),
    ('Nenhum aviso chegou ao WCA desde que o aplicativo abriu. Receba uma notificação do aplicativo escolhido com o WhatsApp fechado e toque em ATUALIZAR.', {
        'en': 'No notice reached the WCA since the app opened. Receive a notification from the chosen app with WhatsApp closed, then tap REFRESH.',
        'it': 'Nessun avviso è arrivato al WCA da quando l’app è aperta. Ricevi una notifica dell’app scelta con WhatsApp chiuso e tocca AGGIORNA.',
        'fr': 'Aucun avis n’est parvenu au WCA depuis l’ouverture de l’application. Recevez une notification de l’application choisie, WhatsApp fermé, puis touchez ACTUALISER.',
        'ru': 'С тех пор как приложение открылось, ни одно уведомление не дошло до WCA. Получите уведомление выбранного приложения с закрытым WhatsApp и нажмите ОБНОВИТЬ.'}),
    ('O acesso está ligado nos Ajustes, mas o WCA não está conectado ao sistema agora. Desligue e ligue o acesso em Ajustes > Aplicativos > Acesso especial > Aplicativos de notificação, ou reabra o WCA: depois de uma atualização o Android costuma parar de entregar os avisos.', {
        'en': 'Access is on in Settings, but the WCA is not connected to the system right now. Turn the access off and on in Settings > Apps > Special app access > Notification access, or reopen the WCA: after an update Android usually stops delivering notices.',
        'it': 'L’accesso è attivo nelle Impostazioni, ma il WCA ora non è collegato al sistema. Spegni e riaccendi l’accesso in Impostazioni > App > Accesso speciale > App di notifica, oppure riapri il WCA: dopo un aggiornamento Android smette di consegnare gli avvisi.',
        'fr': 'L’accès est activé dans Paramètres, mais le WCA n’est pas connecté au système actuellement. Désactivez puis réactivez l’accès dans Paramètres > Applications > Accès spécial > Applications de notification, ou rouvrez le WCA : après une mise à jour, Android arrête souvent de livrer les avis.',
        'ru': 'Доступ включён в настройках, но WCA сейчас не подключён к системе. Выключите и снова включите доступ: Настройки > Приложения > Особый доступ > Приложения уведомлений, либо заново откройте WCA — после обновления Android обычно перестаёт передавать уведомления.'}),
]
NOTA = ("O gatilho \"Notificação de aplicativo\" agora executa o Flash do perfil: a tarefa de tela "
        "estava fora da agenda de execuções e o perfil abortava antes de mostrar qualquer coisa, "
        "sem avisar. O cartão do gatilho passou a listar os últimos avisos que chegaram ao WCA, com "
        "a resposta do motor — depois de atualizar o APK o Android costuma parar de entregar os "
        "avisos mesmo com o acesso ligado nos Ajustes, e o aplicativo agora pede a reconexão do "
        "ouvinte sozinho.")
TRADUCAO = {
    'en': ("The \"App notification\" trigger now runs the profile's Flash: the on-screen task was "
           "left out of the occurrence schedule, so the profile aborted before showing anything and "
           "without telling you. The trigger card now lists the last notices that reached the WCA, "
           "with the engine's answer — after an APK update Android usually stops delivering notices "
           "even with access enabled in Settings, and the app now asks the listener to reconnect by itself."),
    'it': ("Il trigger \"Notifica dell'app\" ora esegue il Flash del profilo: il task a schermo era "
           "restato fuori dall’agenda delle esecuzioni, quindi il profilo si fermava prima di mostrare "
           "qualsiasi cosa e senza avvisare. La scheda del trigger ora elenca gli ultimi avvisi arrivati "
           "al WCA, con la risposta del motore — dopo un aggiornamento APK Android smette di consegnare "
           "gli avvisi anche con l’accesso attivo nelle Impostazioni, e l’app ora chiede da sola la "
           "riconnessione dell’ascoltatore."),
    'fr': ("Le déclencheur « Notification d'application » exécute enfin le Flash du profil : la tâche "
           "d'écran restait hors de l'agenda des exécutions, donc le profil s'arrêtait sans rien "
           "afficher ni prévenir. La fiche du déclencheur liste désormais les derniers avis parvenus au "
           "WCA avec la réponse du moteur — après une mise à jour de l'APK, Android arrête souvent de "
           "livrer les avis même avec l'accès activé dans Paramètres, et l'application demande seule la "
           "reconnexion de l'écouteur."),
    'ru': ("Триггер «Уведомление приложения» теперь запускает Flash профиля: экранная задача не "
           "попадала в расписание выполнений, поэтому профиль останавливался, ничего не показав и не "
           "предупредив. В карточке триггера теперь видны последние уведомления, дошедшие до WCA, с "
           "ответом движка — после обновления APK Android обычно перестаёт передавать уведомления, даже "
           "если доступ включён в настройках, а приложение само запрашивает переподключение слушателя."),
}

PARES = PARES + [(NOTA, TRADUCAO)]

alvo = RAIZ.parent.parent.parent / 'resources/changelog.txt'
alvo = pathlib.Path('resources/changelog.txt')
bruto = alvo.read_text(encoding='utf-8')
assert bruto.startswith('[15/12/2026]\n'), bruto[:24]
if NOTA not in bruto:
    alvo.write_text('[15/12/2026]\n➪ ' + NOTA + '\n' + bruto[len('[15/12/2026]\n'):], encoding='utf-8')
    print('changelog: nota da trilha no topo')

for lang in ('pt', 'en', 'it', 'fr', 'ru'):
    p = RAIZ / f'{lang}.json'
    bruto = p.read_text(encoding='utf-8')
    d = json.loads(bruto)
    novos = [(pt, pt if lang == 'pt' else trad[lang]) for pt, trad in PARES if pt not in d]
    if not novos:
        print(lang, 'nada a acrescentar')
        continue
    corpo = bruto.rstrip('\n')[:-1].rstrip('\n')
    if not corpo.rstrip().endswith(','):
        corpo += ','
    saida = corpo + ''.join('\n  %s: %s,' % (json.dumps(k, ensure_ascii=False), json.dumps(v, ensure_ascii=False))
                            for k, v in novos)
    saida = saida.rstrip(',') + '\n}\n'
    json.loads(saida)
    p.write_text(saida, encoding='utf-8')
    print(lang, '+%d -> %d' % (len(novos), len(d) + len(novos)))
