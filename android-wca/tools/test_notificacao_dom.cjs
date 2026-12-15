// O gatilho "Notificação de aplicativo" na tela de perfis (15/12, cobrado de novo em 16/12).
//
// Prints do aparelho (16/12): a primeira linha do seletor do Tasker -- "Seleção de App" com
// os icones dos aplicativos do telefone -- e a legenda: "não é para mim inserir manualmente o
// nome do aplicativo ou o pacote, tem que abrir algum tipo de seletor". A segunda cobrança é
// da permissão: "tem que seguir a mesma lógica das permissões de quando o aplicativo é
// instalado do zero... tem que ser onde exibe as outras permissões".
//
// O que tem de ficar verdade na página:
//   1. nenhum campo pede pacote digitado: o aplicativo se TOCA num seletor com ícone, e a
//      busca mora dentro do seletor;
//   2. o seletor lista os apps do aparelho (com a chave "só os que abrem alguma coisa", porque
//      a lista crua do PackageManager tem duzentos serviços que ninguém reconhece), pagina em
//      60 e fecha ao escolher;
//   3. escolhido, o cartão mostra ícone, nome e pacote, com TROCAR e QUALQUER APLICATIVO;
//   4. a permissão não tem botão no formulário: a nota diz que ela aparece na tela inicial do
//      aplicativo, e o pedido em si é do MainActivity (conferido em test_permissoes.py);
//   5. o rascunho grava notificacaoApp/notificacaoCampo/notificacaoNovos, e trocar de gatilho
//      apaga os campos (o Android recusaria um rascunho com campo sobrando);
//   6. o resumo do perfil na lista mostra o app e o texto procurado.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const ED = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AV = 'android-wca/app/src/main/assets/tarefas-avulsas.html';

