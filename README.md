# WCA APK

Aplicativo Android do **WCA** (Whats Connect API): instala e opera a API local no
aparelho, com as abas INSTALAÇÃO, CONEXÕES, PERFIS, ENVIOS e RECEBIMENTOS.

Este repositório é dedicado ao **APK**: código do aplicativo, testes, build e versões
publicadas. A API Go continua no repositório de origem; aqui fica o que é instalado no
celular.

- **Aplicativo:** `com.wca.automations`
- **Android:** 8.0 (API 26) ou superior · arm64
- **Versão atual:** 1.0.2

## Baixar

Todas as versões ficam em [Releases](../../releases). O arquivo é `WCA-<versão>.apk`,
acompanhado de `SHA256SUMS.txt` para conferir o download.

## Instalar

1. Baixe `WCA-<versão>.apk` em [Releases](../../releases) e confira o `SHA256SUMS.txt`.
2. Para atualizar o aplicativo, **instale por cima** (mesma assinatura e mesmo
   `applicationId`): nada é perdido. Se a release de binários mudou, use **Reinstalar
   API** no menu (⋮) — troca só os binários, com verificação, e mantém configuração,
   sessões e licença. Desinstalar só é necessário se o Android recusar a atualização.
3. Instale o APK e abra **INSTALAÇÃO** → *Preparar arquivos*. O app baixa a release
   `1.3.50` (a mais recente) e confere o SHA-256 dos dois binários.

Desinstalar não apaga nada fora do app; sessões do WhatsApp continuam na conta, mas
precisam de nova conexão no aparelho.

## Criar uma versão

**Actions → “Build e release” → Run workflow** e digite a versão (ex.: `1.0.2`).
Também funciona com push de tag `1.0.2` (ou `v1.0.2`).

O workflow cuida do resto: roda os testes, compila, assina com a chave do WCA, publica
`WCA-<versão>.apk` + `SHA256SUMS.txt` e cria a tag exata da versão.

- a versão precisa ser `X.Y.Z` (sufixo vira pré-release: `1.1.0-beta.1`);
- o **versionCode** é o número da execução + 1000, então nunca repete;
- se a versão já existir, a execução falha em vez de sobrescrever;
- o APK atualiza por cima do anterior (mesmo `applicationId` e mesma chave);
- a versão aparece **dentro do app**: cabeçalho da tela inicial e menu (⋮).

Cada push em `main` roda os testes automaticamente (workflow **Testes**).

## API e binários

Este repositório tem duas partes:

| Pasta | O que é | Vai no APK? |
|---|---|---|
| `android-wca/` | aplicativo Android | sim (`android-wca/app/`) |
| `api/` | código da API local (Go), **independente do projeto do Tasker** | não — vira binário |
| `ffmpeg/` | script que empacota o ffmpeg do Termux | não |

O workflow **Binários** compila, a partir daqui, os **dois** binários e publica na
release da versão (tag `1.3.50`), no mesmo formato do W-C-A_GO:

- `whatsapp-wca-aarch64.bin` — API local (arm64), 39 MB;
- `ffmpeg-wca-aarch64.bin` — ffmpeg standalone (arm64), 37 MB;
- `SHA256SUMS.txt` — checksum dos binários.

O aplicativo não carrega nada disso dentro do APK: o **Build e release** empacota só o
código Android, e o app baixa os binários da release na primeira preparação, conferindo o
SHA-256 de cada um.

### O que é exclusivo daqui

O código de `api/` é uma cópia do projeto original com os ajustes para rodar dentro do
aplicativo, sem tocar no original:

- o **ffmpeg** vem de `WCA_FFMPEG_BIN` (o que o app instala) e, sem essa variável, usa o
  `ffmpeg` do PATH — é o que permite o mesmo código servir aos dois;
- o **diretório de dados** (`WCA_AUTO_CALL_DIR`) fica na pasta privada do app, não na
  pasta do Tasker;
- módulo Go renomeado para `github.com/multihubandredye-prog/WCA-APK/api`.

Alterações na API para o APK são feitas **aqui**. O repositório original
([W-C-A_GO](https://github.com/multihubandredye-prog/W-C-A_GO)) segue intocado.

### Publicar uma versão de binários (pela tag)

A versão **sempre vem de uma tag** `api-X.Y.Z`:

```bash
git tag -a api-1.3.51 -m "API 1.3.51"
git push origin api-1.3.51
```

A tag dispara o workflow **Binários**, que roda `go test ./...`, compila a API e publica a
release `1.3.51` com o par completo e `SHA256SUMS.txt`. Se os testes falharem, nada é
publicado.

Pelo site: *Actions → “Binários” → Run workflow* também funciona, mas a tag `api-X.Y.Z`
precisa existir — sem ela o workflow recusa publicar.

Os dois binários são compilados aqui, **a partir deste repositório**, com as mesmas
flags e a mesma versão do Go do W-C-A_GO (`1.26.x`) — é isso que mantém tamanho e
conteúdo próximos dos do projeto original. A API difere só nas adaptações do aplicativo
independente, documentadas em `api/`.

Esta release **não** leva os projetos do Tasker: eles não são usados pelo aplicativo e
continuam sendo publicados no repositório do Tasker.

## Estrutura

```
android-wca/            aplicativo Android (Gradle + Kotlin/Java)
  app/                  código-fonte, telas HTML e idiomas → É o que vai no APK
  tools/                testes (Python, Java e DOM) e geradores das telas → não vai no APK
  receiver/ tarefas/    notas de especificação → não vai no APK
api/                    código da API (Go) → vira o binário da release
ffmpeg/                 empacotamento do ffmpeg do Termux → vira o binário da release
resources/              arquivos consultados em tempo de execução (não vão no APK)
  avisos.txt            aviso exibido pelo app
  changelog.txt         últimas modificações mostradas na atualização
.github/workflows/      build, testes e cópia dos binários
```

## Desenvolvimento

```bash
cd android-wca
python3 tools/testes.py              # todos os testes (Python, Java e DOM)
python3 tools/testes.py --listar     # o que existe
./gradlew assembleDebug              # APK de teste
```

Os 41 testes Python rodam sempre. Os de DOM precisam de `jsdom`
(`cd android-wca/tools && npm install`); os de Java, de um JDK. Sem essas ferramentas o
grupo é pulado, não falha.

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

## Autoria dos commits

Os commits são assinados como **WCA**, com o e-mail noreply do dono do repositório
(`237962693+multihubandredye-prog@users.noreply.github.com`). É de propósito: um endereço
inventado (por exemplo `wca@wca.dev`) pode pertencer a outra pessoa, e o GitHub credita
todos os commits a ela — foi o que aconteceu antes desta correção.

## Licença

Veja [LICENCE.txt](LICENCE.txt).
