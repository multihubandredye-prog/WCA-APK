# resources/media

Aqui ficam as mídias do WCA. Elas **não** entram no APK (peso): o aplicativo
**baixa do repositório** — na instalação, ao iniciar e pelo botão **Baixar
mídia** do menu (que baixa tudo de novo, para recuperar o que foi apagado).

## Pastas

- `images/` — imagens e GIFs (ex.: `robot-ok.gif`, o robô do "tudo OK").
- `audio/` — toques e sons (ex.: os toques de clique das configurações).
- `video/` — vídeos.

## Como adicionar mídia nova

1. Coloque o arquivo na pasta certa (nomes em inglês, minúsculos, com extensão).
2. Atualize `lista.txt` (um caminho por linha) e faça commit no `main`.
3. Pronto: o aplicativo **detecta sozinho** ao iniciar ou instalar — não precisa
   mudar nada no código. (Se esquecer o `lista.txt`, a detecção automática pela
   lista do GitHub ainda funciona; o `lista.txt` é a reserva quando a API do
   GitHub está bloqueada.)

## Toques de clique

Os arquivos de `audio/` aparecem em Configurações do aplicativo › **Som do
clique**. Escolha o som padrão ali; o interruptor **Toque ao clicar em botões**
silencia tudo quando quiser. O padrão de fábrica é `click-sound.mp3`.

## Não apague o README nem o lista.txt

Eles mantêm esta pasta e o mapa das mídias existindo no repositório mesmo se os
arquivos forem apagados (o Git não guarda pasta vazia).
