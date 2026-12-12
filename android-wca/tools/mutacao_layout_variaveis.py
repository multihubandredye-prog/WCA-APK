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

import os
import pathlib
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / "app/src/main/assets/tarefas-editor.html"
FLUXOS = RAIZ / "app/src/main/java/com/wca/independente/tarefas/GerenciadorFluxos.kt"
IDIOMAS = {i: RAIZ / "app/src/main/assets/idiomas" / ("%s.json" % i) for i in ("pt", "en", "fr", "it", "ru")}
CHAVE = "Toque para inserir no texto"

PRISTINA = {"editor": EDITOR.read_text(encoding="utf-8"),
            "fluxos": FLUXOS.read_text(encoding="utf-8"),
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
        t, "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:100rem;background:#103542",
        "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:.7rem;background:#103542")),
    ("botao menor que os vizinhos", lambda t: troca(
        t, "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:100rem;background:#103542;color:#dffaf9;font-weight:700;font-size:1.5rem",
        "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:100rem;background:#103542;color:#dffaf9;font-weight:700;font-size:.9rem")),
    ("padding do pill encolhido", lambda t: troca(t, "padding:.62rem 1.6rem;", "padding:.3rem .5rem;")),
    ("dica fora da linha", lambda t: troca(
        t, "linha.append(el('span',tr('Toque para inserir no texto'),'var-dica'),abrir);", "linha.append(abrir);")),
    ("teclado aberto ao nascer a janela", lambda t: troca(
        # 1.1.95: abrir a janela passou a escolher a aba antes de filtrar; a ancora acompanha.
        t, "animarEntrada(fundo,'janela');\n mostrarAba(abaAberta);\n filtrar();",
        "animarEntrada(fundo,'janela');\n if(busca.focus)busca.focus();\n mostrarAba(abaAberta);\n filtrar();")),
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
        t, "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:100rem;background:#103542;color:#dffaf9",
        "padding:.62rem 1.6rem;border:.14rem solid #3f7d8c;border-radius:100rem;background:#12ab34;color:#dffaf9")),
    ("janela fora da lista do teclado", lambda t: troca(t, ".salvos-overlay,.var-overlay';", ".salvos-overlay';")),
    ("dica sem traducao nos cinco idiomas", None),
    # 10/12, 16:22: a chave longa saia do cartao, o titulo nascia na moldura e a busca
    # parava no meio; 16:30: o voltar ignorava a janela de variaveis.
    ("grade estreita de novo", lambda t: troca(t, "minmax(26rem,1fr)", "minmax(20rem,1fr)"), None),
    ("chave sem quebra dentro do cartao", lambda t: troca(
        t, ".var-item strong,.var-item code{max-width:100%;overflow-wrap:anywhere;word-break:break-word}",
        ".var-item strong,.var-item code{max-width:100%}"), None),
    ("cartao sem min-width", lambda t: troca(
        t, "align-items:flex-start;gap:.2rem;min-width:0;margin:0;", "align-items:flex-start;gap:.2rem;margin:0;"), None),
    ("titulo desalinhado do texto do cartao", lambda t: troca(
        t, "padding-bottom:.3rem;padding-left:1.14rem}", "padding-bottom:.3rem;padding-left:.94rem}"), None),
    ("busca quebra no HTMLCollection", lambda t: troca(
        t, "![...s.grade.children].some(x=>!x.hidden)", "!s.grade.children.some(x=>!x.hidden)"), None),
    ("cor do apelido fora da paleta do app", lambda t: troca(
        t, ".var-alias{font-size:1.18rem;color:#a9c5c9;", ".var-alias{font-size:1.18rem;color:#7d97a0;"), None),
    ("apelido inventado que o motor nao conhece", lambda t: troca(
        t, "['sender_name','name','nome','sender','autor','contato']", "['sender_name','name','inventado_xyz']"),
        "tools/test_apelidos_variaveis.py"),
    ("cartao do name sem linha de apelidos", lambda t: troca(
        t, "['sender_name','name','nome','sender','autor','contato'],\n ", ""), "tools/test_apelidos_variaveis.py"),
    ("voltar ignora a janela de variaveis", lambda t: troca(
        t, ".remove-overlay,.var-overlay,.image-view-overlay", ".remove-overlay,.image-view-overlay"),
        "tools/test_variaveis_evento.py"),
    ("voltar pega o de baixo no empate de z-index", lambda t: troca(
        t, "if(nota>=z){topo=no;z=nota}", "if(nota>z){topo=no;z=nota}"), "tools/test_variaveis_evento.py"),
    # 10/12, 16:35: o botao de variaveis invadiu o cartao do Flash e o alvo do painel
    # era por exclusao (pegava campo numerico e radio de cor).
    ("flash voltou a ganhar o botao de variaveis", lambda t: cortar(t, "box.dataset.semVariaveis='1';"),
     "tools/test_variaveis_evento.py"),
    ("alvo do painel por exclusao de novo", lambda t: troca(
        # 1.1.95: a janela ganhou campo de busca (type=search) dentro do cartao, entao o seletor
        # do alvo exclui a busca -- a mutacao continua quebrando isso de proposito.
        t, "'textarea,input[type=text],input:not([type]):not([type=search])'",
        "'textarea,input:not([type=checkbox]):not([type=number]):not([type=button])'"),
     "tools/test_variaveis_evento.py"),
    # 10/12, 18:05 -- "quando eu clicar em uma variável ela é adicionada na caixa de
    # texto e a tela fecha": as tres mutacoes sao as tres maneiras plausiveis de estragar
    # isso sem parecer que estragou (fechar nada, fechar tarde demais, fechar sem alvo).
    ("cartao insere e deixa o aviso aberto", lambda t: troca(
        t, "  conta.textContent=' — '+usados+' '+tr('variáveis inseridas');\n  fechar();",
        "  conta.textContent=' — '+usados+' '+tr('variáveis inseridas');")),
    ("aviso fecha antes de escrever no campo", lambda t: troca(
        t, "inserirVariavel(alvo,'{'+chave+'}');", "fechar();inserirVariavel(alvo,'{'+chave+'}');")),
    ("aviso fecha num toque que nao tem campo", lambda t: troca(
        t, "  if(!alvo){if(ultimoCampoTexto&&ultimoCampoTexto.focus)ultimoCampoTexto.focus();return}\n  inserirVariavel(alvo,'{'+chave+'}');",
        "  inserirVariavel(alvo,'{'+chave+'}');")),
    # 1.1.95: a aba nova tem quatro portas que podem sumir sem derrubar a pagina. Cada mutacao
    # recria um erro possivel; a mordida vem da suite jsdom (test_variaveis_proprias_dom.cjs),
    # que e' comportamento -- a guarda de fonte so' nao bastaria aqui.
    ("criar manda o nome cru para o aparelho", lambda t: troca(
        t, "const nome=nomeDeVariavel(campoNome.value);", "const nome=String(campoNome.value||'');"), "tools/test_variaveis_proprias_dom.cjs"),
    ("a janela da aba ENVIOS oferece o aviso", lambda t: troca(
        t, "if(!naAvulsa)abas.append(abaEvento);", "abas.append(abaEvento);"), "tools/test_variaveis_proprias_dom.cjs"),
    ("o cartao criado nao passa pela porta de inserir", lambda t: troca(
        t, "const b=button('',()=>inserirNoCampo(p.nome,b),'var-item');",
        "const b=button('',()=>{p.alvo=p.alvo||pegarAlvo();if(p.alvo)inserirVariavel(p.alvo,'{'+p.nome+'}')},'var-item');"),
     "tools/test_variaveis_proprias_dom.cjs"),
    ("o aparelho recusou e a tela mudou mesmo assim", lambda t: troca(
        t, "  if(treta){aviso.textContent=treta;aviso.hidden=false;guardado.hidden=true;return}",
        "  if(treta){aviso.textContent=treta;aviso.hidden=false;guardado.hidden=true}"),
     "tools/test_variaveis_proprias_dom.cjs"),
]

