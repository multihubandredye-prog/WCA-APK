# -*- coding: utf-8 -*-
"""1.1.122 -- o nome das variaveis do aviso passa a ser ingles, como no resto do app.

16/12, 19:24, print da janela VARIÁVEIS DO AVISO: "as variaveis estao em portugues, voce deveria
ter deixado todas em ingles ... nada no projeto para ficar essa questao em portugues ... as
variaveis elas sao fixas, mas so' que em ingles". O resto do aplicativo ja segue essa regra --
{time}, {date}, {caption}, {group_name} -- com o nome traduzido ao lado e o apelido em portugues
continuando valido (VariaveisEvento.apelido). Aqui e' a mesma decisao, para o grupo do aviso.
"""
import pathlib

RENOME = [
    ('notif_data_hora', 'notif_datetime'),
    ('notif_nao_lidas', 'notif_unread'),
    ('notif_categoria', 'notif_category'),
    ('notif_pacote', 'notif_package'),
    ('notif_titulo', 'notif_title'),
    ('notif_texto', 'notif_text'),
    ('notif_grupo', 'notif_group'),
    ('notif_linhas', 'notif_lines'),
    ('notif_hora', 'notif_time'),
    ('notif_data', 'notif_date'),
]

alvos = []
for pasta in ('android-wca/app/src/main/assets', 'android-wca/app/src/main/assets/idiomas',
              'android-wca/app/src/main/java', 'android-wca/tools', 'android-wca/tools/tarefas-tests',
              'resources'):
    for p in sorted(pathlib.Path(pasta).rglob('*')):
        if p.is_file() and p.suffix in ('.html', '.json', '.kt', '.java', '.py', '.cjs', '.txt'):
            alvos.append(p)

tocados = 0
for p in alvos:
    s = p.read_text(encoding='utf-8')
    d = s
    for velho, novo in RENOME:
        d = d.replace(velho, novo)
    if d != s:
        p.write_text(d, encoding='utf-8')
        tocados += 1
print('%d arquivos reescritos de %d olhados' % (tocados, len(alvos)))

# ---- o kotlin: nome em ingles manda, nome antigo continua valendo como apelido
KOT = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt')
k = KOT.read_text(encoding='utf-8')
doc = "    /** As variáveis que a pessoa escreve na tarefa: {notif_title}, {notif_app}... */"
assert doc in k, 'o comentario do mapa nao bate depois da troca'
ANTIGAS = doc + '''
    /**
     * Os nomes em portugues que foram os unicos ate o 1.1.121.
     *
     * O nome canonico agora e' ingles, como em todo o resto do aplicativo ({time}, {date},
     * {caption}, {group_name}), mas cartao escrito antes disso nao pode virar texto literal na
     * tela: {notif_titulo} continua trocando, do mesmo jeito que {hora} e {data} continuam
     * valendo ao lado de {time} e {date} em VariaveisEvento.apelido. Ficam aqui, e nao na
     * janela nem na guia -- a pessoa so' ve o nome ingles.
     */
    private val ANTIGAS = mapOf(
        "notif_pacote" to "package", "notif_titulo" to "title", "notif_texto" to "text",
        "notif_linhas" to "lines", "notif_categoria" to "category", "notif_grupo" to "group",
        "notif_nao_lidas" to "unread", "notif_hora" to "time", "notif_data" to "date",
        "notif_data_hora" to "datetime",
    )
'''
k = k.replace(doc, ANTIGAS, 1)
fim = '"notif_time" to "hora", "notif_date" to "data", "notif_datetime" to "data_hora",\n    )'
assert k.count(fim) == 1, 'o fim do mapa nao bate'
k = k.replace(fim, '"notif_time" to "hora", "notif_date" to "data", "notif_datetime" to "data_hora",\n    ) + ANTIGAS', 1)
KOT.write_text(k, encoding='utf-8')
print('NotificacoesApp.kt: ANTIGAS entra no mapa como apelido')
