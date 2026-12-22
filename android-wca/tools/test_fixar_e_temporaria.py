"""Tarefas 047 (fixar conversa) e 048 (mensagens temporárias).

Pedido do usuário: "adicionar essas duas tarefas" (projeto Tasker id:3129).
As duas agem nas conversas escolhidas, sem enviar nada, com os endpoints que a
API já expõe: POST /chat/{jid}/pin e POST /chat/{jid}/disappearing.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
MOTOR = (TAREFAS / "MotorFluxo.java").read_text(encoding="utf-8")
EXECUCAO = (TAREFAS / "ExecucaoTarefas.java").read_text(encoding="utf-8")
DESPACHANTE = (TAREFAS / "DespachanteFluxos.kt").read_text(encoding="utf-8")
ARMAZENAMENTO = (TAREFAS / "ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
LEITOR = (TAREFAS / "LeitorFluxos.kt").read_text(encoding="utf-8")
AVULSO = (TAREFAS / "ExecutorAvulso.kt").read_text(encoding="utf-8")
EDITOR = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")


class MotorTest(unittest.TestCase):
    def test_tipos_existem(self):
        for tipo in ("FIXAR_CONVERSA", "MENSAGEM_TEMPORARIA"):
            self.assertIn(tipo, MOTOR)
            self.assertIn(tipo, EXECUCAO)

    def test_validacao_do_valor(self):
        # Fixar aceita 1/0; temporaria aceita os valores que a API documenta.
        self.assertIn('throw new IllegalArgumentException("Escolha fixar ou desafixar a conversa")', MOTOR)
        for segundos in ("86400", "604800", "7776000"):
            self.assertIn(f'content.equals("{segundos}")', MOTOR)

    def test_nao_sao_tarefas_de_envio(self):
        # Sem destinatario: a acao roda como consulta, nao cria reserva de envio.
        self.assertIn("public boolean mexeEmConversa()", MOTOR)
        self.assertIn("mexeEmConversa()", EXECUCAO)
        self.assertIn("|| mexeEmConversa()", MOTOR)


class DespachanteTest(unittest.TestCase):
    def test_endpoints_da_api(self):
        self.assertIn('"/pin"', DESPACHANTE)
        self.assertIn('"/disappearing"', DESPACHANTE)
        self.assertIn('put("pinned",pin)', DESPACHANTE)
        self.assertIn('put("timer_seconds",segundos)', DESPACHANTE)

    def test_uma_chamada_por_contato_ou_grupo(self):
        # O progresso mostra uma linha por alvo, como no marcar como lida.
        self.assertIn('aoMudar("contato|${indice+1}/${targets.size}|$target|processando")', DESPACHANTE)

    def test_valores_aceitos(self):
        self.assertIn("segundos==86400L", DESPACHANTE)
        self.assertIn("segundos==604800L", DESPACHANTE)
        self.assertIn("segundos==7776000L", DESPACHANTE)


class ArmazenamentoELeitorTest(unittest.TestCase):
    def test_salva_e_le_os_alvos(self):
        self.assertIn("MotorFluxo.TipoAcao.FIXAR_CONVERSA || tipoAcao == MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA", ARMAZENAMENTO)
        # Sem entrar na lista de acoes executaveis o perfil era ignorado no disparo.
        self.assertIn("MotorFluxo.TipoAcao.FIXAR_CONVERSA", LEITOR)
        self.assertIn("MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA", LEITOR)

    def test_avulso_converte_o_tipo(self):
        self.assertIn("ExecucaoTarefas.Tipo.FIXAR_CONVERSA -> MotorFluxo.TipoAcao.FIXAR_CONVERSA", AVULSO)
        self.assertIn("ExecucaoTarefas.Tipo.MENSAGEM_TEMPORARIA -> MotorFluxo.TipoAcao.MENSAGEM_TEMPORARIA", AVULSO)


class EditorTest(unittest.TestCase):
    def test_aparecem_no_seletor(self):
        self.assertIn("option('Fixar conversa','pin','FIXAR_CONVERSA'", EDITOR)
        self.assertIn("option('Mensagens temporárias','clock','MENSAGEM_TEMPORARIA'", EDITOR)

    def test_painel_tem_as_opcoes(self):
        for texto in ("Fixar no topo", "Desafixar", "Desativado", "24 horas", "7 dias", "90 dias"):
            self.assertIn(texto, EDITOR)

    def test_nao_pede_identificador_de_mensagem(self):
        # A tarefa de marcar como lida pergunta o identificador; estas nao.
        self.assertIn("if(a.type==='FIXAR_CONVERSA'||a.type==='MENSAGEM_TEMPORARIA'){", EDITOR)


if __name__ == "__main__":
    unittest.main()