// 63 lançáveis + 2 de serviço: o bastante para a janela paginar em 60 e a chave filtrar.
const APPS = (() => {
    const lista = [
        {pacote: 'com.whatsapp', nome: 'WhatsApp', lancavel: true},
        {pacote: 'org.telegram.messenger', nome: 'Telegram', lancavel: true},
        {pacote: 'com.ubercab', nome: 'Uber', lancavel: true},
        {pacote: 'com.microsoft.office.outlook', nome: 'Outlook', lancavel: true},
        {pacote: 'com.android.settings.intelligence', nome: 'Serviço de configurações', lancavel: false},
        {pacote: 'com.google.android.extendedservices', nome: 'Serviços estendidos', lancavel: false},
    ];
    for (let i = 0; i < 59; i++) lista.push({pacote: 'app' + i + '.exemplo', nome: 'App ' + i, lancavel: true});
    return JSON.stringify(lista);
})();
const PNG = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==';
const perfil = () => ({
    id: 'a', nome: 'Zap', conta: 'c', dispositivo: 'd', origem: 'AMBOS', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
    gatilhos: [{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi', formatos: []}],
    horarioAtivo: false, inicio: 'e', ativo: true,
    etapas: [{id: 'e', acoes: [], opcoes: [], mostrarMenu: false}],
});

let acessos = 0;
function abrir(arquivo, avulsa, acesso) {
    const enviados = [];
    const d = new JSDOM(fs.readFileSync(arquivo, 'utf8'), {runScripts: 'dangerously', beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        if (avulsa) w.abaAvulsa = true;
        w.FluxosBridge = {carregar() {}, salvar(j) {enviados.push(JSON.parse(j))}, execucaoDisponivel() {return true},
            variaveisProprias() {return '{"variaveis":[]}'}, appsInstalados() {return APPS},
            iconeAplicativo() {return PNG}, permissaoNotificacoes() {return acesso},
            abrirPermissaoNotificacoes() {acessos++; return true}};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos: [perfil()]}));
    return {w, enviados};
}
const azulejo = (w, rotulo) => [...w.document.querySelectorAll('.catalog-item,.task-picker-tile')]
    .find(b => (b.getAttribute('aria-label') || b.textContent || '').includes(rotulo));
const botao = (w, rotulo) => [...w.document.querySelectorAll('button')]
    .find(b => (b.textContent || '').trim().startsWith(rotulo));
const legenda = (w, rotulo) => {
    const l = [...w.document.querySelectorAll('label')].find(x => (x.textContent || '').includes(rotulo));
    return l ? l.nextElementSibling : null;
};
const tela = (w) => {
    const no = w.document.querySelector('.app-overlay') || w.document.querySelector('.catalog-overlay') || w.document.body;
    const limpo = no.cloneNode(true);
    limpo.querySelectorAll('script,style').forEach(n => n.remove());
    return (limpo.textContent || '').replace(/\s+/g, ' ');
};
// abre o perfil e o cartão do gatilho de aviso, pronto para mexer no aplicativo
function cartaoAviso(w) {
    botao(w, 'EDITAR').click();
    botao(w, '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Notificação de aplicativo').click();
    return w;
}

// 1 -- nada de campo digitado, e nenhum botão de permissão no formulário
{
    const {w} = abrir(ED, false, false);
    cartaoAviso(w);
    assert.ok(!legenda(w, 'Aplicativo (nome'), 'o cartao ainda tem o campo digitado de aplicativo');
    assert.ok(!tela(w).includes('nome do app ou pacote'), 'a legenda de digitar o pacote continua na tela');
    assert.ok(botao(w, 'SELECIONAR APLICATIVO'), 'o cartão não oferece o seletor de aplicativo');
    assert.ok(!botao(w, 'ABRIR AJUSTES'), 'o formulário ainda tem botão de permissão');
    assert.ok(tela(w).includes('PERMISSÕES NECESSÁRIAS'), 'a nota não diz onde a permissão aparece');
    assert.equal(acessos, 0, 'a nota já chamou a ponte de acesso sozinha');
    // com o acesso liberado a nota some
    w.FluxosBridge.permissaoNotificacoes = () => true;
    w.eval('render()');
    assert.ok(!tela(w).includes('PERMISSÕES NECESSÁRIAS'), 'com acesso liberado a nota continua na tela');
    w.window.close();
}
// 2 -- o seletor: grade com ícone, busca, chave de lançáveis e página
{
    const {w} = abrir(ED, false, true);
    cartaoAviso(w);
    botao(w, 'SELECIONAR APLICATIVO').click();
    const dialogo = w.document.querySelector('.app-overlay');
    assert.ok(dialogo, 'o seletor não abriu');
    assert.ok(w.document.querySelector('.app-dialog[aria-modal="true"]'), 'o seletor não é uma janela modal');
    const linhas = () => [...w.document.querySelectorAll('.app-item')];
    assert.equal(linhas().length, 60, 'a primeira tela nao paginou em 60: ' + linhas().length);
    assert.ok(botao(w, 'MOSTRAR MAIS (3)'), 'o rodape nao ofereceu o resto da lista: ' + tela(w).slice(0, 80));
    const img = w.document.querySelector('.app-item img');
    assert.ok(img && String(img.getAttribute('src') || '').startsWith('data:image/png'), 'a linha nao tem o icone do app');
    assert.ok(linhas().some(b => b.textContent.includes('WhatsApp')), 'a lista nao trouxe os apps do aparelho');
    assert.ok(!linhas().some(b => b.textContent.includes('Serviço de configurações')),
              'servico nao lancavel apareceu com a chave ligada');
    botao(w, 'MOSTRAR MAIS (3)').click();
    assert.equal(linhas().length, 63, 'MOSTRAR MAIS nao trouxe o resto: ' + linhas().length);
    // a chave "so os que abrem alguma coisa" muda o tamanho da lista: 63 -> 65
    const cb = [...w.document.querySelectorAll('.app-todos input[type=checkbox]')][0];
    cb.checked = false; cb.dispatchEvent(new w.Event('change'));
    assert.ok(botao(w, 'MOSTRAR MAIS (5)'), 'desmarcada a chave, os servicos nao entraram na conta');
    // a busca mora dentro do seletor
    const busca = w.document.querySelector('.app-busca');
    busca.value = 'serviço'; busca.dispatchEvent(new w.Event('input'));
    assert.equal(linhas().length, 2, 'a busca por servico nao achou os dois: ' + linhas().length);
    busca.value = 'uber'; busca.dispatchEvent(new w.Event('input'));
    assert.deepEqual(linhas().map(b => b.querySelector('strong').textContent), ['Uber'], 'a busca nao filtrou a grade');
    busca.value = 'zzz'; busca.dispatchEvent(new w.Event('input'));
    assert.equal(linhas().length, 0, 'a busca vazia deveria nao achar nada');
    assert.ok(w.document.querySelector('.app-vazio'), 'a tela nao avisa que nao achou nada');
    // CANCELAR fecha sem escolher
    botao(w, 'CANCELAR').click();
    assert.ok(!w.document.querySelector('.app-overlay'), 'CANCELAR deixou a janela aberta');
    assert.equal(w.eval('atual.gatilhos[1].notificacaoApp'), '', 'CANCELAR escolheu um aplicativo escondido');
    w.window.close();
}
// 3 -- escolhido, o cartão mostra ícone, nome e pacote; e troca de volta
{
    const {w} = abrir(ED, false, true);
    cartaoAviso(w);
    botao(w, 'SELECIONAR APLICATIVO').click();
    const uber = [...w.document.querySelectorAll('.app-item')].find(b => b.textContent.includes('Uber'));
    uber.click();
    assert.ok(!w.document.querySelector('.app-overlay'), 'escolhido o app, o seletor continua aberto');
    const linha = w.document.querySelector('.app-escolhido');
    assert.ok(linha, 'a linha do aplicativo escolhido não apareceu');
    assert.ok(linha.textContent.includes('Uber'), 'a linha não traz o nome: ' + linha.textContent);
    assert.ok(linha.textContent.includes('com.ubercab'), 'a linha não traz o pacote: ' + linha.textContent);
    const fig = linha.querySelector('.app-icone');
    assert.ok(fig && /background-image/.test(fig.getAttribute('style') || ''), 'a linha não tem o ícone');
    assert.equal(w.eval('atual.gatilhos[1].notificacaoApp'), 'com.ubercab');
    botao(w, 'TROCAR APLICATIVO').click();
    const escolhido = w.document.querySelector('.app-item.escolhido');
    assert.ok(escolhido && escolhido.textContent.includes('Uber'), 'o seletor não marca o app já escolhido');
    [...w.document.querySelectorAll('.app-item')].find(b => b.textContent.includes('Telegram')).click();
    assert.equal(w.eval('atual.gatilhos[1].notificacaoApp'), 'org.telegram.messenger', 'TROCAR não trocou');
    botao(w, 'QUALQUER APLICATIVO').click();
    assert.ok(!w.document.querySelector('.app-escolhido'), 'limpo o app, a linha de escolha ficou');
    assert.ok(botao(w, 'SELECIONAR APLICATIVO'), 'limpo o app, o botão de escolher não voltou');
    w.window.close();
}
// 3b -- QUALQUER APLICATIVO também sai pela janela do seletor
{
    const {w} = abrir(ED, false, true);
    cartaoAviso(w);
    botao(w, 'SELECIONAR APLICATIVO').click();
    [...w.document.querySelectorAll('.app-item')].find(b => b.textContent.includes('Outlook')).click();
    assert.equal(w.eval('atual.gatilhos[1].notificacaoApp'), 'com.microsoft.office.outlook');
    botao(w, 'TROCAR APLICATIVO').click();
    w.document.querySelector('.app-acoes').querySelectorAll('button')[0].click();   // QUALQUER APLICATIVO
    assert.equal(w.eval('atual.gatilhos[1].notificacaoApp'), '', 'a janela não devolveu "qualquer aplicativo"');
    assert.ok(!w.document.querySelector('.app-overlay'), 'a janela ficou aberta depois de QUALQUER APLICATIVO');
    w.window.close();
}
// 4 -- o rascunho gravado
{
    const {w, enviados} = abrir(ED, false, true);
    cartaoAviso(w);
    botao(w, 'SELECIONAR APLICATIVO').click();
    [...w.document.querySelectorAll('.app-item')].find(b => b.textContent.includes('Telegram')).click();
    const texto = legenda(w, 'Texto da notificação (opcional)');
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
    assert.ok(!('notificacaoBusca' in g) && !('notificacaoEscolhido' in g), 'estado da tela vazou no rascunho');
    // de volta a lista, o resumo diz o app e o texto procurado
    w.carregar(JSON.stringify(enviados[enviados.length - 1]));
    w.eval('atual = null; render()');
    const row = w.document.querySelector('.profile-row');
    assert.ok(row, 'a lista nao mostrou o perfil');
    const prev = row.querySelector('.profile-preview').textContent;
    assert.ok(prev.includes('Telegram'), 'resumo sem o app: ' + prev);
    assert.ok(prev.includes('pagamento'), 'resumo sem o filtro: ' + prev);
    assert.ok(prev.includes('Notificação'), 'resumo sem o nome do gatilho: ' + prev);
    w.window.close();
}
// 5 -- desmarcar "novos somente" grava false
{
    const {w, enviados} = abrir(ED, false, true);
    cartaoAviso(w);
    const novos = [...w.document.querySelectorAll('input[type=checkbox]')]
        .find(i => (i.parentElement.textContent || '').includes('Só notificações novas'));
    assert.ok(novos, 'a caixa de "só notificações novas" nao apareceu');
    novos.checked = false; novos.dispatchEvent(new w.Event('change'));
    w.eval('salvar()');
    const g = enviados[enviados.length - 1].fluxos[0].gatilhos.find(x => x.tipo === 'NOTIFICACAO');
    assert.equal(g.notificacaoNovos, false, 'desmarcado, o rascunho nao gravou false');
    w.window.close();
}
// 6 -- campo de aviso nao sobra em gatilho de mensagem
{
    const {w, enviados} = abrir(ED, false, true);
    cartaoAviso(w);
    botao(w, 'SELECIONAR APLICATIVO').click();
    [...w.document.querySelectorAll('.app-item')].find(b => b.textContent.includes('Uber')).click();
    botao(w, '+ ADICIONAR GATILHO').click();
    azulejo(w, 'Texto específico').click();
    const campos = [...w.document.querySelectorAll('input')]
        .filter(i => i.previousElementSibling && i.previousElementSibling.textContent.trim() === 'Gatilho');
    assert.equal(campos.length, 1, 'campos de gatilho de texto na tela: ' + campos.length);
    campos[0].value = 'tchau'; campos[0].dispatchEvent(new w.Event('input'));
    w.eval('salvar()');
    const pago = enviados[enviados.length - 1].fluxos[0].gatilhos;
    const txt = pago.find(x => x.tipo === 'TEXTO' && x.texto === 'tchau');
    assert.ok(txt, 'o gatilho de texto nao foi gravado: ' + JSON.stringify(pago));
    assert.ok(!('notificacaoApp' in txt) && !('notificacaoCampo' in txt) && !('notificacaoNovos' in txt),
              'campo de notificacao sobrou num gatilho de texto: ' + JSON.stringify(txt));
    const ainda = pago.find(x => x.tipo === 'NOTIFICACAO');
    assert.ok(ainda, 'o gatilho de aviso sumiu do rascunho: ' + JSON.stringify(pago));
    assert.equal(ainda.notificacaoApp, 'com.ubercab', 'o app escolhido se perdeu');
    w.window.close();
}
// 7 -- a aba ENVIOS nao oferece o cartao: e' a MESMA pagina com window.abaAvulsa ligado,
// entao aqui nao ha nada adivinhando o gerador -- abre a janela e olha a lista.
{
    const {w} = abrir(ED, true, false);
    botao(w, 'EDITAR').click();
    botao(w, '+ ADICIONAR GATILHO').click();
    assert.ok(azulejo(w, 'Texto específico'), 'a janela de gatilhos da aba ENVIOS nao abriu como deveria');
    assert.ok(!azulejo(w, 'Notificação de aplicativo'), 'a aba ENVIOS ofereceu gatilho de notificacao');
    w.window.close();
}
// 7b -- o arquivo gerado da aba ENVIOS carrega o corte junto (gerar_avulsas copia o editor)
{
    const av = fs.readFileSync(AV, 'utf8');
    assert.ok(/window\.abaAvulsa\)\{const i=base\.indexOf\('NOTIFICACAO'\)/.test(av),
              'a aba ENVIOS gerada nao cortou o cartao de aviso');
    assert.ok(av.includes("comparacao:t==='NOTIFICACAO'?'CONTEM':'IGUAL'"), 'o gerador nao levou o padrao de aviso');
    assert.ok(!av.includes("ABRIR AJUSTES"), 'o botao de permissao voltou para o formulario');
    assert.ok(av.includes('abrirSeletorApps') && av.includes('app-overlay'),
              'o seletor de aplicativo nao chegou na aba ENVIOS gerada');
}
// 8 -- 16/12, cobrado no aparelho: o cartao precisa dizer se o aviso CHEGOU ao WCA.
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

