# -*- coding: utf-8 -*-
"""Mensagem com botões interativos (051/053/055) e o gatilho de clique.

Cobre as quatro decisões do pedido:
  * o gatilho casa pelo ID **ou** pelo texto do botão;
  * o clique também avança os menus do perfil;
  * a tarefa aparece nas duas abas (ENVIOS e EDITAR PERFIL);
  * a imagem do cabeçalho aceita galeria ou URL.

Os testes leem o código-fonte: não há Kotlin/SDK nesta máquina, quem compila é
o workflow do GitHub Actions.
"""
import json
import re
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
JAVA = RAIZ / "app/src/main/java/com/wca/independente"
TAREFAS = JAVA / "tarefas"
ASSETS = RAIZ / "app/src/main/assets"


def ler(caminho):
    return Path(caminho).read_text(encoding="utf-8")


def corpo_da_funcao(fonte, assinatura):
    """Devolve o trecho de uma funcao ate' o fechamento da chave dela."""
    inicio = fonte.index(assinatura)
    profundidade = 0
    for posicao in range(inicio, len(fonte)):
        if fonte[posicao] == "{":
            profundidade += 1
        elif fonte[posicao] == "}":
            profundidade -= 1
            if profundidade == 0:
                return fonte[inicio:posicao + 1]
    raise AssertionError("função sem fechamento: " + assinatura)


class ContratoDaApi(unittest.TestCase):
    """/send/buttons: o que a API espera e o que o APK manda."""

    def setUp(self):
        self.despachante = ler(TAREFAS / "DespachanteFluxos.kt")

    def test_rota_e_campos_obrigatorios(self):
        self.assertIn('"/send/buttons"', self.despachante)
        montar = corpo_da_funcao(self.despachante, "internal fun montarBotoes(")
        self.assertIn('body.put("body",', ler(TAREFAS / "DespachanteFluxos.kt"))
        self.assertIn('body.put("buttons",buttons)', montar)
        # Titulo e rodape sao opcionais e vem dos campos proprios da acao.
        self.assertIn('if(action.buttonsTitle.isNotEmpty()) body.put("title",action.buttonsTitle)', montar)
        self.assertIn('if(action.footerButtons.isNotEmpty()) body.put("footer",action.footerButtons)', montar)

    def test_quatro_tipos_de_botao(self):
        montar = corpo_da_funcao(self.despachante, "internal fun montarBotoes(")
        for trecho in ('"reply" ->', '"cta_url" ->', '"cta_call" ->', '"copy" ->'):
            self.assertIn(trecho, montar)
        self.assertIn('item.put("id",identificador)', montar)
        self.assertIn('item.put("url",valor)', montar)
        self.assertIn('item.put("phone_number",valor)', montar)
        self.assertIn('item.put("copy_code",valor)', montar)

    def test_limites_da_api(self):
        montar = corpo_da_funcao(self.despachante, "internal fun montarBotoes(")
        self.assertIn("MotorFluxo.MAX_TITULO_BOTAO", montar)
        self.assertIn("1..MotorFluxo.MAX_BOTOES", montar)
        self.assertIn("MAX_CABECALHO", self.despachante)

    def test_imagem_aceita_galeria_e_url(self):
        montar = corpo_da_funcao(self.despachante, "internal fun montarBotoes(")
        # URL http(s) vai como image_url; token da galeria vira data URI.
        # Desde a 1.0.92 a imagem do cabecalho vive em anexarImagemCabecalho, que
        # a lista e o cartao Pix tambem usam; montarBotoes so' delega.
        self.assertIn("anexarImagemCabecalho(c,body,action)", montar)
        cabecalho = corpo_da_funcao(self.despachante, "internal fun anexarImagemCabecalho(")
        self.assertIn('body.put("image_url",source)', cabecalho)
        self.assertIn('"data:$mime;base64,$b64"', cabecalho)
        self.assertIn("ArmazenamentoFluxos.arquivoMidia(c,source)", cabecalho)
        # A API recusa image_path: o teste guarda contra a volta desse campo.
        self.assertNotIn("image_path", cabecalho)


