"""Responsividade em QUALQUER aparelho (modelo do NOTAS-GL).

O NOTAS-GL funciona bem em telas diferentes porque fixa `textZoom = 100` no
WebView. Sem isso, a "fonte do sistema" do aparelho (a MIUI do Redmi Note 8 sai
de fábrica acima de 100%) entra por cima do CSS: o texto cresce, os cards de
altura fixa estouram e o layout desorganiza — mesmo com todo o CSS em `rem`.

Duas garantias, testadas aqui:
  1. Todo WebView do aplicativo passa por `WebViewEscala` (nenhum esquece).
  2. A raiz do CSS tem piso e teto: acompanha a largura e para de crescer.
"""
import re
import pathlib
import unittest

APP = pathlib.Path(__file__).resolve().parents[1]
JAVA = APP / 'app/src/main/java'
BASE = JAVA / 'com/wca/independente'


def webviews():
    # `contemWebView(` so PERGUNTA se ha WebView dentro de uma view; nao cria.
    # Só interessa quem instancia: `WebView(` sem outra palavra antes.
    padrao = re.compile(r'(?<![A-Za-z])WebView\(')
    return [p for p in JAVA.rglob('*.kt') if padrao.search(p.read_text())]


class ResponsividadeTest(unittest.TestCase):
    def test_todo_webview_passa_pelo_helper(self):
        # Um WebView sem `textZoom` neutro ignora a proporção em aparelhos com
        # fonte ampliada — é exatamente o caso do Redmi Note 8.
        for arquivo in webviews():
            texto = arquivo.read_text()
            nome = arquivo.name
            if nome == 'WebViewEscala.kt':
                continue
            with self.subTest(arquivo=nome):
                self.assertIn('WebViewEscala.', texto,
                              f'{nome} cria WebView sem passar por WebViewEscala')

    def test_chamada_do_helper_nao_cai_dentro_do_apply(self):
        # `val web = WebView(activity).apply { ... }`: dentro do bloco o nome
        # `web` ainda NAO existe, entao `WebViewEscala.dialogo(web)` ali nao
        # compila (foi o erro de build da 1.0.50). A chamada tem de vir depois
        # do `}` do apply.
        for arquivo in webviews():
            bruto = arquivo.read_text()
            if 'WebViewEscala.' not in bruto or '.apply' not in bruto:
                continue
            nome = arquivo.name
            # tira comentarios e o conteudo das strings para contar chaves
            limpo = re.sub(r'//[^\n]*', '', bruto)
            limpo = re.sub(r'"""(?:.|\n)*?"""', '""', limpo)
            limpo = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', limpo)
            profundidade, nivel = [], 0
            for linha in limpo.splitlines():
                nivel += linha.count('{') - linha.count('}')
                profundidade.append(nivel)
            criacao = None
            for i, linha in enumerate(limpo.splitlines()):
                if re.search(r'val web\s*=.*WebView\(', linha) and re.search(r'\.apply\s*\{', linha):
                    criacao = i
            if criacao is None:
                continue
            base = profundidade[criacao] - 1  # nivel de fora do apply
            fim = next((i for i in range(criacao, len(profundidade))
                        if profundidade[i] <= base), None)
            with self.subTest(arquivo=nome):
                self.assertIsNotNone(fim, f'{nome}: bloco .apply sem fechamento')
                for i in range(criacao, fim):
                    if 'WebViewEscala.' in limpo.splitlines()[i]:
                        self.fail(f'{nome}:{i + 1} chama o helper dentro do .apply{{}} '
                                  'antes de `web` existir')

    def test_helper_fixa_o_zoom_do_texto(self):
        helper = (BASE / 'WebViewEscala.kt').read_text()
        self.assertIn('TEXT_ZOOM = 100', helper)
        # 1.1.136: o zoom neutro ganha o fator do "Tamanho da interface" — é o
        # que move as telas HTML, que não seguem a densidade (vw/rem).
        self.assertIn('textZoom = zoom(web.context)', helper)
        self.assertIn('EscalaTela.escalaUsuario(contexto)', helper)
        # telas de trabalho: largura real da janela, sem reprojeção
        self.assertIn('useWideViewPort = true', helper)
        self.assertIn('loadWithOverviewMode = true', helper)
        self.assertIn('fun telaCheia(', helper)
        self.assertIn('fun dialogo(', helper)

    def test_dialogos_e_telas_usam_o_modo_certo(self):
        telas = ['tarefas/TelaTarefas.kt', 'tarefas/TelaEnvioAvulso.kt',
                 'receiver/TelaReceiver.kt']
        for relativo in telas:
            texto = (BASE / relativo).read_text()
            with self.subTest(tela=relativo):
                self.assertIn('WebViewEscala.telaCheia(', texto)
        dialogos = ['DialogoWca.kt', 'NovidadesAtualizacao.kt', 'MenuWca.kt',
                    'Conexoes.kt', 'ConfiguracoesApi.kt']
        for relativo in dialogos:
            texto = (BASE / relativo).read_text()
            with self.subTest(dialogo=relativo):
                self.assertIn('WebViewEscala.dialogo(', texto)

    def test_a_confirmacao_do_editor_usa_a_fonte_da_pagina(self):
        """A caixa do editor tem de sair no mesmo rem do formulário (prints de 12/12).

        16:24: a AlertDialog nativa saía 1,5x maior que os rótulos de trás (medido no print
        1080x2400: 15,3 px x 10,1 px por caractere), porque ela obedece à fonte grande do
        aparelho enquanto o WebView está preso em textZoom = 100. 18:04: no 1.1.91 a caixa
        virou o DialogoWca e, no aparelho, ela não apareceu nenhuma vez -- o confirm() nunca
        era respondido e o radio de 'Incluir mensagens enviadas por mim' voltava para zero.
        Então a confirmação passou a ser uma camada do PRÓPRIO documento (confirmarJanela),
        que herda o clamp de rem da página; o onJsConfirm volta para a AlertDialog de sempre
        como caminho de segurança para o que ainda é nativo."""
        for relativo in ('tarefas/TelaTarefas.kt', 'tarefas/TelaEnvioAvulso.kt'):
            texto = (BASE / relativo).read_text(encoding='utf-8')
            with self.subTest(tela=relativo):
                trecho = texto[texto.index('override fun onJsConfirm'):texto.index('web.webViewClient=')]
                self.assertIn('android.app.AlertDialog.Builder(activity)', trecho,
                              'a caixa nativa foi trocada de novo por uma janela própria -- no aparelho ela não apareceu')
                self.assertNotIn('DialogoWca', trecho, relativo + ': onJsConfirm ainda chama DialogoWca')
                self.assertIn('.setTitle(IdiomaWca.t(activity,"Confirmação"))', trecho)
                self.assertIn('TituloConfirmacao.aplicar(d)', trecho, relativo + ': o titulo da caixa nativa saiu do padrao')
                self.assertIn('d.setOnDismissListener { confirmacao=null; if(resultadoConfirmacao===result)', trecho,
                              relativo + ': o dismiss voltou a não limpar a referência')

        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html'):
            pagina = (APP / 'app/src/main/assets' / nome).read_text(encoding='utf-8')
            with self.subTest(pagina=nome):
                self.assertIn('function confirmarJanela(titulo,texto,rotulo,acao,perigo)', pagina)
                for chamada in ('cp.onchange=', 'cat.onchange=', 'function excluir(f)'):
                    trecho = pagina.split(chamada)[1][:900]
                    self.assertIn('confirmarJanela(', trecho, nome + ': ' + chamada + ' ainda pede caixa ao Android')
                    self.assertNotIn('window.confirm', trecho, nome + ': ' + chamada + ' usa o confirm nativo')
                # a moldura da caixa é a do próprio documento: letra em rem, nunca em px
                css = chr(10).join(bloco + '}' for bloco in pagina.split('}')
                                   if bloco.strip().startswith(('.remove-overlay', '.exit-dialog', '.exit-actions')))
                self.assertIn('.exit-dialog{', css, nome + ': sumiu o estilo da caixa')
                self.assertNotRegex(css, r'font-size:\s*[0-9.]+px', nome + ': a caixa crava a letra em px')
    def test_o_onJsConfirm_do_editor_tem_o_show_na_linha_de_baixo(self):
        """12/12: a emenda que devolveu a AlertDialog colou `confirmacao=d; d.show(); return true`
        no fim da linha do setOnDismissListener. O arquivo ficou ilegivel para o Kotlin ('Expecting
        an element') e nenhum teste de texto percebeu -- só o compileReleaseKotlin do CI pegou. Esta
        passa não depende de ferramenta: o show tem de começar linha própria."""
        for relativo in ('tarefas/TelaTarefas.kt', 'tarefas/TelaEnvioAvulso.kt'):
            texto = (BASE / relativo).read_text(encoding='utf-8')
            trecho = texto[texto.index('override fun onJsConfirm'):texto.index('web.webViewClient=')]
            linhas = [l.strip() for l in trecho.split(chr(10))]
            with self.subTest(tela=relativo):
                com_show = [l for l in linhas if 'confirmacao=d' in l]
                self.assertEqual(len(com_show), 1, relativo + ': nao ha uma linha unica de show')
                self.assertTrue(com_show[0].startswith('confirmacao=d; d.show()'),
                                relativo + ': a linha do show comeca assim: ' + com_show[0][:40])
                self.assertNotIn('setOnDismissListener', com_show[0],
                                 relativo + ': o show foi colado na linha do dismiss')
                for l in linhas:
                    self.assertLessEqual(len(l), 170, relativo + ': linha de %d caracteres: %s' % (len(l), l[:60]))

    def test_o_kotlin_do_editor_passa_no_parser(self):
        """Mesma cicatriz, agora com o kotlinc de verdade: sem o android.jar no classpath sobra
        'unresolved reference', que e' esperado -- o que nao pode aparecer e' erro de sintaxe."""
        import os, shutil, subprocess
        kotlinc = os.environ.get('WCA_KOTLINC') or shutil.which('kotlinc')
        if not kotlinc or not pathlib.Path(kotlinc).exists():
            self.skipTest('kotlinc ausente (exporte WCA_KOTLINC)')
        alvos = [str(BASE / 'tarefas/TelaTarefas.kt'), str(BASE / 'tarefas/TelaEnvioAvulso.kt')]
        p = subprocess.run([kotlinc] + alvos + ['-d', str(pathlib.Path('/tmp/kout-parser'))],
                           capture_output=True, text=True, timeout=600)
        bruto = (p.stdout or '') + (p.stderr or '')
        maus = [l for l in bruto.split(chr(10)) if 'Expecting' in l or 'Unexpected' in l or 'unexpected token' in l]
        self.assertEqual(maus, [], 'o parser do Kotlin reclamou:' + chr(10) + chr(10).join(maus[:6]))

    def test_raiz_acompanha_a_largura_com_limites(self):
        # Mesmo modelo do NOTAS-GL (1.7745vw com referência limitada a ~420dp):
        # a fonte segue a largura, mas tem piso e teto.
        telas = ['tarefas-editor.html', 'menu-wca.html', 'configuracoes-api.html',
                 'caixa-postal.html', 'avaliacoes.html', 'receiver-eventos.html',
                 'renovacao-premium.html', 'tarefas-avulsas.html']
        for nome in telas:
            texto = (APP / 'app/src/main/assets' / nome).read_text()
            with self.subTest(tela=nome):
                self.assertIn('clamp(5.2px,1.5vw,6.6px)', texto)
                self.assertNotIn('font-size:1.5vw)', texto)

    def test_escala_por_aparelho(self):
        # mesma conta do clamp(), para documentar o efeito em cada largura
        def raiz(dp):
            return min(max(5.2, 0.015 * dp), 6.6)
        # telefone estreito: encolhe junto (nada de estourar a largura)
        self.assertAlmostEqual(raiz(300), 5.2, places=2)
        self.assertAlmostEqual(raiz(360), 5.4, places=2)
        # telefone comum: escala do projeto
        self.assertAlmostEqual(raiz(392), 5.88, places=2)   # Redmi Note 8
        self.assertAlmostEqual(raiz(412), 6.18, places=2)   # aparelho do usuário
        # tablet: para de crescer
        self.assertAlmostEqual(raiz(600), 6.6, places=2)
        self.assertAlmostEqual(raiz(1200), 6.6, places=2)


