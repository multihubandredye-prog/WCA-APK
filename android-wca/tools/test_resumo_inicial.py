"""Travas do resumo e dos atalhos da tela inicial (pedido de 09/12).

O print mostrava mais de um terco da tela vazia entre o cartao principal e o
anel do WhatsApp. A solucao aprovada foi o resumo do que existe no aparelho
mais quatro atalhos. A dica do dia foi descartada pelo proprio usuario (daria
manutencao e repetiria com o tempo), entao o teste tambem garante que ela nao
voltou escondida no codigo.
"""
import re
import unittest
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
HIST = (ROOT / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text(encoding='utf-8')
MAIN = (ROOT / 'app/src/main/java/com/wca/independente/MainActivity.kt').read_text(encoding='utf-8')
RESUMO = (ROOT / 'app/src/main/java/com/wca/independente/CartaoResumo.kt').read_text(encoding='utf-8')
ATALHOS = (ROOT / 'app/src/main/java/com/wca/independente/AtalhosRapidos.kt').read_text(encoding='utf-8')


class ResumoNaTelaInicialTest(unittest.TestCase):
    def test_resumo_fica_logo_abaixo_do_cartao(self):
        # Nao pode ir para o rodape: o rodape e' fixo no fundo (FrameLayout), e o
        # vazio estava ENTRE o cartao e o anel. O resumo entra no "conteudo".
        trecho = MAIN[MAIN.index('resumoApp = CartaoResumo(this)'):]
        self.assertIn('abaixoDoCartao.addView(resumoApp', trecho)
        self.assertIn('conteudo.addView(abaixoDoCartao)', trecho)

    def test_resumo_e_lancadores_visiveis_nas_duas_abas(self):
        # 1.1.38: sem a fileira de ENVIOS/PERFIS/RECEBIMENTOS, esconder os
        # lancadores na aba CONEXOES deixaria as tres telas inalcancaveis.
        self.assertIn('abaixoDoCartao.visibility = View.VISIBLE', MAIN)
        i = MAIN.index('abaixoDoCartao.visibility = View.VISIBLE')
        contexto = MAIN[i-200:i+120]
        self.assertIn('panel.visibility = if (index == 0) View.VISIBLE else View.GONE', contexto)

    def test_numeros_vem_do_que_ja_existe_no_aparelho(self):
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('ArmazenamentoFluxos.listar(applicationContext)', trecho)
        self.assertIn('ArmazenamentoEnvios.listar(applicationContext)', trecho)
        self.assertIn('HistoricoReceiver.recebidasHoje(applicationContext)', trecho)
        # Leitura de banco/arquivo fora da thread da tela.
        self.assertIn('worker.execute', trecho)
        self.assertIn('ui {', trecho)
        # Qualquer falha vira 0: o resumo nunca derruba a tela. (São 3 contagens;
        # o comentário acima do contador de perfis também cita "getOrDefault(0)",
        # por isso a conta ignora linhas de comentário.)
        codigo = '\n'.join(l for l in trecho.splitlines() if not l.strip().startswith('//'))
        self.assertEqual(codigo.count('getOrDefault(0)'), 3)

    def test_contador_de_perfis_le_o_documento_certo(self):
        # ArmazenamentoFluxos.listar() devolve {"versao":1,"fluxos":[...]}, NAO
        # um array. Lido como array a excecao virava 0 e o resumo mostrava
        # "0 perfis ativos" com perfil ligado (print de 09/12, 12:46).
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('/*\n     * Fundo das abas')] if '/*\n     * Fundo das abas' in trecho else trecho
        self.assertIn('org.json.JSONObject(com.wca.independente.tarefas.ArmazenamentoFluxos.listar', trecho)
        self.assertIn('doc.optJSONArray("fluxos")', trecho)
        self.assertNotIn('JSONArray(com.wca.independente.tarefas.ArmazenamentoFluxos.listar', trecho)

    def test_perfil_sem_campo_nao_conta_como_ativo(self):
        # O resumo tem de refletir o INTERRUPTOR. Contar perfil sem o campo como
        # ativo fazia aparecer "1" com o botao desligado (print de 09/12, 13:47).
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('val envios = runCatching')]
        self.assertIn('fun ativoDe(', trecho)
        self.assertIn('?: return false', trecho)
        self.assertIn('equals("true", true)', trecho)
        self.assertNotIn('optBoolean("ativo", true)', trecho)

    def test_titulo_do_resumo_e_do_conjunto(self):
        # O bloco tem tres numeros; o titulo nao pode ser o nome de um deles.
        self.assertIn('IdiomaWca.t(context, "Resumo de hoje")', RESUMO)
        self.assertNotIn('IdiomaWca.t(context, "Recebidas hoje")', RESUMO)

    def test_contador_de_perfis_conta_so_ativos(self):
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('count { ativoDe(arr.optJSONObject(it)) }', trecho)

    def test_sem_dica_do_dia(self):
        for fonte in (MAIN, RESUMO, ATALHOS):
            self.assertNotIn('Dica do dia', fonte)


