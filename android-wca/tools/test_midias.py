# -*- coding: utf-8 -*-
"""Midias do repositorio (resources/media/{images,audio,video}): baixadas pelo
app, nunca embutidas no APK (18/12: "deixaria o apk muito grande").

O download falhava porque o GitHub RECUSA chamada sem User-Agent; agora ha'
cabeçalho, lista pela arvore do repositorio (arquivo novo e' detectado sozinho)
e reserva pelo lista.txt. O robo do "tudo OK" e' uma dessas midias, e os toques
de clique vem da pasta audio/, com escolha e silenciador nas Configuracoes.
"""
import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/wca/independente'
ASSETS = ROOT / 'app/src/main/assets'


class PastasDoRepositorio(unittest.TestCase):
    def test_as_pastas_existem_com_os_arquivos_de_protecao(self):
        media = ROOT / 'resources/media'
        self.assertTrue((media / 'README.md').is_file(), 'README segura a pasta')
        self.assertTrue((media / 'lista.txt').is_file(), 'lista.txt e o mapa das midias')
        self.assertTrue((media / 'images' / 'robot-ok.gif').is_file(), 'o gif do robo')
        self.assertTrue((media / 'audio').is_dir(), 'pasta audio')
        self.assertTrue((media / 'video').is_dir(), 'pasta video')
        linhas = [l.strip() for l in (media / 'lista.txt').read_text(encoding='utf-8').splitlines() if l.strip()]
        self.assertTrue(any(l.startswith('audio/') for l in linhas), 'lista.txt sem os toques')
        self.assertTrue(any(l.startswith('images/') for l in linhas), 'lista.txt sem as imagens')
        self.assertTrue(any(l.startswith('video/') for l in linhas), 'lista.txt sem os videos')


class AudioPadraoDaCaixaPostal(unittest.TestCase):
    def test_o_voicemail_e_o_padrao_baixado_com_as_midias(self):
        media = ROOT / 'resources/media'
        self.assertTrue((media / 'audio' / 'voicemail.ogg').is_file(), 'voicemail.ogg no repositorio')
        linhas = [l.strip() for l in (media / 'lista.txt').read_text(encoding='utf-8').splitlines() if l.strip()]
        self.assertIn('audio/voicemail.ogg', linhas, 'o padrao da caixa postal baixa com as midias')
        midias = (JAVA / 'MidiasWca.kt').read_text(encoding='utf-8')
        self.assertIn('fun file(', midias, 'caminho das midias baixadas')
        postal = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('audio/voicemail.ogg', postal, 'o padrao e o voicemail')
        self.assertIn('"padrao"', postal)
        self.assertIn('padraoExiste', postal)
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('id="resetAudio"', html, 'botao de resetar o padrao')
        self.assertIn('id="resetOverlay"', html, 'o reset pede confirmacao')
        self.assertIn('RESETAR PADRÃO', html)
        self.assertIn("definirAudio(x.audio||padraoAudio,x.name||'')", html, 'sem audio salvo, abre ja com o padrao; o nome do escolhido vem junto')
        self.assertIn('function label(', html, 'o campo mostra o nome, nao o caminho')
        self.assertIn('audioPath', html)
        guia = (ASSETS / 'help-wca.html').read_text(encoding='utf-8')
        self.assertIn('Áudio padrão', guia, 'a guia fala do audio padrao')
        self.assertIn('RESETAR PADRÃO volta para ele, pedindo confirmação antes', guia)
        self.assertIn('Variáveis nos textos e legendas', guia, 'a guia documenta as variaveis')
        self.assertIn('ADICIONAR VARIÁVEL', guia)
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('audio-botoes', html, 'selecionar e ouvir lado a lado')
        self.assertIn('title="RESETAR PADRÃO"', html, 'reset vira so icone')
        self.assertIn('#resetOverlay .selected,#clearOverlay .selected,#callOverlay .selected,#delOverlay .selected{height:auto', html, 'confirmacao em janela pequena')
        self.assertIn('.overlay .selected h3{font-size:', html, 'titulo das caixas de confirmacao com tamanho proprio, maior que o texto')
        self.assertIn('<div class="heading">WhatsApp <span>Escolha a conta <button class="btn" id="refresh" type="button"><svg', html, 'o atualizar virou icone pequeno na linha WhatsApp - Escolha a conta')
        self.assertNotIn('>ATUALIZAR WHATSAPPS</button>', html, 'o botao gigante ATUALIZAR WHATSAPPS saiu')
        self.assertIn('<div class="scroll"><section class="card"><div class="heading">WhatsApp', html, 'o cartao do WhatsApp e o PRIMEIRO da caixa postal, logo no topo')


