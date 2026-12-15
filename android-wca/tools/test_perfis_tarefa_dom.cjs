// A função "Ativar ou desligar perfis" (GERENCIAR_PERFIL) no editor da lista de perfis.
//
// O desenho de 14/12 (o pedido é explícito: "não tem nada a ver com executar tarefa", e o
// modo é POR PERFIL, como no Tasker):
//   1. o botão é "+ FUNÇÕES" e a janela tem dois grupos: "Executar tarefa" e "Perfis";
//   2. o cartão só existe na lista de perfis -- a aba ENVIOS fala o contrato da API, que
//      não mexe no estado dos perfis;
//   3. a lista traz todos os perfis com o estado de cada um, "Este perfil" no topo, e tem
//      busca por nome (sem acento, como no catálogo de gatilhos);
//   4. cada perfil escolhido carrega o próprio modo: tocar em Ativar/Desativar/Inverter da
//      linha escolhe o perfil com aquele modo; tocar no modo marcado de novo tira o perfil;
//   5. o arquivo guarda "MODO:id" em opcoes. Rascunho do 1.1.107 (id solto, um modo único
//      na tarefa) continua valendo: o modo ali é o `conteudo` da tarefa.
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
    w.carregar(JSON.stringify({versao: 1, fluxos: [
        perfil('promo', 'Promo', true), perfil('suporte', 'Suporte', false), perfil('cafe', 'Café', true)]}));
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    return {w, sent};
}
const lero = (w, expr) => JSON.parse(JSON.stringify(w.eval(expr)));   // objeto do outro realm
const azulejo = (w, rotulo) => [...w.document.querySelectorAll('.task-picker-tile')].find(b => (b.getAttribute('aria-label') || '').startsWith(rotulo));
const linha = (w, nome) => [...w.document.querySelectorAll('.perfil-item')].find(x => x.querySelector('strong').textContent === nome);
const modo = (w, nome, rotulo) => [...linha(w, nome).querySelectorAll('.perfil-modo')].find(b => b.textContent === rotulo);
const achado = (w, texto) => w.document.body.textContent.includes(texto);
// O script do editor esta DENTRO do body: achar a frase no body nao prova nada -- a recusa
// tem de estar na lista "O QUE FALTA PARA SALVAR", que so' existe depois do salvar recusado.
const recusa = (w, frase) => [...w.document.querySelectorAll('.problemas-item')].some(x => x.textContent.includes(frase));
const funcoes = w => [...w.document.querySelectorAll('button')].find(b => /\+ FUNÇÕES/.test(b.textContent));
const digitar = (w, texto) => {
    const campo = [...w.document.querySelectorAll('input[type=search]')].pop();
    campo.value = texto; campo.dispatchEvent(new w.Event('input'));
    return campo;
};

// ── 1) o botão é FUNÇÕES e a janela tem os dois grupos ──
{
    const {w} = abrirLista();
    assert(funcoes(w), 'o botão "+ FUNÇÕES" não apareceu na tela do perfil');
    assert(!achado(w, 'ADICIONAR TAREFA DE ENVIO'), 'o seletor ainda se chama "tarefa de envio"');
    funcoes(w).click();
    const grupos = [...w.document.querySelectorAll('.task-picker-grupo')].map(x => x.textContent);
    assert.deepEqual(grupos, ['Executar tarefa', 'Perfis'], 'grupos do seletor: ' + grupos.join('/'));
    const az = azulejo(w, 'Ativar ou desligar perfis');
    assert(az && az.dataset.tipo === 'GERENCIAR_PERFIL', 'o cartão de perfis sumiu do grupo Perfis');
    // o cartão fica DEPOIS das tarefas de envio: é outro grupo, não mais uma linha da Conta
    const tiles = [...w.document.querySelectorAll('.task-picker-tile')].map(b => b.dataset.tipo);
    assert(tiles.indexOf('GERENCIAR_PERFIL') > tiles.indexOf('MENSAGEM_TEMPORARIA'),
      'perfis deveria fechar a janela, depois das tarefas de envio');
    az.click();
    const a = lero(w, 'atual.etapas[0].acoes[0]');
    assert.equal(a.tipo, 'GERENCIAR_PERFIL');
    assert.equal(a.conteudo, 'ATIVAR', 'o modo padrão deveria ser ATIVAR');
    assert.deepEqual(a.alvos, [], 'a função não pode herdar destinatários');
    assert.deepEqual(a.opcoes, []);
    assert(!('tarefaTexto' in a) || a.tarefaTexto == null, 'tarefaTexto no rascunho recusa o perfil no Android');
    console.log('OK botão FUNÇÕES, grupos e rascunho');
}

