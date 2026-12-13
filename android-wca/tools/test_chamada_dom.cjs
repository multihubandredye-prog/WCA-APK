// Chamada nos dois editores: os tres gatilhos, a tarefa "Realizar chamada", o filtro
// de tipo e o que sobra no JSON salvo.
// Regressao desta rodada: "Números que acionam" era um segundo filtro de quem ligou,
// concorrente com "Quem pode acionar este perfil?" do topo do perfil. O campo saiu da
// tela. O teste garante tres coisas: o campo nunca mais aparece, um JSON antigo com
// chamadaNumeros ainda abre e ainda salva (a chave e' descartada), e a nota do cartao
// aponta para a lista do topo.
const assert=require('node:assert/strict'),fs=require('fs'),path=require('path'),{JSDOM}=require('jsdom');
const raiz=path.resolve(__dirname,'..','app','src','main','assets');
function abrir(arquivo){
  let salvo,limpar=()=>{salvo=undefined};
  const html=fs.readFileSync(path.join(raiz,arquivo),'utf8');
  const d=new JSDOM(html,{runScripts:'dangerously',beforeParse(x){
    x.scrollTo=()=>{};x.confirm=()=>true;x.alert=()=>{};x.requestAnimationFrame=f=>setTimeout(f,0);
    if(arquivo==='tarefas-avulsas.html')x.AvulsoBridge={carregarContas(){},buscarCatalogo(){},enviar(){},escolherMidia(t){x.__midia=t},permissaoLocalizacao:()=>true,localizacaoLigada:()=>true};
    else x.FluxosBridge={carregar(){},atualizarContas(){},contarAtendimentos(){},escolherMidia(t){x.__midia=t},salvar(s){salvo=JSON.parse(s)}};
    x.wcaMidiaEscolhida&&(x.wcaMidiaEscolhida=x.wcaMidiaEscolhida);
  }});
  d.window.__salvo=()=>salvo;d.window.__limparSalvo=limpar;
  return d.window;
}
// textContent do body inclui o <script> da pagina: as asserts de tela limpas
const visivel=(w)=>{const c=w.document.body.cloneNode(true);c.querySelectorAll('script,style').forEach(s=>s.remove());return c.textContent.replace(/\s+/g,' ')};
const perfil=(gatilhos,acoes)=>({id:'x',nome:'Chamada',conta:'c',dispositivo:'d',tipoGatilho:'QUALQUER',
  gatilhos,etapas:[{id:'e1',acoes,opcoes:[],mostrarMenu:false}],inicio:'e1',
  origensPermitidas:[],modoOrigem:'TODAS',horarioAtivo:false,modoAgendamento:'SEMANAL',
  operadorGatilhos:'OU',ativo:true});

