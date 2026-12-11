# -*- coding: utf-8 -*-
"""Prova de que as guardas da ROTA DAS TELAS mordem (mutacao).

    python3 android-wca/tools/mutacao_rota_regras.py

Cada mutacao replica um jeito plausivel de voltar ao defeito relatado em 11/12, 13:16 ("entro
no submenu, clico no botao voltar e ele volta direto para o inicio"). A guarda correspondente
e' obrigada a morrer; se alguma sobreviver, o teste nao vale nada.
"""
from __future__ import annotations

import pathlib
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
EDITOR = RAIZ / 'android-wca/app/src/main/assets/tarefas-editor.html'
PROVADOR = RAIZ / 'android-wca/tools/test_cards_menu_dom.cjs'
ARAPUCA = ['tools.test_rota_regras']

SUBIR = 'if(rotaRegras.length){rotaRegras.pop();render();return true}'
FILTRO = 'rotaRegras=rotaRegras.filter(id=>atual&&atual.etapas.some(x=>x.id===id))'

# (nome, arquivo, ancora, substituicao, teste que precisa morrer)
MUTACOES = [
    ('o voltar do aparelho volta a nao conhecer a rota', EDITOR,
     SUBIR, 'if(false){rotaRegras.pop();render();return true}',
     'test_o_voltar_do_aparelho_sobe_a_rota_antes_de_fechar_o_editor'),
    ('fechar o editor passa na frente de subir a rota', EDITOR,
     SUBIR + 'if(!atual)return false;',
     'if(!atual)return false;' + SUBIR,
     'test_o_voltar_do_aparelho_sobe_a_rota_antes_de_fechar_o_editor'),
    ('o botao da tela passa a limpar a rota em vez de subir um degrau', EDITOR,
     'function voltarRegra(){rotaRegras.pop();render()}',
     'function voltarRegra(){rotaRegras=[];render()}',
     'test_o_voltar_do_aparelho_sobe_a_rota_antes_de_fechar_o_editor'),
    ('apagar um card volta a jogar a rota toda no inicio', EDITOR,
     FILTRO, 'rotaRegras=[]',
     'test_apagar_card_nao_derruba_a_rota_toda'),
    ('a prova de tela some (guarda so de texto)', PROVADOR,
     "console.log('OK    o voltar do aparelho sobe um degrau por vez (3 -> 2 -> 1 -> lista)');",
     "console.log('OK    (caso removido)');",
     'test_o_comportamento_e_provado_na_tela'),
]

ARQS = {EDITOR: EDITOR.read_text(encoding='utf-8'), PROVADOR: PROVADOR.read_text(encoding='utf-8')}


def roda():
    r = subprocess.run([sys.executable, '-m', 'unittest', '-v'] + ARAPUCA,
                       cwd=str(RAIZ / 'android-wca'), capture_output=True, text=True, timeout=600)
    saida = (r.stdout or '') + (r.stderr or '')
    ruins = [l.strip() for l in saida.splitlines() if l.startswith(('FAIL:', 'ERROR:'))]
    return r.returncode == 0, '\n'.join(ruins) or (saida.strip().splitlines()[-1:] or [''])[0]


def principal() -> int:
    ok, cauda = roda()
    print('controle (arquivos intactos): %s' % ('PASSOU' if ok else 'FALHOU'))
    if not ok:
        print(cauda)
        return 1
    pegas = 0
    for nome, arq, de, para, alvo in MUTACOES:
        assert arq.read_text(encoding='utf-8').count(de) == 1, 'ancora morta em %s: %s' % (arq.name, de[:60])
        arq.write_text(ARQS[arq].replace(de, para, 1), encoding='utf-8')
        if arq.read_text(encoding='utf-8') == ARQS[arq]:
            raise AssertionError('a mutacao "%s" nao mudou nada' % nome)
        passou, motivo = roda()
        caiu = ('FAIL: %s' % alvo) in motivo or ('ERROR: %s' % alvo) in motivo
        pego = (not passou) and caiu
        print('  %-8s %s' % ('PEGO' if pego else 'NAO PEGO', nome))
        print('     %s' % str(motivo).replace('\n', ' | ')[:160])
        pegas += 1 if pego else 0
        arq.write_text(ARQS[arq], encoding='utf-8')
    ok, cauda = roda()
    print('resultado: %d/%d mutacoes pegas | arapuca restaurada: %s'
          % (pegas, len(MUTACOES), 'OK' if ok else 'QUEBRADA'))
    if not ok:
        print(cauda)
    return 0 if pegas == len(MUTACOES) and ok else 1


if __name__ == '__main__':
    sys.exit(principal())
