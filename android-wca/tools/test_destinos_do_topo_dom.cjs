// Print de 19:19: com "Somente conversas selecionadas" e os grupos ja' escolhidos
// em "Quem pode acionar este perfil?", a tarefa de imagem pedia os destinatarios
// de novo. A tarefa herda a lista do topo e so' pergunta se o usuario quiser
// enviar para outro lugar.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const RAIZ = path.resolve(__dirname, '..');
const ler = p => fs.readFileSync(path.join(RAIZ, 'app/src/main/assets', p), 'utf8');

const html = ler('tarefas-editor.html');
const dom = new JSDOM(html, { runScripts: 'dangerously', pretendToBeVisual: true, url: 'https://x/' });
const w = dom.window;
w.scrollTo = () => {};

// Codigo do editor carregado na pagina de teste.
const codigo = html.slice(html.lastIndexOf('<script>') + 8, html.lastIndexOf('</script>'));

const grupos = ['120363000000000001@g.us', '120363000000000002@g.us'];
const usuario = '5511999990001@s.whatsapp.net';

function perfil(origens) {
  return {
    id: 'p1', nome: 'Teste', conta: 'a1', dispositivo: 'a1', origem: 'AMBOS',
    modoOrigem: 'SELECIONADAS', origensPermitidas: origens.slice(),
    tipoGatilho: 'HORARIO', horarioAtivo: true, horarioInicio: '19:22', horarioFim: '19:22',
    etapas: [{ id: 'e1', acoes: [], opcoes: [], mostrarMenu: false }],
  };
}

const rodar = (expr, f) => JSON.parse(JSON.stringify(w.eval(`(()=>{const f=${JSON.stringify(f)};${expr};return f})()`)));
const avaliar = (expr, f) => w.eval(`(()=>{const f=${JSON.stringify(f)};return ${expr}})()`);

// 1) destinosDoTopo / usaDestinosDoTopo existem e reconhecem a lista
assert.equal(typeof w.eval('destinosDoTopo'), 'function', 'falta destinosDoTopo');
assert.equal(typeof w.eval('usaDestinosDoTopo'), 'function', 'falta usaDestinosDoTopo');

const f1 = perfil(grupos);
assert.deepEqual([...avaliar('destinosDoTopo(f)', f1)], grupos, 'nao le a lista do topo');

// 2) tarefa sem escolha propria herda o topo e nao vira duas tarefas (so' grupos)
const f2 = perfil(grupos);
// 13/12, 15:30: 'sem escolha propria' hoje e' destino USUARIOS com lista vazia. Desde o print das
// 11:24 (10/12) um CONVERSA_DO_EVENTO com lista vazia significa exatamente 'a conversa que acionou o
// perfil' -- herdar por cima dele era desfazer a escolha na gravacao (o caso continua coberto abaixo).
f2.etapas[0].acoes = [{ tipo: 'IMAGEM', conteudo: '', opcoes: [],
  tarefaTexto: { destino: 'USUARIOS', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } }];
const saida2 = rodar('separarTarefas(f)', f2);
assert.equal(saida2.etapas[0].acoes.length, 1, 'tarefa so de grupos nao pode ser dividida');
assert.deepEqual(saida2.etapas[0].acoes[0].tarefaTexto.destinatarios, grupos, 'nao herdou a lista do topo');
assert.equal(saida2.etapas[0].acoes[0].tarefaTexto.destino, 'GRUPOS', 'destino devia ser GRUPOS');

// 3) lista do topo mista vira DUAS tarefas (motor guarda um tipo por tarefa)
const f3 = perfil([...grupos, usuario]);
f3.etapas[0].acoes = [{ tipo: 'TEXTO', conteudo: 'oi', opcoes: [],
  tarefaTexto: { destino: 'USUARIOS', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } }];
const saida3 = rodar('separarTarefas(f)', f3);
const acoes3 = saida3.etapas[0].acoes;
assert.equal(acoes3.length, 2, 'topo misto devia virar duas tarefas');
const dest3 = acoes3.map(a => a.tarefaTexto.destino).sort();
assert.deepEqual(dest3, ['GRUPOS', 'USUARIOS'], 'tipos errados: ' + dest3);
assert.deepEqual(acoes3.find(a => a.tarefaTexto.destino === 'USUARIOS').tarefaTexto.destinatarios, [usuario]);

// 4) escolha propria (diferente do topo) nao e' sobrescrita
const f4 = perfil(grupos);
f4.etapas[0].acoes = [{ tipo: 'IMAGEM', conteudo: '', opcoes: [],
  tarefaTexto: { destino: 'USUARIOS', destinatarios: [usuario], encaminhada: false, duracao: 0, digitando: 0 } }];
