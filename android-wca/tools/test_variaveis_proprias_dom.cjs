// -*- coding: utf-8 -*-
/**
 * A aba MINHAS VARIÁVEIS da janela VARIÁVEIS { } (1.1.95), medida no arpão jsdom.
 *
 * Cada caso aperta o botão de verdade e olha o que chegou na ponte (o aparelho), o campo de
 * texto e a árvore da janela. Nenhum caso relendo texto-fonte procurando string: foi assim que
 * a 1.1.93 deixou passar um marcador que ninguém lia.
 */
const fs=require('fs'),path=require('node:path'),assert=require('node:assert/strict'),{JSDOM}=require('jsdom');
const HTML=path.resolve(__dirname,'../app/src/main/assets/tarefas-editor.html');
const AVULSO=path.resolve(__dirname,'../app/src/main/assets/tarefas-avulsas.html');
const falhas=[];let casos=0;
function caso(nome,fn){casos++;try{fn();console.log('OK    '+nome)}catch(e){falhas.push(nome);console.log('FALHOU '+nome+'\n      '+String(e&&e.message||e).split('\n').slice(0,4).join('\n      '))}}

/** @param {{guardadas?:Array,avulsa?:boolean,erroGravacao?:string,semGravacao?:boolean,semLeitura?:boolean}} o */
function montar(o){
 o=o||{};
 const aparelho={lista:(o.guardadas||[]).map(p=>({nome:p.nome,valor:p.valor}))};
 const tentativas=[];
 const d=new JSDOM(fs.readFileSync(HTML,'utf8'),{runScripts:'dangerously',beforeParse(w){
  const bridge={carregar(){},salvar(){}};
  if(!o.semLeitura)bridge.variaveisProprias=()=>JSON.stringify({variaveis:aparelho.lista});
  if(!o.semGravacao)bridge.gravarVariaveisProprias=(j)=>{const l=JSON.parse(j).variaveis;tentativas.push(l);
   if(!o.erroGravacao)aparelho.lista=l;return o.erroGravacao||''};
  w.FluxosBridge=bridge;w.confirm=()=>true;w.scrollTo=()=>{};
  if(o.avulsa)w.abaAvulsa=true;
 }});
 const w=d.window;w.iniciar();
 w.eval("atual.conta='5511999999999';atual.dispositivo='d';atual.gatilhos[0].texto='pp';atual.atendimento=true;render()");
 const doc=w.document;
 const alvo=doc.createElement('textarea');alvo.id='alvo_teste';doc.body.append(alvo);
 w.eval("abrirJanelaVariaveis(()=>document.querySelector('#alvo_teste'))");
 const j=doc.querySelector('.var-dialog');
 assert(j,'a janela de variaveis nao abriu');
 return {w:w,doc:doc,j:j,nome:j.querySelector('[data-var-campo=nome]'),valor:j.querySelector('[data-var-campo=valor]'),
  criar:j.querySelector('.var-criar'),aviso:j.querySelector('.var-aviso'),alvo:alvo,aparelho:aparelho,tentativas:tentativas,
  linhas:function(){return [...j.querySelectorAll('.var-row')]},
  aba:function(id){return j.querySelector('[data-var-aba='+id+']')},
  painel:function(id){return j.querySelector('[data-var-painel='+id+']')}};
}

caso('a janela tem duas abas e a de dentro e a de sempre',()=>{
 const t=montar({});
 assert.equal(t.j.querySelectorAll('.var-aba').length,2,'abas demais ou de menos');
 assert.equal(t.aba('evento').getAttribute('aria-selected'),'true','a aba do evento nao comecou aberta');
 assert.equal(t.painel('minhas').hidden,true,'o painel das criadas comecou visivel');
 assert(t.painel('evento').querySelectorAll('.var-item').length>100,'a lista de variaveis do evento encolheu');
 assert.equal(t.aba('minhas').getAttribute('role'),'tab','a aba nao e aba para o leitor de tela');
 assert.equal(t.nome.placeholder,'text_message_show','o exemplo de nome nao e o que a pessoa pediu');
});

