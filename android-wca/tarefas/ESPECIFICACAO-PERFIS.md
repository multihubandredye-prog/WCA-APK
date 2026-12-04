# Perfis e tarefas — proposta em andamento

## Modelo solicitado
Um perfil pode ser ativado/desativado e conter condições combinadas, incluindo evento de mensagem, conta, origem (usuários e/ou grupos escolhidos), dias, intervalo horário ou execução em horário marcado. Uma tarefa contém ações; o atendimento com etapas é opcional. As ações de envio devem definir o destinatário: conversa do evento ou lista explícita de usuários/grupos. Para execução sem evento, usar apenas destinatários explícitos. Identificadores e dados internos anteriores devem continuar compatíveis.

## Primeiras duas ações inspiradas no arquivo id_3129.prj.xml
1. Enviar texto para usuário: conta, destinatários internacionais ou LID explicitamente indicado, mensagem, encaminhada, duração das mensagens temporárias, digitação e duração da digitação (1–30 segundos).
2. Enviar texto para grupo: conta, um ou mais JIDs de grupo, mensagem e as mesmas opções de encaminhamento, duração e digitação.

A API /send/text tem os campos phone, message, is_forwarded, duration e reply_message_id. Conferir endpoints e semântica de digitação, LID e duração antes da implementação: não prometer suporte sem teste. Em respostas ao evento, usar o identificador correto do chat; não inferir que todo identificador é um número telefônico.

## Segurança e entrega
A alteração local ainda é incompleta. Não publicar nem ativar envios próprios sem proteção confiável contra ecos e concorrência, inclusive entre o envio e a persistência de seu identificador. Agendamentos devem considerar timezone, reboot, force-stop, permissões, duplicidade, execução tardia e estado da API. Não remover funcionalidades anteriores nem alterar applicationId. Testar migração de dados, motor, agendamento, interface, traduções e build; operação real no WhatsApp requer validação em aparelho.

A cópia local contém alterações não commitadas e o ponteiro .git aponta a cache não persistida; recuperar o histórico e revisar a integridade dos arquivos antes de commit ou publicação. Os caches de SDK/JDK/Gradle também podem precisar ser restaurados. Não apagar dados ou sessões do aplicativo.

## Progresso local (reformulação ainda não lançada)
- Histórico recuperado de efd7dfa, sem modificar a branch remota. O código de trabalho continua não publicado.
- Editor usa perfil, permite excluir a última etapa e criar outra, e acrescenta filtro por lista de JIDs de conversa e faixa/dias. Esse filtro ainda não seleciona individualmente o autor dentro de um grupo.
- Tarefas de texto já têm parâmetros no editor e estão ligadas ao envio, incluindo destinatários explícitos, encaminhamento, duração e digitação. Envio para múltiplos destinatários e eco de cada destino foram testados com transporte simulado, não no WhatsApp real.
- Há reservas persistidas antes de cada envio e confirmação por ID após sucesso. Uma falha incerta mantém a reserva, bloqueando gatilhos próprios no destino; ainda falta uma interface segura de diagnóstico e recuperação e revisão de concorrência com outros emissores do app. Banco migra da versão 1 para 3 sem perder sessões/eventos em teste local.
- Horário marcado: o rascunho aceita dia/hora e exige destinatários explícitos, e há cálculo semanal testado incluindo mudanças de fuso. O agendador Android, permissões, reinício e execução ainda não foram implementados; a ativação desse tipo é bloqueada.
- A execução do módulo em desenvolvimento está globalmente suspensa; não confundir com a dev47 já publicada, cujo comportamento permanece inalterado.
- Nesta etapa passaram 73 testes Python (inclui Java puro e parser), testes DOM do editor, idiomas, receiver e caixa postal, compilação Android assembleDebug e 11 testes Robolectric. Não houve testes em aparelho ou no WhatsApp.
- Antes de liberar: concluir agendador Android, permissões, retomada, política de atraso/duplicidade; diagnóstico de reservas e proteção de ecos em todas as origens; ampliar condições e UI de tarefa/atendimento opcional; revisar traduções, segurança, reexecutar testes e validar em aparelho. Não distribuir o APK de depuração com execução suspensa como versão final.

## Prévia dev48 entregue para testes iniciais
- Versão 1.0-dev48-preview, applicationId preservado e assinatura verificada igual à dev47. Arquivo local: `/home/user/WCA-1.0-dev48-preview.apk`.
- SHA-256: `14ebfb0162d2669035902a47d1f2865ca2e8293b7aca1ed6ec72380f8a53a360`.
- Diferentemente do estado anterior descrito acima, a execução de perfis por mensagens recebidas está disponível, mas começa globalmente pausada; o usuário precisa liberar explicitamente e confirmar, além de ativar o perfil. A decisão permanece salva no aparelho. Perfis antigos ativos não executam enquanto a chave global estiver pausada.
- Por segurança, mensagens enviadas pela própria conta são ignoradas, mesmo que um perfil antigo tenha a opção ativada. Os alarmes de horário marcado continuam indisponíveis e perfis de horário não podem ser ativados. Apenas a restrição por dias e faixa está implementada.
- Build assinado local `testDebugUnitTest assembleRelease`: sucesso; 12 testes Robolectric, 73 Python e DOM editor, idiomas, receiver e caixa postal. Sem teste real em aparelho; o aplicativo usa a API/núcleo existente. Não publicado no GitHub nesta etapa.
- Pendências: alarme Android e recuperação; reativar mensagens próprias apenas após revisão de proteção para todos emissores e teste em aparelho; diagnóstico e recuperação segura de reservas; apresentação mais direta de tarefas versus atendimento opcional; validação de mídias e enquetes reais e revisão humana das traduções.

