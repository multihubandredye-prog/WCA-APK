# -*- coding: utf-8 -*-
"""A rota das telas de regra (relato de 11/12, 13:16).

"quando eu vou adicionando regras, entro no submenu etc, quando eu clico no botão voltar não
tá voltando para a anterior, tá voltando direto para o início".

Medido no jsdom: o botao da TELA (`VOLTAR PARA AS REGRAS`) subia um degrau certinho -- o que
fechava o editor era o voltar do APARELHO (`voltarEditor()`), que nao conhecia a rota: ele
devolvia `false`, o `TelaTarefas.voltar` derrubava a janela e o usuario caia na lista de
perfis. As guardas abaixo existem para isso nao voltar escondido.
"""
from __future__ import annotations

import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = (RAIZ / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
PROVADOR = (RAIZ / 'tools/test_cards_menu_dom.cjs').read_text(encoding='utf-8')

SUBIR = 'if(rotaRegras.length){rotaRegras.pop();render();return true}'
FILTRO = 'rotaRegras=rotaRegras.filter(id=>atual&&atual.etapas.some(x=>x.id===id))'


class RotaRegrasTest(unittest.TestCase):
    def test_o_voltar_do_aparelho_sobe_a_rota_antes_de_fechar_o_editor(self):
        volta = EDITOR[EDITOR.index('function voltarEditor()'):]
        volta = volta[:volta.index('\n')]
        self.assertIn(SUBIR, volta, 'o voltar do aparelho voltou a nao conhecer a rota das telas')
        self.assertLess(volta.index('rotaRegras.length'), volta.index('if(!atual)return false'),
                        'se o fechar o editor vem antes, o voltar continua jogando no inicio')
        # e a rota tem de ser lida do MESMO array que a tela da regra empilha
        self.assertIn('function voltarRegra(){rotaRegras.pop();render()}', EDITOR,
                      'o botao da tela tem de subir exatamente um degrau')

    def test_apagar_card_nao_derruba_a_rota_toda(self):
        self.assertIn(FILTRO, EDITOR,
                      'apagar um card voltaria a limpar a rota inteira (voltar ao inicio)')
        self.assertNotIn('confirmarRemoverRegra(f,e,()=>{rotaRegras=[]})', EDITOR)

    def test_o_comportamento_e_provado_na_tela(self):
        # texto sozinho nao prova nada: o caso 18 do provador de telas roda no jsdom e conta
        # os degraus (3 -> 2 -> 1 -> lista)
        self.assertIn('o voltar do aparelho sobe um degrau por vez (3 -> 2 -> 1 -> lista)', PROVADOR)
        self.assertIn("w.eval('voltarEditor()')", PROVADOR)


if __name__ == '__main__':
    unittest.main()