caso('criar grava no aparelho com o nome que o motor le',()=>{
 const t=montar({});
 t.nome.value='Text Message Show';t.valor.value='Obrigado pela mensagem, {name}!';
 t.criar.click();
 assert.equal(t.tentativas.length,1,'criar nao passou pela ponte do aparelho');
 assert.deepEqual(t.aparelho.lista,[{nome:'text_message_show',valor:'Obrigado pela mensagem, {name}!'}],
  'o nome nao normalizou ou o texto se perdeu: '+JSON.stringify(t.aparelho.lista));
 assert.equal(t.linhas().length,1,'a linha da variavel nao apareceu na lista');
 assert.equal(t.linhas()[0].dataset.varNome,'text_message_show','a linha nao diz qual variavel e');
 assert.equal(t.aviso.hidden,true,'criar mostrou aviso de erro');
 assert(/guardada/i.test(t.j.querySelector('.var-ok').textContent),'a janela nao diz onde guardou');
 assert.equal(t.nome.value,'','o formulario nao limpou depois de criar');
 assert(t.linhas()[0].querySelector('[data-var-remover]'),'a linha nao tem como remover');
 assert(t.linhas()[0].querySelector('[data-var-editar]'),'a linha nao tem como editar');
});

caso('nome ruim nao grava nada',()=>{
 const t=montar({});
 t.nome.value='   ';t.valor.value='qualquer coisa';t.criar.click();
 assert.equal(t.tentativas.length,0,'nome vazio foi gravado no aparelho');
 assert.equal(t.aviso.textContent,'A variável precisa de um nome.','aviso errado para nome vazio');
 assert.equal(t.aviso.hidden,false,'o aviso ficou escondido');
 t.nome.value='2pedido';t.criar.click();
 assert.equal(t.tentativas.length,0,'nome comecando em numero foi gravado');
 assert.equal(t.aviso.textContent,'O nome precisa começar com letra e ter só letra minúscula, número ou traço embaixo.');
});

caso('nome que o aviso ja responde recusado, sem roubar nada',()=>{
 for(const roubado of ['name','sender_name','time','caption','data']){
  const t=montar({});
  t.nome.value=roubado;t.valor.value='texto';t.criar.click();
  assert.equal(t.tentativas.length,0,roubado+' foi gravado, e o aviso responderia por ele');
  assert(/já/.test(t.aviso.textContent),roubado+' recusado sem aviso: '+t.aviso.textContent);
 }
});

caso('repetido recusado e editar nao duplica',()=>{
 const t=montar({guardadas:[{nome:'menu_principal',valor:'Cardápio'}]});
 assert.equal(t.linhas().length,1,'a variavel do aparelho nao apareceu ao abrir a janela');
 t.nome.value='menu_principal';t.valor.value='outro';t.criar.click();
 assert.equal(t.aviso.textContent,'Você já criou uma variável com esse nome.','duplicado passou');
 assert.equal(t.tentativas.length,0,'mesmo assim gravou');
 t.j.querySelector('[data-var-editar=menu_principal]').click();
 assert.equal(t.nome.value,'menu_principal','editar nao levou o nome para o formulario');
 assert.equal(t.valor.value,'Cardápio','editar nao levou o texto para o formulario');
 assert.equal(t.criar.textContent,'SALVAR VARIÁVEL','o botao nao diz que esta salvando uma edicao');
 assert.equal(t.j.querySelector('.var-cancelar').hidden,false,'editar sem botao de cancelar');
 t.valor.value='Cardápio do dia';t.criar.click();
 assert.deepEqual(t.aparelho.lista,[{nome:'menu_principal',valor:'Cardápio do dia'}],'editar criou uma segunda variavel');
 assert.equal(t.linhas().length,1,'a lista engordou com a edicao');
});

