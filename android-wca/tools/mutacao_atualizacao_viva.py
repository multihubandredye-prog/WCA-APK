# -*- coding: utf-8 -*-
"""Prova de que as guardas da renovação ao vivo da tela PERFIS mordem.

    python3 android-wca/tools/mutacao_atualizacao_viva.py

Cada mutacao replica um jeito plausivel de estragar o que foi pedido no aparelho
em 15/12: "ele desativa, so que nao em tempo real com o aplicativo aberto".

  contrato -> tools/test_atualizacao_viva.py   (o caminho Kotlin + o nome da ponte)
  dom      -> tools/test_atualizacao_viva_dom.cjs (a pagina real no jsdom)

As duas guardas rodam de verdade; nada aqui reimplementa a logica conferida.
"""
from __future__ import annotations

import os
import pathlib
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[1]          # android-wca/
PROJ = RAIZ.parent                                          # raiz do repositorio
EDITOR = RAIZ / 'app/src/main/assets/tarefas-editor.html'
TELA = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/TelaTarefas.kt'
ARMAZEN = RAIZ / 'app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt'

GUARDAS = {
    'contrato': [sys.executable, '-m', 'unittest', 'tools.test_atualizacao_viva'],
    'dom': ['node', 'android-wca/tools/test_atualizacao_viva_dom.cjs'],
}
AMB = dict(os.environ, WCA_SEM_MUTANTES='1')

ESCRITA = ('        try { out.write(json.toByteArray(Charsets.UTF_8)); a.finishWrite(out); '
           'LeitorFluxos.invalidar(); lidoMarca = ""; lidoTexto = "" }\n'
           '        catch (e: Exception) { a.failWrite(out); throw e }\n'
           '        anunciarMudanca()')

MUTACOES = [
    # --- o anuncio na gravacao ---
    ('anuncia antes de o arquivo estar gravado', ARMAZEN, ESCRITA,
     '        anunciarMudanca()\n' + ESCRITA.replace('\n        anunciarMudanca()', ''), 'contrato'),
    ('grava e nao anuncia ninguem', ARMAZEN, ESCRITA,
     ESCRITA.replace('\n        anunciarMudanca()', ''), 'contrato'),
    ('um ouvinte quebrado derruba o salvar', ARMAZEN,
     'private fun anunciarMudanca() { for (o in ouvintes) runCatching { o() } }',
     'private fun anunciarMudanca() { for (o in ouvintes) o() }', 'contrato'),
    ('trocarAtivos anuncia por fora também', ARMAZEN,
     '        if (esperado.isNotEmpty()) salvar(c, raiz.toString())',
     '        if (esperado.isNotEmpty()) { salvar(c, raiz.toString()); anunciarMudanca() }', 'contrato'),
    # --- a janela ---
    ('a janela fecha e continua no registro', TELA,
     'fun encerrar() { ArmazenamentoFluxos.deixarDeOuvir(ouvirPerfis); main.removeCallbacks(puxarPerfis); encerrada=true;',
     'fun encerrar() { encerrada=true;', 'contrato'),
    ('a janela nunca se registra', TELA, 'ArmazenamentoFluxos.aoMudar(ouvirPerfis)',
     'ArmazenamentoFluxos.deixarDeOuvir(ouvirPerfis)', 'contrato'),
    ('a leitura vai para o fio que anunciou', TELA,
     '        worker.execute {\n            val bruto = runCatching { ArmazenamentoFluxos.listar(activity.applicationContext) }.getOrNull() ?: return@execute',
     '        val bruto = runCatching { ArmazenamentoFluxos.listar(activity.applicationContext) }.getOrNull() ?: return@Runnable',
     'contrato'),
    ('cada perfil do evento refaz a tela uma vez', TELA,
     'main.removeCallbacks(puxarPerfis); main.postDelayed(puxarPerfis, 160L)',
     'main.post(puxarPerfis)', 'contrato'),
    ('a ponte chama um nome que a pagina nao tem', TELA,
     'js("perfisMudaram(${JSONObject.quote(bruto)})")',
     'js("perfisAtualizam(${JSONObject.quote(bruto)})")', 'contrato'),
    ('renova depois de a janela ter fechado', TELA,
     '        if (encerrada || activity.isFinishing || activity.isDestroyed) return@Runnable',
     '        if (false) return@Runnable', 'contrato'),
    # --- a pagina ---
    ('a pagina se refaz por um interruptor', EDITOR,
     'if(reestruturou){render();window.scrollTo(0,y);return}',
     'render();window.scrollTo(0,y);return', 'dom'),
    ('refazer a estrutura joga a rolagem no topo', EDITOR,
     'if(reestruturou){render();window.scrollTo(0,y);return}',
     'if(reestruturou){render();return}', 'dom'),
    # a pagina de hoje nunca chega na renovaao in-place com ordem diferente (a checagem de
    # estrutura e' posicional), entao quem pinca isso e' o contrato, nao o DOM.
    ('a linha é achada por posição', EDITOR,
     'd.fluxos.forEach(f=>{const row=linhas.find(x=>x.dataset.perfil===f.id);if(!row)return;',
     'd.fluxos.forEach((f,i)=>{const row=linhas[i];if(!row)return;', 'contrato'),
    ('o editor aberto é picado pela renovação', EDITOR,
     'if(atual||seletor||seletorTarefa||catalogo||galeria||gravando||alternando){',
     'if(false){', 'dom'),
    ('o editor volta a gravar a foto antiga dos outros perfis', EDITOR,
     'if(atual&&!gravando)d.fluxos.forEach(g=>{if(g.id===atual.id)return;const f=documento.fluxos.find(x=>x.id===g.id);if(f)f.ativo=!!g.ativo});',
     '', 'dom'),
    ('o eco pisa no toque de quem está gravando', EDITOR,
     'if(atual||seletor||seletorTarefa||catalogo||galeria||gravando||alternando){',
     'if(atual||seletor||seletorTarefa||catalogo||galeria){', 'dom'),
    ('a linha que mudou não avisa nada', EDITOR, '@keyframes liveProfile{0%{background:rgba(181,251,42,.18)}100%{background:transparent}}',
     '', 'contrato'),
    ('a renovação aceita documento de outra versão', EDITOR,
     "if(!d||d.versao!==1||!Array.isArray(d.fluxos))return;\n if(atual||",
     "if(!d||!Array.isArray(d.fluxos))return;\n if(atual||", 'dom'),
]


