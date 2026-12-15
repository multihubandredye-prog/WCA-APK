# -*- coding: utf-8 -*-
"""1.1.119 -- o bloco AVISOS RECEBIDOS PELO WCA sai do cartao do gatilho.

Resposta do usuario no print das 5 linhas (16/12): "no caso em questao tambem essas
informacoes nao sao necesarias, nao e' necesario ter isso" + "esse resumo nao e' necesario".
O registro continua no aparelho (NotificacoesApp.registrarAviso), o que sai e' a lista na
tela -- e com ela os selos 'resumo'/'reposta', o botao ATUALIZAR e as quatro funcoes que
so' existiam para montar aquela lista.
"""
import pathlib

E = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
linhas = E.read_text(encoding='utf-8').split('\n')
passos = []

# --- o bloco da trilha, do comentario ao fim do else que anexa a lista ---
ini = [i for i, l in enumerate(linhas) if 'o gatilho nao da nenhum sinal de vida' in l]
fim = [i for i, l in enumerate(linhas) if l.startswith("   }else if(g.tipo==='CARROSSEL'){")]
assert len(ini) == 1 and len(fim) == 1, (ini, fim)
inicio, fim = ini[0], fim[0]
trecho = '\n'.join(linhas[inicio:fim])
for marca in ('avisosDoOuvinte()', "tr('AVISOS RECEBIDOS PELO WCA')", "tr('ATUALIZAR')",
              'app-trilho-marca', 'caixa.append(lista)'):
    assert marca in trecho, 'o corte nao cobre %s' % marca
linhas[inicio:fim] = ["    // 16/12, 16:45: a lista dos ultimos avisos saiu do cartao (\"nao e' necessario ter",
                      "    // isso\", com cinco linhas repetidas e o selo de resumo). O registro continua no",
                      "    // aparelho -- NotificacoesApp.registrarAviso -- entao a tela pode voltar a mostra-lo",
                      "    // sem mexer em nada que coleta. O que muda o perfil fica acima: aplicativo, campo,",
                      "    // comparacao, texto e as duas chaves de filtro."]
passos.append('cartao: bloco da trilha fora da tela')

s = '\n'.join(linhas)
# --- as quatro funções que só existiam para aquela lista ---
for nome in ('function avisosDoouvin',):
    pass
cortados = 0
for prefixo in ('function avisosDoOuvinte(){', 'function ouvinteConectado(){',
                "const ROTULOS_AVISO=[['EXECUTOU'", 'function rotuloAviso(codigo){'):
    achadas = [l for l in s.split('\n') if l.startswith(prefixo) or prefixo in l and l.strip().startswith(prefixo)]
    if not achadas:
        continue
    assert len(achadas) == 1, (prefixo, len(achadas))
    s = s.replace(achadas[0] + '\n', '')
    cortados += 1
assert cortados == 4, 'cortei %d definicoes, esperava 4' % cortados
passos.append('js: %d definicoes mortas fora' % cortados)

# --- o CSS exclusivo daquela lista ---
antes_css = s
linhas = [l for l in s.split('\n') if not l.startswith('.app-trilho')]
assert len(antes_css.split('\n')) - len(linhas) == 10, 'a contagem do CSS nao bate'
s = '\n'.join(linhas)
s = s.replace('.app-trilho-marca{margin-left:.5rem;padding:.05rem .55rem;border:.1rem solid #6b5d2f;'
              'border-radius:2rem;font-size:1.14rem;color:#e8d38a}', '')
passos.append('css: 11 regras da trilha fora')

E.write_text(s, encoding='utf-8')
for token in ('avisosDoOuvinte', 'rotuloAviso', 'ROTULOS_AVISO', 'ouvinteConectado', 'app-trilho',
              'AVISOS RECEBIDOS PELO WCA'):
    assert token not in s, 'sobrou %s na pagina' % token
print('%d passos: %s' % (len(passos), ', '.join(passos)))
