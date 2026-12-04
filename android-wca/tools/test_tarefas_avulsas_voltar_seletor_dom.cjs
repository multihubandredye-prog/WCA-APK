// Pedido do usuário (print da tela "Escolher contatos e grupos"): o voltar do sistema
// fechava a janela de ENVIOS e caía na tela inicial, em vez de voltar um passo.
//
// Causa: a tela de contatos NÃO é overlay. abrirSeletorDestinos() chama render(), que
// troca o #app inteiro; o estado fica na variável `seletor`. A checagem do voltar só
// olhava classes de overlay no DOM, então não via nada aberto e fechava a janela.
const assert = require('node:assert/strict'), fs = require('fs'), {JSDOM} = require('jsdom');
const html = fs.readFileSync('android-wca/app/src/main/assets/tarefas-avulsas.html', 'utf8');
const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
  w.scrollTo = () => {}; w.confirm = () => true;
  w.AvulsoBridge = {carregarContas() {}, buscarCatalogo() {}, enviar() {}, salvarEnvio() {}, listarEnvios() {},
    apagarEnvio() {}, limparEnvios() {}, escolherMidia() {}, miniatura() {},
    permissaoLocalizacao: () => true, localizacaoLigada: () => true};
}});
const w = d.window, doc = w.document;
w.carregarContas(JSON.stringify([{conta: '558197573129', dispositivo: 'd1', nome: 'P', estado: 'CONECTADO', principal: true}]));

// nada aberto na chegada
assert.equal(w.eval('window.avulsoTemCamada()'), false, 'aba limpa não pode reportar camada');

// abre a tela de contatos e grupos
w.eval("AV.dispositivo='d1';AV.conta='558197573129';abrirSeletorDestinos()");
assert(doc.querySelector('.picker-card'), 'a tela de contatos precisa estar na frente');
assert.equal(w.eval('window.avulsoTemCamada()'), true,
  'a tela de contatos troca o #app e por isso precisa contar como camada');

// voltar: fecha só a tela de contatos e mantém o usuário no ENVIOS
assert.equal(w.eval('window.avulsoVoltar()'), true);
assert.equal(doc.querySelector('.picker-card'), null, 'a tela de contatos precisa sair');
assert.equal(w.eval('window.avulsoTemCamada()'), false, 'depois de fechar não sobra camada');
assert.equal(w.eval('window.avulsoVoltar()'), false, 'sem nada aberto o Kotlin deve poder fechar a janela');

// os demais passos continuam fechando um por vez
w.eval("atual.etapas[0].acoes=[{tipo:'STATUS_TEXTO',conteudo:'x',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[],encaminhada:false,duracao:0,digitando:0}}];desenharAvulso();");
assert.equal(w.eval('window.avulsoTemCamada()'), false, 'tarefa recolhida não conta como camada');
doc.querySelector('.task-panel').open = true;
assert.equal(w.eval('window.avulsoTemCamada()'), true, 'tarefa expandida conta como camada');
assert.equal(w.eval('window.avulsoVoltar()'), true);
assert.equal(doc.querySelector('.task-panel').open, false);

// a tela nativa delega a decisão para a página
const tela = fs.readFileSync('android-wca/app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt', 'utf8');
assert.match(tela, /window\.avulsoTemCamada&&window\.avulsoTemCamada\(\)/,
  'TelaEnvioAvulso precisa perguntar à página o que está aberto');
assert.equal(/\.picker-card/.test(tela), false,
  'a lista de seletores não pode viver duplicada no Kotlin: ela já esqueceu o seletor de contatos uma vez');

console.log('Voltar em ENVIOS: tela de contatos fecha antes da janela OK');