caso('remover passa pela caixa de confirmacao do proprio editor',()=>{
 const t=montar({guardadas:[{nome:'menu_principal',valor:'Cardápio'},{nome:'rodape',valor:'Obrigado'}]});
 t.j.querySelector('[data-var-remover=menu_principal]').click();
 const caixa=t.doc.querySelector('.remove-overlay');
 assert(caixa,'remover nao abriu a caixa de confirmacao');
 assert(/Remover esta variável\?/.test(caixa.textContent),'a caixa nao diz o que vai remover');
 assert(/menu_principal/.test(caixa.textContent),'a caixa nao mostra o nome da variavel');
 const voltar=t.doc.querySelector('.remove-overlay button:not(.danger)');
 assert(voltar,'a caixa nao tem o botao de voltar atras');
 voltar.click();
 assert.equal(t.aparelho.lista.length,2,'voltar atras removeu mesmo assim');
 assert(!t.doc.querySelector('.remove-overlay'),'a caixa de confirmacao nao fechou');
 assert(t.j,'a janela de variaveis sumiu junto com a confirmacao');
 t.j.querySelector('[data-var-remover=rodape]').click();
 t.doc.querySelector('.remove-overlay button.danger').click();
 assert.deepEqual(t.aparelho.lista,[{nome:'menu_principal',valor:'Cardápio'}],'confirmar nao removeu o certo');
 assert.equal(t.linhas().length,1,'a linha continuou na tela');
});

caso('um toque no cartao inserir e fechar, como no nome do evento',()=>{
 const t=montar({guardadas:[{nome:'text_message_show',valor:'oi'}]});
 const contador=t.j.querySelector('.var-contagem');
 assert(contador,'a janela nao tem contador de variaveis inseridas');
 t.aba('minhas').click();
 assert.equal(t.aba('minhas').getAttribute('aria-selected'),'true','a aba nao acompanhou o toque');
 assert.equal(t.painel('evento').hidden,true,'trocar de aba deixou o painel do evento na tela');
 t.linhas()[0].querySelector('.var-item').click();
 assert.equal(t.alvo.value,'{text_message_show}','o toque nao inseriu a chave no campo');
 assert(!t.doc.querySelector('.var-dialog'),'a janela continuou aberta depois de inserir');
 assert(/1 variáveis inseridas/.test(contador.textContent||''),
  'o contador nao vale para a variavel propria: '+contador.textContent);
});

caso('o aparelho recusando: a lista na tela nao muda',()=>{
 const t=montar({erroGravacao:'O limite de 50 variáveis próprias foi atingido.'});
 t.nome.value='nova';t.valor.value='x';t.criar.click();
 assert.equal(t.aviso.textContent,'O limite de 50 variáveis próprias foi atingido.','a recusa do aparelho nao apareceu');
 assert.equal(t.aviso.hidden,false,'a recusa do aparelho ficou escondida');
 assert.equal(t.linhas().length,0,'a tela mostrou uma variavel que o aparelho recusou');
});

caso('sem ponte nada e prometido',()=>{
 const t=montar({semGravacao:true,semLeitura:true});
 t.nome.value='nova';t.valor.value='x';t.criar.click();
 assert.equal(t.aviso.textContent,'Não foi possível guardar as variáveis.','sem aparelho a janela fingiu que guardou');
 assert.equal(t.linhas().length,0,'sem aparelho a lista mudou');
});

caso('o teto de 50 e o mesmo dos dois lados',()=>{
 const cheias=[];for(let i=0;i<50;i++)cheias.push({nome:'variavel_'+i,valor:'v'});
 const t=montar({guardadas:cheias});
 assert.equal(t.linhas().length,50,'a lista de 50 nao apareceu inteira');
 t.nome.value='mais_uma';t.valor.value='x';t.criar.click();
 assert.equal(t.tentativas.length,0,'a 51a foi enviada para gravar');
 assert.equal(t.aviso.textContent,'O limite de 50 variáveis próprias foi atingido.');
 const u=montar({guardadas:cheias.slice(0,49)});
 u.nome.value='mais_uma';u.valor.value='x';u.criar.click();
 assert.equal(u.aparelho.lista.length,50,'a 50a nao coube');
});

