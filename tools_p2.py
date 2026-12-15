# -*- coding: utf-8 -*-
"""Lote D -- editor: o aplicativo se ESCOLHE num seletor com icone, e o acesso as
notificacoes deixa de ter botao proprio no formulario (16/12, cobrado no aparelho).

O print do Tasker mostra "Seleção de App": grade de icones, busca em cima, cancelar.
Aqui e' o mesmo, com a chave "so os que abrem alguma coisa" porque a lista crua do
PackageManager tem duzentos servicos que ninguem reconhece.
"""
import pathlib

P = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
s = P.read_text(encoding='utf-8')


def um(alvo, troca):
    global s
    n = s.count(alvo)
    assert n == 1, 'ancora aparece %d vezes -> %r' % (n, alvo[:80])
    s = s.replace(alvo, troca, 1)


# 1) o CSS do seletor, junto do resto das janelas ----------------------------------
um('.perfil-ligue{display:flex;align-items:center;gap:.95rem;width:100%;margin:0;padding:0;border:0;background:none;color:inherit;font:inherit;text-align:left}',
   """.perfil-ligue{display:flex;align-items:center;gap:.95rem;width:100%;margin:0;padding:0;border:0;background:none;color:inherit;font:inherit;text-align:left}
.app-overlay{position:fixed;inset:0;z-index:1500;display:flex;align-items:center;justify-content:center;padding:1.2rem;background:#000000aa}
.app-dialog{width:min(100%,62rem);max-height:84vh;display:flex;flex-direction:column;gap:.8rem;background:#0e262e;border:1px solid #2c5b68;border-radius:1.1rem;padding:1.3rem;overflow:hidden}
.app-head{display:flex;align-items:center;justify-content:space-between;gap:.8rem}
.app-head h2{margin:0;font-size:1.9rem}
.app-fechar{border:0;background:none;color:inherit;padding:.4rem}
.app-busca{width:100%}
.app-todos{display:flex;align-items:center;gap:.6rem;font-size:1.4rem;color:#cfe4e6}
.app-todos input{width:2.2rem;height:2.2rem;flex:none}
.app-grade{display:grid;grid-template-columns:repeat(auto-fill,minmax(9.4rem,1fr));gap:.7rem;overflow-y:auto;overscroll-behavior:contain;padding-right:.3rem;min-height:12rem}
.app-item{display:flex;flex-direction:column;align-items:center;gap:.5rem;min-height:10.4rem;padding:.8rem .5rem;border:1px solid #2c5b68;border-radius:.9rem;background:#102c35;color:inherit;font:inherit;text-align:center;cursor:pointer}
.app-item img{width:4.6rem;height:4.6rem;object-fit:contain;border-radius:1.1rem}
.app-item strong{font-size:1.35rem;line-height:1.25;overflow-wrap:anywhere}
.app-item span{font-size:1.1rem;color:#8fb6bf;overflow-wrap:anywhere}
.app-item.escolhido{border-color:#b5fb2a}
.app-mais{grid-column:1/-1}
.app-acoes{display:flex;gap:.8rem;justify-content:flex-end;flex-wrap:wrap}
.app-escolhido{display:flex;align-items:center;gap:.8rem;margin:.7rem 0 .2rem}
.app-icone{width:4.2rem;height:4.2rem;flex:none;border-radius:1rem;background-color:#102c35;background-repeat:no-repeat;background-position:center;background-size:contain}""")

