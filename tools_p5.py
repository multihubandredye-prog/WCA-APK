# -*- coding: utf-8 -*-
"""Correcao do p4: o helper prendia o texto no default do argumento, entao
somente o ultimo lote tinha chegado ao arquivo. Aqui cada edicao ve o estado
anterior e o script pode ser repetido sem estrago."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
bruto = ARQ.read_text(encoding='utf-8')
log = []


def um(antigo, novo, nome=''):
    global bruto
    if novo in bruto:
        log.append('ja estava: ' + nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    bruto = bruto.replace(antigo, novo, 1)
    log.append('ok: ' + nome)


# --- 1) nada de px no estilo local do editor: as janelas se medem em rem (test_telas_rem)
um('.app-dialog{width:min(100%,62rem);max-height:84vh;display:flex;flex-direction:column;gap:.8rem;background:#0e262e;border:1px solid #2c5b68;',
   '.app-dialog{width:min(100%,62rem);display:flex;flex-direction:column;gap:.8rem;background:#0e262e;border:.14rem solid #2c5b68;',
   'dialog')
um('min-height:10.4rem;padding:.8rem .5rem;border:1px solid #2c5b68;',
   'min-height:10.4rem;padding:.8rem .5rem;border:.14rem solid #2c5b68;', 'item')

# --- 2) teclado: a busca mora nesta janela, entao ela entra no encaixe (08/12 e 10/12)
um(".catalog-overlay,.select-overlay,.galeria-overlay,.task-picker-overlay,.remove-overlay,.salvos-overlay,.var-overlay{--wca-vv:100vh}",
   ".catalog-overlay,.select-overlay,.galeria-overlay,.task-picker-overlay,.remove-overlay,.salvos-overlay,.var-overlay,.app-overlay{--wca-vv:100vh}",
   'vv')
um(".catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}",
   ".catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}",
   'max')
um("@media (max-height:36rem){.catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}}",
   "@media (max-height:36rem){.catalog-dialog,.select-dialog,.galeria-dialog,.task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}}",
   'media')
um(".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list{min-height:0}",
   ".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list,.app-dialog>.app-grade{flex:1 1 auto}",
   'rola')
um("const JANELAS_COM_TECLADO='.problemas-overlay,.catalog-overlay,",
   "const JANELAS_COM_TECLADO='.app-overlay,.problemas-overlay,.catalog-overlay,", 'const')

# --- 3) abrir animando, fechar no escuro, e o voltar conhece a camada nova
um(""" pinta();
 fundo.append(caixa);document.body.append(fundo);
 busca.focus();
}""",
""" pinta();
 fundo.append(caixa);document.body.append(fundo);
 animarEntrada(fundo,'janela');
 // tocar no escuro fora da janela fecha, como nas outras camadas.
 fundo.onclick=e=>{if(e.target===fundo)fechar()};
 // busca.focus() de proposito NAO entra aqui (16/12): abrir ja com o teclado na
 // tela deixa quatro linhas de grade de fora -- e' a mesma leitura que tirou o
 // foco da busca na janela de variaveis em 10/12. Quem quiser digitar, toca.
}""", 'abrir')
um(""" const alvos='.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.image-view-overlay,""",
   """ const alvos='.problemas-overlay,.task-picker-overlay,.remove-overlay,.var-overlay,.app-overlay,.image-view-overlay,""",
   'alvos')
um(""" if(topo.classList.contains('var-overlay')){""",
""" if(topo.classList.contains('app-overlay')){
  // pelo X: e' ele que tira o listener do ESC e devolve a tela ao estado de antes
  const x=topo.querySelector('.app-fechar');if(x&&x.onclick)x.onclick();else fecharJanela(topo);return true}
 if(topo.classList.contains('var-overlay')){""", 'voltar')

ARQ.write_text(bruto, encoding='utf-8')
print('\n'.join(log))
