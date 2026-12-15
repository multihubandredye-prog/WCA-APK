# -*- coding: utf-8 -*-
"""1.1.122 -- conserto do bloco que o p52 emendou torto em conferir_apk.py."""
import pathlib

C = pathlib.Path('android-wca/tools/conferir_apk.py')
c = C.read_text(encoding='utf-8')
INI = "    confere('{notif_unread} sai do titulo e tem campo proprio',"
FIM = "            and D_CHAVE_CONTAGEM in ajuda and D_CHAVE_CONTAGEM in catalogo['pt'])\n"
i = c.index(INI)
j = c.index(FIM, i) + len(FIM)
BLOCO = """    confere('{notif_unread} sai do titulo e tem campo proprio',
            tem(dex, 'separarContagemDoTitulo') and tem(dex, 'notif_unread')
            and 'notif_unread' in editor and 'notif_unread' in avulsas
            and D_CHAVE_CONTAGEM in ajuda and D_CHAVE_CONTAGEM in catalogo['pt'])
    # 16/12, 19:24, print da janela: "as variaveis estao em portugues, voce deveria ter deixado
    # todas em ingles". O nome ensinado e' ingles, mas o apelido em portugues tem de continuar
    # dentro do APK -- cartao escrito antes nao pode virar texto literal na tela do celular.
    confere('o apelido do aviso em portugues continua no APK',
            all(tem(dex, n) for n in ('notif_titulo', 'notif_texto', 'notif_pacote', 'notif_grupo',
                                      'notif_nao_lidas', 'notif_data_hora'))
            and 'notif_titulo' not in editor and 'notif_titulo' not in avulsas
            and 'notif_data_hora' not in ajuda)
    confere('a janela ensina somente o nome ingles',
            all(("['%s'," % n) in editor for n in
                ('notif_package', 'notif_title', 'notif_text', 'notif_lines', 'notif_category',
                 'notif_group', 'notif_unread', 'notif_time', 'notif_date', 'notif_datetime',
                 'notif_app', 'notif_sub')))
"""
c = c[:i] + BLOCO + c[j:]
C.write_text(c, encoding='utf-8')
compile(c, 'conferir_apk.py', 'exec')
print('conferir_apk.py consertado e compila')
