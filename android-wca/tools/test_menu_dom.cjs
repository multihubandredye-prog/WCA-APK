const fs = require('fs'), vm = require('vm'), assert = require('assert');
const html = fs.readFileSync('android-wca/app/src/main/assets/menu-wca.html','utf8');
const source=html.match(/<script>([\s\S]*?)<\/script>/)[1];
for(const paused of [false,true]) {
 const elements={toggleTitle:{textContent:''},toggleDesc:{textContent:''}};let removed=false,click;
 const document={getElementById:id=>elements[id],querySelector:()=>({classList:{remove:s=>{assert.equal(s,'danger');removed=true}}}),addEventListener:(event,cb)=>{if(event==='click')click=cb}};
 const sent=[];vm.runInNewContext(source.replace('__PAUSED__',String(paused)),{document,window:{},MenuBridge:{action:id=>sent.push(id)}});
 if(paused) {assert.equal(elements.toggleTitle.textContent,'Habilitar WCA');assert.equal(elements.toggleDesc.textContent,'Habilitar serviço novamente');assert(removed)}
 for(const id of ['help','support','settings','voicemail','verify','review','reinstall','toggle','restart','premium','close'])click({target:{closest:s=>s==='[data-action]'?{dataset:{action:id}}:null}});
 click({target:{closest:()=>null}});assert.deepEqual(sent,['help','support','settings','voicemail','verify','review','reinstall','toggle','restart','premium','close','close']);
}
console.log('Menu: ações, fechamento externo e estado pausado OK');
