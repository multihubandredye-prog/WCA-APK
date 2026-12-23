import pathlib
import re
import unittest
ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'
class ConexoesTest(unittest.TestCase):
    def test_config_compat_and_local(self):
        env = (BASE/'assets/wca-default.env').read_text()
        for s in ('APP_HOST=127.0.0.1','APP_PORT=3000','APP_BASIC_AUTH=user1:pass1,user2:pass2','DB_URI=file:storages/whatsapp.db?_foreign_keys=on','DB_KEYS_URI=file::memory:?cache=shared&_foreign_keys=on','WCA_EXPERIMENTAL_PRIMARY_SIGNAL_STORE=true','WHATSAPP_WEBHOOK=','WHATSAPP_WEBHOOK_MAX_ATTEMPTS=1'):
            self.assertIn(s, env)
        self.assertNotIn('&amp;',env)
        src = (BASE/'java/com/wca/independente/ApiLocal.kt').read_text()
        self.assertIn('if (!config.exists())',src)
        self.assertIn('config.createNewFile()',src)
        self.assertIn('listOf(auth, credential(context))',src)
        self.assertIn('process?.isAlive == true && responding(context)',src)
        self.assertIn('"APP_HOST"] = "127.0.0.1"',src)
    def test_pairing_needs_user_action_and_does_not_delete_sessions(self):
        s = (BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        for x in ('"/devices"', '/app/login-with-code?phone=', '"/app/login"', 'text = IdiomaWca.t(activity, "CRIAR")', 'text = IdiomaWca.t(activity, "GERAR CÓDIGO")', 'setPositiveButton("GERAR")', 'jid.isBlank()', 'state.lowercase() == "disconnected"'):
            self.assertIn(x,s)
        self.assertIn('"DELETE"', s)
        self.assertIn('/app/logout', s)
        self.assertIn('Confirmação final', s)
        self.assertIn('A lista mudou', s)
        self.assertIn('current().any { same(it, d) }', s)
        self.assertIn('setOnClickListener { copiarCodigo(code) }', s)
        self.assertIn('CartaoAnimado(activity)', s)
        self.assertNotIn('AssistenteAcessibilidade', s)
        self.assertIn('linked_devices', s)
    def test_avatar_has_private_cache_and_limits_refresh(self):
        s=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        for v in ('activity.cacheDir', 'checked-$digest', 'attempt-$digest', '86_400_000L', '3_600_000L', 'AtomicFile(cache)', 'url-$digest'):
            self.assertIn(v, s)
    def test_card_matches_central_animation_timing(self):
        s=(BASE/'java/com/wca/independente/CartaoAnimado.kt').read_text()
        self.assertIn('5_000_000_000L', s)
        self.assertIn('postFrameCallback', s)
        self.assertIn('removeFrameCallback', s)
        self.assertIn('Color.TRANSPARENT', s)
    def test_license_is_local_and_photo_is_private(self):
        s=(BASE/'java/com/wca/independente/Premium.kt').read_text()
        l=(BASE/'java/com/wca/independente/LicencaLocal.kt').read_text()
        for v in ('atualizarAutomatico()', 'ACTION_OPEN_DOCUMENT', 'android.util.AtomicFile(custom)', 'LicencaLocal.current(activity)'):
            self.assertIn(v, s)
        # A licenca e local ao aplicativo; nao depende mais de arquivo externo.
        # (23/12: a guarda "so' cria teste sem arquivo" virou a flag `existe`, que
        # tambem cobre o .bak do AtomicFile; o teste continua pinando a guarda.)
        for v in ('MODO', 'plusDays(7)', 'val existe = file(context).exists()', 'filesDir'):
            self.assertIn(v, l)
        self.assertNotIn('.mode-system.log', l)
        self.assertNotIn('wca-api-three-alpha.vercel.app', s)
    def test_tabs_swipe_and_no_online_toast(self):
        s=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        for v in ('dispatchTouchEvent', '115*density', 'elementoInterativo', 'API ONLINE', 'fundoAba'):
            self.assertIn(v, s)
        # 17/12 18:20, pedido do usuario: o toast flutuante "API ONLINE /
        # WHATSAPP:" (voltava a cada 8 s e a cada mudanca de estado) foi
        # removido -- o indicador animado do cartao da home fala por si.
        self.assertNotIn('mostrarAvisoOnline', s)
        self.assertIn('resumoInstalacao.update', s)
        self.assertNotIn('Esta etapa baixa os arquivos da última release', s)
        self.assertNotIn('Pasta selecionada:', s)
    def test_premium_photo_actions_and_centering(self):
        s=(BASE/'java/com/wca/independente/Premium.kt').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        for v in ('ic_menu_edit', 'photoWrap.addView(edit)', 'EDITAR FOTO DE PERFIL', 'ATUALIZAR FOTO', 'RESETAR', 'confirmarReset()', 'custom.isFile', 'buscarAvatar(true, true)'):
            self.assertIn(v, s)
        self.assertIn('gravity = android.view.Gravity.CENTER_VERTICAL', m)
        self.assertIn('force: Boolean = false', c)
        self.assertIn('!force && existing != null', c)
    def test_pairing_monitors_only_confirmed_and_preserves_records(self):
        s=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        r=(BASE/'java/com/wca/independente/RegistroDispositivos.kt').read_text()
        for v in ('acompanharConexao(id, dialog)', 'd.optString("id") == id', 'equals("logged_in", true)', 'pairingGeneration', 'aoConectar()', 'job(refreshAfter = true)'):
            self.assertIn(v, s)
        for v in ('AtomicFile(file)', 'if (connected.isEmpty()) return@synchronized', 'is_principal', 'list.put(', 'JSONArray(file.readText())'):
            self.assertIn(v, r)
        self.assertNotIn('delete', r)
    def test_premium_crown_and_stars(self):
        s=(BASE/'java/com/wca/independente/BoasVindasPremium.kt').read_text()
        p=(BASE/'java/com/wca/independente/Premium.kt').read_text()
        for v in ('2.5', '1.6', 'drawPath(coroa', 'drawCircle', 'Path()'):
            self.assertIn(v, s)
        self.assertNotIn('${license.origem}', p)
    def test_status_usa_situacao_confirmada_e_sem_aviso_duplicado(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        r=(BASE/'java/com/wca/independente/RegistroDispositivos.kt').read_text()
        # 17/12 18:20: o toast flutuante ("API ONLINE / WHATSAPP:", 3 s) foi
        # removido; o ciclo real continua (cadencia 8 s conectado / 1 s senao).
        for v in ('situacaoPrincipal(applicationContext, arr)', 'if (situacaoResumo == "CONECTADO") 8000L else 1000L', 'Andredye Oliveira Melo', 'manager(this).cancel(1001)'):
            self.assertIn(v, m)
        self.assertNotIn('mostrarAvisoOnline', m)
        for v in ('is_principal', '"CONECTADO"', '"CONECTANDO"', '"DESCONECTADO"', '"NÃO VERIFICADO"'):
            self.assertIn(v, r)
        self.assertNotIn('Versão 1.0-dev20', m)
    def test_legacy_external_data_is_preserved(self):
        p=(BASE/'java/com/wca/independente/Preparacao.kt').read_text()
        a=(BASE/'java/com/wca/independente/ApiLocal.kt').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        self.assertIn('getBoolean("armazenamento_externo", false)', p)
        self.assertIn('File(Preparacao.root(context), "wca-runtime")', a)
        self.assertNotIn('INSTALAR EM ANDROID/DATA', m)
        self.assertIn('VOLTAR À PASTA INTERNA', m)
        self.assertIn('não serão movidas nem apagadas', m)
        self.assertIn('ApiLocal.pararParaTroca()', m)
    def test_connection_cards_and_pause_configuration(self):
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        service=(BASE/'java/com/wca/independente/ServicoApi.kt').read_text()
        self.assertIn('Gerenciar Dispositivos', c)
        self.assertIn('Remover todos', c)
        self.assertIn('CRIAR DISPOSITIVO', c)
        self.assertNotIn('ID: $id', c)
        self.assertIn('confirmRemocao(id)', c)
        self.assertIn('wca_pausado', m)
        self.assertIn('wca_pausado', service)
        cfg=(BASE/'java/com/wca/independente/ConfiguracoesApi.kt').read_text()
        self.assertIn('file.readText() == original', cfg)
        self.assertIn('AtomicFile(file)', cfg)
    def test_premium_and_reinstall_preserve_state_on_ambiguous_results(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        o=(BASE/'java/com/wca/independente/PremiumOnline.kt').read_text()
        p=(BASE/'java/com/wca/independente/Preparacao.kt').read_text()
        for v in ('reinstalar = true', 'confirmarVerificacaoPremium()', 'solicitarPremium()', 'confirmarReinstalacaoApi()'):
            self.assertIn(v, m)
        self.assertIn('ENVIAR PEDIDO', (BASE/'assets/renovacao-premium.html').read_text())
        menu=(BASE/'assets/menu-wca.html').read_text()
        for v in ('Verificar Premium', 'Assinatura Premium', 'Reinstalar API'):
            self.assertIn(v, menu)
        for v in ('telefonePrincipal(context)', 'status == "premium" || status == "expired"', 'licença anterior foi preservada', '/api/premium/request'):
            self.assertIn(v, o)
        for v in ('if (dest.exists() && !reinstalar)', 'dest.renameTo(backup)', 'backup.renameTo(dest)', 'check(isValid(tmp))'):
            self.assertIn(v, p)
    def test_codigo_copiado_automaticamente_com_guia(self):
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        for v in ('copiarCodigo(code, silencioso = true)', 'COPIADO AUTOMATICAMENTE',
                  'Dispositivos conectados', 'Conectar com número de telefone'):
            self.assertIn(v, c)
        # dois (ou mais) WhatsApps instalados aparecem pelo nome, não por texto fixo
        # nomes vêm de whatsappsInstalados() e sobem em Maiúsculas na hora de montar o HTML
        for v in ('com.whatsapp.w4b', 'name.uppercase()', 'options.mapIndexed'):
            self.assertIn(v, c)

    def test_download_usa_cartao_de_progresso(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        p=(BASE/'java/com/wca/independente/Preparacao.kt').read_text()
        self.assertIn('CartaoProgresso(this)', m)
        self.assertIn('prepararLinha(applicationContext', m)
        self.assertIn('ProgressoBaixado(', p)
        for e in ('ETAPA_CONSULTA', 'ETAPA_BINARIO', 'ETAPA_VERIFICACAO', 'ETAPA_PRONTO'):
            self.assertIn(e, p)
    def test_first_connection_checks_permissions_and_existing_devices(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        r=(BASE/'java/com/wca/independente/RegistroDispositivos.kt').read_text()
        for v in ('todasPermissoes()', 'primeiraListaVazia', 'INSTALAR AGORA', 'phone.length in 12..13'):
            self.assertIn(v, m)
        # O seletor agora monta os botões a partir dos WhatsApps instalados (mais de dois).
        # O WhatsApp NAO abre sozinho: quem abre e o botao ABRIR WHATSAPP.
        for v in ('check(arr.length() == 0)', 'RegistroDispositivos.temRegistros', 'mostrarCodigo(id, code, true)', 'if (automatico) status.text', 'ABRIR WHATSAPP', 'wca-select://choice/$i', 'whatsappsInstalados()'):
            self.assertIn(v, c)
        self.assertIn('getOrDefault(true)', r)
    def test_first_install_accepts_only_confirmed_null_list(self):
        a=(BASE/'java/com/wca/independente/ApiLocal.kt').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        for v in ('json.optString("code") == "SUCCESS"', 'json.has("results") && json.isNull("results")', 'json.optString("message") == "List devices"'):
            self.assertIn(v,a)
        self.assertIn('ApiLocal.listaDispositivos(json)',m)
        self.assertIn('ApiLocal.listaDispositivos(prior)',c)
        self.assertIn('if (online || install.visibility == View.VISIBLE) View.GONE',m)
        self.assertIn('timer.removeCallbacks(poll); timer.post(poll)',m)
    def test_structured_api_settings_are_restricted_and_safe(self):
        cfg=(BASE/'java/com/wca/independente/ConfiguracoesApi.kt').read_text()
        html=(BASE/'assets/configuracoes-api.html').read_text()
        for v in ('fields.associateBy', 'Campo não permitido', 'file.readText() == original', 'matches <= 1', 'AtomicFile(file)', 'WHATSAPP_WEBHOOK_EVENTS', 'WHATSAPP_AUTO_ANSWER_CALL', 'WHATSAPP_WEBHOOK_ACK_DELIVERED', 'blockNetworkLoads = true'):
            self.assertIn(v, cfg)
        for v in ('SALVAR E REINICIAR', 'SALVAR CONFIGURAÇÕES?', 'ConfigBridge.save', "f.type==='eventos'"):
            self.assertIn(v, html)
        self.assertNotIn('APP_BASIC_AUTH', cfg)
        self.assertNotIn('DB_URI', cfg)
    def test_events_use_two_columns_help_and_bulk_selection(self):
        html=(BASE/'assets/configuracoes-api.html').read_text()
        cfg=(BASE/'java/com/wca/independente/ConfiguracoesApi.kt').read_text()
        for s in ('grid-template-columns:repeat(2,minmax(0,1fr))', 'MARCAR TODAS', 'DESMARCAR TODAS', 'aria-checked', 'event-help', 'enablePresence', 'removeAck'):
            self.assertIn(s, html)
        self.assertIn('"message.ack" in events) edits["WHATSAPP_WEBHOOK_ACK_DELIVERED"] = "true"', cfg)
    def test_help_is_anchored_and_closed_when_scrolling(self):
        html=(BASE/'assets/configuracoes-api.html').read_text()
        for v in ("position:fixed", "function showHelp(anchor,title,text)", "getBoundingClientRect()", "window.innerHeight", "addEventListener('scroll',closeHelp", "showHelp(q,tr(txt),tr(helpText[val]||txt))"):
            self.assertIn(v, html)
        self.assertNotIn("info.classList.toggle('show'", html)
    def test_first_phone_field_logo_and_premium_remaining_days(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        p=(BASE/'java/com/wca/independente/Premium.kt').read_text()
        logo=(BASE/'java/com/wca/independente/LogoWhatsAnimado.kt').read_text()
        for v in ('NÚMERO DO TELEFONE', '5581XXXXXXXX', 'primeiroCampo.visibility', 'LogoWhatsAnimado(this)', 'if (online || arquivosPronto != true) View.GONE else View.VISIBLE'):
            self.assertIn(v,m)
        for v in ('prazoEmDias(hoje, it.expiracao)', 'VENCE HOJE', '1 dia restante', 'dias restantes', 'ultimaDataExibida'):
            self.assertIn(v,p)
        for v in ('SweepGradient', 'SystemClock.uptimeMillis()', 'postInvalidateOnAnimation()', 'R.drawable.ic_whats_wca'):
            self.assertIn(v,logo)
        # A marca agora e' vetorial: nitida em qualquer tamanho.
        self.assertTrue((BASE/'res/drawable/ic_whats_wca.xml').exists())
    def test_logo_startup_avoids_vector_parser_failure(self):
        logo=(BASE/'java/com/wca/independente/LogoWhatsAnimado.kt').read_text()
        self.assertIn('runCatching { context.getDrawable(R.drawable.ic_whats_wca)?.mutate() }', logo)
        self.assertNotIn('requireNotNull(context.getDrawable', logo)
        self.assertNotIn('override fun onVisibilityChanged', logo)
        marca=(BASE/'res/drawable/ic_whats_wca.xml').read_text()
        # Vetor com evenOdd: o vao entre o balao e o fone tem de ficar vazado.
        self.assertIn('android:fillType="evenOdd"', marca)
        self.assertIn('<vector', marca)
    def test_device_information_and_review_flow_are_separate_and_safe(self):
        main=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        info=(BASE/'java/com/wca/independente/InfoAparelho.kt').read_text()
        # 17/12 18:20: o toque no icone do Android abre o bloco COMPLETO direto
        # ("informacoes por completo"); a linha resumo foi embora.
        self.assertNotIn('resumoDoAparelho', info)
        self.assertIn('detalhes.visibility = if (aberto) VISIBLE else GONE', info)
        self.assertIn('fun toggle()', info)
        self.assertIn('setOnClickListener { toggle() }', info)
        review=(BASE/'java/com/wca/independente/Avaliacoes.kt').read_text()
        html=(BASE/'assets/avaliacoes.html').read_text()
        for v in ('overlay.addView(infoAparelho', 'Avaliacoes(this, worker).abrir()'):
            self.assertIn(v,main)
        self.assertIn('Avaliar o aplicativo', (BASE/'assets/menu-wca.html').read_text())
        self.assertNotIn('Avaliar o projeto', (BASE/'assets/menu-wca.html').read_text())
        avHtml=(BASE/'assets/avaliacoes.html').read_text()
        self.assertIn('Avaliações do aplicativo', avHtml)
        self.assertNotIn('projeto', avHtml, '20/12: é aplicativo, não projeto')
        for v in ('INFORMAÇÕES', 'ARMAZENAMENTO', 'Build.SUPPORTED_ABIS', 'StatFs', 'availableProcessors()'):
            self.assertIn(v,info)
        for v in ('vercel-api-wca-reviews.vercel.app/api/reviews', 'blockNetworkLoads = true', 'telefonePrincipal', 'json.optBoolean("success", false)', 'instanceFollowRedirects = false', 'SocketTimeoutException'):
            self.assertIn(v,review)
        for v in ('SEU NÚMERO PRINCIPAL', 'será enviado ao serviço de avaliações', 'PUBLICAR AVALIAÇÃO', 'EXCLUIR', 'EDITAR'):
            self.assertIn(v,html)
        for v in ('SVG_ESTRELA', 'SVG_CORACAO', '<span class="ponto"'):
            self.assertIn(v,html)
        self.assertNotIn('noticia.innerHTML',html)
        self.assertNotIn('msg.innerHTML',html)
        self.assertNotIn('review.innerHTML',html)
        self.assertNotIn('r.text+',html)
        self.assertNotIn('+r.text',html)
        self.assertNotIn('user+',html)
    def test_review_reply_actions_and_pull_to_refresh(self):
        review=(BASE/'java/com/wca/independente/Avaliacoes.kt').read_text()
        html=(BASE/'assets/avaliacoes.html').read_text()
        for v in ('"comment", "edit_reply", "delete_reply"', 'parentReplyId', 'replyId', 'optBoolean("mine")', 'forceDeveloper', '"likedBy"'):
            self.assertIn(v,review)
        for v in ("addEventListener('touchstart'", "addEventListener('touchmove'", "addEventListener('touchend'", 'expandedThreads', 'focusMessage', 'RESPONDER', 'replyCount'):
            self.assertIn(v,html)
        self.assertNotIn('id="reload"',html)
        self.assertNotIn('window.confirm',html)
    def test_cartao_de_instalacao_dados_reais_e_sem_botao_redundante(self):
        src = (BASE / 'java/com/wca/independente/MainActivity.kt').read_text()
        card = (BASE / 'java/com/wca/independente/CartaoEstadoInstalacao.kt').read_text()
        self.assertNotIn('text = "RESUMO"', src)
        self.assertNotIn('text = "VER CONEXÕES"', src)
        # 17/12: as linhas "API WCA"/"CONEXAO PRINCIPAL" viraram o diagrama
        # animado API <-> WhatsApp (status-conexao.html), com os estados REAIS.
        for token in ('GradientDrawable', 'onDetachedFromWindow', 'WebViewEscala.dialog(web)',
                      'state.equals("CONECTADO", true)', 'api.equals("Reiniciando", true)'):
            self.assertIn(token, card)
        html = (BASE / 'assets/status-conexao.html').read_text()
        for token in ('id="na"', 'id="nw"', 'id="ln"', 'window.WCA'):
            self.assertIn(token, html)
        # Nenhum cronometro proprio decide estado (o setTimeout de 1 segundo do
        # HTML apenas espaca a apresentacao dos pontos REAIS da trilha).
        self.assertNotIn('setInterval', html)
        self.assertIn('apiOnlineReported && listaVerificada', src)
        self.assertIn('resumoInstalacao.update(api, state, phone', src)

    def test_refresh_and_real_restart_progress(self):
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        p=(BASE/'java/com/wca/independente/ProgressoReinicio.kt').read_text()
        for v in ('atualizacaoPendente = true', 'if (refreshAfter || atualizacaoPendente)', 'job(refreshAfter = true)', 'listaStatus', 'ApiLocal.listaDispositivos(json)', 'pairingGeneration++; update(true)'):
            self.assertIn(v,c)
        # 17/12 18:50, pedido do usuario: o reinicio nao abre mais o popup
        # "Preparando reinicio..." -- ele corre na tela inicial e o progresso
        # fica no cartao animado ("Reiniciando" via reiniciandoApi).
        for v in ('message.startsWith("API ONLINE")', 'apiOnlineReported && ::conexoes.isInitialized && !conexoes.ocupado()', 'reiniciandoApi = true', 'MenuWca.fechar()'):
            self.assertIn(v,m)
        self.assertNotIn('progressoReinicio', m)
        cfg=(BASE/'java/com/wca/independente/ConfiguracoesApi.kt').read_text()
        html=(BASE/'assets/configuracoes-api.html').read_text()
        self.assertIn('compareAndSet(false, true)',cfg)
        self.assertNotIn('ProgressoReinicio', cfg)
        self.assertIn('if (dialog.isShowing) dialog.dismiss()', cfg)
        self.assertIn('if(saving)return',html)
        self.assertIn('dialog.setCanceledOnTouchOutside(true)',p)
        self.assertNotIn('postDelayed',p)
    def test_avatar_cache_primary_and_installation_summary(self):
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        p=(BASE/'java/com/wca/independente/Premium.kt').read_text()
        c=(BASE/'java/com/wca/independente/Conexoes.kt').read_text()
        r=(BASE/'java/com/wca/independente/RegistroDispositivos.kt').read_text()
        a=(BASE/'java/com/wca/independente/AvatarCache.kt').read_text()
        for v in ('CartaoEstadoInstalacao', 'listaVerificada', 'situacaoResumo', 'avatarWorker', 'imageWorker'):
            self.assertIn(v,m)
        for v in ('mostrarAvatarSalvo', 'AvatarCache.ler', 'photo.drawable == null', 'RegistroDispositivos.principalNaApi', 'avatarEmAndamento'):
            self.assertIn(v,p)
        for v in ('AvatarCache.save', 'AvatarCache.ler', 'removerConfirmados', 'confirmados.add(d)'):
            self.assertIn(v,c)
        for v in ('principalNaApi', 'if (main.isNotBlank())', 'removerConfirmados', 'it.optString("id") !in idsVivos', 'keep.firstOrNull'):
            self.assertIn(v,r)
        self.assertIn('context.filesDir',a)
    def test_qr_is_local_and_has_strict_path(self):
        s=(BASE/'java/com/wca/independente/ApiLocal.kt').read_text()
        self.assertIn('parsed.host in listOf("127.0.0.1", "localhost")',s)
        self.assertIn('scan-qr-[A-Za-z0-9-]+',s)
        self.assertIn('out.size() + n <= 2 * 1024 * 1024',s)
if __name__ == '__main__':unittest.main()
