# -*- coding: utf-8 -*-
"""1.1.121 -- a janela de 900 caracteres do mapa nao cobria mais a ultima variavel."""
import pathlib

p = pathlib.Path('android-wca/tools/test_notificacao_ocorrencia.py')
s = p.read_text(encoding='utf-8')
de = "        mapa = APP[APP.index('val VARIAVEIS'):APP.index('val VARIAVEIS') + 900]"
para = """        # a janela tem de cobrir o mapa inteiro: com {notif_nao_lidas} (16/12, 18:43) e o
        # comentario que explica de onde ela vem, o notif_hora caiu fora dos 900 de antes
        inicio = APP.index('val VARIAVEIS')
        mapa = APP[inicio:APP.index('\\n    )', inicio) + 6]"""
if para in s:
    print('tools_p47 (ja)')
else:
    assert s.count(de) == 1, s.count(de)
    p.write_text(s.replace(de, para), encoding='utf-8')
    print('guarda do mapa passou a ler o mapa inteiro')
