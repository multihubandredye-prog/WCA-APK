# WCA independente — migração em andamento

**Estado: protótipo de desenvolvimento (`1.0-dev8`).** Prepara e verifica arquivos da API e tenta iniciá-la experimentalmente via linker64; a execução depende do Android e ainda não foi validada em aparelho real; não substitui o Tasker, não recebe mensagens, não abre cenas, não oferece automações e não migra sessões. Não é uma release 1.0 nem deve ser usado em produção.

Este projeto Android é independente dos XMLs e dos HTMLs existentes, que permanecem intocados. `INVENTARIO.md` é gerado pelo script `tools/inventario.py`. A análise automática é inicial: os códigos de ações/eventos, HTMLs embutidos no XML, dependências externas e fluxos precisam de leitura e testes manuais antes de declarar paridade.

## Primeira entrega técnica

- Projeto Kotlin/Gradle separado, ícone WebP reduzido e tela nativa avisando o estado de desenvolvimento.
- Etapa inicial opcional: detecta WhatsApp e Business por nome de pacote, encontra a última release estável CORE/FULL com ambos os binários e seus SHA-256, baixa e valida cópias para o diretório privado. Informa se os arquivos estão preparados; após a preparação, tenta iniciar a API local de forma experimental. Não copia, toca ou substitui arquivos do Tasker.
- Download exige arm64-v8a, rede, HTTPS GitHub e SHA-256 fornecido pela release; bloqueia redirecionamentos fora dos hosts permitidos, limita tamanho e não substitui pacotes previamente guardados.
- Inventário reproduzível das tarefas, perfis, cenas e chamadas explícitas da ponte nas versões atuais dos HTMLs.
- Workflow manual que compila um **artefato de desenvolvimento**, sem tag nem publicação em Releases. A pré-release é assinada por chave persistente obtida de secrets do GitHub; a migração da prévia anterior de debug pode exigir desinstalação uma única vez.
- Referência analisada: NOTAS-GL usa WebView com uma ponte assíncrona JavaScript/Kotlin e prepara assets sem editar HTML original. O WCA tem desafios adicionais (API Go/FFmpeg, serviço de longa duração, webhook, receiver, armazenamento e permissões). O modelo não foi copiado como se já resolvesse esses pontos.

## Compilação local

Requer JDK 17, SDK Android 35 e acesso às dependências. Em `android-wca/` execute `./gradlew assembleDebug`. O resultado é um APK de desenvolvimento em `app/build/outputs/apk/debug/`. Testes do inventário: `python3 -m unittest discover -s android-wca/tools -p 'test_*.py'` na raiz do repositório. Nunca use a chave do NOTAS-GL. A chave própria do WCA é fornecida por `WCA_APK_KEYSTORE_PATH`, `WCA_APK_STORE_PASSWORD`, `WCA_APK_KEY_ALIAS` e `WCA_APK_KEY_PASSWORD`; ela e suas senhas precisam de backup seguro fora do repositório. Build release sem chave configurada não constitui APK instalável assinado.

## Plano de migração e bloqueios

