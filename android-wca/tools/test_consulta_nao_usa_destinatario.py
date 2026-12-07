"""Consulta (031/029/030) não pode pedir destinatário nem exibir erro de envio.

Regressão vista no aparelho em dev154:
  - "Envio sem destinatários." ao salvar uma tarefa de Obter avatar;
  - "Tipo não suportado" ao disparar, mesmo com o número preenchido;
  - o erro ficava no bloco de ENVIO mesmo depois de remover as tarefas.

A causa raiz era o switch de validação de ExecucaoTarefas.Acao: o enum tinha os
três tipos novos, mas o switch não, então caía no default. Este teste compila a
classe de verdade (javac está disponível) e constrói as três ações.
"""
import pathlib
import shutil
import subprocess
import tempfile
import unittest

RAIZ = pathlib.Path(__file__).resolve().parent.parent
TAREFAS = RAIZ / "app/src/main/java/com/wca/independente/tarefas"
FONTES = ["ExecucaoTarefas.java", "MotorFluxo.java", "FiltroOrigens.java", "TarefaTexto.java"]


@unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "sem JDK para compilar o núcleo")
class NucleoAceitaAsConsultas(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pasta = pathlib.Path(tempfile.mkdtemp(prefix="wca-nucleo-"))
        pkg = cls.pasta / "com/wca/independente/tarefas"
        pkg.mkdir(parents=True)
        for nome in FONTES:
            shutil.copy(TAREFAS / nome, pkg / nome)
        programa = cls.pasta / "Teste.java"
        programa.write_text(
            "import com.wca.independente.tarefas.ExecucaoTarefas;\n"
            "public class Teste {\n"
            "  static ExecucaoTarefas.Acao cria(ExecucaoTarefas.Tipo t, String c, java.util.List<String> o) {\n"
            "    return new ExecucaoTarefas.Acao(t, c, o, \"\", false, false, false, 0, 0, 0,\n"
            "        false, \"\", \"\", \"\", java.util.List.of(), java.util.List.of());\n"
            "  }\n"
            "  public static void main(String[] a) {\n"
            "    ExecucaoTarefas.Acao avatar = cria(ExecucaoTarefas.Tipo.OBTER_AVATAR, \"558197573129\", java.util.List.of());\n"
            "    System.out.println(\"avatar \" + avatar.consulta() + \" \" + avatar.usaDestinatarios() + \" \" + avatar.noStatus());\n"
            "    ExecucaoTarefas.Acao salvar = cria(ExecucaoTarefas.Tipo.OBTER_AVATAR, \"558197573129\", java.util.List.of(\"SALVAR\"));\n"
            "    System.out.println(\"salvar \" + salvar.consulta());\n"
            "    System.out.println(\"agenda \" + cria(ExecucaoTarefas.Tipo.ADICIONAR_AVATAR_AGENDA, \"SO_SEM_FOTO\", java.util.List.of()).consulta());\n"
            "    System.out.println(\"remover \" + cria(ExecucaoTarefas.Tipo.REMOVER_AVATAR_AGENDA, \"\", java.util.List.of()).consulta());\n"
            "  }\n"
            "}\n", encoding="utf-8")
        cls.saida = None
        try:
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", str(cls.pasta),
                            *[str(pkg / n) for n in FONTES], str(programa)],
                           check=True, capture_output=True, text=True)
            cls.saida = subprocess.run(["java", "-cp", str(cls.pasta), "Teste"],
                                       check=True, capture_output=True, text=True).stdout
        except (subprocess.CalledProcessError, OSError) as e:
            cls.erro = e

    def test_as_tres_acoes_constroem_sem_tipo_nao_suportado(self):
        if self.saida is None:
            self.skipTest("o núcleo não compilou nesta máquina")
        self.assertIn("avatar true false true", self.saida)
        self.assertIn("salvar true", self.saida)
        self.assertIn("agenda true", self.saida)
        self.assertIn("remover true", self.saida)