// ---------------------------------------------------------------- editor de perfil
{
  const w=abrir('tarefas-editor.html');
  // 1) o seletor de tarefa oferece a chamada na secao Chamadas
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'TEXTO',conteudo:'Oi',opcoes:[]}]))};render();abrirSeletorTarefa(atual.etapas[0])`);
  const cartao=w.document.querySelector('.task-picker-dialog');
  assert(cartao,'seletor de tarefa nao abriu');
  const azulejo=w.document.querySelector('.task-picker-tile[data-tipo="CHAMADA"]');
  assert(azulejo,'catalogo sem a tarefa CHAMADA');
  assert.match(azulejo.textContent,/Realizar chamada/);
  assert.match(cartao.textContent,/Chamadas/);
  assert(azulejo.querySelector('svg'),'tile da chamada sem icone');
  // 2) clicar no catalogo monta o painel proprio da tarefa
  azulejo.click();
  const painel=()=>{const l=w.document.querySelectorAll('.task-panel .sub');return l[l.length-1]};
  let texto=(painel()?painel().textContent:'').replace(/\s+/g,' ');
  assert(painel(),'painel da nova tarefa nao montou');
  assert(!/Tarefa anterior indispon|Tarefa antiga indispon/.test(texto),'chamada caiu em tarefa antiga: '+texto.slice(0,120));
  for(const marca of ['Nenhum áudio selecionado','URL pública do áudio (opcional)','Duração máxima da chamada',
                      'Em segundos, de 1 a 600','Tocar o áudio dentro da chamada é experimental'])
    assert(texto.includes(marca),`painel da chamada sem "${marca}"`);
  // com um token da galeria o botao passa a trocar e a remover o audio
  w.eval("atual.etapas[0].acoes.at(-1).conteudo='0123456789abcdef0123456789abcdef';render()");
  texto=painel().textContent.replace(/\s+/g,' ');
  assert(/TROCAR ÁUDIO/.test(texto)&&/REMOVER ÁUDIO/.test(texto),'escolhido o audio, o painel nao trocou os botoes');
  assert.match(texto,/Áudio selecionado/);
  // 3) o gatilho mostra os filtros e o resumo do perfil cita a chamada
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[],chamadaTipo:'video',chamadaNumeros:['5581912345678']}],[{tipo:'CHAMADA',conteudo:'',opcoes:[],chamadaDuracao:30,chamadaAudioUrl:''}]))};render()`);
  // o bloco do gatilho nasce recolhido: o resumo aparece na faixa, os filtros so' quando abre
  const colapsado=visivel(w);
  assert.match(colapsado,/Chamada recebida\s*Vídeo\b/,'resumo do gatilho de chamada fora da faixa');
  w.eval('gatilhosExpandidos.add(atual.gatilhos[0]);render()');
  const corpo=visivel(w);
  assert.match(corpo,/Tipo de chamada/);
  // O numero nao e' mais filtro do gatilho: nem aberto o cartao mostra o campo antigo.
  assert(!/Números que acionam/.test(corpo),'a tela ainda oferece o filtro de numeros da chamada');
  assert(!/Um número por linha, com DDI/.test(corpo),'sobrou a ajuda do campo de numeros');
  assert.match(corpo,/Quem pode ligar é a lista de conversas que você escolhe em/,'cartao sem a nota da lista do topo');
  assert(!/5581912345678/.test(corpo),'a tela ainda ecoa os numeros guardados no JSON');
  assert.equal(w.eval("resumoGatilho(atual,atual.gatilhos[0])"),'Vídeo');
  assert.equal(w.eval("resumoGatilho(atual,{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]})"),'qualquer chamada');
  assert.match(w.eval("NOMES_GATILHO.CHAMADA_RECUSADA"),/Chamada recusada/);
  assert.match(w.eval("NOMES_GATILHO.CHAMADA_ENCERRADA"),/Chamada encerrada/);
  // perfil so com tarefa de chamada e' valido e contado
  assert.equal(w.eval('perfilTexto(atual)'),true,'perfil de chamada visto como antigo');
  assert.equal(w.eval('contaTarefas(atual)'),1,'tarefa de chamada nao contada no resumo');
  // 4) o aviso de fim nao tem filtro de tipo (a API nao entrega CallType ali)
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA_ENCERRADA',comparacao:'IGUAL',texto:'',formatos:[],chamadaTipo:'audio',chamadaNumeros:['5581912345678']}],[{tipo:'TEXTO',conteudo:'Acabou',opcoes:[]}]))};gatilhosExpandidos.add(atual.gatilhos[0]);render()`);
  const encerra=visivel(w);
  assert(!/Tipo de chamada/.test(encerra),'gatilho de fim mostrando filtro de tipo');
  assert.match(encerra,/O aviso de fim não informa se era áudio ou vídeo/);
  assert(!/Números que acionam/.test(encerra),'gatilho de fim com campo de numeros');
  // 5) um perfil antigo com numeros continua salvando: a chave nao e' mais cobrada
  w.eval("atual.gatilhos[0].chamadaNumeros=['123']");
  w.eval('validar(atual)');
  w.eval("atual.gatilhos[0].chamadaNumeros=Array.from({length:11},(_,i)=>'558199999000'+i)");
  w.eval('validar(atual)');
  // 5b) a tarefa valida o token, a URL e a duracao na propria tela
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'CHAMADA',conteudo:'video.mp3',opcoes:[],chamadaDuracao:0,chamadaAudioUrl:''}]))};render()`);
  assert.throws(()=>w.eval(`atual.etapas[0].acoes[0].conteudo='video.mp3';validar(atual)`),/arquivo de áudio/);
  assert.throws(()=>w.eval(`atual.etapas[0].acoes[0].conteudo='';atual.etapas[0].acoes[0].chamadaAudioUrl='exemplo.com/a.mp3';validar(atual)`),/URL do áudio/);
  assert.throws(()=>w.eval(`atual.etapas[0].acoes[0].chamadaAudioUrl='';atual.etapas[0].acoes[0].chamadaDuracao=900;validar(atual)`),/600 segundos/);
  assert.throws(()=>w.eval(`atual.etapas[0].acoes[0].chamadaDuracao=0;atual.etapas[0].acoes[0].chamadaAudioUrl='https://exemplo.com/a.mp3';atual.etapas[0].acoes[0].conteudo='zzzz';validar(atual)`),/arquivo de áudio/);
  // 5c) arquivo e URL sao exclusivos na tela: um anula o outro
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'CHAMADA',conteudo:'',opcoes:[],chamadaDuracao:0,chamadaAudioUrl:'https://exemplo.com/a.mp3'}]))};render()`);
  const botaoAudio=[...w.document.querySelectorAll('button')].find(e=>/SELECIONAR ÁUDIO/.test(e.textContent));
  assert(botaoAudio,'botao SELECIONAR ÁUDIO nao apareceu');
  botaoAudio.click();
  assert.equal(w.__midia,'AUDIO','botao de audio da chamada nao pediu um arquivo');
  w.eval("midiasRecebidas(JSON.stringify(['0123456789abcdef0123456789abcdef']))");
  assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'0123456789abcdef0123456789abcdef','token da galeria nao entrou na chamada');
  assert.equal(w.eval('atual.etapas[0].acoes[0].chamadaAudioUrl'),'','escolheu o arquivo e a URL ficou');
  // A linha de variaveis { } entrou entre o rotulo e a caixa desde a aba MINHAS VARIÁVEIS
  // (13/12): o input nao e' mais o irmao direto do label. Procura o primeiro input depois
  // do label, atravessando o que houver no meio, mas para no proximo label.
  function inputAposLabel(w,rotulo){
    const lb=[...w.document.querySelectorAll('label')].find(x=>rotulo.test(x.textContent||''));
    if(!lb)return undefined;
    for(let no=lb.nextElementSibling;no;no=no.nextElementSibling){
      if(no.tagName==='INPUT')return no;
      if(no.tagName==='LABEL')break;
      const dentro=no.querySelector&&no.querySelector('input');
      if(dentro)return dentro;
    }
    return undefined;
  }
  const url=inputAposLabel(w,/URL pública do áudio/);
  assert(url,'campo de URL da chamada nao encontrado');
  url.value='https://exemplo.com/b.mp3';url.dispatchEvent(new w.Event('input',{bubbles:true}));
  assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'','digitou a URL e o arquivo ficou');
  assert.equal(w.eval('atual.etapas[0].acoes[0].chamadaAudioUrl'),'https://exemplo.com/b.mp3');
  // 6) salvar: normaliza os filtros, descarta o tipo no fim e nao deixa texto na tarefa
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA_ENCERRADA',comparacao:'IGUAL',texto:'sobras',formatos:['.jpg'],chamadaTipo:'video',chamadaNumeros:['5581912345678']},{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'CHAMADA',conteudo:'0123456789abcdef0123456789abcdef',opcoes:['a','b'],tarefaTexto:{destino:'USUARIOS',destinatarios:[],mensagem:'sobra'},chamadaDuracao:'45',chamadaAudioUrl:''},{tipo:'CHAMADA',conteudo:'',opcoes:[],tarefaTexto:{destino:'USUARIOS',destinatarios:[],mensagem:'sobra'},chamadaDuracao:'45',chamadaAudioUrl:' https://exemplo.com/oi.mp3 '}]))};gravando=null;salvar()`);
  const gravadoSalvo=w.__salvo();
  assert(gravadoSalvo,'perfil de chamada nao salvou: '+w.document.getElementById('status').textContent);
  const gravado=gravadoSalvo.fluxos[0],g0=gravado.gatilhos[0],t0=gravado.etapas[0].acoes[0];
  assert.equal('chamadaNumeros' in g0,false,'o JSON guardou um filtro que nao existe mais: '+JSON.stringify(g0));
  assert.equal('chamadaTipo' in g0,false,'o aviso de fim guardou filtro de tipo');
  assert.equal(g0.texto,'','sobrou texto no gatilho de chamada');
  assert.equal('formatos' in g0||g0.formatos.length===0,true,'sobrou formato no gatilho de chamada');
  assert.equal(t0.conteudo,'0123456789abcdef0123456789abcdef','token da chamada sumiu');
  assert(!('tarefaTexto' in t0),'chamada guardou mensagem/tarefaTexto');
  assert.deepEqual(t0.opcoes,[],'chamada guardou linhas de menu');
  assert.equal(t0.chamadaDuracao,45,'duracao nao virou inteiro: '+JSON.stringify(t0.chamadaDuracao));
  const t1=gravado.etapas[0].acoes[1];
  assert.equal(t0.chamadaAudioUrl,'','token e URL nao valem juntos: '+JSON.stringify(t0.chamadaAudioUrl));
  assert.equal(t1.chamadaAudioUrl,'https://exemplo.com/oi.mp3','URL da chamada nao aparada');
  assert.equal(t1.conteudo,'','a chamada por URL carregou um token emprestado');
  // 7) quem pode ligar: a lista de conversas do topo, com o botao de escolher
  const topo=perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'TEXTO',conteudo:'Oi',opcoes:[]}]);
  topo.modoOrigem='SELECIONADAS';topo.origensPermitidas=['5581912345678@s.whatsapp.net'];
  w.eval(`atual=${JSON.stringify(topo)};gatilhosExpandidos.add(atual.gatilhos[0]);render()`);
  const tela=visivel(w);
  assert.match(tela,/Quem pode acionar este perfil\?/);
  assert.match(tela,/ESCOLHER CONTATOS E GRUPOS/,'lista do topo sem o botao de escolher');
  assert.match(tela,/1 conversa\(s\) selecionada\(s\)/,'a lista marcada nao apareceu no perfil');
  assert(!/Números que acionam/.test(tela),'voltou o campo de numeros do gatilho');
  // perfil de chamada com a lista do topo salva sem reclamar
  w.__limparSalvo();
  w.eval(`atual=${JSON.stringify(topo)};gravando=null;salvar()`);
  const comLista=w.__salvo();
  assert(comLista,'perfil com lista do topo nao salvou: '+w.document.getElementById('status').textContent);
  assert.deepEqual(comLista.fluxos[0].origensPermitidas,['5581912345678@s.whatsapp.net'],'a lista do topo sumiu do JSON');
  w.close();
}

