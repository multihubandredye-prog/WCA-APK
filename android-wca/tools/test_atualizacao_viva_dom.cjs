// A janela PERFIS aberta refazendo a lista no ato da mudanca feita pelo motor (1.1.111).
//
// O pedido do aparelho (15/12): "ele desativa, so que nao em tempo real com o aplicativo
// aberto — tenho que entrar e sair do aplicativo para ver a funcionalidade acontecendo".
//
// O mapa que isto cobre:
//   GerenciadorFluxos -> ArmazenamentoFluxos.trocarAtivos -> salvar -> anunciarMudanca
//   TelaTarefas (puxarPerfis/ouvirPerfis) -> js("perfisMudaram(<documento>)")
//   tarefas-editor.html -> perfisMudaram(): ajusta a linha, ou refaz se a estrutura mudou
//
// O que tem de ficar verdade:
//   1. mudando so' o estado, as linhas viram na hora e a pagina NAO se refaz (o no fica o
//      mesmo) -- era isso que jogava a rolagem para o topo;
//   2. perfil novo/removido/renomeado continua indo pelo render() de sempre;
//   3. editor aberto nao mexe na pagina, mas o documento por baixo acompanha o estado dos
//      outros perfis: um salvar nao pode desfazer a mudanca que o motor acabou de fazer;
//   4. gravando ou alternando, nada e reescrito (o toque da pessoa ganha do eco);
//   5. JSON ruim ou de outra versao nao faz nada.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const ED = 'android-wca/app/src/main/assets/tarefas-editor.html';
const AV = 'android-wca/app/src/main/assets/tarefas-avulsas.html';
const editor = fs.readFileSync(ED, 'utf8');

const perfil = (id, nome, ativo) => ({
    id, nome, conta: 'c1', dispositivo: 'd1', origem: 'INDIVIDUAL', tipoGatilho: 'QUALQUER',
    comparacao: 'IGUAL', gatilho: '', operadorGatilhos: 'OU',
    gatilhos: [{tipo: 'TEXTO', comparacao: 'IGUAL', texto: 'p-' + id, formatos: []}],
    horarioAtivo: false, inicio: 'e-' + id, ativo,
    etapas: [{id: 'e-' + id, acoes: [{tipo: 'TEXTO', conteudo: 'oi ' + id, opcoes: []}], opcoes: [], mostrarMenu: false}],
});
const doc = (fluxos) => JSON.stringify({versao: 1, fluxos});
// `rolagem` so' para conferir a devolucao do scrollY: jsdom devolve 0 de qualquer jeito.
function abrir(fluxos, rolagem) {
    const enviados = [], rolados = [];
    const d = new JSDOM(editor, {runScripts: 'dangerously', beforeParse(w) {
        Object.defineProperty(w, 'scrollY', {get: () => w.__y || 0, configurable: true});
        w.scrollTo = (x, y) => {w.__y = y; rolados.push(y)};
        w.__y = rolagem || 0;
        w.confirm = () => true;
        w.FluxosBridge = {carregar() {}, salvar(j) {enviados.push(JSON.parse(j))}, execucaoDisponivel() {return true},
            execucaoAutorizada() {return false}, definirExecucao() {return true}, variaveisProprias() {return '{"variaveis":[]}'}};
    }});
    const w = d.window;
    w.carregar(doc(fluxos));
    const apertar = (rotulo, n) => [...w.document.querySelectorAll('button')].filter(b => b.textContent === rotulo)[n || 0].click();
    return {w, enviados, rolados, apertar};
}
const estado = (w, i) => {
    const row = [...w.document.querySelectorAll('.profile-row')][i];
    return {ligado: row.querySelector('input[type=checkbox]').checked,
            rotulo: row.querySelector('.profile-info').children[2].textContent,
            previa: row.querySelector('.profile-preview').textContent,
            mudou: row.classList.contains('mudou'), id: row.dataset.perfil};
};
const empurrar = (w, json) => w.eval('perfisMudaram(' + JSON.stringify(json) + ')');