caso('a busca vale para as duas abas',()=>{
 const t=montar({guardadas:[{nome:'texto_de_boas_vindas',valor:'Bem-vindo'},{nome:'rodape',valor:'Obrigado'}]});
 const busca=t.j.querySelector('.var-busca');
 busca.value='rodape';busca.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 assert.deepEqual(t.linhas().filter(r=>!r.hidden).map(r=>r.dataset.varNome),['rodape'],
  'a busca nao filtrou as criadas: '+JSON.stringify(t.linhas().map(r=>[r.dataset.varNome,r.hidden])));
 busca.value='nada_com_esse_nome';busca.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 const vazio=t.painel('minhas').querySelector('.var-vazio:not([hidden])');
 assert(vazio,'a busca sem nada nas criadas nao avisou');
 assert.equal(vazio.textContent,'Nenhuma variável com esse nome.','aviso errado na lista propria');
 busca.value='';busca.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 assert.equal(t.linhas().filter(r=>!r.hidden).length,2,'limpar a busca nao devolveu as duas');
});

caso('texto vazio nao e motivo para recusar, e a linha marca o vazio',()=>{
 const t=montar({});
 t.nome.value='sem_texto_ainda';t.valor.value='';t.criar.click();
 assert.equal(t.tentativas.length,1,'texto vazio foi recusado');
 assert.equal(t.linhas()[0].querySelector('.var-uso').textContent,'sem texto ainda','a linha nao marca o vazio');
});

caso('na aba ENVIOS so existe a variavel propria',()=>{
 const t=montar({avulsa:true,guardadas:[{nome:'text_message_show',valor:'oi'}]});
 assert.equal(t.j.querySelectorAll('.var-aba').length,1,'a aba ENVIOS ofereceu variavel do evento');
 assert.equal(t.aba('evento'),null,'existiu aba do evento na aba ENVIOS');
 assert.equal(t.aba('minhas').getAttribute('aria-selected'),'true','a aba ENVIOS nao abriu na lista propria');
 assert.equal(t.painel('evento').hidden,true,'o painel do evento ficou na tela na aba ENVIOS');
 assert(/O texto é o que você escreveu nela/.test(t.j.querySelector('.var-rodape').textContent),
  'o rodape da aba ENVIOS ainda promete o valor de quem acionou');
 assert.equal(t.j.getAttribute('aria-label'),'Minhas variáveis','a janela da aba ENVIOS se chama aviso');
 t.linhas()[0].querySelector('.var-item').click();
 assert.equal(t.alvo.value,'{text_message_show}','na aba ENVIOS o toque nao inseriu');
});

caso('o motor de troca nao conhece data de calendario',()=>{
 const t=montar({});
 ['dia_semana','carimbo','recebido_em','data_e_hora'].forEach((n)=>{
  t.nome.value=n;t.valor.value='x';t.criar.click();
  assert(t.aviso.textContent.length>10,n+' passou sem aviso');
  assert.equal(t.tentativas.length,0,n+' foi gravado');
 });
});

caso('na aba ENVIOS de verdade a tarefa ganha o botao',()=>{
 const guardadas=[{nome:'text_message_show',valor:'Obrigado, {name}!'}];
 const d=new JSDOM(fs.readFileSync(AVULSO,'utf8'),{runScripts:'dangerously',beforeParse(w){
  w.AvulsoBridge={carregarContas(){},variaveisProprias:()=>JSON.stringify({variaveis:guardadas}),
   gravarVariaveisProprias:()=>''};
  w.confirm=()=>true;w.scrollTo=()=>{}}});
 const w=d.window;w.iniciar();w.eval('render()');
 const doc=w.document;
 assert.equal(w.abaAvulsa,true,'a tela derivada nao se marcou como aba ENVIOS');
 const mais=[...doc.querySelectorAll('button')].find(b=>b.textContent.includes('+ ADICIONAR TAREFA DE ENVIO'));
 assert(mais,'sumiu o + de tarefa de envio');
 mais.click();
 const escolha=[...doc.querySelectorAll('.task-picker-overlay button')].find(b=>/^Texto/.test(b.textContent.trim()));
 assert(escolha,'o seletor de tarefa nao oferece Texto');
 escolha.click();
 const abrir=doc.querySelector('.var-botao');
 assert(abrir,'a aba ENVIOS continuou escondendo o botao VARIÁVEIS {}');
 assert(!doc.querySelector('.var-dialog'),'a janela abriu sozinha');
 abrir.click();
 const j=doc.querySelector('.var-dialog');
 assert(j,'tocar em VARIÁVEIS {} na aba ENVIOS nao abriu nada');
 assert.equal(j.querySelectorAll('.var-aba').length,1,'a janela da aba ENVIOS ofereceu a aba do evento');
 assert.equal(j.querySelectorAll('.var-row').length,1,'a variavel do aparelho nao apareceu na aba ENVIOS');
 j.querySelector('.var-row .var-item').click();
 assert([...doc.querySelectorAll('textarea')].some(x=>x.value.includes('{text_message_show}')),
  'o toque na aba ENVIOS nao inseriu no campo da tarefa');
 assert(!doc.querySelector('.var-dialog'),'a janela da aba ENVIOS nao fechou ao inserir');
});

