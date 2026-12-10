const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');let requests=[];
const dom=new JSDOM(fs.readFileSync('android-wca/app/src/main/assets/tarefas-editor.html','utf8'),{runScripts:'dangerously',beforeParse(w){w.confirm=()=>true;w.scrollTo=()=>{};w.FluxosBridge={carregar(){},salvar(){},execucaoDisponivel(){return true},buscarCatalogo(device,tipo,id){requests.push({device,tipo,id})}}}}),w=dom.window;
const button=t=>[...w.document.querySelectorAll('button')].find(b=>b.textContent===t);
// o botao da tarefa se chama ENVIAR PARA OUTROS DESTINATÁRIOS quando o perfil ja traz
// a lista de conversas (modoOrigem SELECIONADAS) e ESCOLHER DESTINATÁRIOS caso contrario
const botaoDestinatarios=()=>[...w.document.querySelectorAll('button')].find(b=>/DESTINATÁRIOS$/.test(b.textContent));
w.carregarContas(JSON.stringify([{nome:'Conta A',conta:'5511999999999',dispositivo:'dev-a'}]));w.iniciar();w.voltarEditor();w.eval("atual.conta='5511999999999';atual.dispositivo='dev-a';atual.origem='AMBOS';atual.modoOrigem='SELECIONADAS';atual.gatilhos[0].texto='oi';render()");
assert.throws(()=>w.eval('validar(atual)'),/Selecione pelo menos/);button('ESCOLHER CONTATOS E GRUPOS').click();assert.equal(requests.length,2);assert(requests.every(x=>x.device==='dev-a'));
const id=requests[0].id;w.catalogoRecebidos=undefined;w.catalogoRecebido(id,'contatos',JSON.stringify([{jid:'5581999999999@s.whatsapp.net',nome:'Alice'}]),'');w.catalogoRecebido(id,'grupos',JSON.stringify([{jid:'1234567890@g.us',nome:'Grupo da família'}]),'');
assert(w.document.body.textContent.includes('Alice'));w.document.querySelector('#lista-catalogo input').click();button('Grupos').click();assert(w.document.body.textContent.includes('Grupo da família'));w.document.querySelector('#lista-catalogo input').click();button('CONCLUIR').click();assert.equal(w.eval('atual.origensPermitidas.length'),2);w.eval('validar(atual)');
button('ESCOLHER CONTATOS E GRUPOS').click();assert.equal(requests.length,2);assert.equal(w.voltarEditor(),true);assert.equal(w.eval('atual.origensPermitidas.length'),2);
w.eval("atual.etapas[0].acoes.push({tipo:'TEXTO',conteudo:'Oi',opcoes:[],tarefaTexto:{categoria:'GRUPOS',destino:'GRUPOS',destinatarios:[],encaminhada:false,duracao:0,digitando:0}});render()");botaoDestinatarios().click();
assert(w.document.body.textContent.includes('Grupo da família'),'o seletor da tarefa precisa trazer os grupos');
// contatos e grupos estao na MESMA lista hoje: o grupo e' escolhido pela linha dele
const linhaGrupo=[...w.document.querySelectorAll('#lista-catalogo .picker-row')].find(x=>/Grupo da família/.test(x.textContent));
assert(linhaGrupo,'nenhuma linha de grupo no seletor da tarefa');
linhaGrupo.querySelector('input').click();
[...w.document.querySelectorAll('button')].filter(x=>x.textContent==='CONCLUIR').at(-1).click();
assert.equal(w.eval('atual.etapas[0].acoes[0].tarefaTexto.destinatarios.join("|")'),'1234567890@g.us','a tarefa ficou com outro destinatario');
w.eval("atual.modoOrigem='SELECIONADAS';atual.origensPermitidas=['5581888888888@s.whatsapp.net'];render()");button('ESCOLHER CONTATOS E GRUPOS').click();button('ATUALIZAR LISTA').click();let req=requests.at(-1);w.catalogoRecebido(req.id,req.tipo,'[]','erro');assert(w.document.body.textContent.includes('Não foi possível carregar'));button('CONCLUIR').click();assert.equal(w.eval('atual.origensPermitidas[0]'),'5581888888888@s.whatsapp.net');
dom.window.close();console.log('Seleção: conta, busca de contatos/grupos, preservação em erro e destinatários OK');
