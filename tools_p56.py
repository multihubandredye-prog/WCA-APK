# -*- coding: utf-8 -*-
"""1.1.123 -- a nota do changelog e' chave de catalogo nos cinco idiomas.

Esqueci no p55: `test_changelog_app.JanelaDeNovidadesTraduzida.test_todo_item_do_changelog_tem_traducao`
exige que toda linha "➪ " exista como chave traduzida em pt/en/fr/it/ru -- a janela de novidades
traduz nota por nota, nao o arquivo inteiro.
"""
import json
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main')
CL = pathlib.Path('resources/changelog.txt')
NOTA = [l[2:].strip() for l in CL.read_text(encoding='utf-8').split('\n') if l.startswith('➪ ')][0]

TR = {
 'en': ('The home card now says why the API will not come up. With the trial expired or Premium '
        'cancelled, the START API button was blocked, but the line read "API OFFLINE — not yet started '
        'by the application": the reason showed for a moment and the page clock wrote over it. While '
        'the licence does not allow it, the screen keeps "OFFLINE API — Trial period expired. Activate '
        'Premium to continue." (or the Premium expired, cancelled or licence not verified variant), in '
        'the app language, and the persistent notification shows the same text. Reinstalling WCA does '
        'not restart the trial period: the deadline comes from the server, tied to the main number, '
        'not from the installed file.'),
 'fr': ('La carte de l’accueil écrit désormais pourquoi l’API ne démarre pas. Avec l’essai expiré ou '
        'le Premium annulé, le bouton DÉMARRER L’API était bloqué, mais la ligne affichait « API HORS '
        'LIGNE — pas encore démarrée par l’application » : le motif apparaissait un instant et '
        'l’horloge de la page l’écrasait. Tant que la licence ne le permet pas, l’écran garde « API '
        'HORS LIGNE — La période d’essai a expiré. Activez Premium pour continuer. » (ou la variante '
        'Premium expiré, annulé ou licence non vérifiée), dans la langue de l’application, et la '
        'notification persistante affiche le même texte. Réinstaller WCA ne relance pas la période '
        'd’essai : le délai vient du serveur, lié au numéro principal, et non du fichier installé.'),
 'it': ('Il riquadro della schermata iniziale ora scrive perché l’API non sale. Con la prova scaduta o '
        'Premium annullato, il pulsante AVVIA API era bloccato, ma la riga diceva «API OFFLINE: non '
        'ancora avviata dall’applicazione»: il motivo compariva per un istante e l’orologio della '
        'pagina lo copriva. Finché la licenza non lo consente, sullo schermo resta «API OFFLINE: Il '
        'periodo di prova è scaduto. Attiva Premium per continuare.» (o la variante Premium scaduto, '
        'annullato o licenza non verificata), nella lingua dell’app, e la notifica persistente mostra '
        'lo stesso testo. Reinstallare WCA non riavvia il periodo di prova: la scadenza arriva dal '
        'server, legata al numero principale, non dal file installato.'),
 'ru': ('Карточка на главном экране теперь пишет, почему API не поднимается. При истёкшем '
        'испытательном периоде или отменённом Премиуме кнопка ЗАПУСТИТЬ API была заблокирована, но '
        'строка говорила «OFFLINE API — приложением еще не запущено»: причина появлялась на мгновение, '
        'а часы страницы писали поверх. Пока лицензия не разрешает, на экране держится «OFFLINE API — '
        'Испытательный период истёк. Активируйте Премиум, чтобы продолжить.» (или вариант про истёкший '
        'Премиум, отмену или непроверенную лицензию), на языке приложения, и постоянное уведомление '
        'показывает тот же текст. Переустановка WCA не перезапускает испытательный период: срок '
        'приходит с сервера и привязан к основному номеру, а не к установленному файлу.'),
}
for i in ('pt', 'en', 'fr', 'it', 'ru'):
    p = RAIZ / ('assets/idiomas/%s.json' % i)
    d = json.loads(p.read_text(encoding='utf-8'))
    if NOTA not in d:
        d[NOTA] = TR.get(i, NOTA)
        p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d chaves' % (i, len(d)))
P = pathlib.Path('tools_p55.py')
p55 = P.read_text(encoding='utf-8')
marca = 'depois no tools_p56.py'
if marca not in p55:
    P.write_text(p55.replace('"""1.1.123 -- o cartao diz por que a API nao sobe (16/12, 20:31).',
        '"""1.1.123 -- o cartao diz por que a API nao sobe (16/12, 20:31).\n\nA nota do changelog nos cinco idiomas ficou de fora daqui e foi registrada depois no tools_p56.py.',
        1), encoding='utf-8')
print('p55 anotado')
