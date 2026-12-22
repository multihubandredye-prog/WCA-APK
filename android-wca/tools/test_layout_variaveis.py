# -*- coding: utf-8 -*-
"""Guardas do cartao da tarefa: a linha do botao VARIÁVEIS e a janela de variaveis.

Nasceu das duas capturas de tela de 10/12, 15:46:
  - "o botao ficou desproporcional, ta emendado junto com a linha da caixa de texto";
  - "quando o keyboard esta aberto meio que bagunca toda a tela";
  - "tem que alterar atraves do tema" e "nao sei se foi adicionado todas essas novas
    questoes as traducoes".

Cada guarda le o CSS/JS literal de tarefas-editor.html. O arquivo nao passa por build:
o que esta escrito ali e exatamente o que o WebView executa, entao uma guarda de texto
pega a regressao antes de publicar. A conferencia de pixel esta em
tools/render_janela_variaveis.py (roda na maquina, nao no runner do CI, que nao tem
chromium - por isso as duas camadas existem).

A prova de que cada guarda morde esta em tools/mutacao_layout_variaveis.py.
"""
from __future__ import annotations

import collections
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
EDITOR = RAIZ / "app/src/main/assets/tarefas-editor.html"
TEMA = RAIZ / "app/src/main/java/com/wca/independente/TemaWca.kt"
IDIOMAS = ("pt", "en", "fr", "it", "ru")
BRUTO = EDITOR.read_text(encoding="utf-8")
CSS = "\n".join(re.findall(r"<style[^>]*>(.*?)</style>", BRUTO, re.S))
FUNCJS = BRUTO[BRUTO.find("<script>"):]


def regras(seletor: str):
    """Todas as declaracoes exatas daquele seletor, na ordem do arquivo."""
    return re.findall(r"(?<![\w.>-])" + re.escape(seletor) + r"\s*\{([^}]*)\}", CSS)


def regra(seletor: str) -> str:
    """A ultima: e' a que vence a cascata quando a especificidade e' a mesma."""
    achadas = regras(seletor)
    assert achadas, f"nenhuma regra CSS para {seletor}"
    return achadas[-1]


def regra_vencedora(seletor: str, propriedade: str) -> str:
    """Ultima regra do seletor que define a propriedade: quem manda na cascata."""
    candidatas = [c for c in regras(seletor) if re.search(r"[\s;{]?" + propriedade + r":", c)]
    assert candidatas, f"{seletor} nao define {propriedade}"
    return candidatas[-1]


def funcao(nome: str) -> str:
    """Corpo de `function nome(...)` em tarefas-editor.html, fechado por chaves."""
    m = re.search(r"\bfunction\s+" + re.escape(nome) + r"\s*\([^)]*\)\s*\{", FUNCJS)
    assert m, f"funcao {nameText} nao existe no editor"
    i, saldo = m.end() - 1, 0
    while i < len(FUNCJS):
        c = FUNCJS[i]
        if c == "{":
            saldo += 1
        elif c == "}":
            saldo -= 1
            if saldo == 0:
                return FUNCJS[m.start():i + 1]
        i += 1
    raise AssertionError(f"{nome} sem fim")


