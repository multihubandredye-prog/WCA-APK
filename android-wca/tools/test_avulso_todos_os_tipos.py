"""Regressão dev140: link e localização falhavam no envio ("Tarefa de texto
incompleta" / "Tarefa de texto inválida").

O MotorFluxo só aceita tarefaTexto em TEXTO e em mídia. Localização não tem
mensagem (o texto chegava vazio e reprovava) e link tem campo próprio.
"""
import pathlib, unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/wca/independente/tarefas"

class TiposDeTarefa(unittest.TestCase):
    def setUp(self):
        self.fonte = (RAIZ / "ExecutorAvulso.kt").read_text(encoding="utf-8")
        self.trecho = self.fonte[self.fonte.index("fun paraMotor"):self.fonte.index("fun lerAcao")]

    def test_link_e_localizacao_sem_tarefaTexto(self):
        self.assertRegex(
            self.trecho,
            r"LINK \|\| acao\.tipo==ExecucaoTarefas\.Tipo\.LOCALIZACAO\) \{\s*return MotorFluxo\.Acao\([^)]*null",
        )

    def test_localizacao_nao_cai_no_ramo_de_texto(self):
        # o ramo que monta TarefaTexto não pode incluir LOCALIZACAO nem LINK
        ramo = self.trecho[self.trecho.index("Tipo.TEXTO) {"):]
        ramo = ramo[:ramo.index("}")]
        self.assertNotIn("LOCALIZACAO", ramo)
        self.assertNotIn("LINK", ramo)

    def test_doze_tipos_mapeados(self):
        for tipo in ("TEXTO", "IMAGEM", "AUDIO", "VIDEO", "DOCUMENTO", "ENQUETE",
                     "LINK", "LOCALIZACAO", "APAGAR", "APAGAR_STATUS", "APAGAR_STATUS_ID"):
            self.assertIn(f"ExecucaoTarefas.Tipo.{tipo} -> MotorFluxo.TipoAcao", self.fonte)

    def test_painel_recebe_o_tipo(self):
        tela = (RAIZ / "TelaEnvioAvulso.kt").read_text(encoding="utf-8")
        self.assertIn("envioProgresso($i,$porDestino", tela)
        self.assertIn("acao.tipo.name", tela)
        self.assertIn("envioOperacao(${JSONObject.quote(chave)}", tela)

if __name__ == "__main__":
    unittest.main()
