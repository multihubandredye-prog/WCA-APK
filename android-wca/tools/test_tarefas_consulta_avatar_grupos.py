"""Tarefas da referencia id:3129 (`id_3129.prj-7.xml`), e nada alem delas.

031-obterAvatar devolve a foto de um numero (type=get_avatar_message);
029-adicionarAvatarAgenda copia as fotos do WhatsApp para a agenda;
030-removerAvatarAgenda apaga as fotos da agenda. A tarefa "Listar grupos"
(032) foi descartada pelo usuario: nao e necessaria.

Nenhuma das tres tem gatilho, destinatario ou envio: rodam uma vez e devolvem
JSON. O projeto nao compila neste ambiente (sem SDK), entao os testes leem o fonte.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parent.parent
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
EXECUCAO = (TAREFAS / "ExecucaoTarefas.java").read_text(encoding="utf-8")
MOTOR = (TAREFAS / "MotorFluxo.java").read_text(encoding="utf-8")
DESPACHANTE = (TAREFAS / "DespachanteFluxos.kt").read_text(encoding="utf-8")
AGENDA = (TAREFAS / "AgendaContatos.kt").read_text(encoding="utf-8")
AVULSO = (TAREFAS / "ExecutorAvulso.kt").read_text(encoding="utf-8")
TELA = (TAREFAS / "TelaEnvioAvulso.kt").read_text(encoding="utf-8")
ARMAZEM = (TAREFAS / "ArmazenamentoFluxos.kt").read_text(encoding="utf-8")
LEITOR = (TAREFAS / "LeitorFluxos.kt").read_text(encoding="utf-8")
GERENCIADOR = (TAREFAS / "GerenciadorFluxos.kt").read_text(encoding="utf-8")
PRINCIPAL = (RAIZ / "app/src/main/java/com/wca/independente/MainActivity.kt").read_text(encoding="utf-8")
MANIFEST = (RAIZ / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
EDITOR = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
AVULSAS = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")


class TiposNovos(unittest.TestCase):
    def test_tipos_existem_nos_dois_enums(self):
        for fonte in (EXECUCAO, MOTOR):
            # 029/030/031 continuam; 042/043 (grupos) entraram na mesma lista.
            self.assertIn("OBTER_AVATAR, ADICIONAR_AVATAR_AGENDA, REMOVER_AVATAR_AGENDA", fonte)
            self.assertIn("CRIAR_GRUPO, GERENCIAR_ADMIN", fonte)
            self.assertIn("GRUPO_IMAGEM, GRUPO_NOME, GRUPO_ANUNCIO, GRUPO_SAIR", fonte)

    def test_listar_grupos_nao_existe_mais(self):
        for fonte in (EXECUCAO, MOTOR, DESPACHANTE, AGENDA, AVULSO, TELA, ARMAZEM,
                      LEITOR, GERENCIADOR, PRINCIPAL, MANIFEST, EDITOR, EXTRA):
            self.assertNotIn("LISTAR_GRUPOS", fonte)

    def test_consulta_nao_usa_destinatario_nem_status(self):
        trecho = EXECUCAO[EXECUCAO.index("public boolean consulta()"):]
        trecho = trecho[:600]
        self.assertIn("Tipo.OBTER_AVATAR", trecho)
        self.assertIn("Tipo.ADICIONAR_AVATAR_AGENDA", trecho)
        self.assertIn("Tipo.REMOVER_AVATAR_AGENDA", trecho)
        destinatarios = EXECUCAO[EXECUCAO.index("public boolean usaDestinatarios()"):]
        self.assertIn("!consulta()", destinatarios[:300])
        status = EXECUCAO[EXECUCAO.index("public boolean noStatus()"):]
        self.assertIn("consulta()", status[:300])


class ChamadasDaApi(unittest.TestCase):
    """031 na referencia: type=get_avatar_message; a agenda e local (ContactsContract)."""

    def test_avatar_usa_o_endpoint_da_referencia(self):
        trecho = DESPACHANTE[DESPACHANTE.index("internal fun consultar"):]
        trecho = trecho[:2600]
        self.assertIn('"/user/avatar?phone=$alvo&is_preview=false&is_community=false"', trecho)
        self.assertIn("dispositivo", trecho)

    def test_lid_escolhe_o_formato_do_numero(self):
        # 031: %lid true -> @lid; false -> @s.whatsapp.net (aqui o numero sem sufixo)
        trecho = DESPACHANTE[DESPACHANTE.index("internal fun consultar"):]
        trecho = trecho[:2600]
        self.assertIn('if(acao.opcoes.contains("LID")) "$numero@lid" else numero', trecho)

    def test_avatar_salva_em_download_quando_pedido(self):
        # 031: save_to_download=true -> Download/avatar-<numero>.jpg
        self.assertIn("SALVAR", DESPACHANTE)
        self.assertIn('"avatar-"', AGENDA)
        self.assertIn("DIRECTORY_DOWNLOADS", AGENDA)

    def test_agenda_le_e_grava_a_foto_do_contato(self):
        self.assertIn("ContactsContract", AGENDA)
        self.assertIn("CommonDataKinds.Photo.PHOTO", AGENDA)
        self.assertIn("Manifest.permission.WRITE_CONTACTS", AGENDA)
        self.assertIn("Manifest.permission.READ_CONTACTS", AGENDA)

    def test_adicionar_respeita_o_update_mode(self):
        # 029: update_mode=true -> so os contatos sem foto; false -> todos.
        self.assertIn("somenteSemFoto", AGENDA)
        self.assertIn("jaTemFoto(resolver, contato.id)", AGENDA)
        trecho = DESPACHANTE[DESPACHANTE.index("internal fun consultar"):]
        self.assertIn('AgendaContatos.atualizar(c, dispositivo, acao.conteudo == "SO_SEM_FOTO"', trecho)

    def test_remover_apaga_as_fotos_da_agenda(self):
        trecho = DESPACHANTE[DESPACHANTE.index("internal fun consultar"):]
        self.assertIn("AgendaContatos.remover(c", trecho)
        self.assertIn("resolver.delete(", AGENDA)

    def test_numero_gera_as_variacoes_com_e_sem_o_nono_digito(self):
        # o script de referencia tenta as duas formas antes de desistir
        self.assertIn("variacoesNumero", AGENDA)
        self.assertIn('saida.add("55" + ddd + numero)', AGENDA)
        self.assertIn('saida.add("55" + ddd + "9" + numero)', AGENDA)

    def test_consulta_nao_passa_pelo_envio(self):
        trecho = DESPACHANTE[DESPACHANTE.index("internal fun consultar"):]
        antes = DESPACHANTE[:DESPACHANTE.index("internal fun consultar")]
        self.assertNotIn("ADICIONAR_AVATAR_AGENDA", antes.split("fun montar")[0])
        self.assertIn('else -> error("Esta tarefa não é uma consulta.")', trecho)


class MotorEArmazenamento(unittest.TestCase):
    def test_acao_valida_numero_e_modo_da_agenda(self):
        self.assertIn('conteudo.matches("[0-9]{5,20}")', MOTOR)
        trecho = MOTOR[MOTOR.index("// 029: conteudo vazio"):]
        self.assertIn('conteudo.equals("SO_SEM_FOTO")', trecho[:400])

    def test_armazenamento_aceita_as_acoes_sem_texto_de_envio(self):
        trecho = ARMAZEM[ARMAZEM.index("tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR"):]
        trecho = trecho[:1600]
        self.assertIn("Consulta não usa tarefa de envio", trecho)
        self.assertIn("Informe o número ou escolha contatos e grupos do avatar.", trecho)
        self.assertIn("Modo da agenda inválido", trecho)

    def test_leitor_nao_exige_tarefa_texto(self):
        trecho = LEITOR[LEITOR.index("fun lerTarefaTexto"):]
        self.assertIn('"OBTER_AVATAR","ADICIONAR_AVATAR_AGENDA","REMOVER_AVATAR_AGENDA"', trecho[:500])

    def test_perfil_aceita_perfil_so_de_consulta(self):
        self.assertIn("it.tipo==MotorFluxo.TipoAcao.OBTER_AVATAR", LEITOR)
        self.assertIn("it.tipo==MotorFluxo.TipoAcao.ADICIONAR_AVATAR_AGENDA", LEITOR)
        self.assertIn("it.tipo==MotorFluxo.TipoAcao.REMOVER_AVATAR_AGENDA", LEITOR)


class Execucao(unittest.TestCase):
    def test_gerenciador_chama_a_consulta_uma_vez_sem_destino(self):
        self.assertIn('if(consulta) listOf("")', GERENCIADOR)
        self.assertIn("transporte.consultar(c,config.dispositivo,enviada)", GERENCIADOR)
        trecho = GERENCIADOR[GERENCIADOR.index("internal interface Transporte"):]
        self.assertIn("fun consultar(c: Context, dispositivo: String, acao: MotorFluxo.Acao, aoMudar: (String) -> Unit = {}): String", trecho)

    def test_transporte_de_teste_nao_quebra(self):
        trecho = GERENCIADOR[GERENCIADOR.index("internal interface Transporte"):]
        self.assertIn('error("Consulta não suportada por este transporte.")', trecho[:700])

    def test_aba_avulsa_consulta_sem_chat(self):
        trecho = AVULSO[AVULSO.index("fun consultar"):]
        self.assertIn("DespachanteFluxos.consultar", trecho[:2600])

    def test_painel_desvia_antes_de_pedir_destinatario(self):
        trecho = TELA[TELA.index("val soConsulta"):]
        trecho = trecho[:2200]
        self.assertIn("ExecutorAvulso.consultar", trecho)
        self.assertIn("Consulta não se mistura com tarefas de envio", trecho)


class Interface(unittest.TestCase):
    def test_uma_unica_entrada_para_avatares(self):
        # O usuario pediu uma tarefa so: contatos e grupos na MESMA lista.
        self.assertIn("opcao('Obter avatares','avatar','OBTER_AVATAR'", EDITOR)
        self.assertNotIn("opcao('Atualizar fotos da agenda'", EDITOR)
        self.assertNotIn("opcao('Remover fotos da agenda'", EDITOR)

    def test_rotulo_da_tarefa(self):
        self.assertIn("a.tipo==='OBTER_AVATAR'?tr('Obter avatar')", EDITOR)
        # as tarefas antigas continuam abrindo (perfis ja salvos)
        self.assertIn("ADICIONAR_AVATAR_AGENDA", EDITOR)
        self.assertIn("REMOVER_AVATAR_AGENDA", EDITOR)

    def test_campo_do_numero_e_validacao(self):
        self.assertIn("vincular(a,'conteudo',input(box,tr('Número (só dígitos, com DDI)'", EDITOR)
        # o numero e opcional: com contatos/grupos escolhidos nao ha o que digitar
        self.assertIn("a.tipo==='OBTER_AVATAR'&&String(a.conteudo||'').trim()&&!/^[0-9]{5,20}$/", EDITOR)

    def test_escolha_do_modo_da_agenda(self):
        self.assertIn("['SO_SEM_FOTO',tr('Só os que estão sem foto')]", EDITOR)

    def test_gerador_nao_quebra_e_aba_tem_as_tres(self):
        # a aba e gerada a partir do editor: as tres opcoes precisam sobreviver ao gerador
        self.assertIn("'OBTER_AVATAR'", AVULSAS)
        self.assertIn("'ADICIONAR_AVATAR_AGENDA'", AVULSAS)
        self.assertIn("'REMOVER_AVATAR_AGENDA'", AVULSAS)

    def test_js_mostra_o_resultado_da_consulta(self):
        self.assertIn("function envioConsultas(json,falhas,tipoUnico)", EXTRA)
        # 1.0.80: o cartao passou a dizer "Resultado das tarefas" (o titulo da
        # tarefa aparece em cada bloco). O texto antigo sugeria que toda tarefa
        # era uma consulta.
        self.assertIn("Resultado das tarefas", EXTRA)
        self.assertIn("function resumoConsulta(tipo,bruto)", EXTRA)
        self.assertIn("consulta-avatar", EXTRA)
        self.assertIn("Consulta não se mistura com tarefas de envio", EXTRA)

    def test_aba_avulsa_sem_destinatario_para_consulta(self):
        self.assertIn("const consulta=TIPOS_CONSULTA", EXTRA)
        self.assertIn("const TIPOS_CONSULTA=['OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN','PERFIL_NOME','MARCAR_LIDA','FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',...TIPOS_GRUPO]", EXTRA)


class Permissoes(unittest.TestCase):
    def test_manifesto_declara_contatos(self):
        self.assertIn('android.permission.READ_CONTACTS', MANIFEST)
        self.assertIn('android.permission.WRITE_CONTACTS', MANIFEST)

    def test_pedido_so_aparece_quando_alguma_tarefa_mexe_na_agenda(self):
        self.assertIn("AgendaContatos.usadaEmAlgumPerfil(this)", PRINCIPAL)
        self.assertIn("permitida", PRINCIPAL)
        self.assertIn('"ADICIONAR_AVATAR_AGENDA"', AGENDA)
        self.assertIn('"REMOVER_AVATAR_AGENDA"', AGENDA)


class AvatarDeContatoEGrupo(unittest.TestCase):
    """031 com contatos/grupos escolhidos: numero digitado continua valendo, e a lista
    vai junto. Antes a tarefa so aceitava um numero, e o pedido do usuario era ter as
    duas formas -- sem esconder a consulta por tras da lista de destinatarios."""

    def test_acao_aceita_alvos_e_numero_opcional(self):
        self.assertIn("public final List<String> alvos;", EXECUCAO)
        trecho = EXECUCAO[EXECUCAO.index("case OBTER_AVATAR:"):]
        trecho = trecho[:900]
        self.assertIn("this.conteudo.isEmpty() && this.alvos.isEmpty()", trecho)
        self.assertIn("requireJid(alvo)", trecho)
        self.assertIn("MAX_ALVOS_AVATAR", trecho)

    def test_motor_tambem_aceita_alvos(self):
        self.assertIn("public final List<String> alvos;", MOTOR)
        trecho = MOTOR[MOTOR.index("} else if (tipo == TipoAcao.OBTER_AVATAR) {"):]
        self.assertIn("this.alvos.isEmpty()", trecho[:500])

    def test_consulta_por_lista_usa_o_mesmo_endpoint(self):
        trecho = DESPACHANTE[DESPACHANTE.index("MotorFluxo.TipoAcao.OBTER_AVATAR -> {"):]
        trecho = trecho[:4000]
        self.assertIn("acao.alvos.forEach", trecho)
        self.assertIn('jid.endsWith("@g.us")', trecho)     # grupo vai inteiro
        self.assertIn('"/user/avatar?phone=$alvo&is_preview=false&is_community=false"', trecho)
        self.assertIn('put("avatares", saidas)', trecho)   # varios alvos viram lista

    def test_executor_le_alvos_e_fecha_o_progresso(self):
        self.assertIn('optJSONArray("alvos")', AVULSO)
        trecho = AVULSO[AVULSO.index("fun consultar"):]
        # Grupo existente roda uma vez por tarefa (a lista de grupos vai em alvos).
        self.assertIn("acao.mexeEmGrupo()", trecho[:1800])
        self.assertIn('"contato|${posicao + 1}/${alvos.size}|$jid|ok"', trecho[:6000])

    def test_armazenamento_valida_a_lista_do_avatar(self):
        trecho = ARMAZEM[ARMAZEM.index("tipoAcao == MotorFluxo.TipoAcao.OBTER_AVATAR"):]
        self.assertIn("alvosDoAvatar(paraValidar)", trecho[:1200])
        self.assertIn("Contato do avatar inválido", trecho[:1200])

    def test_editor_tem_o_seletor_de_contatos_e_grupos(self):
        self.assertIn("function ajudaAvatarSelecao(box,a)", EDITOR)
        self.assertIn("abrirSeletor(a.avatarSelecionados||[],['contatos','grupos'],100", EDITOR)
        self.assertIn("a.avatarSelecionados=v;a.alvos=v.slice();", EDITOR)
        # validacao: o numero so e obrigatorio quando a lista esta vazia
        self.assertIn("if(a.tipo==='OBTER_AVATAR'&&String(a.conteudo||'').trim()&&!/^[0-9]{5,20}$/", EDITOR)

    def test_aba_envia_a_lista_sem_exigir_destinatario(self):
        self.assertIn("avatarSelecionados||a.alvos||[]", EXTRA)
        self.assertIn("Obter avatar: digite o número ou escolha contatos e grupos.", EXTRA)
        self.assertIn("alvos:alvos", EXTRA)

    def test_resultado_mostra_uma_foto_por_alvo(self):
        self.assertIn("Array.isArray(dados.avatares)", EXTRA)
        self.assertIn("Array.isArray(r.extra)?r.extra:[r]", EXTRA)
        self.assertIn("if(avatares.length===1&&comFoto.length===1)abrirAvatar(comFoto[0])", EXTRA)


if __name__ == "__main__":
    unittest.main()