1. **Inventário minucioso:** mapear cada ação das 12 tarefas e os eventos, caminhos, variáveis, intents, plugins, HTTP, arquivos e HTMLs embutidos. Resolver diferenças entre XML e cena publicada; o relatório atual só fornece contagens e indicações.
2. **Runtime da API:** estudar build ARM64 existente, empacotamento/executabilidade Android, Go/CGO/SQLite, FFmpeg e inicialização. O workflow atual fixa FFmpeg em `/data/data/net.dinglisch.android.taskerm/files/WCA`; outro app não pode acessar essa pasta privada. Eliminar suposições sobre o UID e caminhos do Tasker no código e nos assets gerados, sem modificar os originais.
3. **WebView e ponte:** portar chamadas identificadas por tela, com resultados e erros compatíveis. Não expor shell irrestrito ou métodos privilegiados a conteúdo remoto; restringir origem, navegação, entrada, diretórios e permissões. Não habilitar ponte até validar esse desenho. Testar callbacks, timeouts e todos os formatos de retorno.
4. **Eventos e receiver:** reproduzir contrato do webhook HTTP do Tasker (incluindo método, porta, multipart, respostas e tratamento das requisições) e a tarefa receiver. Identificar autenticação, acesso local/remoto e compatibilidade com consumidores existentes.
5. **Automações equivalentes aos perfis:** criar chave persistente de habilitação **por automação**, desligada/ativa com estado refletindo o serviço real; reconciliar agendamentos ao mudar, reiniciar aparelho ou atualizar o app. Não apresentar controles falsos. Investigar tempo e condições originais; WorkManager não garante intervalos exatos, portanto escolher mecanismo e explicar limitações por caso.
6. **Tarefas de envio:** projetar armazenamento, execução e edição nativos, horários, fuso, reinicialização e regras de repetição. Exportar tarefas para o Tasker é funcionalidade separada e requer Tasker; automações internas não dependem dele.
7. **Dados:** definir novo armazenamento privado e importação opcional mediante consentimento e backup. Não tocar em banco/sessões existentes nem assumir acesso à pasta privada do Tasker.
8. **Releases:** workflow próprio, nome/versão APK independentes e assinatura protegida por secrets. O workflow atual de WCA dispara em **qualquer tag**, logo isolar com filtros para que `apk-v*` não acione a release Go/Tasker por engano. Não mudar o fluxo existente até planejar/testar e não publicar versão 1.0 antes de validar a paridade.
9. **Validação real:** matriz Android e fabricantes, permissões, modo offline, inicialização/reinício, energia, segurança, recuperação, conversões de mídia, WhatsApp, chamadas, API e sessões. Não parear nem alterar dados de usuários reais sem autorização específica.

## Mapa preliminar das automações

| Perfil do XML | Possível equivalente | Estado |
|---|---|---|
| 001-RECEBER_DADOS | Servidor/receiver de eventos | Pendente; contrato a identificar |
| 002-SYNC_ARQUIVOS_E_ICONES_UPTASKER | Sincronização periódica de recursos | Pendente; dependência UpTasker a investigar |
| 003-TIMER_MONITOR_API | Monitoramento e recuperação da API | Pendente; intervalo e limites do Android a verificar |
| 004-REINICIA_API_BOOT | Inicialização após boot | Pendente; permissão e restrições de execução a validar |
| 005-UPDATE_MONITOR | Verificação de atualizações | Pendente; periodicidade real a confirmar |
| 006-CENTRAL_DISPAROS | Disparos/agendamentos | Pendente; tipo do evento e garantias de execução a investigar |

Esses nomes são orientações de levantamento, não afirmam que a equivalência já foi feita. Os controles só devem ser habilitados quando estiverem ligados a operações reais.

## Execução experimental da API (dev4)

Após a preparação, ou pelo botão de tentativa, o app executa o binário verificado com `/system/bin/linker64` e diretório de trabalho privado `files/wca-runtime` (diferente de `files/wca-core`, que guarda os binários). A porta é 3000 em `127.0.0.1`, com credencial Basic aleatória privada; a interface só mostra online ao verificar uma requisição autorizada bem-sucedida e outra não autorizada rejeitada. Se a porta já estiver ocupada, não inicia nem interfere com outro processo. Se a inicialização não confirmar a autenticação, o app encerra a própria tentativa. A conta do Tasker não é acessada nem há importação de dados.

**Limitações:** Android pode negar a execução de binário baixado e o processo pode terminar ao fechar ou pelo sistema. Ainda não há serviço em primeiro plano, restauração após boot, FFmpeg no caminho adequado, receiver, conexão WhatsApp ou equivalência com o Tasker. Executar binários baixados e a autenticação real ainda precisam ser testados no Android do usuário; não realizar pareamento nem testar com sessões reais sem autorização.

## Ajustes de permissões (dev5)

A tela mostra atalhos individuais apenas para ajustes ainda pendentes: notificações e otimização de bateria. A notificação de resposta da API é pontual e seu texto orienta conferir o estado atual; não é um serviço permanente. Android 13+ solicita POST_NOTIFICATIONS ao usuário; se o pedido estiver bloqueado ou o canal desligado, abre as configurações. A exceção de bateria é opcional, pedida pelo diálogo do sistema, pode aumentar o consumo e não garante que o processo sobreviva. O acesso à internet é permissão normal já concedida pelo Android. Dados privados não exigem acesso amplo a arquivos, então não se solicita tal permissão. O serviço de acessibilidade está declarado e limitado a eventos do WhatsApp comum e Business; nesta versão ele não lê a tela nem executa cliques. Seu atalho aparece apenas enquanto estiver desativado, após esclarecimento ao usuário. A automação de pareamento ainda não foi implementada. A tela reavalia ao retornar das configurações.

