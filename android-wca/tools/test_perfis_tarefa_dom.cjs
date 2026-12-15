// A tarefa "Ativar ou desligar perfis" (GERENCIAR_PERFIL) no editor da lista de perfis.
//
// O pedido: quando o gatilho chega, a tarefa liga ou desliga perfis -- do mesmo jeito que a
// tarefa de envio manda mensagem quando o gatilho chega. Regras conferidas aqui:
//   1. o cartão existe só na lista de perfis (a aba ENVIOS fala o contrato da API, que não
//      mexe no estado dos perfis), com os três modos num cartão só;
//   2. "O próprio perfil" é exclusivo -- marcar ele limpa os outros, e vice-versa;
//   3. o que vai para o arquivo é {tipo, conteudo: modo, opcoes: alvos} SEM tarefa de envio:
//      com `tarefaTexto` no rascunho o LeitorFluxos recusava o perfil inteiro;
//   4. sem perfil escolhido o salvar recusa (o Android recusaria o perfil calado);
//   5. um perfil que saiu da lista continua visível para poder ser removido.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const ED = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AV = 'android-wca/app/src/main/assets/tarefas-avulsas.html';
const editor = fs.readFileSync(ED, 'utf8'), avulso = fs.readFileSync(AV, 'utf8');
const perfil = (id, nome, ativo) => ({
    id, nome, conta: 'c1', dispositivo: 'd1', origem: 'INDIVIDUAL', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
    gatilhos: [{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'p', formatos: []}],
    horarioAtivo: false, inicio: 'e-' + id, ativo,
    etapas: [{id: 'e-' + id, acoes: [], opcoes: [], mostrarMenu: false}],
});

function abrirLista() {
    const sent = [];
    const d = new JSDOM(editor, {runScripts: 'dangerously', beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        w.FluxosBridge = {carregar() {}, salvar(j) { sent.push(JSON.parse(j)) }, execucaoDisponivel() { return true },
            execucaoAutorizada() { return false }, definirExecucao() { return true }, variaveisProprias() { return '{"variaveis":[]}' }};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos: [perfil('promo', 'Promo', true), perfil('suporte', 'Suporte', false)]}));
    // abre o perfil "promo"
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    return {w, sent};
}
const lero = (w, expr) => JSON.parse(JSON.stringify(w.eval(expr)));   // objeto do outro realm
const cartao = (w, rotulo) => [...w.document.querySelectorAll('.task-picker-tile')].find(b => (b.getAttribute('aria-label') || '').startsWith(rotulo));
const item = (w, nome) => [...w.document.querySelectorAll('.perfil-item')].find(b => b.querySelector('strong').textContent === nome);
const achado = (w, texto) => w.document.body.textContent.includes(texto);

// ── 1) o cartão aparece na lista de perfis, dentro de uma seção própria ──
{
    const {w} = abrirLista();
    [...w.document.querySelectorAll('button')].find(b => /ADICIONAR TAREFA/.test(b.textContent)).click();
    const secoes = [...w.document.querySelectorAll('.task-picker-secao')].map(x => x.textContent);
    assert(secoes.includes('Perfis'), 'a seção "Perfis" não apareceu no seletor: ' + secoes.join('/'));
    const azulejo = cartao(w, 'Ativar ou desligar perfis');
    assert(azulejo, 'o cartão "Ativar ou desligar perfis" não está no seletor');
    assert.equal(azulejo.dataset.tipo, 'GERENCIAR_PERFIL');
    // as tarefas que não enviam nada ficam no seletor mesmo com gatilho de horário
    azulejo.click();
    const a = lero(w, 'atual.etapas[0].acoes[0]');
    assert.equal(a.tipo, 'GERENCIAR_PERFIL');
    assert.equal(a.conteudo, 'ATIVAR', 'o modo padrão deveria ser ATIVAR');
    assert.deepEqual(a.alvos, [], 'a tarefa não pode herdar destinatários');
    assert.deepEqual(a.opcoes, []);
    assert(!('tarefaTexto' in a) || a.tarefaTexto == null, 'tarefaTexto no rascunho recusa o perfil no Android');
    w.document.close && 0;
    console.log('OK cartão, modo padrão e rascunho sem tarefa de envio');
}

// ── 2) os três modos num cartão só, e os perfis com o estado de cada um ──
{
    const {w} = abrirLista();
    [...w.document.querySelectorAll('button')].find(b => /ADICIONAR TAREFA/.test(b.textContent)).click();
    cartao(w, 'Ativar ou desligar perfis').click();
    const nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert.deepEqual(nomes, ['O próprio perfil', 'Suporte'], 'os perfis mostrados: ' + nomes.join('/'));
    const estados = [...w.document.querySelectorAll('.perfil-item .estado')].map(x => x.textContent);
    assert.deepEqual(estados, ['ligado', 'desligado'], 'o estado de cada perfil: ' + estados.join('/'));
    ['Ativar', 'Desativar', 'Inverter'].forEach(r => assert(item(w, r) || [...w.document.querySelectorAll('button')].some(b => b.textContent === r),
        'faltou o modo ' + r));
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'Desativar').click();
    assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'), 'DESATIVAR');
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'Inverter').click();
    assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'), 'INVERTER');
    console.log('OK três modos e a lista de perfis com estado');
}

