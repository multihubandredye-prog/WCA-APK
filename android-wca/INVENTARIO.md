# Inventário inicial da migração WCA para Android

Gerado de forma reproduzível; é um mapa de dependências, não comprovação de equivalência.
Códigos de ações e eventos são IDs do XML do Tasker; não são interpretados automaticamente.

## W_C_A_API.prj.xml

Tarefas: 11; perfis: 6; cenas: 10.

### Tarefas

| ID | Nome | Ações | Códigos (quantidade) |
|---|---|---:|---|
| 496 | 011-ENVIAR_AGENDAMENTO_BROADCAST [wca] | 3 | 474: 1, 30: 1, 135: 1 |
| 497 | 006-API_REBOOT [wca] | 37 | 159: 12, 37: 6, 38: 6, 474: 2, 123: 2, 779: 2, 523: 2, 137: 1, 396: 1, 394: 1, 417: 1, 410: 1 |
| 498 | 004-RESOURCES [wca] | 11 | 474: 4, 38: 1, 479: 1, 347: 1, 37: 1, 365: 1, 20: 1, 123: 1 |
| 499 | 010-VERIFICAR_ATUALIZACOES [wca] | 7 | 779: 1, 512: 1, 474: 1, 37: 1, 523: 1, 479: 1, 38: 1 |
| 500 | 007-GERAR_TAREFA_ENVIO [wca] | 8 | 20: 2, 479: 1, 37: 1, 365: 1, 474: 1, 123: 1, 38: 1 |
| 501 | 009-OBTER_INFO_CONTATO/GRUPO [wca] | 2 | 474: 1, 479: 1 |
| 502 | 005-CONFIGURAR_SISTEMA [wca] | 246 | 159: 66, 37: 31, 38: 31, 547: 25, 123: 15, 474: 14, 30: 9, 339: 8, 479: 6, 137: 6, 20: 6, 548: 5, 130: 5, 485: 3, 43: 3, 365: 3, 480: 2, 779: 2, 61: 1, 394: 1, 523: 1, 410: 1, 407: 1, 549: 1 |
| 503 | 008-MULTI_ENVIOS_DISPAROS [wca] | 2 | 474: 1, 479: 1 |
| 504 | 003-PROCESSAR_REQUEST_MIDIA_WHATSAPP [wca] | 861 | 38: 210, 37: 210, 339: 115, 547: 94, 126: 62, 548: 26, 129: 25, 474: 22, 30: 22, 123: 21, 137: 20, 354: 5, 135: 4, 549: 4, 412: 3, 417: 3, 39: 3, 40: 3, 410: 2, 43: 2, 389: 1, 365: 1, 342: 1, 888: 1, 105: 1 |
| 505 | 002-TRATAR_DADOS_RECEBIDO_WHATSAPP [wca] | 2 | 474: 1, 130: 1 |
| 506 | 001-CENTRAL_WHATS_CONNECT_API [wca] | 11 | 547: 4, 479: 2, 123: 1, 37: 1, 38: 1, 130: 1, 43: 1 |

### Perfis

| ID | Nome | Tarefa | Gatilhos no XML |
|---|---|---|---|
| 507 | 006-CENTRAL_DISPAROS [wca] | 496 | Event 2095 |
| 508 | 005-UPDATE_MONITOR [wca] | 499 | Time |
| 509 | 004-REINICIA_API_BOOT [wca] | 497 | Event 411 |
| 510 | 003-TIMER_MONITOR_API [wca] | 497 | Time |
| 511 | 001-RECEBER_DADOS [wca] | 505 | Event 2089 |
| 512 | 002-SYNC_ARQUIVOS_E_ICONES_UPTASKER [wca] | 498 | Time |

### Cenas

- 001-CENTRAL_WHATS_CONNECT_API [wca]V2
- 002-INSTALACAO_PROJETO [wca]V2
- 003-PAINEL_ATIVIDADE [wca]V2
- 004-WHATSAPP_SELETOR [wca]V2
- 005-GERAR_TAREFA_ENVIO [wca]V2
- 006-ATUALIZACOES [wca]V2
- 007-GUIA/HELP [wca]V2
- 008-OBTER_INFO_CONTATO/GRUPO [wca]V2
- 009-BROADCAST_MASTER [wca]V2
- 010-DOWNLOAD_VIEW [wca]V2

## W_C_A_API_RECEIVER.prj.xml

Tarefas: 1; perfis: 0; cenas: 0.

### Tarefas

| ID | Nome | Ações | Códigos (quantidade) |
|---|---|---:|---|
| 385 | W-C-A_API_RECEIVE [wca] | 2 | 548: 1, 300: 1 |

### Perfis

| ID | Nome | Tarefa | Gatilhos no XML |
|---|---|---|---|

### Cenas


## HTMLs atuais identificados pelos READMEs

A busca textual indica chamadas explícitas; chamadas dinâmicas e HTML embutido no XML exigem revisão manual.

| Cena | Arquivo | Chamadas explícitas `Tasker.*` |
|---|---|---|
| atualizacoes-wca | `atualizacoes-wca-1.13.html` | httpRequest, readFile, runShell, runTask, setVariable, writeFile |
| central-wca | `central-wca-2.33.html` | browseUrl, cancelScreen, deleteFile, dismissLayout, dismissSceneV2, getVariable, httpRequest, onVariableChanged, readFile, runShell, runTask, sendIntent, setVariable, writeFile |
| configuracao-webview-wca | `configuracao-webview-wca-1.23.html` | cancelScreen, createDirectory, deleteFile, dismissLayout, dismissSceneV2, httpRequest, runShell, runTask, writeFile |
| contatos-pro-wca | `contatos-pro-wca-1.17.html` | httpRequest, onVariableChanged |
| gerar-tarefa-envio-wca | `gerar-tarefa-de-envio-wca-1.26.html` | cancelScreen, dismissLayout, dismissSceneV2, httpRequest, onVariableChanged, readFile, runShell, runTask, setVariable, writeFile |
| guia-help-wca | `guia-help-wca-1.36.html` | getVariable, onVariableChanged, setVariable |
| instalacao-wca | `instalacao-wca-1.11.html` | httpRequest, runShell, runTask |
| multi-envios-disparos-wca | `multi-envio-disparos-wca-1.66.html` | createDirectory, httpRequest, onVariableChanged, readFile, runShell, setVariable, writeFile |
| painel-atividade-wca | `painel-de-atividade-wca-1.5.html` | cancelScreen, dismissLayout, dismissSceneV2, getVariable, onVariableChanged, runTask, setVariable |
| seletor-whatsapp-wca | `seletor-de-whatsapp-wca-1.4.html` | Nenhuma chamada explícita encontrada |
