// "Horário marcado" no catálogo + faixa com Início = Fim (envio único por dia).
//
// O usuario perguntou como pedir UM horario sem "A cada". O caminho ja' existia
// no motor (AgendaSemanal.proximaFaixa trata Inicio igual ao Fim como um envio
// por dia), mas nao havia como chegar nele pela tela: o catalogo so' oferecia a
// faixa, e a faixa abria com "A cada" marcado. Este teste guarda as duas portas.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const RAIZ = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(RAIZ, 'app/src/main/assets/tarefas-editor.html'), 'utf8');
// O app responde ao salvar com salvo(true) e, na edição (editorInicial), fecha o
// editor -- para conferir o segundo perfil a tela é reaberta a cada bloco.
let salvos = [];
const dom = new JSDOM(html, {
  runScripts: 'dangerously',
  beforeParse(w) {
    w.FluxosBridge = { carregar() {}, salvar(x) { salvos.push(JSON.parse(x)); w.salvo(true); }, miniatura() {} };
    w.confirm = () => true;
  },
});
const w = dom.window;
const botao = t => [...w.document.querySelectorAll('button')].find(b => b.textContent.trim() === t);
w.iniciar();
w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'USUARIOS',destinatarios:['5511888888888'],encaminhada:false,duracao:0,digitando:0}}];atual.inicio=atual.etapas[0].id;atual.nome='Perfil horário';render()");

// 1) O catalogo oferece "Horário marcado".
w.eval("abrirCatalogo('criar')");
const item = [...w.document.querySelectorAll('.catalog-item')].find(b => b.textContent.includes('Horário marcado'));
assert.ok(item, 'o catalogo precisa oferecer Horário marcado');
assert.ok(!item.textContent.includes('Faixa de horário'), 'sao duas opcoes diferentes');

// 2) Escolher Horário marcado troca os gatilhos de mensagem pelo agendamento
// (aplicado na hora, sem precisar marcar e confirmar).
item.click();
assert.equal(w.eval("atual.tipoGatilho"), 'HORARIO');
assert.equal(w.eval("Array.isArray(atual.gatilhos)"), false, 'horario marcado nao usa gatilhos');
assert.equal(w.eval("atual.horaAgendada"), '08:00');
assert.ok(w.document.body.textContent.includes('Horário marcado'));
w.eval('validar(atual)');
w.eval('salvar()');
const salvoHora = salvos[salvos.length - 1].fluxos[0];
assert.equal(salvoHora.tipoGatilho, 'HORARIO');
assert.equal(salvoHora.horaAgendada, '08:00');
assert.ok(!('gatilhos' in salvoHora), 'nao pode salvar os dois formatos');

// 3) Voltar para faixa, sem "A cada", com Início = Fim -> um envio por dia.
// (salvo(true) fecha o editor; aqui a lista ja' foi atualizada e basta reabrir)
w.eval('iniciar()');
w.eval(`
  atual.conta='5511999999999';atual.dispositivo='d';atual.nome='Perfil diário';
  atual.etapas[0].acoes=[{tipo:'TEXTO',conteudo:'oi',tarefaTexto:{destino:'USUARIOS',destinatarios:['5511888888888'],encaminhada:false,duracao:0,digitando:0}}];
  atual.inicio=atual.etapas[0].id;
  atual.tipoGatilho='QUALQUER';atual.gatilhos=[];atual.operadorGatilhos='OU';
  atual.horarioAtivo=true;atual.horarioInicio='09:00';atual.horarioFim='09:00';atual.diasAtivos=[];delete atual.intervaloFaixaMin;
  render();
`);
assert.ok(w.document.body.textContent.includes('Na faixa com Início = Fim, sem o A cada, o perfil envia uma vez por dia neste horário.'), 'faltou explicar o Início = Fim');
w.eval('validar(atual)');
w.eval('salvar()');
const salvoDia = salvos[salvos.length - 1].fluxos.find(f => f.nome === 'Perfil diário');
assert.equal(salvoDia.horarioAtivo, true);
assert.equal(salvoDia.horarioInicio, '09:00');
assert.equal(salvoDia.horarioFim, '09:00');
assert.ok(!('intervaloFaixaMin' in salvoDia), 'sem A cada o campo precisa sair do arquivo');
assert.ok(!('gatilhos' in salvoDia) || salvoDia.gatilhos.length === 0, 'perfil com só a faixa');

// 4) A prévia mostra o envio diário.
assert.ok(w.eval("previaPerfil(documento.fluxos.find(f=>f.nome==='Perfil diário'))").includes('09:00'), 'a previa precisa mostrar o horario unico');

// 5) Desmarcar o A cada com faixa aberta e Início != Fim avisa em vez de só bloquear.
w.eval('iniciar()');
w.eval(`
  atual.conta='5511999999999';atual.dispositivo='d';
  atual.tipoGatilho='QUALQUER';atual.gatilhos=[];
  atual.horarioAtivo=true;atual.horarioInicio='09:00';atual.horarioFim='18:00';atual.intervaloFaixaMin=60;
  janelaExpandida=true;render();
`);
const linhaRep = [...w.document.querySelectorAll('.repeat-row input[type=checkbox]')][0];
assert.ok(linhaRep, 'faltou o A cada');
linhaRep.checked = false;
linhaRep.onchange();
assert.match(w.document.getElementById('status').textContent, /Sem o A cada e sem gatilho, use Início = Fim/);

// 6) Horário marcado e faixa não se misturam.
// Horario marcado nao aparece em "mais um gatilho" (ele substitui os outros).
w.eval('iniciar()');
w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.tipoGatilho='QUALQUER';atual.gatilhos=[];");
w.eval("fecharCatalogo();abrirCatalogo('adicionar')");
assert.equal(w.eval("catalogo.modo"), 'adicionar');
assert.ok(![...w.document.querySelectorAll('.catalog-item')].some(b => b.textContent.includes('Horário marcado')), 'horario marcado nao combina com outros gatilhos');
// E a faixa nao entra enquanto o perfil for de horario marcado.
w.eval("fecharCatalogo();atual.tipoGatilho='HORARIO';atual.gatilhos=[];render();abrirCatalogo('adicionar')");
const faixaAgora = [...w.document.querySelectorAll('.catalog-item')].find(b => b.textContent.includes('Faixa de horário'));
if (faixaAgora) {
  faixaAgora.click();
  assert.equal(w.eval("atual.tipoGatilho"), 'HORARIO', 'a faixa não pode substituir o horário marcado');
  assert.match(w.document.getElementById('status').textContent, /Remova o horário marcado/);
}

dom.window.close();
console.log('Horário único (Início = Fim) e Horário marcado no catálogo OK');