# 2) as funções do seletor, depois da ponte de acesso -------------------------------
um("function abrirAcessoNotificacao(){if(window.FluxosBridge&&window.FluxosBridge.abrirPermissaoNotificacoes)window.FluxosBridge.abrirPermissaoNotificacoes()}",
   """function abrirAcessoNotificacao(){if(window.FluxosBridge&&window.FluxosBridge.abrirPermissaoNotificacoes)window.FluxosBridge.abrirPermissaoNotificacoes()}
/**
 * O seletor de aplicativo do aparelho (16/12).
 *
 * O cartao do perfil nao tinha de pedir pacote digitado: quem cria um perfil quer olhar a
 * lista de apps que tem no telefone, com icone e nome, e tocar no seu. A lista inteira vem
 * de uma leitura so' (appsDoAparelho), com a marca "lancavel" junto -- a chave "so os que
 * abrem alguma coisa" filtra na tela, sem nova consulta ao PackageManager.
 *
 * O icone e' pedido linha por linha (iconeDe), porque 900 icones empacotados de uma vez
 * pesariam megabytes na ponte; o que ja veio fica em iconesCache.
 */
const PAGINA_APPS=60;
const iconesCache={};
function iconeDe(pacote){
 if(!pacote)return '';
 if(iconesCache[pacote]!==undefined)return iconesCache[pacote];
 let u='';try{if(window.FluxosBridge&&window.FluxosBridge.iconeAplicativo)u=String(window.FluxosBridge.iconeAplicativo(pacote)||'')}catch(e){u=''}
 iconesCache[pacote]=u;return u
}
function abrirSeletorApps(escolher,escolhido){
 if(document.querySelector('.app-overlay'))return;
 const apps=appsDoAparelho();
 setTimeout(encaixarJanelas,0);
 const fundo=el('div',undefined,'app-overlay'),caixa=el('div',undefined,'app-dialog');
 caixa.setAttribute('role','dialog');caixa.setAttribute('aria-modal','true');caixa.setAttribute('aria-label',tr('Seleção de aplicativo'));
 const fechar=()=>{document.removeEventListener('keydown',peloEscape);fecharJanela(fundo)};
 const peloEscape=e=>{if(e.key==='Escape')fechar()};
 document.addEventListener('keydown',peloEscape);
 const cab=el('div',undefined,'app-head');cab.append(el('h2',tr('Aplicativos do aparelho')));
 const x=button('',fechar,'app-fechar');x.type='button';x.append(icone('fechar'));x.setAttribute('aria-label',tr('Fechar'));
 cab.append(x);caixa.append(cab);
 const busca=el('input');busca.type='search';busca.className='app-busca';busca.placeholder=tr('Buscar aplicativo');
 busca.setAttribute('autocomplete','off');caixa.append(busca);
 const soLauncher=el('label',undefined,'app-todos');const cb=el('input');cb.type='checkbox';cb.checked=true;
 cb.onchange=()=>{pagina=1;pinta()};
 soLauncher.append(cb,document.createTextNode(' '+tr('Só os que abrem alguma coisa')));caixa.append(soLauncher);
 const grade=el('div',undefined,'app-grade');grade.id='grade-apps';caixa.append(grade);
 let pagina=1;
 function filtrados(){
  const q=buscaNormalizada(String(busca.value||'').trim());
  return apps.filter(a=>(!cb.checked||a.lancavel!==false)&&(!q||buscaNormalizada(a.nome).indexOf(q)>=0||a.pacote.toLowerCase().indexOf(q)>=0))
 }
 function pinta(){
  grade.textContent='';
  const lista=filtrados();
  if(!lista.length){grade.append(el('p',tr('Nenhum aplicativo com esse nome.'),'muted app-vazio'));return}
  const ate=pagina*PAGINA_APPS;
  lista.slice(0,ate).forEach(a=>{
   const b=el('button',undefined,'app-item');b.type='button';b.setAttribute('aria-label',a.nome);
   if(a.pacote===escolhido){b.classList.add('escolhido');b.setAttribute('aria-pressed','true')}
   const img=el('img');img.alt='';const u=iconeDe(a.pacote);if(u)img.src=u;else img.hidden=true;
   b.append(img,el('strong',a.nome),el('span',a.pacote));
   b.onclick=()=>{fechar();escolher(a.pacote)};grade.append(b)});
  if(lista.length>ate)grade.append(button(tr('MOSTRAR MAIS')+' ('+(lista.length-ate)+')',()=>{pagina++;pinta()},'app-mais'))
 }
 busca.oninput=()=>{pagina=1;pinta()};
 const rodape=el('div',undefined,'app-acoes');
 rodape.append(button(tr('QUALQUER APLICATIVO'),()=>{fechar();escolher('')}));
 rodape.append(button(tr('CANCELAR'),fechar));
 caixa.append(rodape);
 pinta();
 fundo.append(caixa);document.body.append(fundo);
 busca.focus();
}""")

