# -*- coding: utf-8 -*-
"""1.1.117 -- as 30 frases novas da guia entram nos 5 catalogos.

test_guia_ajuda.test_todo_texto_visivel_tem_traducao corta a guia em todo tag e cobra cada
pedaco nos cinco arquivos de idiomas -- entao escrever na guia sem traduzir quebra o portao.
"""
import json
import pathlib

EN, FR, IT, RU = 0, 1, 2, 3
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')

FRASES = {
    'NOTIFICACAO': ('NOTIFICACAO',) * 4,
    'Marcar vários perfis de uma vez': (
        'Mark several profiles at once', 'Marquer plusieurs profils à la fois',
        'Seleziona più profili insieme', 'Отметить несколько профилей сразу'),
    'Propriedades do perfil: tempo de espera e comentários': (
        'Profile properties: wait time and comments',
        'Propriétés du profil : temps d’attente et commentaires',
        'Proprietà del profilo: tempo di attesa e commenti',
        'Свойства профиля: время ожидания и комментарии'),
    'NÃO CASOU COM NENHUM PERFIL na tela de recebimentos': (
        'DID NOT MATCH ANY PROFILE on the receipts screen',
        'AUCUN PROFIL CORRESPONDANT sur l’écran des réceptions',
        'NESSUN PROFILO CORRISPONDENTE nella schermata delle ricezioni',
        'НЕ СОВПАЛО НИ С ОДНИМ ПРОФИЛЕМ на экране получения'),
    'Dispara quando um aplicativo do aparelho posta uma notificação. Não passa pelo WhatsApp nem pela API: é o próprio Android entregando o aviso ao WCA.': (
        'It fires when an app on the phone posts a notification. It does not go through WhatsApp or the API: it is Android itself delivering the alert to WCA.',
        'Il se déclenche quand une application du téléphone publie une notification. Il ne passe ni par WhatsApp ni par l’API : c’est Android lui-même qui livre l’avis au WCA.',
        'Scatta quando un’app del telefono pubblica una notifica. Non passa da WhatsApp né dall’API: è Android stesso che consegna l’avviso al WCA.',
        'Срабатывает, когда приложение на телефоне публикует уведомление. Это не через WhatsApp и не через API: сам Android передаёт уведомление в WCA.'),
    'Precisa do acesso em Ajustes, Aplicativos, Acesso especial, Aplicativos de notificação, ligado para o WCA. Sem isso o sistema não entrega nada e nenhum perfil desse tipo roda; a tela avisa dentro do cartão do gatilho. Depois de atualizar o APK o Android costuma parar de entregar: o WCA pede a reconexão sozinho ao abrir, e o cartão mostra se está conectado agora.': (
        'It needs the access in Settings, Apps, Special app access, Notification access, turned on for WCA. Without it the system delivers nothing and no profile of this kind runs; the screen says so inside the trigger card. After an APK update Android usually stops delivering: WCA asks to reconnect on its own when it opens, and the card shows whether it is connected now.',
        'Il faut l’accès dans Paramètres, Applications, Accès spécial aux applications, Accès aux notifications, activé pour WCA. Sans cela le système ne livre rien et aucun profil de ce type ne fonctionne ; l’écran le dit dans la fiche du déclencheur. Après une mise à jour de l’APK, Android arrête souvent de livrer : WCA redemande la connexion seul au lancement, et la fiche indique si elle est connectée maintenant.',
        'Serve l’accesso in Impostazioni, App, Accesso speciale alle app, Accesso alle notifiche, attivo per il WCA. Senza, il sistema non consegna nulla e nessun profilo di questo tipo gira; lo schermo lo dice dentro la scheda del trigger. Dopo un aggiornamento dell’APK Android di solito smette di consegnare: il WCA chiede la riconnessione da solo all’avvio, e la scheda mostra se ora è connesso.',
        'Нужен доступ в Настройки, Приложения, Особый доступ к приложениям, Доступ к уведомлениям, включённый для WCA. Без него система ничего не передаёт и ни один профиль такого типа не работает; экран говорит об этом в карточке триггера. После обновления APK Android обычно перестаёт передавать: WCA сам запрашивает переподключение при запуске, а карточка показывает, подключён ли он сейчас.'),
    'SELECIONAR APLICATIVO abre uma grade com o ícone de cada aplicativo instalado; não é para digitar nome nem pacote. O interruptor todos os aplicativos mostra também os que só postam aviso e nunca aparecem na launcher.': (
        'SELECT APP opens a grid with the icon of each installed app; you are not meant to type a name or a package. The all apps switch also shows those that only post alerts and never appear in the launcher.',
        'SÉLECTIONNER APPLICATION ouvre une grille avec l’icône de chaque application installée ; il ne faut pas taper un nom ni un paquet. L’interrupteur toutes les applications montre aussi celles qui ne postent qu’un avis et n’apparaissent jamais dans le launcher.',
        'SELEZIONA APP apre una griglia con l’icona di ogni app installata; non devi digitare nome né pacchetto. L’interruttore tutte le app mostra anche quelle che pubblicano solo avvisi e non compaiono mai nel launcher.',
        'ВЫБРАТЬ ПРИЛОЖЕНИЕ открывает сетку с иконкой каждого установленного приложения; вводить название или пакет не нужно. Переключатель «все приложения» показывает и те, что только публикуют уведомления и никогда не появляются в лаунчере.'),
    'Onde procurar, Comparação e Texto: procure no título, no corpo ou nos dois. Texto vazio significa que qualquer notificação daquele aplicativo aciona o perfil.': (
        'Where to look, Comparison and Text: search in the title, in the body or in both. An empty text means any notification from that app triggers the profile.',
        'Où chercher, Comparaison et Texte : cherchez dans le titre, dans le corps ou dans les deux. Un texte vide signifie que n’importe quelle notification de cette application déclenche le profil.',
        'Dove cercare, Confronto e Testo: cerca nel titolo, nel corpo o in entrambi. Testo vuoto significa che qualsiasi notifica di quell’app attiva il profilo.',
        'Где искать, Сравнение и Текст: ищите в заголовке, в тексте или в обоих. Пустой текст означает, что любое уведомление того приложения запускает профиль.'),
    'Só notificações novas aciona uma vez por conteúdo. O Android re-posta o mesmo aviso a cada mudança (um chat que atualiza o resumo, um download que anda); desligado, o perfil também roda nesses re-postes. É filtro de conteúdo que mudou, não é filtro de mensagem de verdade.': (
        'New notifications only fires once per content. Android re-posts the same alert on every change (a chat that updates its summary, a download that moves); switched off, the profile also runs on those re-posts. It filters content that changed, it does not filter real messages.',
        'Nouvelles notifications seulement se déclenche une fois par contenu. Android republie le même avis à chaque changement (une discussion qui met à jour le récapitulatif, un téléchargement qui avance) ; désactivé, le profil fonctionne aussi sur ces republications. C’est un filtre de contenu modifié, pas un filtre de vrai message.',
        'Solo notifiche nuove scatta una volta per contenuto. Android ripubblica lo stesso avviso a ogni cambiamento (una chat che aggiorna il riepilogo, un download che avanza); disattivato, il profilo gira anche su quei repost. È un filtro di contenuto cambiato, non un filtro di messaggi veri.',
        'Только новые уведомления срабатывает один раз на содержимое. Android перезаливает то же уведомление при каждом изменении (чат обновляет сводку, загрузка продвигается); если выключено, профиль работает и на эти перезаливы. Это фильтр изменившегося содержимого, а не фильтр настоящих сообщений.'),
    'Ignorar o resumo do grupo: o Android junta os avisos de um mesmo chat numa linha separada, do tipo Divulgação 02, 7 novas mensagens. Essa linha muda de texto a cada mensagem, então passa em Só notificações novas e acionava o perfil uma segunda vez por conversa. Ligado, o resumo fica de fora e só as mensagens acionam.': (
        'Ignore the group summary: Android gathers a chat’s alerts into a separate line, like Divulgação 02, 7 new messages. That line changes text with every message, so it passes New notifications only and used to fire the profile a second time per conversation. When on, the summary stays out and only the messages trigger.',
        'Ignorer le récapitulatif du groupe : Android réunit les avis d’une même discussion sur une ligne séparée, du type Divulgação 02, 7 nouveaux messages. Cette ligne change de texte à chaque message, donc elle passe dans Nouvelles notifications seulement et déclenchait le profil une seconde fois par conversation. Activé, le récapitulatif reste dehors et seules les messages déclenchent.',
        'Ignora il riepilogo del gruppo: Android raccoglie gli avvisi di una stessa chat in una riga separata, tipo Divulgação 02, 7 nuovi messaggi. Quella riga cambia testo a ogni messaggio, quindi passa in Solo notifiche nuove e attivava il profilo una seconda volta per conversazione. Se attivo, il riepilogo resta fuori e solo i messaggi attivano.',
        'Игнорировать сводку группы: Android собирает уведомления одного чата в отдельную строку вида Divulgação 02, 7 новых сообщений. Эта строка меняет текст с каждым сообщением, поэтому проходит как «только новые» и запускала профиль второй раз на тот же разговор. Если включено, сводка остаётся вне и запускают только сообщения.'),
    'AVISOS RECEBIDOS PELO WCA lista os últimos cinco avisos que o celular entregou ao WCA, com o resultado de cada um. É o que responde o WCA recebeu e não fez nada.': (
        'ALERTS RECEIVED BY WCA lists the last five alerts the phone delivered to WCA, with the result of each. That is what answers “WCA got it and did nothing”.',
        'AVIS REÇUS PAR LE WCA liste les cinq derniers avis que le téléphone a livrés au WCA, avec le résultat de chacun. C’est ce qui répond à « le WCA a reçu et n’a rien fait ».',
        'AVVISI RICEVUTI DAL WCA elenca gli ultimi cinque avvisi che il telefono ha consegnato al WCA, con il risultato di ognuno. È ciò che risponde a “il WCA ha ricevuto e non ha fatto nulla”.',
        'УВЕДОМЛЕНИЯ ПОЛУЧЕНЫ WCA показывает последние пять уведомлений, которые телефон передал WCA, с результатом каждого. Это ответ на «WCA получил и ничего не сделал».'),
    'Nas tarefas use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}. Na tarefa Flash de teste do perfil dá para escrever o título e o texto do cartão; com o texto vazio o cartão mostra a lista automática das variáveis.': (
        'In tasks use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} and {notif_data_hora}. In the profile’s test Flash task you can write the card’s title and text; with empty text the card shows the automatic list of variables.',
        'Dans les tâches utilisez {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} et {notif_data_hora}. Dans la tâche Flash de test du profil, vous pouvez écrire le titre et le texte de la carte ; avec un texte vide, la carte affiche la liste automatique des variables.',
        'Nelle attività usa {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}. Nel task Flash di prova del profilo puoi scrivere titolo e testo della scheda; con il testo vuoto la scheda mostra l’elenco automatico delle variabili.',
        'В задачах используйте {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} и {notif_data_hora}. В задаче тестового Flash профиля можно написать заголовок и текст карточки; при пустом тексте карточка показывает автоматический список переменных.'),
    'Com muitos perfis na lista, segure o dedo sobre um deles por cerca de meio segundo. A linha entra em marcação: os botões de EDITAR e EXCLUIR somem e aparece a barra com a contagem dos selecionados e as três ações ATIVAR, DESATIVAR e EXCLUIR.': (
        'With many profiles in the list, hold your finger on one for about half a second. The row enters marking: the EDIT and DELETE buttons disappear and a bar shows up with the count of selected items and the three actions ACTIVATE, DEACTIVATE and DELETE.',
        'Quand il y a beaucoup de profils dans la liste, maintenez le doigt sur l’un pendant environ une demi-seconde. La ligne passe en marquage : les boutons EDITER et EXCLUIR disparaissent et une barre apparaît avec le nombre de sélectionnés et les trois actions ACTIVER, DÉSACTIVER et SUPPRIMER.',
        'Con molti profili nell’elenco, tieni il dito su uno per circa mezzo secondo. La riga entra in marcatura: i pulsanti MODIFICA ed ELIMINA spariscono e compare la barra con il conto dei selezionati e le tre azioni ATTIVA, DISATTIVA ed ELIMINA.',
        'Когда профилей в списке много, держите палец на одном около полусекунды. Строка переходит в отметку: кнопки ИЗМЕНИТЬ и УДАЛИТЬ исчезают, появляется панель со счётчиком выбранных и тремя действиями — АКТИВИРОВАТЬ, ДЕАКТИВИРОВАТЬ, УДАЛИТЬ.'),
    'Toque nos outros perfis para somar; toque de novo para tirar. Arrastar a lista com o dedo rola a tela e não marca nada.': (
        'Tap the other profiles to add them; tap again to remove. Dragging the list with your finger scrolls the screen and marks nothing.',
        'Touchez les autres profils pour les ajouter ; touchez de nouveau pour retirer. Faire glisser la liste avec le doigt fait défiler l’écran et ne marque rien.',
        'Tocca gli altri profili per aggiungerli; tocca di nuovo per togliere. Trascinare l’elenco col dito scorre lo schermo e non seleziona nulla.',
        'Касайтесь других профилей, чтобы добавить; коснитесь снова, чтобы убрать. Перетаскивание списка пальцем прокручивает экран и ничего не отмечает.'),
    'EXCLUIR pede confirmação uma vez só para o lote, e as mensagens do WhatsApp não são afetadas. O salvar é um só para todos os perfis marcados.': (
        'DELETE asks for confirmation once for the whole batch, and WhatsApp messages are not affected. The save is a single one for all marked profiles.',
        'SUPPRIMER demande une confirmation une seule fois pour le lot, et les messages WhatsApp ne sont pas affectés. L’enregistrement est unique pour tous les profils marqués.',
        'ELIMINA chiede la conferma una volta sola per il gruppo, e i messaggi WhatsApp non sono toccati. Il salvataggio è unico per tutti i profili selezionati.',
        'УДАЛИТЬ спрашивает подтверждение один раз на всю партию, и сообщения WhatsApp не затрагиваются. Запись выполняется одна для всех отмеченных профилей.'),
    'Para sair da marcação use o botão voltar do Android: ele desfaz a marcação primeiro e só fecha a janela depois.': (
        'To leave the marking use the Android back button: it undoes the marking first and only then closes the window.',
        'Pour sortir du marquage utilisez le bouton retour d’Android : il défait d’abord le marquage puis ferme la fenêtre.',
        'Per uscire dalla marcatura usa il pulsante indietro di Android: prima annulla la marcatura e solo dopo chiude la finestra.',
        'Чтобы выйти из отметки, используйте кнопку «назад» Android: сначала снимается отметка, и только потом закрывается окно.'),
    'Perfis sem texto de tarefa não podem ser ligados; a barra avisa um por um, como faz o interruptor da linha.': (
        'Profiles with no task text cannot be turned on; the bar warns one by one, like the row’s switch does.',
        'Les profils sans texte de tâche ne peuvent pas être activés ; la barre avertit un par un, comme le fait l’interrupteur de la ligne.',
        'I profili senza testo dell’attività non possono essere accesi; la barra avvisa uno per uno, come fa l’interruttore della riga.',
        'Профили без текста задачи нельзя включить; панель предупреждает по одному, как и переключатель в строке.'),
    'Cada linha da lista de perfis tem o ícone de relógio: são as propriedades daquele perfil, não do aplicativo. Fechar o cartão grava o que foi marcado.': (
        'Every row in the profiles list has the clock icon: those are that profile’s properties, not the app’s. Closing the card saves what was set.',
        'Chaque ligne de la liste des profils a l’icône horloge : ce sont les propriétés de ce profil, pas de l’application. Fermer la fiche enregistre ce qui a été réglé.',
        'Ogni riga dell’elenco dei profili ha l’icona dell’orologio: sono le proprietà di quel profilo, non dell’app. Chiudere la scheda salva ciò che è stato impostato.',
        'В каждой строке списка профилей есть иконка часов: это свойства этого профиля, а не приложения. Закрытие карточки сохраняет выставленное.'),
    'Tempo de espera (segundos): casou o gatilho, o WCA espera esse tempo antes de rodar as tarefas. Zero roda na hora. O máximo é uma hora. É o Tempo de espera do Tasker, mas por perfil.': (
        'Wait time (seconds): once the trigger matches, WCA waits that long before running the tasks. Zero runs right away. The maximum is one hour. It is Tasker’s Wait Time, but per profile.',
        'Temps d’attente (secondes) : dès que le déclencheur correspond, WCA attend ce délai avant d’exécuter les tâches. Zéro s’exécute tout de suite. Le maximum est une heure. C’est le Temps d’attente de Tasker, mais par profil.',
        'Tempo di attesa (secondi): quando il trigger corrisponde, il WCA attende quel tempo prima di eseguire le attività. Zero esegue subito. Il massimo è un’ora. È il Tempo di attesa di Tasker, ma per profilo.',
        'Время ожидания (секунды): когда триггер подошёл, WCA ждёт это время, прежде чем выполнить задачи. Ноль выполняется сразу. Максимум — час. Это Wait Time из Tasker, но для каждого профиля.'),
    'A espera não vale para o horário agendado, ali a hora marcada já é o atraso. Ela também nunca segura as outras conversas: quem está esperando fica fora da fila do motor.': (
        'The wait does not apply to the scheduled time — there the set hour already is the delay. It also never holds the other conversations: whatever is waiting stays outside the engine’s queue.',
        'L’attente ne s’applique pas à l’horaire planifié : là, l’heure réglée est déjà le délai. Elle ne retient jamais non plus les autres conversations : ce qui attend reste hors de la file du moteur.',
        'L’attesa non vale per l’orario programmato: lì l’ora impostata è già il ritardo. Inoltre non trattiene mai le altre conversazioni: chi aspetta resta fuori dalla coda del motore.',
        'Ожидание не действует для назначенного времени: там указанное час уже и есть задержка. Оно также никогда не держит другие переписки: ожидающее остаётся вне очереди движка.'),
    'Num perfil de notificação, enquanto o perfil espera, a trilha do cartão mostra AGUARDANDO O TEMPO e depois é atualizada com o resultado.': (
        'In a notification profile, while the profile waits, the card trail shows WAITING FOR THE TIME and is then updated with the result.',
        'Dans un profil de notification, pendant que le profil attend, le fil de la fiche affiche EN ATTENTE DU DÉLAI puis est mis à jour avec le résultat.',
        'In un profilo di notifica, mentre il profilo aspetta, il filo della scheda mostra IN ATTESA DEL TEMPO e poi viene aggiornato con il risultato.',
        'В профиле уведомления, пока профиль ждёт, трасса карточки показывает ОЖИДАНИЕ ВРЕМЕНИ, а потом обновляется результатом.'),
    'Comentários é uma nota sua, guardada no perfil. Não muda nada no que o perfil faz, não é variável e não reinicia nada em andamento.': (
        'Comments is a note of yours, stored in the profile. It changes nothing in what the profile does, it is not a variable and it does not restart anything in progress.',
        'Commentaires est une note à vous, enregistrée dans le profil. Il ne change rien à ce que fait le profil, ce n’est pas une variable et cela ne relance rien en cours.',
        'Commenti è una nota tua, salvata nel profilo. Non cambia nulla in ciò che il profilo fa, non è una variabile e non riavvia nulla in corso.',
        'Комментарии — ваша заметка, сохранённая в профиле. Она ничего не меняет в том, что делает профиль, не является переменной и не перезапускает выполняемое.'),
    'O tempo marcado aparece na lista, junto do nome: espera 45 s, espera 1.5 min, espera 2 h.': (
        'The set time appears in the list, next to the name: waits 45 s, waits 1.5 min, waits 2 h.',
        'Le délai réglé s’affiche dans la liste, à côté du nom : attend 45 s, attend 1.5 min, attend 2 h.',
        'Il tempo impostato compare nell’elenco, accanto al nome: attende 45 s, attende 1.5 min, attende 2 h.',
        'Выставленное время видно в списке рядом с названием: ожидание 45 s, ожидание 1.5 min, ожидание 2 h.'),
    'Significa que o evento chegou ao WCA, mas nenhum perfil ativo aceitou aquele evento. Não é erro de rede nem mensagem perdida. No gatilho de notificação as causas mais comuns são estas:': (
        'It means the event reached WCA, but no active profile accepted that event. It is not a network error nor a lost message. For the notification trigger the most common causes are these:',
        'Cela signifie que l’événement est arrivé au WCA, mais aucun profil actif n’a accepté cet événement. Ce n’est ni une erreur réseau ni un message perdu. Pour le déclencheur de notification, les causes les plus courantes sont :',
        'Significa che l’evento è arrivato al WCA, ma nessun profilo attivo ha accettato quell’evento. Non è un errore di rete né un messaggio perso. Nel trigger di notifica le cause più comuni sono queste:',
        'Это значит, что событие дошло до WCA, но ни один активный профиль его не принял. Это не сетевая ошибка и не потерянное сообщение. Для триггера уведомления самые частые причины такие:'),
    'O aviso é o resumo do grupo (a linha 7 novas mensagens que o Android junta), não uma mensagem. Ligando Ignorar o resumo do grupo no gatilho ela para de aparecer como aviso perdido.': (
        'The alert is the group summary (the 7 new messages line Android gathers), not a message. Turning on Ignore the group summary in the trigger makes it stop showing up as a lost alert.',
        'L’avis est le récapitulatif du groupe (la ligne 7 nouveaux messages qu’Android réunit), pas un message. En activant Ignorer le récapitulatif du groupe dans le déclencheur, il cesse d’apparaître comme avis perdu.',
        'L’avviso è il riepilogo del gruppo (la riga 7 nuovi messaggi che Android raccoglie), non un messaggio. Attivando Ignora il riepilogo del gruppo nel trigger smette di comparire come avviso perso.',
        'Уведомление — это сводка группы (строка «7 новых сообщений», которую Android собирает), а не сообщение. Если включить «Игнорировать сводку группы» в триггере, оно перестаёт появляться как потеренное.'),
    'É re-postagem do mesmo aviso com Só notificações novas ligado.': (
        'It is a re-post of the same alert with New notifications only on.',
        'C’est une republication du même avis avec Nouvelles notifications seulement activé.',
        'È un repost dello stesso avviso con Solo notifiche nuove attivo.',
        'Это перезалив того же уведомления при включённом «Только новые уведомления».'),
    'O perfil está desligado no interruptor da lista, o gatilho aponta para outro aplicativo, ou o texto procurado não está no campo escolhido.': (
        'The profile is switched off in the list, the trigger points to another app, or the text searched is not in the chosen field.',
        'Le profil est désactivé dans la liste, le déclencheur pointe vers une autre application, ou le texte cherché n’est pas dans le champ choisi.',
        'Il profilo è spento nell’interruttore dell’elenco, il trigger punta a un’altra app, o il testo cercato non è nel campo scelto.',
        'Профиль выключен переключателем в списке, триггер указывает на другое приложение, или искомого текста нет в выбранном поле.'),
    'O evento chegou fora da faixa de dias e horários do perfil.': (
        'The event arrived outside the profile’s days and hours range.',
        'L’événement est arrivé hors de la plage de jours et d’heures du profil.',
        'L’evento è arrivato fuori dalla fascia di giorni e orari del profilo.',
        'Событие пришло вне диапазона дней и часов профиля.'),
    'Na trilha AVISOS RECEBIDOS PELO WCA cada linha traz uma marca pequena quando é o caso: resumo (era a linha do grupo) ou reposta (o mesmo conteúdo outra vez).': (
        'In the ALERTS RECEIVED BY WCA trail each row carries a small tag when it applies: summary (it was the group line) or repost (the same content again).',
        'Dans le fil AVIS REÇUS PAR LE WCA, chaque ligne porte une petite marque quand c’est le cas : récapitulatif (c’était la ligne du groupe) ou repris (le même contenu une autre fois).',
        'Nel filo AVVISI RICEVUTI DAL WCA ogni riga porta un piccolo marchio quando serve: riepilogo (era la riga del gruppo) o repostato (lo stesso contenuto di nuovo).',
        'В трассе УВЕДОМЛЕНИЯ ПОЛУЧЕНЫ WCA каждая строка несёт маленькую метку, когда это так: сводка (это была строка группы) или повтор (то же содержимое снова).'),
    'Os rótulos da trilha querem dizer: EXECUTOU; NADA EXECUTOU, que casou mas nenhuma tarefa rodou; NÃO CASOU COM NENHUM PERFIL; JÁ RODOU ANTES, quando o mesmo evento chegou duas vezes; AGUARDANDO O TEMPO, com o perfil no tempo de espera; WCA INDISPONÍVEL; WCA OCUPADO, com a fila cheia; e ERRO NO WCA.': (
        'The trail labels mean: EXECUTED; NOTHING EXECUTED, which matched but no task ran; DID NOT MATCH ANY PROFILE; ALREADY RAN, when the same event arrived twice; WAITING FOR THE TIME, with the profile in its wait time; WCA UNAVAILABLE; WCA BUSY, with a full queue; and WCA ERROR.',
        'Les libellés du fil signifient : EXÉCUTÉ ; RIEN EXÉCUTÉ, qui a correspondu mais aucune tâche n’a tourné ; AUCUN PROFIL CORRESPONDANT ; DÉJÀ EXÉCUTÉ, quand le même événement est arrivé deux fois ; EN ATTENTE DU DÉLAI, avec le profil dans son temps d’attente ; WCA INDISPONIBLE ; WCA OCCUPÉ, file pleine ; et ERREUR WCA.',
        'I marchi del filo vogliono dire: ESEGUITO; NULLA ESEGUITO, che corrispondeva ma nessuna attività è girata; NESSUN PROFILO CORRISPONDENTE; GIÀ ESEGUITO, quando lo stesso evento è arrivato due volte; IN ATTESA DEL TEMPO, col profilo nel tempo di attesa; WCA INDISPONIBILE; WCA OCCUPATO, coda piena; e ERRORE NEL WCA.',
        'Надписи трассы значат: ВЫПОЛНЕНО; НИЧЕГО НЕ ВЫПОЛНЕНО — подошло, но ни одна задача не пошла; НЕ СОВПАЛО НИ С ОДНИМ ПРОФИЛЕМ; УЖЕ ВЫПОЛНЯЛОСЬ, когда то же событие пришло дважды; ОЖИДАНИЕ ВРЕМЕНИ, профиль во времени ожидания; WCA НЕДОСТУПЕН; WCA ЗАНЯТ — очередь полна; и ОШИБКА WCA.'),
}

for idioma in IDIOMAS:
    caminho = CAMINHO / ('%s.json' % idioma)
    dados = json.loads(caminho.read_text(encoding='utf-8'))
    antes = len(dados)
    for chave, valores in FRASES.items():
        if chave in dados:
            continue
        dados[chave] = chave if idioma == 'pt' else valores[IDIOMAS.index(idioma) - 1]
    caminho.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (idioma, antes, len(dados)))
