/*
 * A janela do que falta para salvar (print de 12/12, 11:36).
 *
 * O pedido: "faço todo o menu e clico ali para salvar ... eu tenho que colocar algum tipo de erro
 * para quando não adicionar um gatilho, quando tiver faltando alguma coisa para acionar o gatilho --
 * por exemplo com um texto específico, algum horário etc."
 *
 * O que estava acontecendo (medido no fonte): validar() tem ~60 checagens mas o erroCampo lancava
 * no PRIMEIRO problema, e mostrarErroCampo so' pendura a dica vermelha num campo registrado em
 * camposErro. Perfil sem gatilho (chave 'gatilhos' do perfil), card fechado e gatilho recolhido
 * mandavam a frase para $('status') -- uma linha no rodape, invisivel dentro da tela das regras.
 * Resultado: tocar em SALVAR PERFIL nao parecia fazer nada.
 *
 * A correcao roda o MESMO validar() em rodadas acumulando cada erro, abre uma janela com a lista
 * completa agrupada e faz cada item levar ao campo. Nada aqui simula a logica: a pagina real roda
 * no jsdom e o bridge e' um espião.
 */
const assert = require('node:assert/strict'), fs = require('fs');
const { JSDOM } = require('jsdom');
const HTML = 'android-wca/app/src/main/assets/tarefas-editor.html';

let casos = 0;
const falhas = [];

function montar() {
  let enviado = null;
  const d = new JSDOM(fs.readFileSync(HTML, 'utf8'), {
    runScripts: 'dangerously',
    beforeParse(w) {
      w.FluxosBridge = {
        carregar() {}, variaveisProprias: () => '', dispositivos: () => '',
        salvar(s) { enviado = JSON.parse(s) },
      };
      w.confirm = () => true; w.alert = () => {}; w.scrollTo = () => {};
    },
  });
  const w = d.window;
  w.eval(`iniciar();atual.nome='Teste';atual.conta='5511999999999';atual.dispositivo='d';
    atual.atendimento=true;atual.tipoGatilho='QUALQUER';atual.operadorGatilhos='OU';render();`);
  return { w, enviado: () => enviado, zerar: () => { enviado = null; } };
}

const ok = (nome) => { casos++; console.log('OK    ' + nome); return true; };
async function caso(nome, fn) {
  casos++;
  try { await fn(); console.log('OK    ' + nome); }
  catch (e) { falhas.push(nome); console.log('FALHOU ' + nome + '\n       ' + String(e && e.message || e).split('\n')[0].slice(0, 220)); }
}

// perfil com UM problema classico do print: gatilho 'Texto especifico' sem texto
const gatilhoSemTexto = (w) => w.eval(`
  atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''}];
  atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'TEXTO',conteudo:'oi',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
  atual.inicio='e1';render();`);

// o caso do usuario: sem gatilho nenhum e sem tarefa nenhuma
const semGatilho = (w) => w.eval(`
  atual.gatilhos=[];
  atual.etapas=[{id:'e1',nome:'Raiz',acoes:[],opcoes:[]}];
  atual.inicio='e1';render();`);

const itens = (w) => [...w.document.querySelectorAll('.problemas-item')].map((x) => x.textContent);
const grupos = (w) => [...w.document.querySelectorAll('.problemas-grupo')].map((x) => x.textContent);
const acha = (w, re) => [...w.document.querySelectorAll('.problemas-item')].find((x) => re.test(x.textContent));

// tres niveis de card, com um defeito la no fundo -- e' o print das 11:36 em tres niveis
const profundo = (w) => w.eval(`
  atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
  atual.etapas=[
    {id:'r1',nome:'Servicos',interno:false,mostrarMenu:true,
     acoes:[{tipo:'TEXTO',conteudo:'escolha',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],
     opcoes:[{resposta:'1',destino:'c2',tipo:'texto'}]},
    {id:'c2',nome:'Opcao 1',interno:true,acoes:[],opcoes:[{resposta:'2',destino:'c3',tipo:'texto'}]},
    {id:'c3',nome:'Submenu 2',interno:true,acoes:[{tipo:'IMAGEM',conteudo:'',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
  atual.inicio='r1';render();`);