class ResponsivoNativoTest(unittest.TestCase):
    """A parte NATIVA da tela (o que nao esta' em HTML).

    O print do Redmi Note 8 com dpi 460, em 11/12/2026, mostrou o problema que
    nenhum teste de HTML pegava: "Válido até 12/12/2026 · 2 dias restan" cortado
    no fim da tela, embaixo da engrenagem de Ajustes. Aquela linha e' Kotlin puro
    (`Premium.kt`), montada como LinearLayout horizontal com dois TextView de
    largura "wrap": em tela estreita, com a fonte do sistema ampliada ou em
    idioma mais longo, ela nao cabia e nao tinha quebra nenhuma.
    """

    def test_helper_nativo_existe_com_as_regras(self):
        r = (BASE / 'Responsivo.kt').read_text()
        self.assertIn('object Responsivo', r)
        # quebra + reticencias, nunca uma linha solta
        self.assertIn('tv.ellipsize = TextUtils.TruncateAt.END', r)
        self.assertIn('tv.setHorizontallyScrolling(false)', r)
        # corpo que encolhe antes de cortar
        self.assertIn('setAutoSizeTextTypeUniformWithConfiguration', r)
        # a coluna do botao flutuante e' um numero conhecido, nao um chute
        self.assertIn('COLUNA_DO_MENU_DP = 64', r)
        self.assertIn('fun reservarMenu(', r)
        self.assertIn('fun emPilha(', r)

    def test_cabecalho_premium_nao_define_largura_pelo_texto(self):
        p = (BASE / 'Premium.kt').read_text()
        linhas = p.splitlines()

        def bloco(nome):
            i = next(k for k, l in enumerate(linhas) if f'private val {nome} = TextView' in l)
            return '\n'.join(linhas[i:i + 8])

        for nome in ('label', 'dataValidade', 'diasValidade'):
            with self.subTest(texto=nome):
                b = bloco(nome)
                self.assertIn('Responsivo.emPilha', b,
                              f'{nome} ficou com largura "wrap": pode estourar a tela')
        # o "· " que emendava os dois textos na mesma linha nao volta
        self.assertNotIn('\" $data · \"', p)

    def test_validade_e_empilhada_e_a_coluna_do_menu_fica_livre(self):
        p = (BASE / 'Premium.kt').read_text()
        i = p.index('private val linhaValidade')
        bloco = p[i:i + 700]
        self.assertIn('orientation = LinearLayout.VERTICAL', bloco)
        self.assertIn('Responsivo.reservarMenu(this)', bloco)
        # e no rotulo do plano tambem, que divide a mesma faixa com a engrenagem
        rotulo = p[:p.index('private val linhaValidade')]
        self.assertIn('Responsivo.reservarMenu(this)', rotulo)

    def test_pill_de_renovar_continua_em_largura_cheia(self):
        """A reserva da coluna do menu NAO se aplica ao pill dourado.

        Foi tentado na 1.1.52 e o print do Redmi Note 8 de 11/12 (00:50) provou o
        custo: o pill passou de 308dp para 252dp (medido no PNG: x 40..348 ->
        x 22..274) e, com a fonte ampliada do aparelho, "Renovar Premium" e
        "RENOVE: 2 dias restantes" viraram QUATRO linhas dentro dele. O botao ja
        carrega coroa + seta, entao sobra pouco para o texto. Se alguem voltar a
        dar folga aqui, o teste para — a seta decorativa pode ficar coberta.
        """
        p = (BASE / 'Premium.kt').read_text()
        i = p.index('box.addView(botaoRenovar')
        add = p[max(0, i - 900):i + 300]
        self.assertIn('leftMargin=dp(16); rightMargin=dp(16)', p[i:i + 300])
        self.assertNotIn('folgaMenu', add)
        self.assertNotIn('COLUNA_DO_MENU_DP', add)
        # e a folga do pill nao pode voltar a entrar pela Config do botao tampoco
        botao = (BASE / 'BotaoRenovacaoPremium.kt').read_text()
        self.assertNotIn('COLUNA_DO_MENU_DP', botao)

    def test_rotulos_do_resumo_nao_passam_da_coluna(self):
        # print de 09/12: "0 recebi" — o rotulo WRAP_CONTENT vazava para cima do divisor
        c = (BASE / 'CartaoResumo.kt').read_text()
        self.assertIn('Responsivo.quebravel(this, 2)', c)
        i = c.index('rotulo.apply')
        self.assertIn('LayoutParams.MATCH_PARENT', c[i:i + 400])

    def test_dpi_460_do_redmi_cabe_na_conta_da_coluna(self):
        """A conta que o print desmente/valida, em dp."""
        densidade = 460 / 160                    # dpi 460 -> 2.875x
        largura_tela = 1080 / densidade          # o Redmi Note 8 do print: 1080px
        self.assertAlmostEqual(largura_tela, 375.7, places=1)
        # a linha "Válido até 12/12/2026" medida no print: 599px de texto
        necessidade = 599 / densidade
        # sobra: tela - 2 x (coluna do menu 64dp + respiro 12dp do bloco)
        disponivel = largura_tela - 2 * (64 + 12)
        self.assertGreater(disponivel, necessidade,
                           f'sobra {disponivel:.0f}dp para uma linha de {necessidade:.0f}dp')
        # folga minima para nao voltar a encostar na engrenagem com fonte maior
        self.assertGreater(disponivel - necessidade, 8)

    def test_teste_antigo_de_zoom_continua_valendo(self):
        # o clamp() do CSS e o textZoom=100 nao sao substitute da parte nativa:
        # garantir que ninguem "conserta" o print mexendo só nos HTML.
        w = (BASE / 'WebViewEscala.kt').read_text()
        self.assertIn('TEXT_ZOOM = 100', w)