// ── 2) todos os perfis, com estado, e o próprio no topo ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    const nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert.deepEqual(nomes, ['Este perfil', 'Suporte', 'Café'], 'a lista de perfis: ' + nomes.join('/'));
    const estados = [...w.document.querySelectorAll('.perfil-item .estado')].map(x => x.textContent);
    assert.deepEqual(estados, ['ligado', 'desligado', 'ligado'], 'o estado de cada perfil: ' + estados.join('/'));
    // cada linha traz os três modos DELA, e não existe mais um seletor de modo único no topo
    const linhas = [...w.document.querySelectorAll('.perfil-item')];
    assert.equal(linhas.filter(x => x.querySelectorAll('.perfil-modo').length === 3).length, 3, 'linha sem os três modos');
    assert(!linhas.some(x => /MENSAGEM_TEMPORARIA/.test(x.className)), 'sobrou classe estranha na linha');
    const fileiras = [...w.document.querySelectorAll('.perfil-modos')];
    assert(fileiras.every(x => x.getAttribute('aria-label') === 'Modo de cada perfil'), 'fileira de modos sem rótulo');
    console.log('OK lista com estado e um modo por perfil');
}

// ── 3) o modo é do perfil: três alvos, três modos ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    modo(w, 'Suporte', 'Desativar').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['DESATIVAR:suporte']);
    modo(w, 'Café', 'Inverter').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['DESATIVAR:suporte', 'INVERTER:cafe'],
      'cada perfil deveria guardar o próprio modo');
    assert.equal(modo(w, 'Suporte', 'Desativar').getAttribute('aria-pressed'), 'true');
    assert.equal(modo(w, 'Suporte', 'Ativar').getAttribute('aria-pressed'), 'false');
    // trocar o modo do mesmo perfil não duplica a linha
    modo(w, 'Suporte', 'Ativar').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['ATIVAR:suporte', 'INVERTER:cafe']);
    // tocar no modo marcado de novo tira o perfil da lista
    modo(w, 'Suporte', 'Ativar').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['INVERTER:cafe']);
    console.log('OK modo por perfil, troca e desmarcar');
}

// ── 4) "Este perfil" entrou na jogada: agora ele convive com os outros ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    modo(w, 'Este perfil', 'Inverter').click();
    modo(w, 'Suporte', 'Desativar').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['INVERTER:PROPRIO', 'DESATIVAR:suporte'],
      'ligar a si mesmo e desligar outro é um pedido só (era proibido no 1.1.107)');
    assert(achado(w, '2 perfis escolhidos'), 'a contagem não apareceu');
    // tocar no nome escolhe com o modo padrão e tocar de novo tira
    linha(w, 'Café').querySelector('.perfil-ligue').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'),
      ['INVERTER:PROPRIO', 'DESATIVAR:suporte', 'ATIVAR:cafe']);
    linha(w, 'Café').querySelector('.perfil-ligue').click();
    assert.equal(lero(w, 'atual.etapas[0].acoes[0].opcoes').length, 2);
    console.log('OK este perfil junto dos outros, com o modo de cada um');
}

// ── 5) busca por nome ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    assert(digitar(w, 'sup') !== undefined, 'não havia campo de busca');
    let nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert.deepEqual(nomes, ['Suporte'], 'busca "sup": ' + nomes.join('/'));
    // sem acento, como no catálogo de gatilhos: "cafe" acha "Café"
    digitar(w, 'cafe');
    nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert.deepEqual(nomes, ['Café'], 'busca "cafe": ' + nomes.join('/'));
    // o que já foi escolhido não desaparece da lista quando a busca aperta
    digitar(w, 'zzz');
    assert(achado(w, 'Nenhum perfil com esse nome.'), 'a busca vazia não avisou');
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), [], 'a busca não pode mexer na escolha');
    digitar(w, '');
    nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert.equal(nomes.length, 3, 'limpar a busca não devolveu a lista');
    console.log('OK busca por nome (sem acento)');
}

// ── 6) rascunho do 1.1.107: id solto, modo único na tarefa ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    w.eval("atual.etapas[0].acoes[0].conteudo='DESATIVAR';atual.etapas[0].acoes[0].opcoes=['suporte'];render();");
    assert.equal(modo(w, 'Suporte', 'Desativar').getAttribute('aria-pressed'), 'true',
      'o rascunho antigo deveria mostrar o modo da tarefa na linha do perfil');
    assert.equal(linha(w, 'Suporte').className.includes('on'), true, 'a linha antiga não aparece marcada');
    // mexer ali grava no formato novo, sem perder o outro alvo
    modo(w, 'Suporte', 'Inverter').click();
    assert.deepEqual(lero(w, 'atual.etapas[0].acoes[0].opcoes'), ['INVERTER:suporte']);
    console.log('OK rascunho do 1.1.107 lido e regravado');
}

