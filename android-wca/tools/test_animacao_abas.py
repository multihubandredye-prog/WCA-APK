"""Animação das abas do topo — opção 4: mola só na troca de aba.

Histórico do pedido:

* 1.0.72–1.0.80: efeito de dominó (cascata ao abrir + repetição a cada 1 s).
* 07/12: o usuário recusou a cascata — "sai só a tocar ao trocar de aba anima".
  A onda de abertura e o ciclo de 1 s saíram; ficou a mola do indicador.

O que este teste protege a partir de agora:

1. Sem onda de abertura e sem repetição periódica (o motivo da recusa).
2. A troca de aba desliza o indicador com mola (420 ms, ~6% de excesso).
3. A barra não cobre o texto (fica nos 3 dp de baixo da peça, no overlay).
4. O visual parado é o do tema (petróleo de sempre, nada de amarelo).
5. Com "Animação ao abrir e fechar janelas" desligada, troca seca.
"""
import colorsys
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
BASE = RAIZ / "app/src/main/java/com/wca/independente"
ANIMACAO = (BASE / "AnimacaoAbas.kt").read_text(encoding="utf-8")
PRINCIPAL = (BASE / "MainActivity.kt").read_text(encoding="utf-8")
IDIOMA = (BASE / "IdiomaWca.kt").read_text(encoding="utf-8")


def _amarelo(argb: int) -> bool:
    """Verdadeiro quando o tom pende para o amarelo (matiz 30..75, saturação alta)."""
    r, g, b = (argb >> 16 & 0xFF) / 255, (argb >> 8 & 0xFF) / 255, argb & 0xFF
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    return 30 <= h * 360 <= 75 and s > .35 and v > .25


