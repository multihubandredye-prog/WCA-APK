"""Efeito dominó nas abas do topo (INSTALAÇÃO, CONEXÕES, PERFIS, ENVIOS, RECEBIMENTOS).

O pedido: uma animação "de dominó" nas abas, sem mudar o visual parado e podendo ser
desligada junto com as outras animações do app.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
BASE = RAIZ / "app/src/main/java/com/wca/independente"
ANIMACAO = (BASE / "AnimacaoAbas.kt").read_text(encoding="utf-8")
PRINCIPAL = (BASE / "MainActivity.kt").read_text(encoding="utf-8")
IDIOMA = (BASE / "IdiomaWca.kt").read_text(encoding="utf-8")


class AnimacaoAbasTest(unittest.TestCase):
    def test_aba_animada_desenha_o_brilho(self):
        # Button com uma faixa clara por cima: o resto do desenho continua o do tema.
        self.assertIn("class AbaAnimada", ANIMACAO)
        self.assertIn("override fun onDraw(canvas: Canvas)", ANIMACAO)
        self.assertIn("LinearGradient", ANIMACAO)
        self.assertIn("stateListAnimator = null", ANIMACAO)
        self.assertIn("var brilho: Float", ANIMACAO)

    def test_efeito_tem_onda_toque_e_repouso(self):
        self.assertIn("class AnimacaoAbas(", ANIMACAO)
        for pedaco in ("fun onda(", "fun toque(", "fun definirAtiva(", "fun repousar(", "fun parar("):
            self.assertIn(pedaco, ANIMACAO)
        # A onda sai em sequencia (dominó), nao tudo de uma vez.
        self.assertIn("posicao * 55L", ANIMACAO)
        self.assertIn("posicao * 45L", ANIMACAO)
        # Ordem do toque: da aba escolhida para as pontas.
        self.assertIn("sortedBy { abs(it - indice) }", ANIMACAO)

    def test_desligada_nas_configuracoes(self):
        # Mesmo interruptor de "Animação ao abrir e fechar janelas".
        self.assertIn("IdiomaWca.animacoes(activity)", ANIMACAO)
        self.assertIn("if (!ligada()) return", ANIMACAO)
        # Sem animacao, o texto assume a cor final na hora (visual de antes).
        self.assertIn("if (!ligada()) b.setTextColor", ANIMACAO)

    def test_cinco_abas_usam_a_classe_nova(self):
        self.assertEqual(PRINCIPAL.count("AbaAnimada(this)"), 5)
        self.assertIn("AnimacaoAbas(this, listOf(installTab,connectTab,tasksTab,enviosTab,receiverTab)", PRINCIPAL)
        # O toque anima antes de abrir/fechar a tela de cada aba.
        for i in range(5):
            self.assertIn(f"toqueDaAba({i})", PRINCIPAL)
        self.assertIn("abas.toque(index)", PRINCIPAL)
        # O dominó não passa só ao abrir/voltar: repete a cada 5 s enquanto o app
        # estiver na frente, e para quando a tela sai (onPause).
        self.assertIn("abas.onda()", PRINCIPAL)
        self.assertIn("abas.pronta()", PRINCIPAL)
        self.assertIn("abas.repousar()", PRINCIPAL)
        self.assertIn("abas.estabilizar()", PRINCIPAL)
        self.assertIn("INTERVALO_DOMINO_MS = 2000L", PRINCIPAL)
        self.assertIn("postDelayed(ondaPeriodica, INTERVALO_DOMINO_MS)", PRINCIPAL)
        self.assertIn("removeCallbacks(ondaPeriodica)", PRINCIPAL)
        # repetir a onda a cada volta ao app ficaria duplicado com o ciclo
        self.assertNotIn("animacaoAbas?.onda(daDireita = true)", PRINCIPAL)

    def test_servico_de_animacao_existe_no_catalogo(self):
        # A opcao de desligar ja existia; o dominó usa a mesma chave.
        self.assertIn('getBoolean("animacoes_janelas", true)', IDIOMA)

    def test_brilho_some_sozinho(self):
        """O brilho precisa terminar: sem isso a aba ficaria clara para sempre."""
        self.assertIn("private fun desvanecerBrilho(", ANIMACAO)
        trecho = ANIMACAO[ANIMACAO.index("private fun desvanecerBrilho("):]
        self.assertIn("b.brilho = 0f", trecho[:300])

    def test_peca_nao_sai_da_folga_reservada(self):
        """A aba nunca desce além do espaço vazio reservado para o dominó.

        O cartão recorta os filhos (é assim que a borda arredondada funciona) e o
        painel de conteúdo é desenhado DEPOIS da fileira. Com o limite antigo
        (metade da altura da peça, ~27 dp) a aba atravessava a margem e sumia um
        pedaço atrás do conteúdo no meio do movimento — o print de 1.0.34 pegou
        exatamente esse quadro.
        """
        # 1. Existe uma folga única, declarada na escala do app.
        escala = (BASE / "EscalaTela.kt").read_text(encoding="utf-8")
        self.assertIn("const val FOLGA_DOMINO_DP", escala)
        # 2. O motor usa essa folga e NUNCA limita por metade da altura.
        self.assertIn("EscalaTela.FOLGA_DOMINO_DP * density", ANIMACAO)
        self.assertIn("coerceIn(0f, folga)", ANIMACAO)
        self.assertNotIn("b.height * .5f", ANIMACAO)
        # 3. Todo deslocamento nasce dentro da folga (onda e toque).
        self.assertNotIn("deslocamentoY[i] = 4f * density", ANIMACAO)
        self.assertNotIn("deslocamentoY[i] = 2.5f * density", ANIMACAO)
        self.assertIn("deslocamentoY[i] = folga", ANIMACAO)
        # 4. A fileira reserva a mesma folga em cima e embaixo, então o
        #    deslocamento acontece em espaço vazio e não sobre o conteúdo.
        self.assertIn("EscalaTela.U(this, EscalaTela.FOLGA_DOMINO_DP)", PRINCIPAL)
        trecho = PRINCIPAL[PRINCIPAL.index("val folgaAbas"):]
        self.assertIn("topMargin = (12*headerDensity).toInt() + folgaAbas", trecho[:600])
        self.assertIn("bottomMargin = (16*headerDensity).toInt() + folgaAbas", trecho[:600])

    def test_sem_camada_extra_na_fileira(self):
        """O brilho vive dentro do proprio Button: nada de ViewGroup por cima das abas.

        Uma camada transparente por cima interceptava o toque das abas.
        """
        self.assertNotIn("addView(camada", ANIMACAO)
        self.assertIn("private val botoes: List<AbaAnimada>", ANIMACAO)


if __name__ == "__main__":
    unittest.main()
