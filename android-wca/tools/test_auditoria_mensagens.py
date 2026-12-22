# -*- coding: utf-8 -*-
"""Auditoria das mensagens e do caminho da tarefa de grupo (1.0.74).

Tres defeitos relatados nesta rodada:

1. "Escolha ao menos um contato ou grupo" com grupo marcado (print 18:02): a
   aba montava a acao sem `alvos` nas tarefas de conversa.
2. Restricao do grupo e topico do grupo nao entravam em `mexeEmGrupo()`: o
   perfil exigia destinatario e a tarefa nunca rodava.
3. Os avisos das camadas Kotlin/Java nao tinham chave nos 5 idiomas: o Android
   casa a string INTEIRA no catalogo, entao quem usava outro idioma via tudo em
   portugues (a tela ja' chamava IdiomaWca.t).

Os testes abaixo travam os tres consertos e o saneamento dos catalogos.
"""
import json
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
IDIOMAS = RAIZ / "app/src/main/assets/idiomas"
AVULSO = RAIZ / "app/src/main/assets/tarefas-avulsas.html"

MOTOR = (TAREFAS / "MotorFluxo.java").read_text(encoding="utf-8")
ARMAZENAMENTO = (TAREFAS / "ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
FERRAMENTA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")


def catalogo(idioma):
    return json.loads((IDIOMAS / f"{idioma}.json").read_text(encoding="utf-8"))


class GrupoExistenteTest(unittest.TestCase):
    def test_restricao_e_topico_sao_consulta(self):
        trecho = MOTOR[MOTOR.index("public boolean mexeEmGrupo()"):]
        trecho = trecho[:trecho.index("}")]
        for tipo in ("GRUPO_RESTRICAO", "GRUPO_TOPICO"):
            self.assertIn(f"type==TipoAcao.{tipo}", trecho)

    def test_restricao_valida_o_valor(self):
        # "1" bloqueia, "0" libera -- qualquer outro valor para no motor.
        self.assertIn('throw new IllegalArgumentException("Escolha bloquear ou liberar a edição do grupo")', MOTOR)
        self.assertIn('type == TipoAcao.GRUPO_RESTRICAO', MOTOR)

    def test_topico_vazio_continua_valido(self):
        # Tópico vazio LIMPA a descricao: nao pode virar erro.
        trecho = MOTOR[MOTOR.index("else if (type == TipoAcao.GRUPO_TOPICO)"):]
        trecho = trecho[:trecho.index("else if")]
        self.assertNotIn("conteudo.trim().isEmpty()", trecho)


class LinkTest(unittest.TestCase):
    def test_link_tem_validacao_propria_no_armazenamento(self):
        # Antes caia no ramo generico e um link vazio salvava.
        trecho = ARMAZENAMENTO[ARMAZENAMENTO.index("else if (tipoAcao == MotorFluxo.TipoAcao.LINK)"):]
        trecho = trecho[:trecho.index("} else {")]
        self.assertIn("https?://", trecho)
        self.assertIn("Link aceita no máximo título e descrição.", trecho)


class AlvosDaAbaTest(unittest.TestCase):
    def test_tarefas_de_conversa_montam_alvos(self):
        # O ramo novo de paraAcaoAvulsa; sem ele o aviso do print 18:02 volta.
        self.assertIn("a.type==='MARCAR_LIDA'||a.type==='FIXAR_CONVERSA'||a.type==='MENSAGEM_TEMPORARIA'", FERRAMENTA)
        self.assertIn("const escolhidos=", FERRAMENTA)

    def test_eliminar_grupos_nao_pede_lista_do_topo(self):
        # Os grupos ja' sao escolhidos dentro do cartao; nao pode pedir duas vezes.
        trecho = FERRAMENTA[FERRAMENTA.index("const TYPES_WITHOUT_TARGET=["):]
        trecho = trecho[:trecho.index("];")]
        self.assertIn("GRUPO_SAIR", trecho)


class CatalogosTest(unittest.TestCase):
    def test_cinco_idiomas_com_o_mesmo_conjunto(self):
        conjuntos = {i: frozenset(catalogo(i)) for i in ("pt", "en", "fr", "it", "ru")}
        self.assertEqual(len(set(conjuntos.values())), 1,
                         {i: len(c) for i, c in conjuntos.items()})

    def test_avisos_das_camadas_tem_traducao(self):
        # Todo aviso fixo de require/IllegalArgumentException nas camadas que
        # mostram mensagem ao usuario precisa existir nos catalogos.
        pt = catalogo("pt")
        padroes = [
            r'IllegalArgumentException\("([^"\\]{6,160})"\)',
            r'require\([^\n]*\)\s*\{\s*"([^"\\]{6,160})"\s*\}',
            r'check\([^\n]*\)\s*\{\s*"([^"\\]{6,160})"\s*\}',
            r'error\("([^"\\]{6,160})"\)',
        ]
        faltando = set()
        for arquivo in sorted(TAREFAS.glob("*")):
            if arquivo.suffix not in (".kt", ".java"):
                continue
            texto = arquivo.read_text(encoding="utf-8")
            for padrao in padroes:
                for msg in re.findall(padrao, texto):
                    if "$" in msg or msg.startswith("Campo inválido"):
                        continue  # interpolada ou chave montada em tempo de execucao
                    if msg not in pt:
                        faltando.add(msg)
        self.assertEqual(sorted(faltando), [])

    def test_chaves_da_aba_avulsa_existem(self):
        pt = catalogo("pt")
        html = AVULSO.read_text(encoding="utf-8")
        faltando = {c for c in re.findall(r"tr\('((?:[^'\\]|\\.){6,200})'\)", html) if c not in pt}
        self.assertEqual(sorted(faltando), [])

    def test_uma_unica_definicao_de_tr(self):
        # A camada avulsa roda DENTRO do editor: repetir const tr quebra a aba.
        html = AVULSO.read_text(encoding="utf-8")
        self.assertEqual(html.count("const tr="), 1)


if __name__ == "__main__":
    unittest.main()
