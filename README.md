# WCA APK

Aplicativo Android do **WCA** (Whats Connect API): instala e opera a API local no
aparelho, com as abas INSTALAÇÃO, CONEXÕES, PERFIS, ENVIOS e RECEBIMENTOS.

Este repositório é dedicado ao **APK**: código do aplicativo, testes, build e versões
publicadas. A API Go continua no repositório de origem; aqui fica o que é instalado no
celular.

- **Aplicativo:** `com.wca.automations`
- **Android:** 8.0 (API 26) ou superior · arm64
- **Versão atual:** 1.0.0

## Baixar

Todas as versões ficam em [Releases](../../releases). O arquivo é `WCA-<versão>.apk`,
acompanhado de `SHA256SUMS.txt` para conferir o download.

## Criar uma versão

Há três caminhos — todos geram o APK assinado, a tag e a release:

| Como | O que acontece |
|---|---|
| **Actions → “WCA APK — build e release” → Run workflow** | Você digita a versão (ex.: `1.0.1`). É o caminho recomendado. |
| **Push de tag** `1.0.1` (ou `v1.0.1`) | A tag vira a versão publicada. |
| **Push em `release` ou `release/1.0.1`** | Publica a versão do `build.gradle.kts`, ou a do nome do branch se ele tiver versão. |

Regras aplicadas pelo workflow:

- a versão precisa ser `X.Y.Z` (pode ter sufixo: `1.1.0-beta.1`, que sai como pré-release);
- o **versionCode** é o número da execução + 1000, então nunca repete;
- a **tag** é exatamente a versão (`1.0.1`), e o título da release é `WCA APK 1.0.1`;
- se a versão já existir, a execução falha avisando, em vez de sobrescrever;
- o APK é assinado com a chave persistente do WCA (mesmo `applicationId` das versões
  anteriores, então atualiza por cima);
- a versão aparece **dentro do app** (cabeçalho da tela inicial e menu).

## Onde a versão aparece no aplicativo

- Cabeçalho da tela inicial: `WHATS CONNECT API · v1.0.0`
- Menu (⋮) → topo: `v1.0.0`

As duas leem a versão do próprio pacote instalado, então não há texto fixo a manter.

## Estrutura

```
android-wca/            aplicativo Android (Gradle + Kotlin/Java)
  app/                  código, telas HTML e idiomas
  tools/                testes (python) e geradores das telas
  receiver/ tarefas/    especificações do receiver e dos perfis
wca-resources/          avisos e arquivos que o app consulta em tempo de execução
.github/workflows/      build e publicação
```

## Desenvolvimento

```bash
cd android-wca
python3 -m unittest discover -s tools -p 'test_*.py'   # testes
./gradlew assembleDebug                                # APK de teste
```

As telas da aba ENVIOS são **geradas**: edite `tools/assets/avulso-extra.js` (ou
`app/src/main/assets/tarefas-editor.html`) e rode `python3 tools/gerar_avulsas.py`.
Nunca edite `tarefas-avulsas.html` à mão.

## Assinatura

A chave fica fora do repositório, nos secrets do GitHub Actions:

| Secret | Conteúdo |
|---|---|
| `WCA_APK_KEYSTORE_B64` | keystore em base64 |
| `WCA_APK_STORE_PASSWORD` | senha do keystore |
| `WCA_APK_KEY_ALIAS` | alias da chave |
| `WCA_APK_KEY_PASSWORD` | senha da chave |

Sem os quatro, o build para em vez de gerar um APK com assinatura diferente.

## Licença

Veja [LICENCE.txt](LICENCE.txt).