// 1 -- so' o estado: vira na hora, sem recriar a pagina
{
    const {w} = abrir([perfil('promo', 'Promo', true), perfil('suporte', 'Suporte', false)]);
    const no = w.document.querySelector('.profile-info');
    empurrar(w, doc([perfil('promo', 'Promo', false), perfil('suporte', 'Suporte', true)]));
    assert.equal(w.document.querySelector('.profile-info'), no, 'a pagina se refez por causa de um interruptor');
    assert.deepEqual(estado(w, 0), {ligado: false, rotulo: 'Desativado', previa: estado(w, 1).previa.replace('suporte', 'promo'), mudou: true, id: 'promo'});
    assert.equal(estado(w, 1).ligado, true);
    assert.equal(estado(w, 1).rotulo, 'Ativo');
    assert.equal(w.document.querySelectorAll('.profile-row.mudou').length, 2, 'nenhuma linha piscou');
    assert.equal(w.eval('documento.fluxos.map(f=>f.id+":"+f.ativo).join(",")'), 'promo:false,suporte:true');
    // repetir a mesma foto nao acende de novo: o aviso e' para o que mudou
    [...w.document.querySelectorAll('.profile-row')].forEach(r => r.classList.remove('mudou'));
    empurrar(w, doc([perfil('promo', 'Promo', false), perfil('suporte', 'Suporte', true)]));
    assert.equal(w.document.querySelectorAll('.profile-row.mudou').length, 0, 'pisca de novo sem ter mudado nada');
    assert.equal(w.document.querySelector('.profile-info'), no, 'a pagina se refez sem precisar');
    w.window.close();
}
// 2 -- estrutura mudou: vai pelo render() de sempre e devolve a rolagem
{
    const {w, rolados} = abrir([perfil('promo', 'Promo', true)], 640);
    const antes = w.document.querySelectorAll('.profile-row').length;
    empurrar(w, doc([perfil('promo', 'Promo', true), perfil('novo', 'Novo', false)]));
    assert.equal(w.document.querySelectorAll('.profile-row').length, antes + 1, 'perfil novo nao apareceu');
    assert.ok(rolados.includes(640), 'a rolagem nao foi devolvida');
    // renomear e remover tambem
    empurrar(w, doc([perfil('promo', 'Promo Renomeado', true)]));
    assert.equal(w.document.querySelectorAll('.profile-row').length, 1);
    assert.equal([...w.document.querySelectorAll('.profile-row strong')][0].textContent, 'Promo Renomeado');
    w.window.close();
}
// 3 -- editor aberto: pagina intacta, documento acompanha, salvar nao desfaz
{
    const {w, enviados, apertar} = abrir([perfil('promo', 'Promo', true), perfil('suporte', 'Suporte', true)]);
    apertar('EDITAR');                                       // abrindo o editor de "promo"
    assert.equal(w.document.querySelectorAll('.profile-row').length, 0, 'a lista continua na tela com o editor aberto');
    assert.equal(w.eval('atual.id'), 'promo');
    empurrar(w, doc([perfil('promo', 'Promo', true), perfil('suporte', 'Suporte', false)]));
    assert.equal(w.eval('documento.fluxos.find(f=>f.id==="suporte").ativo'), false, 'o editor nao acompanhou o motor');
    assert.equal(w.eval('documento.fluxos.find(f=>f.id==="promo").ativo'), true, 'mexeu no perfil que esta sendo editado');
    w.eval('salvar()');
    assert.ok(enviados.length, 'o salvar nao gravou nada');
    const pago = enviados[enviados.length - 1];
    assert.equal(pago.fluxos.find(f => f.id === 'suporte').ativo, false, 'o salvar desfez a mudanca do motor');
    assert.equal(pago.fluxos.find(f => f.id === 'promo').ativo, true);
    w.window.close();
}
// 4 -- gravando/alternando: o eco nao pisa no toque da pessoa
{
    const {w, enviados, apertar} = abrir([perfil('promo', 'Promo', true)]);
    w.eval('alternando=true');
    empurrar(w, doc([perfil('promo', 'Promo', false)]));
    assert.equal(estado(w, 0).ligado, true, 'o eco virou o interruptor durante o toque');
    assert.equal(w.eval('documento.fluxos[0].ativo'), true);
    w.eval('alternando=false;gravando={versao:1,fluxos:[]}');
    empurrar(w, doc([perfil('promo', 'Promo', false)]));
    assert.equal(estado(w, 0).ligado, true);
    w.eval('gravando=null;atual={id:"promo"}');
    empurrar(w, doc([perfil('promo', 'Promo', false)]));
    assert.equal(w.eval('documento.fluxos[0].ativo'), true, 'acompanhou o estado enquanto gravava');
    assert.ok(enviados.length === 0);
    w.window.close();
}
// 5 -- entrada ruim
{
    const {w} = abrir([perfil('promo', 'Promo', true)]);
    ['nada', '{"versao":2,"fluxos":[]}', '{"versao":1,"fluxos":"x"}', 'null', '{}'].forEach(bruto => {
        empurrar(w, bruto);
        assert.equal(w.document.querySelectorAll('.profile-row').length, 1, 'quebrou com ' + bruto);
        assert.equal(estado(w, 0).ligado, true);
    });
    w.window.close();
}
// 6 -- o que a Kotlin espera: a ponte, o registro e o anuncio na gravacao
assert.ok(/ArmazenamentoFluxos\.aoMudar\(ouvirPerfis\)/.test(fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/tarefas/TelaTarefas.kt', 'utf8')));
const tela = fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/tarefas/TelaTarefas.kt', 'utf8');
assert.ok(tela.includes('js("perfisMudaram(${JSONObject.quote(bruto)})")'), 'a tela nao anuncia a mudanca para a pagina');
assert.ok(tela.includes('deixarDeOuvir(ouvirPerfis)'), 'a tela deixa o ouvinte registrado depois de fechar');
const arm = fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt', 'utf8');
assert.ok(/anunciarMudanca\(\)/.test(arm.split('fun salvar')[1].split('fun trocarAtivos')[0]), 'salvar nao anuncia a mudanca');
assert.ok(arm.includes('CopyOnWriteArrayList'), 'a lista de ouvintes nao e' + ' segura para varios fios');
// 7 -- a aba ENVIOS carrega a mesma funcao (arquivo gerado), entao nada dela fica de fora
assert.ok(fs.readFileSync(AV, 'utf8').includes('function perfisMudaram(json){'), 'o arquivo gerado nao tem a funcao');
console.log('Atualização ao vivo: linha virando sem refazer a página, editor sem perder a mudança do motor e entrada ruim ignorada OK');