class MesmaFonteEmQualquerAparelhoTest(unittest.TestCase):
    """Os textos que o print mostrava 'bagunçados' param de obedecer à fonte do sistema.

    A observação do usuário em 11/12 (01:01) foi a pista: a janela de atualização
    'tem o mesmo tamanho em qualquer aparelho', e o resto não. A diferença e' de
    politica de medida — as telas HTML passam por `WebViewEscala` com
    `textZoom = 100` e medem tudo em `rem` a partir do clamp() da raiz, entao a
    'fonte do sistema' da MIUI nao entra; o texto nativo usava sp puro, que
    multiplica por `scaledDensity`. Medido no print do Redmi: um 14sp saiu com
    34px de altura de bloco (deveria ter ~30px com density 2,875) — ~13% a mais.

    Limite honesto desta correcao: NAO forçamos fontScale = 1 em lugar nenhum.
    `test_escala_dpi` exige isso, porque fonte grande continua valendo para o
    resto do aplicativo (acessibilidade). Aqui só os textos do cabecalho do
    cartao Premium, do resumo do dia e do botao de renovação — os que os prints
    mostravam estourados.
    """

    def test_helper_usa_a_unidade_certa(self):
        r = (BASE / 'Responsivo.kt').read_text()
        self.assertIn('fun tamanho(tv: TextView, valorSp: Float)', r)
        self.assertIn('tv.setTextSize(TypedValue.COMPLEX_UNIT_PX', r)
        # o numero solto em px, ligado em `textSize =`, foi a bagaceira da 1.1.54
        self.assertNotIn('fun sp(', r)

    def test_textos_dos_prints_passam_pelo_helper(self):
        # BotaoRenovacaoPremium: 3 textos desde que a legenda de RENOVE saiu (21/12).
        alvo = {'Premium.kt': 3, 'CartaoResumo.kt': 3, 'BotaoRenovacaoPremium.kt': 3}
        for nome, minimo in alvo.items():
            t = (BASE / nome).read_text()
            with self.subTest(arquivo=nome):
                self.assertGreaterEqual(t.count('Responsivo.tamanho('), minimo,
                                        f'{nome} ainda tem texto em sp puro')
                self.assertNotIn('Responsivo.sp(', t)

    def test_px_de_texto_nunca_vai_para_a_propriedade_textSize(self):
        """Regra geral que a 1.1.54 quebrou, agora travada para todo o codigo.

        `TextView.textSize =` mede em **sp**. Quem tem px em maos tem de chamar
        `setTextSize(COMPLEX_UNIT_PX, px)` (e' o que `AjusteTexto`, `EscalaTela` e
        `MainActivity` sempre fizeram). Ligar um valor j\u00e1 multiplicado pela
        densidade na propriedade faz o Android multiplicar de novo pela fonte do
        sistema: no Redmi Note 8 a letra saiu ~3x maior ("MODO / TESTE / \u00b7 Teste"
        em tres linhas, "Renova / r Premi / um"). `Paint.textSize` e' o caso
        inverso — em Paint o valor J\u00c1 e' px — entao o receptor paint./medidor.
        fica fora da conta.
        """
        proibido = re.compile(r'density|USp\(|COMPLEX_UNIT_PX')
        ruins = []
        for arq in sorted(JAVA.rglob('*.kt')):
            for n, linha in enumerate(arq.read_text(encoding='utf-8').splitlines(), 1):
                limpa = linha.lstrip()
                if limpa.startswith(('*', '//', '/*')):
                    continue
                m = re.search(r'([A-Za-z_][\w.]*\.)?textSize\s*=\s*([^;\n]+)', linha)
                if not m:
                    continue
                receptor = (m.group(1) or '').rstrip('.')
                if receptor.endswith(('paint', 'medidor')):
                    continue
                if proibido.search(m.group(2)):
                    ruins.append(f'{arq.name}:{n} textSize = {m.group(2).strip()[:56]}')
        self.assertEqual(ruins, [],
                         'px em TextView.textSize, que mede em sp - use '
                         'setTextSize(COMPLEX_UNIT_PX, px): ' + ' | '.join(ruins))

    def test_acessibilidade_global_continua_respeitada(self):
        e = (BASE / 'EscalaTela.kt').read_text()
        self.assertNotIn('configuracao.fontScale = 1f', e)
        self.assertNotIn('config.fontScale = 1f', e)