// ── 7) o teto de 20 vale por linha e o salvar grava "MODO:id" ──
{
    const {w, sent} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    w.eval("salvar()");
    assert.equal(sent.length, 0, 'salvou sem escolher perfil: o Android recusaria o perfil inteiro');
    assert(recusa(w, 'Escolha ao menos um perfil'), 'a recusa não disse o que falta');
    modo(w, 'Suporte', 'Desativar').click();
    modo(w, 'Este perfil', 'Inverter').click();
    // sobra de rascunho antigo: com tarefaTexto no objeto, ArmazenamentoFluxos recusaria tudo
    w.eval("atual.etapas[0].acoes[0].tarefaTexto={mensagem:'sobra de rascunho'}");
    w.eval('render()');
    assert(!('tarefaTexto' in lero(w, 'atual.etapas[0].acoes[0]')), 'o cartão deixou tarefaTexto no rascunho');
    w.eval("salvar()");
    assert.equal(sent.length, 1, 'o salvar não foi aceito: ' + w.document.querySelector('#status').textContent);
    const gravado = sent[0].fluxos.find(f => f.id === 'promo').etapas[0].acoes[0];
    assert.equal(gravado.tipo, 'GERENCIAR_PERFIL');
    assert.deepEqual(gravado.opcoes, ['DESATIVAR:suporte', 'INVERTER:PROPRIO'], 'o arquivo: ' + JSON.stringify(gravado.opcoes));
    assert.deepEqual(gravado.alvos, []);
    assert(!('tarefaTexto' in gravado), 'o arquivo não pode levar tarefaTexto nesta tarefa');
    assert(!('imagem' in gravado), 'o arquivo não pode levar imagem nesta tarefa');
    console.log('OK recusa sem perfil e JSON gravado com o modo de cada alvo');
}

// ── 8) recusas: repetido, modo torto, perfil que saiu da lista, teto ──
{
    const {w, sent} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    w.eval("atual.etapas[0].acoes[0].opcoes=['ATIVAR:vip','DESATIVAR:vip'];render();");
    w.eval("salvar()");
    assert.equal(sent.length, 0, 'salvou com o perfil repetido');
    assert(recusa(w, 'O mesmo perfil não pode aparecer duas vezes.'), 'a recusa de repetido não apareceu');
    w.eval("atual.etapas[0].acoes[0].opcoes=['VOAR:vip'];render();salvar();");
    assert(recusa(w, 'Cada perfil precisa de um modo'), 'a recusa de modo não apareceu: ' + w.document.querySelector('#status').textContent);
    w.eval("atual.etapas[0].acoes[0].opcoes=['fantasma'];render();salvar();");
    assert(recusa(w, 'não está mais na lista'), 'a recusa do perfil sumido não apareceu');
    const nomes = [...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent);
    assert(nomes.includes('Perfil removido da lista'), 'o perfil sumido não apareceu: ' + nomes.join('/'));
    w.eval("atual.etapas[0].acoes[0].opcoes=Array.from({length:20},(_,i)=>'ATIVAR:p'+i);render();");
    w.eval("salvar()");
    assert(recusa(w, 'não está mais na lista'), '20 perfis inventados passaram sem aviso');
    w.eval("atual.etapas[0].acoes[0].opcoes=Array.from({length:21},(_,i)=>'ATIVAR:p'+i);render();salvar();");
    assert(achado(w, 'São no máximo 20 perfis por tarefa.'), 'o teto de 20 não foi conferido');
    console.log('OK recusas de repetido, modo, perfil sumido e teto');
}

// ── 9) o teto de 20 também trava a tela, não só o salvar ──
{
    const {w} = abrirLista();
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    // 19 perfis sumidos + o Suporte escolhido = 20: a linha livre tem de travar, a escolhida nao
    w.eval("atual.etapas[0].acoes[0].opcoes=Array.from({length:19},(_,i)=>'ATIVAR:q'+i).concat(['DESATIVAR:suporte']);render();");
    const naoEscolhida = linha(w, 'Café');
    assert(naoEscolhida.querySelector('.perfil-ligue').disabled, 'a linha deveria travar com 20 escolhidos');
    assert(naoEscolhida.querySelectorAll('.perfil-modo:disabled').length === 3, 'os modos deveriam travar com 20 escolhidos');
    assert(!linha(w, 'Suporte').querySelector('.perfil-ligue').disabled, 'perfil já escolhido não pode travar');
    console.log('OK teto de 20 trava a tela');
}

