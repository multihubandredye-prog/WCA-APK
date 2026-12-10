// Chamada nos dois editores: os tres gatilhos, a tarefa "Realizar chamada", os
// filtros de tipo/numero e o que sobra no JSON salvo.
// Regressao desta rodada: o painel era escrito junto com o motor, mas nada no
// projeto garantia que o campo aparecia, que o resumo do perfil citava a chamada
// ou que o filtro de tipo sumia no aviso de fim (que a API nao entrega tipo).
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
const atual_numeros=(w)=>w.eval('atual.gatilhos[0].chamadaNumeros');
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
  assert.match(colapsado,/Chamada recebida\s*Vídeo · 5581912345678/,'resumo do gatilho de chamada fora da faixa');
  assert(!/Números que acionam/.test(colapsado),'gatilho recolhido mostrando os filtros');
  w.eval('gatilhosExpandidos.add(atual.gatilhos[0]);render()');
  const corpo=visivel(w);
  assert.match(corpo,/Tipo de chamada/);
  assert.match(corpo,/Números que acionam/);
  assert.match(corpo,/Um número por linha, com DDI/);
  assert.equal(w.eval("resumoGatilho(atual,atual.gatilhos[0])"),'Vídeo · 5581912345678');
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
  // 5) validacao dos numeros
  w.eval("atual.gatilhos[0].chamadaNumeros=['123']");
  assert.throws(()=>w.eval('validar(atual)'),/DDI/);
  w.eval("atual.gatilhos[0].chamadaNumeros=Array.from({length:11},(_,i)=>'558199999000'+i)");
  assert.throws(()=>w.eval('validar(atual)'),/10 números/);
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
  const url=[...w.document.querySelectorAll('input')].find(e=>/URL pública do áudio/.test((e.previousElementSibling||{}).textContent||''));
  assert(url,'campo de URL da chamada nao encontrado');
  url.value='https://exemplo.com/b.mp3';url.dispatchEvent(new w.Event('input',{bubbles:true}));
  assert.equal(w.eval('atual.etapas[0].acoes[0].conteudo'),'','digitou a URL e o arquivo ficou');
  assert.equal(w.eval('atual.etapas[0].acoes[0].chamadaAudioUrl'),'https://exemplo.com/b.mp3');
  // 6) salvar: normaliza os filtros, descarta o tipo no fim e nao deixa texto na tarefa
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA_ENCERRADA',comparacao:'IGUAL',texto:'sobras',formatos:['.jpg'],chamadaTipo:'video',chamadaNumeros:['5581912345678']},{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'CHAMADA',conteudo:'0123456789abcdef0123456789abcdef',opcoes:['a','b'],tarefaTexto:{destino:'USUARIOS',destinatarios:[],mensagem:'sobra'},chamadaDuracao:'45',chamadaAudioUrl:''},{tipo:'CHAMADA',conteudo:'',opcoes:[],tarefaTexto:{destino:'USUARIOS',destinatarios:[],mensagem:'sobra'},chamadaDuracao:'45',chamadaAudioUrl:' https://exemplo.com/oi.mp3 '}]))};gravando=null;salvar()`);
  const gravadoSalvo=w.__salvo();
  assert(gravadoSalvo,'perfil de chamada nao salvou: '+w.document.getElementById('status').textContent);
  const gravado=gravadoSalvo.fluxos[0],g0=gravado.gatilhos[0],t0=gravado.etapas[0].acoes[0];
  assert.deepEqual(g0.chamadaNumeros,['5581912345678'],'numeros nao normalizados: '+JSON.stringify(g0.chamadaNumeros));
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
  // o campo aceita o numero escrito com pontuacao: um por linha, digitos juntos
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[]}],[{tipo:'CHAMADA',conteudo:'',opcoes:[],chamadaDuracao:0,chamadaAudioUrl:''}]))};gatilhosExpandidos.add(atual.gatilhos[0]);render()`);
  const campo=[...w.document.querySelectorAll('textarea')].find(e=>/Números que acionam/.test((e.previousElementSibling||{}).textContent||''));
  assert(campo,'campo de numeros da chamada nao encontrado');
  campo.value='55 (81) 91234-5678\n5511 3333-4444';
  campo.dispatchEvent(new w.Event('input',{bubbles:true}));
  assert.equal(atual_numeros(w).join('|'),'5581912345678|551133334444','numeros mal picados');
  // numero fora do formato bloqueia o salvar e marca o campo do gatilho
  w.__limparSalvo();
  // depois de um salvar bem sucedido o editor fica com gravando=payload; o Android
  // reseta ao recarregar a tela, aqui resetamos na mao para testar o proximo clique.
  w.eval(`atual=${JSON.stringify(perfil([{tipo:'CHAMADA',comparacao:'IGUAL',texto:'',formatos:[],chamadaNumeros:['12']}],[{tipo:'CHAMADA',conteudo:'',opcoes:[],chamadaDuracao:0,chamadaAudioUrl:''}]))};gravando=null;render();salvar()`);
  assert.equal(w.__salvo(),undefined,'salvou com numero incompleto');
  const aviso=w.document.querySelector('.erro-campo');
  assert(aviso&&/DDI/.test(aviso.textContent),'numero invalido nao marcou o campo: '+JSON.stringify(w.document.getElementById('status').textContent));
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
console.log('chamada: catalogo, painel, filtros do gatilho, validacao, JSON salvo e payload da aba');
