#!/bin/bash
# Porta rápida da 1.1.90 em diante: roda SO o lote que a mudanca toca, em vez das 88 telas.
#
#   bash tools_rapido.sh editor          # mexeu em tarefas-editor.html / avulsas / nomenclatura
#   bash tools_rapido.sh recebimentos    # mexeu no receiver, no cabecalho, no lote
#   bash tools_rapido.sh textos          # mexeu em idiomas/changelog/conferir_apk
#   bash tools_rapido.sh tudo            # as 88 telas + a suite inteira (o gate de release)
#
# Sai nao-zero na primeira falha e diz em quanto tempo terminou.
set -e
RAIZ=/home/user/wca-apk
GRUPO=${1:-editor}
export LD_LIBRARY_PATH=/home/user/libs/usr/lib/x86_64-linux-gnu
[ -d /home/user/libs/shim ] && export LD_LIBRARY_PATH=/home/user/libs/shim:$LD_LIBRARY_PATH   # symlinks de soname que o chromium procura
export NODE_PATH=$RAIZ/android-wca/tools/node_modules
# 1.1.95: o motor das variaveis proprias e' JVM (javac + kotlinc + org.json). Sem a ferramenta o
# caso se pula sozinho e diz o motivo -- a porta nunca finge que rodou.
# O kotlinc tem de ser o da versao do plugin (build.gradle.kts): com outro CLI a guarda de JVM
# recusa e diz qual baixar -- o 2.0.21 aceitou codigo que o 1.9.24 do CI rejeitou (1.1.95).
PROJETO_KOTLIN=$(sed -n 's/.*org.jetbrains.kotlin.android") version "\([^"]*\)".*/\1/p' android-wca/build.gradle.kts | head -1)
SEM_PONTO=${PROJETO_KOTLIN//./}
for d in /tmp/k$SEM_PONTO /tmp/k$PROJETO_KOTLIN /tmp/kotlin-$PROJETO_KOTLIN /tmp/kotlinc-$SEM_PONTO /tmp/kotlin; do
  [ -x "$d/kotlinc/bin/kotlinc" ] && { export WCA_KOTLINC="$d/kotlinc/bin/kotlinc"; break; }
done
# A guarda de JVM recusa kotlinc de outra versao (com razão): o 2.0.21 aceitou codigo que o
# 1.9.24 do CI recusou. Se a suite falhar por versao, baixe o do projeto:
#   curl -sSL -o /tmp/kc.zip https://github.com/JetBrains/kotlin/releases/download/v$PROJETO_KOTLIN/kotlin-compiler-$PROJETO_KOTLIN.zip
#   mkdir -p /tmp/k$SEM_PONTO && unzip -q -o /tmp/kc.zip -d /tmp/k$SEM_PONTO
[ -f "$HOME/.cache/wca-java/json.jar" ] && export WCA_JSON_JAR="$HOME/.cache/wca-java/json.jar"
INICIO=$(date +%s)
cd "$RAIZ"

tela() { printf '  · %-44s' "$(basename $1)"; if timeout 400 node "android-wca/tools/$1" >/tmp/rapido_ultimo.log 2>&1; then echo OK; else echo FALHOU; tail -12 /tmp/rapido_ultimo.log; exit 1; fi; }
py()   { printf '  · %-44s' "$1"; if (cd "$RAIZ/android-wca" && timeout 900 python3 -m unittest $1) >/tmp/rapido_ultimo.log 2>&1; then echo OK; else echo FALHOU; tail -12 /tmp/rapido_ultimo.log; exit 1; fi; }

case "$GRUPO" in
  editor)
    py tools.test_nomenclatura_submenu
    py tools.test_idiomas
    py tools.test_rota_regras
    py tools.test_layout_variaveis
    py tools.test_variaveis_evento
    py tools.test_variaveis_proprias
    tela test_camadas_dom.cjs      # 12/12, 10:27: camadas das janelas (chromium de verdade)
    tela test_cards_menu_dom.cjs
    tela test_variaveis_proprias_dom.cjs
    tela test_arvore_regras_dom.cjs
    tela test_ramos_profundos_dom.cjs
    tela test_opcoes_numeradas_dom.cjs
    tela test_destinos_compactos_dom.cjs
    tela test_blocos_recolhiveis_dom.cjs
    ;;
  recebimentos)
    py tools.test_contador_recebimentos
    py tools.test_lotes_recebimentos
    py tools.test_resumo_inicial
    tela test_recebimentos_lote_dom.cjs
    tela test_receiver_dom.cjs
    ;;
  textos)
    py tools.test_changelog_app
    py tools.test_idiomas
    py tools.test_idiomas_sem_deslocamento
    py tools.test_sem_emoji
    ;;
  tudo)
    printf '  · %-44s' 'suite python inteira'
    if (cd "$RAIZ/android-wca" && timeout 1500 python3 -m unittest discover -s tools -p 'test_*.py') >/tmp/rapido_suite.log 2>&1; then echo OK; else echo FALHOU; tail -14 /tmp/rapido_suite.log; exit 1; fi
    bash tools_passa.sh
    ;;
  *) echo "grupo desconhecido: $GRUPO (editor|recebimentos|textos|tudo)"; exit 2;;
esac

if [ "$GRUPO" = "editor" ] || [ "$GRUPO" = "tudo" ]; then
  printf '  %-47s' '  · tela derivada em dia (gerar_avulsas)'
  antes=$(md5sum android-wca/app/src/main/assets/tarefas-avulsas.html | cut -d' ' -f1)
  python3 android-wca/tools/gerar_avulsas.py >/dev/null
  depois=$(md5sum android-wca/app/src/main/assets/tarefas-avulsas.html | cut -d' ' -f1)
  [ "$antes" = "$depois" ] && echo OK || { echo "STALE (mudou apos gerar)"; exit 1; }
fi

echo "PORTA $GRUPO: tudo em $(( $(date +%s) - INICIO ))s"
