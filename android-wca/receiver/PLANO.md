# Receiver nativo — inventário inicial (não implementado)

Fontes de referência preservadas: `Codigo-java-receiver.txt` e `task-project/W_C_A_API_RECEIVER.prj.xml`; o perfil de entrada fica no projeto `W_C_A_API.prj.xml`. O inventário de nomes automatizado está em `inventario-variaveis.json`; ele não comprova a semântica de qualquer variável.

## Contrato observado

- O Tasker recebe POST em `/Tasker`, porta 3129. A API já cria um objeto que contém `recebido_em`, `origem`, `metodo`, `url_original`, `headers` e `body`, cujo `body` inclui `Event`, `DeviceID` e `Payload`.
- A API calcula HMAC e envia `X-Hub-Signature-256`. A configuração atual do APK deixa o webhook vazio; eventos e saída dependem dos filtros do `.env`. ACK e presença possuem opções próprias. Não presumir que todos os eventos chegam por padrão.
- Há múltiplos destinos de webhook configuráveis: uma integração não deve apagar ou substituir destinos existentes. Não usar 3129 automaticamente: pode pertencer ao Tasker ou a outro processo.
- Os dados podem incluir nomes, números, mensagens e mídias sensíveis. Armazenar somente na área privada, limitar o histórico aos 50 últimos e excluir base64 das mídias antes de gravar/exibir; nunca registrar tokens ou conteúdo no log do Android.

## Etapas obrigatórias antes de disponibilizar APK

1. Implementar receptor local apenas em loopback, autenticação da assinatura, limites de corpo, cabeçalhos e tempo, resposta de falha em caso de erro de gravação e ciclo de vida ligado ao serviço; testar porta ocupada e múltiplas requisições.
2. Integrar webhook local sem remover os destinos existentes, preservando filtros e configurações; confirmar comportamento de HMAC e atualização de `.env` concorrente. Testar reinício, falhas e preservação das sessões.
3. Portar cada ramo do Java e os eventos do XML com testes de equivalência por tipo (mensagens e variantes, respostas, contatos, enquetes, interativos, recibos, presença e chamadas), inclusive JSON inválido e campos ausentes; preservar dados desconhecidos sanitizados para evitar perda silenciosa.
4. Persistência atômica, atualização concorrente, retenção exata de 50 eventos e tratamento de mídia/base64, com testes de tamanho e truncamento claramente sinalizado.
5. Tela local com lista de 50 eventos, detalhes legíveis e atualização ao receber, sem usar HTML não escapado. Testar em aparelho e informar que alguns filtros de eventos precisam ser habilitados explicitamente.

Não ativar recepção ou publicar prévia como funcional antes destes testes. Não há garantia de captura de eventos que a API não emita ou que os filtros desabilitem; duplicação/reentrega também depende da origem.
