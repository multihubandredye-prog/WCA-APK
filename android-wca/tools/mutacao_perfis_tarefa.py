# -*- coding: utf-8 -*-
"""Prova de que as guardas da tarefa "Ativar ou desligar perfis" mordem.

    python3 android-wca/tools/mutacao_perfis_tarefa.py

Cada mutacao replica um jeito plausivel de estragar a tarefa de 14/12. A guarda
correspondente e' obrigada a morrer:

  dom      -> tools/test_perfis_tarefa_dom.cjs  (o cartao na tela)
  contrato -> tools/test_contrato_editor_fluxos.py (os 6 pontos do caminho)
  motor    -> tools/test_gerenciar_perfil_motor.py (regras em Java)

As tres guardas rodam de verdade (jsdom, unittest, javac) -- nada aqui reimplementa
a logica conferida.
"""
from __future__ import annotations

import os
import pathlib
import shutil
import subprocess
import sys
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]          # android-wca/
PROJ = RAIZ.parent                                          # raiz do repositorio
EDITOR = RAIZ / 'app/src/main/assets/tarefas-editor.html'
LEITOR = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/LeitorFluxos.kt'
GERENTE = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/GerenciadorFluxos.kt'
ARMAZEN = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt'
MOTOR = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java'

MUTACOES = [
    # --- o seletor FUNCOES e os dois grupos ---
    ('a aba ENVIOS ganha o cartao de perfis', EDITOR,
     "if(!window.abaAvulsa)opcao('Ativar ou desligar perfis'",
     "if(true)opcao('Ativar ou desligar perfis'", 'contrato'),
    ('o grupo "Perfis" desaparece da janela', EDITOR,
     "bloco=secao('Ativar ou desligar perfis','Perfis');",
     "bloco=secao('Ativar ou desligar perfis');", 'dom'),
    ('o cabecalho de grupo sai da janela', EDITOR,
     "if(s.grupo!==ultimoGrupo){ultimoGrupo=s.grupo;corpo.append(el('p',tr(s.grupo),'task-picker-grupo'));}",
     "if(false){}", 'dom'),
    # --- o cartao: modo por perfil ---
    ('a tarefa nasce no modo errado', EDITOR,
     "if(tipo==='GERENCIAR_PERFIL'){tarefa.alvos=[];tarefa.opcoes=[];tarefa.conteudo='ATIVAR';}",
     "if(tipo==='GERENCIAR_PERFIL'){tarefa.alvos=[];tarefa.opcoes=[];tarefa.conteudo='DESATIVAR';}", 'dom'),
    ('o cartao deixa tarefaTexto no rascunho velho', EDITOR,
     "if(MODOS.indexOf(a.conteudo)<0)a.conteudo='ATIVAR';\n      delete a.tarefaTexto;",
     "if(MODOS.indexOf(a.conteudo)<0)a.conteudo='ATIVAR';", 'dom'),
    ('o modo deixa de viajar com o perfil', EDITOR,
     "if(modo)(velho>=0?x.splice(Math.min(velho,x.length),0,modo+':'+id):x.push(modo+':'+id));",
     "if(modo)x.push(id);", 'dom'),
    ('o modo gravado e ignorado na tela', EDITOR,
     "const modoDe=x=>{const t=String(x==null?'':x),i=t.indexOf(':'),m=i<0?'':t.slice(0,i);return MODOS.indexOf(m)>=0?m:a.conteudo};",
     "const modoDe=x=>a.conteudo;", 'dom'),
    ('tocar no modo marcado nao tira o perfil', EDITOR,
     "b=button(NOMES[m],()=>{if(!b.disabled)grava(it.id,on?(m===modo?'':m):m)},",
     "b=button(NOMES[m],()=>{if(!b.disabled)grava(it.id,m)},", 'dom'),
    ('"Este perfil" volta a ser exclusivo', EDITOR,
     "const velho=(a.opcoes||[]).findIndex(y=>y&&idDe(y)===id);",
     "const velho=(a.opcoes||[]).findIndex(y=>y&&idDe(y)===id);if((a.opcoes||[]).some(y=>y&&idDe(y)==='PROPRIO')&&id!=='PROPRIO')return;", 'dom'),
    ('a busca por nome nao filtra nada', EDITOR,
     "const vistos=meus.filter(it=>!q||buscaNormalizada(it.nome).indexOf(q)>=0);",
     "const vistos=meus;", 'dom'),
    ('a lista de perfis volta a crescer sem teto', EDITOR,
     "max-height:46.5rem;overflow-y:auto;overscroll-behavior:contain;padding-right:.35rem;scrollbar-width:thin}",
     "padding-right:.35rem;scrollbar-width:thin}", 'dom'),
    ('o quadro volta a se chamar "Tarefas" ao lado do botao FUNCOES', EDITOR,
     "}else cabecalho.append(el('h2',tr('Funções')));", "}else cabecalho.append(el('h2',tr('Tarefas')));", 'dom'),
    ('o cartao se anuncia como "Tarefa" de novo', EDITOR,
     "resumo.append(el('strong',tr('Função ')+(n+1))", "resumo.append(el('strong',tr('Tarefa ')+(n+1))", 'dom'),
    ('o teto de 20 nao trava a linha', EDITOR,
     "const cheio=!on&&escolhidos()>=20;",
     "const cheio=false;", 'dom'),
    # --- as recusas da tela ---
    ('salvar aceita tarefa sem perfil escolhido', EDITOR,
     "if(!marc.length)erroCampo('Escolha ao menos um perfil.'",
     "if(false)erroCampo('Escolha ao menos um perfil.'", 'dom'),
    ('a tela aceita o mesmo perfil duas vezes', EDITOR,
     "if(marc.map(idDe).filter((v,i,x)=>x.indexOf(v)!==i).length)",
     "if(false)", 'dom'),
    ('a tela aceita prefixo que nao e modo', EDITOR,
     "if(marc.some(x=>modos.indexOf(modoDe(x))<0))",
     "if(false)", 'dom'),
    ('a tela aceita perfil que saiu da lista', EDITOR,
     "if(marc.some(x=>idDe(x)!=='PROPRIO'&&gravados.indexOf(idDe(x))<0))",
     "if(false)", 'dom'),
    # --- o caminho do Android ---
    ('o tipo sai da lista que governa a execucao do perfil', LEITOR,
     'it.tipo==MotorFluxo.TipoAcao.GERENCIAR_PERFIL ||', '', 'contrato'),
    ('o tipo sai da lista de tarefas sem mensagem', LEITOR,
     ',"CHAMADA","ENCERRAR_CHAMADA","GERENCIAR_PERFIL")) return null',
     ',"CHAMADA","ENCERRAR_CHAMADA")) return null', 'contrato'),
    ('a tarefa de perfil passa a pedir conversa', GERENTE,
     'if(flash || gerencia) listOf("")', 'if(flash) listOf("")', 'contrato'),
    ('a execucao ignora o modo de cada perfil', GERENTE,
     'ArmazenamentoFluxos.trocarAtivos(c, alvos.map { Pair(it, modoDe[it] ?: acao.conteudo) })',
     'ArmazenamentoFluxos.trocarAtivos(c, alvos.map { Pair(it, acao.conteudo) })', 'contrato'),
    ('a execucao anuncia sucesso sem reler o aparelho', GERENTE,
     'require(trocados.confirmados.size == alvos.size)', 'require(true)', 'contrato'),
    ('a gravacao deixa de conferir o arquivo depois de escrever', ARMAZEN,
     'val conferido = JSONObject(listar(c)).getJSONArray("fluxos")',
     'val conferido = raiz.getJSONArray("fluxos")', 'contrato'),
    ('o arquivo deixa repetir o mesmo perfil', ARMAZEN,
     'require(lista.map { it.substring(it.indexOf(\':\') + 1) }.distinct().size == lista.size)',
     'require(true)', 'contrato'),
    ('o motor aceita modo que nao existe', MOTOR,
     'if (!ehModoPerfil(this.conteudo))', 'if (false)', 'motor'),
    ('o motor aceita prefixo que nao e modo', MOTOR,
     'if (sep >= 0 && !ehModoPerfil(alvo.substring(0, sep)))', 'if (false)', 'motor'),
    ('o motor deixa o mesmo perfil repetido', MOTOR,
     'if (!perfil.matches("[0-9A-Za-z_.-]{1,80}") || !vistos.add(perfil))',
     'if (!perfil.matches("[0-9A-Za-z_.-]{1,80}"))', 'motor'),
    ('o motor deixa escolher 21 perfis', MOTOR,
     'this.opcoes.size() > MAX_PERFIS', 'this.opcoes.size() > 500', 'motor'),
    ('o item sem prefixo deixa de herdar o modo da tarefa', MOTOR,
     "public String modoDoAlvo(String alvo) { int i = alvo.indexOf(':'); return i < 0 ? conteudo : alvo.substring(0, i); }",
     '''public String modoDoAlvo(String alvo) { int i = alvo.indexOf(':'); return i < 0 ? "ATIVAR" : alvo.substring(0, i); }''', 'motor'),

]

