# -*- coding: utf-8 -*-
"""Prova de que as guardas do contador dos RECEBIMENTOS mordem (mutacao).

    python3 android-wca/tools/mutacao_contador_recebimentos.py

O defeito de 10/12, 19:56 ("2.661 travado, nao aumentou") nao era o teto de 5.000: era o
teto de 12 MB do arquivo, que comecava a apagar avisos antigos muito antes do teto de
eventos. Cada mutacao abaixo replica um jeito plausivel de errar de novo - comecando pelo
proprio 12 MB de volta - e a guarda correspondente e' obrigada a morrer. Se alguma
sobreviver, o teste nao vale nada.

As ancoras vao para o fonte por regex, nunca por string copiada a mao: se o codigo mudar
de forma, a ancora morre na hora e o harness grita em vez de fingir que testou.
"""
from __future__ import annotations

import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
HIST = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt'
TELA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt'
MAIN = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/MainActivity.kt'
PAGINA = RAIZ / 'android-wca/app/src/main/assets/receiver-eventos.html'
ARAPUCA = 'tools.test_contador_recebimentos'

# (nome, arquivo, regex da ancora, substituicao, teste que precisa morrer)
MUTACOES = [
    ('o teto de 12 MB de volta', HIST,
     r'const val MAX_BYTES = 36_000_000L', 'const val MAX_BYTES = 12_000_000L',
     'test_cinco_mil_registros_cabem_no_teto_de_bytes'),
    ('o corte por bytes volta a ser o primeiro teto', HIST,
     r'if \(saida\.length\(\) > MAX_EVENTOS \|\| f\.length\(\) > SLACK_BYTES\) \{',
     'if (f.length() > 12_000_000L) {',
     'test_a_folga_evita_reescrever_tudo_a_cada_aviso'),
    ('o teto de eventos encolhe escondido', HIST,
     r'const val MAX_EVENTOS = 5_000', 'const val MAX_EVENTOS = 2_000',
     'test_o_teto_de_eventos_continua_sendo_o_do_pedido'),
    # 11/12, 10:54: a janela rolante saiu do adicionar -- o teto agora REINICIA o historico.
    ('chegar em 5.000 volta a ser janela rolante (nao reseta)', HIST,
     r'if [(]total >= MAX_EVENTOS[)] recomecarComOUltimo[(]context, linha, chave, originalId, event[)]',
     'if (total >= MAX_EVENTOS + 1_000_000) recomecarComOUltimo(context, linha, chave, originalId, event)',
     'test_o_teto_de_eventos_continua_sendo_o_do_pedido'),
    # 12/12: o "5000 / 5000" parado na tela. Fechando o ciclo ANTES de gravar o aviso da vez,
    # o numero so' zerava quando o proximo chegasse -- e abrir a tela apenas le.
    ('o corte volta a acontecer antes do aviso da vez entrar', HIST,
     r'if [(]total >= MAX_EVENTOS[)] recomecarComOUltimo[(]context, linha, chave, originalId, event[)]',
     'if (total >= MAX_EVENTOS * 100) recomecarComOUltimo(context, linha, chave, originalId, event)',
     'test_o_teto_de_eventos_continua_sendo_o_do_pedido'),
    ('um arquivo com os 5.000 gravados volta a ficar parado na tela', HIST,
     r'if [(]total < MAX_EVENTOS[)] return',
     'if (total < MAX_EVENTOS * 100) return',
     'test_um_arquivo_com_o_ciclo_completo_fecha_na_leitura'),
    ('a fita migrada, sem indice, volta a escapar do fechamento', HIST,
     r'fecharCicloSeCheio[(]context[)][^\n]*\n            return',
     'return',
     'test_um_arquivo_com_o_ciclo_completo_fecha_na_leitura'),
    ('a linha fixa volta a rolar junto com a lista', TELA,
     r'onStatus[?][.]invoke[(]mostrados, guardados[)]',
     '// a ponte do cabecalho nao existe: a frase ficou so dentro da lista',
     'test_a_linha_da_pagina_fica_fixa_abaixo_do_titulo'),
    ('o contador do historico sai de dentro do titulo', MAIN,
     r'android[.]text[.]SpannableStringBuilder[(]nomeBarra[)][.]append[(]"   "[)][.]append[(]numero[)]',
     'android.text.SpannableStringBuilder().append(numero)',
     'test_o_contador_do_historico_mora_dentro_do_titulo'),
    ('a frase do lote volta a aparecer duplicada dentro da lista', PAGINA,
     r"[(]noApp[?]''",
     '(',
     'test_a_linha_da_pagina_fica_fixa_abaixo_do_titulo'),
    ('a capacidade do cabecalho vira o tamanho do lote', TELA,
     r'put\("capacidade",HistoricoReceiver\.MAX_EVENTOS\)', 'put("capacidade",200)',
     'test_a_ponte_devolve_a_capacidade_junto_do_total'),
    ('a ponte do total para a Activity e cortada', TELA,
     r'onTotalo\?\.invoke\(guardados, HistoricoReceiver\.MAX_EVENTOS\)',
     'Unit.also { } // ponte cortada',
     'test_a_ponte_devolve_a_capacidade_junto_do_total'),
    # 7) a ponte volta a reparsear o payload inteiro na main thread
    ('o payload de 33 MB volta a ser parseado no handler', TELA,
     r'onTotalo\?\.invoke\(guardados, HistoricoReceiver\.MAX_EVENTOS\)',
     'runCatching { val o = JSONObject(json); onTotalo?.invoke(o.optInt("total"), HistoricoReceiver.MAX_EVENTOS) }',
     'test_a_ponte_devolve_a_capacidade_junto_do_total'),
    ('a cabeca sai da barra do cabecalho', MAIN,
     r'bar\.addView\(cabeca, LinearLayout\.LayoutParams\(0, ViewGroup\.LayoutParams\.WRAP_CONTENT, 1f\)\)',
     'root.addView(cabeca, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))',
     'test_a_linha_da_pagina_fica_fixa_abaixo_do_titulo'),
    ('a capacidade somes do numero do titulo', MAIN,
     r'val numero = "\$guardados / \$maximo"', 'val numero = "$guardados"',
     'test_o_contador_do_historico_mora_dentro_do_titulo'),
    # 8) a pagina volta a mostrar o lote solto, que era lido como total travado
    ('o "200 / 2261" da pagina de volta', PAGINA,
     r"rows\.length<total\?tr\('Mostrando \{a\} de \{b\} avisos'\)\.replace\('\{a\}',rows\.length\)\.replace\('\{b\}',total\)",
     "rows.length<total?rows.length+' / '+total",
     'test_a_contagem_da_pagina_para_de_mostrar_o_lote_como_se_fosse_o_total'),
]

