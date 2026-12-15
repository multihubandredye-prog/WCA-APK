// Propriedades do perfil (tempo de espera) e marcacao em massa na lista de PERFIS.
//
// Prints do aparelho (16/12): a lista de perfis -- "tenho 10 perfis, aperto e seguro em um e vou
// marcando os outros para eliminar/ativar/desativar todos de uma vez" -- e a tela "Propriedades do
// Perfil" do Tasker, com o campo "Tempo de espera". Fechado com a pessoa: no cartao do perfil
// entram SO' o tempo de espera (atraso depois que o gatilho bate) e comentarios.
//
// O que tem de ficar verdade na pagina:
//   1. toque longo na linha entra em marcacao; dali para frente o toque soma/tira e os botoes
//      por linha dao lugar a uma barra com ATIVAR / DESATIVAR / EXCLUIR;
//   2. arrastar (o dedo muda de lugar) nao marca nada -- a lista ainda precisa rolar;
//   3. o lote grava numa unica passada e so' o que estava marcado muda;
//   4. excluir em massa passa pela caixa de confirmacao; antes dela nada e gravado;
//   5. o relogio PROPRIEDADES abre o cartao com o tempo e o comentario, o valor vai para o
//      rascunho (`atrasoSegundos`) e volta na lista como "espera 1.5 min", com o teto de 1 h;
//   6. sem ponte de execucao, a barra diz que nao pode, em vez de fingir que ligou.
const assert = require('node:assert/strict'), fs = require('fs'), path = require('node:path'), {JSDOM} = require('jsdom');
const ED = path.resolve(__dirname, '../app/src/main/assets/tarefas-editor.html');