## Prévia dev49 — ajustes solicitados após teste no aparelho
- Lista compacta com seletor de cada perfil; confirmação para ativar, edição e exclusão preservadas. A confirmação WebView foi trocada por diálogo nativo, mas a causa exata da falha no aparelho ainda precisa ser confirmada com novo teste.
- Voltar e fechar durante a edição retornam à lista (com confirmação para descartar), em vez de encerrar imediatamente Tarefas. Tarefas e Recebimentos foram trocadas de posição.
- Só as duas ações de texto (usuário e grupo) podem ser adicionadas. Ações antigas de outros tipos continuam preservadas para evitar perda de dados. As duas novas distinguem o tipo da conversa de destino, inclusive quando usam a conversa que acionou o perfil.
- Espaçamentos e tamanho da interface foram reduzidos; precisam de verificação no aparelho. Um nome antigo como “Novo fluxo” é conteúdo salvo e não foi renomeado automaticamente.
- Assinatura e applicationId conferem com a dev48; APK `/home/user/WCA-1.0-dev49-preview.apk`, SHA-256 `b0ba9c9fbc66cad67d5a73ddc559a4abbdc1a143bbb239aeb899f7c7bc220a01`. Build release assinado e 12 Robolectric passaram, além de 73 testes Python e testes DOM. Sem testes novos no aparelho ou WhatsApp real.
- Permanecem indisponíveis o gatilho por mensagens próprias e a execução em horário marcado; continua a opção de pausa global e a exigência de ativar cada perfil.

## Prévia dev50 — aba integrada e seleção de contatos
- Tarefas agora é exibida dentro da tela principal, não em diálogo separado. Recebimentos permanece como antes. Voltar da edição retorna à lista; a rolagem aninhada deve ser verificada no dispositivo.
- Busca de contatos `GET /user/my/contacts?filter=chatted` e grupos `GET /user/my/groups` via conta escolhida e API local. O seletor tem abas, pesquisa, atualização, seleção múltipla, contagem, mantém seleção em falha e não exige digitar JIDs. Contatos/grupos retornados são validados; LID não é associado a telefone por suposição. Dependem da lista que a API retorna e da conta estar conectada.
- Gatilhos explicam “todas as conversas” versus “somente selecionadas”; a segunda opção exige ao menos uma seleção para não ampliar o perfil silenciosamente. As tarefas de texto aceitam a conversa do gatilho ou destinatários selecionados. Atendimento com etapas é opcional para perfis novos; dados legados continuam suportados.
- APK assinado local `/home/user/WCA-1.0-dev50-preview.apk`, versão 50, mesmo certificado da dev49; SHA-256 `686e8e2058955309a0579ca92feab429af7e7a023b57c9fcbd46e5142b6b5dfc`. Build release, 14 Robolectric, 74 testes Python e testes DOM passaram. Sem teste no aparelho ou API/WhatsApp real; não foi publicado no GitHub.
- Pendentes: agendamento exato e retomada, mensagens enviadas pelo próprio usuário com proteção abrangente, teste de identificadores LID e de sessão real, ajustes que surgirem da validação no aparelho.

### Prévia dev52
- A execução de respostas não tem mais uma autorização geral separada: perfis textuais ativos podem executar ao receber eventos válidos; a preferência antiga de pausa de respostas não é consultada. Novos perfis continuam inativos por padrão. O estado geral de pausa da API/WCA permanece respeitado.
- A opção **Marcar mensagem como encaminhada** aparece em cada tarefa de texto para usuário e para grupo, é armazenada por ação e enviada como `is_forwarded` à API.
- Antes do envio, inclusive após a espera de digitação, o perfil é novamente verificado quanto à ativação e revisão. O resultado real em WhatsApp continua dependendo de teste em aparelho.

### Prévia dev53 — horário e lista de perfis
- Lista de perfis em modal; editor continua em modal separado. Seletor de contas apresenta a principal conectada por padrão para perfil novo e avatares já existentes no cache; mudança de conta avisa antes de remover seleções dependentes.
- Gatilho de horário: execução única por data/hora ou recorrente nos dias da semana, com destinatários explícitos nas tarefas. No modo semanal é possível repetir a cada 1 a 720 minutos dentro de uma janela (início no horário marcado, término depois do início); sem repetição o envio ocorre uma vez ao dia. AlarmManager requer permissão de alarmes exatos no Android compatível. Eventos atrasados mais de cinco minutos são ignorados; reinício ou alteração de fuso/relógio replanejam ocorrências futuras, sem recuperar envios perdidos. Após força-parada pelo sistema/usuário não há garantia até reabrir o aplicativo.
- Antes dos envios a ocorrência é reservada em banco (migração para v4) para impedir repetição do mesmo perfil/revisão/instante; interrupção ou erro pode deixar a ocorrência bloqueada sem reenvio. Exige API ativa, conta conectada e perfil ativo. Serviço em primeiro plano é usado durante a execução. Os perfis ativos podem enviar mensagens reais.
- Testes automatizados verificam cálculos de datas, gravação e migração do banco, replanejamento e execução com transporte simulado. Precisam de teste em aparelho real, inclusive permissões, economia de bateria, reinício e WhatsApp.