class LinhaDoBotaoTest(unittest.TestCase):
    def test_a_linha_tem_ar_em_cima_e_embaixo(self):
        """O botao nao pode colar na caixa: margem vertical dos dois lados (print 15:46)."""
        css = regra(".var-line").replace(" ", "")
        self.assertIn("align-items:center", css, "sem center o pill flutua na linha")
        self.assertIn("justify-content:space-between", css, "sem space-between os dois filhos amontoam")
        m = re.search(r"margin:([\d.]+)rem([\d.]+)rem", css)
        self.assertIsNotNone(m, f".var-line sem margem vertical explicita: {css[:120]}")
        topo, fundo = float(m.group(1)), float(m.group(2))
        self.assertGreaterEqual(topo, 0.9, f"margem de cima pequena: {topo}rem")
        self.assertGreaterEqual(fundo, 0.6, f"margem de baixo pequena: {fundo}rem")

    def test_a_dica_da_esquerda_existe_e_e_traduzida(self):
        corpo = funcao("variablesBox")
        self.assertIn(".var-hint{", CSS, "a classe .var-hint nao tem CSS")
        self.assertIn("min-width:0", regra(".var-hint"), "sem min-width a dica esmaga o botao")
        self.assertIn("row.append(el('span',tr('Toque para inserir no texto'),'var-hint'),abrir)", corpo,
                      "a dica sumiu da linha: sobra um botao solto a direita")

    def test_o_botao_e_pill_na_escala_do_arquivo(self):
        css = regra(".var-line>button")
        limpo = css.replace(" ", "")
        m_raio = re.search(r"border-radius:([\d.]+)rem", css)
        self.assertIsNotNone(m_raio, "o botao voltou a ser retangulo quadrado")
        self.assertGreaterEqual(float(m_raio.group(1)), 20,
                                "raio abaixo de 20rem nao fecha a pilula: %srem" % m_raio.group(1))
        self.assertNotIn("px", css, "px no CSS: o projeto so usa rem (test_telas_rem)")
        m = re.search(r"padding:([\d.]+)rem\s+([\d.]+)rem", css)
        self.assertIsNotNone(m, f"padding do botao sumiu: {css[:120]}")
        # o botao padrao do arquivo usa padding 1.1rem 1.5rem; o pill tem de ficar na mesma ordem
        self.assertGreaterEqual(float(m.group(1)), 0.5, "padding vertical minusculo")
        self.assertGreaterEqual(float(m.group(2)), 1.2, "padding horizontal minusculo")
        f = re.search(r"font-size:([\d.]+)rem", css)
        self.assertIsNotNone(f, "font-size do botao sumiu")
        self.assertGreaterEqual(float(f.group(1)), 1.3,
                                f"botao menor que os vizinhos: {f.group(1)}rem")
        self.assertTrue("flex:none" in limpo or "flex:00auto" in limpo,
                        "sem flex:none o botao estica e empurra a caixa")
        self.assertIn("margin:0", limpo, "herdou a margem do button global e desalinhou a linha")


class PaletaTest(unittest.TestCase):
    def hexes_usados(self):
        """Cor do projeto = hex que aparece mais de uma vez em qualquer tela do app.

        TemaWca.reescreverSoEstilo varre todo o CSS e mapeia por peso (claro/escuro), entao
        um hex que so existe numa regra nova e' risco: em outro tema pode virar ilegivel.
        """
        achados = []
        for arquivo in sorted((RAIZ / "app/src/main/assets").glob("*.html")):
            achados += re.findall(r"#[0-9a-fA-F]{6}\b", arquivo.read_text(encoding="utf-8"))
        contador = collections.Counter(h.lower() for h in achados)
        return {h for h, n in contador.items() if n >= 2}, contador

    def test_o_conjunto_novo_so_usa_cor_que_o_aplicativo_ja_conhece(self):
        """Cor nova = cor que o TemaWca nao mapeia = tela errada em outro tema."""
        conhecidos, _ = self.hexes_usados()
        self.assertGreater(len(conhecidos), 10, "a leitura da paleta falhou")
        for seletor in (".var-line>button", ".var-hint", ".var-close svg", ".var-dialog", ".var-item",
                        ".var-alias", ".var-group h3", ".var-item code"):
            for hex_ in re.findall(r"#[0-9a-fA-F]{6}\b", regra(seletor)):
                self.assertIn(hex_, conhecidos, f"{seletor}: cor {hex_} nunca usada no app")

    def test_o_conjunto_nao_usa_cor_fora_de_hex(self):
        """TemaWca so reescreve hex dentro de <style>: rgb()/hsl() ficariam presos no escuro."""
        for seletor in (".var-line>button", ".var-hint", ".var-close svg", ".var-alias", ".var-group h3"):
            css = regra(seletor)
            self.assertNotIn("rgb(", css, f"{seletor}: cor em rgb() nao passa pelo tema")
            self.assertNotIn("hsl(", css, f"{seletor}: cor em hsl() nao passa pelo tema")

    def test_o_tema_reescreve_as_cores_do_style(self):
        """Sem aplicarHtml() nada disso obedece ao TemaWca - e o pedido do usuario."""
        kotlin = TEMA.read_text(encoding="utf-8")
        self.assertIn("fun aplicarHtml", kotlin, "TemaWca perdeu aplicarHtml()")
        bloco = funcao_kotlin(kotlin, "aplicarHtml")
        self.assertIn("style", bloco, "aplicarHtml nao delimita <style>: reescreveria texto comum")
        self.assertIn("[a-zA-Z-]", bloco, "aplicarHtml perdeu a expressao das declarations")

    def test_o_X_do_fechar_e_desenhado(self):
        """Sem esta regra o botao aparecia como um quadrado vazio no print de 15:46."""
        css = regra(".var-close svg")
        self.assertIn("fill:none", css.replace(" ", ""), "svg com fill desenha bloco, nao traco")
        self.assertIn("stroke:", css, "svg sem stroke: o X nao aparece (icone some)")
        m = re.search(r"width:([\d.]+)rem", css)
        self.assertIsNotNone(m, "svg sem largura: o icone nao e desenhado")
        self.assertGreaterEqual(float(m.group(1)), 2.0, "icone minusculo dentro do botao")
        self.assertIn(".var-close:hover svg", CSS, "o X nao da retorno de accentuacao no toque")