class GatilhoDeClique(unittest.TestCase):
    """Clique em botão: casa por ID ou texto e avança os menus."""

    def setUp(self):
        self.motor = ler(TAREFAS / "MotorFluxo.java")

    def test_evento_e_acao_existem(self):
        # O clique em cartao de carrossel tem tipo proprio (a API o entrega como
        # CarouselResponseMessage); FLASH e' a tarefa de diagnostico por perfil.
        self.assertIn("BOTAO,", self.motor)
        self.assertIn("CARROSSEL,", self.motor)
        self.assertIn("FLASH,", self.motor)
        self.assertIn("BOTOES_INTERATIVOS,", self.motor)

    def test_casa_por_id_ou_texto(self):
        corpo = corpo_da_funcao(self.motor, "public static boolean botaoCasa(String selecionado, MotorFluxo.Gatilho g, int cartaoNoEvento)")
        # O interpretador manda "id\ntexto": cada parte e' comparada.
        self.assertIn('selecionado.split("\\n")', corpo)
        self.assertIn("Comparacao.IGUAL", corpo)
        self.assertIn("Comparacao.CONTEM", corpo)
        # Sem texto no gatilho, qualquer clique aciona.
        self.assertIn("if (g.text.isEmpty()) return true;", corpo)

    def test_gatilho_limita_o_texto(self):
        # O titulo do botao tem no maximo 20; o gatilho segue o mesmo limite.
        trecho = self.motor[self.motor.index("case BOTAO:"):]
        trecho = trecho[:trecho.index("break;")]
        self.assertIn("length() > 20", trecho)
        self.assertIn("Botão não usa formatos", trecho)

    def test_clique_avanca_os_menus(self):
        corpo = corpo_da_funcao(self.motor, "public static Optional<Decisao> avaliar(Fluxo fluxo, Evento evento, String currentStep, String enqueteAguardada, boolean boasVindasPermitidas)")
        self.assertIn("candidatos", corpo)
        self.assertIn("split(\"\\n\")", corpo)
        # As duas listas (respostas do bloco e do menu) usam os mesmos candidatos.
        self.assertEqual(corpo.count("for (String r : candidatos)"), 2)

    def test_evento_chega_ao_gerenciador(self):
        gerenciador = ler(TAREFAS / "GerenciadorFluxos.kt")
        self.assertIn("MotorFluxo.TipoEvento.BOTAO", gerenciador)
        # Continua exigindo o envelope "message" da API.
        self.assertIn('eventoRecebido!="message"', gerenciador)

    def test_interpretador_le_o_clique(self):
        interpretador = ler(TAREFAS / "InterpretadorEvento.java")
        # Botao e carrossel compartilham o Type do payload; o tipoDoInterativo
        # separa pelo CardIndex/SelectedID carousel_N (senao o clique no cartao
        # acionaria os perfis de botao).
        self.assertIn('case "ButtonsResponseMessage": t=tipoDoInterativo(p)', interpretador)
        self.assertIn('private static MotorFluxo.TipoEvento tipoDoInterativo', interpretador)
        self.assertIn('case "CarouselResponseMessage": t=MotorFluxo.TipoEvento.CARROSSEL', interpretador)
        # Selecao em lista interativa: vira BOTAO e le ListReply.
        self.assertIn('case "ListResponseMessage": t=tipoDoInterativo(p)', interpretador)
        trecho = interpretador[interpretador.index("if (t==MotorFluxo.TipoEvento.BOTAO"):]
        self.assertIn('optJSONObject("InteractiveReply")', trecho)
        self.assertIn('optString("SelectedID"', trecho)
        self.assertIn('optString("SelectedText"', trecho)
        # O legado (ButtonsReply) continua aceito.
        self.assertIn('optJSONObject("ButtonsReply")', trecho)
        self.assertIn('optJSONObject("ListReply")', trecho)

    def test_registro_nao_apaga_o_clique(self):
        # O filtro de miniaturas nao pode engolir SelectedID/SelectedText.
        registro = ler(JAVA / "receiver/RegistroEvento.java")
        self.assertIn("normalized.contains(\"thumbnail\")", registro)
        self.assertNotIn("selected", registro)


class PainelSemDuplicata(unittest.TestCase):
    """Um seletor de destinatarios por tarefa.

    O bloco generico de envio (TEXTO/IMAGEM/.../LINK) roda depois do painel e
    acrescentava um segundo campo, rotulado "Enviar texto para", logo abaixo do
    "Enviar mensagem para" da tarefa de botoes (print 21:23).
    """

    def test_seletor_generico_nao_alcanca_botoes(self):
        editor = ler(ASSETS / "tarefas-editor.html")
        inicio = editor.index("if(a.type==='TEXTO'||a.type==='IMAGEM'")
        bloco = editor[inicio:inicio + 240]
        self.assertNotIn("a.tipo==='BOTOES_INTERATIVOS'", bloco)
        # E o painel da tarefa continua com o campo proprio.
        painel = editor[editor.index("}else if(a.type==='BOTOES_INTERATIVOS'){"):]
        painel = painel[:painel.index("} else if(a.type==='LINK')")]
        self.assertIn("Enviar mensagem para", painel)


