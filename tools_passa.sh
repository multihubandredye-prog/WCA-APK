#!/bin/bash
export LD_LIBRARY_PATH=/home/user/libs/usr/lib/x86_64-linux-gnu
# os bibliotecas desempacotadas nao tem os symlinks de soname que o chromium procura (libatk-1.0.so.0
# e vizinhos): sem a pasta de links ele nao sobe e as suites de navegador morrem no launch.
[ -d /home/user/libs/shim ] && export LD_LIBRARY_PATH=/home/user/libs/shim:$LD_LIBRARY_PATH
cd /home/user/wca-apk
ok=0; bad=0; : > /tmp/falhas.txt
for f in android-wca/tools/*.cjs; do
  if timeout 400 node "$f" > /tmp/one_$(basename $f).log 2>&1; then ok=$((ok+1)); else bad=$((bad+1)); echo "$(basename $f)" >> /tmp/falhas.txt; fi
done
echo "OK=$ok FALHAS=$bad"
cat /tmp/falhas.txt
