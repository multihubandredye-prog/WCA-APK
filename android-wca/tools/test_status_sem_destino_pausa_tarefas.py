"""Pedido dev144: status/apagar status sem destinatário, pausa entre tarefas e voltar em camadas.

Os testes leem o código-fonte: o projeto Android não compila neste ambiente (sem SDK),
então o que dá para garantir aqui é que as regras combinadas no pedido estão escritas
no lugar certo e que ninguém reintroduziu os bloqueios antigos.
"""
import pathlib
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parent.parent
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
TELA = (TAREFAS / "TelaEnvioAvulso.kt").read_text(encoding="utf-8")
ARMAZEM = (TAREFAS / "ArmazenamentoEnvios.kt").read_text(encoding="utf-8")
MAIN = (RAIZ / "app/src/main/java/com/wca/independente/MainActivity.kt").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
GERADOR = (RAIZ / "tools/gerar_avulsas.py").read_text(encoding="utf-8")


class StatusSemDestinatario(unittest.TestCase):
    def test_tela_aceita_so_status_e_so_apagar_com_zero_destinos(self):
        trecho = TELA[TELA.index("val publica=acoes.all"):]
        trecho = trecho[:200]
        self.assertIn("noStatus()", trecho)
        execucao = (TAREFAS / "ExecucaoTarefas.java").read_text(encoding="utf-8")
        regra = execucao[execucao.index("public boolean noStatus()"):]
        regra = regra[:260]
        self.assertIn("publicaStatus()", regra)
        self.assertIn("Tipo.APAGAR_STATUS", regra)
        self.assertIn("Tipo.APAGAR_STATUS_ID", regra)

    def test_armazenamento_guarda_envio_so_de_apagar_status(self):
        # a variavel mudou de nome ao aceitar consultas (029/030/031) sem destino
        trecho = ARMAZEM[ARMAZEM.index("val semDestino ="):]
        trecho = trecho[:600]
        # a regra vem do proprio modelo: status, apagar status e consultas (029/030/031)
        # nao exigem destinatario. Antes daqui se montava uma Acao vazia para consultar
        # isso e o construtor recusava a consulta de avatar so com contatos/grupos.
        self.assertIn("semDestinatario", trecho)
        self.assertIn("if (semDestino) quantosDestinos in 0..", ARMAZEM)

    def test_js_nao_pede_destinatario_para_status_nem_apagar(self):
        self.assertIn("const semDestino=TIPOS_SEM_DESTINO", EXTRA)
        # os tipos de conta (nome do perfil / marcar como lida) tambem dispensam destino
        self.assertIn("'PERFIL_NOME','MARCAR_LIDA',", EXTRA)
        self.assertIn("'FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',...TIPOS_GRUPO]", EXTRA)
        self.assertIn("if(!soConsulta&&!soNoStatus&&!destinos.length)", EXTRA)

    def test_bloqueio_de_apagar_com_outras_tarefas_foi_removido(self):
        self.assertNotIn("Apagar não combina com outras tarefas no mesmo envio", EXTRA)
        self.assertNotIn("Apagar não combina", TELA)


class DestinoDoStatus(unittest.TestCase):
    """Regressão do "Destinatário inválido: status@broadcast" (print de 03/12 23:46).

    Sem destinatários a tela montava Destinatario("status@broadcast"), que não é
    número nem grupo, e requireJid recusava ANTES de qualquer envio.
    """

    def test_status_sem_destinatario_usa_o_numero_da_conta(self):
        trecho = TELA[TELA.index("val vazio ="):]
        trecho = trecho[:200]
        self.assertIn("ExecucaoTarefas.Destinatario(numero", trecho)
        self.assertNotIn("status@broadcast", trecho)

    def test_numero_da_conta_e_limpo_e_conferido(self):
        trecho = TELA[TELA.index("val numero = conta"):]
        trecho = trecho[:260]
        self.assertIn("substringBefore('@')", trecho)
        self.assertIn("[0-9]{5,20}", trecho)

    def test_alvo_vazio_e_reaproveitado_na_volta(self):
        trecho = TELA[TELA.index("val destino=if (d==null) vazio"):]
        self.assertIn("if (d==null) vazio", trecho[:200])

    def test_executor_ainda_troca_o_chat_para_status(self):
        # publicar E apagar status viram status@broadcast; o destinatario recebido
        # (numero da conta, quando a lista esta vazia) nao pode ir para o chat.
        executor = (TAREFAS / "ExecutorAvulso.kt").read_text(encoding="utf-8")
        self.assertIn('if (acao.noStatus()) "status@broadcast" else', executor)
        # a consulta (031/032) nao tem chat: sai antes de montar o chat do status
        self.assertLess(executor.index("DespachanteFluxos.consultar(c, dispositivo, paraMotor"),
            executor.index('if (acao.noStatus()) "status@broadcast" else'))
        execucao = (TAREFAS / "ExecucaoTarefas.java").read_text(encoding="utf-8")
        regra = execucao[execucao.index("public boolean noStatus()"):]
        self.assertIn("APAGAR_STATUS_ID", regra[:260])

    def test_requirejid_continua_recusando_status_broadcast(self):
        execucao = (TAREFAS / "ExecucaoTarefas.java").read_text(encoding="utf-8")
        trecho = execucao[execucao.index("public static void requireJid"):]
        trecho = trecho[:400]
        self.assertIn('"Destinatário inválido: " + jid', trecho)
        self.assertNotIn("status@broadcast", trecho)


