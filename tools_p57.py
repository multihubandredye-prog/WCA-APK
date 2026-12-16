# -*- coding: utf-8 -*-
"""1.1.124 -- a licenca barra o USO, nao o aplicativo (16/12, 20:55).

Print com o Aplicativo 1.1.123 (a linha ja diz "API OFFLINE — Período de teste expirado. Ative o
Premium para continuar."): "acredito que o problema e' porque ta no modo teste, ja venceu, mas nao
faz o menor sentido -- a api deveria iniciar normalmente, porque como e' que eu vou fazer o cadastro
do meu telefone se a api nao inicia mesmo estando no modo de teste vencido?".

Ele tem razao, e o beco e' fechado em tres pontas:

  1. ApiLocal.iniciar() se recusava a subir o processo com a licenca vencida;
  2. ControleLicenca.aplicar() derrubava o processo que ja estava no ar;
  3. MainActivity.podeInstalarPrimeira() escondia a caixa de cadastro do numero.

E o pedido de Premium e' feito em cima do numero principal -- sem cadastro, sem renovacao. A
licenca passa a valer no ponto onde ela faz sentido: nas chamadas que mexem no WhatsApp
(ApiLocal.exigirLicenca, usada pelos tres requisicao*). Leitura (GET), cadastro e remocao de
aparelho (/devices) continuam liberados, porque sao o caminho de volta para dentro do aplicativo.
"""
import pathlib

RAIZ = pathlib.Path('android-wca/app/src/main/java/com/wca/independente')
API = RAIZ / 'ApiLocal.kt'
LIC = RAIZ / 'ControleLicenca.kt'
SRV = RAIZ / 'ServicoApi.kt'
MAIN = RAIZ / 'MainActivity.kt'
passos = []

# ---------------------------------------------------------------- A. helper + gate por rota
a = API.read_text(encoding='utf-8')
CHECK = '        check(ControleLicenca.motivo(context) == null) { ControleLicenca.motivo(context) ?: "Licença indisponível." }\n'
assert a.count(CHECK) == 3, 'sao 3 checks de licenca esperados, achei %d' % a.count(CHECK)
HELP = '''    /**
     * Rotas de preparo: existem para a pessoa colocar o numero no aplicativo e ver o estado dele.
     *
     * Cadastro do telefone (POST /devices), lista de conexoes, QR e login sao o caminho de volta
     * para dentro do WCA -- o pedido de Premium e' feito em cima do numero principal, entao
     * bloquear isso com a licenca vencida nao e' "negar o uso": e' negar a renovacao. 16/12, 20:55.
     */
    private fun rotaDePreparo(method: String, path: String): Boolean =
        method.equals("GET", ignoreCase = true) || path == "/devices" || path.startsWith("/devices/")

    /** A licenca barra o uso do WhatsApp (enviar, grupo, contato, chamada), nao o aplicativo. */
    private fun exigirLicenca(context: Context, method: String, path: String) {
        if (rotaDePreparo(method, path)) return
        val bloqueio = ControleLicenca.motivo(context)
        check(bloqueio == null) { bloqueio ?: "Licença indisponível." }
    }

    fun requisicao('''
assert a.count('\n    fun requisicao(') == 1, 'assinatura de requisicao unica esperada, achei %d' % a.count('\n    fun requisicao(')
a = a.replace('\n    fun requisicao(', HELP, 1)
a = a.replace(CHECK + '        require(path.startsWith("/")',
              '        exigirLicenca(context, method, path)\n        require(path.startsWith("/")', 1)
# os dois multipart: mandam arquivo, sempre sao uso
for _ in range(2):
    a = a.replace(CHECK + '        require(', '        exigirLicenca(context, "POST", path)\n        require(', 1)
assert CHECK not in a, 'sobrou check de licenca solto no ApiLocal'
passos.append('ApiLocal: exigirLicenca por rota (GET e /devices liberados; uso continua barrado)')

# ---------------------------------------------------------------- B. iniciar() deixa de ser barrado
BLOQUEIO_INICIAR = '''    private fun tentarIniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        val bloqueio = ControleLicenca.motivo(context)
        // A linha inteira e' chave de catalogo nos cinco idiomas: traduzir so' o motivo deixaria
        // "API OFFLINE —" solto em portugues numa tela em ingles.
        if (bloqueio != null) return@synchronized IdiomaWca.t(context, "API OFFLINE — $bloqueio")
        val existing = process
'''
LIBERADO = '''    private fun tentarIniciar(context: Context, report: (String) -> Unit): String = synchronized(lock) {
        // 16/12, 20:55, print do aparelho com o teste vencido: "a api deveria iniciar normalmente,
        // porque como e' que eu vou fazer o cadastro do meu telefone se a api nao inicia?". A
        // licenca nao barra mais o processo -- ela barra o uso, no exigirLicenca(), que e' onde a
        // acao acontece. Subir a API com a licenca vencida e' justamente o que permite a pessoa
        // cadastrar o numero principal e pedir a renovacao.
        val existing = process
'''
if 'val bloqueio = ControleLicenca.motivo(context)' not in a:
    passos.append('ApiLocal.tentarIniciar (ja liberado)')