const saida4 = rodar('separarTarefas(f)', f4);
assert.deepEqual(saida4.etapas[0].acoes[0].tarefaTexto.destinatarios, [usuario], 'sobrescreveu a escolha do usuario');
assert.equal(saida4.etapas[0].acoes[0].tarefaTexto.destino, 'USUARIOS');

// 5) sem "conversas selecionadas" nada muda (o perfil continua como era)
const f5 = perfil([]);
f5.modoOrigem = 'TODAS';
f5.etapas[0].acoes = [{ tipo: 'IMAGEM', conteudo: '', opcoes: [],
  tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } }];
const saida5 = rodar('separarTarefas(f)', f5);
assert.equal(saida5.etapas[0].acoes[0].tarefaTexto.destino, 'CONVERSA_DO_EVENTO', 'quebrou o perfil sem selecao');

// 5b) print 10/12 11:24: a escolha 'a conversa que acionou o perfil' com lista vazia NAO e'
// 'sem escolha'. Nem o render (herdarDestinosDoTopo) nem o salvar (separarTarefas) podem re-enche-la.
const f5b = perfil(grupos);
f5b.etapas[0].acoes = [{ tipo: 'IMAGEM', conteudo: '', opcoes: [],
  tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } }];
const saida5b = rodar('separarTarefas(f)', f5b);
assert.deepEqual(saida5b.etapas[0].acoes[0].tarefaTexto.destinatarios, [], 'o salvar re-enchceu a conversa do evento');
assert.equal(saida5b.etapas[0].acoes[0].tarefaTexto.destino, 'CONVERSA_DO_EVENTO', 'o salvar trocou a escolha do usuario');
const f5c = perfil(grupos);
f5c.etapas[0].acoes = [{ tipo: 'IMAGEM', conteudo: '', opcoes: [],
  tarefaTexto: { destino: 'CONVERSA_DO_EVENTO', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } }];
avaliar('herdarDestinosDoTopo(f,f.etapas[0].acoes[0])', f5c);
assert.equal(f5c.etapas[0].acoes[0].tarefaTexto.destino, 'CONVERSA_DO_EVENTO', 'o render sobrescreveu a conversa do evento');

// 6) a tela oferece o atalho, mas o botao de escolher continua existindo
assert.match(html, /ENVIAR PARA OUTROS DESTINATÁRIOS/, 'falta o botao de trocar destinatarios');
assert.match(html, /herdarDestinosDoTopo/, 'falta herdar os destinatarios na criacao da tarefa');

// 7) tarefa criada do zero ja' nasce com os destinatarios do topo
const f7 = perfil(grupos);
// adicionarTarefa cria o tarefaTexto com destino USUARIOS quando o perfil nao tem conversa de origem
// (e' o caso do print 19:19, gatilho de horario), e o herdar preenche com o topo.
const nova = { tipo: 'IMAGEM', conteudo: '', alvos: [], opcoes: [],
  tarefaTexto: { categoria: '', destino: 'USUARIOS', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } };
const r7 = JSON.parse(JSON.stringify(w.eval(`(()=>{const f=${JSON.stringify(f7)};const a=${JSON.stringify(nova)};herdarDestinosDoTopo(f,a);return a})()`)));
assert.deepEqual(r7.tarefaTexto.destinatarios, grupos, 'tarefa nova nao herdou o topo');
assert.equal(r7.tarefaTexto.destino, 'GRUPOS', 'destino errado na tarefa nova: ' + r7.tarefaTexto.destino);

// 8) topo misto: destino AMBOS e o salvar divide em duas
const f8 = perfil([...grupos, usuario]);
const nova8 = { tipo: 'TEXTO', conteudo: 'oi', alvos: [], opcoes: [],
  tarefaTexto: { categoria: '', destino: 'USUARIOS', destinatarios: [], encaminhada: false, duracao: 0, digitando: 0 } };
const r8 = JSON.parse(JSON.stringify(w.eval(`(()=>{const f=${JSON.stringify(f8)};const a=${JSON.stringify(nova8)};herdarDestinosDoTopo(f,a);f.etapas[0].acoes=[a];separarTarefas(f);return f})()`)));
assert.equal(r8.tarefaTexto, undefined);
assert.equal(r8.etapas[0].acoes.length, 2, 'topo misto devia virar duas tarefas ao salvar');
console.log('Destinos do topo: tarefa herda a selecao do perfil OK');