class JanelaComTecladoTest(unittest.TestCase):
    def test_toda_altura_maxima_passa_por_wca_vv(self):
        """100vh nao encolhe com o teclado em varios aparelhos; --wca-vv encolhe."""
        vistas = 0
        for css in regras(".var-dialog"):
            if "max-height" not in css:
                continue
            vistas += 1
            altura = re.search(r"max-height:([^;}]+)", css).group(1)
            self.assertIn("--wca-vv", altura, f"max-height {altura!r} ignora o teclado")
        self.assertGreaterEqual(vistas, 2, "as regras de altura da janela sumiram")

    def test_a_regra_que_vence_usa_o_token(self):
        """A cascata ja derrubou esse conserto uma vez: a ultima regra e a que vale."""
        vitoria = regra_vencedora(".var-dialog", "max-height")
        self.assertIn("--wca-vv", re.search(r"max-height:([^;}]+)", vitoria).group(1))
        for css in regras(".var-dialog"):
            self.assertNotIn("92vh", css, "voltou o max-height:92vh, que passa do teclado")

    def test_cabecalho_busca_e_rodape_nao_sao_esmagados(self):
        for seletor in (".var-head", ".var-search", ".var-footer"):
            limpo = regra(seletor).replace(" ", "")
            self.assertIn("flex:00auto", limpo,
                          f"{seletor} encolhe com o teclado: {regra(seletor)[:90]}")

    def test_a_janela_nao_abre_com_o_teclado_na_mao(self):
        """search.focus() ao abrir forcava o teclado e deixava ~4 linhas visiveis."""
        self.assertNotIn("search.focus()", funcao("openVariablesWindow").replace(" ", ""),
                         "a janela voltou a focar a busca ao abrir")

    def test_encaixar_janelas_so_mexe_no_scroll_da_janela(self):
        corpo = funcao("encaixarWindow")
        self.assertIn("manterFieldVisible(active,no)", corpo.replace(" ", ""))
        self.assertNotIn("scrollIntoView", corpo,
                         "scrollIntoView rola a pagina atras do overlay e embaralha a tela")

    def test_manter_campo_visivel_procura_o_rolador_interno(self):
        corpo = funcao("manterFieldVisible")
        self.assertIn("overflowY", corpo, "sem olhar overflow a funcao nao acha a lista rolavel")
        self.assertIn("scrollTop+=", corpo.replace(" ", ""), "sem scrollTop interno ela rola a pagina")
        self.assertIn("getBoundingClientRect", corpo.replace(" ", ""), "nao compara com o quadro da janela")

    def test_o_overlay_de_variaveis_esta_lista_para_o_teclado(self):
        m = re.search(r"const KEYBOARD_WINDOWS='([^']*)'", BRUTO)
        self.assertIsNotNone(m)
        self.assertIn(".var-overlay", m.group(1), "a janela de variaveis ficou de fora do encaixe")