class NotasQueSomemTest(unittest.TestCase):
    """A janela 'O QUE MUDOU' mostrava a 3a, a 4a e a 8a notas.

    `Atualizacoes.linhasDeMudanca` filtrava `it.length in 8..400`: nota com mais
    de 400 caracteres era descartada em silencio. No print de 11/12 as 01:01 as
    duas primeiras notas da lista (494 e 444 caracteres) eram exatamente as da
    correcao da responsividade — e quem aparecia no lugar delas eram as
    seguintes. O teto saiu; o piso fica (linha curta demais nao e' nota, e'
    sobra de arquivo).
    """

    def test_toda_nota_do_changelog_passa_pelo_filtro(self):
        changelog = (APP.parent / 'resources/changelog.txt').read_text(encoding='utf-8')
        notas = [l[2:].strip() for l in changelog.splitlines() if l.startswith('\u27aa ')]
        self.assertGreaterEqual(len(notas), 80)
        corpo = (BASE / 'Atualizacoes.kt').read_text()
        i = corpo.index('private fun linhasDeMudanca')
        bloco = corpo[i:i + 1200]
        m = re.search(r'it\.length\s*(?:in\s*(\d+)\.\.(\d+)|>=\s*(\d+))', bloco)
        self.assertIsNotNone(m, 'o filtro de tamanho sumiu de linhasDeMudanca')
        piso = int(m.group(1) or m.group(3))
        teto = int(m.group(2)) if m.group(2) else 10 ** 9
        maior = max(len(n) for n in notas)
        self.assertLessEqual(maior, teto,
                             f'a maior nota tem {maior} caracteres e o teto e' + f'{teto}: ela sumiria da janela')
        self.assertTrue(all(len(n) >= piso for n in notas), 'nota abaixo do piso do filtro')

    def test_nao_ha_mais_teto_de_caracteres(self):
        corpo = (BASE / 'Atualizacoes.kt').read_text()
        self.assertNotIn('it.length in 8..400', corpo)