### Prévia dev54 — editor e mensagens próprias
- As contas aparecem no editor em lista rolável compacta, com seleção principal padrão, sem substituir explicitamente uma conta já salva. Avatar usa o cache local quando disponível.
- As opções de atendimento, repetição, faixa e mensagens próprias possuem ajuda contextual; dias aparecem agrupados. Removido da interface o comando global de reinício de atendimentos; dados de sessões não são apagados.
- Mensagens próprias são opt-in por perfil, com confirmação. Identificadores de envios WCA são bloqueados por conta mesmo se o JID do eco variar; reservas sem confirmação bloqueiam o processamento de mensagens próprias da conta para evitar ciclos. Esse mecanismo não comprova proteção contra automações externas ou ecos cuja identidade não venha da API. Testar com cautela em aparelho real.

### Prévia dev55 — ajustes do editor
- As caixas de seleção usam círculos e cores coerentes com os eventos das configurações da API. A ajuda é reposicionada para permanecer na área visível, e o seletor de tarefa mantém retorno pelo botão Voltar do Android.
- A atualização de contas fica num ícone acessível no cabeçalho da lista.
- Nomes de perfis novos não podem repetir nomes já existentes, independentemente de maiúsculas, espaços excedentes ou normalização Unicode. Perfis antigos duplicados continuam carregáveis; o usuário pode renomeá-los, sem criar novas duplicações.

### Prévia dev56 — correção de compatibilidade e editor
- Removida a flag de regex incompatível com o mecanismo ICU de alguns Androids. A comparação de nomes usa normalização Unicode e processamento de espaços sem essa expressão; preserva e permite excluir ou renomear duplicatas legadas.
- A lista de contas fica no topo do editor no lugar do aviso; o ícone de atualização tem proporções menores. O botão Salvar perfil fica centralizado no rodapé fixo do editor, com espaço para mensagens de validação. A navegação de retorno continua pelo botão do Android ou fechamento do modal.

### Prévia dev57 — seleção de contatos e grupos
- O seletor de origens ou destinatários usa abas de contatos e grupos, com listas roláveis limitadas visualmente a cerca de dez linhas e carregamento progressivo dos itens filtrados. O botão Concluir permanece fixo; o Voltar do Android descarta alterações ainda não concluídas.
- As abas incompatíveis com o tipo de conversa ou tarefa são mostradas desabilitadas, sem inventar destinatários nem mudar o tipo escolhido. As seleções são preservadas entre abas, pesquisas, atualizações de catálogo e falhas.

### Prévia dev58 — apresentação e boas-vindas
- Tarefas são recolhíveis individualmente; a recém-criada abre para edição. Os cartões de perfis foram compactados, o marcador textual de conta principal foi retirado e as ajudas fecham ao tocar fora.
- Gatilhos incluem texto específico, qualquer mensagem reconhecida, boas-vindas e horário. Boas-vindas usa, por padrão, 24 horas sem mensagens observadas naquela conta e conversa, configuráveis entre 1 e 720 horas. A atividade inclui mensagens próprias e os tipos de mensagem reconhecidos. O histórico começa com a instalação/atualização e só registra eventos recebidos enquanto a API está ativa; não é uma consulta ao histórico do WhatsApp. Atividade perdida por desconexão ou eventos não reconhecidos pode não ser considerada. LID e JID alternativos podem ser contados separadamente.

### Prévia dev59 — edição de perfil e lixeiras
- Uma sessão que estava apenas aguardando resposta é descartada quando seu perfil foi alterado ou desativado; a próxima mensagem é avaliada contra os perfis atuais. A restrição de boas-vindas não se aplica ao novo gatilho de texto. Sessões de resultado incerto ou bloqueadas continuam bloqueadas, sem reenvio automático.
- O botão de remover etapa fica alinhado ao título e, assim como remover opção, usa lixeira com nome acessível e dimensões compactas. Excluir etapa ainda pede confirmação.

### Prévia dev60 — JSON original em Recebimentos
- Novos eventos autenticados mantêm uma cópia privada do corpo original recebido, separada do histórico exibido e limitada aos mesmos últimos 50 registros. O botão em cada evento copia o corpo completo, que pode conter dados sensíveis; o Android pode limitar o tamanho da área de transferência. Eventos antigos não podem recuperar dados omitidos antes desta versão. Limpar o histórico também remove os originais.
- Conversas de grupo são identificadas como “JID do grupo”, mantendo o remetente separado. A mudança é apenas de exibição, sem alterar identificadores ou regras de execução.

### Prévia dev61 — diagnóstico de eventos
- Novos registros em Recebimentos mostram, em Ver informações, o resultado da avaliação do perfil (por exemplo, proteção de eco, reserva não confirmada na conta, conversa bloqueada, conflito, ausência de perfil, confirmação pela API ou falha). O diagnóstico é um código local, não contém texto ou detalhes da exceção e não altera o JSON original. Eventos anteriores não têm esse diagnóstico; registros são limitados ao histórico existente.
- O diagnóstico é informativo, não libera bloqueios nem repete envios. Confirmação pela API não garante entrega ou leitura. Falhas parciais, processos interrompidos, problemas de armazenamento e eventos removidos podem impedir ou deixar o diagnóstico pendente.

### Prévia dev62 — perfis e novas mensagens
- Uma sessão antiga marcada BLOQUEADO não impede um novo evento: ela é descartada antes da avaliação, sem reproduzir eventos passados. As respostas do WCA já confirmadas continuam suprimidas por ID e reservas de envio sem confirmação continuam preservadas para reduzir risco de ciclos e duplicações; essas reservas podem impedir mensagens próprias até resolução segura. Isso é uma limitação conhecida em relação ao pedido de não haver bloqueios.
- Alternar a ativação não exige confirmação nem exibe “Perfil salvo”; sair do editor apresenta Salvar e sair, Descartar e Cancelar. A aba e o modal de lista são chamados Perfis; abas receberam separação e bordas e molduras de Recebimentos e Perfis cantos arredondados e largura próxima da tela.