# mutacoes no Kotlin do caminho do disparo (arquivo separado, mesmo restaurar)
MUTACOES_KT = [
    ("guarda cega por IsFromMe de volta", lambda t: t.replace(
        "        val e=InterpretadorEvento.ler(body).orElse(null)",
        "        if (\"true\".equals(p.optString(\"IsFromMe\",\"\"), ignoreCase = true)) { informar(\"EVENTO_MEU\"); return }\n"
        "        val e=InterpretadorEvento.ler(body).orElse(null)")),
    ("carimho ilegivel derrubando o evento", lambda t: t.replace(
        'informar("HORARIO_INVALIDO"); System.currentTimeMillis() }',
        'informar("HORARIO_INVALIDO");return }')),
    ("atalho do eco depois de tocar na fila", lambda t: t.replace(
        "if (e.enviadoPorMim && !aceitaPropria(context)) { informar(\"EVENTO_MEU\"); return }\n        try { fila.execute",
        "try { fila.execute")),
    # 10/12, 18:05 -- "quando eu clicar em uma variável ela é adicionada na caixa de
]


def roda_suite(alvo="tools/test_layout_variaveis.py"):
    # unittest escreve em stderr: sem juntar, a saida vinha vazia e o harness quebrava.
    # 1.1.95: as guardas novas da janela sao de comportamento e morrem num .cjs (jsdom) -> o
    # arpao escolhe o interpretador pelo sufixo, senao a mutacao "ninguem le" passaria limpa.
    execu = ["node", alvo] if alvo.endswith(".cjs") else [sys.executable, alvo]
    env = dict(os.environ, NODE_PATH=str(RAIZ / "tools/node_modules"))
    r = subprocess.run(execu, cwd=str(RAIZ), env=env,
                       stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    saida = (r.stdout or '') + (r.stderr or '')
    return r.returncode == 0, saida[-2500:]


def restaurar():
    EDITOR.write_text(PRISTINA["editor"], encoding="utf-8")
    FLUXOS.write_text(PRISTINA["fluxos"], encoding="utf-8")
    for idioma, caminho in IDIOMAS.items():
        caminho.write_text(PRISTINA["idiomas"][idioma], encoding="utf-8")


MODULOS = ("tools/test_layout_variaveis.py", "tools/test_variaveis_evento.py",
           "tools/test_apelidos_variaveis.py", "tools/test_redirecionamento_modo.py")


def principal():
    ok, saida = True, ""
    for modulo in MODULOS:
        passou, treta = roda_suite(modulo)
        ok = ok and passou
        saida += treta
    print("controle (arquivos intactos): %s" % ("PASSOU" if ok else "FALHOU"))
    if not ok:
        print(saida)
        print("harness inutil: a suite nao passa sem nenhuma mutacao")
        sys.exit(1)

    pegas = 0
    casos = [(n, m, a, "editor") for (n, m, *resto) in MUTACOES
           for a in [resto[0] or "tools/test_layout_variaveis.py" if resto else "tools/test_layout_variaveis.py"]]
    casos += [(n, m, "tools/test_redirecionamento_modo.py", "fluxos") for (n, m) in MUTACOES_KT]
    for nome, mutar, alvo, fonte in casos:
        restaurar()
        if mutar is None:
            for idioma, caminho in IDIOMAS.items():
                linhas = [l for l in PRISTINA["idiomas"][idioma].split("\n")
                          if not l.lstrip().startswith('"%s"' % CHAVE)]
                if len(linhas) >= len(PRISTINA["idiomas"][idioma].split("\n")):
                    raise AssertionError("a chave nao foi encontrada em %s.json" % idioma)
                caminho.write_text("\n".join(linhas), encoding="utf-8")
        else:
            texto = PRISTINA[fonte]
            novo = mutar(texto)
            assert novo != texto, "a mutacao nao mudou nada em %s" % fonte
            (EDITOR if fonte == "editor" else FLUXOS).write_text(novo, encoding="utf-8")
        passou, saida = roda_suite(alvo)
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
    total = len(casos)
    print("resultado: %d/%d mutacoes pegas | suíte restaurada: %s"
          % (pegas, total, "OK" if final else "QUEBRADA"))
    if not final:
        print(saida)
    sys.exit(0 if pegas == total and final else 1)


if __name__ == "__main__":
    try:
        principal()
    finally:
        # morrer no meio nao pode deixar o arquivo mutado no disco: foi assim que a
        # primeira corrida do harness apareceu "FALHOU" no controle.
        restaurar()
