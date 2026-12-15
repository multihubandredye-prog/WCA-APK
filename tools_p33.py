# -*- coding: utf-8 -*-
"""1.1.119 -- a guia ganha a lista detalhada das variaveis e diz que o resumo vem ligado.

O usuario tirou a frase do cartao ("essas informacoes aqui nao sao necesarias na tela, so' na
guia") e quer a instrucao na guia "o mais detalhado possivel". Cada <li> e' um no de texto unico,
entao cada linha e' uma chave do catalogo -- e' o que o portao test_guia_ajuda cobra nos 5 idiomas.
"""
import json
import pathlib

IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
GUIA = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
DADOS = json.loads(pathlib.Path('tools_p33_dados.json').read_text(encoding='utf-8'))
passos = []

VELHA = ('Nas tarefas use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, '
         '{notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} e '
         '{notif_data_hora}. Na tarefa Flash de teste do perfil dá para escrever o título e o texto '
         'do cartão; com o texto vazio o cartão mostra a lista automática das variáveis.')

ordem = ['intro'] + ['it%d' % k for k in range(11)] + ['fecho']
NOVO_HTML = ('<p>%s</p>\n<ul>\n%s\n</ul>\n<p>%s</p>' % (
    DADOS['intro']['pt'],
    '\n'.join('<li>%s</li>' % DADOS[k]['pt'] for k in ordem[1:-1]),
    DADOS['fecho']['pt']))

g = GUIA.read_text(encoding='utf-8')
antigo_html = '<p>%s</p>' % VELHA
if antigo_html in g:
    GUIA.write_text(g.replace(antigo_html, NOVO_HTML), encoding='utf-8')
    passos.append('guia: bloco detalhado no lugar da frase do cartao')
elif NOVO_HTML in GUIA.read_text(encoding='utf-8'):
    passos.append('guia: bloco ja esta la')
else:
    raise SystemExit('a frase da guia nao bate')

# a chave do resumo: guia e catalogos dizem que ela vem LIGADA
VELHA_RESUMO = ('Ignorar o resumo do grupo: o Android junta os avisos de um mesmo chat numa linha separada, '
                'do tipo Divulgação 02, 7 novas mensagens. Essa linha muda de texto a cada mensagem, então '
                'passa em Só notificações novas e acionava o perfil uma segunda vez por conversa. Ligado, o '
                'resumo fica de fora e só as mensagens acionam.')
NOVA_RESUMO = VELHA_RESUMO.replace(
    'Ligado, o resumo fica de fora e só as mensagens acionam.',
    'Vem ligada: o resumo fica de fora e só as mensagens acionam. Desligue se você quer que a linha de '
    'resumo também acione o perfil.')
CAUDA = {
    'en': ('When on, the summary stays out and only the messages trigger.',
           'It comes on: the summary stays out and only the messages trigger. Switch it off if you want '
           'the summary line to fire the profile too.'),
    'fr': ('Activé, le récapitulatif reste dehors et seules les messages déclenchent.',
           'Elle arrive activée : le récapitulatif reste dehors et seules les messages déclenchent. '
           'Désactivez-la si vous voulez que la ligne de récapitulatif déclenche aussi le profil.'),
    'it': ('Se attivo, il riepilogo resta fuori e solo i messaggi attivano.',
           'È attivo di default: il riepilogo resta fuori e solo i messaggi attivano. Spegnilo se vuoi '
           'che anche la riga di riepilogo attivi il profilo.'),
    'ru': ('Если включено, сводка остаётся вне и запускают только сообщения.',
           'Включено по умолчанию: сводка остаётся вне и запускают только сообщения. Выключите, если '
           'хотите, чтобы строка сводки тоже запускала профиль.'),
}
g = GUIA.read_text(encoding='utf-8')
if VELHA_RESUMO in g:
    GUIA.write_text(g.replace(VELHA_RESUMO, NOVA_RESUMO), encoding='utf-8')
    passos.append('guia: resumo vem ligada')

for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    antes = len(dados)
    dados.pop(VELHA, None)
    for chave in ordem:
        dados[DADOS[chave]['pt']] = DADOS[chave][i]
    if VELHA_RESUMO in dados:
        valor = dados.pop(VELHA_RESUMO)
        if i != 'pt':
            velho, novo = CAUDA[i]
            assert velho in valor, (i, valor[-90:])
            valor = valor.replace(velho, novo)
        dados[NOVA_RESUMO] = valor
    elif NOVA_RESUMO not in dados:
        raise SystemExit('%s: a frase do resumo nao estava no catalogo' % i)
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (i, antes, len(dados)))

print('%d passos: %s' % (len(passos), ', '.join(passos)))