Ícone: recursos PNG em múltiplas densidades e ícone adaptativo, para maior compatibilidade com launchers e leitores de arquivos APK; alguns gerenciadores externos ainda podem exibir ícone genérico.

## Configuração e conexões (dev8)

A configuração padrão solicitada fica em `files/wca-runtime/.env`, gerada apenas quando não existir; o arquivo existente nunca é substituído. Ela inclui a opção experimental de armazenamento de chaves e URI em memória, que pode afetar a persistência; não garantimos segurança de sessão sem testes. O serviço deve ser reiniciado pelo usuário para ler a configuração. A API é limitada a 127.0.0.1 por escolha do usuário e aceita as credenciais especificadas no `.env` além da credencial interna privada, para permitir integrações locais do Tasker. Credenciais de exemplo são conhecidas; outros aplicativos no mesmo aparelho podem tentar acessá-la. O webhook aponta para o Tasker, mas o receiver nativo ainda não existe.

Conexões são consultadas em `/devices`; criar dispositivo e solicitar código ou QR só ocorre após confirmação explícita. A prévia não apaga sessões e não inicia pareamento em um dispositivo com JID salvo. O código é inserido manualmente no WhatsApp; a execução de cliques por acessibilidade ainda não foi portada. QR é aceito apenas da rota local esperada. Uma resposta da API não garante conexão; é preciso confirmar no WhatsApp e verificar o estado. Nenhuma conexão real foi testada na implementação.

## Envio avulso e retomada de progresso (dev162)

A aba de envio avulso passou a ficar recolhida: o cabeçalho mostra, em uma linha, a pausa entre destinatários e a pausa entre tarefas, e os campos de ajuste só aparecem ao abrir. Nada de ajuste sumiu, apenas deixou de ocupar meia tela o tempo todo.

O progresso deixou de se perder ao fechar a aba ou trocar de tela. Cada chamada que a janela recebia (`consultaProgresso`, `envioProgresso`, `envioOperacao`, `envioFase`) também é registrada em `AlmoxarifadoProgresso`, que guarda no máximo 1500 chamadas e o modo em curso (consulta ou envio). Ao reabrir, a tela pede o roteiro pela ponte `retomarProgresso` e o JavaScript reaplica as chamadas na ordem: as linhas voltam com o mesmo estado — "Salvo", "Consultando…", "Enviando…" — e o resumo passa a contar a partir do ponto atingido, em vez de recomeçar em 0%.

Limites conhecidos: o roteiro fica em memória, então encerrar o app (`encerrar()`, que destrói a WebView) zera a retomada; a janela reabre só dentro da mesma execução. Contatos e grupos que já apareceram na lista continuam aparecendo; o que é reexecutado é apenas o desenho da janela, nunca a operação em si, de modo que nada é enviado duas vezes.

As linhas do progresso também deixaram de mostrar texto cru: a interpolação em Kotlin passou a usar `${p[1]} · ${p[2]}` no lugar de `$p[1] · $p[2]`, que imprimia a lista inteira do evento seguida de "[1]". E o envio de consulta — inclusive o de avatar por contatos e grupos, que não tem destinatário comum — passou a ser gravado em TAREFAS SALVAS, com a mesma regra de "sem destinatário" usada pela pausa das tarefas.

## Criar grupo e tornar administradores (dev163)

Duas tarefas novas na aba ENVIOS, sem gatilho: só aparecem ali (o editor de perfis não as mostra) e rodam no disparo manual, como a consulta de avatar.

**Criar grupo** pede o nome (até 100 caracteres) e os participantes (1 a 50). Cada linha de participante tem um botão pequeno que alterna **ADM / NÃO ADM**; o primeiro participante entra como administrador por padrão e os demais não. Tocar no botão muda só aquela linha, e é possível deixar todos sem administrador — o Android aceita zero marcações. O Android recebe o nome em `conteudo`, os participantes em `alvos` (sem `@s.whatsapp.net`; `@lid` é preservado inteiro) e quem administra em `opcoes`, no formato `ADMIN:<jid>`, que precisa apontar para alguém da própria lista.

