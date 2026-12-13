const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const root='android-wca/app/src/main/',kt=fs.readFileSync(root+'java/com/wca/independente/ConfiguracoesApi.kt','utf8');
// As declaracoes Campo(...) podem quebrar linha (o texto longo de WCA_REDIRECIONAMENTO_MODO quebra em
// tres). Ler linha a linha deixava help e options undefined, o teste procurava dict[undefined] e
// morria com "pt falta undefined" -- erro fantasma, sem campo nenhum faltando. Junta as linhas da
// chamada ate' o parentese fechar.
let fields=[];{let buffer=null;for(const line of kt.split('\n')){
 if(buffer===null){if(!/^\s*Campo\(/.test(line))continue;buffer=line;}else buffer+=' '+line;
 const abre=(buffer.match(/\(/g)||[]).length,fecha=(buffer.match(/\)/g)||[]).length;
 if(fecha>=abre){const x=[...buffer.matchAll(/"([^"]*)"/g)].map(m=>m[1]);fields.push({key:x[0],title:x[1],group:x[2],type:x[3],help:x[4]||'',options:x[5]||'',value:x[0]==='WHATSAPP_WEBHOOK_EVENTS'?'message.ack,newsletter.left':x[3]==='booleano'?'false':x[3]==='opcoes'?(x[5]||'').split('|')[0].split(':')[0]:'30'});buffer=null;}}}
assert(fields.length===26,'a leitura de ConfiguracoesApi.kt achou '+fields.length+' campos (esperava 26) -- se entrou campo novo, ajuste a espera de proposito');
assert(fields.length>20);let html=fs.readFileSync(root+'assets/configuracoes-api.html','utf8').replace('__DADOS_INICIAIS__',Buffer.from(JSON.stringify({fields})).toString('base64'));
for(const lang of ['pt','en','it','fr','ru']){
 const dict=JSON.parse(fs.readFileSync(root+'assets/idiomas/'+lang+'.json','utf8'));for(const f of fields){for(const k of [f.title,f.group,f.help])if(k!=='Webhook')assert(dict[k],lang+' falta '+k);for(const p of f.options.split('|')){const n=p.indexOf(':');if(n<0)continue;const label=p.slice(n+1);if(!/^(ONLINE|OFFLINE|\d+[mh])$/.test(label))assert(dict[label],lang+' falta '+label)}}
 const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=TextDecoder;w.wcaTexto=s=>dict[s]??s;w.ConfigBridge={salvar(){},fechar(){},caixaPostal(){}}}});const w=dom.window,d=w.document;assert(d.querySelector('#fields').textContent.includes(dict['Tempo para excluir mídias (segundos)']));assert(d.querySelector('#fields').textContent.includes(dict['Confirmações de entrega e leitura']));assert(d.querySelector('#fields').textContent.includes(dict['MARCAR TODAS']));
 const row=[...d.querySelectorAll('section.row')].find(x=>x.querySelector('.label span')?.textContent===dict['Tempo para excluir mídias (segundos)']);assert(row);assert.equal(row.querySelector('input').value,'30');row.querySelector('.help').click();assert.equal(d.querySelector('#helpBubble span').textContent,dict['Tempo em segundos para exclusão das cópias baixadas.']);
 const option=[...d.querySelectorAll('.event-toggle')].find(x=>x.textContent.includes(dict['Saída de canais']));assert(option);assert.equal(option.getAttribute('aria-checked'),'true');
 d.querySelector('footer button').click();assert.equal(d.querySelector('#ctitle').textContent,dict['SALVAR CONFIGURAÇÕES?']);dom.window.close();console.log(lang+' configurações, eventos, ajuda, confirmação e valores OK');
}
