# -*- coding: utf-8 -*-
"""As guardas do menu por regra morrem sob mutacao fiel (pedido de sempre: provar a guarda).

    python3 tools/mutacao_menu_regras.py

Cada mutacao refaz, numa copia, UMA decisao da rodada de 10/12 (20:30). Depois de cada uma
rodam os dois medidores de verdade -- o harness JVM (compila e executa TesteMotorFluxo) e a
guarda de fonte tools/test_menu_regras_motor.py. Mutacao que sobrevive a ambos significa que
a guarda nao mede nada: o script sai 1.
"""
from __future__ import annotations

import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]          # .../android-wca
FONTE = RAIZ / 'app/src/main/java/com/wca/independente/tarefas'
MOTOR = FONTE / 'MotorFluxo.java'
LEITOR = FONTE / 'LeitorFluxos.kt'
ARMAZENA = FONTE / 'ArmazenamentoFluxos.kt'
GERENCIA = FONTE / 'GerenciadorFluxos.kt'

MUTACOES = [
    ('o card deixa de separar os grupos (volta a lista unica)', MOTOR,
     'porRegra.computeIfAbsent(o.regra, k -> new ArrayList<>()).add(o);',
     'porRegra.computeIfAbsent("", k -> new ArrayList<>()).add(o);'),
    ('o menu perde o titulo com o nome do card', MOTOR,
     'if (!titulo.isEmpty()) b.append(\'*\')',
     'if (false && !titulo.isEmpty()) b.append(\'*\')'),
    ('a resposta volta a ter de ser unica no card inteiro', MOTOR,
     'vistos.add(o.regra + "\\u0000" + normalizar(o.resposta))',
     'vistos.add(normalizar(o.resposta))'),
    ('a decisao para de levar o nome do card', MOTOR,
     'nome=e.nome; grupos=e.grupos();',
     'nome=""; grupos=e.grupos();'),
    ('LeitorFluxos volta a descartar a regra', LEITOR,
     'o.optString("descricao",""),o.optString("regra",""))',
     'o.optString("descricao",""))'),
    ('LeitorFluxos volta a descartar o nome do card', LEITOR,
     'posicaoExpandida,e.optString("nome",""))',
     'posicaoExpandida)'),
    ('o envio volta a mandar um menu so por card', GERENCIA,
     'for (menu in next.textosMenu()) {',
     'for (menu in next.textosMenu().take(1)) {'),
    ('a validacao do salvamento perde o grupo (barraria "1" em dois menus)', ARMAZENA,
     'else "", o.optString("regra","")))',
     'else ""))'),
]


BASE = FONTE
TESTE = RAIZ / 'tools/tarefas-tests/TesteMotorFluxo.java'


def roda_jvm() -> bool:
    """True se o harness JVM passou: compila MotorFluxo e executa os casos de verdade."""
    saida = subprocess.run(['javac', '-nowarn', '-encoding', 'UTF-8', '-d', '/tmp/cls_mutacao',
                            str(BASE / 'MotorFluxo.java'), str(BASE / 'TarefaTexto.java'),
                            str(BASE / 'FiltroOrigens.java'), str(TESTE)],
                           capture_output=True, text=True)
    if saida.returncode != 0:
        return False  # nem compilou: o harness nao ficou verde, entao a mutacao foi pega
    rodou = subprocess.run(['java', '-cp', '/tmp/cls_mutacao', 'TesteMotorFluxo'],
                           capture_output=True, text=True, timeout=300)
    return rodou.returncode == 0 and 'cards do menu de atendimento' in rodou.stdout


def roda_fonte() -> bool:
    p = subprocess.run(['python3', '-m', 'unittest', 'tools.test_menu_regras_motor'],
                       cwd=str(RAIZ), capture_output=True, text=True, timeout=300)
    return p.returncode == 0


def main() -> int:
    originais = {a: a.read_text(encoding='utf-8') for a in (MOTOR, LEITOR, ARMAZENA, GERENCIA)}
    jvm, fonte = roda_jvm(), roda_fonte()
    print('limpo: JVM=%s  fonte=%s' % ('OK' if jvm else 'VERMELHO', 'OK' if fonte else 'VERMELHO'))
    if not (jvm and fonte):
        return 1

    escapas = []
    for nome, arquivo, de, para in MUTACOES:
        assert originais[arquivo].count(de) == 1, 'ancora %r bate %dx em %s' % (
            de[:40], originais[arquivo].count(de), arquivo.name)
        backup = arquivo.read_bytes()
        try:
            arquivo.write_text(originais[arquivo].replace(de, para, 1), encoding='utf-8')
            j, f = roda_jvm(), roda_fonte()
        finally:
            arquivo.write_bytes(backup)
        # pega = pelo menos um dos dois medidores ficou vermelho. os dois sao independentes:
        # o JVM nao enxerga o Kotlin, e a guarda de fonte nao enxerga o comportamento.
        if j and f:
            print('  VIVEU  %s (JVM=verde fonte=verde)' % nome)
            escapas.append(nome)
        else:
            print('  pego   %s (%s)' % (nome, ', '.join(x for x, b in (('JVM', not j), ('fonte', not f)) if b)))

    for a, texto in originais.items():
        assert a.read_text(encoding='utf-8') == texto, '%s nao foi restaurado' % a.name
    if not (roda_jvm() and roda_fonte()):
        print('FALHA: as guardas nao voltaram a verde' + ' depois de restaurar')
        return 1
    if escapas:
        print('MUTACAO — %d escaparam' % len(escapas))
        return 1
    print('MUTACAO — %d/%d pegas' % (len(MUTACOES), len(MUTACOES)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