class TarefaNasDuasAbas(unittest.TestCase):
    """O tipo novo aparece no editor (aba EDITAR PERFIL) e na aba ENVIOS."""

    def setUp(self):
        self.editor = ler(ASSETS / "tarefas-editor.html")
        self.avulsa = ler(ASSETS / "tarefas-avulsas.html")

    def test_entrada_no_seletor(self):
        self.assertIn("option('Botões interativos','buttons','BOTOES_INTERATIVOS'", self.editor)
        # Sem cercar por window.standaloneTab: o gerador leva a mesma entrada para a aba ENVIOS.
        self.assertNotIn("if(!window.standaloneTab)option('Botões interativos'", self.editor)
        self.assertIn("option('Botões interativos','buttons','BOTOES_INTERATIVOS'", self.avulsa)

    def test_tipo_conhecido_e_resumido(self):
        for chave in ("const KNOWN_TYPES=", "const TASK_TYPES=",
                      "const TASK_SUMMARY_TYPES="):
            trecho = self.editor[self.editor.index(chave):]
            trecho = trecho[:trecho.index("];")]
            self.assertIn("'BOTOES_INTERATIVOS'", trecho, chave)

    def test_painel_de_edicao(self):
        trecho = self.editor[self.editor.index("}else if(a.type==='BOTOES_INTERATIVOS'){"):]
        trecho = trecho[:trecho.index("} else if(a.type==='LINK')")]
        # Corpo, cabecalho e imagem.
        self.assertIn("Texto da mensagem", trecho)
        self.assertIn("Título do cabeçalho", trecho)
        self.assertIn("Rodapé do cabeçalho", trecho)
        self.assertIn("Imagem do cabeçalho", trecho)
        self.assertIn("chooseMedia('IMAGEM')", trecho)
        self.assertIn("URL http(s)", trecho)
        # Ate' 3 botoes, com o tipo escolhido no campo.
        self.assertIn("+ ADICIONAR BOTÃO", trecho)
        self.assertIn("'reply'", trecho)
        self.assertIn("'cta_url'", trecho)

    def test_gatilho_no_catalogo(self):
        for chave in ("const TRIGGER_NAMES=", "const TRIGGER_ICONS=",
                      "const TRIGGER_DESCRIPTIONS=", "const CATALOG_TOKENS="):
            trecho = self.editor[self.editor.index(chave):]
            trecho = trecho[:trecho.index("};")]
            self.assertIn("BOTAO", trecho, chave)
        # O catalogo lista o gatilho e o seletor de comparacao nao aparece (so' texto/ID).
        self.assertIn("'BOTAO','CARROSSEL','QUALQUER'", self.editor)
        self.assertIn("Identificador ou texto do botão", self.editor)

    def test_salvar_preserva_o_texto_do_gatilho(self):
        # O save zerava o texto de tudo que nao fosse TEXTO.
        # Resposta de enquete tambem carrega texto (pergunta|titulo|respostas) no
        # formato de gatilho unico; os demais tipos continuam limpando o campo.
        self.assertIn("'CARROSSEL'||g.type==='RESPONDIDA_ENQUETE'", self.editor)
        self.assertIn("?String(g.text||''):''", self.editor)

    def test_miniatura_do_cabecalho(self):
        # A imagem escolhida aparece pequena ao lado dos botoes, para o usuario
        # conferir sem sair do painel; a mesma ponte de miniatura das tarefas
        # de imagem e reaproveitada.
        trecho = self.editor[self.editor.index("const imgBox=el('div',undefined,'sub')"):]
        trecho = trecho[:trecho.index("box.append(bind(a,'mediaButtons',imgBox))")]
        self.assertIn("header-img-mini", trecho)
        self.assertIn("cacheMiniaturas[a.mediaButtons]", trecho)
        self.assertIn("window.FluxosBridge.miniatura(a.mediaButtons)", trecho)
        self.assertIn("image-view-button", trecho)
        # URL http(s) tambem tem previa (a WebView carrega direto).
        self.assertIn("photo.src=a.mediaButtons", trecho)
        # Estilo: a miniatura e' pequena e nao empurra o painel.
        self.assertIn(".header-img-mini{width:5.6rem;height:5.6rem", self.editor)

    def test_imagem_do_cabecalho_tem_destino_proprio(self):
        # midiasRecebidas grava o token no campo da tarefa, nao no corpo.
        self.assertIn("a.type==='BOTOES_INTERATIVOS'&&items.length)a.mediaButtons=items[0]", self.editor)

    def test_aba_avulsa_manda_o_cabecalho(self):
        extras = ler(RAIZ / "tools/assets/avulso-extra.js")
        self.assertIn("buttonsImage:String(a.mediaButtons||'')", extras)
        self.assertIn("buttonsTitle:String(a.buttonsTitle||'')", extras)
        self.assertIn("footerButtons:String(a.footerButtons||'')", extras)


