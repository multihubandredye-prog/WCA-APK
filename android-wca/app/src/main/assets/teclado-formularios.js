/* Mantém campos editáveis visíveis quando a janela encolhe para o teclado. */
(function(){
  'use strict';
  let alturaBase=0, tecladoDetectado=false, timers=[];
  const editavel=e=>e && (e.tagName==='TEXTAREA'||e.tagName==='INPUT'&&!['checkbox','radio','button','submit','file','hidden','date','time'].includes(e.type))&&!e.readOnly&&!e.disabled;
  function altura(){return Math.min(window.innerHeight||Infinity,window.visualViewport?window.visualViewport.height:Infinity)}
  function mostrarCampo(){const e=document.activeElement;if(!editavel(e))return;if(e.scrollIntoView)e.scrollIntoView({block:'center',inline:'nearest',behavior:'auto'})}
  function atualizar(){
    if(!document.body)return;
    const h=altura(), ativo=editavel(document.activeElement);
    if(!ativo){document.body.classList.remove('wca-digitando');tecladoDetectado=false;if(Number.isFinite(h))alturaBase=h;return}
    if(!alturaBase&&Number.isFinite(h))alturaBase=h;
    const teclado=alturaBase-h>Math.max(80,alturaBase*.15);
    if(teclado){tecladoDetectado=true;document.body.classList.add('wca-digitando');mostrarCampo()}
    else if(tecladoDetectado){tecladoDetectado=false;document.body.classList.remove('wca-digitando')}
  }
  document.addEventListener('DOMContentLoaded',()=>{alturaBase=altura()});
  document.addEventListener('focusin',ev=>{if(!editavel(ev.target))return;document.body.classList.add('wca-digitando');timers.forEach(clearTimeout);timers=[setTimeout(mostrarCampo,80),setTimeout(mostrarCampo,350),setTimeout(atualizar,600)]});
  document.addEventListener('focusout',()=>setTimeout(atualizar,50));
  window.addEventListener('resize',atualizar);
  if(window.visualViewport)window.visualViewport.addEventListener('resize',atualizar);
})();
