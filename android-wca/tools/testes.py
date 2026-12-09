#!/usr/bin/env python3
"""Roda os testes do aplicativo.

Uso:
    python3 tools/testes.py            # roda tudo o que o ambiente permite
    python3 tools/testes.py --listar   # mostra os arquivos de teste

Grupo que depende de ferramenta externa é pulado (não falha):
  Python  — sempre roda (41 arquivos)
  Java    — precisa de JDK; o interpretador de eventos precisa também de json.jar
  DOM     — precisa de jsdom (`npm install` dentro de android-wca/tools)
"""
import json
import pathlib
import shutil
import subprocess
import sys
import unittest

TOOLS = pathlib.Path(__file__).resolve().parent
PROJETO = TOOLS.parent


def tem_jsdom():
    return (TOOLS / "node_modules" / "jsdom").is_dir()


def listar():
    py = sorted(p.name for p in TOOLS.glob("test_*.py"))
    dom = sorted(p.name for p in TOOLS.glob("test_*_dom.cjs"))
    java = sorted(p.name for p in (TOOLS / "tarefas-tests").glob("*.java")) + \
           sorted(p.name for p in (TOOLS / "receiver-tests").glob("*.java"))
    print(f"Python ({len(py)} arquivos — sempre rodam)")
    for n in py:
        print("  ", n)
    print(f"\nJava ({len(java)} arquivos de teste — rodam com JDK)")
    print(f"\nDOM ({len(dom)} arquivos — precisam de jsdom)")
    if not tem_jsdom():
        print("  (instale com: cd android-wca/tools && npm install)")


def main():
    if "--listar" in sys.argv:
        return listar()
    codigo = 0
    print(f"[Python] {len(list(TOOLS.glob('test_*.py')))} arquivos")
    r = subprocess.run([sys.executable, "-m", "unittest", "discover", "-s", str(TOOLS), "-p", "test_*.py"],
                       cwd=PROJETO)
    codigo = codigo or r.returncode

    if shutil.which("node") is None:
        print("[DOM] pulado: node não está instalado")
    elif not tem_jsdom():
        print("[DOM] pulado: jsdom ausente (cd android-wca/tools && npm install)")
    else:
        arquivos = sorted(TOOLS.glob("test_*_dom.cjs"))
        print(f"[DOM] {len(arquivos)} arquivos")
        # os testes .cjs abrem "android-wca/app/src/main/...": o curriculo deles e' a
        # raiz do repositorio, nao a pasta do projeto Android (era assim que todos
        # falhavam quando o jsdom existia).
        raiz = PROJETO.parent
        for arq in arquivos:
            r = subprocess.run(["node", str(arq)], cwd=raiz)
            if r.returncode:
                print(f"  falhou: {arq.name}")
                codigo = codigo or r.returncode

    if shutil.which("javac") is None:
        print("[Java] pulado: JDK não está instalado (os testes Java rodam junto do Python)")
    return codigo


if __name__ == "__main__":
    sys.exit(main())
