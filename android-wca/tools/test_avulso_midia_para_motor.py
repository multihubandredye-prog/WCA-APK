"""Regressão dev135: imagem/vídeo/áudio/arquivo avulsos chegavam ao envio como
'Imagem inválida'. O paraMotor passava tarefaTexto=null, e o MotorFluxo exige
tarefaTexto para todo tipo de mídia."""
import pathlib, re, unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/wca/independente/tarefas"

class ParaMotorMidia(unittest.TestCase):
    def setUp(self):
        self.fonte = (RAIZ / "ExecutorAvulso.kt").read_text(encoding="utf-8")
        self.motor = (RAIZ / "MotorFluxo.java").read_text(encoding="utf-8")

    def test_mensagem_da_midia_e_o_token(self):
        # O motor amarra tarefaTexto.mensagem == Acao.conteudo, e em midia o
        # conteudo e o token do arquivo. A legenda vai em Acao.legenda.
        trecho = self.fonte[self.fonte.index("fun paraMotor"):]
        trecho = trecho[:trecho.index("fun lerAcao")]
        self.assertIn("acao.conteudo, acao.encaminhada", trecho,
                      "tarefaTexto da mídia deve usar o token (acao.conteudo)")
        self.assertNotIn("acao.legenda.ifBlank", trecho)

    def test_midia_recebe_tarefaTexto(self):
        # o envio de mídia não pode passar null como tarefaTexto
        trecho = self.fonte[self.fonte.index("fun paraMotor"):]
        trecho = trecho[:trecho.index("fun lerAcao")]
        self.assertIn("tarefaMidia", trecho, "paraMotor voltou a passar null em mídia")
        self.assertRegex(trecho, r"TarefaTexto\(TarefaTexto\.Destino\.CONVERSA_DO_EVENTO")

    def test_motor_continua_exigindo_tarefaTexto(self):
        # se o motor for afrouxado um dia, este teste avisa que a regra mudou
        self.assertIn('throw new IllegalArgumentException("Imagem inválida")', self.motor)

    def test_quatro_tipos_cobertos(self):
        trecho = self.fonte[self.fonte.index("fun paraMotor"):]
        for tipo in ("IMAGEM", "VIDEO", "AUDIO", "DOCUMENTO"):
            self.assertIn(f"ExecucaoTarefas.Tipo.{tipo}", trecho)

    def test_documento_nao_usa_prefixo_document(self):
        fonte = (RAIZ / "ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
        # ignora comentários: o que importa é não haver a checagem no código
        codigo = "\n".join(l for l in fonte.splitlines() if not l.strip().startswith("//"))
        self.assertNotIn('startsWith("document/")', codigo)
        self.assertIn("application/pdf", codigo)

if __name__ == "__main__":
    unittest.main()