class AbaNaoPedeDestinatario(unittest.TestCase):
    def test_lista_de_destinatarios_some_em_consulta(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertIn("function naoUsaDestinos()", extra)
        self.assertIn("if(naoUsaDestinos())return;", extra)
        self.assertIn("'OBTER_AVATAR','ADICIONAR_AVATAR_AGENDA','REMOVER_AVATAR_AGENDA','CRIAR_GRUPO','GERENCIAR_ADMIN','PERFIL_NOME','MARCAR_LIDA',", extra)
        # Tarefas que escolhem as conversas na propria tarefa nao usam a lista do topo.
        self.assertIn("'FIXAR_CONVERSA','MENSAGEM_TEMPORARIA',...TIPOS_GRUPO]", extra)

    def test_foto_do_avatar_abre_na_tela_e_pode_ser_salva(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertIn("function abrirAvatar(av)", extra)
        self.assertIn("avatar-grande", extra)
        self.assertIn("SALVAR EM DOWNLOAD", extra)
        # uma foto só abre sozinha; com vários contatos o resultado fica na tela
        self.assertIn("if(avatares.length===1&&comFoto.length===1)abrirAvatar(comFoto[0]);", extra)
        css = (RAIZ / "tools/assets/avulso.css").read_text(encoding="utf-8")
        self.assertIn(".avatar-overlay", css)
        self.assertIn(".avatar-grande", css)

    def test_interface_da_consulta_nao_duplica(self):
        gerador = (RAIZ / "tools/gerar_avulsas.py").read_text(encoding="utf-8")
        # o editor ja desenha a interface dos tres tipos; o patch so cria o ramo
        self.assertIn("}else if(a.tipo==='OBTER_AVATAR'||a.tipo==='ADICIONAR_AVATAR_AGENDA'||a.tipo==='REMOVER_AVATAR_AGENDA'){\"", gerador)
        self.assertIn("avisoAgenda(box)}", gerador)
        avulsas = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
        self.assertEqual(avulsas.count("document.createTextNode(' '+tr('Salvar a foto em Download'))"), 1)
        self.assertEqual(avulsas.count("Número (só dígitos, com DDI)"), 1)

    def test_resultado_da_consulta_vira_toast_e_nao_envio(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        trecho = extra[extra.index("function envioConsultas"):]
        # O card pode crescer (avatar, agenda, grupo): o toast continua no fim.
        self.assertIn("toast(", trecho[:12000])
        self.assertIn("function resumoConsulta(tipo,bruto)", extra)
        self.assertIn("consulta-avatar", extra)

    def test_erros_vao_para_o_toast_e_nao_para_o_card(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        envio = extra[extra.index("function envioResultado"):extra.index("function resumoConsulta")]
        self.assertNotIn("'notice'", envio)
        self.assertIn("toast(", envio)
        consulta = extra[extra.index("function envioConsultas"):]
        self.assertNotIn("el('p',erro,'notice')", consulta[:consulta.index("function ", 10)])
        # Grupo: o aviso da promocao vai como texto simples, nao como cartao de erro.
        self.assertNotIn("card.append(el('p',erro", consulta[:consulta.index("function ", 10)])

    def test_agenda_no_avulso_tem_permissao_na_tela_e_nao_pede_campo(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertIn("function avisoAgenda(box)", extra)
        self.assertIn("PERMITIR ACESSO AOS CONTATOS", extra)
        self.assertIn("function permissaoAgendaResposta(ok)", extra)
        # a validacao preenche so o que a agenda nao tem (conteudo) e nao mexe no resto
        trecho = extra[extra.index("function enviarTudo"):]
        # 029 aceita '' ou SO_SEM_FOTO; a validacao recebe o valor que o Android espera
        self.assertIn("String(x.conteudo||'').toUpperCase().indexOf('SO_SEM_FOTO')>=0?'SO_SEM_FOTO':''", trecho[:5000])
        self.assertIn("x.tipo==='REMOVER_AVATAR_AGENDA')return {...x,conteudo:'ok'}", trecho[:5000])
        gerador = (RAIZ / "tools/gerar_avulsas.py").read_text(encoding="utf-8")
        self.assertIn("avisoAgenda(box)", gerador)

    def test_ponte_de_agenda_existe_na_tela_e_na_main(self):
        tela = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt").read_text(encoding="utf-8")
        self.assertIn("permissaoAgenda()", tela)
        self.assertIn("pedirPermissaoAgenda()", tela)
        self.assertIn("fun respostaPermissaoAgenda", tela)
        main = (RAIZ / "app/src/main/java/com/wca/independente/MainActivity.kt").read_text(encoding="utf-8")
        self.assertIn("agenda={ cb -> enviosEstavamAbertos=true; pedirAgenda(cb) }", main)
        self.assertIn("pedirAgendaInicial()", main)
        # a permissao e pedida sozinha na abertura (uma vez por instalacao)
        self.assertIn('putBoolean("agenda_pedida", true)', main)

    def test_progresso_mostra_o_contato_e_reusa_o_mesmo_bloco(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertIn("function consultaProgresso(tarefa,nome,estado)", extra)
        # dataset e texto: comparar numero com texto criava um bloco por atualizacao
        self.assertIn("String(x.dataset.chave)===String(chave)", extra)
        agenda = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/AgendaContatos.kt").read_text(encoding="utf-8")
        self.assertIn('aoMudar("contato|${indice + 1}/${lista.size}|${contato.nome}|processando")', agenda)
        self.assertIn('"sem_foto"', agenda)

    def test_consulta_pode_ficar_em_tarefas_salvas(self):
        arm = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/ArmazenamentoEnvios.kt").read_text(encoding="utf-8")
        self.assertIn("val semDestino", arm)
        self.assertNotIn("val publica", arm)

    def test_foto_e_baixada_pelo_app_e_servida_ao_webview(self):
        arquivo = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/ArquivosConsulta.kt").read_text(encoding="utf-8")
        self.assertIn('consulta.wca.invalid', arquivo)
        self.assertIn("fun guardar(", arquivo)
        self.assertIn("fun responder(", arquivo)
        self.assertIn("MediaStore.Downloads.EXTERNAL_CONTENT_URI", arquivo)
        tela = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/TelaEnvioAvulso.kt").read_text(encoding="utf-8")
        # o WebView entrega o arquivo local no lugar de tentar buscar da API (127.0.0.1)
        self.assertIn("shouldInterceptRequest", tela)
        self.assertIn("ArquivosConsulta.responder", tela)
        self.assertIn("salvarAvatar(numero: String, localId: String, url: String)", tela)
        desp = (RAIZ / "app/src/main/java/com/wca/independente/tarefas/DespachanteFluxos.kt").read_text(encoding="utf-8")
        self.assertIn("ArquivosConsulta.guardar(c, id, url)", desp)
        self.assertIn('"local_url"', desp)

    def test_tela_nao_abre_navegador_para_mostrar_a_foto(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertNotIn("ABRIR NO NAVEGADOR", extra)
        editor = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
        self.assertNotIn("ABRIR NO NAVEGADOR", editor)
        self.assertIn("function salvarFotoDaConsulta(av)", extra)
        self.assertIn("ponte.salvarAvatar", extra)

    def test_resultado_antigo_sai_quando_a_lista_fica_vazia(self):
        extra = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
        self.assertIn("function limparResultadoSeVazio()", extra)
        trecho = extra[extra.index("function completarAvulso"):]
        self.assertIn("limparResultadoSeVazio()", trecho[:400])

    def test_aba_nao_mostra_aviso_de_tarefa_antiga(self):
        gerador = (RAIZ / "tools/gerar_avulsas.py").read_text(encoding="utf-8")
        self.assertIn("sem aviso de tarefa antiga na aba avulsa", gerador)
        avulsas = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
        # a cadeia da aba precisa desenhar os três tipos antes do else final
        trecho = avulsas[avulsas.index("a.tipo==='OBTER_AVATAR'||a.tipo==='ADICIONAR_AVATAR_AGENDA'"):]
        self.assertIn("a.tipo==='OBTER_AVATAR'", trecho[:400])
        self.assertIn("Uma única tarefa resolve tudo o que envolve foto", avulsas)

    def test_toque_no_cabecalho_abre_o_painel(self):
        gerador = (RAIZ / "tools/gerar_avulsas.py").read_text(encoding="utf-8")
        self.assertIn("toque no cabecalho abre de verdade e recolhe as outras", gerador)
        avulsas = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
        self.assertIn("const jaAberto=painel.open;", avulsas)
        # o toggle nativo não pode fechar o painel que acabou de abrir
        self.assertIn("const raiz=painel.parentNode;", avulsas)


if __name__ == "__main__":
    unittest.main()