const perfil = (n, ativo) => ({
    id: 'p' + n, nome: 'Perfil ' + n, conta: 'c', dispositivo: 'd', origem: 'AMBOS', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
    gatilhos: [{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi' + n, formatos: []}],
    horarioAtivo: false, inicio: 'e', ativo: !!ativo,
    etapas: [{id: 'e', acoes: [{tipo: 'TEXTO', conteudo: 'ola', alvos: []}], opcoes: [], mostrarMenu: false}],
});
const documento = (quantos) => Array.from({length: quantos}, (_, i) => perfil(i + 1, true));

// jsdom nao tem PointerEvent; um Event do tipo certo faz o handler rodar.
const ponteiro = (w, no, tipo, x, y) => {
    const e = new w.Event(tipo, {bubbles: true});
    e.clientX = x || 0; e.clientY = y || 0;
    no.dispatchEvent(e);
};
const toque = (w, no) => no.dispatchEvent(new w.Event('click', {bubbles: true}));
// o cronometro do toque longo e' um setTimeout da pagina: precisa do laco do Node rodando.
const espera = (ms) => new Promise(resolve => setTimeout(resolve, ms));

function abrir(fluxos, execucao) {
    const enviados = [];
    const d = new JSDOM(fs.readFileSync(ED, 'utf8'), {runScripts: 'dangerously', pretendToBeVisual: true, beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        w.FluxosBridge = {carregar() {}, salvar(j) {enviados.push(JSON.parse(j))}, execucaoDisponivel() {return execucao !== false},
            variaveisProprias() {return '{"variaveis":[]}'}, appsInstalados() {return '[]'},
            iconeAplicativo() {return ''}, permissaoNotificacoes() {return true},
            fecharEditor() {}};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos}));
    return {w, enviados};
}
const linha = (w, n) => w.document.querySelector('[data-perfil="p' + n + '"]');
const botaoEm = (raiz, rotulo) => [...raiz.querySelectorAll('button')].find(b => (b.textContent || '').trim().startsWith(rotulo));
const textoDaPagina = (w) => (w.document.getElementById('app').textContent || '').replace(/\s+/g, ' ');
const longo = async (w, n) => {
    ponteiro(w, linha(w, n), 'pointerdown');
    await espera(700);
    ponteiro(w, linha(w, n), 'pointerup');
};

async function principal() {
    // 1 -- toque longo abre a marcacao, e o toque seguinte passa a somar
    {
        const {w} = abrir(documento(3));
        const l1 = linha(w, 1);
        assert.ok(l1, 'a lista nao desenhou as linhas com data-perfil');
        assert.ok(botaoEm(l1, 'EDITAR'), 'fora da marcacao a linha perdeu EDITAR/EXCLUIR');
        await longo(w, 1);
        let app = textoDaPagina(w);
        assert.ok(app.includes('1 SELECIONADOS'), 'toque longo nao abriu a marcacao: ' + app.slice(0, 160));
        assert.ok(botaoEm(w.document.getElementById('app'), 'ATIVAR')
            && botaoEm(w.document.getElementById('app'), 'DESATIVAR')
            && botaoEm(w.document.getElementById('app'), 'EXCLUIR'), 'a barra nao tem as tres acoes');
        assert.ok(!botaoEm(linha(w, 1), 'EDITAR'), 'na marcacao a linha continuou com botao proprio');
        // o toque que solta o dedo depois do longo nao pode desmarcar na hora
        toque(w, linha(w, 1).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'o toque de saida do longo desmarcou o perfil');
        toque(w, linha(w, 2).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('2 SELECIONADOS'), 'tocar na outra linha nao somou o perfil');
        toque(w, linha(w, 2).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'tocar de novo nao tirou o perfil da marcacao');
        toque(w, botaoEm(w.document.getElementById('app'), 'SAIR'));
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'SAIR nao desfez a marcacao');
        assert.ok(botaoEm(linha(w, 1), 'EDITAR'), 'SAIR nao devolveu os botoes da linha');
        w.window.close();
    }

    // 2 -- arrastar nao marca: a lista ainda precisa rolar
    {
        const {w} = abrir(documento(2));
        const l1 = linha(w, 1);
        ponteiro(w, l1, 'pointerdown', 10, 10);
        ponteiro(w, l1, 'pointermove', 60, 12);
        await espera(700);
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'rolar a lista entrou na marcacao');
        assert.ok(botaoEm(linha(w, 1), 'EDITAR'), 'a linha mudou de estado sozinha');
        // e o toque curto continua abrindo o editor, sem marcar nada
        toque(w, l1.querySelector('.profile-info'));
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'toque curto marcou perfil por engano');
        w.window.close();
    }

    // 3 -- desligar em massa grava uma lista so, e so' mexe em quem estava marcado
    {
        const {w, enviados} = abrir(documento(3));
        await longo(w, 1);
        toque(w, linha(w, 3).querySelector('.profile-info'));
        botaoEm(w.document.getElementById('app'), 'DESATIVAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 1, 'o lote nao gravou uma lista unica');
        assert.deepEqual(enviados[0].fluxos.map(f => !!f.ativo), [false, true, false],
                         'a barra mexeu em quem nao estava marcado');
        w.salvo(true, '');
        assert.ok(textoDaPagina(w).includes('Desativado'), 'a lista nao mostrou o estado novo');
        w.window.close();
    }

    // 4 -- excluir passa pela caixa de confirmacao, e o CANCELAR nao grava
    {
        const {w, enviados} = abrir(documento(3));
        await longo(w, 2);
        toque(w, linha(w, 3).querySelector('.profile-info'));
        botaoEm(w.document.getElementById('app'), 'EXCLUIR').dispatchEvent(new w.Event('click', {bubbles: true}));
        const caixa = w.document.querySelector('.remove-overlay');
        assert.ok(caixa, 'exclusao em massa nao pediu confirmacao');
        assert.ok((caixa.textContent || '').includes('Excluir os perfis selecionados'), 'a caixa nao diz o que vai sumir');
        assert.equal(enviados.length, 0, 'a exclusao gravou antes da confirmacao');
        botaoEm(caixa, 'CANCELAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 0, 'CANCELAR gravou mesmo assim');
        assert.ok(textoDaPagina(w).includes('2 SELECIONADOS'), 'CANCELAR desfaz a marcacao e a pessoa perde a selecao');
        botaoEm(w.document.getElementById('app'), 'EXCLUIR').dispatchEvent(new w.Event('click', {bubbles: true}));
        botaoEm(w.document.querySelector('.remove-overlay'), 'EXCLUIR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 1, 'a confirmacao nao gravou');
        assert.deepEqual(enviados[0].fluxos.map(f => f.id), ['p1'], 'a lista excluida nao bate com a marcacao');
        w.salvo(true, '');
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'sobrou marcacao depois de excluir');
        w.window.close();
    }

    // 5 -- o relogio de propriedades: tempo e comentario viram rascunho e voltam na lista
    {
        const {w, enviados} = abrir([perfil(1, true)]);
        botaoEm(w.document.getElementById('app'), 'EDITAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        const relogio = [...w.document.querySelectorAll('.prop-abrir')].find(b => (b.textContent || '').includes('Propriedades'));
        assert.ok(relogio, 'o cartao do perfil nao tem o icone de propriedades');
        relogio.dispatchEvent(new w.Event('click', {bubbles: true}));
        const dlg = w.document.querySelector('.select-dialog');
        assert.ok(dlg, 'o cartao de propriedades nao abriu');
        const texto = (dlg.textContent || '').replace(/\s+/g, ' ');
        assert.ok(texto.includes('Propriedades do perfil'), 'a janela perdeu o titulo');
        assert.ok(texto.includes('Tempo de espera (segundos)'), 'faltou o campo do tempo');
        assert.ok(texto.includes('Comentários'), 'faltou o campo de comentarios');
        assert.ok(texto.includes('Não vale para o horário agendado'), 'a nota nao diz onde o tempo nao age');
        assert.ok(texto.includes('O tempo aparece na lista de perfis'), 'a janela nao diz onde o tempo aparece');
        const segundos = dlg.querySelector('input[type=number]');
        assert.equal(segundos.placeholder, '0 = roda na hora', 'o campo do tempo nao diz o que zero faz');
        assert.ok(segundos, 'o tempo nao e um campo numerico (teclado certo no aparelho)');
        assert.equal(segundos.max, '3600', 'o campo nao traz o teto de uma hora');
        segundos.value = '90';
        segundos.dispatchEvent(new w.Event('input', {bubbles: true}));
        const comentario = dlg.querySelector('textarea');
        assert.ok((comentario.placeholder || '').includes('fica guardado no perfil'),
                  'o campo de comentario nao explica que a nota e so' + ' local');
        comentario.value = 'trocar depois do dia 20';
        comentario.dispatchEvent(new w.Event('input', {bubbles: true}));
        botaoEm(dlg, 'FECHAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.ok(!w.document.querySelector('.select-overlay'), 'a janela de propriedades nao fechou');
        w.salvar();
        const salvo = enviados[enviados.length - 1].fluxos[0];
        assert.equal(salvo.atrasoSegundos, 90, 'o tempo nao foi gravado no perfil');
        assert.equal(salvo.comentario, 'trocar depois do dia 20', 'o comentario nao foi gravado');
        // o teto do campo e' o mesmo do Android
        w.carregar(JSON.stringify({versao: 1, fluxos: [perfil(1, true)]}));
        botaoEm(w.document.getElementById('app'), 'EDITAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        [...w.document.querySelectorAll('.prop-abrir')][0].dispatchEvent(new w.Event('click', {bubbles: true}));
        const campo = w.document.querySelector('.select-dialog input[type=number]');
        campo.value = '9999';
        campo.dispatchEvent(new w.Event('input', {bubbles: true}));
        assert.equal(w.eval('atual.atrasoSegundos'), 3600, 'o campo aceitou mais de uma hora');
        w.eval('atual.comentario="' + 'x'.repeat(900) + '";salvar()');
        assert.ok(enviados[enviados.length - 1].fluxos[0].comentario.length <= 500, 'o comentario cresceu sem teto');
        // de volta a lista: o tempo aparece junto do nome
        w.carregar(JSON.stringify({versao: 1, fluxos: [Object.assign(perfil(1, true), {atrasoSegundos: 90})]}));
        assert.ok(textoDaPagina(w).includes('espera 1.5 min'), 'a lista nao mostrou a espera: ' + textoDaPagina(w).slice(0, 200));
        w.carregar(JSON.stringify({versao: 1, fluxos: [Object.assign(perfil(1, true), {atrasoSegundos: 7200})]}));
        assert.ok(textoDaPagina(w).includes('espera 2 h'), 'a espera em horas nao saiu legivel');
        w.carregar(JSON.stringify({versao: 1, fluxos: [Object.assign(perfil(1, true), {atrasoSegundos: 45})]}));
        assert.ok(textoDaPagina(w).includes('espera 45 s'), 'abaixo de um minuto faltou a unidade de segundos');
        w.carregar(JSON.stringify({versao: 1, fluxos: [perfil(1, true)]}));
        assert.ok(!textoDaPagina(w).includes('espera'), 'perfil sem tempo marcado mostrou espera na lista');
        w.window.close();
    }

    // 6 -- sem ponte de execucao a barra nao finge que ligou
    {
        const {w, enviados} = abrir(documento(2), false);
        await longo(w, 1);
        botaoEm(w.document.getElementById('app'), 'ATIVAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 0, 'a barra gravou sem a ponte de execucao');
        assert.ok((w.document.getElementById('status').textContent || '').includes('indisponível'),
                  'a tela nao disse por que nao fez nada');
        w.window.close();
    }
    console.log('Propriedades do perfil e marcacao em massa: toque longo, barra, confirmacao, teto e resumo OK');
}

principal().then(() => {}).catch(e => {console.error(e.message); process.exit(1)});