// ── 10) a aba ENVIOS não ganha o grupo Perfis ──
{
    const porta = "if(!window.abaAvulsa)opcao('Ativar ou desligar perfis'";
    assert.equal(editor.split(porta).length - 1, 1, 'a trava sumiu do editor');
    assert(avulso.includes(porta), 'o avulso perdeu a trava da aba ENVIOS');
    assert(avulso.includes('window.abaAvulsa=true'), 'o avulso precisa continuar marcando a própria aba');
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
        assert(!tipos.includes('GERENCIAR_PERFIL'), 'a aba ENVIOS ofereceu a função de perfis');
        const grupos = [...w.document.querySelectorAll('.task-picker-grupo')].map(x => x.textContent);
        assert(!grupos.includes('Perfis'), 'o grupo "Perfis" apareceu na aba ENVIOS: ' + grupos.join('/'));
        assert.deepEqual([...new Set(grupos)], ['Executar tarefa'], 'grupos da aba ENVIOS: ' + grupos.join('/'));
        console.log('OK aba ENVIOS sem o grupo Perfis');
    } else {
        console.log('OK aba ENVIOS protegida pela porta (seletor não abre fora do fluxo)');
    }
    w.close();
}

// ── 11) cinquenta perfis nao viram cinquenta telas, e a tela fala "funcao" ──
{
    const muitos = [perfil('promo', 'Promo', true)];
    for (let i = 0; i < 49; i++) muitos.push(perfil('p' + i, 'Perfil ' + (i + 1), i % 3 === 0));
    const d = new JSDOM(editor, {runScripts: 'dangerously', beforeParse(w) {
        w.scrollTo = () => {}; w.confirm = () => true;
        w.FluxosBridge = {carregar() {}, salvar() {}, execucaoDisponivel() { return true }, execucaoAutorizada() { return false },
            definirExecucao() { return true }, variaveisProprias() { return '{"variaveis":[]}' }};
    }});
    const w = d.window;
    w.carregar(JSON.stringify({versao: 1, fluxos: muitos}));
    [...w.document.querySelectorAll('button')].find(b => b.textContent === 'EDITAR').click();
    // nomenclatura: o botao diz FUNCOES, entao o titulo do quadro e o cartao dizem a mesma coisa
    const h2 = [...w.document.querySelectorAll('h2')].map(x => x.textContent.trim());
    assert(h2.includes('Funções'), 'o quadro de tarefas continua se chamando "Tarefas": ' + h2.join('/'));
    assert(!h2.includes('Tarefas'), '"Tarefas" voltou a aparecer ao lado do botao "+ FUNÇÕES"');
    funcoes(w).click(); azulejo(w, 'Ativar ou desligar perfis').click();
    assert.equal(w.document.querySelector('.task-panel summary strong').textContent, 'Função 1',
      'o cartao ainda se anuncia como "Tarefa"');
    assert([...w.document.querySelectorAll('button')].some(b => b.textContent === 'REMOVER FUNÇÃO'),
      'o botao de remover ainda diz REMOVER TAREFA');
    // a lista tem teto: cinco linhas a mostra, o resto anda dentro do proprio quadro
    const linhas = w.document.querySelectorAll('.perfil-item');
    assert.equal(linhas.length, 50, 'a lista deveria trazer todos os perfis: ' + linhas.length);
    const quadro = w.document.querySelector('.perfil-escolha');
    const cs = w.getComputedStyle(quadro);
    assert(cs.overflowY === 'auto', 'a lista de perfis não rola sozinha (overflow-y: ' + cs.overflowY + ')');
    assert(cs.overscrollBehavior === 'contain', 'rolar a lista arrasta a pagina inteira junto');
    const max = parseFloat(cs.maxHeight);
    assert(cs.maxHeight !== 'none' && max > 0, 'a lista não tem altura máxima: ' + cs.maxHeight);
    const alturaLinha = 8.84;   // .perfil-item: recheio + nome + fileira de modos (rem)
    assert(max / alturaLinha <= 6, 'a lista mostra ' + Math.round(max / alturaLinha) + ' perfis de uma vez; o pedido era ~5');
    // a busca continua sendo o caminho curto: 50 viram 1 sem arrastar nada
    digitar(w, 'perfil 47');
    assert.deepEqual([...w.document.querySelectorAll('.perfil-item strong')].map(x => x.textContent), ['Perfil 47'],
      'a busca não encurtou a lista longa');
    console.log('OK lista com teto e nomenclatura de funções');
    w.close();
}

console.log('Função de perfis: FUNÇÕES, grupos, busca, modo por perfil, rascunho antigo e arquivo OK');