class ChamadasTest(unittest.TestCase):
    def test_a_linha_entra_antes_da_caixa(self):
        corpo = funcao("variablesBox")
        self.assertIn("insertBefore(row,first)", corpo.replace(" ", ""),
                      "a linha voltou para o pe do cartao")
        self.assertIn("variablesBox(box)", BRUTO, "o cartao de tarefa parou de montar a linha")

    def test_a_aba_avulsa_oferece_so_o_texto_da_pessoa(self):
        # 1.1.95: o botao voltou para a aba ENVIOS -- la nao ha aviso acionando, mas a variavel
        # que a pessoa criou tem texto proprio e o motor troca em qualquer tarefa. O que continua
        # proibido e a lista do evento entrar naquela janela: quem abre so' ve os nomes criados.
        corpo = funcao("variablesBox")
        self.assertNotIn("window.standaloneTab", corpo,
                         "variablesBox esconde o botao na aba avulsa de novo")
        janela = funcao("openVariablesWindow").replace(" ", "")
        # 16/12: o bloco do evento passou a olhar tambem o perfil (onlyWarning), mas a porta de
        # entrada continua sendo !naAvulsa -- na aba ENVIOS nada do evento entra.
        for target in ("naStandalone?'minhas':'evento'", "if(id==='evento'&&naStandalone)return",
                     "if(!naStandalone)VARIABLE_GROUPS.forEach", "if(!naStandalone&&!onlyWarning){"):
            self.assertIn(target, janela, "a janela oferece variavel do evento na aba ENVIOS: " + target)

    def test_a_linha_sozinha_nao_se_repete_no_cartao(self):
        corpo = funcao("variablesBox")
        self.assertIn("dataset.vars", corpo.replace(" ", ""),
                      "sem trava, um re-render empilha linhas de variaveis no mesmo cartao")


def funcao_kotlin(texto: str, nome: str) -> str:
    m = re.search(r"\bfun\s+" + re.escape(nome) + r"\s*\([^)]*\)[^{]*\{", texto)
    assert m, f"fun {nome} nao existe no Kotlin"
    i, saldo = m.end() - 1, 0
    while i < len(texto):
        c = texto[i]
        if c == "{":
            saldo += 1
        elif c == "}":
            saldo -= 1
            if saldo == 0:
                return texto[m.start():i + 1]
        i += 1
    raise AssertionError(f"{nome} sem fim")


class CatalogoTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        base = RAIZ / "app/src/main/assets/idiomas"
        cls.catalogos = {i: json.loads((base / f"{i}.json").read_text(encoding="utf-8")) for i in IDIOMAS}

    def test_a_dica_existe_nos_cinco_idiomas(self):
        chave = "Toque para inserir no texto"
        for idioma, catalogo in self.catalogos.items():
            self.assertIn(chave, catalogo, f"{idioma}.json sem a chave da dica")
            self.assertTrue(catalogo[chave].strip(), f"{idioma}.json com valor vazio")

    def test_toda_string_tr_do_editor_esta_no_catalogo(self):
        """Falta a chave => a janela sai em portugues mesmo com o app em outro idioma."""
        faltando = {}
        for m in re.finditer(r"tr\(\s*'((?:\\.|[^'\\])*)'", FUNCJS):
            chave = m.group(1)
            if not chave or chave in self.catalogos["pt"]:
                continue
            faltando[chave] = FUNCJS[:m.start()].count("\n")
        self.assertEqual(faltando, {}, f"chaves tr() fora do catalogo: {faltando}")

    def test_os_cinco_catalogos_tem_o_mesmo_conjunto(self):
        refer = sorted(self.catalogos["pt"])
        for idioma in IDIOMAS[1:]:
            self.assertEqual(sorted(self.catalogos[idioma]), refer, f"{idioma}.json divergente de pt.json")

    def test_o_catalogo_pt_nao_repete_chave(self):
        bruto = (RAIZ / "app/src/main/assets/idiomas/pt.json").read_text(encoding="utf-8")
        chaves = re.findall(r'^\s*"((?:\\.|[^"\\])*)"\s*:', bruto, re.M)
        duplicadas = [k for k, n in collections.Counter(chaves).items() if n > 1]
        self.assertEqual(duplicadas, [], f"chaves repetidas em pt.json: {duplicadas[:5]}")


