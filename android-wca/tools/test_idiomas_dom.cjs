const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');
const root='android-wca/app/src/main/',kotlin=fs.readFileSync(root+'java/com/wca/independente/IdiomaWca.kt','utf8');
const script=kotlin.match(/val js = """([\s\S]*?)"""/)[1];
for(const lang of ['pt','en','it','fr','ru']){
 const dic=JSON.parse(fs.readFileSync(root+'assets/idiomas/'+lang+'.json','utf8'));
 const inject=lang==='pt'?'':script.replace('$dados',JSON.stringify(dic)).replace('${JSONObject.quote(idioma(c))}',JSON.stringify(lang));
 const prep=file=>fs.readFileSync(root+'assets/'+file,'utf8').replace('</head>',inject+'</head>');
 const menu=new JSDOM(prep('menu-wca.html').replace('__PAUSED__','false'),{runScripts:'dangerously'});
 menu.window.document.dispatchEvent(new menu.window.Event('DOMContentLoaded'));
 menu.window.atualizarPausa(false);assert.equal(menu.window.document.querySelector('#toggleTitle').textContent,dic['Desabilitar WCA']);
 menu.window.atualizarPausa(true);assert.equal(menu.window.document.querySelector('#toggleTitle').textContent,dic['Habilitar WCA']);
 const dom=new JSDOM(prep('receiver-eventos.html'),{runScripts:'dangerously'}),w=dom.window;
 const row={recebido_no_apk:1,variaveis:{event:'message',type_message:'text_message',sender_name:'Mensagem',message_text:'Sim'},dados:{body:{Payload:{Body:'Sim',IsFromMe:true}}}};
 w.mostrar(JSON.stringify({eventos:[row],total:([row]).length}));let d=w.document;
 assert.equal(d.querySelector('.name').textContent,'Mensagem');assert.equal(d.querySelector('.summary').textContent,'Sim');
 assert.equal(d.querySelector('.event').textContent,dic.Mensagem);
 const fields=[...d.querySelectorAll('.field')].map(e=>[e.querySelector('.key').textContent,e.querySelector('.value').textContent]);
 assert(fields.some(([k,v])=>k===dic['Mensagem']&&v==='Sim'));
 assert(fields.some(([k,v])=>k===dic['Enviada por mim']&&v===dic['Sim']));
 menu.window.close();w.close();console.log(lang+' menu e receiver OK');
}
