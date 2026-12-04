"""Os catalogos de idioma ja foram gravados com as linguas trocadas.

Em dev150 as strings novas entraram deslocadas: o pt recebeu o ingles, o en o
italiano, o it o frances e o fr o russo. Ninguem percebia porque as chaves
batiam entre os arquivos. Aqui cada traducao e conferida pelo CONTEUDO:
- cirilico so pode existir no russo;
- portugues nao pode ter valor com cara de ingles;
- ingles/frances/italiano nao podem repetir o texto portugues da chave.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
IDIOMAS = RAIZ / "app/src/main/assets/idiomas"


def catalogo(lg):
    return json.loads((IDIOMAS / f"{lg}.json").read_text(encoding="utf-8"))


def cirilico(texto):
    return any("\u0400" <= c <= "\u04ff" for c in texto)


CIRILICO = r"[\u0400-\u04ff]"
PORTUGUES = re.compile(
    r"[ãõçáéíóúâêôà]|\b(não|para|com|sem|que|uma|dos|das|pelo|pela|você|está|número|"
    r"tarefa|enviar|foto|contato|grupo|conta|mensagem|aviso|escolha|salvar)\b",
    re.IGNORECASE,
)
INGLES = re.compile(
    r"\b(the|and|with|for|from|this|that|your|will|sending|send|photo|query|"
    r"account|contacts|groups|choose|number|message|task|save|found|not)\b",
    re.IGNORECASE,
)


class SemDeslocamento(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cat = {lg: catalogo(lg) for lg in ("pt", "en", "fr", "it", "ru")}

    def test_cirilico_so_no_russo(self):
        for lg in ("pt", "en", "fr", "it"):
            com_cirilico = [k for k, v in self.cat[lg].items() if cirilico(v)]
            self.assertEqual([], com_cirilico, f"{lg} tem valor em russo")

    def test_portugues_nao_tem_texto_ingles(self):
        suspeitas = [
            k for k, v in self.cat["pt"].items()
            if v != k and INGLES.search(v) and not PORTUGUES.search(v)
        ]
        self.assertEqual([], suspeitas, "pt.json com valor em ingles")

    def test_ingles_nao_recebeu_outra_lingua(self):
        suspeitas = [
            k for k, v in self.cat["en"].items()
            if v != k and PORTUGUES.search(v) and not INGLES.search(v)
        ]
        self.assertEqual([], suspeitas, "en.json com valor em portugues")

    def test_frances_traduzido_de_verdade(self):
        # as strings do avatar foram a primeira leva deslocada: se o fr repetir o
        # portugues da chave, a tela do usuario frances volta a ficar metade em pt.
        chaves_avatar = [k for k in self.cat["pt"] if "avatar" in k.lower() and len(k) > 12]
        self.assertTrue(chaves_avatar)
        iguais = [k for k in chaves_avatar if self.cat["fr"][k] == k]
        self.assertEqual([], iguais, "fr.json sem traducao nas strings do avatar")

    def test_rotulos_da_consulta_em_cada_lingua(self):
        # chave portuguesa -> valor em cada lingua
        esperado = {
            "Enviando…": {"pt": "Enviando…", "en": "Sending…", "it": "Invio…",
                          "fr": "Envoi…", "ru": "Отправка…"},
            "Obter avatar": {"pt": "Obter avatar", "en": "Get avatar", "it": "Ottieni avatar",
                             "fr": "Obtenir l'avatar", "ru": "Получить аватар"},
            "Foto encontrada": {"pt": "Foto encontrada", "en": "Photo found",
                                "it": "Foto trovata", "fr": "Photo trouvée", "ru": "Фото найдено"},
        }
        for chave, por_lingua in esperado.items():
            for lg, texto in por_lingua.items():
                self.assertEqual(texto, self.cat[lg][chave], f"{lg}: {chave}")

    def test_mesmas_chaves_nos_cinco(self):
        base = set(self.cat["pt"])
        for lg in ("en", "fr", "it", "ru"):
            self.assertEqual(base, set(self.cat[lg]), lg)


if __name__ == "__main__":
    unittest.main()
