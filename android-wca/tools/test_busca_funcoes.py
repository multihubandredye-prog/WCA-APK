# -*- coding: utf-8 -*-
"""Pedido de 21/12: busca por nome na janela Funcoes dos dois editores.

O campo filtra os cards de funcao pelo titulo ou descricao; secao e grupo
somem quando nao sobra nenhum card neles.
"""
import pathlib
import unittest

ASSETS = pathlib.Path(__file__).resolve().parents[1] / 'app' / 'src' / 'main' / 'assets'


class BuscaDeFuncoes(unittest.TestCase):
    def test_os_dois_editores_tem_a_busca(self):
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            with self.subTest(arquivo=nome):
                s = (ASSETS / nome).read_text(encoding='utf-8')
                self.assertIn("busca.type='search'", s)
                self.assertIn("busca.placeholder=tr('Pesquisar por nome')", s)
                self.assertIn('card.append(titulo,dica,busca,corpo,rodape)', s)

    def test_o_filtro_esconde_secao_e_grupo_vazios(self):
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            with self.subTest(arquivo=nome):
                s = (ASSETS / nome).read_text(encoding='utf-8')
                self.assertIn("busca.oninput=filtrarFuncoes", s)
                self.assertIn("tile.style.display=ok?'':'none'", s)
                self.assertIn("secao.style.display=visiveis?'':'none'", s)
                self.assertIn("grupo.style.display=visiveis?'':'none'", s)