class AnimacaoAbasTest(unittest.TestCase):
    # ------------------------------------------------------------------ remoção
    def test_sem_onda_de_abertura(self):
        """A cascata de abertura saiu: abrir o app só mostra as abas paradas."""
        # A função continua existindo (a MainActivity ainda a conhece), mas é vazia.
        trecho = ANIMACAO[ANIMACAO.index("fun onda("):]
        corpo = trecho[: trecho.index("}")]
        self.assertIn("Intencionalmente vazio", corpo)
        self.assertNotIn("ValueAnimator", corpo)
        self.assertNotIn("postDelayed", corpo)
        # Nenhum agendamento de onda na abertura.
        self.assertNotIn("abas.onda()", PRINCIPAL)

    def test_sem_repeticao_periodica(self):
        """O ciclo de 1 s era o que mais incomodava; não pode voltar por descuido."""
        self.assertNotIn("INTERVALO_DOMINO_MS", PRINCIPAL)
        self.assertNotIn("ondaPeriodica", PRINCIPAL)
        self.assertNotIn("postDelayed(ondaPeriodica", PRINCIPAL)

    # ------------------------------------------------------------------- mola
    def test_mola_de_420ms_com_excesso_de_6_por_cento(self):
        self.assertIn("const val DURACAO_MOLA_MS = 420L", ANIMACAO)
        self.assertIn("const val EXCESSO_DA_MOLA = 1.06f", ANIMACAO)
        # A curva do Material expõe o excesso: pico ~6% acima de 1 e assenta no fim.
        self.assertIn("PathInterpolator(.34f, 1.56f, .64f, 1f)", ANIMACAO)
        # O destino final é exato (nada de vão sobrando depois da mola).
        self.assertIn("realce.x = inicio + (fim - inicio) * t", ANIMACAO)

    def test_indicador_e_barra_no_overlay(self):
        """View própria, desenhada no overlay: não ocupa espaço nem pega toque."""
        self.assertIn("val realce: View", ANIMACAO)
        self.assertIn("override fun onTouchEvent(event: android.view.MotionEvent) = false", ANIMACAO)
        # O tipo explícito resolve a sobrecarga add(View)/add(Drawable) do overlay.
        self.assertIn("val realce: View = animator.realce", PRINCIPAL)
        self.assertIn("tabs.overlay.add(realce)", PRINCIPAL)
        # Filho do LinearLayout viraria uma sexta coluna: nada de addView na fileira.
        self.assertNotIn("tabs.addView(abas.realce", PRINCIPAL)
        # A barra tem 3 dp e mora na base da peça (não cobre o rótulo).
        self.assertIn("private val alturaDaBarra", ANIMACAO)
        self.assertIn("target.top + target.height - alturaDaBarra", ANIMACAO)
        self.assertIn("target.top + target.height - alturaDaBarra", ANIMACAO)

    def test_um_unico_animador_do_pulso(self):
        """Regressão: o pulso já foi iniciado duas vezes e pulava no meio da troca."""
        self.assertEqual(ANIMACAO.count("pulso = ValueAnimator.ofFloat"), 1)
        self.assertNotIn("pulso.startDelay", ANIMACAO)

    def test_troca_de_aba_marca_a_nova(self):
        """Toque numa aba diferente dispara a mola e troca a cor na hora."""
        self.assertIn("fun definirAtiva(indice: Int, repetir: Boolean = true)", ANIMACAO)
        self.assertIn("if (anterior != active) moverRealce(anterior, active)", ANIMACAO)
        # Chamado pelo toque e pelo showTab (que roda logo depois do toque).
        self.assertIn("animator.toque(index)", PRINCIPAL)
        self.assertIn("animator.definirAtiva(abaPrincipal, repetir = false)", PRINCIPAL)
        # Durante a mola nada reposiciona a barra: o showTab vem no mesmo instante.
        self.assertIn("else if (repetir && animador == null) posicionarRealce(active)", ANIMACAO)

    # ---------------------------------------------------------------- desligável
    def test_desligada_nas_configuracoes(self):
        self.assertIn("IdiomaWca.animacoes(activity)", ANIMACAO)
        self.assertIn("if (!ligada()) { pintarSemAnimacao(); return }", ANIMACAO)
        # Sem animação a barra nem aparece: só o fundo cheio do botão.
        self.assertIn("realce.visibility = View.INVISIBLE", ANIMACAO)
        self.assertIn('getBoolean("animacoes_janelas", true)', IDIOMA)

    # ------------------------------------------------------------------- cores
    def test_cores_das_abas_sao_as_do_tema(self):
        # O fundo vem de `aplicarFundo`, que passa o desenho do projeto pelo
        # TemaWca antes de mostrar (print de 08/12: a aba voltava ao petroleo).
        self.assertIn("aplicarFundo(b, i == active)", ANIMACAO)
        self.assertIn("TemaWca.pintarDesenho(context, doProjeto)", ANIMACAO)

    def test_texto_da_aba_segue_o_tema(self):
        """Print de 08/12 22:50: a aba ativa saia verde-limao por ~1 s."""
        self.assertIn("private fun corDoTema(cor: Int) = TemaWca.adaptar(activity, cor, true)", ANIMACAO)
        self.assertIn("val textoAba = corDoTema(if (i == active) corAtiva else corInativa)", ANIMACAO)
        # Reaplica o estado final (volta do app e relogio da tela).
        self.assertIn("fun sincronizar(indice: Int = active)", ANIMACAO)
        self.assertIn("animacaoAbas?.sincronizar(abaPrincipal)", PRINCIPAL)
        self.assertIn("corAtiva", ANIMACAO)
        for hexa in ("0xff0e2a33", "0xff0a1a22"):
            self.assertIn(hexa, PRINCIPAL)

    def test_nenhuma_cor_da_animacao_e_amarela(self):
        """Rejeitado quatro vezes: o dourado parecia "amarelo tosco"."""
        cores = [int(v, 16) for v in re.findall(r"0xff([0-9a-fA-F]{6})\.toInt\(\)", ANIMACAO)]
        self.assertGreaterEqual(len(cores), 2, cores)
        for cor in cores:
            self.assertFalse(_amarelo(cor), f"cor amarela na animação: #{cor:06x}")
        for hexa in ("0xff0e2a33", "0xff0a1a22"):
            self.assertFalse(_amarelo(int(hexa[4:], 16)))

    # ------------------------------------------------------------- sem resíduos
    def test_fileira_sem_folga_de_domino(self):
        """Sem queda de peça, a folga de 8 dp (e o corte no cartão) não existem mais."""
        escala = (BASE / "EscalaTela.kt").read_text(encoding="utf-8")
        self.assertNotIn("FOLGA_DOMINO_DP", escala)
        self.assertNotIn("FOLGA_DOMINO_DP", PRINCIPAL)
        trecho = PRINCIPAL[PRINCIPAL.index("val folgaAbas"):]
        self.assertIn("val folgaAbas = 0", trecho[:200])

    def test_duas_abas_usam_a_classe_nova(self):
        # 1.1.38: a fileira principal ficou com INSTALACAO e CONEXOES (as duas que
        # trocam o conteudo do cartao). As outras tres sao lancadores.
        self.assertEqual(PRINCIPAL.count("AbaAnimada(this)"), 2)
        self.assertIn("AnimacaoAbas(this, listOf(installTab,connectTab)", PRINCIPAL)
        for i in range(2):
            self.assertIn(f"toqueDaAba({i})", PRINCIPAL)
        for i in (2, 3, 4):
            self.assertNotIn(f"toqueDaAba({i})", PRINCIPAL)

    def test_navegacao_nao_tem_dois_caminhos(self):
        # As tres telas que sairam da fileira so' abrem pelos lancadores.
        for alvo in ('abrirEnvios(); folhaDaAba(dialogoEnvios)',
                     'abrirListaPerfis(); folhaDaAba(dialogoListaPerfis)',
                     'abrirRecebimentos(); folhaDaAba(dialogoReceiver)'):
            self.assertIn(alvo, PRINCIPAL)


if __name__ == "__main__":
    unittest.main()
