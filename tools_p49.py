# -*- coding: utf-8 -*-
"""1.1.122 -- limpeza do bloco triplicado e os apelidos apontando para o campo certo."""
import pathlib

KOT = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas/NotificacoesApp.kt')
k = KOT.read_text(encoding='utf-8')

BLOCO = ('        // 16/12, 18:43, print do cartao: "a variavel ta mostrando tambem as mensagens nao lidas,\n'
         '        // seria melhor colocar uma variavel separada para isso". O contador que o WhatsApp escreve\n'
         '        // dentro do titulo saiu do titulo e passou a ter nome proprio.\n'
         '        "notif_unread" to "nao_lidas",\n')
n = k.count(BLOCO)
if n > 1:
    k = k.replace(BLOCO * n, BLOCO, 1)
    assert k.count(BLOCO) == 1, 'o bloco ainda aparece %d vezes' % k.count(BLOCO)
    print('bloco do {notif_unread} tinha %d copias, ficou uma' % n)

# ANTIGAS aponta para o CAMPO interno, que continua com o nome de sempre (pacote, titulo, ...)
antigo = '''    private val ANTIGAS = mapOf(
        "notif_pacote" to "package", "notif_titulo" to "title", "notif_texto" to "text",
        "notif_linhas" to "lines", "notif_categoria" to "category", "notif_grupo" to "group",
        "notif_nao_lidas" to "unread", "notif_hora" to "time", "notif_data" to "date",
        "notif_data_hora" to "datetime",
    )'''
novo = '''    private val ANTIGAS = mapOf(
        "notif_pacote" to "pacote", "notif_titulo" to "titulo", "notif_texto" to "texto",
        "notif_linhas" to "linhas", "notif_categoria" to "categoria", "notif_grupo" to "grupo",
        "notif_nao_lidas" to "nao_lidas", "notif_hora" to "hora", "notif_data" to "data",
        "notif_data_hora" to "data_hora",
    )'''
if antigo in k:
    k = k.replace(antigo, novo, 1)
    print('ANTIGAS corrigida para os campos internos')
else:
    assert novo in k, 'nem a ANTIGAS velha nem a nova estao no arquivo'
    print('ANTIGAS (ja)')
KOT.write_text(k, encoding='utf-8')

# tools_p44: a troca do mapa nao era idempotente (a ancora velha continuava dentro da nova)
P = pathlib.Path('tools_p44.py')
p = P.read_text(encoding='utf-8')
de = """for de, para in trocas:
    if de in k:
        k = k.replace(de, para, 1)
    elif para in k:
        continue
    else:
        raise SystemExit('ancara do kotlin nao bate: %r' % de[:50])"""
para = """for de, para in trocas:
    # a ancora nova tem de ser testada primeiro: em duas das quatro trocas o texto velho
    # continua dentro do novo, e a pasada repetida duplicava o bloco (16/12, 19:2x)
    if para in k and de not in k:
        continue
    elif de in k:
        k = k.replace(de, para, 1)
    else:
        raise SystemExit('ancara do kotlin nao bate: %r' % de[:50])"""
assert p.count(de) == 1, 'a guarda de idempotencia do p44 mudou'
P.write_text(p.replace(de, para, 1), encoding='utf-8')
print('tools_p44.py: idempotencia corrigida')
