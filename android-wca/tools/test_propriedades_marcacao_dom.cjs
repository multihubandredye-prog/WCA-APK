// Propriedades do perfil na LISTA, marcacao em massa por toque longo e o resumo do grupo.
//
// Prints do aparelho (16/12, 15:27 e 15:28): a lista PERFIS com a barra de marcacao e o
// EDITAR PERFIL com o botao "Propriedades do perfil" -- cobranca: "as propriedades nao e' para
// ficar na tela de editar o perfil, e' para ficar la na aba dos perfis mesmo, com um icone";
// "quando eu aperto e seguro no perfil nao ta marcando, nao ta selecionando"; "nao e' necessario
// o botao de sair, eu saio com o botao de voltar". E o print do cartao "Divulgação 02 / Novas
// mensagens: 7" -- o perfil foi acionado pelo resumo que o Android junta, nao pela mensagem.
//
// O que tem de ficar verdade na pagina:
//   1. toque longo na linha marca; o toque seguinte soma/tirar; a barra tem ATIVAR, DESATIVAR
//      e EXCLUIR -- e nao tem SAIR;
//   2. o pointercancel que o Android manda no meio do gesto NAO pode desfazer a marcacao
//       (era isso que fazia "aperto e seguro e nao marca"); e o touchstart sozinho também marca;
//   3. arrastar nao marca; toque curto continua abrindo o editor;
//   4. o voltar do Android desfaz a marcacao antes de fechar a janela (voltarEditor true/false);
//   5. PROPRIEDADES e' o icone de engrenagem na linha da lista (com traco, para nao vir
//      uma bolinha preta) e o cartao sobe para nao ficar atras do teclado; fechar o cartao grava o tempo e a
//      nota numa passada so, com o teto de 1 h, e o tempo volta na lista como "espera 1.5 min";
//   6. o gatilho de aviso tem "Ignorar o resumo do grupo" e o rascunho grava a chave;
//   7. a trilha do cartao marca o aviso que era resumo ou re-postagem.
const assert = require('node:assert/strict'), fs = require('fs'), path = require('node:path'), {JSDOM} = require('jsdom');
const ED = path.resolve(__dirname, '../app/src/main/assets/tarefas-editor.html');

const perfil = (n, ativo) => ({
    id: 'p' + n, nome: 'Perfil ' + n, conta: 'c', dispositivo: 'd', origem: 'AMBOS', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
    gatilhos: [{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'oi' + n, formatos: []}],
    horarioAtivo: false, inicio: 'e', ativo: !!ativo,
    etapas: [{id: 'e', acoes: [{tipo: 'TEXTO', conteudo: 'ola', alvos: []}], opcoes: [], mostrarMenu: false}],
});
const perfilAviso = () => Object.assign(Object.assign({}, perfil(1, true)), {
    gatilhos: [{tipo: 'NOTIFICACAO', comparacao: 'IGUAL', texto: '', formatos: [],
                notificacaoApp: '', notificacaoCampo: 'AMBOS', notificacaoNovos: true}],
});
const documento = (quantos) => Array.from({length: quantos}, (_, i) => perfil(i + 1, true));

const ponteiro = (w, no, tipo, x, y) => {
    const e = new w.Event(tipo, {bubbles: true});
    e.clientX = x || 0; e.clientY = y || 0;
    no.dispatchEvent(e);
};
// o Android (e o Chrome no PC) mandam o toque com a lista de dedos; o handler le touches[0]
const toqueDedo = (w, no, tipo, x, y) => {
    const e = new w.Event(tipo, {bubbles: true});
    e.touches = [{clientX: x || 0, clientY: y || 0}];
    no.dispatchEvent(e);
};
const toque = (w, no) => no.dispatchEvent(new w.Event('click', {bubbles: true}));
const espera = (ms) => new Promise(resolve => setTimeout(resolve, ms));

