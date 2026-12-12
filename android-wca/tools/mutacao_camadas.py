# -*- coding: utf-8 -*-
"""Guarda contra si mesma: as mudancas de camadas de 12/12 tem de quebrar test_camadas_dom.cjs.

    python3 tools/mutacao_camadas.py

Cada mutacao desfaz, numa copia, UMA decisao da rodada do print das 10:27 (a janela do "Enviar"
aparecia 10, 15 vezes empilhada): a escada de z-index, a trava de janela-unica do modal de escolha,
do mapa e das previas de imagem, o fechar ao tocar fora e a ordem do voltar do aparelho.
Se alguma sobreviver, a guarda nao mede nada e o script sai 1.

Roda o test_camadas_dom.cjs de verdade (chromium com hit-testing), nao uma copia da logica.
Precisa do navegador do playwright baixado; sem ele a guarda se declara PULADA e o script para
avisando, em vez de sair como se tivesse aprovado tudo.
"""
from __future__ import annotations

import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / 'app/src/main/assets/tarefas-editor.html'
GUARDA = RAIZ / 'tools/test_camadas_dom.cjs'
CASOS = 8
import os

AMBIENTE = os.environ.copy()
# o chromium precisa dos symlinks de soname desempacotados em /home/user/libs/shim
AMBIENTE['LD_LIBRARY_PATH'] = '/home/user/libs/shim:' + AMBIENTE.get('LD_LIBRARY_PATH', '')
# as guardas .cjs carregam o playwright por caminho absoluto: nao depende de NODE_PATH

MUTACOES = [
    # --- a escada de camadas -------------------------------------------------------------
    ('a janela de escolha volta para atras da tela das regras (1000)',
     '.select-overlay{position:fixed;inset:0;z-index:1560;',
     '.select-overlay{position:fixed;inset:0;z-index:1000;'),
    ('o mapa volta para atras da tela das regras (1000)',
     '.map-overlay{position:fixed;inset:0;z-index:1540;',
     '.map-overlay{position:fixed;inset:0;z-index:1000;'),
    ('a confirmacao destrutiva desce para baixo da escolha (1450)',
     '.remove-overlay{position:fixed;inset:0;z-index:1600;',
     '.remove-overlay{position:fixed;inset:0;z-index:1450;'),
    ('a janela de variaveis passa a cobrir a janela de escolha',
     '.var-overlay{position:fixed;inset:0;z-index:1400;',
     '.var-overlay{position:fixed;inset:0;z-index:1700;'),
    ('a previa de imagem passa a cobrir a janela de escolha',
     '.image-view-overlay{position:fixed;inset:0;z-index:1400;',
     '.image-view-overlay{position:fixed;inset:0;z-index:1700;'),
    ('o seletor de tarefa passa a cobrir a janela de escolha',
     '.task-picker-overlay{position:fixed;inset:0;z-index:1500;',
     '.task-picker-overlay{position:fixed;inset:0;z-index:1700;'),
    ('o catalogo de gatilhos passa a cobrir a janela de escolha',
     '.catalog-overlay{position:fixed;inset:0;z-index:1300;',
     '.catalog-overlay{position:fixed;inset:0;z-index:1700;'),
    ('a galeria passa a cobrir a janela de escolha',
     '.galeria-overlay{position:fixed;inset:0;z-index:1250;',
     '.galeria-overlay{position:fixed;inset:0;z-index:1700;'),
    ('a tela das regras sobe para cima de tudo',
     '.tela-menu{position:fixed;inset:0;z-index:1250;',
     '.tela-menu{position:fixed;inset:0;z-index:1900;'),

    # --- uma janela por vez ---------------------------------------------------------------
    ('o modal de escolha volta a aceitar uma copia por toque',
     'const abrir=button(\'\',()=>{if(janelaDeEscolha&&janelaDeEscolha.isConnected)return;'
     'if(janelaDeEscolha)janelaDeEscolha.remove();const fundo=el(',
     'const abrir=button(\'\',()=>{const fundo=el('),
    ('a janela aberta para de ser lembrada (trava nunca engata)',
     "document.body.append(fundo);janelaDeEscolha=fundo;",
     "document.body.append(fundo);"),
    ('VER MAPA volta a empilhar uma copia por toque',
     "function abrirMapa(){if(document.querySelector('.map-overlay'))return;",
     'function abrirMapa(){'),
    ('a previa da miniatura volta a empilhar',
     "  // 12/12, 10:27: era a unica janela sem trava: cada toque numa miniatura empilhava uma previa.\n"
     "  document.querySelectorAll('.image-view-overlay').forEach(n=>n.remove());",
     ''),
    ('a foto da consulta volta a empilhar por cima da previa',
     "  if(!av||!av.url)return false;\n"
     "  document.querySelectorAll('.image-view-overlay').forEach(n=>n.remove());",
     '  if(!av||!av.url)return false;'),

    # --- fechar e voltar ------------------------------------------------------------------
    ('tocar fora do dialogo deixa de fechar a janela',
     'fundo.append(dialogo);fundo.onclick=e=>{if(e.target===fundo)fechar()}',
     'fundo.append(dialogo);'),
    ('o voltar do aparelho volta a consultar a tela antes das janelas',
     'function voltarEditor(){if(overlayMaisAlto())return fecharOverlayMaisAlto();if(telaMenuAberta()){',
     'function voltarEditor(){if(telaMenuAberta()){'),
    ('a janela de escolha sai da lista que o voltar enxerga',
     # 12/12, 11:36: a janela do que falta passou a ser a mais alta da lista -- a ancora acompanha.
     "'.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.image-view-overlay,.catalog-overlay,"
     ".galeria-overlay,.select-overlay,.map-overlay,.exit-overlay'",
     "'.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.image-view-overlay,.catalog-overlay,"
     ".galeria-overlay,.map-overlay,.exit-overlay'"),
    ('o voltar fecha a janela na bruto, sem devolver o foco ao gatilho',
     "if(topo.classList.contains('select-overlay')){topo.click();return true}",
     "if(topo.classList.contains('select-overlay')){fecharJanela(topo);return true}"),
]


