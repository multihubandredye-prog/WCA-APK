# -*- coding: utf-8 -*-
"""O p5 esbarrou em duas guardas de CSS: o seletor colado na chave e a lista
de min-height que nao deveria ter sido tocada. Aqui a camada nova entra no MEIO
das listas, sem desmontar nada do que ja' estava."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
bruto = ARQ.read_text(encoding='utf-8')


def um(antigo, novo, nome=''):
    global bruto
    if novo in bruto:
        print('ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    bruto = bruto.replace(antigo, novo, 1)
    print('ok:', nome)


um(".remove-overlay,.salvos-overlay,.var-overlay,.app-overlay{--wca-vv:100vh}",
   ".remove-overlay,.app-overlay,.salvos-overlay,.var-overlay{--wca-vv:100vh}", 'vv')
um(".task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}",
   ".task-picker-dialog,.app-dialog,.save-dialog,.var-dialog{height:auto;max-height:calc(var(--wca-vv) - 1.6rem)}", 'max')
um(".task-picker-dialog,.save-dialog,.var-dialog,.app-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}",
   ".task-picker-dialog,.app-dialog,.save-dialog,.var-dialog{max-height:calc(var(--wca-vv,100vh) - 1rem)}", 'media')
um(".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list,.app-dialog>.app-grade{flex:1 1 auto}",
   ".catalog-dialog>.catalog-list,.select-dialog .select-list,.galeria-dialog .galeria-list{min-height:0}\n"
   ".app-dialog>.app-grade{flex:1 1 auto}", 'rola')

ARQ.write_text(bruto, encoding='utf-8')