function abrir(fluxos, execucao, avisos) {
    const enviados = [];
    const d = new JSDOM(fs.readFileSync(ED, 'utf8'), {runScripts: 'dangerously', pretendToBeVisual: true, beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        w.FluxosBridge = {carregar() {}, salvar(j) {enviados.push(JSON.parse(j))}, execucaoDisponivel() {return execucao !== false},
            variaveisProprias() {return '{"variaveis":[]}'}, appsInstalados() {return '[]'},
            iconeAplicativo() {return ''}, permissaoNotificacoes() {return true}, fecharEditor() {},
            avisosRecentes() {return JSON.stringify(avisos || [])}};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos}));
    return {w, enviados};
}
const linha = (w, n) => w.document.querySelector('[data-perfil="p' + n + '"]');
const botaoEm = (raiz, rotulo) => [...raiz.querySelectorAll('button')].find(b => (b.textContent || '').trim().startsWith(rotulo));
const textoDaPagina = (w) => (w.document.getElementById('app').textContent || '').replace(/\s+/g, ' ');
// o cartao do gatilho vem fechado: os campos so' aparecem depois de tocar no cabeca
const abrirGatilho = (w) => {
    botaoEm(w.document.getElementById('app'), 'EDITAR').dispatchEvent(new w.Event('click', {bubbles: true}));
    const cabeca = w.document.querySelector('.trigger-head .stage-toggle');
    assert.ok(cabeca, 'o cartao do gatilho nao apareceu');
    cabeca.dispatchEvent(new w.Event('click', {bubbles: true}));   // gatilhosExpandidos
};
const longo = async (w, n, tipo) => {
    ponteiro(w, linha(w, n), 'pointerdown');
    if (tipo === 'cancel') ponteiro(w, linha(w, n), 'pointercancel');
    await espera(700);
    ponteiro(w, linha(w, n), 'pointerup');
};