class LeituraNoAndroid(unittest.TestCase):
    """O que sai da tela precisa virar Acao e chegar no envio."""

    def test_motor_guarda_o_cabecalho(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        self.assertIn("public final String buttonsImage, buttonsTitle, footerButtons;", motor)
        self.assertIn("buttonsImage.matches(\"[a-f0-9]{32}\")", motor)
        # A lista de destinatarios continua livre para a tarefa de botoes.
        self.assertIn("boolean buttons = type==TipoAcao.BOTOES_INTERATIVOS || type==TipoAcao.LISTA_INTERATIVA || type==TipoAcao.PIX_CARD;", motor)

    def test_armazenamento_valida_o_rascunho(self):
        armazenamento = ler(TAREFAS / "ArmazenamentoFluxos.kt")
        trecho = armazenamento[armazenamento.index("MotorFluxo.TipoAcao.BOTOES_INTERATIVOS"):]
        trecho = trecho[:trecho.index("} else if (tipoAcao == MotorFluxo.TipoAcao.LINK)")]
        for texto in ("MAX_BOTOES", "MAX_TITULO_BOTAO", "idsUsados",
                      "http(s)", "mediaButtons", "buttonsTitle", "footerButtons"):
            self.assertIn(texto, trecho, texto)
        # A opcao pode ter campos vazios: o limite antigo (nao vazio/200) nao vale aqui.
        self.assertIn("if (ehBotoes)", armazenamento)

    def test_tarefa_avulsa(self):
        execucao = ler(TAREFAS / "ExecucaoTarefas.java")
        self.assertIn("LISTA_INTERATIVA,", execucao)
        # O enum cresceu com as tarefas da referencia: Pix, mencao fantasma e carrossel.
        self.assertIn("PIX_CARD,", execucao)
        self.assertIn("MENCAO_FANTASMA,", execucao)
        self.assertIn("CARROSSEL,", execucao)
        self.assertIn("case BOTOES_INTERATIVOS: {", execucao)
        avulso = ler(TAREFAS / "ExecutorAvulso.kt")
        self.assertIn("ExecucaoTarefas.Tipo.BOTOES_INTERATIVOS -> MotorFluxo.TipoAcao.BOTOES_INTERATIVOS", avulso)
        # O cabecalho continua indo junto; depois dele vem os campos das tarefas novas.
        self.assertIn("action.buttonsImage, action.buttonsTitle, action.footerButtons,", avulso)
        self.assertIn("action.carrosselTitulos)", avulso)
        self.assertIn('text("buttonsImage",500)', avulso)

    def test_leitor_do_rascunho(self):
        leitor = ler(TAREFAS / "LeitorFluxos.kt")
        self.assertIn('"BOTOES_INTERATIVOS"', leitor)
        self.assertIn('copy.optString("mediaButtons","")', leitor)
        self.assertIn('copy.optString("buttonsTitle","")', leitor)
        # O mesmo tipo valido como gatilho do perfil.
        self.assertIn("MotorFluxo.TipoEvento.BOTAO", leitor)


class Idiomas(unittest.TestCase):
    def test_cinco_catalogos_com_as_mesmas_chaves(self):
        catalogos = [json.loads((ASSETS / f"idiomas/{i}.json").read_text(encoding="utf-8"))
                     for i in ("pt", "en", "fr", "it", "ru")]
        self.assertEqual(len({frozenset(c) for c in catalogos}), 1)
        for chave in ("Clique em botão", "Identificador ou texto do botão",
                      "Botões interativos", "+ ADICIONAR BOTÃO"):
            for catalogo in catalogos:
                self.assertIn(chave, catalogo)


if __name__ == "__main__":
    unittest.main()
