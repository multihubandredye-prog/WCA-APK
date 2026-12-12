"""Criar grupo e tornar administradores (pedido dev163).

O usuario descreveu: criar o grupo, escolher os participantes e, em cada um, um
botao pequeno que alterna ADM / NAO ADM. O PRIMEIRO participante nasce ADM e os
demais NAO ADM. A promocao tambem vale para um grupo que ja existe.

Nada disso tem gatilho: as duas tarefas rodam pela aba ENVIOS, como a 031.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
T = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
EXECUCAO = (T / "ExecucaoTarefas.java").read_text(encoding="utf-8")
MOTOR = (T / "MotorFluxo.java").read_text(encoding="utf-8")
DESPACHANTE = (T / "DespachanteFluxos.kt").read_text(encoding="utf-8")
ARMAZEM = (T / "ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
AVULSO = (T / "ExecutorAvulso.kt").read_text(encoding="utf-8")
EDITOR = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
CSS = (RAIZ / "tools/assets/avulso.css").read_text(encoding="utf-8")
IDIOMAS = RAIZ / "app/src/main/assets/idiomas"


class Tipos(unittest.TestCase):
    def test_enums_tem_os_dois_tipos(self):
        for fonte in (EXECUCAO, MOTOR):
            self.assertIn("CRIAR_GRUPO", fonte)
            self.assertIn("GERENCIAR_ADMIN", fonte)

    def test_nao_publicam_no_status(self):
        # consulta() inclui os tipos de grupo, mas noStatus() precisa exclui-los:
        # senao o grupo iria para status@broadcast.
        trecho = EXECUCAO[EXECUCAO.index("public boolean noStatus()"):]
        self.assertIn("consulta() && !grupo()", trecho[:400])
        trecho = MOTOR[MOTOR.index("public boolean noStatus()"):]
        self.assertIn("consulta() && !grupo()", trecho[:400])

    def test_sem_destinatario_na_pausa(self):
        trecho = EXECUCAO[EXECUCAO.index("public static boolean semDestinatario"):]
        trecho = trecho[:700]
        self.assertIn("Tipo.CRIAR_GRUPO", trecho)
        self.assertIn("Tipo.GERENCIAR_ADMIN", trecho)


class Regras(unittest.TestCase):
    def test_criar_exige_nome_e_participante(self):
        trecho = EXECUCAO[EXECUCAO.index("case CRIAR_GRUPO:"):]
        trecho = trecho[:900]
        self.assertIn("Informe o nome do grupo", trecho)
        self.assertIn("Escolha ao menos um participante", trecho)
        self.assertIn("MAX_PARTICIPANTES_GRUPO", trecho)

    def test_gerenciar_aceita_grupo_vazio_antes_do_app(self):
        # A tarefa da aba chega com o grupo escolhido ou so com os participantes
        # (o app junta os jids depois): a validacao nao pode barrar o disparo.
        trecho = EXECUCAO[EXECUCAO.index("case GERENCIAR_ADMIN:"):]
        trecho = trecho[:900]
        self.assertIn("alvos.isEmpty()", trecho)
        self.assertNotIn("alvos.size() < 2", trecho)
        self.assertIn("endsWith(\"@g.us\")", trecho)

    def test_participante_nao_pode_ser_grupo(self):
        # O motor recusa @g.us em requireParticipante; o despachante explica o porque.
        trecho = MOTOR[MOTOR.index("static void requireParticipante"):]
        trecho = trecho[:220]
        self.assertNotIn("@g", trecho)
        self.assertIn("@lid", trecho)
        desp = DESPACHANTE[DESPACHANTE.index("private fun jidDeParticipante"):]
        self.assertIn("não pode ser participante", desp)

    def test_admin_precisa_estar_na_lista(self):
        trecho = EXECUCAO[EXECUCAO.index("case CRIAR_GRUPO:"):]
        trecho = trecho[:2000]
        self.assertIn("Administrador fora da lista de participantes", trecho)
        self.assertIn('o.startsWith("ADMIN:")', trecho)


class API(unittest.TestCase):
    def test_cria_pelo_endpoint_certo(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun criarGrupo"):]
        trecho = trecho[:1400]
        self.assertIn('"/group"', trecho)
        self.assertIn('"title"', trecho)
        self.assertIn('"participants"', trecho)
        self.assertIn('"group_id"', trecho)

    def test_promove_pelo_endpoint_de_participantes(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun promoverAdministradores"):]
        trecho = trecho[:1200]
        self.assertIn('"/group/participants/promote"', trecho)
        self.assertIn('"group_id"', trecho)

    def test_jid_do_participante(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun jidDeParticipante"):]
        self.assertIn('"$t@s.whatsapp.net"', trecho)

    def test_falha_da_promocao_nao_esconde_o_grupo(self):
        # O grupo pode existir mesmo se a promocao falhar: a resposta avisa.
        trecho = DESPACHANTE[DESPACHANTE.index("private fun criarGrupo"):]
        trecho = trecho[:2000]
        self.assertIn("aviso", trecho)

    def test_aba_recebe_o_resultado_sem_destinatario(self):
        trecho = AVULSO[AVULSO.index("fun consultar("):]
        trecho = trecho[:1600]
        self.assertIn("Tipo.CRIAR_GRUPO", trecho)
        self.assertIn("Tipo.GERENCIAR_ADMIN", trecho)


#/ 12/12, 11:36: os titulos das tarefas entraram tambem no mapa NOMES_TIPO_TARETA (a janela do que
#/ falta cita a tarefa pelo nome do seletor). A busca entao comeca no seletor, nao no inicio do arquivo.
def titulo_do_seletor(texto, titulo):
    i = texto.index('function opcao(titulo,chaveIcone')
    return texto.index("'" + titulo + "'", i)


class Tela(unittest.TestCase):
    def test_os_dois_aparecem_no_seletor(self):
        self.assertIn("'Criar grupo'", EDITOR)
        self.assertIn("'Tornar administradores'", EDITOR)

    def test_so_aparecem_na_aba_envios(self):
        # Sem gatilho: no editor de perfis os dois tiles nao existem.
        for titulo in ("Criar grupo", "Tornar administradores"):
            i = titulo_do_seletor(EDITOR, titulo)
            trecho = EDITOR[max(0, i-140):i]
            self.assertIn("if(window.abaAvulsa)", trecho, titulo)

    def test_botao_alterna_adm(self):
        trecho = EDITOR[EDITOR.index("function ajudaParticipantes"):]
        trecho = trecho[:2600]
        self.assertIn("admins", trecho)
        self.assertIn("aria-pressed", trecho)
        self.assertIn("'ADM'", trecho)
        self.assertIn("'NÃO ADM'", trecho)

    def test_primeiro_nasce_adm(self):
        trecho = EDITOR[EDITOR.index("function ajudaParticipantes"):]
        trecho = trecho[:3000]
        self.assertIn("a.admins=[a.participantes[0]]", trecho)

    def test_escolha_chega_ao_android(self):
        # A tela guarda em opcoes "ADMIN:<jid>", que e o que ExecucaoTarefas le.
        trecho = EDITOR[EDITOR.index("function atualizarOpcoesParticipantes"):]
        trecho = trecho[:900]
        self.assertIn("'ADMIN:'", trecho)
        self.assertIn("a.alvos=", trecho)

    def test_aba_mostra_grupo_sem_lista_de_destinatarios(self):
        trecho = EXTRA[EXTRA.index("const TIPOS_SEM_DESTINO"):]
        trecho = trecho[:420]
        self.assertIn("'CRIAR_GRUPO'", trecho)
        self.assertIn("'GERENCIAR_ADMIN'", trecho)
        # Rotulos e resumo na aba
        self.assertIn("CRIAR_GRUPO:'Criar grupo'", EXTRA)

    def test_botao_adm_tem_css(self):
        self.assertIn("button.adm.ativo", CSS)
        # px segue proibido, exceto nos limites do clamp() da raiz (o teto).
        sem_raiz = CSS.replace("clamp(5.2px,1.5vw,6.6px)", "")
        self.assertNotRegex(sem_raiz, r"(?<![\w.])-?(?:\d+(?:\.\d*)?|\.\d+)px\b")


class Idiomas(unittest.TestCase):
    def test_toda_string_nova_esta_nas_cinco_linguas(self):
        import json
        chaves = ["ADM", "NÃO ADM", "ESCOLHER PARTICIPANTES", "Grupo criado",
                  "Administradores promovidos", "Remover participante"]
        for lingua in ("pt", "en", "fr", "it", "ru"):
            dados = json.loads((IDIOMAS / f"{lingua}.json").read_text(encoding="utf-8"))
            for chave in chaves:
                self.assertIn(chave, dados, f"{lingua}: {chave}")
                self.assertTrue(dados[chave].strip())


if __name__ == "__main__":
    unittest.main()
