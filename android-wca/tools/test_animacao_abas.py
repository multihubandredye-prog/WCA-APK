"""Efeito dominó nas abas do topo (INSTALAÇÃO, CONEXÕES, PERFIS, ENVIOS, RECEBIMENTOS).

O pedido: uma animação "de dominó" nas abas, sem mudar o visual parado e podendo ser
desligada junto com as outras animações do app.
"""
import pathlib
import re
import unittest

import colorsys

RAIZ = pathlib.Path(__file__).resolve().parents[1]
BASE = RAIZ / "app/src/main/java/com/wca/independente"
ANIMACAO = (BASE / "AnimacaoAbas.kt").read_text(encoding="utf-8")
PRINCIPAL = (BASE / "MainActivity.kt").read_text(encoding="utf-8")
IDIOMA = (BASE / "IdiomaWca.kt").read_text(encoding="utf-8")


def _amarelo(argb: int) -> bool:
    """Verdadeiro quando o tom pende para o amarelo (matiz 30..75, saturacao alta)."""
    r, g, b = (argb >> 16 & 0xFF) / 255, (argb >> 8 & 0xFF) / 255, argb & 0xFF
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    return 30 <= h * 360 <= 75 and s > .35 and v > .25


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

    def test_cor_do_fundo_acompanha_a_animacao(self):
        # Relato 18:00 -- a peca se movia, mas o fundo ficava parado. O mesmo valor
        # de brilho que desenha a faixa agora tinge o GradientDrawable inteiro.
        self.assertIn("fun usarFundo(novo: GradientDrawable, cor: Int)", ANIMACAO)
        self.assertIn("fundo?.setColor(avaliador.evaluate(brilho, corRepouso, COR_DO_BRILHO) as Int)", ANIMACAO)
        # A cor de repouso e a mesma que o botao tem parado (a do tema), nao um tom fixo.
        self.assertIn("b.usarFundo(fundoAba(i == indice), if (i == indice) fundoAtivo else fundoInativo)", ANIMACAO)
        # O brilho apaga em rampa: o corte seco fazia o fundo pular de dourado para verde.
        self.assertIn("ValueAnimator.ofFloat(inicio, 0f)", ANIMACAO)
        # 1.0.75: nada de amarelo. Pico do brilho e faixa ficam no petroleo do projeto
        # (mesmo matiz do repouso), nunca num tom de amarelo.
        self.assertIn("val COR_DO_BRILHO = 0xff1f5b6b.toInt()", ANIMACAO)
        self.assertIn("const val COR_DA_FAIXA = 0x9fe3f2", ANIMACAO)
        self.assertIn("or COR_DA_FAIXA", ANIMACAO)
        self.assertIn("b.brilho = it.animatedValue as Float", ANIMACAO)
        # As cores de fundo passam pela MainActivity ate a animacao.
        self.assertIn("fundoAbaAtiva, fundoAbaComum", PRINCIPAL)

    def test_cinco_abas_usam_a_classe_nova(self):
        self.assertEqual(PRINCIPAL.count("AbaAnimada(this)"), 5)
        self.assertIn("AnimacaoAbas(this, listOf(installTab,connectTab,tasksTab,enviosTab,receiverTab)", PRINCIPAL)
        # O toque anima antes de abrir/fechar a tela de cada aba.
        for i in range(5):
            self.assertIn(f"toqueDaAba({i})", PRINCIPAL)
        self.assertIn("abas.toque(index)", PRINCIPAL)
        # O dominó não passa só ao abrir/voltar: repete a cada 1 s enquanto o app
        # estiver na frente, e para quando a tela sai (onPause).
        self.assertIn("abas.onda()", PRINCIPAL)
        self.assertIn("abas.pronta()", PRINCIPAL)
        self.assertIn("abas.repousar()", PRINCIPAL)
        self.assertIn("abas.estabilizar()", PRINCIPAL)
        self.assertIn("INTERVALO_DOMINO_MS = 1000L", PRINCIPAL)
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
        # O brilho termina em rampa (ValueAnimator ate 0f), nao em corte seco.
        self.assertIn("if (b.brilho <= 0f) return@postDelayed", trecho[:400])
        self.assertIn("ValueAnimator.ofFloat(inicio, 0f)", trecho[:700])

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

    def test_cartao_nao_corta_a_aba_em_linha_reta(self):
        """O cartão recorta na silhueta arredondada, não no retângulo.

        Print da 1.0.35: durante a onda as cinco abas apareciam com a base
        cortada na MESMA linha reta (y=934 no aparelho). Era o recorte
        retangular do cartão: qualquer coisa que passasse um pixel da borda
        saía cortada a faca, e a quina arredondada era perdida.
        """
        cartao = (BASE / "CartaoAnimado.kt").read_text(encoding="utf-8")
        # 1. O recorte passa a ser pela forma do cartão.
        self.assertIn("clipToOutline = true", cartao)
        self.assertIn("setRoundRect(0, 0, view.width, view.height, raio)", cartao)
        # 2. O recorte é reaplicado quando o tamanho muda.
        self.assertIn("invalidateOutline()", cartao)
        # 3. Nada de recorte retangular cortando os filhos.
        self.assertIn("clipChildren = false", cartao)
        # 4. O painel de conteúdo não sobe mais contra o dominó das abas.
        self.assertNotIn("activePanel.translationY=8f*resources.displayMetrics.density", PRINCIPAL)
        self.assertIn("activePanel.translationY=0f", PRINCIPAL)

    def test_sem_camada_extra_na_fileira(self):
        """O brilho vive dentro do proprio Button: nada de ViewGroup por cima das abas.

        Uma camada transparente por cima interceptava o toque das abas.
        """
        self.assertNotIn("addView(camada", ANIMACAO)
        self.assertIn("private val botoes: List<AbaAnimada>", ANIMACAO)

    def test_nenhuma_cor_da_animacao_e_amarela(self):
        """Relato 1.0.74: o fundo dourado parecia "amarelo tosco".

        A escolha do usuario (1.0.75) e' o petroleo do projeto. Este teste le as
        cores REAIS do codigo, entao voltar o dourado quebra a suite.
        """
        cores = [int(v, 16) for v in re.findall(r"0xff([0-9a-fA-F]{6})\.toInt\(\)", ANIMACAO)]
        cores += [int(v, 16) for v in re.findall(r"or 0x([0-9a-fA-F]{6})", ANIMACAO)]
        cores += [int(v, 16) for v in re.findall(r"const val \w+ = 0x([0-9a-fA-F]{6})", ANIMACAO)]
        self.assertGreaterEqual(len(cores), 4, cores)
        for cor in cores:
            self.assertFalse(_amarelo(cor), f"cor amarela na animacao: #{cor:06x}")
        # As duas cores de repouso tambem vem da MainActivity.
        for hexa in ("0xff0e2a33", "0xff0a1a22"):
            self.assertIn(hexa, PRINCIPAL)
            self.assertFalse(_amarelo(int(hexa[4:], 16)))


if __name__ == "__main__":
    unittest.main()
