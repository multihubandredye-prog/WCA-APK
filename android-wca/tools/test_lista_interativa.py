# -*- coding: utf-8 -*-
"""Lista interativa (059 do projeto id_3129) e cartao Pix (003).

O projeto Tasker tem tres fluxos de mensagem interativa:

  * 057 — `interactive_buttons`, com botao de copiar: ja' existia no app
    (BOTOES_INTERATIVOS, entrega 1.0.8x);
  * 059 — `interactive_buttons_list`, que posta em `/send/list`;
  * 003 — ramo `interactive_pix_card`, que posta em `/send/pix-card`.

Mensagem de botoes (ate' 3) e mensagem de lista sao tipos DIFERENTES no
WhatsApp: nao da' para embutir a lista no envio de botoes. Por isso a lista e'
uma tarefa propria (LISTA_INTERATIVA), assim como o cartao Pix (PIX_CARD).

Os testes leem o codigo-fonte: nao ha Kotlin/SDK nesta maquina, quem compila e'
o workflow do GitHub Actions.
"""
import re
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
ASSETS = RAIZ / "app/src/main/assets"
API = RAIZ.parent / "api"


def ler(caminho):
    return Path(caminho).read_text(encoding="utf-8")


def corpo_da_funcao(fonte, assinatura):
    """Trecho de uma funcao ate' o fechamento da chave dela."""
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