class EstouroTest(unittest.TestCase):
    """Nome tecnico longo nao pode sair da caixa, nem titulo de secao nascer na moldura.

    Das capturas de 10/12, 16:22: `{poll_response_options_count}` atravessava a borda
    direita do cartao em dez itens, e os titulos "Outras" / "Perfil e dispositivo"
    comecavam antes do texto dos cartoes, dando a impressao de corte. As duas coisas sao
    de CSS: a grade era estreita demais (minmax 20rem) e nenhuma das linhas quebrava --
    `{poll_response_options_count}` e' uma palavra so, sem ponto de quebra.
    """

    def chaves_mostradas(self):
        ini = BRUTO.index("const EVENT_VARIABLES=[")
        fim = BRUTO.index("const CROSS_VARIABLES=[")
        bloco = BRUTO[ini:fim] + BRUTO[fim:BRUTO.index("];", fim) + 2]
        return re.findall(r"'([a-z_]{3,})'", bloco)

    def test_a_maior_chave_e_longa_o_suficiente_para_morrer_na_estreita(self):
        """A guarda so' faz sentido porque existe chave de 27+ caracteres na lista."""
        maior = max(self.chaves_mostradas(), key=len)
        self.assertGreaterEqual(len(maior), 26,
                                f"a lista de variaveis encolheu ({maior}); a causa do estouro sumiu")

    def test_a_grade_e_larga_para_o_nome_e_a_chave_juntos(self):
        m = re.search(r"minmax\(([\d.]+)rem", regra_vencedora(".var-grid", "grid-template-columns"))
        self.assertIsNotNone(m, "a grade perdeu o minmax")
        self.assertGreaterEqual(float(m.group(1)), 26,
                                f"coluna de {m.group(1)}rem: {self.chaves_mostradas()[0]} nao cabe e estoura")

    def test_a_chave_e_o_apelido_quebram_dentro_do_cartao(self):
        """Sem overflow-wrap a chave e' uma palavra so: ela empurra a borda e sai do box."""
        # 1.1.95: `.var-row .var-item` passou a valer por ultimo na cascata. 1.1.96: o cartao
        # compacto da aba MINHAS VARIÁVEIS e' essa regra -- entao o min-width:0 tem que estar em
        # CADA regra do cartao, nao no conjunto: senao a dos criadas esconde o sumico da outra.
        todas = regras(".var-item")
        self.assertTrue(todas, "sumiu a regra do cartao de variavel")
        for d in todas:
            self.assertIn("min-width:0", d,
                          "sem min-width:0 o cartao nao encolhe e a palavra longa fura a grade: " + d[:80])
        for d in todas:
            self.assertNotRegex(d, r"min-width:\s*(?!0)[1-9]",
                                "uma regra posterior do cartao voltou a travar a largura: " + d)
        quebrado = False
        for css in regras(".var-item strong,.var-item code") + regras(".var-item code") + regras(".var-item strong"):
            if "overflow-wrap:anywhere" in css.replace(" ", "") or "word-break:break-word" in css.replace(" ", ""):
                quebrado = True
        self.assertTrue(quebrado, "a chave voltou a nao quebrar dentro do cartao")
        alias = regra(".var-alias").replace(" ", "")
        self.assertIn("overflow-wrap:anywhere", alias, "a linha de apelidos pode estourar")
        self.assertLessEqual(float(re.search(r"font-size:([\d.]+)rem", regra(".var-alias")).group(1)),
                            float(re.search(r"font-size:([\d.]+)rem", regra(".var-item code")).group(1)),
                            "o apelido nao pode gritar mais alto que a chave")

    def test_o_titulo_da_secao_alinha_com_o_texto_do_cartao(self):
        """O h3 comeca exatamente onde comeca o texto do cartao: borda + padding de dentro."""
        h3 = regra(".var-group h3").replace(" ", "")
        item = regra(".var-item").replace(" ", "")
        m_pad = re.search(r"padding-left:([\d.]+)rem", h3)
        self.assertIsNotNone(m_pad, "sem padding-left o titulo fica solto a esquerda dos cartoes")
        borda = float(re.search(r"border:\.([\d]+)rem", item).group(1)) / 100 if re.search(r"border:\.([\d]+)rem", item) else 0.14
        padding = re.search(r"padding:([\d.]+)rem\s+([\d.]+)rem", item)
        interno = borda + float(padding.group(2)) if padding else borda + 1.0
        self.assertAlmostEqual(float(m_pad.group(1)), interno, delta=0.02,
                               msg=f"titulo em {m_pad.group(1)}rem, texto do cartao em {interno}rem")

    def test_nenhuma_lista_do_DOM_recebe_metodo_de_array(self):
        """`.children` e HTMLCollection: `.children.some()` lancava TypeError na busca, e as
        secoes vazias nunca sumiam -- por isso a busca parecia nao achar o nome de ninguem."""
        corpo = FUNCJS
        ruins = re.findall(r"\.children\s*\.\s*(some|every|filter|map|find|findIndex|reduce|flatMap|includes|indexOf|slice|at|join)\s*\(",
                           corpo)
        self.assertEqual(ruins, [], f"HTMLCollection chamado como array: {set(ruins)}")

    def test_a_busca_esconde_a_secao_inteira(self):
        js = funcao("filtrar")
        self.assertIn("[...s.grid.children]", js.replace(" ", ""),
                      "a contagem de itens visiveis nao usa o espalhamento: volta o TypeError")


