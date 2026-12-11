# -*- coding: utf-8 -*-
"""Prova de que as guardas da FITA mordem (mutacao).

    python3 android-wca/tools/mutacao_receptor_fita.py

Cada mutacao abaixo replica um jeito plausivel de voltar ao defeito de 11/12, 10:54 --
re-escrever o historico inteiro a cada aviso, reabrir os 32 MB para deduplicar, parar de
reiniciar nos 5.000, a tela voltando a ler tudo. A guarda correspondente e' obrigada a
morrer; se alguma sobreviver, o teste nao vale nada.

Com WCA_KOTLINC apontando para um kotlinc, os dois casos de JVM (que medem o tempo de
verdade) tambem entram na arapuca.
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
ARAPUCA = ['tools.test_receptor_fita', 'tools.test_contador_recebimentos']

# (nome, arquivo, regex da ancora, substituicao, teste que precisa morrer)
MUTACOES = [
    ('a chegada volta a reescrever o array inteiro', HIST,
     r'acrescentar\(context, fita\(context\), linha \+ "\\n"\)',
     'escrever(context, listarUltimos(context, MAX_EVENTOS))',
     'test_adicionar_acrescenta_uma_linha_e_nao_reescreve_o_arquivo'),
    ('a deduplicacao volta a reabrir os 32 MB', HIST,
     r'chaves\.contains\(chave\)',
     'listar(context).toString().contains(chave ?: "")',
     'test_a_janela_de_duplicacao_mora_na_memoria'),
    ('o recibo volta a reescrever o historico por uma palavra', HIST,
     r'acrescentar\(context, indice\(context\), "P\$id\$TAB\$codigo\\n"\)',
     'escrever(context, listarUltimos(context, MAX_EVENTOS))',
     'test_o_recibo_do_evento_nao_reescreve_nada'),
    ('o teto de 5.000 para de reiniciar', HIST,
     r'if \(total >= MAX_EVENTOS\) reiniciar\(context\)',
     'if (total >= MAX_EVENTOS + 1_000_000) reiniciar(context)',
     'test_o_teto_de_5000_agora_reinicia'),
    ('a fita passa a ignorar o array legado (perde o historico no update)', HIST,
     r'migrar\(context, legado\)',
     'runCatching { legado.delete() }',
     'test_a_fita_e_legada_para_o_array_antigo'),
    ('a aba RECEBIMENTOS volta a ler o historico inteiro a cada 3 s', TELA,
     r'val fatia=HistoricoReceiver\.listarUltimos\(activity\.applicationContext,limite\)',
     'val fatia=HistoricoReceiver.listar(activity.applicationContext)',
     'test_a_tela_e_o_relogio_usam_a_fita'),
    ('o relogio da tela inicial volta a varrer o arquivo para contar o dia', MAIN,
     r'com\.wca\.independente\.receiver\.HistoricoReceiver\.recebidasHoje\(applicationContext\)',
     'com.wca.independente.receiver.HistoricoReceiver.listar(applicationContext).length()',
     'test_a_tela_e_o_relogio_usam_a_fita'),
]

PRISTINAS = {arq: arq.read_text(encoding='utf-8') for arq in (HIST, TELA, MAIN)}


def roda():
    r = subprocess.run([sys.executable, '-m', 'unittest', '-v'] + ARAPUCA,
                       cwd=str(RAIZ / 'android-wca'), capture_output=True, text=True, timeout=1800)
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
