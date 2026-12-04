"""Tarefas salvas: o envio fica guardado em arquivo próprio e pode ser recarregado.
Nada disso pode encostar em perfis/fluxos."""
import pathlib, unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/wca/independente/tarefas"

class EnviosSalvos(unittest.TestCase):
    def setUp(self):
        self.fonte = (RAIZ / "ArmazenamentoEnvios.kt").read_text(encoding="utf-8")
        self.tela = (RAIZ / "TelaEnvioAvulso.kt").read_text(encoding="utf-8")

    def test_arquivo_separado_dos_perfis(self):
        self.assertIn('"envios.json"', self.fonte)
        self.assertNotIn("fluxos.json", self.fonte)

    def test_grava_de_forma_atomica(self):
        self.assertIn("AtomicFile", self.fonte)
        self.assertIn("finishWrite", self.fonte)

    def test_limita_quantidade(self):
        self.assertIn("MAX_ENVIOS", self.fonte)
        self.assertIn("40", self.fonte)

    def test_ponte_expoe_salvar_listar_apagar(self):
        for nome in ("salvarEnvio", "listarEnvios", "apagarEnvio"):
            self.assertIn(nome, self.tela)

    def test_nao_salva_envio_sem_destino(self):
        self.assertIn('"Envio sem destinatários."', self.fonte)
        self.assertIn('"Envio sem tarefas."', self.fonte)

if __name__ == "__main__":
    unittest.main()