class CartoesCompactosTest(unittest.TestCase):
    """1.1.96: no print das 23:56 a lista de variaveis criadas virou uma parede.

    A janela agora e' grade de cartoes pequenos (nome em cima, texto cortado) com EDITAR e
    REMOVER so' no cartao aberto, e a ficha de criar cabe numa linha. Estas guardas seguram
    o desenho: cada uma delas refaz o inchaco se for embora.
    """

    def test_a_lista_e_grade_de_duas_colunas_e_nao_pilha(self):
        corpo = regra_vencedora(".var-my", "grid-template-columns")
        self.assertIn("repeat(auto-fill", corpo,
                      "a lista das criadas deixou de abrir colunas conforme a largura")
        m = re.search(r"minmax\((\d+(?:\.\d+)?)rem", corpo)
        self.assertTrue(m, "a grade das criadas nao diz a largura minima da coluna: " + corpo)
        self.assertLessEqual(float(m.group(1)), 28.0,
                             f"coluna de {m.group(1)}rem nao caber em duas na janela")
        self.assertIn("display:grid", regra(".var-my"), ".var-my nao e' mais grade")
        self.assertNotIn(".var-coluna", CSS,
                         "a pilha velha de linhas inteiras voltou para o estilo")

    def regra_exata(self, seletor):
        """A regra cujo seletor e' exatamente este -- 'regra()' tambem casa '.x .y .var-actions'."""
        achadas = []
        for prelude, corpo in re.findall(r"([^{}]*)\{([^{}]*)\}", CSS):
            ultimo = prelude.strip().splitlines()[-1].strip() if prelude.strip() else ""
            if ultimo == seletor:
                achadas.append(corpo)
        assert achadas, f"nenhuma regra exata para {seletor}"
        return achadas[-1]

    def test_um_cartao_aberto_por_vezes(self):
        self.assertIn("display:none", self.regra_exata(".var-actions"),
                      "EDITAR e REMOVER nasceram a vista de novo, em todo cartao")
        abertas = regras(".var-row[data-var-aberta='1'] .var-actions")
        self.assertTrue(abertas and any("display:flex" in c for c in abertas),
                        "abrir o cartao nao mostra os botoes")
        janela = funcao("openVariablesWindow")
        for ancora in ("toggleManagement", "closeManagement", "dataset.varGerir", "aria-expanded"):
            self.assertIn(ancora, janela, f"a janela perdeu {ancora}")
        self.assertIn("closeManagement();if(aberto)return", janela,
                      "tocar no segundo cartao deixou os dois abertos")
        self.assertIn("gridMy.textContent='';rowMy.length=0;gerirNo=null;manageButton=null;",
                      janela, "um redraw ia deixar o estado de cartao aberto pointing to node morto")

    def test_o_texto_cortado_devolve_o_inteiro(self):
        for seletor in (".var-uso", ".var-row .var-item strong"):
            corpo = regra(seletor)
            self.assertIn("white-space:nowrap", corpo, f"{seletor} nao corta mais")
            for propriedade in ("overflow:hidden", "text-overflow:ellipsis"):
                self.assertIn(propriedade, corpo, f"{seletor} corta sem {propriedade}")
        self.assertIn("usoTxt.title=String(p.valor", funcao("openVariablesWindow"),
                      "o texto cortado em reticencias nao tem o inteiro atras do toque longo")
        self.assertIn("b.title='{'+p.nameText", funcao("openVariablesWindow"),
                      "o nome cortado perdeu a chave no toque longo")

    def test_o_botao_de_abrir_e_grande_o_suficiente(self):
        corpo = regra(".var-gestor")
        for propriedade in ("min-width", "min-height"):
            m = re.search(propriedade + r":(\d+(?:\.\d+)?)rem", corpo)
            self.assertTrue(m, f".var-gestor sem {propriedade}: {corpo}")
            self.assertGreaterEqual(float(m.group(1)), 4.2,
                                    f".var-gestor com {m.group(1)}rem de {propriedade} e dedo errado")

    def test_a_ficha_cabe_numa_linha(self):
        self.assertIn("display:grid", regra(".var-new"), "a ficha de criar voltou a empilhar")
        self.assertIn("repeat(auto-fit", regra_vencedora(".var-new", "grid-template-columns"),
                      "sem auto-fit a ficha nao deita numa linha quando ha espaco")
        self.assertIn("height:5.4rem", regra(".var-value"),
                      "a caixa de texto voltou a ser bloco alto dentro da ficha")
        self.assertNotIn("min-height:9", regra(".var-value"), ".var-value inchou de novo")

    def test_a_nota_do_texto_so_aparece_quem_usa(self):
        janela = funcao("openVariablesWindow")
        self.assertIn("recadoValue.hidden=true;", janela, "a nota nasceu a vista de novo")
        self.assertIn("valueField.oninput", janela, "escrever uma chave nao chama a nota")
        self.assertIn("\\x7B", janela,
                      "a nota passou a procurar a chave de variavel em outra coisa")

    def test_o_pe_da_janela_acompanha_a_aba_sem_engolir_o_contador(self):
        janela = funcao("openVariablesWindow")
        self.assertIn("MY_VARS_FOOTER", janela, "a aba das criadas voltou a dizer que o valor chega do aviso")
        ajustar = janela[janela.index("function adjustFooter()"):]
        ajustar = ajustar[:ajustar.index("}") + 1]
        self.assertIn("footer.append(account)", ajustar,
                      "trocar a frase do pe' com textContent= apaga o contador de inseridas")
        mostrar = janela[janela.index("function showTab(id)"):]
        mostrar = mostrar[:mostrar.index("filtrar()") + len("filtrar()")]
        self.assertIn("adjustFooter()", mostrar, "trocar de aba nao trocou a frase do pe'")

    def blocos_de_estilo(self):
        """Todo CSS do app: <style> das telas + os parciais que tools/gerar_avulsas.py injeta.

        Varredura feita em 11/12 (1.1.96) pegou dois comentarios assim: um aberto na 1.1.93 que
        engoliu ".submenu-card" inteiro e um "*/" sem abertura em tools/assets/avulso.css que
        derrubava "body.aba-avulsa .card".
        """
        blocos = []
        for arquivo in sorted((RAIZ / "app/src/main/assets").glob("*.html")):
            for numero, bloco in enumerate(re.findall(r"<style[^>]*>(.*?)</style>",
                                                      arquivo.read_text(encoding="utf-8"), re.S)):
                blocos.append((f"{arquivo.name} <style>#{numero}", bloco))
        for arquivo in sorted((RAIZ / "tools" / "assets").glob("*.css")):
            blocos.append((arquivo.name, arquivo.read_text(encoding="utf-8")))
        self.assertGreater(len(blocos), 5, "a varredura de estilo nao achou as telas do app")
        return blocos

    def test_nenhum_comentario_de_css_engole_a_regra_seguinte(self):
        """Barra dupla nao e' comentario em CSS, e '/*' dentro de '/*' fecha no primeiro '*/'."""
        for nome, bloco in self.blocos_de_estilo():
            numero = nome
            saldo_aberto = False
            i = 0
            while i < len(bloco):
                par = bloco[i:i + 2]
                if par == "/*":
                    self.assertFalse(saldo_aberto,
                                     f"{nome}: comentario aberto dentro de outro comentario "
                                     f"(posicao {i}) -- o navegador fecha no primeiro '*/' e a regra "
                                     f"seguinte vira seletor")
                    saldo_aberto = True
                    i += 2
                    continue
                if par == "*/":
                    self.assertTrue(saldo_aberto, f"{nome}: '*/' sem comentario aberto")
                    saldo_aberto = False
                    i += 2
                    continue
                if par == "//" and not saldo_aberto:
                    inicio = bloco.rfind("\n", 0, i) + 1
                    self.fail(f"{nome}: barra dupla em {bloco[inicio:i+40]!r} nao e' comentario de "
                              f"CSS -- o navegador descarta a linha e a regra seguinte vira seletor")
                i += 1
            self.assertFalse(saldo_aberto, f"{nome}: comentario que nunca fecha")

    def test_as_cores_novas_do_painel_ja_sao_do_aplicativo(self):
        """TemaWca so' reescreve hex que ele ja' mapeia: cor nova no painel = tema quebrado.

        A contagem exige tres aparições porque tarefas-avulsas.html e' espelho do editor: duas
        sairiam do proprio par, tres querem dizer que a cor ja' mora em outro lugar do app.
        """
        import collections
        contador = collections.Counter()
        for arquivo in sorted((RAIZ / "app/src/main/assets").glob("*.html")):
            contador.update(h.lower() for h in
                            re.findall(r"#[0-9a-fA-F]{6}\b", arquivo.read_text(encoding="utf-8")))
        conhecidos = {h for h, n in contador.items() if n >= 3}
        self.assertGreater(len(conhecidos), 10, "a leitura da paleta falhou")
        for seletor in (".var-my", ".var-row", ".var-row[data-var-aberta='1']", ".var-top",
                        ".var-gestor", ".var-actions", ".var-new", ".var-uso", ".var-total",
                        ".var-buttons", ".var-row .var-item", ".var-row .var-item strong"):
            achadas = regras(seletor)
            self.assertTrue(achadas, f"sumiu a regra de estilo {seletor}")
            for hex_ in re.findall(r"#[0-9a-fA-F]{6}\b", "".join(achadas)):
                self.assertIn(hex_, conhecidos, f"{seletor}: cor {hex_} nunca usada no app")