### Prévia dev94 — faixa de horário unificada com repetição
- O catálogo de gatilhos oferece apenas "Faixa de horário" para tempo: "Horário marcado" saiu das opções de criação. Perfis antigos de horário marcado continuam carregando e executando, e podem migrar para gatilhos de mensagem pelo botão do editor.
- A faixa ganhou "A cada", com valor e unidade (minutos/horas) no estilo do Tasker: marcada, o bloco inicial é enviado sozinho a cada intervalo dentro da janela, nos dias escolhidos, para os destinatários definidos nas tarefas; desmarcada, a faixa só restringe os gatilhos de mensagem. Início igual ao fim representa um envio por dia; o término é exclusivo e janelas que passam da meia-noite valem pelo dia de início.
- O resumo do cabeçalho da faixa atualiza em tempo real ao editar horas e dias, com espaçamento e alinhamento corrigidos. Avisos antigos da barra de estado são limpos ao adicionar gatilhos pelo catálogo.

### Prévia dev95 — unidade alternada, ajudas por campo e contas em conexão
- O seletor de unidade do "A cada" virou um botão único com abreviação (h/m): cada toque alterna a unidade mantendo o valor, com a unidade à esquerda e os dígitos à direita. A ajuda da fileira explica a alternância.
- O resumo da faixa quebra linha em vez de cortar o texto; o rótulo do cabeçalho ganhou mais respiro do ícone. Início e Fim têm ajuda própria à direita de cada caixa; a ajuda do "A cada" fica na fileira, não mais solta abaixo.
- A lista de contas mostra aparelhos em conexão (desabilitados, com "Conectando…") em vez de lista vazia, e tenta atualizar sozinha por até 20 vezes a cada 3 segundos quando a lista está vazia, com erro ou com aparelhos conectando. O botão de atualizar reinicia a contagem.

### Prévia dev96 — prévia do perfil na lista
- Cada cartão da lista mostra, entre o nome e o estado, uma prévia compacta no formato gatilhos → tarefas (ex.: "Texto específico = oi · Faixa de horário 09:00–18:00 → 2 tarefas"). Múltiplos gatilhos usam "/" (OU) ou "+" (E); texto longo é cortado com reticências.

### Prévia dev97 — criar sem pré-seleção e faixa sozinha com A cada
- O catálogo de criação abre sem nada marcado; CRIAR PERFIL fica desabilitado até haver seleção (só substituir pré-seleciona o atual).
- Faixa de horário como único gatilho liga o A cada (60 min) sozinha no criar/substituir/adicionar e ao remover o último gatilho; sem A cada e sem gatilho, o aviso orienta a ativar a repetição.

### Prévia dev98 — resumo da faixa alinhado e perfil novo já ativo
- O resumo da faixa ocupa linha própria abaixo do rótulo, com a seta alinhada à direita (antes ficava ao lado e quebrava desalinhado).
- Perfil criado do zero nasce ativo: ao salvar, já entra funcionando, sem precisar ativar na lista.

### Prévia dev99 — ramos profundos com trilhos finos
- A partir do 2º nível de respostas aninhadas, as caixas viram trilhos coloridos finos (~6px por nível em vez de ~90px) e os campos empilham em coluna única: 20 níveis continuam legíveis e digitáveis. O 1º nível mantém as caixas.

### Prévia dev100 — agendamento aponta a tarefa sem destinatários
- Com A cada ligado, a tarefa do bloco inicial que ainda aponta para "Conversa que acionou o perfil" mostra o aviso "Agendamento sem conversa de origem: escolha os destinatários."; ao salvar, o erro aparece junto ao campo de destino em vez do rodapé.

### Prévia dev101 — erros nos campos e status no topo
- Nenhum aviso aparece acima do SALVAR: o status virou banner no topo (some vazio) e todos os erros de validação com campo visível aparecem em vermelho junto ao campo (seleção de conversas, agendamento estrutural, resposta divergente da enquete).

### Prévia dev102 — tarefa de envio de vídeo
- O seletor de tarefas ganha o 4º tile (Vídeo) e o editor cria tarefaVideo com legenda, visualização única e compressão desligada por padrão: a validação exige o arquivo ("Selecione um vídeo.") e a legenda quando os 5 segundos de "digitando" estão ativos ("... legenda"), além do destino específico nos perfis agendados.
- O motor nativo trilha o caminho de ponta a ponta: MotorFluxo/LeitorFluxos aceitam AÇÃO VIDEO com tarefaTexto, o armazenamento valida "Selecione um vídeo MP4 ou 3GP." e importa até 50 MB, o despachante permite 50 MB para vídeo e a tela mostra "Não foi possível importar o vídeo.".

### Prévia dev103 — vários vídeos por tarefa, como nas imagens
- A tarefa de vídeo espelha a de imagem: SELECIONAR/ADICIONAR VÍDEOS acumula até 30 arquivos ("Limite de 30 vídeos por tarefa."), cada cartão tem miniatura do quadro, legenda individual e REMOVER VÍDEO, e a caixa "Usar a mesma legenda em todos os vídeos" mescla uma legenda comum — a validação do "digitando" cobra a legenda efetiva de cada vídeo.
- O nativo acompanha: o leitor expande o array videos em um envio por vídeo (legenda comum ou individual), o armazenamento valida os 30 tokens com arquivos presentes, a miniatura extrai o quadro via MediaMetadataRetriever quando não é imagem, e o textoSomente passa a liberar ações VIDEO — sem isto nenhum perfil com vídeo executava.

