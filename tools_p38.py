# -*- coding: utf-8 -*-
"""1.1.119 -- a espera do perfil nao mora mais na trilha do cartao: a guia aponta para recebimentos."""
import json
import pathlib

VELHA = ('Num perfil de notificação, enquanto o perfil espera, a trilha do cartão mostra AGUARDANDO '
         'O TEMPO e depois é atualizada com o resultado.')
NOVA = {
    'pt': ('Num perfil de notificação, enquanto o perfil espera, a tela de recebimentos diz que o evento '
           'está aguardando o tempo de espera e é atualizada quando a tarefa roda.'),
    'en': ('In a notification profile, while the profile waits, the receive screen says the event is waiting '
           'for the profile’s wait time and is updated when the task runs.'),
    'fr': ('Dans un profil de notification, pendant que le profil attend, l’écran des réceptions indique que '
           'l’événement attend le délai d’attente, puis se met à jour quand la tâche tourne.'),
    'it': ('In un profilo di notifica, mentre il profilo attende, la schermata delle ricezioni dice che '
           'l’evento è in attesa del tempo di attesa e si aggiorna quando il compito gira.'),
    'ru': ('В профиле уведомлений, пока профиль ждёт, экран получении говорит, что событие ждёт время '
           'ожидания, и обновляется, когда задача пойдёт.'),
}
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')

g = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
s = g.read_text(encoding='utf-8')
if VELHA in s:
    g.write_text(s.replace(VELHA, NOVA['pt']), encoding='utf-8')
    print('guia: paragrafo da espera trocado')
else:
    assert NOVA['pt'] in s, 'a guia nao esta coerente com o corte'
    print('guia (ja)')

for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    assert (VELHA in dados) + (NOVA['pt'] in dados) == 1, '%s: chave duplicada ou faltando' % i
    if VELHA in dados:
        dados.pop(VELHA)
        dados[NOVA['pt']] = NOVA[i]
        p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d chaves' % (i, len(dados)))