class ConstantesDeViewTest(unittest.TestCase):
    """VIEW.VISIBLE/GONE (maiusculo) nao existe em Kotlin: o CI quebrou com isso."""

    def test_sem_constantes_com_nome_errado(self):
        import re
        for nome in re.findall(r'\bVIEW\.[A-Z_]+', MAIN):
            self.fail(f'{nome} nao existe; use View. (ex.: View.VISIBLE)')


class AtalhosTest(unittest.TestCase):
    def test_tres_lancadores_e_a_unica_navegacao(self):
        # 1.1.38 (opcao B): INSTALACAO e CONEXOES sao abas; Envios, Perfis e
        # Recebimentos existem SO' aqui. Nenhum atalho repete aba, e nenhuma
        # dessas tres telas tem outro caminho na fileira.
        for id_ in ('"envios"', '"perfis"', '"recebimentos"'):
            self.assertIn(id_, ATALHOS)
        trecho = MAIN[MAIN.index('AtalhosRapidos(this) { id ->'):]
        trecho = trecho[:1200]
        # 21/12: cada lancador passou pelo gate da licenca (exigirLicenca) --
        # assinatura expirada/cancelada nao abre as telas, mostra o dialogo formal.
        self.assertIn('"envios" -> { if (exigirLicenca()) { abrirEnvios(); folhaDaAba(dialogoEnvios) } }', trecho)
        self.assertIn('"perfis" -> { if (exigirLicenca()) { abrirListaPerfis(); folhaDaAba(dialogoListaPerfis) } }', trecho)
        self.assertIn('"recebimentos" -> { if (exigirLicenca()) { abrirRecebimentos(); folhaDaAba(dialogoReceiver) } }', trecho)

    def test_fileira_de_abas_ficou_com_duas(self):
        self.assertEqual(MAIN.count('AbaAnimada(this)'), 2)
        self.assertIn('AnimacaoAbas(this, listOf(installTab,connectTab)', MAIN)
        for nome in ('tasksTab', 'enviosTab', 'receiverTab'):
            self.assertNotIn(nome, MAIN)

    def test_icone_vetorial_em_cada_lancador(self):
        for nome in ('ic_atalho_envios', 'ic_atalho_perfis', 'ic_atalho_recebimentos'):
            self.assertIn(nome, ATALHOS)
            arquivo = ROOT / 'app/src/main/res/drawable' / (nome + '.xml')
            self.assertTrue(arquivo.exists(), nome)
            self.assertIn('<vector', arquivo.read_text(encoding='utf-8'))
        # Os ícones do que saiu também saem do APK.
        for nome in ('ic_atalho_novo', 'ic_atalho_conexoes', 'ic_atalho_atualizar'):
            self.assertFalse((ROOT / 'app/src/main/res/drawable' / (nome + '.xml')).exists(), nome)

    def test_resumo_depois_de_usar_um_atalho(self):
        self.assertIn('atualizarResumoApp()', MAIN)
        self.assertGreaterEqual(MAIN.count('atualizarResumoApp()'), 3)


