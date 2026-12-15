# -*- coding: utf-8 -*-
"""1.1.122 -- a guarda do nome ingles, e a nota do changelog nos cinco idiomas."""
import json
import pathlib

NOTA = {
 'pt': ('Os nomes das variáveis do aviso passaram a ser inglês, como todo o resto do aplicativo: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, '
        '{notif_group}, {notif_unread}, {notif_time}, {notif_date} e {notif_datetime} — {notif_app} '
        'e {notif_sub} já eram. Os rótulos ao lado continuam traduzidos nos cinco idiomas, e um '
        'cartão escrito antes com {notif_titulo} ou {notif_texto} continua trocando: o nome antigo '
        'ficou valendo como apelido, igual a {hora} e {data} ao lado de {time} e {date}.'),
 'en': ('The names of the alert variables are now English, like the rest of the app: {notif_package}, '
        '{notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, {notif_unread}, '
        '{notif_time}, {notif_date} and {notif_datetime} — {notif_app} and {notif_sub} already were. '
        'The labels beside them stay translated in the five languages, and a card written before with '
        '{notif_titulo} or {notif_texto} still swaps: the old name keeps working as an alias, the way '
        '{hora} and {data} do beside {time} and {date}.'),
 'fr': ('Les noms des variables de l’avis passent à l’anglais, comme tout le reste de l’application : '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} et {notif_datetime} — {notif_app} et {notif_sub} '
        'l’étaient déjà. Les libellés à côté restent traduits dans les cinq langues, et une carte '
        'écrite avant avec {notif_titulo} ou {notif_texto} s’échange toujours : l’ancien nom vaut comme '
        'surnom, comme {hora} et {data} à côté de {time} et {date}.'),
 'it': ('I nomi delle variabili dell’avviso sono ora in inglese, come tutto il resto dell’applicazione: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} e {notif_datetime} — {notif_app} e {notif_sub} lo '
        'erano già. Le etichette accanto restano tradotte nei cinque idiomi, e un cartao scritto prima '
        'con {notif_titulo} o {notif_texto} continua a girare: il nome vecchio vale come soprannome, '
        'come {hora} e {data} accanto a {time} e {date}.'),
 'ru': ('Названия переменных уведомления теперь английские, как всё остальное в приложении: '
        '{notif_package}, {notif_title}, {notif_text}, {notif_lines}, {notif_category}, {notif_group}, '
        '{notif_unread}, {notif_time}, {notif_date} и {notif_datetime} — {notif_app} и {notif_sub} '
        'такими уже были. Надписи рядом остаются переведёнными на пять языков, а карточка, написанная '
        'раньше с {notif_titulo} или {notif_texto}, всё равно подставляется: старое имя действует как '
        'прозвище, так же как {hora} и {data} рядом с {time} и {date}.'),
}
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
passos = []

for i in IDIOMAS:
    p = pathlib.Path('android-wca/app/src/main/assets/idiomas/%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    if NOTA['pt'] not in dados:
        dados[NOTA['pt']] = NOTA[i]
        p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d chaves' % (i, len(dados)))

CL = pathlib.Path('resources/changelog.txt')
c = CL.read_text(encoding='utf-8')
if NOTA['pt'] not in c:
    linhas = c.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    linhas.insert(1, '➪ ' + NOTA['pt'])
    CL.write_text('\n'.join(linhas), encoding='utf-8')
    passos.append('changelog: nota do nome ingles')
else:
    passos.append('changelog (ja)')

T = pathlib.Path('android-wca/tools/test_propriedades_perfil.py')
t = T.read_text(encoding='utf-8')
GUARDA = '''    def test_os_nomes_das_variaveis_do_aviso_sao_de_ingles(self):
        # 16/12, 19:24, print da janela VARIÁVEIS DO AVISO: "as variaveis estao em portugues, voce
        # deveria ter deixado todas em ingles ... elas sao fixas, mas so' em ingles". O resto do
        # aplicativo ja seguia a regra ({time}, {date}, {caption}, {group_name}): nome em ingles,
        # rotulo traduzido, e o nome em portugues continua valendo como apelido na troca.
        antigos = {'notif_pacote': 'notif_package', 'notif_titulo': 'notif_title',
                   'notif_texto': 'notif_text', 'notif_linhas': 'notif_lines',
                   'notif_categoria': 'notif_category', 'notif_grupo': 'notif_group',
                   'notif_nao_lidas': 'notif_unread', 'notif_hora': 'notif_time',
                   'notif_data': 'notif_date', 'notif_data_hora': 'notif_datetime'}
        telas = EDITOR + AVULSAS + AJUDA + '\\n'.join(
            (IDIOMAS / ('%s.json' % i)).read_text(encoding='utf-8') for i in ('pt', 'en', 'fr', 'it', 'ru'))
        for velho in antigos:
            self.assertNotIn(velho, telas, 'a tela voltou a ensinar %s' % velho)
        for novo in antigos.values():
            self.assertIn("['%s'," % novo, EDITOR, 'faltou o azulejo %s' % novo)
            self.assertIn('<li>{%s}:' % novo, AJUDA, 'a guia nao descreve %s' % novo)
            self.assertIn('"%s" to ' % novo, APP, '%s nao existe no trocacao do Android' % novo)
        for nome in ('notif_app', 'notif_sub'):
            self.assertIn("['%s'," % nome, EDITOR, 'faltou o azulejo %s' % nome)
        # o nome antigo nao desaparece: cartao escrito antes nao pode virar texto literal
        for velho, novo in antigos.items():
            self.assertIn('"%s" to ' % velho, APP,
                          'quem escreveu {%s} no cartao viu a chave literal na tela' % velho)
        # e os apelidos vao para o mesmo campo da variavel nova
        campos = re.findall(r'"(notif_[a-z_]+)" to "(\\w+)"', APP)
        pares = dict(campos)
        for velho, novo in antigos.items():
            self.assertEqual(pares.get(novo), pares.get(velho),
                             '%s e %s apontam para campos diferentes' % (velho, novo))

'''
alvo = '    def test_as_variaveis_moram_na_guia_e_nao_na_tela(self):'
if 'test_os_nomes_das_variaveis_do_aviso_sao_de_ingles' in t:
    passos.append('test_propriedades_perfil (ja)')
else:
    assert t.count(alvo) == 1, 'a ancora do teste da guia mudou'
    if 'import re' not in t.split('\n\n')[0]:
        t = t.replace('import unittest', 'import re\nimport unittest', 1)
    T.write_text(t.replace(alvo, GUARDA + alvo, 1), encoding='utf-8')
    passos.append('test_propriedades_perfil: guarda do nome ingles')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
