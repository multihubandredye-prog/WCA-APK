# -*- coding: utf-8 -*-
"""1.1.125 -- 'pagina' e' reutilizada pelos lacos abaixo (o conferir diz isso na linha 134):
a conferencia nova tem de ler a pagina do receptor numa variavel propria."""
import pathlib
C = pathlib.Path('android-wca/tools/conferir_apk.py')
c = C.read_text(encoding='utf-8')
DE = "    recebimento = pagina   # 'pagina' e' reusada pelos lacos das duas abas abaixo\n"
assert c.count(DE) == 1, 'a linha de reuso mudou'
c = c.replace(DE, DE + "    receiver_html = pagina   # nome fixo: 'pagina' muda de mao adiante\n", 1)
assert c.count("'LICENCA_VENCIDA' in pagina") == 1
c = c.replace("'LICENCA_VENCIDA' in pagina", "'LICENCA_VENCIDA' in receiver_html", 1)
C.write_text(c, encoding='utf-8')
compile(c, 'conferir_apk.py', 'exec')
print('ok')
