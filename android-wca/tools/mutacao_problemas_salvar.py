# -*- coding: utf-8 -*-
"""Guarda contra si mesma: as decisoes da janela do que falta para salvar (12/12, 11:36).

    python3 tools/mutacao_problemas_salvar.py

Cada mutacao desfaz, numa copia, UMA decisao da rodada: juntar todos os erros em vez do primeiro,
bloquear o salvar, a janela ser una, o salto expandir o gatilho, descer a rota ate o card fundo,
sair da tela das regras para alcançar um campo do perfil, a nota de card mudo, a escada de camadas
e a obediencia a chave de animacao/teclado. Se alguma sobreviver, a guarda nao mede nada.

Roda as duas guardas de verdade: o test_problemas_salvar_dom.cjs (jsdom com a pagina inteira) e o
test_problemas_janela_dom.cjs (chromium, com hit-testing e a tela das regras aberta). Nenhuma copia
da logica: se a guarda nao esta verde antes de mexer, o script sai 1 dizendo quantos casos passaram.
"""
from __future__ import annotations

import os
import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / 'app/src/main/assets/tarefas-editor.html'
GUARDAS = [RAIZ / 'tools/test_problemas_salvar_dom.cjs',      # jsdom: a lista, o salto, a recusa
           RAIZ / 'tools/test_problemas_janela_dom.cjs']      # chromium: camada, dedo, tela aberta
CASOS = 31
AMBIENTE = os.environ.copy()
AMBIENTE['LD_LIBRARY_PATH'] = '/home/user/libs/shim:/home/user/libs/usr/lib/x86_64-linux-gnu:' + AMBIENTE.get('LD_LIBRARY_PATH', '')
AMBIENTE['NODE_PATH'] = str(RAIZ / 'tools/node_modules')