class HistoricoGrandeTest(unittest.TestCase):
    """Pedido de 09/12: 50 eventos era pouco; o limite passou a 5.000.
    Em 18/12 o usuario pediu para dobrar: 10.000, recomecando ao chegar."""

    def setUp(self):
        self.historico = (ROOT / 'app/src/main/java/com/wca/independente/receiver/HistoricoReceiver.kt').read_text(encoding='utf-8')

    def test_limite_de_10000(self):
        self.assertIn('const val MAX_EVENTOS = 10_000', self.historico)
        # 10/12: o cap deixou de ser um `require` -- lancar ali era o que calava o
        # receptor inteiro. O limite continua, aplicado podando os mais novos.
        self.assertIn('if (saida.length() > MAX_EVENTOS)', self.historico)
        self.assertIn('podar(saida, MAX_EVENTOS)', self.historico)
        self.assertNotIn('require(arr.length() <= MAX_EVENTOS)', self.historico)
        # 11/12, 10:54: ao chegar no teto o historico REECOMECA (era janela rolante, o
        # contador parava l em cima e o arquivo era reescrito aviso por aviso).
        # 18/12: o teto dobrou (10.000) -- e o motivo acompanha.
        self.assertIn('if (total >= MAX_EVENTOS) recomecarComOUltimo(', self.historico)
        self.assertIn('fecharCicloSeCheio(context)', self.historico)
        # o ciclo fecha de verdade: a fita e o indice voltam vazios, e o motivo
        # fica registrado no ajuste do historico
        self.assertIn('motivoAjuste = "reset-10000"', self.historico)

    def test_trava_de_bytes_continua(self):
        # O arquivo cresce: o limite de bytes e' a proteção que sobrou.
        self.assertIn('MAX_BYTES', self.historico)

    def test_aba_nao_manda_base64_de_tudo(self):
        # 5.000 fotos em base64 = centenas de MB na ponte do WebView. O caminho
        # normal e' file://; o base64 so' existe no onerror da imagem.
        tela = (ROOT / 'app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('preview_arquivo', tela)
        self.assertIn('allowFileAccess=true', tela)
        # Nao ha mais o loop que preenchia preview_data para cada evento.
        self.assertNotIn('preview_data', tela)
        self.assertEqual(tela.count('MiniaturasReceiver.ler('), 1)
        html = (ROOT / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')
        self.assertIn('preview_arquivo', html)
        self.assertNotIn('preview_data', html)


class FolhaAbaixoDasAbasTest(unittest.TestCase):
    """A janela da aba nao pode tapar a propria aba (pedido de 09/12)."""

    def test_janela_da_aba_ocupa_a_tela_quase_toda(self):
        # 09/12 (15:26): a folha ficava em y 203..2353, com a barra de status e o
        # rodape da tela inicial aparecendo atras dela. A altura passou a ser a
        # tela toda; a posicao das abas DENTRO do cartao nao e' coordenada de tela.
        self.assertIn('private fun folhaQuaseTelaInteira(', MAIN)
        i = MAIN.index('private fun folhaQuaseTelaInteira(')
        trecho = MAIN[i:i+1200]
        self.assertIn('tela.heightPixels', trecho)
        self.assertIn('p.y = topo', trecho)
        self.assertIn('FLAG_DIM_BEHIND', trecho)
        self.assertNotIn('abaFileira', trecho)

    def test_os_tres_lancadores_abrem_como_folha(self):
        trecho = MAIN[MAIN.index('AtalhosRapidos(this) { id ->'):]
        trecho = trecho[:1200]
        for alvo in ('folhaDaAba(dialogoEnvios)', 'folhaDaAba(dialogoListaPerfis)', 'folhaDaAba(dialogoReceiver)'):
            self.assertIn(alvo, trecho)

    def test_trocar_de_aba_fecha_a_folha(self):
        self.assertIn('dialogoReceiver?.isShowing == true) dialogoReceiver?.dismiss()', MAIN)
        self.assertIn('dialogoEnvios?.isShowing == true) dialogoEnvios?.dismiss()', MAIN)
        self.assertIn('dialogoListaPerfis?.isShowing == true) dialogoListaPerfis?.dismiss()', MAIN)


class ResumoEmTempoRealTest(unittest.TestCase):
    """O resumo tem de acompanhar a tela sem sair e entrar no app."""

    def test_relogio_de_cinco_segundos(self):
        self.assertIn('private var relogioResumo: Runnable?', MAIN)
        trecho = MAIN[MAIN.index('relogioResumo = object : Runnable'):]
        trecho = trecho[:trecho.index('}.also')]
        self.assertIn('atualizarResumoApp()', trecho)
        self.assertIn('timer.postDelayed(this, 5000L)', trecho)

    def test_relogio_cancelado_ao_fechar(self):
        # O mesmo Handler roda o poll da API: sem remover, o Runnable ficaria
        # vivo depois da tela morrer.
        self.assertIn('relogioResumo?.let { timer.removeCallbacks(it) }', MAIN)


class MiniaturaNaAbaTest(unittest.TestCase):
    """Print de 09/12 12:09: as miniaturas sumiram da aba RECEBIMENTOS."""

    def setUp(self):
        self.tela = (ROOT / 'app/src/main/java/com/wca/independente/receiver/TelaReceiver.kt').read_text(encoding='utf-8')
        self.html = (ROOT / 'app/src/main/assets/receiver-eventos.html').read_text(encoding='utf-8')

    def test_base_de_arquivo_para_o_webview_aceitar_file(self):
        # Com origem https o WebView recusa imagem file://.
        self.assertIn('loadDataWithBaseURL("file:///android_asset/"', self.tela)
        self.assertNotIn('"https://receiver.wca.invalid/"', self.tela)

    def test_plano_b_em_base64_so_para_o_que_falhar(self):
        self.assertIn('fun miniatura(id: String): String', self.tela)
        self.assertIn('MiniaturasReceiver.ler(', self.tela)
        self.assertIn('ReceiverBridge.miniatura(', self.html)
        self.assertIn('image.onerror', self.html)


class PosicaoNaTelaTest(unittest.TestCase):
    def test_fileira_antes_do_resumo(self):
        # 09/12 (13:47): as TELAS sao navegacao e vem primeiro; o resumo informa.
        trecho = MAIN[MAIN.index('val abaixoDoCartao = LinearLayout(this)'):]
        trecho = trecho[:trecho.index('conteudo.addView(abaixoDoCartao)')]
        self.assertLess(trecho.index('addView(AtalhosRapidos(this)'),
                        trecho.index('abaixoDoCartao.addView(resumoApp'))

    def test_colunas_do_resumo_seguem_a_fileira_telass(self):
        # 12/12, 13:47: a fileira TELAS e' "Envios · Perfis · Recebimentos" e o resumo vinha
        # com "perfil ativo" na primeira coluna. O olho lê a linha de baixo com a sequência
        # de cima na cabeça e os numeros pareciam trocados de coluna. A ordem das colunas e'
        # DERIVADA dos lancadores (quem mexer na fileira mexe no resumo junto), e o par
        # numero+rotulo tem de continuar junto na coluna.
        lancadores = re.findall(r'Triple\("(envios|perfis|recebimentos)"', ATALHOS)
        self.assertEqual(lancadores, ['envios', 'perfis', 'recebimentos'],
                         'a fileira TELAS mudou de ordem; alinhe o resumo com ela')
        colunas = {'envios': 'cEnvios', 'perfis': 'cPerfis', 'recebimentos': 'cRecebidos'}
        ordem = re.findall(r'linha\.addView\((c[A-Za-z]+), LayoutParams\(0', RESUMO)
        # A 4a coluna (cChamadas) e' a "Chamadas recebidas" da caixa postal (21/12):
        # vem por ultimo e so' aparece com a caixa postal ativa.
        self.assertEqual(ordem, [colunas[n] for n in lancadores] + ['cChamadas'],
                         f'o resumo vem {" ".join(ordem)}, a fileira TELAS vem {" ".join(lancadores)}')
        # cada coluna carrega o SEU numero com o SEU rotulo (trocar aqui e' o que faz
        # "1 perfil ativo" aparecer embaixo de envios).
        for numero, rotulo in (('envios', 'rotuloEnvios'), ('perfis', 'rotuloPerfis'),
                               ('recebidos', 'rotuloRecebidos')):
            self.assertIn(f'coluna({numero}, {rotulo})', RESUMO, numero)

    def test_numero_e_rotulo_falham_do_mesu_lado(self):
        # O numero, o rotulo e a traduzao do plural tem de sair da MESMA variavel. Se um dos
        # tres apontar para outra conta, a coluna inteira mente (print de 12/12, 13:47).
        para = {'perfis': 'perfisAtivos', 'envios': 'enviosSalvos', 'recebidos': 'recebidasHoje',
                'chamadas': 'chamadasHoje'}
        rotulos = {'rotuloPerfis': ('perfisAtivos', 'perfil ativo', 'perfis ativos'),
                   'rotuloEnvios': ('enviosSalvos', 'envio salvo', 'envios salvos'),
                   'rotuloRecebidos': ('recebidasHoje', 'recebida hoje', 'recebidas hoje'),
                   'rotuloChamadas': ('chamadasHoje', 'chamada recebida', 'chamadas recebidas')}
        for variavel, campo in para.items():
            self.assertIn(f'{variavel}.text = {campo}.toString()', RESUMO, variavel)
        for rotulo, (campo, singular, plural) in rotulos.items():
            self.assertIn(f'{rotulo}.text = s({campo}, "{singular}", "{plural}")', RESUMO, rotulo)
        # e a Activity passa os tres na ordem que a assinatura declara
        self.assertIn('resumoApp.atualizar(perfis, envios, recebidos, chamadas)', MAIN)
        assinatura = RESUMO[RESUMO.index('fun atualizar('):]
        assinatura = assinatura[:assinatura.index(') {')]
        self.assertEqual(re.findall(r'\w+: Int', assinatura),
                         ['perfisAtivos: Int', 'enviosSalvos: Int', 'recebidasHoje: Int',
                          'chamadasHoje: Int'])

    def test_tela_centralizada(self):
        # A coluna ficava no TOPO com todo o vazio embaixo (print de 09/12).
        trecho = MAIN[MAIN.index('val root = LinearLayout(this).apply {'):]
        trecho = trecho[:trecho.index('root.addView(conteudo')]
        self.assertIn('gravity = android.view.Gravity.CENTER_VERTICAL', trecho)


class VersoesNoTituloTest(unittest.TestCase):
    def test_versoes_moram_no_titulo_do_cartao(self):
        # "Aplicativo 1.1.41 · API 1.3.52" deixou de flutuar abaixo dos lancadores
        # e virou a segunda linha do titulo (onde ja' havia um "v1.1.x" solto).
        self.assertIn('text = rotuloDasVersoes()', MAIN)
        self.assertIn('private fun rotuloDasVersoes()', MAIN)
        self.assertIn('IdiomaWca.t(this, "Aplicativo")', MAIN)

    def test_resumo_nao_repete_as_versoes(self):
        self.assertNotIn('IdiomaWca.t(context, "Aplicativo")', RESUMO)
        # so' em comentario, nunca montando texto na tela
        self.assertNotIn('"  ·  API "', RESUMO)


class RecebidasHojeTest(unittest.TestCase):
    """O resumo passou a contar o DIA, pela data local do aparelho."""

    def test_data_local_gravada_em_cada_evento(self):
        registro = (ROOT / 'app/src/main/java/com/wca/independente/receiver/RegistroEvento.java').read_text(encoding='utf-8')
        self.assertIn('"recebido_local"', registro)
        self.assertIn('SimpleDateFormat("yyyy-MM-dd"', registro)

    def test_contagem_usa_a_data_local(self):
        # 11/12, 10:54: a contagem do dia saiu da Activity (que reabria 32 MB a cada 5 s)
        # e foi para o indice do HistoricoReceiver. A regra nao mudou: data LOCAL do
        # aparelho, com fallback pelo carimbo convertido no fuso -- nada de UTC.
        trecho = MAIN[MAIN.index('private fun atualizarResumoApp('):]
        trecho = trecho[:trecho.index('/**\n     * Fundo das abas')]
        self.assertIn('HistoricoReceiver.recebidasHoje(applicationContext)', trecho)
        self.assertIn('recebido_local', HIST)
        self.assertIn('TimeZone.getDefault()', HIST)
        self.assertIn('recebida hoje', RESUMO)

    def test_resumo_recarrega_depois_das_janelas(self):
        # Limpar histórico e editar perfil não podem exigir sair e entrar no app.
        for alvo in ('dialogoReceiver = null; telaRecebimentos = null }; atualizarResumoApp()',
                     'dialogoEnvios = null; telaEnvios = null }; atualizarResumoApp()',
                     'runCatching { atualizarResumoApp(agora = true) }',
                     'overlay.postDelayed({ runCatching { atualizarResumoApp() } }, 700L)'):
            self.assertIn(alvo, MAIN)
        self.assertIn('telaRecebimentos?.atualizarAgora(); atualizarResumoApp()', MAIN)


class ResumoTraduzidoTest(unittest.TestCase):
    def test_rotulos_no_catalogo(self):
        import json
        d = json.loads((ROOT / 'app/src/main/assets/idiomas/pt.json').read_text(encoding='utf-8'))
        for frase in ('Resumo do aplicativo', 'Atalhos', 'Novo envio', 'Perfis', 'Conexões',
                      'Atualizar', 'perfil ativo', 'perfis ativos', 'envio salvo', 'envios salvos',
                      'recebido', 'recebidos', 'Aplicativo'):
            self.assertIn(frase, d, frase)


if __name__ == '__main__':
    unittest.main()