class ContratoDaLista(unittest.TestCase):
    """O que `/send/list` aceita e o que o APK manda."""

    def setUp(self):
        self.despachante = ler(TAREFAS / "DespachanteFluxos.kt")
        self.montar = corpo_da_funcao(self.despachante, "internal fun montarLista(")

    def test_rota_propria(self):
        # Lista NAO vai em /send/buttons: e' outro tipo de mensagem do WhatsApp.
        self.assertIn('"/send/list"', self.despachante)
        self.assertIn("MotorFluxo.TipoAcao.LISTA_INTERATIVA ->", self.despachante)

    def test_campos_do_payload(self):
        for campo in ('body.put("description",acao.conteudo)',
                      'body.put("button_text",rotulo)',
                      'body.put("sections",JSONArray().put(JSONObject().put("rows",linhas)))',
                      'if(acao.tituloBotoes.isNotEmpty()) body.put("title",acao.tituloBotoes)',
                      'if(acao.rodapeBotoes.isNotEmpty()) body.put("footer",acao.rodapeBotoes)'):
            self.assertIn(campo, self.montar)

    def test_linhas_com_titulo_descricao_e_id(self):
        self.assertIn('val item=JSONObject().put("title",titulo)', self.montar)
        self.assertIn('if(descricao.isNotEmpty()) item.put("description",descricao)', self.montar)
        self.assertIn('if(id.isNotEmpty()) item.put("row_id",id)', self.montar)

    def test_paginacao(self):
        self.assertIn('body.put("paginate",true)', self.montar)
        self.assertIn('body.put("page_size",MotorFluxo.LINHAS_POR_PAGINA)', self.montar)
        self.assertIn('body.put("pagination_label",rotuloPagina)', self.montar)
        # 9 linhas por pagina: uma das 10 vagas fica para "Ver mais".
        self.assertIn("LINHAS_POR_PAGINA = 9", ler(TAREFAS / "MotorFluxo.java"))

    def test_lista_nao_tem_imagem(self):
        # O ListMessage do WhatsApp so' tem titulo, mensagem, rodape, botao e
        # secoes: nao existe campo de imagem. O app nao pode mandar image_url
        # nem oferecer o campo na tela (print 00:50).
        self.assertNotIn("anexarImagemCabecalho", self.montar)
        # (o comentario cita image_url para explicar por que ele nao vai)
        self.assertNotIn('body.put("image_url"', self.montar)
        api = ler(API / "usecase/send_interactive.go")
        trecho = api[api.index("func (service serviceSend) SendList("):]
        trecho = trecho[:trecho.index("proto.String(request.Description)")]
        self.assertNotIn("ImageURL", trecho)

    def test_limites_da_api(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        for constante in ("MAX_TITULO_LINHA = 24", "MAX_DESCRICAO_LINHA = 72",
                          "MAX_LINHAS_LISTA = 30"):
            self.assertIn(constante, motor)
        # Os mesmos numeros que a API aplica em domains/send/list.go.
        api = ler(API / "domains/send/list.go")
        self.assertIn("MaxListRowsPerSection = 10", api)
        self.assertIn("MaxListRows = 30", api)
        self.assertIn("MaxListRowTitleLength = 24", api)
        self.assertIn("MaxListRowDescriptionLength = 72", api)


class ContratoDoPix(unittest.TestCase):
    """`/send/pix-card`: imagem + chave + botao de copiar."""

    def test_payload(self):
        despachante = ler(TAREFAS / "DespachanteFluxos.kt")
        self.assertIn('"/send/pix-card"', despachante)
        self.assertIn('body.put("pix_key",acao.conteudo)', despachante)
        # A mensagem que acompanha nao e' a chave: vai em `body`.
        self.assertIn('val mensagem=acao.tarefaTexto?.mensagem.orEmpty()', despachante)

    def test_chave_e_imagem_obrigatorias(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        trecho = motor[motor.index("} else if (tipo == TipoAcao.PIX_CARD)"):]
        trecho = trecho[:trecho.index("} else if (tipo == TipoAcao.GRUPO_SAIR)")]
        self.assertIn('"Informe a chave Pix (até 200 caracteres)"', trecho)
        self.assertIn('"O cartão Pix precisa de uma imagem"', trecho)


class ValidacaoNoRascunho(unittest.TestCase):
    def setUp(self):
        self.armazenamento = ler(TAREFAS / "ArmazenamentoFluxos.kt")

    def test_lista_valida_linhas_e_limites(self):
        trecho = self.armazenamento[self.armazenamento.index(
            "tipoAcao == MotorFluxo.TipoAcao.LISTA_INTERATIVA || tipoAcao == MotorFluxo.TipoAcao.PIX_CARD"):]
        trecho = trecho[:trecho.index("} else if (tipoAcao == MotorFluxo.TipoAcao.LINK)")]
        for texto in ("MAX_TITULO_LINHA", "MAX_DESCRICAO_LINHA", "MAX_LINHAS_LISTA",
                      "paginaLista", "ids.add(id)"):
            self.assertIn(texto, trecho, texto)

    def test_motor_valida_lista(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        trecho = motor[motor.index("} else if (tipo == TipoAcao.LISTA_INTERATIVA)"):]
        trecho = trecho[:trecho.index("} else if (tipo == TipoAcao.PIX_CARD)")]
        self.assertIn("linhasReais", trecho)
        self.assertIn("paginaLista(opcoes)", trecho)
        self.assertIn("idsLinha.add(id)", trecho)

    def test_helper_de_paginacao(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        corpo = corpo_da_funcao(motor, "public static boolean paginaLista(")
        self.assertIn('"1".equals(partes[1].trim())', corpo)


class NasDuasAbas(unittest.TestCase):
    def setUp(self):
        self.editor = ler(ASSETS / "tarefas-editor.html")
        self.avulsa = ler(ASSETS / "tarefas-avulsas.html")
        self.extras = ler(RAIZ / "tools/assets/avulso-extra.js")

    def test_tiles(self):
        for tipo, titulo in (("LISTA_INTERATIVA", "Lista de opções"), ("PIX_CARD", "Cartão Pix")):
            entrada = f"opcao('{titulo}',"
            self.assertIn(entrada, self.editor)
            self.assertIn(entrada, self.avulsa)
            # Sem cercar por window.abaAvulsa: a aba ENVIOS recebe o mesmo tile.
            self.assertNotIn("if(!window.abaAvulsa)" + entrada, self.editor)

    def test_tipos_conhecidos(self):
        for chave in ("const TIPOS_CONHECIDOS=", "const TIPOS_DE_TAREFA=",
                      "const TIPOS_TAREFA_RESUMO="):
            trecho = self.editor[self.editor.index(chave):]
            trecho = trecho[:trecho.index("];")]
            for tipo in ("LISTA_INTERATIVA", "PIX_CARD"):
                self.assertIn(f"'{tipo}'", trecho, chave)

    def test_painel_da_lista(self):
        trecho = self.editor[self.editor.index("} else if(a.tipo==='LISTA_INTERATIVA'){"):]
        trecho = trecho[:trecho.index("} else if(a.tipo==='PIX_CARD'){")]
        self.assertIn("Texto da mensagem da lista", trecho)
        self.assertIn("+ ADICIONAR LINHA", trecho)
        self.assertIn("Paginação", trecho)
        self.assertNotIn("escolherMidia", trecho)
        self.assertNotIn("Imagem do cabeçalho", trecho)
        self.assertIn("Enviar lista para", trecho)
        # O botao que abre a lista ocupa opcoes[0]; as linhas vem depois.
        self.assertIn("escreverBotao", trecho)

    def test_painel_do_pix(self):
        trecho = self.editor[self.editor.index("} else if(a.tipo==='PIX_CARD'){"):]
        trecho = trecho[:trecho.index("} else if(a.tipo==='LINK')")]
        self.assertIn("Chave Pix", trecho)
        self.assertIn("Mensagem que acompanha", trecho)
        self.assertIn("Imagem do cartão", trecho)
        self.assertIn("escolherMidia('IMAGEM')", trecho)

    def test_aba_avulsa_manda_os_campos(self):
        self.assertIn("'BOTOES_INTERATIVOS','PIX_CARD'", self.extras)
        # No Pix a mensagem que acompanha a chave vai separada.
        self.assertIn("mensagem:String((a.tarefaTexto||{}).mensagem||'')", self.extras)
        # A imagem escolhida na galeria vai para midiaBotoes, nao para o texto.
        # A lista nao tem imagem: a galeria dela nao entra em midiaBotoes.
        self.assertIn("a.tipo==='BOTOES_INTERATIVOS'||a.tipo==='PIX_CARD'", self.extras)

    def test_leitor_aceita_os_dois(self):
        leitor = ler(TAREFAS / "LeitorFluxos.kt")
        self.assertIn('"LISTA_INTERATIVA","PIX_CARD"', leitor)
        # No Pix o conteudo e' a chave; a mensagem vem de tarefaTexto.mensagem.
        self.assertIn('if (a.getString("tipo")=="PIX_CARD") t.optString("mensagem","")', leitor)


class EnvioAvulso(unittest.TestCase):
    def test_conversao_para_o_motor(self):
        avulso = ler(TAREFAS / "ExecutorAvulso.kt")
        self.assertIn("ExecucaoTarefas.Tipo.LISTA_INTERATIVA -> MotorFluxo.TipoAcao.LISTA_INTERATIVA", avulso)
        self.assertIn("ExecucaoTarefas.Tipo.PIX_CARD -> MotorFluxo.TipoAcao.PIX_CARD", avulso)

    def test_enum_da_aba(self):
        execucao = ler(TAREFAS / "ExecucaoTarefas.java")
        self.assertIn("LISTA_INTERATIVA,", execucao)
        # O enum cresceu com as tarefas da referencia: Pix, mencao fantasma e carrossel.
        self.assertIn("PIX_CARD,", execucao)
        self.assertIn("MENCAO_FANTASMA,", execucao)
        self.assertIn("CARROSSEL }", execucao)


class OQueJaExistia(unittest.TestCase):
    """057 do projeto: botao de copiar ja' e' o BOTOES_INTERATIVOS do app."""

    def test_botao_de_copiar_segue_existindo(self):
        despachante = ler(TAREFAS / "DespachanteFluxos.kt")
        montar = corpo_da_funcao(despachante, "internal fun montarBotoes(")
        self.assertIn('"copy" -> item.put("copy_code",valor)', montar)


class TarefaAvulsaDoPrint(unittest.TestCase):
    """O erro do print 23:56: "Tipo não suportado" ao mandar a lista na aba ENVIOS.

    A aba ENVIOS monta a tarefa em ExecucaoTarefas.Acao e caia no `default` do
    switch de validacao, que nao conhecia LISTA_INTERATIVA nem PIX_CARD.
    """

    def setUp(self):
        self.execucao = ler(TAREFAS / "ExecucaoTarefas.java")

    def test_switch_de_validacao_conhece_os_dois_tipos(self):
        trecho = self.execucao[self.execucao.index("case BOTOES_INTERATIVOS: {"):]
        trecho = trecho[:trecho.index("default: throw new IllegalArgumentException(\"Tipo não suportado\")")]
        self.assertIn("case LISTA_INTERATIVA: {", trecho)
        self.assertIn("case PIX_CARD:", trecho)
        # A lista repete os limites da API dentro da propria tarefa avulsa.
        for texto in ("MAX_TITULO_LINHA", "MAX_DESCRICAO_LINHA", "MAX_LINHAS_LISTA",
                      "paginaLista"):
            self.assertIn(texto, trecho, texto)
        # O Pix exige a chave e a imagem.
        self.assertIn('"Informe a chave Pix (até 200 caracteres)"', trecho)
        self.assertIn('"O cartão Pix precisa de uma imagem"', trecho)

    def test_leitor_da_aba_aceita_31_opcoes(self):
        # 1 botao + 30 linhas: o teto antigo de 12 barrava a lista antes do envio.
        avulso = ler(TAREFAS / "ExecutorAvulso.kt")
        self.assertIn("require(opcoes.length()<=31)", avulso)
        self.assertNotIn("require(opcoes.length()<=12)", avulso)


class FormularioDaLista(unittest.TestCase):
    """O painel da lista: nada de caixa repetida e aviso no campo que falta."""

    def setUp(self):
        self.editor = ler(ASSETS / "tarefas-editor.html")

    def test_paginacao_e_um_botao_so(self):
        trecho = self.editor[self.editor.index("const chavePagina=el('button'"):]
        trecho = trecho[:trecho.index("Até 30 linhas")]
        # O rotulo da paginacao so' aparece quando ela esta' ligada.
        self.assertIn("if(pagina)box.append(campoPagina)", trecho)
        self.assertIn("'opcao-box-rotulo'", trecho)
        self.assertIn("'opcao-box-estado'", trecho)

    def test_linha_com_remover_no_topo(self):
        trecho = self.editor[self.editor.index("const listaOp=el('div',undefined,'poll-options');"):]
        trecho = trecho[:trecho.index("desenharOp();")]
        # Cada linha tem o proprio cartao, com o x ao lado do numero.
        self.assertIn("'poll-option-topo'", trecho)
        self.assertIn("campoT.placeholder=tr('Obrigatório')", trecho)
        self.assertIn(".poll-option-topo{", self.editor)

    def test_aviso_aponta_para_o_campo(self):
        trecho = self.editor[self.editor.index("if(a.tipo==='LISTA_INTERATIVA'){const ops="):]
        trecho = trecho[:trecho.index("if(a.tipo==='BOTOES_INTERATIVOS'){const ops=")]
        self.assertIn("Preencha o título da linha ", trecho)
        self.assertIn("erroCampo('Informe o texto do botão que abre a lista.',a,'opcoes',e,a)", trecho)
        self.assertIn("erroCampo('A lista precisa de ao menos uma linha.',a,'opcoes',e,a)", trecho)
        pix = self.editor[self.editor.index("if(a.tipo==='PIX_CARD'){if("):]
        pix = pix[:pix.index("if(a.tipo==='BOTOES_INTERATIVOS'){const ops=")]
        self.assertIn("erroCampo('Informe a chave Pix.',a,'conteudo',e,a)", pix)
        self.assertIn("erroCampo('O cartão Pix precisa de uma imagem.',a,'midiaBotoes',e,a)", pix)

    def test_galeria_do_cabecalho_so_nos_tipos_que_tem_imagem(self):
        # Sem este ramo a foto escolhida caia em `conteudo` e trocava o texto.
        # A lista fica de fora: ela nao tem imagem de cabecalho.
        self.assertIn("if(a.tipo==='BOTOES_INTERATIVOS'||a.tipo==='PIX_CARD'){if(itens.length)a.midiaBotoes=String(itens[0])", self.editor)
        self.assertNotIn("a.tipo==='BOTOES_INTERATIVOS'||a.tipo==='LISTA_INTERATIVA'||a.tipo==='PIX_CARD')", self.editor)


class ListaSemImagem(unittest.TestCase):
    """Nenhuma camada pode aceitar (nem mandar) imagem numa lista."""

    def test_camadas_recusam(self):
        for arquivo, mensagem in (("ExecucaoTarefas.java", "A lista não tem imagem de cabeçalho"),
                                  ("MotorFluxo.java", "A lista não tem imagem de cabeçalho"),
                                  ("ArmazenamentoFluxos.kt", "A lista não tem imagem de cabeçalho.")):
            texto = ler(TAREFAS / arquivo)
            self.assertIn(mensagem, texto, arquivo)

    def test_aba_avulsa_nao_manda_imagem_na_lista(self):
        extras = ler(RAIZ / "tools/assets/avulso-extra.js")
        self.assertIn("['BOTOES_INTERATIVOS','PIX_CARD'].indexOf(a.tipo)>=0", extras)
        self.assertIn("a&&(a.tipo==='BOTOES_INTERATIVOS'||a.tipo==='PIX_CARD')", extras)
        self.assertNotIn("LISTA_INTERATIVA','PIX_CARD'", extras)

    def test_cartao_pix_continua_com_imagem(self):
        # A remocao vale so' para a lista: o /send/pix-card exige image_url.
        self.assertIn('"/send/pix-card"', ler(TAREFAS / "DespachanteFluxos.kt"))
        api = ler(API / "domains/send/pix_card.go")
        self.assertIn('json:"image_url"', api)


if __name__ == "__main__":
    unittest.main()
