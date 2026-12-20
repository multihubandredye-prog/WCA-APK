"""O reinício da API tem de ser VISÍVEL e PROVADO, não apenas "a porta atendeu".

Print de 12/12/2026 (09:15), Redmi Note 8, app 1.1.58: o cartão terminou em
"PREPARANDO A API — Pronto", 100%, as quatro etapas verdes, e o cabeçalho do
cartão continuou "Aplicativo 1.1.58 · API 1.3.52". O usuário então tocou em
Reiniciar API e não viu mudança nenhuma — com razão:

  1. `versaoCabecalho` era um `val` local, com o texto montado UMA vez na criação
     da tela. Nada no aplicativo reescrevia aquela linha, então o número só
     mudava ao reabrir o app. A atualização já reiniciava a API sozinha
     (`reiniciarApiComEspera` no fim de `atualizarApiPelaJanela`) e a tela não
     dizia isso;
  2. nenhuma tela perguntava à API em execução qual versão ela É. "API ONLINE"
     significa só que a porta respondeu — o processo velho responde igual. A
     informação estava no binário (`config.AppVersion`, exposta por
     `GET /app/metrics` em `results.version`, com `results.system.uptime_seconds`
     ao lado) e nunca foi lida.

Este arquivo trava os dois pontos, inclusive do lado Go: se alguém renomear o
campo da resposta, a confirmação do app silencia sem erro nenhum.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
PKG = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
MAIN = (PKG / 'MainActivity.kt').read_text(encoding='utf-8')
APIL = (PKG / 'ApiLocal.kt').read_text(encoding='utf-8')
PREP = (PKG / 'Preparacao.kt').read_text(encoding='utf-8')
APPGO = (RAIZ / 'api/ui/rest/app.go').read_text(encoding='utf-8')
RESTGO = (RAIZ / 'api/cmd/rest.go').read_text(encoding='utf-8')
SYS = (RAIZ / 'api/pkg/sysmetrics/sysmetrics.go').read_text(encoding='utf-8')


def corpo(texto, assinatura):
    """Corpo de uma função do MainActivity (do cabeçalho até a próxima função)."""
    i = texto.index(assinatura)
    resto = texto[i:]
    m = re.search(r'\n    private (?:fun|val|var) |\n    override fun |\n    }[\n ]*private fun ', resto[4:])
    return resto[:m.start() + 4] if m else resto[:2500]


class RotuloVivo(unittest.TestCase):
    def test_rotulo_e_campo(self):
        self.assertIn('private lateinit var rotuloVersoes: TextView', MAIN)
        self.assertIn('rotuloVersoes = versaoCabecalho', MAIN)

    def test_reescrita_protegida(self):
        f = corpo(MAIN, 'private fun atualizarRotuloDasVersoes()')
        self.assertIn('if (!::rotuloVersoes.isInitialized) return', f)  # a tela pode não ter sido montada
        self.assertIn('runCatching { rotuloVersoes.text = rotuloDasVersoes() }', f)

    def test_toda_saida_de_preparacao_reescreve_o_rotulo(self):
        # atualizarInstalacao é o ponto comum de instalar / atualizar / reinstalar
        f = corpo(MAIN, 'private fun atualizarInstalacao(pronto: Boolean)')
        self.assertLess(f.index('atualizarRotuloDasVersoes()'), f.index('status.visibility'),
                        'o rótulo tem de ser o primeiro gesto: os passos seguintes podem lançar')

    def test_reinicio_do_menu_reescreve_o_rotulo(self):
        self.assertIn('atualizarRotuloDasVersoes()', corpo(MAIN, 'private fun confirmarReinicio()'))

    def test_iniciar_api_reescreve_o_rotulo(self):
        self.assertIn('atualizarRotuloDasVersoes()', corpo(MAIN, 'private fun iniciarApi()'))


class ProvaVemDoBinario(unittest.TestCase):
    def test_consulta_a_rota_de_metricas(self):
        self.assertIn('fun versaoEmExecucao(context: Context): String', APIL)
        self.assertIn('fun tempoEmExecucao(context: Context): Long', APIL)
        m = corpo(APIL, 'private fun metricas(context: Context)')
        self.assertIn('requisicao(context, "GET", "/app/metrics")', m)
        self.assertIn('.optJSONObject("results")', m)
        self.assertIn('= runCatching {', m)
        self.assertIn('}.getOrNull()', m)
        # nunca lança: sem resposta, quem chama recebe vazio e NÃO afirma nada
        self.assertIn('.optString("version", "")', APIL)
        self.assertIn('"uptime_seconds", -1L', APIL)

    def test_a_rota_e_os_campos_existem_do_lado_go(self):
        # se o Go mudar o nome do campo, a confirmação do app silencia sozinha
        self.assertIn('app.Get("/app/metrics", AppMetrics)', APPGO)
        self.assertIn('"version": config.AppVersion', APPGO)
        self.assertIn('rest.InitRestAppMetrics(apiGroup)', RESTGO)
        self.assertIn('json:"uptime_seconds"', SYS)

    def test_confirmacao_antes_de_anunciar_sucesso(self):
        f = corpo(MAIN, 'private fun confirmarVersaoEmExecucao()')
        self.assertIn('val rodando = runCatching { ApiLocal.versaoEmExecucao(applicationContext) }.getOrDefault("")', f)
        self.assertIn('val preparada = runCatching { Atualizacoes.versaoDaApi(applicationContext) }.getOrDefault("")', f)
        self.assertIn('rodando.isBlank() -> t(SEM_PROVA) to false', f)   # sem prova, nenhuma afirmação
        self.assertIn('rodando != preparada -> ', f)                     # versão velha no ar
        # t() em cada parte: o catálogo só casa a frase inteira
        self.assertEqual(len(re.findall(r't\(', f)), f.count('t('))


class FluxosAvisam(unittest.TestCase):
    def test_atualizar_e_reinstalar_testam_uma_vez_mais(self):
        # duas saídas (atualizar, reinstalar), cada uma prova -> tenta de novo -> prova
        self.assertEqual(MAIN.count('var prova = confirmarVersaoEmExecucao()'), 2)
        self.assertEqual(MAIN.count('if (prova.second && result.startsWith("API ONLINE"))'), 2)
        self.assertEqual(MAIN.count('prova = confirmarVersaoEmExecucao()'), 4)

    def test_a_prova_entra_na_janela_por_concatenacao(self):
        # interpolar dentro do literal ("...${prova.first}") criaria chave morta no
        # catálogo: o texto nunca casaria com a tradução em runtime
        for literal in ('"API atualizada. $result"', '"Reinstalação concluída. $result"'):
            self.assertIn(literal, MAIN)
        self.assertEqual(len(re.findall(r'\$\{prova', MAIN)), 0)
        self.assertEqual(MAIN.count('+ "\\n\\n" + prova.first'), 2)

    def test_processo_velho_nao_passa_por_reinicio(self):
        f = corpo(MAIN, 'private fun confirmarReinicio()')
        self.assertIn('noAr > 120 ->', f)       # mesma versão, processo antigo: diz a verdade
        self.assertIn('setTitle(TITLE_NAOTROCOU)', f)
        self.assertIn('val prova = if (message.startsWith("API ONLINE")) confirmarVersaoEmExecucao() else null', f)
        # 17/12 18:50: o aviso de sucesso ("A API reiniciou de verdade...") foi
        # embora -- o cartao animado da tela inicial mostra o resultado. Os avisos
        # de PROBLEMA (nao trocou / processo velho) continuam.
        self.assertNotIn('setTitle(TITLE_TROCOU)', f)


class FrasesTraduzidas(unittest.TestCase):
    CHAVES = ('RODANDO', 'SEM_PROVA', 'NAOTROCOU', 'TROCOU', 'NO_AR', 'TROCAR', 'VELHO',
              'TITLE_TROCOU', 'TITLE_NAOTROCOU')

    def frases(self):
        out = {}
        for c in self.CHAVES:
            m = re.search(r'const val %s =\n?\s*"([^"]*)"' % c, MAIN) or re.search(r'const val %s = "([^"]*)"' % c, MAIN)
            self.assertIsNotNone(m, 'const %s sumiu de MainActivity' % c)
            out[c] = m.group(1)
        return out

    def test_nenhuma_frase_interpolada(self):
        for c, v in self.frases().items():
            self.assertNotIn('$', v, '%s tem interpolação e nunca seria traduzida' % c)
            self.assertGreaterEqual(len(v), 3)

    def test_as_nove_estao_em_cinco_catalogos(self):
        for idioma in ('pt', 'en', 'fr', 'it', 'ru'):
            dic = json.loads((RAIZ / 'android-wca/app/src/main/assets/idiomas' / ('%s.json' % idioma)).read_text(encoding='utf-8'))
            for c, v in self.frases().items():
                self.assertIn(v, dic, '%s: frase %s ausente do catálogo %s' % (idioma, c, idioma))
                if idioma != 'pt':
                    self.assertNotEqual(dic[v], v, '%s: frase %s não traduzida' % (idioma, c))


class IdsNegativos(unittest.TestCase):
    def test_preferencia_de_id_negativo_e_respeitada(self):
        f = corpo(PREP, 'fun pastaPreparada(context: Context): File?')
        self.assertIn('if (preferred != 0L)', f)
        self.assertNotIn('if (preferred > 0)', f, 'o caminho direto grava id negativo e ele seria ignorado')


class VersaoDoBinarioConfereComARelease(unittest.TestCase):
    """20/12: "A API não trocou" aparecia para sempre. O binário era novo, mas se
    anunciava com a versão antiga: o AppVersion gravado no código não acompanhava
    a tag da release (o aplicativo compara os dois). O workflow agora recusa
    publicar assim; a compilação continua com as flags originais do W-C_A_GO."""

    def test_o_workflow_trava_a_versao_divergente(self):
        wf = (RAIZ / '.github/workflows/binarios.yml').read_text(encoding='utf-8')
        self.assertIn('A versão do código bate com a tag?', wf)
        self.assertIn('AppVersion', wf)
        self.assertIn('-ldflags="-s -w"', wf, 'as flags da compilação continuam as mesmas')
        self.assertNotIn('-X ', wf, 'sem carimbo extra: a versão vem do código')

    def test_o_binario_se_anuncia_com_a_versao_do_codigo(self):
        fonte = (RAIZ / 'api/config/settings.go').read_text(encoding='utf-8')
        m = re.search(r'AppVersion\s*=\s*"([0-9.]+)"', fonte)
        self.assertIsNotNone(m, 'config/settings.go perdeu o AppVersion')
        self.assertRegex(m.group(1), r'^\d+\.\d+\.\d+$')


class ProgressoTerminadoNaoFicaNaTela(unittest.TestCase):
    """20/12: "quando atualiza, essa informação não some da tela" -- o cartão de
    progresso ficava em 100% Pronto para sempre depois de ATUALIZAR/REINSTALAR
    (o instalar já concluía e escondia o cartão sozinho)."""

    def test_atualizar_e_reinstalar_concluem_o_cartao(self):
        m = (PKG / 'MainActivity.kt').read_text(encoding='utf-8')
        for marcador in ('setMessage("API atualizada.', 'setMessage("Reinstalação concluída.'):
            i = m.index(marcador)
            trecho = m[max(0, i - 220):i]
            self.assertIn('cartaoProgresso.concluido()', trecho, marcador)
        # o instalar continua concluindo tambem
        self.assertIn('cartaoProgresso.concluido(message.take(90))', m)


if __name__ == '__main__':
    unittest.main()