MUTACOES = [
    ('o salvar volta a mostrar so o primeiro problema',
     "const problemas=auditarProblemas(atual);",
     "const problemas=(()=>{try{validar(atual)}catch(e){return[e]}return[]})());"),
    ('a janela aparece mas o salvar grava por cima dela',
     "if(problemas.length){$('status').textContent='';abrirJanelaProblemas(problemas);return}",
     "if(problemas.length){$('status').textContent='';abrirJanelaProblemas(problemas);}"),
    ('o salvar volta a nao abrir janela nenhuma',
     "if(problemas.length){$('status').textContent='';abrirJanelaProblemas(problemas);return}",
     "if(problemas.length){$('status').textContent=String(problemas.length);return}"),
    ('erroCampo deixa de coletar (a auditoria giraria em torno do mesmo erro)',
     "if(auditoria){const k=chaveProblema(e);if(auditoria.vistos.has(k))return;"
     "auditoria.vistos.add(k);auditoria.lista.push(e)}throw e}",
     "throw e}"),
    ('dois gatilhos com o mesmo defeito viram um item so',
     "[e.message,x.chave,idDeObjeto(x.obj),(x.etapa&&x.etapa.id)||'-'].join('|')",
     "[e.message,x.chave].join('|')"),
    ('o toque no item nao leva o foco ao campo',
     "try{alvo.focus({preventScroll:true})}catch(erro){try{alvo.focus()}catch(erro2){}}",
     ""),
    ('a linha do gatilho continua recolhida depois do salto',
     "if(x.obj&&(atual.gatilhos||[]).indexOf(x.obj)>=0)gatilhosExpandidos.add(x.obj);",
     ""),
    ('a rota para de descer: cai no card raiz em vez do de terceiro nivel',
     "function rotaAte(f,e){const cadeia=[];let no=e,guarda=0;while(no&&guarda++<24){cadeia.unshift(no.id);no=paiDoCard(f,no)}return cadeia}",
     "function rotaAte(f,e){return e?[e.id]:[]}"),
    ('o campo do perfil fica atras da tela das regras aberta',
     "else if(telaMenuAberta())fecharTelaMenu();",
     ""),
    ('a janela do que falta volta a empilhar a cada salvar',
     "const velho=document.querySelector('.problemas-overlay');if(velho)velho.remove();",
     ""),
    ('o voltar do aparelho nao enxerga a janela do que falta',
     "const alvos='.problemas-overlay,.task-picker-overlay,",
     "const alvos='.task-picker-overlay,"),
    ('a janela do que falta volta para atras da tela das regras',
     ".problemas-overlay{position:fixed;inset:0;z-index:1650;",
     ".problemas-overlay{position:fixed;inset:0;z-index:1200;"),
    ('a janela sai da lista das que obedecem ao teclado',
     "const JANELAS_COM_TECLADO='.problemas-overlay,",
     "const JANELAS_COM_TECLADO='"),
    ('a janela continua na tela depois de consertar tudo',
     "document.querySelectorAll('.problemas-overlay').forEach(n=>n.remove());"
     "if(atual.tipoGatilho==='HORARIO'){",
     "if(atual.tipoGatilho==='HORARIO'){"),
    ('todo card passa a contar como sem tarefa',
     "const silenciosos=((atual&&atual.etapas)||[]).filter(x=>!x.acoes.length&&!x.opcoes.length)",
     "const silenciosos=((atual&&atual.etapas)||[]).filter(x=>true)"),
    ('a lista para de agrupar por secao',
     "function grupoDoProblema(e){",
     "function grupoDoProblema(e){return tr('Perfil');"),
    # --- 1.1.98 (2): a janela nao pode ser beco sem saida ---------------------------------------
    ('a nota de estouro vira item clicavel que nao leva a lugar nenhum',
     "if(!e.campo){estouros.push(e);continue}",
     ""),
    ('o javascript cru do app volta a aparecer como se fosse falta do perfil',
     "/^(TypeError|RangeError|ReferenceError|SyntaxError)$/.test(e.name||'')",
     "false"),
    ('o salto nao abre a tela das regras: para de alcancar qualquer card',
     "if(!telaMenuAberta())abrirTelaMenu();",
     ""),
    ('a tarefa volta a ser escrita pelo tipo bruto (CARROSSEL em vez de Carrossel de imagens)',
     "tr(NOMES_TIPO_TARETA[x.tarefa.tipo]||x.tarefa.tipo)",
     "x.tarefa.tipo"),
    ('o carrossel volta a derrubar o render inteiro do card',
     "botaoCarrossel.maxLength=20;",
     "botaoCarrossel.querySelector('input').maxLength=20;"),
    ('o botao ESCOLHER PARTICIPANTES volta sem registro',
     "vincular(a,'participantes',escolher);",
     ""),
    ('o campo do titular do Pix volta sem registro',
     "vincular(a,'pixTitular',titularPix);",
     ""),
    ('o botao de escolher grupos volta sem registro',
     "areaBotao.replaceChildren(b);vincular(a,'alvos',b)};",
     "areaBotao.replaceChildren(b)};"),
    ('o titulo do cartao do carrossel volta sem registro',
     "if(indice===0)vincular(a,'carrosselTitulos',titC);",
     ""),
    ('uma opcao sem resposta volta a estourar a conferencia do card',
     "let v=(o.resposta||'').trim().toLocaleLowerCase();",
     "let v=o.resposta.trim().toLocaleLowerCase();"),
    ('a falta que nao tem campo na tela volta a sumir sem deixar rastro',
     "if(!alvo||!alvo.isConnected){$('status').textContent=e.message;return false;}",
     "if(!alvo||!alvo.isConnected)return false;"),
    ('o salto nao pinta a dica vermelha no campo',
     "mostrarErroCampo(e);",
     ""),
    ('a janela deixa de obedecer a chave de animacao do app',
     "body.sem-animacao .problemas-overlay,",
     ""),
]


def guardar() -> int:
    total = 0
    for g in GUARDAS:
        r = subprocess.run(['node', str(g)], capture_output=True, text=True,
                           cwd=str(RAIZ.parent), timeout=900, env=AMBIENTE)
        if r.returncode != 0:
            return -1
        total += len([l for l in r.stdout.splitlines() if l.startswith('OK    ')])
    return total


def main() -> int:
    original = EDITOR.read_text(encoding='utf-8')
    antes = guardar()
    if antes < CASOS:
        print('FALHA: a guarda nao esta verde antes de mexer (%d casos OK de %d)' % (max(antes, 0), CASOS))
        print((subprocess.run(['node', str(GUARDAS[0])], capture_output=True, text=True, cwd=str(RAIZ.parent), timeout=900, env=AMBIENTE).stdout or '')[-800:])
        return 1
    print('guarda limpa: %d casos OK' % antes)

    escapas = []
    for nome, de, para in MUTACOES:
        n = original.count(de)
        assert n == 1, 'ancora %r nao bate 1x no editor (%dx)' % (de[:50], n)
        shutil.copy2(EDITOR, '/tmp/editor_problemas.bak.html')
        try:
            EDITOR.write_text(original.replace(de, para, 1), encoding='utf-8')
            casos = guardar()
        finally:
            shutil.copy2('/tmp/editor_problemas.bak.html', EDITOR)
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
