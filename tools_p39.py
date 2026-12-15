# -*- coding: utf-8 -*-
"""1.1.119 -- test_notificacao_dom.cjs: o bloco 8 cobrava a lista na tela, agora cobra o contrario."""
import pathlib

p = pathlib.Path('android-wca/tools/test_notificacao_dom.cjs')
s = p.read_text(encoding='utf-8')
ini = s.index('// 8 -- 16/12, cobrado no aparelho: o cartao precisa dizer se o aviso CHEGOU ao WCA.')
fim = s.index('// 9 -- 16/12, com o print da "Caixa de Diálogo"')
novo = '''// 8 -- 16/12, 16:45, print do bloco "AVISOS RECEBIDOS PELO WCA": "no caso em questao tambem essas
// informacoes nao sao necesarias, nao e' necessario ter isso". A lista saiu do cartao. O que fica
// guardado aqui e' o outro lado do corte: o registro continua no aparelho e a ponte continua
// respondendo -- e' o que deixa a tela voltar um dia sem mexer na coleta.
{
    const {w} = abrir(ED, false, true);
    w.FluxosBridge.ouvinteNotificacoesConectado = () => true;
    w.FluxosBridge.avisosRecentes = () => JSON.stringify([
        {pacote: 'com.whatsapp.w4b', app: 'WhatsApp Business', titulo: 'Andredye: bom dia', quando: Date.now(), novo: 'true', resultado: 'EXECUTOU|FIM|1|0|'},
        {pacote: 'com.ubercab', app: 'Uber', titulo: 'Seu motorista chegou', quando: Date.now() - 60000, novo: 'true', resultado: 'SEM_PERFIL_CORRESPONDENTE'},
    ]);
    cartaoAviso(w);
    const texto = tela(w);
    assert.ok(!texto.includes('AVISOS RECEBIDOS'), 'a lista voltou para o cartao');
    assert.ok(!texto.includes('EXECUTOU'), 'um resultado do motor apareceu na tela do gatilho');
    assert.equal(w.document.querySelectorAll('.app-trilho, .app-trilho-linha, .app-trilho-marca').length, 0,
                 'sobrou markup da trilha no DOM');
    // os filtros que decidem o aviso continuam no cartao -- e o de resumo vem ligado
    const opcoes = [...w.document.querySelectorAll('.option')].map(n => n.textContent);
    assert.ok(opcoes.some(t => t.includes('Só notificações novas')), 'sumiu o filtro de repostagem');
    assert.ok(opcoes.some(t => t.includes('Ignorar o resumo do grupo')), 'sumiu o filtro de resumo');
    // a ponte fica: sem ela o corte seria perder o registro, nao so' a lista
    assert.equal(typeof w.FluxosBridge.avisosRecentes, 'function', 'a ponte deixou de expor o registro');
    w.window.close();
    // navegador avulso, sem ponte nenhuma: a pagina continua montando o cartao
    const {w: nu} = abrir(ED, false, true);
    cartaoAviso(nu);
    assert.ok(!tela(nu).includes('AVISOS RECEBIDOS'), 'sem ponte a lista apareceu mesmo assim');
    assert.ok(tela(nu).includes('SELECIONAR APLICATIVO'), 'sem avisos registrados o cartao nao montou');
    nu.window.close();
}
'''
p.write_text(s[:ini] + novo + s[fim:], encoding='utf-8')
print('bloco 8 reescrito')
q = p.read_text(encoding='utf-8')
antigo = "resumo e trilha de avisos OK"
novo_log = "e a lista de avisos ficou fora da tela"
if antigo in q:
    p.write_text(q.replace(antigo, novo_log), encoding='utf-8')
    print('console.log ajustado')
