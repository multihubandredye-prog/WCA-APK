# -*- coding: utf-8 -*-
"""Bloco 8 do teste de tela: a trilha dos avisos que chegaram."""
import pathlib

ARQ = pathlib.Path('android-wca/tools/test_notificacao_dom.cjs')
bruto = ARQ.read_text(encoding='utf-8')

NOVO = r"""// 8 -- 16/12, cobrado no aparelho: o cartao precisa dizer se o aviso CHEGOU ao WCA.
// Sem isso "o perfil nao acionou" e "o Android nao entregou" sao a mesma tela.
{
    const {w} = abrir(ED, false, true);
    w.FluxosBridge.ouvinteNotificacoesConectado = () => true;
    w.FluxosBridge.avisosRecentes = () => JSON.stringify([
        {pacote: 'com.whatsapp.w4b', app: 'WhatsApp Business', titulo: 'Andredye: bom dia', quando: Date.now(), novo: 'true', resultado: 'EXECUTOU|FIM|1|0|'},
        {pacote: 'com.ubercab', app: 'Uber', titulo: 'Seu motorista chegou', quando: Date.now() - 60000, novo: 'true', resultado: 'SEM_PERFIL_CORRESPONDENTE'},
    ]);
    cartaoAviso(w);
    let texto = tela(w);
    assert.ok(texto.includes('AVISOS RECEBIDOS PELO WCA'), 'a trilha nao aparece no cartao do gatilho');
    assert.ok(texto.includes('WhatsApp Business') && texto.includes('Andredye: bom dia'),
              'o aviso nao saiu com aplicativo e titulo');
    assert.ok(texto.includes('EXECUTOU'), 'a resposta do motor nao virou rótulo legivel');
    assert.ok(texto.includes('NÃO CASOU COM NENHUM PERFIL'), 'SEM_PERFIL_CORRESPONDENTE continuou codigo de programador');
    assert.ok(botao(w, 'ATUALIZAR'), 'a trilha nao tem como atualizar sem reabrir o perfil');
    assert.ok(!texto.includes('Nenhum aviso chegou'), 'a nota de lista vazia apareceu com a trilha cheia');
    // ouvinte caido (o caso do APK atualizado): a nota diz o que fazer, nao culpa o perfil
    w.FluxosBridge.ouvinteNotificacoesConectado = () => false;
    w.FluxosBridge.avisosRecentes = () => '[]';
    botao(w, 'ATUALIZAR').click();
    texto = tela(w);
    assert.ok(texto.includes('não está conectado ao sistema'),
              'com o ouvinte desconectado a tela nao explica o rebind: ' + texto.slice(0, 200));
    assert.ok(!texto.includes('Nenhum aviso chegou ao WCA desde'), 'a nota errada saiu para ouvinte caido');
    // sem ponte nenhuma (navegador avulso) a trilha fica vazia e nao quebra a pagina
    const {w: nu} = abrir(ED, false, true);
    cartaoAviso(nu);
    assert.ok(tela(nu).includes('AVISOS RECEBIDOS PELO WCA'), 'sem trilha o cartao perdeu a secao');
    nu.window.close();
    w.window.close();
}
console.log('Notificação de aplicativo: seletor com ícone e busca, permissão na tela inicial, rascunho limpo, resumo e trilha de avisos OK');
"""
antigo = "console.log('Notificação de aplicativo: seletor com ícone e busca, permissão na tela inicial, rascunho limpo e resumo OK');"
assert bruto.count(antigo) == 1, 'ancora do console.log'
ARQ.write_text(bruto.replace(antigo, NOVO, 1), encoding='utf-8')
print('bloco 8 acrescentado')
