"""Inventário do aplicativo: o que o APK contém.

O inventário cruzado com as cenas e os projetos do Tasker pertence ao repositório de
origem (W-C-A_GO). Aqui a checagem é do APK: telas, idiomas e ferramentas presentes.
"""
import json
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
ASSETS = RAIZ / "app/src/main/assets"


class InventarioTest(unittest.TestCase):
    def test_telas_e_idiomas_do_apk(self):
        # As telas que o app abre precisam estar no APK.
        for tela in ("tarefas-avulsas.html", "tarefas-editor.html", "menu-wca.html",
                     "configuracoes-api.html", "receiver-eventos.html", "caixa-postal.html",
                     "console-api.html"):
            self.assertTrue((ASSETS / tela).is_file(), tela)
        for idioma in ("pt", "en", "fr", "it", "ru"):
            catalogo = json.loads((ASSETS / "idiomas" / f"{idioma}.json").read_text(encoding="utf-8"))
            self.assertGreater(len(catalogo), 1000, idioma)
            self.assertIn("INSTALAÇÃO", catalogo, idioma)

    def test_ferramentas_de_geracao_presentes(self):
        # As telas da aba ENVIOS são geradas: sem o gerador, o APK não é reproduzível.
        self.assertTrue((RAIZ / "tools/gerar_avulsas.py").is_file())
        self.assertTrue((RAIZ / "tools/assets/avulso-extra.js").is_file())
        self.assertTrue((RAIZ / "app/src/main/assets/tarefas-avulsas.html").is_file())

    def test_repositorio_de_origem_nao_aparece_no_app(self):
        # O APK fala com o repositório do aplicativo, nunca com o projeto antigo.
        import re
        codigo = "\n".join(p.read_text(encoding="utf-8", errors="ignore")
                            for p in (RAIZ / "app/src/main/java").rglob("*.kt"))
        self.assertIn("multihubandredye-prog/WCA-APK", codigo)
        self.assertNotIn("W-C-A_GO", codigo)


if __name__ == "__main__":
    unittest.main()
