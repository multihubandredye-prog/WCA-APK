"""Tarefa "Encerrar chamada" — a corrente inteira, da rota Go ao botão da tela.

O pedido (12/12/2026): criar um perfil que, ao receber ligação de UM número
determinado, derrube a chamada. As peças:

  1. A API expõe POST /call/reject (rota e corpo iguais aos do projeto base
     github.com/aldinokemal/go-whatsapp-web-multidevice, aceitando também
     "phone" porque é assim que este fork nomeia o destinatário).
  2. A API lembra o JID bruto da oferta: o webhook entrega o número normalizado
     (@lid vira @s.whatsapp.net), mas Recusar precisa do JID que o protocolo
     usou — é por isso que o auto-reject usa evt.CallCreator.
  3. O motor tem a ação ENCERRAR_CHAMADA, que não pede campo nenhum: o
     identificador da chamada chega no evento, pelo mesmo caminho que a ação
     APAGAR já usa (campo respostaId).
  4. A tela oferece a ação, exige o gatilho "Chamada recebida" e não a mostra na
     aba avulsa (lá nenhuma chamada está tocando).
  5. As frases existem nos cinco idiomas.

Cada travestura abaixo existe porque, sem ela, a tarefa falha em silêncio no
aparelho — por isso o teste lê o código-fonte, não um espelho dele.
"""
import json
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
API = RAIZ / 'api'
AND = pathlib.Path(__file__).resolve().parents[1]
TAREFAS = AND / 'app/src/main/java/com/wca/independente/tarefas'
ASSETS = AND / 'app/src/main/assets'
CAT = ASSETS / 'idiomas'


class ApiEncerraChamada(unittest.TestCase):
    """A rota existe, valida e é registrada no grupo por dispositivo."""

    def setUp(self):
        self.rest = (API / 'ui/rest/call.go').read_text(encoding='utf-8')
        self.use = (API / 'usecase/call.go').read_text(encoding='utf-8')
        self.dom = (API / 'domains/call/call.go').read_text(encoding='utf-8')
        self.valida = (API / 'validations/call_validation.go').read_text(encoding='utf-8')
        self.evento = (API / 'infrastructure/whatsapp/event_call.go').read_text(encoding='utf-8')
        self.memo = (API / 'infrastructure/whatsapp/pending_calls.go').read_text(encoding='utf-8')
        self.wiring = (API / 'cmd/rest.go').read_text(encoding='utf-8')
        self.root = (API / 'cmd/root.go').read_text(encoding='utf-8')

    def test_rota_registrada_no_grupo_do_dispositivo(self):
        self.assertIn('app.Post("/call/reject", rest.RejectCall)', self.rest)
        # Dentro de registerDeviceScopedRoutes: sem isso a rota não sabe de qual
        # WhatsApp do aparelho se trata e recusa a chamada do dispositivo errado.
        bloco = self.wiring[self.wiring.index('registerDeviceScopedRoutes'):]
        self.assertIn('rest.InitRestCall(r, callUsecase)', bloco[:900])
        self.assertIn('callUsecase = usecase.NewCallService()', self.root)

    def test_corpo_aceita_os_dois_nomes(self):
        # caller_jid = upstream; phone = convenção deste fork (e o que o app manda).
        self.assertIn('CallerJID string', self.dom)
        self.assertIn('Phone     string', self.dom)
        self.assertIn('func (r RejectCallRequest) JID() string', self.dom)

    def test_valida_sem_deixar_id_solto(self):
        # Sem call_id a rota derrubaria uma chamada que não é a do evento.
        self.assertIn('call_id cannot be empty', self.valida)
        self.assertIn('caller_jid cannot be empty', self.valida)

    def test_endereco_vem_da_oferta_nao_do_numero_normalizado(self):
        self.assertIn('whatsapp.CallOfferTarget(callID)', self.use)
        # fallback: sem a oferta na memória (API reiniciada) vale o informado.
        self.assertIn('utils.ParseJID(callerJID)', self.use)

    def test_oferta_e_lemborada_e_esquecida(self):
        self.assertIn('RememberCallOffer(evt.CallID, evt.CallCreator, evt.GroupJID)', self.evento)
        self.assertIn('ForgetCallOffer(evt.CallID)', self.evento)

    def test_tabela_de_ofertas_e_limitada_e_temporaria(self):
        self.assertIn('pendingCallTTL = 5 * time.Minute', self.memo)
        self.assertIn('pendingCallLimit = 128', self.memo)
        # Chamada em grupo pertence ao JID do grupo — recusar o JID pessoal não toca.
        bloco = self.memo[self.memo.index('func RememberCallOffer'):]
        self.assertIn('target = groupJID', bloco)
        # nada de mutex ausente: a tabela é lida pelo handler HTTP e escrita pelo evento.
        self.assertIn('pendingCallsMu sync.Mutex', self.memo)

    def test_nao_sanitize_phone_no_jid(self):
        # SanitizePhone acrescenta "@s.whatsapp.net" a quem não tem "@": num
        # caller_jid @lid isso trocaria o endereço da recusa.
        i = self.rest.index('func (controller *Call) RejectCall')
        self.assertNotIn('SanitizePhone(&request.CallerJID)', self.rest[i:])