else:
    assert a.count(BLOQUEIO_INICIAR) == 1, 'o bloco do iniciar mudou'
    a = a.replace(BLOQUEIO_INICIAR, LIBERADO, 1)
    passos.append('ApiLocal.tentarIniciar: a licenca nao impede mais o processo de subir')

# ---------------------------------------------------------------- C. status() volta a falar so' do processo
STATUS_ANTIGO = '''        if (p == null) {
            // 16/12, 20:31, print da tela inicial: "fiz umas vezes instalacao do aplicativo e
            // quando fui tentar instalar tudo de novo nao ta iniciando a api por algum motivo".
            // Era a licenca vencida (11/12/2026) barrando o inicio(), mas isso a tela nao dizia:
            // o relogio da pagina chama status(), que nao sabia de bloqueio e escrevia "ainda nao
            // iniciada pelo aplicativo" por cima do motivo. Um bloqueio que a pessoa tem de
            // resolver tem de continuar escrito enquanto existir -- e' o mesmo texto que o
            // ServicoApi poe na notificacao persistente.
            val bloqueio = runCatching { ControleLicenca.motivo(context) }.getOrNull()
            if (bloqueio != null) return@synchronized IdiomaWca.t(context, "API OFFLINE — $bloqueio")
            // O motivo da ultima tentativa tambem fica na tela: porta em uso, arquivo que nao foi
            // preparado, binario que este Android nao deixa rodar. So' a morte do processo
            // sobrevivia ao toque.
'''
STATUS_NOVO = '''        if (p == null) {
            // 16/12, 20:31 e 20:55, dois prints do mesmo aparelho. O primeiro pedia para a tela
            // dizer por que a API nao subia (ela escrevia "ainda nao iniciada" por cima do motivo);
            // o segundo mostrava o motivo certo -- licenca vencida -- e pedia para a API subir
            // mesmo assim. Subiu: a licenca nao aparece mais aqui, porque nao barra mais nada no
            // processo. O que status() continua obrigado a dizer e' o motivo real da tentativa:
            // porta em uso, arquivo nao preparado, binario que este Android nao deixa rodar.
'''
if 'val bloqueio = runCatching { ControleLicenca.motivo(context) }' not in a:
    passos.append('ApiLocal.status (ja)')
else:
    assert a.count(STATUS_ANTIGO) == 1, 'o bloco do status mudou'
    a = a.replace(STATUS_ANTIGO, STATUS_NOVO, 1)
    passos.append('ApiLocal.status: sem linha de licenca; continua mostrando o motivo da tentativa')
API.write_text(a, encoding='utf-8')

# ---------------------------------------------------------------- D. aplicar() nao derruba mais a API
l = LIC.read_text(encoding='utf-8')
APLICAR = '''    fun aplicar(context: Context): String? {
        val reason = motivo(context) ?: return null
        return if (ApiLocal.pararParaTroca()) reason else "$reason Não foi possível confirmar que a API foi encerrada."
    }
'''
APLICAR_NOVO = '''    /**
     * So' informa o estado da licenca: nao derruba mais a API.
     *
     * 16/12, 20:55. Derrubar o processo deixava a pessoa sem cadastrar o numero principal -- e e'
     * ele que identifica a licença no servidor de assinaturas, entao quem ficava sem renovacao era
     * justamente quem precisava renovar. O bloqueio de uso fica no ApiLocal.exigirLicenca, que e'
     * onde a acao acontece; o processo continuar no ar nao libera nada.
     */
    fun aplicar(context: Context): String? = motivo(context)
'''
if 'fun aplicar(context: Context): String? = motivo(context)' in l:
    passos.append('ControleLicenca.aplicar (ja)')
else:
    assert l.count(APLICAR) == 1, 'o aplicar() mudou de forma'
    LIC.write_text(l.replace(APLICAR, APLICAR_NOVO, 1), encoding='utf-8')
    passos.append('ControleLicenca.aplicar: devolve o motivo sem encerrar a API')