caso('o cartao criado e compacto: nome, texto cortado e nada de botao a vista',()=>{
 const t=montar({guardadas:[{nome:'andre',valor:'Ola muito longo para caber na linha do cartao'}]});
 t.aba('minhas').click();
 const row=t.linhas()[0];
 assert.deepEqual([...row.children].map(x=>x.className),['var-topo','var-acoes'],
  'o cartao deixou de ser topo + acoes: '+[...row.children].map(x=>x.className));
 assert.equal(row.querySelector('.var-item strong').textContent,'andre','sumiu o nome do cartao');
 assert.equal(row.querySelector('.var-uso').textContent,'Ola muito longo para caber na linha do cartao',
  'sumiu o texto do cartao');
 // o nome tem reticencias, mas o toque longo no cartao continua dizendo a chave inteira
 assert.equal(row.querySelector('.var-item').title,'{andre}','o cartao nao mostra a chave no toque longo');
 assert.equal(row.querySelector('.var-uso').title,'Ola muito longo para caber na linha do cartao',
  'o texto cortado nao tem o texto inteiro atras');
 assert(t.w.getComputedStyle(row.querySelector('.var-item strong')).textOverflow==='ellipsis',
  'o nome nao e cortado em reticencias');
 assert(t.w.getComputedStyle(row.querySelector('.var-acoes')).display==='none'||
  t.w.getComputedStyle(row.querySelector('.var-acoes')).display==='',
  'EDITAR e REMOVER continuam na cara de todo cartao');
 assert.equal(row.querySelector('[data-var-gerir]').getAttribute('aria-expanded'),'false',
  'o botao de gerenciar ja nasce dizendo que esta aberto');
});

caso('a lista vai em duas colunas, nao em pilha',()=>{
 const cheias=[];for(let i=0;i<12;i++)cheias.push({nome:'variavel_'+i,valor:'texto '+i});
 const t=montar({guardadas:cheias});
 t.aba('minhas').click();
 const grade=t.j.querySelector('.var-minhas');
 assert(grade,'sumiu a grade das criadas');
 const estilo=t.w.getComputedStyle(grade);
 assert.equal(estilo.display,'grid','a lista das criadas nao e grade: '+estilo.display);
 assert(/repeat\(auto-fill,minmax\(26rem, *1fr\)\)/.test(estilo.gridTemplateColumns.replace(/\s+/g,' ')||
        t.j.ownerDocument.querySelector('style').textContent.replace(/\s+/g,'')),
  'a grade das criadas nao e de duas colunas por largura');
 assert.equal(t.linhas().length,12,'a lista de 12 nao aparece inteira');
});

caso('os tres pontos abrem o cartao sem inserir e sem fechar a janela',()=>{
 const t=montar({guardadas:[{nome:'andre',valor:'Ola'},{nome:'beatriz',valor:'Oi'}]});
 t.aba('minhas').click();
 const r1=t.j.querySelector('[data-var-gerir=andre]');
 const r2=t.j.querySelector('[data-var-gerir=beatriz]');
 const linha1=r1.closest('.var-row'),linha2=r2.closest('.var-row');
 r1.click();
 assert.equal(linha1.dataset.varAberta,'1','os tres pontos nao abriram o cartao');
 assert.equal(r1.getAttribute('aria-expanded'),'true','o botao nao declara que abriu');
 assert.equal(t.w.getComputedStyle(linha1.querySelector('.var-acoes')).display,'flex','aberto sem mostrar os botoes');
 assert.equal(t.alvo.value,'','abrir o cartao inseriu a variavel no campo');
 assert(t.doc.querySelector('.var-dialog'),'abrir o cartao fechou a janela');
 r2.click();
 assert(!linha2.parentNode||linha2.dataset.varAberta==='1','o segundo cartao nao abriu');
 assert(!('varAberta'in linha1.dataset),'os dois cartoes ficaram abertos ao mesmo tempo');
 assert.equal(r1.getAttribute('aria-expanded'),'false','o primeiro botao continuou dizendo aberto');
 r2.click();
 assert(!('varAberta'in linha2.dataset),'tocar de novo nao fechou o cartao');
});