class ToqueSoNoClique(unittest.TestCase):
    def test_o_som_nao_toca_ao_arrastar_ou_rolar(self):
        sons = (JAVA / 'SomCliques.kt').read_text(encoding='utf-8')
        self.assertIn('arrastou', sons, 'rolar o menu nao e clique')
        self.assertIn('scaledTouchSlop', sons)
        self.assertIn('ACTION_MOVE', sons)


class RoboSeCuraSozinho(unittest.TestCase):
    def test_o_robo_volta_depois_de_limpar_os_recentes(self):
        robo = (JAVA / 'RoboView.kt').read_text(encoding='utf-8')
        self.assertIn('removeView(video)', robo, 'a superficie do video e recriada a cada carregar')
        self.assertIn('addView(video', robo)
        self.assertIn('fun pronto(): Boolean', robo)
        self.assertIn('if (mp == null && file != null && isAvailable)', robo, 'o video se recria ao tocar de novo')
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertGreaterEqual(main.count('roboTudoOk.load('), 3, 'criacao, recarregar e o vigia')
        self.assertIn('!roboTudoOk.pronto()', main, 'o vigia recarrega quando falta midia')
        self.assertIn('resumoInstalacao.recarregarMidias()', main, 'reavalia o robo ao voltar do segundo plano')
        self.assertIn('vigiaRobo', main, 'vigia proprio do robo, fora do diagrama')
        self.assertIn('roboTudoOk.estaTocando()', main, 'o vigia so recarrega quando nao esta tocando')
        self.assertIn('addOnLayoutChangeListener', main, 'a posicao se refaz quando o cabecalho re-lanca o layout')
        self.assertIn('roboEmCasa', main)
        estado = (JAVA / 'CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')
        self.assertIn('fun tudoOk(): Boolean', estado, 'o vigia le o veredito direto')
        self.assertIn('fun estaTocando(): Boolean', robo)


