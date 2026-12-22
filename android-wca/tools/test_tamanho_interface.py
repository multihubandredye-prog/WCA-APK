"""Trava do "Tamanho da interface" (o DPI do app), 17/12/2026.

O usuário pediu um controle nas Configurações que aumenta/diminui TUDO:
ao subir a escala, crescem textos, cartões e telas; ao descer, tudo encolhe.

O app já tinha a raiz de escala (EscalaTela, densidade pela largura da tela) e
o zoom neutro dos WebViews (WebViewEscala). O controle entra nas DUAS pontas,
porque as telas HTML medem em vw/rem e por isso não seguem a densidade:

- EscalaTela: `escalaUsuario` multiplicando a densidade em `apply()`;
- WebViewEscala: o mesmo fator multiplicando o textZoom;
- ConfiguracoesApp: linha "Tamanho da interface" com [−] [%] [+] em toque
  único (cada toque reescala a JANELA ABERTA no lugar, sem fechar);
- EscalaTela: `aplicarAoVivo` muda a densidade ao vivo (idempotente pela base
  crua guardada em `dpiBase`); o recreate acontece só quando o usuário fecha.
"""
import json
import unittest
from pathlib import Path

BASE = Path(__file__).resolve().parents[1] / 'app' / 'src' / 'main'
JAVA = BASE / 'java/com/wca/independente'
IDIOMAS = BASE / 'assets/idiomas'

FRASES_NOVAS = [
    'Tamanho da interface',
    'Aumenta ou diminui tudo: textos, cartões e telas.',
    'Redefinir para 100%',
    'Aumenta ou diminui tudo: textos, cartões e telas. Toque no número para redefinir a 100%.',
]


class RaizDeEscalaTest(unittest.TestCase):
    def setUp(self):
        self.escala = (JAVA / 'EscalaTela.kt').read_text(encoding='utf-8')

    def test_padrao_real_104_mostrando_100(self):
        # 21/12: o padrao REAL e' 104% e aparece como "100%" — o numero da tela
        # anda 4 pontos abaixo do real; os passos seguem de 5 em 5.
        self.assertIn('ESCALA_PADRAO = 1.04f', self.escala)
        self.assertIn('getFloat(CHAVE_ESCALA, ESCALA_PADRAO)', self.escala)

    def test_fator_do_usuario_na_densidade(self):
        self.assertIn('val usuario = escalaUsuario(base)', self.escala)
        self.assertIn('val target = densidadeFinal(base, fator, usuario)', self.escala)
        self.assertIn('ESCALA_USUARIO_MIN = 0.8f', self.escala)
        self.assertIn('ESCALA_USUARIO_MAX = 1.4f', self.escala)

    def test_guardas_naturais_continuam_intactas(self):
        # A correção por largura de tela não pode virar refém da escolha do usuário.
        self.assertIn('if (fator !in 0.2f..1.4f) return 1f', self.escala)
        self.assertIn('LARGURA_MINIMA_DP = 360f', self.escala)
        self.assertIn('LARGURA_MAXIMA_DP = 392f', self.escala)

    def test_preferencia_e_limitada(self):
        self.assertIn('f.coerceIn(ESCALA_USUARIO_MIN, ESCALA_USUARIO_MAX)', self.escala)
        self.assertIn('fun definirEscalaUsuario(', self.escala)

    def test_aplicar_ao_vivo_e_idempotente(self):
        # 20/12: a escala muda com a janela ABERTA (sem recreate). A conta sai
        # sempre da densidade crua guardada -- aplicar 2x nao dobra a escala.
        self.assertIn('CHAVE_DPI_BASE', self.escala)
        self.assertIn('fun dpiBase(', self.escala)
        self.assertIn('fun aplicarAoVivo(activity: Activity)', self.escala)
        self.assertIn('val target = densidadeFinal(base, fator, usuario)', self.escala,
                      'aplicar mede a partir da base crua')


class ZoomHtmlTest(unittest.TestCase):
    def setUp(self):
        self.helper = (JAVA / 'WebViewEscala.kt').read_text(encoding='utf-8')

    def test_text_zoom_segue_o_fator(self):
        # As telas HTML (vw/rem) não seguem a densidade: o fator entra no zoom.
        self.assertIn('TEXT_ZOOM * EscalaTela.escalaUsuario(contexto)', self.helper)
        self.assertEqual(self.helper.count('textZoom = zoom(web.context)'), 2,
                         'telaCheia e dialogo precisam do mesmo zoom')

    def test_base_neutra_continua_existindo(self):
        self.assertIn('TEXT_ZOOM = 100', self.helper)


