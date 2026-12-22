"""Regressão dev141: "localização atual" era recusada com
"Localização atual não resolvida."

O DespachanteFluxos.montar só aceita coordenadas prontas e recusa loc.atual.
Quem resolve é DespachanteFluxos.enviar — mas a aba avulsa chama montar direto,
então ninguém resolvia a posição do aparelho.
"""
import pathlib, unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/wca/independente/tarefas"

class LocalizacaoAvulsa(unittest.TestCase):
    def setUp(self):
        self.executor = (RAIZ / "ExecutorAvulso.kt").read_text(encoding="utf-8")
        self.despachante = (RAIZ / "DespachanteFluxos.kt").read_text(encoding="utf-8")

    def test_montar_continua_exigindo_coordenada(self):
        self.assertIn('require(!loc.current) { "Localização atual não resolvida." }', self.despachante)

    def test_executor_resolve_antes_de_montar(self):
        trecho = self.executor
        self.assertIn("LocalizacaoDispositivo.obter(c)", trecho,
                      "o executor avulso precisa resolver a localização atual")
        # a resolução tem de vir antes do montar
        i_obter = trecho.index("LocalizacaoDispositivo.obter(c)")
        i_montar = trecho.index("DespachanteFluxos.montar(c, chat, efetivo)")
        self.assertLess(i_obter, i_montar, "resolver precisa acontecer antes de montar")
        self.assertIn("TarefaLocalizacao.fixa(lat,lon)", trecho)

    def test_avisa_permissao_e_gps(self):
        self.assertIn("Ative a permissão de localização para o WCA", self.executor)
        self.assertIn("Ative a localização do aparelho", self.executor)

    def test_monta_com_a_acao_resolvida(self):
        self.assertIn("DespachanteFluxos.montar(c, chat, efetivo)", self.executor)

if __name__ == "__main__":
    unittest.main()
