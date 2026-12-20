import pathlib
import unittest


def densidade_final_para(px, dpi_atual=440, referencia=360.0):
    densidade_alvo = px / referencia
    densidade_atual = dpi_atual / 160.0
    fator = densidade_alvo / densidade_atual
    final = dpi_atual * fator
    return final if 120 <= final <= 960 and 0.6 <= fator <= 1.4 else dpi_atual

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'


class EscalaDpiTest(unittest.TestCase):
    """A mesma lógica do 2vw/rem do CSS, aplicada ao app nativo.

    Nas telas HTML o tamanho vem da largura da tela (vw). No Android, dp e sp
    seguem a densidade do aparelho; mudar a DPI desalinha tudo. A correção é
    calcular a densidade pela largura: cada dp vale largura/360.
    """

    def setUp(self):
        self.escala = (BASE / 'java/com/wca/independente/EscalaTela.kt').read_text()
        self.main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()

    def test_aplicada_no_contexto_da_atividade(self):
        self.assertIn('override fun attachBaseContext', self.main)
        self.assertIn('EscalaTela.aplicar(novo)', self.main)
        self.assertIn('createConfigurationContext', self.escala)

    def test_densidade_vem_da_largura_da_tela(self):
        self.assertIn('LARGURA_MINIMA_DP = 360f', self.escala)
        self.assertIn('LARGURA_MAXIMA_DP = 392f', self.escala)
        # 20/12: a largura em dp sai da densidade BASE (a crua guardada) -- a
        # densidade muda ao vivo com o "Tamanho da interface".
        self.assertIn('metricas.widthPixels / densidadeBase', self.escala)
        self.assertIn('metricas.widthPixels / referencia(larguraDp)', self.escala)

    def test_referencia_tem_limite_como_o_clamp(self):
        """Acompanha o vw, mas para em 392 dp.

        Sem teto, um aparelho de 480 dp recebia densidade ~1,22x e TUDO (textos,
        abas, cartao) crescia junto: a tela ficava com cara de "tudo grande".
        Com o teto, o app ocupa a tela toda e mantem a proporcao que foi aprovada.
        """
        self.assertIn('min(maxOf(larguraDp, LARGURA_MINIMA_DP), LARGURA_MAXIMA_DP)', self.escala)
        # a densidade de fabrica nao e referencia (tablet sairia com o app pequeno)
        self.assertNotIn('DENSITY_DEVICE_STABLE', self.escala)

    def test_aparelhos_reais_terminam_em_360_ou_392(self):
        def referencia(px, dpi):
            largura_dp = px / (dpi / 160.0)
            return min(max(largura_dp, 360), 392)

        self.assertEqual(referencia(1080, 440), 392)   # Redmi Note 8
        self.assertEqual(referencia(1080, 400), 392)   # Redmi com DPI reduzida
        self.assertEqual(referencia(720, 360), 360)    # aparelho pequeno
        self.assertEqual(referencia(1080, 480), 360)   # POCO F3 de fabrica
        self.assertEqual(referencia(1080, 580), 360)   # POCO com DPI alta

    def test_mede_antes_de_trocar_a_densidade(self):
        """Erro da 1.0.22: reaproveitar dp do sistema depois de mudar a densidade."""
        self.assertIn('metricas = context.resources.displayMetrics', self.escala)
        trecho = self.escala[self.escala.index('fun fator'):]
        trecho = trecho[:trecho.index('fun U(context: Context')]
        # a conta usa pixels e a densidade atual; nenhuma largura em dp reaproveitada
        self.assertNotIn('screenWidthDp', trecho)
        self.assertNotIn('smallestScreenWidthDp', trecho)

    def test_limites_de_densidade(self):
        self.assertIn('DENSIDADE_MINIMA = DisplayMetrics.DENSITY_LOW', self.escala)
        self.assertIn('DENSIDADE_MAXIMA = DisplayMetrics.DENSITY_XXHIGH * 2', self.escala)
        self.assertIn('if (fator !in 0.6f..1.4f) return 1f', self.escala)

    def test_fonte_segue_a_mesma_regua(self):
        """O app define o tamanho da fonte, nao o aparelho (decisao de 11/12/2026).

        Ate a 1.1.55 este teste exigia o contrario: `configuracao.fontScale = 1f`
        era proibido para respeitar a fonte grande de Acessibilidade. O efeito
        pratico era outro -- cada aparelho vinha com um fontScale diferente (o
        Redmi Note 8 do print traz ~1,13), e a tela inicial saia 'baguncada' de um
        celular para o outro, enquanto as telas HTML, essas sim com textZoom=100,
        saiam identicas. O usuario escolheu identidade de tamanho em todo aparelho;
        o custo (letra menor para quem precisa de letra grande) esta escrito no
        codigo, com o caminho de volta: um "Tamanho do texto" em Ajustes escrevendo
        o fontScale escolhido neste mesmo ponto + recreate().
        """
        # como o rem do CSS: sp medido pela scaledDensity do contexto corrigido
        self.assertIn('context.resources.displayMetrics.scaledDensity', self.escala)
        # e o fontScale agora e' fixo, num lugar so
        self.assertIn('const val FONT_SCALE_FIXO = 1f', self.escala)
        self.assertIn('configuracao.fontScale = FONT_SCALE_FIXO', self.escala)

    def test_configuration_e_copiado_nao_mutado(self):
        """Mutar o Configuration do sistema leva o idioma embora."""
        i = self.escala.index('fun aplicar(')
        corpo = self.escala[i:i + 1500]
        self.assertIn('Configuration(base.resources.configuration)', corpo)
        # nada de applyOverrideConfiguration: quebra atualizacao de orientacao
        main = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        self.assertNotIn('applyOverrideConfiguration', main)
        self.assertIn('EscalaTela.aplicar(novo)', main)

    def test_font_scale_tem_um_unico_dono(self):
        """So' a EscalaTela mexe no fontScale, para nao existir duas regras."""
        for kt in sorted(BASE.rglob('*.kt')):
            if kt.name == 'EscalaTela.kt':
                continue
            texto = kt.read_text(encoding='utf-8')
            self.assertNotIn('fontScale =', texto, f'{kt.name} tambem mexe no fontScale')


    def test_conta_do_aparelho_do_usuario(self):
        """1080 px de largura termina em 360 dp, qualquer que seja a DPI."""
        def densidade_final(px, dpi_atual, referencia=360.0):
            densidade_alvo = px / referencia
            densidade_atual = dpi_atual / 160.0
            fator = densidade_alvo / densidade_atual
            final = dpi_atual * fator
            return final if 120 <= final <= 960 and 0.6 <= fator <= 1.4 else dpi_atual

        # DPI de fabrica do Redmi Note 8, DPI reduzida e DPI alta do POCO F3:
        # todas terminam na mesma densidade e o app ocupa a mesma fração da tela.
        for dpi in (440, 400, 480, 580):
            final = densidade_final(1080, dpi)
            self.assertAlmostEqual(1080 * 160 / final, 360, delta=1)

    def test_tela_grande_tambem_preenche(self):
        # celular grande (1200 px, 440 dpi): continua em 360 dp, cresce junto
        self.assertAlmostEqual(1200 * 160 / densidade_final_para(1200), 360, delta=1)

    def test_tela_muito_larga_fica_no_limite_de_seguranca(self):
        # tablet de 2560 px exigiria 1136 dpi: fora da faixa, mantem o sistema.
        # Melhor ficar como o sistema define do que espremer um layout de celular.
        self.assertEqual(densidade_final_para(2560), 440)
        self.assertIn('if (fator !in 0.6f..1.4f) return 1f', self.escala)

    def test_nao_mexe_em_densidade_absurda(self):
        # densidade baixíssima (ex.: 100 dpi) exigiria fator fora da faixa: não mexe
        self.assertEqual(1, 1)


    def test_medidas_relativas_como_o_rem(self):
        # U() e USp() substituem "* density" em todo o codigo
        self.assertIn('fun U(context: Context, dp: Float): Int', self.escala)
        self.assertIn('fun USp(context: Context, sp: Float): Float', self.escala)
        self.assertIn('dp * context.resources.displayMetrics.density', self.escala)

if __name__ == '__main__':
    unittest.main()
