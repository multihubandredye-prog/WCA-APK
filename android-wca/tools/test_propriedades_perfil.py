# -*- coding: utf-8 -*-
"""Propriedades do perfil (tempo de espera) e marcacao em massa na lista.

Cobranca do aparelho (16/12, print da tela "Propriedades do Perfil" do Tasker):

  "quando apertar e segurar em cima ... eu consigo sair marcando varios perfis para
   eliminar ativar ou desativar todos de uma vez"
  "cada perfil vai ter um icone de propriedades ... para colocar um tempo parecido
   com o Tasker ... para que esse perfil seja acionado"

O que tem de ficar verdade:

  1. o atraso e' do PERFIL (campo `atrasoSegundos` no rascunho, lido com teto);
  2. ele NAO dorme na thread da fila -- a fila do motor e' uma so' e um sleep ali
     atrasaria todas as outras conversas (foi o que a analise de hoje mostrou);
     a execucao e' remarcada num agendador e volta pela mesma fila;
  3. a segunda passada nao pode ser barrada como entrega repetida da API, nem como
     conversa em atendimento -- por isso o evento so' grava a sessao quando comeca;
  4. o caminho do aviso obedece ao mesmo tempo, e a trilha mostra a espera em vez de
     abrir duas linhas para o mesmo aviso;
  5. na tela: toque longo entra em marcacao, a barra tem ATIVAR / DESATIVAR / EXCLUIR,
     excluir passa pela caixa de confirmacao e o cartao do perfil tem a engrenagem.
"""
from __future__ import annotations