// ---------------------------------------------------------------- aba ENVIOS
{
  const w=abrir('tarefas-avulsas.html');
  const tarefa={tipo:'CHAMADA',conteudo:'',opcoes:[],chamadaDuracao:30,chamadaAudioUrl:'https://exemplo.com/oi.mp3'};
  const payload=w.eval(`paraAcaoAvulsa(${JSON.stringify(tarefa)})`);
  assert.equal(payload.tipo,'CHAMADA');
  assert.equal(payload.chamadaDuracao,30,'duracao fora do payload da aba');
  assert.equal(payload.chamadaAudioUrl,'https://exemplo.com/oi.mp3','URL fora do payload da aba');
  // o catalogo da aba tambem oferece a tarefa (tres lugares, nao dois)
  w.eval("abrirSeletorTarefa({acoes:[]})");
  const azulejo=w.document.querySelector('.task-picker-tile[data-tipo="CHAMADA"]');
  assert(azulejo,'aba ENVIOS sem a tarefa de chamada');
  assert.match(azulejo.textContent,/Realizar chamada/);
  // resumo do cartao na lista de envios
  assert.match(w.eval(`resumoTarefa(${JSON.stringify({...tarefa,conteudo:'0123456789abcdef0123456789abcdef'})})`),/Áudio selecionado/);
  w.close();
}
console.log('chamada: catalogo, painel, filtro de tipo, lista do topo, JSON salvo e payload da aba');
