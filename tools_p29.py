# -*- coding: utf-8 -*-
"""1.1.117 -- changelog da release + os 5 catalogos.

test_changelog_app.test_todo_item_do_changelog_tem_traducao exige cada linha "➪ " como chave
nos cinco arquivos, e test_a_ultima_nota_e_a_primeira_do_catalogo_pt exige a mais nova la.
"""
import json
import pathlib

NOTAS = [
    ('As propriedades do perfil saíram de dentro do EDITAR PERFIL e foram para a lista dos perfis: '
     'cada linha tem o ícone de relógio, que abre o cartão com o tempo de espera e os comentários '
     'daquele perfil — não do aplicativo. O tempo aparece ao lado do nome ("espera 45 s", '
     '"espera 1.5 min", "espera 2 h") e fechar o cartão já grava o que foi marcado, sem botão de salvar.'),
    ('O toque longo na lista de perfis foi consertado no aparelho: a linha não deixa mais selecionar '
     'texto nem chama o menu do Android, o cronômetro corta antes do gesto do sistema, e arrastar a '
     'lista para rolar a tela não marca nada. Sumiu o botão SAIR da marcação — o botão voltar do '
     'Android desfaz a seleção primeiro e só fecha a janela depois — e a barra ficou com ATIVAR, '
     'DESATIVAR e EXCLUIR, que aplicam no lote inteiro com um confirmar só e um salvar só.'),
    ('O gatilho de notificação ganhou a chave "Ignorar o resumo do grupo": o Android junta os avisos '
     'de um mesmo chat numa linha separada ("7 novas mensagens"), essa linha muda de texto a cada '
     'mensagem, então passava em "Só notificações novas" e acionava o perfil uma segunda vez por '
     'conversa. Ligada, só as mensagens acionam; vem desligada, para quem já tinha perfil continuar '
     'exatamente como estava. A trilha AVISOS RECEBIDOS PELO WCA passou a marcar cada linha com '
     '"resumo" ou "reposta", e {notif_grupo} entrou nas variáveis.'),
    ('A guia de ajuda explicou os rótulos da trilha — EXECUTOU, NADA EXECUTOU, NÃO CASOU COM NENHUM '
     'PERFIL, JÁ RODOU ANTES, AGUARDANDO O TEMPO, WCA INDISPONÍVEL, WCA OCUPADO e ERRO NO WCA —, por '
     'que aparecem "EXECUTOU" e "NÃO CASOU COM NENHUM PERFIL" para o mesmo chat na mesma hora, e o que '
     'faz de fato a chave "Só notificações novas".'),
]

