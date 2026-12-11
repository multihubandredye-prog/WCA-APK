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
TAREFAS = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/TelaTarefas.kt'
AVULSO = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt'
ARAPUCA = ['tools.test_receptor_fita', 'tools.test_contador_recebimentos', 'tools.test_responsividade']

# (nome, arquivo, regex da ancora, substituicao, teste que precisa morrer)
MUTACOES = [
    # 12/12: desde a 1.1.88 ha' DUAS gravadas de linha na fita (a da chegada e a do recomeco),
    # entao a ancora pedia o contexto inteiro -- sem ele a arapuca morria em "ancora 2x".
    ('a chegada volta a reescrever o array inteiro', HIST,
     r'val gravou = acrescentar\(context, fita\(context\), linha \+ "\\n"\)',
     'escrever(context, lerUltimos(context, MAX_EVENTOS))\n        val gravou = true',
     'test_adicionar_acrescenta_uma_linha_e_nao_reescreve_o_arquivo'),
    ('a deduplicacao volta a reabrir os 32 MB', HIST,
     r'chaves\.contains\(chave\)',
     'listar(context).toString().contains(chave ?: "")',
     'test_a_janela_de_duplicacao_mora_na_memoria'),
    ('o recibo volta a reescrever o historico por uma palavra', HIST,
     r'acrescentar\(context, indice\(context\), "P\$id\$TAB\$codigo\\n"\)',
     'escrever(context, listarUltimos(context, MAX_EVENTOS))',
     'test_o_recibo_do_evento_nao_reescreve_nada'),
    # 1.1.88: o reinicio no meio de uma mensagem passou a ser recomecarComOUltimo (o aviso que
    # fecha o ciclo vira o registro numero 1). A arapuca pedia reiniciar(context) -- morta desde
    # entao, e ela morria calada porque sem kotlinc no caminho nada disso rodava.
    ('o teto de 5.000 para de reiniciar', HIST,
     r'if \(total >= MAX_EVENTOS\) recomecarComOUltimo\(context, linha, chave, originalId, event\)',
     'if (total >= MAX_EVENTOS + 1_000_000) recomecarComOUltimo(context, linha, chave, originalId, event)',
     'test_o_teto_de_5000_agora_reinicia'),
    # 12/12, os dois buracos do "5000 / 5000 que nao reseta" e o aviso que faltava na tela
    ('a leitura volta a poder mostrar o teto parado', HIST,
     r'fecharCicloSeCheio\(context\)\n        lerUltimos\(context, quantos\)',
     'lerUltimos(context, quantos)',
     'test_os_5000_nao_podem_ficar_parados_na_tela'),
    ('o indice ilegivel volta a sair do carregar sem contar a fita', HIST,
     r'\?: run \{ reconstruir\(context\); fecharCicloSeCheio\(context\); return \}',
     '?: return',
     'test_os_5000_nao_podem_ficar_parados_na_tela'),
    ('a gravada que falha deixa o contador pendurado no teto', HIST,
     r'total = 0; bytesFita = 0L\n        \}',
     '}',
     'test_os_5000_nao_podem_ficar_parados_na_tela'),
    ('o corte por bytes volta a fechar o ciclo pelo caminho de leitura', HIST,
     r'val arr = lerUltimos\(context, MAX_EVENTOS\)',
     'val arr = listarUltimos(context, MAX_EVENTOS)',
     'test_os_5000_nao_podem_ficar_parados_na_tela'),
    ('a linha fixa do cabecalho volta a esconder o corte dos 5.000', MAIN,
     r'val ajuste = com\.wca\.independente\.receiver\.HistoricoReceiver\.avisoDoCiclo\(\)',
     'val ajuste = ""',
     'test_a_linha_da_pagina_fica_fixa_abaixo_do_titulo'),
    ('a fita passa a ignorar o array legado (perde o historico no update)', HIST,
     r'migrar\(context, legado\)',
     'runCatching { legado.delete() }',
     'test_a_fita_e_legada_para_o_array_antigo'),
    ('a aba RECEBIMENTOS volta a ler o historico inteiro a cada 3 s', TELA,
     r'val fatia=HistoricoReceiver\.listarUltimos\(activity\.applicationContext,limite\)',
     'val fatia=HistoricoReceiver.listar(activity.applicationContext)',
     'test_a_tela_e_o_relogio_usam_a_fita'),
    # 11/12 (print 18:04): o 1.1.91 trocou a caixa nativa pelo DialogoWca e, no aparelho do
    # usuario, a janela nao apareceu nenhuma vez -- o confirm() ficou sem resposta e o radio
    # de 'incluir as proprias mensagens' voltou para zero. As confirmacoes do perfil agora sao
    # uma camada da propria pagina (prova: tools/test_cards_menu_dom.cjs, casos 27 a 29); o
    # onJsConfirm tem de continuar sendo a AlertDialog de sempre, a unica caixa vista aberta.
    # o padrao e' regex: parenteses e chaves vao escapados (sem escapar, '()' e' grupo vazio
    # e a ancora nunca casa -- descoberto na primeira execucao desta entrada, 13/12).
    ('a emenda do onJsConfirm cola o show na linha do dismiss (o CI não compila)', TAREFAS,
     r'result\.cancel\(\) \} \}\n                confirmacao=d',
     'result.cancel() } }                confirmacao=d',
     'test_o_onJsConfirm_do_editor_tem_o_show_na_linha_de_baixo'),
    ('a emenda do onJsConfirm do envio avulso cola o show na linha de cima', AVULSO,
     r'result\.cancel\(\) \} \}\n                confirmacao=d',
     'result.cancel() } }                confirmacao=d',
     'test_o_onJsConfirm_do_editor_tem_o_show_na_linha_de_baixo'),
    ('a confirmacao do editor de perfis volta para o DialogoWca, que no aparelho nao abre', TAREFAS,
     r'android\.app\.AlertDialog\.Builder\(activity\)\n\s*\.setTitle\(IdiomaWca\.t\(activity,"Confirmação"\)\)',
     'DialogoWca.Builder(activity)\n                    .setTitle("Confirmação")',
     'test_a_confirmacao_do_editor_usa_a_fonte_da_pagina'),
    ('a confirmacao do envio avulso volta para o DialogoWca, que no aparelho nao abre', AVULSO,
     r'android\.app\.AlertDialog\.Builder\(activity\)\n\s*\.setTitle\(IdiomaWca\.t\(activity,"Confirmação"\)\)',
     'DialogoWca.Builder(activity)\n                    .setTitle("Confirmação")',
     'test_a_confirmacao_do_editor_usa_a_fonte_da_pagina'),
    ('o relogio da tela inicial volta a varrer o arquivo para contar o dia', MAIN,
     r'com\.wca\.independente\.receiver\.HistoricoReceiver\.recebidasHoje\(applicationContext\)',
     'com.wca.independente.receiver.HistoricoReceiver.listar(applicationContext).length()',
     'test_a_tela_e_o_relogio_usam_a_fita'),
]

PRISTINAS = {arq: arq.read_text(encoding='utf-8') for arq in (HIST, TELA, MAIN, TAREFAS, AVULSO)}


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
