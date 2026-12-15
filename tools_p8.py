# -*- coding: utf-8 -*-
"""A trilha do ouvinte dentro do cartao do gatilho (16/12).

O gatilho de notificacao e' invisivel: quando algo nao casa, a pessoa nao tem
como saber se o Android entregou o aviso ao WCA ou se o perfil recusou. O cartao
passa a listar os ultimos avisos que chegaram, com a resposta do motor.
"""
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


# --- 1) CSS (so rem: o estilo local do editor nao admite px)
um(""".app-icone{width:4.2rem;height:4.2rem;flex:none;border-radius:1rem;background-color:#102c35;background-repeat:no-repeat;background-position:center;background-size:contain}
""",
""".app-icone{width:4.2rem;height:4.2rem;flex:none;border-radius:1rem;background-color:#102c35;background-repeat:no-repeat;background-position:center;background-size:contain}
.app-trilho-titulo{display:flex;align-items:center;justify-content:space-between;gap:.8rem;margin:1rem 0 .3rem}
.app-trilho-titulo b{font-size:1.45rem;color:#b5fb2a;letter-spacing:.02em}
.app-trilho-titulo button{margin:0;padding:.5rem 1.3rem;font-size:1.3rem}
.app-trilho{display:flex;flex-direction:column;gap:.4rem}
.app-trilho-linha{display:flex;align-items:baseline;gap:.55rem;flex-wrap:wrap;padding:.55rem .8rem;border:.07rem solid #2c5b68;border-radius:.7rem;background:#07151e}
.app-trilho-hora{color:#8fb6bf;font-variant-numeric:tabular-nums;flex:none}
.app-trilho-linha b{color:#eaffda;overflow-wrap:anywhere}
.app-trilho-linha .muted{flex:1 1 8rem;min-width:0;overflow-wrap:anywhere}
.app-trilho-resultado{color:#b5fb2a;font-weight:700;font-size:1.25rem;flex:none}
.app-trilho-vazio{font-size:1.32rem;line-height:1.4}
""", 'css')

# --- 2) helpers da ponte
um("function abrirAcessoNotificacao(){if(window.FluxosBridge&&window.FluxosBridge.abrirPermissaoNotificacoes)window.FluxosBridge.abrirPermissaoNotificacoes()}",
"""function abrirAcessoNotificacao(){if(window.FluxosBridge&&window.FluxosBridge.abrirPermissaoNotificacoes)window.FluxosBridge.abrirPermissaoNotificacoes()}
// Os ultimos avisos que o ouvinte entregou ao motor (ate 12, no aparelho). Leitura
// barata: e' uma preferencia, nao uma consulta ao sistema.
function avisosDoOuvinte(){try{if(window.FluxosBridge&&window.FluxosBridge.avisosRecentes)return JSON.parse(String(window.FluxosBridge.avisosRecentes()||'[]'))||[]}catch(erro){}return[]}
function ouvinteConectado(){return !!(window.FluxosBridge&&window.FluxosBridge.ouvinteNotificacoesConectado&&window.FluxosBridge.ouvinteNotificacoesConectado())}
const ROTULOS_AVISO=[['EXECUTOU','EXECUTOU'],['NADA_FEITO','NADA EXECUTOU'],['SEM_PERFIL_CORRESPONDENTE','NÃO CASOU COM NENHUM PERFIL'],['DUPLICADO','JÁ RODOU ANTES'],['ERRO_PROCESSAMENTO','ERRO NO WCA'],['INDISPONIVEL','WCA INDISPONÍVEL'],['FILA_CHEIA','WCA OCUPADO']];
function rotuloAviso(codigo){const par=ROTULOS_AVISO.find(x=>String(codigo||'').indexOf(x[0])===0);return par?tr(par[1]):String(codigo||'')}""", 'helpers')

# --- 3) o bloco no cartao do gatilho
um("""),'muted aviso-acesso'));
    }
   }else if(g.tipo==='CARROSSEL'){""",
"""),'muted aviso-acesso'));
    }
    // 16/12, cobrado no aparelho: o gatilho nao da nenhum sinal de vida. A trilha abaixo
    // diz o que o ouvinte recebeu e o que o motor respondeu -- e' a diferenca entre
    // "o perfil esta errado" e "o Android parou de entregar os avisos" (pos-atualizacao
    // do APK e o caso mais comum). Nao e log nem captura: sao os campos do proprio aviso,
    // gravados no aparelho, que a pessoa ja' deixou o WCA ler.
    const trilho=avisosDoOuvinte();
    const cab=el('div',undefined,'app-trilho-titulo');
    cab.append(el('b',tr('AVISOS RECEBIDOS PELO WCA')),button(tr('ATUALIZAR'),()=>render(),'app-trilho-atualizar'));
    caixa.append(cab);
    if(!trilho.length){
      caixa.append(el('p',ouvinteConectado()
        ?tr('Nenhum aviso chegou ao WCA desde que o aplicativo abriu. Receba uma notificação do aplicativo escolhido com o WhatsApp fechado e toque em ATUALIZAR.')
        :tr('O acesso está ligado nos Ajustes, mas o WCA não está conectado ao sistema agora. Desligue e ligue o acesso em Ajustes > Aplicativos > Acesso especial > Aplicativos de notificação, ou reabra o WCA: depois de uma atualização o Android costuma parar de entregar os avisos.'),'muted app-trilho-vazio'));
    }else{
      const lista=el('div',undefined,'app-trilho');
      trilho.slice(0,5).forEach(av=>{
        const linha=el('div',undefined,'app-trilho-linha');
        const d=new Date(Number(av.quando)||0);
        const relogio=('0'+d.getHours()).slice(-2)+':'+('0'+d.getMinutes()).slice(-2);
        linha.append(el('span',relogio,'app-trilho-hora'),el('b',String(av.app||av.pacote||'').slice(0,40)),
          el('span',String(av.titulo||'').slice(0,70),'muted'),el('span',rotuloAviso(av.resultado),'app-trilho-resultado'));
        lista.append(linha);
      });
      caixa.append(lista);
    }
   }else if(g.tipo==='CARROSSEL'){""", 'trilha')

ARQ.write_text(bruto, encoding='utf-8')
