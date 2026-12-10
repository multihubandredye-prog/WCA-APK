# -*- coding: utf-8 -*-
"""Prova de que as guardas de tools/test_layout_variaveis.py mordem.

Cada mutacao refaz um erro que estava na tela do usuario em 10/12, 15:46: botao colado na
caixa, pill quadrado, botao menor que os vizinhos, dica sem texto, teclado aberto ao nascer
a janela, max-height ignorando o teclado, cabecalho esmagado, X invisivel, scroll que
empurrava a pagina, cor solta na paleta, janela fora da lista do teclado, dica sem traduCao.

A mutacao e' aplicada ao arquivo, a suíte roda em subprocesso e o arquivo volta ao estado
original. A corrida de controle (arquivo intacto) precisa passar: sem ela o harness pode
reportar "pego" falso -- foi o erro da primeira versao do harness do changelog.

Uso:  python3 tools/mutacao_layout_variaveis.py
"""
from __future__ import annotations

import pathlib
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / "app/src/main/assets/tarefas-editor.html"
IDIOMAS = {i: RAIZ / "app/src/main/assets/idiomas" / ("%s.json" % i) for i in ("pt", "en", "fr", "it", "ru")}
CHAVE = "Toque para inserir no texto"

PRISTINA = {"editor": EDITOR.read_text(encoding="utf-8"),
            "idiomas": {i: c.read_text(encoding="utf-8") for i, c in IDIOMAS.items()}}


def troca(texto, antes, depois):
    if texto.count(antes) != 1:
        raise AssertionError("ancora nao e' unica (%d): %r" % (texto.count(antes), antes[:60]))
    return texto.replace(antes, depois)


def cortar(texto, alvo):
    if alvo not in texto:
        raise AssertionError("ancora ausente: %r" % alvo[:60])
    return texto.replace(alvo, "")


MUTACOES = [
    ("botao colado na caixa de novo", lambda t: troca(
        t, "margin:1.2rem 0 .9rem;padding:0 .2rem;min-width:0}", "margin:.2rem 0 0;padding:0 .2rem;min-width:0}")),
    ("pill virou retangulo", lambda t: troca(
        t, "border:.14rem solid #3f7d8c;border-radius:100rem;background:#103542",
        "border:.14rem solid #3f7d8c;border-radius:.7rem;background:#103542")),
    ("botao menor que os vizinhos", lambda t: troca(
        t, "font-weight:700;font-size:1.5rem;letter-spacing:.03em",
        "font-weight:700;font-size:.9rem;letter-spacing:.03em")),
    ("padding do pill encolhido", lambda t: troca(t, "padding:.62rem 1.6rem;", "padding:.3rem .5rem;")),
    ("dica fora da linha", lambda t: troca(
        t, "linha.append(el('span',tr('Toque para inserir no texto'),'var-dica'),abrir);", "linha.append(abrir);")),
    ("teclado aberto ao nascer a janela", lambda t: troca(
        t, "animarEntrada(fundo,'janela');\n filtrar();",
        "animarEntrada(fundo,'janela');\n if(busca.focus)busca.focus();\n filtrar();")),
    ("max-height ignorando o teclado", lambda t: troca(
        t, ".var-dialog{width:min(100%,72rem);max-width:96vw;max-height:calc(var(--wca-vv,100vh) - 1.2rem)",
        ".var-dialog{width:min(100%,72rem);max-width:96vw;max-height:92vh")),
    ("cabecalho esmagado pelo corpo", lambda t: troca(
        t, ".var-head{display:flex;align-items:center;gap:1rem;margin:0 0 .8rem;flex:0 0 auto}",
        ".var-head{display:flex;align-items:center;gap:1rem;margin:0 0 .8rem}")),
    ("X do fechar invisivel", lambda t: cortar(
        t, ".var-fechar svg{width:2.6rem;height:2.6rem;fill:none;stroke:#dffaf9;"
           "stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}")),
    ("scroll empurrando a pagina atras", lambda t: troca(
        t, "   manterCampoVisivel(ativo,no);",
        "   try{ativo.scrollIntoView({block:'center'})}catch(erro){}")),
    ("cor solta na paleta do app", lambda t: troca(
        t, "border-radius:100rem;background:#103542;color:#dffaf9",
        "border-radius:100rem;background:#12ab34;color:#dffaf9")),
    ("janela fora da lista do teclado", lambda t: troca(t, ".salvos-overlay,.var-overlay';", ".salvos-overlay';")),
    ("dica sem traducao nos cinco idiomas", None),
]


def roda_suite():
    # unittest escreve em stderr: sem juntar, a saida vinha vazia e o harness quebrava.
    r = subprocess.run([sys.executable, "tools/test_layout_variaveis.py"], cwd=str(RAIZ),
                       stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    saida = (r.stdout or '') + (r.stderr or '')
    return r.returncode == 0, saida[-2500:]


def restaurar():
    EDITOR.write_text(PRISTINA["editor"], encoding="utf-8")
    for idioma, caminho in IDIOMAS.items():
        caminho.write_text(PRISTINA["idiomas"][idioma], encoding="utf-8")


def principal():
    ok, saida = roda_suite()
    print("controle (arquivos intactos): %s" % ("PASSOU" if ok else "FALHOU"))
    if not ok:
        print(saida)
        print("harness inutil: a suite nao passa sem nenhuma mutacao")
        sys.exit(1)

    pegas = 0
    for nome, mutar in MUTACOES:
        restaurar()
        if mutar is None:
            for idioma, caminho in IDIOMAS.items():
                linhas = [l for l in PRISTINA["idiomas"][idioma].split("\n")
                          if not l.lstrip().startswith('"%s"' % CHAVE)]
                if len(linhas) >= len(PRISTINA["idiomas"][idioma].split("\n")):
                    raise AssertionError("a chave nao foi encontrada em %s.json" % idioma)
                caminho.write_text("\n".join(linhas), encoding="utf-8")
        else:
            EDITOR.write_text(mutar(PRISTINA["editor"]), encoding="utf-8")
        passou, saida = roda_suite()
        print("  %-8s %s" % ("PEGO" if not passou else "NAO PEGO", nome))
        if passou:
            caudas = [l for l in saida.splitlines() if l.strip()]
            print("     a suite continuou verde: %s" % (caudas[-1] if caudas else "sem saida"))
        else:
            motivo = [l for l in saida.splitlines() if l.startswith("AssertionError") or "Error:" in l]
            caudas = [l for l in saida.splitlines() if l.strip()]
            print("     %s" % (motivo[-1][:150] if motivo else (caudas[-1] if caudas else "sem saida")))
        pegas += 0 if passou else 1

    restaurar()
    final, saida = roda_suite()
    print("resultado: %d/%d mutacoes pegas | suíte restaurada: %s"
          % (pegas, len(MUTACOES), "OK" if final else "QUEBRADA"))
    if not final:
        print(saida)
    sys.exit(0 if pegas == len(MUTACOES) and final else 1)


if __name__ == "__main__":
    try:
        principal()
    finally:
        # morrer no meio nao pode deixar o arquivo mutado no disco: foi assim que a
        # primeira corrida do harness apareceu "FALHOU" no controle.
        restaurar()
