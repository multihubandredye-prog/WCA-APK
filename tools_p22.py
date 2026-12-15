# -*- coding: utf-8 -*-
"""1.1.116 -- as chaves novas nos 5 catalogos (propriedades + marcacao em massa)."""
import json
import pathlib

IDIOMAS = pathlib.Path('android-wca/app/src/main/assets/idiomas')

NOVAS = {
    'Propriedades do perfil': ('Profile properties', 'Propriétés du profil', 'Proprietà del profilo',
                               'Свойства профиля'),
    'Tempo de espera (segundos)': ('Wait time (seconds)', 'Temps d’attente (secondes)',
                                   'Tempo di attesa (secondi)', 'Время ожидания (секунды)'),
    '0 = roda na hora': ('0 = runs right away', '0 = exécuter tout de suite', '0 = esegui subito',
                         '0 = выполняется сразу'),
    ('Depois que o gatilho bate, o WCA espera esse tempo antes de rodar as tarefas. Não vale '
     'para o horário agendado.'): (
        'Once the trigger fires, WCA waits this long before running the tasks. It does not apply '
        'to the scheduled time.',
        'Une fois le déclencheur déclenché, WCA attend ce délai avant d’exécuter les tâches. Sans '
        'effet sur l’horaire planifié.',
        'Dopo che il trigger scatta, il WCA attende questo tempo prima di eseguire le attività. '
        'Non vale per l’orario programmato.',
        'После срабатывания триггера WCA ждёт это время, прежде чем выполнить задачи. Для '
        'назначенного времени не действует.'),
    'Comentários': ('Comments', 'Commentaires', 'Commenti', 'Комментарии'),
    'Só para você: fica guardado no perfil.': (
        'Only for you: it stays saved in the profile.',
        'Pour vous seul : il reste enregistré dans le profil.',
        'Solo per te: resta salvato nel profilo.', 'Только для вас: сохраняется в профиле.'),
    'O tempo aparece na lista de perfis, junto do nome.': (
        'The waiting time shows in the profile list, next to the name.',
        'Le délai apparaît dans la liste des profils, à côté du nom.',
        'Il tempo compare nell’elenco dei profili, accanto al nome.',
        'Время ожидания видно в списке профилей рядом с названием.'),
    'SELECIONADOS': ('SELECTED', 'SÉLECTIONNÉS', 'SELEZIONATI', 'ВЫБРАНО'),
    'ATIVAR': ('ACTIVATE', 'ACTIVER', 'ATTIVA', 'АКТИВИРОВАТЬ'),
    'DESATIVAR': ('DEACTIVATE', 'DÉSACTIVER', 'DISATTIVA', 'ДЕАКТИВИРОВАТЬ'),
    ('Excluir os perfis selecionados? As mensagens do WhatsApp não serão afetadas.'): (
        'Delete the selected profiles? WhatsApp messages will not be affected.',
        'Supprimer les profils sélectionnés ? Les messages WhatsApp ne seront pas affectés.',
        'Eliminare i profili selezionati? I messaggi WhatsApp non verranno toccati.',
        'Удалить выбранные профили? Сообщения WhatsApp не пострадают.'),
    'espera': ('waits', 'attend', 'attende', 'ожидание'),
    'AGUARDANDO O TEMPO': ('WAITING FOR THE TIME', 'EN ATTENTE DU DÉLAI', 'IN ATTESA DEL TEMPO',
                           'ОЖИДАНИЕ ВРЕМЕНИ'),
    'Aguardando o tempo de espera do perfil.': (
        'Waiting for the profile’s wait time.',
        'En attente du temps d’attente du profil.',
        'In attesa del tempo di attesa del profilo.', 'Ожидание времени ожидания профиля.'),
    ('Os perfis agora se marcam com toque longo: aperto e seguro em um, vou tocando nos outros e '
     'a barra liga, desliga ou exclui todos de uma vez — a exclusão passa pela caixa de '
     'confirmação e o salvar é um só. Entrou também o botão PROPRIEDADES DO PERFIL no cartão do '
     'perfil, com o tempo de espera: casou o gatilho, o WCA espera os segundos que você marcou e '
     'só então roda as tarefas. A espera não segura a fila do motor, então um perfil esperando não '
     'atrasa as outras conversas, e ela não vale para o horário agendado. O tempo aparece na lista '
     'ao lado do nome ("espera 30 s") e, num perfil de notificação, a trilha do cartão mostra '
     '"AGUARDANDO O TEMPO" enquanto o perfil espera.'): (
        'Profiles can now be marked with a long press: hold one, tap the others, and the bar turns '
        'them on, off or deletes them all at once — deletion goes through the confirmation box and '
        'the save happens in one pass. The profile card also got a PROFILE PROPERTIES button with '
        'the wait time: when the trigger matches, WCA waits the seconds you set and only then runs '
        'the tasks. The wait does not hold the engine’s queue, so one profile waiting never delays '
        'other conversations, and it does not apply to the scheduled time. The time shows in the '
        'list next to the name (“waits 30 s”), and in a notification profile the card trail shows '
        '“WAITING FOR THE TIME” while the profile waits.',
        'Les profils se sélectionnent maintenant par appui long : maintenez-en un, touchez les '
        'autres, et la barre les active, désactive ou les supprime tous d’un coup — la suppression '
        'passe par la boîte de confirmation et l’enregistrement se fait en une fois. La fiche du '
        'profil a aussi reçu PROFIL PROPRIÉTÉS avec le temps d’attente : quand le déclencheur '
        'correspond, WCA attend les secondes choisies puis exécute les tâches. L’attente ne retient '
        'pas la file du moteur, donc un profil qui attend ne retarde pas les autres conversations, '
        'et elle ne s’applique pas à l’horaire planifié. Le délai s’affiche dans la liste à côté du '
        'nom (« attend 30 s ») et, dans un profil de notification, le fil de la fiche montre « EN '
        'ATTENTE DU DÉLAI » pendant l’attente.',
        'I profili ora si selezionano con un tocco lungo: tieni premuto uno, tocca gli altri e la '
        'barra li attiva, disattiva o elimina tutti insieme — l’eliminazione passa dalla casella di '
        'conferma e il salvataggio è unico. Nella scheda del profilo è arrivato anche PROPRIETÀ DEL '
        'PROFILO con il tempo di attesa: quando il trigger corrisponde, il WCA aspetta i secondi '
        'impostati e solo allora esegue le attività. L’attesa non trattiene la coda del motore, '
        'quindi un profilo in attesa non rallenta le altre conversazioni, e non vale per l’orario '
        'programmato. Il tempo compare nell’elenco accanto al nome (“attende 30 s”) e, in un '
        'profilo di notifica, il filo della scheda mostra “IN ATTESA DEL TEMPO” mentre il profilo '
        'aspetta.',
        'Профили теперь помечаются долгим нажатием: зажмите один, касайтесь других — и панель '
        'включает, выключает или удаляет все сразу; удаление проходит через окно подтверждения, а '
        'запись выполняется одна. В карточке профиля появилась кнопка СВОЙСТВА ПРОФИЛЯ с временем '
        'ожидания: когда триггер подошёл, WCA ждёт указанные секунды и только потом выполняет '
        'задачи. Ожидание не держит очередь движка, поэтому ждущий профиль не задерживает другие '
        'переписки, и оно не действует для назначенного времени. Время видно в списке рядом с '
        'названием («ожидание 30 s»), а в профиле уведомления трасса карточки показывает '
        '«ОЖИДАНИЕ ВРЕМЕНИ», пока профиль ждёт.'),
}

for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
    caminho = IDIOMAS / ('%s.json' % idioma)
    dados = json.loads(caminho.read_text(encoding='utf-8'))
    antes = len(dados)
    for chave, valores in NOVAS.items():
        if chave in dados:
            continue
        dados[chave] = chave if idioma == 'pt' else valores[('en', 'fr', 'it', 'ru').index(idioma)]
    caminho.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (idioma, antes, len(dados)))