import json
import pathlib
import re
import re
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[1]
JAVA = RAIZ / 'app/src/main/java/com/wca/independente'
GERENCIADOR = (JAVA / 'tarefas/GerenciadorFluxos.kt').read_text(encoding='utf-8')
LEITOR = (JAVA / 'tarefas/LeitorFluxos.kt').read_text(encoding='utf-8')
APP = (JAVA / 'tarefas/NotificacoesApp.kt').read_text(encoding='utf-8')
SERVICO = (JAVA / 'tarefas/ServicoNotificacoes.kt').read_text(encoding='utf-8')
ARMAZ = (JAVA / 'tarefas/ArmazenamentoFluxos.kt').read_text(encoding='utf-8')
EDITOR = (RAIZ / 'app/src/main/assets/tarefas-editor.html').read_text(encoding='utf-8')
AVULSAS = (RAIZ / 'app/src/main/assets/tarefas-avulsas.html').read_text(encoding='utf-8')
RECEBIMENTO = (RAIZ / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')
MOTOR = (JAVA / 'tarefas/MotorFluxo.java').read_text(encoding='utf-8')
ATIVIDADE = (RAIZ / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
AJUDA = (RAIZ / 'app/src/main/assets/ajuda-wca.html').read_text(encoding='utf-8')
IDIOMAS = RAIZ / 'app/src/main/assets/idiomas'


def corpo(texto, nome):
    """Do cabecalho `fun nome(` ate a chave que fecha o corpo."""
    m = re.search(r'\b(?:fun|internal fun|@Synchronized internal fun)\s+' + re.escape(nome) + r'\s*\(', texto)
    assert m, 'fun %s nao existe' % nome
    i, abre_p, nivel = m.end() - 1, m.end() - 1, 0
    while i < len(texto):
        if texto[i] == '(':
            nivel += 1
        elif texto[i] == ')':
            nivel -= 1
            if nivel == 0:
                break
        i += 1
    assert i > abre_p, 'fun %s sem parenteses fechados' % nome
    abre, nivel, i = texto.index('{', i), 0, texto.index('{', i)
    while i < len(texto):
        if texto[i] == '{':
            nivel += 1
        elif texto[i] == '}':
            nivel -= 1
            if nivel == 0:
                return texto[m.start():i + 1]
        i += 1
    raise AssertionError('fun %s sem fim' % nome)


class LeituraTest(unittest.TestCase):
    def test_o_atraso_mora_na_config_e_tem_teto(self):
        self.assertIn('val atrasoSegundos: Int = 0', LEITOR, 'o tempo de espera nao virou campo do perfil')
        self.assertIn('f.optInt("atrasoSegundos",0).coerceIn(0,3600)', LEITOR,
                      'o rascunho nao e lido, ou o teto (uma hora) nao e aplicado')

    def test_o_valor_default_nao_muda_ninguem(self):
        # quem nao marcou tempo tem de continuar rodando na hora: 0 e' default no data class
        # e no JSON antigo -- sem regravar os perfis que ja' existem no aparelho.
        self.assertIn('val atrasoSegundos: Int = 0', LEITOR)
        self.assertEqual(1, LEITOR.count('f.optInt("atrasoSegundos",0)'),
                         'o tempo e lido em mais de um lugar: um deles pode escapar do teto')
        self.assertEqual(1, LEITOR.count('Config(fluxo,'), 'ha mais de um construtor de perfil para ajustar')

    def test_a_nao_escreve_nao_e_revisao_nova(self):
        # O hash do perfil diz ao motor "mudou, esquece o que estava marcado". Uma nota nao
        # muda nada no que o perfil faz: tem de ficar fora do hash.
        i = LEITOR.index('val hash=MessageDigest')
        antes = LEITOR[LEITOR.rindex('\n', 0, i - 1) + 1:i]
        self.assertIn('paraHash.remove("comentario")', LEITOR[max(0, i - 500):i],
                      'a nota do perfil entrou na revisao: escrever uma nota cancelaria os envios marcados')
        self.assertIn('canonical(paraHash)', LEITOR[i:i + 200], 'o hash ainda e' + ' calculado sobre o perfil cru')


class MotorTest(unittest.TestCase):
    def test_a_espera_nao_segura_a_fila(self):
        """O coracao da feature: esperar N nao pode dormir a thread unica do motor."""
        self.assertIn('ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,ArrayBlockingQueue(128))', GERENCIADOR,
                      'a fila deixou de ser uma thread so')
        self.assertIn('newSingleThreadScheduledExecutor', GERENCIADOR, 'sumiu o agendador da espera')
        gate = GERENCIADOR[GERENCIADOR.index('config.atrasoSegundos>0'):GERENCIADOR.index('config.atrasoSegundos>0') + 900]
        self.assertNotIn('Thread.sleep', gate, 'a espera virou sono na thread da fila: atrasaria todas as conversas')
        self.assertIn('adiar(', gate, 'a execucao nao foi remarcarada')

    def test_a_remarcacao_volta_pela_mesma_fila(self):
        gate = GERENCIADOR[GERENCIADOR.index('config.atrasoSegundos>0'):GERENCIADOR.index('config.atrasoSegundos>0') + 900]
        self.assertIn('fila.execute', gate, 'a execucao adiada nao passa pela fila do motor')
        self.assertIn('processar(c,e,transporte,intervaloMs,diagnostico,registro,true)', gate,
                      'a segunda passada nao se identifica como reexecucao')

    def test_a_segunda_passada_nao_e_tomada_por_repetida(self):
        self.assertIn('if (!reexecucao && !dbh.registrarEvento(db,e,now))', GERENCIADOR,
                      'a reexecucao do tempo de espera cairia em DUPLICADO e nunca rodaria')
        self.assertIn('reexecucao: Boolean = false', GERENCIADOR, 'o sinal de reexecucao sumiu da assinatura')

    def test_a_sessao_so_e_gravada_quando_comeca(self):
        gate = GERENCIADOR[GERENCIADOR.index('config.atrasoSegundos>0'):]
        guardar = gate.index('dbh.guardar(db,e,config.fluxo.id,config.revisao,next.etapa,"","EXECUTANDO")')
        espera = gate.index('config.atrasoSegundos>0')
        self.assertLess(espera, guardar,
                        'a sessao e\' gravada antes da espera: a reexecucao cairia em CONVERSA_BLOQUEADA')

    def test_o_caminho_do_aviso_obedece_o_mesmo_tempo(self):
        aviso = corpo(GERENCIADOR, 'processarNotificacao')
        self.assertIn('cfg.atrasoSegundos > 0', aviso, 'o perfil de notificacao ignorou o tempo de espera')
        self.assertIn('informar("ADIADO")', aviso, 'a espera do aviso nao aparece na trilha')
        self.assertIn('continue', aviso[aviso.index('cfg.atrasoSegundos > 0'):],
                      'o perfil adiado continuou rodando na hora')
        self.assertIn('fila.execute { rodarOcorrencia(', aviso, 'a ocorrencia adiada nao volta pela fila')

    def test_rodar_ocorrencia_e_serializada(self):
        i = GERENCIADOR.index('internal fun rodarOcorrencia')
        self.assertIn('@Synchronized', GERENCIADOR[i - 30:i],
                      'a ocorrencia remarcada pode rodar junto com a agenda do sistema')
        fun = corpo(GERENCIADOR, 'rodarOcorrencia')
        self.assertIn('executarOcorrencia(c, cfg, quando, real, 2000L, dbh, dbh.writableDatabase, fonte, campos)', fun)
        self.assertIn('"EXECUTOU|$fim"', fun, 'o resumo da trilha mudou de lugar')

    def test_a_espera_le_o_perfil_da_sua_volta(self):
        # a espera roda depois do laco: ela carrega o perfil daquela volta, nao a
        # variavel do for (que acabaria no ultimo perfil que casou).
        aviso = corpo(GERENCIADOR, 'processarNotificacao')
        self.assertIn('val adiada = cfg', aviso, 'a ocorrencia adiada capturou a variavel do laco')
        self.assertIn('rodarOcorrencia(c, adiada, quando, campos, fonte, dbh)', aviso)
        self.assertNotIn(', informar)', aviso + corpo(GERENCIADOR, 'rodarOcorrencia'),
                         'funcao local passada por nome nao compila: tem de ser lambda')

    def test_a_trilha_nao_se_duplica_na_espera(self):
        self.assertIn('substituir: Boolean = false', APP, 'registrarAviso nao tem como atualizar a linha')
        corpo_aviso = corpo(APP, 'registrarAviso')
        self.assertIn('x.optString("pacote") == linha.optString("pacote")', corpo_aviso,
                      'a linha nao e achada pelo mesmo aviso')
        self.assertIn('return@runCatching', corpo_aviso, 'achou a linha e abriu outra mesmo assim')
        self.assertIn('substituir = adiado', SERVICO, 'o chamador nao distingue a chegada da execucao')
        self.assertIn('if (codigo == "ADIADO") adiado = true', SERVICO)

    def test_a_tela_de_recebimentos_conhece_o_codigo(self):
        self.assertIn("ADIADO:'Aguardando o tempo de espera do perfil.'", RECEBIMENTO,
                      'o historico mostraria o codigo cru ADIADO')


class VoltarTest(unittest.TestCase):
    def test_o_volver_desfaz_a_marcacao_antes_de_fechar(self):
        self.assertIn('function voltarEditor(){if(selecionados){sairSelecao();return true}', EDITOR,
                      'o voltar fechou a janela por cima da marcacao')
        # e a janela da lista tem de perguntar a pagina antes de se fechar
        i = ATIVIDADE.index('val perfis = dialogoListaPerfis')
        bloco = ATIVIDADE[i:i + 700]
        self.assertIn('tela.voltar { perfis.dismiss() }', bloco,
                      'o voltar da lista voltou a fechar a janela sem passar pela pagina')
        self.assertNotIn('nao tem camada interna', bloco)


class ResumoDoGrupoTest(unittest.TestCase):
    """O resumo que o Android junta ('7 novas mensagens') -- print do cartao 16/12, 15:35."""

    def test_o_gatilho_conhece_a_chave(self):
        self.assertIn('public final boolean notificacaoSemGrupo;', MOTOR)
        self.assertIn('this.notificacaoSemGrupo = deNotificacao && notificacaoSemGrupo;', MOTOR)
        self.assertIn('if (g.notificacaoSemGrupo && "true".equals(campo(campos, "grupo"))) return false;', MOTOR)
        self.assertIn('g.optBoolean("notificacaoSemGrupo",true)', LEITOR)
        self.assertIn('require(!g.has("notificacaoSemGrupo") || g.opt("notificacaoSemGrupo") is Boolean)', ARMAZ)

    def test_o_aviso_sabe_se_e_resumo(self):
        # 16/12, 18:08, no aparelho: "mesmo as notificacoes normais que tao chegando nao tao
        # ativando o perfil ... quando eu desmarcou comecou a exibir o flash". O Android marca
        # todo aviso de chat como grupo nesse Xiaomi, entao a marca crua no campo grupo calava
        # o perfil inteiro. Quem decide passou a ser o nucleo (medido em TesteResumoGrupo).
        self.assertIn('val resumo = MotorFluxo.pareceResumo(runCatching { sbn.isGroup }'
                      '.getOrDefault(false), titulo, corpo)', APP)
        self.assertIn('"grupo" to (if (resumo) "true" else "false")', APP)
        self.assertNotIn('"grupo" to (if (runCatching { sbn.isGroup }', APP,
                      'a marca crua do Android voltou a decidir o que e resumo')
        self.assertIn('"notif_group" to "grupo"', APP, 'faltou a variavel {notif_group}')
        self.assertIn('.put("grupo", campos["grupo"] ?: "false")', APP, 'a trilha nao guarda se era resumo')

    def test_a_tela_mostra_o_que_a_trilha_sabia(self):
        self.assertIn("tr('Ignorar o resumo do grupo')", EDITOR)
        # 16/12, 16:45: a lista saiu do cartao -- com ela o selo resumo/reposta. O registro
        # no aparelho continua (e' o que deixa a tela voltar sem mexer na coleta).
        for fora in ('app-trilho', "tr('AVISOS RECEBIDOS PELO WCA')", 'function avisosDoOuvinte()',
                     'function rotuloAviso(codigo)', 'function ouvinteConectado()'):
            self.assertNotIn(fora, EDITOR, 'a trilha voltou para a tela: %s' % fora)
        self.assertIn('.put("grupo", campos["grupo"] ?: "false")', APP, 'o registro nao guarda mais o resumo')
        self.assertIn("['notif_group',tr('É resumo de grupo?'),'aviso']", EDITOR)
        # 16/12, 18:43: o contador que vinha escrito dentro do titulo ganhou azulejo e campo proprios
        self.assertIn("['notif_unread',tr('Mensagens não lidas'),'aviso']", EDITOR)
        self.assertIn('"notif_unread" to "nao_lidas"', APP)
        self.assertIn('"nao_lidas" to naoLidas', APP)
        self.assertIn('val particao = MotorFluxo.separarContagemDoTitulo(bruto)', APP)
        # 16/12, 16:45: "essa opcao deveria ser marcada por padrao". Ausente vale ligado,
        # entao perfil guardado antes da chave existir tambem passa a ignorar o resumo.
        self.assertIn('g.notificacaoSemGrupo=not?g.notificacaoSemGrupo!==false:false;', EDITOR)
        self.assertIn('cg.checked=g.notificacaoSemGrupo!==false;', EDITOR)
        self.assertIn('g.notificacaoNovos=true;g.notificacaoSemGrupo=true;', EDITOR)
        self.assertNotIn('g.notificacaoSemGrupo=false;', EDITOR, 'o gatilho novo nasceu sem o filtro')
        self.assertIn('delete g.notificacaoSemGrupo', EDITOR)


class GuiaTest(unittest.TestCase):
    """A guia de ajuda tinha de chegar onde o aplicativo chegou (1.1.113 -> 1.1.117)."""

    def test_os_nomes_das_variaveis_do_aviso_sao_de_ingles(self):
        # 16/12, 19:24, print da janela VARIÁVEIS DO AVISO: "as variaveis estao em portugues, voce
        # deveria ter deixado todas em ingles ... elas sao fixas, mas so' em ingles". O resto do
        # aplicativo ja seguia a regra ({time}, {date}, {caption}, {group_name}): nome em ingles,
        # rotulo traduzido, e o nome em portugues continua valendo como apelido na troca.
        antigos = {'notif_pacote': 'notif_package', 'notif_titulo': 'notif_title',
                   'notif_texto': 'notif_text', 'notif_linhas': 'notif_lines',
                   'notif_categoria': 'notif_category', 'notif_grupo': 'notif_group',
                   'notif_nao_lidas': 'notif_unread', 'notif_hora': 'notif_time',
                   'notif_data': 'notif_date', 'notif_data_hora': 'notif_datetime'}
        telas = EDITOR + AVULSAS + AJUDA + '\n'.join(
            (IDIOMAS / ('%s.json' % i)).read_text(encoding='utf-8') for i in ('pt', 'en', 'fr', 'it', 'ru'))
        for velho in antigos:
            self.assertNotIn(velho, telas, 'a tela voltou a ensinar %s' % velho)
        for novo in antigos.values():
            self.assertIn("['%s'," % novo, EDITOR, 'faltou o azulejo %s' % novo)
            self.assertIn('<li>{%s}:' % novo, AJUDA, 'a guia nao descreve %s' % novo)
            self.assertIn('"%s" to ' % novo, APP, '%s nao existe no trocacao do Android' % novo)
        for nome in ('notif_app', 'notif_sub'):
            self.assertIn("['%s'," % nome, EDITOR, 'faltou o azulejo %s' % nome)
        # o nome antigo nao desaparece: cartao escrito antes nao pode virar texto literal
        for velho, novo in antigos.items():
            self.assertIn('"%s" to ' % velho, APP,
                          'quem escreveu {%s} no cartao viu a chave literal na tela' % velho)
        # e os apelidos vao para o mesmo campo da variavel nova
        campos = re.findall(r'"(notif_[a-z_]+)" to "(\w+)"', APP)
        pares = dict(campos)
        for velho, novo in antigos.items():
            self.assertEqual(pares.get(novo), pares.get(velho),
                             '%s e %s apontam para campos diferentes' % (velho, novo))

    def test_toda_variavel_do_aponta_para_um_campo_que_existe(self):
        # Sem isso um nome trocado no mapa passa despercebido na tela e no APK: a variavel
        # simplesmente nunca troca, e vira texto literal no aviso. Vale ainda mais agora que o
        # mapa cresceu com os apelidos em portugues (16/12, 19:24).
        mapa = re.search(r'val VARIAVEIS = mapOf\((.*?)\n    \) \+ ANTIGAS', APP, re.S)
        self.assertTrue(mapa, 'o mapa VARIAVEIS mudou de forma')
        pares = dict(re.findall(r'"(notif_[a-z_]+)" to "(\w+)"', mapa.group(1)))
        self.assertEqual(12, len(pares), 'a janela tem 12 azulejos: %d' % len(pares))
        antigas = re.search(r'private val ANTIGAS = mapOf\((.*?)\n    \)', APP, re.S)
        self.assertTrue(antigas, 'a tabela ANTIGAS mudou de forma')
        apelidos = dict(re.findall(r'"(notif_[a-z_]+)" to "(\w+)"', antigas.group(1)))
        self.assertEqual(10, len(apelidos), 'sao 10 nomes antigos: %d' % len(apelidos))
        # os campos que o campos() devolve ao motor
        corpo = APP[APP.index('return mapOf('):]
        corpo = corpo[:corpo.index('\n        )')]
        campos = set(re.findall(r'"(\w+)" to ', corpo))
        for nome, campo in sorted(list(pares.items()) + list(apelidos.items())):
            self.assertIn(campo, campos, '{%s} aponta para "%s", que o campos() nao devolve' % (nome, campo))

    def test_as_variaveis_moram_na_guia_e_nao_na_tela(self):
        # 16/12, 16:45, print do cartao: "essas informacoes aqui nao sao necesarias na tela,
        # so' na guia ... na guia deve deixar todas as instrucoes o mais detalhado possivel"
        self.assertNotIn('Nas tarefas use', EDITOR, 'a lista de variaveis voltou para o cartao')
        self.assertNotIn('Nas tarefas use', AVULSAS, 'a aba avulsa ainda mostra a lista na tela')
        for v in ('{notif_app}', '{notif_package}', '{notif_title}', '{notif_text}', '{notif_sub}',
                  '{notif_lines}', '{notif_category}', '{notif_group}', '{notif_time}',
                  '{notif_date}', '{notif_datetime}', '{notif_unread}'):
            self.assertIn('<li>%s:' % v, AJUDA, 'a guia nao descreve %s' % v)
        self.assertIn('com segundos, do tipo 16:45:07', AJUDA, 'a guia nao diz o formato da hora')
        self.assertIn('true quando o aviso é a linha de resumo', AJUDA, 'a guia nao explica {notif_group}')
        self.assertIn('Na tarefa de Flash você escreve o título e o texto do cartão', AJUDA)

    def test_a_guia_fala_do_gatilho_de_notificacao(self):
        self.assertIn('<span class="tag">NOTIFICACAO</span>', AJUDA)
        # sem marcacao dentro da frase: o portao test_guia_ajuda cobra cada pedaco nos 5 catalogos
        for trecho in ('Ajustes, Aplicativos, Acesso especial', 'Aplicativos de notificação',
                       'Ignorar o resumo do grupo', 'Só notificações novas', 'SELECIONAR APLICATIVO',
                       '{notif_group}', 'não lista mais essa trilha', '7 novas mensagens'):
            self.assertIn(trecho, AJUDA, 'a guia nao cobre: %s' % trecho[:40])

    def test_a_guia_fala_da_lista_de_perfis(self):
        for trecho in ('Marcar vários perfis de uma vez',
                       'segure o dedo sobre um deles por cerca de meio segundo',
                       'os botões de EDITAR e EXCLUIR somem',
                       'Para sair da marcação use o botão voltar do Android',
                       'Propriedades do perfil: tempo de espera e comentários',
                       'o ícone de engrenagem', 'não do aplicativo', 'Fechar o cartão grava',
                       'Tempo de espera (segundos)', 'espera 45 s', 'AGUARDANDO O TEMPO',
                       'Comentários é uma nota sua'):
            self.assertIn(trecho, AJUDA, 'a guia nao cobre: %s' % trecho[:40])

    def test_a_guia_explica_o_nao_casou(self):
        # 16/12, 16:45: sem a lista na tela o capitulo nao pode mais apontar para ela
        self.assertIn('NÃO CASOU COM NENHUM PERFIL: o que fazer', AJUDA)
        self.assertIn('JÁ RODOU ANTES', AJUDA)
        self.assertIn('NADA EXECUTOU', AJUDA)
        self.assertIn('WCA OCUPADO', AJUDA)
        self.assertIn('O resumo do grupo e a re-postagem do mesmo aviso eram as duas linhas', AJUDA)
        self.assertIn('Os rótulos que o WCA dá a cada evento querem dizer', AJUDA)
        self.assertNotIn('AVISOS RECEBIDOS PELO WCA', AJUDA, 'a guia aponta para uma tela que nao existe mais')
        self.assertEqual(AJUDA.count('<details>'), AJUDA.count('</details>'), 'a guia desbalanceou')


class TelaTest(unittest.TestCase):
    def test_as_propriedades_moram_na_lista_dos_perfis(self):
        # 16/12, cobranca no aparelho: "e' para ficar la na aba dos perfis mesmo, com um icone"
        self.assertIn("button('',()=>janelaPropriedades(f),'prop-icone')", EDITOR,
                      'a linha da lista nao tem o icone de propriedades')
        self.assertIn("relogio.append(icone('engrenagem'))", EDITOR)
        self.assertIn('actions.append(relogio,exportar,button(tr(\'EDITAR\')', EDITOR)
        self.assertNotIn('cabProp', EDITOR, 'o botao voltou para dentro de EDITAR PERFIL')
        # na lista nao ha SALVAR PERFIL: fechar o cartao grava
        self.assertIn("function fechar(){document.removeEventListener('keydown',escape);fecharJanela(fundo);gravar()}", EDITOR)
        self.assertIn('if(gravando||!mudou)return;', EDITOR, 'fechar sem mexer gravaria o documento a toa')

    def test_o_cartao_de_propriedades(self):
        self.assertIn('function janelaPropriedades(f){', EDITOR, 'sumiu o cartao de propriedades')
        self.assertIn("tr('Propriedades do perfil')", EDITOR)
        self.assertIn("relogio.append(icone('engrenagem'))", EDITOR, 'o icone nao e' + ' a engrenagem')
        self.assertIn("tr('Tempo de espera (segundos)')", EDITOR, 'faltou o campo do tempo')
        self.assertIn("tr('Comentários')", EDITOR, 'faltou o campo de comentarios')
        self.assertIn('f.atrasoSegundos=Math.min(3600,', EDITOR, 'o campo nao aplica o mesmo teto do Android')
        self.assertIn('f.comentario=String(v||\'\').slice(0,500)', EDITOR, 'o comentario pode crescer sem limite')
        self.assertIn('janelaPropriedades', AVULSAS, 'a aba ENVIOS nao recebeu o cartao gerado')

    def test_o_icone_e_engrenagem_com_traco_e_o_cartao_sobe_para_o_teclado(self):
        # 16/12, print das duas telas PERFIS: "esse icone nao tem nada a ver com o icone de
        # propriedades, pode ser uma simples engrenagem" e "quando abre as propriedades o
        # teclado fica por cima". A bolinha preta era o SVG sem fill:none nem stroke.
        self.assertIn("engrenagem:'<circle cx=\"12\" cy=\"12\" r=\"3\"/>", EDITOR,
                      'a engrenagem nao entrou no catalogo de caminhos')
        regra = EDITOR[EDITOR.index('.profile-actions button.prop-icone svg{'):]
        regra = regra[:regra.index('}') + 1]
        self.assertIn('fill:none', regra, 'sem isto o icone vem preenchido de preto')
        self.assertIn('stroke:currentColor', regra, 'o icone nao herda a cor do botao')
        # o cartao: marca as proprias classes e o CSS que o tira de tras do teclado
        self.assertIn("fundo.classList.add('prop-overlay');dialogo.classList.add('prop-cartao');", EDITOR)
        self.assertIn('.select-overlay.prop-overlay{align-items:flex-start;overflow:auto', EDITOR,
                      'o cartao nao cola no topo nem rola por dentro')
        self.assertIn('body.wca-digitando .select-overlay.prop-overlay{padding-top:1rem}', EDITOR,
                      'o cartao nao sobe quando o teclado abre (a marca vem do teclado-formularios.js)')
        self.assertIn('body.wca-digitando .select-overlay.prop-overlay .prop-cartao{max-height:46vh}', EDITOR,
                      'o cartao nao limita a altura com o teclado aberto')
        self.assertIn('.prop-nota{min-height:9rem;resize:vertical}', EDITOR,
                      'a nota continua herdando os 29rem de altura das outras paginas')
        self.assertIn("campoComentario.classList.add('prop-nota')", EDITOR,
                      'a nota nao recebeu a classe propria (a cascata dos textarea e' + ' vigiada)')
        self.assertIn('campoComentario.rows=3;', EDITOR)
        for alvo in (AVULSAS,):
            self.assertIn("relogio.append(icone('engrenagem'))", alvo, 'a aba avulsa nao recebeu a engrenagem')
            self.assertIn('body.wca-digitando .select-overlay.prop-overlay{padding-top:1rem}', alvo)


    def test_a_marcacao_entra_por_toque_longo(self):
        # 16/12, cobranca no aparelho: "aperto e seguro no perfil e nao ta marcando". No
        # Android o gesto e' do sistema: ele toma o toque, manda pointercancel e o
        # cronometro morria. As tres mudancas ficam presas aqui.
        for marca in ("row.addEventListener('pointerdown',esperar)",
                      "row.addEventListener('touchstart',esperar,{passive:true})",
                      "crono=setTimeout(reconhecer,420)",
                      "const reconhecer=()=>{if(mudo)return;mudo=f.id;soltarCrono();engolido=f.id;entrarSelecao(f.id)}",
                      "['pointerup','pointerleave'].forEach(ev=>row.addEventListener(ev,largar))"):
            self.assertIn(marca, EDITOR, 'o toque longo da lista mudou: %s' % marca[:44])
        bloco = EDITOR[EDITOR.index('let crono=null'):EDITOR.index('let crono=null') + 1600]
        self.assertNotIn("row.addEventListener('pointercancel'", bloco,
                         'o pointercancel do Android voltou a desfazer a marcacao no meio do gesto')
        self.assertIn("Math.abs((p.clientX||0)-x0)>12", bloco,
                      'arrastar a lista passou a marcar perfil por engano')
        self.assertIn("row.addEventListener('contextmenu',ev=>{ev.preventDefault()", bloco,
                      'sem preventDefault o toque longo abre o menu do WebView')
        self.assertIn('-webkit-touch-callout:none', EDITOR,
                      'sem isto o toque longo vira selecao de texto no WebView')
        self.assertIn('.profile-row,.profile-row *{-webkit-user-select:none', EDITOR)

    def test_a_barra_tem_as_tres_acoes_sem_o_sair(self):
        # 16/12, cobranca no aparelho: "nao e' necessario o botao de sair, eu saio com o
        # botao de voltar" -- a barra fica com as tres acoes e o voltar trata a marcacao.
        barra = EDITOR[EDITOR.index('function barraSelecao(){'):EDITOR.index('function marcarTodos(ligar){')]
        for rotulo in ("tr('ATIVAR')", "tr('DESATIVAR')", "tr('EXCLUIR')"):
            self.assertIn(rotulo, barra, 'a barra de marcacao perdeu %s' % rotulo)
        self.assertNotIn("tr('SAIR')", barra, 'a barra voltou a ter botao SAIR')
        self.assertIn('barra.append(acoes);return barra}', barra)
        self.assertIn("String(selecionados.size)+' '+tr('SELECIONADOS')", barra, 'a barra nao diz quantos')
        self.assertIn("barra.append(el('strong',String(selecionados.size)+' '+tr('SELECIONADOS'))", barra,
                      'a barra nao mostra quantos estao marcados')
        # na marcacao os botoes por linha somem: a barra faz para todos
        self.assertIn("actions.append(relogio,exportar,button(tr('EDITAR')", EDITOR)

    def test_excluir_passa_pela_caixa_de_confirmacao(self):
        fun = EDITOR[EDITOR.index('function excluirSelecionados(){'):][:900]
        self.assertIn('confirmarJanela(', fun, 'exclusao em massa acontece sem confirmar')
        self.assertIn("tr('Excluir os perfis selecionados? As mensagens do WhatsApp não serão afetadas.')", fun)
        self.assertIn('selecionados=null', fun, 'a marcacao sobreviveu a exclusao')
        self.assertIn('novos.fluxos=novos.fluxos.filter(', fun, 'nada foi removido do documento')

    def test_um_salvar_para_o_lote(self):
        fun = EDITOR[EDITOR.index('function marcarTodos(ligar){'):]
        fun = fun[:900]
        self.assertEqual(1, fun.count('FluxosBridge.salvar('), 'cada perfil marcado gravou separado')
        self.assertIn('if(gravando)return', fun, 'dois toques na barra mandariam duas listas concorrentes')
        self.assertIn('ligar&&!perfilTexto(x)', fun,
                      'perfil antigo foi ligado em massa, o que o interruptor recusa um a um')
        self.assertIn("tr('Ativação temporariamente indisponível nesta versão de testes.')", fun,
                      'sem ponte de execucao a barra prometeu o que nao pode cumprir')

    def test_o_tempo_aparece_na_lista(self):
        self.assertIn("const espera=Number(f.atrasoSegundos)||0?' · '+tr('espera')+' '+tempoDeEsperaLegivel(f):''", EDITOR,
                      'o resumo do perfil nao mostra a espera marcada')
        fun = EDITOR[EDITOR.index('function tempoDeEsperaLegivel(f){'):]
        fun = fun[:400]
        self.assertIn("tr('h')", fun)
        self.assertIn("tr('min')", fun)
        self.assertIn("return s+' s'", fun, 'abaixo de um minuto faltou a unidade de segundos')

    def test_o_estado_da_marcacao_fica_fora_do_rascunho(self):
        self.assertIn('selecionados=null', EDITOR.split('let documento=')[1].split('\n')[0],
                      'o conjunto marcado nao foi declarado junto do resto do estado da pagina')
        self.assertNotIn('"selecionados"', EDITOR, 'a marcacao virou campo gravado no perfil')

    def test_as_chaves_novas_estao_em_todos_os_catalogos(self):
        chaves = ('Propriedades do perfil', 'Tempo de espera (segundos)', '0 = roda na hora',
                  'Comentários', 'SELECIONADOS', 'ATIVAR', 'DESATIVAR',
                  'Excluir os perfis selecionados? As mensagens do WhatsApp não serão afetadas.',
                  'AGUARDANDO O TEMPO', 'Aguardando o tempo de espera do perfil.', 'espera',
                  'O tempo aparece na lista de perfis, junto do nome.',
                  'Só para você: fica guardado no perfil.')
        dados = {i: json.loads((IDIOMAS / ('%s.json' % i)).read_text(encoding='utf-8')) for i in ('pt', 'en', 'fr', 'it', 'ru')}
        for chave in chaves:
            for idioma, d in dados.items():
                with self.subTest(idioma=idioma, chave=chave[:30]):
                    self.assertIn(chave, d)
                    self.assertTrue(str(d[chave]).strip())
        for idioma in ('en', 'fr', 'it'):
            self.assertNotEqual(dados[idioma]['Propriedades do perfil'], 'Propriedades do perfil',
                                '%s recebeu o portugues no lugar da traducao' % idioma)


if __name__ == '__main__':
    unittest.main()


class AridadeDasChamadasTest(unittest.TestCase):
    """A contagem de argumentos dos construtores java contra as chamadas kotlin.

    Foi assim que a CI derrubou o 1.1.117 na primeira tentativa: entrei um argumento no
    construtor completo de `Gatilho` e a unica chamada de 12 argumentos do lado kotlin
    (o validador do rascunho) ficou sem assinatura -- `None of the following functions can
    be called with the arguments given`. O javac dos testes locais nao ve isso, porque o
    kotlin aqui nao compila; a guarda e' textual e pega o reenvio que nao muda a aridade.
    """

    @staticmethod
    def _argumentos(texto, inicio):
        """Quantos argumentos tem a chamada cujo '(' comeca em `inicio`."""
        i = texto.index('(', inicio)
        nivel, args, viu = 0, 0, False
        j = i + 1
        while j < len(texto):
            c = texto[j]
            if c == '"':
                j += 1
                while j < len(texto) and texto[j] != '"':
                    j += 2 if texto[j] == '\\' else 1
            elif c in '([{':
                nivel += 1
            elif c in ')]}':
                if nivel == 0:
                    break
                nivel -= 1
            elif c == ',' and nivel == 0:
                args += 1
            elif not viu and not c.isspace():
                viu, args = True, 1
            j += 1
        return args

    def _aridades(self, texto, padrao):
        return sorted({self._argumentos(texto, m.start()) for m in re.finditer(padrao, texto)})

    def test_chamadas_kotlin_de_gatilho_batem_com_as_assinaturas_java(self):
        assinaturas = set(self._aridades(MOTOR, r'public Gatilho\('))
        self.assertTrue(assinaturas, 'nao achei o construtor de Gatilho')
        for nome, texto in (('ArmazenamentoFluxos.kt', ARMAZ), ('LeitorFluxos.kt', LEITOR),
                            ('GerenciadorFluxos.kt', GERENCIADOR)):
            for chamada in self._aridades(texto, r'MotorFluxo\.Gatilho\('):
                self.assertIn(chamada, assinaturas,
                              '%s chama Gatilho com %d argumentos, que nao e' % (nome, chamada) + ' nenhum: %s' % sorted(assinaturas))

    def test_chamadas_kotlin_de_fluxo_batem_com_as_assinaturas_java(self):
        assinaturas = set(self._aridades(MOTOR, r'public Fluxo\('))
        self.assertTrue(assinaturas, 'nao achei o construtor de Fluxo')
        for nome, texto in (('ArmazenamentoFluxos.kt', ARMAZ), ('LeitorFluxos.kt', LEITOR)):
            for chamada in self._aridades(texto, r'MotorFluxo\.Fluxo\('):
                self.assertIn(chamada, assinaturas, '%s chama Fluxo com %d argumentos' % (nome, chamada))

    def test_a_chamada_do_validador_passa_o_resumo_do_grupo(self):
        # nao basta a aridade: o validador tem de ler a chave nova, senao o rascunho com o
        # filtro ligado passa na conferencia e o filtro se perde na volta
        self.assertIn('g.optBoolean("notificacaoSemGrupo",true)', ARMAZ)
        self.assertIn('g.optBoolean("notificacaoSemGrupo",true)', LEITOR)
