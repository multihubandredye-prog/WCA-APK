# -*- coding: utf-8 -*-
"""Prova de que as guardas do PremiumOnline morde (padrão mutacao_* de sempre).

    python3 android-wca/tools/mutacao_premium_online.py

Cada mutação refaz, no arquivo real, UMA decisão do corte para a API própria de
14/12. Depois de cada uma roda tools/test_premium_online.py -- se o teste passar
mesmo com a decisão desfeita, a guarda é decorativa e o script sai 1. Nada fica
alterado: os bytes originais voltam em finally, um por um, e o arquivo é comparado
com a cópia inicial no fim.

Se existir um kotlinc acessível ($KOTLINC ou PATH), as duas mutações marcadas como
"compilação" são verificadas compilingo o arquivo de verdade -- foi assim que se
acharam, no gerenciador, a string quebrada e o ternário Java que passaram pelo
inspetor visual mas não pelo compilador.
"""
from __future__ import annotations

import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

RAIZ = pathlib.Path(__file__).resolve().parents[2]            # .../WCA-APK
ARQ = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/PremiumOnline.kt'
TESTE = 'tools/test_premium_online.py'
STUB = pathlib.Path(os.environ.get('STUB_OUT', '/tmp/stubout'))
KOTLINC = os.environ.get('KOTLINC') or shutil.which('kotlinc') or (
    '/tmp/kc/kotlinc/bin/kotlinc' if pathlib.Path('/tmp/kc/kotlinc/bin/kotlinc').exists() else None)

GUARDA_ESCRITA = 'val escritaOk = body == null || successConfirmed(data)'
TAUTOLOGIA = 'check(successConfirmed(resposta)) { "Resposta não reconhecida." }'
LEITURA = ('val leituraOk = body != null || data.opt("success")?.toString()'
           '?.lowercase() != "false"')

MUTACOES = [
    ('volta a BASE para o servidor antigo',
     f'private const val BASE = "https://wca-apk-api.vercel.app"',
     'private const val BASE = "https://wca-api-three-alpha.vercel.app"'),
    ('regra de escrita volta a ser optBoolean(..., true)',
     GUARDA_ESCRITA, 'val escritaOk = data.optBoolean("success", true)'),
    ('helper passa a aceitar resposta sem success',
     '        else -> false\n    }', '        else -> true\n    }'),
    ('tautologia do history volta',
     TAUTOLOGIA,
     'check(resposta.optString("success").equals("true", true) || resposta.optBoolean("success", true)) { "Resposta não reconhecida." }'),
    ('consulta passa a rejeitar tudo',
     LEITURA, 'val leituraOk = false'),
    ('aplicativo passa a carregar a chave de administrador',
     '        val connection = URL(BASE + path).openConnection() as HttpURLConnection',
     '        val connection = URL(BASE + path).openConnection() as HttpURLConnection\n'
     '        connection.setRequestProperty("x-admin-key", "XtKuZe8F")'),
    ('BASE vira http (texto puro)',
     'private const val BASE = "https://wca-apk-api.vercel.app"',
     'private const val BASE = "http://wca-apk-api.vercel.app"'),
]

# mutações que só o compilador vê (a classe de erro que o CI pegou no gerenciador)
DE_COMPILACAO = [
    ('string Kotlin quebrada no meio', '.take(200) }', '.take(200) }\n            val x = "aberta\n'),
    ('ternário Java em arquivo Kotlin', GUARDA_ESCRITA,
     'val escritaOk = (body == null) ? true : successConfirmed(data)'),
]


def roda_teste() -> bool:
    r = subprocess.run([sys.executable, '-m', 'unittest', TESTE, '-q'],
                       cwd=RAIZ / 'android-wca', capture_output=True, text=True)
    return r.returncode == 0


def compila(caminho: pathlib.Path) -> bool:
    saida = pathlib.Path(tempfile.mkdtemp())
    r = subprocess.run([KOTLINC, '-nowarn', '-cp', str(STUB), '-d', str(saida), str(caminho)],
                       capture_output=True, text=True)
    shutil.rmtree(saida, ignore_errors=True)
    return r.returncode == 0 and 'error:' not in r.stderr


def main() -> int:
    originais = ARQ.read_bytes()
    pegas = 0
    faltam = []
    try:
        for nome, velho, novo in MUTACOES:
            texto = originais.decode('utf-8')
            if texto.count(velho) != 1:
                faltam.append(f'{nome} (âncora aparece {texto.count(velho)}x)')
                continue
            ARQ.write_text(texto.replace(velho, novo), encoding='utf-8')
            if roda_teste():
                faltam.append(nome)
                print(f'  SOBREVIVEU  {nome}')
            else:
                pegas += 1
                print(f'  pego        {nome}')
            ARQ.write_bytes(originais)
    finally:
        ARQ.write_bytes(originais)

    if KOTLINC and STUB.exists():
        for nome, velho, novo in DE_COMPILACAO:
            texto = originais.decode('utf-8')
            if texto.count(velho) != 1:
                faltam.append(f'{nome} (âncora)')
                continue
            copio = pathlib.Path(tempfile.mkdtemp()) / 'PremiumOnline.kt'
            copio.write_text(texto.replace(velho, novo), encoding='utf-8')
            if compila(copio):
                faltam.append(nome)
                print(f'  SOBREVIVEU  {nome}')
            else:
                pegas += 1
                print(f'  pego        {nome}  (compilação)')
            copio.unlink(missing_ok=True)
    else:
        print('  (sem kotlinc: as 2 mutações de compilação não rodaram -- '
              'exporte KOTLINC e STUB_OUT para elas)')

    restaurado = ARQ.read_bytes() == originais
    print(f'\n{pegas} pegas / {len(MUTACOES) + len(DE_COMPILACAO)} mutações · '
          f'arquivo restaurado byte a byte: {restaurado}')
    if faltam:
        print('guardas cegas:', *faltam, sep='\n  - ')
    return 0 if (restaurado and not faltam) else 1


if __name__ == '__main__':
    raise SystemExit(main())
