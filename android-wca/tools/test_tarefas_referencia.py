# -*- coding: utf-8 -*-
"""As tres tarefas novas do projeto id_3129 (export do Tasker).

  * 061 — `group_mention_score`: mencao fantasma, posta em /send/message com
    `mentions` (`@everyone` ou os numeros marcados);
  * 062 — `interactive_pix_card`: cartao Pix, que JA' existia. O pedido foi
    acrescentar nome do titular e tipo da chave, sem mexer no resto;
  * 063 — `carrocel_message`: carrossel de 2 a 10 imagens em /send/carousel.

Cada tipo precisa existir nas QUATRO camadas (aba avulsa, editor, motor e
despachante) e chegar na rota real da API. Os testes leem o codigo-fonte: nao
ha' Kotlin/SDK nesta maquina, quem compila e' o workflow do GitHub Actions.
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


def bloco(fonte, inicio, fim):
    """Trecho entre dois marcadores (o de inicio entra)."""
    return fonte[fonte.index(inicio):fonte.index(fim, fonte.index(inicio))]


class ContratoDaMencaoFantasma(unittest.TestCase):
    """061: texto normal + `mentions`; o "@numero" nao aparece na mensagem."""

    def setUp(self):
        self.despachante = ler(TAREFAS / "DespachanteFluxos.kt")
        self.motor = ler(TAREFAS / "MotorFluxo.java")

    def test_rota_e_campo_da_api(self):
        trecho = bloco(self.despachante, "MotorFluxo.TipoAcao.MENCAO_FANTASMA ->",
                       "MotorFluxo.TipoAcao.CARROSSEL ->")
        self.assertIn('"/send/message"', trecho)
        self.assertIn('body.put("message", acao.conteudo)', trecho)
        self.assertIn('body.put("mentions", JSONArray(acao.mencoes))', trecho)
        # Sem alvo nao ha' mencao: o envio precisa parar aqui, nao sair como texto.
        self.assertIn("acao.mencoes.isNotEmpty()", trecho)

    def test_api_aceita_everyone_e_numero(self):
        # A API expande "@everyone" e exige formato internacional nos numeros.
        texto = ler(API / "validations/send_validation.go")
        self.assertIn("@everyone", texto)
        texto_send = ler(API / "domains/send/text.go")
        self.assertIn("Mentions", texto_send)

    def test_motor_valida_os_alvos(self):
        trecho = self.motor[self.motor.index("} else if (tipo == TipoAcao.MENCAO_FANTASMA)"):]
        trecho = trecho[:trecho.index("} else if (tipo == TipoAcao.CARROSSEL)")]
        self.assertIn('"Escreva a mensagem da menção"', trecho)
        self.assertIn('"Escolha quem será mencionado (ou @everyone)"', trecho)
        # O formato de cada alvo e' conferido no construtor, onde a lista entra.
        construtor = bloco(self.motor, "public final String pixTitular, pixTipoChave;", "this.tarefaLocalizacao=")
        self.assertIn('m.equals("@everyone")', construtor)
        self.assertIn("[0-9]{5,20}", construtor)


class ContratoDoCartaoPix(unittest.TestCase):
    """062: o cartao continua igual; ganhou titular e tipo da chave."""

    def setUp(self):
        self.despachante = ler(TAREFAS / "DespachanteFluxos.kt")

    def test_rota_e_imagem_continuam(self):
        trecho = bloco(self.despachante, "MotorFluxo.TipoAcao.PIX_CARD ->",
                       "MotorFluxo.TipoAcao.MENCAO_FANTASMA ->")
        self.assertIn('"/send/pix-card"', trecho)
        self.assertIn("anexarImagemCabecalho", trecho)
        self.assertIn('body.put("pix_key",acao.conteudo)', trecho)
        # A imagem continua obrigatoria do lado da API.
        self.assertIn('json:"image_url"', ler(API / "domains/send/pix_card.go"))

    def test_titular_e_tipo_da_chave_vao_no_corpo(self):
        trecho = bloco(self.despachante, "MotorFluxo.TipoAcao.PIX_CARD ->",
                       "MotorFluxo.TipoAcao.MENCAO_FANTASMA ->")
        self.assertIn("acao.pixTitular", trecho)
        self.assertIn("acao.pixTipoChave", trecho)
        # Sao apresentacao: entram no `body`, nunca na chave que o botao copia.
        self.assertIn('body.put("body",corpo)', trecho)
        self.assertNotIn('pix_key",apresentacao', trecho)

    def test_campos_so_existem_no_pix(self):
        motor = ler(TAREFAS / "MotorFluxo.java")
        self.assertIn("public final String pixTitular, pixTipoChave;", motor)
        self.assertIn("tipo==TipoAcao.PIX_CARD && pixTitular!=null", motor)
        self.assertIn("Titular ou tipo da chave longo demais", motor)


class ContratoDoCarrossel(unittest.TestCase):
    """063: 2 a 10 imagens em /send/carousel, com botao e titulos opcionais."""

    def setUp(self):
        self.despachante = ler(TAREFAS / "DespachanteFluxos.kt")

    def test_payload_json(self):
        trecho = bloco(self.despachante, "MotorFluxo.TipoAcao.CARROSSEL ->", "else -> error(")
        self.assertIn('"/send/carousel"', trecho)
        self.assertIn('body.put("body", acao.conteudo)', trecho)
        self.assertIn('body.put("image_paths", caminhos.joinToString(","))', trecho)
        self.assertIn('body.put("button_text", acao.carrosselBotao)', trecho)
        self.assertIn('body.put("card_titles", JSONArray(acao.carrosselTitulos))', trecho)

    def test_galeria_do_app_sobe_em_multipart(self):
        # A API so' abre arquivo do celular; token da galeria vira upload.
        self.assertIn("ApiLocal.requisicaoMultipartVarios", ler(TAREFAS / "DespachanteFluxos.kt"))
        api_local = ler(RAIZ / "app/src/main/java/com/wca/independente/ApiLocal.kt")
        self.assertIn('name=\\"$campoArquivo\\"', api_local)
        # O outro lado espera de 2 a 10 arquivos no campo `images`.
        rest = ler(API / "ui/rest/send_carousel.go")
        self.assertIn('form.File["images"]', rest)

    def test_nao_aceita_url(self):
        # O /send/carousel em JSON so' abre caminho do celular (filepath.IsAbs);
        # nao ha' download de link nessa rota, entao URL e' recusada antes de sair.
        motor = ler(TAREFAS / "MotorFluxo.java")
        trecho = motor[motor.index("tipo == TipoAcao.CARROSSEL"):]
        trecho = trecho[:trecho.index("tipo == TipoAcao.GRUPO_SAIR")]
        self.assertNotIn("https?", trecho)
        self.assertIn("um caminho do celular", trecho)
        api = ler(API / "usecase/send_carousel.go")
        self.assertIn("filepath.IsAbs", api)

    def test_limites_da_api(self):
        self.assertIn("MAX_IMAGENS_CARROSSEL = 10", ler(TAREFAS / "MotorFluxo.java"))
        self.assertIn("MaxButtonTitleLength = 20", ler(API / "domains/send/buttons.go"))


class NasDuasAbasE_noLeitor(unittest.TestCase):
    """Editor de perfis, aba avulsa e releitura do que foi salvo."""

    def setUp(self):
        self.editor = ler(ASSETS / "tarefas-editor.html")
        self.avulsa = ler(ASSETS / "tarefas-avulsas.html")
        self.extras = ler(RAIZ / "tools/assets/avulso-extra.js")
        self.leitor = ler(TAREFAS / "LeitorFluxos.kt")
        self.armazenamento = ler(TAREFAS / "ArmazenamentoFluxos.kt")

    def test_tiles(self):
        for titulo in ("Menção fantasma", "Carrossel de imagens"):
            self.assertIn(f"opcao('{titulo}',", self.editor)
            self.assertIn(f"opcao('{titulo}',", self.avulsa)

    def test_listas_de_tipos(self):
        for chave in ("const TIPOS_CONHECIDOS=", "const TIPOS_DE_TAREFA=",
                      "const TIPOS_TAREFA_RESUMO="):
            trecho = self.editor[self.editor.index(chave):]
            trecho = trecho[:trecho.index("];") if "];" in trecho[:4000] else trecho.index(");") if ");" in trecho[:4000] else 4000]
            for tipo in ("MENCAO_FANTASMA", "CARROSSEL"):
                self.assertIn(f"'{tipo}'", trecho, chave)

    def test_aba_avulsa_manda_os_campos(self):
        self.assertIn("mencoes:", self.extras)
        self.assertIn("pixTitular:String(a.pixTitular||'')", self.extras)
        self.assertIn("pixTipoChave:String(a.pixTipoChave||'')", self.extras)
        self.assertIn("carrosselImagens:String(a.carrosselImagens||'')", self.extras)
        self.assertIn("carrosselTitulos:", self.extras)

    def test_leitor_aceita_os_tipos(self):
        self.assertIn('"MENCAO_FANTASMA","CARROSSEL"', self.leitor)
        self.assertIn("fun lerMencoes(", self.leitor)
        self.assertIn("fun lerCarrosselTitulos(", self.leitor)
        self.assertIn("fun lerPix(", self.leitor)

    def test_rascunho_valida_os_campos(self):
        self.assertIn('texto(a, "pixTitular", 60, false)', self.armazenamento)
        self.assertIn('texto(a, "carrosselImagens", 4000, false)', self.armazenamento)
        self.assertIn("O carrossel precisa de 2 a 10 imagens.", self.armazenamento)


class DocumentadoETraduzido(unittest.TestCase):
    def setUp(self):
        self.guia = ler(ASSETS / "ajuda-wca.html")

    def test_guia_tem_secoes(self):
        for titulo in ("Menção fantasma", "Carrossel de imagens"):
            self.assertIn(f"<summary>{titulo}<", self.guia)
        # O cartao Pix agora explica os dois campos novos.
        trecho = bloco(self.guia, "<summary>Cartão Pix<", "</details>")
        self.assertIn("Nome do titular", trecho)
        self.assertIn("Tipo da chave", trecho)

    def test_cinco_idiomas(self):
        import json
        for idioma in ("pt", "en", "fr", "it", "ru"):
            dic = json.loads((ASSETS / f"idiomas/{idioma}.json").read_text(encoding="utf-8"))
            for chave in ("Menção fantasma", "Carrossel de imagens", "Nome do titular",
                          "Tipo da chave", "Mencionar todos do grupo"):
                self.assertIn(chave, dic, idioma)


if __name__ == "__main__":
    unittest.main()
