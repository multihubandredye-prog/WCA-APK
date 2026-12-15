# -*- coding: utf-8 -*-
"""1.1.115 -- o Flash de segundos em branco nao pode travar o rascunho."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
DOM = pathlib.Path('android-wca/tools/test_notificacao_dom.cjs')


def um(caminho, antigo, novo, nome):
    bruto = caminho.read_text(encoding='utf-8')
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    caminho.write_text(bruto.replace(antigo, novo, 1), encoding='utf-8')
    print('  ok:', nome)


# Bug achado pela prova de tela (16/12): um perfil com gatilho de notificacao e UMA tarefa de
# Flash nao salvava -- a regra de conteudo obrigatorio nao tem Flash na lista de isencao, entao
# "Preencha todas as tarefas." aparecia para quem deixou os segundos em branco (o cartao diz
# que em branco usa o padrao das Configuracoes). Com o texto livre do cartao entao nao adiantava
# nada: o perfil nao era gravado.
um(ARQ,
   """if(!String(a.conteudo||'').trim()&&a.tipo!=='LOCALIZACAO'&&""",
   """if(!String(a.conteudo||'').trim()&&a.tipo!=='FLASH'&&a.tipo!=='LOCALIZACAO'&&""",
   'Flash isento do conteudo obrigatorio')

# ------------------------------------------------------------------ bloco 9: lookup certo
antigo = """    const campoTitulo = legenda(w, 'Título do cartão');
    assert.ok(campoTitulo, 'o campo do titulo nao e uma caixa de texto');"""
novo = """    // o painel de variaveis entra na linha do campo (label, var-linha, input), entao o
    // irmao do rotulo e o painel -- o campo vem depois dele.
    const depoisDoRotulo = (rotulo) => {
        let n = [...w.document.querySelectorAll('label')].find(x => (x.textContent || '').includes(rotulo));
        while (n && n.tagName !== 'INPUT') n = n.nextElementSibling;
        return n;
    };
    const campoTitulo = depoisDoRotulo('Título do cartão');
    assert.ok(campoTitulo, 'o campo do titulo nao e uma caixa de texto');"""
assert DOM.read_text(encoding='utf-8').count(antigo) == 1
DOM.write_text(DOM.read_text(encoding='utf-8').replace(antigo, novo, 1), encoding='utf-8')
print('  ok: lookup do campo')

antigo2 = """    w.eval('salvar()');
    const tarefa = enviados[enviados.length - 1].fluxos[0].etapas[0].acoes[0];"""
novo2 = """    w.eval('salvar()');
    assert.ok(enviados.length, 'o perfil de aviso com uma tarefa de Flash nao salvou: '
        + (w.document.querySelector('.problemas-overlay') || {textContent: ''}).textContent.replace(/\\s+/g, ' ').slice(0, 200));
    const tarefa = enviados[enviados.length - 1].fluxos[0].etapas[0].acoes[0];"""
assert DOM.read_text(encoding='utf-8').count(antigo2) == 1
DOM.write_text(DOM.read_text(encoding='utf-8').replace(antigo2, novo2, 1), encoding='utf-8')
print('  ok: prova de que salvou')