### Prévia dev104 — gatilho único de Mídias
- O catálogo troca os 4 gatilhos separados (Imagem, Áudio, Vídeo, Documento) por um só, "Mídias": 28 chips (.jpg, .mp3, .mp4, .pdf e etc.) mais campo livre para outras extensões; vazio aceita qualquer foto, áudio, vídeo ou arquivo. Perfis antigos com os gatilhos separados continuam funcionando.
- O motor ganha o tipo MIDIA, que dispara para os 4 tipos de evento com filtro de extensão confiável; a combinação com E trata as mídias como um grupo (MÍDIA com IMAGEM .jpg e MP4 não combinam; com lista vazia combina) e o limite de 10 formatos por gatilho virou erro junto ao campo.

### Prévia dev105 — tarefas de áudio e arquivo, mesma lógica das mídias
- O seletor ganha os tiles Áudio e Arquivo: até 30 por tarefa com seleção múltipla de verdade no aparelho (agora vale para imagem, áudio, vídeo e PDF), cartões com remoção individual e, no arquivo, legenda individual ou comum como no vídeo. O áudio não tem legenda (WhatsApp não anexa) e o "digitando" vira "gravando", dispensando legenda.
- O nativo acompanha: ação DOCUMENTO nova com envio para /send/json/file (file_path, file_name, legenda, duração, encaminhada, sem view_once/compress), áudio restrito a MP3/OGG/M4A/WAV/AAC/AMR de até 25 MB, arquivo restrito a PDF de até 50 MB, e a validação de destinatários passa a cobrir vídeo, áudio e arquivo junto ao campo.

### Prévia dev106 — galeria de mídias por tarefa
- O cartão da tarefa de imagem, vídeo, áudio ou arquivo não estoura mais com 30 mídias: mostra só o status, o contador (N / 30) e o botão "Gerenciar mídias", que abre a galeria da tarefa em janela sobre o editor — os cartões com miniatura, legenda individual/comum e remoção individual moram lá, com o mesmo comportamento de antes.
- A galeria segue o padrão das janelas do app (fundo escuro, diálogo 46rem, FECHAR dedicado), fecha pelo X do aparelho, pelo Escape, pelo clique fora ou pelo botão FECHAR, tem botão próprio de ADICIONAR/SELECIONAR que continua recebendo com ela aberta, mostra mensagem amigável quando vazia e tem contador próprio no topo (N / 30).

### Prévia dev107 — janelas do editor abrem com animação no aparelho
- O seletor de tarefas, o catálogo de gatilhos, a galeria de mídias, o mapa do fluxo, a visualização da imagem e o aviso de alterações passam a entrar por `animarEntrada()` (Web Animations), o mesmo mecanismo do fechamento que já funcionava no aparelho: a animação CSS de entrada deixou de ser a única via, então a janela não abre mais "seca" no WebView.
- A tarefa recém-adicionada anima uma única vez ao aparecer no editor: o `render()` do editor marca o painel novo e a animação só roda depois do render final, de modo que digitar, abrir o seletor de contatos ou mudar qualquer campo não reanima o painel. Com a chave "Animação ao abrir e fechar janelas" desligada, nada anima.

### Prévia dev108 — confirmações abrem e fecham animadas
- Todas as telas de confirmação passam a animar na abertura e no fechamento (fade + escala de 0.55 a 1): "Remover gatilho?" e demais confirmações do editor, "Excluir mensagem/avaliação" da tela de avaliações, "Salvar configurações"/"Salvar e reiniciar" e os avisos de evento da tela de configurações da API, "Enviar pedido" da renovação Premium e "Contatos selecionados" da caixa postal.
- O defeito era o oposto do relatado: as confirmações já existem escondidas no HTML, então a animação CSS de entrada rodava no carregamento da página, com a janela ainda invisível — ao ser revelada, aparecia seca. Agora a entrada é disparada pelo estado de abertura (classe/atributo alternado) e, nas janelas recriadas, pela mesma via Web Animations usada no fechamento.
- Os fechamentos que esperavam 320 ms com a classe `wca-saindo` sem CSS correspondente (avaliações e configurações da API) agora animam de verdade; com a chave "Animação ao abrir e fechar janelas" desligada, as confirmações aparecem e somem na hora.

### Prévia dev109 — toda janela abre e fecha animada
- Regra fixa do app: toda janela anima na abertura **e** no fechamento, com a inversa. O padrão é o mesmo da tela de Recebimentos (`DialogoAnimado`): abre em 480 ms com escala de 0.55 a 1 e fade, fecha em 400 ms com a curva inversa e escala de volta a 0.55.
- No editor de perfil/tarefas: escolher conversa/destino (que não animava), seletor de tarefas, catálogo de gatilhos, galeria, mapa, visualização de imagem e as confirmações agora entram por Web Animations com essa curva, e o fechamento ganhou a animação inversa (antes era um encolhimento rápido de 180 ms para 0.96).
- O painel de cada tarefa anima ao abrir, ao fechar pelo resumo e ao ser removido, e não fica invisível depois de reaberto. Trocar entre a lista de perfis e o editor também anima a saída da tela anterior antes da troca.
- As telas nativas (perfis, editar perfil, recebimentos, avaliações, caixa postal, renovação, avisos, configurações, conexões, menus e diálogos) usam o mesmo `DialogoAnimado`; a saída passou de 320 ms para 400 ms para ser percebida como a inversa da entrada, e o conteúdo em HTML deixou de ser re-tematizado no meio do zoom.
- Teste `test_animacoes_abrir_fechar_dom` trava a regra: qualquer janela nova sem animação de abertura ou de fechamento quebra a suíte.

