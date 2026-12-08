"""Auditoria de traducao do aplicativo inteiro.

Nasceu de duas capturas de tela (08/12) mostrando "Tudo atualizado", "Api: 1.3.50"
e "VERIFICANDO ATUALIZACOES / Consultando o repositorio..." em portugues com o
aplicativo em ingles. Corrigir so aquelas janelas nao resolvia o pedido: a regra
aqui e' que NENHUM texto visivel fique fora do catalogo nos 5 idiomas.

O teste varre o codigo Kotlin, pega as frases em portugues que podem chegar a
uma TextView/Button/dialogo/HTML e exige que existam em pt.json (e, por
consequencia, nos outros quatro: test_idiomas confere o conjunto igual).

Ficam de fora, de proposito:
- comentarios (nunca chegam a tela);
- chaves tecnicas (URLs, nomes de arquivo, packages, campos do .env);
- textos de `check(...)`: sao mensagens de programacao, nao aparecem ao usuario.
"""
from __future__ import annotations

import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
FONTE = RAIZ / "app/src/main/java/com/wca/independente"
IDIOMAS = ("pt", "en", "it", "fr", "ru")

# Palavras que denunciam portugues. "api", "whatsapp" e "wca" NAO entram: sao
# nomes proprios iguais nos cinco idiomas.
MARCAS_PT = re.compile(
    r"[ãõçáéíóúâêôàÃÕÇÁÉÍÓÚÂÊÔÀ]|\b(não|nao|possivel|para|com|sem|que|uma|dos|das|pelo|pela|você|voce|"
    r"código|preencha|escolha|salvar|fechar|abrir|mensagem|número|dispositivo|conta|"
    r"grupo|contato|envio|perfil|atualiz\w*|verific\w*|erro|falha|tentar|aguard\w*|"
    r"baix\w*|instal\w*|reinici\w*|conect\w*|licen\w*|assinat\w*|tarefa\w*|configura\w*|"
    r"removid\w*|toque|quando|voltar|agora|versão|tudo|copiad\w*|esta|este|mais|dia|dias|"
    r"hoje|depois|antes|nova|novo)\b",
    re.I,
)

# Chaves tecnicas e conteudo que nunca e' rotulo.
IGNORAR = re.compile(
    r"^(https?://|android\.|com\.|org\.|java\.|kotlin\.|application/|text/|image/|"
    r"[\w-]+\.(json|xml|html|css|js|png|apk|gradle|kt|txt|log|so|bin)$|"
    r"[A-Za-z0-9_]+_[A-Za-z0-9_]+$|/|\.env|wca:|wca-|%[sd]|\d)",
)

# Chaves de JSON, nomes de interface JS e pedacos de interpolacao.
TECNICO = re.compile(
    r"^([a-z][A-Za-z0-9]*|[A-Za-z_][\w.]*\(\)|\$[\w ]+|\s*\$\w+\s*|"
    r"[\w.\-]+\.[a-z]{2,4}|available:|[^\s]*\|[^\s]*|[\w]+\[.*\])$"
)

# Literais que sao dados de programa, nao texto de tela.
DADOS = {
    "release válida", "o que acontece", "dia restante", "dia", "dias",
    "bagunça", "tudo grande demais", "só anima ao trocar", "só a troca de aba anima",
    "a API nem ", "nao instalada -> X", "não instalada -> X",
    "Available", "situacaoResumo",
}

# Campos de `check(...)`: guarda de programacao (o usuario nunca ve a frase).
LINHA_CHECK = re.compile(r"^\s*check\(")


def _mascara_comentarios(texto: str) -> str:
    """Troca comentarios por espacos, preservando as linhas."""
    def linha(bloco: str) -> str:
        return re.sub(r"//.*$", lambda m: " " * len(m.group(0)), bloco, flags=re.M)

    texto = re.sub(r"/\*.*?\*/", lambda m: re.sub(r"[^\n]", " ", m.group(0)), texto, flags=re.S)
    return linha(texto)


