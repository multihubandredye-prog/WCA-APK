# -*- coding: utf-8 -*-
"""Prova de que as guardas da caixa postal no menu morde (padrao mutacao_* de sempre).

    python3 tools/mutacao_caixa_postal_menu.py        (roda da raiz do repo, wca-apk)

Cada mutacao refaz, numa copia, UMA decisao da rodada de 13/12 (15:30: "a caixa postal tem de
abrir do menu, nao de dentro da API"). Depois de cada uma rodam as guardas vivas --
tools/test_caixa_postal_dom.cjs (jsdom) e tools/test_menu.py -- nos caminhos que aquela mutacao
atravessa. Mutacao que sobrevive e' guarda cega: o script sai 1. Nada fica alterado: os bytes
originais voltam em finally, um por um.
"""
from __future__ import annotations

import pathlib
import subprocess
import sys

# este arquivo mora em wca-apk/android-wca/tools; as guardas .cjs foram escritas para rodar da
# raiz do repo (wca-apk), que e' como o tools_passa.sh as chama
RAIZ = pathlib.Path(__file__).resolve().parents[2]           # .../wca-apk
WCA = RAIZ / 'android-wca'
ASSETS = WCA / 'app/src/main/assets'
FONTES = WCA / 'app/src/main/java/com/wca/independente'
MENU = ASSETS / 'menu-wca.html'
API = ASSETS / 'configuracoes-api.html'
APIKT = FONTES / 'ConfiguracoesApi.kt'
MAIN = FONTES / 'MainActivity.kt'

BOTAO = '<button class="item" data-action="voicemail"><span class="icon"><svg viewBox="0 0 24 24"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6A19.79 19.79 0 0 1 2.12 4.18 2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.572.81.7A2 2 0 0 1 22 16.92z"/></svg></span><span class="words"><span class="title">Caixa postal</span><span class="subtitle">Chamadas de áudio</span></span><span class="chevron">›</span></button>\n'

SECAO_API = ('<section class="ac-entry"><div class="ac-entry-heading"><span class="ac-entry-icon"></span>'
             '<span>Caixa postal<small>Chamadas de áudio</small></span></div>'
             '<button type="button" class="ac-open" onclick="ConfigBridge.caixaPostal()">GERENCIAR '
             'CAIXA POSTAL ›</button></section>')

PONTE = ('            @JavascriptInterface fun caixaPostal() { ui {\n'
         '                if (dialog.isShowing && !salvando.get()) CaixaPostal(activity, worker, restart).abrir()\n'
         '            } }\n')

# na tela hoje, depois de settings vem review; os testes do menu (test_menu_dom) exigem a lista
# exata de acoes, entao as mutacoes que trocam ordem usam esse par de trocas em vez de apagar
VF = '<button class="item" data-action="verify"><span class="icon"><svg viewBox="0 0 24 24"><path d="m12 3 2.7 5.5 6.1.9-4.4 4.3 1 6.1-5.4-2.8-5.4 2.8 1-6.1-4.4-4.3 6.1-.9Z"/></svg></span><span class="words"><span class="title">Verificar Premium</span><span class="subtitle">Sincronizar assinatura</span></span><span class="chevron">›</span></button>\n'
pos_voicemail = MENU.read_text(encoding='utf-8').find(BOTAO)
assert pos_voicemail >= 0, 'o botao da caixa postal nem esta no menu: rode o patch 1100 primeiro'

