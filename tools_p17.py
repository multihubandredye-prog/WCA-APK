# -*- coding: utf-8 -*-
"""1.1.115 -- os textos novos do flash maleavel nos 5 catalogos."""
import json
import pathlib

IDIOMAS = pathlib.Path('android-wca/app/src/main/assets/idiomas')

# chave (pt) -> (en, fr, it, ru)
NOVAS = {
    'O aviso que chegou': (
        'The notice that arrived', "L'avis reçu", "L'avviso arrivato", 'Пришедшее уведомление'),
    'Aplicativo que postou o aviso': (
        'App that posted the notice', 'Application à l’origine de l’avis',
        'App che ha pubblicato l’avviso', 'Приложение, опубликовавшее уведомление'),
    'Pacote do aplicativo': (
        'App package', 'Paquet de l’application', 'Pacchetto dell’app', 'Пакет приложения'),
    'Título da notificação': (
        'Notification title', 'Titre de la notification', 'Titolo della notifica',
        'Заголовок уведомления'),
    'Texto da notificação': (
        'Notification text', 'Texte de la notification', 'Testo della notifica',
        'Текст уведомления'),
    'Subtexto da notificação': (
        'Notification subtext', 'Sous-texte de la notification', 'Subtesto della notifica',
        'Подзаголовок уведомления'),
    'Linhas da conversa': (
        'Conversation lines', 'Lignes de la conversation', 'Righe della conversazione',
        'Строки переписки'),
    'Categoria do aviso': (
        'Notice category', 'Catégorie de l’avis', 'Categoria dell’avviso',
        'Категория уведомления'),
    'Hora do aviso': ('Notice time', 'Heure de l’avis', 'Ora dell’avviso', 'Время уведомления'),
    'Data do aviso': ('Notice date', 'Date de l’avis', 'Data dell’avviso', 'Дата уведомления'),
    'Data e hora do aviso': (
        'Notice date and time', 'Date et heure de l’avis', 'Data e ora dell’avviso',
        'Дата и время уведомления'),
    'Título do cartão (opcional)': (
        'Card title (optional)', 'Titre de la fiche (facultatif)', 'Titolo della scheda (facoltativo)',
        'Заголовок карточки (необязательно)'),
    'Texto do cartão (opcional)': (
        'Card text (optional)', 'Texte de la fiche (facultatif)', 'Testo della scheda (facoltativo)',
        'Текст карточки (необязательно)'),
    'Ex.: {notif_titulo}': (
        'E.g.: {notif_titulo}', 'Ex. : {notif_titulo}', 'Es.: {notif_titulo}',
        'Напр.: {notif_titulo}'),
    ('Deixe em branco para mostrar todos os dados do evento. Com texto, o cartão mostra só o '
     'que você escrever, e as variáveis saem trocadas na hora.'): (
        'Leave it blank to show every field of the event. With text, the card shows only what you '
        'write, and the variables are substituted on the spot.',
        'Laissez vide pour afficher toutes les données de l’événement. Avec du texte, la fiche '
        'n’affiche que ce que vous écrivez, et les variables sont remplacées sur le moment.',
        'Lascia in bianco per mostrare tutti i dati dell’evento. Con del testo, la scheda mostra '
        'solo quello che scrivi e le variabili vengono sostituite al momento.',
        'Оставьте пустым, чтобы показать все данные события. С текстом карточка покажет только '
        'написанное вами, а переменные подставятся сразу.'),
    'Com o texto vazio, qualquer notificação daquele aplicativo aciona o perfil.': (
        'With the text empty, any notification from that app triggers the profile.',
        'Texte vide, n’importe quelle notification de cette application déclenche le profil.',
        'Con il testo vuoto, qualsiasi notifica di quell’app attiva il profilo.',
        'Если текст пуст, любое уведомление этого приложения запускает профиль.'),
    ('Nas tarefas use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, '
     '{notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} e {notif_data_hora}. Na tarefa '
     'de Flash dá para escrever só o que você quer ver.'): (
        'In tasks use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, '
        '{notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} and {notif_data_hora}. '
        'In a Flash task you can write only what you want to see.',
        'Dans les tâches, utilisez {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, '
        '{notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} et '
        '{notif_data_hora}. Dans une tâche Flash, n’écrivez que ce que vous voulez voir.',
        'Nelle attività usa {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, '
        '{notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} e '
        '{notif_data_hora}. In un’attività Flash scrivi solo quello che vuoi vedere.',
        'В задачах используйте {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, '
        '{notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data} и '
        '{notif_data_hora}. В задаче Flash можно написать только то, что хотите увидеть.'),
    # nota do changelog
    ('O Flash do perfil agora mostra o que você escrever: a tarefa de Flash ganhou Título e Texto '
     'próprios, com as variáveis trocadas na hora, então dá para exibir só o título de um aviso em '
     'vez de todos os campos. Em branco, o cartão continua automático com tudo. As variáveis do '
     'aviso ({notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, '
     '{notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data}, {notif_data_hora}) entraram '
     'na janela VARIÁVEIS do editor, no grupo "O aviso que chegou", e aparecem só em perfil com '
     'gatilho de notificação. {notif_hora} deixou de ser o carimbo em milissegundos: agora é '
     'hora, data ou as duas.'): (
        'The profile Flash now shows what you write: the Flash task got its own Title and Text, '
        'with the variables substituted on the spot, so you can display only the title of a '
        'notice instead of every field. Left blank, the card stays automatic with everything. The '
        'notice variables ({notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, '
        '{notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data}, '
        '{notif_data_hora}) joined the editor’s VARIÁVEIS window under “The notice that arrived”, '
        'and only show up in a profile with a notification trigger. {notif_hora} stopped being the '
        'millisecond stamp: it is now the time, the date or both.',
        'Le Flash du profil affiche enfin ce que vous écrivez : la tâche Flash a son propre Titre '
        'et son propre Texte, avec les variables remplacées sur le moment, donc vous pouvez '
        'n’afficher que le titre d’un avis au lieu de tous les champs. Vide, la fiche reste '
        'automatique avec tout. Les variables de l’avis ({notif_app}, {notif_pacote}, '
        '{notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, '
        '{notif_hora}, {notif_data}, {notif_data_hora}) sont dans la fenêtre VARIÁVEIS de '
        'l’éditeur, sous « L’avis reçu », et n’apparaissent que dans un profil avec déclencheur '
        'de notification. {notif_hora} n’est plus l’horodatage en millisecondes : c’est '
        'désormais l’heure, la date ou les deux.',
        'Il Flash del profilo ora mostra quello che scrivi: l’attività Flash ha Titolo e Testo '
        'propri, con le variabili sostituite al momento, quindi puoi mostrare solo il titolo di '
        'un avviso invece di tutti i campi. In bianco, la scheda resta automatica con tutto. Le '
        'variabili dell’avviso ({notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, '
        '{notif_sub}, {notif_linhas}, {notif_categoria}, {notif_hora}, {notif_data}, '
        '{notif_data_hora}) sono nella finestra VARIÁVEIS dell’editor, nel gruppo “L’avviso '
        'arrivato”, e compaiono solo nei profili con trigger di notifica. {notif_hora} non è più '
        'il timbro in millisecondi: ora è l’ora, la data o entrambe.',
        'Flash профиля теперь показывает написанное вами: задача Flash получила собственные '
        'Заголовок и Текст с подстановкой переменных на лету, поэтому можно вывести только '
        'заголовок уведомления, а не все поля. Если оставить пустыми, карточка по-прежнему '
        'показывает всё автоматически. Переменные уведомления ({notif_app}, {notif_pacote}, '
        '{notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, '
        '{notif_hora}, {notif_data}, {notif_data_hora}) добавлены в окно VARIÁVEIS редактора в '
        'группу «Пришедшее уведомление» и появляются только в профилях с триггером '
        'уведомления. {notif_hora} больше не отметка в миллисекундах: теперь это время, дата '
        'или оба значения.'),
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
