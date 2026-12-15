# -*- coding: utf-8 -*-
"""1.1.116 -- tela: cartao de PROPRIEDADES do perfil e marcacao por toque longo na lista."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
bruto = ARQ.read_text(encoding='utf-8')


def um(antigo, novo, nome):
    global bruto
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    bruto = bruto.replace(antigo, novo, 1)
    print('  ok:', nome)


# ------------------------------------------------------------------ estado
um(", catalogo=null, janelaExpandida=false;",
   ", catalogo=null, janelaExpandida=false, selecionados=null, engolido=null;",
   'globals da marcacao')

# ------------------------------------------------------------------ CSS
um(".profile-row{padding:.45rem 0;gap:.6rem}",
   # rem apenas: a guarda de telas nao deixa px na folha do editor.
   ".perfil-marcado{display:inline-block;margin-left:.5rem;padding:.05rem .6rem;border:.1rem solid #2f5b68;border-radius:2rem;font-size:1.24rem;color:#9fb6ba}"
   ".select-bar{display:flex;align-items:center;gap:.6rem;flex-wrap:wrap;padding:.7rem .8rem;margin-bottom:.6rem;border:.12rem solid #3d7a8c;border-radius:1.2rem;background:#0d2b33}"
   ".select-bar strong{color:#c4ed59;font-size:1.5rem}"
   ".select-actions{display:flex;gap:.5rem;flex-wrap:wrap;margin-left:auto}"
   ".profile-row.marcado{background:#10333d;border-radius:1rem}"
   ".prop-cab{display:flex;align-items:center;gap:.6rem}"
   ".prop-abrir{display:inline-flex;align-items:center;gap:.5rem;margin:0;padding:.7rem 1rem;border:.12rem solid #2f5b68;border-radius:2rem;background:#0d2b33;color:#b5fb2a;font-size:1.4rem}"
   ".prop-abrir svg{width:1.8rem;height:1.8rem}"
   ".profile-row{padding:.45rem 0;gap:.6rem}",
   'css da marcacao e das propriedades')

# ------------------------------------------------------------------ cartao de PROPRIEDADES
NOVO_JS = '''
/**
 * Cartao de PROPRIEDADES do perfil (16/12, o "Tempo de espera" do Tasker).
 *
 * O pedido no aparelho foi literal: "cada perfil vai ter um icone de propriedades, ali para
 * colocar um tempo para que esse perfil seja acionado". Escolhido entre as formas, e' ATRASO:
 * casou o gatilho, espera N segundos e so' entao roda as tarefas. O cartao traz isso e um
 * comentario, nada alem -- os outros tempos do perfil (janela de horario, "a cada X min",
 * limitar repeticao) continuam onde sempre estiveram, no cartao do gatilho.
 *
 * Roda com o WCA em pe: a espera e' do aplicativo, nao do Android. Se o processo morrer
 * durante a espera, o evento nao e' reentregue (a API ja' respondeu 200).
 */
function janelaPropriedades(f){
 if(document.querySelector('.select-overlay'))return;
 const fundo=el('div',undefined,'select-overlay'),dialogo=el('div',undefined,'select-dialog');
 dialogo.setAttribute('role','dialog');dialogo.setAttribute('aria-modal','true');
 dialogo.setAttribute('aria-label',tr('Propriedades do perfil'));
 dialogo.append(el('h3',tr('Propriedades do perfil')));
 function fechar(){document.removeEventListener('keydown',escape);fecharJanela(fundo)}
 function escape(ev){if(ev.key==='Escape')fechar()}
 const campoSegundos=input(dialogo,tr('Tempo de espera (segundos)'),String(Number(f.atrasoSegundos)||0),
  v=>{f.atrasoSegundos=Math.min(3600,Number(String(v||'').replace(/\\D/g,'')||0)||0)},false,'number');
 campoSegundos.placeholder=tr('0 = roda na hora');
 dialogo.append(el('p',tr('Depois que o gatilho bate, o WCA espera esse tempo antes de rodar as tarefas. Não vale para o horário agendado.'),'muted'));
 const campoComentario=input(dialogo,tr('Comentários'),f.comentario||'',v=>f.comentario=String(v||'').slice(0,500),true);
 campoComentario.placeholder=tr('Só para você: fica guardado no perfil.');
 dialogo.append(el('p',tr('O tempo aparece na lista de perfis, junto do nome.'),'muted'));
 dialogo.append(button(tr('FECHAR'),fechar,'primary'));
 fundo.append(dialogo);fundo.onclick=ev=>{if(ev.target===fundo)fechar()};
 document.addEventListener('keydown',escape);document.body.append(fundo);animarEntrada(fundo,'janela');
 (Number(f.atrasoSegundos)?campoSegundos:campoComentario).focus();
}
function tempoDeEsperaLegivel(f){const s=Number(f&&f.atrasoSegundos)||0;if(!s)return '';
 // as mesmas unidades do resumo da faixa ("30 min", "2 h"); abaixo disso o 's' de segundos
 // e o mesmo em todas as linguas, entao nao vira chave nova de catalogo.
 if(s%3600===0)return (s/3600)+' '+tr('h');
 if(s>=90)return (s%60===0?(s/60):(Math.round(s/6)/10))+' '+tr('min');
 return s+' s'}
/** Modo marcacao da lista: null = lista de sempre; Set = os perfis marcados. */
function entrarSelecao(id){if(!selecionados)selecionados=new Set();selecionados.add(id);render()}
function sairSelecao(){selecionados=null;render()}
function marcar(id){if(!selecionados)return;if(selecionados.has(id))selecionados.delete(id);else selecionados.add(id);
 if(!selecionados.size)selecionados=null;render()}
function ponteDeExecucao(){return !!(window.FluxosBridge&&window.FluxosBridge.execucaoDisponivel&&window.FluxosBridge.execucaoDisponivel())}
function barraSelecao(){
 const barra=el('div',undefined,'select-bar');
 barra.append(el('strong',String(selecionados.size)+' '+tr('SELECIONADOS')));
 const acoes=el('div',undefined,'select-actions');
 acoes.append(button(tr('ATIVAR'),()=>marcarTodos(true)),button(tr('DESATIVAR'),()=>marcarTodos(false)),
  button(tr('EXCLUIR'),()=>excluirSelecionados(),'danger'));
 const sair=button('',sairSelecao,'prop-abrir');sair.append(icone('fechar'));
 sair.setAttribute('aria-label',tr('SAIR'));barra.append(sair);return barra}
/** Liga ou desliga todos os marcados num unico salvar (a fila grava a lista inteira). */
function marcarTodos(ligar){
 if(gravando)return;
 if(!ponteDeExecucao()){$('status').textContent=tr('Ativação temporariamente indisponível nesta versão de testes.');return}
 if(!selecionados||!selecionados.size)return;
 const novo=JSON.parse(JSON.stringify(documento));let mudou=0,velhos=0;
 novo.fluxos.forEach(x=>{if(!selecionados.has(x.id)||!!x.ativo===ligar)return;
  if(ligar&&!perfilTexto(x)){velhos++;return}x.ativo=ligar;mudou++});
 if(!mudou){$('status').textContent=velhos?tr('Este perfil antigo contém recursos indisponíveis nesta prévia.'):'';render();return}
 $('status').textContent='';gravando=novo;$('app').classList.add('busy');window.FluxosBridge.salvar(JSON.stringify(novo))}
function excluirSelecionados(){
 if(gravando)return;
 if(!window.FluxosBridge){$('status').textContent=tr('Armazenamento ainda não conectado.');return}
 confirmarJanela(tr('Confirmação'),tr('Excluir os perfis selecionados? As mensagens do WhatsApp não serão afetadas.'),
  tr('EXCLUIR'),()=>{const novos=JSON.parse(JSON.stringify(documento));
   const marcados=selecionados;novos.fluxos=novos.fluxos.filter(x=>!marcados||!marcados.has(x.id));
   selecionados=null;gravando=novos;$('app').classList.add('busy');window.FluxosBridge.salvar(JSON.stringify(novos))},true)}
'''
um("function excluir(f){if(gravando)return;",
   NOVO_JS + "function excluir(f){if(gravando)return;",
   'funcoes de marcacao e propriedades')

# ------------------------------------------------------------------ lista: toque longo
LISTA_ANTIGA = """const lista=el('div',undefined,'card');documento.fluxos.forEach(f=>{const row=el('div',undefined,'profile-row'),info=el('div',undefined,'profile-info');row.dataset.perfil=f.id;info.append(el('strong',f.nome),el('small',previaPerfil(f),'profile-preview'),el('small',!perfilTexto(f)?tr('Perfil antigo: indisponível nesta prévia'):(f.ativo?tr('Ativo'):tr('Desativado'))));info.setAttribute('role','button');info.tabIndex=0;info.onclick=()=>solicitarEditor(f);info.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();solicitarEditor(f)}};const toggle=el('label',undefined,'toggle'),sw=el('input');sw.type='checkbox';sw.checked=!!f.ativo;sw.setAttribute('aria-label',tr('Ativar ou desativar perfil')+' '+f.nome);sw.onchange=()=>{sw.checked=!!f.ativo;alternarPerfil(f)};toggle.append(sw,el('span',undefined,'slider'));const actions=el('div',undefined,'profile-actions');actions.append(button(tr('EDITAR'),()=>solicitarEditor(f)),button(tr('EXCLUIR'),()=>excluir(f),'danger'));row.append(toggle,info,actions);lista.append(row)});if(documento.fluxos.length)root.append(lista);"""
LISTA_NOVA = """const lista=el('div',undefined,'card');
 // 16/12: toque longo numa linha entra no modo marcacao (o pedido: "tenho 10 perfis, aperto e
 // seguro num e vou marcando os outros para eliminar/ativar/desativar todos de uma vez"). Daqui
 // para frente o toque na linha soma ou tira o perfil, e os botoes por linha dao lugar a uma barra
 // so' com ATIVAR / DESATIVAR / EXCLUIR -- que gravam numa tacada so'.
 if(selecionados){const vivos=new Set(documento.fluxos.map(x=>x.id));selecionados.forEach(k=>{if(!vivos.has(k))selecionados.delete(k)});
  if(!selecionados.size)selecionados=null}
 if(selecionados)lista.append(barraSelecao());
 documento.fluxos.forEach(f=>{const row=el('div',undefined,'profile-row'),info=el('div',undefined,'profile-info');row.dataset.perfil=f.id;
  if(selecionados&&selecionados.has(f.id))row.classList.add('marcado');
  info.append(el('strong',f.nome),el('small',previaPerfil(f),'profile-preview'),el('small',!perfilTexto(f)?tr('Perfil antigo: indisponível nesta prévia'):(f.ativo?tr('Ativo'):tr('Desativado'))));
  info.setAttribute('role','button');info.tabIndex=0;
  info.onclick=()=>{if(engolido===f.id){engolido=null;return}if(selecionados)marcar(f.id);else solicitarEditor(f)};
  info.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();info.onclick()}};
  let crono=null,x0=0,y0=0;
  const soltarCrono=()=>{if(crono){clearTimeout(crono);crono=null}};
  row.onpointerdown=ev=>{if(selecionados)return;soltarCrono();x0=ev.clientX||0;y0=ev.clientY||0;
   crono=setTimeout(()=>{crono=null;engolido=f.id;entrarSelecao(f.id)},550)};
  row.onpointermove=ev=>{if(!crono)return;if(Math.abs((ev.clientX||0)-x0)>12||Math.abs((ev.clientY||0)-y0)>12)soltarCrono()};
  ['pointerup','pointercancel','pointerleave'].forEach(ev=>{row['on'+ev]=soltarCrono});
  // no Android o toque longo tambem chega como contextmenu: sem isto ele abre o menu do WebView
  row.oncontextmenu=ev=>{ev.preventDefault();soltarCrono();if(!selecionados){engolido=f.id;entrarSelecao(f.id)}else marcar(f.id)};
  const toggle=el('label',undefined,'toggle'),sw=el('input');sw.type='checkbox';sw.checked=!!f.ativo;
  sw.setAttribute('aria-label',tr('Ativar ou desativar perfil')+' '+f.nome);
  sw.onchange=()=>{if(selecionados){sw.checked=!!f.ativo;marcar(f.id);return}sw.checked=!!f.ativo;alternarPerfil(f)};
  toggle.append(sw,el('span',undefined,'slider'));
  const actions=el('div',undefined,'profile-actions');
  // na marcacao o que vale e' a barra: EDITAR/EXCLUIR por linha so' poluem a tela
  if(!selecionados)actions.append(button(tr('EDITAR'),()=>solicitarEditor(f)),button(tr('EXCLUIR'),()=>excluir(f),'danger'));
  row.append(toggle,info,actions);lista.append(row)});if(documento.fluxos.length)root.append(lista);"""
um(LISTA_ANTIGA, LISTA_NOVA, 'toque longo na lista')

# ------------------------------------------------------------------ botao no cartao do perfil
um("""const f=atual;const base=el('div',undefined,'card');root.append(base);vincular(f,'nome',input(base,tr('Nome do perfil'),f.nome,v=>f.nome=v));""",
   """const f=atual;const base=el('div',undefined,'card');root.append(base);vincular(f,'nome',input(base,tr('Nome do perfil'),f.nome,v=>f.nome=v));
  // 16/12: o icone de PROPRIEDADES do perfil (tempo de espera + comentario), do lado do nome.
  const cabProp=el('div',undefined,'prop-cab');const abrirProp=button('',()=>janelaPropriedades(f),'prop-abrir');
  abrirProp.type='button';abrirProp.append(icone('relogio'));abrirProp.append(el('span',tr('Propriedades do perfil')));
  if((Number(f.atrasoSegundos)||0)>0)abrirProp.append(el('span',tempoDeEsperaLegivel(f),'perfil-marcado'));
  cabProp.append(abrirProp);base.append(cabProp);""",
   'botao de propriedades')

# ------------------------------------------------------------------ resumo na lista
um("""const n=contaTarefas(f);return esqTxt+' → '+n+' '+tr(n===1?'função':'funções')}""",
   """const n=contaTarefas(f);const espera=Number(f.atrasoSegundos)||0?' · '+tr('espera')+' '+tempoDeEsperaLegivel(f):'';
 return esqTxt+' → '+n+' '+tr(n===1?'função':'funções')+espera}""",
   'espera no resumo')

ARQ.write_text(bruto, encoding='utf-8')
print('tela do tempo de espera aplicada')
