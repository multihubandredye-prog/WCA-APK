"""Console da API: a tela de teste dentro do aplicativo.

A pagina da API so' responde em 127.0.0.1 no proprio aparelho, entao uma pagina
aberta fora dele nunca alcanca a API. Este console roda dentro do APK (assets) e
faz a chamada pelo mesmo caminho que as tarefas usam (ApiLocal), mostrando o
pedido e a resposta crua.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
ASSETS = RAIZ / "app/src/main/assets"
JAVA = RAIZ / "app/src/main/java/com/wca/independente"


class ConsoleApiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / "console-api.html").read_text(encoding="utf-8")
        cls.kt = (JAVA / "ConsoleApi.kt").read_text(encoding="utf-8")
        cls.principal = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        cls.menu = (ASSETS / "menu-wca.html").read_text(encoding="utf-8")

    def test_entra_pelo_menu_e_fecha_sozinho(self):
        self.assertIn('data-action="console"', self.menu)
        self.assertIn('"console" to { ConsoleApi(this, worker).abrir() }', self.principal)
        self.assertIn("fun fechar()", self.kt)
        self.assertIn("removeJavascriptInterface", self.kt)

    def test_usa_o_mesmo_caminho_das_tarefas(self):
        # A credencial interna e a fila da API sao as mesmas: se o console
        # respondesse por outro caminho, o teste deixaria de representar a tarefa.
        self.assertIn("ApiLocal.requisicao(", self.kt)
        self.assertIn("X-Device-Id", (JAVA / "ApiLocal.kt").read_text(encoding="utf-8"))
        self.assertNotIn("openConnection", self.kt)

    def test_so_aceita_pedido_da_propria_api(self):
        # Caminho sempre relativo a mesma API local (sem outro servidor na rede).
        self.assertIn('rota.startsWith("/")', self.kt)
        self.assertIn('rota.startsWith("//")', self.kt)
        self.assertIn('verbo !in setOf("GET", "POST", "PUT", "DELETE", "PATCH")', self.kt)
        self.assertIn("blockNetworkLoads = true", self.kt)

    def test_pagina_oferece_os_testes_pedidos(self):
        for rota in ("/send/message", "/chat/", "/disappearing", "/chats", "/devices",
                     "/app/status", "/user/check", "/user/info"):
            self.assertIn(rota, self.html, rota)
        # a tarefa de mensagens temporarias manda JID no caminho e no corpo
        self.assertIn("chat_jid:jid", self.html.replace('"', ""))
        self.assertIn("timer_seconds:seg", self.html.replace('"', ""))
        # e o numero usado para os testes vem preenchido
        self.assertIn("__TELEFONE__", (ASSETS / "console-api.html").read_text(encoding="utf-8"))
        self.assertIn('replace("__TELEFONE__", telefone)', self.kt)

    def test_mostra_a_resposta_e_o_tempo(self):
        for token in ("window.retorno", "pilula", "tempoResp", "jsonResp", "historico"):
            self.assertIn(token, self.html)
        self.assertIn("evaluateJavascript(", self.kt)

    def test_sem_px_no_css(self):
        css = re.search(r"<style>(.*?)</style>", self.html, re.S).group(1)
        self.assertIn("html{font-size:clamp(5.2px,1.5vw,6.6px)!important}", css)
        sem_raiz = css.replace("clamp(5.2px,1.5vw,6.6px)", "")
        self.assertNotRegex(sem_raiz, r"(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b")

    def test_todos_os_textos_do_menu_tem_traducao(self):
        for idioma in ("pt", "en", "fr", "it", "ru"):
            catalogo = json.loads((ASSETS / "idiomas" / f"{idioma}.json").read_text(encoding="utf-8"))
            self.assertIn("Console da API", catalogo, idioma)
            self.assertIn("Testar pedidos e ver as respostas", catalogo, idioma)


if __name__ == "__main__":
    unittest.main()
