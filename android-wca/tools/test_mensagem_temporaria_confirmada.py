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


class ApiConfirmaNoServidorTest(unittest.TestCase):
    def test_le_o_estado_do_grupo_depois_de_enviar(self):
        trecho = API[API.index("func (service serviceChat) SetDisappearingTimer"):]
        trecho = trecho[:trecho.index("func (service serviceChat) ArchiveChat")]
        # Enviou e DEPOIS conferiu: as duas coisas no mesmo metodo, nesta ordem.
        self.assertIn("client.SetDisappearingTimer(", trecho)
        self.assertIn("client.GetGroupInfo(ctx, targetJID)", trecho)
        self.assertLess(trecho.index("client.SetDisappearingTimer("),
                        trecho.index("client.GetGroupInfo(ctx, targetJID)"))
        # A comparacao e' com a duracao pedida, nao com "sem erro".
        self.assertIn("uint32(info.GroupEphemeral.DisappearingTimer) == request.TimerSeconds", trecho)

    def test_falha_de_confirmacao_nao_responde_sucesso(self):
        trecho = API[API.index("func (service serviceChat) SetDisappearingTimer"):]
        trecho = trecho[:trecho.index("func (service serviceChat) ArchiveChat")]
        self.assertIn("WhatsApp não ativou as mensagens temporárias neste grupo", trecho)
        self.assertIn("return response, pkgError.InternalServerError", trecho)

    def test_lista_local_so_muda_depois_da_confirmacao(self):
        trecho = API[API.index("func (service serviceChat) SetDisappearingTimer"):]
        trecho = trecho[:trecho.index("func (service serviceChat) ArchiveChat")]
        # A conversa guardada no banco (usada pela lista e pelo resumo) so' recebe o
        # timer novo quando o servidor confirmou -- senao o app "mentia" para si mesmo.
        self.assertIn("existingChat.EphemeralExpiration = request.TimerSeconds", trecho)
        self.assertIn("&& confirmado", trecho)


class AplicativoConfereARespostaTest(unittest.TestCase):
    def test_recusa_sucesso_sem_a_duracao_pedida(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        self.assertIn("val segundosNoServidor=", trecho)
        self.assertIn("segundosNoServidor.toLong()!=segundos", trecho)
        self.assertIn("O WhatsApp não confirmou a nova duração.", trecho)

    def test_mostra_o_motivo_da_api(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        # O erro da requisicao era engolido pelo getOrNull().
        self.assertIn("var erroApi=\"\"", trecho)
        self.assertIn(".onFailure { erroApi=it.message.orEmpty() }", trecho)
        self.assertIn('ifBlank { erroApi }', trecho)


class NucleoAntigoTest(unittest.TestCase):
    """Binario 1.3.50 nao devolve timer_seconds: o app nao pode fingir sucesso.

    O usuario testou o mesmo endpoint no Tasker contra um nucleo em que ele
    funciona. Antes de culpar a requisicao, o app precisa mostrar que o nucleo
    instalado nao confere nada -- e avisar em vez de dizer "enviado".
    """

    def test_sucesso_sem_duracao_vira_falha_explicada(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        self.assertIn("if (segundosNoServidor<0) {", trecho)
        self.assertIn("O núcleo da API é antigo (não confere o resultado). Reinstale o núcleo da API.", trecho)

    def test_guarda_o_que_foi_pedido_e_o_que_voltou(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun mensagemTemporaria"):]
        trecho = trecho[:trecho.index("private fun alterarNomeDoPerfil")]
        self.assertIn('put("jid",jid).put("timer_seconds",segundos).put("resposta",r)', trecho)
        self.assertIn('put("conferencia",conferidos)', trecho)


if __name__ == "__main__":
    unittest.main()