TRADUCAO = {
    NOTAS[0]: {
        'en': ('Profile properties moved out of EDIT PROFILE and into the profiles list: every row has a clock '
               'icon that opens the card with that profile’s wait time and comments — not the app’s. The time '
               'shows next to the name ("waits 45 s", "waits 1.5 min", "waits 2 h") and closing the card saves '
               'what was set, with no save button.'),
        'fr': ('Les propriétés du profil sont sorties d’EDITER PROFIL pour aller dans la liste des profils : '
               'chaque ligne a une icône horloge qui ouvre la fiche avec le temps d’attente et les commentaires '
               'de ce profil — pas de l’application. Le délai s’affiche à côté du nom (« attend 45 s », '
               '« attend 1.5 min », « attend 2 h ») et fermer la fiche enregistre ce qui a été réglé, sans bouton '
               'd’enregistrement.'),
        'it': ('Le proprietà del profilo sono uscite da MODIFICA PROFILO e sono andate nell’elenco dei profili: '
               'ogni riga ha l’icona dell’orologio, che apre la scheda con il tempo di attesa e i commenti di quel '
               'profilo — non dell’app. Il tempo compare accanto al nome ("attende 45 s", "attende 1.5 min", '
               '"attende 2 h") e chiudere la scheda salva ciò che è stato impostato, senza pulsante di salvataggio.'),
        'ru': ('Свойства профиля переехали из ИЗМЕНИТЬ ПРОФИЛЬ в список профилей: в каждой строке иконка часов, '
               'она открывает карточку с временем ожидания и комментариями этого профиля — а не приложения. '
               'Время видно рядом с названием («ожидание 45 s», «ожидание 1.5 min», «ожидание 2 h»), и закрытие '
               'карточки сразу сохраняет выставленное, без кнопки сохранения.'),
    },
    NOTAS[1]: {
        'en': ('Press-and-hold on the profiles list was fixed on the device: the row no longer lets you select '
               'text or call up Android’s menu, the timer cuts in before the system gesture, and dragging the list '
               'to scroll marks nothing. The EXIT button is gone from the marking — Android’s back button undoes the '
               'selection first and only then closes the window — and the bar kept ACTIVATE, DEACTIVATE and DELETE, '
               'which apply to the whole batch with a single confirmation and a single save.'),
        'fr': ('L’appui long sur la liste des profils a été corrigé sur l’appareil : la ligne ne laisse plus '
               'sélectionner du texte ni appeler le menu d’Android, le chronomètre coupe avant le geste du système, '
               'et faire glisser la liste pour dérouler l’écran ne marque rien. Le bouton SORTIR a disparu du '
               'marquage — le bouton retour d’Android défait d’abord la sélection puis ferme la fenêtre — et la '
               'barre garde ACTIVER, DÉSACTIVER et SUPPRIMER, qui s’appliquent au lot entier avec une seule '
               'confirmation et un seul enregistrement.'),
        'it': ('La pressione lunga nell’elenco dei profili è stata sistemata sul telefono: la riga non permette '
               'più di selezionare testo né chiamare il menu di Android, il cronometro scatta prima del gesto di '
               'sistema, e trascinare l’elenco per scorrere lo schermo non seleziona nulla. È sparito il pulsante '
               'ESCI dalla marcatura — il indietro di Android prima annulla la selezione e solo poi chiude la '
               'finestra — e la barra resta con ATTIVA, DISATTIVA ed ELIMINA, che agiscono sul gruppo intero con '
               'una sola conferma e un solo salvataggio.'),
        'ru': ('Долгое нажатие в списке профилей исправлено на устройстве: строка больше не даёт выделять текст и '
               'не вызывает меню Android, таймер срабатывает раньше системного жеста, а перетаскивание списка для '
               'прокрутки ничего не отмечает. Кнопка ВЫЙТИ убрана из отметки — кнопка «назад» Android сначала '
               'снимает выделение и только потом закрывает окно, — а на панели остались АКТИВИРОВАТЬ, '
               'ДЕАКТИВИРОВАТЬ и УДАЛИТЬ, которые действуют на всю партию с одним подтверждением и одной записью.'),
    },
    NOTAS[2]: {
        'en': ('The notification trigger got an "Ignore the group summary" switch: Android gathers a chat’s alerts '
               'into a separate line ("7 new messages"), that line changes text with every message, so it passed '
               '"New notifications only" and fired the profile a second time per conversation. When on, only the '
               'messages trigger; it ships off, so anyone who already had a profile keeps behaving exactly as '
               'before. The ALERTS RECEIVED BY WCA trail now tags each line as "summary" or "repost", and '
               '{notif_grupo} joined the variables.'),
        'fr': ('Le déclencheur de notification a reçu la touche « Ignorer le récapitulatif du groupe » : Android '
               'réunit les avis d’un même chat sur une ligne séparée (« 7 nouveaux messages »), cette ligne change '
               'de texte à chaque message, alors elle passait dans « Nouvelles notifications seulement » et '
               'déclenchait le profil une seconde fois par conversation. Activée, seules les messages déclenchent ; '
               'elle arrive désactivée, pour que celui qui avait déjà un profil continue exactement comme avant. '
               'Le fil AVIS REÇUS PAR LE WCA marque maintenant chaque ligne par « récapitulatif » ou « repris », '
               'et {notif_grupo} a rejoint les variables.'),
        'it': ('Il trigger di notifica ha l’interruttore « Ignora il riepilogo del gruppo »: Android raccoglie gli '
               'avvisi di una stessa chat in una riga separata ("7 nuovi messaggi"), quella riga cambia testo a ogni '
               'messaggio, quindi passava in « Solo notifiche nuove » e attivava il profilo una seconda volta per '
               'conversazione. Se acceso, solo i messaggi attivano; arriva spento, così chi aveva già un profilo '
               'continua esattamente come prima. Il filo AVVISI RICEVUTI DAL WCA ora segna ogni riga con '
               '"riepilogo" o "repostato", e {notif_grupo} è entrato nelle variabili.'),
        'ru': ('У триггера уведомления появился переключатель «Игнорировать сводку группы»: Android собирает '
               'уведомления одного чата в отдельную строку («7 новых сообщений»), она меняет текст с каждым '
               'сообщением, поэтому проходила как «только новые» и запускала профиль второй раз на тот же разговор. '
               'Если включено, запускают только сообщения; по умолчанию выключено, чтобы у кого уже был профиль всё '
               'осталось ровно как было. Трасса УВЕДОМЛЕНИЯ ПОЛУЧЕНЫ WCA теперь метит каждую строку как '
               '«сводка» или «повтор», и {notif_grupo} добавлен в переменные.'),
    },
    NOTAS[3]: {
        'en': ('The help guide explained the trail labels — EXECUTED, NOTHING EXECUTED, DID NOT MATCH ANY PROFILE, '
               'ALREADY RAN, WAITING FOR THE TIME, WCA UNAVAILABLE, WCA BUSY and WCA ERROR — why "EXECUTED" and '
               '"DID NOT MATCH ANY PROFILE" show up for the same chat at the same time, and what the '
               '"New notifications only" switch actually does.'),
        'fr': ('Le guide d’aide a expliqué les libellés du fil — EXÉCUTÉ, RIEN EXÉCUTÉ, AUCUN PROFIL CORRESPONDANT, '
               'DÉJÀ EXÉCUTÉ, EN ATTENTE DU DÉLAI, WCA INDISPONIBLE, WCA OCCUPÉ et ERREUR WCA —, pourquoi '
               '« EXÉCUTÉ » et « AUCUN PROFIL CORRESPONDANT » apparaissent pour le même chat à la même heure, et ce '
               'que fait vraiment la touche « Nouvelles notifications seulement ».'),
        'it': ('La guida ha spiegato i marchi del filo — ESEGUITO, NULLA ESEGUITO, NESSUN PROFILO CORRISPONDENTE, '
               'GIÀ ESEGUITO, IN ATTESA DEL TEMPO, WCA INDISPONIBILE, WCA OCCUPATO e ERRORE NEL WCA —, perché si '
               'vedono "ESEGUITO" e "NESSUN PROFILO CORRISPONDENTE" per la stessa chat alla stessa ora, e cosa fa '
               'davvero l’interruttore "Solo notifiche nuove".'),
        'ru': ('Справка объяснила надписи трассы — ВЫПОЛНЕНО, НИЧЕГО НЕ ВЫПОЛНЕНО, НЕ СОВПАЛО НИ С ОДНИМ '
               'ПРОФИЛЕМ, УЖЕ ВЫПОЛНЯЛОСЬ, ОЖИДАНИЕ ВРЕМЕНИ, WCA НЕДОСТУПЕН, WCA ЗАНЯТ и ОШИБКА WCA —, почему у '
               'одного чата в одно время видны «ВЫПОЛНЕНО» и «НЕ СОВПАЛО НИ С ОДНИМ ПРОФИЛЕМ», и что на самом деле '
               'делает переключатель «Только новые уведомления».'),
    },
}

CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
for i in ('pt', 'en', 'fr', 'it', 'ru'):
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    antes = len(dados)
    for nota in NOTAS:
        dados[nota] = nota if i == 'pt' else TRADUCAO[nota][i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (i, antes, len(dados)))

CL = pathlib.Path('resources/changelog.txt')
texto = CL.read_text(encoding='utf-8')
if NOTAS[0] in texto:
    print('changelog ja tem as notas')
else:
    linhas = texto.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    bloco = ['➪ ' + n for n in NOTAS]
    CL.write_text('\n'.join(linhas[:1] + bloco + linhas[1:]), encoding='utf-8')
    print('changelog: %d notas novas no bloco de 16/12' % len(bloco))
