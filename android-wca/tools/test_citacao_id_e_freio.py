"""Citação com ID informado e tempo de repetição do gatilho no atendimento.

Duas telas novas do editor, com efeito no motor:

1. A tarefa de citação escolhe a mensagem citada. "A recebida no gatilho" é o
   caminho de sempre (só vale na conversa que acionou o perfil). "Um ID de mensagem
   informado" é o que faltava para perfil de horário e para citar uma mensagem
   antiga: o ID vai direto no `reply_message_id`, e o destino volta a ser escolha.
2. Abaixo de "Repetir gatilho durante atendimento" aparece o tempo (número +
   Minutos/Horas). Ele é um freio: o reinício da resposta inicial só acontece
   depois do tempo passar desde a última movimentação do atendimento. Vazio, o
   comportamento continua o mesmo de antes.

Os testes de telas rodam o JavaScript de verdade (test_citacao_id_e_tempo_repeticao_dom.cjs)
e os parâmetros da tarefa de citação rodam compilados (TesteTarefaTexto.java). Aqui fica o
que é do motor: o ramo da citação, o cálculo do freio e a validação ao salvar.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente/tarefas'
ASSETS = ROOT / 'app/src/main/assets'


class CitacaoComIdTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tarefa = (JAVA / 'TarefaTexto.java').read_text(encoding='utf-8')
        cls.gerenciador = (JAVA / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        cls.leitor = (JAVA / 'LeitorFluxos.kt').read_text(encoding='utf-8')
        cls.editor = (ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')

    def test_tarefa_texto_guarda_o_id_da_citacao(self):
        self.assertIn('public final String idCitar;', self.tarefa)
        # sem ID a regra antiga continua; com ID o destino pode ser escolhido
        self.assertIn('if (citarMensagem && this.idCitar.isEmpty() && target != Destino.CONVERSA_DO_EVENTO)',
                      self.tarefa)
        self.assertIn('!this.idCitar.matches("[0-9A-Za-z._-]{3,200}")', self.tarefa)

    def test_motor_usa_o_id_informado_e_senao_o_do_gatilho(self):
        ramo = self.gerenciador[self.gerenciador.index('action.taskText?.citarMensagem==true ->'):]
        ramo = ramo[:ramo.index('else -> action')]
        self.assertIn('val idManual = action.taskText!!.idCitar', ramo)
        self.assertIn('val id = if (idManual.isNotBlank()) idManual else e.id', ramo)
        # a exigencia da conversa do evento so' vale para a citacao automatica
        self.assertIn('if (idManual.isBlank()) require(target.size==1', ramo)
        self.assertIn('require(id.matches(Regex("[0-9A-Za-z._-]{3,200}")))', ramo)
        self.assertIn('body.put("reply_message_id",action.respostaId)',
                      (JAVA / 'DespachanteFluxos.kt').read_text(encoding='utf-8'))

    def test_leitor_repassa_o_id_e_recusa_valor_de_outro_tipo(self):
        self.assertIn('t.optString("idMensagemCitar","")', self.leitor)
        self.assertIn('require(!t.has("idMensagemCitar") || t.opt("idMensagemCitar") is String)', self.leitor)
        # mensagem interativa continua sem citar nada
        self.assertIn('&& t.optString("idMensagemCitar","").isBlank()) { "Mensagem interativa não cita outra."',
                      self.leitor)

    def test_editor_da_citacao_tem_as_duas_fontes(self):
        self.assertIn("tr('Mensagem a citar')", self.editor)
        self.assertIn("['GATILHO',tr('A recebida no gatilho')]", self.editor)
        self.assertIn("['MANUAL',tr('Um ID de mensagem informado')]", self.editor)
        # voltar para o automatico apagou o ID na hora: nao sobra ID escondido
        self.assertIn("v=>{t.sourceCitar=v;if(v!=='MANUAL')t.idMensagemCitar=''", self.editor)
        # e ao salvar o campo nem vai para o JSON
        self.assertIn('function normalizarCitacao(f)', self.editor)
        self.assertIn('normalizarCitacao(currentFlow)', self.editor)


class FreioDeRepeticaoTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.gerenciador = (JAVA / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        cls.leitor = (JAVA / 'LeitorFluxos.kt').read_text(encoding='utf-8')
        cls.armazenamento = (JAVA / 'ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
        cls.editor = (ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')

    def test_config_le_o_tempo_em_minutos(self):
        self.assertIn('val intervaloRepeticaoMin: Int = 0', self.leitor)
        self.assertIn('f.opt("repetirGatilhoValor")', self.leitor)
        # a unidade so' muda a leitura do numero: horas viram minutos
        self.assertIn('(if(unidadeRep=="HORA") valorRep*60 else valorRep).coerceAtMost(10080)', self.leitor)
        # e o freio depende de "repetir gatilho" estar ligado
        self.assertIn('if(f.optBoolean("repetirGatilho",false)&&valorRep is Int&&valorRep>0)', self.leitor)

    def test_reinicio_espera_o_tempo_desde_a_ultima_movimentacao(self):
        trecho = self.gerenciador[self.gerenciador.index('val semFreio='):]
        trecho = trecho[:trecho.index('decisao=if')]
        self.assertIn('vigente.intervaloRepeticaoMin<=0', trecho)
        self.assertIn('now-session.atualizado>=vigente.intervaloRepeticaoMin*60_000L', trecho)
        self.assertIn('decisao=if(vigente.fluxo.repetirGatilho&&semFreio)', self.gerenciador)
        # sem tempo marcado o caminho e' exatamente o de antes
        self.assertRegex(self.gerenciador,
                         r'decisao=if\(vigente\.fluxo\.repetirGatilho&&semFreio\) MotorFluxo\.avaliar\(vigente\.fluxo,e,null,null,permiteBoas\(vigente\)\)')

    def test_salvar_valida_numero_unidade_e_dependencia(self):
        self.assertIn('require(valorRep==null || valorRep is Int && valorRep in 1..1440)', self.armazenamento)
        self.assertIn('require(unidadeRep in setOf("MIN","HORA"))', self.armazenamento)
        self.assertIn('require(!(valorRep is Int && !f.optBoolean("repetirGatilho",false)))', self.armazenamento)
        self.assertIn('require(!(unidadeRep=="HORA" && valorRep is Int && valorRep>168))', self.armazenamento)

    def test_linha_do_tempo_so_existe_com_a_caixa_marca(self):
        self.assertIn("if(f.repetirGatilho){const rowIntervalo=el('div',undefined,'repeat-end')", self.editor)
        self.assertIn("tr('Repetir o gatilho a cada')", self.editor)
        self.assertIn("[['MIN',tr('Minutos')],['HORA',tr('Horas')]]", self.editor)
        # desmarcar a caixa limpa os dois campos
        self.assertIn("if(!cr.checked){delete f.repetirGatilhoValor;delete f.repetirGatilhoUnidade}", self.editor)
        self.assertIn("if(!currentFlow.repetirGatilho||!Number.isInteger(currentFlow.repetirGatilhoValor)", self.editor)

    def test_faixa_de_valores_no_editor(self):
        bloco = self.editor[self.editor.index("if(f.repetirGatilho&&f.repetirGatilhoValor!==undefined"):]
        bloco = bloco[:bloco.index('\n')]
        self.assertIn("const lim=un==='HORA'?168:1440", bloco)
        self.assertIn("'Informe de 1 a 168 horas.'", bloco)
        self.assertIn("'Informe de 1 a 1440 minutos.'", bloco)


class CatalogosNovasFrasesTest(unittest.TestCase):
    IDIOMAS = ASSETS / 'idiomas'

    def test_frases_novas_estao_em_todos_os_idiomas(self):
        chaves = ['Mensagem a citar', 'A recebida no gatilho', 'Um ID de mensagem informado', 'Unidade',
                  'Repetir o gatilho a cada', 'Informe de 1 a 168 horas.', 'Informe de 1 a 1440 minutos.',
                  'Identificador da citação inválido.', 'O tempo de repetição só vale com o gatilho repetindo.']
        import json
        for idioma in ['pt', 'en', 'fr', 'it', 'ru']:
            catalogo = json.loads((self.IDIOMAS / (idioma + '.json')).read_text(encoding='utf-8'))
            for chave in chaves:
                self.assertIn(chave, catalogo, f'{idioma}: {chave}')
                self.assertTrue(str(catalogo[chave]).strip(), f'{idioma}: {chave} vazia')

    def test_textos_do_motor_nao_mudaram_por_acidente(self):
        # "Mensagem para citação indisponível." e' a frase que ja' aparecia no registro
        gerenciador = (JAVA / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        self.assertEqual(gerenciador.count('"Mensagem para citação indisponível."'), 2)


if __name__ == '__main__':
    unittest.main()
