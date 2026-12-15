# -*- coding: utf-8 -*-
"""O seletor de aplicativos passando nas guardas do proprio repo (16/12).

Tres coisas que a janela nova deixou de fora e que os testes do repo cobram:
medida em px no CSS local, entrada/saida animada e a camada na lista do botao
de voltar e do encaixe do teclado.
"""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
bruto = ARQ.read_text(encoding='utf-8')


def um(antigo, novo, texto=bruto, nome=''):
    assert texto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, texto.count(antigo), antigo[:70])
    return texto.replace(antigo, novo, 1)


# --- 1) nada de px no estilo local do editor: as janelas se medem em rem (test_telas_rem)
bruto = um('.app-dialog{width:min(100%,62rem);max-height:84vh;display:flex;flex-direction:column;gap:.8rem;background:#0e262e;border:1px solid #2c5b68;',
           '.app-dialog{width:min(100%,62rem);display:flex;flex-direction:column;gap:.8rem;background:#0e262e;border:.14rem solid #2c5b68;',
           nome='dialog')
bruto = um('min-height:10.4rem;padding:.8rem .5rem;border:1px solid #2c5b68;',
           'min-height:10.4rem;padding:.8rem .5rem;border:.14rem solid #2c5b68;', nome='item')

# --- 2) teclado: a busca mora nesta janela, entao ela entra no encaixe (08/12 e 10/12)
bruto = um(".catalog-overlay,.select-overlay,.galeria-overlay,.task-picker-overlay,.remove-overlay,.salvos-overlay,.var-overlay{--wca-vv:100vh}",
           ".catalog-overlay,.select-overlay,.galeria-overlay,.task-picker-overlay,.remove-overlay,.salvos-overlay,.var-overlay,.app-overlay{--wca-vv:100vh}",
           nome='vv')
bruto = um(".catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}",
           ".catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}",
           nome='max')
bruto = um("@media (max-height:36rem){.catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}}",
           "@media (max-height:36rem){.catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}}",
           nome='media')
bruto = um(".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list{min-height:0}",
           ".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list,.app-dialog>.app-grade{flex:1 1 auto}",
           nome='rola')
bruto = um("const JANELAS_COM_TECLADO='.problemas-overlay,.catalog-overlay,",
           "const JANELAS_COM_TECLADO='.app-overlay,.problemas-overlay,.catalog-overlay,", nome='const')

# --- 3) abrir animando, fechar pelo fecharJanela, e o voltar conhece a camada nova
bruto = um(""" pinta();
 fundo.append(caixa);document.body.append(fundo);
 busca.focus();
}""",
""" pinta();
 fundo.append(caixa);document.body.append(fundo);
 animarEntrada(fundo,'janela');
 // tocar no escuro fora da janela fecha, como nas outras camadas.
 fundo.onclick=e=>{if(e.target===fundo)fechar()};
 // sem busca.focus() de proposito (16/12): abrir ja com o teclado na tela deixava
 // quatro linhas de grade visiveis -- a mesma leitura que tirou o foco da busca da
 // janela de variaveis em 10/12. Quem quer digitar toca no campo.
}""", nome='abrir')
bruto = um(""" const alvos='.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.image-view-overlay,""",
           """ const alvos='.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.app-overlay,.image-view-overlay,""",
           nome='alvos')
bruto = um(""" if(topo.classList.contains('var-overlay')){""",
""" if(topo.classList.contains('app-overlay')){
  // pelo X: e' ele que tira o listener do ESC e devolve a tela ao estado de antes
  const x=topo.querySelector('.app-fechar');if(x&&x.onclick)x.onclick();else fecharJanela(topo);return true}
 if(topo.classList.contains('var-overlay')){""", nome='voltar')

ARQ.write_text(bruto, encoding='utf-8')
print('ok: rem no lugar de px, encaixe do teclado, abrir animado, voltar e troca de perfil')