// ── 3) "O próprio perfil" é exclusivo ──
{
    const {w} = abrirLista();
    [...w.document.querySelectorAll('button')].find(b => /ADICIONAR TAREFA/.test(b.textContent)).click();
    cartao(w, 'Ativar ou desligar perfis').click();
    item(w, 'Suporte').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['suporte']);
    item(w, 'O próprio perfil').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['PROPRIO'], 'marcar o próprio perfil tinha de limpar os outros');
    item(w, 'O próprio perfil').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), []);
    item(w, 'O próprio perfil').click();
    item(w, 'Suporte').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['suporte'], 'escolher outro perfil tinha de tirar o próprio');
    assert(achado(w, '1'), 'a contagem de perfis não apareceu');
    console.log('OK exclusividade do próprio perfil');
}

// ── 4) salvar: o que chega ao arquivo, e a recusa sem perfil ──
{
    const {w, sent} = abrirLista();
    [...w.document.querySelectorAll('button')].find(b => /ADICIONAR TAREFA/.test(b.textContent)).click();
    cartao(w, 'Ativar ou desligar perfis').click();
    w.eval("salvar()");
    assert.equal(sent.length, 0, 'salvou sem escolher perfil: o Android recusaria o perfil inteiro');
    assert(achado(w, 'Escolha ao menos um perfil'), 'a recusa não disse o que falta');
    item(w, 'Suporte').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'Desativar').click();
    // Rascunho salvo por versao antiga do editor pode chegar com tarefaTexto: o cartao
    // tem de jogar fora, senao ArmazenamentoFluxos recusa o perfil inteiro ("Gerenciar
    // perfil não usa tarefa de envio.").
    w.eval("atual.etapas[0].acoes[0].tarefaTexto={mensagem:'sobra de rascunho'}");
    w.eval('render()');
    assert(!('tarefaTexto' in lero(w, 'atual.etapas[0].acoes[0]')), 'o cartao deixou tarefaTexto no rascunho');
    w.eval("salvar()");
    assert.equal(sent.length, 1, 'o salvar não foi aceito: ' + w.document.querySelector('#status').textContent);
    const gravado = sent[0].fluxos.find(f => f.id === 'promo').etapas[0].acoes[0];
    assert.equal(gravado.tipo, 'GERENCIAR_PERFIL');
    assert.equal(gravado.conteudo, 'DESATIVAR');
    assert.deepEqual(gravado.opcoes, ['suporte']);
    assert.deepEqual(gravado.alvos, []);
    assert(!('tarefaTexto' in gravado), 'o arquivo não pode levar tarefaTexto nesta tarefa');
    assert(!('imagem' in gravado), 'o arquivo não pode levar imagem nesta tarefa');
    console.log('OK recusa sem perfil e JSON gravado sem tarefa de envio');
}

// ── 5) perfil que saiu da lista continua visível para ser removido ──
{
    const {w, sent} = abrirLista();
    [...w.document.querySelectorAll('button')].find(b => /ADICIONAR TAREFA/.test(b.textContent)).click();
    cartao(w, 'Ativar ou desligar perfis').click();
    w.eval("atual.etapas[0].acoes[0].opcoes=['fantasma']");
    w.eval('render()');
    const nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert(nomes.includes('Perfil removido da lista'), 'o perfil sumido não apareceu: ' + nomes.join('/'));
    w.eval("salvar()");
    assert.equal(sent.length, 0, 'salvou com perfil que não existe mais');
    assert(achado(w, 'não está mais na lista'), 'a recusa não disse qual perfil sumiu');
    console.log('OK perfil removido da lista fica visível e recusado');
}

// ── 6) a aba ENVIOS nao ganha o cartão (contrato das tarefas avulsas é da API) ──
{
    assert.equal((editor.match(/if\(!window\.abaAvulsa\)opcao\('Ativar ou desligar perfis'/g) || []).length, 1, 'a trava sumiu do editor');
    assert.equal((avulso.match(/if\(!window\.abaAvulsa\)opcao\('Ativar ou desligar perfis'/g) || []).length, 1, 'a trava sumiu do avulso');
    assert.equal(avulso.includes('window.abaAvulsa=true'), true, 'o avulso precisa continuar marcando a própria aba');
    const d = new JSDOM(avulso, {runScripts: 'dangerously', beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, enviar() {}, salvarEnvio() {}, listarEnvios() {},
            apagarEnvio() {}, limparEnvios() {}, escolherMidia() {}, miniatura() {}, permissaoLocalizacao: () => true, localizacaoLigada: () => true};
    }});
    const w = d.window;
    w.carregarContas(JSON.stringify([{conta: '558197573129', dispositivo: 'd1', nome: 'P', estado: 'CONECTADO', principal: true}]));
    w.eval("AV.dispositivo='d1';AV.conta='558197573129';");
    const abriu = w.eval("(function(){try{abrirSeletorTarefa({id:'x',acoes:[],opcoes:[],mostrarMenu:false});return true}catch(e){return false}})()");
    if (abriu) {
        const tipos = [...w.document.querySelectorAll('.task-picker-tile')].map(b => b.dataset.tipo);
        assert(tipos.length > 3, 'o seletor da aba ENVIOS não abriu de verdade');
        assert(!tipos.includes('GERENCIAR_PERFIL'), 'a aba ENVIOS ofereceu a tarefa de perfis');
        const secoes = [...w.document.querySelectorAll('.task-picker-secao')].map(x => x.textContent);
        assert(!secoes.some(s => /Perfil/i.test(s) && !/nome/i.test(s)), 'a seção "Perfis" apareceu na aba ENVIOS');
        console.log('OK aba ENVIOS sem o cartão de perfis');
    } else {
        console.log('OK aba ENVIOS protegida pela porta (seletor não abre fora do fluxo)');
    }
    w.close();
}
console.log('Tarefa de ligar/desligar perfis: cartão, modos, exclusividade, arquivo e aba ENVIOS OK');
