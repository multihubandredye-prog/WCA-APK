"""031 "Obter avatar": escolher contatos E grupos dentro da propria tarefa.

Antes o botao ESCOLHER CONTATOS E GRUPOS chamava o seletor do editor de perfis, que
na aba ENVIOS nao abria nada (o estado `seletor`/`render` do editor nao existe la).
Agora a aba usa o proprio seletor de contatos, com as duas abas, e devolve a escolha
para a tarefa sem tocar na lista de destinatarios do envio.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
AVULSA = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")


class BotaoDaTarefa(unittest.TestCase):
    def test_botao_usa_o_seletor_da_aba_quando_existe(self):
        trecho = EDITOR[EDITOR.index("function helpAvatarSelection("):]
        trecho = trecho[:1400]
        self.assertIn("openSelectorTarget", trecho)
        self.assertIn("typeof Standalone!=='undefined'", trecho)

    def test_seletor_da_aba_devolve_a_escolha(self):
        ini = EXTRA.index("function openSelectorTarget(")
        trecho = EXTRA[ini:EXTRA.index("function renderSend(", ini)]
        self.assertIn("if(devolver){devolver([...jids]);return}", trecho)

    def test_lista_da_tarefa_nao_mexe_nos_destinatarios(self):
        ini = EXTRA.index("function openSelectorTarget(")
        trecho = EXTRA[ini:EXTRA.index("function renderSend(", ini)]
        # o ramo dos destinatarios so roda quando NAO e a lista da tarefa
        self.assertIn("const standalones=Standalone.target.filter(j=>!targetLabel(j));", trecho)
        self.assertLess(trecho.index("if(devolver)"), trecho.index("Standalone.escolhidos=[...jids]"))

    def test_duas_abas_contatos_e_grupos(self):
        trecho = AVULSA[AVULSA.index("function openSelectorTarget("):]
        trecho = trecho[:1600]
        # O seletor aceita pedir so contatos (criar grupo) ou so grupos (administradores).
        self.assertIn("['contacts','groups']", trecho)

    def test_tarefa_mostra_a_contagem_escolhida(self):
        trecho = EDITOR[EDITOR.index("function helpAvatarSelection("):]
        trecho = trecho[:1600]
        self.assertIn("contatos ou grupos escolhidos", trecho)


class FecharSeletorDaAba(unittest.TestCase):
    def test_fechar_usa_avulso_e_nao_destino(self):
        # `destino` tambem e true na lista da tarefa; so `avulso` diz que a tela
        # do seletor e o proprio #app da aba.
        trecho = EXTRA[:]
        self.assertIn("avulso:true", trecho)
        base = AVULSA[AVULSA.index("function closeSelector(apply)"):]
        base = base[:600]
        self.assertIn("avulso=!!seletor.avulso", base)

    def test_pilha_do_voltar_do_android(self):
        trecho = EXTRA[EXTRA.index("function openSelectorTarget("):]
        trecho = trecho[:1200]
        self.assertIn("Standalone.pilhaSeletor.push", trecho)
        base = AVULSA[AVULSA.index("function closeSelector(apply)"):]
        base = base[:600]
        self.assertIn("Standalone.pilhaSeletor.pop()", base)


if __name__ == "__main__":
    unittest.main()
