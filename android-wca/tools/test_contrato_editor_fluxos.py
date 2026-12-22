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
        tipos_editor = {'ENQUETE', 'LINK', 'LOCATION', 'DELETE'}
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        enum = re.search(r'enum TipoAcao \{([^}]*)\}', motor).group(1)
        for tipo in tipos_editor:
            self.assertIn(tipo, enum, f'{tipo} ausente em TipoAcao')
            self.assertIn(tipo, self.armazenamento, f'{tipo} não é validado em ArmazenamentoFluxos')
            self.assertIn(tipo, self.leitor, f'{tipo} não é lido em LeitorFluxos')
            self.assertIn(tipo, self.html, f'{tipo} ausente no editor')

    def test_tarefa_apagar_e_lida_sem_quebrar(self):
        # O editor grava {mensagem: ''} ou o identificador digitado.
        self.assertIn("if(type==='DELETE'){task.content='EVENTO';task.taskText={mensagem:''}}", self.html)
        # O aplicativo não pode exigir chaves que o editor não grava.
        trecho = self.armazenamento[self.armazenamento.index('TipoAcao.DELETE'):
                                         self.armazenamento.index('TipoAcao.DELETE') + 900]
        self.assertIn('optJSONObject("taskText")', trecho)
        self.assertNotIn('getJSONObject("taskText").getString("mensagem")', trecho)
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
        self.assertIn("const task={type:TASK_TYPES.includes(type)?type:'TEXTO',content:'',target:[],options:[]", self.html)
        # 6) o motor também precisa de um ramo próprio (senão cai em "Conteúdo vazio")
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        trecho_motor = motor[motor.index('type == TipoAcao.MARCAR_LIDA'):]
        self.assertIn('if (content.length() > 200) throw new IllegalArgumentException("Identificador da mensagem muito longo")', trecho_motor)
        self.assertIn('if (target.isEmpty()) throw new IllegalArgumentException("Escolha ao menos um contato ou grupo")', trecho_motor)
        # 2) o painel garante o tipo texto mesmo em rascunho antigo
        self.assertIn("if(typeof a.content!=='string')a.content=String(a.content||'');", self.html)
        # 3) a validação da tela nunca quebra com campo ausente
        self.assertIn("if(!String(a.content||'').trim()", self.html)
        self.assertNotIn("if(!a.conteudo.trim()", self.html)
        # 4) o Android aceita a chave ausente e cada tipo decide (o texto é cobrado no ramo de texto)
        trecho = self.armazenamento[self.armazenamento.index('val tipoAcao = try'):]
        self.assertIn('text(a, "content", 5000, false)', trecho)
        self.assertIn('require(content.isNotBlank()) { "Tarefa ${k + 1}: preencha a mensagem." }', self.armazenamento)
        # 5) lerTarefaTexto não pode recusar tipos que não enviam mensagem
        self.assertIn('if (a.optString("type") in setOf("MARCAR_LIDA","GRUPO_SAIR"', self.leitor)
        # ENCERRAR_CHAMADA entrou na lista em 10/12: sem isso o require nu de baixo
        # recusava a tarefa nova com "Failed requirement." (print 09:19).
        # 14/12: GERENCIAR_PERFIL entrou na mesma lista (a tarefa nao tem mensagem).
        self.assertIn('"GRUPO_TOPICO","LOCATION","CHAMADA","ENCERRAR_CHAMADA","GERENCIAR_PERFIL")) return null', self.leitor)

    def test_marcar_como_lida_sem_mensagem_de_origem_exige_id(self):
        """Perfil por horário/faixa não tem mensagem recebida para marcar como lida."""
        self.assertIn("const noMessage=window.standaloneTab||f.tipoGatilho==='HORARIO'||f.horarioAtivo||rangeIntervalOk(f.rangeIntervalMin);", self.html)
        self.assertIn("if(noMessage&&!String(a.content||'').trim())errorField('Informe o identificador da mensagem.'", self.html)

    def test_localizacao_do_editor_casa_com_a_validacao(self):
        # Campos gravados pelo painel de localização.
        self.assertIn("localizacao={current:true,latitude:'',longitude:''}", self.html)
        self.assertIn("l.current=mode==='current'", self.html)
        # Mesmos campos exigidos pelo Android.
        self.assertIn('require(a.opt("localizacao") is JSONObject)', self.armazenamento)
        self.assertIn('require(l.opt("current") is Boolean)', self.armazenamento)
        self.assertIn('text(l, "latitude", 20)', self.armazenamento)
        self.assertIn('text(l, "longitude", 20)', self.armazenamento)
        # O despachante só aceita número e usa a rota certa.
        self.assertIn('"/send/location"', self.despachante)
        self.assertIn('"latitude"', self.despachante)
        self.assertIn('"longitude"', self.despachante)

    def test_apagar_usa_a_rota_de_revogacao(self):
        self.assertIn('/revoke', self.despachante)
        self.assertIn('URLEncoder', self.despachante)

    def test_gatilhos_novos_estao_no_catalogo_e_na_leitura(self):
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        for nome in ('LOCATION', 'APAGADA', 'RESPONDIDA_ENQUETE'):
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

    def test_tarefa_gerenciar_perfil_em_todos_os_pontos(self):
        """GERENCIAR_PERFIL precisa existir nos 6 pontos do caminho (14/12).

        Faltar um deles quebra do jeito mais caro: fora da lista de `textoSomente()`
        o perfil inteiro e ignorado sem aviso nenhum; fora da lista de tipos sem
        mensagem do `lerTarefaTexto` o salvamento recusava o perfil com
        "Failed requirement." (10/12, print 09:19); e caindo no ramo de mensagem,
        `reservarEnvio` trava o numero em "Envio anterior neste destino sem
        confirmacao." (10/12, 10:16 -- a chamada que so funcionava uma vez).
        """
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        gerente = (TAREFAS / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        # 1) enum Java e o predicado que o resto do caminho usa
        self.assertIn('GERENCIAR_PERFIL', re.search(r'enum TipoAcao \{([^}]*)\}', motor).group(1),
                      'GERENCIAR_PERFIL ausente do enum TipoAcao')
        self.assertIn('public boolean gerenciaPerfil() { return type==TipoAcao.GERENCIAR_PERFIL; }', motor)
        # 2) as regras do motor: um item por perfil em `opcoes` com o modo na frente
        # ("DESATIVAR:vip"), `conteudo` so' o padrao do rascunho antigo, teto igual ao arquivo.
        self.assertIn('if (!ehModoPerfil(this.content))', motor)
        self.assertIn('if (sep >= 0 && !ehModoPerfil(entry.substring(0, sep)))', motor,
                      'o modo por perfil precisa ser conferido item a item')
        self.assertIn('public String perfilDoAlvo(String target)', motor)
        self.assertIn('public String modoDoAlvo(String target)', motor)
        self.assertIn('this.options.size() > MAX_PERFIS', motor)
        self.assertIn('require(list.map { it.substring(it.indexOf(\':\') + 1) }.distinct().size == list.size)',
                      self.armazenamento, 'o arquivo precisa recusar o perfil repetido')
        self.assertIn('require(escolhas.length() in 1..20)', self.armazenamento,
                      'o teto do editor e do arquivo precisam ser o mesmo')
        # 3) a whitelist que governa se o perfil executa
        texto = self.leitor[self.leitor.index('fun textoSomente()'):self.leitor.index('fun origemPermite')]
        self.assertIn('TipoAcao.GERENCIAR_PERFIL', texto,
                      'GERENCIAR_PERFIL fora da whitelist: o perfil e ignorado em silencio')
        # 4) tipo sem mensagem: o require do taskText nao pode cobrala aqui
        sem = self.leitor[self.leitor.index('if (a.optString("type") in setOf("MARCAR_LIDA"'):]
        self.assertIn('"GERENCIAR_PERFIL"', sem[:800],
                      'sem esta marca o salvamento recusa o perfil com "Failed requirement."')
        # 5) o ramo de execucao vem antes de qualquer reserva de envio
        self.assertIn('val gerencia=action.gerenciaPerfil()', gerente)
        self.assertIn('if(flash || gerencia) listOf("")', gerente, 'a tarefa de perfil precisa de destino vazio')
        self.assertLess(gerente.index('if (gerencia) {'), gerente.index('dbh.reservarEnvio(db,e.account,target)'),
                        'o ramo de perfil precisa executar antes da reserva de envio')
        # o modo viaja com cada alvo, nao mais um modo unico para a lista inteira
        self.assertIn('ArmazenamentoFluxos.trocarAtivos(c, target.map { Pair(it, mode[it] ?: action.content) })', gerente)
        self.assertIn('target.indexOf(\':\')', motor)
        # 5b) depois de mudar o estado, o que pode falhar passa a ser o envio das outras
        # tarefas -- nao esta mudanca. Sem isso, um perfil que se desligou e falhou na
        # tarefa seguinte seria anunciado como "perfis nao alterados".
        ramo = gerente[gerente.index('if (gerencia) {'):gerente.index('} else if (flash) {')]
        self.assertLess(ramo.index('houvePerfil = true'), ramo.index('fase="ENVIO"'),
                        'a fase precisa voltar ao caminho de envio depois da mudanca')
        self.assertIn('"PERFIS_JA_IGUAIS"', gerente, 'mudanca nenhuma nao pode virar "alterado"')
        # 6) sucesso so e anunciado depois da relida, e nao como "envio confirmado"
        self.assertIn('require(trocados.confirmados.size == target.size)', gerente)
        self.assertIn('"PERFIS_ALTERADOS"', gerente)
        self.assertNotIn('else if(soFlash) "FLASH_EXIBIDO" else "ENVIO_CONFIRMADO")', gerente,
                        'uma tarefa de perfil nao pode terminar como ENVIO_CONFIRMADO')
        # 7) confirmacao pelo arquivo: escrever sem reler nao e prova
        self.assertIn('val conferido = migrarSchema(JSONObject(listar(c)))', self.armazenamento)
        # 8) o cartao so existe na lista de perfis: as tarefas avulsas falam o contrato da API
        self.assertIn("if(!window.standaloneTab)option('Ativar ou desligar perfis'", self.html)
        for arquivo in ('app/src/main/assets/tarefas-avulsas.html',):
            avulso = (ROOT / arquivo).read_text(encoding='utf-8')
            self.assertIn("if(!window.standaloneTab)option('Ativar ou desligar perfis'", avulso,
                          '%s perdeu a trava da aba ENVIOS' % arquivo)

    def test_ponte_de_localizacao_existe_na_tela_e_na_atividade(self):
        tela = (TAREFAS / 'TelaTarefas.kt').read_text(encoding='utf-8')
        atividade = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
        for trecho in ('permissaoLocalizacao', 'localizacaoLigada', 'pedirPermissaoLocalizacao',
                       'openLocationSettings'):
            self.assertIn(trecho, tela, f'{trecho} ausente na bridge')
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
