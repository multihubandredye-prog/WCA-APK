"""Quatro defeitos reais, cada um com a sua trava.

1) O texto das linhas do progresso chegava como "[contato, 3/262, Fulano, ok][1]".
2) A consulta de avatar so com contatos/grupos NAO entrava em TAREFAS SALVAS.
3) Fechar a aba (ou trocar de tela) apagava a janela de progresso; ao voltar, 0%.
4) A caixa do envio ocupava meia tela o tempo todo.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
TELA = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt").read_text(encoding="utf-8")
ARMAZEM = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/ArmazenamentoEnvios.kt").read_text(encoding="utf-8")
EXEC = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/ExecucaoTarefas.java").read_text(encoding="utf-8")
ALMOX = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/AlmoxarifadoProgresso.kt").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
CSS = (RAIZ / "tools/assets/avulso.css").read_text(encoding="utf-8")


class TextoDoProgresso(unittest.TestCase):
    def test_kotlin_indexa_a_lista_com_chaves(self):
        # "$p[1]" imprime a lista inteira; "${p[1]}" pega a posicao.
        trecho = TELA[TELA.index("consultaProgresso(1,"):]
        trecho = trecho[:200]
        self.assertIn("${p[1]}", trecho)
        self.assertNotIn('"$p[1]', trecho)

    def test_nenhum_outro_ponto_usa_a_forma_errada(self):
        import re
        ruins = re.findall(r'"\$[A-Za-z_]+\[', TELA)
        self.assertEqual([], ruins, "template Kotlin sem chaves nao indexa a lista")


class ConsultaEntraNoHistorico(unittest.TestCase):
    def test_armazenamento_nao_monta_acao_vazia(self):
        trecho = ARMAZEM[ARMAZEM.index("val semDestino ="):]
        trecho = trecho[:600]
        self.assertNotIn("ExecucaoTarefas.Acao(", trecho)

    def test_regra_de_destinatario_vem_do_tipo(self):
        self.assertIn("public static boolean semDestinatario(Tipo t)", EXEC)
        trecho = EXEC[EXEC.index("public static boolean semDestinatario"):]
        trecho = trecho[:600]
        for tipo in ("OBTER_AVATAR", "ADICIONAR_AVATAR_AGENDA", "REMOVER_AVATAR_AGENDA",
                     "APAGAR_STATUS", "STATUS_TEXTO"):
            self.assertIn("Tipo." + tipo, trecho)

    def test_consulta_sem_numero_continua_valida(self):
        trecho = EXEC[EXEC.index("case OBTER_AVATAR:"):]
        trecho = trecho[:700]
        self.assertIn("alvos.isEmpty()", trecho)


class ProgressoRetoma(unittest.TestCase):
    def test_android_guarda_o_que_a_tela_mostrou(self):
        self.assertIn("object AlmoxarifadoProgresso", ALMOX)
        self.assertIn("fun guardar(", ALMOX)
        self.assertIn("fun roteiro(", ALMOX)

    def test_toda_chamada_da_janela_passa_pelo_almoxarifado(self):
        self.assertIn("private fun jsProgresso(code: String)", TELA)
        for chamada in ("consultaProgresso(1,", "envioProgresso(", "envioOperacao(", "envioOperacaoFim("):
            self.assertIn("jsProgresso(\"" + chamada, TELA, chamada)

    def test_aba_pede_o_roteiro_ao_abrir(self):
        self.assertIn("if(window.AvulsoBridge&&typeof window.AvulsoBridge.retomarProgresso", EXTRA)
        self.assertIn('js("progressoRetomado(', TELA)

    def test_tela_reaplica_o_roteiro(self):
        trecho = EXTRA[EXTRA.index("function progressoRetomado("):]
        trecho = trecho[:1400]
        self.assertIn("chamadas.forEach", trecho)
        self.assertIn("progressoAtualizar()", trecho)


class CaixaDoEnvioRecolhida(unittest.TestCase):
    def test_resumo_mostra_os_dois_tempos(self):
        trecho = EXTRA[EXTRA.index("function desenharEnvio("):]
        trecho = trecho[:1200]
        self.assertIn("Pausa de ", trecho)
        self.assertIn("AV.envioAberto", trecho)

    def test_sem_botao_ver_progresso(self):
        # A janela se reabre sozinha; o botao era um terceiro caminho e saiu da aba.
        trecho = EXTRA[EXTRA.index("function desenharEnvio("):]
        trecho = trecho[:3200]
        self.assertNotIn("VER PROGRESSO", trecho)
        self.assertNotIn("reabrirProgresso()", trecho)

    def test_progresso_ainda_reabre_sozinho(self):
        # Tirar o botao nao pode tirar a retomada: quem reabre e a ponte do Android.
        self.assertIn("function progressoRetomado(json)", EXTRA)
        self.assertIn("retomarProgresso", TELA)
        self.assertNotIn("reabrirProgresso", EXTRA)

    def test_handler_nao_vai_como_texto_do_botao(self):
        # el(tag, texto, classe): o handler vai em onclick
        trecho = EXTRA[EXTRA.index("function desenharEnvio("):]
        trecho = trecho[:600]
        self.assertIn("cab.onclick=", trecho)
        self.assertNotIn("el('button',()=>", trecho)

    def test_rotulo_da_tarefa_nao_quebra_no_meio(self):
        trecho = CSS[CSS.index(".progresso-titulo{"):]
        trecho = trecho[:500]
        self.assertNotIn("overflow-wrap:anywhere", trecho)


if __name__ == "__main__":
    unittest.main()
