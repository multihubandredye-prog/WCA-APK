# -*- coding: utf-8 -*-
"""1.1.120 -- a guia explica como o resumo e' reconhecido, e o verificador cobra o nucleo."""
import json
import pathlib

D = json.loads(pathlib.Path('tools_p42_dados.json').read_text(encoding='utf-8'))
IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
passos = []

VELHO = ('<p>O aviso é o resumo do grupo (a linha 7 novas mensagens que o Android junta), não uma '
         'mensagem. Ligando Ignorar o resumo do grupo no gatilho ela para de aparecer como aviso '
         'perdido.</p>')

g = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
s = g.read_text(encoding='utf-8')
novo = '<p>%s</p>\n<p>%s</p>' % (D['p1']['pt'], D['p2']['pt'])
if VELHO in s:
    g.write_text(s.replace(VELHO, novo, 1), encoding='utf-8')
    passos.append('guia: paragrafo do resumo virou dois')
else:
    assert novo in s, 'a guia nao esta coerente com os dados'
    passos.append('guia (ja)')

CHAVE_VELHA = VELHO[3:-4]
for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    assert CHAVE_VELHA in dados or D['p2']['pt'] in dados, '%s: nada para trocar' % i
    dados.pop(CHAVE_VELHA, None)
    dados[D['p1']['pt']] = D['p1'][i]
    dados[D['p2']['pt']] = D['p2'][i]
    dados[D['nota']['pt']] = D['nota'][i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d chaves' % (i, len(dados)))

CL = pathlib.Path('resources/changelog.txt')
texto = CL.read_text(encoding='utf-8')
if D['nota']['pt'] not in texto:
    linhas = texto.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    CL.write_text('\n'.join(linhas[:1] + ['➪ ' + D['nota']['pt']] + linhas[1:]), encoding='utf-8')
    passos.append('changelog: nota do resumo composto')
else:
    passos.append('changelog (ja)')

C = pathlib.Path('android-wca/tools/conferir_apk.py')
c = C.read_text(encoding='utf-8')
anc = """    confere('o motor conhece a chave do resumo', tem(dex, 'notificacaoSemGrupo'))
"""
novo_anc = anc + """    # 16/12, 18:08, no aparelho: a marca do Android sozinha calava o perfil inteiro em ROM que
    # agrupa por conversa. Quem decide o resumo passou a ser o nucleo, olhando a contagem.
    confere('o resumo do grupo e decidido pelo texto, nao so pela marca',
            tem(dex, 'pareceResumo') and tem(dex, 'VOCAB_RESUMO')
            and D_CHAVE_RESUMO in ajuda and D_CHAVE_RESUMO in catalogo['pt'])
"""
if 'pareceResumo' in c:
    passos.append('conferir_apk (ja)')
else:
    assert c.count(anc) == 1, 'a ancora da chave do resumo mudou'
    c = c.replace(anc, novo_anc, 1)
    # a constante e' gerada do mesmo dado que entrou na guia: transcrito a mao, um acento
    # fora do lugar faz o cheque do apk falhar por motivo falso
    nada = "CHAVE_FILTROS = ("
    i = c.index(nada)
    pedaco, linha, partes = '', [], []
    # cada pedaco guarda o proprio espaco do fim: literal colado no python nao ganha
    # separador, e foi assim que a primeira versao desta ancora perdeu espaco no meio da frase
    for palavra in D['p2']['pt'].split(' '):
        if len(pedaco) + len(palavra) + 1 > 68:
            partes.append(pedaco)
            pedaco = ''
        pedaco += palavra + ' '
    partes.append(pedaco.rstrip())
    junta = ''.join(partes[:-1]) + partes[-1]
    assert junta == D['p2']['pt'], 'a quebra de linha comeu espaco: %r' % junta[:60]
    defs = ('# A frase da guia que explica como o resumo passou a ser reconhecido (16/12, 18:08).\n'
            '# Literal de proposito: o cheque roda contra o apk, nao contra a arvore.\n'
            'D_CHAVE_RESUMO = (\n')
    for parte in partes:
        defs += '    %s\n' % json.dumps(parte, ensure_ascii=False)
    defs += ')\n\n'
    c = c[:i] + defs + c[i:]
    C.write_text(c, encoding='utf-8')
    passos.append('conferir_apk: cheques do resumo composto')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
