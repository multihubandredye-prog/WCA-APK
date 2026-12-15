# -*- coding: utf-8 -*-
"""1.1.119 -- 'Ignorar o resumo do grupo' vem ligada, e a lista de variaveis sai da tela.

Print do 16/12 (16:45), cartao do gatilho de notificacao:

  "essa opcao aqui, ignorar resumo do grupo, deveria ser marcado por padrao"
  "nas tarefas use {notif_app} ... essas informacoes aqui nao sao necesarias na tela,
   so na questao la da ajuda -- na guia de ajuda deve deixar todas as instrucoes o mais
   detalhado possivel"

Ligada por padrao vale para perfil novo E para perfil ja' guardado sem a chave (e' o
leitor que da' o padrao), porque o resumo nunca foi o que a pessoa quer acionar: ele e'
a soma dos avisos do chat, muda de texto a cada mensagem e acionava o perfil de novo.
"""
import pathlib

passos = []


def trocar(p, de, para, vezes=1):
    s = p.read_text(encoding='utf-8')
    n = s.count(de)
    if n == 0 and s.count(para) == vezes:
        passos.append('%s: ja aplicado' % p.name)
        return
    assert n == vezes, '%s: %s -> %d ancoras, esperava %d' % (p.name, de[:50], n, vezes)
    p.write_text(s.replace(de, para), encoding='utf-8')
    passos.append('%s: %s' % (p.name, de[:40].replace('\n', ' ')))


E = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
J = pathlib.Path('android-wca/app/src/main/java/com/wca/independente/tarefas')

# 1 -- gatilho NOTIFICACAO recem-criado ja' nasce com o filtro do resumo ligado
trocar(E, "if(t==='NOTIFICACAO'){g.notificacaoApp='';g.notificacaoCampo='AMBOS';g.notificacaoNovos=true;g.notificacaoSemGrupo=false;}",
       "if(t==='NOTIFICACAO'){g.notificacaoApp='';g.notificacaoCampo='AMBOS';g.notificacaoNovos=true;g.notificacaoSemGrupo=true;}")

# 2 -- perfil guardado antes da chave existir: ausente vale LIGADO (mesmo padrao do leitor)
trocar(E, "cg.checked=g.notificacaoSemGrupo===true;",
       "cg.checked=g.notificacaoSemGrupo!==false;")
trocar(E, "g.notificacaoSemGrupo=not?g.notificacaoSemGrupo===true:false;",
       "g.notificacaoSemGrupo=not?g.notificacaoSemGrupo!==false:false;")

# 3 -- a lista de variaveis sai do cartao: e' consulta de guia, nao campo da tela
antes = E.read_text(encoding='utf-8').split('\n')
marco = [k for k, l in enumerate(antes) if 'Nas tarefas use {notif_app}' in l]
if len(marco) == 1:
    k = marco[0]
    assert 'a frase anterior listava 4 das 8 variaveis' in ''.join(antes[k - 2:k])
    antes[k - 2:k + 1] = ["    // 16/12, print do cartao: \"essas informacoes aqui nao sao necesarias na tela, so' na guia\".",
                          "    // A lista de variaveis saiu do formulario: mora s6 na GUIA, com o detalhe de cada uma.",
                          "    // O que fica no cartao e' o que muda o perfil (aplicativo, campo, comparacao, texto, filtros)."]
    E.write_text('\n'.join(antes), encoding='utf-8')
    passos.append('editor: paragrafo das variaveis fora do cartao')
else:
    passos.append('editor: paragrafo ja' + ' removido' if not marco else 'editor: duas frases?')

# 4 -- o padrao dos dois leitores kotlin: ausente = ligado
trocar(J / 'LeitorFluxos.kt', 'g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",false))',
       'g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",true))')
trocar(J / 'ArmazenamentoFluxos.kt', 'g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",false))',
       'g.optBoolean("notificacaoNovos",true),g.optBoolean("notificacaoSemGrupo",true))')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