class PausaEntreTarefas(unittest.TestCase):
    def test_campo_na_secao_de_envio(self):
        self.assertIn("Intervalo entre tarefas (segundos)", EXTRA)
        self.assertIn("AV.intervaloTarefas", EXTRA)
        self.assertIn("intervaloTarefasSegundos", EXTRA)

    def test_pedido_leva_a_pausa_e_valida_limite(self):
        self.assertIn('val pausaTarefas=pedido.optInt("intervaloTarefasSegundos",0)', TELA)
        self.assertIn("require(pausaTarefas in 0..600)", TELA)

    def test_pausa_acontece_entre_tarefas_do_mesmo_destinatario(self):
        trecho = TELA[TELA.index("if (indice>0 && pausaTarefas>0)"):]
        trecho = trecho[:420]
        self.assertIn("Thread.sleep(pausaTarefas*1000L)", trecho)
        self.assertIn("envioFase", trecho)

    def test_envio_salvo_guarda_e_valida_a_pausa(self):
        self.assertIn('require(!novo.has("intervaloTarefasSegundos")', ARMAZEM)
        self.assertIn("AV.intervaloTarefas=Number(item.intervaloTarefasSegundos)||0", EXTRA)

    def test_mesclagem_considera_a_pausa(self):
        self.assertIn("(item.intervaloTarefasSegundos||0)", EXTRA)


class VoltarEmCamadas(unittest.TestCase):
    def test_janela_de_envios_tem_o_proprio_voltar(self):
        # Sem o listener da janela, o voltar ia para a Activity e caia na aba principal.
        trecho = MAIN[MAIN.index("private fun abrirEnvios()"):]
        trecho = trecho[:4200]
        self.assertIn("janelaModal(dialog)", trecho)
        self.assertIn("dialogoEnvios = dialog; telaEnvios = tela", trecho)
        self.assertIn("if (dialogoEnvios != null || isFinishing || isDestroyed) return", trecho)

    def test_janela_modal_trata_a_volta_e_trava_eventos_duplicados(self):
        trecho = MAIN[MAIN.index("private fun tratarVoltarEmJanelas"):]
        trecho = trecho[:2200]
        self.assertIn("if (voltarEmAndamento) return true", trecho)
        self.assertIn("timer.postDelayed({ voltarEmAndamento = false }, 600)", trecho)
        self.assertIn("tela.voltar { envios.dismiss() }", trecho)
        trecho_janela = MAIN[MAIN.index("private fun janelaModal"):]
        trecho_janela = trecho_janela[:420]
        self.assertIn("KEYCODE_BACK", trecho_janela)
        self.assertIn("tratarVoltarEmJanelas()", trecho_janela)

    def test_onbackpress_consulta_a_janela_antes_da_aba(self):
        trecho = MAIN[MAIN.index("override fun onBackPressed"):]
        trecho = trecho[:400]
        self.assertLess(trecho.index("tratarVoltarEmJanelas()"), trecho.index("super.onBackPressed()"))
        self.assertIn("if (tratarVoltarEmJanelas()) return", trecho)

    def test_tela_consulta_o_dom_e_so_entao_fecha(self):
        trecho = TELA[TELA.index("fun voltar(aoFecharJanela"):]
        trecho = trecho[:900]
        self.assertIn("evaluateJavascript", trecho)
        # a pagina responde com uma funcao unica; a lista de seletores mora so no JS
        # (duplicada no Kotlin, ela ja esqueceu a tela de contatos que troca o #app).
        self.assertIn("window.avulsoTemCamada", trecho)
        self.assertIn("window.avulsoVoltar", trecho)
        self.assertIn("aoFecharJanela()", trecho)
        # sem CountDownLatch: a espera travava a thread principal quando a pagina nao respondia
        self.assertNotIn("CountDownLatch", trecho)

    def test_seletor_de_contatos_conta_como_camada(self):
        # abrirSeletorDestinos troca o #app inteiro: o estado fica em `seletor`,
        # nao numa classe de overlay no DOM.
        self.assertIn("if(typeof seletor!=='undefined'&&seletor)return true", EXTRA)
        trecho = EXTRA[EXTRA.index("window.avulsoVoltar=function()"):]
        trecho = trecho[:600]
        self.assertIn("fecharSeletor(false)", trecho)
        self.assertLess(trecho.index("fecharSeletor(false)"), trecho.index(".task-picker-overlay"))

    def test_js_fecha_de_dentro_para_fora(self):
        trecho = EXTRA[EXTRA.index("window.avulsoVoltar=function()"):]
        trecho = trecho[:1600]
        # 22/12: a tela da funcao virou camada entre os overlays e o painel aberto.
        ordem = [trecho.index(c) for c in (".task-picker-overlay", ".salvos-overlay", "funcaoTelaAberta", "details.task-panel[open]")]
        self.assertEqual(ordem, sorted(ordem), "o seletor de tarefas tem que fechar antes da tarefa aberta")
        self.assertIn("fecharSeletorTarefa", trecho)


class NomeDoTipo(unittest.TestCase):
    def test_rotulos_dos_status_existem(self):
        for rotulo in ("Status de texto", "Status com imagem", "Status com vídeo", "Responder ao status"):
            self.assertIn(rotulo, EXTRA)

    def test_tarefa_nova_nasce_aberta(self):
        self.assertIn("painel.open=true;tarefasAbertas.add(a)", GERADOR)
        self.assertNotIn("painelParefaNova", GERADOR)


if __name__ == "__main__":
    unittest.main()
