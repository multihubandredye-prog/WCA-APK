# -*- coding: utf-8 -*-
"""1.1.122 -- a nota do changelog nao pode ensinar o nome portugues que a gente acabou de aposentar."""
import json
import pathlib

VELHA = ('Os nomes das variáveis do aviso passaram a ser inglês, como todo o resto do aplicativo: '
         '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, '
         '{notif_group}, {notif_unread}, {notif_time}, {notif_date} e {notif_datetime} — {notif_app} '
         'e {notif_sub} já eram. Os rótulos ao lado continuam traduzidos nos cinco idiomas, e um '
         'cartão escrito antes com {notif_titulo} ou {notif_texto} continua trocando: o nome antigo '
         'ficou valendo como apelido, igual a {hora} e {data} ao lado de {time} e {date}.')

NOVA = {
 'pt': ('Os nomes das variáveis do aviso passaram a ser inglês, como todo o resto do aplicativo: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, '
        '{notif_group}, {notif_unread}, {notif_time}, {notif_date} e {notif_datetime} — {notif_app} '
        'e {notif_sub} já eram. Os rótulos ao lado continuam traduzidos nos cinco idiomas, e a '
        'janela só mostra o nome de sempre. Um cartão escrito antes com o nome em português continua '
        'trocando: ele ficou valendo como apelido, só que escondido.'),
 'en': ('The names of the alert variables are now English, like the rest of the app: {notif_package}, '
        '{notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, {notif_unread}, '
        '{notif_time}, {notif_date} and {notif_datetime} — {notif_app} and {notif_sub} already were. '
        'The labels beside them stay translated in the five languages, and the picker only shows the '
        'one name. A card written before with the Portuguese name still swaps: it kept working as a '
        'hidden alias.'),
 'fr': ('Les noms des variables de l’avis passent à l’anglais, comme tout le reste de l’application : '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} et {notif_datetime} — {notif_app} et {notif_sub} '
        'l’étaient déjà. Les libellés à côté restent traduits dans les cinq langues et la fenêtre '
        'n’affiche plus qu’un seul nom. Une carte écrite avant avec le nom en portugais s’échange '
        'toujours : il reste valable comme surnom caché.'),
 'it': ('I nomi delle variabili dell’avviso sono ora in inglese, come tutto il resto dell’applicazione: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} e {notif_datetime} — {notif_app} e {notif_sub} lo '
        'erano già. Le etichette accanto restano tradotte nei cinque idiomi e la finestra mostra solo '
        'il nome nuovo. Un cartao scritto prima con il nome in portoghese continua a girare: vale come '
        'soprannome nascosto.'),
 'ru': ('Названия переменных уведомления теперь английские, как всё остальное в приложении: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} и {notif_datetime} — {notif_app} и {notif_sub} '
        'такими уже были. Надписи рядом остаются переведёнными на пять языков, и окно показывает только '
        'новое имя. Карточка, написанная раньше с португальским именем, всё равно подставляется: старое '
        'имя действует как спрятанное прозвище.'),
}
passos = []
for i in ('pt', 'en', 'fr', 'it', 'ru'):
    p = pathlib.Path('android-wca/app/src/main/assets/idiomas/%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    assert VELHA in dados, '%s nao tem a nota que deveria trocar' % i
    dados.pop(VELHA)
    dados[NOVA['pt']] = NOVA[i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

CL = pathlib.Path('resources/changelog.txt')
c = CL.read_text(encoding='utf-8')
assert c.split('\n')[1].startswith('➪ ' + VELHA), 'a linha do changelog nao bate: %r' % c.split('\n')[1][:60]
CL.write_text(c.replace(VELHA, NOVA['pt'], 1), encoding='utf-8')
passos.append('nota do changelog nos 5 idiomas trocada (sem ensinar o nome velho)')
print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
