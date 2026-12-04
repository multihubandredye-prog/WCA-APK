// A entrada de caixa postal não altera nem ativa configuração nesta etapa.
const assert=require('node:assert/strict');const fs=require('fs');const {JSDOM}=require('jsdom');const {TextDecoder}=require('util');
const path='android-wca/app/src/main/assets/configuracoes-api.html';
const html=fs.readFileSync(path,'utf8').replace('__DADOS_INICIAIS__',Buffer.from(JSON.stringify({fields:[]})).toString('base64'));
const calls=[];const dom=new JSDOM(html,{runScripts:'dangerously',beforeParse(w){w.TextDecoder=TextDecoder;w.ConfigBridge={caixaPostal(){calls.push('abrir')},salvar(){calls.push('salvar')},fechar(){calls.push('fechar')}}}});
const button=dom.window.document.querySelector('.ac-entry .ac-open');assert.ok(button);assert.match(button.textContent,/GERENCIAR CAIXA POSTAL/);button.click();assert.deepEqual(calls,['abrir']);console.log('Entrada da caixa postal: ação isolada, sem salvar nem ativar OK');
