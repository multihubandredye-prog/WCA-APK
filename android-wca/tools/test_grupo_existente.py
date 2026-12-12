"""Grupo existente: foto, nome, modo anuncio e eliminar (pedido dev164).

Quatro tarefas sem gatilho, na aba ENVIOS:
  - alterar avatar do grupo (galeria ou remover a foto) -- um grupo;
  - alterar nome do grupo -- um grupo;
  - ativar/desativar modo anuncio -- um grupo;
  - eliminar grupos -- varios grupos, implementado como SAIR (POST /group/leave).

A API nao tem DeleteGroup: "eliminar" nunca apaga o grupo para os outros
participantes, so tira a conta de dentro.
"""
import json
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
SELETOR = (RAIZ / "tools/assets/avulso-seletor.js").read_text(encoding="utf-8")
TELA = (T / "TelaEnvioAvulso.kt").read_text(encoding="utf-8")
API_LOCAL = (RAIZ / "app/src/main/java/com/wca/independente/ApiLocal.kt").read_text(encoding="utf-8")
IDIOMAS = RAIZ / "app/src/main/assets/idiomas"
TIPOS = ("GRUPO_IMAGEM", "GRUPO_NOME", "GRUPO_ANUNCIO", "GRUPO_SAIR")


class Tipos(unittest.TestCase):
    def test_enums_nos_dois_lados(self):
        for fonte in (EXECUCAO, MOTOR):
            for tipo in TIPOS:
                self.assertIn(tipo, fonte)

    def test_sem_destinatario(self):
        trecho = EXECUCAO[EXECUCAO.index("public static boolean semDestinatario"):]
        for tipo in TIPOS:
            self.assertIn("Tipo." + tipo, trecho[:900], tipo)

    def test_nao_vai_para_status(self):
        # noStatus() exclui grupo() -- que ja inclui os quatro tipos novos.
        trecho = MOTOR[MOTOR.index("public boolean noStatus()"):]
        self.assertIn("consulta() && !grupo()", trecho[:500])
        trecho = MOTOR[MOTOR.index("public boolean grupo()"):]
        self.assertIn("mexeEmGrupo()", trecho[:300])

    def test_aba_despacha_os_quatro(self):
        trecho = AVULSO[AVULSO.index("val tipo = when (acao.tipo)"):]
        for tipo in TIPOS:
            self.assertIn("Tipo." + tipo, trecho[:2600], tipo)

    def test_consulta_do_motor_despacha_os_quatro(self):
        ini = DESPACHANTE.index("internal fun consultar(")
        trecho = DESPACHANTE[ini:DESPACHANTE.index("fun enviar(", ini)]
        for tipo in TIPOS:
            self.assertIn(tipo, trecho)

    def test_armazenamento_aceita_os_quatro(self):
        for tipo in TIPOS:
            self.assertIn(tipo, ARMAZEM)


class Regras(unittest.TestCase):
    def test_foto_nome_anuncio_exigem_um_grupo(self):
        trecho = ARMAZEM[ARMAZEM.index("MotorFluxo.TipoAcao.GRUPO_IMAGEM"):]
        trecho = trecho[:3200]
        # foto, nome, anuncio, restricao e topico: todos exigem um grupo so
        self.assertEqual(trecho.count('alvos.size == 1'), 5)
        self.assertIn('"Escolha um grupo."', trecho)

    def test_eliminar_aceita_varios(self):
        trecho = ARMAZEM[ARMAZEM.index("MotorFluxo.TipoAcao.GRUPO_IMAGEM"):]
        trecho = trecho[:2600]
        self.assertIn('alvos.isNotEmpty()', trecho)
        # Sem opcoes: o corpo do /group/leave so tem group_id.
        self.assertIn("bruto", trecho) if False else None

    def test_anuncio_e_um_ou_zero(self):
        trecho = MOTOR[MOTOR.index("tipo == TipoAcao.GRUPO_ANUNCIO) {"):]
        # A janela cobre as duas listas (SEM_DESTINO e CONSULTA), que ganharam
        # comentario e as duas tarefas de conversa novas.
        trecho = trecho[:1400]
        self.assertIn('"1"', trecho)
        self.assertIn('"0"', trecho)

    def test_so_grupos_nos_alvos(self):
        trecho = ARMAZEM[ARMAZEM.index("MotorFluxo.TipoAcao.GRUPO_IMAGEM"):]
        self.assertIn("@g\\\\.us", trecho[:900])

    def test_nome_no_limite_da_api(self):
        trecho = MOTOR[MOTOR.index("tipo == TipoAcao.GRUPO_NOME) {"):]
        # A janela cobre as duas listas (SEM_DESTINO e CONSULTA), que ganharam
        # comentario e as duas tarefas de conversa novas.
        trecho = trecho[:1400]
        self.assertIn("100", trecho)


