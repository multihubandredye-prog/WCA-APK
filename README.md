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
2. Desinstale a versão anterior **antes** de atualizar quando a release de binários
   mudou (o app guarda os arquivos preparados por release): Configurações → Apps → WCA →
   Desinstalar.
3. Instale o APK e abra **INSTALAÇÃO** → *Preparar arquivos*. O app baixa a release
   `binarios-<versão>` mais recente e confere o SHA-256 dos dois binários.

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

## Binários (API e ffmpeg)

O aplicativo não carrega os binários dentro do APK: ele os baixa, confere o SHA-256 e só
então usa. **O download vem sempre deste repositório**, na release `binarios-<versão>`:

- `whatsapp-wca-aarch64.bin` — compilado no repositório da API
  ([WCA-API](https://github.com/multihubandredye-prog/WCA-API), release `api-<versão>`);
- `ffmpeg-wca-aarch64.bin` — o mesmo em todas as versões, com as bibliotecas do Termux.

O workflow **Binários** copia o par para cá com `SHA256SUMS.txt`. Também pode ser rodado
à mão em *Actions → “Binários” → Run workflow* (com ou sem versão).

O aplicativo exige uma release `binarios-*` com **os dois** arquivos e SHA-256 válido, e
verifica cada arquivo baixado. Uma release sem o par é ignorada.

## Estrutura

```
android-wca/            aplicativo Android (Gradle + Kotlin/Java)
  app/                  código-fonte, telas HTML e idiomas → É o que vai no APK
  tools/                testes (Python, Java e DOM) e geradores das telas → não vai no APK
  receiver/ tarefas/    notas de especificação → não vai no APK
avisos.txt              aviso exibido pelo app (consultado em tempo de execução)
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

## Licença

Veja [LICENCE.txt](LICENCE.txt).