### Prévia dev110 — fechamento animado também em aparelho com "reduzir movimento"
- Causa do "abre animado e fecha seco": o fechamento consultava o ajuste de acessibilidade "remover animações" do Android (`prefers-reduced-motion`), mas a abertura não — então, em aparelho com "reduzir movimento" ligado, a janela abria animada e sumia instantaneamente ao fechar. Toda consulta a esse ajuste foi removida das telas e da moldura: quem decide é somente a chave "Animação ao abrir e fechar janelas" do app, então abrir e fechar usam sempre a mesma regra.
- "Escolher contatos e grupos" (tela cheia) ganhou a mesma animação de entrada e de saída das demais: a tela atual sai antes da troca, tanto ao abrir quanto ao voltar para o editor.
- A moldura das telas com HTML (perfis, editar perfil) passou a ser reconhecida em profundidade, então essas telas deixam de ser tratadas como conteúdo nativo na animação.
- Teste `test_animacoes_sem_reduced_motion_dom` trava a regra: nenhuma tela pode voltar a consultar o ajuste do sistema.

### Prévia dev111 — correção: tela de contatos em branco
- Corrige a regressão da dev110: ao abrir "Escolher contatos e grupos" a lista não aparecia (tela vazia com o CONCLUIR). A animação de saída da tela anterior usava `fill: forwards` e não era cancelada, deixando o `#app` com opacidade 0 durante toda a tela seguinte. Agora a transição cancela a animação e limpa a opacidade antes de renderizar a nova tela, tanto ao abrir quanto ao voltar.
- Teste `test_animacoes_sem_reduced_motion_dom` passa a exigir o cancelamento explícito em `trocarTela`, para a tela nunca mais poder ficar invisível.

### Prévia dev112 — tarefas Link e Enquete, gatilhos "Link recebido" e "Resposta de enquete"
- O seletor de tarefas de envio ganhou dois cartões ao lado de Texto, Texto com citação, Imagem, Vídeo, Áudio e Arquivo: **Link** e **Enquete** (a enquete não aparece em perfis por horário marcado, como as tarefas de mensagem já não apareciam).
- **Link**: campo do endereço (aceita `https://…` e `www.…`, recusa esquemas perigosos como `javascript:`), título e descrição opcionais da prévia, além do destino (conversa de origem, usuários, grupos) e do indicador de digitação que as demais tarefas já usam. O envio sai em `POST /send/json/link` com `link`, `title`, `description`, `is_forwarded` e `duration`, seguindo o formato da referência do Tasker.
- **Enquete**: pergunta e de 2 a 12 opções, com adicionar e remover opção. Cada opção vira automaticamente uma resposta do bloco, então os caminhos da enquete são montados como os de qualquer menu; remover uma opção remove a resposta correspondente. O envio usa `POST /send/poll` com `question`, `options`, `max_answer: 1` e `duration: 86400`.
- **Gatilho "Link recebido"**: dispara em `LinkMessage` (individual e grupo) e aceita filtrar por trecho do endereço — Qualquer link, Contém, Começa com ou Igual —, no mesmo formato do gatilho de texto.
- **Gatilho "Resposta de enquete"**: dispara em `message.poll_vote`/`PollResponseMessage` com as opções escolhidas. No meio de um fluxo, o voto agora também avança o menu da enquete efetivamente enviada naquela etapa.
- O webhook passou a aceitar os nomes próprios de evento que a referência entrega (`link_message`, `link_message_group`, `poll_message`) além de `message`; o link deixa de ser rebaixado a texto.
- Correções de base que destravam tudo isso: o leitor de perfis não descartava mais perfis por terem enquete ou link (`textoSomente` aceita as duas ações e os dois gatilhos novos) e o armazenamento valida 2 a 12 opções na enquete e o endereço do link.
- Painel da tarefa: enquete e link não mostram mais "Tarefa antiga indisponível" e exibem os próprios campos.
- Teste `test_tarefas_link_enquete_dom` cobre as duas tarefas, o salvamento, as respostas da enquete e os dois gatilhos.

### Prévia dev113 — correção: opções da enquete alinhadas
- Na tarefa de enquete, o rótulo de cada opção ("Opção 1", "Opção 2") ficava na mesma linha do campo, como se fosse uma primeira coluna: o campo nascia espremido e o número quebrava em duas linhas. Agora o rótulo ocupa a própria linha e o campo com o botão de remover ficam alinhados logo abaixo, no mesmo padrão das demais tarefas.
- O seletor de destino da enquete passou a dizer "Enviar enquete para" (antes herdava "Enviar texto para"), e o do link, "Enviar link para".
- `test_tarefas_link_enquete_dom` passou a travar o layout: rótulo fora da linha de controles e campo/botão dentro dela.

### Prévia dev114 — enquete: encerramento automático da votação (só em grupos)
- A enquete deixou de mostrar "Expiração da mensagem": enquete não expira. No lugar dela há **"Encerrar a votação automaticamente"**: o usuário liga a opção e informa **em quantos minutos** a votação fecha.
- Regra do WhatsApp (e a mesma do projeto de referência `multi-envios-disparos-wca`): o encerramento só é aplicado a **grupos**. Se a tarefa também envia para conversas individuais, o prazo é ignorado nesses destinos — o texto abaixo do campo avisa isso, e o valor não é enviado.
- Aceita de **1 a 525599 minutos** (um ano), o mesmo teto que a API valida em `end_time`; com a opção desligada vale 60 minutos como sugestão inicial. O valor é gravado como `encerramentoMinutos` na tarefa.
- No envio, o app manda `end_time` em milissegundos (`agora + minutos`) e `duration: 0` **somente quando a conversa é grupo** (`@g.us`); sem prazo, nenhum dos dois campos vai. A enquete deixou de mandar `duration: 86400`, que não se aplica a enquete.
- Validações: o motor recusa prazo negativo, acima de um ano ou fora de uma enquete; o armazenamento valida o campo antes de gravar; o editor mostra o erro no campo do bloco.
- Testes: `test_tarefas_link_enquete_dom` cobre o toggle, o campo oculto, o teto de um ano e a gravação; `TesteMotorFluxo` cobre os limites; `ArmazenamentoEBancoTest` cobre individual (sem `end_time`) e grupo (`end_time` em ms com `duration: 0`).