async function principal() {
    // 1 e 2 -- toque longo marca, com ou sem o pointercancel do Android
    {
        const {w} = abrir(documento(3));
        const l1 = linha(w, 1);
        assert.ok(botaoEm(l1, 'EDITAR'), 'a linha da lista perdeu EDITAR');
        await longo(w, 1);
        let app = textoDaPagina(w);
        assert.ok(app.includes('1 SELECIONADOS'), 'toque longo nao abriu a marcacao: ' + app.slice(0, 160));
        assert.ok(botaoEm(w.document.getElementById('app'), 'ATIVAR')
            && botaoEm(w.document.getElementById('app'), 'DESATIVAR')
            && botaoEm(w.document.getElementById('app'), 'EXCLUIR'), 'a barra nao tem as tres acoes');
        assert.ok(!botaoEm(w.document.getElementById('app'), 'SAIR'),
                  'a barra ainda tem botao SAIR: o voltar do Android ja' + ' desfaz a marcacao');
        assert.ok(!botaoEm(linha(w, 1), 'EDITAR'), 'na marcacao a linha continuou com botao proprio');
        toque(w, linha(w, 1).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'o toque que solta o dedo desmarcou o perfil');
        toque(w, linha(w, 2).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('2 SELECIONADOS'), 'tocar na outra linha nao somou o perfil');
        toque(w, linha(w, 2).querySelector('.profile-info'));
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'tocar de novo nao tirou o perfil da marcacao');
        w.window.close();
    }
    {   // o pointercancel do meio do gesto nao pode matar o cronometro
        const {w} = abrir(documento(2));
        await longo(w, 1, 'cancel');
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'),
                  'pointercancel (o Android tomando o gesto) desfez a marcacao');
        w.window.close();
    }
    {   // e o toque de dedo puro, sem evento de ponteiro
        const {w} = abrir(documento(2));
        toqueDedo(w, linha(w, 2), 'touchstart', 40, 300);
        await espera(700);
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'touchstart sozinho nao marcou o perfil');
        w.window.close();
    }

    // 3 -- arrastar nao marca e o toque curto continua abrindo o editor
    {
        const {w} = abrir(documento(2));
        const l1 = linha(w, 1);
        ponteiro(w, l1, 'pointerdown', 10, 10);
        ponteiro(w, l1, 'pointermove', 60, 12);
        await espera(700);
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'rolar a lista entrou na marcacao');
        toque(w, l1.querySelector('.profile-info'));
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'toque curto marcou perfil por engano');
        w.window.close();
    }

    // 4 -- o voltar do Android desfaz a marcacao antes de fechar a janela
    {
        const {w} = abrir(documento(2));
        assert.equal(w.eval('voltarEditor()'), false, 'sem nada aberto o voltar tem de fechar a janela');
        await longo(w, 1);
        assert.ok(textoDaPagina(w).includes('1 SELECIONADOS'), 'toque longo nao abriu a marcacao');
        assert.equal(w.eval('voltarEditor()'), true, 'o voltar nao segurou a marcacao para si');
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'o voltar nao desfez a marcacao');
        assert.equal(w.eval('voltarEditor()'), false, 'sem marcacao o voltar tem de fechar a janela');
        assert.ok(botaoEm(linha(w, 1), 'EDITAR'), 'o voltar nao devolveu os botoes da linha');
        w.window.close();
    }

    // 5 -- desligar em massa grava uma lista so, e so' mexe em quem estava marcado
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

    // 6 -- excluir passa pela caixa de confirmacao, e o CANCELAR nao grava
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
        assert.ok(textoDaPagina(w).includes('2 SELECIONADOS'), 'CANCELAR jogou a marcacao fora');
        botaoEm(w.document.getElementById('app'), 'EXCLUIR').dispatchEvent(new w.Event('click', {bubbles: true}));
        botaoEm(w.document.querySelector('.remove-overlay'), 'EXCLUIR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 1, 'a confirmacao nao gravou');
        assert.deepEqual(enviados[0].fluxos.map(f => f.id), ['p1'], 'a lista excluida nao bate com a marcacao');
        w.salvo(true, '');
        assert.ok(!textoDaPagina(w).includes('SELECIONADOS'), 'sobrou marcacao depois de excluir');
        w.window.close();
    }

    // 7 -- PROPRIEDADES na linha da lista: relogio, fechar grava, teto e resumo
    {
        const {w, enviados} = abrir([perfil(1, true)]);
        const relogio = linha(w, 1).querySelector('.prop-icone');
        assert.ok(relogio, 'a linha da lista nao tem o icone de propriedades');
        assert.equal(relogio.getAttribute('aria-label'), 'Propriedades do perfil', 'o icone nao diz o que e');
        assert.ok(!w.document.querySelector('.prop-abrir'), 'o botao de propriedades sumiu da tela de editar');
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
        assert.equal(segundos.max, '3600', 'o campo nao traz o teto de uma hora');
        segundos.value = '90';
        segundos.dispatchEvent(new w.Event('input', {bubbles: true}));
        const comentario = dlg.querySelector('textarea');
        assert.ok((comentario.placeholder || '').includes('fica guardado no perfil'),
                  'o campo de comentario nao explica que a nota e so' + ' local');
        comentario.value = 'trocar depois do dia 20';
        comentario.dispatchEvent(new w.Event('input', {bubbles: true}));
        // na lista nao ha botao SALVAR PERFIL: fechar o cartao tem de gravar
        assert.equal(enviados.length, 0, 'a janela gravou antes de fechar');
        botaoEm(dlg, 'FECHAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.ok(!w.document.querySelector('.select-overlay'), 'a janela de propriedades nao fechou');
        assert.equal(enviados.length, 1, 'fechar o cartao de propriedades nao gravou nada');
        const salvo = enviados[0].fluxos[0];
        assert.equal(salvo.atrasoSegundos, 90, 'o tempo nao foi gravado no perfil');
        assert.equal(salvo.comentario, 'trocar depois do dia 20', 'o comentario nao foi gravado');
        w.salvo(true, '');
        assert.ok(textoDaPagina(w).includes('espera 1.5 min'), 'a lista nao mostrou a espera: ' + textoDaPagina(w).slice(0, 200));
        // fechar sem mexer nao grava nada
        const antes = enviados.length;
        linha(w, 1).querySelector('.prop-icone').dispatchEvent(new w.Event('click', {bubbles: true}));
        botaoEm(w.document.querySelector('.select-dialog'), 'FECHAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, antes, 'fechar o cartao sem mexer gravou o documento a toa');
        // o teto e' o mesmo do Android, e a nota tem teto
        linha(w, 1).querySelector('.prop-icone').dispatchEvent(new w.Event('click', {bubbles: true}));
        const campo = w.document.querySelector('.select-dialog input[type=number]');
        campo.value = '9999';
        campo.dispatchEvent(new w.Event('input', {bubbles: true}));
        assert.equal(w.eval('documento.fluxos[0].atrasoSegundos'), 3600, 'o campo aceitou mais de uma hora');
        const nota = w.document.querySelector('.select-dialog textarea');
        nota.value = 'x'.repeat(900);
        nota.dispatchEvent(new w.Event('input', {bubbles: true}));
        botaoEm(w.document.querySelector('.select-dialog'), 'FECHAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        const ultimo = enviados[enviados.length - 1].fluxos[0];
        assert.ok((ultimo.comentario || '').length <= 500, 'o comentario cresceu sem teto');
        assert.equal(ultimo.atrasoSegundos, 3600, 'o teto do tempo nao foi gravado');
        w.window.close();
    }

    // 8 -- o gatilho de aviso tem a chave do resumo de grupo, LIGADA por padrao
    {
        const {w, enviados} = abrir([perfilAviso()]);
        abrirGatilho(w);
        const rotulos = [...w.document.querySelectorAll('.option')].map(n => (n.textContent || '').trim());
        assert.ok(rotulos.some(r => r.includes('Ignorar o resumo do grupo')), 'faltou a chave na tela do gatilho');
        const caixa = [...w.document.querySelectorAll('.option')].find(n => (n.textContent || '').includes('Ignorar o resumo do grupo'));
        const flag = caixa.querySelector('input[type=checkbox]');
        // 16/12, 16:45: "ignorar resumo do grupo deveria ser marcado por padrao" -- o cartao
        // de um perfil salvo antes da chave existir ja' vem marcado, e desmarcar e' que grava false
        assert.equal(flag.checked, true, 'a chave do resumo nao vem ligada por padrao');
        assert.equal(w.eval('atual.gatilhos[0].notificacaoSemGrupo'), undefined,
                     'a tela gravou a chave sem a pessoa mexer');
        flag.checked = false;
        flag.dispatchEvent(new w.Event('change', {bubbles: true}));
        assert.equal(w.eval('atual.gatilhos[0].notificacaoSemGrupo'), false, 'desmarcar nao foi para o rascunho');
        w.eval('atual.gatilhos[0].notificacaoApp="com.whatsapp";salvar()');
        const salvo = enviados[enviados.length - 1].fluxos[0];
        assert.equal(salvo.gatilhos[0].notificacaoSemGrupo, false, 'a chave nao foi gravada no perfil');
        w.salvo(true, '');   // libera o gravando: salvar() recusa escrever por cima de um salvamento
        // sem o gatilho de aviso a chave nao existe no rascunho
        w.carregar(JSON.stringify({versao: 1, fluxos: [perfil(1, true)]}));
        botaoEm(w.document.getElementById('app'), 'EDITAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        w.eval('salvar()');
        assert.ok(!('notificacaoSemGrupo' in enviados[enviados.length - 1].fluxos[0].gatilhos[0]),
                  'perfil de texto gravou a chave do resumo');
        w.window.close();
    }

    // 9 -- a trilha do cartao diz por que o aviso nao casou
    {
        const agora = Date.now();
        const avisos = [
            {quando: agora, app: 'WhatsApp Business', titulo: 'Divulgação 02', resultado: 'SEM_PERFIL_CORRESPONDENTE', novo: 'true', grupo: 'true'},
            {quando: agora, app: 'WhatsApp Business', titulo: 'Mari Da Garimpei', resultado: 'EXECUTOU|FIM_OK', novo: 'false', grupo: 'false'},
        ];
        const {w} = abrir([perfilAviso()], undefined, avisos);
        abrirGatilho(w);
        // 16/12, 16:45: "no caso em questao tambem essas informacoes nao sao necesarias, nao e'
        // necessario ter isso" -- a lista de avisos saiu do cartao, com o selo resumo/reposta.
        const pagina = textoDaPagina(w);
        assert.ok(!pagina.includes('AVISOS RECEBIDOS PELO WCA'), 'a lista voltou para o cartao');
        assert.equal(w.document.querySelectorAll('.app-trilho, .app-trilho-linha').length, 0,
                     'sobrou linha da trilha na tela');
        assert.equal(w.document.querySelectorAll('.app-trilho-marca').length, 0, 'sobrou o selo de resumo');
        // o que fica sao os filtros que decidem o aviso, e a ponte continua expondo o registro
        assert.ok([...w.document.querySelectorAll('.option')].some(n => n.textContent.includes('Só notificações novas')),
                  'sumiu o filtro de repostagem');
        assert.ok(w.eval('typeof window.FluxosBridge.avisosRecentes') === 'function',
                  'a ponte deixou de expor os avisos registrados');
        w.window.close();
    }

    // 10 -- sem ponte de execucao a barra nao finge que ligou
    {
        const {w, enviados} = abrir(documento(2), false);
        await longo(w, 1);
        botaoEm(w.document.getElementById('app'), 'ATIVAR').dispatchEvent(new w.Event('click', {bubbles: true}));
        assert.equal(enviados.length, 0, 'a barra gravou sem a ponte de execucao');
        assert.ok((w.document.getElementById('status').textContent || '').includes('indisponível'),
                  'a tela nao disse por que nao fez nada');
        w.window.close();
    }
    // 11 -- o icone da linha e' uma engrenagem com traco, e o cartao nao fica atras do teclado
    {
        const {w} = abrir([perfil(1, true)]);
        const botao = linha(w, 1).querySelector('.prop-icone');
        const svg = botao.querySelector('svg');
        assert.ok(svg, 'o icone nao montou um svg');
        assert.ok(svg.innerHTML.includes('<circle cx="12" cy="12" r="3"'), 'o icone nao e' + ' a engrenagem');
        assert.ok(svg.innerHTML.includes('M19.9 15.1'), 'a engrenagem perdeu o dente');
        const css = w.document.querySelector('style').textContent;
        // sem fill:none + stroke:currentColor o svg vem preto e vira uma bolinha (print 16/12)
        const regra = css.match(/\.profile-actions button\.prop-icone svg\{([^}]*)\}/);
        assert.ok(regra, 'sumiu a regra do icone');
        assert.ok(/fill:none/.test(regra[1]) && /stroke:currentColor/.test(regra[1]), 'o icone nao herda a cor do botao');
        // o cartao se marca para as regras do teclado poderem alcanca-lo
        botao.dispatchEvent(new w.Event('click', {bubbles: true}));
        const fundo = w.document.querySelector('.select-overlay');
        const dlg = w.document.querySelector('.select-dialog');
        assert.ok(fundo.classList.contains('prop-overlay'), 'o fundo do cartao nao se marcou');
        assert.ok(dlg.classList.contains('prop-cartao'), 'o cartao nao se marcou');
        const nota = dlg.querySelector('textarea');
        assert.equal(nota.getAttribute('rows'), '3', 'a nota continua alta');
        assert.ok(nota.classList.contains('prop-nota'), 'a nota nao ganhou classe propria');
        // o teclado: a pagina inteira e' coberta pelo body.wca-digitando que o
        // teclado-formularios.js poe ao focar -- tem de haver regra colando o cartao no topo
        const digitando = css.match(/body\.wca-digitando \.select-overlay\.prop-overlay\{([^}]*)\}/);
        const altura = css.match(/body\.wca-digitando \.select-overlay\.prop-overlay \.prop-cartao\{([^}]*)\}/);
        assert.ok(digitando && /padding-top:1rem/.test(digitando[1]), 'o cartao nao sobe quando o teclado abre');
        assert.ok(altura && /max-height:46vh/.test(altura[1]), 'o cartao nao limita a altura com o teclado aberto');
        const base = css.match(/\.select-overlay\.prop-overlay\{([^}]*)\}/);
        assert.ok(base && /align-items:flex-start/.test(base[1]) && /overflow:auto/.test(base[1]),
                  'o cartao nao cola no topo nem rola por dentro');
        // wca-digitando e' a marca que o teclado-formularios.js (injetado pelo IdiomaWca) poe
        // no body ao focar um campo -- a pagina ja' usava essa chave para o rodape do editor,
        // entao o cartao entrou no mesmo mecanismo em vez de inventar um sinal proprio
        assert.ok(/wca-digitando #editor-footer/.test(css), 'a pagina nao usa mais a marca do teclado');
        assert.ok(css.indexOf('body.wca-digitando .select-overlay.prop-overlay') > css.indexOf('.select-overlay.prop-overlay{'),
                  'a regra do teclado vem antes da regra base e nao vence');
        w.window.close();
    }
    console.log('Propriedades na lista, toque longo que marca, voltar no lugar do SAIR e resumo do grupo OK');
}

principal().then(() => {}).catch(e => {console.error(e.message); process.exit(1)});
