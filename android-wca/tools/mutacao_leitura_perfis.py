# -*- coding: utf-8 -*-
"""Prova de que as guardas da leitura em memoria mordem (mutacao).

    python3 android-wca/tools/mutacao_leitura_perfis.py

Cada mutacao replica um jeito plausivel de estragar o conserto de 11/12, 10:54: jogar a
memoria fora (voltam os 31 ms por tique), deixar de invalidar ao salvar (o app passa a
mostrar perfil velho), ou guardar o documento sem conferir. A guarda correspondente e'
obrigada a morrer.
"""
from __future__ import annotations

import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
FLUXOS = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt'
ENVIOS = RAIZ / 'android-wca/app/src/main/java/com/wca/independente/tarefas/ArmazenamentoEnvios.kt'
ARAPUCA = ['tools.test_leitura_perfis']

MUTACOES = [
    ('a home volta a revalidar os perfis a cada tique', FLUXOS,
     r'if \(marca == lidoMarca && lidoTexto\.isNotEmpty\(\)\) return@synchronized lidoTexto',
     'if (false) return@synchronized lidoTexto',
     'test_a_leitura_repetida_nao_revalida_os_mesmos_bytes'),
    ('a assinatura esquece a data do arquivo', FLUXOS,
     r"f\.length\(\)\.toString\(\) \+ '@' \+ f\.lastModified\(\)\.toString\(\)",
     'f.length().toString()',
     'test_a_leitura_repetida_nao_revalida_os_mesmos_bytes'),
    ('o cache guarda o documento sem conferir', FLUXOS,
     r'validar\(c, it\); lidoTexto = it; lidoMarca = marca',
     'lidoTexto = it; lidoMarca = marca',
     'test_a_leitura_fria_continua_validando'),
    ('salvar deixa o perfil velho na memoria', FLUXOS,
     r'LeitorFluxos\.invalidar\(\); lidoMarca = ""; lidoTexto = ""',
     'LeitorFluxos.invalidar()',
     'test_salvar_derruba_a_memoria'),
    ('arquivo apagado continua listado da memoria', FLUXOS,
     r'if \(!f\.exists\(\)\) \{ lidoMarca = ""; lidoTexto = ""; return@synchronized',
     'if (!f.exists()) { return@synchronized',
     'test_arquivo_apagado_nao_fica_na_memoria'),
    ('a lista de envios para de invalidar ao gravar', ENVIOS,
     r'lidoMarca = ""; lidoTexto = ""\n        \} catch',
     '} catch',
     'test_a_lista_de_envios_tem_a_mesma_memoria'),
]

PRISTINAS = {arq: arq.read_text(encoding='utf-8') for arq in {m[1] for m in MUTACOES}}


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
