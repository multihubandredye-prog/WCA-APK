# -*- coding: utf-8 -*-
"""1.1.125 -- o conferir ja lia a pagina do receptor: a variavel e' 'pagina', nao 'receiver_html'."""
import pathlib
C = pathlib.Path('android-wca/tools/conferir_apk.py')
c = C.read_text(encoding='utf-8')
DE = "'LICENCA_VENCIDA' in receiver_html"
assert c.count(DE) == 1, 'a ancora nao bate'
c = c.replace(DE, "'LICENCA_VENCIDA' in pagina", 1)
C.write_text(c, encoding='utf-8')
compile(c, 'conferir_apk.py', 'exec')
print('conferir_apk.py: variavel corrigida (pagina, lida na linha 133)')
