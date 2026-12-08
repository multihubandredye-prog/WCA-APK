// Painel da tarefa "Botões interativos" (print 21:23): o painel tinha DOIS
// seletores de destino — "Enviar mensagem para" (dono da tarefa) e "Enviar texto
// para" (do bloco generico de envio). Aqui o painel e' montado de verdade no
// jsdom e a duplicata e' contada.
const assert = require('node:assert/strict'), fs = require('fs'), path = require('path'), {JSDOM} = require('jsdom');
const RAIZ = path.resolve(__dirname, '..', 'app', 'src', 'main', 'assets');
const html = fs.readFileSync(path.join(RAIZ, 'tarefas-editor.html'), 'utf8');

function abrir() {
  const d = new JSDOM(html, {runScripts: 'dangerously', beforeParse(w) {
    w.scrollTo = () => {}; w.confirm = () => true; w.wcaAnimacoes = false;
    w.FluxosBridge = {carregar() {}, salvar() {}, contarAtendimentos() {}, miniatura() {},
      escolherMidia() {}, buscarCatalogo() {}, permissaoLocalizacao: () => true,
      localizacaoLigada: () => true, pedirPermissaoLocalizacao() {}, execucaoDisponivel: () => true};
  }});
  const w = d.window;
  w.carregar('{"versao":1,"fluxos":[]}');
  w.eval("iniciar(); atual.conta='558197573129'; atual.dispositivo='d1'; render();");
  return w;
}

function adicionar(w, nome) {
  w.eval('abrirSeletorTarefa(atual.etapas[0])');
  const tile = [...w.document.querySelectorAll('.task-picker-tile')].find(t => t.textContent.includes(nome));
  assert(tile, 'o seletor precisa ter o tile ' + nome);
  tile.click();
}

function rotulos(w) {
  return [...w.document.querySelectorAll('#app label')].map(l => l.textContent.trim());
}

// 1) um unico seletor de destino, com o rotulo proprio da tarefa
{
  const w = abrir();
  adicionar(w, 'Botões interativos');
  const lista = rotulos(w);
  assert(lista.includes('Enviar mensagem para'), 'a tarefa precisa do seletor proprio: ' + lista.join(' | '));
  assert(!lista.includes('Enviar texto para'), 'o segundo seletor de destino voltou: ' + lista.join(' | '));
  assert.equal(lista.filter(t => /^Enviar .* para$/.test(t)).length, 1, 'so pode haver um seletor de destino');
  w.close();
}

// 2) o resumo do painel nomeia a tarefa (antes dizia "Tarefa anterior indisponivel")
{
  const w = abrir();
  adicionar(w, 'Botões interativos');
  const resumo = w.document.querySelector('.task-summary').textContent;
  assert(/Botões interativos/.test(resumo), 'resumo do painel: ' + resumo);
  assert(!/Tarefa anterior indisponível/.test(resumo), 'resumo do painel: ' + resumo);
  w.close();
}

// 3) a miniatura aparece depois de escolher a imagem da galeria
{
  const w = abrir();
  adicionar(w, 'Botões interativos');
  // Escolher da galeria marca a tarefa como pendente; a ponte do Android devolve
  // o token em midiasRecebidas, como no aparelho.
  const escolher = [...w.document.querySelectorAll('#app button')].find(b => /ESCOLHER DA GALERIA/.test(b.textContent));
  assert(escolher, 'o painel precisa do botao da galeria');
  escolher.click();
  w.eval("midiasRecebidas(JSON.stringify(['0123456789abcdef0123456789abcdef']),'')");
  const mini = w.document.querySelector('#app .cabecalho-img-mini');
  assert(mini, 'a miniatura do cabecalho precisa aparecer ao escolher a imagem');
  assert.equal(mini.dataset.token, '0123456789abcdef0123456789abcdef');
  const rotulosDepois = rotulos(w);
  assert(!rotulosDepois.includes('Enviar texto para'), 'a duplicata nao pode voltar depois de escolher a imagem');
  w.close();
}


// 4) a imagem do cabecalho escolhida na galeria vai para midiaBotoes (nao para o corpo)
//    e o corpo digitado continua sendo o texto da mensagem
{
  const w = abrir();
  adicionar(w, 'Botões interativos');
  // No editor de perfis o corpo e' o unico textarea do painel (a caixa de
  // destinatarios so' existe na aba ENVIOS).
  const corpo = [...w.document.querySelectorAll('#app textarea')].pop();
  corpo.value = 'texto digitado'; corpo.dispatchEvent(new w.Event('input', {bubbles: true}));
  const escolher = [...w.document.querySelectorAll('#app button')].find(b => /ESCOLHER DA GALERIA/.test(b.textContent));
  escolher.click();
  w.eval("midiasRecebidas(JSON.stringify(['0123456789abcdef0123456789abcdef']),'')");
  const a = w.eval('JSON.stringify(atual.etapas[0].acoes[0])');
  const acao = JSON.parse(a);
  assert.equal(acao.midiaBotoes, '0123456789abcdef0123456789abcdef', 'a imagem precisa ir para o cabecalho');
  assert.equal(acao.conteudo, 'texto digitado', 'o corpo nao pode virar o codigo da imagem');
  const mini = w.document.querySelector('#app .cabecalho-img-mini');
  assert(mini && mini.dataset.token === acao.midiaBotoes, 'a miniatura precisa aparecer depois de escolher');
  w.close();
}

// 5) rascunho salvo pela 1.0.83 (imagem caiu no corpo) e' reparado ao abrir o painel
{
  const w = abrir();
  w.eval("atual.etapas[0].acoes=[{tipo:'BOTOES_INTERATIVOS',conteudo:'0123456789abcdef0123456789abcdef',opcoes:['reply|Confirmar|confirmar|'],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}];render();");
  const acao = JSON.parse(w.eval('JSON.stringify(atual.etapas[0].acoes[0])'));
  assert.equal(acao.midiaBotoes, '0123456789abcdef0123456789abcdef', 'o token preso no corpo vira imagem do cabecalho');
  assert.equal(acao.conteudo, '', 'o corpo volta a ficar vazio para o texto');
  w.close();
}

console.log('test_botoes_interativos_dom: 5 cenarios OK');