PRISTINAS = {arq: arq.read_text(encoding='utf-8') for arq in (HIST, TELA, MAIN, PAGINA)}


def roda():
    r = subprocess.run([sys.executable, '-m', 'unittest', '-v', ARAPUCA],
                       cwd=str(RAIZ / 'android-wca'), capture_output=True, text=True, timeout=1200)
    saida = (r.stdout or '') + (r.stderr or '')
    ruins = [l.strip() for l in saida.splitlines() if l.startswith(('FAIL:', 'ERROR:'))]
    return r.returncode == 0, '\n'.join(ruins) or (saida.strip().splitlines()[-1:][0] if saida.strip() else '')


def restaurar():
    for arq, texto in PRISTINAS.items():
        arq.write_text(texto, encoding='utf-8')


def principal() -> int:
    ok, cauda = roda()
    print('controle (arquivos intactos): %s' % ('PASSOU' if ok else 'FALHOU'))
    if not ok:
        print(cauda)
        return 1
    pegas = 0
    for nome, arq, padrao, para, alvo_teste in MUTACOES:
        restaurar()
        achado = re.findall(padrao, PRISTINAS[arq])
        if len(achado) != 1 or not isinstance(achado[0], str):
            raise AssertionError('ancora morta (%dx): %s em %s' % (len(achado), padrao[:70], arq.name))
        arq.write_text(PRISTINAS[arq].replace(achado[0], para, 1), encoding='utf-8')
        if arq.read_text(encoding='utf-8') == PRISTINAS[arq]:
            raise AssertionError('a mutacao "%s" nao mudou nada' % nome)
        passou, motivo = roda()
        caiu = ('FAIL: %s' % alvo_teste) in motivo or ('ERROR: %s' % alvo_teste) in motivo
        pego = (not passou) and caiu
        print('  %-8s %s' % ('PEGO' if pego else 'NAO PEGO', nome))
        print('     %s' % str(motivo).replace('\n', ' | ')[:170])
        pegas += 1 if pego else 0
    restaurar()
    final, cauda = roda()
    print('resultado: %d/%d mutacoes pegas | arapuca restaurada: %s'
          % (pegas, len(MUTACOES), 'OK' if final else 'QUEBRADA'))
    if not final:
        print(cauda)
    return 0 if pegas == len(MUTACOES) and final else 1


if __name__ == '__main__':
    sys.exit(principal())