(async () => {
  await caso('perfil sem gatilho: a lista diz "Escolha ao menos um gatilho." e nada e salvo', () => {
    const { w, enviado, zerar } = montar();
    semGatilho(w);
    zerar();
    w.eval('salvar()');
    assert.ok(w.document.querySelector('.problemas-overlay'), 'abrir o salvar com defeito nao mostrou janela nenhuma');
    assert.match(itens(w).join(' | '), /Escolha ao menos um gatilho/, 'sumiu o aviso de gatilho ausente: ' + itens(w).join('|'));
    assert.equal(enviado(), null, 'salvou mesmo com o perfil sem gatilho');
    assert.equal(w.document.getElementById('status').textContent, '', 'a frase ainda cai na linha de status');
  });

  await caso('todos os problemas saem de uma vez, nao so o primeiro', () => {
    const { w } = montar();
    w.eval(`
      atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''},{tipo:'CARROSSEL',cartao:99,texto:''}];
      atual.operadorGatilhos='E';
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'LINK',conteudo:'nao-e-link',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],
                     opcoes:[{resposta:'  ',destino:'nao-existe',tipo:'texto'}]},{id:'e2',nome:'Sem nada',acoes:[],opcoes:[]}];
      atual.inicio='e1';render();`);
    const l = w.eval('JSON.stringify(auditarProblemas(atual).map(e=>e.message))');
    const msgs = JSON.parse(l);
    for (const esperado of ['Informe o texto do gatilho.', 'Escolha o cartão do carrossel, de 1 a 10.',
      'Esta combinação com E nunca dispara: uma mensagem não pode ser de dois tipos ao mesmo tempo.',
      'Informe um link válido, começando com https://',
      'Confira as opções e seus destinos; não repita respostas no mesmo card.']) {
      assert(msgs.some((m) => m.startsWith(esperado)), 'ficou de fora: ' + esperado + ' | lista: ' + msgs.join(' | '));
    }
    assert.equal(w.eval('auditarProblemas(atual).length'), msgs.length, 'a auditoria nao e' + ' estável entre duas chamadas');
  });

  await caso('a janela agrupa por secao e traz o mesmo texto da dica', () => {
    const { w, zerar, enviado } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''}];atual.nome='  ';
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'TEXTO',conteudo:'',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();salvar()`);
    const g = grupos(w);
    assert(g.includes('Perfil'), 'sem o grupo do perfil: ' + JSON.stringify(g));
    assert(g.includes('Quando eu receber'), 'sem o grupo dos gatilhos: ' + JSON.stringify(g));
    assert(g.some((x) => /Regra 1/.test(x)), 'o grupo do card nao cita o card: ' + JSON.stringify(g));
    assert.equal(enviado(), null, 'salvou com problema');
    const tit = w.document.querySelector('.problemas-conta');
    assert.equal(tit.textContent, String(itens(w).length), 'a conta do titulo nao bate com os itens');
  });

  await caso('card ainda sem tarefa vira nota, nao bloqueio', () => {
    const { w } = montar();
    gatilhoSemTexto(w);
    w.eval(`atual.etapas.push({id:'e9',nome:'Mudo',acoes:[],opcoes:[]});render();salvar()`);
    const aviso = w.document.querySelector('.problemas-aviso');
    assert(aviso, 'sumiu a nota de card sem tarefa');
    assert.match(aviso.textContent, /Ainda sem tarefa:.*Mudo/, 'a nota nao cita o card: ' + aviso.textContent);
    assert(!itens(w).some((t) => /sem tarefa/i.test(t)), 'o card mudo entrou como bloqueio: ' + itens(w).join('|'));
    assert(!/Raiz/.test(aviso.textContent), 'a nota chamou de sem tarefa um card que tem tarefa: ' + aviso.textContent);
  });

  await caso('tocar no item fecha a janela, pinta a dica vermelha e foca o campo', () => {
    const { w } = montar();
    gatilhoSemTexto(w);
    w.eval('salvar()');
    const item = acha(w, /Informe o texto do gatilho/);
    assert(item, 'a lista nao tem o item do texto do gatilho: ' + itens(w).join('|'));
    item.click();
    assert.equal(w.document.querySelectorAll('.problemas-overlay').length, 0, 'a janela ficou na tela depois do toque');
    const dica = w.document.querySelector('.erro-campo');
    assert(dica, 'nenhuma dica vermelha apareceu no campo');
    assert.match(dica.textContent, /Informe o texto do gatilho/, 'a dica diz outra coisa: ' + dica.textContent);
    assert(dica.previousElementSibling, 'a dica nao esta colada no campo');
    assert.equal(dica.previousElementSibling.getAttribute('aria-invalid'), 'true', 'o campo nao esta marcado como invalido');
    assert.equal(w.document.activeElement, dica.previousElementSibling, 'o foco nao caiu no campo que precisa de conserto');
  });

  await caso('salto para card de terceiro nivel, com a tela das regras aberta', () => {
    const { w } = montar();
    profundo(w);
    w.eval('document.querySelector(".rules-gate").click()');
    assert.equal(w.eval('String(telaMenuAberta())'), 'true', 'a tela das regras nao abriu');
    w.eval('salvar()');
    const antes = w.eval('JSON.stringify({rota:rotaRegras,tela:telaMenuAberta()})');
    const item = acha(w, /Selecione uma imagem/);
    assert(item, 'a lista nao achou a imagem sem arquivo: ' + itens(w).join('|'));
    assert.match(item.textContent, /Submenu 1 . Submenu 2|Submenu/, 'o item nao diz em qual card esta: ' + item.textContent);
    item.click();
    const depois = JSON.parse(w.eval('JSON.stringify({rota:rotaRegras,foco:focoMenu,tela:telaMenuAberta()})'));
    assert.deepEqual(depois.rota, ['r1', 'c2', 'c3'], 'a rota nao desceu ate' + ' o card fundo (antes: ' + antes + '): ' + JSON.stringify(depois));
    assert.equal(depois.tela, true, 'o salto fechou a tela das regras em vez de descer');
    assert.equal(depois.foco, 'c3', 'o painel mostrado nao e' + ' o do card do problema');
    assert(w.document.querySelector('.tela-menu .submenu-panel'), 'o painel do card nao apareceu na tela');
    const dica = w.document.querySelector('.erro-campo');
    assert(dica && /Selecione uma imagem/.test(dica.textContent), 'sem dica dentro do card fundo: ' + (dica || 'nada').textContent);
  });

  await caso('salto para campo do perfil fecha a tela das regras', () => {
    const { w } = montar();
    profundo(w);
    w.eval('atual.nome="  ";document.querySelector(".rules-gate").click();render();salvar()');
    const item = acha(w, /Informe nome/);
    assert(item, 'sem item do nome: ' + itens(w).join('|'));
    assert.equal(w.eval('String(telaMenuAberta())'), 'true', 'a tela nao estava aberta para o teste');
    item.click();
    assert.equal(w.eval('String(telaMenuAberta())'), 'false', 'o salto para um campo do perfil deixou a tela das regras por cima');
    assert.equal(w.eval('JSON.stringify(rotaRegras)'), '[]', 'sobraram degraus de rota depois de sair da tela');
    const dica = w.document.querySelector('.erro-campo');
    assert(dica && /Informe nome/.test(dica.textContent), 'o campo do nome nao recebeu a dica');
  });

  await caso('a janela e una: dois salvos seguidos nao empilham', () => {
    const { w } = montar();
    gatilhoSemTexto(w);
    w.eval('salvar();salvar();salvar()');
    assert.equal(w.document.querySelectorAll('.problemas-overlay').length, 1, 'empilhou janelas do que falta');
    assert.equal(w.document.querySelectorAll('.problemas-item').length, 1, 'itens repetidos na janela: ' + itens(w).join('|'));
  });

  await caso('o voltar do aparelho fecha a janela do que falta', () => {
    const { w } = montar();
    gatilhoSemTexto(w);
    w.eval('salvar()');
    assert(w.document.querySelector('.problemas-overlay'), 'a janela nao abriu para o teste do voltar');
    assert.equal(w.eval('String(voltarEditor())'), 'true', 'o voltar disse que nao havia o que fechar');
    assert.equal(w.document.querySelectorAll('.problemas-overlay').length, 0, 'o voltar nao fechou a janela');
  });

  await caso('consertando tudo, o salvar volta a gravar', () => {
    const { w, enviado } = montar();
    gatilhoSemTexto(w);
    w.eval('salvar()');
    assert.equal(w.document.querySelectorAll('.problemas-overlay').length, 1, 'abriu a janela sem defeito nenhum?');
    w.eval(`atual.gatilhos[0].texto='pp';render();salvar()`);
    assert(enviado(), 'consertado o gatilho, o salvar nao gravou');
    assert.equal(w.document.querySelectorAll('.problemas-overlay').length, 0, 'a janela ficou aberta depois do salvar limpo');
    assert.equal(JSON.parse(JSON.stringify(enviado())).fluxos.some((f) => f.nome === 'Teste'), true, 'o perfil gravado nao e o editado');
  });

  await caso('a auditoria nao vaza: validar() sozinho continua parando no primeiro', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'LINK',conteudo:'x',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();`);
    const lanca = w.eval('(()=>{let lancou=false;try{validar(atual)}catch(e){lancou=!!e.campo}return String(lancou)})()');
    assert.equal(lanca, 'true', 'validar() direto deixou de lancar (a chave de auditoria ficou ligada)');
    assert.equal(w.eval('String(auditoria)'), 'null', 'a auditoria vazou ligada');
  });

  await caso('a janela fica acima de tudo e anima com a chave do app', () => {
    const { w } = montar();
    const css = [...w.document.querySelectorAll('style')].map((s) => s.textContent).join('\n');
    const z = (classe) => {
      const m = css.match(new RegExp('\\' + classe + '\\s*\\{[^}]*z-index:\\s*(\\d+)'));
      assert(m, 'sumiu o z-index de ' + classe);
      return +m[1];
    };
    assert(z('.problemas-overlay') > z('.select-overlay'), 'a janela do que falta ficou atras da janela de escolha');
    assert(z('.problemas-overlay') > z('.remove-overlay'), 'a janela do que falta ficou atras da confirmacao');
    assert(z('.problemas-overlay') > z('.task-picker-overlay'), 'atras do seletor de tarefa');
    assert(z('.problemas-overlay') > z('.tela-menu'), 'atras da tela das regras');
    assert(/\.problemas-overlay[^}]*background:#000000c8/.test(css.replace(/\s+/g, '')) || /background:#000000c8/.test(css), 'o fundo da janela nao escurece a pagina');
    const fonte = fs.readFileSync(HTML, 'utf8');
    assert(fonte.includes('body.sem-animacao .problemas-overlay'), 'a janela nao obedece a chave de animacao do app');
    assert(fonte.includes('.problemas-overlay>.problemas-dialog'), 'o dialogo nao entra animado');
  });

  await caso('nada de px na janela nova: a letra vem do rem da pagina', () => {
    const { w } = montar();
    const css = [...w.document.querySelectorAll('style')].map((s) => s.textContent).join('\n');
    for (const classe of ['.problemas-dialog', '.problemas-item', '.problemas-resumo', '.problemas-onde', '.problemas-grupo']) {
      const bloco = css.split('}').filter((b) => b.trim().startsWith(classe + '{'));
      assert(bloco.length, 'sumiu a regra de CSS de ' + classe);
      assert(!/font-size:\s*[0-9.]+px/.test(bloco.join('')), classe + ' fixa a letra em px');
    }
  });

  await caso('a chave de gatilho reconhece o gatilho sem o campo formatos', () => {
    // um gatilho criado na tela, antes de qualquer salvar, ainda nao tem 'formatos': era assim que
    // a linha ficava recolhida e o salto nao achava o input (o mostrarErroCampo olha os formatos).
    const { w } = montar();
    gatilhoSemTexto(w);
    assert.equal(w.eval('JSON.stringify((atual.gatilhos[0].formatos===undefined))'), 'true', 'a montagem do teste ja trouxe formatos');
    w.eval('salvar()');
    acha(w, /Informe o texto do gatilho/).click();
    assert(w.document.querySelector('.erro-campo'), 'o salto nao achou o campo do gatilho sem formatos');
  });

  await caso('dois gatilhos iguais sem texto sao dois itens, e cada um leva ao seu campo', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''},{tipo:'TEXTO',comparacao:'IGUAL',texto:''}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'TEXTO',conteudo:'oi',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    const repetidos = itens(w).filter((t) => /Informe o texto do gatilho/.test(t));
    assert.equal(repetidos.length, 2, 'os dois gatilhos viraram um item so: ' + itens(w).join(' | '));
    acha(w, /Informe o texto do gatilho/).click();
    assert.equal(w.eval('String(camposErro.get(atual.gatilhos[0]).texto===document.activeElement)'), 'true',
      'o primeiro item nao focou o input do primeiro gatilho');
    w.eval('salvar()');
    const depois = [...w.document.querySelectorAll('.problemas-item')].filter((t) => /Informe o texto do gatilho/.test(t.textContent));
    depois[depois.length - 1].click();
    assert.equal(w.eval('String(camposErro.get(atual.gatilhos[1]).texto===document.activeElement)'), 'true',
      'o segundo item nao focou o input do segundo gatilho');
  });

  await caso('duas enquetes num card aparecem na lista, mesmo vindo de um lancamento duro', () => {
    const { w, enviado, zerar } = montar();
    zerar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[
        {tipo:'ENQUETE',conteudo:'q1',opcoes:['a','b'],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}},
        {tipo:'ENQUETE',conteudo:'q2',opcoes:['c','d'],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    assert(w.document.querySelector('.problemas-overlay'), 'duas enquetes num card salvaram sem aviso');
    assert(itens(w).join(' | ').includes('apenas uma enquete'), 'a lista nao citou a enquete dupla: ' + itens(w).join(' | '));
    assert.equal(enviado(), null, 'salvou o card com duas enquetes');
  });

  await caso('a janela obedece a medida do teclado na tela', () => {
    const { w } = montar();
    w.eval('salvar()');
    const painel = w.document.querySelector('.problemas-overlay');
    // Em alguns aparelhos o 100vh do CSS continua com a altura antiga quando o teclado abre:
    // o encaixador passa a altura visivel real para cada janela listada em JANELAS_COM_TECLADO.
    w.window.visualViewport = { height: 420, offsetTop: 55 };
    w.eval('encaixarJanelas()');
    assert.equal(painel.style.height, '420px', 'a janela nao recebeu a altura visivel do teclado: ' + painel.style.height);
    assert.equal(painel.style.top, '55px', 'a janela nao subiu o que o teclado empurrou: ' + painel.style.top);
    assert.equal(painel.style.getPropertyValue('--wca-vv'), '420px',
      'a janela nao recebeu a variavel de altura (o CSS dela usa var(--wca-vv,100vh)): ' + painel.style.cssText);
    delete w.window.visualViewport;
    w.eval('encaixarJanelas()');
    assert(painel.style.height !== '420px', 'a janela ficou presa na altura do teclado fechado');
  });

  await caso('o horário incompleto aparece na lista e o toque chega no campo dele', () => {
    const { w } = montar();
    w.eval(`atual.horarioAtivo=true;atual.horarioInicio='';atual.horarioFim='';
      atual.intervaloFaixaMin=null;atual.gatilhos=[];render();salvar();`);
    const w2 = w.document.querySelector('.problemas-overlay');
    assert(w2, 'o horario quebrado salvou sem janela');
    const rotulos = itens(w);
    assert(rotulos.some((t) => /horários|horário/i.test(t)), 'a lista nao citou o horario: ' + rotulos.join(' | '));
    const grupo = [...w2.querySelectorAll('.problemas-grupo')].map((n) => n.textContent);
    assert(grupo.includes('Quando eu receber'), 'o horario caiu fora da secao de gatilho: ' + grupo.join(' / '));
    acha(w, /horários válidos/).click();
    const m = w.eval(`(()=>{const c=camposErro.get(atual)||{};const alvo=c.horarioInicio||c.horarioFim;
      return JSON.stringify({chegou:!!alvo&&alvo===document.activeElement,tag:document.activeElement.tagName,
        dica:(document.querySelector('.erro-campo')||{}).textContent})})()`);
    const medido = JSON.parse(m);
    assert.equal(medido.chegou, true, 'o toque nao caiu no campo do horario: ' + m);
    assert.equal(medido.tag, 'INPUT', 'o foco nao esta num campo de escrever: ' + m);
    assert(/horário/i.test(medido.dica || ''), 'a dica do horario nao acendeu no campo: ' + m);
  });

  await caso('nenhum item da lista é beco sem saída: todos chegam num campo', () => {
    const { w } = montar();
    // Um perfil com defeito em cada tipo de lugar: faixa do perfil, gatilho, card e tarefa.
    w.eval(`atual.horarioAtivo=true;atual.horarioInicio='';atual.horarioFim='';atual.intervaloFaixaMin=null;
      atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:''},{tipo:'CARROSSEL',botaoId:'',formatos:[]}];
      atual.operadorGatilhos='E';
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'LINK',conteudo:'site errado',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[{texto:'x',tipo:'menu',destino:'e2'}]},
        {id:'e2',nome:'Filho',interno:true,acoes:[{tipo:'IMAGEM',conteudo:'',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();`);
    w.eval('salvar()');
    const lista = [...w.document.querySelectorAll('.problemas-item')].map((x) => x.textContent);
    const n = lista.length;
    assert(n >= 4, 'a lista magra nao trouxe os defeitos todos: ' + n);
    assert(lista.some((t) => /Confira as opções/i.test(t)), 'a opcao sem resposta do card sumiu da lista: ' + lista.join(' | ').slice(0, 220));
    let no_rodape = 0;
    for (let i = 0; i < n; i++) {
      w.eval('salvar()');
      const alvo = [...w.document.querySelectorAll('.problemas-item')][i];
      const texto_item = alvo.textContent.slice(0, 60);
      alvo.click();
      const r = JSON.parse(w.eval(`JSON.stringify({janela:document.querySelectorAll('.problemas-overlay').length,
        dica:(document.querySelector('.erro-campo')||{}).textContent||null,
        tag:document.activeElement&&document.activeElement.tagName})`));
      assert.equal(r.janela, 0, 'o item ' + (i + 1) + ' deixou a janela na tela');
      const perto = JSON.parse(w.eval(`JSON.stringify({dica:(document.querySelector('.erro-campo')||{}).textContent||null,
        rodape:document.getElementById('status').textContent||null,
        ligado:(()=>{const d=document.querySelector('.erro-campo');
          return !!(d&&d.previousElementSibling&&d.previousElementSibling.isConnected)})()})`));
      if (perto.dica) {
        assert(perto.ligado, 'a dica do item ' + (i + 1) + ' nao esta pendurada num campo da tela');
      } else {
        // nao ha input para aquela chave (linha de opcao desenhada so' em outro modo): a frase
        // tem de aparecer no rodape, que e' o que sobrou de visivel depois de fechar a janela
        assert(perto.rodape, 'o item ' + (i + 1) + ' nao mostrou nada em lugar nenhum: ' + JSON.stringify(perto) + ' :: ' + texto_item);
        no_rodape++;
      }
    }
    assert(no_rodape >= 1, 'nenhuma falta precisou do rodape: o degrau de seguranca nao foi exercitado');
  });

  await caso('o card com tarefa de CARROSSEL desenha ate o fim (o maxLength nao derruba mais o render)', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'CARROSSEL',conteudo:'',carrosselImagens:'',carrosselTitulos:[],opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    const rotulos = itens(w).join(' | ');
    assert(/Carrossel de imagens/.test(rotulos), 'a lista escreveu o tipo bruto em vez do nome da tarefa: ' + rotulos.slice(0, 200));
    assert(!/CARROSSEL/.test(rotulos), 'o tipo cru vazou para a tela: ' + rotulos.slice(0, 200));
    acha(w, /carrossel/i).click();
    const m = JSON.parse(w.eval(`(()=>{const a=atual.etapas[0].acoes[0];const mapa=camposErro.get(a)||{};
      const botoes=[...document.querySelectorAll('button')].filter(b=>/DESTINAT|ESCOLHER/i.test(b.textContent||'')).length;
      const bt=mapa.carrosselBotao;
      return JSON.stringify({titulos:!!mapa.carrosselTitulos,imagens:!!mapa.carrosselImagens,botaoTexto:!!bt,
        maxLength:bt?bt.maxLength:-1,botoesEscolha:botoes,destinatarios:!!mapa.destinatarios})})()`));
    assert.equal(m.maxLength, 20, 'o limite de 20 caracteres do botao do carrossel nao foi aplicado: ' + JSON.stringify(m));
    assert.equal(m.botaoTexto, true, 'o campo do botao do carrossel nao foi registrado: ' + JSON.stringify(m));
    assert.equal(m.imagens, true, ' bloco das imagens do carrossel nao foi registrado: ' + JSON.stringify(m));
    assert.equal(m.destinatarios, false, 'o botao de destinatarios apareceu onde a tarefa envia para a conversa de origem?');
    const depois = JSON.parse(w.eval(`JSON.stringify({
      dicaAPI:/A API aceita imagens/.test(document.body.textContent),
      labels:[...document.querySelectorAll('label')].map(l=>l.textContent).filter(t=>/bot[aã]o do cart[aã]o/i.test(t)).length})`));
    assert.equal(depois.dicaAPI, true, 'o texto que vem depois do botao do carrossel nao foi desenhado (o render parou no meio): ' + JSON.stringify(depois));
    assert.equal(depois.labels, 1, 'sumiu o rotulo do botao do carrossel: ' + JSON.stringify(depois));
  });

  await caso('o titulo que falta em cada imagem do carrossel cai no campo do titulo', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'CARROSSEL',conteudo:'passeie',carrosselImagens:'/sdcard/a.jpg,/sdcard/b.jpg',carrosselTitulos:['um'],carrosselBotao:'ver',opcoes:[],tarefaTexto:{destino:'CONVERSA_DO_EVENTO',destinatarios:[]}}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    const alvo_item = acha(w, /título de cada imagem|título/i);
    assert(alvo_item, 'a falta dos titulos do carrossel nao apareceu: ' + itens(w).join(' | ').slice(0, 220));
    alvo_item.click();
    const m = JSON.parse(w.eval(`(()=>{const a=atual.etapas[0].acoes[0];const bt=(camposErro.get(a)||{}).carrosselTitulos;
      return JSON.stringify({registrado:!!bt,mesmo:bt===document.activeElement,conectado:!!(bt&&bt.isConnected),
        dica:(document.querySelector('.erro-campo')||{}).textContent})})()`));
    assert.equal(m.registrado, true, 'o campo do titulo do cartao nao foi registrado: ' + JSON.stringify(m));
    assert.equal(m.conectado, true, 'o campo do titulo nao esta na tela: ' + JSON.stringify(m));
    assert.equal(m.mesmo, true, 'o toque nao caiu no campo do titulo: ' + JSON.stringify(m));
  });

  await caso('as faltas que moram em botoes (participantes, pix, titulos) tem onde cair', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[
        {tipo:'CRIAR_GRUPO',conteudo:'',participantes:[],admins:[],opcoes:[]},
        {tipo:'PIX_CARD',conteudo:'abc',pixTitular:'',pixTipoChave:'CPF',opcoes:[]}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    const rotulos = itens(w).join(' | ');
    assert(/participante/i.test(rotulos), 'a lista nao citou os participantes do grupo: ' + rotulos.slice(0, 200));
    acha(w, /participante/i).click();
    const m = JSON.parse(w.eval(`(()=>{const a=atual.etapas[0].acoes[0];const bt=(camposErro.get(a)||{}).participantes;
      return JSON.stringify({registrado:!!bt,mesmo:bt===document.activeElement,conectado:!!(bt&&bt.isConnected),
        invalido:document.activeElement.getAttribute('aria-invalid'),dica:(document.querySelector('.erro-campo')||{}).textContent})})()`));
    assert.equal(m.registrado, true, 'o botao ESCOLHER PARTICIPANTES nunca e' + ' registrado: ' + JSON.stringify(m));
    assert.equal(m.conectado, true, 'o botao de participantes nao esta na tela: ' + JSON.stringify(m));
    assert.equal(m.mesmo, true, 'o toque nao caiu no botao de escolher participantes: ' + JSON.stringify(m));
    assert.equal(m.invalido, 'true', 'o botao tocado nao foi marcado como errado: ' + JSON.stringify(m));
    w.eval('salvar()');
    const pix = acha(w, /Pix|titular/i);
    pix.click();
    const q = JSON.parse(w.eval(`(()=>{const a=atual.etapas[0].acoes[1];const m=camposErro.get(a)||{};
      return JSON.stringify({titular:!!m.pixTitular,naTarefa:Object.values(m).includes(document.activeElement),
        dica:(document.querySelector('.erro-campo')||{}).textContent})})()`));
    assert.equal(q.titular, true, 'o campo do titular do Pix nao foi registrado: ' + JSON.stringify(q));
    assert(q.naTarefa === true || /Pix/i.test(q.dica || ''), 'o toque no item do Pix nao mostrou o problema do Pix: ' + JSON.stringify(q));
  });

  await caso('a falta de grupo (alvos) cai no botao de escolher grupos', () => {
    const { w } = montar();
    w.eval(`atual.gatilhos=[{tipo:'TEXTO',comparacao:'IGUAL',texto:'oi',formatos:[]}];
      atual.etapas=[{id:'e1',nome:'Raiz',acoes:[{tipo:'GRUPO_NOME',conteudo:'nome novo',alvos:[],grupos:[],opcoes:[]}],opcoes:[]}];
      atual.inicio='e1';render();salvar();`);
    const alvo = acha(w, /grupo/i);
    assert(alvo, 'a falta de grupo nao apareceu na lista: ' + itens(w).join(' | ').slice(0, 220));
    alvo.click();
    const m = JSON.parse(w.eval(`(()=>{const a=atual.etapas[0].acoes[0];const bt=(camposErro.get(a)||{}).alvos;
      return JSON.stringify({registrado:!!bt,conectado:!!(bt&&bt.isConnected),dica:(document.querySelector('.erro-campo')||{}).textContent})})()`));
    assert.equal(m.registrado, true, 'o botao de escolher grupos nao foi registrado: ' + JSON.stringify(m));
    assert.equal(m.conectado, true, 'o botao de escolher grupos nao esta na tela: ' + JSON.stringify(m));
    assert(/grupo/i.test(m.dica || ''), 'a dica nao falou do grupo: ' + JSON.stringify(m));
  });

  await caso('se o validar estourar, a janela diz que parou — nao cospe o erro do javascript', () => {
    const { w } = montar();
    w.eval(`abrirJanelaProblemas([{message:'Confira as opções.',campo:null,estouro:true},
      {message:'Informe o texto do gatilho.',campo:{obj:atual.gatilhos[0],chave:'texto'}}]);`);
    const nota = w.document.querySelector('.problemas-estouro');
    assert(nota, 'a nota de estouro nao apareceu na lista');
    assert(!/undefined|null is not/.test(nota.textContent), 'o texto cru do javascript vazou para a tela: ' + nota.textContent);
    const clicaveis = [...w.document.querySelectorAll('.problemas-item')];
    assert.equal(clicaveis.length, 1, 'a nota virou item clicavel: ' + clicaveis.map((x) => x.textContent).join(' // '));
    // a chave sem campo na tela cai no primeiro campo daquele mesmo bloco (e nao em lugar nenhum)
    const irmao = w.eval(`(()=>{const e={message:'Falta algo aqui.',campo:{obj:atual,chave:'campoQueNaoExiste'}};
      const ok=pularParaProblema(e);const d=document.querySelector('.erro-campo');
      return JSON.stringify({ok,invalido:!!document.querySelector('[aria-invalid]'),
        dica:d?d.textContent:null})})()`);
    const med = JSON.parse(irmao);
    assert.equal(med.ok, true, 'a chave sem campo proprio nao caiu em nenhum lugar: ' + irmao);
    assert.equal(med.dica, 'Falta algo aqui.', 'a dica nao foi pintada no bloco do defeito: ' + irmao);
    // e um objeto sem campo algum na tela devolve a frase para o rodape, em vez de sumir
    const sumiu = w.eval(`(()=>{const e={message:'Falta algo escondido.',campo:{obj:{},chave:'x'}};
      return JSON.stringify({ok:pularParaProblema(e),status:document.getElementById('status').textContent})})()`);
    const med2 = JSON.parse(sumiu);
    assert.equal(med2.ok, false, 'o salto fingiu que chegou num campo que nao existe');
    assert.equal(med2.status, 'Falta algo escondido.', 'a frase se perdeu: ' + sumiu);
  });

  await caso('se o validar estourar por dentro, a lista diz que parou — nao cospe o javascript', () => {
    const { w, enviado } = montar();
    gatilhoSemTexto(w);
    const antes = enviado();
    assert.equal(antes, null, 'o perfil quebrado ja' + ' salvou antes do estouro');
    w.eval(`const _validar=validar;validar=function(f){_validar(f);throw new TypeError('boom interno do app')};salvar();`);
    const janela = w.document.querySelector('.problemas-overlay');
    assert(janela, 'o estouro do validar nao abriu janela nenhuma');
    const nota = w.document.querySelector('.problemas-estouro');
    assert(nota, 'o estouro nao virou nota na lista: ' + itens(w).join(' | ').slice(0, 200));
    assert(/parou aqui/.test(nota.textContent), 'a nota nao diz que a conferencia parou: ' + nota.textContent);
    assert(!/boom interno/.test(janela.textContent), 'o texto do TypeError vazou para a tela: ' + janela.textContent.slice(0, 200));
    assert(itens(w).some((t) => /texto do gatilho/.test(t)), 'as faltas achadas antes do estouro sumiram: ' + itens(w).join(' | '));
    assert.equal(enviado(), null, 'com o validar estourando o perfil foi salvo mesmo assim');
  });

  console.log('\nJANELA DO QUE FALTA PARA SALVAR — ' + casos + ' casos, ' + falhas.length + ' falha(s)');
  falhas.forEach((f) => console.log('  - ' + f));
  process.exit(falhas.length ? 1 : 0);
})().catch((e) => { console.error('ERRO', e.message); process.exit(1); });
