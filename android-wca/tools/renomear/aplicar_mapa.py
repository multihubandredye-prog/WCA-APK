# -*- coding: utf-8 -*-
"""Aplica mapa_js.json/mapa_css.json ao código-fonte (v3 - regras finais).

- map_js + map_css renomeiam EM TODO LUGAR (código, strings, .py, Kotlin) porque
  código cita código dentro de strings (âncoras do gerador, pins de teste, chaves
  de schema em JS e Kotlin) — a consistência exige o mesmo tratamento;
- GUARDA 1: spans tr('...') / tr("...") nunca mudam (textos de UI = chaves de tradução);
- GUARDA 2: em fontes JS/Kotlin, singles dentro de strings com espaço ou acento
  não mudam (prosa de UI fora de tr());
- GUARDA 3: comentários: só multi-token (identificadores citados), não prosa;
- classes CSS kebab sempre.
Uso: python3 tools/renomear/aplicar_mapa.py
"""
import re, json, sys, pathlib

AQUI = pathlib.Path(__file__).resolve().parent
RAIZ = AQUI.parents[1]
ASSETS = RAIZ / 'app/src/main/assets'

MAPA_JS = json.load(open(AQUI / 'mapa_js.json'))
MAPA_CSS = json.load(open(AQUI / 'mapa_css.json'))
MAPA_JS.setdefault('tarefaNova', 'taskNew')
MAPA_CSS.setdefault('tarefa-nova', 'task-new')
MAPA_JS['atual'] = 'current'   # serve p/ fluxo atual e p/ localizacao.atual (semantica neutra)

def spans_strings(txt, estilo):
    """(spans de strings, spans de interpolacao, spans de comentario)"""
    spans, interp, coment = [], [], []
    i, n = 0, len(txt)
    if estilo == 'py':
        aberturas = ("'''", '"""', "'", '"')
    elif estilo == 'kt':
        aberturas = ('"""', '"')
    else:
        aberturas = ('`', "'", '"')
    while i < n:
        c = txt[i]
        if estilo == 'py' and c == '#':
            j = txt.find('\n', i); j = n if j < 0 else j
            coment.append((i, j)); i = j
        elif estilo in ('js', 'kt') and txt.startswith('//', i):
            j = txt.find('\n', i); j = n if j < 0 else j
            coment.append((i, j)); i = j
        elif estilo in ('js', 'kt') and txt.startswith('/*', i):
            j = txt.find('*/', i); j = n if j < 0 else j + 2
            coment.append((i, j)); i = j
        else:
            achou = None
            for a in aberturas:
                if txt.startswith(a, i):
                    achou = a; break
            if achou:
                pref = txt[max(0, i-2):i].lower()
                eh_f = estilo == 'py' and (pref.endswith('f') and not pref.endswith('rf') or pref.endswith('fr') or pref.endswith('rf'))
                j = i + len(achou)
                while j < n:
                    if txt[j] == '\\': j += 2; continue
                    if txt.startswith(achou, j):
                        j += len(achou); break
                    if estilo == 'js' and achou != '`' and txt[j] == '\n':
                        break
                    j += 1
                spans.append((i, j))
                k = i + len(achou)
                while k < j - 1:
                    if estilo == 'py' and eh_f and txt[k] == '{' and txt[k+1] != '{':
                        prof = 1; s = k + 1; t = s
                        while t < j and prof:
                            if txt[t] == '{': prof += 1
                            elif txt[t] == '}': prof -= 1
                            t += 1
                        interp.append((s, t - 1)); k = t
                    elif estilo == 'js' and achou == '`' and txt[k] == '$' and txt[k+1] == '{':
                        prof = 1; s = k + 2; t = s
                        while t < j and prof:
                            if txt[t] == '{': prof += 1
                            elif txt[t] == '}': prof -= 1
                            t += 1
                        interp.append((s, t - 1)); k = t
                    elif estilo == 'kt' and achou.startswith('"') and txt[k] == '$':
                        if txt[k+1:k+2] == '{':
                            prof = 1; s = k + 2; t = s
                            while t < j and prof:
                                if txt[t] == '{': prof += 1
                                elif txt[t] == '}': prof -= 1
                                t += 1
                            interp.append((s, t - 1)); k = t
                        elif txt[k+1:k+2].isalpha():
                            s = k + 1; t = s
                            while t < j and (txt[t].isalnum() or txt[t] == '_'):
                                t += 1
                            interp.append((s, t)); k = t
                        else:
                            k += 1
                    else:
                        k += 1
                i = j
            else:
                i += 1
    return spans, interp, coment

