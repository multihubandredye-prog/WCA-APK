"""031/029: a janela de progresso da consulta.

Dois defeitos reais que voltavam a aparecer:
1) o Android manda a fase com a chave 'consulta' (envioFase) e os contatos eram
   desenhados com a chave '1' (consultaProgresso) -> DOIS blocos da mesma tarefa
   e o percentual parado;
2) o total do painel era o que ja tinha chegado, e o percentual ficava em 0%
   quando a consulta tinha centenas de contatos.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
AVULSA = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")


class UmBlocoPorConsulta(unittest.TestCase):
    def test_progresso_da_consulta_usa_a_mesma_chave_do_android(self):
        trecho = EXTRA[EXTRA.index("function consultaProgresso("):]
        trecho = trecho[:1400]
        self.assertIn("blocoTarefa('consulta',", trecho,
                      "a fase vem como 'consulta' (envioFase); a chave 1 criava outro bloco")

    def test_blocos_sao_contados_por_chave(self):
        trecho = EXTRA[EXTRA.index("function blocoTarefa("):]
        trecho = trecho[:700]
        self.assertIn("String(x.dataset.chave)===String(chave)", trecho)

    def test_enviofase_da_consulta_cria_o_mesmo_bloco(self):
        kotlin = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt").read_text(encoding="utf-8")
        self.assertIn("envioFase(0,", kotlin)
        self.assertIn('"consulta"', kotlin)


class PercentualNaoTravaEmZero(unittest.TestCase):
    def test_total_vem_da_posicao_mandada_pelo_android(self):
        trecho = EXTRA[EXTRA.index("function consultaProgresso("):]
        trecho = trecho[:1400]
        self.assertIn(r"/^(\d+)\/(\d+) · (.*)$/", trecho,
                      "o Android manda '12/340 · Nome': esse total e o do painel")

    def test_pct_minimo_de_um_por_cento_quando_ja_andou(self):
        trecho = EXTRA[EXTRA.index("function progressoAtualizar("):]
        trecho = trecho[:500]
        self.assertIn("if(feitas>0&&pct===0)pct=1", trecho)

    def test_consulta_nova_zera_o_painel(self):
        trecho = EXTRA[EXTRA.index("if(soConsulta){"):]
        trecho = trecho[:1100]
        self.assertIn("AV.painelOps=0", trecho)
        self.assertIn("AV.consultaOps=new Set()", trecho)
        self.assertIn("AV.consultaProgresso=null", trecho)
        self.assertIn("ops.replaceChildren()", trecho)

    def test_resumo_diz_consultando(self):
        trecho = EXTRA[EXTRA.index("function progressoAtualizar("):]
        trecho = trecho[:600]
        self.assertIn("AV.emConsulta?'Consultando…':'Enviando…'", trecho)


if __name__ == "__main__":
    unittest.main()
