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
    ('a aba ENVIOS ganha o cartao de perfis', EDITOR,
     "if(!window.abaAvulsa)opcao('Ativar ou desligar perfis'",
     "if(true)opcao('Ativar ou desligar perfis'", 'contrato'),
    ('a tarefa nasce no modo errado', EDITOR,
     "if(tipo==='GERENCIAR_PERFIL'){tarefa.alvos=[];tarefa.opcoes=[];tarefa.conteudo='ATIVAR';}",
     "if(tipo==='GERENCIAR_PERFIL'){tarefa.alvos=[];tarefa.opcoes=[];tarefa.conteudo='DESATIVAR';}", 'dom'),
    ('o cartao deixa tarefaTexto no rascunho velho', EDITOR,
     "if(['ATIVAR','DESATIVAR','INVERTER'].indexOf(a.conteudo)<0)a.conteudo='ATIVAR';\n      delete a.tarefaTexto;",
     "if(['ATIVAR','DESATIVAR','INVERTER'].indexOf(a.conteudo)<0)a.conteudo='ATIVAR';", 'dom'),
    ('marcar o proprio perfil deixa os outros marcados', EDITOR,
     "else if(it.id==='PROPRIO')q=['PROPRIO'];",
     "else if(it.id==='PROPRIO')q=q.concat([it.id]);", 'dom'),
    ('salvar aceita tarefa sem perfil escolhido', EDITOR,
     "if(!marc.length)erroCampo('Escolha ao menos um perfil.'",
     "if(false)erroCampo('Escolha ao menos um perfil.'", 'dom'),
    ('o tipo sai da lista que governa a execucao do perfil', LEITOR,
     'it.tipo==MotorFluxo.TipoAcao.GERENCIAR_PERFIL ||', '', 'contrato'),
    ('o tipo sai da lista de tarefas sem mensagem', LEITOR,
     ',"CHAMADA","ENCERRAR_CHAMADA","GERENCIAR_PERFIL")) return null',
     ',"CHAMADA","ENCERRAR_CHAMADA")) return null', 'contrato'),
    ('a tarefa de perfil passa a pedir conversa', GERENTE,
     'if(flash || gerencia) listOf("")', 'if(flash) listOf("")', 'contrato'),
    ('a execucao anuncia sucesso sem reler o aparelho', GERENTE,
     'require(trocados.confirmados.size == alvos.size)', 'require(true)', 'contrato'),
    ('a gravacao deixa de conferir o arquivo depois de escrever', ARMAZEN,
     'val conferido = JSONObject(listar(c)).getJSONArray("fluxos")',
     'val conferido = raiz.getJSONArray("fluxos")', 'contrato'),
    ('o motor aceita modo que nao existe', MOTOR,
     'if (!this.conteudo.equals("ATIVAR") && !this.conteudo.equals("DESATIVAR") && !this.conteudo.equals("INVERTER"))',
     'if (false)', 'motor'),
    ('o motor deixa combinar o proprio perfil com outros', MOTOR,
     'if (this.opcoes.contains("PROPRIO") && this.opcoes.size() > 1)',
     'if (false)', 'motor'),
    ('o motor deixa escolher 21 perfis', MOTOR,
     'this.opcoes.size() > MAX_PERFIS', 'this.opcoes.size() > 500', 'motor'),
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