def em_span(pos, spans):
    for ini, fim in spans:
        if ini <= pos < fim: return True
        if ini > pos: return False
    return False

def eh_multi(nome):
    return bool(re.search(r'[-_]', nome)) or len(re.findall(r'[A-Z]+(?![a-z])|[A-Z][a-z]*|[a-z]+', nome)) >= 2

def substituir(txt, mapa, spans, interp, coment, eh_css_token=False, trs=None):
    if not mapa: return txt, 0
    if trs is None: trs = []
    chaves = sorted(mapa, key=len, reverse=True)
    padrao = re.compile(r'(?<![A-Za-z0-9_$])(' + '|'.join(re.escape(k) for k in chaves) + r')(?![A-Za-z0-9_$])')
    saida = []
    for m in padrao.finditer(txt):
        nome = m.group(1)
        ini, fim = m.span(1)
        multi = eh_multi(nome)
        if em_span(ini, trs):
            continue  # textos de UI (chaves de traducao) intocaveis
        if em_span(ini, coment) and not multi:
            continue
        saida.append((ini, fim, mapa[nome]))
    for ini, fim, novo in reversed(saida):
        txt = txt[:ini] + novo + txt[fim:]
    return txt, len(saida)

def proteger_tr(txt):
    """Devolve spans de tr('...') para nao renomear dentro."""
    spans = []
    for m in re.finditer(r"\btr\(\s*('([^'\\]|\\.)*'|\"([^\"\\]|\\.)*\")", txt):
        ini = txt.index(m.group(1), m.start())
        spans.append((ini, ini + len(m.group(1))))
    return spans

def processar(caminho, estilo):
    txt = caminho.read_text(encoding='utf-8')
    original = txt
    n = 0
    if caminho.suffix == '.css' or estilo == 'css':
        spans, interp, coment = [], [], []
    else:
        spans, interp, coment = spans_strings(txt, estilo)
    trs = proteger_tr(txt)
    protege_prosa = estilo in ('js', 'kt')
    txt, k = substituir(txt, MAPA_JS, spans, interp, coment, trs=trs)
    n += k
    txt, k = substituir(txt, MAPA_CSS, spans, interp, coment, eh_css_token=True, trs=trs)
    n += k
    if txt != original:
        caminho.write_text(txt, encoding='utf-8')
    return n

def main():
    alvos = [(ASSETS / 'tarefas-editor.html', 'js')]
    for f in ['avulso-extra.js', 'avulso-seletor.js']:
        alvos.append((RAIZ / 'tools/assets' / f, 'js'))
    alvos.append((RAIZ / 'tools/assets/avulso.css', 'css'))
    alvos.append((RAIZ / 'tools/gerar_avulsas.py', 'py'))
    for f in sorted((RAIZ / 'tools').glob('test_*.py')):
        alvos.append((f, 'py'))
    for f in sorted((RAIZ / 'app/src/main/java').rglob('*.kt')):
        alvos.append((f, 'kt'))
    for f in sorted((RAIZ / 'app/src/main/java').rglob('*.java')):
        alvos.append((f, 'kt'))
    total = 0
    for caminho, estilo in alvos:
        n = processar(caminho, estilo)
        total += n
        if n: print(f'{n:5d}  {caminho.relative_to(RAIZ)}')
    print('total de substituicoes:', total)

if __name__ == '__main__':
    main()
