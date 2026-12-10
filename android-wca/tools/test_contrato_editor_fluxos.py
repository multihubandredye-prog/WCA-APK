"""Contrato entre o que o editor grava e o que o aplicativo aceita ao salvar.

O editor é um HTML injetado na WebView; o Android valida o mesmo JSON em
ArmazenamentoFluxos.kt e relê em LeitorFluxos.kt. Sem este teste, um campo novo
no editor pode virar "perfil não salva" silencioso no aparelho.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
EDITOR = ROOT / 'app/src/main/assets/tarefas-editor.html'
TAREFAS = ROOT / 'app/src/main/java/com/wca/independente/tarefas'


class ContratoEditorFluxosTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = EDITOR.read_text(encoding='utf-8')
        cls.armazenamento = (TAREFAS / 'ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
        cls.leitor = (TAREFAS / 'LeitorFluxos.kt').read_text(encoding='utf-8')
        cls.despachante = (TAREFAS / 'DespachanteFluxos.kt').read_text(encoding='utf-8')

    def test_tipos_de_acao_conhecidos_pelos_dois_lados(self):
        # Cada tipoTi que o editor oferece precisa existir no enum Java e no leitor.
        tipos_editor = {'ENQUETE', 'LINK', 'LOCALIZACAO', 'APAGAR'}
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        enum = re.search(r'enum TipoAcao \{([^}]*)\}', motor).group(1)
        for tipo in tipos_editor:
            self.assertIn(tipo, enum, f'{tipo} ausente em TipoAcao')
            self.assertIn(tipo, self.armazenamento, f'{tipo} não é validado em ArmazenamentoFluxos')
            self.assertIn(tipo, self.leitor, f'{tipo} não é lido em LeitorFluxos')
            self.assertIn(tipo, self.html, f'{tipo} ausente no editor')

    def test_tarefa_apagar_e_lida_sem_quebrar(self):
        # O editor grava {mensagem: ''} ou o identificador digitado.
        self.assertIn("if(tipo==='APAGAR'){tarefa.conteudo='EVENTO';tarefa.tarefaTexto={mensagem:''}}", self.html)
        # O aplicativo não pode exigir chaves que o editor não grava.
        trecho = self.armazenamento[self.armazenamento.index('TipoAcao.APAGAR'):
                                         self.armazenamento.index('TipoAcao.APAGAR') + 900]
        self.assertIn('optJSONObject("tarefaTexto")', trecho)
        self.assertNotIn('getJSONObject("tarefaTexto").getString("mensagem")', trecho)
        # TarefaTexto é classe de topo em Java: Kotlin não pode qualificar como MotorFluxo.TarefaTexto.
        for arquivo in ('ArmazenamentoFluxos.kt', 'LeitorFluxos.kt'):
            texto = (TAREFAS / arquivo).read_text(encoding='utf-8')
            self.assertNotIn('MotorFluxo.TarefaTexto', texto, f'{arquivo} usa TarefaTexto qualificado')


    def test_marcar_como_lida_vai_completa_para_o_android(self):
        """O rascunho de "marcar como lida" precisa ter tudo o que o Android exige.

        O relato de 07/12/2026 (prints 15:32) mostrou "Campo inválido: conteudo"
        ao salvar o perfil. O Android exigia a chave `conteudo` em TODA tarefa, mas
        no editor ela é opcional em "marcar como lida" (vazio = mensagem recebida).
        """
        # 1) a tarefa nasce com as chaves que o Android lê
        self.assertIn("const tarefa={tipo:TIPOS_DE_TAREFA.includes(tipo)?tipo:'TEXTO',conteudo:'',alvos:[],opcoes:[]", self.html)
        # 6) o motor também precisa de um ramo próprio (senão cai em "Conteúdo vazio")
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        trecho_motor = motor[motor.index('tipo == TipoAcao.MARCAR_LIDA'):]
        self.assertIn('if (conteudo.length() > 200) throw new IllegalArgumentException("Identificador da mensagem muito longo")', trecho_motor)
        self.assertIn('if (alvos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo")', trecho_motor)
        # 2) o painel garante o tipo texto mesmo em rascunho antigo
        self.assertIn("if(typeof a.conteudo!=='string')a.conteudo=String(a.conteudo||'');", self.html)
        # 3) a validação da tela nunca quebra com campo ausente
        self.assertIn("if(!String(a.conteudo||'').trim()", self.html)
        self.assertNotIn("if(!a.conteudo.trim()", self.html)
        # 4) o Android aceita a chave ausente e cada tipo decide (o texto é cobrado no ramo de texto)
        trecho = self.armazenamento[self.armazenamento.index('val tipoAcao = try'):]
        self.assertIn('texto(a, "conteudo", 5000, false)', trecho)
        self.assertIn('require(conteudo.isNotBlank()) { "Tarefa ${k + 1}: preencha a mensagem." }', self.armazenamento)
        # 5) lerTarefaTexto não pode recusar tipos que não enviam mensagem
        self.assertIn('if (a.optString("tipo") in setOf("MARCAR_LIDA","GRUPO_SAIR"', self.leitor)
        # ENCERRAR_CHAMADA entrou na lista em 10/12: sem isso o require nu de baixo
        # recusava a tarefa nova com "Failed requirement." (print 09:19).
        self.assertIn('"GRUPO_TOPICO","LOCALIZACAO","CHAMADA","ENCERRAR_CHAMADA")) return null', self.leitor)

    def test_marcar_como_lida_sem_mensagem_de_origem_exige_id(self):
        """Perfil por horário/faixa não tem mensagem recebida para marcar como lida."""
        self.assertIn("const semMensagem=window.abaAvulsa||f.tipoGatilho==='HORARIO'||f.horarioAtivo||ivFaixaOk(f.intervaloFaixaMin);", self.html)
        self.assertIn("if(semMensagem&&!String(a.conteudo||'').trim())erroCampo('Informe o identificador da mensagem.'", self.html)

    def test_localizacao_do_editor_casa_com_a_validacao(self):
        # Campos gravados pelo painel de localização.
        self.assertIn("localizacao={atual:true,latitude:'',longitude:''}", self.html)
        self.assertIn("l.atual=modo==='atual'", self.html)
        # Mesmos campos exigidos pelo Android.
        self.assertIn('require(a.opt("localizacao") is JSONObject)', self.armazenamento)
        self.assertIn('require(l.opt("atual") is Boolean)', self.armazenamento)
        self.assertIn('texto(l, "latitude", 20)', self.armazenamento)
        self.assertIn('texto(l, "longitude", 20)', self.armazenamento)
        # O despachante só aceita número e usa a rota certa.
        self.assertIn('"/send/location"', self.despachante)
        self.assertIn('"latitude"', self.despachante)
        self.assertIn('"longitude"', self.despachante)

    def test_apagar_usa_a_rota_de_revogacao(self):
        self.assertIn('/revoke', self.despachante)
        self.assertIn('URLEncoder', self.despachante)

    def test_gatilhos_novos_estao_no_catalogo_e_na_leitura(self):
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        for nome in ('LOCALIZACAO', 'APAGADA', 'RESPONDIDA_ENQUETE'):
            self.assertIn(nome, self.html, f'{nome} ausente no editor')
            # A validação Kotlin delega ao MotorFluxo.Gatilho; o nome precisa existir no enum Java.
            self.assertIn(nome, motor, f'{nome} ausente no MotorFluxo')
            self.assertIn(nome, self.leitor, f'{nome} ausente na leitura')
        # O catálogo do editor só pode oferecer gatilhos que o enum Java conhece.
        catalogo = re.search(r"const base=\[([^\]]*)\]", self.html).group(1)
        oferecidos = re.findall(r"'([A-Z_]+)'", catalogo)
        self.assertTrue(oferecidos)
        for tipo in oferecidos:
            # FAIXA (janela com Inicio/Fim) e HORARIO (um horario so') nao sao
            # gatilhos de mensagem: HORARIO e' o agendamento que ja' existe no enum.
            if tipo in ('FAIXA', 'HORARIO'):
                continue
            self.assertIn(tipo, motor, f'{tipo} oferecido pelo editor mas ausente no MotorFluxo')
        # O nome antigo não pode voltar em lugar nenhum.
        for arquivo in (EDITOR, TAREFAS / 'ArmazenamentoFluxos.kt', TAREFAS / 'LeitorFluxos.kt',
                        TAREFAS / 'GerenciadorFluxos.kt', TAREFAS / 'MotorFluxo.java'):
            self.assertNotIn('RESPOSTA_ENQUETE', pathlib.Path(arquivo).read_text(encoding='utf-8'),
                             f'{arquivo} ainda usa RESPOSTA_ENQUETE')

    def test_ponte_de_localizacao_existe_na_tela_e_na_atividade(self):
        tela = (TAREFAS / 'TelaTarefas.kt').read_text(encoding='utf-8')
        atividade = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        for trecho in ('permissaoLocalizacao', 'localizacaoLigada', 'pedirPermissaoLocalizacao',
                       'abrirConfiguracaoLocalizacao'):
            self.assertIn(trecho, tela, f'{trecho} ausente na ponte')
            self.assertIn(trecho, self.html, f'{trecho} ausente no editor')
        self.assertIn('tratarLocalizacao', atividade)
        self.assertIn('ACTION_LOCATION_SOURCE_SETTINGS', atividade)
        # Toda instanciação da tela precisa repassar a ponte, senão o botão não responde.
        self.assertEqual(atividade.count('TelaTarefas('), 2)  # lista de perfis + editor
        # 1.1.38: a fileira de abas ficou com duas abas; TelaTarefas entra em 2
        # pontos (lista + editor) e TelaEnvioAvulso em 1.
        self.assertEqual(atividade.count('localizacao={'), 3)


if __name__ == '__main__':
    unittest.main()