class MotorEntendeAcao(unittest.TestCase):
    """ENCERRAR_CHAMADA entra no motor com o id vindo do evento."""

    def setUp(self):
        self.motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        self.ger = (TAREFAS / 'GerenciadorFluxos.kt').read_text(encoding='utf-8')
        self.desp = (TAREFAS / 'DespachanteFluxos.kt').read_text(encoding='utf-8')
        self.leitor = (TAREFAS / 'LeitorFluxos.kt').read_text(encoding='utf-8')

    def test_tipo_existe_e_valida_o_id(self):
        self.assertIn('ENCERRAR_CHAMADA }', self.motor)
        i = self.motor.index('type == TipoAcao.ENCERRAR_CHAMADA')
        bloco = self.motor[i:i + 900]
        self.assertIn('Identificador da chamada inválido', bloco)
        self.assertIn('Encerrar chamada não usa linhas', bloco)

    def test_id_vem_do_evento_no_conteudo(self):
        i = self.ger.index('TipoAcao.ENCERRAR_CHAMADA -> {')
        bloco = self.ger[i:i + 1300]
        # só faz sentido na chamada que está tocando (oferta), não no fim nem na recusa
        self.assertIn('require(e.type==MotorFluxo.TipoEvento.CHAMADA)', bloco)
        self.assertIn('require(e.id.matches(Regex("[0-9A-Za-z._-]{1,200}")))', bloco)
        # O id vai em `conteudo`, como em MARCAR_LIDA: o construtor com respostaId e'
        # reservado a citacao e recusaria a tarefa (e recusava o APAGAR, defeito 1.1.56).
        self.assertIn('MotorFluxo.Acao(action.type,e.id,action.options,action.taskText,"",', bloco)

    def test_destino_e_quem_ligou(self):
        # em chamada de grupo o chat é o @g.us; o número de quem ligou fica em
        # remetente, e é ele que a API precisa para endereçar a recusa.
        self.assertIn('action.type==MotorFluxo.TipoAcao.CHAMADA||action.type==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) callTargets',
                     self.ger)

    def test_rota_e_campos_mandados_pelo_app(self):
        i = self.desp.index('TipoAcao.ENCERRAR_CHAMADA -> {')
        bloco = self.desp[i:i + 1000]
        self.assertIn('body.put("caller_jid", chat)', bloco)
        self.assertIn('body.put("call_id", action.content)', bloco)
        self.assertIn('"/call/reject"', bloco)

    def test_sem_message_id_para_nao_gravar_vazio(self):
        # a rota devolve results: nil; o histórico não pode gravar "" como último envio
        self.assertIn('efetiva.type==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA) return ""', self.desp)

    def test_acao_pode_ser_salva_no_perfil(self):
        self.assertIn('it.type==MotorFluxo.TipoAcao.ENCERRAR_CHAMADA', self.leitor)


class TelaMostraAAcao(unittest.TestCase):
    """A ação é oferecida, validada e documentada."""

    def setUp(self):
        self.editor = (ASSETS / 'tarefas-editor.html').read_text(encoding='utf-8')
        self.avulso = (ASSETS / 'tarefas-avulsas.html').read_text(encoding='utf-8')
        self.guia = (ASSETS / 'help-wca.html').read_text(encoding='utf-8')

    def test_lista_de_tipos(self):
        for lista in ('KNOWN_TYPES', 'TASK_TYPES', 'TYPES_WITHOUT_TASK'):
            i = self.editor.index(f'const {lista}=')
            self.assertIn("'ENCERRAR_CHAMADA'", self.editor[i:i + 900], lista)

    def test_oferecida_no_editor_e_fora_da_aba_avulsa(self):
        # na aba avulsa nenhuma chamada chega: a opção não pode aparecer lá
        self.assertIn("if(!window.standaloneTab)option('Encerrar chamada','telefone','ENCERRAR_CHAMADA'", self.editor)
        self.assertIn("if(!window.standaloneTab)option('Encerrar chamada'", self.avulso)

    def test_exige_o_gatilho_de_chamada_recebida(self):
        self.assertIn("a.type==='ENCERRAR_CHAMADA'", self.editor)
        i = self.editor.index("errorField('Encerrar chamada precisa do gatilho Chamada recebida.'")
        trecho = self.editor[i - 260:i]
        self.assertIn("x.type==='CHAMADA'", trecho)

    def test_painel_nao_ped_campo(self):
        i = self.editor.index("} else if(a.type==='ENCERRAR_CHAMADA'){")
        painel = self.editor[i:i + 1200]
        self.assertIn("a.content='';a.options=[];", painel)
        self.assertIn('enquanto a chamada está tocando', painel)

    def test_documentada_no_guia(self):
        self.assertIn('<summary>Encerrar chamada<span class="tag">ENCERRAR_CHAMADA</span>', self.guia)
        self.assertIn('/call/reject', self.guia)

    def test_o_patch_do_editor_chegou_na_aba_avulsa(self):
        # o avulso é gerado; se a cadeia do editor mudou e o gerador não acompanhou,
        # a aba volta a barrar a tarefa nova com "Preencha todas as tarefas".
        self.assertIn("a.type!=='CHAMADA'&&a.type!=='ENCERRAR_CHAMADA')", self.avulso)


