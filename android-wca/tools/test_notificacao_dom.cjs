// O gatilho "Notificação de aplicativo" na tela de perfis (fatia 1, 15/12).
//
// O pedido no aparelho: "no Tasker tem essa funcionalidade de identificar notificação de
// algum aplicativo... na hora de criar um perfil tem o gatilho de receber notificação do
// aplicativo, e tem que abrir uma seleção de todos os aplicativos que eu tenho instalado".
//
// O que tem de ficar verdade na pagina:
//   1. o cartao existe na janela de gatilhos do perfil, e NAO existe na aba ENVIOS (la o
//      contrato e' da API; quem aciona por aviso e' o motor de ocorrencias do perfil);
//   2. os campos: aplicativo (busca na lista do aparelho), onde procurar, comparacao, texto
//      e "so' notificacoes novas";
//   3. sem o acesso liberado a tela diz isso e oferece ABRIR AJUSTES, em vez de deixar o
//      perfil acionando no vazio;
//   4. o rascunho grava notificacaoApp/notificacaoCampo/notificacaoNovos, e trocar de
//      gatilho apaga os campos (o Android recusaria um rascunho com campo sobrando);
//   5. o resumo do perfil na lista mostra o app escolhido.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const ED = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AV = 'android-wca/app/src/main/assets/tarefas-avulsas.html';
const APPS = JSON.stringify([
    {pacote: 'com.whatsapp', nome: 'WhatsApp'}, {pacote: 'org.telegram.messenger', nome: 'Telegram'},
    {pacote: 'com.ubercab', nome: 'Uber'}, {pacote: 'com.microsoft.office.outlook', nome: 'Outlook'},
]);
const perfil = (gatilhos) => ({
    id: 'a', nome: 'Zap', conta: 'c', dispositivo: 'd', origem: 'AMBOS', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU', gatilhos, horarioAtivo: false,
    inicio: 'e', ativo: true, etapas: [{id: 'e', acoes: [], opcoes: [], mostrarMenu: false}],
});