def frases_visiveis() -> dict[str, list[str]]:
    """Mapa frase -> arquivos onde ela aparece como texto de tela."""
    achadas: dict[str, list[str]] = {}
    for arquivo in sorted(FONTE.glob("*.kt")):
        original = arquivo.read_text(encoding="utf-8")
        texto = _mascara_comentarios(original)
        for m in re.finditer(r'"((?:[^"\\\n]|\\.){2,400})"', texto):
            frase = m.group(1)
            if not MARCAS_PT.search(frase):
                continue
            if frase in DADOS or IGNORAR.search(frase.strip()) or TECNICO.match(frase):
                continue
            # Interpolacao pura ("$quando $consequencia") e' montagem, nao rotulo.
            sem_variaveis = re.sub(r"\$\{?[\w.\-]+\}?", "", frase)
            if re.search(r"\$", frase) and not re.search(r"[A-Za-zÀ-Ú]{3,}", sem_variaveis):
                continue
            # Chamada/identificador JS dentro de HTML montado no Kotlin.
            if re.fullmatch(r"[A-Za-z_][\w.]*\([^()]*\)", frase.strip()):
                continue
            # Especificacao de opcoes (valor:rotulo|...) de configuracao.
            if "|" in frase and re.match(r"^[\w:=\-|]+$", frase.replace("NÃO ENVIAR", "")):
                continue
            # HTML/CSS/JS inline: nao e' rotulo (as janelas HTML sao auditadas
            # pelos testes de cada janela e recebem traducao no Kotlin).
            if frase.count("{") > 1 or frase.count("}") > 1 or ";" in frase or "<" in frase:
                continue
            if re.search(r"[\w]+\.(kt|json|py|sh|so|apk)\b", frase):
                continue
            if "IdiomaWca" in frase or "JSONObject" in frase:
                continue
            linha = original.count("\n", 0, m.start()) + 1
            conteudo_linha = original.split("\n")[linha - 1]
            # check(...) e' mensagem interna.
            if LINHA_CHECK.match(conteudo_linha) or " check(" in conteudo_linha:
                continue
            # Mensagem enviada ao WhatsApp (texto de dados do usuario).
            if "Solicito a aceleração" in frase:
                continue
            achadas.setdefault(frase, []).append(f"{arquivo.name}:{linha}")
    return achadas


class AuditoriaTraducaoTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalogos = {
            idi: json.loads((RAIZ / "app/src/main/assets/idiomas" / f"{idi}.json").read_text(encoding="utf-8"))
            for idi in IDIOMAS
        }

    def test_toda_frase_visivel_do_kotlin_esta_no_catalogo(self):
        faltando = {f: a for f, a in frases_visiveis().items() if f not in self.catalogos["pt"]}
        self.assertEqual(
            faltando, {},
            f"{len(faltando)} frase(s) em portugues fora do catalogo — "
            f"ex.: {list(faltando.items())[:3]}",
        )

    def test_frase_inteira_nao_depende_do_prefixo(self):
        """Toda frase de 2+ palavras precisa da chave INTEIRA no catalogo.

        O prefixo existe para valor variavel no fim ("Atualizar para 1.0.99"), nao
        para rotulo fixo. Sem esta regra, "ARMAZENAMENTO PRIVADO" era traduzido
        pela metade: a chave nao existia e so "ARMAZENAMENTO" casava, produzindo
        "STORAGE PRIVADO" no aplicativo em ingles.
        """
        faltando = {}
        for frase, locais in frases_visiveis().items():
            if frase in self.catalogos["pt"]:
                continue
            # fragmento montado com valor variavel no fim continua aceito
            if re.search(r"\$\{?[\w.]+", frase):
                continue
            # rotulo curto de uma palavra pode faltar (nome proprio/token)
            if len(frase.split()) < 2:
                continue
            faltando[frase] = locais
        self.assertEqual(faltando, {}, f"{len(faltando)} frase(s) sem chave exata: {list(faltando)[:3]}")

    def test_frases_novas_existem_nos_cinco_idiomas(self):
        """O conjunto e' o mesmo nos 5 (test_idiomas) e nenhum valor ficou vazio."""
        for idi, catalogo in self.catalogos.items():
            vazios = [k for k, v in catalogo.items() if not isinstance(v, str) or not v.strip()]
            self.assertEqual(vazios, [], f"{idi}: chaves vazias {vazios[:5]}")

    def test_rotulos_dos_html_estao_no_catalogo(self):
        """As telas HTML (guia, menu, tarefas, avaliacoes) tambem aparecem ao usuario."""
        base = RAIZ / "app/src/main/assets"
        faltando = {}
        for arquivo in sorted(base.glob("*.html")):
            texto = arquivo.read_text(encoding="utf-8")
            for m in re.finditer(r'(?:aria-label|placeholder|title)="([^"]{2,120})"', texto):
                rotulo = m.group(1)
                if not MARCAS_PT.search(rotulo) or rotulo in self.catalogos["pt"]:
                    continue
                faltando[f"{arquivo.name}: {rotulo}"] = True
        self.assertEqual(faltando, {}, f"{len(faltando)} rotulo(s) HTML sem traducao")

    def test_gancho_global_instalado(self):
        """A rede de seguranca (TraducaoGlobal) precisa estar ligada nas janelas."""
        principal = (FONTE / "MainActivity.kt").read_text(encoding="utf-8")
        dialogo = (FONTE / "DialogoAnimado.kt").read_text(encoding="utf-8")
        hook = (FONTE / "TraducaoGlobal.kt").read_text(encoding="utf-8")
        self.assertIn("TraducaoGlobal.ligar(overlay)", principal)
        self.assertIn("TraducaoGlobal.vigiar(content)", dialogo)
        # so troca o texto INTEIRO: dado do usuario nunca e' tocado
        self.assertIn("if (novo != atual) v.text = novo", hook)
        self.assertIn("setOnHierarchyChangeListener", hook)

    def test_texto_com_valor_variavel_casa_por_prefixo(self):
        """'Atualizar para 1.0.99' e 'Baixando… 42%' precisam do prefixo fixo."""
        idioma = (FONTE / "IdiomaWca.kt").read_text(encoding="utf-8")
        self.assertIn("lastIndexOf(' '", idioma)
        self.assertIn("return traduzido + original.substring(corte)", idioma)
        # regra unica: a janela usa IdiomaWca.t, sem uma segunda implementacao
        dialogo = (FONTE / "DialogoWca.kt").read_text(encoding="utf-8")
        self.assertNotIn("private fun traduzir(", dialogo)
        # e a pagina HTML usa a mesma ideia no JS injetado
        self.assertIn("for(let c=s.length;c>1;c=s.lastIndexOf(' ',c-1))", idioma)

    def test_regra_de_traducao_por_prefixo_se_comporta(self):
        """Simula o IdiomaWca.t: valor variavel traduz, dado do usuario nao.

        E' o teste que reproduz os dois prints: sem ele, uma frase como
        "Atualizar para 1.0.99" ficaria inteira em portugues.
        """

        def t(frase: str, idioma: str = "en") -> str:
            dicionario = self.catalogos[idioma]
            if frase in dicionario:
                return dicionario[frase]
            corte = len(frase)
            while corte > 1:
                pedaco = frase[:corte]
                if pedaco in dicionario:
                    return dicionario[pedaco] + frase[corte:]
                espaco = frase.rfind(" ", 0, corte - 1)
                if espaco <= 0:
                    break
                corte = espaco
            return frase

        # frases dos prints (08/12) e variacoes com valor no fim
        self.assertEqual(t("Tudo atualizado"), "Everything updated")
        self.assertEqual(t("Atualizar para 1.0.99"), "Update to 1.0.99")
        self.assertTrue(t("Baixando a versão… 1.1.00 — 42%").startswith("Downloading"))
        self.assertEqual(t("Aplicativo: 1.1.00"), "App: 1.1.00")
        self.assertEqual(t("INFORMAÇÕES DO APARELHO"), "DEVICE INFORMATION")
        # rotulo fixo tem de ter chave INTEIRA (nao pode sair pela metade)
        self.assertEqual(t("ARMAZENAMENTO PRIVADO"), "PRIVATE STORAGE")
        # dado do usuario nunca muda
        for dado in ("João da Silva", "5511999998888", "Minha conexão principal"):
            self.assertEqual(t(dado), dado)

    def test_janelas_montadas_em_html_traduzem_no_kotlin(self):
        """HTML do Kotlin nao passa pelo gancho de views: os rotulos sao traduzidos antes."""
        for arquivo, frases in {
            "ResultadoPremium.kt": ('"VERIFICAÇÃO PREMIUM"', '"Usuário"', '"FECHAR"'),
            "Avisos.kt": ('"AVISO IMPORTANTE"', '"FECHAR"'),
            "NovidadesAtualizacao.kt": ("t(",),
            "ProgressoReinicio.kt": ("IdiomaWca.t(activity, titulo)",),
        }.items():
            texto = (FONTE / arquivo).read_text(encoding="utf-8")
            for frase in frases:
                self.assertIn(frase, texto, f"{arquivo} sem {frase}")


if __name__ == "__main__":
    unittest.main(verbosity=2)