class ApagarVoltouAFuncionar(unittest.TestCase):
    """Defeito achado ao ligar a tarefa nova no mesmo caminho do motor.

    `GerenciadorFluxos` injeta o identificador do evento em `respostaId` na tarefa
    APAGAR, e a trava de citação do construtor recusava justamente isso: toda tarefa
    "Apagar mensagem" morria em "Citação inválida" antes de chegar à API.
    Quem garante a correcao e o teste Java, que executa o construtor de verdade
    com javac -- leitura de texto nao pegaria isso nunca.
    """

    def test_construtor_tem_a_excecao_do_apagar(self):
        motor = (TAREFAS / 'MotorFluxo.java').read_text(encoding='utf-8')
        i = motor.index('} else if (!respostaId.isEmpty() && type == TipoAcao.DELETE) {')
        bloco = motor[i:i + 900]
        self.assertIn('Identificador da mensagem inválido', bloco)
        self.assertIn('Citação inválida', bloco)   # a trava segue valendo para os demais

    def test_o_motor_e_executado_em_jvm(self):
        java = (AND / 'tools/tarefas-tests/TesteChamadaMotor.java').read_text(encoding='utf-8')
        self.assertIn('new Acao(TipoAcao.DELETE, "EVENTO", List.of(), apagar, "7ABC-9"', java)
        self.assertIn('new Acao(TipoAcao.ENCERRAR_CHAMADA, "7ABC-9", List.of())', java)
        self.assertIn('recusa(() -> new Acao(TipoAcao.TEXTO, "oi", List.of(), soTexto, "7ABC-9"', java)


class FrasesNosCincoIdiomas(unittest.TestCase):
    NOVAS = [
        'Encerrar chamada',
        'ENCERRAR_CHAMADA',
        'Encerrar a chamada que está tocando, sem você atender',
        'A chamada que acionou este perfil é encerrada antes de você atender.',
        'Só funciona enquanto a chamada está tocando: depois de atendida o WhatsApp não aceita a recusa.',
        'Encerrar chamada precisa do gatilho Chamada recebida.',
        'Encerrar chamada não usa linhas',
        'Identificador da chamada inválido',
        'Identificador da mensagem inválido',
        'Encerrar chamada só age num perfil acionado por chamada recebida.',
        'Identificador da chamada indisponível.',
        'A tarefa não pede campo nenhum: o identificador da chamada chega no evento que acionou o perfil, pelo mesmo caminho da tarefa Marcar como lida.',
        'Número de quem ligou inválido.',
    ]

    def test_existe_em_todos_os_catalogos(self):
        for idi in ('pt', 'en', 'fr', 'it', 'ru'):
            dic = json.loads((CAT / f'{idi}.json').read_text(encoding='utf-8'))
            faltando = [f for f in self.NOVAS if f not in dic]
            self.assertEqual(faltando, [], f'{idi}: {faltando}')

    def test_nenhum_valor_vazio(self):
        for idi in ('pt', 'en', 'fr', 'it', 'ru'):
            dic = json.loads((CAT / f'{idi}.json').read_text(encoding='utf-8'))
            vazias = [k for k in self.NOVAS if not str(dic.get(k, '')).strip()]
            self.assertEqual(vazias, [], f'{idi}: valores vazios {vazias}')


class ChamadaDeVideoEncerradaTest(unittest.TestCase):
    """20/12: chamada de vídeo tem de ser ENCERRADA (caixa postal ativa) e
    identificada no histórico. Antes o auto-atendimento só recusava atender
    (ErrCallUnsupported) e ela ficava chamando sem dono."""

    API = pathlib.Path(__file__).resolve().parents[2] / 'api'

    def test_o_motor_encerra_a_videochamada(self):
        s = (self.API / 'infrastructure/whatsapp/incoming_audio.go').read_text()
        self.assertIn('if e.group || e.video || e.call.IsVideo() {', s,
                      'a recusa de atender video continua (nao toca audio)')
        self.assertIn('video = e.video || (e.call != nil && e.call.IsVideo())', s,
                      'o auto-atendimento lembra que a chamada e de video')
        self.assertIn('video call %s ended by the voicemail policy', s,
                      'com a politica mandando atender, a videochamada e encerrada')
        self.assertIn('alvo.call.Hangup()', s)

    def test_o_registro_identifica_o_tipo_da_chamada(self):
        s = (self.API / 'infrastructure/chatstorage/sqlite_repository.go').read_text()
        self.assertIn('"call_type"', s, 'o meta da chamada carrega o tipo para a reconciliacao')
        self.assertIn('signaling.OfferHasVideo(evt.Data)', s)
        postal = pathlib.Path(__file__).resolve().parents[1] / 'app/src/main/java/com/wca/independente/CaixaPostal.kt'
        self.assertIn('optString("call_type"', postal.read_text())


if __name__ == '__main__':
    unittest.main()