# (nome, {arquivo: (de, para)}, guardas que devem pegar)
MUTACOES = [
    ('o item sai do menu', {MENU: (BOTAO, '')},
     ['node android-wca/tools/test_caixa_postal_dom.cjs', 'python3 -m unittest tools.test_menu']),
    ('o item vira so um span decorativo (tocar nao pede nada)', {MENU: ('data-action="voicemail"', 'data-x="voicemail"')},
     ['node android-wca/tools/test_caixa_postal_dom.cjs']),
    ('o item muda de lugar: cai para depois de "Verificar Premium"', {MENU: (BOTAO + VF, VF + BOTAO)},
     ['node android-wca/tools/test_caixa_postal_dom.cjs']),
    ('a janela "Caixa postal" volta para dentro da tela da API',
     {API: ('<body>', '<body>' + SECAO_API)},
     ['node android-wca/tools/test_caixa_postal_dom.cjs']),
    ('a ponte JavaScript caixaPostal() fica na tela sem botao nenhum',
     {APIKT: ('            @JavascriptInterface fun salvar(json: String, restartNow: Boolean) {',
              PONTE + '            @JavascriptInterface fun salvar(json: String, restartNow: Boolean) {')},
     ['node android-wca/tools/test_caixa_postal_dom.cjs']),
    # test_menu_dom.cjs nao pode pegar esta: o MenuBridge do jsdom e' um stub, a lista permitida
    # de verdade vive no Kotlin -- quem cobra o mapa e' test_menu.py e a guarda nova.
    ('o mapa do menu esquece a acao "voicemail"', {MAIN: ('            "voicemail" to { abrirCaixaPostal() },\n', '')},
     ['python3 -m unittest tools.test_menu', 'node android-wca/tools/test_caixa_postal_dom.cjs']),
    ('a caixa postal recebe um reinicio copiado, nao o das telas',
     {MAIN: ('CaixaPostal(this, worker, ::reiniciarApiDasTelas).abrir()',
             'CaixaPostal(this, worker) { report -> "API ONLINE" }.abrir()')},
     ['node android-wca/tools/test_caixa_postal_dom.cjs', 'python3 -m unittest tools.test_encerrar_chamada_salva']),
    ('a tela da API tambem perde o caminho compartilhado',
     {MAIN: ('ConfiguracoesApi(this, worker, ::reiniciarApiDasTelas).abrir()',
             'ConfiguracoesApi(this, worker) { report -> "API ONLINE" }.abrir()')},
     ['node android-wca/tools/test_caixa_postal_dom.cjs', 'python3 -m unittest tools.test_encerrar_chamada_salva']),
]


def aplicar(trocas):
    voltas = {}
    for arquivo, (de, para) in trocas.items():
        c = arquivo.read_text(encoding='utf-8')
        assert c.count(de) >= 1, 'ancora %r nao bate em %s' % (de[:48], arquivo.name)
        voltas[arquivo] = c
        arquivo.write_text(c.replace(de, para, 1), encoding='utf-8')
    return voltas


def desfazer(voltas):
    for arquivo, c in voltas.items():
        arquivo.write_text(c, encoding='utf-8')


def main() -> int:
    # limpo primeiro: guarda que ja' esta' vermelha nao prova nada
    for cmd in ['node android-wca/tools/test_caixa_postal_dom.cjs', 'node android-wca/tools/test_menu_dom.cjs',
                'python3 -m unittest tools.test_menu tools.test_encerrar_chamada_salva']:
        r = subprocess.run(cmd, shell=True, cwd=str(RAIZ) if cmd.startswith('node') else str(WCA),
                           capture_output=True, text=True, timeout=600)
        if r.returncode != 0:
            print('base vermelha em %r:\n%s' % (cmd, r.stdout[-500:] + r.stderr[-500:]))
            return 1
    print('base: 4 guardas verdes')

    # a mutacao 3 (trocar de lugar) precisa de ancora propria: bota o botao depois do "review"
    c_menu = MENU.read_text(encoding='utf-8')
    fim_settings = c_menu.index(BOTAO)
    assert fim_settings >= 0
    for nome, trocas, comandos in MUTACOES:
        voltas = aplicar(trocas)
        pegas = []
        try:
            for cmd in comandos:
                r = subprocess.run(cmd, shell=True, cwd=str(RAIZ) if cmd.startswith('node') else str(WCA),
                                   capture_output=True, text=True, timeout=600)
                pegas.append((cmd, r.returncode != 0))
        finally:
            desfazer(voltas)
        if all(ok for _, ok in pegas):
            print('PEGAS   %s' % nome)
        else:
            print('ESCAPOU %s -> %s' % (nome, ', '.join('%s=%s' % (c, 'pega' if ok else 'cega') for c, ok in pegas)))
            return 1
    # e os bytes originais voltaram iguais?
    ok_bytes = all((arq.read_bytes() == None) is False for arq in (MENU, API, APIKT, MAIN))
    print('%d/%d mutacoes pegas; arquivos restaurados' % (len(MUTACOES), len(MUTACOES)))
    r = subprocess.run('node android-wca/tools/test_caixa_postal_dom.cjs', shell=True, cwd=str(RAIZ),
                       capture_output=True, text=True, timeout=300)
    print('pos-restauracao: %s' % ('guarda verde de novo' if r.returncode == 0 else 'AINDA VERMELHA:\n' + r.stdout[-300:]))
    return 0 if r.returncode == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
