// DOM behavior test, uses jsdom installed separately. No network or real feedback is sent.
const assert=require('node:assert/strict');
const fs=require('node:fs');const {JSDOM}=require('jsdom');const {TextDecoder}=require('node:util');
const path=require('node:path');
let html=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/avaliacoes.html'),'utf8');
html=html.replace('__DADOS_INICIAIS__',Buffer.from(JSON.stringify({phone:'5581999999999',name:'Teste'})).toString('base64'));
let calls=[];let dom=new JSDOM(html,{runScripts:'dangerously',url:'https://avaliacoes.wca.invalid/',beforeParse(w){w.TextDecoder=TextDecoder;w.HTMLElement.prototype.scrollIntoView=function(){};w.ReviewBridge={action:(a,p)=>calls.push([a,JSON.parse(p)]),close:()=>{}}}});
let w=dom.window,d=w.document;const $=id=>d.getElementById(id);const click=(label)=>{let b=[...d.querySelectorAll('button')].find(x=>x.textContent===label&&!x.closest('.hide'));assert.ok(b,'button '+label);b.click()};
(async()=>{ const esperar=()=>new Promise(resolve=>setTimeout(resolve,360));
assert.equal(calls[0][0],'list');
const items=[{id:'r1',mine:true,user:'Ana',note:5,text:'bom',likes:1,liked:false,replies:[{id:'d1',role:'developer',user:'Dev',text:'Olá, como posso ajudar?',mine:false,date:'2026-01-01',parentReplyId:''},{id:'u1',role:'user',user:'Ana',text:'Obrigado',mine:true,date:'2026-01-02',parentReplyId:'d1'}]}];
w.response(JSON.stringify({ok:true,kind:'list',items}));assert.match($('summary').textContent,/1 avaliação/);assert.equal($('reload'),null);
click('VER TODAS (2)');assert.ok(d.body.textContent.includes('Obrigado'));click('RESPONDER');assert.ok(!$('replyView').classList.contains('hide'));$('replyText').value='Minha resposta';$('replySubmit').click();$('yes').click();await esperar();assert.deepEqual(calls.at(-1),['comment',{id:'r1',replyId:'',parentReplyId:'d1',reply:'Minha resposta'}]);
w.response(JSON.stringify({ok:true,kind:'comment'}));assert.equal(calls.at(-1)[0],'list');w.response(JSON.stringify({ok:true,kind:'list',items}));
let own=[...d.querySelectorAll('.reply.mine button')];assert.ok(own.find(x=>x.textContent==='EDITAR'));own.find(x=>x.textContent==='EDITAR').click();assert.equal($('replyText').value,'Obrigado');$('replyText').value='Obrigado mesmo';$('replySubmit').click();$('yes').click();await esperar();assert.equal(calls.at(-1)[0],'edit_reply');assert.equal(calls.at(-1)[1].replyId,'u1');
w.response(JSON.stringify({ok:true,kind:'edit_reply'}));w.response(JSON.stringify({ok:true,kind:'list',items}));
[...d.querySelectorAll('.reply.mine button')].find(x=>x.textContent==='EXCLUIR').click();$('yes').click();await esperar();assert.deepEqual(calls.at(-1),['delete_reply',{id:'r1',replyId:'u1'}]);w.response(JSON.stringify({ok:true,kind:'delete_reply'}));w.response(JSON.stringify({ok:true,kind:'list',items}));
function touch(type,y){let e=new w.Event(type,{bubbles:true});Object.defineProperty(e,'touches',{value:type==='touchend'?[]:[{clientX:30,clientY:y}]});$('summary').dispatchEvent(e)}
let n=calls.length;touch('touchstart',20);touch('touchmove',320);touch('touchend',320);assert.equal(calls.length,n+1);assert.equal(calls.at(-1)[0],'list');
w.response(JSON.stringify({ok:false,message:'Sem conexão'}));assert.match($('summary').textContent,/Sem conexão/);n=calls.length;touch('touchstart',20);touch('touchmove',320);touch('touchend',320);assert.equal(calls.length,n+1);
w.response(JSON.stringify({ok:true,kind:'list',items:[{id:'x',mine:false,user:'<img src=x>',text:'<script>alert(1)</script>',note:1,replies:[]}]}));assert.equal(d.querySelectorAll('img').length,0);assert.ok(d.body.textContent.includes('<script>alert(1)</script>'));
console.log('Review DOM behavior: passed (mock bridge; no network).');dom.window.close();})().catch(e=>{console.error(e);process.exitCode=1});
