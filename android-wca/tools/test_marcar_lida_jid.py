"""1.0.62: "Marcar como lida" recusava um grupo normal com "Contato ou grupo inválido".

Relato (07/12/2026, prints 15:22): o perfil "Marcar como Lido" foi salvo com o grupo
`120363413254799783@g.us` escolhido pelo seletor — um grupo comum da conta — e a tela
mostrou "Contato ou grupo inválido".

Causa: na regra escrita em JavaScript a barra do escape saiu DUPLICADA
(`@g\\\\.us` no arquivo, em vez de `@g\\.us`). Na página, `\\\\.` é "barra invertida
seguida de qualquer caractere": o teste passa a exigir literalmente
`120363413254799783@g\Qus`, que nenhum JID de grupo tem. A regra Kotlin do mesmo
trecho estava certa, mas o Android só é chamado depois de a tela validar.

Garantias:
  1. a regra do editor aceita grupos reais (com e sem hífen), contatos, LID e @broadcast;
  2. o arquivo NÃO volta a ter `\\\\.` em literal de regex (JS nem Kotlin);
  3. o aviso de erro diz QUAL valor foi recusado;
  4. o despachante não tenta reescrever um JID @broadcast.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
AVULSA = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
ARMAZEM = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
DESPACHO = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/DespachanteFluxos.kt").read_text(encoding="utf-8")


def regra_ruimLida(texto):
    """A linha que decide se o alvo de "marcar como lida" é válido."""
    ini = texto.index("const ruimLida=")
    return texto[ini:texto.index("\n", ini)]


class AlvosDaTarefa(unittest.TestCase):
    def test_grupo_real_passa(self):
        regra = regra_ruimLida(EDITOR)
        # `[.]` no lugar de `\.` para não depender do escape no proprio teste.
        self.assertIn("@g[.]us$", regra)
        # e a regra do grupo aceita o formato com hífen (grupos antigos)
        self.assertIn("[0-9]{1,20})?@g[.]us", regra)
        self.assertNotIn("\\\\.", regra)

    def test_arquivo_nao_tem_escape_duplicado(self):
        # Regressao: `\\\\.` dentro de literal de regex exige uma barra literal.
        for nome, texto in (("tarefas-editor.html", EDITOR), ("tarefas-avulsas.html", AVULSA)):
            for m in re.finditer(r"/[^/\n]*\\\\\.[^/\n]*/[gimsuy]*", texto):
                self.fail(f"{nome}: escape duplicado em regex -> {m.group(0)[:120]}")

    def test_kotlin_tambem_sem_escape_duplicado(self):
        for m in re.finditer(r'Regex\("[^"]*\\\\\\\\\.[^"]*"\)', ARMAZEM):
            self.fail(f"ArmazenamentoFluxos.kt: escape duplicado -> {m.group(0)[:120]}")

    def test_aviso_diz_qual_valor(self):
        trecho = EDITOR[EDITOR.index("const ruimLida="):]
        trecho = trecho[:trecho.index("}\n", trecho.index("if(ruimLida)"))]
        self.assertIn("Contato ou grupo inválido.", trecho)
        self.assertIn("String(ruimLida)", trecho)
        # o valor tambem sobe do Android, que valida antes de executar
        self.assertIn('"Contato ou grupo inválido: " + (invalidoLida ?: "").take(60)', ARMAZEM)

    def test_aceita_broadcast_sem_reescrever(self):
        # @broadcast e' o sufixo do proprio status do numero: nao pode virar
        # "@s.whatsapp.net" nem ser recusado.
        self.assertIn("[0-9]{5,20}@broadcast", regra_ruimLida(EDITOR))
        self.assertIn("v.matches(Regex(\"[0-9]{5,20}@broadcast\")) -> v", DESPACHO)
        self.assertIn("@broadcast", ARMAZEM)

    def test_aba_avulsa_usa_a_mesma_regra(self):
        # A aba ENVIOS nasce do editor; as duas telas precisam concordar.
        self.assertEqual(regra_ruimLida(EDITOR), regra_ruimLida(AVULSA))


if __name__ == "__main__":
    unittest.main()


class ExecucaoDaTarefa(unittest.TestCase):
    """O perfil so' roda se a tarefa estiver na lista de acoes executaveis."""

    def test_textoSomente_inclui_marcar_como_lida(self):
        leitor = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/LeitorFluxos.kt").read_text(encoding="utf-8")
        inicio = leitor.index("fun textoSomente()")
        lista = leitor[inicio:leitor.index("if (fluxo.tipoGatilho==MotorFluxo.TipoEvento.HORARIO)", inicio)]
        self.assertIn("TipoAcao.MARCAR_LIDA", lista,
                      "sem isso o perfil com a tarefa e' ignorado no disparo, sem aviso")

    def test_leitor_passa_os_alvos_para_o_motor(self):
        leitor = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/LeitorFluxos.kt").read_text(encoding="utf-8")
        # Sem alvos, o MotorFluxo recusa a acao com "Escolha ao menos um contato ou grupo"
        # mesmo com o grupo escolhido na tela.
        self.assertIn('private fun lerAlvos(a: JSONObject)', leitor)
        self.assertEqual(leitor.count("lerAlvos(copia)"), 2, "as duas construcoes de Acao precisam passar os alvos")

    def test_motor_tem_ramo_proprio(self):
        motor = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/MotorFluxo.java").read_text(encoding="utf-8")
        trecho = motor[motor.index("tipo == TipoAcao.MARCAR_LIDA"):]
        self.assertIn("Escolha ao menos um contato ou grupo", trecho)
