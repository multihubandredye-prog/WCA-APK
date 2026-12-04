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
