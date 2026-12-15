# -*- coding: utf-8 -*-
"""1.1.122 -- a conferencia do APK: nome ingles na tela, apelido velho ainda dentro do APK."""
import pathlib

C = pathlib.Path('android-wca/tools/conferir_apk.py')
c = C.read_text(encoding='utf-8')
if 'apelido do aviso em portugues continua no APK' in c:
    print('conferir_apk.py (ja)')
    raise SystemExit(0)

ancora = """    confere('{notif_unread} sai do titulo e tem campo proprio',
            tem(dex, 'separarContagemDoTitulo') and tem(dex, 'notif_unread')
            and 'notif_unread' in editor and 'notif_unread' in avulsas"""
assert c.count(ancora) == 1, 'a ancora da conferencia do contador mudou'
novo = ancora + """,
            and D_CHAVE_CONTAGEM in catalogo)
    # 16/12, 19:24: o nome ensinado e' ingles, mas o apelido em portugues tem de continuar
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
                 'notif_app', 'notif_sub'))"""
c = c.replace(ancora, novo, 1)
C.write_text(c, encoding='utf-8')
print('conferir_apk.py: 2 conferencias novas')