GUARDAS = {
    'dom': ['node', str(RAIZ / 'tools/test_perfis_tarefa_dom.cjs')],
    'contrato': [sys.executable, '-m', 'unittest', '-v', 'tools.test_contrato_editor_fluxos'],
    'motor': [sys.executable, '-m', 'unittest', '-v', 'tools.test_gerenciar_perfil_motor'],
}
AMB = dict(os.environ, NODE_PATH=str(RAIZ / 'tools/node_modules'))


def roda(kind: str):
    cmd = GUARDAS[kind]
    if kind == 'motor' and not (shutil.which('javac') and shutil.which('java')):
        return None, 'sem JDK'
    onde = PROJ if kind == 'dom' else RAIZ      # o teste DOM abre o HTML pelo caminho do repo
    r = subprocess.run(cmd, capture_output=True, text=True, cwd=str(onde), timeout=1800, env=AMB)
    saida = (r.stdout or '') + (r.stderr or '')
    ruins = [l.strip() for l in saida.splitlines() if l.startswith(('FAIL:', 'ERROR:'))]
    return r.returncode == 0, '\n'.join(ruins) or saida.strip().splitlines()[-1:][0] if saida.strip() else ''


def principal() -> int:
    originais = {arq: arq.read_text(encoding='utf-8') for arq in {m[1] for m in MUTACOES}}

    def restaurar():
        for arq, texto in originais.items():
            arq.write_text(texto, encoding='utf-8')

    print('controle (arquivos intactos):')
    for kind in ('dom', 'contrato', 'motor'):
        passou, motivo = roda(kind)
        if passou is None:
            print('  %-9s pulado (%s)' % (kind, motivo)); continue
        print('  %-9s %s' % (kind, 'PASSOU' if passou else 'FALHOU: %s' % str(motivo)[:90]))
        if not passou:
            restaurar(); return 1

    pegas = 0
    for nome, arq, ancora, para, kind in MUTACOES:
        restaurar()
        if originais[arq].count(ancora) != 1:
            restaurar()
            raise AssertionError('ancora morta (%dx): %s em %s' % (originais[arq].count(ancora), ancora[:60], arq.name))
        mutado = originais[arq].replace(ancora, para, 1)
        if mutado == originais[arq]:
            restaurar()
            raise AssertionError('a mutacao "%s" nao mudou nada' % nome)
        arq.write_text(mutado, encoding='utf-8')
        passou, motivo = roda(kind)
        if passou is None:
            print('  %-9s %s' % ('PULADO', nome)); continue
        caiu = not passou
        pegas += 1 if caiu else 0
        print('  %-9s %s' % ('PEGO' if caiu else 'NAO PEGO', nome))
        if caiu:
            print('     %s' % str(motivo).replace('\n', ' | ')[:150])
        else:
            print('     A GUARDA NAO MORDEU: %s' % kind)
    restaurar()
    finais = []
    for kind in ('dom', 'contrato', 'motor'):
        passou, _ = roda(kind)
        finais.append(passou is not False)
    print('resultado: %d/%d mutacoes pegas | arapuca restaurada: %s'
          % (pegas, len(MUTACOES), 'OK' if all(finais) else 'QUEBRADA'))
    return 0 if pegas == len(MUTACOES) and all(finais) else 1


if __name__ == '__main__':
    sys.exit(principal())