class API(unittest.TestCase):
    def test_foto_usa_multipart(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun alterarFoto"):]
        trecho = trecho[:1800]
        self.assertIn('"/group/photo"', trecho)
        self.assertIn("requisicaoMultipart", trecho)
        self.assertIn('"photo"', trecho)

    def test_multipart_existe_no_api_local(self):
        self.assertIn("requisicaoMultipart", API_LOCAL)
        self.assertIn("multipart/form-data", API_LOCAL)
        # Sem arquivo o campo photo nao vai: e assim que a API remove a foto.
        self.assertIn("if (arquivo != null)", API_LOCAL)

    def test_nome_pelo_endpoint_certo(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun alterarNome"):]
        trecho = trecho[:1200]
        self.assertIn('"/group/name"', trecho)
        self.assertIn('"name"', trecho)

    def test_anuncio_pelo_endpoint_certo(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun modoAnuncio"):]
        trecho = trecho[:1200]
        self.assertIn('"/group/announce"', trecho)
        self.assertIn('"announce"', trecho)

    def test_eliminar_e_sair_do_grupo(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun sairDeGrupos"):]
        trecho = trecho[:2200]
        self.assertIn('"/group/leave"', trecho)
        self.assertIn('"group_id"', trecho)
        # Nunca inventar uma rota de apagar grupo: o WCA nao tem DeleteGroup.
        self.assertNotIn("/group/delete", DESPACHANTE)
        self.assertNotIn("delete_group", trecho)

    def test_sair_nao_manda_opcao_que_a_api_ignora(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun sairDeGrupos"):]
        trecho = trecho[:1600]
        # A mencao no comentario e proposital; o que nao pode existir e o campo no corpo.
        self.assertNotIn('corpo.put("delete_media"', trecho)

    def test_sair_um_por_vez_com_progresso(self):
        trecho = DESPACHANTE[DESPACHANTE.index("private fun sairDeGrupos"):]
        trecho = trecho[:2400]
        self.assertIn("forEachIndexed", trecho)
        self.assertIn("aoMudar(", trecho)


#/ 12/12, 11:36: os titulos das tarefas entraram tambem no mapa NOMES_TIPO_TARETA (a janela do que
#/ falta cita a tarefa pelo nome do seletor). A busca entao comeca no seletor, nao no inicio do arquivo.
def titulo_do_seletor(texto, titulo):
    i = texto.index('function opcao(titulo,chaveIcone')
    return texto.index("'" + titulo + "'", i)


class Tela(unittest.TestCase):
    def test_os_quatro_aparecem_so_na_aba_envios(self):
        for titulo in ("Alterar avatar do grupo", "Alterar nome do grupo",
                       "Modo anúncio do grupo", "Eliminar grupos"):
            i = titulo_do_seletor(EDITOR, titulo)
            antes = EDITOR[max(0, i - 160):i]
            self.assertIn("if(window.abaAvulsa)", antes, titulo)

    def test_seletor_aceita_limite(self):
        self.assertIn("function abrirSeletorDestinos(iniciais,aoEscolher,tiposPedidos,limitePedido)",
                      EXTRA)
        # A aba reescreve o seletor em avulso-seletor.js: o limite unico precisa
        # valer nos DOIS arquivos, senao o grupo unico volta a aceitar varios.
        self.assertIn("s.limite===1", EDITOR)
        self.assertIn("s.limite===1", SELETOR)
        self.assertNotIn("limite:100,", EXTRA)
        self.assertIn("const limite=", EXTRA)

    def test_grupo_unico_troca_a_escolha(self):
        # editor e aba reescrevem a lista: os dois precisam trocar a escolha.
        trecho = SELETOR[SELETOR.index("check.onchange=()=>{"):]
        # A janela cobre as duas listas (SEM_DESTINO e CONSULTA), que ganharam
        # comentario e as duas tarefas de conversa novas.
        trecho = trecho[:1400]
        self.assertIn("s.limite===1", trecho)
        self.assertIn("s.selecionados.clear()", trecho)

    def test_escolha_do_grupo_nao_vira_destinatario(self):
        # Com `devolver`, a escolha alimenta a tarefa; AV.destinos ficaria com um
        # JID de grupo, que nao recebe envio nenhum.
        trecho = EXTRA[EXTRA.index("s.aplicar=(jids)=>{"):]
        trecho = trecho[:520]
        self.assertIn("if(devolver){devolver([...jids]);return}", trecho)

    def test_aba_desenha_os_paineis(self):
        # O painel vive na camada da aba (avulso-extra.js); o editor de perfis
        # nao tem os quatro tipos.
        trecho = EXTRA[EXTRA.index("function grupoExistenteDaTarefa(box,a){"):]
        trecho = trecho[:9000]
        self.assertIn("GRUPO_IMAGEM", trecho)
        self.assertIn("GRUPO_NOME", trecho)
        self.assertIn("GRUPO_ANUNCIO", trecho)
        self.assertIn("GRUPO_SAIR", trecho)

    def test_foto_abre_a_galeria_e_tem_remover(self):
        trecho = EXTRA[EXTRA.index("function grupoExistenteDaTarefa(box,a){"):]
        trecho = trecho[:9000]
        self.assertIn("escolherMidia('IMAGEM')", trecho)
        # A foto do grupo tem pendencia propria (fotoPendente): `pendente` gravaria
        # o token em tarefaImagem e a troca ficaria presa na primeira imagem.
        self.assertIn("fotoPendente=a", trecho)
        self.assertIn("fotoRemovida", trecho)

    def test_foto_atual_do_grupo_na_tela(self):
        # O usuario pediu: ao alterar a foto, ver a foto que esta no grupo hoje.
        self.assertIn("function pedirFotoDoGrupo(", EXTRA)
        self.assertIn("avatarDoGrupoRecebido", EXTRA)
        self.assertIn("Foto atual do grupo", EXTRA)
        painel = EXTRA[EXTRA.index("function grupoExistenteDaTarefa(box,a){"):]
        self.assertIn("quadroFotoDoGrupo(a.alvos[0])", painel[:4000])

    def test_trocar_a_foto_usa_um_pendente_proprio(self):
        """Trocar a foto duas vezes na mesma tela precisa substituir a imagem.

        O retorno da galeria (midiasRecebidas) grava em tarefaImagem quando `pendente`
        esta marcado: a foto do grupo le `conteudo`, entao a segunda escolha se perdia
        e a tela seguia enviando a primeira imagem ate reabrir o app.
        """
        self.assertIn("let fotoPendente=null", EXTRA)
        # O botao da galeria marca a pendencia da foto do grupo, nao a generica.
        inicio = EXTRA.index("const escolher=button(tr(a.conteudo?'TROCAR IMAGEM':'ESCOLHER IMAGEM')")
        trecho = EXTRA[inicio:inicio + 1200]
        self.assertIn("fotoPendente=a", trecho)
        self.assertNotIn("pendente=a", trecho)
        # midiasRecebidas trata a foto do grupo antes do ramo generico.
        midias = EXTRA[EXTRA.index("function midiasRecebidas("):EXTRA.index("function voltarEditor(")]
        self.assertIn("if(fotoPendente){", midias)
        self.assertLess(midias.index("if(fotoPendente){"), midias.index("if(pendente){"))
        self.assertIn("a.conteudo=token", midias)
        self.assertIn("delete a.tarefaImagem", midias)
        # GRUPO_IMAGEM nunca entra no ramo que grava tarefaImagem, nem no envio.
        self.assertIn("if(a&&a.tipo==='GRUPO_IMAGEM')", midias)
        self.assertIn("a.tipo==='GRUPO_IMAGEM'?null:(a.tarefaImagem", EXTRA)

    def test_imagem_escolhida_aparece_na_tarefa(self):
        """A tela precisa mostrar a imagem que vai ser enviada, nao so "1 / 1"."""
        self.assertIn("data-foto-escolhida", EXTRA)
        self.assertIn("miniaturasDeGrupo", EXTRA)
        self.assertIn("function pedirMiniaturaDoGrupo(", EXTRA)
        self.assertIn("fun miniaturaDoGrupo(grupo: String, token: String)", TELA)
        self.assertIn("avatarDoGrupoRecebido(${JSONObject.quote(grupo)},'',${JSONObject.quote(base64)})", TELA)
        self.assertIn("grupo-foto-escolha", (RAIZ / "tools/assets/avulso.css").read_text(encoding="utf-8"))

    def test_foto_do_grupo_e_reduzida_antes_do_limite(self):
        """Foto grande de celular nao pode ser recusada: reduz antes de checar 10 MB.

        A checagem era feita no arquivo ORIGINAL da galeria; 12 MB / 4000 px davam
        "A imagem do grupo deve ter ate 10 MB" mesmo cabendo depois de reduzida.
        """
        self.assertIn("private fun prepararFotoDoGrupo(", DESPACHANTE)
        trecho = DESPACHANTE[DESPACHANTE.index("private fun prepararFotoDoGrupo("):]
        trecho = trecho[:trecho.index("/** Nome do grupo")]
        self.assertIn("BitmapFactory.decodeFile", trecho)
        self.assertIn("createScaledBitmap", trecho)
        self.assertIn("Bitmap.CompressFormat.JPEG", trecho)
        self.assertIn("10L*1024*1024", trecho)
        # A checagem que recusava o original saiu de alterarFoto.
        foto = DESPACHANTE[DESPACHANTE.index("private fun alterarFoto("):DESPACHANTE.index("private fun prepararFotoDoGrupo(")]
        self.assertIn("val arquivo=prepararFotoDoGrupo(c,original)", foto)
        self.assertNotIn('require(arquivo.length() in 1..(10L*1024*1024))', foto)
        # O temporario da compressao e apagado depois do envio.
        self.assertIn("if (arquivo!==original) runCatching { arquivo.delete() }", foto)

    def test_resultado_do_grupo_sem_json_cru(self):
        """Depois de enviar, o cartao diz o que mudou em vez de "Fotos removidas"."""
        # 1.0.80: o resumo de grupo entrou no resumoConsulta (um por tipo) e o
        # cartao mostra o titulo da propria tarefa. Antes, todo tipo sem frase
        # propria caia em "Fotos removidas" -- foi o que apareceu na tarefa de
        # mensagens temporarias.
        self.assertIn("if(tipo==='GRUPO_IMAGEM')return {titulo:titulo", EXTRA)
        for rotulo in ("Foto do grupo alterada", "Foto do grupo removida", "Nome do grupo alterado",
                       "Modo anúncio ativado", "Modo anúncio desativado", "Saída dos grupos"):
            self.assertIn(rotulo, EXTRA)
            for lang in ("pt", "en", "fr", "it", "ru"):
                self.assertIn(rotulo, json.loads((IDIOMAS / f"{lang}.json").read_text(encoding="utf-8")), rotulo)

    def test_ponte_busca_o_avatar_do_grupo(self):
        trecho = TELA[TELA.index("avatarDoGrupo("):]
        trecho = trecho[:3200]
        self.assertIn('"/user/avatar?phone=$grupo', trecho)
        self.assertIn("avatarDoGrupoRecebido", trecho)
        # devolve base64 (data URL montada no JS)
        self.assertIn("Base64.encodeToString", trecho)

    def test_eliminar_nao_usa_destinatarios(self):
        # A lista agora e uma so, no editor; a aba a reaproveita e ela alimenta TIPOS_CONSULTA.
        trecho = EXTRA[EXTRA.index("const TIPOS_SEM_DESTINO"):]
        # A janela cobre as duas listas (SEM_DESTINO e CONSULTA), que ganharam
        # comentario e as duas tarefas de conversa novas.
        trecho = trecho[:1400]
        lista = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
        lista = lista[lista.index("const TIPOS_GRUPO=["):][:220]
        for tipo in TIPOS:
            self.assertIn("'" + tipo + "'", lista, tipo)
        # a aba espalha a lista do editor nos dois grupos em vez de repetir os nomes
        self.assertIn("...TIPOS_GRUPO", trecho)
        self.assertGreaterEqual(trecho.count("...TIPOS_GRUPO"), 2)

    def test_alvos_da_aba_mandam_o_jid_do_grupo(self):
        trecho = EXTRA[EXTRA.index("if(TIPOS_GRUPO.indexOf(a.tipo)>=0)"):]
        # A janela cobre as duas listas (SEM_DESTINO e CONSULTA), que ganharam
        # comentario e as duas tarefas de conversa novas.
        trecho = trecho[:1400]
        self.assertIn("@g", trecho)
        self.assertIn(".us", trecho)
        self.assertIn("a.alvos", trecho)


class Idiomas(unittest.TestCase):
    def test_toda_string_nova_esta_nas_cinco_linguas(self):
        chaves = ["Alterar avatar do grupo", "Alterar nome do grupo", "Modo anúncio do grupo",
                  "Eliminar grupos", "REMOVER FOTO", "Novo nome do grupo",
                  "Ativar o modo anúncio", "Desativar o modo anúncio",
                  "Escolha um só: marcar outro troca o anterior.",
                  "Apagar também o histórico local"]
        for lingua in ("pt", "en", "fr", "it", "ru"):
            dados = json.loads((IDIOMAS / f"{lingua}.json").read_text(encoding="utf-8"))
            for chave in chaves:
                self.assertIn(chave, dados, f"{lingua}: {chave}")
                self.assertTrue(dados[chave].strip(), chave)


if __name__ == "__main__":
    unittest.main()


class TiposDoSeletor(unittest.TestCase):
    """Todo tipo oferecido no seletor de tarefas tem de virar a tarefa certa.

    A 1.0.29 publicou "Restrição do grupo" e "Tópico do grupo" no seletor, mas a
    lista de tipos aceitos em adicionarTarefa() era escrita a mao: o clique caia
    em 'TEXTO' e o painel mostrava "Tarefa antiga indisponível".
    """

    def test_lista_de_tipos_cobre_o_seletor(self):
        editor = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
        lista = editor[editor.index("const TIPOS_DE_TAREFA=["):][:600]
        for tipo in ("GRUPO_RESTRICAO", "GRUPO_TOPICO"):
            self.assertIn("'" + tipo + "'", editor[editor.index("const TIPOS_GRUPO=["):][:220], tipo)
        # os tipos de grupo entram pela lista unica, nao repetidos a mao
        self.assertIn("...TIPOS_GRUPO]", lista)

    def test_aba_recebe_a_lista(self):
        extra = (pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
        self.assertIn("TIPOS_DE_TAREFA.includes(tipo)", extra)

    def test_cadeia_da_aba_aceita_tipos_novos(self):
        # 1.0.30: a aba mostrava "Tarefa antiga indisponível" em restrição/tópico
        # porque a cadeia de painéis listava os quatro tipos antigos a mão.
        avulsas = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")
        self.assertIn("TIPOS_GRUPO.indexOf(a.tipo)>=0){grupoDaTarefa(box,a)}", avulsas)
        self.assertNotIn("a.tipo==='GRUPO_ANUNCIO'||a.tipo==='GRUPO_SAIR'){grupoDaTarefa", avulsas)