**Tornar administradores** vale tanto para um grupo recém-criado quanto para um grupo que já existe: escolhe-se o grupo (a lista vem da conta, na aba de grupos) e os participantes, um por um, pela lista de contatos ou digitando o número. Como todos os escolhidos são promovidos, a tela só mostra a marca ADM em cada linha — não há o que alternar. O Android recebe o grupo em `alvos[0]` (`...@g.us`) e as pessoas em `alvos[1..]`, até 50.

Nenhuma das duas consome a lista "Quem vai receber" nem entra na pausa de envio (`semDestinatario` inclui as duas) e nenhuma publica no status, mesmo sendo tarefas de consulta: `noStatus()` devolve falso para os dois tipos. A chamada é uma só por tarefa — `POST /group` com `title` + `participants` devolve `results.group_id`; a promoção usa `POST /group/participants/promote` com `group_id` + `participants`. Se o grupo nascer e a promoção falhar, o resultado mostra o JID do grupo e um aviso com o motivo, em vez de esconder o grupo criado.

O botão **VER PROGRESSO** saiu da aba: a janela se reabre sozinha ao voltar para a tela, e o botão era um terceiro caminho para a mesma coisa. A retomada continua pela ponte `retomarProgresso`, e `reabrirProgresso()` deixou de existir no JavaScript.

Testes: `tools/test_criar_grupo_e_admins.py` (fonte Java/Kotlin, tela, idiomas) e `tools/test_criar_grupo_dom.cjs` (fluxo real em jsdom: nome, toggle ADM, envio e promoção).

## Menção fantasma, carrossel e cartão Pix com titular (1.1.01)

Três tarefas do export do Tasker (`id_3129.prj.xml`, tasks 061, 062 e 063) entraram no app. As duas primeiras são tipos novos; o cartão Pix já existia desde a 1.0.9x e só ganhou dois campos.

**Menção fantasma (061).** Envia a mensagem normal e notifica quem foi marcado sem que o `@número` apareça no texto. Na API é `POST /send/message` com o array `mentions`: `["@everyone"]` para o grupo inteiro (a API expande para todos os participantes) ou um telefone em formato internacional por alvo. Funciona em grupo; em conversa individual a mensagem sai, mas a menção não tem efeito. Sem nenhum alvo a tarefa não é salva — não existe "menção vazia".

**Carrossel de imagens (063).** `POST /send/carousel` com corpo (até 1024), 2 a 10 imagens, um título por cartão (até 60) e um rótulo de botão único (até 20, o mesmo limite de `MaxButtonTitleLength`). A API aceita duas formas: JSON com `image_paths` (só caminhos absolutos do celular, abertos sob `/storage/emulated/0`) ou multipart com os arquivos no campo `images`. Não existe download de link nessa rota. Como as imagens do app ficam no armazenamento privado, o envio da galeria usa multipart (`ApiLocal.requisicaoMultipartVarios`); caminho absoluto segue em JSON e precisa existir no aparelho. Não se mistura origem: ou todas da galeria (e aí o título de cada cartão é obrigatório, porque o token não tem nome de arquivo) ou todas por caminho do celular.

**Cartão Pix (062).** Continua exigindo imagem e chave (até 200): o `conteudo` é a chave, que é o que o botão "Copiar chave Pix" copia. O que mudou foi o texto do cartão: nome do titular (até 60) e tipo da chave (CPF, CNPJ, e-mail, telefone, chave aleatória — até 40). Quando a mensagem que acompanha está vazia, o corpo vira `Titular · Tipo`; nada disso entra na chave copiada.

As três passam pelas mesmas camadas das outras tarefas: `MotorFluxo` (validação pura), `ExecucaoTarefas` (aba avulsa), `ArmazenamentoFluxos` (rascunho), `LeitorFluxos` (releitura do JSON salvo — sem os helpers `lerMencoes`/`lerCarrosselTitulos`/`lerPix` o perfil reaberto perdia os campos), `DespachanteFluxos` (rota e corpo) e `ExecutorAvulso`.

Testes: `tools/test_tarefas_referencia.py` (contrato das três nas quatro camadas, nas duas abas, no guia e nos cinco idiomas). O núcleo Java foi compilado com `javac` na máquina de desenvolvimento e exercitado com um probe que confere os aceites e as recusas (menção sem alvo, carrossel com 1 ou 11 imagens, mistura de origens, Pix sem imagem).