# ---------------------------------------------------------------- E. ServicoApi
s = SRV.read_text(encoding='utf-8')
SERVICO = '''            val bloqueio = ControleLicenca.aplicar(applicationContext)
            if (bloqueio != null) {
                getSystemService(NotificationManager::class.java).notify(3001, notificacao(IdiomaWca.t(applicationContext, bloqueio)))
                return
            }
            var estado = ApiLocal.status(applicationContext)
'''
SERVICO_NOVO = '''            // 16/12, 20:55: licenca vencida nao e' mais motivo para nao monitorar nada. O servico
            // sobe e mantem a API, e o bloqueio aparece so' como aviso -- quem tem a licenca
            // expirada ainda precisa do aplicativo funcionando para cadastrar o numero e renovar.
            val bloqueio = ControleLicenca.aplicar(applicationContext)
            var estado = ApiLocal.status(applicationContext)
'''
if 'var estado = ApiLocal.status(applicationContext)' in s and 'if (bloqueio != null) {' not in s:
    passos.append('ServicoApi (ja)')
else:
    assert s.count(SERVICO) == 1, 'o laco do servico mudou'
    s = s.replace(SERVICO, SERVICO_NOVO, 1)
    TEXTO_ANTIGO = '''            val texto = when {
                estado.startsWith("API ONLINE") -> "API online. Toque para abrir o WCA."
'''
    TEXTO_NOVO = '''            val texto = when {
                // A API esta no ar e mesmo assim nada sai: a notificacao tem de dizer isso, ou o
                // "API online" vira a mentira que a tela virou no print de 20:31.
                estado.startsWith("API ONLINE") && bloqueio != null -> "API online; renove a licença para enviar."
                estado.startsWith("API ONLINE") -> "API online. Toque para abrir o WCA."
'''
    assert s.count(TEXTO_ANTIGO) == 1, 'as frases da notificacao mudaram'
    s = s.replace(TEXTO_ANTIGO, TEXTO_NOVO, 1)
    NOTIFY = 'getSystemService(NotificationManager::class.java).notify(3001, notificacao(texto))'
    assert s.count(NOTIFY) == 1, 'o notify final mudou'
    s = s.replace(NOTIFY, 'getSystemService(NotificationManager::class.java).notify(3001, notificacao(IdiomaWca.t(applicationContext, texto)))', 1)
    SRV.write_text(s, encoding='utf-8')
    passos.append('ServicoApi: monitora com a licenca vencida e avisa "renove para enviar" no idioma da pessoa')

# ---------------------------------------------------------------- F. MainActivity
m = MAIN.read_text(encoding='utf-8')
PRIMEIRA = '''    private fun podeInstalarPrimeira(): Boolean = apiOnlineReported && primeiraListaVazia && todasPermissoes() &&
        !RegistroDispositivos.temRegistros(applicationContext) &&
        (installed("com.whatsapp") || installed("com.whatsapp.w4b")) && ControleLicenca.motivo(applicationContext) == null
'''
PRIMEIRA_NOVA = '''    // 16/12, 20:55: a caixa de cadastro do telefone nao pode depender da licenca. O pedido de
    // Premium e' identificado pelo numero principal -- esconder o cadastro com o teste vencido e'
    // trancar a unica porta de saida. Quem esta sem licenca valida cadastra, conecta e ve as
    // conexoes; o que falha e' o que mexe no WhatsApp, e falha com o motivo escrito na tela.
    private fun podeInstalarPrimeira(): Boolean = apiOnlineReported && primeiraListaVazia && todasPermissoes() &&
        !RegistroDispositivos.temRegistros(applicationContext) &&
        (installed("com.whatsapp") || installed("com.whatsapp.w4b"))
'''
if 'w4b")) && ControleLicenca.motivo(applicationContext) == null' in m:
    assert m.count(PRIMEIRA) == 1, 'a condicao de primeira instalacao mudou'
    m = m.replace(PRIMEIRA, PRIMEIRA_NOVA, 1)
    passos.append('MainActivity.podeInstalarPrimeira: cadastro liberado sem licenca valida')
else:
    passos.append('MainActivity.podeInstalarPrimeira (ja)')
INDISP = 'conexoes.exibirIndisponivel(ControleLicenca.motivo(applicationContext))'
if INDISP in m:
    m = m.replace(INDISP,
                  'conexoes.exibirIndisponivel(null) // a licenca nao derruba mais a API (16/12, 20:55): nao ha motivo a culpar aqui', 1)
    passos.append('MainActivity: aba CONEXOES nao aponta mais para a licenca quando a API cai')
MAIN.write_text(m, encoding='utf-8')

print('%d passos:' % len(passos))
for x in passos:
    print('  -', x)
