# Tarefas e fluxos de atendimento — implementação em andamento

## Objetivo e escopo escolhido
Nova aba própria do APK. O gerador Tasker atual baixa `task-project/id_number.prj.xml` e gera um projeto para cada conta; não será necessário gerar nem alterar projetos Tasker. Usuário escolheu comparação configurável (igual, contém, começa com), conta e escopo individual/grupo por fluxo, e primeira entrega ampla com texto, imagens, áudio, vídeo e enquete. Menus de quantos níveis forem necessários; várias ações por etapa.

## Estado atual — prévia experimental

- Aba Tarefas conectada ao editor, armazenamento e receiver. Fluxos novos são inativos e a ativação pede confirmação. Se mais de um fluxo corresponder ao mesmo evento, nenhum é iniciado. A API precisa estar ativa; o Android pode interromper o serviço e o force-stop impede execução.
- Gatilhos: texto (igual, contém ou começa com), imagem, áudio, vídeo, enquete e resposta de enquete. Ações: texto, imagem, áudio, vídeo e enquete; várias ações ordenáveis por etapa. Opções com descrições podem gerar menu textual automático; enquetes usam as próprias opções.
- Sessões isoladas por conta, conversa e remetente; IDs de evento persistidos. Falha ou interrupção de envio bloqueia a sessão para não repetir automaticamente um envio incerto. Há botão de reiniciar atendimentos com confirmação, sem apagar mensagens ou fluxos. Edição de um fluxo em andamento bloqueia a sessão correspondente. Eventos com hora ausente ou com mais de cinco minutos de diferença são ignorados.
- Textos do editor possuem chaves offline nos cinco idiomas; as traduções automáticas necessitam revisão humana em contexto. Dados preenchidos pelos usuários não são traduzidos.
- Testes Robolectric cobrem gravação, mídia privada, banco e recuperação, contratos de requisição e motor integrado a transporte simulado (incluindo voto, duplicatas e falha). Testes DOM cobrem editor e cinco idiomas. A compilação Android de desenvolvimento passou. **Nenhum envio foi testado em aparelho ou conta real**; testar somente com contas próprias e sem grupos importantes antes do uso.

## Uso inicial
1. Iniciar a API e conectar a conta. Abrir **Tarefas** e criar um fluxo; selecionar conta, conversas e gatilho.
2. Adicionar ações e opções na primeira etapa. Criar etapas adicionais e selecionar o destino de cada resposta. Em texto, o menu automático usa a resposta e a descrição de cada opção; em enquete, a resposta deve corresponder a uma das opções da própria enquete.
3. Ativar o fluxo, confirmar e salvar. Testar de outra conta própria; fluxos novos permanecem inativos até isso ser feito. Em caso de bloqueio, conferir primeiro se o envio ocorreu antes de reiniciar os atendimentos.

## Dados e fontes examinados
- Gerador: `task-scenes/gerar-tarefa-envio-wca/README.md`; tarefas efetivas no `task-project/id_number.prj.xml`.
- Receiver já autentica HMAC antes de registrar eventos; parser fornece `device_id`, `chat_id`, `sender_number`, `message_id`, `is_from_me`, `is_group`, `type_message` e `poll_response_options_json` quando disponíveis. Não confiar nos padrões `false` do parser para tomar decisões de envio: confirmar no payload real se campos de origem existem.
- Rotas disponíveis no código da API: `POST /send/message`, `/send/json/image`, `/send/json/audio`, `/send/json/video` e `/send/poll`. Verificar campos, limites e comportamento na versão do núcleo em uso antes de enviar. Para enquetes, `phone`, `question`, `options` e `max_answer`. Imagem/áudio/vídeo usam caminhos/URLs, além de outras variantes JSON/multipart, conforme contrato; não presumir que caminho externo Android seja acessível ao processo da API.

## Trabalho restante e requisitos de segurança
1. Editor com criação/edição/exclusão mediante confirmação; seletor explícito de conta e conversas, gatilhos, grafo arbitrário de opções e ações ordenadas, prévia, validação e botão ativar/desativar. Adicionar traduções aos cinco catálogos. Não expor recurso incompleto como funcional.
2. Persistir definições e estados em área privada, escritas atômicas e versão de esquema; importar e copiar mídia selecionada para área privada, limites e tipos validados, limpeza apenas quando não referenciada. Não utilizar diretórios Tasker.
3. Integrar ao webhook autenticado sem atrasar nem comprometer o histórico, e usar serviço em primeiro plano existente enquanto a API estiver ativa. Sem prometer execução após encerramento forçado pelo Android ou se a API estiver offline.
4. Isolar cada atendimento por conta + conversa + remetente (inclusive em grupos), evitar respostas a mensagens próprias e eventos incompletos, filtrar eventos relevantes, persistir IDs para deduplicação, ordenar por sessão e limitar fila/taxa. Expiração configurável e cancelamento explícito; decidir política para conflitos entre fluxos. Não tratar evento antigo como novo após reinício.
5. Executar ações pela API existente, verificar respostas e registrar falhas sem registrar conteúdo privado em logs. Não avançar cegamente após falha. Redes podem falhar depois de a API ter aceitado um envio: reenvio automático pode duplicar mensagem; tratar estado incerto e não prometer exatamente uma entrega sem confirmação/idempotência real.
6. Para resposta a enquete, o código atual da API indica `OriginalMessageID` e `PollVotes`, e o envio retorna `results.message_id`; verificar no webhook real e em todas as versões do núcleo em uso. Associar voto somente à enquete da etapa aguardada, inclusive quando várias estiverem abertas; não interpretar várias opções como uma só arbitrariamente.
7. Continuar testes de eventos concorrentes, isolamento entre usuários/grupos/contas, retomada, interrupção, falhas parciais e limites de mídia. Validar ponta a ponta com aparelho e contas próprias; relatar o que ainda requer validação real.

Testes: `python3 -m unittest discover -s android-wca/tools -p 'test_*.py'`. Teste do interpretador exige JDK e `json.jar` localizado por `WCA_JSON_JAR` (padrão: `~/.cache/wca-java/json.jar`) (sem ele, o teste é pulado); teste do editor requer jsdom e `NODE_PATH`, com `node android-wca/tools/test_tarefas_editor_dom.cjs`.