class QuebraNecessariaTest(unittest.TestCase):
    """Frases e etiquetas de codigo que estavam presas em uma linha so'.

    Mesmo motivo do print do Redmi Note 8 (dpi 460, 11/12/2026), do outro lado da
    fronteira: em aparelho estreito OU em idioma mais longo (it/fr/ru) o texto
    traduzido e' maior. Com `white-space:nowrap` ele nao vai para a linha de
    baixo — sai da tela. Isso valia para:

      * `.choice label`/`.rule-card label` do editor, onde mora a frase inteira
        "Enviar lista das opções como menu";
      * o chip de tipo da aba AVULSOS (`.task-type`), que divide a linha com a
        descricao da tarefa;
      * a etiqueta de tipo do guia (`summary .tag`), que nem espaco tem
        (RESPONDIDA_ENQUETE) — ai a saida e' `overflow-wrap`, nao quebra de linha.

    `nowrap` legitimamente continua onde ha' `text-overflow:ellipsis` (a linha de
    resumo corta de proposito) e em `flex-wrap:nowrap` (outra propriedade).
    """

    ASSETS = APP / 'app/src/main/assets'

    def _regra(self, texto, seletor):
        inicio = texto.index(seletor + '{')
        return texto[inicio:texto.index('}', inicio)]

    def test_frase_do_editor_pode_quebrar(self):
        html = (self.ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')
        regra = self._regra(html, '.choice label,.rule-card label')
        self.assertNotIn('white-space:nowrap', regra)
        self.assertIn('overflow-wrap:anywhere', regra)

    def test_chip_de_tipo_dos_avulsos_pode_quebrar(self):
        # a aba e' gerada: a correcao mora em tools/assets/avulso.css
        css = (APP / 'tools/assets/avulso.css').read_text(encoding='utf-8')
        regra = self._regra(css, '.task-type')
        self.assertNotIn('white-space:nowrap', regra)
        self.assertIn('white-space:normal', regra)
        self.assertIn('max-width:', regra)
        html = (self.ASSETS / 'tarefas-avulsas.html').read_text(encoding='utf-8')
        self.assertIn('white-space:normal', self._regra(html, '.task-type'))

    def test_nowrap_que_sobra_e_sempre_acompanhado_de_elipsis(self):
        """`nowrap` sem reticencias e' o defeito do print: corta no meio da palavra.

        Sao aceitos tres casos, cada um com o porque':
          * `text-overflow:ellipsis` / `overflow:hidden` — corta de proposito;
          * o MESMO seletor redeclarado depois com `white-space:normal` (costuma
            ser dentro de `@media`, ou seja: em tela estreita ja quebra);
          * `ACEITOS` abaixo, com justificativa explicita.
        Caso novo apareca aqui, a escolha e' consertar a tela ou escrever o
        motivo na lista — nunca relaxar o teste.
        """
        ACEITOS = {
            '.task-summary strong':
                'texto fixo e curto ("Tarefa 12"); o nowrap mantem o rotulo em uma linha, '
                'e a descricao ao lado ja tem reticencias',
            # O cabecalho do progresso tem nowrap DESDE o conserto das linhas
            # "[contato, 3/262, Fulano, ok]" (test_progresso_retoma_e_envio_recolhido):
            # la, quebrar no meio da palavra do nome do contato era pior que
            # encurtar a frase. As tres frases são curtas ("Progresso", "3/262",
            # "Em execucao") e a linha e flex-wrap:wrap — desce junto, nao estoura.
            '.progresso-titulo>span:first-child>span':
                'frase curta + linha com flex-wrap:wrap; quebrar no meio do nome foi'
                ' o defeito consertado antes',
            '.progresso-titulo .progresso-estado':
                'idem; o estado ("Em execucao") e\' de duas palavras no maximo',
        }
        for nome in ('tarefas-editor.html', 'tarefas-avulsas.html', 'ajuda-wca.html'):
            html = (self.ASSETS / nome).read_text(encoding='utf-8')
            regras = [(sel.strip(), corpo) for sel, corpo in re.findall(r'([^{}]+)\{([^}]*)\}', html)]
            solto = {}
            for sel, corpo in regras:          # ultima palavra de cada seletor vence
                if 'white-space:normal' in corpo:
                    solto[sel] = True
            for sel, corpo in regras:
                if 'white-space:nowrap' not in corpo or 'flex-wrap' in corpo:
                    continue
                with self.subTest(tela=nome, regra=sel[:52]):
                    ok = ('text-overflow:ellipsis' in corpo or 'overflow:hidden' in corpo
                          or solto.get(sel) or sel in ACEITOS)
                    self.assertTrue(ok, f'{nome}: {sel[:52]} proibe a quebra sem reticencia '
                                        'e sem override — vai cortar no meio da palavra')


class NenhumTextoMedidoEmSp(unittest.TestCase):
    """21/12 (aparelho do testador, MIUI com fonte de fabrica > 100%): as telas
    NATIVAS ficaram "muito esquisitas" porque textos medidos em sp (`textSize =`)
    cresciam com a fonte do aparelho. O caminho unico e' Responsivo.tamanho()
    (px a partir da densidade do projeto). Este teste varre TODOS os arquivos e
    nao deixa nenhum sp escapar — e' a garantia de "aplicar em todas as telas"."""

    def test_nao_sobra_nenhum_text_size_em_sp(self):
        import re
        sobras = []
        for arq in sorted(BASE.glob('*.kt')):
            for i, linha in enumerate(arq.read_text(encoding='utf-8').splitlines(), 1):
                if re.search(r'textSize\s*=\s*\d', linha) and 'paint' not in linha and 'medidor' not in linha:
                    sobras.append(f'{arq.name}:{i}: {linha.strip()[:70]}')
        self.assertEqual(sobras, [], 'textSize em sp (cresce com a fonte do aparelho):\n  ' + '\n  '.join(sobras))

    def test_o_caminho_unico_existe(self):
        resp = (BASE / 'Responsivo.kt').read_text(encoding='utf-8')
        self.assertIn('fun tamanho(tv: TextView, valorSp: Float)', resp)
        self.assertIn('COMPLEX_UNIT_PX, valorSp * tv.resources.displayMetrics.density', resp)


if __name__ == '__main__':
    unittest.main()


class EscalaSemSaturacao(unittest.TestCase):
    """21/12, o print do Android 14: "colocando 80 para 136 nao mudou em nada" e a
    tela "gigante" eram o coerceIn(120..960) saturando -- todo valor do slider caia
    no teto de 960 dpi. O limite agora entra na densidade de DESENHO ja' dividida
    pela maior escala (curso completo garantido), a base guardada se auto-cura a
    cada abertura e a janela aberta re-renderiza num contexto com a escala atual."""

    def setUp(self):
        self.escala = (BASE / 'EscalaTela.kt').read_text(encoding='utf-8')
        self.config = (BASE / 'ConfiguracoesApp.kt').read_text(encoding='utf-8')

    def test_o_limite_reserva_folga_para_a_escala_do_usuario(self):
        self.assertIn('private fun densidadeFinal(', self.escala)
        self.assertIn('DENSIDADE_MINIMA / ESCALA_USUARIO_MIN', self.escala)
        self.assertIn('DENSIDADE_MAXIMA / ESCALA_USUARIO_MAX', self.escala)
        # aplicar, aplicarAoVivo e contextoComEscala passam pela mesma receita
        self.assertGreaterEqual(self.escala.count('densidadeFinal('), 4)

    def test_a_base_guardada_se_auto_cura_a_cada_abertura(self):
        self.assertIn('putInt(CHAVE_DPI_BASE, bruto).commit()', self.escala)
        # largura reserva quando o widthPixels vem zerado no attachBaseContext
        self.assertIn('Resources.getSystem().displayMetrics.widthPixels', self.escala)
        # guarda assimetrica: 0,2..1,4 -- para baixo compensa densidade inflada;
        # para cima preserva a decisao do tablet (nao espremer layout de celular)
        self.assertIn('fator !in 0.2f..1.4f', self.escala)

    def test_janela_aberta_re_renderiza_com_a_escala_atual(self):
        self.assertIn('fun contextoComEscala(base: Context)', self.escala)
        self.assertIn('var ctx: android.content.Context = EscalaTela.contextoComEscala(activity)', self.config)
        self.assertIn('ctx = EscalaTela.contextoComEscala(activity)', self.config)
        self.assertIn('TextView(ctx)', self.config)
        self.assertIn('fun dp(n:Int)=(n*ctx.resources.displayMetrics.density).toInt()', self.config)
        # janelas de dialogo continuam no activity (token de janela)
        self.assertIn('DialogoAnimado(activity)', self.config)


if __name__ == '__main__':
    unittest.main()
