# -*- coding: utf-8 -*-
"""Guarda contra si mesma: a ordem das colunas do resumo (print de 12/12, 13:47) tem de doer.

    python3 tools/mutacao_resumo_ordem.py

Cada mutacao desfaz, numa copia, UMA decisao da rodada: a sequencia das colunas igual a fileira
TELAS (envios, perfis, recebimentos), o par numero+rotulo dentro de cada coluna, a traduzao do
plural ao lado do seu numero e a ordem dos tres argumentos que a Activity entrega. Se alguma
mutacao sobreviver, o test_resumo_inicial nao esta medindo nada e o script sai 1.

Roda o unittest do repositorio de verdade (tools.test_resumo_inicial, 33 casos), nao uma copia da
logica. As tres fontes mexidas sao CartaoResumo.kt, AtalhosRapidos.kt e MainActivity.kt -- todas
restauradas byte a byte no fim de cada rodada.
"""
from __future__ import annotations

import pathlib
import re
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
PASTA = RAIZ / 'app/src/main/java/com/wca/independente'
RESUMO = PASTA / 'CartaoResumo.kt'
ATALHOS = PASTA / 'AtalhosRapidos.kt'
MAIN = PASTA / 'MainActivity.kt'
ARQUIVOS = [RESUMO, ATALHOS, MAIN]
CASOS = 33

# (nome, arquivo, ancora, mutacao)
MUTACOES = [
    # --- a sequencia das colunas ----------------------------------------------------------
    ('o resumo volta a vir com perfil ativo primeiro',
     RESUMO,
     '        linha.addView(cEnvios, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))\n'
     '        linha.addView(divisor())\n'
     '        linha.addView(cPerfis, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))',
     '        linha.addView(cPerfis, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))\n'
     '        linha.addView(divisor())\n'
     '        linha.addView(cEnvios, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))'),
    ('envios e recebimentos trocam de coluna',
     RESUMO,
     '        linha.addView(cEnvios, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))',
     '        linha.addView(cRecebidos, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))'),
    ('a fileira TELAS inverte e o resumo fica para tras',
     ATALHOS,
     '            Triple("envios", R.drawable.ic_atalho_envios, "Envios"),\n'
     '            Triple("perfis", R.drawable.ic_atalho_perfis, "Perfis"),',
     '            Triple("perfis", R.drawable.ic_atalho_perfis, "Perfis"),\n'
     '            Triple("envios", R.drawable.ic_atalho_envios, "Envios"),'),
    # --- o par numero + rotulo dentro da coluna -------------------------------------------
    ('a coluna dos envios sai com o rotulo dos perfis',
     RESUMO, 'coluna(envios, rotuloEnvios)', 'coluna(envios, rotuloPerfis)'),
    ('a coluna dos perfis sai com o rotulo dos recebimentos',
     RESUMO, 'coluna(perfis, rotuloPerfis)', 'coluna(perfis, rotuloRecebidos)'),
    # --- o numero fala com o rotulo errado -------------------------------------------------
    ('o numero dos perfis recebe a conta dos envios',
     RESUMO, 'perfis.text = perfisAtivos.toString()', 'perfis.text = enviosSalvos.toString()'),
    ('o rotulo dos envios conjuga no plural dos perfis',
     RESUMO,
     'rotuloEnvios.text = s(enviosSalvos, "envio salvo", "envios salvos")',
     'rotuloEnvios.text = s(perfisAtivos, "envio salvo", "envios salvos")'),
    ('o rotulo dos recebimentos conjuga no numero dos envios',
     RESUMO,
     'rotuloRecebidos.text = s(recebidasHoje, "recebida hoje", "recebidas hoje")',
     'rotuloRecebidos.text = s(enviosSalvos, "recebida hoje", "recebidas hoje")'),
    # --- a Activity entrega na ordem errada ------------------------------------------------
    ('a Activity entrega envios no lugar de perfis',
     MAIN, 'resumoApp.atualizar(perfis, envios, recebidos)', 'resumoApp.atualizar(envios, perfis, recebidos)'),
    ('a Activity entrega recebidas no lugar de envios',
     MAIN, 'resumoApp.atualizar(perfis, envios, recebidos)', 'resumoApp.atualizar(perfis, recebidos, envios)'),
]


def guardar() -> int:
    """-1 quando a guarda quebra (mutacao pega), o numero de casos quando ela passa verde."""
    r = subprocess.run([sys.executable, '-m', 'unittest', 'tools.test_resumo_inicial'],
                       capture_output=True, text=True, cwd=str(RAIZ), timeout=600)
    if r.returncode == 0:
        m = re.search(r'Ran (\d+) tests', r.stderr + r.stdout)
        return int(m.group(1)) if m else 0
    return -1


def main() -> int:
    originais = {a: a.read_text(encoding='utf-8') for a in ARQUIVOS}
    antes = guardar()
    if antes < CASOS:
        print('FALHA: a guarda nao esta verde antes de mexer (%d casos OK de %d)' % (max(antes, 0), CASOS))
        return 1
    print('guarda limpa: %d casos OK' % antes)

    escapas = []
    for nome, arquivo, de, para in MUTACOES:
        n = originais[arquivo].count(de)
        assert n == 1, 'ancora %r nao bate 1x em %s (%dx)' % (de[:60], arquivo.name, n)
        assert para != de, 'mutacao identica em %r' % nome
        try:
            arquivo.write_text(originais[arquivo].replace(de, para, 1), encoding='utf-8')
            casos = guardar()
        finally:
            for a in ARQUIVOS:
                a.write_text(originais[a], encoding='utf-8')
        if casos < 0:
            print('  pego   %s' % nome)
        else:
            print('  VIVEU  %s (%d casos passaram)' % (nome, casos))
            escapas.append(nome)

    for a in ARQUIVOS:
        assert a.read_text(encoding='utf-8') == originais[a], '%s nao foi restaurado' % a.name
    depois = guardar()
    print('guarda restaurada: %d casos OK' % depois)
    if escapas or depois != antes:
        print('MUTACAO — %d escaparam de %d' % (len(escapas), len(MUTACOES)))
        for e in escapas:
            print('  ', e)
        return 1
    print('MUTACAO — %d/%d pegas' % (len(MUTACOES), len(MUTACOES)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