### Prévia dev115 — correção: acabamento do encerramento da enquete
- O campo "Encerrar a votação automaticamente" tinha sido montado com a classe do switch grande do app: aparecia como uma tirinha verde solta, sem rótulo no campo de minutos, e ficava depois de "Mostrar digitando" — fora do bloco da enquete.
- Agora segue o padrão dos demais campos da tarefa: rótulo em cima, seletor "Não encerrar / Sim, encerrar depois de", e a linha com o campo numérico e o sufixo "minutos", que só aparece quando a opção é ativada. O bloco subiu para logo abaixo das opções, junto do texto que explica a regra de grupo.
- O texto de apoio (prazo ignorado em conversas individuais) foi mantido abaixo do campo.

### Prévia dev116 — enquete: botão único para o encerramento e correção do campo sempre visível
- **Defeito real do print:** o campo de minutos aparecia mesmo com a opção em "Não encerrar". Causa: a regra `.poll-end-minutos{display:flex}` vencia o atributo `hidden` do navegador — não havia regra global `[hidden]`. Agora existe `[hidden]{display:none!important}` no editor, valendo para qualquer elemento escondido pelo JS.
- O seletor "Não encerrar / Sim, encerrar depois de" virou **um único botão** com o rótulo "Encerrar a votação automaticamente" à esquerda e o estado **Desativado/Ativado** à direita; ativado, fica com borda verde. Ao ativar, aparecem "Fechar a votação depois de" + campo com o sufixo **minutos** e o aviso da regra de grupo. Ao desativar, tudo isso some e o valor volta a zero.
- Novo teste **`test_enquete_layout_navegador.cjs`** roda o editor num Chromium de verdade: o jsdom não aplica CSS, então defeitos como esse passavam batido. Ele cobra que o tempo fique invisível quando desativado, que apareça ao ativar e suma ao desativar, e que o botão tenha a altura/largura dos controles vizinhos.

### Prévia dev117 — enquete: um botão alterna minutos e horas
- No encerramento da votação, a unidade do tempo deixou de ficar fixa em minutos: um **único botão** ao lado do campo alterna **minutos ↔ horas** a cada toque, no mesmo padrão da faixa de horário ("A cada", que usa o botão `m`/`h`).
- O botão mostra a unidade **abreviada** ("m" ou "h") e o sufixo ao lado escreve por extenso ("minutos"/"horas"), como na faixa de horário.
- A troca converte o valor em vez de zerá-lo: 90 minutos viram 2 horas; 3 horas viram 180 minutos. O total gravado em `encerramentoMinutos` só muda quando o usuário edita o número — alternar a unidade não altera o prazo.
- O teto continua sendo um ano: em minutos, 525599; em horas, o campo passa a aceitar até 8760 (o excesso é limitado ao mesmo teto no total).
- Ao reabrir uma tarefa cujo prazo é múltiplo de 60 (e pelo menos 1 hora), o campo já abre em horas — por exemplo, 120 minutos aparecem como 2 h.
- `test_tarefas_link_enquete_dom` passou a cobrir a alternância: `m` → `h` com 90→2, `h` → `m` com 3→180, o rótulo por extenso e a garantia de que o total não muda ao alternar.

### Prévia dev118 — acessibilidade removida, menu dentro de caminhos e visual da árvore
- **Sem serviço de acessibilidade.** O `AssistenteAcessibilidade` foi removido do app (classe, manifesto, `res/xml/wca_acessibilidade.xml` e as strings). A conexão passou a ser o caminho simples: o app abre o `whatsapp://settings/linked_devices` do WhatsApp escolhido (quando há os dois instalados, a pessoa escolhe) e o código fica na área de transferência para colar — a mensagem na tela diz isso. Nada é digitado, clicado ou lido por outro serviço. A acessibilidade deixou de ser pré-requisito: saiu da checagem `todasPermissoes()`, do bloco "PERMISSÕES NECESSÁRIAS" e do monitor que reavaliava o estado a cada segundo.
- **Componentes expostos fechados.** `MonitorLicencaJob` e `ReinicioAgendaReceiver` passaram a `android:exported="false"`; só a tela principal continua exportada. Nenhum serviço ou receiver do app aceita mais chamada de outro aplicativo.
- **Correção real de execução (relatada no print):** estando dentro de um caminho (ex.: respondeu **A** e o menu pediu "mais respostas"), digitar uma resposta do **menu principal** (ex.: **B**) não encontrava destino: `MotorFluxo.avaliar` só olhava as opções da etapa atual, devolvia vazio e o atendimento ficava preso em `AGUARDANDO_OPCAO` — a tarefa do ramo B nunca era enviada. Agora, quando a etapa atual não reconhece a resposta, o motor sobe pelos blocos que originaram o caminho e aceita a opção do menu de onde o cliente está respondendo. Só segue quando existe **um** destino possível; continua recusando resposta inexistente e ambiguidade. Coberto em `TesteMotorFluxo`.
- **Árvore mais legível:** o recuo aninhado caiu de 48 px para 0.9rem e deixou de perder largura a cada nível; a guia virou um trilho único (sem arcos nas pontas, sem trocar de cor a cada nível); cada nó interno mostra a trilha do caminho no cabeçalho — "Bloco 1 › B › Resp|B" — em vez de obrigar a contar recuos. O mapa do atendimento usa a mesma trilha.
- **Cartão de resposta em tela estreita:** o campo de resposta e a descrição passam a ocupar a largura toda, e "Ao receber esta resposta" fica em uma linha; o destino e a lixeira ficam na última linha. Sem `px` no CSS (a suíte `test_telas_rem` exige unidades rem).

