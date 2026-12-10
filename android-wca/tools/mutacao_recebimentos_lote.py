# -*- coding: utf-8 -*-
"""A prova de que a arapuca do lote dos RECEBIMENTOS morde (mutacao).

    python3 tools/mutacao_recebimentos_lote.py        # precisa de node + jsdom

O defeito de 10/12, 19:13 ("parou de contar... arrasto e nada") nasceu de um estado que
virava true e nunca voltava: `lote.pedindo`, mais dois contadores que ninguém preenchia.
Cinco mutacoes, cada uma uma maneira plausivel de estragar de novo sem parecer que
estragou. A arapuca e' tools/test_recebimentos_lote_dom.cjs (jsdom, a pagina real).
"""
from __future__ import annotations

import json
import os
import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
PAGINA = RAIZ / 'android-wca/app/src/main/assets/receiver-eventos.html'
TELA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt'
ARAPUCA = RAIZ / 'android-wca/tools/test_recebimentos_lote_dom.cjs'

MUTACOES = [
    # 1. O defeito de 1.1.46, de volta: trava o 'pedindo' e nao solta quando o lote chega.
    ("o pedindo nao se solta", lambda f: f.write_text(
        PRISTINA.replace('lote.linhas=rows.length;lote.total=total;lote.pedindo=false',
                         'lote.linhas=rows.length;lote.total=total'), encoding='utf-8')),
    # 2. Os contadores ficam em zero: a guarda `lote.linhas>=lote.total` vira 0>=0 = true e
    #    o carregar nao acontece nunca mais (o bug inteiro, por outro caminho).
    ("os contadores nunca sao preenchidos", lambda f: f.write_text(
        PRISTINA.replace('lote.linhas=rows.length;lote.total=total;lote.pedindo=false',
                         'lote.pedindo=false'), encoding='utf-8')),
    # 3. Sem a ponte, o pedido morre travado: a tela fica em 'Carregando…' para sempre.
    ("sem ponte fica travado", lambda f: f.write_text(
        PRISTINA.replace('else{clearTimeout(fila);lote.pedindo=false;', 'else{clearTimeout(fila);'),
        encoding='utf-8')),
    # 4. O relogio de seguranca sai: se o lote nunca chegar, nada solta o botao.
    ("sem relogio de seguranca", lambda f: f.write_text(
        PRISTINA.replace('fila=setTimeout(', 'if(false)console.log('), encoding='utf-8')),
    # 5. O contador volta a sumir com a rolagem (pedido: 'devia ficar fixo la em cima').
    ("o contador solto de novo", lambda f: f.write_text(
        PRISTINA.replace('position:sticky;top:0;z-index:3;background:#091922;padding-top:.4rem', ''),
        encoding='utf-8')),
    # 6. O lote volta a ser 50 (o pedido do usuario era 200).
    ("lote de volta a 50", lambda f: f.write_text(
        TELA_PRISTINA.replace('const val LOTE = 200', 'const val LOTE = 50'), encoding='utf-8')),
]

PRISTINA = PAGINA.read_text(encoding='utf-8')
TELA_PRISTINA = TELA.read_text(encoding='utf-8')


def tem_jsdom():
    return (RAIZ / 'android-wca/tools/node_modules/jsdom').is_dir()


PIXEL = RAIZ / 'android-wca/tools/provar_contador_fixo.py'


def roda_pixel():
    """A medicao de verdade (chromium). Sem chromium aqui, a guarda de texto segura."""
    r = subprocess.run([sys.executable, str(PIXEL)], cwd=str(RAIZ / 'android-wca'),
                       capture_output=True, text=True, timeout=600,
                       env=dict(os.environ,
                                LD_LIBRARY_PATH=str(RAIZ.parent / 'libs/usr/lib/x86_64-linux-gnu')))
    return r.returncode == 0, [l.strip() for l in (r.stdout + r.stderr).splitlines() if l.strip()][-1:][0][:140]


def roda():
    r = subprocess.run(['node', str(ARAPUCA)], cwd=str(RAIZ),
                       capture_output=True, text=True, timeout=600)
    saida = (r.stdout or '') + (r.stderr or '')
    ruins = [l.strip() for l in saida.splitlines() if l.startswith('FALHA')]
    return r.returncode == 0, (ruins[0] if ruins else saida.strip().splitlines()[-1:][0] if saida.strip() else '')


def restaurar():
    PAGINA.write_text(PRISTINA, encoding='utf-8')
    TELA.write_text(TELA_PRISTINA, encoding='utf-8')


def principal() -> int:
    if shutil.which('node') is None or not tem_jsdom():
        print('pulado: node + jsdom necessarios (cd android-wca/tools && npm install)')
        return 0
    ok, cauda = roda()
    print('controle (arquivos intactos): %s' % ('PASSOU' if ok else 'FALHOU'))
    if not ok:
        print(cauda)
        return 1
    pegas = 0
    for nome, mutar in MUTACOES:
        restaurar()
        alvo = TELA if 'LOTE' in nome else PAGINA
        mutar(alvo)
        if alvo.read_text(encoding='utf-8') == (TELA_PRISTINA if alvo == TELA else PRISTINA):
            raise AssertionError('a mutacao "%s" nao mudou nada' % nome)
        passou, motivo = roda()
        if passou:
            passou, motivo = roda_pixel()
        print('  %-8s %s' % ('PEGO' if not passou else 'NAO PEGO', nome))
        print('     %s' % str(motivo)[:150])
        pegas += 0 if passou else 1
    restaurar()
    final, cauda = roda()
    total = len(MUTACOES)
    print('resultado: %d/%d mutacoes pegas | arapuca restaurada: %s' % (pegas, total, 'OK' if final else 'QUEBRADA'))
    if not final:
        print(cauda)
    return 0 if pegas == total and final else 1


if __name__ == '__main__':
    sys.exit(principal())