def roda(kind: str):
    onde = PROJ if kind == 'dom' else RAIZ      # o teste DOM abre o HTML pelo caminho do repo
    r = subprocess.run(GUARDAS[kind], capture_output=True, text=True, cwd=str(onde), timeout=1800, env=AMB)
    saida = (r.stdout or '') + (r.stderr or '')
    ruins = [l.strip() for l in saida.splitlines() if l.startswith(('FAIL:', 'ERROR:'))]
    ultimo = saida.strip().splitlines()[-1] if saida.strip() else ''
    return r.returncode == 0, '\n'.join(ruins) or ultimo


def principal() -> int:
    originais = {arq: arq.read_text(encoding='utf-8') for arq in {m[1] for m in MUTACOES}}

    def restaurar():
        for arq, texto in originais.items():
            arq.write_text(texto, encoding='utf-8')

    print('controle (arquivos intactos):')
    for kind in ('contrato', 'dom'):
        passou, motivo = roda(kind)
        print('  %-9s %s' % (kind, 'PASSOU' if passou else 'FALHOU: %s' % str(motivo)[:120]))
        if not passou:
            restaurar(); return 1

    pegas = 0
    for nome, arq, ancora, para, kind in MUTACOES:
        restaurar()
        if originais[arq].count(ancora) != 1:
            restaurar()
            raise AssertionError('ancora morta (%dx): %s em %s' % (originais[arq].count(ancora), ancora[:60], arq.name))
        arq.write_text(originais[arq].replace(ancora, para, 1), encoding='utf-8')
        passou, motivo = roda(kind)
        caiu = not passou
        pegas += 1 if caiu else 0
        print('  %-9s %s' % ('PEGO' if caiu else 'NAO PEGO', nome))
        if caiu:
            print('     %s' % str(motivo).replace('\n', ' | ')[:150])
        else:
            print('     A GUARDA NAO MORDEU: %s' % kind)
    restaurar()
    finais = all(roda(kind)[0] for kind in ('contrato', 'dom'))
    print('resultado: %d/%d mutacoes pegas | arapuca restaurada: %s'
          % (pegas, len(MUTACOES), 'OK' if finais else 'QUEBRADA'))
    return 0 if pegas == len(MUTACOES) and finais else 1


if __name__ == '__main__':
    sys.exit(principal())