### Prévia dev119 — regra pronta, campos iguais em todo nível e cor por profundidade
- **"Mostrar mais respostas" já entrega a primeira regra pronta e aberta.** Antes, escolher essa opção criava só o caminho vazio e era preciso tocar em "+" (ou "+ REGRA") para começar. Agora o caminho nasce com "Regra 1" e uma resposta em branco, pronta para digitar — é o que os construtores de regra fazem (a ação já cria o primeiro registro do seu tipo).
- **Um único formato de resposta em qualquer profundidade.** Havia dois desenhos: no bloco raiz "Resposta 1 / Descrição" ficavam lado a lado e o destino embaixo; dentro de um caminho, a regra `.branch-wrap .branch-wrap .choice` forçava tudo empilhado. Agora o cartão é sempre o mesmo: Resposta, Descrição, "Ao receber esta resposta", "Ir para" — empilhados na largura toda, com o lixo alinhado à esquerda. Nada muda de formato conforme o aninhamento.
- **Cor por profundidade, e não só cor.** Cada nível tem sua cor de trilho (azul → verde → amarelo → rosa …), corrigido o descompasso que fazia o primeiro nível já aparecer verde. O cabeçalho do caminho escreve **"Nível N · Bloco 1 › B"**, então quem não distingue as cores também sabe a profundidade — requisito de acessibilidade: cor nunca é o único indicador.
- **Recuo com largura de verdade.** O `rem` do editor é ~7 px (não 17 px): o recuo anterior de `.9rem` dava 6 px prontos e o de 10rem estrangulava o conteúdo (200 px num nível 2). Ficou em 3.6rem (~25 px, o padrão de árvore do Fluent 2), unindo trilho visível e conteúdo legível — a largura do nível 2 subiu de 137 px para 227 px.
- `test_arvore_regras_dom` passou a cobrir a regra criada automaticamente e a cor `n1` no primeiro caminho; `test_ramos_profundos_dom` segue validando 20 níveis.

### Prévia dev120 — trilha em tempo real e "VER MAPA" de volta
- **"VER MAPA" não abria.** `trilhaCaminho` (criada no dev119) foi declarada dentro de `render()`, mas o mapa a chamava de fora: `ReferenceError: trilhaCaminho is not defined` interrompia `abrirMapa()` antes de montar a janela. A função subiu para o escopo do módulo, junto de `nivelInterno`.
- **A trilha não acompanhava o que se digita.** O cabeçalho era montado uma vez, no `render()`, então mudar a resposta deixava "Bloco 1 › B › Resp|B" congelado. Agora cada trilha guarda a etapa a que pertence (`data-etapa`) e um `refrescarTrilhas()` recalcula só as etiquetas enquanto se digita — sem redesenhar a tela e sem perder o foco do campo.
- **Teste de navegador novo:** `test_arvore_navegador.cjs` roda no Chromium e cobra que o VER MAPA abra com conteúdo, que a trilha acompanhe a digitação, que cada profundidade tenha cor distinta (com o nível escrito ao lado) e que nenhum nível caia abaixo de 180 px. Era exatamente o furo: os testes em jsdom nunca clicavam em VER MAPA, então o erro de escopo passou.

### Prévia dev121 — o app volta sozinho depois de reiniciar o aparelho
- **Antes:** já existia o `ReinicioAgendaReceiver` ouvindo `BOOT_COMPLETED`, mas ele só **reagendava os alarmes** dos perfis agendados. A API local e o monitor em primeiro plano continuavam parados até o usuário abrir o app.
  Pior: no dev118 esse receiver foi fechado com `android:exported="false"` como parte do endurecimento contra o aviso do banco. Fechar um receiver **sem** intent-filter é inofensivo (o próprio app só pode chamá-lo), mas um receiver **com** intent-filter precisa aceitar o envio do sistema: com `exported="false"` o Android deixa de entregar o `BOOT_COMPLETED`. Ou seja, o app deixaria de reagendar até os alarmes. Corrigido: `exported="true"` de volta, com a proteção de já só agir em ações conhecidas.
- **Agora:** ao receber `BOOT_COMPLETED` (e também depois de atualizar o APK), o app reagenda os alarmes **e** sobe a API, desde que ela estivesse ligada quando o aparelho desligou.
- **Nunca religa o que o usuário desligou:** uma preferência nova, `wca_ligado`, registra a intenção. Ela passa a `true` ao iniciar/reiniciar a API e volta a `false` ao usar "desabilitar" no menu. No boot o app só sobe se `wca_ligado` for `true`. `wca_pausado` continua valendo e tem prioridade.
- **Por que `specialUse` pode subir no boot:** a partir do Android 15 o sistema recusa serviços em primeiro plano dos tipos `dataSync`, `camera`, `mediaPlayback`, `mediaProjection` e `phoneCall` vindos do `BOOT_COMPLETED`. O serviço de API do WCA é `specialUse`, que não está na lista proibida — e um teste fixa isso para ninguém trocar o tipo sem perceber.
- A notificação do monitor aparece como antes ("API online"), então dá para saber que voltou.