class InserirEFechaTest(unittest.TestCase):
    """Um toque no cartao = insere e fecha (pedido de 10/12, 18:05).

    A prova de comportamento -- que o overlay sai do DOM, que o texto entra na caixa, que
    o foco volta e que reabrir nao perde nada -- esta em tools/provar_insercao_fecha.py
    (chromium, roda na maquina). Esta guarda e' o cinto: no CI, sem chromium, ela morre
    se alguem tirar o fechar() do clique.
    """

    def test_o_toque_no_cartao_fecha_o_aviso(self):
        # 1.1.95: os dois cartoes (nome do aviso e nome criado) passam pela mesma porta,
        # insertIntoField. O item() do aviso so' chama ela -- se a porta sumir, some o fechar.
        self.assertIn("insertIntoField(", funcao("item"), "o cartao do evento saiu da porta unica")
        js = funcao("insertIntoField")
        self.assertIn("insertVariable(target,", js, "o cartao precisa inserir no target")
        i = js.index("insertVariable(target,")
        j = js.index("fechar();", i)
        self.assertLess(i, j, "o fechar() vem antes da insercao: a janela fecha sem escrever nada")
        self.assertIn("target", js[i:j], "tem que inserir no target e so depois fechar")

    def test_sem_target_o_aviso_continua_aberto(self):
        """Fechar em cima de um toque que nao inseriu nada deixaria a pessoa sem nada."""
        js = funcao("insertIntoField").replace(" ", "")
        sem_target = js[js.index("if(!target){"):js.index("insertVariable(target,")]
        self.assertIn("return", sem_target, "sem target tem que sair antes do fechar()")
        self.assertNotIn("fechar();", sem_target, "fechar sem inserir = toque que nao faz nada")


if __name__ == "__main__":
    unittest.main(verbosity=2)
