# -*- coding: utf-8 -*-
"""Guia de Ajuda: pagina, entrada no menu e cobertura do que o projeto faz.

O pedido foi "todas as instrucoes de tudo o que o projeto faz, sem esquecer
nenhum detalhe". O teste garante o que se pode garantir sem tela:

  - o item do menu existe, esta ligado a acao e a janela e' local (sem rede);
  - todo tipo de tarefa oferecido na grade (editor e aba ENVIOS) tem secao;
  - os 16 gatilhos e os temas principais (abas, config, premium, limites) estao;
  - todo texto visivel do guia esta no catalogo dos 5 idiomas.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
ASSETS = RAIZ / "android-wca/app/src/main/assets"
JAVA = RAIZ / "android-wca/app/src/main/java/com/wca/independente"

TIPOS = {
    "TEXTO": "Texto", "CITACAO": "Texto com citação", "IMAGEM": "Imagem", "VIDEO": "Vídeo",
    "AUDIO": "Áudio", "DOCUMENTO": "Arquivo", "BOTOES_INTERATIVOS": "Botões interativos",
    "LISTA_INTERATIVA": "Lista de opções", "PIX_CARD": "Cartão Pix",
    "MENCAO_FANTASMA": "Menção fantasma", "CARROSSEL": "Carrossel de imagens",
    # O Flash agora aparece no seletor de tarefas do perfil.
    "FLASH": "Flash de teste", "LINK": "Link",
    # Encerrar a chamada que chegou (1.1.57): o id vem do evento, como no apagar.
    "ENCERRAR_CHAMADA": "Encerrar chamada",
    "GERENCIAR_PERFIL": "Ativar ou desligar perfis",
    "LOCALIZACAO": "Localização", "APAGAR": "Apagar mensagem",
    "APAGAR_STATUS": "Apagar todos os status", "APAGAR_STATUS_ID": "Apagar status por ID",
    "STATUS_TEXTO": "Status de texto", "STATUS_IMAGEM": "Status com imagem",
    "STATUS_VIDEO": "Status com vídeo", "RESPONDER_STATUS": "Responder ao status",
    "ENQUETE": "Enquete", "OBTER_AVATAR": "Obter avatar",
    "ADICIONAR_AVATAR_AGENDA": "Atualizar fotos da agenda",
    "REMOVER_AVATAR_AGENDA": "Remover fotos da agenda", "PERFIL_NOME": "Alterar nome do perfil",
    "MARCAR_LIDA": "Marcar como lida", "FIXAR_CONVERSA": "Fixar conversa",
    "MENSAGEM_TEMPORARIA": "Mensagens temporárias", "CRIAR_GRUPO": "Criar grupo",
    "GERENCIAR_ADMIN": "Tornar administradores", "GRUPO_IMAGEM": "Alterar avatar do grupo",
    "GRUPO_NOME": "Alterar nome do grupo", "GRUPO_ANUNCIO": "Modo anúncio do grupo",
    "GRUPO_RESTRICAO": "Restrição do grupo", "GRUPO_TOPICO": "Tópico do grupo",
    "GRUPO_SAIR": "Eliminar grupos",
    "CHAMADA": "Realizar chamada",
}

GATILHOS = ["Texto específico", "Clique em botão", "Qualquer mensagem", "Imagem", "Áudio",
            "Vídeo", "Documento ou arquivo", "Mídias", "Figurinha", "Enquete recebida",
            "Resposta de enquete", "Link recebido", "Localização recebida", "Mensagem apagada",
            "Boas-vindas", "Resposta ao status", "Faixa de dias e horários",
            # A chamada entrou depois: a API entrega oferta e fim, e o auto-atendimento
            # recusa algumas ofertas antes de o aparelho tocar.
            "Chamada recebida", "Chamada recusada automaticamente", "Chamada encerrada"]


class GuiaDeAjuda(unittest.TestCase):
    def setUp(self):
        self.guia = (ASSETS / "ajuda-wca.html").read_text(encoding="utf-8")

    def test_menu_tem_o_item_e_a_janela_e_local(self):
        menu = (ASSETS / "menu-wca.html").read_text(encoding="utf-8")
        main = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        janela = (JAVA / "AjudaWca.kt").read_text(encoding="utf-8")
        self.assertIn('data-action="help"', menu)
        self.assertIn("Guia de Ajuda", menu)
        self.assertIn('"help" to { AjudaWca.abrir(this) }', main)
        self.assertIn('PAGINA = "ajuda-wca.html"', janela)
        self.assertIn("assets.open(PAGINA)", janela)
        self.assertIn("blockNetworkLoads = true", janela)
        self.assertIn('web.removeJavascriptInterface("AjudaBridge")', janela)
        self.assertIn("MolduraDialogo.aplicar", janela)
        self.assertIn("fun html(c: Context, html: String)", (JAVA / "IdiomaWca.kt").read_text(encoding="utf-8"))

    def test_todo_tipo_da_grade_aparece_no_guia(self):
        for arquivo in ("tarefas-editor.html", "tarefas-avulsas.html"):
            html = (ASSETS / arquivo).read_text(encoding="utf-8")
            oferecidos = set(re.findall(r"opcao\('[^']*','[^']*','([A-Z_]+)'", html))
            self.assertGreaterEqual(len(oferecidos), 30, arquivo)
            for tipo in oferecidos:
                self.assertIn(tipo, TIPOS, f"{tipo} nao documentado no teste")
                self.assertIn(TIPOS[tipo], self.guia, f"{arquivo}: guia sem {tipo}")

    def test_abre_sempre_no_mesmo_estado(self):
        # O usuario relatou que, ao sair e voltar, o guia reaparecia com as caixas
        # que ele tinha aberto. A tela agora nasce fechada, sempre igual.
        self.assertEqual(self.guia.count("<details open>"), 0)
        self.assertIn("d.open=false", self.guia)          # buscar volta tudo fechado
        self.assertIn("main.scrollTop=0", self.guia)      # e no topo
        # arrasto nao pode chegar a tela atras do dialogo
        self.assertIn("touchmove", self.guia)
        self.assertIn("gesturestart", self.guia)

    def test_menu_suporte_conta_casa_com_o_catalogo(self):
        # "SUPORTE &amp; CONTA" nunca casava com a chave do catalogo e ficava
        # meio traduzido (o print em ingles mostrava o titulo em portugues).
        self.assertNotIn("&amp;", self.guia)
        dic = json.loads((ASSETS / "idiomas/en.json").read_text(encoding="utf-8"))
        self.assertIn("Menu — SUPORTE & CONTA", dic)

    def test_gatilhos_e_temas_principais(self):
        for g in GATILHOS:
            self.assertIn(g, self.guia, f"guia sem o gatilho {g}")
        for tema in ("INSTALAÇÃO", "CONEXÕES", "PERFIS", "ENVIOS", "RECEBIMENTOS",
                     "Configurações da API", "Atualizações", "Premium", "Avaliações",
                     "caixa postal", "Criar um perfil do zero", "Limites e avisos",
                     "Problemas comuns", "Tema", "Idioma"):
            self.assertIn(tema, self.guia, f"guia sem a secao {tema}")

    def test_todo_texto_visivel_tem_traducao(self):
        corpo = self.guia.split("<body>", 1)[1].split("<script>", 1)[0]
        corpo = re.sub(r"<[^>]+>", "\x00", corpo)
        fragmentos = {" ".join(p.split()) for p in corpo.split("\x00")}
        # exemplos e sinais que o proprio app nao traduz (ficam protegidos na pagina)
        exemplos = {"oi", "ou", "e", "o", ":", ",", ".", ").", "×", "›", "→",
                    "08:00", "18:30", "-23,5505"}
        for lang in ("pt", "en", "fr", "it", "ru"):
            dic = json.loads((ASSETS / f"idiomas/{lang}.json").read_text(encoding="utf-8"))
            faltando = [f for f in fragmentos
                        if f and not f.isdigit() and f not in exemplos and f not in dic]
            self.assertEqual(faltando, [], f"{lang}: textos sem traducao: {faltando[:6]}")


class GuiaEmQualquerTela(unittest.TestCase):
    """O guia tambem e' lido em aparelho estreito e em idioma mais longo.

    Print do Redmi Note 8 (dpi 460) em 11/12/2026: a linha de cada secao do guia
    mostra um codigo de tipo (RESPONDIDA_ENQUETE, e em italiano
    GESTISCI_AMMINISTRATORE). Com `white-space:nowrap` nao havia onde quebrar —
    o codigo nao tem espaco — entao em fr/it/ru ele empurrava a seta e o titulo
    para fora do resumo. A regra testada: etiqueta de codigo quebra e encolhe,
    nunca estoura.
    """

    def test_etiqueta_de_tipo_pode_quebrar(self):
        html = (ASSETS / "ajuda-wca.html").read_text(encoding="utf-8")
        regra = [l for l in html.splitlines() if l.strip().startswith('summary .tag{')]
        self.assertEqual(len(regra), 1, 'resumo do guia sem a regra .tag')
        corpo = regra[0]
        self.assertNotIn('white-space:nowrap', corpo)
        self.assertIn('white-space:normal', corpo)
        self.assertIn('overflow-wrap:anywhere', corpo)
        # teto de largura: o codigo nao pode tomar o lugar do titulo nem da seta
        self.assertIn('max-width:58%', corpo)
        # e a fonte acompanha a tela em vez de ser fixa
        self.assertIn('font-size:clamp(', corpo)

if __name__ == "__main__":
    unittest.main()