def guardar() -> int:
    r = subprocess.run(['node', str(GUARDA)], capture_output=True, text=True, cwd=str(RAIZ.parent),
                       timeout=900, env=AMBIENTE)
    if 'SEM NAVEGADOR' in r.stdout:
        print('A guarda esta PULADA (sem chromium): ' + r.stdout.strip().split('\n')[0])
        return -999
    linhas = [l for l in r.stdout.splitlines() if l.startswith('OK    ')]
    return len(linhas) if r.returncode == 0 else -1


def main() -> int:
    original = EDITOR.read_text(encoding='utf-8')
    antes = guardar()
    if antes < CASOS:
        if antes == -999:
            return 1
        print('FALHA: a guarda nao esta verde antes de mexer (%d casos OK de %d)' % (max(antes, 0), CASOS))
        return 1
    print('guarda limpa: %d casos OK' % antes)

    escapas = []
    for nome, de, para in MUTACOES:
        n = original.count(de)
        assert n == 1, 'ancora %r nao bate 1x no editor (%dx)' % (de[:50], n)
        shutil.copy2(EDITOR, '/tmp/editor_camadas.bak.html')
        try:
            EDITOR.write_text(original.replace(de, para, 1), encoding='utf-8')
            casos = guardar()
        finally:
            shutil.copy2('/tmp/editor_camadas.bak.html', EDITOR)
        if casos < 0:
            print('  pego   %s' % nome)
        else:
            print('  VIVEU  %s (%d casos passaram)' % (nome, casos))
            escapas.append(nome)

    assert EDITOR.read_text(encoding='utf-8') == original, 'o editor nao foi restaurado'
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