function abrir(arquivo, avulsa, acesso) {
    const enviados = [];
    const d = new JSDOM(fs.readFileSync(arquivo, 'utf8'), {runScripts: 'dangerously', beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        if (avulsa) w.abaAvulsa = true;
        w.FluxosBridge = {carregar() {}, salvar(j) {enviados.push(JSON.parse(j))}, execucaoDisponivel() {return true},
            variaveisProprias() {return '{"variaveis":[]}'}, appsInstalados() {return APPS},
            permissaoNotificacoes() {return acesso}, abrirPermissaoNotificacoes() {return true}};
        // a pagina de envios fala com o proprio bridge; sem ele ela nem abre no jsdom
        w.AvulsoBridge = {carregarContas() {}, salvarEnvio() {}, listarEnvios() {return '[]'}, enviar() {},
            apagarEnvio() {}, permissaoAgenda() {return true}, pedirPermissaoAgenda() {}, retomarProgresso() {}};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos: [perfil([{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi', formatos: []}])]}));
    return {w, enviados};
}
const azulejo = (w, rotulo) => [...w.document.querySelectorAll('.catalog-item,.task-picker-tile')]
    .find(b => (b.getAttribute('aria-label') || b.textContent || '').includes(rotulo));
// o helper input() do editor escreve a legenda num <label> antes do campo: e' assim que
// o campo e' achado no teste (placeholder nao existe).
const campoPorRotulo = (w, rotulo) => {
    const l = [...w.document.querySelectorAll('label')].find(x => (x.textContent || '').includes(rotulo));
    return l ? l.nextElementSibling : null;
};
// o que esta' na tela: a caixa do gatilho por inteiro (legendas, botoes, avisos). Sem o
// overlay aberto cai no body.
const campos = (w) => {
    const no = w.document.querySelector('.catalog-overlay') || w.document.querySelector('.sub') || w.document.body;
    // o <script> esta' dentro do body e o texto dele contem as proprias legendas do
    // editor: sem arrancar script/style a busca viria verdadeira por causa do codigo.
    const limpo = no.cloneNode(true);
    limpo.querySelectorAll('script,style').forEach(n => n.remove());
    return (limpo.textContent || '').replace(/\s+/g, ' ');
};

// 1 -- o cartao existe no perfil e nao existe na aba ENVIOS
{
    const {w} = abrir(ED, false, false);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    assert.ok(azulejo(w, 'Notificação de aplicativo'), 'o gatilho de notificacao nao esta na janela');
    w.window.close();
}
{
    const {w} = abrir(AV, true, false);
    const add = [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO');
    if (add) { add.click(); assert.ok(!azulejo(w, 'Notificação de aplicativo'), 'a aba ENVIOS ofereceu gatilho de notificacao'); }
    w.window.close();
}
// 2 e 3 -- os campos, e o aviso de acesso
{
    const {w} = abrir(ED, false, false);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    const tela = campos(w);
    for (const rotulo of ['Onde procurar', 'Comparação', 'Texto da notificação (opcional)', 'Só notificações novas'])
        assert.ok(tela.includes(rotulo), 'falta o campo: ' + rotulo);
    assert.ok(tela.includes('ABRIR AJUSTES'), 'sem acesso o aviso nao apareceu');
    // a busca e no elemento do aviso: o script inteiro mora dentro do body, entao
    // procurar a frase no body nao prova que a frase foi desenhada na tela.
    const aviso = w.document.querySelector('.aviso-acesso');
    assert.ok(aviso, 'o aviso de acesso nao e' + ' um elemento proprio');
    assert.ok(aviso.textContent.includes('acesso às notificações'), 'a tela nao explica o que falta');
    w.window.close();
}
{
    const {w} = abrir(ED, false, true);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    assert.ok(!campos(w).includes('ABRIR AJUSTES'), 'com acesso liberado a tela ainda pede ajuste');
    assert.ok(!w.document.querySelector('.aviso-acesso'), 'com acesso liberado o aviso continua na tela');
    w.window.close();
}
// 4 -- a busca na lista do aparelho e a escolha
{
    const {w} = abrir(ED, false, true);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    const busca = campoPorRotulo(w, 'Aplicativo (nome do app ou pacote)');
    assert.ok(busca && busca.tagName === 'INPUT', 'nao existe o campo de busca de aplicativo');
    busca.value = 'uber'; busca.dispatchEvent(new w.Event('input'));
    const linhas = [...w.document.querySelectorAll('.perfil-escolha .perfil-ligue')];
    assert.equal(linhas.length, 1, 'a busca nao filtrou a lista: ' + linhas.length);
    assert.ok(linhas[0].textContent.includes('Uber'), 'a linha nao mostra o nome do app');
    linhas[0].click();
    const linha = w.document.querySelector('.app-escolhido');
    assert.ok(linha, 'escolhido o app, a linha da escolha nao apareceu');
    assert.ok(linha.textContent.includes('Uber'), 'a linha nao traz o nome: ' + linha.textContent);
    assert.ok(linha.textContent.includes('com.ubercab'), 'a linha nao traz o pacote: ' + linha.textContent);
    assert.ok(campos(w).includes('TROCAR APLICATIVO'), 'sem o botao de trocar o app');
    // QUALQUER APLICATIVO limpa
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'QUALQUER APLICATIVO').click();
    assert.ok(campoPorRotulo(w, 'Aplicativo (nome do app ou pacote)'), 'limpo o app, a busca nao voltou');
    w.window.close();
}
// 5 -- o rascunho gravado e a normalizacao ao trocar de gatilho
{
    const {w, enviados} = abrir(ED, false, true);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    const busca = campoPorRotulo(w, 'Aplicativo (nome do app ou pacote)');
    busca.value = 'tele'; busca.dispatchEvent(new w.Event('input'));
    [...w.document.querySelectorAll('.perfil-escolha .perfil-ligue')][0].click();
    const texto = campoPorRotulo(w, 'Texto da notificação (opcional)');
    assert.ok(texto, 'o campo de texto da notificacao nao apareceu');
    texto.value = 'pagamento'; texto.dispatchEvent(new w.Event('input'));
    w.eval('salvar()');
    assert.ok(enviados.length, 'nada foi gravado');
    const g = enviados[enviados.length - 1].fluxos[0].gatilhos.find(x => x.tipo === 'NOTIFICACAO');
    assert.equal(g.notificacaoApp, 'org.telegram.messenger');
    assert.equal(g.notificacaoCampo, 'AMBOS', 'campo padrao deveria ser AMBOS');
    assert.equal(g.comparacao, 'CONTEM', 'comparacao padrao deveria ser CONTEM');
    assert.equal(g.texto, 'pagamento');
    assert.equal(g.notificacaoNovos, true, 'novos somente vem ligado por padrao');
    assert.equal(g.formatos.length, 0);
    // de volta a lista, o resumo da linha diz o app e o texto procurado
    // o app reabre a lista com o documento que o bridge gravou (e' assim que o
    // usuario ve a linha depois de salvar)
    w.carregar(JSON.stringify(enviados[enviados.length - 1]));
    w.eval("atual = null; render()");
    const row = w.document.querySelector('.profile-row');
    assert.ok(row, 'a lista nao mostrou o perfil');
    const prev = row.querySelector('.profile-preview').textContent;
    assert.ok(prev.includes('Telegram'), 'resumo sem o app: ' + prev);
    assert.ok(prev.includes('pagamento'), 'resumo sem o filtro: ' + prev);
    assert.ok(prev.includes('Notificação'), 'resumo sem o nome do gatilho: ' + prev);
    w.window.close();
}
// 6 -- desmarcar "novos somente" grava false, e trocar de gatilho limpa os campos
{
    const {w, enviados} = abrir(ED, false, true);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    // so' o checkbox: o campo de busca fica no mesmo container e tem o texto na frente
    const novos = [...w.document.querySelectorAll('input[type=checkbox]')].find(i => (i.parentElement.textContent || '').includes('Só notificações novas'));
    assert.ok(novos, 'a caixa de "só notificações novas" nao apareceu');
    novos.checked = false; novos.dispatchEvent(new w.Event('change'));
    w.eval('salvar()');
    let g = enviados[enviados.length - 1].fluxos[0].gatilhos.find(x => x.tipo === 'NOTIFICACAO');
    assert.equal(g.notificacaoNovos, false, 'desmarcado, o rascunho nao gravou false');
    w.window.close();
}
{
    const {w, enviados} = abrir(ED, false, true);
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    const busca = campoPorRotulo(w, 'Aplicativo (nome do app ou pacote)');
    busca.value = 'uber'; busca.dispatchEvent(new w.Event('input'));
    [...w.document.querySelectorAll('.perfil-escolha .perfil-ligue')][0].click();
    // ao lado dele entra um gatilho de texto: o rascunho nao pode carregar campo de
    // aviso num gatilho de mensagem (o Android recusaria o documento inteiro)
    [...w.document.querySelectorAll('button')].find(b => b.textContent === '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Texto específico').click();
    // o helper input() poe a legenda como irmao de frente do campo (sem 'for')
    const campos = [...w.document.querySelectorAll('input')].filter(i => (i.previousElementSibling && i.previousElementSibling.textContent.trim() === 'Gatilho'));
    assert.equal(campos.length, 1, 'campos de gatilho de texto na tela: ' + campos.length);
    campos[0].value = 'oi'; campos[0].dispatchEvent(new w.Event('input'));
    w.eval('salvar()');
    assert.ok(enviados.length, 'nada foi gravado depois de acrescentar o gatilho de texto');
    const pago = enviados[enviados.length - 1].fluxos[0].gatilhos;
    const txt = pago.find(x => x.tipo === 'TEXTO' && x.texto === 'oi');
    assert.ok(txt, 'o gatilho de texto nao foi gravado: ' + JSON.stringify(pago));
    assert.ok(!('notificacaoApp' in txt) && !('notificacaoCampo' in txt) && !('notificacaoNovos' in txt),
              'campo de notificacao sobrou num gatilho de texto: ' + JSON.stringify(txt));
    const ainda = pago.find(x => x.tipo === 'NOTIFICACAO');
    assert.ok(ainda, 'o gatilho de aviso sumiu do rascunho: ' + JSON.stringify(pago));
    assert.equal(ainda.notificacaoApp, 'com.ubercab', 'o app escolhido se perdeu');
    w.window.close();
}
console.log('Notificação de aplicativo: cartão só no perfil, busca do app, aviso de acesso, rascunho limpo e resumo OK');
