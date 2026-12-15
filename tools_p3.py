# -*- coding: utf-8 -*-
"""Changelog + idiomas das duas correcao cobradas no aparelho (16/12 sobre a 1.1.112)."""
import json
import pathlib

RAIZ = pathlib.Path('.')
NOTAS = [
    "O aplicativo do gatilho \"Notificação de aplicativo\" agora é escolhido numa janela com "
    "os ícones dos apps instalados: busca em cima, grade de ícones e a chave \"só os que abrem "
    "alguma coisa\" para os serviços que só postam aviso. Nada de digitar pacote na mão — a "
    "busca mora dentro do seletor, como no Tasker.",
    "O acesso às notificações entrou na lista PERMISSÕES NECESSÁRIAS da tela inicial, e só "
    "aparece quando algum perfil espera um aviso — a mesma lógica da localização e dos "
    "contatos. O formulário do perfil deixou de ter botão próprio: ele diz que falta e onde "
    "o acesso é pedido.",
]
TR = {
 'en': [
  'The app for the "App notification" trigger is now picked in a window showing the icons of the '
  'installed apps: search on top, a grid of icons and a \"only those that open something\" switch for '
  'services that only post notices. No more typing package names by hand — the search lives inside the '
  'picker, like Tasker.',
  'Notification access moved into the REQUIRED PERMISSIONS list on the start screen, and it only shows '
  'up when a profile expects a notice — the same logic as location and contacts. The profile form no '
  'longer has its own button: it says what is missing and where the access is requested.',
 ],
 'it': [
  "L'app del trigger \"Notifica dell'app\" ora si sceglie in una finestra con le icone delle app "
  "installate: ricerca in alto, griglia di icone e la chiave \"solo quelle che aprono qualcosa\" per i "
  "servizi che pubblicano solo avvisi. Niente più pacchetti scritti a mano: la ricerca sta dentro il "
  "selettore, come in Tasker.",
  "L'accesso alle notifiche è entrato nell'elenco PERMESSI NECESSARI della schermata iniziale, e compare "
  "solo quando un profilo attende un avviso — la stessa logica di posizione e contatti. Il modulo del "
  "profilo non ha più un pulsante suo: dice cosa manca e dove viene chiesto l'accesso.",
 ],
 'fr': [
  "L'application du déclencheur « Notification d'application » se choisit désormais dans une fenêtre avec "
  "les icônes des applications installées : recherche en haut, grille d'icônes et la clé « seulement "
  "celles qui ouvrent quelque chose » pour les services qui ne publient que des alertes. Plus besoin de "
  "taper le nom du paquet : la recherche est dans le sélecteur, comme dans Tasker.",
  "L'accès aux notifications est entré dans la liste AUTORISATIONS REQUISES de l'écran d'accueil, et "
  "n'apparaît que si un profil attend une alerte — même logique que la localisation et les contacts. Le "
  "formulaire du profil n'a plus son propre bouton : il dit ce qui manque et où l'accès est demandé.",
 ],
 'ru': [
  'Приложение для триггера «Уведомление приложения» теперь выбирается в окне со значками установленных '
  'приложений: поиск сверху, сетка значков и переключатель «только те, что что-то открывают» для служб, '
  'которые только публикуют уведомления. Больше не нужно вводить пакет вручную — поиск находится внутри '
  'выбора, как в Tasker.',
  'Доступ к уведомлениям добавлен в список НЕОБХОДИМЫЕ РАЗРЕШЕНИЯ на стартовом экране и появляется, '
  'только если какой-то профиль ждёт уведомление — та же логика, что у геолокации и контактов. В форме '
  'профиля собственной кнопки больше нет: она говорит, чего не хватает и где запрашивается доступ.',
 ],
}

alvo = RAIZ / 'resources/changelog.txt'
bruto = alvo.read_text(encoding='utf-8')
assert bruto.startswith('[15/12/2026]\n'), bruto[:24]
novo = '[15/12/2026]\n' + ''.join('➪ ' + n + '\n' for n in NOTAS) + bruto[len('[15/12/2026]\n'):]
alvo.write_text(novo, encoding='utf-8')
print('changelog: 2 notas no topo')

BASE = RAIZ / 'android-wca/app/src/main/assets/idiomas'
for lang in ('pt', 'en', 'it', 'fr', 'ru'):
    p = BASE / f'{lang}.json'
    bruto = p.read_text(encoding='utf-8'); d = json.loads(bruto)
    pares = [(n, n) for n in NOTAS] if lang == 'pt' else list(zip(NOTAS, TR[lang]))
    novos = [(k, v) for k, v in pares if k not in d]
    corpo = bruto.rstrip('\n')[:-1].rstrip('\n')
    if not corpo.rstrip().endswith(','):
        corpo += ','
    saida = corpo + ''.join('\n  %s: %s,' % (json.dumps(k, ensure_ascii=False), json.dumps(v, ensure_ascii=False))
                            for k, v in novos)
    saida = saida.rstrip(',') + '\n}\n'
    json.loads(saida)
    p.write_text(saida, encoding='utf-8')
    print(lang, '+%d -> %d' % (len(novos), len(d) + len(novos)))
