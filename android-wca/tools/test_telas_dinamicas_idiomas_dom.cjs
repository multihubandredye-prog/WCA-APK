const assert=require('node:assert/strict'),fs=require('fs'),{JSDOM}=require('jsdom');const root='android-wca/app/src/main/assets/';
for(const lang of ['pt','en','it','fr','ru']){
 const dic=JSON.parse(fs.readFileSync(root+'idiomas/'+lang+'.json','utf8')),tr=s=>dic[s]??s;
 let html=fs.readFileSync(root+'renovacao-premium.html','utf8').replace('__INITIAL__',Buffer.from(JSON.stringify({name:'Mensagem',renew:true})).toString('base64'));
 let dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=TextDecoder;w.wcaTexto=tr;w.PremiumForm={consultar(){},fechar(){},enviar(){},cancelarPedido(){},acelerar(){}}}}),w=dom.window,d=w.document;
 w.consulta({name:'Sim',message:'',pending:true,plan:'3 meses',error:false});d.getElementById('editPending').click();assert.equal(d.getElementById('name').value,'Sim');d.getElementById('continue').click();assert.equal(d.getElementById('confirmPlan').textContent,dic['3 meses']);assert.equal(d.getElementById('confirmName').textContent,'Sim');w.consulta({message:'falhou',error:true});assert(d.getElementById('status').classList.contains('error'));dom.window.close();
 html=fs.readFileSync(root+'avaliacoes.html','utf8').replace('__DADOS_INICIAIS__',Buffer.from(JSON.stringify({name:'Mensagem',phone:'5511999999999'})).toString('base64'));
 dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=TextDecoder;w.wcaTexto=tr;w.ReviewBridge={action(){},close(){}}}});w=dom.window;d=w.document;w.response(JSON.stringify({ok:true,kind:'list',items:[{id:'1',user:'Mensagem',text:'Sim',note:3,replies:[]}]}));assert.equal(d.querySelector('.review-text').textContent,'Sim');assert(d.querySelector('#reviews').textContent.includes('Mensagem'));assert(d.querySelector('#summary').textContent.includes(dic['avaliação(ões) · média']));dom.window.close();
 console.log(lang+' telas dinâmicas, conteúdo e plano preservados OK');
}
