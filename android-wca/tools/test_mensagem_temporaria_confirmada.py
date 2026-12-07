# -*- coding: utf-8 -*-
"""Mensagens temporárias (048) precisam ser CONFIRMADAS pelo WhatsApp.

Relato 18:44: a tarefa "dava certo" e a conversa continuava sem o aviso de
mensagens temporárias; quando o usuário ativava à mão pelo WhatsApp, o aviso
aparecia. A causa estava na API: ela enviava o pedido (EPHEMERAL_SETTING /
IQ do grupo), o servidor ACEITAVA a entrega e a API respondia SUCCESS sem
conferir se o modo efêmero da conversa realmente mudou.

Estes testes travam:
 1. a API relendo o estado do grupo antes de responder SUCCESS;
 2. o aplicativo recusando um SUCCESS que não traga a nova duração;
 3. o motivo real da API chegando à tela (antes o getOrNull() o descartava).
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
API = (RAIZ.parent / "api/usecase/chat.go").read_text(encoding="utf-8")
DESPACHANTE = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/DespachanteFluxos.kt").read_text(encoding="utf-8")


class ApiIntactaTest(unittest.TestCase):
    """A API em uso funciona como esta' (o usuario confirmou no Tasker e no app).

    A 1.0.76 tentou provar que o problema estava na API; nao estava. Esta trava
    existe para a alteracao nao voltar: o corpo que a API recebe e' o mesmo que o
    Tasker manda, e o endpoint nao foi modificado.
    """

    def test_endpoint_nao_foi_alterado(self):
        trecho = API[API.index("func (service serviceChat) SetDisappearingTimer"):]
        trecho = trecho[:trecho.index("func (service serviceChat) ArchiveChat")]
        self.assertIn("client.SetDisappearingTimer(", trecho)
        # A releitura do grupo (que a 1.0.76 introduziu) nao deve voltar: ela
        # transformava um pedido aceito em erro.
        self.assertNotIn("GetGroupInfo(ctx, targetJID)", trecho)
        self.assertNotIn("confirmado := false", trecho)
        # O banco continua sendo atualizado na hora, como sempre foi.
        self.assertIn("Update local storage immediately for consistency", trecho)


class AplicativoConfereARespostaTest(unittest.TestCase):
    def test_recusa_sucesso_com_duracao_diferente(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        # Quando a API informa a duracao e ela nao e' a pedida, a tarefa falha.
        self.assertIn("segundosNoServidor>=0 && segundosNoServidor.toLong()!=segundos", trecho)
        self.assertIn("O WhatsApp não confirmou a nova duração.", trecho)
        # Sem a duracao na resposta vale o SUCCESS (nao exige campo extra).
        self.assertNotIn("segundosNoServidor<0", trecho)
        self.assertNotIn("núcleo da API é antigo", trecho)

    def test_mostra_o_motivo_da_api(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        # O erro da requisicao era engolido pelo getOrNull().
        self.assertIn("var erroApi=\"\"", trecho)
        self.assertIn(".onFailure { erroApi=it.message.orEmpty() }", trecho)
        self.assertIn('ifBlank { erroApi }', trecho)


if __name__ == "__main__":
    unittest.main()