# 3) o cartao do gatilho: escolher na lista, nao digitar -----------------------------
um("""    const apps=appsDoAparelho();
    const nomeDe=id=>{const a=apps.find(x=>x.pacote===id);return a?a.nome:id};
    if(g.notificacaoApp){
      const linha=el('p',undefined,'app-escolhido');linha.append(el('b',nomeDe(g.notificacaoApp)),el('span',' · '+g.notificacaoApp,'muted'));
      caixa.append(linha,button(tr('TROCAR APLICATIVO'),()=>{g.notificacaoBusca=nomeDe(g.notificacaoApp);g.notificacaoEscolhido=false;render()}));
      caixa.append(button(tr('QUALQUER APLICATIVO'),()=>{g.notificacaoApp='';g.notificacaoBusca='';render()}));
    }
    if(!g.notificacaoApp){
      const busca=input(caixa,tr('Aplicativo (nome do app ou pacote)'),g.notificacaoBusca||'',v=>{g.notificacaoBusca=String(v||'');pintaApps()},false,'search');
      busca.setAttribute('autocomplete','off');
      const grade=el('div',undefined,'perfil-escolha');
      const pintaApps=()=>{
        grade.textContent='';
        const q=buscaNormalizada(String(g.notificacaoBusca||'').trim());
        if(!q){grade.append(el('p',tr('Digite para buscar o aplicativo na lista do aparelho.'),'muted'));return}
        const vistos=apps.filter(a=>buscaNormalizada(a.nome).indexOf(q)>=0||a.pacote.toLowerCase().indexOf(q)>=0).slice(0,40);
        if(!vistos.length)grade.append(el('p',tr('Nenhum aplicativo com esse nome.'),'muted'));
        if(vistos.length>=40)grade.append(el('p',tr('Mais de 40 aplicativos: continue digitando para reduzir a lista.'),'muted'));
        vistos.forEach(a=>{const b=el('button',undefined,'perfil-ligue');b.type='button';
          b.append(el('span','','marca'),el('strong',a.nome),el('span',a.pacote,'estado'));
          b.onclick=()=>{g.notificacaoApp=a.pacote;delete g.notificacaoBusca;render()};grade.append(b)});
      };
      caixa.append(grade);pintaApps();
    }""",
   """    const apps=appsDoAparelho();
    const nomeDe=id=>{const a=apps.find(x=>x.pacote===id);return a?a.nome:id};
    // O aplicativo se TOCA na lista do aparelho, com icone e nome (16/12): digitar pacote na
    // mao e' pedir a pessoa que adivinhe como o app se chama por dentro. A busca mora dentro
    // do seletor, nao no formulario do perfil.
    if(g.notificacaoApp){
      const linha=el('div',undefined,'app-escolhido');
      const fig=el('span','','app-icone');const u=iconeDe(g.notificacaoApp);if(u)fig.style.backgroundImage='url('+u+')';
      linha.append(fig,el('b',nomeDe(g.notificacaoApp)),el('span',' · '+g.notificacaoApp,'muted'));
      caixa.append(linha);
      caixa.append(button(tr('TROCAR APLICATIVO'),()=>abrirSeletorApps(a=>{g.notificacaoApp=a;render()},g.notificacaoApp)));
      caixa.append(button(tr('QUALQUER APLICATIVO'),()=>{g.notificacaoApp='';render()}));
    }else{
      caixa.append(button(tr('SELECIONAR APLICATIVO'),()=>abrirSeletorApps(a=>{g.notificacaoApp=a;render()},''),'primary'));
      caixa.append(el('p',tr('A lista vem do aparelho: são os aplicativos instalados, com o ícone de cada um.'),'muted'));
    }""")

# 4) a permissao nao e' mais botao do formulario -------------------------------------
um("""    if(!acessoNotificacaoLiberado()){
      caixa.append(el('p',tr('O WCA ainda não tem acesso às notificações do aparelho. Toque em ABRIR AJUSTES e libere o acesso; sem isso nenhum perfil é acionado.'),'muted aviso-acesso'));
      caixa.append(button(tr('ABRIR AJUSTES'),()=>abrirAcessoNotificacao(),'primary'));
    }""",
   """    if(!acessoNotificacaoLiberado()){
      // 16/12: o acesso as notificacoes e' permissao do aparelho, e pede-se no mesmo lugar
      // das outras (a tela inicial lista "PERMISSOES NECESSARIAS" quando algum perfil
      // espera um aviso). O formulario nao tem botao proprio: so' diz onde esperar.
      caixa.append(el('p',tr('O WCA ainda não tem acesso às notificações do aparelho. Essa permissão aparece na tela inicial do aplicativo, em PERMISSÕES NECESSÁRIAS, enquanto algum perfil esperar um aviso; sem ela nenhum perfil é acionado.'),'muted aviso-acesso'));
    }""")

P.write_text(s, encoding='utf-8')
print('D) editor: seletor de app com icone, sem digitacao e sem botao de permissao')