class MidiasBaixadasDoRepositorio(unittest.TestCase):
    def setUp(self):
        self.midias = (JAVA / 'MidiasWca.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.menu = (ASSETS / 'menu-wca.html').read_text(encoding='utf-8')

    def test_lista_pela_arvore_com_user_agent_e_reserva(self):
        self.assertIn('git/trees/main?recursive=1', self.midias)
        self.assertIn('User-Agent', self.midias)
        self.assertIn('lista.txt', self.midias)
        # os DOIS caminhos valem (18/12: a pasta de verdade e' android-wca/...,
        # o app procurava na raiz e por isso o download nunca pegava de verdade)
        self.assertIn('"android-wca/resources/media"', self.midias)
        self.assertIn('"resources/media"', self.midias)
        self.assertIn('RAIZES.firstOrNull { path.startsWith("$it/") }', self.midias)
        self.assertIn('fun baixarTudo(context: Context, forcar: Boolean = false, progresso: ((String, Int) -> Unit)? = null): Int', self.midias)
        self.assertIn('filesDir, "media"', self.midias)
        self.assertIn('prontos++', self.midias)

    def test_midia_mudada_baixa_de_novo_e_o_botao_refaz_tudo(self):
        self.assertIn('.medias.json', self.midias)
        self.assertIn('shas[relativo] == sha', self.midias)
        self.assertIn('forcar = true', self.main, 'o botao Baixar midia refaz tudo')

    def test_subpastas_e_caminho_seguro(self):
        self.assertIn("relativo.count { it == '/' } <= 1", self.midias)
        self.assertIn('!relativo.contains("..")', self.midias)
        self.assertIn('fun sons(context: Context): List<File>', self.midias)

    def test_o_menu_tem_o_botao_e_a_acao(self):
        self.assertIn('data-action="media"', self.menu)
        self.assertIn('Baixar mídia', self.menu)
        self.assertIn('"media" to { baixarMidias() }', self.main)
        self.assertIn('MidiasWca.baixarTudo(applicationContext)', self.main)

    def test_instalar_atualizar_reinstalar_e_abrir_trazem_as_midias(self):
        self.assertGreaterEqual(self.main.count('MidiasWca.baixarTudo(applicationContext'), 5,
                                'instalar, atualizar, reinstalar, menu e abertura do app')
        self.assertIn('SomCliques.preparar(applicationContext)', self.main)

    def test_o_progresso_chega_ao_cartao_e_a_janela(self):
        self.assertIn('cartaoProgresso.update(Preparacao.ETAPA_BINARIO, text, pct)', self.main)
        self.assertIn('progress.step(text)', self.main)


class RoboDoTudoOk(unittest.TestCase):
    def setUp(self):
        self.html = (ASSETS / 'status-conexao.html').read_text(encoding='utf-8')
        self.card = (JAVA / 'CartaoEstadoInstalacao.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.gifv = (JAVA / 'RoboView.kt').read_text(encoding='utf-8')

    def test_o_robo_mora_no_cantinho_do_cabecalho(self):
        # 21/12: a posicao PADRAO do bonequinho que danca (o do video) voltou a
        # ser o CANTINHO DO CABECALHO ("voltar ao que tava antes... por causa da
        # posicao padrao dele"); entre 20/12 e 21/12 morou sobre a linha.
        self.assertIn('RoboView(this)', self.main)
        self.assertIn('fun posicionarNaLinha()', self.main)
        self.assertIn('topMargin = locH[1] - locR[1] + (header.height - alturaRobo) / 2', self.main,
                      'centralizado no cabecalho')
        self.assertIn('rightMargin = (50 * headerDensity).toInt()', self.main, 'o cantinho antigo')
        self.assertIn('MidiasWca.file(this@MainActivity, "video/robot-ok.mp4")', self.main)
        self.assertIn('MidiasWca.file(this@MainActivity, "images/robot-ok.gif")', self.main)
        # 20/12 (Tamanho da interface 115%): o robo se MANTENEm cima da linha ao
        # rolar a tela e quando a pagina termina de medir; a conta css->px e'
        # medida (clientWidth), nao chutada pela densidade.
        self.assertIn('setOnScrollChangeListener', self.main, 'rolar a tela nao deixa o robo pra tras')
        self.assertIn('roboEmCasa && !roboArrastando', self.main, 'o arrastado continua fixo onde o usuario soltou')
        self.assertIn('aoPaginaPronta', self.card, 'reposiciona quando a pagina mede')
        self.assertIn('document.documentElement.clientWidth', self.card, 'fator css->px medido')
        # o robo saiu do diagrama: nada de duplo robo na tela
        self.assertNotIn('id="rb"', self.html)
        self.assertNotIn('id="ro"', self.html)

    def test_o_robo_rola_com_a_pagina(self):
        # 21/12: "ela nao deveria ser fixa, deveria ter a movimentacao normal como
        # e' movimentado toda a tela" — o robo vive dentro do CONTEUDO rolavel.
        self.assertIn('envoltorioTela.addView(roboTudoOk', self.main)
        self.assertIn('addView(envoltorioTela)', self.main)
        self.assertIn('(96*headerDensity).toInt()', self.main,
                      'reserva no titulo: em qualquer zoom o texto nunca cobre o robo')

    def test_o_robo_e_arrastavel_estilo_mascote(self):
        self.assertIn('postDelayed(levantarRobo, 3000)', self.main)
        self.assertIn('postDelayed(prepararRobo, 1500)', self.main)
        self.assertIn('if (!roboArrastando) SomCliques.naJanela', self.main)
        # o gesto nao pode ser roubado pela rolagem nem morrer no meio
        self.assertIn('requestDisallowInterceptTouchEvent(true)', self.main)
        self.assertIn('envoltorioTela.addView(roboTudoOk', self.main)
        self.assertNotIn('scaledTouchSlop', self.main, 'o segurar nao desiste por tremor do dedo')

    def test_a_casa_do_robo_e_o_cantinho(self):
        # Os nomes ficam (roboNaLinha = leva para CASA); a casa e' o cabecalho.
        self.assertIn('fun roboNaLinha()', self.main)
        self.assertIn('roboNaLinha()', self.main)
        self.assertIn('ultimaMarcacao', self.main, 'dois toques devolvem para a linha')
        self.assertIn('desvioX = (ev.rawX - loc[0]).toInt()', self.main, 'a pegada e medida no toque')
        self.assertIn('fun centroDaLinhaNaTela', self.card, 'o cartao mede onde a linha esta')
        self.assertIn("getElementById('ln')", self.card, 'a medida e a propria linha do diagrama')
        # nada de lembrar posicao antiga: o robo sempre nasce na linha
        self.assertNotIn('"wca_robo"', self.main)
        self.assertNotIn('prefsRobo', self.main)

    def test_o_video_roda_mudo_em_loop_e_o_preto_some(self):
        self.assertIn('MediaPlayer', self.gifv)
        self.assertIn('TextureView', self.gifv)
        self.assertIn('isLooping = true', self.gifv)
        self.assertIn('setVolume(0f, 0f)', self.gifv)
        self.assertIn('PorterDuff.Mode.SCREEN', self.gifv)
        self.assertIn('Movie.decodeStream', self.gifv, 'reserva: o GIF antigo')
        self.assertIn('postInvalidateOnAnimation()', self.gifv)

    def test_soh_aparece_com_tudo_ok(self):
        self.assertIn('fun tudoOk(): Boolean', self.card)
        self.assertIn('arquivosEstado == "on" && listaEstado == "on" && apiEstado == "on" && waEstado == "on"', self.card)
        self.assertIn('aoAlternarRobo', self.card)
        self.assertIn('fun recarregarMidias()', self.card)
        self.assertIn('if (ok && tem) View.VISIBLE else View.GONE', self.main)

    def test_o_gif_nao_deixa_imagem_fantasma(self):
        try:
            from PIL import Image, ImageSequence
        except ImportError:
            self.skipTest('Pillow ausente')
        gif = Image.open(str(ROOT / 'resources/media/images/robot-ok.gif'))
        disp = {getattr(fr, 'disposal_method', None) for fr in ImageSequence.Iterator(gif)}
        self.assertEqual(disp, {2}, 'todo quadro restaura o fundo: sem fantasma')
        self.assertGreaterEqual(gif.n_frames, 2)


class ToquesDeClique(unittest.TestCase):
    def setUp(self):
        self.som = (JAVA / 'SomCliques.kt').read_text(encoding='utf-8')
        self.conf = (JAVA / 'ConfiguracoesApp.kt').read_text(encoding='utf-8')
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.animado = (JAVA / 'DialogoAnimado.kt').read_text(encoding='utf-8')

    def test_o_som_padrao_e_o_escolhido(self):
        self.assertIn('PADRAO = "button-ui.mp3"', self.som)
        self.assertIn('fun somEscolhido(context: Context): String', self.som)
        self.assertIn('fun definirSom(context: Context, name: String)', self.som)
        self.assertIn('SoundPool', self.som)

    def test_o_som_so_toca_em_elemento_clicavel(self):
        self.assertIn('fun naJanela(context: Context, janela: Window?, ev: MotionEvent)', self.som)
        self.assertIn('MotionEvent.ACTION_UP', self.som)
        self.assertIn('v.isClickable || v.isLongClickable', self.som)
        self.assertIn('dispatchTouchEvent', self.main)
        self.assertIn('SomCliques.naJanela(owner, window, event)', self.animado)

    def test_as_configuracoes_tem_o_silenciador_e_a_escolha(self):
        self.assertIn('box(t("Toque ao clicar em botões")', self.conf)
        self.assertIn('SomCliques.definirLigado(activity,on)', self.conf)
        self.assertIn('"Som do clique"', self.conf)
        self.assertIn('t("Nenhum som baixado")', self.conf)
        self.assertIn('SomCliques.tocar(activity)', self.conf)

    def test_as_chaves_estao_nos_cinco_catalogos(self):
        for lang in ('pt', 'en', 'fr', 'it', 'ru'):
            d = json.loads((ASSETS / ('idiomas/%s.json' % lang)).read_text(encoding='utf-8'))
            for chave in ('Toque ao clicar em botões', 'Som do clique', 'Nenhum som baixado',
                          'Baixe as mídia pelo menu primeiro', 'Baixando {a} de {b}'):
                self.assertIn(chave, d, '%s sem %r' % (lang, chave))


class AnelDoWhatsAnimado(unittest.TestCase):
    """21/12: o anel do WhatsApp (LogoWhatsAnimado) estava FIXO na janela ("quando
    rola a pagina fica ali por cima das informacoes") e PARADO ("eu nao tenho
    animacao ao redor dele")."""

    def setUp(self):
        self.main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.logo = (JAVA / 'LogoWhatsAnimado.kt').read_text(encoding='utf-8')

    def test_o_anel_rola_com_a_pagina(self):
        self.assertIn('root.addView(logo', self.main)
        self.assertNotIn('overlay.addView(logo', self.main)

    def test_a_orbita_fica_viva(self):
        self.assertIn('postInvalidateOnAnimation()', self.logo)
        self.assertIn('SystemClock.uptimeMillis()', self.logo)


if __name__ == '__main__':
    unittest.main()
class ChamadasRegistradasDaCaixaPostal(unittest.TestCase):
    def test_as_chamadas_encerradas_viram_registro_com_nome_numero_e_hora(self):
        registro = (JAVA / 'receiver/RegistroChamadas.kt').read_text(encoding='utf-8')
        self.assertIn('call.offer', registro, 'a oferta traz quem ligou e o tipo')
        self.assertIn('call.terminate', registro, 'so o fim e registrado')
        self.assertIn('chamadas.json', registro)
        self.assertIn('WHATSAPP_AUTO_ANSWER_CALL', registro, 'so registra com a caixa postal ativa')
        self.assertIn('if (active) atualizarOuCriar(', registro,
                      'com a caixa desativada a oferta nao cria chamada na lista')
        self.assertIn('AgendaContatos.name', registro, 'o nome vem da agenda')
        self.assertIn('fun listar(', registro)
        self.assertIn('upsertLinha', registro, 'oferta e fim gravam na mesma linha, em qualquer ordem')
        self.assertIn('sortedByDescending', registro, 'a lista sai ordenada pela hora REAL da chamada')
        self.assertIn('fun limpar(', registro, 'a lista pode ser esvaziada')
        receptor = (JAVA / 'receiver/ServidorReceiver.kt').read_text(encoding='utf-8')
        self.assertIn('RegistroChamadas.receber(context, event)', receptor, 'o registro escuta o webhook')
        self.assertLess(receptor.find('RegistroChamadas.receber(context, event)'),
                        receptor.find('HistoricoReceiver.jaExiste'),
                        'o registro escuta ANTES da deduplicacao do historico')
        postal = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('RegistroChamadas.listar(', postal)
        self.assertIn('if (!ativo) continue', postal,
                      'registros gravados com a caixa desativada nao aparecem na lista')
        self.assertIn('x.optBoolean("active", false) || x.optBoolean("ativo", false)', postal,
                      'o historico antigo com a chave ativo continua visivel')
        self.assertIn('"dd/MM HH:mm"', postal, 'o horario chega pronto para a tela')
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('id="callLog"', html)
        self.assertIn('CONVERSAR', html, 'o botao abre a conversa, nao faz ligacao')
        self.assertIn('Chamadas registradas', html)
        self.assertIn('setInterval', html, 'a lista se atualiza sozinha enquanto a tela esta aberta')
        self.assertIn(" ('+x.qtd+')'", html, 'quantidade de vezes que o mesmo numero ligou')
        self.assertIn('id="clearCalls"', html, 'botao de limpar a lista')
        self.assertIn('Limpar a lista de chamadas?', html)
        self.assertIn('Postal.sincronizar()', html, 'a lista se reconcilia com o que a API guardou')

    def test_a_lista_fica_curta_com_rolagem_e_sem_instrucoes_na_tela(self):
        # 20/12: o historico rola DENTRO do cartao (~10 linhas) e os avisos de
        # instrucao sairam da tela — viveram no guia de ajuda.
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('max-height:70rem;overflow-y:auto', html,
                      'a lista rola dentro do cartao, sem esticar a tela')
        for fora in ('Enquanto a caixa postal estava ativa',
                     'Cada WhatsApp possui suas próprias regras.'):
            self.assertNotIn(fora, html, f'"{fora}" nao pode ser exibido na tela')
        guia = (ASSETS / 'help-wca.html').read_text(encoding='utf-8')
        self.assertIn('A lista registra as chamadas enquanto a caixa postal estava ativa.', guia)
        self.assertIn('Chamadas de vídeo são encerradas quando a caixa postal está ativa e aparecem marcadas na lista.', guia)
        postal = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('optString("call_type"', postal, 'a reconciliacao identifica chamada de video')

    def test_o_botao_ligar_abre_o_whatsapp_do_aparelho(self):
        postal = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('fun turnOn(', postal)
        self.assertIn('fun ligarEm(', postal)
        self.assertIn('whatsapp://send?phone=', postal, 'abre a conversa do contato no WhatsApp')
        self.assertNotIn('whatsapp://call?phone=', postal, 'o link de chamada direta e rejeitado pelo WhatsApp')
        self.assertIn('Incoming%20call', postal, 'a reconciliacao procura o registro de chamadas da API')
        self.assertIn('"com.whatsapp" to "WhatsApp"', postal, 'dois WhatsApps = escolher; um = direto')
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('escolherLigar(', html)
        self.assertIn('id="callOverlay"', html)

    def test_o_nome_do_audio_escolhido_e_o_do_arquivo(self):
        postal = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.assertIn('OpenableColumns.DISPLAY_NAME', postal, 'o nome vem do seletor de arquivos')
        self.assertIn('auto-call.name', postal, 'o nome do usuario sobrevive ao salvar')
        html = (ASSETS / 'box-postal.html').read_text(encoding='utf-8')
        self.assertIn('audioSelecionado(path,nome)', html)
        self.assertIn('name:audioNome', html, 'o nome vai junto no salvamento')