class ControleNasConfiguracoesTest(unittest.TestCase):
    def setUp(self):
        self.conf = (JAVA / 'ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')

    def test_linha_na_tela_de_configuracoes(self):
        self.assertIn('t("Tamanho da interface")', self.conf)
        self.assertIn('EscalaTela.definirEscalaUsuario(activity, new)', self.conf)
        # 20/12 (tarde): cada toque reescala a JANELA ABERTA no lugar -- nada de
        # fechar/recriar/reabrir (o usuario nao quer a janela sumindo).
        self.assertIn('EscalaTela.aplicarAoVivo(activity)', self.conf)
        self.assertIn('dialog.setContentView(content())', self.conf)
        self.assertNotIn('reabrirDepois', self.conf, 'a janela nao fecha mais ao mudar o tamanho')
        self.assertNotIn('fun aoRecriar', self.conf)

    def test_a_janela_nao_sumir_ao_mudar_o_tamanho(self):
        # O recreate so' acontece quando o usuario FECHA a janela (a tela de tras
        # acompanha a escala nova); enquanto mexe no tamanho, ela fica aberta.
        self.assertNotIn('ConfiguracoesApp.aoRecriar(this)', self.main, 'sem reabertura pos-recreate')
        corpo = self.conf.split('fun aplicarEscala(new: Float) {')[1].split('\n        }')[0]
        self.assertNotIn('dialog.dismiss()', corpo, 'mudar o tamanho nao pode fechar a janela')
        self.assertIn('aplicarAoVivo', corpo)
        self.assertIn('setContentView(content())', corpo)

    def test_limites_no_botao(self):
        self.assertIn('.coerceIn(EscalaTela.ESCALA_USUARIO_MIN, EscalaTela.ESCALA_USUARIO_MAX)', self.conf)

    def test_passo_de_cinco_por_cento(self):
        # 17/12: era 10% e, por erro (o passo era somado direto ao valor), o
        # tamanho SALTAVA entre 80% e 140% sem passar por 100%. Passo = 5%.
        self.assertIn('(Math.round(current * 20) + passo) / 20f', self.conf)

    def test_redefinir_para_100(self):
        # Um toque no número volta tudo ao padrao (104 real = "100%" na tela).
        self.assertIn('t("Redefinir para 100%")', self.conf)
        self.assertIn('aplicarEscala(EscalaTela.ESCALA_PADRAO)', self.conf)
        self.assertIn('(EscalaTela.escalaUsuario(activity) * 100).toInt() - 4', self.conf,
                      'o numero mostrado anda 4 pontos abaixo do real')


class PerformanceInicioTest(unittest.TestCase):
    """17/12: as verificações demoravam e repetiam a cada recriação da tela."""

    def setUp(self):
        self.prep = (JAVA / 'Preparacao.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')

    def test_marcador_nasce_na_instalacao(self):
        # A primeira abertura depois de ATUALIZAR não rehasheia tudo de novo.
        self.assertIn('gravarMarcadorIntegridade(dest)', self.prep)

    def test_recusa_cacheada(self):
        # Diretório recusado rehashava a cada 5 s para sempre; agora guarda a
        # assinatura da recusa e só refaz quando os arquivos mudam.
        self.assertIn('File(dir, ".invalido")', self.prep)

    def test_tela_nao_nasce_verificando(self):
        # O último veredito pinta na hora; o worker confirma em seguida.
        self.assertIn('object VereditoInicio', self.main)
        self.assertIn('VereditoInicio.pronto = pronto', self.main)
        self.assertIn('VereditoInicio.api = message', self.main)
        self.assertIn('VereditoInicio.pronto?.let { atualizarInstalacao(it) }', self.main)


class CatalogosTest(unittest.TestCase):
    def test_frases_nos_cinco_idiomas(self):
        tamanhos = {}
        for lang in ('pt', 'en', 'it', 'fr', 'ru'):
            dados = json.loads((IDIOMAS / f'{lang}.json').read_text(encoding='utf-8'))
            tamanhos[lang] = len(dados)
            for frase in FRASES_NOVAS:
                self.assertIn(frase, dados, f'{lang}: falta {frase!r}')
                self.assertTrue(str(dados[frase]).strip(), f'{lang}: {frase!r} vazia')
        self.assertEqual(len(set(tamanhos.values())), 1, tamanhos)


class TituloEscaladoComAInterface(unittest.TestCase):
    """21/12: em 136% o texto do cabecalho NAO acompanhava o zoom (a media era em
    pixels fixos) e o titulo passava por baixo do robozinho. O texto tem que
    escalar COM a interface e deixar a zona do robo sempre livre."""

    def setUp(self):
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')

    def test_o_texto_do_cabecalho_escala_com_a_densidade(self):
        self.assertIn('val escala = resources.displayMetrics.density', self.main)
        self.assertNotIn('scaledDensity', self.main)

    def test_a_versao_encolhe_ate_caber_no_zoom_maximo(self):
        self.assertIn('(6 * escala).toInt(), (11 * escala).toInt()', self.main,
                      'a versao encolhe ate caber ao lado do robo no zoom maximo')
        self.assertIn('(24*headerDensity).toInt(), 0, (96*headerDensity).toInt()', self.main,
                      'direita reserva a zona do robo; esquerda leve para sobrar caixa')


if __name__ == '__main__':
    unittest.main()