caso('a busca diz quantas variaveis ela deixou na tela',()=>{
 const t=montar({guardadas:[{nome:'andre',valor:'Ola'},{nome:'beatriz',valor:'Oi'}]});
 t.aba('minhas').click();
 const total=t.j.querySelector('.var-total');
 assert(total,'a lista nao diz quantas variaveis estao sendo mostradas');
 assert.equal(total.hidden,false,'a linha do total nasce escondida: ninguem ve quantas variaveis ficaram');
 assert(/2/.test(total.textContent)&&/2 de 2|2\D+2/.test(total.textContent.replace(/\s+/g,' ')),
  'o total comecou errado: '+total.textContent);
 const busca=t.j.querySelector('.var-busca');
 busca.value='andr';busca.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 assert(/1/.test(total.textContent)&&/1 de 2/.test(total.textContent.replace(/\s+/g,' ')),
  'a busca nao mudou o total: '+total.textContent);
 assert.equal(total.hidden,false,'a busca escondeu a linha do total');
});

caso('a ficha e uma linha e a nota do valor so aparece com chave',()=>{
 const t=montar({});
 t.aba('minhas').click();
 const form=t.j.querySelector('.var-nova');
 assert(form,'sumiu a ficha de criar');
 const filhos=[...form.children];
 assert.equal(filhos.filter(x=>x.tagName==='LABEL').length,2,'a ficha perdeu um rotulo');
 assert(form.querySelectorAll('input,textarea').length===2,'a ficha nao tem os dois campos lado a lado');
 const recados=filhos.filter(x=>x.className&&x.className.indexOf('var-recado')>=0);
 assert.equal(recados.length,2,'a ficha perdeu uma nota');
 assert.equal(recados[1].hidden,true,'a nota das variaveis dentro do texto aparece sem ninguem pedir');
 t.valor.value='Opa {name}';
 t.valor.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 assert.equal(recados[1].hidden,false,'escrever {name} no texto nao chamou a nota');
 t.valor.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 t.valor.value='Opa';t.valor.dispatchEvent(new t.w.Event('input',{bubbles:true}));
 assert.equal(recados[1].hidden,true,'apagar a chave nao escondeu a nota de novo');
});

caso('o pe da janela acompanha a aba, e o contador sobrevive',()=>{
 const t=montar({guardadas:[{nome:'andre',valor:'Ola'}]});
 const pe=()=>t.j.querySelector('.var-rodape').textContent;
 assert(/O valor chega de quem acionou/.test(pe()),'o pe da aba do evento mudou de frase');
 assert(!/O texto é o que você escreveu nela/.test(pe()),'a aba do evento ganhou o pe das criadas');
 t.aba('minhas').click();
 assert(/O texto é o que você escreveu nela/.test(pe()),
  'a aba MINHAS VARIÁVEIS continua dizendo que o valor chega do aviso: '+pe());
 t.aba('evento').click();
 assert(/O valor chega de quem acionou/.test(pe()),'voltar para a aba do evento nao devolveu a frase');
 const contador=t.j.querySelector('.var-contagem');
 assert(contador,'trocar de aba derrubou o contador de variaveis inseridas');
 t.aba('minhas').click();
 t.linhas()[0].querySelector('.var-item').click();
 assert(/1 variáveis inseridas/.test((contador.textContent||'')+' '+t.j.textContent),
  'o contador nao registrou a insercao depois de trocar de aba');
});

console.log('\nVARIÁVEIS PRÓPRIAS NA JANELA — '+casos+' casos, '+falhas.length+' falha(s)');
if(falhas.length){falhas.forEach(f=>console.log('  - '+f));process.exit(1)}
